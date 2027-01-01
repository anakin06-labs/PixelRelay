// Tests for sorting and copying: made-up libraries of many shapes in a temporary folder, by what is in the files.
//   SortingTests.exe <work folder> <folder of discs> <the app's table of consoles>     runs the tests; the exit code is the number that failed
using System;
using System.Collections.Generic;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Text;
using PixelRelayHelper;

static class SortingTests
{
    static string work, discs, home, pile, roms; static int passed, failed, cases;
    static void Check(string what, bool ok) { if (ok) passed++; else failed++; System.Console.WriteLine((ok ? "  ok    " : "  FAIL  ") + what); }
    static void Same(string what, IEnumerable<string> wanted, IEnumerable<string> got)
    {
        string[] w = wanted.OrderBy(x => x, StringComparer.Ordinal).ToArray(), g = got.OrderBy(x => x, StringComparer.Ordinal).ToArray(); bool ok = w.SequenceEqual(g);
        Check(what + (ok ? "" : "\n     missing: " + string.Join(", ", w.Except(g)) + "\n     too many: " + string.Join(", ", g.Except(w))), ok);
    }

    static void Case(string name, Action body)
    {
        System.Console.WriteLine(); System.Console.WriteLine(name);
        home = Path.Combine(work, (++cases).ToString()); pile = Path.Combine(home, "My games"); roms = Path.Combine(home, "RomM", "library", "roms");
        Directory.CreateDirectory(pile); Directory.CreateDirectory(roms); Places.Set(null);
        try { body(); } catch (Exception error) { Check("ran to its end: " + error, false); }
    }

    // ---- files ----

