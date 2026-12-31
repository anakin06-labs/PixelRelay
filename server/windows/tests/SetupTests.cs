// Tests for setting up the server: which page is there and what each button leads to, in the real window, with a made-up PC in
// the place of the real one. It writes down what would have been done, and nothing is done.
//   SetupTests.exe     runs the tests; the exit code is the number that failed
using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Linq;
using System.Threading;
using System.Windows.Forms;
using PixelRelayHelper;

static class SetupTests
{
    static int passed, failed; static MadeUpPc pc; static Desk desk; static Helper helper; static PixelRelayHelper.Window window; static string[] choose = new string[0];
    static void Check(string what, bool ok) { if (ok) passed++; else failed++; System.Console.WriteLine((ok ? "  ok    " : "  FAIL  ") + what); }
    static bool Soon(Func<bool> so) { for (int i = 0; i < 500; i++) { Application.DoEvents(); if (window.IsDisposed) return so(); window.Refresh0(); if (so()) return true; Thread.Sleep(10); } System.Console.WriteLine("        " + Text("title") + " / " + pc.All); return false; }
    static string Text(string part) { Drawn one = window.Part(part); return one == null ? null : one.AccessibleName; }
    static bool Can(string name) { Pressed one = window.Part(name) as Pressed; return one != null && one.Enabled; }
    static bool Press(string name) { Pressed one = window.Part(name) as Pressed; if (one == null || !one.Enabled) { System.Console.WriteLine("        nothing to press: " + name + " on " + Text("title")); return false; } one.Press(); return true; }
    /// <summary>A server that was just set up is ready, and the handheld is next.</summary>
    static bool New0() { return Soon(() => Text("title") == Ready && Text("label") == "Address, if PixelRelay asks" && Lit() == ""); }
    static bool Title(string title) { return Soon(() => Text("title") == title); }
    /// <summary>The orange buttons of the page.</summary>
    static string Lit() { return string.Join(",", window.Every().OfType<Press>().Where(p => p.IsMain).Select(p => p.Name).ToArray()); }
    static string Row(string name) { return Text("row " + name); }
    const string Terms = "Accept Docker terms", First = "PixelRelay Helper", Stopped0 = "Server stopped", Folder = "Server location", Next = "Installation steps", Building = "Installing server", Ready = "Server ready", Account = "Create RomM account", Blocked = "Handheld access blocked", Complete = "Server setup complete";
    static void Open() { Press("Set up server"); Soon(() => window.Setting.Here != At.Looking); }
    static void Install() { Open(); if (Text("title") == Folder) Press("Next"); if (Can(Terms)) Press(Terms); Press("Install"); }

    /// <summary>The window goes on by its own clocks, and is looked at again and again.</summary>
    static void Watch(int milliseconds, Action see) { DateTime until = DateTime.UtcNow.AddMilliseconds(milliseconds); while (DateTime.UtcNow < until) { Application.DoEvents(); if (window.IsDisposed) return; see(); Thread.Sleep(5); } }
    /// <summary>What the part shows at this moment.</summary>
    static string Ink(Drawn part) { using (Bitmap one = new Bitmap(part.Width, part.Height)) { part.DrawToBitmap(one, new Rectangle(Point.Empty, part.Size)); System.Text.StringBuilder all = new System.Text.StringBuilder(); for (int y = 0; y < one.Height; y += 3) for (int x = 14; x < 48; x += 3) all.Append(one.GetPixel(x, y).ToArgb().ToString("x")); return all.ToString(); } }
    [System.Runtime.InteropServices.DllImport("user32.dll")] static extern IntPtr SendMessage(IntPtr window, int what, IntPtr w, IntPtr l);
    static List<Drawn> Bits() { return window.Every().Where(p => p is Step).ToList(); }
    static string Rows0() { return string.Join(" / ", Bits().Select(r => r.AccessibleName).ToArray()); }
    static Standing Running() { return new Standing { Server = "C:\\RomM", Virtualization = true, Docker = true, Runs = true, Account = true, AsksForFeatures = false, AsksForNetwork = false, Address = "192.0.2.20:8080" }; }
    static Standing Stopped() { return new Standing { Server = "C:\\RomM", Virtualization = true, Docker = true, Runs = false, AsksForFeatures = false, AsksForNetwork = false, Address = "192.0.2.20:8080" }; }

    static void Case(string name, Action<MadeUpPc> with, Action body)
    {
        System.Console.WriteLine(); System.Console.WriteLine(name); pc = new MadeUpPc(); if (with != null) with(pc); choose = new string[0]; Window0();
        try { body(); } catch (Exception error) { Check("ran to its end: " + error, false); }
        Shut();
    }
    static void Window0()
    {
        desk = new Desk(null); helper = new Helper(); window = new PixelRelayHelper.Window(desk, helper, pc, false) { Quiet = true, StartPosition = FormStartPosition.Manual, Location = new Point(-5000, 0), ShowInTaskbar = false, Folders = (title, several, begins) => choose, Says = delegate { }, Opens = delegate { }, Listens = () => false }; window.Setting.Every = 20; window.Setting.Lingers = 0; window.Show();
    }
    static void Shut() { pc.Holds = null; pc.Free.Set(); window.Setting.Dispose(); window.Dispose(); desk.Dispose(); helper.Dispose(); }

