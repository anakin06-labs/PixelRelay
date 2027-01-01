// Tests for connecting a server that is there already: a person's presses in the real window, with a made-up RomM that lists the
// folders of its library as the real one does. Nothing is looked for in the network.
//   ConnectTests.exe <work folder>     runs the tests; the exit code is the number that failed
using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Linq;
using System.Net;
using System.Net.Security;
using System.Net.Sockets;
using System.Security.Authentication;
using System.Security.Cryptography;
using System.Security.Cryptography.X509Certificates;
using System.Text;
using System.Threading;
using System.Windows.Forms;
using PixelRelayHelper;

static class ConnectTests
{
    static string work, home, roms, choose, opened; static int passed, failed, cases; static PixelRelayHelper.Window window; static Desk desk; static Helper helper; static Memory memory;
    static string version = "5.5.2", serves; static bool account, answers; static readonly List<string> asked = new List<string>(); static ManualResetEvent sleeps;
    const string Address = "192.0.2.40:8080", Found = "RomM 5.5.2 found";
    static void Check(string what, bool ok) { if (ok) passed++; else { failed++; System.Console.WriteLine("        " + Text("title") + " / " + Text("found address") + " / " + Text("found folder")); } System.Console.WriteLine((ok ? "  ok    " : "  FAIL  ") + what); }
    static string Text(string part) { Drawn one = window.Part(part); return one == null || !one.Visible ? null : one.AccessibleName; }
    static bool Can(string name) { Pressed one = window.Part(name) as Pressed; return one != null && one.Enabled; }
    static bool Press(string name) { Pressed one = window.Part(name) as Pressed; if (one == null || !one.Enabled) return false; one.Press(); return true; }
    static bool Soon(Func<bool> so) { for (int i = 0; i < 800; i++) { Application.DoEvents(); window.Refresh0(); if (so()) return true; Thread.Sleep(10); } return false; }
    static bool Title(string title) { return Soon(() => Text("title") == title); }
    static Drawn Field0 { get { return window.Part("entry"); } }
    static Typing Field { get { return (Typing)window.Part("entry"); } }
    static void Type(string address) { Field.Text0 = address; Press("Check"); }
    static bool Says(string part, string what) { return Soon(() => Text("found " + part) == what); }
    static void Browse(string folder) { choose = folder; Press("Browse"); }

    static string Beat() { return "{\"SYSTEM\":{\"VERSION\":\"" + version + "\",\"SHOW_SETUP_WIZARD\":" + (account ? "false" : "true") + "},\"FILESYSTEM\":{\"FS_PLATFORMS\":[" + string.Join(",", Directory.GetDirectories(serves).Select(d => "\"" + Path.GetFileName(d) + "\"").ToArray()) + "]}}"; }
    /// <summary>What the network answers: one RomM, at one address.</summary>
    static Said Net(string address, int seconds) { lock (asked) asked.Add(address); if (sleeps != null) sleeps.WaitOne(); return answers && address == "http://" + Address + "/api/heartbeat" ? new Said { Text = Beat(), Address = address } : new Said(); }

