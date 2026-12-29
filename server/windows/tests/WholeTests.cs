// Tests for setting up the server, the whole way: a person's presses on the window's own pages, the program's real part for the
// PC behind them, and under it a made-up machine (PcTests.cs), which does nothing.
// Run them with Run-Helper-Tests.ps1. The window stands beside every display, and nothing on this PC is changed.
using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Linq;
using System.Threading;
using System.Windows.Forms;
using PixelRelayHelper;

static class WholeTests
{
    static string work; static int passed, failed, cases; static MadeUpMachine m; static Desk desk; static Helper helper; static PixelRelayHelper.Window window; static string choose; static string last; static readonly List<string> way = new List<string>();
    const string Folder = "Server location", Next = "Installation steps", Found = "Existing server found", Old = "Previous server data found", Account = "Create account", Ready = "Server ready", Fresh = "Install new server";

    static void Check(string what, bool ok)
    {
        if (ok) passed++; else { failed++; foreach (string one in way) System.Console.WriteLine("        " + one.Replace(work, "~")); System.Console.WriteLine("        on the PC: " + m.All); } way.Clear();
        System.Console.WriteLine((ok ? "  ok    " : "  FAIL  ") + what);
    }
    static string Text(string part) { Drawn one = window.Part(part); return one == null ? null : one.AccessibleName; }
    static bool Can(string name) { Pressed one = window.Part(name) as Pressed; return one != null && one.Enabled; }
    static bool Soon(Func<bool> so) { for (int i = 0; i < 500; i++) { Application.DoEvents(); if (window.IsDisposed) return so(); window.Refresh0(); string t = Text("title"); if (t != last) way.Add("page  " + (last = t) + ", " + Text("under")); if (so()) return true; Thread.Sleep(10); } way.Add("not so on " + last + ", " + Text("under")); return false; }
    static void Press(string name) { Pressed one = window.Part(name) as Pressed; if (one == null || !one.Enabled) { way.Add("nothing to press: " + name + " on " + Text("title")); return; } way.Add("press " + name); one.Press(); if (!window.IsDisposed) window.Refresh0(); }
    static bool Title(string title) { return Soon(() => Text("title") == title); }
    static void Open() { Press("Set up server"); Soon(() => window.Setting.Here != At.Looking); }
    static void Change(string folder) { choose = folder; Press("Change"); Soon(() => Text("field") == folder); }
    static bool Address(string is0) { return Text("field") == is0; }

    static void Case(string name, Action with, Action body)
    {
        System.Console.WriteLine(); System.Console.WriteLine(name); New(); if (with != null) with(); Window0();
        try { body(); } catch (Exception error) { Check("ran to its end: " + error, false); }
        Shut();
    }
    /// <summary>A PC on which everything is there but a server, with Docker closed.</summary>
    static void New() { m = new MadeUpMachine(Path.Combine(work, (++cases).ToString())); m.Desktop = true; m.OnStart = Started; }
    static void Window0()
    {
        last = null; way.Clear(); choose = null; desk = new Desk(null); helper = new Helper(); window = new PixelRelayHelper.Window(desk, helper, new PcSetup(m), false) { Quiet = true, StartPosition = FormStartPosition.Manual, Location = new Point(-5000, 0), ShowInTaskbar = false, Folders = (title, several) => choose == null ? new string[0] : new[] { choose }, Says = delegate { }, Opens = delegate { }, Listens = () => false };
        window.Setting.Every = 20; window.Setting.Leaves0 = 100; window.Show();
    }
    static void Shut() { window.Setting.Dispose(); window.Dispose(); desk.Dispose(); helper.Dispose(); }

    // ---- servers ----