    [STAThread]
    static int Main()
    {
        Style.Scale = 1; List<string> clipped = new List<string>();

        Case("The whole way, from the first page to the games", null, delegate
        {
            Check("the first page", Text("title") == First && Text("under") == null && new[] { "Set up server. On this PC", "Connect server. Existing RomM server", "Transfer games. PC, handheld and server" }.SequenceEqual(window.Every().OfType<Card>().Select(c => c.AccessibleName))); Open(); Check("where it goes", Title(Folder) && Text("field") == "C:\\RomM" && Text("hint") == "New folder \u00B7 420 GB free"); Press("Next"); Check("what happens next, each with its reason", Title(Next) && Row("Install Docker") == "Install Docker. Runs the server" && Text("hint") == "Administrator");
            Check("nothing begins before Docker's terms are agreed to, and they are not ticked", !Can("Install") && Can(Terms) && pc.All == ""); Press("View"); Check("they can be read", pc.All == "Open:Terms" && !Can("Install")); Press(Terms); Press(Terms); Check("the tick can be taken off", !Can("Install")); Press(Terms); Press("Install"); Check("then the account, which it waits for", Title(Account) && Text("under") == "In the browser");
            Check("each part was done once, in this order: " + pc.All, pc.All == "Open:Terms Permission Virtualization Docker RomM Network Open:Account"); Check("the browser is open, and nothing on this page is lit", Lit() == "" && Can("Open again")); Press("Open again"); Check("the browser can be opened again", Soon(() => pc.All.EndsWith("Open:Account Open:Account"))); pc.Has = true; Check("the account is seen by itself, and the page says that the server's setup is complete", New0()); Check("with the address", Text("field") == "192.0.2.20:8080" && Text("under") == null && Text("label") == "Address, if PixelRelay asks" && Text("hint") == null); Check("what has to stay on is said", Text("note") == "Keep on and signed in to sync");
            window.Setting.Clip = clipped.Add; Press("Copy"); Check("Copy says that it did", Soon(() => Can("Copied")) && clipped.Last() == "192.0.2.20:8080" && Soon(() => Can("Copy"))); Check("Back leads to the first page, and nothing is lost by it", Press("Back") && Text("title") == First); pc.There = Running(); Open(); Check("it still says so while the program is open", New0()); Check("nothing is lit, Disko waits, and nothing leads into another path", Lit() == "" && Text("disko") == "Disko: I\u2019ll wait here." && window.Part("Transfer games") == null && !window.Every().Any(e => (e.AccessibleName ?? "").Contains("Next:")) && !window.Every().Any(e => (e.AccessibleName ?? "").Contains("handheld"))); Check("Done, where Transfer games stood, leads to the first page", Can("Done") && Can("Back") && Can("Options") && Press("Done") && window.Here == Page.Start && Text("title") == First); Check("from there the games are one press away", Press("Transfer games") && Soon(() => window.Here == Page.Games));
            Shut(); pc = new MadeUpPc { There = Running(), Has = true }; Window0(); Open(); Check("a server that was ready before: Done is the orange button, Disko waits, and nothing leads on", Title(Ready) && Text("under") == null && Lit() == "Done" && Text("field") == "192.0.2.20:8080" && Text("disko") == "Disko: I\u2019ll wait here." && window.Part("Transfer games") == null && !window.Every().Any(e => (e.AccessibleName ?? "").Contains("complete"))); Press("Done"); Check("Done leads to the first page", window.Here == Page.Start && Text("title") == First);
            Shut(); pc = new MadeUpPc { There = Running(), Has = true, Remembered = new Kept { Folder = "C:\\RomM", Begun = true } }; Window0(); Open(); Check("the account was made while the program was closed: the setup is complete", New0());
            Shut(); pc = new MadeUpPc { Has = true }; pc.There.Address = null; Window0(); Install(); Check("without a network no handheld can come yet", Title(Ready) && Text("warn") == "No network connection" && Lit() == "Done" && Text("disko") == "Disko: I\u2019ll wait here.");
        });

        Case("The folder: what is wrong with it stands under it", p => p.There.LittleMemory = 6L << 30, delegate
        {
            Open(); Check("little memory is said, and stops nobody", Soon(() => window.Every().Any(e => e.AccessibleName == "Memory: 6.0 GB \u00B7 Server may be slow")) && Can("Next")); Press("Browse"); Check("no folder chosen: nothing changes", Text("field") == "C:\\RomM"); choose = new[] { "E:\\Games" };
            foreach (object[] one in new[] { new object[] { SpotIs.OtherProgram, "Folder in use by another server", false }, new object[] { SpotIs.Network, "Network folder not supported", false }, new object[] { SpotIs.Removable, "Removable drive not supported", false }, new object[] { SpotIs.NoRight, "No write access", false }, new object[] { SpotIs.NotThere, "Folder not found", false }, new object[] { SpotIs.OnlySmallFiles, "File size limit: 4 GB", true }, new object[] { SpotIs.OneDrive, "OneDrive folder \u00B7 Games would be uploaded", true } })
            {
                pc.Its = new Spot { Folder = "E:\\Games", Free = 90L << 30, Is = (SpotIs)one[0] }; Press("Browse"); string says = (string)one[1]; bool goes = (bool)one[2]; Check(one[0] + ": " + says, Soon(() => Text("warn") == says) && Text("field") == "E:\\Games" && Can("Next") == goes);
            }
            const long GB = 1L << 30; foreach (object[] one in new[] { new object[] { 5 * GB - 1, 90 * GB, "Not enough storage \u00B7 5.0 GB free", false }, new object[] { 5 * GB, 90 * GB, "Low disk space \u00B7 5.0 GB free", true }, new object[] { 20 * GB - 1, 90 * GB, "Low disk space \u00B7 20 GB free", true }, new object[] { 20 * GB, 90 * GB, null, true }, new object[] { 90 * GB, 5 * GB - 1, "Not enough storage on C: \u00B7 Docker location \u00B7 5.0 GB free", false }, new object[] { 90 * GB, 12 * GB, "Docker location: C: \u00B7 12 GB free", true }, new object[] { 90 * GB, 20 * GB, null, true } })
            {
                pc.Its = new Spot { Folder = "E:\\Games " + one[0] + one[1], Free = (long)one[0], DockerFree = (long)one[1] }; Press("Browse"); string says = (string)one[2]; bool goes = (bool)one[3]; Check(Words.Size((long)one[0]) + " there, " + Words.Size((long)one[1]) + " for Docker: " + (says ?? "nothing in orange"), Soon(() => Text("field") == pc.Its.Folder) && Text("warn") == says && Can("Next") == goes);
            }
            pc.Its = new Spot { Folder = "C:\\Games", Free = 3 * GB, DockerFree = 3 * GB }; Press("Browse"); Check("another folder is not named where it would not help", Soon(() => Text("warn") == "Not enough storage on C: \u00B7 Docker location \u00B7 3.0 GB free") && !Can("Next")); pc.Its = new Spot { Folder = "E:\\Games", Free = 90 * GB, DockerFree = 20 * GB }; Press("Browse"); Soon(() => Text("field") == "E:\\Games");
            Check("where Docker goes is not said while it has room", !window.Every().Any(e => (e.AccessibleName ?? "").StartsWith("Docker location")));
            pc.Its = new Spot { Folder = "E:\\Games\\RomM", Free = 90L << 30 }; Press("Browse"); Check("the folder that is really used is the one that stands there", Soon(() => Text("field") == "E:\\Games\\RomM" && Text("warn") == null)); Check("Back leads to the first page", Press("Back") && Text("title") == First);
        });

        Case("A server that is there already", p => { p.There.Server = "C:\\RomM"; p.There.Virtualization = p.There.Docker = true; p.There.AsksForFeatures = p.There.AsksForNetwork = false; }, delegate
        {
            Open(); Check("stopped, it only has to be started", Title(Stopped0) && Text("under") == null && Text("field") == "C:\\RomM" && Text("disko") == "Disko: It sleeps." && !Rows0().Contains("Install")); Check("with one way on, and none to a second server", window.Every().OfType<Pressed>().Select(p => p.Name).OrderBy(n => n).SequenceEqual(new[] { "Back", "Open folder", "Options", "Start server" })); Press("Open folder"); Check("its folder can be opened", pc.All == "OpenFolder:C:\\RomM"); pc.Did.Clear();
            Press("Back"); Check("Back leads to the first page", Text("title") == First); Open(); pc.Has = true; Press("Start server"); Check("started, it is ready, and nothing was installed or asked: " + pc.All, Title(Ready) && pc.All == "Docker RomM Network");
            Shut(); pc = new MadeUpPc { Has = true, There = Running() }; Window0(); Open(); Check("while it runs its address is there at once, with nothing done and no installation steps", Title(Ready) && Text("field") == "192.0.2.20:8080" && pc.All == ""); Press("Back"); Check("Back", Text("title") == First);
            Shut(); pc = new MadeUpPc { There = Running() }; pc.There.Account = false; Window0(); Open(); Check("one without an account leads to that", Title(Account) && pc.All == "Open:Account"); pc.There.Account = true; pc.Has = true; Check("and then the setup is complete", New0());
            Shut(); pc = new MadeUpPc { Remembered = new Kept { Folder = "D:\\Old" }, Has = true, There = Running() }; pc.Its = new Spot { Folder = "C:\\RomM", Is = SpotIs.Server }; Window0(); Open(); Check("it is the one meant also where another folder was chosen once", Title(Ready) && window.Setting.Folder == "C:\\RomM");
        });

        Case("Another Docker, and an old server's data", p => p.There.OtherDocker = true, delegate
        {
            Open(); Press("Next"); Check("which one is asked", Title("Existing Docker found") && Can("Use existing Docker")); Press("Use existing Docker"); Check("the one that is there", Title(Next)); Press("Back"); Press("Next"); Press("Install Docker Desktop"); Check("or Docker Desktop beside it", Title(Next)); Press(Terms); Press("Install"); Title(Account); Check("what was chosen was handed over", pc.Remembered.OwnDocker);
            Shut(); pc = new MadeUpPc(); pc.There.OldData = true; Window0(); Open(); Press("Next"); Check("the old one cannot be used, and nothing of it is deleted", Title("Previous server data found") && Row("Use existing server") == "Use existing server" && Row("Install new server").Contains("Starts empty \u00B7 Previous data stays")); Press("Install new server"); Check("another one", Title(Next) && pc.All == "");
        });

        Case("What is written down has no name of the Windows user in it", null, delegate
        {
            string name = Environment.UserName, home = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile); string clean = Setup.Clean("run " + home.ToUpperInvariant() + "\\AppData\\x.exe for " + name + ", done"); Check("neither by its folder nor by itself", clean == "run %USERPROFILE%\\AppData\\x.exe for (user), done"); Check("a longer word that begins with it stays", Setup.Clean(name + "xyz") == name + "xyz");
        });

