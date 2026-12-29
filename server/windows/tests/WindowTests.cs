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
    public readonly List<StandIn> There = new List<StandIn>(); public readonly List<StandIn> All = new List<StandIn>(); public string Chosen;
    public List<Device> Look() { return There.Select(s => new Device { Name = s.Root.Substring(Places.Handheld.Length), Root = s.Root }).ToList(); }
    public string Choose(IntPtr owner, Device on, out string why) { why = null; return Chosen; }
    public IPlace Of(string path) { return All.FirstOrDefault(s => (path + "\\").StartsWith(s.Root + "\\")); }
    public void Dispose() { }
}

static class WindowTests
{
    static string work, home, pile, roms; static int passed, failed, cases; static Desk desk; static Helper helper; static PixelRelayHelper.Window window; static StandInCable cable; static string[] choose = new string[0]; static string said;
    static void Check(string what, bool ok) { if (ok) passed++; else failed++; System.Console.WriteLine((ok ? "  ok    " : "  FAIL  ") + what); }
    static byte[] Game(int size, int n) { byte[] all = new byte[size]; new Random(n).NextBytes(all); new byte[] { 0x24, 0xFF, 0xAE, 0x51 }.CopyTo(all, 4); all[0xB2] = 0x96; return all; }
    static byte[] Boy(int n) { byte[] all = new byte[4096]; new Random(n).NextBytes(all); new byte[] { 0xCE, 0xED, 0x66, 0x66 }.CopyTo(all, 0x104); all[0x143] = 0; return all; }
    static string Put(string root, string path, byte[] data) { string at = Path.Combine(root, path.Replace('/', '\\')); Directory.CreateDirectory(Path.GetDirectoryName(at)); File.WriteAllBytes(@"\\?\" + at, data); return at; }
    static List<string> Tree(string root) { return Places.Walk(root, null, null).Select(e => e.Path.Substring(root.Length + 1).Replace('\\', '/')).OrderBy(p => p, StringComparer.Ordinal).ToList(); }
    static bool Soon(Func<bool> so) { for (int i = 0; i < 1000; i++) { Application.DoEvents(); window.Refresh0(); if (so()) return true; Thread.Sleep(10); } System.Console.WriteLine("        " + window.Here + ": " + window.Told); return false; }
    static Pressed Part(string name) { return window.Part(name) as Pressed; }
    static bool Press(string name) { Pressed one = Part(name); if (one == null || !one.Enabled) { System.Console.WriteLine("        nothing to press: " + name); return false; } one.Press(); return true; }
    [System.Runtime.InteropServices.DllImport("user32.dll")] static extern IntPtr SendMessage(IntPtr window, int what, IntPtr w, IntPtr l);
    /// <summary>A key pressed on what the keyboard is on.</summary>
    static void Type(Keys key) { SendMessage(window.ActiveControl.Handle, 0x100, (IntPtr)key, IntPtr.Zero); }
    delegate bool Each(IntPtr window, IntPtr l);
    [System.Runtime.InteropServices.DllImport("user32.dll")] static extern bool EnumThreadWindows(uint thread, Each each, IntPtr l);
    [System.Runtime.InteropServices.DllImport("kernel32.dll")] static extern uint GetCurrentThreadId();
    static List<ListBox> Lists() { List<ListBox> all = new List<ListBox>(); EnumThreadWindows(GetCurrentThreadId(), delegate(IntPtr one, IntPtr l) { ToolStripDropDown open = Control.FromHandle(one) as ToolStripDropDown; if (open != null && open.Visible) all.AddRange(open.Controls.OfType<Control>().SelectMany(c => c.Controls.OfType<ListBox>())); return true; }, IntPtr.Zero); return all; }
    /// <summary>A folder is moved away, as soon as the copying lets go of it for a moment.</summary>
    static void Moved(string from, string to) { for (int i = 0; i < 4000; i++) { try { Directory.Move(from, to); return; } catch (IOException) { Thread.Sleep(1); } catch (UnauthorizedAccessException) { Thread.Sleep(1); } } throw new IOException("held all the time: " + from); }
    static int Fetching() { return Directory.GetDirectories(Path.GetTempPath(), "PixelRelay-Helper-????????").Length; }
    static bool Can(string name) { return Part(name) != null && Part(name).Enabled; }

    static object Up(string console, string name, long bytes, string path) { return Handheld.Map("console", console, "name", name, "bytes", bytes, "path", path); }
    static object Down(string console, string name, long bytes) { return Handheld.Map("console", console, "name", name, "bytes", bytes); }
    static Dictionary<string, object> Said(object[] up, object[] down) { return (Dictionary<string, object>)Handheld.Map("form", 1, "name", "Nova of mine", "free", 203L << 30, "root", "/storage/1234-ABCD/ROMs", "folders", Handheld.Map("gba", "/storage/1234-ABCD/ROMs/GBA", "psx", "/storage/1234-ABCD/ROMs/PS1"), "up", up, "down", down); }
    static string Json(object said) { return new System.Web.Script.Serialization.JavaScriptSerializer().Serialize(said); }
    static void Tell(string storage, object said) { Put(storage, "PixelRelay/helper.json", System.Text.Encoding.UTF8.GetBytes(Json(said))); }
    static Dictionary<string, string> Sums(string root) { return Tree(root).ToDictionary(p => p, p => Convert.ToBase64String(Places.Sum(ThisPc.Itself, Path.Combine(root, p.Replace('/', '\\')), delegate { }))); }
    static bool Same(Dictionary<string, string> a, Dictionary<string, string> b, string but) { return a.Count == b.Keys.Count(k => but == null || !k.EndsWith(but)) && a.All(x => b.ContainsKey(x.Key) && b[x.Key] == x.Value); }

    static void Case(string name, Action body)
    {
        System.Console.WriteLine(); System.Console.WriteLine(name);
        home = Path.Combine(work, (++cases).ToString()); pile = Path.Combine(home, "My games"); roms = Path.Combine(home, "RomM", "library", "roms"); Directory.CreateDirectory(pile); Directory.CreateDirectory(roms); choose = new[] { pile }; said = null; Drawn.Framed = false;
        cable = new StandInCable(); desk = new Desk(cable); helper = new Helper { SilenceBeforeHello = 1500 }; helper.Listen(IPAddress.Loopback, 0); desk.Server = helper.Folder = GamesFolder.Of(roms);
        window = new PixelRelayHelper.Window(desk, helper, false) { Quiet = true, StartPosition = FormStartPosition.Manual, Location = new Point(-5000, 0), ShowInTaskbar = false, Folders = (title, several) => choose, Says = what => said = what }; window.Show();
        try { body(); } catch (Exception error) { Check("ran to its end: " + error, false); }
        window.Close(); window.Dispose();
    }

    [STAThread]
    static int Main(string[] options)
    {
        work = Path.GetFullPath(options[0]); Style.Scale = 1;

        Case("From a folder on the PC to the server", delegate
        {
            for (int n = 0; n < 5; n++) Put(pile, "gba/Game " + n + ".gba", Game(5000 + n, n)); Put(pile, "Boy.gb", Boy(1)); Put(pile, "misc/what.bin", Enumerable.Repeat((byte)200, 5000).ToArray()); Put(pile, "empty.gba", new byte[0]); Put(roms, "gba/There.gba", Game(5000, 0));
            Dictionary<string, string> before = Sums(pile); Check("the first page waits", window.Here == Page.Start && window.Told.Contains("Pick below")); Press("This PC"); Check("it says that it looks", window.Told.Contains("Looking") || window.Told.Contains("5 games")); Check("a card leads on", Soon(() => window.Told.Contains("5 games"))); Check("from and to are said", window.Told.Contains(pile) && window.Told.Contains("Server, " + roms) && window.Told.Contains(" free"));
            Check("each console with its games", window.Part("console gba").AccessibleName == "Game Boy Advance, 4 games" && window.Part("console gb").AccessibleName == "Game Boy, 1 game"); Check("nothing was copied by that", Tree(roms).Count == 1);
            Check("two are to be checked", window.Part("check").AccessibleName == "2 to check" && Press("Show") && Soon(() => window.Here == Page.Check && window.Told.Contains("2 to check"))); Choice choice = window.Part(Path.Combine(pile, "misc")) as Choice; Check("one of them is a question", choice != null && choice.AccessibleName == "Console for misc, not chosen");
            desk.Answer(Path.Combine(pile, "misc"), "atari2600"); desk.Look(); Check("back", Press("Back") && Soon(() => window.Here == Page.Work && window.Told.Contains("6 games"))); Check("one is left to check", window.Part("check").AccessibleName == "1 to check");
            Check("copied", Press("Copy games") && Soon(() => window.Told.Contains("6 copied"))); Check("each in its folder", Tree(roms).SequenceEqual(new[] { "atari2600/what.bin", "gb/Boy.gb", "gba/Game 1.gba", "gba/Game 2.gba", "gba/Game 3.gba", "gba/Game 4.gba", "gba/There.gba" })); Check("the player's files are where they were, unchanged", Same(before, Sums(pile), null));
            Check("Copy more leads to the first page", Press("Copy more") && window.Here == Page.Start); Check("where all is there already, that is said", Press("This PC") && Soon(() => window.Told.Contains("0 games") && window.Part("check") != null) && !Can("Copy games") && window.Part("nothing").AccessibleName == "All 6 games are on your server already");
        });

        Case("Looking is said with its count, and one game that cannot be read is no reason for the others to stay", delegate
        {
            for (int n = 0; n < 400; n++) Put(pile, "many/n" + n + ".gba", Game(3000, n)); HashSet<string> counts = new HashSet<string>(); Press("This PC"); Soon(() => { System.Text.RegularExpressions.Match m = System.Text.RegularExpressions.Regex.Match(window.Told, "Looking \u00B7 ([0-9,]+) files?"); if (m.Success) counts.Add(m.Groups[1].Value); return window.Told.Contains("400 games"); });
            Check("the number of files grew: " + string.Join(" ", counts.Take(6)), counts.Count > 1); string held = Path.Combine(pile, "many", "n7.gba");
            using (new FileStream(held, FileMode.Open, FileAccess.Read, FileShare.None)) { Press("Copy games"); Check("the others are copied, and how many of how many is said", Soon(() => window.Told.Contains("399 of 400 copied"))); }
            Check("the one stands to be checked", window.Part("check").AccessibleName == "1 to check" && Press("Show") && window.Told.Contains("1 to check")); Check("with its reason", desk.Stays.Single().Name == "n7.gba" && desk.Stays.Single().Reason == "Could not be read" && Tree(roms).Count == 399);
        });

        Case("Stopped, it goes on with what is left; closed, it leaves nothing half", delegate
        {
            for (int n = 0; n < 30; n++) Put(pile, "Game " + n + ".gba", Game(3000000, n)); Press("This PC"); Soon(() => window.Told.Contains("30 games")); Press("Copy games"); Check("it copies", Soon(() => desk.View.Arrived >= 2) && window.Told.Contains(" of 30")); Check("Esc does nothing then", window.Key(Keys.Escape) && desk.View.Stage == Stage.Copying);
            Check("stopped", Press("Stop") && Soon(() => desk.View.Stage == Stage.Stopped)); int had = desk.View.Arrived; Check("then there is Back and Copy games, and no more", Can("Back") && Can("Copy games") && Part("Add folder") == null); Check("what arrived is said", had < 30 && window.Told.Contains("Stopped \u00B7 " + had + " of 30") && Tree(roms).Count == had && !Tree(roms).Any(p => p.Contains(Names.Partial)));
            Check("it goes on", Press("Copy games") && Soon(() => desk.View.Arrived > had)); window.Close(); Check("closed in the middle, only whole games are there", !Tree(roms).Any(p => p.Contains(Names.Partial)) && Tree(roms).All(p => new FileInfo(Path.Combine(roms, p.Replace('/', '\\'))).Length == 3000000));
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

        Case("The side that is gone is the one that says so", delegate
        {
            string away = Path.Combine(home, "away"), library = Path.Combine(home, "RomM", "library"); Action<bool, string> gone = delegate(bool to, string word) { Func<int, string> side = n => window.Told.Split(new[] { ". To " }, StringSplitOptions.None)[n]; bool right = Soon(() => side(to ? 1 : 0).Contains(word)) && !side(to ? 0 : 1).Contains("Not "); Check(side(to ? 1 : 0).Split(',')[0] + ", and it alone, says " + word, right && !Can("Copy games")); };
            for (int n = 0; n < 40; n++) Put(pile, "Game " + n + ".gba", Game(2000000, n)); Press("This PC"); Soon(() => window.Told.Contains("40 games")); Press("Copy games"); Soon(() => desk.View.Arrived >= 2); Moved(library, away);
            gone(true, "Not there"); Check("no game failed by that", desk.View.Failed == 0); Moved(away, library); Check("back again it can go on", Soon(() => Can("Copy games")));
            int had = desk.View.Arrived; Press("Copy games"); Soon(() => desk.View.Arrived > had); Moved(pile, away); gone(false, "Not there"); Moved(away, pile); Check("and so it can then", Soon(() => Can("Copy games"))); Press("Back");
            // In the middle of a look: the folder of the server is taken away before it begins.
            Moved(library, away); Press("This PC"); gone(true, "Not there"); Moved(away, library); Check("and it looks again by itself", Soon(() => Can("Copy games"))); Press("Back");

            StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")); cable.All.Add(pocket); cable.There.Add(pocket); string sd = Path.Combine(home, "pocket", "SD card", "ROMs"); for (int n = 0; n < 40; n++) Put(sd, "GBA/Own " + n + ".gba", Game(2000000, 100 + n)); cable.Chosen = pocket.Root + "\\SD card\\ROMs";
            Press("Handheld"); Soon(() => window.Here == Page.Folder); Press("Choose folder"); Soon(() => Can("Copy games")); Press("Copy games"); Soon(() => desk.View.Arrived >= 2); Moved(library, away); gone(true, "Not there"); Moved(away, library); Check("back again it can go on", Soon(() => Can("Copy games")));
            had = desk.View.Arrived; Press("Copy games"); Soon(() => desk.View.Arrived > had); cable.There.Clear(); pocket.Gone = true; gone(false, "Not connected"); pocket.Gone = false; cable.There.Add(pocket); Soon(() => Can("Copy games")); Press("Back");
            Press("Server"); Soon(() => window.Here == Page.Folder); Press("Choose folder"); Soon(() => window.Part("console gba") != null); Press("console gba"); had = desk.View.Arrived; Press("Copy games"); Soon(() => desk.View.Arrived >= 1); Moved(library, away); gone(false, "Not there"); Moved(away, library); Check("back again it can go on", Soon(() => Can("Copy games")));
        });

        Case("The keyboard does all of it", delegate
        {
            Put(pile, "A.gba", Game(5000, 1)); Check("nothing is marked", !Drawn.Framed && window.ActiveControl == null); Check("Enter does nothing where there is no main button", window.Key(Keys.Enter) && window.Here == Page.Start);
            window.Key(Keys.Tab); Check("Tab goes to the first card, with a frame", Drawn.Framed && window.ActiveControl.Name == "This PC"); window.Key(Keys.Tab); Check("and to the next", window.ActiveControl.Name == "Handheld"); window.Key(Keys.Tab | Keys.Shift); Check("Shift and Tab go back", window.ActiveControl.Name == "This PC");
            window.Key(Keys.Enter); Check("Enter presses what has the frame", Soon(() => window.Told.Contains("1 game"))); List<string> way = new List<string>(); for (int i = 0; i < 3; i++) { window.Key(Keys.Tab); way.Add(window.ActiveControl.Name); } Check("each button can be reached: " + string.Join(", ", way), way.SequenceEqual(new[] { "Back", "Add folder", "Copy games" }));
            Drawn.Framed = false; Check("Esc is Back", window.Key(Keys.Escape) && window.Here == Page.Start); Press("This PC"); Soon(() => Can("Copy games")); Check("Enter is the main button", window.Key(Keys.Enter) && Soon(() => window.Told.Contains("1 copied")));
            // Space, and a choice from the list, on the page of what is to be checked; and a tick.
            Put(pile, "misc/what.bin", Enumerable.Repeat((byte)200, 5000).ToArray()); window.Key(Keys.Tab); while (window.ActiveControl.Name != "Copy more") window.Key(Keys.Tab); Type(Keys.Space); Check("Space presses", window.Here == Page.Start); window.Key(Keys.Tab); Type(Keys.Space); Soon(() => window.Part("Show") != null); while (window.ActiveControl == null || window.ActiveControl.Name != "Show") window.Key(Keys.Tab); Type(Keys.Space); window.Key(Keys.Tab);
            Check("the choice can be reached", window.ActiveControl is Choice); Type(Keys.Space); Application.DoEvents(); ListBox list = Lists().FirstOrDefault(); Check("its list opens", list != null); if (list != null) { list.SelectedIndex = list.FindString("Atari 2600"); SendMessage(list.Handle, 0x100, (IntPtr)Keys.Enter, IntPtr.Zero); } Check("and Enter takes the console", Soon(() => window.ActiveControl != null && window.ActiveControl.AccessibleName == "Console for misc, Atari 2600")); window.Key(Keys.Escape); Check("Esc leads back, with the answer", Soon(() => window.Told.Contains("1 game") && window.Part("console atari2600") != null));
            Message click = Message.Create(window.Handle, 0x201, IntPtr.Zero, IntPtr.Zero); Check("a click ends the frame", Drawn.Framed && !new Clicks().PreFilterMessage(ref click) && !Drawn.Framed);
        });

        Case("What cannot be taken is said", delegate
        {
            choose = new string[0]; Press("This PC"); Check("no folder chosen: nothing happens", window.Here == Page.Start && said == null); choose = new[] { roms }; Press("This PC"); Check("the server's own folder is refused, with a word", window.Here == Page.Start && said != null);
            desk.Server = helper.Folder = null; window.Refresh0(); Check("without the server's folder there is one button", window.Told.Contains("Server, Not found, Pick its folder") && Part("This PC") == null && Can("Choose folder")); choose = new[] { Path.Combine(home, "RomM") }; Check("and then the first page", Press("Choose folder") && desk.Server.Root == roms && Can("This PC"));
            said = null; choose = new[] { pile }; Press("Change"); Check("a folder that is not the server's", said != null && desk.Server.Root == roms); choose = new[] { Path.Combine(home, "RomM") }; Press("Change"); Check("the server's, from above it", desk.Server.Root == roms);
        });

        Case("A handheld with PixelRelay opens its page by itself", delegate
        {
            Put(roms, "gba/There.gba", Game(1000, 1));
            using (Handheld one = new Handheld(helper.ListensAt))
            {
                Check("let on", one.Hello("Nova", new[] { Handheld.Map("console", "gba", "name", "New.gba", "bytes", 10L), Handheld.Map("console", "snes", "name", "S.sfc", "bytes", 5L) }, new[] { Handheld.Map("console", "gba", "name", "There.gba", "bytes", 1000L) }) == "ready");
                Check("the page is there", Soon(() => window.Here == Page.Wifi) && window.Told.Contains("Handheld, Nova") && window.Told.Contains("3 games")); Check("both ways are ticked", window.Part("up").AccessibleName == "Nova to server, 2 games \u00B7 1 KB");
                Check("a tick is taken off", Press("down") && window.Told.Contains("2 games")); Press("down"); Check("Back leads to the first page and it does not come again by itself", Press("Back") && !Soon0(() => window.Here == Page.Wifi)); Check("but by its card", Press("Handheld") && Soon(() => window.Here == Page.Wifi));
                Check("Copy games starts it", Press("Copy games")); one.Go(); Check("a console is gray until its game is there", Soon(() => window.Told.Contains("0 of 3"))); one.Send(0, new byte[10]); Check("counted", Soon(() => window.Told.Contains("1 of 3") && window.Part("console gba").AccessibleName == "Game Boy Advance, 1 of 2"));
                one.Send(1, new byte[5]); one.Fetch(0, 0, 1000); one.Ask("say", "got", "key", one.Key, "game", 0, "ok", true); one.Ask("say", "end", "key", one.Key); Check("done", Soon(() => window.Told.Contains("3 copied")));
            }
            Thread.Sleep(200); Check("and it stays when the handheld has gone", Soon(() => window.Told.Contains("3 copied"))); Check("Copy more", Press("Copy more") && window.Here == Page.Start);
        });

        Case("Connect it: the page goes on by itself, by cable, and to the server", delegate
        {
            StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")); cable.All.Add(pocket); string sd = Path.Combine(home, "pocket", "SD card", "ROMs"); Put(sd, "GBA/One.gba", Game(5000, 1)); Put(sd, "GBA/Two.gba", Game(5000, 2)); cable.Chosen = pocket.Root + "\\SD card\\ROMs";
            Check("it asks for one", Press("Handheld") && Soon(() => window.Here == Page.Connect) && window.Told.Contains("Connect it")); cable.There.Add(pocket); Check("goes on when it is there", Soon(() => window.Here == Page.Folder) && window.Told.Contains("Pocket Duo, Pick its folder") && !Can("Copy games"));
            cable.There.Clear(); Check("and back when it is not", Soon(() => window.Here == Page.Connect)); cable.There.Add(pocket); Soon(() => window.Here == Page.Folder); Check("its folder", Press("Choose folder") && Soon(() => window.Told.Contains("2 games"))); Check("copied", Press("Copy games") && Soon(() => window.Told.Contains("2 copied")) && Tree(roms).SequenceEqual(new[] { "gba/One.gba", "gba/Two.gba" }));
        });

        Case("To a handheld: whole consoles, none ticked to start with", delegate
        {
            StandIn pocket = new StandIn("Pocket Duo", Path.Combine(home, "pocket")) { Room = 10L << 30 }; cable.All.Add(pocket); cable.There.Add(pocket); string sd = Path.Combine(home, "pocket", "ROMs"); Directory.CreateDirectory(Path.Combine(sd, "GBA")); Directory.CreateDirectory(Path.Combine(sd, "gb")); cable.Chosen = pocket.Root + "\\ROMs";
            for (int n = 0; n < 4; n++) Put(roms, "gba/G" + n + ".gba", Game(400000, n)); Put(roms, "gb/Boy.gb", Boy(1)); Put(roms, "n64/None.z64", Game(9000, 9));
            Press("Server"); Soon(() => window.Here == Page.Folder); Press("Choose folder"); Check("every console of the server", Soon(() => window.Part("console gba") != null && window.Part("console gb") != null && window.Part("console n64") != null)); Check("nothing is ticked and nothing can be copied", !Can("Copy games") && window.Told.Contains("0 games"));
            while (window.ActiveControl == null || window.ActiveControl.Name != "console gba") window.Key(Keys.Tab); Type(Keys.Space); Check("a tick, by Space, counts whole consoles", window.Told.Contains("4 games \u00B7 1 MB") && Can("Copy games")); Check("and can be taken off", Press("console gba") && !Can("Copy games")); pocket.Room = 1000; Press("Back"); Press("Server"); Soon(() => window.Here == Page.Folder); Press("Choose folder"); Soon(() => window.Part("console gba") != null); Press("console gba"); Check("without room it cannot be copied", desk.View.NoRoom && !Can("Copy games") && window.Told.Contains("To Handheld, Pocket Duo, Too full, 1 KB free"));
            pocket.Room = 10L << 30; Press("Back"); Press("Server"); Soon(() => window.Here == Page.Folder); Press("Choose folder"); Soon(() => window.Part("console gba") != null); Press("console gba"); pocket.GoneAfter = 1000000; cable.There.Clear(); Press("Copy games");
            Check("the cable is pulled", Soon(() => desk.View.Stage == Stage.Stopped && desk.View.Gone) && !Can("Copy games") && window.Told.Contains("Stopped \u00B7 1 of 4") && window.Told.Contains("Pocket Duo, Not connected")); Check("no half file has a game's name", Tree(sd).Count(p => p.EndsWith(".gba")) == 1); pocket.Gone = false; pocket.GoneAfter = long.MaxValue; cable.There.Add(pocket); Check("back again it can go on", Soon(() => Can("Copy games")) && Press("Copy games") && Soon(() => window.Told.Contains("4 copied")));
            Check("only what was ticked is there, whole", Tree(sd).SequenceEqual(new[] { "GBA/G0.gba", "GBA/G1.gba", "GBA/G2.gba", "GBA/G3.gba" }) && !Directory.Exists(Path.Combine(sd, "n64")));
        });

        Case("Two handhelds: one is picked, and only that one is touched", delegate
        {
            foreach (string one in new[] { "Nova", "Pocket Duo" }) { StandIn s = new StandIn(one, Path.Combine(home, one)); cable.All.Add(s); cable.There.Add(s); Put(Path.Combine(home, one, "ROMs"), "GBA/From " + one + ".gba", Game(5000, one.Length)); }
            Put(roms, "gba/Old.gba", Game(5000, 77)); Check("they stand there by name", Press("Handheld") && Soon(() => window.Told.Contains("Handheld, Pick one") && Part(Places.Handheld + "Nova") != null && Part(Places.Handheld + "Pocket Duo") != null)); cable.Chosen = Places.Handheld + "Pocket Duo\\ROMs";
            Check("the bar names the one picked", Press(Places.Handheld + "Pocket Duo") && window.Here == Page.Folder && window.Told.Contains("Pocket Duo, Pick its folder")); Check("its games by console", Press("Choose folder") && Soon(() => window.Part("console gba") != null) && window.Told.Contains("1 game") && Can("Change folder"));
            Check("only its games come", Press("Copy games") && Soon(() => window.Told.Contains("1 copied")) && Tree(roms).SequenceEqual(new[] { "gba/From Pocket Duo.gba", "gba/Old.gba" })); Press("Copy more"); Press("Server"); Soon(() => Part(Places.Handheld + "Nova") != null); Press(Places.Handheld + "Nova"); Check("to a handheld the server's part says how many games it has", Soon(() => window.Told.Contains("Server, " + roms + ", 2 games") && window.Told.Contains("To Handheld, Nova, Pick its folder")));
        });

        // ---- a handheld with PixelRelay, by cable ----

        Case("By cable a handheld with PixelRelay fills in both ways", delegate
        {
            StandIn nova = new StandIn("Nova", Path.Combine(home, "nova")) { Room = 20L << 30 }; cable.All.Add(nova); string own = Path.Combine(home, "nova", "Internal shared storage"), sd = Path.Combine(home, "nova", "SD card"); Directory.CreateDirectory(Path.Combine(sd, "ROMs", "GBA")); Directory.CreateDirectory(own);
            Put(sd, "ROMs/GBA/hacks/Mine.gba", Game(6000, 1)); Put(own, "Games/ds/Dual.nds", Game(7000, 2)); Put(sd, "ROMs/GBA/Kept.gba", Game(500, 3)); Put(sd, "ROMs/GBA/Kept.srm", Game(300, 9)); for (int n = 0; n < 3; n++) Put(roms, "gba/S" + n + ".gba", Game(400000 + n, 10 + n)); Put(roms, "megadrive/Drive.md", Game(9000, 20)); Put(roms, "psx/Set/a.chd", Game(9000, 21)); Put(roms, "psx/Set/sub/b.chd", Game(9001, 22)); Put(roms, "gba/Kept.gba", Game(500, 4)); Dictionary<string, string> before = Sums(Path.Combine(home, "nova")), library = Sums(roms);
            Dictionary<string, object> said = Said(new[] { Up("gba", "Mine.gba", 6000, "/storage/1234-ABCD/ROMs/GBA/hacks/Mine.gba"), Up("nds", "Dual.nds", 7000, "/storage/emulated/0/Games/ds/Dual.nds") },
                new[] { Down("gba", "S0.gba", 400000), Down("gba", "S1.gba", 400001), Down("gba", "S2.gba", 400002), Down("genesis", "Drive.md", 9000), Handheld.Map("console", "psx", "name", "Set", "parts", new[] { Handheld.Map("path", "a.chd", "bytes", 9000), Handheld.Map("path", "sub/b.chd", "bytes", 9001) }) });
            Tell(own, said); cable.There.Add(nova); Check("its page opens by itself, from the first page", Soon(() => window.Here == Page.Wifi)); Check("with its name, its room and both ways together", window.Told == "From Handheld, Nova of mine, 203 GB free. To Server, " + roms + ", " + Words.Free(desk.ServerFree) + ". 7 games");
            Check("each way says its games", window.Part("up").AccessibleName == "Nova of mine to server, 2 games \u00B7 12 KB" && window.Part("down").AccessibleName == "Server to Nova of mine, 5 games \u00B7 1 MB"); Check("nothing was copied by that", Same(before, Sums(Path.Combine(home, "nova")), "PixelRelay/helper.json") && Same(library, Sums(roms), null));
            File.Delete(Path.Combine(own, "PixelRelay", "helper.json")); Check("the page closes when PixelRelay has left its own", Soon(() => window.Here == Page.Folder)); Tell(own, said); Check("and comes again", Soon(() => window.Here == Page.Wifi));
            string aside = Path.Combine(home, "aside"); Directory.Move(Path.Combine(home, "RomM", "library"), aside); Check("without the server's folder it is that side that says so", Soon(() => System.Text.RegularExpressions.Regex.IsMatch(window.Told, "To Server, .*, Not there")) && window.Told.Contains("203 GB free") && !Can("Copy games")); Directory.Move(aside, Path.Combine(home, "RomM", "library")); Soon(() => Can("Copy games"));
            nova.GoneAfter = 1900000; Check("one press copies both", Press("Copy games")); Check("the cable is pulled", Soon(() => window.Told.Contains("Not connected") && window.Told.Contains("Stopped")) && !Can("Copy games")); int had = desk.Wired.Look(false).AgainArrived; cable.There.Clear(); nova.Gone = false; nova.GoneAfter = long.MaxValue;
            Check("no half file has a game's name", Tree(Path.Combine(home, "nova")).Where(p => p.EndsWith(".gba")).All(p => new[] { 500L, 6000, 400000, 400001, 400002 }.Contains(new FileInfo(Path.Combine(home, "nova", p.Replace('/', '\\'))).Length))); cable.There.Add(nova);
            Check("back again it goes on", Soon(() => Can("Copy games")) && window.Told.Contains("Stopped \u00B7 ") && Press("Copy games") && Soon(() => window.Told.Contains("7 copied")));
            Check("each game is in the folder its console has on the handheld", Tree(sd).SequenceEqual(new[] { "ROMs/GBA/Kept.gba", "ROMs/GBA/Kept.srm", "ROMs/GBA/S0.gba", "ROMs/GBA/S1.gba", "ROMs/GBA/S2.gba", "ROMs/GBA/hacks/Mine.gba", "ROMs/PS1/Set/a.chd", "ROMs/PS1/Set/sub/b.chd", "ROMs/genesis/Drive.md" })); Check("and on the server", Tree(roms).Except(library.Keys).OrderBy(x => x, StringComparer.Ordinal).SequenceEqual(new[] { "gba/Mine.gba", "nds/Dual.nds" }));
            Dictionary<string, string> after = Sums(Path.Combine(home, "nova")); Check("what was there is as it was, a save too", before.All(b => after[b.Key] == b.Value) && library.All(l => Sums(roms)[l.Key] == l.Value)); Check("Copy more does not lead there again by itself", Press("Copy more") && !Soon0(() => window.Here == Page.Wifi));
        });

        Case("What a handheld says by cable is taken only when it is right", delegate
        {
            StandIn nova = new StandIn("Nova", Path.Combine(home, "nova")); cable.All.Add(nova); string own = Path.Combine(home, "nova", "Internal shared storage"), file = Path.Combine(own, "PixelRelay", "helper.json"); Directory.CreateDirectory(Path.Combine(home, "nova", "SD card", "ROMs")); Directory.CreateDirectory(Path.Combine(own, "PixelRelay")); Device on = new Device { Name = "Nova", Root = nova.Root };
            Func<Announced> read = () => Announced.Of(nova, on); Func<string, bool> refused = text => { File.WriteAllText(file, text); return read() == null; }; Dictionary<string, object> good = Said(new[] { Up("gba", "A.gba", 5, "/sdcard/A.gba") }, new[] { Down("gba", "B.gba", 5) }); string json = Json(good);
            Check("nothing there", read() == null); Check("empty", refused("")); Check("cut off", refused(json.Substring(0, json.Length / 2))); Check("no JSON", refused("hello")); Check("a list", refused("[1]")); Check("a later form", refused(json.Replace("\"form\":1", "\"form\":2"))); Check("no form", refused(json.Replace("\"form\":1,", ""))); Check("a size below nothing", refused(json.Replace("\"bytes\":5", "\"bytes\":-5"))); Check("a list that is none", refused(json.Replace("\"up\":[", "\"up\":7,\"x\":["))); File.WriteAllBytes(file, new byte[] { 0x7B, 0xFF, 0xFE, 0x7D }); Check("letters that are none", read() == null);
            Tell(own, good); Announced said = read(); Check("the right one", said != null && said.Name == "Nova of mine" && said.Free == 203L << 30 && said.From[0] == nova.Root + "\\Internal shared storage\\A.gba" && said.To[0] == nova.Root + "\\SD card\\ROMs\\GBA"); good.Remove("name"); good.Remove("free"); good.Remove("folders"); Tell(own, good); said = read(); Check("without a name, a room or folders", said.Name == "Nova" && said.Free == -1 && said.To[0] == nova.Root + "\\SD card\\ROMs\\gba");
            good.Remove("root"); Tell(own, good); Check("nowhere to go is not guessed", read().To[0] == null); foreach (string bad in new[] { "/storage/emulated/0/../../data/A.gba", "/data/data/x/A.gba", "C:/A.gba", "../A.gba", "/storage/emulated/0/a\\b.gba", "/storage", "" }) { good["up"] = new[] { Up("gba", "A.gba", 5, bad) }; Tell(own, good); Check("a place that is not in shared storage: " + bad, read().From[0] == null); }
            Directory.CreateDirectory(Path.Combine(home, "nova", "USB stick", "Other")); good["root"] = "/storage/AAAA-BBBB/ROMs"; Tell(own, good); Check("of two cards the one that has the folder", read().To[0] == nova.Root + "\\SD card\\ROMs\\gba");
            Put(roms, "gba/A.gba", new byte[9]); Put(roms, "gba/B.gba", new byte[5]); Put(own, "A.gba", new byte[5]); good["up"] = new[] { Up("gba", "A.gba", 5, "/sdcard/A.gba"), Up("gba", "..\\out.gba", 5, "/sdcard/A.gba") }; Tell(own, good); cable.There.Add(nova); Press("Handheld"); Check("its page, not the question for a folder", Soon(() => window.Here == Page.Wifi)); Press("Copy games"); Check("another game's name is not taken, a name that leads elsewhere never", Soon(() => window.Told.Contains("Stopped \u00B7 1 of 3")) && Tree(home).Count(p => p.EndsWith("out.gba")) == 0 && File.ReadAllBytes(Path.Combine(roms, "gba", "A.gba")).SequenceEqual(new byte[9]));
            nova.Room = 1000; good["down"] = new[] { Down("gba", "B.gba", 500L << 20) }; Tell(own, good); Check("without room it says so", Soon(() => window.Told.Contains("Too full")) && !Can("Copy games")); Press("down"); Check("and the other way is still open", Can("Copy games"));
        });

        // ---- the cable itself, through Windows' Shell, with a folder of this PC for the handheld ----

        Case("Windows' Shell reads, writes and names as it should", delegate
        {
            Directory.CreateDirectory(Path.Combine(home, "second", "roms")); string pocket = Path.Combine(home, "pocket"), sd = Path.Combine(pocket, "SD card", "ROMs"); Directory.CreateDirectory(Path.Combine(sd, "GBA")); Directory.CreateDirectory(Path.Combine(sd, "PS1")); Put(sd, "GBA/Old [\u30bc\u30eb\u30c0] & Pok\u00e9mon.gba", Game(3000000, 1)); Put(sd, "GBA/There.gba", Game(5000, 2));
            Dictionary<string, string> connected = new Dictionary<string, string> { { "Pocket", pocket } }; using (Cable real = new Cable(connected))
            {
                Places.Set(real.Of); string root = Places.Handheld + "Pocket", at = root + "\\SD card\\ROMs"; IPlace place = Places.Of(at);
                Check("the handheld is seen", real.Look().Single().Root == root); Dictionary<string, object> tells = Said(new[] { Up("gba", "There.gba", 5000, "/storage/1234-ABCD/ROMs/GBA/There.gba") }, new[] { Down("gba", "New 0.gba", 70000) }); Tell(Path.Combine(pocket, "Internal"), tells); Announced word = Announced.Of(place, real.Look().Single()); Check("what PixelRelay says on it", word != null && word.From[0] == at + "\\GBA\\There.gba" && word.To[0] == at + "\\GBA"); Check("its files, with their sizes", place.List(at + "\\GBA").Select(e => e.Name + " " + e.Size).OrderBy(x => x, StringComparer.Ordinal).SequenceEqual(new[] { "Old [\u30bc\u30eb\u30c0] & Pok\u00e9mon.gba 3000000", "There.gba 5000" }) && place.List(at).All(e => e.Folder));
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
