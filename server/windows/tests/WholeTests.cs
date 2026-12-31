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
    const string Folder = "Server location", Next = "Installation steps", Found = "Existing server found", Old = "Previous server data found", Account = "Create RomM account", Stopped = "Server stopped", Ready = "Server ready", Fresh = "Install new server", Permission = "Permission required";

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
    /// <summary>Whether something stays so for a while: what is made beside the window would have come by then.</summary>
    static bool Stays(Func<bool> so) { for (int i = 0; i < 40; i++) { Application.DoEvents(); if (!so()) return false; Thread.Sleep(10); } return true; }
    static bool Is(At at) { return Soon(() => window.Setting.Here == at); }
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
    static void New() { m = new MadeUpMachine(Path.Combine(work, (++cases).ToString())); m.Desktop = true; m.OnStart = Started; hands = new MadeUpHands(); Yes = new ManualResetEvent(false); Over = new ManualResetEvent(false); Begun = new ManualResetEvent(false); More = new ManualResetEvent(false); }
    static void Window0()
    {
        last = null; way.Clear(); choose = null; desk = new Desk(null); helper = new Helper(); window = new PixelRelayHelper.Window(desk, helper, new PcSetup(m), false) { Quiet = true, StartPosition = FormStartPosition.Manual, Location = new Point(-5000, 0), ShowInTaskbar = false, Folders = (title, several, begins) => choose == null ? new string[0] : new[] { choose }, Says = delegate { }, Opens = delegate { }, Listens = () => false };
        window.Setting.Every = 20; window.Setting.Lingers = 0; window.Setting.Leaves0 = 100; window.Show();
    }
    static void Shut() { Yes.Set(); More.Set(); window.Setting.Dispose(); window.Dispose(); desk.Dispose(); helper.Dispose(); }

    static void Install() { Open(); if (Text("title") == Folder) Press("Next"); if (Can("Accept Docker terms") && !Can("Install")) Press("Accept Docker terms"); Press("Install"); }

    // ---- Windows' question ----

    /// <summary>The player's answer, and the end of the part with administrator rights. What that did is in hands.</summary>
    static ManualResetEvent Yes, Over, Begun, More; static MadeUpHands hands;
    /// <summary>Nothing of what Docker needs is there.</summary>
    static void Bare() { m.Desktop = false; m.Winget = "winget"; m.Is.Features = false; m.Is.Wsl = null; m.Is.Virtualizes = false; }
    /// <summary>Windows waits for the player. After Yes the program's own part with administrator rights runs, beside the program as it does on a PC.</summary>
    static void Asks(Action then = null)
    {
        MadeUpMachine pc = m; MadeUpHands does = hands; ManualResetEvent yes = Yes, over = Over; Thread it = null; int code = 0;
        pc.OnAsk = delegate(string words) { yes.WaitOne(); it = new Thread(delegate() { code = Rights.Run(words.Split(' '), does, Wanted.Still); over.Set(); }) { IsBackground = true }; it.Start(); };
        pc.OnRights = delegate { it.Join(); pc.Ends = code; if (then != null) then(); };
    }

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
                Press("Use existing server"); Check("the one that is there", Is(alone ? At.Stopped : At.Ready)); if (alone) Press("Start server"); Check("is opened, and it is the only one", Is(At.Ready) && Files.Length == 1 && File.ReadAllText(Files[0]) == before && !m.All.Contains(" pull"));
            });

        Case("A new server beside one that is there is the player's own choice, and is asked for once", delegate { ByHand(In("Servers\\Games"), "8080:8080"); }, delegate
        {
            Open(); Press("Next"); Press("Install"); Title(Found); Press(Fresh); Check("chosen", Title(Next) && Can("Install") && Files.Length == 1); Press("Install"); Check("it is made", Title(Account) && Files.Length == 2); Check("with a port of its own, and the rule for that one alone: " + m.All, ServerFile.In(m.RomM).Port == 3000 && m.Did.Count(d => d.StartsWith("rights")) == 1 && m.Did.Contains("rights: rule=3000"));
        });

        Case("What was asked is not gone on with by itself", delegate { ByHand(In("Servers\\Games"), "8080:8080"); }, delegate
        {
            Open(); Press("Next"); Press("Install"); Title(Found); Shut(); m.Did.Clear(); Window0(); Open(); Check("opened again, it is shown", Text("title") == Stopped || Text("title") == Folder); Thread.Sleep(100); Check("and nothing begins", m.Did.Count == 0 && Files.Length == 1);
        });

        Case("What an earlier version of the program wrote down before a restart is gone on with, on page one and then on page two", delegate
        {
            // The file as that version wrote it, name by name.
            Bare(); m.Is.Features = true; m.Is.Wsl = new Version(2, 6, 0); m.Is.Virtualizes = true; string file = Path.Combine(m.Own, "PixelRelay", "setup.json"); Directory.CreateDirectory(Path.GetDirectoryName(file));
            File.WriteAllText(file, "{\"Folder\":\"" + m.RomM.Replace("\\", "\\\\") + "\",\"StartWithWindows\":true,\"Handhelds\":true,\"Agreed\":true,\"Begun\":true,\"SawBios\":false,\"OwnDocker\":false,\"Beside\":null,\"Port\":0,\"StartedThen\":1}"); m.Wall.Rules.Add(new Rule { Ports = "8080", Allows = true, Networks = 2 });
        }, delegate
        {
            window.Setting.Lingers = 300; List<string> pages = new List<string>(); Press("Set up server"); Soon(() => { string now = Text("title") + " | " + string.Join(" / ", window.Every().OfType<Step>().Select(r => r.AccessibleName).ToArray()); if (pages.Count == 0 || pages[pages.Count - 1] != now) pages.Add(now); return Text("title") == Account; }); foreach (string one in pages) System.Console.WriteLine("        " + one);
            int docker = pages.IndexOf("Installing server | Virtualization. Enabled Done. / Docker. Installed Done."), romm = pages.FindIndex(p => p.StartsWith("Installing server | RomM. Installed Done.")); Check("one press, and it goes on by itself: Docker, then RomM, then the account", docker >= 0 && romm > docker && Text("title") == Account); Check("Windows is not asked again, and the folder is the one from before", !m.All.Contains("rights:") && m.All.Contains("winget") | m.All.Contains("Winget") && File.Exists(Path.Combine(m.RomM, "docker-compose.yml")));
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
                Open(); Press("Next"); if (!open) Press("Install"); Check("its data is seen, and nothing is made yet", Title(Old) && Files.Length == 1 && !Rule); Check("the folder can be shown", Can(Fresh) && Can("Use existing server"));
                choose = In("Nothing here"); Press("Use existing server"); Check("one with no server in it is a new place", Title(Folder) && Text("hint").StartsWith("New folder")); Press("Next"); Title(Old); choose = In("Games\\RomM"); Press("Use existing server"); Check("the right one is the server", Title(Stopped)); Press("Start server");
                Check("it is started where it is now, under its own name, and no second one is made", (Is(At.Ready) || Title(Account)) && Files.Length == 1 && m.All.Contains("-p pixelrelay-romm -f") && File.ReadAllText(at).Contains(In("Games\\RomM").Replace('\\', '/') + "/library:"));
            });
        }

        Case("A server made by hand whose file is gone is old data too", delegate { m.Opened = m.Up = true; Boxed("games", In("Gone\\compose.yml")); }, delegate { Open(); Press("Next"); Check("asked", Title(Old)); Press(Fresh); Press("Install"); Check("a new one is the player's choice", Title(Account) && Files.Length == 1); });

        Case("With nothing there nothing is asked, and Windows is asked once", null, delegate { Open(); Press("Next"); Press("Install"); Check("the server is made: " + m.All, Title(Account) && ServerFile.In(m.RomM).Port == 8080 && m.Did.Count(d => d.StartsWith("rights")) == 1); });

        // ---- Windows' question, and what is not wanted any more ----

        foreach (string how in new[] { "Cancel", "Stop", "the program closed" })
            Case("After " + how + " a Yes in Windows' question changes nothing", delegate { Bare(); Asks(); }, delegate
            {
                Install(); Check("Windows asks", Title(Permission)); if (how == "Cancel") { Press("Cancel"); Check("Cancel leads back", Title(Next)); } else { window.Close(); Check("it asks", Title("Stop installation?")); if (how == "Stop") { Press("Continue"); Check("Continue waits on", Title(Permission)); window.Close(); Title("Stop installation?"); } Press("Stop"); }
                Yes.Set(); Check("nothing was changed: " + hands.All, Over.WaitOne(5000) && hands.Did.Count == 0); Check("nothing else was begun", Soon(() => m.All == "rights: features wsl rule=8080")); if (how != "Cancel") return;
                Soon(() => !window.Setting.Show().Bits.Any(b => b.Mark == Mark.Works)); Check("the page says how it is", Text("under") == "Administrator permission required" && Can("Install") && Files.Length == 0);
                Shut(); m.Did.Clear(); Window0(); Open(); Thread.Sleep(100); Check("the next time nothing begins by itself", Title(Folder) && m.Did.Count == 0);
                Yes.Reset(); Over.Reset(); Install(); Title(Permission); Yes.Set(); Check("Install asks anew, and that Yes counts", Over.WaitOne(5000) && hands.All == "VirtualMachinePlatform Microsoft-Windows-Subsystem-Linux wsl rule:8080");
            });

        Case("Install again while Windows still asks: the old question is never used with other choices", delegate { m.Is.Wsl = null; Asks(delegate { if (hands.Did.Contains("wsl")) m.Is.Wsl = new Version(2, 6, 0); }); }, delegate
        {
            Install(); Title(Permission); Press("Cancel"); Press("Options"); Press("Handheld access"); Press("Back"); Press("Install"); Check("it waits", Title(Permission) && m.Asks.Count == 1); Yes.Set(); Check("then Windows is asked for what is wanted now: " + m.All, Soon(() => window.Setting.Here == At.Account) && m.All.StartsWith("rights: wsl rule=8080 | rights: wsl | "));
            Check("and only that is done: " + hands.All, hands.All == "wsl" && ServerFile.In(m.RomM).OnlyHere);
        });

        Case("Stop while the administrator part is at work: what it has begun it ends, and it does no more", delegate { Bare(); Asks(); hands.OnDo = what => { if (what == "VirtualMachinePlatform") { Begun.Set(); More.WaitOne(5000); } }; }, delegate
        {
            Yes.Set(); Install(); Soon(() => Begun.WaitOne(0) && window.Setting.Here == At.Building); Press("Cancel"); Title("Stop installation?"); Press("Stop"); Check("that is said", Title(Next) && Text("row Virtualization").Contains("Finishing in Windows")); More.Set(); Check("one part, and no more: " + hands.All, Over.WaitOne(5000) && hands.All == "VirtualMachinePlatform");
            Soon(() => !window.Setting.Show().Bits.Any(b => b.Mark == Mark.Works)); hands.OnDo = delegate { }; hands.Did.Clear(); Press("Install"); Check("Install goes on with a new question, and with all that is missing", Soon(() => m.Asks.Count == 2 && hands.Did.Count == 4));
        });

        Case("No in a question that was taken back is a No", delegate { Bare(); m.OnAsk = delegate { Yes.WaitOne(); m.Rights0 = Answer.Refused; }; }, delegate { Install(); Title(Permission); Press("Cancel"); Press("Install"); Title(Permission); Yes.Set(); Check("said as one", Title("Permission denied") && Text("under") == "No changes made" && m.Asks.Count == 1); });

        // ---- a restart ----

        Case("Docker does not start: what a restart does is said first, and it waits for its own press", delegate { m.UpAfter = 0; m.Wall.Rules.Add(new Rule { Ports = "8080", Allows = true, Networks = 2 }); Directory.CreateDirectory(Path.Combine(m.Own, "..\\Roaming\\Docker")); File.WriteAllText(Path.Combine(m.Own, "..\\Roaming\\Docker\\settings-store.json"), "{\"LicenseTermsVersion\": 2}"); }, delegate
        {
            Install(); Check("it did not start", Title("Docker start failed")); Press("Restart now"); Check("first what it does", Title("Restart required") && window.Setting.Show().Bits.Any(b => b.Text == "Save open work")); Thread.Sleep(150); Check("nothing yet", !m.Did.Contains("restart")); Press("Restart now"); Check("then it restarts", Soon(() => m.Did.Contains("restart")));
        });

        // ---- who can reach a server ----

        foreach (bool ours in new[] { true, false })
        {
            string file = null; Action put = delegate { file = ours ? Ours(In("Servers\\RomM"), In("Servers\\RomM"), false) : ByHand(In("Servers\\RomM"), "127.0.0.1:8080:8080"); };
            Case("A server for this PC alone, picked with Change, stays so" + (ours ? "" : ", also one made by hand"), put, delegate
            {
                string before = File.ReadAllText(file); Open(); Change(In("Servers\\RomM")); Press("Next"); Check("it is one that is there and stopped, not one to be installed", Title(Stopped) && Can("Start server"));
                Press("Options"); Check(ours ? "its access is shown as it is" : "of one made by hand it is not to be chosen", ours ? !window.Setting.Show().Bits.Single(b => b.Text == "Handheld access").On.Value : window.Setting.Show().Bits.All(b => b.Text != "Handheld access")); Press("Back"); Press("Start server");
                Check("started, its address is the one on this PC", Title(Ready) && Text("under") == "Access: this PC only" && Address("localhost:8080")); Check("its file is as it was, and no rule was made", File.ReadAllText(file) == before && !Rule);
            });
        }

        Case("A server for this PC alone is opened when the player turns the switch on", delegate { Ours(In("Servers\\RomM"), In("Servers\\RomM"), false); }, delegate
        {
            Open(); Change(In("Servers\\RomM")); Press("Next"); Press("Options"); Press("Handheld access"); Press("Back"); Press("Start server"); Soon(() => window.Setting.Here == At.Ready || window.Setting.Here == At.Account); Check("its file lets them in, and the rule is made", !ServerFile.In(In("Servers\\RomM")).OnlyHere && Rule && Files.Length == 1);
        });

        Case("A new server beside a closed one begins with the usual access", delegate { Ours(In("Servers\\RomM"), In("Servers\\RomM"), false); }, delegate
        {
            Open(); Press("Next"); Press("Install"); Title(Found); Press(Fresh); Press("Options"); Check("on", Title("Options") && window.Setting.Show().Bits.Single(b => b.Text == "Handheld access").On.Value);
            Press("Back"); Press("Back"); Press("Next"); Press("Use existing server"); Check("the closed one, chosen after all", Title(Stopped)); Press("Options"); Check("is still closed", !window.Setting.Show().Bits.Single(b => b.Text == "Handheld access").On.Value);
        });

        Case("A server that runs is opened to handhelds from its own page, and closed again", delegate { m.Opened = m.Up = true; Ours(m.RomM, m.RomM, false); Answers(8080, Beat); }, delegate
        {
            Open(); Check("for this PC alone", Title(Ready) && Text("under") == "Access: this PC only" && m.All == ""); Press("Options"); Press("Handheld access"); Press("Back"); Check("its file lets them in, it is started anew, and the rule is made: " + m.All, Soon(() => window.Setting.Here == At.Ready && Rule) && !ServerFile.In(m.RomM).OnlyHere && m.All.Contains(" up -d") && !m.All.Contains(" pull") && Files.Length == 1);
        });

        // ---- a RomM the app cannot use ----

        // ---- the way back to it ----

        const string Link = "[InternetShortcut]\r\nURL=http://localhost:8080\r\n"; Action drops = delegate { File.Delete(Path.Combine(m.DesktopFolder, "RomM.url")); };
        Case("A server that was set up has a shortcut on the Desktop that opens it, and one that was deleted comes back only with a new server", delegate { m.Wall.Rules.Add(new Rule { Ports = "8080", Allows = true, Networks = 2 }); }, delegate
        {
            Install(); Check("not before there is an account", Title(Account) && m.Link == null); Answers(8080, Beat); Check("ready, with its shortcut: " + m.Link, Title(Ready) && m.Link == Link); Check("and nothing else on the Desktop", Directory.GetFileSystemEntries(m.DesktopFolder).Length == 1);
            drops(); Shut(); Window0(); Open(); Check("deleted, it does not come back", Title(Ready) && Stays(() => m.Link == null));
            Shut(); Directory.Delete(m.RomM, true); m.Boxes.Clear(); m.Pages.Clear(); m.Started = null; m.Volumes = ""; Window0(); Install(); Title(Account); Answers(8080, Beat); Check("the server is set up anew, and so is its shortcut: " + m.Link, Title(Ready) && m.Link == Link);
        });
        foreach (string path in new[] { "Set up server", "This PC", "started here" })
            Case("A server that was there before gets its shortcut as well: " + path, delegate { ByHand(In("Servers\\Games"), "8080:8080"); m.Opened = m.Up = true; m.Wall.Rules.Add(new Rule { Ports = "8080", Allows = true, Networks = 2 }); if (path == "started here") m.OnStart = delegate { Answers(8080, Beat); }; else { m.Boxes[0] = m.Boxes[0].Replace("exited", "running"); Answers(8080, Beat); } }, delegate
            {
                if (path == "This PC") { Press("Connect server"); Soon(() => Can("This PC")); Press("This PC"); } else Open(); if (path == "started here") { Check("not while it is stopped", Title(Stopped) && m.Link == null); Press("Start server"); }
                Check("ready, with its shortcut", Title(Ready) && Soon(() => m.Link == Link)); drops(); Press("Back"); Open(); Check("deleted, it does not come back", Title(Ready) && Stays(() => m.Link == null));
            });
        foreach (string path in new[] { "there before", "set up now" })
            Case("A Desktop that answers slowly does not hold the window: a server " + path, delegate { m.Slow = 2500; m.Wall.Rules.Add(new Rule { Ports = "8080", Allows = true, Networks = 2 }); if (path == "set up now") return; ByHand(In("Servers\\Games"), "8080:8080"); m.Opened = m.Up = true; m.Boxes[0] = m.Boxes[0].Replace("exited", "running"); Answers(8080, Beat); }, delegate
            {
                System.Diagnostics.Stopwatch one = new System.Diagnostics.Stopwatch(); long longest = 0; if (path == "set up now") { Install(); Title(Account); Answers(8080, Beat); } else { one.Start(); Press("Set up server"); longest = one.ElapsedMilliseconds; }
                for (DateTime until = DateTime.UtcNow.AddSeconds(12); DateTime.UtcNow < until && !(Text("title") == Ready && m.Link != null);) { Application.DoEvents(); one.Restart(); window.Refresh0(); longest = Math.Max(longest, one.ElapsedMilliseconds); Thread.Sleep(10); }
                Check("ready, with its shortcut", Text("title") == Ready && m.Link == Link); Check("the window stood still for no longer than " + longest + " ms", longest < 1000);
            });
        Case("Done on Server ready leads to the first page, and the games go to the server that was set up", delegate { m.Wall.Rules.Add(new Rule { Ports = "8080", Allows = true, Networks = 2 }); }, delegate
        {
            Install(); Title(Account); Answers(8080, Beat); Check("ready, with Done in the place of Transfer games", Title(Ready) && Can("Done") && window.Part("Transfer games") == null); Press("Done"); Check("the first page", window.Here == Page.Start && Text("title") == "PixelRelay Helper");
            Press("Transfer games"); Check("the games' page knows the server", Soon(() => window.Here == Page.Games) && Can("Add to server") && Can("Sync with handheld") && desk.Server != null && desk.Server.Root.StartsWith(m.RomM, StringComparison.OrdinalIgnoreCase));
        });
        Case("At the start with Windows no shortcut is made", delegate { ByHand(In("Servers\\Games"), "8080:8080"); m.Opened = m.Up = true; m.OnStart = delegate { Answers(8080, Beat); }; }, delegate { Check("the server runs", new PcSetup(m).StartQuietly(In("Servers\\Games")) == Answer.Ok && m.Link == null); });

        const string TooOld = "RomM 5.5 or newer required";
        foreach (string path in new[] { "Set up server", "This PC", "started here", "without an account" })
            Case("An older RomM on this PC is told, and never called ready: " + path, delegate { ByHand(In("Servers\\Games"), "8080:8080"); m.Opened = m.Up = true; m.Wall.Rules.Add(new Rule { Ports = "8080", Allows = true, Networks = 2 }); m.Boxes[0] = m.Boxes[0].Replace("exited", "running"); string old = (path == "without an account" ? NoAccount : Beat).Replace("5.5.2", "5.4.1"); if (path == "started here") { m.Boxes[0] = m.Boxes[0].Replace("running", "exited"); m.OnStart = delegate { Answers(8080, old); }; } else Answers(8080, old); }, delegate
            {
                bool ready = false; Action look = delegate { ready |= Text("title") == Ready; }; if (path == "This PC") { Press("Connect server"); Soon(() => Can("This PC")); Press("This PC"); } else Open(); if (path == "started here") { Title(Stopped); Press("Start server"); }
                Check("it is said, with the version that is there", Soon(() => { look(); return Text("title") == TooOld; }) && Text("under") == "RomM 5.4.1 found" && !ready); Check("nothing is copied to it, and its folder is there to update it", window.Part("Transfer games") == null && Can("Open folder") && !m.All.Contains("Account"));
                Press("RomM guide"); Check("RomM's guide is one press away", m.All.EndsWith("show https://docs.romm.app/latest/install/")); Check("and has no shortcut yet", m.Link == null); Press("Try again"); Check("still the old one", Soon(() => window.Setting.Here != At.Looking) && Title(TooOld)); Answers(8080, Beat); Press("Try again"); Check("updated, it is ready", Title(Ready) && Can("Done"));
            });

        System.Console.WriteLine(); System.Console.WriteLine(passed + " passed, " + failed + " failed"); return failed;
    }
}
