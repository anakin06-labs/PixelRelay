// Tests for PixelRelay Helper: the program's own parts, with a stand-in for the handheld that talks to it over this PC's own
// loopback, against made-up libraries in a temporary folder. Nothing here listens on the network or looks for a real library.
//   HelperTests.exe <work folder>              runs the tests; the exit code is the number that failed
using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Net;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;
using System.Threading;
using System.Web.Script.Serialization;
using PixelRelayHelper;

/// <summary>A handheld that says what it is told to say, right or wrong.</summary>
sealed class Handheld : IDisposable
{
    readonly TcpClient client = new TcpClient(); readonly NetworkStream stream; public string Key;
    public Handheld(int port) { client.Connect(IPAddress.Loopback, port); stream = client.GetStream(); stream.ReadTimeout = 15000; }
    public static object Map(params object[] all) { Dictionary<string, object> map = new Dictionary<string, object>(); for (int i = 0; i < all.Length; i += 2) map[(string)all[i]] = all[i + 1]; return map; }
    public void Raw(byte[] bytes) { stream.Write(bytes, 0, bytes.Length); }
    public void Tell(params object[] all)
    {
        byte[] body = Encoding.UTF8.GetBytes(new JavaScriptSerializer { MaxJsonLength = int.MaxValue }.Serialize(Map(all)));
        Raw(new[] { (byte)(body.Length >> 24), (byte)(body.Length >> 16), (byte)(body.Length >> 8), (byte)body.Length }); Raw(body);
    }
    public byte[] Bytes(int count) { byte[] all = new byte[count]; for (int at = 0; at < count;) { int n = stream.Read(all, at, count - at); if (n <= 0) throw new IOException("closed"); at += n; } return all; }
    public Dictionary<string, object> Hear() { byte[] h = Bytes(4); return (Dictionary<string, object>)new JavaScriptSerializer { MaxJsonLength = int.MaxValue }.DeserializeObject(Encoding.UTF8.GetString(Bytes((h[0] << 24) | (h[1] << 16) | (h[2] << 8) | h[3]))); }
    public Dictionary<string, object> Ask(params object[] all) { Tell(all); return Hear(); }
    public string Hello(string name, object[] up, object[] down, bool room = true) { return (string)Ask("say", "hello", "form", 1, "name", name, "room", room, "up", up, "down", down)["state"]; }
    public Dictionary<string, object> Go() { Dictionary<string, object> go = Ask("say", "ask", "room", true); Key = go.ContainsKey("key") ? (string)go["key"] : null; return go; }
    /// <summary>Sends one game; a wrong sum or fewer bytes when told so. Returns "ok" or why it was not kept.</summary>
    public string Send(int game, byte[] bytes, bool wrongSum = false)
    {
        Dictionary<string, object> said = Ask("say", "send", "key", Key, "game", game);
        if (!said.ContainsKey("state")) return (string)said["why"];
        Raw(bytes); byte[] sum = SHA256.Create().ComputeHash(bytes); if (wrongSum) sum[0] ^= 1; Raw(sum);
        said = Hear(); return (bool)said["ok"] ? "ok" : (string)said["why"];
    }
    public byte[] Fetch(int game, int file, int size)
    {
        if ((string)Ask("say", "fetch", "key", Key, "game", game, "file", file)["state"] != "go") return null;
        byte[] all = Bytes(size), sum = Bytes(32); return sum.SequenceEqual(SHA256.Create().ComputeHash(all)) ? all : null;
    }
    /// <summary>True when the program has hung up on it.</summary>
    public bool LetGo() { try { Hear(); return false; } catch (IOException) { return true; } }
    public void Dispose() { client.Close(); }
}

static class HelperTests
{
    static string work; static int passed, failed, cases; static string at;
    static void Check(string what, bool ok) { if (ok) passed++; else failed++; System.Console.WriteLine((ok ? "  ok    " : "  FAIL  ") + what); }

