// Tests for moving games: somebody tidies a pile on the PC into the server and wants the old folder empty. Whatever breaks it off, every
// game is whole in at least one of the two places. Made-up games in a folder of the test's own.
//   MoveTests.exe <work folder>                 runs the tests; the exit code is the number that failed
//   MoveTests.exe <pile> <library> <step>       moves that pile and is ended in the middle, at that step, as by a power cut
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Linq;
using System.Text;
using System.Threading;
using PixelRelayHelper;

static class MoveTests
{
    static string work, home, pile, roms; static int passed, failed, cases;
    static void Check(string what, bool ok) { if (ok) passed++; else failed++; System.Console.WriteLine((ok ? "  ok    " : "  FAIL  ") + what); }
    static byte[] Game(int size, int n) { byte[] all = new byte[size]; new Random(n).NextBytes(all); new byte[] { 0x24, 0xFF, 0xAE, 0x51 }.CopyTo(all, 4); all[0xB2] = 0x96; return all; }
    static string Put(string root, string path, byte[] data) { string at = Path.Combine(root, path.Replace('/', '\\')); Directory.CreateDirectory(Path.GetDirectoryName(at)); File.WriteAllBytes(at, data); return at; }
    static Dictionary<string, string> All(string root) { return Places.Walk(root, null, null).ToDictionary(e => e.Path.Substring(root.Length + 1).Replace('\\', '/'), e => Convert.ToBase64String(Places.Sum(ThisPc.Itself, e.Path, delegate { }))); }
    static byte[] Hex(string text) { return Enumerable.Range(0, text.Length / 2).Select(i => Convert.ToByte(text.Substring(2 * i, 2), 16)).ToArray(); }
    static byte[] Text(string text) { return Encoding.GetEncoding(28591).GetBytes(text); }
    static byte[] Plus(this byte[] a, params int[] more) { return a.Concat(more.Select(x => (byte)x)).ToArray(); }
    static byte[] Le(int v) { return new byte[] { (byte)v, (byte)(v >> 8), 0, 0 }; }
    static byte[] Listed(string name, int lba, int size) { byte[] one = new byte[33 + name.Length + (name.Length + 1) % 2]; one[0] = (byte)one.Length; Le(lba).CopyTo(one, 2); Le(size).CopyTo(one, 10); one[32] = (byte)name.Length; Text(name).CopyTo(one, 33); return one; }

    /// <summary>A raw CD whose seventeenth sector says that it is a PlayStation's, and whose list of files names what starts it.</summary>
    static byte[] Psx(int tag)
    {
        byte[] to = new byte[2352 * 24]; Action<int, byte[]> sector = delegate(int n, byte[] data) { Hex("00ffffffffffffffffffff00").Plus(0, 2, 0, 2).CopyTo(to, n * 2352); data.CopyTo(to, n * 2352 + 24); };
        for (int n = 0; n < 24; n++) sector(n, new byte[0]);
        byte[] start = Text("BOOT = cdrom:\\SLUS_000.0" + tag + ";1\r\n"), head = new byte[2048]; head[0] = 1; Text("CD001").CopyTo(head, 1); Text("PLAYSTATION").CopyTo(head, 8); Le(20).CopyTo(head, 158); Le(2048).CopyTo(head, 166);
        sector(16, head); sector(20, Listed("SYSTEM.CNF;1", 21, start.Length)); sector(21, start); return to;
    }

    static void Case(string name, Action body)
    {
        System.Console.WriteLine(); System.Console.WriteLine(name); home = Path.Combine(work, (++cases).ToString()); New(); try { body(); } catch (Exception error) { Check("ran to its end: " + error, false); } finally { Moving.Step = delegate { }; Files.Says = (at, free) => free; }
    }
    static void New() { if (Directory.Exists(home)) { foreach (string one in Directory.GetFiles(home, "*", SearchOption.AllDirectories)) File.SetAttributes(one, FileAttributes.Normal); Directory.Delete(home, true); } pile = Path.Combine(home, "My games"); roms = Path.Combine(home, "RomM", "library", "roms"); Directory.CreateDirectory(pile); Directory.CreateDirectory(roms); }