    static byte[] Hex(string text) { return Enumerable.Range(0, text.Length / 2).Select(i => Convert.ToByte(text.Substring(2 * i, 2), 16)).ToArray(); }
    static byte[] Text(string text) { return Encoding.GetEncoding(28591).GetBytes(text); }
    static byte[] Bytes(int size, params object[] at) { byte[] all = new byte[size]; for (int i = 0; i < size; i++) all[i] = (byte)(i * 7 % 251); for (int i = 0; i < at.Length; i += 2) ((byte[])at[i + 1]).CopyTo(all, (int)at[i]); return all; }
    static byte[] Plus(this byte[] a, params int[] more) { return a.Concat(more.Select(b => (byte)b)).ToArray(); }
    static byte[] Zip(params object[] files)
    {
        MemoryStream to = new MemoryStream();
        using (ZipArchive zip = new ZipArchive(to, ZipArchiveMode.Create, true)) for (int i = 0; i < files.Length; i += 2) using (Stream one = zip.CreateEntry((string)files[i]).Open()) one.Write((byte[])files[i + 1], 0, ((byte[])files[i + 1]).Length);
        return to.ToArray();
    }
    static byte[] Disc(string name) { return File.ReadAllBytes(Path.Combine(discs, name)); }
    static string Put(string path, byte[] data) { return There(pile, path, data); }
    static string There(string root, string path, byte[] data) { string at = Path.Combine(root, path.Replace('/', '\\')); Directory.CreateDirectory(@"\\?\" + Path.GetDirectoryName(at)); File.WriteAllBytes(@"\\?\" + at, data); return at; }
    static List<string> Tree(string root) { return Places.Walk(root, null, null).Select(e => e.Path.Substring(root.Length + 1).Replace('\\', '/')).ToList(); }
    static Dictionary<string, string> All(string root) { return Tree(root).ToDictionary(p => p, p => Convert.ToBase64String(Places.Sum(ThisPc.Itself, Path.Combine(root, p.Replace('/', '\\')), delegate { }))); }
    static bool Same(Dictionary<string, string> a, Dictionary<string, string> b) { return a.Count == b.Count && a.All(x => b.ContainsKey(x.Key) && b[x.Key] == x.Value); }

    static readonly byte[] gba = Bytes(4096, 4, Hex("24ffae51"), 0xB2, Hex("96")), gb = Bytes(4096, 0x104, Hex("ceed6666")), n64 = Bytes(4096, 0, Hex("80371240")), snes = Bytes(0x8000, 0x7FD5, Hex("20000900000000"), 0x7FDC, Hex("34edcb12")),
        sms = Bytes(0x8000, 0x7FF0, Text("TMR SEGA"), 0x7FFF, Hex("4c")), genesis = Bytes(4096, 0x100, Text("SEGA MEGA DRIVE ")), nsp = Bytes(4096, 0, Text("PFS0").Concat(new byte[12]).ToArray()), xci = Bytes(4096, 0x100, Text("HEAD")), nes = Hex("4e45531a").Concat(Bytes(4096)).ToArray();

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
    /// <summary>A PlayStation 3 disc whose folders lead to a program that begins like this.</summary>
    static byte[] Ps3(byte[] start)
    {
        byte[] to = new byte[2048 * 30]; int at = 16 * 2048; Text("\u0001CD001").CopyTo(to, at); Le(20).CopyTo(to, at + 158); Le(2048).CopyTo(to, at + 166);
        Listed("PS3_GAME", 21, 2048).CopyTo(to, 20 * 2048); Listed("USRDIR", 22, 2048).CopyTo(to, 21 * 2048); Listed("EBOOT.BIN;1", 23, 2048).CopyTo(to, 22 * 2048); start.CopyTo(to, 23 * 2048); return to;
    }

    // ---- a run ----

    static GamesFolder Server { get { return GamesFolder.Of(roms); } }
    static Sorting Look(params string[] roots) { return Sorting.Look(roots.Length == 0 ? new[] { pile } : roots, roms, delegate { }); }
    static Plan Organize(params string[] answers)
    {
        Shelf shelf = Shelf.OfServer(Server); Sorting it = Look(); foreach (string one in answers) it.Answer(Path.Combine(pile, one.Split('=')[0].Replace('/', '\\')), one.Split('=')[1]);
        Plan plan = it.Plan(shelf); Copy(plan, shelf); return plan;
    }
    static End Copy(Plan plan, Shelf shelf) { return new Copying(plan.Go, shelf).Run(); }
    static string Why(Plan plan, string name) { Stay one = plan.Stays.FirstOrDefault(s => s.Name == name || s.Files.Contains(name)); return one == null ? null : one.Reason; }
    static byte[] Large(int n) { return Bytes(n, 4, Hex("24ffae51"), 0xB2, Hex("96")); }

    static int Main(string[] options)
    {
        work = Path.GetFullPath(options[0]); discs = options[1];

        Case("A mixed pile is sorted by what is in the files", delegate
        {
            Put("a/Advance (USA).gba", gba); Put("a/Zipped (USA).zip", Zip("Zipped (USA).gba", Bytes(4096, 4, Hex("24ffae51"), 0xB2, Hex("96"), 900, Hex("01"))));
            Put("a/Boy.gb", gb); Put("a/Sixty Four.z64", n64); Put("b/Drive.md", genesis); Put("b/Drive two.bin", genesis.Plus(1)); Put("b/High.sfc", snes);
            Put("b/README.md", Text(string.Concat(Enumerable.Repeat("SEGA MEGA DRIVE is what this tool is for, and more text of the kind that is in such a file.\n", 20))));
            Put("New folder/Two.chd", Disc("none.chd")); Put("New folder/Two b.chd", Disc("lzma.chd")); Put("New folder/Portable.chd", Disc("psp.chd")); Put("New folder/Portable b.cso", Disc("psp.cso"));
            Put("New folder/CD.chd", Disc("cd.chd")); Put("Mix [EU] & more's/One.bin", Psx(1)); Put("Mix [EU] & more's/One.cue", Text("FILE \"One.bin\" BINARY\r\n  TRACK 01 MODE2/2352\r\n"));
            // As a file of whole sectors, the first of them one letter over and over, as a PlayStation 2's is.
            byte[] plain = new byte[1 << 21], raw = Psx(1); for (int n = 0; n < 24; n++) Array.Copy(raw, n * 2352 + 24, plain, n * 2048, 2048 < raw.Length - n * 2352 - 24 ? 2048 : raw.Length - n * 2352 - 24); for (int i = 0; i < 4096; i++) plain[i] = (byte)'U';
            Put("b/Letters.iso", plain); Dictionary<string, string> before = All(pile);
            Organize();
            Same("each is in its console's folder", new[] { "gba/Advance (USA).gba", "gba/Zipped (USA).zip", "gb/Boy.gb", "n64/Sixty Four.z64", "genesis/Drive.md", "genesis/Drive two.bin", "snes/High.sfc",
                "ps2/Two.chd", "ps2/Two b.chd", "ps2/CD.chd", "psp/Portable.chd", "psp/Portable b.cso", "psx/One/One.bin", "psx/One/One.cue", "psx/Letters.iso" }, Tree(roms));
            Check("the player's files are where they were, unchanged", Same(before, All(pile)));
            // A console the library already has a folder for, by another of the names the server takes, keeps that one.
            Directory.Delete(Path.Combine(roms, "genesis"), true); Directory.CreateDirectory(Path.Combine(roms, "megadrive"));
            foreach (string old in Directory.GetFiles(Path.Combine(pile, "b"), "Drive*")) File.Delete(old);
            Put("c/Drive three.md", genesis.Plus(2)); Organize(); Same("in the folder the library has", new[] { "Drive three.md" }, Directory.GetFiles(Path.Combine(roms, "megadrive")).Select(f => Path.GetFileName(f))); Check("and no second one is made", !Directory.Exists(Path.Combine(roms, "genesis")));
        });

        Case("Every way a disc is packed is read", delegate
        {
            foreach (string one in new[] { "none", "zlib", "lzma", "huff", "cd" }) Put(one + ".chd", Disc(one + ".chd").Plus(1)); Put("psp.chd", Disc("psp.chd")); Put("psp.cso", Disc("psp.cso"));
            Plan plan = Look().Plan(Shelf.OfServer(Server)); foreach (string one in new[] { "none", "zlib", "lzma", "huff", "cd" }) Check(one, plan.Go.Any(m => m.Title == one && m.Console == "ps2"));
            Check("and the PSP's", plan.Go.Count(m => m.Console == "psp") == 1 && plan.Stays.Any(s => s.Reason == "Name used by another game"));
        });

        Case("A file's name does not mislead", delegate
        {
            Dictionary<string, byte[]> games = new Dictionary<string, byte[]> { { "gba", gba }, { "gb", gb }, { "n64", n64 }, { "genesis", genesis }, { "snes", snes }, { "sms", sms }, { "nes", nes }, { "switch", xci }, { "ps2", Disc("lzma.chd") }, { "psp", Disc("psp.cso") }, { "psx", Psx(1) }, { "nds", Bytes(4096, 0xC0, Hex("24ffae51")) } };
            // Each under every ending of another, one that means nothing, one of a note, and none.
            string[] endings = { ".nup", ".gba", ".iso", ".sfc", ".txt", ".xyz", "" };
            foreach (KeyValuePair<string, byte[]> one in games) for (int n = 0; n < endings.Length; n++) Put("a pile/" + one.Key + n + endings[n], one.Value.Plus(n));
            Put("a pile/zipped.nup", Zip("a.nup", gba.Plus(9))); Put("a pile/Super Nintendo.bin", Bytes(5000)); Put("a pile/Game Boy.a26", Bytes(4096)); Put("a pile/Zipped old one.zip", Zip("x.pce", Bytes(8192))); Put("PlayStation 2/Game Boy.iso", n64.Plus(77));
            Plan plan = Organize(); List<string> wrong = new List<string>();
            foreach (string console in games.Keys) for (int n = 0; n < endings.Length; n++)
            {
                string name = console + n + endings[n], why = Why(plan, name);
                if (!File.Exists(Path.Combine(roms, console, name)) && (why == null || !why.StartsWith("Required extension: ."))) wrong.Add(name + ": " + why);
            }
            Check("each goes to its own console, or the ending it needs is said " + string.Join("; ", wrong), wrong.Count == 0);
            Check("with the right ending", Why(plan, "zipped.nup") == "Required extension: .zip" && Why(plan, "Game Boy.iso") == "Required extension: .z64");
            Check("where nothing in it says what it is, its ending does", File.Exists(Path.Combine(roms, "atari2600", "Game Boy.a26")) && File.Exists(Path.Combine(roms, "tg16", "Zipped old one.zip")));
            Check("and never the rest of its name", plan.Asks.Count == 1 && plan.Asks[0].Files.SequenceEqual(new[] { "Super Nintendo.bin" }));
        });

        Case("The files of one game stay together", delegate
        {
            for (int n = 1; n <= 2; n++) Put("psx/Long (USA) (Disc " + n + ").chd", Disc("cd.chd").Plus(n)); Put("psx/Long (USA).m3u", Text("Long (USA) (Disc 1).chd\nLong (USA) (Disc 2).chd\n"));
            for (int n = 1; n <= 2; n++) { Put("psx/Other (Disc " + n + ").bin", Psx(n)); Put("psx/Other (Disc " + n + ").cue", Text("FILE \"Other (Disc " + n + ").bin\" BINARY\n")); }
            string id = "0100ABC000120000", update = "0100ABC000120800", dlc = "0100ABC000121001";
            Put("Switch/loose [" + id + "][v0].nsp", nsp); Put("Switch/loose [" + update + "][v65536].nsp", nsp.Plus(1)); Put("Switch/loose extra [" + dlc + "][v0].nsp", nsp.Plus(2));
            Put("Switch/Kart/Kart.xci", xci); Put("Switch/Kart/v-kart_v131072.nsp", nsp.Plus(3)); Put("Switch/Kart/packs/Kart - Pack (DLC).nsp", nsp.Plus(4)); Put("Switch/Kart/cover.jpg", Bytes(50));
            Put("Switch/Chronicles 3 (En-GB,Ja)/Chronicles 3.xci", xci.Plus(7)); Put("Switch/Chronicles 3 (En-GB,Ja)/Chronicles 3 (Update).nsp", nsp.Plus(11));
            // Two games in one folder: each its own, and an update that does not say whose it is stays.
            Put("Switch/two/A [0100000000010000][v0].nsp", nsp.Plus(5)); Put("Switch/two/B [0100000000020000][v0].nsp", nsp.Plus(6)); Put("Switch/two/A up [0100000000010800][v65536].nsp", nsp.Plus(7)); Put("Switch/two/some (Update).nsp", nsp.Plus(8));
            // An update beside a game is not that game's because nothing else is there.
            Put("switch/Alone.xci", xci.Plus(9)); Put("Switch/another game (Update).nsp", nsp.Plus(9));
            Plan plan = Organize();
            Same("each game has its files", new[] { "ps2/Long (USA)/Long (USA) (Disc 1).chd", "ps2/Long (USA)/Long (USA) (Disc 2).chd", "ps2/Long (USA)/Long (USA).m3u",
                "psx/Other (Disc 1)/Other (Disc 1).bin", "psx/Other (Disc 1)/Other (Disc 1).cue", "psx/Other (Disc 2)/Other (Disc 2).bin", "psx/Other (Disc 2)/Other (Disc 2).cue",
                "switch/Chronicles 3 (En-GB,Ja)/Chronicles 3.xci", "switch/Chronicles 3 (En-GB,Ja)/update/Chronicles 3 (Update).nsp",
                "switch/loose [" + id + "][v0]/loose [" + id + "][v0].nsp", "switch/loose [" + id + "][v0]/update/loose [" + update + "][v65536].nsp", "switch/loose [" + id + "][v0]/dlc/loose extra [" + dlc + "][v0].nsp",
                "switch/Kart/Kart.xci", "switch/Kart/update/v-kart_v131072.nsp", "switch/Kart/dlc/Kart - Pack (DLC).nsp",
                "switch/A [0100000000010000][v0]/A [0100000000010000][v0].nsp", "switch/A [0100000000010000][v0]/update/A up [0100000000010800][v65536].nsp", "switch/B [0100000000020000][v0].nsp", "switch/Alone.xci" }, Tree(roms));
            Same("an update whose game is not known needs a look", new[] { "another game (Update).nsp", "some (Update).nsp" }, plan.Stays.Select(s => s.Name)); Check("with its reason", plan.Stays.All(s => s.Reason == "Update without game") && plan.NeedLook == 2);
        });

        Case("A 3DS game has its updates and DLC with it", delegate
        {
            Func<string, byte[]> title = kind => Bytes(0x3000, 0, Hex("20200000000000000000000000000000000b0000"), 0x2040 + 0x18C, Hex(kind));
            Put("N3DS/Dragon.cci", Bytes(4096, 0x100, Text("NCSD"), 0x108, Hex("00f1180000000400"))); Put("N3DS/one.cia", title("0004000e0018f100")); Put("N3DS/two.cia", title("0004008c0018f100")); Put("N3DS/lost.cia", title("0004000e00aaaa00"));
            Plan plan = Organize(); Same("by what they say of themselves", new[] { "3ds/Dragon/Dragon.cci", "3ds/Dragon/update/one.cia", "3ds/Dragon/dlc/two.cia" }, Tree(roms)); Check("one of another game stays", Why(plan, "lost.cia") == "Update without game");
        });

        Case("What cannot be told is asked, and what is there is passed over", delegate
        {
            byte[] chips = Zip("a.c1", Bytes(99), "a.p1", Bytes(77));
            Put("ARCADE/fight.zip", chips); Put("ARCADE/race.zip", chips.Plus(0)); Put("Things/odd.zip", chips); Put("Things/many.zip", Zip("One.gba", gba, "Two.gba", gba.Plus(1)));
            Put("cut/Gone.cue", Text("FILE \"Gone.bin\" BINARY\n")); Put("broken.chd", Disc("dvd.chd").Take(300).ToArray()); Put("empty.gba", new byte[0]);
            Put("Have.gba", gba); There(roms, "gba/Have.gba", Text("the one that is there")); There(roms, "gba/Kept.zip", Zip("inside.gba", gba.Plus(5))); Put("Same by another name.zip", Zip("other.gba", gba.Plus(5), "read me.txt", Text("a note")));
            Put("x/Twice.gb", gb); Put("y/Twice.gb", gb.Plus(1)); Dictionary<string, string> before = All(pile);
            Plan plan = Organize();
            Same("only what is known and new is copied", new[] { "gba/Have.gba", "gba/Kept.zip", "gb/Twice.gb" }, Tree(roms)); Check("what was there is as it was", File.ReadAllText(Path.Combine(roms, "gba", "Have.gba")) == "the one that is there"); Check("the pile is as it was", Same(before, All(pile)));
            Check("each that stays has its reason", Why(plan, "many.zip") == "Several games in one file" && Why(plan, "Gone.cue") == "Disc file missing" && Why(plan, "broken.chd") == "Damaged" && Why(plan, "empty.gba") == "Empty" && Why(plan, "Have.gba") == "Name used by another game" && plan.Stays.Count(s => s.Reason == "Name used by another game") == 2);
            Check("one that is there under another name needs no look", Why(plan, "Same by another name.zip") == null && plan.Have == 1 && plan.NeedLook == 6 + 3);
            Same("a folder is asked for once", new[] { "ARCADE: fight.zip race.zip", "Things: odd.zip" }, plan.Asks.Select(a => a.Name + ": " + string.Join(" ", a.Files))); Check("with what its name may mean", plan.Asks.First(a => a.Name == "ARCADE").Suggested.Id == "arcade" && plan.Asks.First(a => a.Name == "Things").Suggested == null);
            Check("the suggestion is not taken without a word", !Directory.Exists(Path.Combine(roms, "arcade")));
            plan = Organize("ARCADE=arcade"); Same("the answer is for that folder", new[] { "fight.zip", "race.zip" }, Directory.GetFiles(Path.Combine(roms, "arcade")).Select(f => Path.GetFileName(f))); Check("and for no other", plan.Asks.Single(a => a.Answer == null).Name == "Things");
        });

        Case("An answer can be changed and taken back", delegate
        {
            Put("misc/a.bin", Bytes(5000)); Put("misc/b.bin", Bytes(6000)); Sorting it = Look(); string at = Path.Combine(pile, "misc"); Func<Plan> plan = () => it.Plan(Shelf.OfServer(Server));
            Check("asked", plan().NeedLook == 2 && plan().Go.Count == 0); it.Answer(at, "atari2600"); Check("answered", plan().Go.All(m => m.Console == "atari2600") && plan().Go.Count == 2 && plan().NeedLook == 0 && plan().Asks[0].Answer == "atari2600");
            it.Answer(at, "gba"); Check("changed", plan().Go.All(m => m.Console == "gba") && plan().Go.Count == 2); it.Answer(at, "switch"); Check("an answer its files cannot be is said", plan().Go.Count == 0 && plan().Stays.Count == 2 && plan().Stays.All(s => s.Reason.StartsWith("Required extension: ."))); it.Answer(at, null); Check("taken back", plan().NeedLook == 2 && plan().Go.Count == 0);
        });

        Case("A game that is there is known by its files, never by its name", delegate
        {
            Func<string, byte[]> sheet = name => Text("FILE \"" + name + ".bin\" BINARY\n");
            // There already under other names: one file, a disc with its sheet, and discs in a folder.
            There(roms, "gba/Old name.gba", gba); There(roms, "psx/A disc/A disc.bin", Psx(1)); There(roms, "psx/A disc/A disc.cue", sheet("A disc")); There(roms, "ps2/Set/one.chd", Disc("cd.chd")); There(roms, "ps2/Set/two.chd", Disc("cd.chd").Plus(1));
            Put("New name.gba", gba); Put("p/Disc.bin", Psx(1)); Put("p/Disc.cue", sheet("Disc")); Put("q/First.chd", Disc("cd.chd")); Put("q/Second.chd", Disc("cd.chd").Plus(1)); Put("q/Both.m3u", Text("First.chd\nSecond.chd\n"));
            // Another game of the same size, one byte apart where the few places looked at first do not show it; and half of a set.
            byte[] large = Large(2000000), other = (byte[])large.Clone(); other[300000] = 0; There(roms, "gba/Large.gba", large); Put("Large two.gba", other); Put("Same large.gba", large);
            Put("r/Second alone.chd", Disc("cd.chd").Plus(1));
            // The same game twice in the pile, under two names.
            Put("one/Boy.gb", gb); Put("two/Another boy.gb", gb); List<string> before = Tree(roms);
            // Game by game the plan tells how many files it has compared: eight games of nine files, for the sheet and the playlist only name the others.
            { List<int> told = new List<int>(); Look().Plan(Shelf.OfServer(Server), told.Add); Check("the files compared are counted as they are compared: " + string.Join(" ", told), told.Count == 8 && told.Last() == 9 && told.Zip(told.Skip(1), (a, b) => a < b).All(x => x)); }
            Plan plan = Organize(); List<string> came = Tree(roms).Except(before).ToList();
            Same("only what is new came", new[] { "gba/Large two.gba", "ps2/Second alone.chd" }, came.Where(p => !p.StartsWith("gb/"))); Check("and one of the two", came.Count(p => p.StartsWith("gb/")) == 1); Check("counted as such", plan.Have == 4 && plan.Twice == 1 && plan.NeedLook == 0);
        });

        Case("A game the server has with its update, and one it has only some of", delegate
        {
            Func<int, byte[]> title = tag => Text("PFS0").Concat(new byte[12]).Concat(Enumerable.Range(0, 4080).Select(i => (byte)(i * 5 + tag))).ToArray();
            There(roms, "switch/Game/Game.nsp", title(1)); There(roms, "switch/Game/update/U.nsp", title(2)); There(roms, "switch/Other/Other.nsp", title(5));
            Put("Mine [0100ABC000120000].nsp", title(1)); Put("Second/Second [0100ABC000340000].nsp", title(5)); Put("Second/Second [0100ABC000340800][v65536].nsp", title(6)); List<string> before = Tree(roms);
            Plan plan = Organize(); Same("nothing is added to what is there", before, Tree(roms)); Check("one is there, the other is said to be there in part", plan.Have == 1 && plan.Stays.Single().Reason == "Incomplete on server" && plan.NeedLook == 2);
        });

        Case("What is wrong with a file is said, and it stays", delegate
        {
            byte[] rar = Hex("526172211a0700").Concat(Bytes(500)).ToArray(), seven = Hex("377abcaf271c").Concat(Bytes(500)).ToArray();
            Put("Switch/packed.rar", rar); Put("Switch/packed too.zip", Zip("Game.xci", xci)); Put("GBA/fine.zip", Zip("Game.gba", gba)); Put("GBA/pair.zip", Zip("One.gba", gba.Plus(1), "Two.gba", gba.Plus(2))); Put("ARCADE/board.7z", seven);
            Put("PS1/Short.m3u", Text("Not there.chd\n")); Put("GBA/nothing.gba", new byte[0]); Put("PS3/Open.iso", Ps3(Text("SCE\u0000"))); Put("PS3/Shut.iso", Ps3(Hex("7c78de29")));
            Put("both/a.bin", Psx(1)); Put("both/b.nup", gba); Put("both/x.cue", Text("FILE \"a.bin\" BINARY\nFILE \"b.nup\" BINARY\n"));
            string held = Put("GBA/held.gba", gba.Plus(3)); Plan plan;
            using (new FileStream(held, FileMode.Open, FileAccess.ReadWrite, FileShare.None)) plan = Organize("Switch=switch", "ARCADE=arcade");
            foreach (string[] one in new[] { new[] { "packed.rar", "Extraction required" }, new[] { "packed too.zip", "Extraction required" }, new[] { "pair.zip", "Several games in one file" }, new[] { "Short.m3u", "Disc file missing" }, new[] { "nothing.gba", "Empty" }, new[] { "x.cue", "Files of different consoles" }, new[] { "held.gba", "File not readable" } })
                Check(one[0] + ": " + Why(plan, one[0]), Why(plan, one[0]) == one[1]);
            // A PlayStation 3 disc is a PlayStation 3 game, encrypted or not.
            Check("an encrypted PlayStation 3 disc is not left out: " + Why(plan, "Shut.iso"), Why(plan, "Shut.iso") == null);
            Same("the rest goes", new[] { "gba/fine.zip", "arcade/board.7z", "ps3/Open.iso", "ps3/Shut.iso" }, Tree(roms));
        });

        Case("A folder of the player's own gets the games as a library has them, and is made with the first game", delegate
        {
            string own = Path.Combine(home, "Sorted"), its = Path.Combine(own, "roms"); Directory.CreateDirectory(own); Put("x/New.gba", gba); Put("x/Boy.gb", gb);
            Shelf shelf = Shelf.OfServer(GamesFolder.Known(its, false), true); Plan plan = Look().Plan(shelf);
            Check("both go, and looking made nothing", plan.Go.Count == 2 && !Directory.Exists(its) && shelf.Ground == own); Check("copied", Copy(plan, shelf) == End.Done);
            Same("by console under roms", new[] { "roms/gb/Boy.gb", "roms/gba/New.gba" }, Tree(own));
            Shelf again = Shelf.OfServer(GamesFolder.Known(its, false), true); Plan second = Look().Plan(again); Check("the second time they are there already", second.Go.Count == 0 && second.Have == 2 && again.Ground == its);
            bool gone = false; try { Shelf.OfServer(GamesFolder.Known(Path.Combine(home, "no server", "roms"), false)); } catch (IOException) { gone = true; } Check("a server's folder that is gone is still not taken for a new one", gone);
        });

        Case("Files that are no games are not mentioned", delegate
        {
            Put("GBA/Game.gba", gba); Put("GBA/notes.txt", Text("a note")); foreach (string one in new[] { "cover.jpg", "Game.srm", "Game.sav", "tool.exe" }) Put("GBA/" + one, Bytes(512)); Put("GBA/bios/gba_bios.bin", gba.Plus(1)); Put("GBA/[BIOS] Console.bin", gba.Plus(2));
            Plan plan = Organize(); Same("one game goes", new[] { "gba/Game.gba" }, Tree(roms)); Check("and nothing needs a look", plan.NeedLook == 0);
        });

        Case("Every console of the app's own table has one folder, whatever it is called", delegate
        {
            // The table is read from the app's source, so that the two cannot part.
            string kotlin = File.ReadAllText(options[2]); List<string[]> consoles = System.Text.RegularExpressions.Regex.Matches(kotlin, "GameSystem\\((\"[^)]*)\\)").Cast<System.Text.RegularExpressions.Match>().Select(m => System.Text.RegularExpressions.Regex.Matches(m.Groups[1].Value, "\"([^\"]+)\"").Cast<System.Text.RegularExpressions.Match>().Select(q => q.Groups[1].Value).ToArray()).ToList();
            string table = kotlin.Substring(kotlin.IndexOf("val FOLDERS = mapOf(")); table = table.Substring(0, table.IndexOf("    )")); Dictionary<string, string> pocket = System.Text.RegularExpressions.Regex.Matches(table, "\"([^\"]+)\" to \"([^\"]+)\"").Cast<System.Text.RegularExpressions.Match>().ToDictionary(m => m.Groups[1].Value, m => m.Groups[2].Value);
            Check("the table was read", consoles.Count >= 35 && pocket.Count >= 10); List<string> wrong = new List<string>(); int n = 0; string[] own = { "famicom", "mame", "fbneo" };
            foreach (string[] one in consoles)
            {
                PixelRelayHelper.Console known = Consoles.OfFolder(one[0]); string common = pocket.ContainsKey(one[0]) ? pocket[one[0]] : one[0]; if (known == null) { wrong.Add(one[0] + " is not known"); continue; }
                if (known.OnServer != one[0]) wrong.Add(one[0] + " is made as " + known.OnServer); if (known.OnHandheld != common) wrong.Add(one[0] + " on a handheld as " + known.OnHandheld);
                foreach (string name in one.Where((x, i) => i != 1).Concat(new[] { common }).Distinct())
                {
                    if (Consoles.OfFolder(name) != known) { wrong.Add(name + " is not " + one[0]); continue; }
                    // A server that has a folder of this name alone: games go there, from the PC and over Wi-Fi, and no second one is made. Else a new one has the server's name.
                    string root = Path.Combine(home, "s" + ++n, "roms"); Directory.CreateDirectory(Path.Combine(root, name)); string to = own.Contains(name) ? one[0] : name; GamesFolder at = GamesFolder.Of(root);
                    string sorted = Path.GetFileName(Shelf.OfServer(at).FolderOf(known.Id)), sent = Path.GetFileName(at.Console(one[0], true)); if (sorted != to) wrong.Add(name + ": sorted into " + sorted); if (sent != to) wrong.Add(name + ": sent into " + sent);
                }
                string empty = Path.Combine(home, "e" + ++n, "roms"); Directory.CreateDirectory(empty); GamesFolder none = GamesFolder.Of(empty); foreach (string name in new[] { one[0], common }) if (Path.GetFileName(none.Console(name, true)) != one[0]) wrong.Add(name + " made as " + Path.GetFileName(none.Console(name, true)));
                if (Path.GetFileName(Shelf.OfServer(none).FolderOf(known.Id)) != one[0] || Directory.GetDirectories(empty).Length != 1) wrong.Add(one[0] + ": a second folder");
            }
            Check("each " + string.Join("; ", wrong), wrong.Count == 0);
            wrong = Consoles.All.Where(c => Consoles.OfFolder(c.OnServer) != c || Consoles.OfFolder(c.OnHandheld) != c || c.Names.Any(x => Consoles.OfFolder(x) != c)).Select(c => c.Id).ToList(); Check("and no name of this program's stands for two " + string.Join(", ", wrong), wrong.Count == 0);
            string both = Path.Combine(home, "both", "roms"); foreach (string name in new[] { "megadrive", "genesis" }) Directory.CreateDirectory(Path.Combine(both, name)); Check("of two folders the server's own name is first", Path.GetFileName(Shelf.OfServer(GamesFolder.Of(both)).FolderOf("genesis")) == "genesis" && Path.GetFileName(GamesFolder.Of(both).Console("megadrive", true)) == "megadrive");
        });

        Case("The server's other layout, with the games below the console", delegate
        {
            string other = Path.Combine(home, "second", "library"); Directory.CreateDirectory(Path.Combine(other, "megadrive", "roms")); There(other, "gba/roms/Old.gba", gba);
            Put("New.gba", gba); Put("Second.gba", gba.Plus(1)); Put("Drive.md", genesis); Put("Boy.gb", gb); GamesFolder at = GamesFolder.Of(other); Shelf shelf = Shelf.OfServer(at); Plan plan = Look().Plan(shelf); Copy(plan, shelf);
            Same("each is where that layout has it", new[] { "gba/roms/Old.gba", "gba/roms/Second.gba", "megadrive/roms/Drive.md", "gb/roms/Boy.gb" }, Tree(other)); Check("what is there is known there too", plan.Have == 1);
        });

        Case("Every folder that was chosen is looked through, and once", delegate
        {
            Put("PS1/One.gba", gba); Put("PS2/Two.gba", gba.Plus(3)); string why; List<string> all = new List<string>();
            foreach (string one in new[] { "PS1", "PS2", "ps1\\", "PS1" }) { all = Sorting.With(all, Path.Combine(pile, one), roms, out why); Check("taken without a word", why == null); }
            Check("two", all.Count == 2); Sorting it = Look(all.ToArray()); Check("each file once", it.Files == 2); all = Sorting.With(all, pile, roms, out why); Check("the folder above takes their place", all.Count == 1 && all[0] == pile);
            Check("the server's own games are not copied to it", Sorting.With(all, Path.Combine(roms, "gba"), roms, out why) == all && why != null && Sorting.With(all, roms, roms, out why) == all && why != null); Check("nor a whole Windows drive", Sorting.With(all, Environment.GetEnvironmentVariable("SystemDrive") + "\\", roms, out why) == all && why != null);
            There(roms, "gba/There.gba", gba.Plus(8)); it = Look(home); Check("the server's folder inside a chosen one is left out", it.Files == 2);
        });

        Case("Long paths, long names, and names in other letters", delegate
        {
            string deep = "deep/" + new string('n', 120) + "/" + new string('m', 110) + ".gba"; Put(deep, gba.Plus(3)); Put("\u30bc\u30eb\u30c0 & Pok\u00e9mon's 100% [!].gba", gba); Put(new string('x', 245) + ".gba", gba.Plus(4));
            Plan plan = Organize(); Same("they are copied", new[] { "gba/" + new string('m', 110) + ".gba", "gba/\u30bc\u30eb\u30c0 & Pok\u00e9mon's 100% [!].gba" }, Tree(roms)); Check("one that leaves no room for the name it is written under stays", plan.Stays.Single().Reason == "Name too long");
        });

        Case("What an earlier run left half is begun again", delegate
        {
            Put("a/One.gba", gba); There(roms, "gba/One.gba" + Names.Partial, gba.Take(100).ToArray()); There(roms, "psx/Set" + Names.Partial + "/one.bin", gba); Organize();
            Same("and nothing of it is left", new[] { "gba/One.gba" }, Tree(roms)); Check("the game is whole", File.ReadAllBytes(Path.Combine(roms, "gba", "One.gba")).SequenceEqual(gba)); Check("nor a folder of it", !Directory.Exists(Path.Combine(roms, "psx", "Set" + Names.Partial)));
        });

        Case("Stop leaves whole games and nothing half, and the rest goes on", delegate
        {
            for (int n = 0; n < 6; n++) Put("g" + n + ".gba", Large(3000000 + n)); Put("set/Long.m3u", Text("a.chd\nb.chd\n")); Put("set/a.chd", Disc("cd.chd")); Put("set/b.chd", Disc("cd.chd").Plus(1));
            Shelf shelf = Shelf.OfServer(Server); Plan plan = Look().Plan(shelf); int total = plan.Go.Count, seen = 0; bool half = false, wrong = false;
            for (int round = 0; round < 60 && plan.Go.Any(m => !m.Arrived); round++)
            {
                // Stopped at another moment each time.
                Copying run = new Copying(plan.Go, shelf); System.Threading.Thread stop = new System.Threading.Thread(delegate() { System.Threading.Thread.Sleep(2 + 3 * round); run.Stop(); }); stop.Start(); End end = run.Run(); stop.Join();
                if (end == End.Stopped) seen++; half |= Tree(roms).Any(p => p.Contains(Names.Partial)); wrong |= plan.Go.Any(m => m.Arrived != ThisPc.Itself.There(m.To));
            }
            Check("nothing half was ever left", !half); Check("a game is there exactly when it arrived whole", !wrong); Check("it was stopped and came to its end", seen > 0 && plan.Go.All(m => m.Arrived) && Tree(roms).Count == total + 2);
        });

        Case("A game that came up meanwhile is not replaced, and a failure is its own", delegate
        {
            Put("A.gba", gba); Put("B.gba", gba.Plus(1)); Put("C.gba", gba.Plus(2)); string gone = Put("D.gba", gba.Plus(4)); string longer = Put("E.gba", gba.Plus(5, 5)); Shelf shelf = Shelf.OfServer(Server); Plan plan = Look().Plan(shelf);
            There(roms, "gba/B.gba", Text("mine")); File.Delete(gone); File.WriteAllBytes(longer, gba.Plus(5, 5, 5)); End end = Copy(plan, shelf);
            Check("the run ends, with the others copied", end == End.Done && plan.Go.Count(m => m.Arrived) == 2); Check("the one that is there stays", File.ReadAllText(Path.Combine(roms, "gba", "B.gba")) == "mine" && plan.Go.First(m => m.Title == "B").Failed == "Name used by another game");
            Check("one that cannot be read, or has changed, is said", plan.Go.First(m => m.Title == "D").Failed == "Read error" && plan.Go.First(m => m.Title == "E").Failed == "Read error"); Same("nothing half is left", new[] { "gba/A.gba", "gba/B.gba", "gba/C.gba" }, Tree(roms));
        });

        // ---- a handheld by cable ----

        Case("A handheld's games come to the server", delegate
        {
            StandIn pocket = new StandIn("Pocket", Path.Combine(home, "pocket")); Places.Set(p => pocket); string sd = Path.Combine(home, "pocket", "SD card", "ROMs"), root = pocket.Root + "\\SD card\\ROMs";
            There(sd, "GBA/One.gba", gba); There(sd, "GBA/There.gba", gba.Plus(1)); There(sd, "GBA/Renamed.gba", gba.Plus(2, 2)); There(sd, "GBA/One.srm", Bytes(100)); There(sd, "ps/Disc.cue", Text("FILE \"Disc.bin\" BINARY\n")); There(sd, "ps/Disc.bin", Psx(1)); There(sd, "GBA/Wrong place.z64", n64);
            There(roms, "gba/There.gba", gba.Plus(1)); There(roms, "gba/Old.gba", gba.Plus(2, 2)); Dictionary<string, string> before = All(sd);
            Shelf shelf = Shelf.OfServer(Server); Plan plan = Look(root).Plan(shelf); End end = Copy(plan, shelf);
            Same("in the folders of what they are", new[] { "gba/There.gba", "gba/Old.gba", "gba/One.gba", "psx/Disc/Disc.cue", "psx/Disc/Disc.bin", "n64/Wrong place.z64" }, Tree(roms)); Check("two were there", plan.Have == 2 && end == End.Done); Check("the handheld is as it was", Same(before, All(sd)));
        });

        Case("A handheld that lets one file be open at a time: the same is found as in a folder of the PC", delegate
        {
            StandIn pocket = new StandIn("Pocket", Path.Combine(home, "pocket")); Places.Set(p => pocket); string sd = Path.Combine(home, "pocket", "ROMs"), root = pocket.Root + "\\ROMs";
            There(sd, "GBA/One.zip", Zip("One.gba", gba)); There(sd, "GBA/Two.zip", Zip("Two.gba", gba.Plus(1))); There(sd, "GBA/There.zip", Zip("There.gba", gba.Plus(2))); There(sd, "GBA/Twice.gba", gba.Plus(3)); There(sd, "more/Twice as well.gba", gba.Plus(3)); There(sd, "psx/a.chd", Disc("cd.chd")); There(sd, "psx/b.chd", Disc("cd.chd").Plus(1)); There(sd, "psx/Set.m3u", Text("a.chd\nb.chd\n")); There(sd, "psx/Disc.cue", Text("FILE \"Disc.bin\" BINARY\n")); There(sd, "psx/Disc.bin", Psx(1));
            There(roms, "gba/There.zip", Zip("There.gba", gba.Plus(2))); Func<Plan, string> said = p => string.Join(", ", p.Go.Select(m => m.Console + "/" + m.Title).OrderBy(m => m, StringComparer.Ordinal)) + " | " + p.Have + " | " + p.Asks.Count + " | " + string.Join(", ", p.Stays.Select(t => t.Name + " " + t.Reason));
            Shelf shelf = Shelf.OfServer(Server); Plan plan = Look(root).Plan(shelf); string pc = said(Look(sd).Plan(Shelf.OfServer(Server))); Check("the same games: " + said(plan), said(plan) == pc && plan.Go.Any(m => m.Title == "One") && plan.Have > 0 && plan.Stays.Count == 0); Check("they arrive whole", Copy(plan, shelf) == End.Done && File.ReadAllBytes(Path.Combine(roms, "gba", "One.zip")).SequenceEqual(File.ReadAllBytes(Path.Combine(sd, "GBA", "One.zip"))));
            There(sd, "GBA/Held.gba", gba.Plus(9)); pocket.Held = "Held.gba"; Check("one that something else holds is not called damaged", Look(root).Plan(Shelf.OfServer(Server)).Stays.Single().Reason == "File not readable");
        });

        Case("What a handheld does not let be read far is asked, not guessed", delegate
        {
            StandIn pocket = new StandIn("Pocket", Path.Combine(home, "pocket")) { OnlyOn = true }; Places.Set(p => pocket); string sd = Path.Combine(home, "pocket", "ROMs");
            There(sd, "gba/Plain.gba", gba); There(sd, "gba/Zipped.zip", Zip("Inside.gba", gba.Plus(1))); There(sd, "psx/Disc.bin", Psx(1)); There(sd, "arcade/board.zip", Zip("a.c1", Bytes(99))); There(sd, "psp/Far.iso", Bytes(12 << 20));
            Shelf shelf = Shelf.OfServer(Server); Plan plan = Look(pocket.Root + "\\ROMs").Plan(shelf); Same("what its first part tells goes", new[] { "Plain gba", "Zipped gba", "Disc psx" }, plan.Go.Select(m => m.Title + " " + m.Console));
            Same("the others are asked, with the folder's name suggested", new[] { "board.zip arcade", "Far.iso psp" }, plan.Asks.Select(a => string.Join(" ", a.Files) + " " + a.Suggested.Id)); Check("and all of it is copied whole", Copy(plan, shelf) == End.Done && plan.Go.All(m => m.Arrived));
            byte[] twelve = File.ReadAllBytes(Path.Combine(sd, "psp", "Far.iso")); using (Stream far = pocket.Read(pocket.Root + "\\ROMs\\psp\\Far.iso")) { byte[] some = new byte[9]; far.Position = 3 << 20; far.Read(some, 0, 9); Check("a near part is reached", some.SequenceEqual(twelve.Skip(3 << 20).Take(9))); far.Position = 5; far.Read(some, 0, 9); Check("and the start again", some.SequenceEqual(twelve.Skip(5).Take(9))); }
        });

        Case("The server's games go into the folders the handheld has", delegate
        {
            StandIn pocket = new StandIn("Pocket", Path.Combine(home, "pocket")); Places.Set(p => pocket); string sd = Path.Combine(home, "pocket", "ROMs");
            foreach (string one in new[] { "GBA", "Nintendo - Game Boy", "PS1", "Saves" }) Directory.CreateDirectory(Path.Combine(sd, one));
            There(roms, "gba/One.gba", gba); There(roms, "gba/There.gba", gba.Plus(1)); There(roms, "gba/Taken.gba", gba.Plus(2)); There(roms, "gba/cover.jpg", Bytes(9)); There(roms, "gb/Boy.gb", gb); There(roms, "psx/Set/a.chd", Disc("cd.chd")); There(roms, "psx/Set/sub/b.chd", Disc("cd.chd").Plus(1)); There(roms, "n64/None.z64", n64);
            There(sd, "GBA/There.gba", gba.Plus(1)); There(sd, "GBA/Taken.gba", gba.Plus(2, 2)); Shelf shelf = Shelf.OfHandheld(pocket.Root + "\\ROMs"); Dictionary<string, string> before = All(roms);
            Plan plan = FromServer.Plan(Server, shelf, delegate { }); End end = Copy(plan, shelf);
            Same("each keeps its folder's name", new[] { "GBA/One.gba", "GBA/There.gba", "GBA/Taken.gba", "Nintendo - Game Boy/Boy.gb", "PS1/Set/a.chd", "PS1/Set/sub/b.chd", "n64/None.z64" }, Tree(sd));
            Check("one is there, one name is taken", end == End.Done && plan.Have == 1 && plan.Stays.Count == 1 && plan.Stays[0].Reason == "Name used by another game"); Check("the server is as it was", Same(before, All(roms)));
        });

        Case("A console without a folder on the handheld gets one with its first game, and not before", delegate
        {
            StandIn pocket = new StandIn("Pocket", Path.Combine(home, "pocket")); Places.Set(p => pocket); string sd = Path.Combine(home, "pocket", "SD card", "Empty"), root = pocket.Root + "\\SD card\\Empty"; Directory.CreateDirectory(sd);
            foreach (PixelRelayHelper.Console one in Consoles.All) There(roms, one.OnServer + "/Game.zip", Zip("game", Bytes(100 + Array.IndexOf(Consoles.All, one)))); There(roms, "somethingelse/Thing.bin", Bytes(50)); Shelf shelf = Shelf.OfHandheld(root); Plan plan = FromServer.Plan(Server, shelf, delegate { });
            Check("every console of the server is offered", plan.Go.Count == Consoles.All.Length + 1); Check("nothing is made by looking", Directory.GetDirectories(sd).Length == 0); List<Move> two = plan.Go.Where(m => m.Console == "ngp" || m.Console == "dc").ToList(); End end = new Copying(two, shelf).Run();
            Same("only those that are copied have a folder, with the app's name for it", new[] { "ngp/Game.zip", "dreamcast/Game.zip" }, Tree(sd)); Check("and no other", Directory.GetDirectories(sd).Length == 2); new Copying(plan.Go, shelf).Run(); Same("each has the name the app would give it", Consoles.All.Select(c => c.OnHandheld).Concat(new[] { "somethingelse" }), Directory.GetDirectories(sd).Select(d => Path.GetFileName(d)));
            plan = FromServer.Plan(Server, Shelf.OfHandheld(root), delegate { }); Check("the next time they are found again", plan.Go.Count == 0 && plan.Have == Consoles.All.Length + 1); Check("a console's own folder that was chosen leads to the one above it", FromServer.GamesFolderOf(root + "\\GBA") == root && FromServer.GamesFolderOf(root) == root && FromServer.GamesFolderOf(pocket.Root + "\\GBA") == pocket.Root + "\\GBA" && FromServer.GamesFolderOf(pocket.Root + "\\SD card\\GBA") == pocket.Root + "\\SD card");
        });

        Case("The cable is pulled in the middle", delegate
        {
            StandIn pocket = new StandIn("Pocket", Path.Combine(home, "pocket")); Places.Set(p => pocket); string sd = Path.Combine(home, "pocket", "ROMs"); Directory.CreateDirectory(Path.Combine(sd, "gba"));
            for (int n = 0; n < 4; n++) There(roms, "gba/g" + n + ".gba", Large(500000 + n)); Shelf shelf = Shelf.OfHandheld(pocket.Root + "\\ROMs"); Plan plan = FromServer.Plan(Server, shelf, delegate { });
            // Each game counts twice: it is written, and read again.
            pocket.GoneAfter = 1300000; End end = Copy(plan, shelf); Check("the run says so, and no game failed", end == End.Gone && plan.Go.Count(m => m.Arrived) == 1 && plan.Go.All(m => m.Failed == null));
            Check("no game's name has half a file", Tree(sd).Count(p => !p.EndsWith(Names.Partial)) == 1); pocket.Gone = false; pocket.GoneAfter = long.MaxValue;
            Check("back again the rest goes, and what was half is gone", Copy(plan, shelf) == End.Done && plan.Go.All(m => m.Arrived) && Tree(sd).Count == 4 && !Tree(sd).Any(p => p.Contains(Names.Partial)));
            // The other way round.
            Directory.Delete(roms, true); Directory.CreateDirectory(roms); shelf = Shelf.OfServer(Server); plan = Look(pocket.Root + "\\ROMs").Plan(shelf); pocket.GoneAfter = 700000; Check("also on the way to the server", Copy(plan, shelf) == End.Gone && Tree(roms).Count == plan.Go.Count(m => m.Arrived) && !Tree(roms).Any(p => p.Contains(Names.Partial)));
        });

        Case("A copy that is not the same does not get its name, and a full handheld ends the run", delegate
        {
            StandIn pocket = new StandIn("Pocket", Path.Combine(home, "pocket")) { Wrong = true }; Places.Set(p => pocket); string sd = Path.Combine(home, "pocket", "ROMs"); Directory.CreateDirectory(Path.Combine(sd, "gba")); There(roms, "gba/One.gba", gba); There(roms, "gba/" + new string('\u30bc', 90) + ".gba", gba.Plus(1));
            Shelf shelf = Shelf.OfHandheld(pocket.Root + "\\ROMs"); Plan plan = FromServer.Plan(Server, shelf, delegate { }); Check("a name too long for the handheld stays", plan.Go.Count == 1 && plan.Stays.Count == 1 && plan.Stays[0].Reason == "Name too long");
            Check("said as failed", Copy(plan, shelf) == End.Done && plan.Go[0].Failed == "Copy error" && Tree(sd).Count == 0); Check("the console's folder may stay, empty", Directory.Exists(Path.Combine(sd, "gba"))); pocket.Wrong = false; pocket.Room = 1000; plan.Go[0].Failed = null; Check("no room", Copy(plan, shelf) == End.NoRoom && !Copying.Fits(shelf, 4096) && Tree(sd).Count == 0);
        });

        Case("A handheld and the server are compared once for both ways, and the numbers add up", delegate
        {
            StandIn pocket = new StandIn("Pocket", Path.Combine(home, "pocket")); Places.Set(p => pocket); string sd = Path.Combine(home, "pocket", "SD card", "ROMs"), root = pocket.Root + "\\SD card\\ROMs"; Func<string, byte[]> sheet = bin => Text("FILE \"" + bin + "\" BINARY\r\n  TRACK 01 MODE2/2352\r\n");
            // On both: the same name, another name, a disc beside its sheet and in a folder, one that only its folder tells, and one the handheld has twice.
            There(roms, "gba/Same.gba", gba); There(sd, "GBA/Same.gba", gba); There(roms, "gba/One name.gba", gba.Plus(1)); There(sd, "GBA/Another.gba", gba.Plus(1)); There(roms, "psx/Quest.bin", Psx(1)); There(roms, "psx/Quest.cue", sheet("Quest.bin")); There(sd, "PS1/Quest/Quest.bin", Psx(1)); There(sd, "PS1/Quest/Quest.cue", sheet("Quest.bin")); There(roms, "atari2600/Pit.bin", Bytes(4000)); There(sd, "atari2600/Pit.bin", Bytes(4000)); There(sd, "GBA/Again/Same.gba", gba);
            // On the handheld alone, one a disc of two files; on the server alone, one a disc of two files; and one that nothing tells.
            There(sd, "GBA/Own.gba", gba.Plus(2)); There(sd, "PS1/Mine.bin", Psx(2)); There(sd, "PS1/Mine.cue", sheet("Mine.bin")); There(roms, "gb/Boy.gb", gb); There(roms, "psx/Other.bin", Psx(3)); There(roms, "psx/Other.cue", sheet("Other.bin")); There(sd, "atari2600/Unknown.bin", Bytes(5000)); There(sd, "GBA/Own.sav", Bytes(9));
            Func<Comparing> look = () => Comparing.Of(root, Server, delegate { }, new Dictionary<string, bool>(), delegate { }); Comparing it = look(); Pair now = it.Now; Check("missing on the server 2, missing on the handheld 2, on both 4: " + now.Up + ", " + now.Down + ", " + now.Both, now.Up == 2 && now.Down == 2 && now.Both == 4); Same("the one that nothing tells is not included", new[] { "atari2600: Unknown.bin, Console unknown" }, now.Out.Select(s => s.Name + ": " + string.Join(" ", s.Files) + ", " + s.Reason));
            Dictionary<string, string> hand = All(sd); Check("up", new Copying(it.Up.Go, it.UpTo).Run() == End.Done && it.Now.Up == 0 && it.Now.Down == 2 && it.Now.Both == 6 && Same(hand, All(sd))); Pair again = look().Now; Check("a new look says the same", again.Up == 0 && again.Down == 2 && again.Both == 6);
            Check("down", new Copying(it.Down.Go, it.DownTo).Run() == End.Done && it.Now.Down == 0 && it.Now.Both == 8); again = look().Now; Check("then all is on both, whichever way it went: " + again.Up + ", " + again.Down + ", " + again.Both, again.Up == 0 && again.Down == 0 && again.Both == 8); Check("no save went anywhere", !Tree(roms).Any(p => p.EndsWith(".sav")));
        });

        Case("The games folder of a handheld is found, and one that has none gets it with its first game", delegate
        {
            string at = Path.Combine(home, "pocket"); StandIn pocket = new StandIn("Pocket", at) { Room = 203L << 30 }; Places.Set(p => pocket); Device it = new Device { Name = "Pocket", Root = pocket.Root }; Func<string> homes = () => string.Join(" / ", Comparing.Homes(it).Select(h => h.Name + (h.Found ? "" : " new"))); foreach (string one in new[] { "Internal/DCIM", "Internal/Android/data", "SD card/Music" }) Directory.CreateDirectory(Path.Combine(at, one));
            Check("an empty one offers its storages: " + homes(), homes() == "Internal new / SD card new"); There(roms, "gba/One.gba", gba); string root = Comparing.Homes(it)[1].Root; Comparing look = Comparing.Of(root, Server, delegate { }, new Dictionary<string, bool>(), delegate { }); Check("everything is missing there, and nothing is made by looking", look.Now.Up == 0 && look.Now.Down == 1 && look.Now.Both == 0 && !Directory.Exists(Path.Combine(at, "SD card", "ROMs")));
            Check("the first game brings the folder", new Copying(look.Down.Go, look.DownTo).Run() == End.Done && File.Exists(Path.Combine(at, "SD card", "ROMs", "gba", "One.gba"))); Check("and then it is found", homes() == "SD card \\ ROMs"); foreach (string one in new[] { "gb", "snes", "psx" }) Directory.CreateDirectory(Path.Combine(at, "Internal", "Emulation", "roms", one)); Check("also one folder further down, on the other storage: " + homes(), homes() == "Internal \\ Emulation \\ roms / SD card \\ ROMs");
        });

        Case("Thousands of files are told apart quickly", delegate
        {
            for (int n = 1; n <= 150; n++) { Put("Game Boy/Plain game " + n + ".gb", gb.Plus(n)); Put("ARCADE/board" + n + ".zip", Zip("a.c1", Bytes(90 + n))); Put("folder " + n + "/thing.bin", Bytes(3000 + n)); Put("notes/note " + n + ".txt", Text("a note")); if (n % 5 == 0) Put("mixed/Drive " + n + ".md", genesis.Plus(n)); }
            Put("GBA/There.gba", gba); There(roms, "gba/There.gba", gba); Put("Game Boy/again/Plain game 7.gb", gb.Plus(7)); Sorting it = Look(); Plan plan = it.Plan(Shelf.OfServer(Server));
            Check("every file is accounted for", it.Files == 632 && plan.Go.Count == 180 && plan.Have == 1 && plan.Twice == 1 && plan.NeedLook == 300 && plan.Asks.Count == 151);
            Same("and by console", new[] { "gb 150", "genesis 30" }, plan.Go.GroupBy(m => m.Console).Select(g => g.Key + " " + g.Count()));
        });

        System.Console.WriteLine(); System.Console.WriteLine(passed + " passed, " + failed + " failed");
        return failed;
    }
}