    const string Beat = "{\"SYSTEM\":{\"VERSION\":\"5.5.2\",\"SHOW_SETUP_WIZARD\":false}}", NoAccount = "{\"SYSTEM\":{\"VERSION\":\"5.5.2\",\"SHOW_SETUP_WIZARD\":true}}";
    static void Answers(int port, string what) { m.Pages["http://localhost:" + port + "/api/heartbeat"] = what; }
    static string In(string name) { return Path.Combine(m.Is.WindowsDrive, name); }
    static void Boxed(string name, string file) { m.Boxes.Add(name + "\trommapp/romm:5.5.2\texited\t" + file + "\t" + name); }
    /// <summary>A server that somebody made without this program. Docker knows it, whether it is open or not.</summary>
    static string ByHand(string folder, string port) { string at = Path.Combine(folder, "compose.yml"); Directory.CreateDirectory(folder); File.WriteAllText(at, "services:\n  db:\n    image: mariadb:11\n    container_name: base\n  romm:\n    image: \"rommapp/romm:5.4\"\n    container_name: games\n    ports:\n      - " + port + "\n"); Boxed("games", at); return at; }
    /// <summary>One this program made, in a folder, for the folder its file names.</summary>
    static string Ours(string folder, string says, bool handhelds) { string at = Path.Combine(folder, "docker-compose.yml"); foreach (string sub in new[] { "library\\roms", "assets", "config" }) Directory.CreateDirectory(Path.Combine(folder, sub)); File.WriteAllText(at, ServerFile.New(says, "pixelrelay-romm", 8080, "5.5.2", handhelds)); Boxed("pixelrelay-romm", Path.Combine(says, "docker-compose.yml")); m.Volumes = "pixelrelay-romm_mysql_data\n"; return at; }
    static string[] Files { get { return Directory.Exists(m.Is.WindowsDrive) ? Directory.GetFiles(m.Is.WindowsDrive, "*compose.yml", SearchOption.AllDirectories) : new string[0]; } }
    /// <summary>The server that was started answers where its file says, a new one without an account.</summary>
    static void Started() { string did = m.Did.Last(); foreach (string file in Files) if (did.Contains("\"" + m.Short(file) + "\"")) { int port = ServerFile.In(Path.GetDirectoryName(file)).Port; if (!m.Pages.ContainsKey("http://localhost:" + port + "/api/heartbeat")) Answers(port, did.EndsWith(" start") ? Beat : NoAccount); } }
    static bool Rule { get { return m.All.Contains("rule="); } }