        Case("The options say what they mean, and are kept", null, delegate
        {
            Open(); Press("Next"); Press("Options"); Check("each has its line", Row("Handheld access") == "Handheld access. Handhelds on the home network"); Press("Handheld access"); Press("Start with Windows"); Press("Back"); Press("Options"); Check("off stays off", (window.Part("Start with Windows").AccessibilityObject.State & AccessibleStates.Checked) == 0); Press("Back"); Press(Terms); pc.Has = true; Press("Install");
            Check("then no address for a handheld is given", Title(Ready) && Text("label") == "Address on this PC" && Text("field") == "localhost:8080" && Text("hint") == null); Check("what was chosen was handed over", !pc.Remembered.Handhelds && !pc.Remembered.StartWithWindows);
            Shut(); pc = new MadeUpPc(); pc.There = new Standing { Server = "C:\\RomM", Virtualization = true, Docker = true, Ours = false, OnlyHere = true, AsksForFeatures = false }; Window0(); Open(); Check("a server that somebody else set up keeps who can reach it", Text("title") == Stopped0); Press("Options"); Check("so there is one switch", Can("Start with Windows") && window.Part("Handheld access") == null && Text("under") == null);
            Shut(); pc = new MadeUpPc { There = Running(), Has = true }; pc.There.WithWindows = true; Window0(); Open(); Check("also of a server that runs they can be changed", Title(Ready) && Can("Options") && !window.Every().Any(e => (e.AccessibleName ?? "").StartsWith("After a restart"))); Press("Options"); Press("Start with Windows"); Press("Back"); Check("one that is about the next start is done at once, and it goes on running: " + pc.All, Soon(() => pc.All == "Network" && !pc.Remembered.StartWithWindows) && Title(Ready)); Press("Options"); Check("and Options says how it starts now", Row("Start with Windows") == "Start with Windows. Start in Set up server"); Press("Back");
            pc.Did.Clear(); Press("Options"); Press("Back"); Thread.Sleep(50); Check("nothing changed, nothing done", Title(Ready) && pc.All == ""); Press("Options"); pc.There.OnlyHere = true; Press("Handheld access"); Press("Back"); Check("who can reach it is changed by starting it anew: " + pc.All, Soon(() => pc.All == "RomM Network") && Title(Ready) && Text("label") == "Address on this PC");
            Shut(); pc = new MadeUpPc { There = Running(), Has = true }; pc.There.WithWindows = false; Window0(); Open(); Press("Options"); Check("whether it starts with Windows is what Windows has, and not what was written down", Row("Start with Windows") == "Start with Windows. Start in Set up server"); Press("Back");
            Shut(); pc = new MadeUpPc(); pc.There.AsksForFeatures = false; Window0(); Open(); Press("Next"); Check("Windows would be asked for the handhelds alone", Text("hint") == "Administrator"); Press("Options"); Press("Handheld access"); Press("Back"); Check("without them it is not", Text("hint") == null);
            Shut(); pc = new MadeUpPc { Has = true }; pc.There.Address = null; Window0(); Install(); Check("without a network it says so", Title(Ready) && Text("warn") == "No network connection" && Text("field") == "localhost:8080");
        });

        Case("The rings turn in the window that is open, on every page that waits, and after coming back", p => p.Holds = Work.Permission, delegate
        {
            // The window's own clock alone moves them. Beside every display Windows draws nothing: what counts is that the ring that is shown asks to be drawn, and is another one each time.
            Func<string, int, bool> turns = delegate(string row, int times)
            {
                Drawn ring = window.Part("row " + row); if (ring == null) return false; HashSet<string> seen = new HashSet<string>(); int asked = 0; ring.Invalidated += delegate { asked++; };
                for (int n = 0; n < times; n++)
                {
                    int had = asked; using (Bitmap one = new Bitmap(ring.Width, ring.Height)) { ring.DrawToBitmap(one, new Rectangle(Point.Empty, ring.Size)); string all = ""; for (int y = 0; y < one.Height; y += 2) for (int x = 14; x < 48; x += 2) all += one.GetPixel(x, y).ToArgb().ToString("x"); if (!seen.Add(all)) return false; }
                    DateTime until = DateTime.UtcNow.AddMilliseconds(300); while (DateTime.UtcNow < until) { Application.DoEvents(); Thread.Sleep(5); } if (ring.IsDisposed || asked <= had + 3) return false;
                }
                return true;
            };
            Install(); Title("Permission required"); Check("while Windows asks", turns("Windows prompt", 3)); Press("Cancel"); Title(Next); Press("Install"); Title("Permission required"); Check("the same page once more", turns("Windows prompt", 2)); pc.Holds = Work.Virtualization; pc.Free.Set(); Title(Building); pc.Holds = null;
            Shut(); pc = new MadeUpPc { Holds = Work.Virtualization }; Window0(); Install(); Title(Building); string row0 = window.Every().First(p => p.Name.StartsWith("row ") && p.AccessibleName.EndsWith("At work.")).Name.Substring(4); Check("while Windows works on virtualization", turns(row0, 3)); Press("Cancel"); Title("Stop installation?"); Press("Continue"); Title(Building); Check("and after the player looked at Stop", turns(row0, 2));
            Shut(); pc = new MadeUpPc(); Window0(); Install(); Title(Account); Check("while the account is waited for", turns("Waiting for account", 3)); int still = 0; window.Part("row Select consoles").Invalidated += delegate { still++; }; turns("Waiting for account", 1); Check("one that does not turn is not drawn for nothing", still == 0);
        });

        Case("A press on Set up server is answered at once, and a Docker that answers late is waited for in view", null, delegate
        {
            ManualResetEvent answers = new ManualResetEvent(false); int looks = 0; pc.Looks = delegate { Interlocked.Increment(ref looks); answers.WaitOne(); };
            Press("Set up server"); Check("the page is there with the press itself", Text("title") == "Set up server" && Text("under") == null && Row("Checking this PC") == "Checking this PC At work." && Text("disko") == "Disko: One moment."); Check("nothing is left to press a second time but Back", window.Every().OfType<Pressed>().Select(p => p.Name).SequenceEqual(new[] { "Back" }) && looks <= 1);
            // As long as a slow Docker was seen to take, and longer, in short: the ring turns, and it is the same page all the time.
            Drawn ring = window.Part("row Checking this PC"); HashSet<string> seen = new HashSet<string>(); Watch(1500, delegate { seen.Add(Ink(ring)); }); Check("the ring turns all the while: " + seen.Count, seen.Count > 20 && !ring.IsDisposed && ring == window.Part("row Checking this PC"));
            Press("Back"); Check("Back leads away at once", Text("title") == First); answers.Set(); Watch(200, delegate { }); Check("what the look finds then changes nothing", Text("title") == First && pc.All == ""); Press("Set up server"); Check("pressed again it is looked at again", Title(Folder));
            Shut(); pc = new MadeUpPc(); ManualResetEvent never = new ManualResetEvent(false); int asked = 0; pc.Looks = delegate { if (Interlocked.Increment(ref asked) == 1) never.WaitOne(); }; Window0(); Press("Set up server"); Watch(300, delegate { }); Check("a Docker that never answers", Text("title") == "Set up server"); Press("Back"); Press("Set up server"); Check("holds nobody up: the next look has its own answer", Title(Folder)); never.Set(); Watch(100, delegate { }); Check("and the old one changes nothing", Text("title") == Folder);
        });

