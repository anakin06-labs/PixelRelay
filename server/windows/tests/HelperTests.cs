// Tests for PixelRelay Helper: the program's own parts, with a stand-in for the handheld that talks to it over this PC's own
// loopback, against made-up libraries in a temporary folder. Nothing here listens on the network or looks for a real library.
//   HelperTests.exe <work folder>              runs the tests; the exit code is the number that failed
//   HelperTests.exe -Pictures <folder>         draws the window in each of its states
using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Linq;
using System.Net;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;
using System.Threading;
using System.Web.Script.Serialization;
using System.Windows.Forms;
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
    static void Check(string what, bool ok) { if (ok) passed++; else failed++; Console.WriteLine((ok ? "  ok    " : "  FAIL  ") + what); }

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
        Console.WriteLine(); Console.WriteLine(name);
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
        if (options[0] == "-Pictures") { Pictures(options[1]); return 0; }
        work = options[0];

        Case("Games move both ways in one run", (helper, roms) =>
        {
            byte[] game = Data(300000, 3), empty = new byte[0], disc = Data(5000, 4), sheet = Data(50, 5); string odd = "Pok\u00e9mon & Friends' 100% [!] (Rev 1).gba", other = "\u30bc\u30eb\u30c0.sfc";
            Put(Path.Combine(roms, "psx", "Two Files", "disc.bin"), disc); Put(Path.Combine(roms, "psx", "Two Files", "sub", "disc.cue"), sheet);
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                Check("it is let on", one.Hello("Pocket", List(One("gba", odd, game.Length), One("snes", other, 0)), List(One("gba", "There.gba", 1000),
                    Handheld.Map("console", "psx", "name", "Two Files", "parts", List(Handheld.Map("path", "disc.bin", "bytes", 5000), Handheld.Map("path", "sub/disc.cue", "bytes", 50))))) == "ready");
                Picture p = helper.Look();
                Check("the window has its name and both numbers", p.Handheld == "Pocket" && p.UpGames == 2 && p.DownGames == 2 && p.UpBytes == game.Length && p.DownBytes == 6050 && p.CanStart);
                Begin(helper, one, "Pocket");
                Check("both games are kept", one.Send(0, game) == "ok" && one.Send(1, empty) == "ok");
                byte[] got = one.Fetch(0, 0, 1000); Check("the handheld gets its game", got != null && got.SequenceEqual(Data(1000, 1)));
                one.Ask("say", "got", "key", one.Key, "game", 0, "ok", true);
                byte[] a = one.Fetch(1, 0, 5000), b = one.Fetch(1, 1, 50); Check("and every file of the other", a.SequenceEqual(disc) && b.SequenceEqual(sheet));
                one.Ask("say", "got", "key", one.Key, "game", 1, "ok", true);
                Check("it ends as done", (string)one.Ask("say", "end", "key", one.Key)["state"] == "done" && helper.Look().Stand == Stand.Done && helper.Look().Arrived == 4);
            }
            Check("each lies in its console's folder, whole", File.ReadAllBytes(Path.Combine(roms, "gba", odd)).SequenceEqual(game) && File.Exists(Path.Combine(roms, "snes", other)));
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
                Check("back again it can be started, and still says what was", Words.Status(helper.Look()) == "Stopped \u00B7 1 of 3 games" && helper.Look().CanStart);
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
                helper.Tick(true, false); Check("without that direction it is the handheld that has none", helper.Look().NoRoom == "Pocket" && !helper.Start("Pocket"));
                one.Ask("say", "ask", "room", true); Check("with room there it can start", helper.Look().NoRoom == null);
                Dictionary<string, object> go = Begin(helper, one, "Pocket"); Check("a direction without its tick is left out", ((object[])go["up"]).Length == 0 && ((object[])go["down"]).Length == 1 && (int)go["total"] == 1);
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

        Console.WriteLine(); Console.WriteLine(passed + " passed, " + failed + " failed");
        return failed;
    }

    static void Pictures(string folder)
    {
        Directory.CreateDirectory(folder); Application.EnableVisualStyles();
        string root = Path.Combine(Path.GetTempPath(), "pixelrelay-pictures-" + Guid.NewGuid().ToString("N").Substring(0, 8)); Directory.CreateDirectory(Path.Combine(root, "RomM", "library", "roms", "gba"));
        try
        {
            using (Helper helper = new Helper())
            {
                helper.Listen(IPAddress.Loopback, 0);
                using (HelperWindow window = new HelperWindow(helper, false))
                {
                    window.StartPosition = FormStartPosition.Manual; window.Location = new Point(-3000, 0); window.ShowInTaskbar = false; window.Show();
                    Take(window, folder, "1-not-found"); helper.Folder = GamesFolder.Of(Path.Combine(root, "RomM")); Take(window, folder, "2-waiting");
                    using (Handheld one = new Handheld(helper.ListensAt))
                    {
                        one.Hello("Pocket Duo", List(One("gba", "A.gba", 5), One("gba", "B.gba", 6L << 30), One("gba", "C.gba", 5)), List(One("gba", "D.gba", 700L << 20)), false); Take(window, folder, "3-no-room");
                        one.Ask("say", "ask", "room", true); helper.Free = f => long.MaxValue; Take(window, folder, "4-ready"); helper.Tick(false, false); Take(window, folder, "5-one-way");
                        helper.Start("Pocket Duo"); one.Go(); one.Send(0, new byte[5]); Take(window, folder, "6-moving");
                    }
                    Soon(() => helper.Look().Stand == Stand.Stopped); Take(window, folder, "7-stopped");
                    using (Handheld one = new Handheld(helper.ListensAt))
                    {
                        one.Hello("Pocket Duo", List(One("gba", "C.gba", 5)), List()); helper.Start("Pocket Duo"); one.Go(); one.Send(0, new byte[5]); one.Ask("say", "end", "key", one.Key); Take(window, folder, "8-done");
                    }
                }
            }
        }
        finally { Directory.Delete(root, true); }
    }

    static void Take(HelperWindow window, string folder, string name)
    {
        for (int i = 0; i < 30; i++) { Application.DoEvents(); Thread.Sleep(20); }
        using (Bitmap picture = new Bitmap(window.Width, window.Height)) { window.DrawToBitmap(picture, new Rectangle(0, 0, window.Width, window.Height)); picture.Save(Path.Combine(folder, name + ".png")); }
    }
}
