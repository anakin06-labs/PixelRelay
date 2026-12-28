// Tests for what the window does: the real window, on no display's place, pressed by its parts and its keys. Folders are chosen by
// the test in the place of Windows' own windows.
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
    static bool Can(string name) { return Part(name) != null && Part(name).Enabled; }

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
            Check("the first page waits", window.Here == Page.Start && window.Told.Contains("Pick below")); Check("a card leads on", Press("This PC") && Soon(() => window.Told.Contains("5 games"))); Check("from and to are said", window.Told.Contains(pile) && window.Told.Contains("Server, " + roms) && window.Told.Contains(" free"));
            Check("each console with its games", window.Part("console gba").AccessibleName == "Game Boy Advance, 4 games" && window.Part("console gb").AccessibleName == "Game Boy, 1 game"); Check("nothing was copied by that", Tree(roms).Count == 1);
            Check("two are to be checked", window.Part("check").AccessibleName == "2 to check" && Press("Show") && Soon(() => window.Here == Page.Check && window.Told.Contains("2 to check"))); Choice choice = window.Part(Path.Combine(pile, "misc")) as Choice; Check("one of them is a question", choice != null && choice.AccessibleName == "Console for misc, not chosen");
            desk.Answer(Path.Combine(pile, "misc"), "atari2600"); desk.Look(); Check("back", Press("Back") && Soon(() => window.Here == Page.Work && window.Told.Contains("6 games"))); Check("one is left to check", window.Part("check").AccessibleName == "1 to check");
            Check("copied", Press("Copy games") && Soon(() => window.Told.Contains("6 copied"))); Check("each in its folder", Tree(roms).SequenceEqual(new[] { "atari2600/what.bin", "gb/Boy.gb", "gba/Game 1.gba", "gba/Game 2.gba", "gba/Game 3.gba", "gba/Game 4.gba", "gba/There.gba" }));
            Check("Copy more leads to the first page", Press("Copy more") && window.Here == Page.Start); Check("where all is there already, that is said", Press("This PC") && Soon(() => window.Told.Contains("0 games") && window.Part("check") != null) && !Can("Copy games"));
        });

        Case("Stopped, it goes on with what is left; closed, it leaves nothing half", delegate
        {
            for (int n = 0; n < 30; n++) Put(pile, "Game " + n + ".gba", Game(3000000, n)); Press("This PC"); Soon(() => window.Told.Contains("30 games")); Press("Copy games"); Check("it copies", Soon(() => desk.View.Arrived >= 2) && window.Told.Contains(" of 30")); Check("Esc does nothing then", window.Key(Keys.Escape) && desk.View.Stage == Stage.Copying);
            Check("stopped", Press("Stop") && Soon(() => desk.View.Stage == Stage.Stopped)); int had = desk.View.Arrived; Check("what arrived is said", had < 30 && window.Told.Contains("Stopped \u00B7 " + had + " of 30") && Tree(roms).Count == had && !Tree(roms).Any(p => p.Contains(Names.Partial)));
            Check("it goes on", Press("Copy games") && Soon(() => desk.View.Arrived > had)); window.Close(); Check("closed in the middle, only whole games are there", !Tree(roms).Any(p => p.Contains(Names.Partial)) && Tree(roms).All(p => new FileInfo(Path.Combine(roms, p.Replace('/', '\\'))).Length == 3000000));
        });

        Case("The keyboard does all of it", delegate
        {
            Put(pile, "A.gba", Game(5000, 1)); Check("nothing is marked", !Drawn.Framed && window.ActiveControl == null); Check("Enter does nothing where there is no main button", window.Key(Keys.Enter) && window.Here == Page.Start);
            window.Key(Keys.Tab); Check("Tab goes to the first card, with a frame", Drawn.Framed && window.ActiveControl.Name == "This PC"); window.Key(Keys.Tab); Check("and to the next", window.ActiveControl.Name == "Handheld"); window.Key(Keys.Tab | Keys.Shift); Check("Shift and Tab go back", window.ActiveControl.Name == "This PC");
            window.Key(Keys.Enter); Check("Enter presses what has the frame", Soon(() => window.Told.Contains("1 game"))); List<string> way = new List<string>(); for (int i = 0; i < 3; i++) { window.Key(Keys.Tab); way.Add(window.ActiveControl.Name); } Check("each button can be reached: " + string.Join(", ", way), way.SequenceEqual(new[] { "Back", "Add folder", "Copy games" }));
            Drawn.Framed = false; Check("Esc is Back", window.Key(Keys.Escape) && window.Here == Page.Start); Press("This PC"); Soon(() => Can("Copy games")); Check("Enter is the main button", window.Key(Keys.Enter) && Soon(() => window.Told.Contains("1 copied")));
        });

        Case("What cannot be taken is said", delegate
        {
            choose = new string[0]; Press("This PC"); Check("no folder chosen: nothing happens", window.Here == Page.Start && said == null); choose = new[] { roms }; Press("This PC"); Check("the server's own folder is refused, with a word", window.Here == Page.Start && said != null);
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
            Press("Server"); Soon(() => window.Here == Page.Folder); Press("Choose folder"); Check("the consoles both have", Soon(() => window.Part("console gba") != null && window.Part("console gb") != null) && window.Part("console n64") == null); Check("nothing is ticked and nothing can be copied", !Can("Copy games") && window.Told.Contains("0 games"));
            Check("a tick counts whole consoles", Press("console gba") && window.Told.Contains("4 games \u00B7 1 MB") && Can("Copy games")); Check("and can be taken off", Press("console gba") && !Can("Copy games")); pocket.Room = 1000; Press("Back"); Press("Server"); Soon(() => window.Here == Page.Folder); Press("Choose folder"); Soon(() => window.Part("console gba") != null); Press("console gba"); Check("without room it cannot be copied", desk.View.NoRoom && !Can("Copy games"));
            pocket.Room = 10L << 30; Press("Back"); Press("Server"); Soon(() => window.Here == Page.Folder); Press("Choose folder"); Soon(() => window.Part("console gba") != null); Press("console gba"); pocket.GoneAfter = 1000000; cable.There.Clear(); Press("Copy games");
            Check("the cable is pulled", Soon(() => desk.View.Stage == Stage.Stopped && desk.View.Gone) && !Can("Copy games") && window.Told.Contains("Stopped")); pocket.Gone = false; pocket.GoneAfter = long.MaxValue; cable.There.Add(pocket); Check("back again it can go on", Soon(() => Can("Copy games")) && Press("Copy games") && Soon(() => window.Told.Contains("4 copied")));
            Check("only what was ticked is there, whole", Tree(sd).SequenceEqual(new[] { "GBA/G0.gba", "GBA/G1.gba", "GBA/G2.gba", "GBA/G3.gba" }));
        });

        System.Console.WriteLine(); System.Console.WriteLine(passed + " passed, " + failed + " failed");
        return failed;
    }

    /// <summary>Whether it comes to be within half a second.</summary>
    static bool Soon0(Func<bool> so) { for (int i = 0; i < 25; i++) { Application.DoEvents(); window.Refresh0(); if (so()) return true; Thread.Sleep(20); } return false; }
}
