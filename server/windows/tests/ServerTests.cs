// Tests for the server as one thing, wherever it runs: its address, its games folder and its name; what is remembered of a
// connected one; and that nobody waits for one that does not answer.
//   ServerTests.exe <work folder>     runs the tests; the exit code is the number that failed
using System;
using System.Diagnostics;
using System.IO;
using System.Linq;
using System.Threading;
using PixelRelayHelper;

static class ServerTests
{
    static string work, home; static int passed, failed, cases;
    static void Check(string what, bool ok) { if (ok) passed++; else failed++; System.Console.WriteLine((ok ? "  ok    " : "  FAIL  ") + what); }
    static void Case(string name, Action body) { System.Console.WriteLine(); System.Console.WriteLine(name); home = Path.Combine(work, (++cases).ToString()); Directory.CreateDirectory(home); try { body(); } catch (Exception error) { Check("ran to its end: " + error, false); } }

    static int Main(string[] options)
    {
        work = Path.GetFullPath(options[0]);

        Case("Whose a folder is stands in its path, and nothing is made up where it does not", delegate
        {
            Func<string, string> mapped = drive => drive == "Z:" ? @"\\DISKSTATION\romm" : null;
            foreach (string[] one in new[] { new[] { @"\\DISKSTATION\romm\library", "DISKSTATION" }, new[] { @"\\nas.local\romm", "nas" }, new[] { @"\\nas@SSL\DavWWWRoot\romm", "nas" }, new[] { @"\\?\UNC\NAS\romm", "NAS" }, new[] { @"Z:\library", "DISKSTATION" }, new[] { @"\\192.168.1.40\romm", null }, new[] { @"\\fe80--1.ipv6-literal.net\romm", null } })
            {
                Whose its = Whose.Of(one[0], mapped); Check(one[0] + " is of " + (one[1] ?? "somebody in the network"), !its.ThisPc && its.Name == one[1]);
            }
            foreach (string here in new[] { @"C:\RomM\library", @"D:\Games", @"\\localhost\romm", @"\\127.0.0.1\romm", @"\\" + Environment.MachineName + @"\romm", @"\\wsl.localhost\Ubuntu\romm" }) Check(here.Replace(Environment.MachineName, "(this PC)") + " is of this PC", Whose.Of(here, mapped).ThisPc);
        });

        Case("What a server is called", delegate
        {
            GamesFolder folder = GamesFolder.Known(@"\\DISKSTATION\romm\library\roms", false); Server nas = new Server("http://192.168.1.40:8080", folder, Whose.Of(folder.Root, null)), number = new Server("http://192.168.1.40:8080", folder, new Whose()), here = new Server("http://localhost:8080", GamesFolder.Known(@"C:\RomM\library\roms", false), new Whose { ThisPc = true });
            Check("by its device", nas.Called == "RomM on DISKSTATION" && nas.Short == "DISKSTATION"); Check("where the path has no name", number.Called == "RomM on network" && number.Short == "RomM"); Check("on this PC", here.Called == "RomM on this PC" && here.Short == "RomM"); Check("its library", nas.Library == @"\\DISKSTATION\romm\library"); Check("RomM's page for the scan", nas.Scan == "http://192.168.1.40:8080/scan" && new Server(null, folder, new Whose()).Scan == null);
        });

        Case("The settings file beside a library says the address of a server on this PC alone", delegate
        {
            string roms = Path.Combine(home, "RomM", "library", "roms"); Directory.CreateDirectory(roms); File.WriteAllText(Path.Combine(home, "RomM", "docker-compose.yml"), "services:\n  romm:\n    image: rommapp/romm:5.5.2\n    ports:\n      - \"8081:8080\"\n"); GamesFolder folder = GamesFolder.Of(roms);
            Check("here it does", Server.Of(folder, new Whose { ThisPc = true }).Address == "http://localhost:8081"); Check("over the network the same file would lead to this PC, where nothing is", Server.Of(folder, new Whose { Name = "NAS" }).Address == null);
        });

        Case("The connected server is remembered, and in a file of its own", delegate
        {
            string file = Path.Combine(home, "PixelRelay", "server.json"); Memory first = new Memory(file); Check("nothing to begin with", first.Server == null && !first.IsUsed); Server nas = new Server("http://192.168.1.40:8080", GamesFolder.Known(@"\\DISKSTATION\romm\library", true), new Whose { Name = "DISKSTATION" }); first.Server = nas; Check("once connected, it is the one games go to", first.IsUsed); first.IsUsed = false; Check("until the one on this PC was used", !new Memory(file).IsUsed && new Memory(file).Server != null); first.IsUsed = true;
            Memory next = new Memory(file); Check("opened again it is the same, without a look at it", next.Server != null && next.Server.Address == nas.Address && next.Server.Root == nas.Root && next.Server.Folder.Inside && next.Server.Name == "DISKSTATION" && !next.Server.Here && next.IsUsed); Check("the setup's own file is not touched", Directory.GetFiles(Path.GetDirectoryName(file)).Select(Path.GetFileName).SequenceEqual(new[] { "server.json" }));
            Check("nothing but the address and the folder is in it", !File.ReadAllText(file).ToLowerInvariant().Contains("password") && !File.ReadAllText(file).ToLowerInvariant().Contains("user")); File.WriteAllText(file, "{\"Address\":"); Check("a file that was cut off is none", new Memory(file).Server == null); Check("without a file nothing is kept, and nothing fails", new Memory(null).Server == null); Memory none = new Memory(null); none.Server = nas; Check("but for as long as the program is open", none.Server == nas);
        });

        Case("Whoever asks a server that does not answer goes on at once", delegate
        {
            ManualResetEvent answers = new ManualResetEvent(false); int asked = 0; Func<long> slow = delegate { Interlocked.Increment(ref asked); answers.WaitOne(); return 7; }; Beside beside = new Beside(); Stopwatch time = Stopwatch.StartNew(); bool none = true; for (int i = 0; i < 200; i++) none &= beside.Ask("room", slow, -1) == -1;
            Check("two hundred times in " + time.ElapsedMilliseconds + " ms", time.ElapsedMilliseconds < 1000 && none); Check("it was asked once", asked == 1); answers.Set(); for (int i = 0; i < 100 && beside.Ask("room", slow, -1) != 7; i++) Thread.Sleep(10); Check("and what it says in the end is known", beside.Ask("room", slow, -1) == 7);
            Check("what answers at once is known at once", beside.Ask("other", () => 5L, -1) == 5); Check("one that fails has no answer, and nothing fails with it", beside.Ask<long>("bad", delegate { throw new IOException("gone"); }, -1) == -1);
        });

        System.Console.WriteLine(); System.Console.WriteLine(passed + " passed, " + failed + " failed"); return failed;
    }
}