    static void Case(string name, Action body)
    {
        System.Console.WriteLine(); System.Console.WriteLine(name); home = Path.Combine(work, (++cases).ToString()); roms = Path.Combine(home, "romm", "library", "roms"); foreach (string one in new[] { "gba", "snes" }) Directory.CreateDirectory(Path.Combine(roms, one));
        serves = roms; version = "5.5.2"; account = answers = true; sleeps = null; asked.Clear(); memory = new Memory(Path.Combine(home, "server.json")); Window0(); try { body(); } catch (Exception error) { Check("ran to its end: " + error, false); } Shut();
    }
    static void Window0(ISetupPc pc = null)
    {
        opened = null; desk = new Desk(null); helper = new Helper(); window = new PixelRelayHelper.Window(desk, helper, pc, false, memory) { Quiet = true, StartPosition = FormStartPosition.Manual, Location = new Point(-5000, 0), ShowInTaskbar = false, Folders = (title, several, begins) => choose == null ? new string[0] : new[] { choose }, Says = delegate { }, Opens = what => opened = what, Listens = () => false };
        // The folder of the test stands for one on another device.
        window.Connecting.Asks = Net; window.Connecting.WhoseIs = folder => new Whose { Name = "DISKSTATION" }; window.Connecting.Mine = () => "192.0.2.20"; window.Show();
    }
    [System.Runtime.InteropServices.DllImport("user32.dll")] static extern bool PrintWindow(IntPtr window, IntPtr to, uint how);
    /// <summary>Whether a part can be seen in the window as Windows draws it, with whatever lies over it: its place there is as the part draws itself.</summary>
    static bool Seen(string name)
    {
        Drawn one = window.Part(name); if (one == null || !Soon(() => one.Seen >= 1)) return false;
        // Windows draws the window a moment after the page stands there: it is looked at again until it has, for a few seconds at most.
        for (int i = 0; ; i++) { bool last = i >= 300; if (Seen(name, one, last)) return true; if (last) return false; Thread.Sleep(10); Application.DoEvents(); }
    }
    static bool Seen(string name, Drawn one, bool says)
    {
        window.Update();
        using (Bitmap whole = new Bitmap(window.Width, window.Height)) using (Bitmap alone = new Bitmap(window.Width, window.Height))
        {
            using (Graphics g = Graphics.FromImage(whole)) { IntPtr to = g.GetHdc(); try { if (!PrintWindow(window.Handle, to, 2)) return false; } finally { g.ReleaseHdc(to); } } one.DrawToBitmap(alone, one.Bounds);
            int differ = 0, ink = 0; Color page = alone.GetPixel(one.Left, one.Top); for (int y = one.Top; y < one.Bottom; y++) for (int x = one.Left; x < one.Right; x++) { Color a = whole.GetPixel(x, y), b = alone.GetPixel(x, y); if (Math.Abs(a.R - b.R) + Math.Abs(a.G - b.G) + Math.Abs(a.B - b.B) > 60) differ++; if (Math.Abs(page.R - b.R) + Math.Abs(page.G - b.G) + Math.Abs(page.B - b.B) > 60) ink++; }
            bool seen = ink > 50 && differ * 20 < ink; if (seen || says) System.Console.WriteLine("        " + name + ": " + ink + " points of ink, " + differ + " not in the window"); return seen;
        }
    }
    static void Shut() { if (sleeps != null) sleeps.Set(); window.Close(); window.Dispose(); }