    /// <summary>A pile as people have it: games in folders and loose, one of two discs with its list, saves and a text beside them, one the server has and one whose name is another game's there.</summary>
    static void Pile0()
    {
        for (int n = 0; n < 4; n++) Put(pile, "gba/Game " + n + ".gba", Game(200000 + n, n)); Put(pile, "Loose.gba", Game(3000000, 50)); Put(pile, "gba/Game 1.sav", new byte[] { 1, 2, 3 }); Put(pile, "notes.txt", Encoding.ASCII.GetBytes("mine")); File.SetAttributes(Put(pile, "old cd/Read only.gba", Game(9000, 60)), FileAttributes.ReadOnly);
        for (int d = 1; d < 3; d++) { Put(pile, "discs/Quest (Disc " + d + ").bin", Psx(d)); Put(pile, "discs/Quest (Disc " + d + ").cue", Encoding.ASCII.GetBytes("FILE \"Quest (Disc " + d + ").bin\" BINARY\r\n  TRACK 01 MODE2/2352\r\n    INDEX 01 00:00:00\r\n")); } Put(pile, "discs/Quest.m3u", Encoding.ASCII.GetBytes("Quest (Disc 1).cue\r\nQuest (Disc 2).cue\r\n"));
        Put(pile, "There.gba", Game(5000, 70)); Put(roms, "gba/There already.gba", Game(5000, 70)); Put(pile, "Taken.gba", Game(6000, 71)); Put(roms, "gba/Taken.gba", Game(6000, 72));
    }
    static readonly string[] Stay = { "Taken.gba", "There.gba", "gba/Game 1.sav", "notes.txt" };

    static Copying Of(string from, string to) { Shelf shelf = Shelf.OfServer(GamesFolder.Of(to)); return new Copying(Sorting.Look(new[] { from }, GamesFolder.Of(to).Root, delegate { }).Plan(shelf).Go, shelf) { From = new List<string> { from }, Moves = true }; }
    static End Move() { return Of(pile, roms).Run(); }

    /// <summary>What must hold whatever happened: every file of the player's is whole in one of the two places, the discs of a game together, and nothing cut off has a game's name.</summary>
    static string Lost(Dictionary<string, string> before, Dictionary<string, string> server)
    {
        Dictionary<string, string> left = All(pile), there = All(roms); foreach (KeyValuePair<string, string> one in before) if (!(left.ContainsKey(one.Key) && left[one.Key] == one.Value) && !there.Any(t => !t.Key.Contains(Names.Partial) && t.Value == one.Value && Path.GetFileName(t.Key) == Path.GetFileName(one.Key))) return "lost: " + one.Key;
        string[] discs = before.Keys.Where(k => k.StartsWith("discs/")).ToArray(); if (!discs.All(d => left.ContainsKey(d) && left[d] == before[d]) && !discs.All(d => there.ContainsKey("psx/Quest/" + Path.GetFileName(d)) && there["psx/Quest/" + Path.GetFileName(d)] == before[d])) return "the discs are apart";
        foreach (string one in Stay) if (!left.ContainsKey(one) || left[one] != before[one]) return "touched: " + one; foreach (KeyValuePair<string, string> one in server) if (!there.ContainsKey(one.Key) || there[one.Key] != one.Value) return "touched on the server: " + one.Key;
        HashSet<string> whole = new HashSet<string>(before.Values.Concat(server.Values)); string half = there.Where(t => !t.Key.Contains(Names.Partial) && !whole.Contains(t.Value)).Select(t => t.Key).FirstOrDefault(); return half == null ? null : "cut off under its name: " + half;
    }