        Case("A server that is stopped is started with each part said as it answers, and no jump", p => { p.There = Stopped(); p.Has = true; p.Holds = Work.Docker; }, delegate
        {
            window.Setting.Lingers = 500; Open(); Press("Start server"); Title("Starting server"); Drawn docker = Bits()[0]; Check("first Docker", Text("under") == null && Rows0() == "Docker At work. / RomM / Address" && !window.Every().Any(p => (p.AccessibleName ?? "").Contains("Step ")));
            List<string> way = new List<string>(); bool same = true; ManualResetEvent looked = new ManualResetEvent(false); pc.Looks = delegate { looked.WaitOne(); }; string last = null; Action see = delegate
            {
                string now = Text("title") + " | " + Text("under") + " | " + Rows0(); if (now != last) way.Add(last = now); if (Text("title") == "Starting server") same &= Bits()[0] == docker;
            };
            Watch(700, see); pc.Holds = null; pc.Free.Set(); Watch(900, see); Check("while the address is looked at, that is what turns", last == "Starting server |  | Docker. Running Done. / RomM. Running Done. / Address At work."); looked.Set(); Watch(1500, see);
            Check("the third tick is seen before the next page: " + string.Join(" -> ", way.Skip(way.Count - 2).ToArray()), way.Count > 2 && way[way.Count - 1].StartsWith("Server ready") && way[way.Count - 2] == "Starting server |  | Docker. Running Done. / RomM. Running Done. / Address. Found Done.");
            Check("it was one page all the time", same); Check("no bar beside the rows", !window.Every().Any(p => p.AccessibleRole == AccessibleRole.ProgressBar) && !way.Any(w => w.Contains("percent")));
            Check("the next page is all there in the end", window.Every().All(p => p.Seen == 1));
            Shut(); pc = new MadeUpPc { There = Stopped(), Has = false }; Window0(); window.Setting.Lingers = 500; Open(); Press("Start server"); way.Clear(); last = null; Watch(1600, delegate { string now = Text("title") + " | " + Rows0(); if (now != last) way.Add(last = now); }); Check("without an account that page comes, with nobody created yet", way.Last().StartsWith("Create RomM account") && way.Last().EndsWith("At work.") && way[way.Count - 2].EndsWith("Address. Found Done.") && !way.Any(w => w.Contains("Account. Created")));
            way.Clear(); pc.Has = true; Watch(1200, delegate { string now = Text("title") + " | " + Rows0(); if (now != last) way.Add(last = now); }); Check("once it is created, that is seen before the server is ready", way.Count == 2 && way[0].StartsWith("Create RomM account") && way[0].EndsWith("Account. Created Done.") && way[1].StartsWith("Server ready"));
        });

        Case("A first setup has two pages and one press, and Docker's terms stand at Docker", p => p.Holds = Work.Virtualization, delegate
        {
            const string One = "Enable virtualization. Restart may be needed", Two = "Install Docker. Runs the server"; pc.Takes = 250; window.Setting.Lingers = 300; Open(); Press("Next"); Check("page one: Docker and what it needs", Rows0() == One + " / " + Two && !Can("Install") && !window.Every().Any(p => p.AccessibleRole == AccessibleRole.ProgressBar));
            Drawn row = window.Part("row Install Docker"), box = window.Part(Terms), view = window.Part("View"); Check("the terms stand in Docker's row", row.Bounds.Contains(box.Bounds) && row.Bounds.Contains(view.Bounds) && !box.Bounds.IntersectsWith(view.Bounds) && box.Top - row.Top >= 57 - 8);
            Soon(() => box.Seen == 1); using (Bitmap one = new Bitmap(box.Width, box.Height)) { box.DrawToBitmap(one, new Rectangle(Point.Empty, box.Size)); Color edge = one.GetPixel(5, 16), inside = one.GetPixel(16, 16); Check("the empty box is outlined in orange: it is what Install waits for", edge.R > 200 && edge.G > 80 && edge.G < 170 && edge.B < 80 && inside.GetBrightness() < 0.3f); }
            foreach (string name in new[] { Terms, "View" }) { for (int n = 0; n < 9 && (window.ActiveControl == null || window.ActiveControl.Name != name); n++) window.Key(Keys.Tab); Check(name + " is reached with Tab", window.ActiveControl != null && window.ActiveControl.Name == name); SendMessage(window.ActiveControl.Handle, 0x100, (IntPtr)Keys.Space, IntPtr.Zero); window.Refresh0(); } Check("and pressed with Space", Can("Install") && pc.All == "Open:Terms" && window.ActiveControl.Name == "View");
            List<string> way = new List<string>(); string last = null; Action see = delegate { string now = Text("title") + " | " + Text("under") + " | " + Rows0(); if (now != last) way.Add(last = now); };
            Press("Install"); Watch(400, see); Check("at work the rows are where they were", last == "Installing server |  | Enable virtualization. Installing Windows components At work. / " + Two); pc.Holds = null; pc.Free.Set(); Watch(3500, see); foreach (string one in way) System.Console.WriteLine("        " + one);
            const string Done = "Virtualization. Enabled Done. / "; Func<string, int> at = what => way.IndexOf("Installing server | " + what); int docker = at(" | " + Done + "Docker. Installed Done."), romm = way.FindIndex(w => w.StartsWith("Installing server |  | Install RomM. Game and save server At work. / Create RomM account")), ready = at(" | RomM. Installed Done. / Create RomM account");
            Check("Docker is seen done, then page two comes by itself, RomM is seen done, and then the account", docker >= 0 && romm > docker && ready > romm && way.Last().StartsWith("Create RomM account | ") && way.Count(w => w.StartsWith("Create RomM account")) == 1 && way.All(w => !w.Contains("Step ")));
            Shut(); pc = new MadeUpPc(); pc.There.Virtualization = true; Window0(); Open(); Press("Next"); Check("virtualization there: page one with its tick", Rows0() == Done + Two && window.Part(Terms) != null);
            Shut(); pc = new MadeUpPc(); pc.There.Virtualization = pc.There.Docker = true; pc.There.AsksForFeatures = pc.There.AsksForNetwork = false; Window0(); Open(); Press("Next"); Check("Docker there: page two alone, with the one press", Text("hint") == null && Rows0() == "Install RomM. Game and save server / Create RomM account" && Can("Install") && window.Part(Terms) == null);
            Shut(); pc = new MadeUpPc(); pc.There.Docker = true; Window0(); Open(); Press("Next"); Check("Docker there and virtualization off: page one, and no terms", Rows0() == One + " / Docker. Installed Done." && window.Part(Terms) == null && Can("Install"));
            Shut(); pc = new MadeUpPc(); pc.There.OtherDocker = pc.There.Virtualization = true; Window0(); Open(); Press("Next"); Press("Use existing Docker"); Check("another Docker that is used: nothing is said to be installed", Rows0().StartsWith("Install RomM") && window.Part(Terms) == null && Can("Install"));
        });