    [STAThread]
    static int Main(string[] options)
    {
        work = Path.GetFullPath(options[0]); Style.Scale = 1;

        // ---- nothing new beside what is there, without being asked for ----

        foreach (bool alone in new[] { false, true })
            Case(alone ? "A server Docker has and has not started is not missed either" : "Docker closed: a server in a folder of the player's own is not missed", delegate { ByHand(In("Servers\\Games"), "8080:8080"); if (!alone) m.OnWait = delegate { m.Ports.Add(8080); Answers(8080, Beat); }; }, delegate
            {
                string before = File.ReadAllText(Files[0]); Open(); Check("it cannot be seen yet", Title(Folder)); Press("Next"); Press("Install"); Check("once Docker is up the player is asked, with nothing written and no rule made", Title(Found) && Files.Length == 1 && m.All == "Docker desktop start --detach" && window.Setting.Show().Bits[0].Under.StartsWith(In("Servers\\Games")));
                Press("Use existing server"); Check("the one that is there", Title(Next) && Text("under") == (alone ? "Server stopped" : "Server running")); Press(alone ? "Start" : "Next"); Check("is opened, and it is the only one", Title(Ready) && Files.Length == 1 && File.ReadAllText(Files[0]) == before && !m.All.Contains(" pull"));
            });

        Case("A new server beside one that is there is the player's own choice, and is asked for once", delegate { ByHand(In("Servers\\Games"), "8080:8080"); }, delegate
        {
            Open(); Press("Next"); Press("Install"); Title(Found); Press(Fresh); Check("chosen", Title(Next) && Can("Install") && Files.Length == 1); Press("Install"); Check("it is made", Title(Account) && Files.Length == 2); Check("with a port of its own, and the rule for that one alone: " + m.All, ServerFile.In(m.RomM).Port == 3000 && m.Did.Count(d => d.StartsWith("rights")) == 1 && m.Did.Contains("rights: rule=3000"));
        });

        Case("What was asked is not gone on with by itself", delegate { ByHand(In("Servers\\Games"), "8080:8080"); }, delegate
        {
            Open(); Press("Next"); Press("Install"); Title(Found); Shut(); m.Did.Clear(); Window0(); Open(); Check("opened again, it is shown", Text("title") == Next && Text("under") == "Server stopped" || Text("title") == Folder); Thread.Sleep(100); Check("and nothing begins", m.Did.Count == 0 && Files.Length == 1);
        });

        Case("A server that came up while the PC restarted is asked about, and not passed over", delegate { ByHand(In("Servers\\Games"), "8080:8080"); m.Opened = m.Up = true; new PcSetup(m).Remembered = new Kept { Folder = m.RomM, Agreed = true, Begun = true }; }, delegate
        {
            Open(); Check("asked before it goes on", Title(Found) && m.Did.Count == 0);
        });

        foreach (bool open in new[] { true, false })
        {
            string at = null;
            Case("The server's folder was moved, and Docker is " + (open ? "open" : "closed"), delegate { at = Ours(In("Games\\RomM"), m.RomM, true); new PcSetup(m).Remembered = new Kept { Folder = m.RomM, Port = 8080, Agreed = true, Beside = "data" }; m.StartWithWindows(m.RomM); m.Did.Clear(); if (open) m.Opened = m.Up = true; }, delegate
            {
                Open(); Press("Next"); if (!open) Press("Install"); Check("its data is seen, and nothing is made yet", Title(Old) && Files.Length == 1 && !Rule); Check("the folder can be shown", Can(Fresh) && Can("Existing server"));
                choose = In("Nothing here"); Press("Existing server"); Check("one with no server in it is a new place", Title(Folder) && Text("hint").StartsWith("New folder")); Press("Next"); Title(Old); choose = In("Games\\RomM"); Press("Existing server"); Check("the right one is the server", Title(Next) && Text("under") == "Server stopped"); Press("Start");
                Check("it is started where it is now, under its own name, and no second one is made", (Title(Ready) || Title(Account)) && Files.Length == 1 && m.All.Contains("-p pixelrelay-romm -f") && File.ReadAllText(at).Contains(In("Games\\RomM").Replace('\\', '/') + "/library:"));
            });
        }

        Case("A server made by hand whose file is gone is old data too", delegate { m.Opened = m.Up = true; Boxed("games", In("Gone\\compose.yml")); }, delegate { Open(); Press("Next"); Check("asked", Title(Old)); Press(Fresh); Press("Install"); Check("a new one is the player's choice", Title(Account) && Files.Length == 1); });

        Case("With nothing there nothing is asked, and Windows is asked once", null, delegate { Open(); Press("Next"); Press("Install"); Check("the server is made: " + m.All, Title(Account) && ServerFile.In(m.RomM).Port == 8080 && m.Did.Count(d => d.StartsWith("rights")) == 1); });

        // ---- who can reach a server ----

        foreach (bool ours in new[] { true, false })
        {
            string file = null; Action put = delegate { file = ours ? Ours(In("Servers\\RomM"), In("Servers\\RomM"), false) : ByHand(In("Servers\\RomM"), "127.0.0.1:8080:8080"); };
            Case("A server for this PC alone, picked with Change, stays so" + (ours ? "" : ", also one made by hand"), put, delegate
            {
                string before = File.ReadAllText(file); Open(); Change(In("Servers\\RomM")); Press("Next"); Check("it is one that is there and stopped, not one to be installed", Title(Next) && Text("under") == "Server stopped" && Can("Start") && !Can("Install"));
                Press("Options"); Check(ours ? "its access is shown as it is" : "of one made by hand it is not to be chosen", ours ? !window.Setting.Show().Bits.Single(b => b.Text == "Handheld access").On.Value : window.Setting.Show().Bits.All(b => b.Text != "Handheld access")); Press("Back"); Press("Start");
                Check("started, its address is the one on this PC", Title(Ready) && Text("under") == "Access: this PC only" && Address("localhost:8080")); Check("its file is as it was, and no rule was made", File.ReadAllText(file) == before && !Rule);
            });
        }

        Case("A server for this PC alone is opened when the player turns the switch on", delegate { Ours(In("Servers\\RomM"), In("Servers\\RomM"), false); }, delegate
        {
            Open(); Change(In("Servers\\RomM")); Press("Next"); Press("Options"); Press("Handheld access"); Press("Back"); Press("Start"); Soon(() => window.Setting.Here == At.Ready || window.Setting.Here == At.Account); Check("its file lets them in, and the rule is made", !ServerFile.In(In("Servers\\RomM")).OnlyHere && Rule && Files.Length == 1);
        });

        Case("A server that handhelds reach, picked beside a closed one, keeps its access too", delegate { m.Opened = m.Up = true; Ours(m.RomM, m.RomM, false); ByHand(In("Servers\\Games"), "3000:8080"); m.Wall.Rules.Add(new Rule { Ports = "3000", Allows = true, Networks = 2 }); }, delegate
        {
            Open(); Press("Back"); Change(In("Servers\\Games")); Press("Next"); Press("Start"); Check("ready, with the address for handhelds", Title(Ready) && Address("192.0.2.20:3000"));
        });

        Case("A new server beside a closed one begins with the usual access", delegate { m.Opened = m.Up = true; Ours(m.RomM, m.RomM, false); }, delegate
        {
            Open(); Press("Back"); choose = In("New"); Press("Change"); Soon(() => (Text("field") ?? "").StartsWith(In("New"))); Press("Next"); Title(Found); Press(Fresh); Press("Options"); Check("on", Title("Options") && window.Setting.Show().Bits.Single(b => b.Text == "Handheld access").On.Value);
            Press("Back"); Press("Back"); Press("Next"); Press("Use existing server"); Press("Options"); Check("and the closed one, chosen after all, is still closed", !window.Setting.Show().Bits.Single(b => b.Text == "Handheld access").On.Value);
        });

        System.Console.WriteLine(); System.Console.WriteLine(passed + " passed, " + failed + " failed"); return failed;
    }
}
