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
    public readonly List<StandIn> There = new List<StandIn>(); public readonly List<StandIn> All = new List<StandIn>(); public string Chosen, Why = null;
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

    /// <summary>On the page of the two folders: each row's Browse is pressed, the folder window answers, and Scan where it is lit.</summary>
    static bool Browse() { if (!Press("Browse from")) return false; if (Part("Browse to") != null) Press("Browse to"); if (Can("Scan")) Press("Scan"); return true; }
    /// <summary>From wherever the window is to what was found in a folder of the PC.</summary>
    static bool Add()
    {
        while (window.Here == Page.Handhelds && Press("Back")) { } if (window.Here == Page.Start) Press("Transfer games"); if (window.Here == Page.Work) Press(Can("Add more") ? "Add more" : "Back"); if (window.Here == Page.Games) Press("Add to server"); return Browse() && window.Here == Page.Work;
    }
    /// <summary>To the list of handhelds, and with one of them on to what is missing where: over Wi-Fi at once, by cable with its games folder.</summary>
    static bool Sync(string handheld = null)
    {
        if (window.Here == Page.Start) Press("Transfer games"); if (window.Here == Page.Compared || window.Here == Page.Source) Press("Back"); if (window.Here == Page.Games) Press("Sync with handheld"); if (handheld == null) return window.Here == Page.Handhelds; Way0(handheld == "air" ? "Wi-Fi" : "USB cable");
        if (!Soon(() => Part("Select " + handheld) != null) || !Press("Select " + handheld)) return false; if (handheld != "air" && !Press("Other folder")) return false; return Soon(() => window.Part("between Missing on server") != null);
    }
    /// <summary>One of the two ways to a handheld is chosen, where the page still asks for it.</summary>
    static void Way0(string way) { if (Part("way " + way) != null) Press("way " + way); }
    static bool CanCopy() { return Can("Copy"); }
    static bool Copy() { return Press("Copy"); }
    /// <summary>What is missing on the server, on the handheld, and what is on both.</summary>
    static string Pair0 { get { return string.Join(" / ", new[] { "Missing on server", "Missing on handheld", "On both" }.Select(n => (Text("between " + n) ?? n + ", not said").Substring(n.Length + 2)).ToArray()); } }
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
        window = new PixelRelayHelper.Window(desk, helper, pc, false, memory) { Quiet = true, StartPosition = FormStartPosition.Manual, Location = new Point(-5000, 0), ShowInTaskbar = false, Folders = (title, several, begins) => choose, Says = what => said = what, Opens = what => opened = what, Listens = () => true }; window.Connecting.Asks = (at, seconds) => new Said(); window.Show();
    }

    [STAThread]
    static int Main(string[] options)
    {
        work = Path.GetFullPath(options[0]); Style.Scale = 1;

        Case("From a folder on the PC to the server", delegate
        {
            for (int n = 0; n < 5; n++) Put(pile, "gba/Game " + n + ".gba", Game(5000 + n, n)); Put(pile, "Boy.gb", Boy(1)); Put(pile, "misc/what.bin", Enumerable.Repeat((byte)200, 5000).ToArray()); Put(pile, "empty.gba", new byte[0]); Put(roms, "gba/There.gba", Game(5000, 0));
            Dictionary<string, string> before = Sums(pile); Check("the first page waits", window.Here == Page.Start && Can("Set up server") && Can("Transfer games")); Add(); Check("it says that it looks", window.Told.Contains("Searching") || window.Told.Contains("5 games")); Check("and then what it found", Soon(() => window.Told.Contains("5 games"))); Check("from and to are said", window.Told.Contains(pile) && window.Told.Contains("Server, " + Path.GetDirectoryName(roms)) && window.Told.Contains(" free"));
            Check("each console with its games, and the folder they were found in: " + Text("console gba") + " / " + Text("console gb"), Text("console gba").StartsWith("Game Boy Advance, " + pile) && Text("console gba").EndsWith(", 4 games") && Text("console gb").StartsWith("Game Boy, " + pile) && Text("console gb").EndsWith(", 1 game")); Check("nothing was copied by that", Tree(roms).Count == 1);
            Check("one folder has a question, and one file stays", Text("folders") == "1 folder without a console" && Text("files") == "1 file not included"); Check("what is there already is said", Text("have") == "1 already on server"); Check("the files with their reasons", Press("Show files") && Soon(() => window.Here == Page.Check && window.Told.Contains("1 file not included") && Said("empty.gba, Empty")) && window.Part(Path.Combine(pile, "misc")) == null && Press("Back")); Check("and the folders", Press("Show folders") && Soon(() => window.Here == Page.Check && window.Told.Contains("1 folder without a console"))); Choice choice = window.Part(Path.Combine(pile, "misc")) as Choice; Check("one of them is a question", choice != null && choice.AccessibleName == "Console for misc, not chosen");
            desk.Answer(Path.Combine(pile, "misc"), "atari2600"); desk.Look(); Check("back", Press("Back") && Soon(() => window.Here == Page.Work && window.Told.Contains("6 games"))); Check("then only the file is left", Text("folders") == null && Text("files") == "1 file not included");
            Check("copied", Copy() && Soon(() => window.Told.Contains("6 copied"))); Check("each in its folder", Tree(roms).SequenceEqual(new[] { "atari2600/what.bin", "gb/Boy.gb", "gba/Game 1.gba", "gba/Game 2.gba", "gba/Game 3.gba", "gba/Game 4.gba", "gba/There.gba" })); Check("the player's files are where they were, unchanged", Same(before, Sums(pile), null));
            Check("the path ends there: nothing leads on, and nothing is asked in RomM", window.Part("goes on") == null && !Said("Next:") && !Said("Scan") && window.Part("Open RomM") == null && window.Told.Contains(" free. 6 copied") && Can("Done") && Text("files") == "1 file not included"); Check("Add more leads to where from", Press("Add more") && window.Here == Page.Source && window.Told.StartsWith("From Games from, Not selected")); Check("where all is there already, that is said", Browse() && Soon(() => window.Told.Contains("0 games") && Text("nothing") != null) && !CanCopy() && Text("nothing") == "6 already on server");
        });

        Case("Where the games come from: three places, each with what it wants, and a drive that appears by itself", delegate
        {
            window.Kinds = folder => folder.StartsWith(home) ? Place0.Usb : Place0.ThisPc; List<string> began = new List<string>(); window.Folders = (title, several, begins) => { began.Add(begins); return choose; }; Press("Transfer games"); Check("three ways", window.Every().OfType<Card>().Select(c => c.AccessibleName).SequenceEqual(new[] { "Add to server. From a folder, drive or NAS", "Sync with handheld. Games only", "Organize game folders. To a folder or drive" })); Press("Add to server");
            Check("one page for where the games are and where they go: two rows, and nothing starts by itself", window.Here == Page.Source && Text("from") == "Not selected" && Text("to") == "RomM server" && Can("Browse from") && window.Part("Browse to") == null && window.Part("Scan") != null && !Can("Scan") && window.Told.EndsWith("Select games folder") && !window.Every().OfType<Tile0>().Any());
            choose = new string[0]; Press("Browse from"); Check("Windows' window begins at this PC, and with nothing chosen nothing changes", began.Last() == PixelRelay.FolderWindow.ThisPc && Text("from") == "Not selected" && !Can("Scan") && window.Here == Page.Source);
            StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")); cable.All.Add(pocket); cable.There.Add(pocket); for (int i = 0; i < 20; i++) { Application.DoEvents(); window.Refresh0(); Thread.Sleep(20); } Check("a handheld on the cable is no place here", !Said("Pocket Duo") && window.Here == Page.Source);
            Put(pile, "A.gba", Game(5000, 1)); choose = new[] { pile }; Press("Browse from"); Check("the row has the folder, nothing is searched, and Scan is lit: " + window.Told, Text("from") == pile && desk.View.Stage == Stage.Idle && Can("Scan") && window.Told.EndsWith("Ready to scan") && window.Told.StartsWith("From USB drive, " + pile) && window.Here == Page.Source);
            Check("Enter is Scan's, and the search begins", window.Key(Keys.Enter) && Soon(() => window.Told.Contains("1 game")) && window.Told.StartsWith("From USB drive, " + pile));
            Press("Back"); Check("Back leads to the two folders, with the row as it was", window.Here == Page.Source && Text("from") == pile && Can("Scan")); Press("Back"); Check("and out", window.Here == Page.Games); Check("nothing is kept for the next time", Press("Add to server") && Text("from") == "Not selected" && !Can("Scan"));
        });

        Case("The player says no to Windows' question: back in the helper's window, Wi-Fi says that the firewall blocks", delegate
        {
            bool keptOut = false; window.Blocked = () => keptOut; window.Listens = () => true; Sync(); Press("way Wi-Fi"); keptOut = true; Check("asked", Soon(() => Text("ask") == "Waiting for permission") && Text("searching") == "Searching");
            // Windows' question takes the place in front, and gives it back with the answer.
            window.Fronted(false); Check("while the question is in front it is waited for", Text("ask") == "Waiting for permission"); window.Fronted(true);
            Check("answered with no: that is said, with the way out, and nothing searches", Soon(() => Text("ask") == "Blocked by Windows Firewall, Allow PixelRelay Helper in Windows Security") && window.Part("searching") == null); keptOut = false; Check("allowed in Windows after all, it is searched", Soon(() => Text("ask") == "PixelRelay \u203A Set up game library \u203A Use helper" && Text("searching") == "Searching"));
        });
        Case("The player says yes to Windows' question: back in the helper's window nothing is called blocked", delegate
        {
            bool keptOut = false, said = false; window.Blocked = () => keptOut; window.Listens = () => true; Sync(); Press("way Wi-Fi"); keptOut = true; Soon(() => Text("ask") == "Waiting for permission"); window.Fronted(false); keptOut = false; window.Fronted(true);
            for (int i = 0; i < 400; i++) { Application.DoEvents(); window.Refresh0(); said |= (Text("ask") ?? "").StartsWith("Blocked"); Thread.Sleep(10); } Check("it is searched, with the way to go on the handheld", !said && Text("ask") == "PixelRelay \u203A Set up game library \u203A Use helper" && Text("searching") == "Searching");
        });

        Case("Somebody said no to Windows' question before: Wi-Fi says that the firewall blocks, with the way out", delegate
        {
            bool keptOut = true; window.Blocked = () => keptOut; window.Listens = () => true; Sync(); Press("way Wi-Fi");
            Check("that is said, and nothing searches", Soon(() => Text("ask") == "Blocked by Windows Firewall, Allow PixelRelay Helper in Windows Security") && window.Part("searching") == null); keptOut = false; Check("allowed in Windows, it is searched", Soon(() => Text("ask") == "PixelRelay \u203A Set up game library \u203A Use helper" && Text("searching") == "Searching"));
        });

        Case("A folder that cannot be the source is said, and nothing is looked through", delegate
        {
            choose = new[] { roms }; Add(); Check("the server's own library", Text("wrong") == "Folder is the server\u2019s games folder" && window.Here == Page.Source && desk.View.Stage == Stage.Idle && !Can("Scan"));
            Put(roms, "gba/Kept.gba", Game(4096, 61)); choose = new[] { Path.GetDirectoryName(roms) }; Add(); Check("the folder above it, with nothing in it but the server's games: the same is said", Soon(() => Text("nothing") == "Folder is the server\u2019s games folder") && !CanCopy());
            Put(home, "RomM/Mine/Other.gba", Game(4096, 62)); choose = new[] { Path.Combine(home, "RomM") }; Add(); Check("games of the player's beside the server's are found all the same", Soon(() => CanCopy()) && window.Part("nothing") == null); File.Delete(Path.Combine(home, "RomM", "Mine", "Other.gba"));
            choose = new[] { pile }; Add(); Check("a folder that is not above it, and has no games", Soon(() => Text("nothing") == "No games in folder")); choose = new[] { Environment.GetEnvironmentVariable("SystemDrive") + "\\" }; Add(); Check("the whole drive of Windows", Text("wrong") == "Entire drive not supported" && window.Here == Page.Source && desk.View.Stage == Stage.Idle);
        });

        Case("Without a server the way to one stands there, and the games follow", delegate
        {
            desk.Server = null; Press("Transfer games"); Check("both ways to a server", Text("under") == "Server required" && window.Every().OfType<Card>().Select(c => c.Name).SequenceEqual(new[] { "Set up server", "Connect server" })); desk.Server = GamesFolder.Of(roms); Check("one that is found meanwhile is enough", Soon(() => Can("Add to server"))); desk.Server = null; window.Refresh0(); Press("Connect server"); Check("and it leads there", Text("title") == "Connect server");
        });

        Case("Looking is said with its count, and one game that cannot be read is no reason for the others to stay", delegate
        {
            for (int n = 0; n < 400; n++) Put(pile, "many/n" + n + ".gba", Game(3000, n)); HashSet<string> counts = new HashSet<string>(); Add(); Soon(() => { System.Text.RegularExpressions.Match m = System.Text.RegularExpressions.Regex.Match(window.Told, "Searching \u00B7 ([0-9,]+) files?"); if (m.Success) counts.Add(m.Groups[1].Value); return window.Told.Contains("400 games"); });
            Check("the number of files grew: " + string.Join(" ", counts.Take(6)), counts.Count > 1); string held = Path.Combine(pile, "many", "n7.gba");
            using (new FileStream(held, FileMode.Open, FileAccess.Read, FileShare.None)) { Copy(); Check("the others are copied, and how many of how many is said", Soon(() => window.Told.Contains("399 of 400 copied"))); }
            Check("the one is among those not included", Text("files") == "1 file not included" && Press("Show files") && window.Told.Contains("1 file not included")); Check("with its reason", desk.Stays.Single().Name == "n7.gba" && desk.Stays.Single().Reason == "Read error" && Tree(roms).Count == 399); Check("and the way to its folder", Can("Open " + held));
        });

        Case("Comparing with the server is said, with a ring that turns and a count that grows", delegate
        {
            // The same games on both sides under other names: each is found by what is in it, which takes its time.
            for (int n = 0; n < 150; n++) { byte[] game = Game(3000, n); Put(pile, "many/n" + n + ".gba", game); Put(roms, "gba/s" + (999 - n) + ".gba", game); }
            HashSet<string> counts = new HashSet<string>(); bool compared = false, ring = true, mixed = false, back = true; System.Text.RegularExpressions.Regex files = new System.Text.RegularExpressions.Regex("^([0-9,]+) files?$");
            Add(); bool ended = Soon(() =>
            {
                string told = window.Told; bool searching = told.Contains("Searching"), comparing = told.EndsWith(". Comparing"); mixed |= searching && told.Contains("Comparing");
                if (comparing) { compared = true; Drawn turns = window.Part("comparing"); ring &= turns is Ring; back &= Can("Back"); System.Text.RegularExpressions.Match m = files.Match(Text("comparing") ?? ""); if (m.Success) counts.Add(m.Groups[1].Value); }
                return Text("nothing") == "150 already on server";
            });
            Check("it came to its end: every game is there already", ended && Tree(roms).Count == 150); Check("while the games were compared the count said Comparing, and never Searching with it", compared && !mixed);
            Check("a ring stood in the workspace, and Back beside it", compared && ring && back); Check("the number of files under the ring grew: " + string.Join(" ", counts.Take(6)), counts.Count > 1);
            Check("the ring is gone with the comparing", window.Part("comparing") == null && !window.Told.Contains("Comparing"));
            Press("Back"); Add(); bool again = Soon(() => window.Told.EndsWith(". Comparing")); Check("Back ends the comparing", again && Press("Back") && window.Here == Page.Source && Soon(() => desk.View.Stage == Stage.Idle) && Tree(roms).Count == 150);
        });

        Case("After a console was answered the games are compared anew, and the page says that and not Searching", delegate
        {
            for (int n = 0; n < 150; n++) { byte[] game = Game(3000, n); Put(pile, "many/n" + n + ".gba", game); Put(roms, "gba/s" + (999 - n) + ".gba", game); }
            Put(pile, "misc/what.bin", Enumerable.Repeat((byte)200, 5000).ToArray()); Add(); Check("one folder has a question", Soon(() => Text("folders") == "1 folder without a console"));
            Check("the folders", Press("Show folders") && Soon(() => window.Here == Page.Check)); Choice choice = window.Part(Path.Combine(pile, "misc")) as Choice; if (choice != null) { choice.Press(); Application.DoEvents(); }
            ListBox list = Lists().FirstOrDefault(); Check("its console is chosen", list != null); if (list != null) { list.SelectedIndex = list.FindString("Atari 2600"); SendMessage(list.Handle, 0x100, (IntPtr)Keys.Enter, IntPtr.Zero); }
            // No folder is looked through again: from the first moment the page says what is done, or what came of it.
            Press("Back"); string first = window.Told; bool searched = first.Contains("Searching"); bool ended = Soon(() => { searched |= window.Told.Contains("Searching"); return window.Here == Page.Work && window.Told.EndsWith(". 1 game"); });
            Check("the one game is found", ended); Check("nothing said Searching: " + first.Substring(first.LastIndexOf(". ") + 2), !searched && (first.EndsWith(". Comparing") || first.EndsWith(". 1 game")));
        });

        Case("A file that is not included has Open folder, which leads to the folder it lies in", delegate
        {
            // The folder is named to Windows with a backslash at its end, so that a program of the same name beside it cannot be meant.
            string folder = Path.Combine(pile, "Old, [mixed] & more's") + "\\", empty = Put(pile, "Old, [mixed] & more's/nothing (v1.0).gba", new byte[0]); Put(pile, "one/Good.gba", Game(3000, 1)); Put(pile, "misc/what.bin", Enumerable.Repeat((byte)200, 5000).ToArray());
            string selected = null; bool selects = true; window.Selects = path => { selected = path; return selects; };
            Add(); Check("one file stays", Soon(() => Text("files") == "1 file not included") && Press("Show files") && Soon(() => window.Here == Page.Check)); Check("its row has the name, the reason and the button", Said("nothing (v1.0).gba, Empty") && Can("Open " + empty) && Text("Open " + empty) == "Open folder");
            Press("Open " + empty); Check("the folder is opened with the file selected, by its whole path", Soon(() => selected == empty) && opened == null); Check("the row stays as it was", Said("nothing (v1.0).gba, Empty") && window.Here == Page.Check);
            // Windows cannot select it: the folder itself is opened, as the helper opens any folder.
            selects = false; Press("Open " + empty); Check("where the file cannot be selected the folder is opened", Soon(() => opened == folder)); File.Delete(empty); selected = opened = null; selects = true;
            Press("Open " + empty); Check("the file is gone meanwhile: its folder is opened", Soon(() => opened == folder) && selected == null); Directory.Delete(folder); opened = null;
            Press("Open " + empty); Check("the folder is gone as well: the row says so, and nothing is opened", Soon(() => Said("nothing (v1.0).gba, Folder not found")) && opened == null && selected == null && !Said("nothing (v1.0).gba, Empty"));
            Directory.CreateDirectory(folder); Press("Open " + empty); Check("it is back: the folder is opened, and the row has its reason again", Soon(() => opened == folder && Said("nothing (v1.0).gba, Empty")));
            Press("Back"); Check("a folder without a console keeps its choice, and has no such button", Press("Show folders") && Soon(() => window.Part(Path.Combine(pile, "misc")) is Choice) && !window.Every().Any(p => p.AccessibleName == "Open folder"));
        });

        Case("A file on a handheld that is not included has no Open folder", delegate
        {
            StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")); Put(Path.Combine(home, "pocket"), "ROMs/GBA/Own.gba", Game(4000, 1)); Put(Path.Combine(home, "pocket"), "ROMs/GBA/nothing.gba", new byte[0]); cable.All.Add(pocket); cable.There.Add(pocket); cable.Chosen = pocket.Root + "\\ROMs";
            Check("compared", Sync(pocket.Root)); Check("one file is not included", Soon(() => Text("files") == "1 file not included") && Press("Show files") && Soon(() => window.Here == Page.Check));
            Check("it has its reason, and nothing to press but Back", Said("nothing.gba, Empty") && !window.Every().Any(p => p.AccessibleName == "Open folder"));
        });

        Case("Organize game folders: the games of a folder are sorted into a folder of the player's own, and not into the server", delegate
        {
            string sorted = Path.Combine(home, "Sorted"); Directory.CreateDirectory(sorted); Put(pile, "a/One.gba", Game(3000, 1)); Put(pile, "a/Two.gba", Game(3000, 2)); Put(pile, "a/Boy.gb", Boy(3));
            string[] to = new string[0]; int asked = 0; window.Folders = (title, several, begins) => { if (title != "Select destination") return choose; asked++; return several ? new string[0] : to; };
            Check("Transfer games has three ways, the two that were there first", Press("Transfer games") && window.Here == Page.Games && Text("Add to server") == "Add to server. From a folder, drive or NAS" && Text("Sync with handheld") == "Sync with handheld. Games only" && Text("Organize game folders") == "Organize game folders. To a folder or drive");
            Check("one page asks for both folders, and names no server: " + window.Told, Press("Organize game folders") && window.Here == Page.Source && window.Told == "From Games from, Not selected. To Games to, Not selected. Select both folders" && Text("from") == "Not selected" && Text("to") == "Not selected" && Can("Browse from") && Can("Browse to") && !Can("Scan"));
            choose = new[] { pile }; Press("Browse from"); Check("with the source chosen nothing is asked for and nothing starts: the other row waits", asked == 0 && window.Here == Page.Source && Text("from") == pile && window.Told.Contains("To Games to, Not selected") && window.Told.EndsWith("Select both folders") && !Can("Scan") && desk.View.Stage == Stage.Idle);
            Press("Browse to"); Check("its own Browse asks for the folder, once; with none chosen the row stays", asked == 1 && Text("to") == "Not selected" && !Can("Scan"));
            to = new[] { Environment.GetEnvironmentVariable("SystemDrive") + "\\" }; Press("Browse to"); Check("the drive Windows is on is not taken whole: " + Text("wrong"), window.Here == Page.Source && Text("wrong") == "Entire drive not supported" && Text("to") == "Not selected" && !Can("Scan"));
            to = new[] { pile }; Press("Browse to"); Check("the source itself is no destination: " + Text("wrong"), Text("wrong") == "Folder is the destination" && Text("to") == "Not selected");
            to = new[] { sorted }; Press("Browse to"); Check("the folder is taken, and Scan is lit: " + window.Told, Text("to") == sorted && window.Part("wrong") == null && Can("Scan") && window.Told.EndsWith("Ready to scan") && window.Told.Contains("To This PC, " + sorted + ", ") && desk.View.Stage == Stage.Idle);
            choose = new[] { sorted }; Press("Browse from"); Check("the folder itself is no source, and the row keeps what it had: " + Text("wrong"), Text("wrong") == "Folder is the destination" && Text("from") == pile);
            choose = new[] { home }; Press("Browse from"); Check("nor a folder that it lies in", Text("wrong") == "Folder is the destination" && Text("from") == pile);
            choose = new[] { pile }; Press("Scan"); Check("the games are found, and the folder is named where the server stands on the other way: " + window.Told, Soon(() => window.Told.EndsWith(". 3 games")) && window.Told.Contains("To This PC, " + sorted + ", ") && window.Told.Contains(" free.") && !window.Told.Contains("Server"));
            Check("nothing is made by choosing and searching", Tree(sorted).Count == 0 && !Directory.Exists(Path.Combine(sorted, "roms")));
            Check("copied", Copy() && Soon(() => window.Told.Contains("3 copied"))); Check("by console, in the layout a RomM library has: " + string.Join(" ", Tree(sorted)), Tree(sorted).SequenceEqual(new[] { "roms/gb/Boy.gb", "roms/gba/One.gba", "roms/gba/Two.gba" })); Check("and nothing went to the server", Tree(roms).Count == 0 && window.Told.Contains("To This PC, " + sorted));
            Check("Done ends the path", Press("Done") && window.Here == Page.Start); asked = 0;
            Check("Add to server means the server, and asks for no folder", Press("Transfer games") && Press("Add to server") && window.Told.Contains("To Server, ") && window.Part("Browse to") == null && Browse() && Soon(() => window.Told.EndsWith(". 3 games")) && asked == 0 && window.Told.Contains("To Server, ") && !window.Told.Contains(sorted));
            Press("Back"); Check("Back leads to the three ways", Press("Back") && window.Here == Page.Games);
            Press("Organize game folders"); Check("nothing is kept from the last time", Text("from") == "Not selected" && Text("to") == "Not selected"); Browse(); Check("what the folder has is known by its contents: " + Text("nothing"), Soon(() => Text("nothing") == "3 already in folder"));
            Check("the folder is a games folder now, as a RomM library is", GamesFolder.Of(sorted) != null && GamesFolder.Of(sorted).Root == Path.Combine(sorted, "roms"));
        });

        Case("Organize game folders leaves the server's games where they are, and moves only what has a confirmed copy", delegate
        {
            // The server's library lies in the folder that is searched, and has games of its own. The folder the games go to is elsewhere.
            string all = Path.Combine(home, "everything"), library = Path.Combine(all, "RomM", "library", "roms"), mine = Path.Combine(all, "My games"), sorted = Path.Combine(home, "Sorted");
            Directory.CreateDirectory(sorted); Put(library, "gba/On the server.gba", Game(6000, 50)); Put(library, "snes/Also there.gba", Game(6100, 51)); desk.Server = helper.Folder = GamesFolder.Of(library);
            for (int n = 0; n < 3; n++) Put(mine, "gba/Game " + n + ".gba", Game(5000 + n, n)); Put(mine, "gba/Game 1.sav", new byte[] { 1 }); Put(mine, "There.gba", Game(5000, 70)); Put(sorted, "roms/gba/Other name.gba", Game(5000, 70));
            string[] to = { sorted }; window.Folders = (title, several, begins) => title == "Select destination" ? to : choose; Dictionary<string, string> server = Sums(library), before = Sums(mine);
            Func<bool> toSource = () => { if (window.Here == Page.Start) Press("Transfer games"); if (window.Here == Page.Games) Press("Organize game folders"); return window.Here == Page.Source; };
            toSource(); choose = new[] { library }; Press("Browse from"); Check("the server's games folder is no source: " + Text("wrong"), window.Here == Page.Source && Text("wrong") == "Folder is the server\u2019s games folder" && Text("from") == "Not selected");
            choose = new[] { Path.Combine(library, "gba") }; Press("Browse from"); Check("nor a folder in it", Text("wrong") == "Folder is the server\u2019s games folder");
            Press("Browse to"); choose = new[] { Path.Combine(sorted, "roms", "gba") }; Press("Browse from"); Check("a folder that lies in the destination is no source: " + Text("wrong"), Text("wrong") == "Folder is the destination" && Text("from") == "Not selected");
            to = new[] { Path.Combine(library, "gba") }; Press("Browse to"); Check("a folder in the server's games folder is no destination, and the row keeps the one it had: " + Text("wrong"), Text("wrong") == "Folder is the server\u2019s games folder" && Text("to") == sorted && !Directory.Exists(Path.Combine(library, "gba", "roms")));
            to = new[] { sorted }; choose = new[] { all }; Press("Browse from"); Press("Scan"); Check("the folder that holds the server is searched, and the server's games are not among what is found: " + window.Told, Soon(() => Can("Copy")) && window.Told.EndsWith(". 3 games") && Text("have") == "1 already in folder");
            // Broken off after the second game was copied and before its original went: nothing is deleted that has no confirmed copy.
            int copied = 0; Moving.Step = step => { if (step == "copied" && ++copied == 2) desk.Stop(); };
            Check("Move is offered, and asks", Can("Move") && Press("Move") && window.Here == Page.Move && window.Told.Contains("Move 3 games?")); Press("Move"); Check("stopped in the middle: " + window.Told, Soon(() => desk.View.Stage == Stage.Stopped)); Moving.Step = delegate { };
            List<string> there = Tree(sorted), left = Tree(mine); Check("every game is whole in one place or the other: " + string.Join(" ", left), Enumerable.Range(0, 3).All(n => { string name = "gba/Game " + n + ".gba"; bool here = left.Contains(name), arrived = there.Contains("roms/" + name); return (here || arrived) && (!arrived || File.ReadAllBytes(Path.Combine(sorted, "roms", "gba", "Game " + n + ".gba")).SequenceEqual(Game(5000 + n, n))) && (!here || File.ReadAllBytes(Path.Combine(mine, "gba", "Game " + n + ".gba")).SequenceEqual(Game(5000 + n, n))); }) && left.Count(n => n.StartsWith("gba/Game ") && n.EndsWith(".gba")) > 0);
            Check("it goes on with Move", Can("Move") && Press("Move") && Soon(() => window.Told.Contains("3 moved")));
            Check("the games are in the folder by console, under roms: " + string.Join(" ", Tree(sorted)), Tree(sorted).SequenceEqual(new[] { "roms/gba/Game 0.gba", "roms/gba/Game 1.gba", "roms/gba/Game 2.gba", "roms/gba/Other name.gba" }));
            Check("what is no game is left, and the one the folder had already: " + string.Join(" ", Tree(mine)), Tree(mine).SequenceEqual(new[] { "There.gba", "gba/Game 1.sav" }) && Text("have") == "1 already in folder");
            Check("nothing of the server was moved, copied or changed", Same(server, Sums(library), null) && Tree(library).Count == 2);
        });

        Case("A folder with a games folder somewhere below it is no library: the games go below roms in the chosen folder", delegate
        {
            string drive = Path.Combine(home, "Drive"), sorted = Path.Combine(drive, "roms"); Put(drive, "Emulation/roms/readme.txt", new byte[] { 1 }); Put(pile, "a/One.gba", Game(3000, 1));
            string[] to = { drive }; window.Folders = (title, several, begins) => title == "Select destination" ? to : choose; Press("Transfer games"); Press("Organize game folders"); choose = new[] { pile }; Browse();
            Check("found", Soon(() => Can("Copy")) && Copy() && Soon(() => window.Told.Contains("1 copied"))); { Scene compares = new Scene { Page = Page.Work, Place = drive, Server = "x" }; compares.View.Way = Way.PcToServer; compares.View.Stage = Stage.Looking; compares.View.Compares = compares.View.ToFolder = true; compares.View.Sources.Add(pile); using (PixelRelayHelper.Window shown = new PixelRelayHelper.Window(compares)) { Ring ring = shown.Part("comparing") as Ring; Check("while it compares, the ring has the folder's picture at the right and not the server's", ring != null && ring.From == "Pc" && ring.To == "Pc"); }
              compares.Place = null; using (PixelRelayHelper.Window shown = new PixelRelayHelper.Window(compares)) { Ring ring = shown.Part("comparing") as Ring; Check("and the server's on the way to the server", ring != null && ring.To == "Server"); } }
            Check("below roms in the folder that was chosen: " + string.Join(" ", Tree(drive)), Tree(drive).SequenceEqual(new[] { "Emulation/roms/readme.txt", "roms/gba/One.gba" }) && Directory.Exists(sorted));
        });

        Case("From a PC the consoles stand as rows, each with the folder its games were found in and the way to it", delegate
        {
            // A console in one folder; one whose games each have a folder of their own, and a third game elsewhere.
            for (int n = 0; n < 4; n++) Put(pile, "GBA/Game " + n + ".gba", Game(5000 + n, n)); Put(pile, "GB sets/Boy 1/Boy 1.gb", Boy(1)); Put(pile, "GB sets/Boy 2/Boy 2.gb", Boy(2)); Put(pile, "Downloads/new/Boy 3.gb", Boy(3)); string opened0 = null; window.Opens = what => opened0 = what;
            Add(); Check("found", Soon(() => Can("Copy")) && window.Told.EndsWith(". 7 games")); Check("no tiles on this way", !window.Every().OfType<Plate>().Any());
            string gba = Path.Combine(pile, "GBA"), sets = Path.Combine(pile, "GB sets"), other = Path.Combine(pile, "Downloads", "new");
            Check("a console in one folder is one row: its name, the folder, the count: " + Text("console gba"), Text("console gba") == "Game Boy Advance, " + gba + ", 4 games");
            Check("games with a folder of their own are one row with the folder that holds them, and a game elsewhere is a row of its own: " + Text("console gb") + " / " + Text("console gb " + other), Text("console gb") == "Game Boy, " + sets + ", 2 games" && Text("console gb " + other) == "Game Boy, " + other + ", 1 game");
            List<Row> rows = window.Every().OfType<Row>().ToList(); Check("the console with the most games first, and the rows add up to the total: " + string.Join(" | ", rows.Select(r => r.AccessibleName)), rows.Count == 3 && rows[0].Name == "console gba" && rows.Sum(r => int.Parse(r.AccessibleName.Substring(r.AccessibleName.LastIndexOf(", ") + 2).Split(' ')[0])) == 7);
            Check("the columns are named above the list", Text("head console") == "CONSOLE" && Text("head folder") == "FOLDER" && Text("head games") == "GAMES");
            Check("each row has the way to its folder, and it opens that folder itself", Can("Open " + gba) && Can("Open " + other) && Press("Open " + other) && Soon(() => opened0 == other + "\\") && Said("Game Boy, " + other + ", 1 game"));
            Directory.Move(other, other + " away"); opened0 = null; Press("Open " + other); Check("a folder that is gone says so, and keeps its count: " + Text("console gb " + other), Soon(() => Text("console gb " + other) == "Game Boy, Folder not found, 1 game") && opened0 == null); Directory.Move(other + " away", other);
            Check("the line above the buttons and the buttons are as they were", Can("Copy") && Can("Back") && Can("Add folder") && window.Told.Contains("To Server, "));
            bool part = false; int seen = 0; Moving.Step = step => { if (step == "copied" && ++seen == 2) for (int i = 0; i < 80 && !part; i++) Thread.Sleep(25); };
            // A move tells each of its steps, so it can be held for a moment while the page is read.
            Press("Move"); Press("Move"); Soon(() => { string says = Text("console gba") ?? ""; part |= says.EndsWith(" of 4"); return window.Told.Contains("7 moved"); }); Moving.Step = delegate { };
            Check("while they went a row said how many of how many", part); Check("at the end each row has its count again: " + Text("console gba"), Text("console gba") == "Game Boy Advance, " + gba + ", 4 games" && Tree(roms).Count == 7);
        });

        Case("With a handheld the consoles are tiles that are ticked, as they were", delegate
        {
            for (int c = 0; c < 3; c++) Put(roms, new[] { "gb", "gbc", "nes" }[c] + "/One.bin", Enumerable.Repeat((byte)(c + 1), 5000).ToArray()); StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")); cable.All.Add(pocket); cable.There.Add(pocket); Directory.CreateDirectory(Path.Combine(home, "pocket", "ROMs")); cable.Chosen = pocket.Root + "\\ROMs";
            Sync(pocket.Root); Check("compared", Press("Download")); Check("three tiles, no rows, and a tile is ticked by a press", Soon(() => window.Every().OfType<Plate>().Count() == 3) && !window.Every().OfType<Row>().Any() && Press("console gb") && Can("Download"));
        });

        Case("Moving: asked once, never by Enter, and the old folder is left with what is no game", delegate
        {
            for (int n = 0; n < 3; n++) Put(pile, "gba/Game " + n + ".gba", Game(5000 + n, n)); Put(pile, "gba/Game 1.sav", new byte[] { 1 }); Put(pile, "There.gba", Game(5000, 70)); Put(roms, "gba/Other name.gba", Game(5000, 70)); Dictionary<string, string> before = Sums(pile); Add(); Soon(() => Can("Copy")); Check("Copy is the main button, and Move stands beside it", Can("Move") && window.Part("Move").Right < window.Part("Copy").Left);
            Press("Move"); Check("it asks, and says what is deleted and what stays", window.Here == Page.Move && window.Told.Contains("Move 3 games?") && Text("site " + pile) == pile + ", Games and emptied folders deleted after verified copy" && Text("site Saves and other files") == "Saves and other files, Remain in " + pile); window.Key(Keys.Enter); Check("Enter moves nothing", window.Here == Page.Move);
            for (int i = 0; i < 9 && (window.ActiveControl == null || window.ActiveControl.Name != "Move"); i++) window.Key(Keys.Tab); window.Key(Keys.Enter); Check("also not on the button itself", window.ActiveControl.Name == "Move" && window.Here == Page.Move); Press("Cancel"); Check("Cancel leads back, and nothing was touched", window.Here == Page.Work && Same(before, Sums(pile), null) && Tree(roms).Count == 1); Drawn.Framed = false; window.ActiveControl = null;
            Press("Move"); window.Key(Keys.Tab); window.Key(Keys.Tab); Type(Keys.Space); Check("Space presses it", Soon(() => window.Told.Contains("3 moved"))); Check("the end says what became of them, and leads nowhere", window.Told.Contains("Games moved") && window.Part("goes on") == null && !Said("Next:") && !Said("Scan") && window.Part("Open RomM") == null && Can("Add more") && Text("have") == "1 already on server"); Check("what is no game is left, and the one the server had", Tree(pile).SequenceEqual(new[] { "There.gba", "gba/Game 1.sav" }) && Tree(roms).Count == 4); Check("after a move: Done leads to the first page, and the window stays open", Press("Done") && window.Here == Page.Start && !window.IsDisposed && Text("title") == "PixelRelay Helper" && Can("Transfer games"));
        });

        Case("A move that is stopped goes on with Move", delegate
        {
            for (int n = 0; n < 60; n++) Put(pile, "Game " + n + ".gba", Game(3000000, n)); Add(); Soon(() => Can("Move")); Press("Move"); Press("Move"); Soon(() => desk.View.Arrived >= 2); Press("Stop"); Soon(() => desk.View.Stage == Stage.Stopped); int had = Tree(roms).Count; Check("what was moved is there, the rest is in its place", had < 60 && Tree(pile).Count == 60 - had && window.Told.Contains("Stopped \u00B7 " + had + " of 60 moved")); Check("there is Move, and no Copy", Can("Move") && window.Part("Copy") == null); window.Key(Keys.Enter); Check("not by Enter", desk.View.Stage == Stage.Stopped);
            Press("Move"); Check("and it ends", Soon(() => window.Told.Contains("60 moved")) && Tree(pile).Count == 0 && Tree(roms).Count == 60);
        });

        Case("Stopped, it goes on with what is left; closed, it leaves nothing half", delegate
        {
            for (int n = 0; n < 80; n++) Put(pile, "Game " + n + ".gba", Game(3000000, n)); Add(); Soon(() => window.Told.Contains("80 games")); Copy(); Check("it copies", Soon(() => desk.View.Arrived >= 2) && window.Told.Contains(" of 80")); Check("Esc does nothing then", window.Key(Keys.Escape) && desk.View.Stage == Stage.Copying);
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

        Case("A long server folder keeps its end at the top of the page that asks where the games are", delegate
        {
            // What is written is looked at as the player sees it: the top of the page as a picture, where the folder stands under the server's name.
            Func<string, string> top = library => { using (PixelRelayHelper.Window one = new PixelRelayHelper.Window(new Scene { Page = Page.Source, View = new PixelRelayHelper.View { Way = Way.PcToServer }, Server = library })) using (Bitmap picture = one.Picture()) { System.Text.StringBuilder all = new System.Text.StringBuilder(); for (int y = 0; y < 170 * Style.Scale; y++) for (int x = 0; x < picture.Width; x++) all.Append((char)(picture.GetPixel(x, y).ToArgb() & 0xFFFF)); return all.ToString(); } };
            const string first = @"C:\Servers\Retro handhelds\Collection\RomM one\library", second = @"C:\Servers\Retro handhelds\Collection\RomM two\library";
            Check("the same folder is drawn the same", top(first) == top(first)); Check("two servers whose folders differ at the end are told apart", top(first) != top(second)); Check("and two on different drives", top(first) != top("D" + first.Substring(1)));
        });

        Case("The side that is gone is the one that says so", delegate
        {
            string library = Path.Combine(home, "RomM", "library"); Directory.Move(library, Path.Combine(home, "its library")); Join(library, Path.Combine(home, "its library")); Directory.Move(pile, Path.Combine(home, "its games")); Join(pile, Path.Combine(home, "its games")); Action<bool, string> gone = delegate(bool to, string word) { Func<int, string> side = n => window.Told.Split(new[] { ". To " }, StringSplitOptions.None)[n]; bool right = Soon(() => side(to ? 1 : 0).Contains(word)) && !side(to ? 0 : 1).Contains("Not "); Check(side(to ? 1 : 0).Split(',')[0] + ", and it alone, says " + word, right && !CanCopy()); };
            for (int n = 0; n < 40; n++) Put(pile, "Game " + n + ".gba", Game(2000000, n)); Add(); Soon(() => window.Told.Contains("40 games")); Copy(); Soon(() => desk.View.Arrived >= 2); Directory.Delete(library);
            gone(true, "Not found"); Check("no game failed by that", desk.View.Failed == 0); Join(library, Path.Combine(home, "its library")); Check("back again it can go on", Soon(() => CanCopy()));
            int had = desk.View.Arrived; Copy(); Soon(() => desk.View.Arrived > had); Directory.Delete(pile); gone(false, "Not found"); Join(pile, Path.Combine(home, "its games")); Check("and so it can then", Soon(() => CanCopy())); Press("Back");
            // In the middle of a look: the folder of the server is taken away as it begins.
            Directory.Delete(library); Browse(); gone(true, "Not found"); Join(library, Path.Combine(home, "its library")); Check("and it looks again by itself", Soon(() => CanCopy())); Press("Back");

            Press("Back"); StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")); cable.All.Add(pocket); cable.There.Add(pocket); string sd = Path.Combine(home, "pocket", "SD card", "ROMs"); for (int n = 0; n < 40; n++) Put(sd, "GBA/Own " + n + ".gba", Game(2000000, 100 + n)); cable.Chosen = pocket.Root + "\\SD card\\ROMs"; Action<bool, string> lost = delegate(bool server, string word) { string[] ends = window.Told.Split(new[] { ". To " }, StringSplitOptions.None); bool right = Soon(() => window.Told.Split(new[] { ". To " }, StringSplitOptions.None)[server ? 1 : 0].Contains(word)); Check((server ? "the server" : "the handheld") + " says " + word, right && !window.Told.Split(new[] { ". To " }, StringSplitOptions.None)[server ? 0 : 1].Contains("Not ")); };
            Sync(pocket.Root); Press("Upload"); Soon(() => desk.View.Arrived >= 2); Directory.Delete(library); lost(true, "Not found"); Check("then it cannot go on", !Can("Upload")); Join(library, Path.Combine(home, "its library")); Check("back again it can", Soon(() => Can("Upload")));
            had = desk.View.Arrived; Press("Upload"); Soon(() => desk.View.Arrived > had); cable.There.Clear(); pocket.Gone = true; lost(false, "Not connected"); pocket.Gone = false; cable.There.Add(pocket); Check("and so it can when the cable is back", Soon(() => Can("Upload"))); Press("Back"); Check("Back leads to what is missing where, with what is left", window.Here == Page.Compared && Soon(() => Can("Upload")) && !Pair0.StartsWith("40 games"));
        });

        Case("The keyboard does all of it", delegate
        {
            Put(pile, "A.gba", Game(5000, 1)); Check("nothing is marked", !Drawn.Framed && window.ActiveControl == null); Check("Enter does nothing where there is no main button", window.Key(Keys.Enter) && window.Here == Page.Start);
            window.Key(Keys.Tab); Check("Tab goes to the first card, with a frame", Drawn.Framed && window.ActiveControl.Name == "Set up server"); window.Key(Keys.Tab); Check("and to the next", window.ActiveControl.Name == "Connect server"); window.Key(Keys.Tab | Keys.Shift); Check("Shift and Tab go back", window.ActiveControl.Name == "Set up server"); window.Key(Keys.Tab); window.Key(Keys.Tab);
            window.Key(Keys.Enter); Check("Enter presses what has the frame", window.Here == Page.Games); Action<string> on = name => { for (int i = 0; i < 20 && (window.ActiveControl == null || window.ActiveControl.Name != name); i++) window.Key(Keys.Tab); }; on("Add to server"); Type(Keys.Space); on("Browse This PC"); Check("where from is chosen with it", window.Here == Page.Source && window.ActiveControl.Name == "Browse This PC"); Type(Keys.Space);
            Soon(() => window.Told.Contains("1 game")); List<string> way = new List<string>(); window.ActiveControl = null; for (int i = 0; i < 4; i++) { window.Key(Keys.Tab); way.Add(window.ActiveControl.Name); } Check("each button can be reached, the row's first: " + string.Join(", ", way), way.Count == 4 && way[0].StartsWith("Open " + pile) && way.Skip(1).SequenceEqual(new[] { "Back", "Add folder", "Copy" }));
            Drawn.Framed = false; Check("Esc is Back", window.Key(Keys.Escape) && window.Here == Page.Source); Browse(); Soon(() => CanCopy()); Check("Enter is the main button", window.Key(Keys.Enter) && Soon(() => window.Told.Contains("1 copied")));
            // Space, and a choice from the list, on the page of what is to be checked; and a tick.
            Put(pile, "misc/what.bin", Enumerable.Repeat((byte)200, 5000).ToArray()); window.Key(Keys.Tab); while (window.ActiveControl.Name != "Add more") window.Key(Keys.Tab); Type(Keys.Space); Check("Space presses", window.Here == Page.Source); Browse(); Soon(() => window.Part("Show folders") != null); while (window.ActiveControl == null || window.ActiveControl.Name != "Show folders") window.Key(Keys.Tab); Type(Keys.Space); window.Key(Keys.Tab);
            Check("the choice can be reached", window.ActiveControl is Choice); Type(Keys.Space); Application.DoEvents(); ListBox list = Lists().FirstOrDefault(); Check("its list opens", list != null); if (list != null) { list.SelectedIndex = list.FindString("Atari 2600"); SendMessage(list.Handle, 0x100, (IntPtr)Keys.Enter, IntPtr.Zero); } Check("and Enter takes the console", Soon(() => window.ActiveControl != null && window.ActiveControl.AccessibleName == "Console for misc, Atari 2600")); window.Key(Keys.Escape); Check("Esc leads back, with the answer", Soon(() => window.Told.Contains("1 game") && window.Part("console atari2600") != null));
            Message click = Message.Create(window.Handle, 0x201, IntPtr.Zero, IntPtr.Zero); Check("a click ends the frame", Drawn.Framed && !new Clicks().PreFilterMessage(ref click) && !Drawn.Framed);
        });

        Case("Which handheld: one way is chosen, only that one is on the page, and the player picks", delegate
        {
            bool keptOut = false; int looked = 0; window.Blocked = () => { Interlocked.Increment(ref looked); return keptOut; }; int listened = 0; bool free = false; window.Listens = () => { listened++; return free; }; Sync();
            Check("two ways, each with what it means, and nothing listens yet", Text("way USB cable") == "USB cable. Not connected" && Text("way Wi-Fi") == "Wi-Fi. Through PixelRelay" && listened == 0); Drawn card = window.Part("way USB cable"); Check("it comes in from the side and stands still", Soon(() => card.Left == 36 && card.Seen >= 1)); Check("the bar says what is to be done, and nothing says that it searches", window.Told.StartsWith("From Handheld, Not connected.") && window.Told.EndsWith("Connect handheld") && !Said("Searching"));
            Press("way USB cable"); Check("the cable alone, with what to do", window.Part("way Wi-Fi") == null && window.Part("way USB cable") == null && Text("ask") == "On the handheld, set USB to File transfer"); Check("no ring turns, and nothing listens", !Said("Searching") && listened == 0);
            StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")); cable.All.Add(pocket); cable.There.Add(pocket); Check("one by cable stands there, and nothing was opened by that", Soon(() => Text("site Pocket Duo") == "Pocket Duo, Cable, Connected") && window.Part("ask") == null && window.Here == Page.Handhelds && window.Told.StartsWith("From Handheld, Not selected.") && window.Told.EndsWith("Select handheld") && !Said("Searching"));
            for (int n = 0; n < 3; n++) { StandIn more = new StandIn("More " + n, Path.Combine(home, "more" + n)); cable.All.Add(more); cable.There.Add(more); } Check("more join by themselves", Soon(() => Text("site More 2") != null)); Scroller list = window.Every().OfType<Scroller>().First(); int top = list.Top0; Check("four of them scroll", window.Key(Keys.Down) && list.Top0 < top); cable.There.RemoveAll(d => d != pocket);
            Press("Back"); Check("Back shows both ways again, and how many are there", Soon(() => Text("way USB cable") == "USB cable. 1 connected") && window.Told.EndsWith("Connect handheld"));
            Press("way Wi-Fi"); Check("the port is taken: that is said, and it can be tried again", listened == 1 && Text("ask") == "Port in use by another program" && Can("Try again")); free = true; Press("Try again"); Check("now it is waited for, with the way to go on the handheld", listened == 2 && Text("ask") == "PixelRelay \u203A Set up game library \u203A Use helper" && Text("searching") == "Searching" && window.Part("Try again") == null && window.Part("site Pocket Duo") == null);
            // Windows asks whether others may reach the program as soon as it listens, and keeps them out until it has its answer.
            keptOut = true; int before = looked; bool blocked = false; Soon(() => { blocked |= (Text("ask") ?? "").StartsWith("Blocked"); return looked >= before + 2; }); Check("while Windows' own question may be open nothing is called blocked: the page says what it waits for, and searches on", looked >= before + 2 && !blocked && Soon(() => Text("ask") == "Waiting for permission") && window.Part("ask").Seen >= 1 && Text("searching") == "Searching"); Press("Back"); Press("way Wi-Fi"); Check("Wi-Fi pressed once more: the question is no longer open, and what keeps the program out is said", Soon(() => Text("ask") == "Blocked by Windows Firewall, Allow PixelRelay Helper in Windows Security") && window.Part("searching") == null);
            keptOut = false; Check("answered with yes, the way to go on the handheld stands there again", Soon(() => Text("ask") == "PixelRelay \u203A Set up game library \u203A Use helper"));
            using (Handheld one = new Handheld(helper.ListensAt)) { one.Hello("Nova", new object[0], new object[0]); Check("over Wi-Fi it comes as well, and the ring is gone", Soon(() => Text("site Nova") == "Nova, Wi-Fi, Connected") && window.Part("searching") == null && window.Here == Page.Handhelds); }
            Press("Back"); Press("way USB cable"); cable.There.Clear(); Check("it goes from the list when it is pulled out", Soon(() => window.Part("site Pocket Duo") == null && Text("ask") != null)); Press("Back"); Check("and Back leads out", Press("Back") && window.Here == Page.Games); desk.Server = new Server("http://192.0.2.40:8080", GamesFolder.Of(roms), new Whose { Name = "DISKSTATION" }); Sync(); Check("with a server on another device there is the cable alone, and it says so", Text("way Wi-Fi") == "Wi-Fi. Not with this server" && !Can("way Wi-Fi") && Can("way USB cable"));
            using (PixelRelayHelper.Window full = new PixelRelayHelper.Window(Samples.All().First(p => p.Key == "h-f-full").Value)) Check("games that do not fit on the server are said at their own row, and the bar alarms nobody", full.Part("between Missing on server").AccessibleName.EndsWith("GB \u00B7 Not enough storage") && !((Pressed)full.Part("Upload")).Enabled && ((Pressed)full.Part("Download")).Enabled && full.Told.Contains("RomM") && full.Told.Contains("2.0 GB free") && !full.Told.Contains("Only"));
            Check("two of one name are told apart by a number", Cable.Free("Nova", new[] { "Pocket", "nova", "Nova (2)" }) == "Nova (3)");
        });

        Case("By cable: its games folder is found, both sides are compared, and games go up and then down", delegate
        {
            StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")) { Room = 10L << 30 }; cable.All.Add(pocket); cable.There.Add(pocket); string sd = Path.Combine(home, "pocket", "SD card", "ROMs"); foreach (string one in new[] { "GBA", "Super Nintendo" }) Directory.CreateDirectory(Path.Combine(sd, one));
            Put(sd, "GBA/Both.gba", Game(5000, 1)); Put(roms, "gba/Both.gba", Game(5000, 1)); for (int n = 0; n < 3; n++) Put(sd, "GBA/Own " + n + ".gba", Game(400000, 10 + n)); Put(sd, "GBA/Own 0.sav", new byte[] { 1 }); Put(sd, "GBA/bad.gba", new byte[0]); for (int n = 0; n < 4; n++) Put(roms, "gb/Boy " + n + ".gb", Boy(n)); Put(roms, "gba/Server.gba", Game(6000, 5)); desk.Server = new Server("http://localhost:8080", GamesFolder.Of(roms), new Whose { ThisPc = true }); Dictionary<string, string> hand = Sums(sd);
            Sync(); Way0("USB cable"); Soon(() => Part("Select " + pocket.Root) != null); Press("Select " + pocket.Root); Check("the folder that was found stands there", Soon(() => Text("site SD card \\ ROMs") == "SD card \\ ROMs, Found") && window.Told.Contains("Handheld, Pocket Duo, Cable") && window.Told.EndsWith("Select folder")); Press("Select SD card \\ ROMs");
            Check("what is missing where: " + Soon(() => window.Part("between On both") != null) + " " + Pair0, Pair0 == "3 games \u00B7 1 MB / 5 games \u00B7 21 KB / 1 game"); Check("each side has what is on both and what the other lacks", window.Told == "From Handheld, Pocket Duo, 4 games. To Server, " + Path.GetDirectoryName(roms) + ", 6 games. Compared"); Check("what cannot go is counted, and saves are no part of it", Text("files") == "1 file not included" && Text("next") == "Games only \u00B7 Saves sync in PixelRelay"); Press("Show files"); Check("with its reason", window.Told.Contains("1 file not included") && Said("bad.gba, Empty")); Press("Back"); Check("and back", window.Here == Page.Compared);
            Check("Upload is Enter's", window.Key(Keys.Enter) && Soon(() => window.Told.Contains("3 uploaded"))); Check("the page is back with its new numbers: " + Pair0, window.Here == Page.Compared && Pair0 == "0 games. Done. / 5 games \u00B7 21 KB / 4 games"); Check("the games are there, and the handheld is as it was", Tree(roms).Count(p => p.StartsWith("gba/Own")) == 3 && Same(hand, Sums(sd), null)); Check("the path ends there, and nothing leads on", window.Part("goes on") == null && !Said("Next:") && Text("next") == "Games only \u00B7 Saves sync in PixelRelay" && !Said("Scan") && window.Part("Open RomM") == null && Can("Done"));
            Press("Download"); Check("the consoles, none ticked", window.Part("console gb") != null && !Can("Download") && window.Told.Contains("0 games") && window.Told.Contains("10 GB free")); Press("console gb"); Check("a tick counts, with its size", window.Told.Contains("4 games \u00B7 16 KB") && Can("Download")); Press("console gb"); Press("Select all"); Check("or all", window.Told.Contains("5 games \u00B7 21 KB")); Press("console gba");
            Press("Download"); Check("back again: " + Pair0, Soon(() => window.Told.Contains("4 downloaded")) && Pair0 == "0 games. Done. / 1 game \u00B7 5 KB / 8 games" && window.Told.StartsWith("From Handheld, Pocket Duo, 8 games")); Check("into the folder of its console, a new one where there was none", Tree(sd).Count(p => p.StartsWith("gb/Boy")) == 4); Check("still nothing leads on", window.Part("goes on") == null && !Said("Next:") && !Said("Scan") && window.Part("Open RomM") == null && Can("Done"));
            pocket.Room = 1000; Press("Download"); Press("console gba"); Check("without room it cannot go", Soon(() => window.Told.Contains("Handheld, Pocket Duo, Only 1 KB free")) && !Can("Download"));
        });

        Case("An empty handheld: it says which folder it would make, and gets it with the first game", delegate
        {
            StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")) { Room = 203L << 30 }; cable.All.Add(pocket); cable.There.Add(pocket); Directory.CreateDirectory(Path.Combine(home, "pocket", "SD card")); Directory.CreateDirectory(Path.Combine(home, "pocket", "Internal shared storage")); Put(roms, "gba/One.gba", Game(5000, 1)); Sync(); Way0("USB cable"); Soon(() => Part("Select " + pocket.Root) != null); Press("Select " + pocket.Root);
            Check("a row for each storage", Soon(() => Text("site SD card") == "SD card, New folder ROMs \u00B7 203 GB free" && Text("site Internal shared storage") != null)); Press("Select SD card"); Check("everything is missing there", Soon(() => Pair0 == "0 games. Done. / 1 game \u00B7 4 KB / 0 games") && Tree(Path.Combine(home, "pocket")).Count == 0); Press("Download"); Press("Select all"); Press("Download"); Check("the folder came with the game", Soon(() => window.Told.Contains("1 downloaded")) && File.Exists(Path.Combine(home, "pocket", "SD card", "ROMs", "gba", "One.gba"))); Check("also after a download by cable alone nothing leads on", window.Part("goes on") == null && !Said("Next:") && !Said("Scan") && window.Part("Open RomM") == null && Can("Done")); Check("after a download by cable: Done leads to the first page, and the window stays open", Press("Done") && window.Here == Page.Start && !window.IsDisposed && Text("title") == "PixelRelay Helper" && Can("Transfer games"));
        });

        Case("The cable is pulled out in the middle of a download", delegate
        {
            StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")) { Room = 10L << 30 }; cable.All.Add(pocket); cable.There.Add(pocket); string sd = Path.Combine(home, "pocket", "ROMs"); Directory.CreateDirectory(Path.Combine(sd, "GBA")); cable.Chosen = pocket.Root + "\\ROMs"; for (int n = 0; n < 4; n++) Put(roms, "gba/G" + n + ".gba", Game(400000, n)); Sync(pocket.Root); Press("Download"); Press("console gba"); pocket.GoneAfter = 1000000; cable.There.Clear(); Press("Download");
            Check("it says so, and how many arrived", Soon(() => desk.View.Stage == Stage.Stopped && window.Told.Contains("Stopped \u00B7 1 of 4 downloaded") && window.Told.Contains("Pocket Duo, Not connected")) && !Can("Download")); Check("no half file has a game's name", Tree(sd).Count(p => p.EndsWith(".gba")) == 1); pocket.Gone = false; pocket.GoneAfter = long.MaxValue; cable.There.Add(pocket); Check("back again it goes on", Soon(() => Can("Download")) && Press("Download") && Soon(() => window.Told.Contains("4 downloaded")) && Tree(sd).Count == 4);
        });

        Case("An upload by cable is stopped halfway: what arrived is said, and where the player goes on", delegate
        {
            StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")) { Room = 10L << 30 }; cable.All.Add(pocket); cable.There.Add(pocket); string sd = Path.Combine(home, "pocket", "ROMs"); cable.Chosen = pocket.Root + "\\ROMs"; for (int n = 0; n < 60; n++) Put(sd, "GBA/G" + n + ".gba", Game(3000000, n)); Sync(pocket.Root);
            Press("Upload"); Soon(() => desk.View.Arrived >= 2); Press("Stop"); Soon(() => desk.View.Stage == Stage.Stopped); int had = desk.View.Arrived; Press("Back"); Check("back at what is missing where, with what arrived: " + window.Told, had < 60 && Soon(() => window.Here == Page.Compared && window.Told.Contains(had + " of 60 copied")));
            Check("with games that arrived, nothing leads on either", window.Part("goes on") == null && !Said("Next:") && Can("Done") && Can("Upload")); Press("Upload"); Check("the rest follows", Soon(() => window.Told.Contains("60 uploaded")) && Tree(roms).Count == 60); Check("after an upload by cable: Done leads to the first page, and the window stays open", Press("Done") && window.Here == Page.Start && !window.IsDisposed && Text("title") == "PixelRelay Helper" && Can("Transfer games"));
        });

        Case("Over Wi-Fi: both ways, one at a time", delegate
        {
            Put(roms, "gba/There.gba", Game(1000, 1)); Put(roms, "snes/Other.sfc", new byte[7]); Func<string, string, long, object> game = (console, name, bytes) => Handheld.Map("console", console, "name", name, "bytes", bytes); object[] up = { game("gba", "New.gba", 10), game("snes", "S.sfc", 5) }, down = { game("gba", "There.gba", 1000), game("snes", "Other.sfc", 7) };
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Ask("say", "hello", "form", 1, "name", "Nova", "room", true, "up", up, "down", down, "both", 40, "left", new object[] { "Quest" }); Sync("air"); Check("the app has compared: " + Pair0, Pair0 == "2 games \u00B7 1 KB \u00B7 1 more: Use cable / 2 games \u00B7 1 KB / 40 games" && window.Told.Contains("Nova, Wi-Fi. To Server") && window.Told.Contains(" free. Compared")); Check("a game of several files is said once, and its name is behind Show", Text("files") == null && Text("cable") == "Several files" && Press("Show cable") && Soon(() => window.Told.Contains("Several files")) && !window.Told.Contains("not included") && Said("Quest, Several files \u00B7 Use cable") && Press("Back"));
                Press("Download"); Press("console snes"); Press("Download"); Dictionary<string, object> go = one.Go(); Check("only that console goes", ((object[])go["down"]).Cast<int>().SequenceEqual(new[] { 1 })); one.Fetch(1, 0, 7); one.Ask("say", "got", "key", one.Key, "game", 1, "ok", true); one.Ask("say", "end", "key", one.Key); Check("the new numbers: " + Soon(() => window.Told.Contains("1 downloaded")) + " " + Pair0, Pair0 == "2 games \u00B7 1 KB \u00B7 1 more: Use cable / 1 game \u00B7 1 KB / 41 games" && window.Part("goes on") == null);
            }
            Check("while the app looks at its games anew nothing can be pressed, and nobody is alarmed", Soon(() => !Can("Upload") && !Can("Download")) && !window.Told.Contains("Not connected"));
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Nova", up, new[] { down[0] }); Check("back again, from an app that does not say how many are on both: that row stays away", Soon(() => Can("Upload") && window.Part("between On both") == null) && Pair0.StartsWith("2 games")); Press("Upload"); one.Go(); Check("a console is gray until its game is there", Soon(() => window.Told.Contains("0 of 2"))); one.Send(0, new byte[10]); Check("counted", Soon(() => window.Told.Contains("1 of 2")));
            }
            Check("the connection breaks", Soon(() => window.Told.Contains("Stopped \u00B7 1 of 2 uploaded") && window.Told.Contains("Nova, Not connected")) && !Can("Upload"));
            using (Handheld one = new Handheld(helper.ListensAt)) { one.Hello("Nova", new[] { up[1] }, new[] { down[0] }); Check("it goes on", Soon(() => Can("Upload")) && Press("Upload")); one.Go(); one.Send(0, new byte[5]); one.Ask("say", "end", "key", one.Key); Check("done, the page is back with its new numbers: " + Soon(() => window.Told.Contains("1 uploaded")) + " " + Pair0, Pair0.StartsWith("0 games. Done. / 1 game")); Check("the app is open on the handheld, so nobody is sent to it", window.Part("goes on") == null && Text("next") == "Games only \u00B7 Saves sync in PixelRelay" && Can("Done") && !Said("Scan") && window.Part("Open RomM") == null); }
            Soon0(() => false); Check("while the app is at that the handheld is not called gone", window.Told.Contains("Nova, Wi-Fi") && !Can("Download")); Check("over Wi-Fi: Done is Enter's, leads to the first page, and the window stays open", window.Key(Keys.Enter) && !window.IsDisposed && window.Here == Page.Start && Text("title") == "PixelRelay Helper");
        });

        Case("A server that does not answer holds up no page, and the bar says whose it is", delegate
        {
            // Everything that is asked of the server's folder hangs, as with a NAS that sleeps.
            ManualResetEvent wakes = new ManualResetEvent(false); Func<string, long> had = helper.Free; helper.Free = delegate { wakes.WaitOne(); return 1L << 40; }; Files.Asks = delegate(string at) { if (at.StartsWith(roms)) wakes.WaitOne(); };
            try
            {
                System.Diagnostics.Stopwatch time = System.Diagnostics.Stopwatch.StartNew(); desk.Server = new Server("http://192.0.2.40:8080", GamesFolder.Of(roms), new Whose { Name = "DISKSTATION" }); Press("Transfer games"); Press("Add to server"); for (int i = 0; i < 20; i++) window.Refresh0(); Check("the pages answer: " + time.ElapsedMilliseconds + " ms", time.ElapsedMilliseconds < 3000 && window.Here == Page.Source && window.Told.Contains("DISKSTATION")); Press("Back"); desk.Server = GamesFolder.Of(roms);
                using (Handheld one = new Handheld(helper.ListensAt)) { one.Hello("Nova", new[] { Handheld.Map("console", "gba", "name", "New.gba", "bytes", 10L) }, new object[0]); time.Restart(); Sync("air"); for (int i = 0; i < 40; i++) window.Refresh0(); Check("also with a handheld on Wi-Fi: " + time.ElapsedMilliseconds + " ms", time.ElapsedMilliseconds < 3000 && window.Here == Page.Compared); }
            }
            finally { wakes.Set(); helper.Free = had; Files.Asks = delegate { }; }
            Press("Back"); Press("Back"); desk.Server = new Server("http://192.0.2.40:8080", GamesFolder.Of(roms), new Whose { Name = "DISKSTATION" }); Put(pile, "A.gba", Game(5000, 1)); Add(); Check("awake it is there, by its name", Soon(() => window.Told.Contains("1 game") && window.Told.Contains("To Server, DISKSTATION") || window.Told.Contains("1 game") && window.Told.Contains("DISKSTATION"))); Copy(); Soon(() => window.Told.Contains("1 copied")); Check("and there nothing leads on either", window.Part("goes on") == null && !Said("Next:") && !Said("Scan") && window.Part("Open RomM") == null);
            window.Close(); window.Dispose(); desk = new Desk(cable); helper = new Helper(); Memory memory = new Memory(null) { Server = new Server("http://192.0.2.40:8080", GamesFolder.Of(roms), new Whose { Name = "DISKSTATION" }), IsUsed = true }; Window0(memory); window.Connecting.Asks = (at, seconds) => new Said { Text = "{\"SYSTEM\":{}}", Address = at }; Press("Transfer games"); Soon(() => window.Here == Page.Games); Add(); Check("opened again, the connected server that was used last is the one", Soon(() => window.Told.Contains("0 games") && window.Told.Contains("DISKSTATION")) && helper.Folder == null);
        });

        Case("Over Wi-Fi: a game that was not copied is named with its reason", delegate
        {
            Func<string, long, object> game = (name, bytes) => Handheld.Map("console", "gba", "name", name, "bytes", bytes); object there = game("There.gba", 700), broken = game("Broken.gba", 5), big = game("Big.gba", 5), good = game("Good.gba", 5); Put(roms, "gba/There.gba", Game(1000, 1)); Func<string, string, bool> named = (name, why) => Said(name + ", " + why);
            using (Handheld one = new Handheld(helper.ListensAt)) { one.Hello("Nova", new[] { there }, new object[0]); Sync("air"); Press("Upload"); one.Go(); one.Ask("say", "end", "key", one.Key); Check("the server has another file of that name: it is not copied", Soon(() => window.Told.Contains("0 of 1 copied")) && Text("files") == "1 file not included"); Press("Show files"); Check("and why is one press away", named("There.gba", "Name used by another game")); Press("Back"); }
            using (Handheld one = new Handheld(helper.ListensAt)) { one.Hello("Nova", new[] { there, broken, big, good }, new object[0]); Check("the handheld calls again, and it is still said", Soon(() => Can("Upload")) && Text("files") == "1 file not included"); Press("Upload"); one.Go(); one.Send(1, new byte[5], true); helper.Free = folder => 0; one.Send(2, new byte[5]); helper.Free = Files.Free; one.Send(3, new byte[5]); one.Ask("say", "end", "key", one.Key); Check("three of four, each for itself", Soon(() => window.Told.Contains("1 of 4 copied")) && Text("files") == "3 files not included"); Press("Show files"); Check("a sum that is wrong, no room, and the name", named("Broken.gba", "Copy error") && named("Big.gba", "Not enough storage") && named("There.gba", "Name used by another game") && !Said("Good.gba")); Press("Back"); }
            using (Handheld one = new Handheld(helper.ListensAt)) { one.Hello("Nova", new[] { broken }, new[] { good }); Check("a game that is not missing any more is not named", Soon(() => Can("Upload")) && Text("files") == "1 file not included"); Press("Upload"); one.Go(); one.Send(0, new byte[5]); one.Ask("say", "end", "key", one.Key); Check("and one that arrived after all neither", Soon(() => window.Told.Contains("1 uploaded")) && Text("files") == null); }
            using (Handheld one = new Handheld(helper.ListensAt)) { one.Hello("Nova", new[] { there }, new[] { good }); Soon(() => Can("Download")); File.Delete(Path.Combine(roms, "gba", "Good.gba")); Press("Download"); Press("Select all"); Press("Download"); one.Go(); one.Ask("say", "end", "key", one.Key); Check("a file of the server that cannot be read", Soon(() => window.Told.Contains("0 of 1 copied")) && Press("Show files") && named("Good.gba", "Read error")); }
        });

        Case("Over Wi-Fi: with nothing but games of several files missing on the server, the row counts them and has no tick", delegate
        {
            Func<string, string, long, object> game = (console, name, bytes) => Handheld.Map("console", console, "name", name, "bytes", bytes);
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Ask("say", "hello", "form", 1, "name", "Nova", "room", true, "up", new object[0], "down", new object[0], "both", 40, "left", new object[] { "Quest", "Racer", "Tactics" }); Sync("air"); Check("the row: " + Pair0, Pair0 == "3 games \u00B7 Use cable / 0 games. Done. / 40 games" && window.Part("Upload") == null); Check("they are not counted once more as files", !Said("not included")); Check("which ones is one press away", Press("Show cable") && Said("Racer, Several files \u00B7 Use cable"));
            }
        });

        Case("Over Wi-Fi: with too little room on the server the cable is still said, and all of it can be read", delegate
        {
            helper.Free = folder => 0; using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Ask("say", "hello", "form", 1, "name", "Nova", "room", true, "up", new[] { Handheld.Map("console", "gba", "name", "New.gba", "bytes", 1000L) }, "down", new object[0], "both", 40, "left", new object[] { "Quest", "Racer", "Tactics" }); Sync("air"); Check("both: " + Pair0, Pair0.StartsWith("1 game \u00B7 1 KB \u00B7 Not enough storage \u00B7 3 more: Use cable / ") && !Can("Upload"));
            }
            helper.Free = Files.Free; using (PixelRelayHelper.Window many = new PixelRelayHelper.Window(Samples.All()["h-d-air-full"])) Check("also with large numbers nothing lies under the button", ((Between)many.Part("between Missing on server")).Ends <= 162 + 424);
        });

        Case("After a copy the page ends: Done, and no line that leads on", delegate
        {
            foreach (string page in new[] { "3-a-done", "a-2-moved", "a-3-moved-second", "g-some-failed", "h-a-uploaded", "h-b-downloaded", "h-c-downloaded-alone", "h-d-air-several", "h-g-same", "i-6-air-uploaded", "i-7-air-some-failed" }) using (PixelRelayHelper.Window one = new PixelRelayHelper.Window(Samples.All()[page])) { Drawn left = one.Part("Add more") ?? one.Part("Back"); Check(page, one.Part("goes on") == null && !one.Every().Any(e => (e.AccessibleName ?? "").Contains("Next:")) && left != null && one.Part("Done") != null && one.Part("Close") == null && one.Every().OfType<PixelRelayHelper.Press>().Where(x => x.IsMain).Select(x => x.Name).SequenceEqual(new[] { "Done" })); }
        });

        Case("Over Wi-Fi: the handheld went away, and the page says where to press on it", delegate
        {
            foreach (string page in new[] { "h-3-air-none", "h-e-gone-air" }) using (PixelRelayHelper.Window one = new PixelRelayHelper.Window(Samples.All()[page])) Check(page + ": a way that is there in setup and later", one.Part("ask") != null && one.Part("ask").AccessibleName == "PixelRelay \u203A Set up game library \u203A Use helper");
        });

        Case("Over Wi-Fi: a game fails, and the run goes to its end without being called stopped", delegate
        {
            Func<string, string, long, object> game = (console, name, bytes) => Handheld.Map("console", console, "name", name, "bytes", bytes); foreach (string name in new[] { "A", "B", "C" }) Put(roms, "gba/" + name + ".gba", Game(1000, 1)); object[] down = { game("gba", "A.gba", 1000), game("gba", "B.gba", 1000), game("gba", "C.gba", 1000) }, up = { game("snes", "S.sfc", 5), game("snes", "T.sfc", 5) };
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                one.Hello("Nova", up, down); Sync("air"); Press("Download"); Press("console gba"); Press("Download"); one.Go(); for (int i = 0; i < 3; i++) { one.Fetch(i, 0, 1000); one.Ask("say", "got", "key", one.Key, "game", i, "ok", i != 1); }
                Check("the app hears that some are missing", (string)one.Ask("say", "end", "key", one.Key)["state"] == "stopped");
                Check("the page is back with what is still missing: " + Soon(() => window.Here == Page.Compared) + " " + Pair0, window.Told.Contains("2 of 3 copied") && !window.Told.Contains("Stopped") && Pair0.Contains("/ 1 game \u00B7 "));
            }
            using (Handheld one = new Handheld(helper.ListensAt)) { one.Hello("Nova", up, new[] { down[1] }); Check("and that one can be tried again", Soon(() => Can("Download") && Can("Upload")) && window.Here == Page.Compared); Press("Upload"); one.Go(); one.Send(0, new byte[5]); one.Send(1, new byte[5], true); one.Ask("say", "end", "key", one.Key); }
            using (Handheld one = new Handheld(helper.ListensAt)) { one.Hello("Nova", new[] { up[1] }, new[] { down[1] }); Check("the same the other way, also where the handheld is back before the page was looked at: " + Soon(() => window.Here == Page.Compared) + " " + Pair0, window.Told.Contains("1 of 2 copied") && Pair0.StartsWith("1 game")); }
        });

        Case("Done: the page ends here, and leads nowhere else", delegate
        {
            Put(Path.Combine(home, "RomM"), "docker-compose.yml", System.Text.Encoding.UTF8.GetBytes("services:\n  romm:\n    image: rommapp/romm:5.5.2\n    ports:\n      - \"8081:8080\"\n")); desk.Server = GamesFolder.Of(roms); Put(pile, "A.gba", Game(5000, 1)); Add(); Soon(() => CanCopy()); Copy(); Soon(() => window.Told.Contains("1 copied"));
            Check("Close and Add more, and nothing of a next step or of a scan", window.Part("goes on") == null && !Said("Next:") && !Said("Scan") && window.Part("Open RomM") == null && Can("Done") && Can("Add more") && window.Part("Add more").Right < window.Part("Done").Left); Check("Done is the one orange button", window.Every().OfType<PixelRelayHelper.Press>().Where(p => p.IsMain).Select(p => p.Name).SequenceEqual(new[] { "Done" }) && opened == null);
            Put(pile, "B.gba", Game(5000, 2)); Put(pile, "empty.gba", new byte[0]); Add(); Soon(() => CanCopy()); Copy(); Soon(() => window.Told.Contains("1 copied")); Check("a file that was not included is said, and nothing leads on", window.Part("goes on") == null && !Said("Next:") && Text("files") == "1 file not included" && Can("Show files"));
            string held = Put(pile, "C.gba", Game(5000, 3)); Add(); Soon(() => CanCopy()); using (new FileStream(held, FileMode.Open, FileAccess.Read, FileShare.None)) { Copy(); Soon(() => window.Told.Contains("0 of 1 copied")); } Check("with nothing copied nobody is sent anywhere", window.Told.Contains("0 of 1 copied") && window.Part("goes on") == null && Can("Done")); Check("after a copy: Done leads to the first page, and the window stays open", Press("Done") && window.Here == Page.Start && !window.IsDisposed && Text("title") == "PixelRelay Helper" && Can("Transfer games")); Press("Transfer games"); Check("and the games are one press away again", Soon(() => window.Here == Page.Games) && Can("Add to server"));
        });

        Case("What was found: none, very many, and a large file on the way", delegate
        {
            Add(); Check("a folder without games", Soon(() => Text("nothing") == "No games in folder") && !CanCopy()); Press("Back"); for (int n = 0; n < 450; n++) Put(pile, "empty/Game " + n + ".gba", new byte[0]); string[] consoles = { "gb", "gbc", "nes", "snes", "n64", "genesis", "sms", "gamegear", "atari2600", "atari7800", "lynx", "fds" }; Browse(); Check("as many as there are", Soon(() => Text("files") == "450 files not included")); Press("Show files"); Check("the list has its end, and says how many more", Soon(() => window.Here == Page.Check) && Said("50 more") && window.Every().OfType<Row>().Count() == 401);
            Check("it goes down with the keys", window.Key(Keys.End)); Press("Back"); Press("Back"); Directory.Delete(Path.Combine(pile, "empty"), true); for (int c = 0; c < 12; c++) Put(roms, consoles[c] + "/One.bin", Enumerable.Repeat((byte)(c + 1), 5000).ToArray()); StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")); cable.All.Add(pocket); cable.There.Add(pocket); Directory.CreateDirectory(Path.Combine(home, "pocket", "ROMs")); cable.Chosen = pocket.Root + "\\ROMs"; Press("Back"); Sync(pocket.Root); Press("Download");
            Check("twelve consoles: the page scrolls to the last", Soon(() => window.Every().OfType<Plate>().Count() == 12) && window.Key(Keys.End)); Check("a room that cannot be measured is not said, and stops nobody", window.Told.StartsWith("From Handheld, Pocket Duo. To ") && Press("console gb") && Can("Download")); Press("Back"); Press("Back"); Press("Back"); cable.There.Clear();
            using (FileStream large = new FileStream(Path.Combine(pile, "Large.iso"), FileMode.Create)) large.SetLength(400L << 20); Directory.CreateDirectory(Path.Combine(roms, "ps2")); using (FileStream large = new FileStream(Path.Combine(roms, "ps2", "Same.iso"), FileMode.Create)) large.SetLength(400L << 20); choose = new[] { pile }; Add(); DateTime now = DateTime.UtcNow; Press("Back"); Check("Back works at once, also while large files are compared", window.Here == Page.Source && (DateTime.UtcNow - now).TotalMilliseconds < 500);
        });

        Case("A server's folder that this person may not write in", delegate
        {
            Put(pile, "A.gba", Game(5000, 1)); System.Security.AccessControl.DirectorySecurity no = Directory.GetAccessControl(roms); System.Security.AccessControl.FileSystemAccessRule deny = new System.Security.AccessControl.FileSystemAccessRule(System.Security.Principal.WindowsIdentity.GetCurrent().User, System.Security.AccessControl.FileSystemRights.CreateDirectories, System.Security.AccessControl.AccessControlType.Deny); no.AddAccessRule(deny); Directory.SetAccessControl(roms, no);
            try { Add(); Check("it is said before anything is looked through", window.Here == Page.Work && Text("nothing") == "No write access" && !CanCopy() && desk.View.Stage == Stage.Idle); } finally { no.RemoveAccessRule(deny); Directory.SetAccessControl(roms, no); } Check("chosen again, when it is allowed, it goes on", Add() && Soon(() => window.Told.Contains("1 game")) && Tree(roms).Count == 0);
        });

        Case("When the program itself fails there is a page for it", delegate
        {
            for (int n = 0; n < 40; n++) Put(pile, "Game " + n + ".gba", Game(2000000, n)); Add(); Soon(() => CanCopy()); Copy(); Soon(() => desk.View.Arrived >= 1); string copied = null; window.Clip = text => copied = text; window.Fails(new InvalidOperationException("made up, by " + Environment.UserName + " in " + Environment.GetFolderPath(Environment.SpecialFolder.UserProfile)));
            Check("what it says", window.Here == Page.Failed && Text("title") == "Program error" && Text("under") == "Copying stopped \u00B7 Copied games complete"); Check("the copying was stopped, and only whole games are there", Soon(() => desk.View.Stage != Stage.Copying) && !Tree(roms).Any(p => p.Contains(Names.Partial))); Press("Details"); Check("what went wrong, without the name of the Windows user", Text("log").Contains("made up, by (user)") && Press("Copy") && copied.Contains("made up") && !copied.Contains(Environment.UserName)); window.Fails(new Exception("a second one")); Check("the first one is what counts", !Text("log").Contains("second")); Check("it can only be closed", Press("Close") && window.IsDisposed);
        });

        // ---- the cable itself, through Windows' Shell, with a folder of this PC for the handheld ----

        Case("Windows' Shell reads, writes and names as it should", delegate
        {
            Directory.CreateDirectory(Path.Combine(home, "second", "roms")); string pocket = Path.Combine(home, "pocket"), sd = Path.Combine(pocket, "SD card", "ROMs"); Directory.CreateDirectory(Path.Combine(sd, "GBA")); Directory.CreateDirectory(Path.Combine(sd, "PS1")); Put(sd, "GBA/Old [\u30bc\u30eb\u30c0] & Pok\u00e9mon.gba", Game(3000000, 1)); Put(sd, "GBA/There.gba", Game(5000, 2));
            Dictionary<string, string> connected = new Dictionary<string, string> { { "Pocket", pocket } }; using (Cable real = new Cable(connected))
            {
                Places.Set(real.Of); string root = Places.Handheld + "Pocket", at = root + "\\SD card\\ROMs"; IPlace place = Places.Of(at);
                Check("the handheld is seen", real.Look().Single().Root == root); Check("and its games folder is found", Comparing.Homes(real.Look().Single()).Single().Name == "SD card \\ ROMs"); { string fresh = root + "\\SD card\\New"; Put(roms, "gba/First.gba", Game(5000, 90)); Comparing empty0 = Comparing.Of(fresh, GamesFolder.Of(roms), delegate { }, new Dictionary<string, bool>(), delegate { }); Check("a new one is made with its first game", new Copying(empty0.Down.Go, empty0.DownTo).Run() == End.Done && File.Exists(Path.Combine(pocket, "SD card", "New", "gba", "First.gba"))); Directory.Delete(Path.Combine(pocket, "SD card", "New"), true); File.Delete(Path.Combine(roms, "gba", "First.gba")); } Check("its files, with their sizes", place.List(at + "\\GBA").Select(e => e.Name + " " + e.Size).OrderBy(x => x, StringComparer.Ordinal).SequenceEqual(new[] { "Old [\u30bc\u30eb\u30c0] & Pok\u00e9mon.gba 3000000", "There.gba 5000" }) && place.List(at).All(e => e.Folder));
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