        Case("What goes on is said in the row that is at work, and Docker's sign-in is no surprise", p => { p.Holds = Work.Docker; p.Doing = Doing.Downloading; }, delegate
        {
            Install(); Check("Docker is fetched", Title(Building) && Row("Install Docker") == "Install Docker. Downloading At work." && Text("note") == "Docker sign-in can be skipped"); Drawn row = window.Part("row Install Docker"); pc.Doing = Doing.Installing; Check("installed", Soon(() => Row("Install Docker") == "Install Docker. Installing At work.")); pc.Doing = Doing.Starting; Check("and started, on one page", Soon(() => Row("Install Docker") == "Install Docker. Starting At work.") && window.Part("row Install Docker") == row);
            Shut(); pc = new MadeUpPc { Holds = Work.RomM, Doing = Doing.Downloading }; Window0(); Install(); Check("RomM is fetched, and says nothing of a sign-in", Soon(() => Row("Install RomM") == "Install RomM. Downloading At work.") && Text("note") == null); pc.Doing = Doing.Starting; Check("and started", Soon(() => Row("Install RomM") == "Install RomM. Starting At work."));
            Shut(); pc = new MadeUpPc { Holds = Work.Docker, Doing = Doing.Downloading }; pc.There.OrderedSignIn = true; Window0(); Install(); Check("where an organization orders the sign-in nothing is said of skipping it", Title(Building) && Text("note") == null);
        });

        Case("The last step is seen done before a restart is asked for", p => { p.Holds = Work.Virtualization; p.Says[Work.Virtualization] = Answer.Restart; }, delegate
        {
            window.Setting.Lingers = 500; Install(); Title(Building); Drawn ring = Bits().First(r => r.AccessibleName.EndsWith("At work.")); HashSet<string> seen = new HashSet<string>(); Watch(600, delegate { seen.Add(Ink(ring)); }); Check("while Windows works the ring turns, on one page", seen.Count > 8 && Bits().Contains(ring)); pc.Holds = null; pc.Free.Set();
            string before = null; Watch(1500, delegate { if (Text("title") == Building) before = Rows0(); }); Check("its tick is seen: " + before, Text("title") == "Restart required" && before != null && before.StartsWith("Virtualization. Enabled Done."));
            Shut(); pc = new MadeUpPc(); pc.Says[Work.Virtualization] = Answer.Restart; Window0(); window.Setting.Lingers = 2000; Install(); Soon(() => Rows0().Contains("Enabled Done.")); Press("Cancel"); Title("Stop installation?"); Press("Stop"); Check("Stop while the tick is seen stops", Title(Next) && Soon(() => pc.Wakes == 0) && Text("title") == Next);
        });

        Case("Windows' question", p => p.Holds = Work.Permission, delegate
        {
            Install(); Check("while it waits, where to look is said", Title("Permission required") && Row("Windows prompt").Contains("behind another window")); Press("Cancel"); Check("Cancel leads back", Title(Next)); pc.Free.Set(); Thread.Sleep(200); Check("a Yes that comes later begins nothing", pc.All == "Permission" && Title(Next));
            Shut(); pc = new MadeUpPc(); pc.Says[Work.Permission] = Answer.Refused; Window0(); Install(); Check("a No is no fault", Title("Permission denied") && Text("under") == "No changes made"); Check("nothing was begun, so nothing goes on by itself next time", !pc.Remembered.Begun); pc.Says.Clear(); Press("Try again"); Check("and it can be asked again", Title(Account) && pc.All.StartsWith("Permission Permission Virtualization"));
            Shut(); pc = new MadeUpPc(); pc.There.AsksForAdministrator = true; Window0(); Open(); Press("Next"); Check("somebody else's password is said before", Text("hint") == "Administrator password");
        });

        Case("A restart, and going on after it", p => p.Says[Work.Virtualization] = Answer.Restart, delegate
        {
            Install(); Check("why, and what to do", Title("Restart required") && Text("under") == "Completes virtualization" && Row("Restart, not Shut down") != null); pc.Goes = false; Press("Restart"); Check("refused, it says how", Soon(() => Text("warn") == "Restart failed \u00B7 Use the Start menu") && pc.All.EndsWith("Restart")); Kept kept = pc.Remembered; Press("Later"); Check("Later closes the program", Soon(() => window.IsDisposed));
            Shut(); pc = new MadeUpPc { Remembered = kept }; pc.Says[Work.Virtualization] = Answer.Restart; Window0(); Press("Set up server"); Check("opened without a restart it is there again, after one press", Title("Restart required"));
            Shut(); pc = new MadeUpPc { Remembered = kept }; pc.There.Virtualization = true; pc.There.AsksForFeatures = pc.There.AsksForNetwork = false; Window0(); Check("nothing goes on by itself", Text("title") == First && pc.All == ""); Press("Set up server"); Check("after it, it goes on with Docker: " + pc.All, Title(Account) && pc.All.StartsWith("Docker RomM"));
            Shut(); pc = new MadeUpPc(); pc.Says[Work.Docker] = Answer.RestartForDocker; Window0(); Install(); Check("Docker may need one too", Title("Restart required") && Text("under") == "Required by Docker");
        });

        Case("Virtualization is off in the PC itself", p => p.Says[Work.Virtualization] = Answer.Bios, delegate
        {
            Install(); Check("what to look for", Title("Virtualization disabled") && Row("Enable virtualization") != null && Row("Take a photo of this page") != null && Row("Select Restart") == "Select Restart. Opens BIOS settings" && Text("hint") == "Restart closes all programs" && window.Every().Any(e => e.AccessibleName == "BitLocker recovery key needed")); Press("Back"); Check("Back", Title(Next)); Press("Install"); Title("Virtualization disabled"); Press("Restart"); Check("it restarts into it", Soon(() => pc.All.EndsWith("RestartIntoBios")));
            Kept kept = pc.Remembered; Shut(); pc = new MadeUpPc { Remembered = kept }; pc.There.OpensBios = false; pc.Says[Work.Virtualization] = Answer.Bios; Window0(); Press("Set up server"); Check("back from it and still off, that is said, and the keys where no restart leads there", Title("Virtualization still disabled") && Row("Select Restart").Contains("Often F2, F10 or Del"));
        });

        Case("Options say the server's folder, also a long one, and open it", p => p.Has = true, delegate
        {
            Install(); Check("a new server: its address, and no folder", New0() && Text("field") == "192.0.2.20:8080" && Can("Copy") && window.Part("Open folder") == null && !window.Every().Any(e => e.AccessibleName == "C:\\RomM")); Press("Options"); Check("the folder is in Options, with its button", Text("title") == "Options" && Text("label") == "Server location" && Text("field") == "C:\\RomM" && Can("Open folder")); Press("Open folder"); Check("it opens that folder", pc.All.EndsWith("OpenFolder:C:\\RomM") && Text("warn") == null);
            pc.Goes = false; Press("Open folder"); Check("a folder that is gone is said", Soon(() => Text("warn") == "Folder not found") && Text("title") == "Options"); pc.Goes = true; Press("Open folder"); Check("and is said no more once it is there", Soon(() => Text("warn") == null));
            Check("the folder is reached with Tab, and pressed with Space", window.Key(Keys.Tab) && Enumerable.Range(0, 8).Any(n => { if (window.ActiveControl != null && window.ActiveControl.Name == "Open folder") return true; window.Key(Keys.Tab); return false; }));
            string deep = "D:\\Games\\Emulation\\My game server", deeper = "D:\\Backup of the old computer\\Everything from the attic\\Consoles and handhelds\\Collections\\My game server\\RomM";
            foreach (string folder in new[] { deep, deeper })
            {
                Shut(); pc = new MadeUpPc { Has = true }; pc.There = new Standing { Server = folder, Virtualization = true, Docker = true, Runs = true, Account = true, OnlyHere = true, AsksForFeatures = false, AsksForNetwork = false }; pc.Its = new Spot { Folder = folder, Is = SpotIs.Server }; Window0(); Open(); bool here = Title(Ready) && Text("label") == "Address on this PC"; Press("Options");
                Field field = window.Part("field") as Field; Check("a server that was there before, for this PC alone: its real folder, " + folder.Length + " letters", here && field != null && field.AccessibleName == folder && field.Cut == (folder == deeper));
                Check("the button is beside it and not over it", field != null && window.Part("Open folder").Right <= field.Right && field.Right - window.Part("Open folder").Left <= field.Aside + 4);
            }
            Shut(); pc = new MadeUpPc { Has = true }; pc.There.PublicNetwork = "Home Wi-Fi"; Window0(); Install(); Check("while handhelds are kept out there is one thing to do, and no folder", Title(Blocked) && Can("Allow") && window.Part("Open folder") == null); Press("Allow"); Check("allowed, the setup is complete", New0());
        });

