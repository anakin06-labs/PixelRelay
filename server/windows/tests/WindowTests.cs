// Tests for what the window does: the real window, on no display's place, pressed by its parts and its keys. Folders are chosen by
// the test in the place of Windows' own windows. The cable is tried through Windows' real Shell, on folders of this PC.
//   WindowTests.exe <work folder>     runs the tests; the exit code is the number that failed
using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Linq;
using System.Net;
using System.Threading;
using System.Windows.Forms;
using PixelRelayHelper;

sealed class StandInCable : ICable
{
    public readonly List<StandIn> There = new List<StandIn>(); public readonly List<StandIn> All = new List<StandIn>(); public string Chosen, Why;
    public List<Device> Look() { return There.Select(s => new Device { Name = s.Root.Substring(Places.Handheld.Length), Root = s.Root }).ToList(); }
    public string Choose(IntPtr owner, Device on, out string why) { why = Chosen == null ? Why : null; return Chosen; }
    public IPlace Of(string path) { return All.FirstOrDefault(s => (path + "\\").StartsWith(s.Root + "\\")); }
    public void Dispose() { }
}

static class WindowTests
{
    static string work, home, pile, roms; static int passed, failed, cases; static Desk desk; static Helper helper; static PixelRelayHelper.Window window; static StandInCable cable; static MadeUpPc pc; static readonly List<Stick> sticks = new List<Stick>(); static string opened; static string[] choose = new string[0]; static string said;
    static void Check(string what, bool ok) { if (ok) passed++; else failed++; System.Console.WriteLine((ok ? "  ok    " : "  FAIL  ") + what); }
    static byte[] Game(int size, int n) { byte[] all = new byte[size]; new Random(n).NextBytes(all); new byte[] { 0x24, 0xFF, 0xAE, 0x51 }.CopyTo(all, 4); all[0xB2] = 0x96; return all; }
    static byte[] Boy(int n) { byte[] all = new byte[4096]; new Random(n).NextBytes(all); new byte[] { 0xCE, 0xED, 0x66, 0x66 }.CopyTo(all, 0x104); all[0x143] = 0; return all; }
    static string Put(string root, string path, byte[] data) { string at = Path.Combine(root, path.Replace('/', '\\')); Directory.CreateDirectory(Path.GetDirectoryName(at)); File.WriteAllBytes(@"\\?\" + at, data); return at; }
    static List<string> Tree(string root) { return Places.Walk(root, null, null).Select(e => e.Path.Substring(root.Length + 1).Replace('\\', '/')).OrderBy(p => p, StringComparer.Ordinal).ToList(); }
    static bool Soon(Func<bool> so) { for (int i = 0; i < 1000; i++) { Application.DoEvents(); window.Refresh0(); if (so()) { /* It may have come about after the page was looked at. */ window.Refresh0(); return true; } Thread.Sleep(10); } System.Console.WriteLine("        " + window.Here + ": " + window.Told); return false; }
    static Pressed Part(string name) { return window.Part(name) as Pressed; }
    static bool Press(string name) { Pressed one = Part(name); if (one == null || !one.Enabled) { System.Console.WriteLine("        nothing to press: " + name); return false; } one.Press(); return true; }
    [System.Runtime.InteropServices.DllImport("user32.dll")] static extern IntPtr SendMessage(IntPtr window, int what, IntPtr w, IntPtr l);
    /// <summary>A key pressed on what the keyboard is on.</summary>
    static void Type(Keys key) { SendMessage(window.ActiveControl.Handle, 0x100, (IntPtr)key, IntPtr.Zero); }
    delegate bool Each(IntPtr window, IntPtr l);
    [System.Runtime.InteropServices.DllImport("user32.dll")] static extern bool EnumThreadWindows(uint thread, Each each, IntPtr l);
    [System.Runtime.InteropServices.DllImport("kernel32.dll")] static extern uint GetCurrentThreadId();
    static List<ListBox> Lists() { List<ListBox> all = new List<ListBox>(); EnumThreadWindows(GetCurrentThreadId(), delegate(IntPtr one, IntPtr l) { ToolStripDropDown open = Control.FromHandle(one) as ToolStripDropDown; if (open != null && open.Visible) all.AddRange(open.Controls.OfType<Control>().SelectMany(c => c.Controls.OfType<ListBox>())); return true; }, IntPtr.Zero); return all; }
    /// <summary>Makes a folder a way to another one. To take that way away is to pull out a drive: it works at once, also while files below it are open.</summary>
    static void Join(string folder, string to) { using (System.Diagnostics.Process made = System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo("cmd.exe", "/c mklink /J \"" + folder + "\" \"" + to + "\"") { UseShellExecute = false, CreateNoWindow = true, RedirectStandardOutput = true })) { made.StandardOutput.ReadToEnd(); made.WaitForExit(); if (made.ExitCode != 0) throw new IOException("not joined: " + folder); } }
    /// <summary>A folder is moved away, as soon as the copying lets go of it for a moment.</summary>
    static void Moved(string from, string to) { for (int i = 0; i < 4000; i++) { try { Directory.Move(from, to); return; } catch (IOException) { Thread.Sleep(1); } catch (UnauthorizedAccessException) { Thread.Sleep(1); } } throw new IOException("held all the time: " + from); }
    static int Fetching() { return Directory.GetDirectories(Path.GetTempPath(), "PixelRelay-Helper-????????").Length; }
    /// <summary>Whether one of the page's lines says this.</summary>
    static bool Said(string text) { return window.Every().Any(p => (p.AccessibleName ?? "").Contains(text)); }
    static bool Can(string name) { return Part(name) != null && Part(name).Enabled; }

    static Dictionary<string, string> Sums(string root) { return Tree(root).ToDictionary(p => p, p => Convert.ToBase64String(Places.Sum(ThisPc.Itself, Path.Combine(root, p.Replace('/', '\\')), delegate { }))); }
    static bool Same(Dictionary<string, string> a, Dictionary<string, string> b, string but) { return a.Count == b.Keys.Count(k => but == null || !k.EndsWith(but)) && a.All(x => b.ContainsKey(x.Key) && b[x.Key] == x.Value); }

    /// <summary>One side of the way, as a player chooses it: its kind, and for a PC or a handheld its folder.</summary>
    static void Side(string side, string kind, string handheld) { Press(side + " " + kind); if (kind == "Server") return; Press(side + " Browse"); if (kind == "Handheld") { Soon(() => Part(handheld) != null); Press(handheld); } }
    /// <summary>From the first page to what was found.</summary>
    static bool Way(string from, string to, string handheld = null)
    {
        if (window.Here == Page.Start) Press("Transfer games"); if (from == "PC" && to == "Server") { if (window.Here == Page.Work) Press(Can("Add more") ? "Add more" : "Back"); if (window.Here == Page.Ends) Press("Back"); if (window.Here == Page.Games) Press("Add to server"); return Press("Browse This PC") && window.Here == Page.Work; }
        if (window.Here == Page.Source) Press("Back"); if (window.Here == Page.Work && Can("Add more")) { Press("Add more"); Press("Back"); } if (window.Here == Page.Games) Press("Sync with handheld"); Side("From", from, handheld); Side("To", to, handheld); return Soon(() => Can("Find games")) && Press("Find games");
    }
    static bool CanCopy() { return Can("Copy") || Can("Copy games"); }
    static bool Copy() { return Press(Can("Copy") ? "Copy" : "Copy games"); }
    /// <summary>To the page with from and to.</summary>
    static void Sync() { Press("Transfer games"); Press("Sync with handheld"); }
    static string Text(string part) { return window.Part(part) == null ? null : window.Part(part).AccessibleName; }

    static void Case(string name, Action body)
    {
        System.Console.WriteLine(); System.Console.WriteLine(name);
        home = Path.Combine(work, (++cases).ToString()); pile = Path.Combine(home, "My games"); roms = Path.Combine(home, "RomM", "library", "roms"); Directory.CreateDirectory(pile); Directory.CreateDirectory(roms); choose = new[] { pile }; said = opened = null; pc = new MadeUpPc(); Drawn.Framed = false;
        cable = new StandInCable(); sticks.Clear(); desk = new Desk(cable) { Drives0 = () => sticks.ToList() }; helper = new Helper { SilenceBeforeHello = 1500 }; helper.Listen(IPAddress.Loopback, 0); desk.Server = helper.Folder = GamesFolder.Of(roms);
        Window0(null);
        try { body(); } catch (Exception error) { Check("ran to its end: " + error, false); }
        window.Close(); window.Dispose();
    }
    static void Window0(Memory memory)
    {
        window = new PixelRelayHelper.Window(desk, helper, pc, false, memory) { Quiet = true, StartPosition = FormStartPosition.Manual, Location = new Point(-5000, 0), ShowInTaskbar = false, Folders = (title, several, begins) => choose, Says = what => said = what, Opens = what => opened = what, Listens = () => true }; window.Show();
    }

    [STAThread]
    static int Main(string[] options)
    {
        work = Path.GetFullPath(options[0]); Style.Scale = 1;

        Case("From a folder on the PC to the server (B33 B37 B38 B39 B48 B58)", delegate
        {
            for (int n = 0; n < 5; n++) Put(pile, "gba/Game " + n + ".gba", Game(5000 + n, n)); Put(pile, "Boy.gb", Boy(1)); Put(pile, "misc/what.bin", Enumerable.Repeat((byte)200, 5000).ToArray()); Put(pile, "empty.gba", new byte[0]); Put(roms, "gba/There.gba", Game(5000, 0));
            Dictionary<string, string> before = Sums(pile); Check("the first page waits", window.Here == Page.Start && Can("Set up server") && Can("Transfer games")); Way("PC", "Server"); Check("it says that it looks", window.Told.Contains("Searching") || window.Told.Contains("5 games")); Check("and then what it found", Soon(() => window.Told.Contains("5 games"))); Check("from and to are said", window.Told.Contains(pile) && window.Told.Contains("Server, " + Path.GetDirectoryName(roms)) && window.Told.Contains(" free"));
            Check("each console with its games", window.Part("console gba").AccessibleName == "Game Boy Advance, 4 games" && window.Part("console gb").AccessibleName == "Game Boy, 1 game"); Check("nothing was copied by that", Tree(roms).Count == 1);
            Check("one folder has a question, and one file stays", Text("folders") == "1 folder to check" && Text("files") == "1 file not included"); Check("what is there already is said", Text("have") == "1 already on server"); Check("the files with their reasons", Press("Show files") && Soon(() => window.Here == Page.Check && window.Told.Contains("1 file not included") && Said("empty.gba, Empty")) && window.Part(Path.Combine(pile, "misc")) == null && Press("Back")); Check("and the folders", Press("Show folders") && Soon(() => window.Here == Page.Check && window.Told.Contains("1 folder to check"))); Choice choice = window.Part(Path.Combine(pile, "misc")) as Choice; Check("one of them is a question", choice != null && choice.AccessibleName == "Console for misc, not chosen");
            desk.Answer(Path.Combine(pile, "misc"), "atari2600"); desk.Look(); Check("back", Press("Back") && Soon(() => window.Here == Page.Work && window.Told.Contains("6 games"))); Check("then only the file is left", Text("folders") == null && Text("files") == "1 file not included");
            Check("copied", Copy() && Soon(() => window.Told.Contains("6 copied"))); Check("each in its folder", Tree(roms).SequenceEqual(new[] { "atari2600/what.bin", "gb/Boy.gb", "gba/Game 1.gba", "gba/Game 2.gba", "gba/Game 3.gba", "gba/Game 4.gba", "gba/There.gba" })); Check("the player's files are where they were, unchanged", Same(before, Sums(pile), null));
            Check("RomM has to look before it shows them; where its address is not known there is no button", window.Told.Contains("Scan required") && !Can("Open RomM") && Can("Close") && Text("files") == "1 file not included"); Check("Add more leads to where from", Press("Add more") && window.Here == Page.Source && window.Told.StartsWith("From Games from, Not selected")); Check("where all is there already, that is said", Press("Browse This PC") && Soon(() => window.Told.Contains("0 games") && Text("nothing") != null) && !CanCopy() && Text("nothing") == "No games to copy \u00B7 6 already on server");
        });

        Case("Where the games come from: places that are always there, and drives and handhelds that appear by themselves", delegate
        {
            window.Kinds = folder => folder.StartsWith(home) ? Place0.Usb : Place0.ThisPc; List<string> began = new List<string>(); window.Folders = (title, several, begins) => { began.Add(begins); return choose; }; Press("Transfer games"); Check("two ways", window.Every().OfType<Card>().Select(c => c.AccessibleName).SequenceEqual(new[] { "Add to server. From a folder, drive or NAS", "Sync with handheld. Games only \u00B7 Upload or download" })); Press("Add to server");
            Check("this PC and the network, and a place for a drive", Text("site This PC") == "This PC, Folder on any drive" && Text("site Network") == "Network, NAS or shared folder" && Text("site USB drive") == "USB drive, Appears when connected" && Text("connected") == "Connected devices, Searching"); choose = new string[0]; Press("Browse Network"); Check("Windows' window begins in the network, and with nothing chosen nothing changes", began.Last() == PixelRelay.FolderWindow.Network && window.Here == Page.Source);
            StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")); cable.All.Add(pocket); sticks.Add(new Stick { Name = "SANDISK (E:)", Root = @"E:\" }); cable.There.Add(pocket); Check("a drive and a handheld appear, and open nothing", Soon(() => Text("site SANDISK (E:)") == "SANDISK (E:), USB drive, Connected" && Text("site Pocket Duo") == "Pocket Duo, Handheld, Connected") && window.Part("site USB drive") == null && window.Here == Page.Source);
            Put(pile, "A.gba", Game(5000, 1)); choose = new[] { pile }; Press("Browse E:\\"); Check("it begins on that drive, and the bar says what kind of place it is", began.Last() == @"E:\" && Soon(() => window.Told.Contains("1 game")) && window.Told.StartsWith("From USB drive, " + pile)); Press("Back"); Check("Back leads to the choice", window.Here == Page.Source); Press("Open sync " + pocket.Root); Check("a handheld leads to its own way", window.Here == Page.Ends);
        });

        Case("A folder that cannot be the source is said, and nothing is looked through", delegate
        {
            choose = new[] { roms }; Way("PC", "Server"); Check("the server's own library", Text("nothing") == "Source is the server library" && desk.View.Stage == Stage.Idle && !CanCopy()); choose = new[] { Environment.GetEnvironmentVariable("SystemDrive") + "\\" }; Way("PC", "Server"); Check("the whole drive of Windows", Text("nothing") == "Entire drive not supported" && desk.View.Stage == Stage.Idle);
        });

        Case("Without a server the way to one stands there, and the games follow", delegate
        {
            desk.Server = null; Press("Transfer games"); Check("both ways to a server", Text("under") == "Server required" && window.Every().OfType<Card>().Select(c => c.Name).SequenceEqual(new[] { "Set up server", "Connect server" })); desk.Server = GamesFolder.Of(roms); Check("one that is found meanwhile is enough", Soon(() => Can("Add to server"))); desk.Server = null; window.Refresh0(); Press("Connect server"); Check("and it leads there", Text("title") == "Connect server");
        });

        Case("Looking is said with its count, and one game that cannot be read is no reason for the others to stay (B31 B52)", delegate
        {
            for (int n = 0; n < 400; n++) Put(pile, "many/n" + n + ".gba", Game(3000, n)); HashSet<string> counts = new HashSet<string>(); Way("PC", "Server"); Soon(() => { System.Text.RegularExpressions.Match m = System.Text.RegularExpressions.Regex.Match(window.Told, "Searching \u00B7 ([0-9,]+) files?"); if (m.Success) counts.Add(m.Groups[1].Value); return window.Told.Contains("400 games"); });
            Check("the number of files grew: " + string.Join(" ", counts.Take(6)), counts.Count > 1); string held = Path.Combine(pile, "many", "n7.gba");
            using (new FileStream(held, FileMode.Open, FileAccess.Read, FileShare.None)) { Copy(); Check("the others are copied, and how many of how many is said", Soon(() => window.Told.Contains("399 of 400 copied"))); }
            Check("the one is among those not included", Text("files") == "1 file not included" && Press("Show files") && window.Told.Contains("1 file not included")); Check("with its reason", desk.Stays.Single().Name == "n7.gba" && desk.Stays.Single().Reason == "Read error" && Tree(roms).Count == 399);
        });

        Case("Moving: asked once, never by Enter, and the old folder is left with what is no game", delegate
        {
            for (int n = 0; n < 3; n++) Put(pile, "gba/Game " + n + ".gba", Game(5000 + n, n)); Put(pile, "gba/Game 1.sav", new byte[] { 1 }); Put(pile, "There.gba", Game(5000, 70)); Put(roms, "gba/Other name.gba", Game(5000, 70)); Dictionary<string, string> before = Sums(pile); Way("PC", "Server"); Soon(() => Can("Copy")); Check("Copy is the main button, and Move stands beside it", Can("Move") && window.Part("Move").Right < window.Part("Copy").Left);
            Press("Move"); Check("it asks, and says what is deleted and what stays", window.Here == Page.Move && window.Told.Contains("Move 3 games?") && Text("site " + pile) == pile + ", Games deleted after verified copy" && Text("site Saves and other files") == "Saves and other files, Remain in " + pile); window.Key(Keys.Enter); Check("Enter moves nothing", window.Here == Page.Move);
            for (int i = 0; i < 9 && (window.ActiveControl == null || window.ActiveControl.Name != "Move"); i++) window.Key(Keys.Tab); window.Key(Keys.Enter); Check("also not on the button itself", window.ActiveControl.Name == "Move" && window.Here == Page.Move); Press("Cancel"); Check("Cancel leads back, and nothing was touched", window.Here == Page.Work && Same(before, Sums(pile), null) && Tree(roms).Count == 1); Drawn.Framed = false; window.ActiveControl = null;
            Press("Move"); window.Key(Keys.Tab); window.Key(Keys.Tab); Type(Keys.Space); Check("Space presses it", Soon(() => window.Told.Contains("3 moved"))); Check("the end says what became of them", window.Told.Contains("Games moved") && window.Told.Contains("Scan required") && Text("scan") == "Next: Scan in RomM" && Can("Add more") && Text("have") == "1 already on server"); Check("what is no game is left, and the one the server had", Tree(pile).SequenceEqual(new[] { "There.gba", "gba/Game 1.sav" }) && Tree(roms).Count == 4);
        });

        Case("A move that is stopped goes on with Move", delegate
        {
            for (int n = 0; n < 60; n++) Put(pile, "Game " + n + ".gba", Game(3000000, n)); Way("PC", "Server"); Soon(() => Can("Move")); Press("Move"); Press("Move"); Soon(() => desk.View.Arrived >= 2); Press("Stop"); Soon(() => desk.View.Stage == Stage.Stopped); int had = Tree(roms).Count; Check("what was moved is there, the rest is in its place", had < 60 && Tree(pile).Count == 60 - had && window.Told.Contains("Stopped \u00B7 " + had + " of 60")); Check("there is Move, and no Copy", Can("Move") && window.Part("Copy") == null); window.Key(Keys.Enter); Check("not by Enter", desk.View.Stage == Stage.Stopped);
            Press("Move"); Check("and it ends", Soon(() => window.Told.Contains("60 moved")) && Tree(pile).Count == 0 && Tree(roms).Count == 60);
        });

        Case("Stopped, it goes on with what is left; closed, it leaves nothing half (B49 B50 C22)", delegate
        {
            for (int n = 0; n < 80; n++) Put(pile, "Game " + n + ".gba", Game(3000000, n)); Way("PC", "Server"); Soon(() => window.Told.Contains("80 games")); Copy(); Check("it copies", Soon(() => desk.View.Arrived >= 2) && window.Told.Contains(" of 80")); Check("Esc does nothing then", window.Key(Keys.Escape) && desk.View.Stage == Stage.Copying);
            Check("Stop is dim until what is on its way has come to its end", Press("Stop") && !Can("Stop")); Check("stopped", Soon(() => desk.View.Stage == Stage.Stopped)); int had = desk.View.Arrived; Check("then there is Back and Copy games, and no more", Can("Back") && CanCopy() && Part("Add folder") == null); Check("what arrived is said", had < 80 && window.Told.Contains("Stopped \u00B7 " + had + " of 80") && Tree(roms).Count == had && !Tree(roms).Any(p => p.Contains(Names.Partial)));
            Check("it goes on", Copy() && Soon(() => desk.View.Arrived > had)); window.Close(); Check("closed in the middle, only whole games are there", !Tree(roms).Any(p => p.Contains(Names.Partial)) && Tree(roms).All(p => new FileInfo(Path.Combine(roms, p.Replace('/', '\\'))).Length == 3000000));
        });

        Case("A handheld's name is never cut", delegate
        {
            float[][] sizes = { new float[] { 20, 26, 1 }, new float[] { 20, 24, 2 }, new float[] { 16, 20, 2 }, new float[] { 16, 19, 3 }, new float[] { 13, 15, 4 } }; float size, line;
            foreach (string name in new[] { "Nova", "Pocket Duo", "Retroid Pocket Duo", "Retroid Pocket Flip 2", "AYN Odin 2 Portal Pro", "Retroid Pocket Flip 2 of somebody in the house", "SM-G998B/DS", "WWWWWWWWWWWWWWWWWWWWWWWW", "\u643a\u5e2f\u30b2\u30fc\u30e0\u6a5f\u306e\u9577\u3044\u540d\u524d\u3067\u3059" })
            {
                string[] all = Style.Lines(name, 124, sizes, out size, out line); Check(string.Join(" / ", all) + " in " + size, string.Concat(all).Replace(" ", "") == name.Replace(" ", "") && all.All(l => Style.Wide(l, size, true) <= 124));
            }
            Style.Lines("Retroid Pocket Duo", 124, sizes, out size, out line); Check("a word is made smaller before it is broken", Style.Lines("SM-G998B/DS", 124, sizes, out size, out line).Length == 1 && size == 16); Style.Lines("Retroid Pocket Duo", 124, sizes, out size, out line); Check("two lines in full size for a common one", size == 20 && Style.Lines("Retroid Pocket Duo", 124, sizes, out size, out line).Length == 2);
        });

        Case("The side that is gone is the one that says so (B47 B53)", delegate
        {
            string library = Path.Combine(home, "RomM", "library"); Directory.Move(library, Path.Combine(home, "its library")); Join(library, Path.Combine(home, "its library")); Directory.Move(pile, Path.Combine(home, "its games")); Join(pile, Path.Combine(home, "its games")); Action<bool, string> gone = delegate(bool to, string word) { Func<int, string> side = n => window.Told.Split(new[] { ". To " }, StringSplitOptions.None)[n]; bool right = Soon(() => side(to ? 1 : 0).Contains(word)) && !side(to ? 0 : 1).Contains("Not "); Check(side(to ? 1 : 0).Split(',')[0] + ", and it alone, says " + word, right && !CanCopy()); };
            for (int n = 0; n < 40; n++) Put(pile, "Game " + n + ".gba", Game(2000000, n)); Way("PC", "Server"); Soon(() => window.Told.Contains("40 games")); Copy(); Soon(() => desk.View.Arrived >= 2); Directory.Delete(library);
            gone(true, "Not found"); Check("no game failed by that", desk.View.Failed == 0); Join(library, Path.Combine(home, "its library")); Check("back again it can go on", Soon(() => CanCopy()));
            int had = desk.View.Arrived; Copy(); Soon(() => desk.View.Arrived > had); Directory.Delete(pile); gone(false, "Not found"); Join(pile, Path.Combine(home, "its games")); Check("and so it can then", Soon(() => CanCopy())); Press("Back");
            // In the middle of a look: the folder of the server is taken away as it begins.
            Directory.Delete(library); Press("Browse This PC"); gone(true, "Not found"); Join(library, Path.Combine(home, "its library")); Check("and it looks again by itself", Soon(() => CanCopy())); Press("Back");

            StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")); cable.All.Add(pocket); cable.There.Add(pocket); string sd = Path.Combine(home, "pocket", "SD card", "ROMs"); for (int n = 0; n < 40; n++) Put(sd, "GBA/Own " + n + ".gba", Game(2000000, 100 + n)); cable.Chosen = pocket.Root + "\\SD card\\ROMs";
            Way("Handheld", "Server", pocket.Root); Soon(() => CanCopy()); Copy(); Soon(() => desk.View.Arrived >= 2); Directory.Delete(library); gone(true, "Not found"); Join(library, Path.Combine(home, "its library")); Check("back again it can go on", Soon(() => CanCopy()));
            had = desk.View.Arrived; Copy(); Soon(() => desk.View.Arrived > had); cable.There.Clear(); pocket.Gone = true; gone(false, "Not connected"); pocket.Gone = false; cable.There.Add(pocket); Soon(() => CanCopy()); Press("Back");
            Way("Server", "Handheld", pocket.Root); Soon(() => window.Part("console gba") != null); Press("console gba"); int begun = 0; pocket.Begins = delegate { if (++begun == 2) Directory.Delete(library); }; Copy(); gone(false, "Not found"); Join(library, Path.Combine(home, "its library")); Check("back again it can go on", Soon(() => CanCopy()));
        });

        Case("The keyboard does all of it", delegate
        {
            Put(pile, "A.gba", Game(5000, 1)); Check("nothing is marked", !Drawn.Framed && window.ActiveControl == null); Check("Enter does nothing where there is no main button", window.Key(Keys.Enter) && window.Here == Page.Start);
            window.Key(Keys.Tab); Check("Tab goes to the first card, with a frame", Drawn.Framed && window.ActiveControl.Name == "Set up server"); window.Key(Keys.Tab); Check("and to the next", window.ActiveControl.Name == "Connect server"); window.Key(Keys.Tab | Keys.Shift); Check("Shift and Tab go back", window.ActiveControl.Name == "Set up server"); window.Key(Keys.Tab); window.Key(Keys.Tab);
            window.Key(Keys.Enter); Check("Enter presses what has the frame", window.Here == Page.Games); Action<string> on = name => { for (int i = 0; i < 20 && (window.ActiveControl == null || window.ActiveControl.Name != name); i++) window.Key(Keys.Tab); }; on("Add to server"); Type(Keys.Space); on("Browse This PC"); Check("where from is chosen with it", window.Here == Page.Source && window.ActiveControl.Name == "Browse This PC"); Type(Keys.Space);
            Soon(() => window.Told.Contains("1 game")); List<string> way = new List<string>(); window.ActiveControl = null; for (int i = 0; i < 3; i++) { window.Key(Keys.Tab); way.Add(window.ActiveControl.Name); } Check("each button can be reached: " + string.Join(", ", way), way.SequenceEqual(new[] { "Back", "Add folder", "Copy" }));
            Drawn.Framed = false; Check("Esc is Back", window.Key(Keys.Escape) && window.Here == Page.Source); Press("Browse This PC"); Soon(() => CanCopy()); Check("Enter is the main button", window.Key(Keys.Enter) && Soon(() => window.Told.Contains("1 copied")));
            // Space, and a choice from the list, on the page of what is to be checked; and a tick.
            Put(pile, "misc/what.bin", Enumerable.Repeat((byte)200, 5000).ToArray()); window.Key(Keys.Tab); while (window.ActiveControl.Name != "Add more") window.Key(Keys.Tab); Type(Keys.Space); Check("Space presses", window.Here == Page.Source); Press("Browse This PC"); Soon(() => window.Part("Show folders") != null); while (window.ActiveControl == null || window.ActiveControl.Name != "Show folders") window.Key(Keys.Tab); Type(Keys.Space); window.Key(Keys.Tab);
            Check("the choice can be reached", window.ActiveControl is Choice); Type(Keys.Space); Application.DoEvents(); ListBox list = Lists().FirstOrDefault(); Check("its list opens", list != null); if (list != null) { list.SelectedIndex = list.FindString("Atari 2600"); SendMessage(list.Handle, 0x100, (IntPtr)Keys.Enter, IntPtr.Zero); } Check("and Enter takes the console", Soon(() => window.ActiveControl != null && window.ActiveControl.AccessibleName == "Console for misc, Atari 2600")); window.Key(Keys.Escape); Check("Esc leads back, with the answer", Soon(() => window.Told.Contains("1 game") && window.Part("console atari2600") != null));
            Message click = Message.Create(window.Handle, 0x201, IntPtr.Zero, IntPtr.Zero); Check("a click ends the frame", Drawn.Framed && !new Clicks().PreFilterMessage(ref click) && !Drawn.Framed);
        });

        Case("From and to: nothing is chosen to start with, and one kind stands on one side alone (B1 B2 B3 B4 B9 B51 D19 D20 D21)", delegate
        {
            Sync(); Check("nothing is chosen", Text("From folder") == "No selection" && Text("To folder") == "No selection" && !Can("Find games") && !Can("From Browse") && !Can("To Browse")); Check("a PC is no place to copy to", window.Part("To PC") == null && Can("To Handheld") && Can("To Server"));
            Press("From Server"); Check("the server that was found is filled in, by its library", Text("From folder") == Path.GetDirectoryName(roms) && !Can("To Server") && Can("To Handheld")); Check("one side alone finds nothing", !Can("Find games")); Press("To Handheld"); Press("From Handheld"); Check("the other side lets go of what was chosen here", !Can("To Handheld") && Text("To folder") == "No selection" && Text("From folder") == "Select handheld");
            Press("From PC"); Check("then it waits for its folder", Text("From folder") == "Select folder" && Can("From Browse")); choose = new string[0]; Press("From Browse"); Check("no folder chosen: nothing changes", Text("From folder") == "Select folder" && said == null); choose = new[] { pile }; Press("From Browse"); Press("To Server"); Check("with both it can go on", Soon(() => Can("Find games")) && Text("wrong") == "");
            Press("From PC"); Check("the kind that is chosen changes nothing when it is pressed again", Text("From folder") == pile); Press("Find games"); Soon(() => window.Here == Page.Work && window.Told.Contains("0 games")); Check("Back leads there, and all is as it was", Press("Back") && window.Here == Page.Ends && Text("From folder") == pile && Text("To folder") == Path.GetDirectoryName(roms)); Check("and from there to the two ways", Press("Back") && window.Here == Page.Games);
        });

        Case("What cannot be taken is said under the fields (B5 B7 B8 B10 B11 B20 B21 B22 B23)", delegate
        {
            StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")); cable.All.Add(pocket); cable.There.Add(pocket); Directory.CreateDirectory(Path.Combine(home, "pocket", "SD card", "ROMs", "GBA")); Sync();
            choose = new[] { roms }; Side("From", "PC", null); Side("To", "Server", null); Check("the server's own folder", Text("wrong") == "Source is the server library" && !Can("Find games")); choose = new[] { Environment.GetEnvironmentVariable("SystemDrive") + "\\" }; Press("From Browse"); Check("a whole Windows drive", Text("wrong") == "Entire drive not supported" && !Can("Find games"));
            string old = Path.Combine(home, "Old games"); Directory.CreateDirectory(old); choose = new[] { old }; Press("From Browse"); Soon(() => Can("Find games")); Directory.Delete(old); Check("a folder that is not there any more", Soon(() => Text("wrong") == "Folder not found \u00B7 " + old) && !Can("Find games")); Directory.CreateDirectory(old); Check("and when it is back", Soon(() => Can("Find games") && Text("wrong") == ""));
            choose = new[] { pile }; Press("To Browse"); Check("a folder that is no library", Text("wrong") == "Not a RomM library" && Text("To folder") == pile && desk.Server.Root == roms); choose = new[] { Path.Combine(home, "RomM") }; Press("To Browse"); Check("the server's, from above it", Text("wrong") == "" && Text("To folder") == Path.GetDirectoryName(roms));
            cable.Chosen = pocket.Root + "\\SD card\\ROMs\\GBA"; Side("To", "Handheld", pocket.Root); Check("of a console's own folder the one above is taken, and it says so", Text("To folder") == "Pocket Duo \u00B7 ROMs"); cable.There.Clear(); Check("a handheld that is gone", Soon(() => Text("wrong") == "Pocket Duo not connected") && !Can("Find games")); cable.There.Add(pocket); Soon(() => Can("Find games"));
            desk.Server = helper.Folder = null; Press("From Handheld"); Press("To Server"); Check("a server that was not found is asked for", Text("To folder") == "Select folder" && Can("To Browse")); cable.Chosen = null; cable.Why = "Folder on another device"; Press("From Browse"); Soon(() => Part(pocket.Root) != null); Press(pocket.Root); Check("a folder of something else", Text("wrong") == "Folder on another device");
        });

        Case("Which handheld: the list fills by itself, and the player picks (B13 B14 B16 B18 B26 B27 B29 B28 D18)", delegate
        {
            bool keptOut = false; window.Blocked = () => keptOut; int listened = 0; bool free = false; window.Listens = () => { listened++; return free; }; Sync(); Press("From Handheld"); Check("nothing listens before a handheld is wanted", listened == 0); Press("From Browse"); Check("none is there yet", window.Here == Page.Which && Text("none") == "No handheld found, Searching" && listened == 1); Check("another program has the place for Wi-Fi: the cable goes on", Said("Port in use by another program"));
            Press("Back"); free = true; Press("From Browse"); Check("asked for anew", listened == 2 && Said("Use helper in PixelRelay")); keptOut = true; Check("Windows' firewall keeps the program out: that is said, with the way out", Soon(() => Said("Blocked by Windows firewall \u00B7 Allow PixelRelay Helper")) && Said("USB mode File transfer")); keptOut = false; Check("allowed, the line is the usual one again", Soon(() => Said("Use helper in PixelRelay"))); StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")); cable.All.Add(pocket); cable.There.Add(pocket); Check("one by cable stands there", Soon(() => Part(pocket.Root) != null) && Text(pocket.Root) == "Pocket Duo, Cable" && Text("none") == null);
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Nova", new[] { Handheld.Map("console", "gba", "name", "New.gba", "bytes", 10L) }, new object[0]); Check("and one over Wi-Fi beside it", Soon(() => Text("air") == "Nova, Wi-Fi")); Check("nothing was opened by that", window.Here == Page.Which); Press("air"); Check("for that one no folder is asked", window.Here == Page.Ends && Text("From folder") == "Nova \u00B7 Wi-Fi");
                Press("To Server"); Check("it can go on", Soon(() => Can("Find games"))); Press("From PC"); Press("To Handheld"); Press("To Browse"); Check("from the PC there is the cable alone, and it says why", Soon(() => Part(pocket.Root) != null) && window.Part("air") == null && Said("Not available from PC")); Press("Back");
            }
            Press("From Handheld"); Press("From Browse"); Soon(() => Part(pocket.Root) != null); cable.There.Clear(); Check("it goes from the list when it is pulled out", Soon(() => Text("none") != null));
        });

        Case("Over Wi-Fi, one way at a time (B24 B25 B54 B55)", delegate
        {
            Put(roms, "gba/There.gba", Game(1000, 1)); Put(roms, "snes/Other.sfc", new byte[7]); object[] up = { Handheld.Map("console", "gba", "name", "New.gba", "bytes", 10L), Handheld.Map("console", "snes", "name", "S.sfc", "bytes", 5L) }, down = { Handheld.Map("console", "gba", "name", "There.gba", "bytes", 1000L), Handheld.Map("console", "snes", "name", "Other.sfc", "bytes", 7L) };
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Nova", up, down); Way("Handheld", "Server", "air"); Check("its games, by console", Soon(() => window.Told.Contains("2 games") && window.Told.Contains("Handheld, Nova") && window.Part("console snes") != null)); Check("there is no folder to add and nothing to tick", window.Part("Add folder") == null && CanCopy());
                Check("Copy games starts it", Copy()); one.Go(); Check("a console is gray until its game is there", Soon(() => window.Told.Contains("0 of 2"))); one.Send(0, new byte[10]); Check("counted", Soon(() => window.Told.Contains("1 of 2") && Text("console gba") == "Game Boy Advance, 1 game"));
            }
            Check("the connection breaks", Soon(() => window.Told.Contains("Stopped \u00B7 1 of 2") && window.Told.Contains("Nova, Not connected")) && !CanCopy());
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Nova", new[] { up[1] }, down); Check("back again it can go on, and what was is still said", Soon(() => CanCopy()) && window.Told.Contains("Stopped \u00B7 1 of 2") && !window.Told.Contains("Not connected")); Copy(); one.Go(); one.Send(0, new byte[5]); one.Ask("say", "end", "key", one.Key); Check("done", Soon(() => window.Told.Contains("1 copied"))); Check("the app asks RomM to look, so nobody has to", Text("scan") == null && window.Part("Open RomM") == null);
            }
            Soon0(() => false); Check("and it stays when the handheld has gone", window.Told.Contains("1 copied") && Can("Copy more")); Press("Copy more"); Press("From Server");
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Nova", new object[0], down); Side("To", "Handheld", "air"); Soon(() => Can("Find games")); Press("Find games"); Check("to the handheld its consoles are ticked", Soon(() => window.Part("console gba") != null) && !CanCopy() && Soon(() => window.Told.Contains("Server, " + Path.GetDirectoryName(roms) + ", 4 games"))); Press("console snes"); Check("a tick counts", window.Told.Contains("1 game \u00B7 1 KB") && CanCopy());
                Copy(); Dictionary<string, object> go = one.Go(); Check("only that console goes", ((object[])go["down"]).Cast<int>().SequenceEqual(new[] { 1 })); one.Fetch(1, 0, 7); one.Ask("say", "got", "key", one.Key, "game", 1, "ok", true); one.Ask("say", "end", "key", one.Key); Check("done, with that console alone on the page", Soon(() => window.Told.Contains("1 copied")) && window.Part("console gba") == null && window.Part("console snes") != null);
            }
            Press("Copy more"); string library = Path.Combine(home, "RomM", "library"), away = Path.Combine(home, "away"); using (Handheld one = new Handheld(helper.ListensAt)) { one.Hello("Nova", new object[0], down); Soon(() => Can("Find games")); Press("Find games"); Soon(() => window.Part("console gba") != null); Moved(library, away); Check("the server's folder is gone: that side says so", Soon(() => window.Told.Contains(", Not found. To ")) && !CanCopy() && !window.Told.Contains("Not connected")); Moved(away, library); Check("and it goes on when it is back", Soon(() => !window.Told.Contains("Not found"))); }
        });

        Case("From the PC to a handheld, by cable (B6 B26 B35)", delegate
        {
            StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")) { Room = 10L << 30 }; cable.All.Add(pocket); cable.There.Add(pocket); string sd = Path.Combine(home, "pocket", "SD card", "ROMs"); Directory.CreateDirectory(Path.Combine(sd, "GBA")); Put(sd, "GBA/Has.gba", Game(5000, 1)); cable.Chosen = pocket.Root + "\\SD card\\ROMs";
            Put(pile, "mixed/One.gba", Game(6000, 2)); Put(pile, "mixed/Again.gba", Game(5000, 1)); Put(pile, "mixed/Boy.gb", Boy(1)); Put(pile, "misc/what.bin", Enumerable.Repeat((byte)200, 5000).ToArray()); Dictionary<string, string> before = Sums(pile); string more = Path.Combine(home, "More"); Put(more, "Two.gba", Game(7000, 3));
            Check("its games by console", Way("PC", "Handheld", pocket.Root) && Soon(() => window.Part("console gba") != null && window.Part("console gb") != null)); Check("nothing is ticked, one is to be checked, and folders can be added", !CanCopy() && Text("folders") == "1 folder to check" && Can("Add folder") && window.Told.Contains("From This PC, " + pile) && window.Told.Contains("To Handheld, Pocket Duo"));
            choose = new[] { more }; Press("Add folder"); Check("a second folder", Soon(() => Text("console gba") == "Game Boy Advance, 2 games") && window.Told.Contains(pile) && window.Told.Contains(more)); Press("console gba"); Check("copied into the folder the handheld has", Copy() && Soon(() => window.Told.Contains("2 copied")) && Tree(sd).SequenceEqual(new[] { "GBA/Has.gba", "GBA/One.gba", "GBA/Two.gba" })); Check("RomM is no part of it", Text("scan") == null && window.Part("Open RomM") == null);
            Check("the player's files are as they were", Same(before, Sums(pile), null)); Press("Copy more"); Check("both folders are still chosen", Text("From folder") == "2 folders" && Text("To folder") == "Pocket Duo \u00B7 ROMs");
        });

        Case("A server that does not answer holds up no page, and the bar says whose it is", delegate
        {
            // Everything that is asked of the server's folder hangs, as with a NAS that sleeps.
            ManualResetEvent wakes = new ManualResetEvent(false); Func<string, long> had = helper.Free; helper.Free = delegate { wakes.WaitOne(); return 1L << 40; }; Files.Asks = delegate(string at) { if (at.StartsWith(roms)) wakes.WaitOne(); };
            try
            {
                System.Diagnostics.Stopwatch time = System.Diagnostics.Stopwatch.StartNew(); desk.Server = new Server("http://192.0.2.40:8080", GamesFolder.Of(roms), new Whose { Name = "DISKSTATION" }); Press("Transfer games"); Press("Add to server"); for (int i = 0; i < 20; i++) window.Refresh0(); Check("the pages answer: " + time.ElapsedMilliseconds + " ms", time.ElapsedMilliseconds < 3000 && window.Here == Page.Source && window.Told.Contains("DISKSTATION")); Press("Back"); Press("Sync with handheld");
                using (Handheld one = new Handheld(helper.ListensAt)) { helper.Folder = GamesFolder.Of(roms); one.Hello("Nova", new[] { Handheld.Map("console", "gba", "name", "New.gba", "bytes", 10L) }, new object[0]); Side("From", "Handheld", "air"); Side("To", "Server", null); Soon(() => Can("Find games")); Press("Find games"); time.Restart(); for (int i = 0; i < 40; i++) window.Refresh0(); Check("also with a handheld on Wi-Fi: " + time.ElapsedMilliseconds + " ms", time.ElapsedMilliseconds < 3000 && window.Here == Page.Work); }
            }
            finally { wakes.Set(); helper.Free = had; Files.Asks = delegate { }; }
            Press("Back"); Put(pile, "A.gba", Game(5000, 1)); Way("PC", "Server"); Check("awake it is there, by its name", Soon(() => window.Told.Contains("1 game") && window.Told.Contains("To Server, DISKSTATION") || window.Told.Contains("1 game") && window.Told.Contains("DISKSTATION"))); Copy(); Soon(() => window.Told.Contains("1 copied")); Check("and Open RomM leads to it, and not to this PC", Press("Open RomM") && opened == "http://192.0.2.40:8080/scan");
            window.Close(); window.Dispose(); desk = new Desk(cable); helper = new Helper(); Memory memory = new Memory(null) { Server = new Server("http://192.0.2.40:8080", GamesFolder.Of(roms), new Whose { Name = "DISKSTATION" }), IsUsed = true }; Window0(memory); window.Connecting.Asks = (at, seconds) => new Said { Text = "{\"SYSTEM\":{}}", Address = at }; Press("Transfer games"); Soon(() => window.Here == Page.Games); Way("PC", "Server"); Check("opened again, the connected server that was used last is the one", Soon(() => window.Told.Contains("0 games") && window.Told.Contains("DISKSTATION")) && helper.Folder == null);
        });

        Case("Done: RomM shows the games after a scan, and is one press away (B58 B59 D23 D24)", delegate
        {
            Put(Path.Combine(home, "RomM"), "docker-compose.yml", System.Text.Encoding.UTF8.GetBytes("services:\n  romm:\n    image: rommapp/romm:5.5.2\n    ports:\n      - \"8081:8080\"\n")); desk.Server = GamesFolder.Of(roms); Put(pile, "A.gba", Game(5000, 1)); Way("PC", "Server"); Soon(() => CanCopy()); Copy(); Soon(() => window.Told.Contains("1 copied"));
            Check("it is said", Text("scan") == "Next: Scan in RomM" && window.Told.Contains("Scan required")); Check("and RomM opens", Press("Open RomM") && opened == "http://localhost:8081/scan"); Check("nothing was asked of it", window.Here == Page.Work && Can("Add more") && Can("Close") && Text("scan") == null && !window.Told.Contains("Scan required"));
            Put(pile, "B.gba", Game(5000, 2)); Put(pile, "empty.gba", new byte[0]); Way("PC", "Server"); Soon(() => CanCopy()); Copy(); Soon(() => window.Told.Contains("1 copied")); Check("beside a file that was not included it is said as well", Text("scan") == "Next: Scan in RomM" && window.Told.Contains(", Scan required. 1 copied") && Can("Open RomM") && Text("files") == "1 file not included" && window.Part("Show files").Right < window.Part("scan").Left);
        });

        Case("To a handheld: whole consoles, none ticked to start with (B34 B41 B42 B60)", delegate
        {
            StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")) { Room = 10L << 30 }; cable.All.Add(pocket); cable.There.Add(pocket); string sd = Path.Combine(home, "pocket", "ROMs"); Directory.CreateDirectory(Path.Combine(sd, "GBA")); Directory.CreateDirectory(Path.Combine(sd, "gb")); cable.Chosen = pocket.Root + "\\ROMs";
            for (int n = 0; n < 4; n++) Put(roms, "gba/G" + n + ".gba", Game(400000, n)); Put(roms, "gb/Boy.gb", Boy(1)); Put(roms, "n64/None.z64", Game(9000, 9));
            Way("Server", "Handheld", pocket.Root); Check("every console of the server", Soon(() => window.Part("console gba") != null && window.Part("console gb") != null && window.Part("console n64") != null)); Check("nothing is ticked and nothing can be copied", !CanCopy() && window.Told.Contains("0 games"));
            while (window.ActiveControl == null || window.ActiveControl.Name != "console gba") window.Key(Keys.Tab); Type(Keys.Space); Check("a tick, by Space, counts whole consoles", window.Told.Contains("4 games \u00B7 1 MB") && CanCopy()); Check("and can be taken off", Press("console gba") && !CanCopy()); pocket.Room = 1000; Press("Back"); Press("Find games"); Soon(() => window.Part("console gba") != null); Press("console gba"); Check("without room it cannot be copied", desk.View.NoRoom && !CanCopy() && window.Told.Contains("To Handheld, Pocket Duo, Too full, 1 KB free"));
            pocket.Room = 10L << 30; Press("Back"); Press("Find games"); Soon(() => window.Part("console gba") != null); Press("console gba"); pocket.GoneAfter = 1000000; cable.There.Clear(); Copy();
            Check("the cable is pulled", Soon(() => desk.View.Stage == Stage.Stopped && desk.View.Gone) && !CanCopy() && window.Told.Contains("Stopped \u00B7 1 of 4") && window.Told.Contains("Pocket Duo, Not connected")); Check("no half file has a game's name", Tree(sd).Count(p => p.EndsWith(".gba")) == 1); pocket.Gone = false; pocket.GoneAfter = long.MaxValue; cable.There.Add(pocket); Check("back again it can go on", Soon(() => CanCopy()) && Copy() && Soon(() => window.Told.Contains("4 copied")));
            Check("only what was ticked is there, whole", Tree(sd).SequenceEqual(new[] { "GBA/G0.gba", "GBA/G1.gba", "GBA/G2.gba", "GBA/G3.gba" }) && !Directory.Exists(Path.Combine(sd, "n64")));
        });

        Case("Two handhelds: one is picked, and only that one is touched", delegate
        {
            foreach (string one in new[] { "Nova", "Pocket Duo" }) { StandIn s = new StandIn(one, Path.Combine(home, one)); cable.All.Add(s); cable.There.Add(s); Put(Path.Combine(home, one, "ROMs"), "GBA/From " + one + ".gba", Game(5000, one.Length)); }
            Put(roms, "gba/Old.gba", Game(5000, 77)); Sync(); Press("From Handheld"); Press("To Server"); Check("they stand there by name", Press("From Browse") && Soon(() => Part(Places.Handheld + "Nova") != null && Part(Places.Handheld + "Pocket Duo") != null)); cable.Chosen = Places.Handheld + "Pocket Duo\\ROMs";
            Check("the field names the one picked", Press(Places.Handheld + "Pocket Duo") && window.Here == Page.Ends && Text("From folder") == "Pocket Duo \u00B7 ROMs"); Soon(() => Can("Find games")); Check("its games by console", Press("Find games") && Soon(() => window.Part("console gba") != null) && window.Told.Contains("1 game"));
            Check("only its games come", Copy() && Soon(() => window.Told.Contains("1 copied")) && Tree(roms).SequenceEqual(new[] { "gba/From Pocket Duo.gba", "gba/Old.gba" })); Press("Copy more"); cable.Chosen = Places.Handheld + "Nova\\ROMs"; Way("Server", "Handheld", Places.Handheld + "Nova"); Check("to a handheld the server's part says how many games it has", Soon(() => window.Told.Contains("From Server, " + Path.GetDirectoryName(roms) + ", 2 games") && window.Told.Contains("To Handheld, Nova")));
        });

        Case("What was found: none, very many, and a large file on the way (B32 B36 B40 B42 B46 D22)", delegate
        {
            Way("PC", "Server"); Check("a folder without games", Soon(() => Text("nothing") == "No games in folder") && !CanCopy()); Press("Back"); for (int n = 0; n < 450; n++) Put(pile, "empty/Game " + n + ".gba", new byte[0]); string[] consoles = { "gb", "gbc", "nes", "snes", "n64", "genesis", "sms", "gamegear", "atari2600", "atari7800", "lynx", "fds" }; Press("Browse This PC"); Check("as many as there are", Soon(() => Text("files") == "450 files not included")); Press("Show files"); Check("the list has its end, and says how many more", Soon(() => window.Here == Page.Check) && Said("50 more") && window.Every().OfType<Row>().Count() == 401);
            Check("it goes down with the keys", window.Key(Keys.End)); Press("Back"); Press("Back"); Directory.Delete(Path.Combine(pile, "empty"), true); for (int c = 0; c < 12; c++) Put(roms, consoles[c] + "/One.bin", Enumerable.Repeat((byte)(c + 1), 5000).ToArray()); StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")); cable.All.Add(pocket); cable.There.Add(pocket); Directory.CreateDirectory(Path.Combine(home, "pocket", "ROMs")); cable.Chosen = pocket.Root + "\\ROMs"; Way("Server", "Handheld", pocket.Root);
            Check("twelve consoles: the page scrolls to the last", Soon(() => window.Every().OfType<Plate>().Count() == 12) && window.Key(Keys.End)); Check("a room that cannot be measured is not said, and stops nobody", window.Told.EndsWith("To Handheld, Pocket Duo. 0 games") && Press("console gb") && CanCopy()); Press("Back"); cable.There.Clear();
            using (FileStream large = new FileStream(Path.Combine(pile, "Large.iso"), FileMode.Create)) large.SetLength(400L << 20); Directory.CreateDirectory(Path.Combine(roms, "ps2")); using (FileStream large = new FileStream(Path.Combine(roms, "ps2", "Same.iso"), FileMode.Create)) large.SetLength(400L << 20); choose = new[] { pile }; Way("PC", "Server"); DateTime now = DateTime.UtcNow; Press("Back"); Check("Back works at once, also while large files are compared", window.Here == Page.Source && (DateTime.UtcNow - now).TotalMilliseconds < 500);
        });

        Case("The same handheld twice, and two of one name (B15 B17 B19 B30)", delegate
        {
            StandIn nova = new StandIn("Nova", Path.Combine(home, "nova")); cable.All.Add(nova); cable.There.Add(nova); Sync(); Press("From Handheld"); Press("From Browse");
            using (Handheld one = new Handheld(helper.ListensAt)) { one.Hello("Nova", new object[0], new object[0]); Check("by cable and over Wi-Fi it has two rows", Soon(() => Text("air") == "Nova, Wi-Fi" && Text(nova.Root) == "Nova, Cable")); } Check("each goes by itself", Soon(() => window.Part("air") == null) && Text(nova.Root) != null);
            Check("two of one name are told apart by a number", Cable.Free("Nova", new[] { "Pocket", "nova", "Nova (2)" }) == "Nova (3)" && Cable.Free("Nova", new string[0]) == "Nova"); Check("a phone whose name cannot stand in a path has a row too", Cable.Plain("Pixel 9 \"Pro\" / me.") == "Pixel 9  Pro    me" && Cable.Plain("...") == "Handheld"); Check("while nobody comes over Wi-Fi the page says what to do", Said("Use helper in PixelRelay"));
        });

        Case("A server's folder that this person may not write in (C16)", delegate
        {
            Put(pile, "A.gba", Game(5000, 1)); System.Security.AccessControl.DirectorySecurity no = Directory.GetAccessControl(roms); System.Security.AccessControl.FileSystemAccessRule deny = new System.Security.AccessControl.FileSystemAccessRule(System.Security.Principal.WindowsIdentity.GetCurrent().User, System.Security.AccessControl.FileSystemRights.CreateDirectories, System.Security.AccessControl.AccessControlType.Deny); no.AddAccessRule(deny); Directory.SetAccessControl(roms, no);
            try { Way("PC", "Server"); Check("it is said before anything is looked through", window.Here == Page.Work && Text("nothing") == "No write access" && !CanCopy() && desk.View.Stage == Stage.Idle); } finally { no.RemoveAccessRule(deny); Directory.SetAccessControl(roms, no); } Check("chosen again, when it is allowed, it goes on", Way("PC", "Server") && Soon(() => window.Told.Contains("1 game")) && Tree(roms).Count == 0);
        });

        Case("When the program itself fails there is a page for it (C24)", delegate
        {
            for (int n = 0; n < 40; n++) Put(pile, "Game " + n + ".gba", Game(2000000, n)); Way("PC", "Server"); Soon(() => CanCopy()); Copy(); Soon(() => desk.View.Arrived >= 1); string copied = null; window.Clip = text => copied = text; window.Fails(new InvalidOperationException("made up, by " + Environment.UserName + " in " + Environment.GetFolderPath(Environment.SpecialFolder.UserProfile)));
            Check("what it says", window.Here == Page.Failed && Text("title") == "Program error" && Text("under") == "Copying stopped \u00B7 Copied games complete"); Check("the copying was stopped, and only whole games are there", Soon(() => desk.View.Stage != Stage.Copying) && !Tree(roms).Any(p => p.Contains(Names.Partial))); Press("Details"); Check("what went wrong, without the name of the Windows user", Text("log").Contains("made up, by (user)") && Press("Copy") && copied.Contains("made up") && !copied.Contains(Environment.UserName)); window.Fails(new Exception("a second one")); Check("the first one is what counts", !Text("log").Contains("second")); Check("it can only be closed", Press("Close") && window.IsDisposed);
        });

        // ---- the cable itself, through Windows' Shell, with a folder of this PC for the handheld ----

        Case("Windows' Shell reads, writes and names as it should", delegate
        {
            Directory.CreateDirectory(Path.Combine(home, "second", "roms")); string pocket = Path.Combine(home, "pocket"), sd = Path.Combine(pocket, "SD card", "ROMs"); Directory.CreateDirectory(Path.Combine(sd, "GBA")); Directory.CreateDirectory(Path.Combine(sd, "PS1")); Put(sd, "GBA/Old [\u30bc\u30eb\u30c0] & Pok\u00e9mon.gba", Game(3000000, 1)); Put(sd, "GBA/There.gba", Game(5000, 2));
            Dictionary<string, string> connected = new Dictionary<string, string> { { "Pocket", pocket } }; using (Cable real = new Cable(connected))
            {
                Places.Set(real.Of); string root = Places.Handheld + "Pocket", at = root + "\\SD card\\ROMs"; IPlace place = Places.Of(at);
                Check("the handheld is seen", real.Look().Single().Root == root); Check("its files, with their sizes", place.List(at + "\\GBA").Select(e => e.Name + " " + e.Size).OrderBy(x => x, StringComparer.Ordinal).SequenceEqual(new[] { "Old [\u30bc\u30eb\u30c0] & Pok\u00e9mon.gba 3000000", "There.gba 5000" }) && place.List(at).All(e => e.Folder));
                byte[] back = new byte[3000000]; using (Stream read = place.Read(at + "\\GBA\\Old [\u30bc\u30eb\u30c0] & Pok\u00e9mon.gba")) { int n = 0, got; while ((got = read.Read(back, n, back.Length - n)) > 0) n += got; Check("read whole", n == back.Length && back.SequenceEqual(Game(3000000, 1))); read.Position = 2000000; read.Read(back, 0, 100); Check("and from any place", back.Take(100).SequenceEqual(Game(3000000, 1).Skip(2000000).Take(100))); }
                string one = Put(home, "One.gba", Game(2000000, 3)), partial = at + "\\GBA\\One.gba" + Names.Partial; double last = -1; place.Take(ThisPc.Itself, one, partial, done => last = done); Check("written under a name for what is not finished", Tree(sd).Contains("GBA/One.gba" + Names.Partial) && Places.Sum(place, partial, delegate { }).SequenceEqual(Places.Sum(ThisPc.Itself, one, delegate { })));
                place.Name(partial, at + "\\GBA\\One.gba"); Check("then named", Tree(sd).Contains("GBA/One.gba") && !Tree(sd).Contains("GBA/One.gba" + Names.Partial)); place.Take(ThisPc.Itself, one, partial, delegate { });
                bool refused = false; try { place.Name(partial, at + "\\GBA\\There.gba"); } catch (IOException) { refused = true; } Check("never over a file that is there", refused && File.ReadAllBytes(Path.Combine(sd, "GBA", "There.gba")).SequenceEqual(Game(5000, 2)));
                place.DropPartial(at + "\\GBA\\There.gba"); Check("nothing but its own is dropped", Tree(sd).Contains("GBA/There.gba")); place.DropPartial(partial); Check("its own is", !Tree(sd).Contains("GBA/One.gba" + Names.Partial));
                bool stopped = false; try { place.Take(ThisPc.Itself, one, partial, delegate { throw new StoppedException(); }); } catch (StoppedException) { stopped = true; } Check("it can be stopped", stopped); place.DropPartial(partial);
                Check("what is not there", !place.There(at + "\\GBA\\No.gba") && !place.There(at + "\\Nowhere\\No.gba") && place.There(at + "\\GBA\\There.gba"));

                for (int n = 0; n < 3; n++) Put(roms, "gba/New " + n + ".gba", Game(70000 + n, 10 + n)); Put(roms, "psx/Set/a.chd", Game(9000, 20)); Put(roms, "psx/Set/sub/b.chd", Game(9001, 21)); Put(roms, "gba/There.gba", Game(5000, 2));
                Shelf shelf = Shelf.OfHandheld(at); Plan plan = FromServer.Plan(GamesFolder.Of(roms), shelf, delegate { }); End end = new Copying(plan.Go, shelf).Run();
                Check("a whole plan goes: " + end + " " + string.Join("; ", plan.Go.Where(m => m.Failed != null).Select(m => m.Title + " " + m.Failed)), end == End.Done && plan.Go.Count == 4 && plan.Go.All(m => m.Arrived) && plan.Have == 1 && Tree(sd).Contains("PS1/Set/sub/b.chd") && !Tree(sd).Any(p => p.Contains(Names.Partial)));
                int fetching = Fetching(); real.NoStreams = true; Put(roms, "gba/Large.gba", Game(9 << 20, 40)); Put(roms, "gba/Small.gba", Game(6000, 41)); Shelf again = Shelf.OfHandheld(at); plan = FromServer.Plan(GamesFolder.Of(roms), again, delegate { }); end = new Copying(plan.Go, again).Run();
                Check("where files cannot be opened as they lie, they are fetched to be compared", end == End.Done && plan.Go.Count == 2 && plan.Go.All(m => m.Arrived)); Check("and nothing of that is left on the PC", Fetching() == fetching);
                Sorting looked = Sorting.Look(new[] { at }, null, delegate { }); Shelf empty = Shelf.OfServer(GamesFolder.Of(Path.Combine(home, "second"))); Plan asks = looked.Plan(empty); Check("a large one is then asked, a small one told", asks.Asks.Count == 1 && asks.Asks[0].Files.Contains("Large.gba") && asks.Go.Any(m => m.Title == "Small")); real.NoStreams = false;
                Directory.CreateDirectory(Path.Combine(sd, "GBA", "Came.gba")); place.Take(ThisPc.Itself, one, at + "\\GBA\\Came.gba" + Names.Partial, delegate { }); refused = false; try { place.Name(at + "\\GBA\\Came.gba" + Names.Partial, at + "\\GBA\\Came.gba"); } catch (IOException) { refused = true; } place.DropPartial(at + "\\GBA\\Came.gba" + Names.Partial); Check("a name taken meanwhile is found out, and nothing stays", refused && !Directory.GetFiles(Path.Combine(sd, "GBA"), "Came*").Any());
                string deep = Put(home, new string('d', 120) + "/" + new string('e', 120) + ".gba", Game(9000, 31)); place.Take(ThisPc.Itself, deep, at + "\\GBA\\D.gba" + Names.Partial, delegate { }); place.Name(at + "\\GBA\\D.gba" + Names.Partial, at + "\\GBA\\D.gba"); Check("a file whose path is long goes too", File.ReadAllBytes(Path.Combine(sd, "GBA", "D.gba")).SequenceEqual(Game(9000, 31)));
                string away = pocket + " away"; GC.Collect(); GC.WaitForPendingFinalizers(); Directory.Move(pocket, away); bool gone = false; try { place.List(at + "\\GBA"); } catch (GoneException) { gone = true; } Check("pulled, it is gone", gone && real.Look().Count == 0); Directory.Move(away, pocket); Check("and there again", place.List(at + "\\GBA").Count > 0);
            }
        });

        System.Console.WriteLine(); System.Console.WriteLine(passed + " passed, " + failed + " failed");
        return failed;
    }

    /// <summary>Whether it comes to be within half a second.</summary>
    static bool Soon0(Func<bool> so) { for (int i = 0; i < 25; i++) { Application.DoEvents(); window.Refresh0(); if (so()) return true; Thread.Sleep(20); } return false; }
}
