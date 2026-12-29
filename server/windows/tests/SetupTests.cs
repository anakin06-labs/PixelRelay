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
    static bool Title(string title) { return Soon(() => Text("title") == title); }
    static string Row(string name) { return Text("row " + name); }
    const string Terms = "I agree to Docker\u2019s terms", First = "What do you want to do?", Folder = "Your own game server", Next = "What happens next", Building = "Building your server", Ready = "Your server is ready", Account = "Make your account";
    static void Open() { Press("Set up server"); Soon(() => window.Setting.Here != At.Looking); }
    static void Install() { Open(); if (Text("title") == Folder) Press("Next"); if (Can(Terms)) Press(Terms); Press("Install"); }

    static void Case(string name, Action<MadeUpPc> with, Action body)
    {
        System.Console.WriteLine(); System.Console.WriteLine(name); pc = new MadeUpPc(); if (with != null) with(pc); choose = new string[0]; Window0();
        try { body(); } catch (Exception error) { Check("ran to its end: " + error, false); }
        Shut();
    }
    static void Window0()
    {
        desk = new Desk(null); helper = new Helper(); window = new PixelRelayHelper.Window(desk, helper, pc, false) { Quiet = true, StartPosition = FormStartPosition.Manual, Location = new Point(-5000, 0), ShowInTaskbar = false, Folders = (title, several) => choose, Says = delegate { }, Opens = delegate { }, Listens = () => false }; window.Setting.Every = 20; window.Show();
    }
    static void Shut() { pc.Holds = null; pc.Free.Set(); window.Setting.Dispose(); window.Dispose(); desk.Dispose(); helper.Dispose(); }

    [STAThread]
    static int Main()
    {
        Style.Scale = 1; List<string> clipped = new List<string>();

        Case("The whole way, from the first page to the games (A1 A31 A32 A37 A43 A65 A98 A102 A117 A118 A120 A124 D2 D3 D4 D13 D15 D16)", null, delegate
        {
            Check("the first page", Text("title") == First && Can("Copy games")); Open(); Check("where it goes", Title(Folder) && Text("field") == "C:\\RomM" && Text("hint") == "A new folder is made here. 420 GB free on this drive."); Press("Next"); Check("what happens next, each with its reason", Title(Next) && Row("Install Docker") == "Install Docker. The program your server runs in." && Text("under") == "Windows asks for your permission first. Then most of it runs by itself.");
            Check("nothing begins before Docker's terms are agreed to, and they are not ticked", !Can("Install") && Can(Terms) && pc.All == ""); Press("Read"); Check("they can be read", pc.All == "Open:Terms" && !Can("Install")); Press(Terms); Press(Terms); Check("the tick can be taken off", !Can("Install")); Press(Terms); Press("Install"); Check("then the account, which it waits for", Title(Account) && Text("under") == "Your server opened in the browser and guides you.");
            Check("each part was done once, in this order: " + pc.All, pc.All == "Open:Terms Permission Virtualization Docker RomM Network Open:Account"); Press("Open again"); Check("the browser can be opened again", Soon(() => pc.All.EndsWith("Open:Account Open:Account"))); pc.Has = true; Check("the account is seen by itself", Title(Ready)); Check("with the address", Text("field") == "192.0.2.20:8080" && Text("hint") == "The address can change. Set up server shows the current one.");
            window.Setting.Clip = clipped.Add; Press("Copy"); Check("Copy says that it did", Soon(() => Can("Copied")) && clipped.Last() == "192.0.2.20:8080" && Soon(() => Can("Copy"))); Check("Copy games leads on, with the server as the place", Press("Copy games") && window.Here == Page.Ends && Can("From PC"));
        });

        Case("The folder: what is wrong with it stands under it (A2 A6 A3 A9 A10 A11 A12 A13 A14 A15 A16 A28 D1)", p => p.There.LittleMemory = 6L << 30, delegate
        {
            Open(); Check("little memory is said, and stops nobody", Soon(() => window.Every().Any(e => e.AccessibleName == "This PC has 6.0 GB of memory. The server may be slow.")) && Can("Next")); Press("Change"); Check("no folder chosen: nothing changes", Text("field") == "C:\\RomM"); choose = new[] { "E:\\Games" };
            foreach (object[] one in new[] { new object[] { SpotIs.OtherProgram, "Another program\u2019s server is in this folder. Choose another folder.", false }, new object[] { SpotIs.Network, "Choose a drive of this PC.", false }, new object[] { SpotIs.Removable, "Choose a drive that stays in this PC.", false }, new object[] { SpotIs.NoRight, "You cannot write in this folder.", false }, new object[] { SpotIs.NotThere, "This folder is not there.", false }, new object[] { SpotIs.OnlySmallFiles, "This drive takes no file over 4 GB.", true }, new object[] { SpotIs.OneDrive, "OneDrive would copy your games to the internet. Choose a folder outside it.", true } })
            {
                pc.Its = new Spot { Folder = "E:\\Games", Free = 90L << 30, Is = (SpotIs)one[0] }; Press("Change"); string says = (string)one[1]; bool goes = (bool)one[2]; Check(one[0] + ": " + says, Soon(() => Text("warn") == says) && Text("field") == "E:\\Games" && Can("Next") == goes);
            }
            const long GB = 1L << 30; foreach (object[] one in new[] { new object[] { 5 * GB - 1, 90 * GB, "This drive is nearly full: 5.0 GB free. Choose another.", false }, new object[] { 5 * GB, 90 * GB, "5.0 GB free on this drive.", true }, new object[] { 20 * GB - 1, 90 * GB, "20 GB free on this drive.", true }, new object[] { 20 * GB, 90 * GB, null, true }, new object[] { 90 * GB, 5 * GB - 1, "C: is nearly full: 5.0 GB free. Docker goes there.", false }, new object[] { 90 * GB, 12 * GB, "Docker itself goes on C:. 12 GB free.", true }, new object[] { 90 * GB, 20 * GB, null, true } })
            {
                pc.Its = new Spot { Folder = "E:\\Games " + one[0] + one[1], Free = (long)one[0], DockerFree = (long)one[1] }; Press("Change"); string says = (string)one[2]; bool goes = (bool)one[3]; Check(Words.Size((long)one[0]) + " there, " + Words.Size((long)one[1]) + " for Docker: " + (says ?? "nothing in orange"), Soon(() => Text("field") == pc.Its.Folder) && Text("warn") == says && Can("Next") == goes);
            }
            pc.Its = new Spot { Folder = "C:\\Games", Free = 3 * GB, DockerFree = 3 * GB }; Press("Change"); Check("another folder is not named where it would not help", Soon(() => Text("warn") == "C: is nearly full: 3.0 GB free. Docker goes there.") && !Can("Next")); pc.Its = new Spot { Folder = "E:\\Games", Free = 90 * GB, DockerFree = 20 * GB }; Press("Change"); Soon(() => Text("field") == "E:\\Games");
            Check("where Docker goes is said", window.Every().Any(e => e.AccessibleName == "Docker itself goes on C:. 20 GB free."));
            pc.Its = new Spot { Folder = "E:\\Games\\RomM", Free = 90L << 30 }; Press("Change"); Check("the folder that is really used is the one that stands there", Soon(() => Text("field") == "E:\\Games\\RomM" && Text("warn") == null)); Check("Back leads to the first page", Press("Back") && Text("title") == First);
        });

        Case("A server that is there already (A4 A19 A20 C10 C11 D17)", p => { p.There.Server = "C:\\RomM"; p.There.Virtualization = p.There.Docker = true; p.There.AsksForFeatures = p.There.AsksForNetwork = false; }, delegate
        {
            Open(); Check("stopped, it only has to be started", Title(Next) && Can("Start") && !Can("Install") && Row("Install RomM").EndsWith("Done.") && window.Part(Terms) == null); Press("Back"); Check("its folder says so", Text("hint").StartsWith("Your server is here already.")); choose = new[] { "D:\\RomM" }; pc.Its = new Spot { Folder = "D:\\RomM" }; Press("Change"); Soon(() => Text("field") == "D:\\RomM"); Press("Next");
            Check("another folder: which one is meant is asked", Title("You have a server already") && Row("Use it") == "Use it. It is in C:\\RomM. Nothing in it is changed."); Press("Back"); Press("Next"); Press("New one"); Check("a new one", Title(Next) && Can("Install")); Press("Back"); Press("Next"); Press("Use it"); Check("or the one that is there", Can("Start")); pc.Has = true; Press("Start"); Check("started, it is ready, and nothing was installed or asked: " + pc.All, Title(Ready) && pc.All == "Docker RomM Network");
            Shut(); pc = new MadeUpPc { Has = true }; pc.There = new Standing { Server = "C:\\RomM", Virtualization = true, Docker = true, Runs = true, Account = true, AsksForFeatures = false, AsksForNetwork = false, Address = "192.0.2.20:8080" }; Window0(); Open(); Check("while it runs all four are ticked", Title(Next) && Row("Make your account").EndsWith("Done.") && Can("Next")); Press("Back"); Check("a second one beside it is not offered", Text("title") == First); Open(); Press("Next"); Check("and it leads to the address, with nothing done", Title(Ready) && pc.All == "");
        });

        Case("Another Docker, and an old server's data (A21 A85)", p => p.There.OtherDocker = true, delegate
        {
            Open(); Press("Next"); Check("which one is asked", Title("You have another Docker") && Can("Use it")); Press("Use it"); Check("the one that is there", Title(Next)); Press("Back"); Press("Next"); Press("Install it"); Check("or Docker Desktop beside it", Title(Next)); Press(Terms); Press("Install"); Title(Account); Check("what was chosen was handed over", pc.Remembered.OwnDocker);
            Shut(); pc = new MadeUpPc(); pc.There.OldData = true; Window0(); Open(); Press("Next"); Check("the old one cannot be used, and nothing of it is deleted", Title("An old server\u2019s data is still in Docker") && window.Part("Use it") == null && Row("Set up another").Contains("Nothing is deleted.")); Press("New one"); Check("another one", Title(Next) && pc.All == "");
        });

        Case("What is written down has no name of the Windows user in it", null, delegate
        {
            string name = Environment.UserName, home = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile); string clean = Setup.Clean("run " + home.ToUpperInvariant() + "\\AppData\\x.exe for " + name + ", done"); Check("neither by its folder nor by itself", clean == "run %USERPROFILE%\\AppData\\x.exe for (user), done"); Check("a longer word that begins with it stays", Setup.Clean(name + "xyz") == name + "xyz");
        });

        Case("The options say what they mean, and are kept (A38 A41 A113 A125 D5)", null, delegate
        {
            Open(); Press("Next"); Press("Options"); Check("each has its line", Row("Let my handhelds connect") == "Let my handhelds connect. Devices on your home network can reach the server. Off: only this PC can."); Press("Let my handhelds connect"); Press("Start with Windows"); Press("Back"); Press("Options"); Check("off stays off", (window.Part("Start with Windows").AccessibilityObject.State & AccessibleStates.Checked) == 0); Press("Back"); Press(Terms); pc.Has = true; Press("Install");
            Check("then no address for a handheld is given", Title(Ready) && Text("under") == "Only this PC can reach it, as you chose." && Text("field") == "localhost:8080" && window.Every().Any(e => e.AccessibleName == "After a restart, choose Set up server to start it.")); Check("what was chosen was handed over", !pc.Remembered.Handhelds && !pc.Remembered.StartWithWindows);
            Shut(); pc = new MadeUpPc(); pc.There = new Standing { Server = "C:\\RomM", Virtualization = true, Docker = true, Ours = false, OnlyHere = true, AsksForFeatures = false }; Window0(); Open(); Check("a server that somebody else set up keeps who can reach it", Text("under") == "Your server is there. It only has to start."); Press("Options"); Check("so there is one switch", Can("Start with Windows") && window.Part("Let my handhelds connect") == null && Text("under") == "You can leave it on.");
            Shut(); pc = new MadeUpPc(); pc.There.AsksForFeatures = false; Window0(); Open(); Press("Next"); Check("Windows would be asked for the handhelds alone", Text("under").StartsWith("Windows asks")); Press("Options"); Press("Let my handhelds connect"); Press("Back"); Check("without them it is not", Text("under") == "Most of it runs by itself.");
            Shut(); pc = new MadeUpPc { Has = true }; pc.There.Address = null; Window0(); Install(); Check("without a network it says so", Title(Ready) && Text("under") == "This PC is not in a network. Your handhelds reach the server once it is." && Text("field") == "localhost:8080");
        });

        Case("Windows' question (A36 A44 A45 A46 D6)", p => p.Holds = Work.Permission, delegate
        {
            Install(); Check("while it waits, where to look is said", Title("Windows asks you") && Row("Waiting for your permission").Contains("behind another window")); Press("Cancel"); Check("Cancel leads back", Title(Next)); pc.Free.Set(); Thread.Sleep(200); Check("a Yes that comes later begins nothing", pc.All == "Permission" && Title(Next));
            Shut(); pc = new MadeUpPc(); pc.Says[Work.Permission] = Answer.Refused; Window0(); Install(); Check("a No is no fault", Title("Windows needs your permission") && Text("under") == "Nothing was changed."); Check("nothing was begun, so nothing goes on by itself next time", !pc.Remembered.Begun); pc.Says.Clear(); Press("Try again"); Check("and it can be asked again", Title(Account) && pc.All.StartsWith("Permission Permission Virtualization"));
            Shut(); pc = new MadeUpPc(); pc.There.AsksForAdministrator = true; Window0(); Open(); Press("Next"); Check("somebody else's password is said before", Text("under").StartsWith("Windows asks for an administrator\u2019s password first."));
        });

        Case("A restart, and going on after it (A57 A60 A61 A74 C6 C7 D7 D8)", p => p.Says[Work.Virtualization] = Answer.Restart, delegate
        {
            Install(); Check("why, and what to do", Title("Restart your PC") && Text("under") == "Windows needs it to turn on virtualization." && Row("Restart, do not shut down") != null); pc.Goes = false; Press("Restart now"); Check("refused, it says how", Soon(() => Text("warn") == "Windows did not restart. Restart it yourself from the Start menu.") && pc.All.EndsWith("Restart")); Kept kept = pc.Remembered; Press("Later"); Check("Later closes the program", Soon(() => window.IsDisposed));
            Shut(); pc = new MadeUpPc { Remembered = kept }; pc.Says[Work.Virtualization] = Answer.Restart; Window0(); Press("Set up server"); Check("opened without a restart it is there again, after one press", Title("Restart your PC"));
            Shut(); pc = new MadeUpPc { Remembered = kept }; pc.There.Virtualization = true; pc.There.AsksForFeatures = pc.There.AsksForNetwork = false; Window0(); Check("nothing goes on by itself", Text("title") == First && pc.All == ""); Press("Set up server"); Check("after it, it goes on with Docker: " + pc.All, Title(Account) && pc.All.StartsWith("Docker RomM"));
            Shut(); pc = new MadeUpPc(); pc.Says[Work.Docker] = Answer.RestartForDocker; Window0(); Install(); Check("Docker may need one too", Title("Restart your PC") && Text("under") == "Docker needs it.");
        });

        Case("Virtualization is off in the PC itself (A48 A50 A51 A52 D9 D10)", p => p.Says[Work.Virtualization] = Answer.Bios, delegate
        {
            Install(); Check("what to look for", Title("Turn on virtualization") && Row("Look for \u201CVirtualization\u201D") != null && Row("Press Restart") == "Press Restart. Your PC restarts and opens the BIOS. Take a photo of this page first." && Text("hint") == "Is this PC encrypted? Have its recovery key ready."); Press("Back"); Check("Back", Title(Next)); Press("Install"); Title("Turn on virtualization"); Press("Restart"); Check("it restarts into it", Soon(() => pc.All.EndsWith("RestartIntoBios")));
            Kept kept = pc.Remembered; Shut(); pc = new MadeUpPc { Remembered = kept }; pc.There.OpensBios = false; pc.Says[Work.Virtualization] = Answer.Bios; Window0(); Press("Set up server"); Check("back from it and still off, that is said, and the keys where no restart leads there", Title("It is still off") && Row("Press Restart").Contains("F2, F10 or Del"));
        });

        Case("Windows takes its time (A53)", p => p.Holds = Work.Virtualization, delegate
        {
            window.Setting.Still = 300; Install(); Check("at first nothing is said of it", Title(Building) && Text("under") == "You can keep using this PC."); Check("after a while it says that Windows is still working", Soon(() => Text("under") == "Windows is still working. You can keep using this PC.")); pc.Holds = null; pc.Free.Set(); Check("and it goes on when Windows is done", Title(Account));
        });

        Case("The account is waited for, however long, also after the program was closed (A115 A122 C9)", null, delegate
        {
            Install(); Title(Account); Thread.Sleep(600); Application.DoEvents(); window.Refresh0(); Check("thirty looks later it still waits", Text("title") == Account && !pc.All.Contains("Restart")); Kept kept = pc.Remembered; Shut(); pc = new MadeUpPc { Remembered = kept }; pc.There = new Standing { Server = "C:\\RomM", Virtualization = true, Docker = true, Runs = true, AsksForFeatures = false, AsksForNetwork = false, Address = "192.0.2.20:8080" }; Window0(); Press("Set up server"); Check("one press leads back to it, and nothing is done again", Title(Account) && pc.All == "Open:Account"); pc.There.Account = true; pc.Has = true; Check("then it is ready", Title(Ready) && Text("field") == "192.0.2.20:8080" && !pc.Remembered.Begun);
            pc.There.Address = "192.0.2.77:8080"; kept = pc.Remembered; Standing there = pc.There; Shut(); pc = new MadeUpPc { Remembered = kept, There = there, Has = true }; Window0(); Open(); Press("Next"); Check("the address of another day is that day's", Title(Ready) && Text("field") == "192.0.2.77:8080");
        });

        Case("Docker wants an answer (A80 A86 A88 A89 A92 D11 D12)", p => { p.Holds = Work.Docker; p.DockerAsks = Asking.Answer; }, delegate
        {
            Install(); Check("what it may ask", Title("Docker needs an answer") && Row("To accept its terms").Contains("You agreed to them")); Press("Show Docker"); Check("its window comes", Soon(() => pc.All.EndsWith("Open:Docker"))); pc.DockerAsks = Asking.Nothing; Check("answered, it goes on by itself", Title(Building)); pc.DockerAsks = Asking.Start; Check("paused, that is said", Title("Docker is paused") && Can("Show Docker")); pc.DockerAsks = Asking.OrderedSignIn; Check("a sign-in that is ordered is not called one to skip", Title("Docker needs an answer") && !Row("To sign in").Contains("skip")); Press("Cancel"); Check("and there is a way out", Title("Stop here?"));
        });

        Case("Stop asks first, and says what stays (A64 A91 A106 A107 A108 C20 C21 C23 D6 D14)", p => p.Holds = Work.Docker, delegate
        {
            Install(); Title(Building); Check("Docker is at work, the rest waits", Row("Turn on virtualization").EndsWith("Done.") && Row("Install Docker").EndsWith("At work.") && Text("progress") == "40 percent"); Press("Cancel"); Check("what is done, and what goes on", Title("Stop here?") && Row("Virtualization is on") != null && Row("Docker is being installed").Contains("Windows finishes this, also if you stop."));
            pc.Free.Set(); Check("the part that ran comes to its end, and nothing new begins while it is asked", Soon(() => Row("Docker is on this PC") != null) && !pc.All.Contains("RomM")); Press("Go on"); Check("Go on", Title(Account) && pc.All.Contains("Docker RomM Network"));
            Shut(); pc = new MadeUpPc { Holds = Work.Docker }; Window0(); Install(); Title(Building); Press("Cancel"); Press("Stop"); Check("Stop leads back, where the part still runs", Title(Next) && Row("Install Docker").Contains("This still runs to its end.")); Press("Install"); Check("Install again joins it, and begins nothing twice", Title(Building)); pc.Free.Set(); Title(Account); Check(pc.All, pc.All == "Permission Virtualization Docker RomM Network Open:Account");
            Shut(); pc = new MadeUpPc { Holds = Work.Docker }; Window0(); Install(); Title(Building); window.Close(); Check("closing the window asks as well", !window.IsDisposed && Title("Stop here?")); Press("Go on"); Check("Go on keeps it open", Title(Building) && !window.IsDisposed); window.Close(); Title("Stop here?"); Press("Stop"); Check("Stop closes it", Soon(() => window.IsDisposed));
            Shut(); pc = new MadeUpPc { Holds = Work.Docker }; Window0(); Install(); Title(Building); Check("the PC is kept awake while it works", pc.Wakes == 1); Check("when Windows shuts down nobody is asked", !window.AsksFirst(CloseReason.WindowsShutDown) && Text("title") == Building && window.AsksFirst(CloseReason.UserClosing)); Kept left = pc.Remembered; Check("and it is known where it was", left.Begun && left.Agreed); Title("Stop here?"); Press("Go on"); pc.Free.Set(); Title(Account); Check("while it waits for the player the PC may sleep", pc.Wakes == 0);
            Shut(); pc = new MadeUpPc(); Window0(); Install(); Title(Account); Press("Close"); Check("while the account is waited for it closes at once", Soon(() => window.IsDisposed));
        });

        Case("Every known problem has its page and its way on (A22 A23 A24 A27 A29 A47 A63 A67 A68 A69 A70 A72 A73 A81 A82 A84 A87 A90 A100 A103)", null, delegate
        {
            foreach (string[] one in new[] { new[] { "WindowsTooOld", "Windows is too old for Docker", "Windows Update", "Open:Update" }, new[] { "Forbidden", "Your organization does not allow it", "Close", null }, new[] { "NoVirtualization", "Virtualization does not start", "Try again", "Docker" }, new[] { "NoInternet", "No internet", "Try again", "Docker" }, new[] { "OtherInstallation", "Another installation is running", "Try again", "Docker" }, new[] { "Full", "C: is full", "Try again", "Docker" },
                new[] { "DockerForWindows", "Docker is set to Windows programs", "Switch", "Switch" }, new[] { "DockerTooOld", "Docker is too old", "Show Docker", "Open:Docker" }, new[] { "DockerNoEntry", "Docker does not let you in", "Close", null }, new[] { "DockerClosed", "Docker was closed", "Open Docker", "Docker" }, new[] { "DockerSilent", "Docker does not start", "Restart now", "Restart" }, new[] { "DownloadBusy", "Docker\u2019s download page is busy", "Try again", "Docker" }, new[] { "RommSilent", "Your server does not answer yet", "Wait longer", "Docker" } })
            {
                Shut(); pc = new MadeUpPc(); pc.Says[Work.Docker] = (Answer)Enum.Parse(typeof(Answer), one[0]); Window0(); Install(); bool there = Title(one[1]) && Can("Back") && Can("Details"); Press("Details"); there &= Soon(() => Text("log") != null) && Can("Copy") && Can("Open log"); int had = pc.Did.Count; pc.Says.Remove(Work.Docker); Press(one[2]);
                Check(one[1] + ": " + one[2], there && (one[3] == null ? Soon(() => window.IsDisposed) : Soon(() => pc.Did.Count > had && pc.Did[had] == one[3])));
            }
            Shut(); pc = new MadeUpPc(); pc.There.Fit = Answer.CannotRun; pc.There.Why = "It has 32-bit Windows. Docker needs 64-bit."; Window0(); Open(); Press("Next"); Check("a PC that cannot is told so before anything is asked, with the one reason", Title("This PC cannot run it") && Text("under") == pc.There.Why && pc.All == "" && !Can("Details")); Press("Back"); Check("Back", Title(Folder));
        });

        Case("Something nobody thought of (A54 A75 A76 A104 A123)", p => { p.Says[Work.RomM] = Answer.Failed; p.Writes = "The port is used by another program"; }, delegate
        {
            Install(); Check("the part is named, and what stays", Title("Something went wrong") && Text("under") == "RomM could not be started. Your games were not touched."); Check("what was written down stands there", Text("log").Contains("Starting RomM") && Text("log").Contains("The port is used by another program")); window.Setting.Clip = clipped.Add; Press("Copy"); Check("all of it can be copied", clipped.Last().Contains("Turning on virtualization") && clipped.Last().Contains("Starting RomM"));
            pc.Says.Clear(); int had = pc.Did.Count; Press("Try again"); Check("trying again begins at that part", Title(Account) && pc.Did[had] == "RomM"); pc.Has = null; Check("the server stops answering while the account is waited for", Title("Docker was closed")); pc.Has = false; had = pc.Did.Count; Press("Open Docker"); Check("and is started again", Title(Account) && pc.Did.Skip(had).Take(2).SequenceEqual(new[] { "Docker", "RomM" }));
        });

        Case("Handhelds cannot reach it yet (A40 A42 A111 A112 A119)", p => { p.Has = true; p.There.PublicNetwork = "Home Wi-Fi"; }, delegate
        {
            Install(); Check("why, and what Allow means", Title(Ready) && Text("under") == "But your handhelds cannot reach it yet." && Row("Allow this network") == "Allow this network. Windows treats \u201CHome Wi-Fi\u201D as public. Allow it only if this is your own network."); Press("Allow"); Check("allowed, the address is there", Soon(() => Text("field") == "192.0.2.20:8080") && pc.All.EndsWith("Allow"));
            Shut(); pc = new MadeUpPc { Has = true, Goes = false }; pc.There.PublicNetwork = "Work"; Window0(); Install(); Title(Ready); Press("Allow"); Check("a network the PC's rules keep public: that is said, and the server is there all the same", Soon(() => Text("warn") == "Windows did not change it.") && Can("Allow") && Can("Copy games"));
            Shut(); pc = new MadeUpPc { Has = true }; pc.There.KeptOut = true; Window0(); Install(); Check("a private network, and the firewall all the same", Title(Ready) && Row("Let handhelds in") == "Let handhelds in. Windows\u2019 firewall keeps them out." && Can("Allow"));
            Shut(); pc = new MadeUpPc { Goes = false }; Window0(); Install(); Check("where no browser opens, the address stands there", Soon(() => Text("under") == "Your browser did not open. Type this address in it:" && Text("field") == "localhost:8080")); window.Setting.Clip = clipped.Add; Press("Copy"); Check("and can be copied", clipped.Last() == "localhost:8080");
            Shut(); pc = new MadeUpPc { Has = true }; pc.There.Guard = "Norton 360"; Window0(); Install(); Check("another security program is named, with the port", Title(Ready) && window.Every().Any(e => e.AccessibleName == "If a handheld does not find it, allow port 8080 in Norton 360."));
        });

        System.Console.WriteLine(); System.Console.WriteLine(passed + " passed, " + failed + " failed");
        return failed;
    }
}