        Case("What the pages say are labels: no sentence, no question but one, and nobody is addressed but where the player says where the games or the handheld are", null, delegate
        {
            HashSet<string> all = new HashSet<string>(); foreach (KeyValuePair<string, Scene> one in Samples.All()) using (PixelRelayHelper.Window page = new PixelRelayHelper.Window(one.Value)) foreach (Drawn part in page.Every().Where(p => p.Name != "disko" && !(p is Row) && !(p is Written) && !(p is Field) && !(p is Choice))) all.Add((part is Step || part is Between || part is Card ? System.Text.RegularExpressions.Regex.Replace(part.AccessibleName, @"\.? (?:Done|At work)\.$", "") : part.AccessibleName ?? ""));
            Check("there is something to read: " + all.Count, all.Count > 150); Func<string, bool> prose = t => System.Text.RegularExpressions.Regex.IsMatch(t, @"\b(?:you|your|yours|we|our|it|its|I)\b", System.Text.RegularExpressions.RegexOptions.IgnoreCase) || System.Text.RegularExpressions.Regex.IsMatch(t, @"[a-z]\.$"); string[] hand = new string[0]; string[] bad = all.Where(t => prose(t) && !hand.Contains(t)).ToArray(); Check("no word to anybody, and no full stop" + (bad.Length == 0 ? "" : ": " + string.Join(" / ", bad)), bad.Length == 0); Check("one question", all.Where(t => t.Contains("?")).All(t => t == "Stop installation?" || t.EndsWith("Move 412 games?")));
            Dictionary<string, Scene> pages = Samples.All(); Func<Scene, string, bool> says = (scene, text) => { using (PixelRelayHelper.Window page = new PixelRelayHelper.Window(scene)) return page.Every().Any(e => (e.AccessibleName ?? "").Contains(text)); };
            foreach (string[] one in new[] { new[] { "1-8-ready", "Address, if PixelRelay asks" }, new[] { "1-8-ready", "Keep on and signed in to sync" }, new[] { "4-f-guard", "Norton 360 \u00B7 Allow port 8080" }, new[] { "4-7-no-network", "No network connection" }, new[] { "4-6-only-here", "Address on this PC" }, new[] { "1-2-folder", "Folder for games and saves" }, new[] { "1-3-next", "Administrator" }, new[] { "4-9-administrator", "Administrator password" }, new[] { "1-6-restart", "Completes virtualization" }, new[] { "4-5-no-restart", "Required by Docker" }, new[] { "1-6-restart", "Restart closes all programs" }, new[] { "2-4-bios", "Restart closes all programs" }, new[] { "2-4-bios", "BitLocker recovery key needed" }, new[] { "2-6-not-reached", "Allow only on a home network" }, new[] { "4-g-kept-out", "Allow adds a rule" }, new[] { "4-d-old-data", "Starts empty \u00B7 Previous data stays" }, new[] { "4-d-old-data", "Folder and password missing" }, new[] { "2-2-already", "Separate folder \u00B7 Starts empty" }, new[] { "5-DockerForWindows", "Switch to Linux containers" }, new[] { "4-j-too-old", "RomM 5.4.1 found" }, new[] { "8-5-ready", "RomM. DISKSTATION \u00B7 192.0.2.40:8080 Connected" }, new[] { "8-3-not-reached", "Not reached" }, new[] { "a-1-ask", "This cannot be undone" }, new[] { "a-1-ask", "Games and emptied folders deleted after verified copy" }, new[] { "7-check", "Without a console: not copied" }, new[] { "9-6-refused", "Folder is the server\u2019s games folder" }, new[] { "h-5-firewall", "Allow PixelRelay Helper in Windows Security" }, new[] { "h-3-air-none", "PixelRelay \u203A Set up game library \u203A Use helper" }, new[] { "i-1-upload", "Keep cable connected" } }) Check(one[0] + " says: " + one[1], says(pages[one[0]], one[1]));
            foreach (string[] one in new[] { new[] { "1-8-ready", "Server setup complete" }, new[] { "1-8-ready", "If the server is not found" }, new[] { "1-8-ready", "switch to" }, new[] { "1-8-ready", "Required for save sync" }, new[] { "4-1-server-there", "RomM on this PC" }, new[] { "4-i-ready-all", "After a restart" }, new[] { "4-6-only-here", "Access:" }, new[] { "1-1-start", "Server and games" }, new[] { "1-0-looking", "Looking for a server" }, new[] { "1-2-folder", "Storage for" }, new[] { "2-1-full", "Select another folder" }, new[] { "4-a-little-room", "Docker location" }, new[] { "1-3-next", "permission required" }, new[] { "1-3-next", "Required by Docker" }, new[] { "1-3-docker-there", "Ready to install" }, new[] { "1-3-docker-there", "Needed to connect" }, new[] { "1-4-options", "Recommended" }, new[] { "1-4-options", "Off:" }, new[] { "2-3-permission", "security prompt" }, new[] { "2-5-docker-asks", "See Docker window" }, new[] { "1-6-restart", "Shut down is not sufficient" }, new[] { "2-4-bios", "Change required" }, new[] { "1-7-account", "If the browser" }, new[] { "2-6-not-reached", "Access on this PC" }, new[] { "4-2-server-stopped", "RomM on this PC" }, new[] { "4-2-2-starting", "Starting Docker" }, new[] { "4-2-2-starting", "For browser" }, new[] { "2-2-already", "Select server" }, new[] { "4-c-other-docker", "Select Docker" }, new[] { "4-j-too-old", "Update RomM" }, new[] { "5-DockerClosed", "Required by the server" }, new[] { "5-DockerSilent", "recommended" }, new[] { "8-0-found", "RomM found" }, new[] { "8-5-ready", "Server ready" }, new[] { "8-2-both", "Writing allowed" }, new[] { "8-3-not-reached", "Check address" }, new[] { "8-8-looking", "Address and games folder" }, new[] { "9-1-ways", "Between PC" }, new[] { "9-1-ways", "Upload and download" }, new[] { "9-3-source", "Select the" }, new[] { "9-4-usb", "Select your" }, new[] { "h-1-none", "Plug your" }, new[] { "h-2-cable", "Select your" }, new[] { "h-3-air-none", "In the PixelRelay app" }, new[] { "h-5-firewall", "Helper there" }, new[] { "h-6-folder", "Games folder found" }, new[] { "h-6-folder", "On Pocket" }, new[] { "a-1-ask", "deleted permanently" }, new[] { "i-4-stopped", "Reconnect" }, new[] { "c-all-there", "No games to copy" }, new[] { "3-7-found", "Select the console" } }) Check(one[0] + " no longer says: " + one[1], !says(pages[one[0]], one[1]));
            foreach (string page in new[] { "4-6-only-here", "4-7-no-network", "4-1-server-there" }) Check(page + ": where no handheld can come, nothing names it", !says(pages[page], "switch to your handheld"));
            // Every path is a loop of its own: the page it ends on names no next step and no other path, and its button leads back.
            Func<string, string[]> buttons = name => { using (PixelRelayHelper.Window page = new PixelRelayHelper.Window(pages[name])) return page.Every().OfType<PixelRelayHelper.Press>().Select(b => b.Name + (b.IsMain ? "!" : "")).ToArray(); };
            string[] setups = { "1-8-ready", "4-1-server-there", "4-6-only-here", "4-7-no-network", "4-f-guard", "4-h-ready-long", "4-i-ready-all" }, copies = { "3-a-done", "a-2-moved", "a-3-moved-second", "g-some-failed", "h-a-uploaded", "h-b-downloaded", "h-c-downloaded-alone", "h-d-air-several", "h-g-same", "i-6-air-uploaded", "i-7-air-some-failed" };
            foreach (string page in setups) Check(page + ": Set up server ends here", new[] { "Next:", "Transfer games", "Connect server", "Add to server", "Sync with handheld", "your games" }.All(no => !says(pages[page], no)) && pages[page].Guide.Says == "I\u2019ll wait here." && buttons(page).Count(b => b.StartsWith("Done")) == 1 && buttons(page).Contains("Back") && buttons(page).Contains("Options"));
            foreach (string page in new[] { "1-8-ready", "4-f-guard", "4-i-ready-all" }) Check(page + ": a new server: no line under the heading, and no orange button", pages[page].Guide.Under == "" && buttons(page).Contains("Done") && !says(pages[page], "handheld")); foreach (string page in new[] { "4-1-server-there", "4-6-only-here", "4-7-no-network", "4-h-ready-long" }) Check(page + ": Done is the orange button", buttons(page).Contains("Done!"));
            Check("8-5-ready: Connect server ends here", new[] { "Next:", "Transfer games", "Set up server", "Add to server", "Sync with handheld", "your games" }.All(no => !says(pages["8-5-ready"], no)) && pages["8-5-ready"].Guide.Says == "Found it." && pages["8-5-ready"].Guide.Title == "Server connected" && pages["8-5-ready"].Guide.Under == "" && buttons("8-5-ready").Contains("Done!") && buttons("8-5-ready").Contains("Back") && buttons("8-5-ready").Contains("Other server"));
            foreach (string page in copies) Check(page + ": the games' path ends here", new[] { "Next:", "Set up server", "Connect server", "Set up game library" }.All(no => !says(pages[page], no)) && buttons(page).Contains("Done!") && !buttons(page).Any(b => b.StartsWith("Close")));
            using (PixelRelayHelper.Window page = new PixelRelayHelper.Window(pages["8-5-ready-long"])) { Step row = (Step)page.Part("row Games folder"); string said = row.AccessibleName; Check("a long games folder keeps its beginning and its end in one line: " + said, said.StartsWith("Games folder. \\\\DISKSTATION\\\u2026\\") && said.EndsWith("\\library Connected") && row.Height == page.Part("row RomM").Height); }
            Check("8-5-ready: the note of a connected server", says(pages["8-5-ready"], "Keep server on to sync") && pages["8-5-ready"].Guide.Bits.Count(b => b.Kind == BitKind.Note) == 1 && pages["8-5-ready"].Guide.Bits.Last().Icon == "Server");
            Check("no page of the helper says Next:", pages.All(one => !says(one.Value, "Next:")));
            Scene air = pages["i-1-upload"]; Check("games going by cable: the cable stays", says(air, "Keep cable connected") && !says(air, "Keep this window and PixelRelay open")); air.OnAir = true; Check("games going over Wi-Fi: the window and the app stay open", says(air, "Keep this window and PixelRelay open") && !says(air, "Keep cable connected")); Check("a folder that is gone on the PC asks for no cable", !says(pages["f-stopped"], "Reconnect the cable") && !says(pages["7-files"], "Folders without a console"));
        });