    [STAThread]
    static int Main(string[] options)
    {
        work = Path.GetFullPath(options[0]); Style.Scale = 1; const string Not = "Not reached";

        Case("A server on another device is connected once, and is the one from then on", delegate
        {
            Press("Connect server"); Check("two fields, and nothing to go on with yet", Text("title") == "Connect server" && Field.AccessibleName == "Address, Address used in the browser" && Text("field Games folder") == "RomM library folder" && !Can("Connect")); Press("RomM guide"); Check("RomM's own guide is one press away", opened == "https://docs.romm.app/latest/install/");
            Type("http://" + Address + "/login?next=/"); Check("an address as it stands in the browser", Says("address", Found) && !Can("Connect") && Text("RomM guide") == null); Browse(Path.Combine(home, "romm")); Check("its folder, also from above it, with what was measured", Soon(() => (Text("found folder") ?? "").EndsWith(" free")) && Can("Connect")); Check("nothing was left in it", Directory.GetDirectories(roms).Length == 2);
            Press("Connect"); Check("ready, by the name of its device", Title("Server connected") && Text("under") == null && Text("row RomM") == "RomM. DISKSTATION \u00B7 " + Address + " Connected" && Text("field") == null); Check("what has to stay on is said in one note under the rows, with the server's icon", Text("note") == "Keep server on to sync" && window.Part("note").Top > window.Part("row Games folder").Bottom && window.Every().Count(e => e.Name == "note") == 1); Check("under it the games folder, as a row of the same kind with its tick, and no button", (Text("row Games folder") ?? "").StartsWith("Games folder. " + Path.GetPathRoot(roms)) && (Text("row Games folder") ?? "").EndsWith("\\romm\\library Connected") && !(Text("row Games folder") ?? "").Contains("\n") && window.Part("Open folder") == null && window.Part("Copy") == null && window.Part("row Games folder").Top > window.Part("row RomM").Bottom && ((Step)window.Part("row Games folder")).Ticked && ((Step)window.Part("row Games folder")).Icon == "Folder"); Check("games go there", desk.Server.Address == "http://" + Address && memory.IsUsed);
            Shut(); memory = new Memory(Path.Combine(home, "server.json")); Window0(); Press("Connect server"); Check("opened again, one press leads to it, with nothing typed", Title("Server connected") && Text("row RomM") == "RomM. DISKSTATION \u00B7 " + Address + " Connected"); Check("two rows, the server and its games folder, and no line beside them", Text("hint") == null && Text("label") == null && window.Every().OfType<Step>().Select(r => r.Name).SequenceEqual(new[] { "row RomM", "row Games folder" }));
            Check("the path ends there: Done, Back and Other server, and nothing of the games", Can("Done") && Can("Back") && Can("Other server") && window.Part("Transfer games") == null && Text("disko") == "Disko: Found it."); Press("Done"); Check("Done leads to the first page", window.Here == Page.Start); Press("Transfer games"); Check("from there the games find the server by themselves", Soon(() => window.Here == Page.Games) && Can("Add to server")); Press("Back"); Press("Connect server"); Title("Server connected"); Press("Other server"); Check("another can take its place", Text("title") == "Connect server" && Field.Text0 == Address); Press("Back"); Check("Back keeps the one there is", Title("Server connected")); Press("Back"); Check("and leads out", window.Here == Page.Start);
        });

        Case("What stands on the page can be seen in the window, and not only in a picture of it", delegate
        {
            Press("Connect server"); Check("a part that nothing lies over", Seen("title")); Check("the line about a NAS", Seen("aside")); Check("the link to RomM's guide", Seen("RomM guide")); Type(Address); Says("address", Found); Browse(roms); Soon(() => (Text("found folder") ?? "").EndsWith(" free")); Check("what was found, in its place", Seen("found address") && Seen("found folder") && Text("RomM guide") == null);
        });

        Case("A connected server on this PC gets a shortcut, and one on another device none", delegate
        {
            MadeUpPc pc = new MadeUpPc(); Func<int> made = () => { lock (pc.Shortcuts) return pc.Shortcuts.Count; }; Action connect = delegate { Press("Connect server"); Soon(() => Field0 != null); Type(Address); Says("address", Found); Browse(roms); Soon(() => Can("Connect")); Press("Connect"); Title("Server connected"); Thread.Sleep(100); };
            Shut(); Window0(pc); connect(); Check("on a NAS: none", Text("row RomM").StartsWith("RomM. DISKSTATION") && made() == 0);
            Shut(); memory.Server = null; Window0(pc); window.Connecting.Mine = () => "192.0.2.40"; connect(); Check("on this PC", Text("row RomM").StartsWith("RomM. This PC") && Soon(() => made() == 1) && pc.Shortcuts[0] == "http://" + Address);
        });

        Case("With a server on this PC as well, Done after Connect server makes the connected one the server in use", delegate
        {
            string local = Path.Combine(home, "RomM", "library", "roms"); Directory.CreateDirectory(Path.Combine(local, "gba")); Shut(); memory.Server = new Server("http://" + Address, GamesFolder.Of(roms), new Whose { Name = "DISKSTATION" }); memory.IsUsed = false; Window0(); desk.Server = GamesFolder.Of(local);
            Press("Connect server"); Check("the connected one is ready", Title("Server connected") && Text("row RomM").StartsWith("RomM. DISKSTATION")); Press("Done"); Check("the first page", window.Here == Page.Start); Press("Transfer games"); Check("the games go to it, and not to this PC's", Soon(() => window.Here == Page.Games) && desk.Server != null && desk.Server.Address == "http://" + Address && memory.IsUsed);
        });

        Case("The first page ticks the door of a connected server that answers, and never the games' door", delegate
        {
            const string set = "Set up server. On this PC", con = "Connect server. Existing RomM server", games = "Transfer games. PC, handheld and server"; Func<string> doors = () => Text("Set up server") + " / " + Text("Connect server") + " / " + Text("Transfer games");
            window.LooksEvery = 0.05; Soon(() => false); Check("no server connected: no door has a tick", doors() == set + " / " + con + " / " + games);
            Shut(); memory.Server = new Server("http://" + Address, GamesFolder.Of(roms), new Whose { Name = "DISKSTATION" }); memory.IsUsed = true; Window0(); window.LooksEvery = 0.05; Check("connected, and it answers: the tick, at that door alone", Soon(() => doors() == set + " / " + con + " Done. / " + games));
            answers = false; Check("it answers no more: the tick goes", Soon(() => doors() == set + " / " + con + " / " + games)); answers = true; Check("it is back: so is the tick", Soon(() => Text("Connect server") == con + " Done."));
            memory.IsUsed = false; bool went = false; for (int i = 0; i < 40; i++) { Application.DoEvents(); window.Refresh0(); went |= Text("Connect server") != con + " Done."; Thread.Sleep(10); } Check("connected and answering, and not the one in use, as after Done in Set up server: the tick stays", !went); memory.IsUsed = true;
            bool here = false; window.ServerHere = () => here; here = true; Check("with a ready server on this PC as well each door has its own, and the games' door none", Soon(() => doors() == set + " Done. / " + con + " Done. / " + games)); here = false; Check("that one stopped: its tick goes, the other stays", Soon(() => doors() == set + " / " + con + " Done. / " + games));
            using (ManualResetEvent holds = new ManualResetEvent(false)) { Shut(); Window0(); window.LooksEvery = 0.05; window.ServerHere = () => { holds.WaitOne(); return true; }; bool early = false; for (int i = 0; i < 40; i++) { Application.DoEvents(); window.Refresh0(); early |= Text("Set up server") != set || Text("Transfer games") != games; Thread.Sleep(10); } Check("while it is not known yet whether this PC's server is ready its door has no tick", !early); holds.Set(); Check("known, both are there", Soon(() => doors() == set + " Done. / " + con + " Done. / " + games)); Press("Connect server"); Title("Server connected"); Press("Back"); Check("back on the first page they still stand", window.Here == Page.Start && Soon(() => doors() == set + " Done. / " + con + " Done. / " + games)); }
            Check("ready means: it answers, is new enough, and has its account", window.Connecting.Ready("http://" + Address)); account = false; Check("without an account it is not ready", !window.Connecting.Ready("http://" + Address)); account = true; version = "5.4.1"; Check("too old it is not ready", !window.Connecting.Ready("http://" + Address)); version = "5.5.2"; answers = false; Check("silent it is not ready", !window.Connecting.Ready("http://" + Address) && !window.Connecting.Answers("http://" + Address));
        });

        Case("Set up server has its tick only where its page would say Server ready: not while handhelds are kept out", delegate
        {
            File.WriteAllText(Path.Combine(home, "romm", "docker-compose.yml"), "services:\n  romm:\n    image: rommapp/romm:5.5.2\n    ports:\n      - \"8080:8080\"\n"); GamesFolder its = GamesFolder.Of(roms); bool shut = false; string asked0 = null;
            window.Connecting.Asks = (address, seconds) => address == "http://localhost:8080/api/heartbeat" && answers ? new Said { Text = Beat(), Address = address } : new Said(); window.Shut = settings => { asked0 = settings; return shut; };
            Check("it answers on this PC, and handhelds get in: ready", window.ReadyHere(its) && asked0 != null && asked0.Contains("8080:8080")); shut = true; Check("handhelds are kept out: not ready, so no tick", !window.ReadyHere(its)); shut = false; answers = false; Check("it does not answer: not ready", !window.ReadyHere(its)); answers = true; Check("no server found: not ready", !window.ReadyHere(null));
            window.LooksEvery = 0.05; shut = false; window.ServerHere = () => window.ReadyHere(its); Check("on the first page: the tick", Soon(() => Text("Set up server") == "Set up server. On this PC Done.")); shut = true; Check("handhelds are kept out: it goes", Soon(() => Text("Set up server") == "Set up server. On this PC")); shut = false; Check("allowed: it is back", Soon(() => Text("Set up server") == "Set up server. On this PC Done."));
        });

        Case("A server on this PC is offered first, and nothing is typed for it", delegate
        {
            MadeUpPc pc = new MadeUpPc { Has = true, There = new Standing { Address = "192.0.2.20:8080", Server = "C:\\RomM", Runs = true, Account = true, Docker = true, Virtualization = true } }; Shut(); Window0(pc); Press("Connect server");
            Check("two cards, this PC's with its folder", Soon(() => Can("This PC")) && Text("under") == null && window.Every().OfType<Card>().Select(p => p.AccessibleName).SequenceEqual(new[] { "This PC. C:\\RomM", "NAS or another PC. Address and games folder" }) && Field0 == null);
            Press("NAS or another PC"); Check("the other way has the two fields", Text("title") == "Connect server" && Field.Text0 == ""); Press("Back"); Check("Back leads to the cards", Can("This PC")); Press("Back"); Check("and out", window.Here == Page.Start);
            Press("Connect server"); Soon(() => Can("This PC")); Press("This PC"); Check("this PC's is ready, with nothing typed", Title("Server ready") && Text("label") == "Address, if PixelRelay asks" && Can("Done") && memory.Server == null);
            Press("Back"); pc.There.Server = null; Press("Connect server"); Check("without one the fields come at once", Soon(() => Field0 != null) && window.Every().OfType<Card>().Count() == 0); Press("Back"); Check("and Back leads out", window.Here == Page.Start);
            pc.There.Server = "C:\\RomM"; memory.Server = new Server("http://" + Address, GamesFolder.Of(roms), new Whose { Name = "DISKSTATION" }); Press("Connect server"); Check("a connected one is still the one", Title("Server connected") && Text("row RomM").StartsWith("RomM. DISKSTATION")); Press("Other server"); Check("and this PC's can take its place", Soon(() => Can("This PC"))); Press("NAS or another PC"); Check("or another, with the old address to begin with", Field.Text0 == Address);
            Press("Back"); Press("Back"); Title("Server connected"); Press("Back"); ManualResetEvent wait = new ManualResetEvent(false); memory.Server = null; window.Connecting.OnThisPc = () => { wait.WaitOne(); return null; }; System.Diagnostics.Stopwatch time = System.Diagnostics.Stopwatch.StartNew(); Press("Connect server"); Check("where it takes long the window lives, and says what it does", time.ElapsedMilliseconds < 1500 && Text("under") == "Existing RomM server" && Can("Back")); Press("Back"); wait.Set(); Thread.Sleep(50); window.Refresh0(); Check("and it can be left", window.Here == Page.Start);
        });

        Case("What does not fit is said in one line, and nothing is connected", delegate
        {
            Press("Connect server"); Type("192.0.2.99:8080"); Check("nothing answers there", Says("address", Not) && !Can("Connect")); account = false; Type(Address); Check("no account", Says("address", "No RomM account \u00B7 Create in RomM") && !Can("Connect")); account = true; version = "5.4.1"; Type(Address); Check("too old", Says("address", "RomM 5.5 or newer required") && !Can("Connect")); version = "5.5.2"; Type(Address); Says("address", Found);
            string movies = Path.Combine(home, "movies"); Directory.CreateDirectory(movies); Browse(movies); Check("no library", Says("folder", "Not a RomM library") && !Can("Connect")); string other = Path.Combine(home, "other", "roms"); Directory.CreateDirectory(Path.Combine(other, "psx")); Browse(other); Check("another server's library", Says("folder", "Library of another server") && !Can("Connect") && Directory.GetDirectories(other).Length == 1);
            System.Security.AccessControl.DirectorySecurity rights = Directory.GetAccessControl(roms); System.Security.AccessControl.FileSystemAccessRule deny = new System.Security.AccessControl.FileSystemAccessRule(WindowsMe, System.Security.AccessControl.FileSystemRights.CreateDirectories, System.Security.AccessControl.AccessControlType.Deny); rights.AddAccessRule(deny); Directory.SetAccessControl(roms, rights);
            try { Browse(roms); Check("no right to write", Says("folder", "No write access") && !Can("Connect")); } finally { rights.RemoveAccessRule(deny); Directory.SetAccessControl(roms, rights); } Check("and nothing is remembered", memory.Server == null); Browse(roms); Soon(() => Can("Connect")); Field.Text0 = "192.0.2.9"; Check("another address typed: it is not connected with the old answer", !Can("Connect"));
        });

        Case("A certificate that nobody vouches for is told apart from no answer", delegate
        {
            using (RSA key = RSA.Create()) using (X509Certificate2 made = new CertificateRequest("CN=localhost", key, HashAlgorithmName.SHA256, RSASignaturePadding.Pkcs1).CreateSelfSigned(DateTimeOffset.Now.AddDays(-1), DateTimeOffset.Now.AddDays(1))) using (X509Certificate2 own = new X509Certificate2(made.Export(X509ContentType.Pfx, "x"), "x"))
            {
                TcpListener one = new TcpListener(IPAddress.Loopback, 0); one.Start(); Thread serve = new Thread(delegate() { try { while (true) using (TcpClient c = one.AcceptTcpClient()) try { using (SslStream s = new SslStream(c.GetStream())) s.AuthenticateAsServer(own, false, SslProtocols.Tls12, false); } catch (IOException) { } catch (AuthenticationException) { } } catch (SocketException) { } }) { IsBackground = true }; serve.Start();
                window.Connecting.Asks = Web.Ask; Press("Connect server"); Type("https://127.0.0.1:" + ((IPEndPoint)one.LocalEndpoint).Port); Check("said, and not gone around", Says("address", "Certificate not trusted") && !Can("Connect")); one.Stop();
            }
        });

        Case("The real way over HTTP: an answer, and one that is no RomM", delegate
        {
            TcpListener one = new TcpListener(IPAddress.Loopback, 0); one.Start(); bool romm = false; 
            // The address is asked by https as well, and whoever asks so drops the connection as soon as the answer is no TLS. One that breaks ends alone: the next is answered all the same, and each answer goes out in one piece.
            Thread serve = new Thread(delegate() { try { while (true) using (TcpClient c = one.AcceptTcpClient()) try { NetworkStream s = c.GetStream(); byte[] into = new byte[4096]; s.Read(into, 0, into.Length); byte[] body = Encoding.UTF8.GetBytes(romm ? Beat() : "<html>router</html>"); byte[] all = Encoding.ASCII.GetBytes("HTTP/1.1 200 OK\r\nContent-Length: " + body.Length + "\r\nConnection: close\r\n\r\n").Concat(body).ToArray(); s.Write(all, 0, all.Length); } catch (IOException) { } } catch (SocketException) { } }) { IsBackground = true }; serve.Start();
            window.Connecting.Asks = Web.Ask; window.Connecting.WhoseIs = Whose.Of; string at = "localhost:" + ((IPEndPoint)one.LocalEndpoint).Port; Press("Connect server"); Type(at); Check("something else answers", Says("address", Not)); romm = true; Type(at); Check("RomM does", Says("address", Found)); Browse(roms); Soon(() => Can("Connect")); Press("Connect");
            Check("one on this PC is called so, with an address that a handheld can use", Title("Server connected") && Text("row RomM") == "RomM. This PC \u00B7 192.0.2.20:" + at.Substring(10) + " Connected" && helper.Folder != null); one.Stop();
        });

        Case("The connected server does not answer: that is said for each, and nobody waits in a dead window", delegate
        {
            memory.Server = new Server("http://" + Address, GamesFolder.Of(roms), new Whose { Name = "DISKSTATION" }); sleeps = new ManualResetEvent(false); System.Diagnostics.Stopwatch time = System.Diagnostics.Stopwatch.StartNew(); Press("Connect server"); for (int i = 0; i < 50; i++) { Application.DoEvents(); window.Refresh0(); } Check("while it is looked for the window lives: " + time.ElapsedMilliseconds + " ms", time.ElapsedMilliseconds < 1500 && Text("row Looking for server").EndsWith("At work.") && Can("Back"));
            answers = false; sleeps.Set(); Check("the address does not answer, the folder does", Title("Server not reached") && Text("under") == "RomM on DISKSTATION" && Text("row Address") == "Address. " + Address + " \u00B7 Not reached" && Text("row Games folder").EndsWith(" \u00B7 Reached Done.")); Press("Try again"); Title("Server not reached"); answers = true; Press("Try again"); Check("once it does, it goes on, with nothing typed", Title("Server connected"));
        });

        Case("An older RomM is told before a game is chosen, on every way to the games", delegate
        {
            const string TooOld = "RomM 5.5 or newer required"; Action found = delegate { desk.Server = new Server("http://" + Address, GamesFolder.Of(roms), new Whose { ThisPc = true }); }; Func<string, bool> told = way => Title(TooOld) && Text("under") == "RomM 5.4.1 found" && window.Part("Add to server") == null && window.Here != Page.Games;
            version = "5.4.1"; found(); Press("Transfer games"); Check("a server that was found by its folder", told("")); Press("RomM guide"); Check("RomM's guide is one press away", opened == "https://docs.romm.app/latest/install/"); Press("Open folder"); Check("and so is the server's folder", opened == Path.GetDirectoryName(Path.GetDirectoryName(roms)));
            Press("Try again"); Check("still the old one", told("")); version = "5.5.2"; Press("Try again"); Check("updated, it goes on to the games", Soon(() => window.Here == Page.Games && Can("Add to server"))); int had = asked.Count; Press("Back"); Press("Transfer games"); Check("and is not asked again", window.Here == Page.Games && asked.Count == had);
            Shut(); Window0(); Press("Transfer games"); version = "5.4.1"; found(); Check("one that is found meanwhile", Soon(() => Can("Add to server"))); Press("Add to server"); Check("is asked as well", told("")); version = "5.5.2"; Press("Try again"); Check("and then the way that was pressed goes on", Soon(() => window.Here == Page.Source));
            Shut(); Window0(); version = "5.4.1"; found(); Press("Transfer games"); told(""); Press("Back"); Check("Back leads out", window.Here == Page.Start);
            Shut(); Window0(); answers = false; found(); Press("Transfer games"); Check("one that is stopped takes games all the same, as before", Soon(() => window.Here == Page.Games)); answers = true;
            Shut(); memory.Server = new Server("http://" + Address, GamesFolder.Of(roms), new Whose { Name = "DISKSTATION" }); Window0(); Press("Transfer games"); Check("a connected one", told("")); Press("Back"); Press("Connect server"); Check("also by Connect server", told("")); version = "5.5.2"; Press("Try again"); Check("updated, it is ready", Title("Server connected"));
        });

        System.Console.WriteLine(); System.Console.WriteLine(passed + " passed, " + failed + " failed"); return failed;
    }
    static System.Security.Principal.SecurityIdentifier WindowsMe { get { return System.Security.Principal.WindowsIdentity.GetCurrent().User; } }
}