    static byte[] Data(int size, int seed) { byte[] all = new byte[size]; new Random(seed).NextBytes(all); return all; }
    static void Put(string path, byte[] bytes) { Directory.CreateDirectory(Path.GetDirectoryName(path)); File.WriteAllBytes(path, bytes); }
    static object One(string console, string name, long bytes) { return Handheld.Map("console", console, "name", name, "bytes", bytes); }
    static object[] List(params object[] all) { return all; }
    static bool Soon(Func<bool> so) { for (int i = 0; i < 300; i++) { if (so()) return true; Thread.Sleep(20); } return false; }

    /// <summary>Everything below a folder, with what is in it.</summary>
    static Dictionary<string, string> All(string folder) { return Directory.GetFiles(folder, "*", SearchOption.AllDirectories).ToDictionary(f => f.Substring(folder.Length + 1), f => Convert.ToBase64String(File.ReadAllBytes(f))); }
    static bool Same(Dictionary<string, string> a, Dictionary<string, string> b) { return a.Count == b.Count && a.All(x => b.ContainsKey(x.Key) && b[x.Key] == x.Value); }

    static void Case(string name, Action<Helper, string> body)
    {
        System.Console.WriteLine(); System.Console.WriteLine(name);
        at = Path.Combine(work, (++cases).ToString()); string roms = Path.Combine(at, "library", "roms");
        Put(Path.Combine(roms, "gba", "There.gba"), Data(1000, 1));
        Put(Path.Combine(at, "assets", "There.srm"), Data(64, 2));
        using (Helper helper = new Helper { SilenceBeforeHello = 1500 })
        {
            helper.Listen(IPAddress.Loopback, 0); helper.Folder = GamesFolder.Of(at);
            try { body(helper, roms); } catch (Exception error) { Check("ran to its end: " + error.GetType().Name + " " + error.Message, false); }
        }
    }

    static Dictionary<string, object> Begin(Helper helper, Handheld one, string name) { Soon(() => helper.Look().Stand == Stand.Ready); Check("Start is taken", helper.Start(name)); return one.Go(); }