        Case("Windows takes its time", p => p.Holds = Work.Virtualization, delegate
        {
            window.Setting.Still = 300; Install(); Check("at first nothing is said of it", Title(Building) && Text("under") == null && Row("Enable virtualization") == "Enable virtualization. Installing Windows components At work."); Check("after a while it says that Windows is still working", Soon(() => Row("Enable virtualization") == "Enable virtualization. Installing Windows components \u00B7 Windows still working At work.")); pc.Holds = null; pc.Free.Set(); Check("and it goes on when Windows is done", Title(Account));
        });

        Case("The account is waited for, however long, also after the program was closed", null, delegate
        {
            Install(); Title(Account); Thread.Sleep(600); Application.DoEvents(); window.Refresh0(); Check("thirty looks later it still waits", Text("title") == Account && !pc.All.Contains("Restart")); Kept kept = pc.Remembered; Shut(); pc = new MadeUpPc { Remembered = kept }; pc.There = new Standing { Server = "C:\\RomM", Virtualization = true, Docker = true, Runs = true, AsksForFeatures = false, AsksForNetwork = false, Address = "192.0.2.20:8080" }; Window0(); Press("Set up server"); Check("one press leads back to it, and nothing is done again", Title(Account) && pc.All == "Open:Account"); pc.There.Account = true; pc.Has = true; Check("then it is ready", New0() && Text("field") == "192.0.2.20:8080" && !pc.Remembered.Begun);
            pc.There.Address = "192.0.2.77:8080"; kept = pc.Remembered; Standing there = pc.There; Shut(); pc = new MadeUpPc { Remembered = kept, There = there, Has = true }; Window0(); Open(); Check("the address of another day is that day's", Title(Ready) && Text("field") == "192.0.2.77:8080");
        });

        Case("Docker wants an answer", p => { p.Holds = Work.Docker; p.DockerAsks = Asking.Answer; }, delegate
        {
            Install(); Check("what it may ask", Title("Docker action required") && Row("Terms") == "Terms. Accept" && Row("Sign-in") == "Sign-in. Can be skipped"); Press("Show Docker"); Check("its window comes", Soon(() => pc.All.EndsWith("Open:Docker"))); pc.DockerAsks = Asking.Nothing; Check("answered, it goes on by itself", Title(Building)); pc.DockerAsks = Asking.Start; Check("paused, that is said", Title("Docker paused") && Can("Show Docker")); pc.DockerAsks = Asking.OrderedSignIn; Check("a sign-in that is ordered is not called one to skip", Title("Docker action required") && Row("Sign-in") == "Sign-in. Required by the organization"); pc.DockerAsks = Asking.Window; Check("its window is open and it does not answer: that is said, and not that it waits", Title(Building) && Text("under") == null && Row("Starting Docker").EndsWith("At work.") && Row("Sign-in") == "Sign-in. Can be skipped" && Can("Show Docker")); pc.DockerAsks = Asking.OrderedSignIn; Title("Docker action required"); Press("Cancel"); Check("and there is a way out", Title("Stop installation?"));
        });

        Case("Stop asks first, and says what stays", p => p.Holds = Work.Docker, delegate
        {
            Install(); Title(Building); Check("Docker is at work, the rest waits", Row("Virtualization").EndsWith("Done.") && Row("Install Docker").EndsWith("At work.")); Press("Cancel"); Check("what is done, and what goes on", Title("Stop installation?") && Row("Virtualization") == "Virtualization. Remains enabled Done." && Row("Docker") == "Docker. Installation completes in Windows At work.");
            pc.Free.Set(); Check("the part that ran comes to its end, and nothing new begins while it is asked", Soon(() => Row("Docker") == "Docker. Remains installed Done.") && !pc.All.Contains("RomM")); Press("Continue"); Check("Continue", Title(Account) && pc.All.Contains("Docker RomM Network"));
            Shut(); pc = new MadeUpPc { Holds = Work.Docker }; Window0(); Install(); Title(Building); Press("Cancel"); Press("Stop"); Check("Stop leads back, where the part still runs", Title(Next) && Row("Docker").Contains("Finishing in Windows")); Press("Install"); Check("Install again joins it, and begins nothing twice", Title(Building)); pc.Free.Set(); Title(Account); Check(pc.All, pc.All == "Permission Virtualization Docker RomM Network Open:Account");
            Shut(); pc = new MadeUpPc { Holds = Work.Docker }; Window0(); Install(); Title(Building); window.Close(); Check("closing the window asks as well", !window.IsDisposed && Title("Stop installation?")); Press("Continue"); Check("Go on keeps it open", Title(Building) && !window.IsDisposed); window.Close(); Title("Stop installation?"); Press("Stop"); Check("Stop closes it", Soon(() => window.IsDisposed));
            Shut(); pc = new MadeUpPc { Holds = Work.Docker }; Window0(); Install(); Title(Building); Check("the PC is kept awake while it works", pc.Wakes == 1); Check("when Windows shuts down nobody is asked", !window.AsksFirst(CloseReason.WindowsShutDown) && Text("title") == Building && window.AsksFirst(CloseReason.UserClosing)); Kept left = pc.Remembered; Check("and it is known where it was", left.Begun && left.Agreed); Title("Stop installation?"); Press("Continue"); pc.Free.Set(); Title(Account); Check("while it waits for the player the PC may sleep", pc.Wakes == 0);
            Shut(); pc = new MadeUpPc(); Window0(); Install(); Title(Account); Press("Close"); Check("while the account is waited for it closes at once", Soon(() => window.IsDisposed));
        });