    static int Main(string[] options)
    {
        if (options.Length == 3) { int left = int.Parse(options[2]); Moving.Step = delegate { if (--left == 0) Process.GetCurrentProcess().Kill(); }; Of(options[0], options[1]).Run(); return 0; }
        work = Path.GetFullPath(options[0]);

        Case("A pile is tidied into the server, and the old folder is left with what is no game", delegate
        {
            Pile0(); Dictionary<string, string> before = All(pile), server = All(roms); Check("it runs to its end", Move() == End.Done); Check("nothing is lost: " + Lost(before, server), Lost(before, server) == null); Dictionary<string, string> left = All(pile);
            Check("only the saves, the text, the game the server had and the one whose name is taken are left: " + string.Join(", ", left.Keys), left.Keys.OrderBy(k => k, StringComparer.Ordinal).SequenceEqual(Stay)); Check("folders that were emptied are gone, the others and the chosen one stay", Directory.GetDirectories(pile).Select(Path.GetFileName).SequenceEqual(new[] { "gba" }));
            New(); Put(pile, "Only.gba", Game(5000, 1)); Move(); Check("the chosen folder stays also when it is empty", Directory.Exists(pile) && All(pile).Count == 0);
        });

        Case("The PC goes off in the middle, at every step there is: no game is lost, and the next run goes on", delegate
        {
            string program = System.Reflection.Assembly.GetExecutingAssembly().Location; int steps = 0, halves = 0; string bad = null;
            for (int n = 1; bad == null; n++)
            {
                New(); Pile0(); Dictionary<string, string> before = All(pile), server = All(roms); int code; using (Process one = Process.Start(new ProcessStartInfo(program, "\"" + pile + "\" \"" + roms + "\" " + n) { UseShellExecute = false, CreateNoWindow = true })) { one.WaitForExit(); code = one.ExitCode; }
                bad = Lost(before, server); if (bad != null) { bad = "ended at step " + n + ", " + bad; break; } if (All(roms).Keys.Any(k => k.Contains(Names.Partial))) halves++; if (code == 0) break; steps++;
                if (n % 5 == 0) { Move(); bad = Lost(before, server); if (bad == null && All(roms).Keys.Any(k => k.Contains(Names.Partial))) bad = "something half is left"; if (bad != null) bad = "gone on after step " + n + ", " + bad; }
            }
            Check(steps + " steps, " + halves + " of them with a half file" + (bad == null ? "" : ": " + bad), bad == null && steps > 40 && halves > 5);
        });

        Case("Stop, a drive that is pulled out, and a server's folder that goes away: what was moved is there, the rest is where it was", delegate
        {
            foreach (string how in new[] { "Stop", "the games' drive", "the server's drive" })
            {
                New(); Pile0(); Dictionary<string, string> before = All(pile), server = All(roms); string away = home + " away"; Copying run = Of(pile, roms); int n = 0; Moving.Step = step => { if (step == "copied" && ++n == 4) { if (how == "Stop") run.Stop(); else { string gone = how.StartsWith("the games") ? pile : Path.Combine(home, "RomM"); for (int i = 0; ; i++) try { Directory.Move(gone, away); break; } catch (IOException) { if (i > 50) throw new GoneException(); Thread.Sleep(5); } } } };
                End end = run.Run(); Moving.Step = delegate { }; if (Directory.Exists(away)) Directory.Move(away, how.StartsWith("the games") ? pile : Path.Combine(home, "RomM")); Check(how + ": " + end + ", " + (Lost(before, server) ?? "nothing is lost"), end != End.Done && Lost(before, server) == null); Check("and it goes on afterward", Move() == End.Done && Lost(before, server) == null && All(pile).Count == Stay.Length);
            }
        });

        Case("A copy that is not the same deletes nothing", delegate
        {
            Put(pile, "A.gba", Game(500000, 1)); Dictionary<string, string> before = All(pile); string half = null; Moving.Step = step => { if (step != "written") return; half = Directory.GetFiles(Path.Combine(roms, "gba")).Single(); using (FileStream to = new FileStream(half, FileMode.Open)) { to.Position = 250000; int was = to.ReadByte(); to.Position = 250000; to.WriteByte((byte)(was ^ 1)); } };
            Copying run = Of(pile, roms); run.Run(); Check("one byte differs: the game is where it was, and nothing is on the server", All(pile).SequenceEqual(before) && All(roms).Count == 0);
            FileStream held = null; Moving.Step = step => { if (step == "written") held = new FileStream(Directory.GetFiles(Path.Combine(roms, "gba")).Single(), FileMode.Open, FileAccess.Read, FileShare.Delete); if (step == "compared") throw new InvalidOperationException("it was compared"); }; Move(); held.Dispose(); Check("it could not be compared: the same", All(pile).SequenceEqual(before) && !All(roms).Keys.Any(k => !k.Contains(Names.Partial)));
        });

        Case("A game that another program holds is copied or left, and never half gone", delegate
        {
            Pile0(); Dictionary<string, string> before = All(pile), server = All(roms); Shelf shelf = Shelf.OfServer(GamesFolder.Of(roms)); Plan plan = Sorting.Look(new[] { pile }, roms, delegate { }).Plan(shelf);
            using (new FileStream(Path.Combine(pile, "gba", "Game 2.gba"), FileMode.Open, FileAccess.Read, FileShare.Read)) new Copying(plan.Go, shelf) { From = { pile }, Moves = true }.Run(); Move one = plan.Go.Single(m => m.Title == "Game 2");
            Check("it is on the server, it lies in the old folder still, and that is said: " + one.Kept, one.Arrived && one.Kept != null && File.Exists(Path.Combine(pile, "gba", "Game 2.gba")) && Lost(before, server) == null); Check("the others are moved", plan.Go.Where(m => m != one).All(m => m.Arrived && m.Kept == null));
        });

        Case("Two lists that name the same disc are one game, and it goes as one", delegate
        {
            Put(pile, "Quest.bin", Psx(1)); foreach (string list in new[] { "Quest", "Quest (fixed)" }) Put(pile, list + ".cue", Encoding.ASCII.GetBytes("FILE \"Quest.bin\" BINARY\r\n  TRACK 01 MODE2/2352\r\n    INDEX 01 00:00:00\r\n")); Dictionary<string, string> before = All(pile); End end = Move(); Dictionary<string, string> there = All(roms);
            Check("both lists and the disc are together: " + string.Join(", ", there.Keys), end == End.Done && All(pile).Count == 0 && there.Count == 3 && there.Keys.Select(Path.GetDirectoryName).Distinct().Count() == 1 && before.All(b => there.Values.Contains(b.Value)));
        });

        Case("The drive is nearly full: a move needs room for one game at a time, and one that runs full loses nothing", delegate
        {
            for (int n = 0; n < 5; n++) Put(pile, "Game " + n + ".gba", Game(1000000 + n, n)); Dictionary<string, string> before = All(pile), server = All(roms); long room = (1L << 30) + 1500000; Files.Says = (at, free) => room; Desk desk = new Desk(null); desk.Server = GamesFolder.Of(roms); Func<Func<bool>, bool> soon = so => { for (int i = 0; i < 1000 && !so(); i++) Thread.Sleep(10); return so(); };
            desk.Begin(Way.PcToServer, null, new[] { pile }); soon(() => desk.View.Stage == Stage.Ready); Check("too full for a copy, and not for a move on the same drive", desk.View.NoRoom && !desk.View.CanCopy && desk.View.MayMove && desk.View.CanMove && !desk.Copy(false)); Check("it moves", desk.Copy(true) && soon(() => desk.View.Stage == Stage.Done) && All(pile).Count == 0 && All(roms).Count == 5 && desk.View.Moves); desk.Dispose();
            New(); for (int n = 0; n < 5; n++) Put(pile, "Game " + n + ".gba", Game(1000000 + n, n)); int written = 0; Moving.Step = step => { if (step == "written" && ++written == 3) throw new RoomException(); }; Check("full in the middle: it ends, and nothing is lost", Move() == End.NoRoom && Lost0(before) && All(pile).Count == 3);
        });

        Case("Where moving is offered", delegate
        {
            string cloud = Path.Combine(home, "Cloud"); Directory.CreateDirectory(Path.Combine(cloud, "Games")); string had = Environment.GetEnvironmentVariable("OneDrive"); Environment.SetEnvironmentVariable("OneDrive", cloud);
            try { Check("on this PC", Moving.May(new[] { pile }, roms)); Check("not from OneDrive, where it would take the games off every PC", !Moving.May(new[] { pile, Path.Combine(cloud, "Games") }, roms)); Check("not from the network, and not to it", !Moving.May(new[] { @"\\NAS\games" }, roms) && !Moving.May(new[] { pile }, @"\\NAS\romm\roms"));
                // Somebody chooses their whole user folder, with OneDrive in it.
                Put(home, "Mine/Downloads/A.gba", Game(5000, 1)); Environment.SetEnvironmentVariable("OneDrive", Path.Combine(home, "Mine", "OneDrive")); Func<bool> offered = delegate { Desk desk = new Desk(null); desk.Server = GamesFolder.Of(roms); desk.Begin(Way.PcToServer, null, new[] { Path.Combine(home, "Mine") }); for (int i = 0; i < 1000 && desk.View.Stage != Stage.Ready; i++) Thread.Sleep(10); bool may = desk.View.MayMove && desk.View.CanCopy; desk.Dispose(); return may; };
                Check("a folder with games of this PC alone", offered()); Put(home, "Mine/OneDrive/B.gba", Game(5000, 2)); Check("and not once one of them lies in OneDrive below it", !offered()); } finally { Environment.SetEnvironmentVariable("OneDrive", had); }
        });

        System.Console.WriteLine(); System.Console.WriteLine(passed + " passed, " + failed + " failed"); return failed;
    }
    static bool Lost0(Dictionary<string, string> before) { HashSet<string> now = new HashSet<string>(All(pile).Values.Concat(All(roms).Values)); return before.Values.All(now.Contains); }
}