    [STAThread]
    static int Main(string[] options)
    {
        work = options[0];

        Case("Games move one way in one run, and to a handheld those of the ticked consoles alone", (helper, roms) =>
        {
            byte[] game = Data(300000, 3), empty = new byte[0], disc = Data(5000, 4), sheet = Data(50, 5); string odd = "Pok\u00e9mon & Friends' 100% [!] (Rev 1).gba", other = "\u30bc\u30eb\u30c0.sfc";
            Put(Path.Combine(roms, "psx", "Two Files", "disc.bin"), disc); Put(Path.Combine(roms, "psx", "Two Files", "sub", "disc.cue"), sheet);
            object[] up = List(One("gba", odd, game.Length), One("snes", other, 0)), down = List(One("gba", "There.gba", 1000), Handheld.Map("console", "psx", "name", "Two Files", "parts", List(Handheld.Map("path", "disc.bin", "bytes", 5000), Handheld.Map("path", "sub/disc.cue", "bytes", 50))));
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                Check("it is let on", one.Hello("Pocket", up, down) == "ready"); Picture p = helper.Look();
                Check("the window has its name and what goes to the server", p.Handheld == "Pocket" && p.ToServer && p.Total == 2 && p.Bytes == game.Length && p.CanStart); Dictionary<string, object> go = Begin(helper, one, "Pocket");
                Check("the other way is left out", ((object[])go["up"]).Length == 2 && ((object[])go["down"]).Length == 0 && (int)go["total"] == 2); Check("both games are kept", one.Send(0, game) == "ok" && one.Send(1, empty) == "ok");
                Check("it ends as done", (string)one.Ask("say", "end", "key", one.Key)["state"] == "done" && helper.Look().Stand == Stand.Done && helper.Look().Arrived == 2 && helper.View("Pocket").Stage == Stage.Done);
            }
            Check("each lies in its console's folder, whole", File.ReadAllBytes(Path.Combine(roms, "gba", odd)).SequenceEqual(game) && File.Exists(Path.Combine(roms, "snes", other)));
            Soon(() => !helper.Look().Connected); helper.Take(false);
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Pocket", up, down); View v = helper.View("Pocket"); Check("to the handheld nothing is ticked to start with", v.Stage == Stage.Ready && v.All == 2 && v.Games == 0 && !v.CanCopy && !helper.Start("Pocket") && v.Tiles.All(x => !x.Ticked));
                helper.Tick("psx"); v = helper.View("Pocket"); Check("a tick counts its games", v.Games == 1 && v.Size == 5050 && v.CanCopy && v.Tiles.Single(x => x.Ticked).Id == "psx"); Dictionary<string, object> go = Begin(helper, one, "Pocket"); Check("only that console goes", ((object[])go["up"]).Length == 0 && ((object[])go["down"]).Cast<int>().SequenceEqual(new[] { 1 }) && (int)go["total"] == 1);
                byte[] a = one.Fetch(1, 0, 5000), b = one.Fetch(1, 1, 50); Check("every file of it arrives", a.SequenceEqual(disc) && b.SequenceEqual(sheet)); one.Ask("say", "got", "key", one.Key, "game", 1, "ok", true); Check("and that is all", (string)one.Ask("say", "end", "key", one.Key)["state"] == "done" && helper.Look().Arrived == 1);
            }
            Check("another handheld's name is not this one's", helper.View("Other").Gone && helper.View("Other").Tiles.Count == 0);
            using (Handheld one = new Handheld(helper.ListensAt)) { helper.Take(false); one.Hello("Pocket", up, down); helper.Tick("gba"); Begin(helper, one, "Pocket"); one.Tell("say", "fetch", "key", one.Key, "game", 1, "file", 0); Check("a game that was not ticked is not handed out", one.LetGo()); }
        });

        Case("Before Start nothing is read and nothing is written", (helper, roms) =>
        {
            Dictionary<string, string> before = All(at);
            foreach (string what in new[] { "send", "fetch", "got", "end", "still" })
                using (Handheld one = new Handheld(helper.ListensAt))
                {
                    Soon(() => helper.Look().Stand == Stand.Waiting);
                    one.Hello("Pocket", List(One("gba", "New.gba", 10)), List(One("gba", "There.gba", 1000)));
                    Check("asked, it is told to wait", (string)one.Go()["state"] == "ready");
                    one.Tell("say", what, "key", "", "game", 0, "file", 0); Check(what + " is refused", one.LetGo());
                }
            Check("the library is as it was", Same(before, All(at)));
        });

        Case("Start is for the named handheld and for one run", (helper, roms) =>
        {
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Pocket", List(One("gba", "A.gba", 10)), List()); Check("not for another name", !helper.Start("Other"));
                using (Handheld two = new Handheld(helper.ListensAt)) Check("a second handheld is told it is busy", two.Hello("Second", List(), List()) == "busy" && two.LetGo());
                Check("the window still names the first", helper.Look().Handheld == "Pocket");
                Begin(helper, one, "Pocket"); string key = one.Key; Check("the key is long", key.Length == 64);
                one.Send(0, Data(10, 6)); one.Ask("say", "end", "key", key);
                one.Tell("say", "still", "key", key); Check("after the run its key is worth nothing", one.LetGo());
            }
            Soon(() => !helper.Look().Connected);
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Pocket", List(One("gba", "B.gba", 10)), List()); Check("the same handheld waits for Start again", (string)one.Go()["state"] == "ready");
                Begin(helper, one, "Pocket"); one.Key = new string('0', 64); one.Tell("say", "send", "key", one.Key, "game", 0); Check("a wrong key is refused", one.LetGo());
            }
            Check("and wrote nothing", !File.Exists(Path.Combine(roms, "gba", "B.gba")));
        });

        Case("Names that would lead elsewhere are never used", (helper, roms) =>
        {
            string[] names = { "..\\..\\out.gba", "../out.gba", "C:\\out.gba", "\\\\pc\\share\\out.gba", "..", ".", "", "CON", "nul.gba", "Com1.gba", "a:b.gba", "End. ", "End.", "a\u0001b.gba", "x.pixelrelay-partial", new string('n', 300) };
            string[] consoles = { "..", "../gba", "gba/..", "C:", "con", "", "not-a-console" };
            List<object> up = names.Select(n => One("gba", n, 4)).Concat(consoles.Select(c => One(c, "Fine.gba", 4))).ToList(); int count = up.Count; up.Add(One("nds", "Good.nds", 4));
            Dictionary<string, string> before = All(work);
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Pocket", up.ToArray(), List(One("gba", "..\\..\\..\\assets\\There.srm", 64), One("..", "There.srm", 64),
                    Handheld.Map("console", "gba", "name", "There.gba", "parts", List(Handheld.Map("path", "../../../assets/There.srm", "bytes", 64)))));
                Dictionary<string, object> go = Begin(helper, one, "Pocket");
                object[] goes = (object[])go["up"]; Check("only names a file can have are asked for", !goes.Any(i => (int)i < names.Length) && goes.Contains(count));
                Check("no file outside the consoles is offered", ((object[])go["down"]).Length == 0);
                foreach (object i in goes) one.Send((int)i, new byte[4]);
                Check("a game of one of these names cannot be sent after all", one.Ask("say", "still", "key", one.Key).ContainsKey("ok")); one.Tell("say", "send", "key", one.Key, "game", 0); Check("it is let go", one.LetGo());
            }
            Dictionary<string, string> after = All(work); string[] added = after.Keys.Where(k => !before.ContainsKey(k)).ToArray();
            Check("the one good game is the only new file: " + string.Join(", ", added), added.Length == 1 && added[0].EndsWith("library\\roms\\nds\\Good.nds"));
        });

        Case("A file that is there is never replaced", (helper, roms) =>
        {
            Put(Path.Combine(roms, "gba", "Same.gba"), Data(20, 7)); Dictionary<string, string> before = All(at);
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Pocket", List(One("gba", "There.gba", 999), One("GBA", "same.GBA", 20), One("gba", "New.gba", 5)), List());
                Dictionary<string, object> go = Begin(helper, one, "Pocket");
                Check("only the new game is asked for", ((object[])go["up"]).Length == 1 && (int)((object[])go["up"])[0] == 2 && (int)go["arrived"] == 1);
                Put(Path.Combine(roms, "gba", "New.gba"), Data(5, 8)); before = All(at);
                Check("a file that came up meanwhile stays too", one.Send(2, Data(5, 9)) == "there");
                Check("the run does not say it is done", (string)one.Ask("say", "end", "key", one.Key)["state"] == "stopped" && helper.Look().Arrived == 1);
            }
            Check("the library is as it was", Same(before, All(at)));
        });

        Case("A game that did not arrive whole does not get its name", (helper, roms) =>
        {
            byte[] game = Data(200000, 10); string partial = Path.Combine(roms, "gba", "Half.gba.pixelrelay-partial");
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Pocket", List(One("gba", "Wrong.gba", game.Length), One("gba", "Whole.gba", game.Length), One("gba", "Half.gba", game.Length)), List());
                Put(partial, Data(9, 11));
                Begin(helper, one, "Pocket"); Check("what an earlier run left is taken away", !File.Exists(partial));
                Check("a wrong sum is refused", one.Send(0, game, true) == "sum"); Check("the next game goes on", one.Send(1, game) == "ok");
                one.Ask("say", "send", "key", one.Key, "game", 2); one.Raw(Data(1000, 12));
            }
            Check("it says that it stopped, and where", Soon(() => helper.Look().Stand == Stand.Stopped) && helper.Look().Arrived == 1 && helper.Look().Total == 3);
            Check("only the whole game is there", Directory.GetFiles(Path.Combine(roms, "gba")).Select(Path.GetFileName).OrderBy(n => n).SequenceEqual(new[] { "There.gba", "Whole.gba" }));
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Pocket", List(One("gba", "Whole.gba", game.Length), One("gba", "Half.gba", game.Length)), List());
                Check("back again it can be started, and still says what was", helper.Look().Again && helper.Look().AgainArrived == 1 && helper.Look().AgainTotal == 3 && helper.Look().CanStart);
                Dictionary<string, object> go = Begin(helper, one, "Pocket"); Check("only what is left is moved", ((object[])go["up"]).Length == 1);
                Check("and it is done", one.Send(1, game) == "ok" && (string)one.Ask("say", "end", "key", one.Key)["state"] == "done");
            }
        });

        Case("Stop ends the run and keeps what is whole", (helper, roms) =>
        {
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Pocket", List(One("gba", "A.gba", 10), One("gba", "B.gba", 1000000)), List()); Begin(helper, one, "Pocket");
                one.Send(0, Data(10, 13)); one.Ask("say", "send", "key", one.Key, "game", 1); one.Raw(new byte[5000]);
                helper.Stop(); Check("the handheld is let go", one.LetGo());
            }
            Check("the first game stays, the second leaves nothing", Soon(() => Directory.GetFiles(Path.Combine(roms, "gba")).Length == 2) && File.Exists(Path.Combine(roms, "gba", "A.gba")));
        });

        Case("Room is looked at first", (helper, roms) =>
        {
            helper.Free = folder => Helper.Spare + 100;
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Pocket", List(One("gba", "Big.gba", 101)), List(One("gba", "There.gba", 1000)), false);
                Check("the PC has no room", helper.Look().NoRoom == "this PC" && !helper.Start("Pocket"));
                helper.Take(false); helper.Tick("gba"); Check("the other way it is the handheld that has none", helper.Look().NoRoom == "Pocket" && !helper.Start("Pocket"));
                one.Ask("say", "ask", "room", true); Check("with room there it can start", helper.Look().NoRoom == null);
                one.Ask("say", "ask", "room", true, "free", 1000 + Helper.SpareThere - 1); Check("where it says how much, that counts", helper.Look().NoRoom == "Pocket"); one.Ask("say", "ask", "room", true, "free", 1000 + Helper.SpareThere);
                Dictionary<string, object> go = Begin(helper, one, "Pocket"); Check("only this way goes", ((object[])go["up"]).Length == 0 && ((object[])go["down"]).Length == 1 && (int)go["total"] == 1);
            }
        });

        Case("What is no handheld is let go", (helper, roms) =>
        {
            Dictionary<string, string> before = All(at);
            using (Handheld one = new Handheld(helper.ListensAt)) { one.Raw(Encoding.ASCII.GetBytes("GET / HTTP/1.1\r\nHost: pc\r\n\r\n")); Check("a browser", one.LetGo()); }
            using (Handheld one = new Handheld(helper.ListensAt)) { one.Raw(new byte[] { 0xFF, 0xFF, 0xFF, 0xFF }); Check("a length nobody sends", one.LetGo()); }
            using (Handheld one = new Handheld(helper.ListensAt)) { one.Raw(new byte[] { 0, 0, 0, 4, 1, 2, 3, 4 }); Check("bytes that are no message", one.LetGo()); }
            using (Handheld one = new Handheld(helper.ListensAt)) Check("one that says nothing", one.LetGo());
            using (Handheld one = new Handheld(helper.ListensAt)) { one.Tell("say", "hello", "form", 1, "name", "x", "up", List(One("gba", "a", -5))); Check("a size below nothing", one.LetGo()); }
            using (Handheld one = new Handheld(helper.ListensAt)) Check("another form of the talk is told so", (string)one.Ask("say", "hello", "form", 2)["state"] == "other");
            using (Handheld one = new Handheld(helper.ListensAt)) Check("a handheld is still let on after all that", Soon(() => !helper.Look().Connected) && one.Hello("Pocket", List(), List()) == "ready");
            Check("the library is as it was", Same(before, All(at)));
            Check("only a home or private network is answered", new[] { "127.0.0.1", "10." + "1.2.3", "172." + "16.0.1", "172." + "31.9.9", "192." + "168.1.5", "100.64.0.1", "100.127.9.9" }.All(a => Helper.IsHome(IPAddress.Parse(a))) && !new[] { "8.8.8.8", "172.32.0.1", "192.169.0.1", "100.63.0.1", "100.128.0.1", "2001:db8::1" }.Any(a => Helper.IsHome(IPAddress.Parse(a))));
        });

        Case("The games folder is found in both of RomM's layouts", (helper, roms) =>
        {
            string other = Path.Combine(at, "second"); Directory.CreateDirectory(Path.Combine(other, "library", "gba", "roms"));
            Put(Path.Combine(other, "docker-compose.yml"), Encoding.UTF8.GetBytes("services:\n  romm:\n    volumes:\n      - \"" + other.Replace('\\', '/') + "/library:/romm/library\"\n"));
            GamesFolder second = GamesFolder.Served(other);
            Check("from the server's settings", second != null && second.Root == Path.Combine(other, "library") && second.Inside);
            Check("from a folder below, beside or above it", new[] { "library", "library\\gba\\roms" }.All(f => GamesFolder.Of(Path.Combine(other, f)).Root == second.Root) && new[] { "", "library", "library\\roms" }.All(f => GamesFolder.Of(Path.Combine(at, f)).Root == roms));
            Check("and not in a folder without one", GamesFolder.Of(Path.Combine(at, "assets")) == null && GamesFolder.Of(Path.Combine(at, "nowhere")) == null);
            helper.Folder = second;
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Pocket", List(One("gba", "A.gba", 3), One("nds", "B.nds", 3)), List()); Begin(helper, one, "Pocket"); one.Send(0, new byte[3]); one.Send(1, new byte[3]);
            }
            Check("games go where that layout has them", File.Exists(Path.Combine(other, "library\\gba\\roms\\A.gba")) && File.Exists(Path.Combine(other, "library\\nds\\roms\\B.nds")));
        });

        Case("The run ends when the server's folder goes away, and no game fails by that", (helper, roms) =>
        {
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Pocket", List(One("gba", "A.gba", 10), One("gba", "B.gba", 10)), List()); Begin(helper, one, "Pocket"); one.Send(0, Data(10, 1)); string library = Path.Combine(at, "library"), away = Path.Combine(at, "away"); Directory.Move(library, away);
                one.Tell("say", "send", "key", one.Key, "game", 1); Check("the handheld is let go", one.LetGo()); Check("stopped with what arrived", Soon(() => helper.Look().Stand == Stand.Stopped) && helper.Look().Arrived == 1 && !Directory.Exists(library)); Directory.Move(away, library);
            }
        });

        Case("A handheld that is gone without a word is noticed in seconds, and one that is only silent is kept", (helper, roms) =>
        {
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Nova", new object[0], new object[0]); Soon(() => helper.Line != null); Socket line = helper.Line; Func<int, int> asked = what => (int)line.GetSocketOption(SocketOptionLevel.Tcp, (SocketOptionName)what);
                Check("Windows asks it by itself whether it is there", line != null && (int)line.GetSocketOption(SocketOptionLevel.Socket, SocketOptionName.KeepAlive) != 0);
                // 3: after so many seconds without a word; 17: so many seconds apart; 16: so many times. 5: for so many seconds what was sent is sent again.
                int idle = asked(3), apart = asked(17), times = asked(16), again = asked(5); Check("no answer for " + (idle + apart * times) + " s, or none to what was sent for " + again + " s: gone within " + helper.Away + " s", idle >= 1 && apart >= 1 && times >= 3 && idle + apart * times >= 12 && idle + apart * times <= helper.Away && again >= 12 && again <= helper.Away && helper.Away == 15);
                Thread.Sleep(helper.Away * 1000 + 2000); Check("silent for longer than that, and there: it is kept, and answered", helper.Look().Connected && (string)one.Go()["state"] == "ready");
            }
        });

        Case("RomM's address on this PC is read from its settings file, and only where it is RomM's", (helper, roms) =>
        {
            Func<string, string, string> read = (image, port) => { Put(Path.Combine(at, "docker-compose.yml"), Encoding.UTF8.GetBytes("services:\n  romm:\n    image: " + image + "\n    ports:\n      - " + port + "\n")); return GamesFolder.Of(at).Address(); };
            Check("as the setup writes it", read("rommapp/romm:5.5.2", "\"3000:8080\"") == "http://localhost:3000"); Check("tied to this PC", read("rommapp/romm:5.5.2", "127.0.0.1:8081:8080") == "http://localhost:8081"); Check("in another form it is not guessed", read("rommapp/romm:5.5.2", "\"${PORT}:8080\"") == null); Check("another program's", read("other/thing", "\"3000:8080\"") == null);
        });

        Case("The free room is shown when the handheld says it", (helper, roms) =>
        {
            foreach (object[] one in new[] { new object[] { null, -1L }, new object[] { 5000000000L, 5000000000L }, new object[] { 0, 0L }, new object[] { -5, -1L }, new object[] { "much", -1L }, new object[] { long.MaxValue, -1L } })
                using (Handheld hand = new Handheld(helper.ListensAt))
                {
                    List<object> hello = new List<object> { "say", "hello", "form", 1, "name", "Pocket", "room", true, "up", List(One("gba", "A.gba", 10)), "down", List() }; if (one[0] != null) hello.AddRange(new[] { "free", one[0] });
                    Check("said as " + (one[0] ?? "nothing"), Soon(() => !helper.Look().Connected) && (string)hand.Ask(hello.ToArray())["state"] == "ready" && helper.Look().Free == (long)one[1]);
                    if (one[0] is int && (int)one[0] == 0) { hand.Ask("say", "ask", "room", true, "free", 77); Check("and as it is by now", helper.Look().Free == 77); hand.Ask("say", "ask", "room", true); Check("kept when nothing is said of it", helper.Look().Free == 77); }
                }
        });

        Case("Each console's games are counted as they arrive, and the game on its way is named", (helper, roms) =>
        {
            byte[] game = Data(400000, 14);
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Pocket", List(One("gba", "A.gba", 10), One("gba", "B.gba", game.Length), One("snes", "C.sfc", 5)), List(One("gba", "There.gba", 1000))); Begin(helper, one, "Pocket"); one.Send(0, Data(10, 1));
                one.Ask("say", "send", "key", one.Key, "game", 1); one.Raw(game.Take(200000).ToArray());
                Check("half of the second is there", Soon(() => { Picture p = helper.Look(); return p.Now == "B.gba" && Math.Abs(p.Part - 0.5) < 0.01; })); Picture now = helper.Look(true);
                Check("by console", now.Consoles["gba"].SequenceEqual(new[] { 2, 1, 0 }) && now.Consoles["snes"].SequenceEqual(new[] { 1, 0, 0 }));
                one.Raw(game.Skip(200000).ToArray()); one.Raw(SHA256.Create().ComputeHash(game)); one.Hear(); Check("then none is on its way", helper.Look().Now == null && helper.Look(true).Consoles["gba"][1] == 2);
            }
        });

        System.Console.WriteLine(); System.Console.WriteLine(passed + " passed, " + failed + " failed");
        return failed;
    }
}