        Case("Every known problem has its page and its way on", null, delegate
        {
            foreach (string[] one in new[] { new[] { "WindowsTooOld", "Windows update required", "Windows Update", "Open:Update" }, new[] { "Forbidden", "Installation blocked", "Close", null }, new[] { "NoVirtualization", "Virtualization unavailable", "Try again", "Docker" }, new[] { "NoInternet", "No internet connection", "Try again", "Docker" }, new[] { "OtherInstallation", "Another installation running", "Try again", "Docker" }, new[] { "Full", "Disk full", "Try again", "Docker" },
                new[] { "DockerForWindows", "Docker mode not supported", "Switch", "Switch" }, new[] { "DockerTooOld", "Docker update required", "Show Docker", "Open:Docker" }, new[] { "DockerNoEntry", "Docker access denied", "Close", null }, new[] { "DockerClosed", "Docker not running", "Open Docker", "Docker" }, new[] { "DockerSilent", "Docker start failed", "Restart", "Restart required" }, new[] { "DownloadBusy", "Docker download unavailable", "Try again", "Docker" }, new[] { "RommSilent", "Server not responding", "Wait longer", "Docker" } })
            {
                Shut(); pc = new MadeUpPc(); pc.Says[Work.Docker] = (Answer)Enum.Parse(typeof(Answer), one[0]); Window0(); Install(); bool there = Title(one[1]) && Can("Back") && Can("Details"); Press("Details"); there &= Soon(() => Text("log") != null) && Can("Copy") && Can("Open log"); int had = pc.Did.Count; pc.Says.Remove(Work.Docker); Press(one[2]);
                Check(one[1] + ": " + one[2], there && (one[3] == null ? Soon(() => window.IsDisposed) : one[3] == "Restart required" ? Title(one[3]) && pc.Did.Count == had : Soon(() => pc.Did.Count > had && pc.Did[had] == one[3])));
            }
            Shut(); pc = new MadeUpPc(); pc.There.Fit = Answer.CannotRun; pc.There.Why = "32-bit Windows \u00B7 64-bit required"; Window0(); Open(); Press("Next"); Check("a PC that cannot is told so before anything is asked, with the one reason", Title("PC not compatible") && Text("under") == pc.There.Why && pc.All == "" && !Can("Details")); Press("Back"); Check("Back", Title(Folder));
        });

        Case("Something nobody thought of", p => { p.Says[Work.RomM] = Answer.Failed; p.Writes = "Port in use by another program"; }, delegate
        {
            Install(); Check("the part is named, and what stays", Title("Installation error") && Text("under") == "RomM start failed \u00B7 Games unchanged"); Check("what was written down stands there", Text("log").Contains("Starting RomM") && Text("log").Contains("Port in use by another program")); window.Setting.Clip = clipped.Add; Press("Copy"); Check("all of it can be copied", clipped.Last().Contains("Enabling virtualization") && clipped.Last().Contains("Starting RomM"));
            string reason = "error getting credentials - err: exec: \"docker-credential-desktop\": executable file not found in %PATH%, out: ``"; pc.Writes = reason; Press("Try again"); Soon(() => pc.Did.Count(d => d == "RomM") == 2 && Text("title") == "Installation error"); if (window.Part("log") == null) Press("Details"); Check("the reason stands first, and all of it", Soon(() => window.Part("log") != null) && System.Text.RegularExpressions.Regex.Replace(((Written)window.Part("log")).Read, @"\s+", " ").Substring(9).StartsWith(reason)); Soon(() => Can("Copy")); Press("Copy"); Check("and is in what is copied", clipped.Last().Contains(reason)); pc.Writes = "Port in use by another program";
            pc.Says.Clear(); int had = pc.Did.Count; Press("Try again"); Check("trying again begins at that part", Title(Account) && pc.Did[had] == "RomM"); pc.Has = null; Check("the server stops answering while the account is waited for", Title("Docker not running")); pc.Has = false; had = pc.Did.Count; Press("Open Docker"); Check("and is started again", Title(Account) && pc.Did.Skip(had).Take(2).SequenceEqual(new[] { "Docker", "RomM" }));
        });

        Case("Handhelds cannot reach it yet", p => { p.Has = true; p.There.PublicNetwork = "Home Wi-Fi"; }, delegate
        {
            Install(); Check("why, and what Allow means", Title(Blocked) && Text("under") == null && Row("Public network") == "Public network. \u201CHome Wi-Fi\u201D \u00B7 Allow only on a home network"); Check("Allow is the one orange button, and Enter's; nothing leads past it", Lit() == "Allow" && window.Part("Done") == null && Can("Back") && Can("Options"));
            pc.HoldsAllow = true; window.Key(Keys.Enter); Check("pressed, the page says at once that it waits for Windows, and moves", Text("title") == "Permission required" && Row("Windows prompt") == "Windows prompt. May be behind another window At work." && window.Part("Allow") == null); Press("Cancel"); Check("it can be taken back", Text("title") == Blocked && Can("Allow") && !pc.IsWanted); pc.Free.Set(); Watch(200, delegate { }); Check("a Yes that comes later changes nothing", Text("title") == Blocked && Text("warn") == null);
            pc.HoldsAllow = false; Press("Allow"); Check("allowed, the address is there", Soon(() => Text("field") == "192.0.2.20:8080") && pc.All.EndsWith("Allow"));
            Shut(); pc = new MadeUpPc { Has = true, Goes = false }; pc.There.PublicNetwork = "Work"; Window0(); Install(); Title(Blocked); Press("Allow"); Check("a network the PC's rules keep public: that is said, and the server is there all the same", Soon(() => Text("warn") == "Change failed") && Text("title") == Blocked && Text("under") == null && Can("Allow"));
            Shut(); pc = new MadeUpPc { Has = true }; pc.There.KeptOut = true; Window0(); Install(); Check("a private network, and the firewall all the same", Title(Blocked) && Row("Windows firewall") == "Windows firewall. Allow adds a rule" && Lit() == "Allow");
            Shut(); pc = new MadeUpPc { Goes = false }; Window0(); Install(); Check("where no browser opens, the address stands there", Soon(() => Text("under") == "Open in a browser:" && Text("field") == "localhost:8080") && Lit() == "Open again"); window.Setting.Clip = clipped.Add; Press("Copy"); Check("and can be copied", clipped.Last() == "localhost:8080");
            Shut(); pc = new MadeUpPc { Has = true }; pc.There.Guard = "Norton 360"; Window0(); Install(); Check("another security program is named, with the port", New0() && window.Every().Any(e => e.AccessibleName == "Norton 360 \u00B7 Allow port 8080"));
        });

        System.Console.WriteLine(); System.Console.WriteLine(passed + " passed, " + failed + " failed");
        return failed;
    }
}
