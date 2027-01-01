// Tests for what setting up the server asks of the PC and what it makes of the answers, with a made-up machine in the place of this
// one: it answers as it is told, writes down what would have been done, and writes files below the test's own folder alone.
// The program's file with the real machine is not among those the tests are built from.
//   PcTests.exe <work folder> <folder of the program's source>     runs the tests; the exit code is the number that failed
using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Text.RegularExpressions;
using PixelRelayHelper;

sealed class MadeUpMachine : IMachine
{
    readonly string home; public readonly List<string> Did = new List<string>();
    public Facts Is; public Net Way = new Net { Address = "192.0.2.20", Name = "Home", Connection = 7 }; public Dictionary<string, Drive> Drives = new Dictionary<string, Drive>(); public Drive Any = new Drive { Free = 420L << 30 };
    public Action<string> OnDo = delegate { }; public Action OnFetch = delegate { }; public volatile bool Installer; public bool Desktop, Up, Opened, Window, Compose = true, Paused, Stays = true, Reboots = true, MayWrite0 = true, Works = true; public string System0 = "linux", Refuses = "", Winget, Other, Started; public int UpAfter = 1, OpensIn = 0;
    public Ran Wingets = new Ran(), Installs = new Ran(), Pull = new Ran(), Starts = new Ran(); public Answer Rights0 = Answer.Ok, Fetches = Answer.Ok; public int? Ends = 0x2000; public Action OnRights = delegate { }, OnStart = delegate { }, OnWait = delegate { };
    public List<string> Boxes = new List<string>(); public string Volumes = ""; public HashSet<int> Ports = new HashSet<int>(); public Dictionary<string, string> Pages = new Dictionary<string, string>(); public Firewall Wall = new Firewall(); public int Waited;
    public MadeUpMachine(string home) { this.home = home; Directory.CreateDirectory(home); Is = new Facts { Virtualizes = true, Allowed = true, Able = true, Features = true, Wsl = new Version(2, 6, 0), Started = 1000000000000, WindowsDrive = Path.Combine(home, "win"), OwnDrive = Path.Combine(home, "win") }; }
    public string RomM { get { return Path.Combine(home, "win", "RomM"); } }
    public string Short(string what) { return what.Replace(home, "~"); }
    public string All { get { return string.Join(" | ", Did.ToArray()); } }
    void Note(string what) { Did.Add(Short(what)); }
    void Mine(string path) { if (!(Path.GetFullPath(path) + "\\").StartsWith(home + "\\", StringComparison.OrdinalIgnoreCase)) throw new InvalidOperationException("outside of the test: " + path); }

    public Facts Facts() { return Is; } public Net Net() { return Way; } public Drive Drive(string path) { return Drives.Where(d => path.StartsWith(d.Key, StringComparison.OrdinalIgnoreCase)).Select(d => d.Value).FirstOrDefault() ?? Any; }
    public bool Locked; /// <summary>How long the Desktop takes to answer, as one on a network folder that is far away does.</summary>
    public int Slow = 0; public string DesktopFolder { get { return Path.Combine(home, "desk"); } } public string Link { get { string at = Path.Combine(DesktopFolder, "RomM.url"); return File.Exists(at) ? File.ReadAllText(at) : null; } }
    public string Own { get { return Path.Combine(home, "own"); } } public string Programs { get { return Path.Combine(home, "programs"); } }
    public bool Exists(string file) { return file.EndsWith("docker.exe") ? Desktop && file.StartsWith(Own) : File.Exists(file); }
    public string OnPath(string program) { return program == "winget.exe" ? Winget : program == "docker.exe" ? Other : null; }
    public bool Open(string program) { return program == "Docker Desktop Installer" ? Installer : Opened; } public bool Shows(string program) { return Opened && Window; } public ICollection<int> Taken() { return Ports; }
    public string Page(string address, int seconds) { string said; return Pages.TryGetValue(address, out said) ? said : null; }
    public Ran Ask(Tool tool, string program, string arguments, int seconds)
    {
        if (arguments == "desktop status") return new Ran { Said = Paused ? "Status  paused" : "Status  starting" }; if (!Up) return new Ran { Code = 1, Said = Refuses };
        if (arguments.StartsWith("version")) return new Ran { Said = System0 + "\n" }; if (arguments.StartsWith("ps -a")) return new Ran { Said = string.Join("\n", Boxes.ToArray()) + "\n" }; if (arguments.StartsWith("volume ls")) return new Ran { Said = Volumes }; if (arguments == "compose version") return new Ran { Code = Compose ? 0 : 1 };
        if (arguments.EndsWith("port romm 8080")) return new Ran { Said = "0.0.0.0:3456\n" }; if (arguments.StartsWith("logs")) return new Ran { Said = "the last line of RomM\n" }; if (arguments.StartsWith("info")) return new Ran { Said = "29.0" }; throw new InvalidOperationException("asked: " + arguments);
    }
    public string Startup { get { return Started; } } public Firewall Firewall() { return Wall; } public string Guard() { return null; } public void Wait(int ms) { Waited += ms; OnWait(); if (Opened && Stays && UpAfter > 0 && --UpAfter == 0) Up = true; }

    public Ran Do(Tool tool, string program, string arguments, int minutes)
    {
        Note(tool + " " + arguments); OnDo(tool + " " + arguments);
        if (tool == Tool.Winget) { if (Wingets.Good) Desktop = true; return Wingets; } if (tool == Tool.DockerInstaller) { if (Installs.Good) Desktop = true; return Installs; }
        if (arguments.StartsWith("desktop start")) { Opened = OpensIn >= 0; return new Ran(); } if (arguments.StartsWith("desktop engine")) { System0 = "linux"; return new Ran(); }
        if (arguments.Contains(" pull")) return Pull; if (arguments.Contains(" up -d") || arguments.EndsWith(" start")) { Ran said = Starts; if (said.Good && Works) OnStart(); return said; } throw new InvalidOperationException("done: " + arguments);
    }
    /// <summary>What the player answers, and what is done after a Yes: with the very words Windows would start the program with.</summary>
    public Action<string> OnAsk = delegate { }; public readonly List<int> Asks = new List<int>();
    public Asked WithRights(string words) { Match asked = Regex.Match(words, @" asked=(\d+)\z"); if (!asked.Success) throw new InvalidOperationException("no number: " + words); Asks.Add(int.Parse(asked.Groups[1].Value)); Note("rights: " + words.Remove(asked.Index)); OnAsk(words); if (Rights0 != Answer.Ok) return new Asked { Began = Rights0 }; return new Asked { Began = Answer.Ok, Ends = delegate { OnRights(); return Ends; } }; }
    public bool Show(string what) { Note("show " + what); return true; } public bool Restart() { Note("restart"); return Reboots; }
    public void Write(string file, string text) { Mine(file); if (Slow > 0 && file.StartsWith(DesktopFolder)) System.Threading.Thread.Sleep(Slow); if (Locked && file.StartsWith(DesktopFolder)) throw new UnauthorizedAccessException(); Directory.CreateDirectory(Path.GetDirectoryName(file)); File.WriteAllText(file, text); if (!file.StartsWith(Own) && !file.StartsWith(DesktopFolder)) Note("write " + file); } public void MakeFolder(string folder) { Mine(folder); Directory.CreateDirectory(folder); }
    public bool MayWrite(string folder) { return MayWrite0; } public Answer Fetch(string address, string file, string signedBy) { Note("fetch " + address + " signed by " + signedBy); OnFetch(); return Fetches; }
    public void StartWithWindows(string folder) { Note("with Windows: " + (folder ?? "no")); Started = folder == null ? null : "\"x.exe\" -Start -Root \"" + folder + "\""; } public void Append(string file, string line) { } public int Ended; public void EndOldSetup() { Ended++; } public int Wakes; public void Awake(bool on) { Wakes += on ? 1 : -1; }
}

sealed class MadeUpHands : IRightHands
{
    public readonly List<string> Did = new List<string>(); public readonly Dictionary<string, int> Ends = new Dictionary<string, int>(); public Action<string> OnDo = delegate { }; int Do(string what) { Did.Add(what); OnDo(what); int code; return Ends.TryGetValue(what, out code) ? code : 0; } public string All { get { return string.Join(" ", Did.ToArray()); } }
    public int Feature(string name) { return Do(name); } public int Wsl() { return Do("wsl"); } public int Rule(int port) { return Do("rule:" + port); } public int Private(int connection) { return Do("private:" + connection); } public int IntoBios() { return Do("bios"); }
}

static class PcTests
{
    static string work; static int passed, failed, cases; static MadeUpMachine m; static PcSetup pc; static Kept with; static readonly List<string> written = new List<string>();
    static void Check(string what, bool ok) { if (ok) passed++; else { failed++; System.Console.WriteLine("        " + (m == null ? "" : m.All)); } System.Console.WriteLine((ok ? "  ok    " : "  FAIL  ") + what); }
    static void New() { m = new MadeUpMachine(Path.Combine(work, (++cases).ToString())); pc = new PcSetup(m); with = new Kept { Folder = m.RomM, Agreed = true }; written.Clear(); }
    static void Case(string name, Action body) { System.Console.WriteLine(); System.Console.WriteLine(name); New(); try { body(); } catch (Exception error) { Check("ran to its end: " + error, false); } }
    /// <summary>The part with administrator rights, for a question that is wanted.</summary>
    static int Go(string words, IRightHands hands) { return Rights.Run((words + " " + Rights.For(7)).Split(new[] { ' ' }, StringSplitOptions.RemoveEmptyEntries), hands, n => n == 7); }
    static Answer Do(Work what) { return pc.Do(what, with, written.Add); }
    static void Put(string file, string text) { Directory.CreateDirectory(Path.GetDirectoryName(file)); File.WriteAllText(file, text); }
    const string Beat = "{\"SYSTEM\":{\"VERSION\":\"5.5.2\",\"SHOW_SETUP_WIZARD\":false}}", NoAccount = "{\"SYSTEM\":{\"VERSION\":\"5.5.2\",\"SHOW_SETUP_WIZARD\":true}}";
    static void Answers(int port, string what) { m.Pages["http://localhost:" + port + "/api/heartbeat"] = what; }
    /// <summary>A server as somebody makes one by hand: another project than container, and other names for its data.</summary>
    static string ByHand(string folder, string file, string port) { string at = Path.Combine(folder, file), text = "services:\n  db:\n    image: mariadb:11\n    container_name: base\n  romm:\n    image: \"rommapp/romm:5.4\"\n    container_name: games\n    ports:\n      - " + port + "\n"; Put(at, text); return text; }
    static string Box(string name, string image, string state, string file, string project) { return string.Join("\t", new[] { name, image, state, file, project }); }

    static int Main(string[] options)
    {
        work = Path.GetFullPath(options[0]); string source = options[1];

        Case("A test run can change nothing on this PC", delegate
        {
            Type[] all = typeof(PcSetup).Assembly.GetTypes(); Check("the real machine is not in it", all.Where(t => t.IsClass && typeof(IMachine).IsAssignableFrom(t)).SequenceEqual(new[] { typeof(MadeUpMachine) }) && all.Where(t => t.IsClass && typeof(IRightHands).IsAssignableFrom(t)).SequenceEqual(new[] { typeof(MadeUpHands) }));
            Func<string, string, bool> only = (pattern, files) => { string[] may = files.Split(' '); string[] has = Directory.GetFiles(source, "*.cs").Where(f => Regex.IsMatch(File.ReadAllText(f), pattern)).Select(Path.GetFileName).ToArray(); bool ok = has.Length > 0 && has.All(may.Contains); if (!ok) System.Console.WriteLine("        " + pattern + " is in " + string.Join(", ", has)); return ok; };
            Check("only its file has Windows' own tools", only(@"dism\.exe|netsh\.exe|shutdown\.exe|wsl\.exe", "Machine.cs")); Check("only it asks for administrator rights", only("\"runas\"|NetworkCategory\"\\]\\s*=|\\.Put\\(\\)", "Machine.cs")); Check("only it writes to the registry", only(@"CreateSubKey|DeleteValue|DeleteSubKey|\.SetValue\(", "Machine.cs"));
            Check("other files start nothing but the browser, and Docker's word on where a server is", only(@"Process\.Start|new Process\b", "Machine.cs Window.cs Library.cs")); Check("the program has no other way to it", only(@"new Machine\(", "Program.cs"));
            string real = File.ReadAllText(Path.Combine(source, "Machine.cs")); foreach (string name in new[] { "Do(Tool", "WithRights(", "Show(", "Restart(", "MakeFolder(", "Write(string", "StartWithWindows(", "EndOldSetup(", "Fetch(" }) { int at = real.IndexOf("public " + (name.StartsWith("Do") ? "Ran " : name.StartsWith("With") ? "Asked " : name.StartsWith("Show") || name.StartsWith("Restart") ? "bool " : name.StartsWith("Fetch") ? "Answer " : "void ") + name, real.IndexOf("class Machine")); Check("one that only looks refuses: " + name, at > 0 && Regex.IsMatch(real.Substring(at, 160), @"\)\s*\{\s*Changes\(\);")); }
            Check("the part with administrator rights is not asked for with a hidden window", !Regex.IsMatch(real, @"""runas""[^;]*\bHidden\b|\bHidden\b[^;]*""runas"""));
            string rights = File.ReadAllText(Path.Combine(source, "Rights.cs")); Check("the part with administrator rights reads and writes no file, starts nothing itself and asks nobody", !Regex.IsMatch(rights, @"\b(?:File|Directory|Stream\w*|Process|Registry\w*|Web\w*|Socket|Environment|Console)\b\s*[.(]"));
            bool refused = false; try { m.Write(@"C:\outside.txt", "x"); } catch (InvalidOperationException) { refused = true; } Check("the made-up one writes nowhere else", refused);
        });

        // ---- the part with administrator rights ----

        Case("The part with administrator rights knows five words, and does nothing at one it does not know", delegate
        {
            Func<string, Rights.Said?> run = words => { MadeUpHands h = new MadeUpHands(); int code = Go(words, h); if (h.Did.Count > 0) throw new InvalidOperationException("did " + h.All); return Rights.Read(code); };
            foreach (string bad in new[] { "", "feature", "Features", "features features", "rule=0", "rule=080", "rule=70000", "rule=8080,22", "rule=8080;x", "rule=", "rule=8080 rule=3000", "private=0", "private=-1", "private=x", "private=99999999999", "bios features", "features bios", "features rule=8080 x", "/x", "wsl --update", "rule=\u0661" }) Check("not understood: \"" + bad + "\"", run(bad) == Rights.Said.NotUnderstood);
            MadeUpHands all = new MadeUpHands(); int good = Go(Rights.Words(true, true, 8080, 7), all); Check("in its own order: " + all.All, all.All == "VirtualMachinePlatform Microsoft-Windows-Subsystem-Linux wsl rule:8080 private:7" && Rights.Read(good) == Rights.Said.Good); Check("only what is asked for", Rights.Words(false, false, 0, 0) == "" && Rights.Words(true, false, 0, 0) == "features" && Rights.Words(false, false, 3000, 0) == "rule=3000");
            all = new MadeUpHands(); Go("private=7 wsl features", all); Check("whatever order they come in", all.All == "VirtualMachinePlatform Microsoft-Windows-Subsystem-Linux wsl private:7"); all = new MadeUpHands(); Go(Rights.Bios, all); Check("into the BIOS alone", all.All == "bios");
        });

        Case("The part with administrator rights does nothing that is not wanted any more", delegate
        {
            Func<string, int, string> after = (words, left) => { MadeUpHands h = new MadeUpHands(); int code = Rights.Run(words.Split(' '), h, n => left-- > 0); return h.All + "/" + Rights.Read(code); }; string all = Rights.Words(true, true, 8080, 7) + " asked=5";
            Check("not at all", after(all, 0) == "/NotWanted" && after("bios asked=5", 0) == "/NotWanted"); Check("it looks before each thing it does: " + after(all, 1), after(all, 1) == "VirtualMachinePlatform/NotWanted" && after(all, 2) == "VirtualMachinePlatform Microsoft-Windows-Subsystem-Linux/NotWanted" && after(all, 3).EndsWith(" wsl/NotWanted") && after(all, 4).EndsWith(" rule:8080/NotWanted") && after(all, 5).EndsWith("private:7/Good"));
            foreach (string bad in new[] { "features", "bios", "features asked=0", "features asked=x", "features asked=5 asked=6", "asked=5", "features bios asked=5" }) Check("without a question it was started for it does nothing: " + bad, after(bad, 99) == "/NotUnderstood");
            Wanted one = new Wanted(), two = new Wanted(); Check("each question has a mark of its own", one.Number != two.Number && Wanted.Still(one.Number) && Wanted.Still(two.Number)); one.Dispose(); Check("one that was taken back", !Wanted.Still(one.Number) && Wanted.Still(two.Number)); two.Dispose(); one.Dispose(); Check("and one nobody asked", !Wanted.Still(two.Number) && !Wanted.Still(3));
            using (Wanted held = new Wanted()) using (System.Threading.EventWaitHandle other = System.Threading.EventWaitHandle.OpenExisting("Local\\PixelRelay-Helper-Wanted-" + held.Number, System.Security.AccessControl.EventWaitHandleRights.Synchronize)) { held.Dispose(); Check("a mark that another program keeps open does not keep the question", !Wanted.Still(held.Number)); }
            m.Is.Features = false; Do(Work.Permission); int asked = m.Asks.Last(); Check("the question is wanted while the program waits", Wanted.Still(asked)); pc.Wants = false; Check("taken back it is not", !Wanted.Still(asked)); Check("and no other is asked", Do(Work.Permission) == Answer.Failed && m.Asks.Count == 1); pc.Wants = true; Do(Work.Permission); Check("a new one has a new number, and the old one stays over", m.Asks.Last() != asked && Wanted.Still(m.Asks.Last()) && !Wanted.Still(asked));
            asked = m.Asks.Last(); Do(Work.Permission); Check("the next question ends the one before", !Wanted.Still(asked)); m.Ends = 0x2080; Check("a part that found itself not wanted is no success", Do(Work.Virtualization) == Answer.Failed);
        });

        Case("What the part with administrator rights came to is one number, and a crash is never taken for it", delegate
        {
            Func<string, int, string, Rights.Said?> run = (what, code, words) => { MadeUpHands h = new MadeUpHands(); h.Ends[what] = code; int said = Go(words, h); written.Add(h.All + " / " + Rights.Tool(said)); return Rights.Read(said); };
            Check("a restart is needed", run("VirtualMachinePlatform", 3010, "features wsl rule=8080") == Rights.Said.RestartNeeded && written.Last().StartsWith("VirtualMachinePlatform Microsoft-Windows-Subsystem-Linux wsl rule:8080")); Check("a feature fails: the layer on it is not tried, the network is", run("VirtualMachinePlatform", 87, "features wsl rule=8080") == Rights.Said.FeatureFailed && written.Last() == "VirtualMachinePlatform Microsoft-Windows-Subsystem-Linux rule:8080 / 87");
            Check("the Linux layer fails", run("wsl", 1, "features wsl") == Rights.Said.WslFailed); Check("the rule fails", run("rule:8080", 5, "rule=8080 private=7") == Rights.Said.RuleFailed && written.Last().Contains("private:7")); Check("the network fails", run("private:7", 5, "private=7") == Rights.Said.NetworkFailed); Check("the BIOS is not to be had", run("bios", 203, "bios") == Rights.Said.BiosFailed && written.Last().EndsWith("/ 203"));
            Check("numbers that are no result", new[] { 0, 1, -1, 3010, unchecked((int)0xE0434352), unchecked((int)0xC0000005), 0x40010004 }.All(c => Rights.Read(c) == null));
        });

        // ---- the shortcut on the Desktop ----

        Case("The shortcut to RomM is made once, and a shortcut of the player's own is left alone", delegate
        {
            const string mine = "[InternetShortcut]\r\nURL=http://nas.local:8080/\r\n", first = "[InternetShortcut]\r\nURL=http://localhost:8080\r\n"; string at = Path.Combine(m.DesktopFolder, "RomM.url"); Action again = delegate { pc = new PcSetup(m); pc.Shortcut("http://192.0.2.20:8080"); };
            Answers(8080, Beat); again(); Check("it leads to the server by this PC's own name for itself: " + m.Link, m.Link == first); Check("and is the only thing there", Directory.GetFiles(m.DesktopFolder).Length == 1);
            File.Move(at, Path.Combine(m.DesktopFolder, "My games.url")); again(); Check("given another name it is not made twice", m.Link == null);
            New(); Answers(8080, Beat); Put(Path.Combine(m.DesktopFolder, "RomM.url"), mine); again(); Check("one that leads elsewhere stays as it is", m.Link == mine); File.Delete(Path.Combine(m.DesktopFolder, "RomM.url")); again(); Check("once that is gone it is made", m.Link == first);
            New(); Answers(8080, Beat); Put(Path.Combine(m.DesktopFolder, "RomM.url"), "[InternetShortcut]\r\nURL=http://localhost:3000\r\n"); again(); Check("one of an earlier server on this PC leads to this one", m.Link == first);
            New(); again(); Check("where this PC's own name does not answer the address is kept as it is", m.Link == first.Replace("localhost", "192.0.2.20")); New(); m.Locked = true; Answers(8080, Beat); again(); Check("a Desktop that takes nothing stops nothing", m.Link == null); m.Locked = false; again(); Check("and it is made the next time", m.Link == first);
        });

        Case("A file is written beside its place first, and nothing stays there when it cannot take that place", delegate
        {
            string at = Path.Combine(m.DesktopFolder, "RomM.url"); Func<string, bool> write = text => { try { PixelRelayHelper.Files.Write(at, text); return true; } catch (IOException) { return false; } catch (UnauthorizedAccessException) { return false; } };
            Check("a new one", write("one") && File.ReadAllText(at) == "one" && Directory.GetFiles(m.DesktopFolder).Length == 1); Check("one that was there", write("two") && File.ReadAllText(at) == "two" && Directory.GetFiles(m.DesktopFolder).Length == 1);
            File.SetAttributes(at, FileAttributes.ReadOnly); bool written = write("three"); File.SetAttributes(at, FileAttributes.Normal); Check("one that may not be changed stays as it is, and is alone", !written && File.ReadAllText(at) == "two" && Directory.GetFiles(m.DesktopFolder).Length == 1);
            // Windows can fail to put the new file in its place after it has taken the old one away.
            Action<string, string> replaces = PixelRelayHelper.Files.Replaces; PixelRelayHelper.Files.Replaces = (beside, file) => { File.Delete(file); throw new IOException("the old one is gone, and the new one has its name beside it"); };
            try { written = write("four"); } finally { PixelRelayHelper.Files.Replaces = replaces; } Check("where the file itself went, what was written beside it stays: it is the only copy", !written && !File.Exists(at) && File.Exists(at + ".new") && File.ReadAllText(at + ".new") == "four");
        });

        Case("Whether handhelds are kept out of a server that is meant for them, by its settings file, the network and the firewall", delegate
        {
            Func<string, string> file = port => "services:\n  romm:\n    image: rommapp/romm:5.5.2\n    ports:\n      - \"" + port + "\"\n"; Net home = new Net { Address = "192.0.2.20", Name = "Home" }, cafe = new Net { Address = "192.0.2.20", Name = "Cafe", Public = true };
            Func<Rule[], Firewall> wall = rules => { Firewall one = new Firewall(); one.Rules.AddRange(rules); return one; }; Rule lets = new Rule { Ports = "8080", Allows = true, Networks = 2 };
            Check("a home network, and the firewall lets them in: not kept out", !PcSetup.KeepsHandheldsOut(file("8080:8080"), home, wall(new[] { lets })));
            Check("the firewall has no rule for them: kept out", PcSetup.KeepsHandheldsOut(file("8080:8080"), home, wall(new Rule[0])));
            Check("a public network, which the rule does not reach: kept out", PcSetup.KeepsHandheldsOut(file("8080:8080"), cafe, wall(new[] { lets })));
            Check("a server for this PC alone, by the player's choice: nobody is kept out of it", !PcSetup.KeepsHandheldsOut(file("127.0.0.1:8080:8080"), cafe, wall(new Rule[0])));
            Check("no network, or no settings file that says the port: nothing is said", !PcSetup.KeepsHandheldsOut(file("8080:8080"), null, wall(new Rule[0])) && !PcSetup.KeepsHandheldsOut(null, home, wall(new Rule[0])) && !PcSetup.KeepsHandheldsOut(file("${PORT}:8080"), home, wall(new Rule[0])));
        });

        // ---- the firewall ----

        Case("Who is let in, by the rules of Windows' firewall", delegate
        {
            Func<Rule[], int, bool, bool> lets = (rules, port, open) => new Firewall { Rules = rules.ToList() }.LetsIn("com.docker.backend.exe", port, open); Rule ours = new Rule { Ports = "8080", Allows = true, Networks = 2 }, dockers = new Rule { Program = @"C:\x\com.docker.backend.exe", Allows = true, Networks = 6 }, no = new Rule { Program = @"C:\x\COM.docker.backend.exe", Allows = false, Networks = 4 };
            Check("no rule: nobody", !lets(new Rule[0], 8080, false)); Check("ours lets in on a private network, at its port", lets(new[] { ours }, 8080, false) && !lets(new[] { ours }, 8080, true) && !lets(new[] { ours }, 3000, false)); Check("Docker's own on both", lets(new[] { dockers }, 8080, true) && lets(new[] { dockers }, 3000, false));
            Check("a rule that keeps out counts more", !lets(new[] { dockers, no, ours }, 8080, true) && lets(new[] { dockers, no, ours }, 8080, false)); Check("ports from and to", lets(new[] { new Rule { Ports = "80, 8000-8100", Allows = true } }, 8080, false) && !lets(new[] { new Rule { Ports = "80, 8000-8079", Allows = true } }, 8080, false)); Check("another program's rule, and one for no program and all ports, say nothing", !lets(new[] { new Rule { Program = @"C:\x\other.exe", Allows = true }, new Rule { Allows = true } }, 8080, false)); Check("a firewall that is off", new Firewall { Guards = 1 }.LetsIn("x.exe", 1, true));
        });

        Case("The helper itself is kept out by a rule of its own alone", delegate
        {
            const string me = @"C:\somewhere\PixelRelay-Helper.exe"; Func<int, Rule, bool> kept = (now, rule) => new Firewall { Now = now, Rules = { rule } }.KeepsOut(me);
            Check("somebody said no when Windows asked", kept(4, new Rule { Program = me.ToUpperInvariant(), Networks = 4 })); Check("no for another kind of network than this one", !kept(2, new Rule { Program = me, Networks = 4 })); Check("yes", !kept(2, new Rule { Program = me, Networks = 2, Allows = true })); Check("another copy of the program", !kept(2, new Rule { Program = @"D:\PixelRelay-Helper.exe" })); Check("nobody was asked yet", !new Firewall().KeepsOut(me)); Check("the rule about other traffic", !kept(2, new Rule { Program = me, Tcp = false }));
        });

        // ---- the server's file ----

        Case("The server's settings file", delegate
        {
            string at = Path.Combine(m.RomM, "a $home, \u30b2\u30fc\u30e0 & #1"), text = ServerFile.New(at, "pixelrelay-romm", 3000, "5.5.2", true); Put(Path.Combine(at, "docker-compose.yml"), text); ServerFile file = ServerFile.In(at);
            Check("a new one is ours, and says its port and name", file.IsOurs && file.IsRomM && file.Port == 3000 && !file.OnlyHere && file.Name == "pixelrelay-romm" && file.Folder == at); Check("a dollar sign in a path is written twice", text.Contains("a $$home, \u30b2\u30fc\u30e0 & #1/library:/romm/library\"") && !Regex.IsMatch(text, @"(?<!\$)\$(?!\$)")); string[] secrets = Regex.Matches(text, @"(?:PASSWD|PASSWORD|SECRET_KEY)=(\S+)").Cast<Match>().Select(x => x.Groups[1].Value).ToArray(); Check("made-up passwords, and the same one where both need it", secrets.Length == 4 && secrets.Distinct().Count() == 3 && secrets.All(x => x.Length >= 24 && Regex.IsMatch(x, "^[A-Za-z0-9]+$"))); Check("others with every server", !ServerFile.New(at, "x", 1, "5.5.2", true).Contains(secrets[0]));
            string here = file.For(false); Check("tied to this PC, in one line, and back", here.Contains("- \"127.0.0.1:3000:8080\"") && here.Split('\n').Zip(text.Split('\n'), (a, b) => a != b).Count(d => d) == 1 && new ServerFile { Text = here }.For(true) == text && new ServerFile { Text = here }.OnlyHere && new ServerFile { Text = here }.Port == 3000); Check("made for this PC alone from the start", new ServerFile { Text = ServerFile.New(at, "x", 80, "5.5.2", false) }.OnlyHere);
            foreach (string name in new[] { "compose.yaml", "compose.yml", "docker-compose.yaml", "docker-compose.yml" }) { string other = Path.Combine(m.RomM, "in " + name); ByHand(other, name, "\"8081:8080\""); ServerFile one = ServerFile.In(other); Check("by hand, in " + name, one != null && one.IsRomM && !one.IsOurs && one.Port == 8081 && one.Name == "games"); }
            foreach (string[] one in new[] { new[] { "8080:8080", "8080" }, new[] { "'127.0.0.1:81:8080'", "81" }, new[] { "\"${PORT}:8080\"", "0" }, new[] { "8443:8443", "0" }, new[] { "\"99999:8080\"", "0" } }) { ByHand(m.RomM, "compose.yml", one[0]); Check("the port in " + one[0] + ": " + one[1], ServerFile.In(m.RomM).Port.ToString() == one[1]); }
            Put(Path.Combine(m.RomM, "x", "compose.yml"), "services:\n  web:\n    image: other/rommapp/rommulus\n    # rommapp/romm:1\n"); Check("another program's is not RomM's", !ServerFile.In(Path.Combine(m.RomM, "x")).IsRomM); Check("none", ServerFile.In(Path.Combine(m.RomM, "nowhere")) == null);
        });

        Case("A new server is what was tried with RomM: its settings and its version are the files the trial reads", delegate
        {
            string server = Path.GetFullPath(Path.Combine(source, @"..\..")), version = File.ReadAllText(Path.Combine(server, "romm-version.txt")).Trim(), trial = File.ReadAllText(Path.Combine(server, "try-romm.py")), settings = File.ReadAllText(Path.Combine(source, "romm-settings.yml")).Replace("\r\n", "\n"); Func<string, string, string[]> named = (text, how) => Regex.Matches(text, how).Cast<Match>().Select(x => x.Groups[1].Value).Distinct().OrderBy(x => x, StringComparer.Ordinal).ToArray();
            Check("the version the program carries is the one in server/romm-version.txt: " + version, Regex.IsMatch(version, @"^\d+\.\d+\.\d+$") && PcSetup.DefaultVersion == version && ServerFile.New(m.RomM, "x", 8080, PcSetup.DefaultVersion, true).Contains("image: rommapp/romm:" + version + "\n"));
            Check("the trial reads the same settings, and no other", trial.Contains("server/windows/helper/romm-settings.yml") && !trial.Contains("Server-Setup")); Check("and fills in the same places", named(settings, @"\{([a-z]+)\}").SequenceEqual(new[] { "folder", "key", "name", "password", "port", "root", "version" }) && named(trial, "\"([a-z]+)\": (?:version|NAME|f\"|folder|secrets)").SequenceEqual(named(settings, @"\{([a-z]+)\}")));
            string made = ServerFile.New(m.RomM, "x", 8080, version, true); Check("nothing is left open in a new file", !Regex.IsMatch(made, @"\{[a-z]+\}") && made.EndsWith("retries: 5\n") && made.Split('\n').Length == settings.Split('\n').Length);
        });

        // ---- how the PC is found ----

        Case("Whether this PC can have a server", delegate
        {
            Func<Action<Facts>, string> look = change => { New(); change(m.Is); Standing s = pc.Look(); return s.Fit + (s.Why.Length > 0 ? ": " + s.Why : "") + (s.LittleMemory > 0 ? " little" : ""); };
            Check("this one", look(f => { }) == "Ok"); Check("32-bit", look(f => f.Is64 = false) == "CannotRun: 32-bit Windows \u00B7 64-bit required"); Check("Windows Server", look(f => f.IsServer = true).StartsWith("CannotRun: Windows Server")); foreach (int build in new[] { 19044, 22000, 22621 }) Check("too old: " + build, look(f => f.Build = build) == "WindowsTooOld"); foreach (int build in new[] { 19045, 22631, 26100 }) Check("new enough: " + build, look(f => f.Build = build) == "Ok");
            Check("ARM", look(f => f.IsArm = true) == "Ok"); Check("a PC sold with 8 GB says less, and is no PC with little", look(f => f.Memory = (long)(7.6 * (1L << 30))) == "Ok"); Check("6 GB", look(f => f.Memory = 6L << 30) == "Ok little"); Check("2 GB", look(f => f.Memory = 2L << 30).StartsWith("CannotRun: Memory: 2.0 GB"));
            Check("a processor that cannot is known only while nothing virtualizes", look(f => { f.Able = false; f.Allowed = false; }) == "Ok" && look(f => { f.Virtualizes = false; f.Able = false; f.Allowed = true; }).StartsWith("CannotRun: Processor") && look(f => { f.Virtualizes = false; f.Able = null; f.Allowed = null; }) == "Ok");
        });

        Case("What is on it already", delegate
        {
            Standing s = pc.Look(); Check("nothing", s.Server == null && !s.Docker && !s.Runs && s.Virtualization && !s.AsksForFeatures && s.AsksForNetwork && pc.Spot(null).Folder == m.RomM && pc.Spot(null).Is == SpotIs.New); Check("and looking did nothing", m.Did.Count == 0);
            ByHand(m.RomM, "docker-compose.yml", "8080:8080"); s = pc.Look(); Check("a server in the usual folder, that does not run", s.Server == m.RomM && !s.Runs && !s.Ours && pc.Spot(null).Is == SpotIs.Server); Answers(8080, Beat); s = pc.Look(); Check("one that runs, with an account", s.Runs && s.Account && s.Address == "192.0.2.20:8080" && s.Here == "localhost:8080"); Answers(8080, NoAccount); s = pc.Look(); Check("without one", s.Runs && !s.Account); Answers(8080, "<html>something else</html>"); Check("another program at its port is not RomM", !pc.Look().Runs);
            New(); string far = Path.Combine(m.RomM, "..", "far"); far = Path.GetFullPath(far); ByHand(far, "compose.yml", "3000:8080"); m.Desktop = m.Up = true; m.Boxes.Add(Box("games", "rommapp/romm:5.4", "running", Path.Combine(far, "compose.yml"), "mine")); m.Boxes.Add(Box("x", "other/romm-thing:1", "running", Path.Combine(m.RomM, "x.yml"), "x")); Check("one that Docker knows, elsewhere", pc.Look().Server == far);
            New(); ByHand(far = Path.Combine(m.RomM, "old one"), "compose.yml", "3000:8080"); m.Started = "wscript.exe \"x\" -Start -Root \"" + far + "\""; Check("one that starts with Windows since the setup program from before", pc.Look().Server == far); m.Started = "x -Root \"" + far + " gone\""; Check("one whose folder is gone is not there", pc.Look().Server == null);
            New(); m.Desktop = m.Up = true; m.Volumes = "a\npixelrelay-romm_mysql_data\n"; Check("the data of an earlier one", pc.Look().OldData); New(); m.Other = @"C:\podman\docker.exe"; s = pc.Look(); Check("another Docker", s.OtherDocker && !s.Docker); New(); m.Desktop = true; m.Other = @"C:\x\docker.exe"; Check("not beside Docker Desktop", !pc.Look().OtherDocker);
            New(); m.Is.Features = false; m.Is.IsAdministrator = false; s = pc.Look(); Check("features off, and no administrator", s.AsksForFeatures && s.AsksForAdministrator && !s.Virtualization); New(); m.Is.Wsl = new Version(2, 0, 9); Check("a Linux layer that is too old for Docker", pc.Look().AsksForFeatures);
        });

        Case("Handhelds that cannot reach it, and why", delegate
        {
            Put(Path.Combine(m.RomM, "docker-compose.yml"), ServerFile.New(m.RomM, "pixelrelay-romm", 8080, "5.5.2", true)); Answers(8080, Beat); Standing s = pc.Look(); Check("a private network, and no rule", s.KeptOut && s.PublicNetwork == null); m.Way.Public = true; m.Wall.Rules.Add(new Rule { Ports = "8080", Allows = true, Networks = 2 }); s = pc.Look(); Check("a public one, and our rule is for private ones", s.PublicNetwork == "Home" && !s.KeptOut);
            m.Wall.Rules.Add(new Rule { Program = @"C:\d\com.docker.backend.exe", Allows = true, Networks = 6 }); s = pc.Look(); Check("Docker's own rule lets them in", s.PublicNetwork == null && !s.KeptOut && !s.AsksForNetwork); m.Way.Address = "192.0.2.99"; Check("another address on another day", pc.Look().Address == "192.0.2.99:8080"); m.Way = null; Check("no network", pc.Look().Address == null); New(); Put(Path.Combine(m.RomM, "docker-compose.yml"), ServerFile.New(m.RomM, "pixelrelay-romm", 8080, "5.5.2", false)); Answers(8080, Beat); s = pc.Look(); Check("for this PC alone nothing is amiss", s.OnlyHere && !s.KeptOut && s.PublicNetwork == null);
        });

        Case("Where the server goes", delegate
        {
            string games = Path.Combine(m.RomM, "..", "Games"); games = Path.GetFullPath(games); Directory.CreateDirectory(games); Func<string, string> spot = folder => { Spot s = pc.Spot(folder); return s.Is + " " + s.Folder; };
            Check("a folder of its own inside the chosen one", spot(games) == "New " + Path.Combine(games, "RomM") && spot(games + "\\") == "New " + Path.Combine(games, "RomM")); Check("one that is called so already", spot(Path.Combine(games, "romm")) == "New " + Path.Combine(games, "romm")); ByHand(games, "compose.yaml", "8080:8080"); Check("unless a server is in it", spot(games) == "Server " + games);
            New(); games = Path.Combine(m.RomM, "Games"); ByHand(Path.Combine(games, "RomM"), "compose.yml", "8080:8080"); Check("or in that one", spot(games) == "Server " + Path.Combine(games, "RomM")); Put(Path.Combine(games, "RomM", "compose.yml"), "services: {}"); Check("another program's settings are there", spot(games).StartsWith("OtherProgram")); Check("another program beside it is no matter", spot(m.RomM) == "New " + m.RomM);
            Check("a network drive", spot(@"\\nas\share").StartsWith("Network") && With(new Drive { Type = DriveType.Network }) == SpotIs.Network); Check("a stick", With(new Drive { Type = DriveType.Removable, Format = "FAT32" }) == SpotIs.Removable); Check("FAT32", With(new Drive { Format = "FAT32" }) == SpotIs.OnlySmallFiles); Check("exFAT", With(new Drive { Format = "exFAT" }) == SpotIs.New); Check("a drive that is locked or gone", With(new Drive { Ready = false }) == SpotIs.NotThere); m.MayWrite0 = false; Check("no right to write", With(new Drive()) == SpotIs.NoRight); m.MayWrite0 = true; Check("no folder at all", pc.Spot("a:|b").Is == SpotIs.NotThere);
            string before = Environment.GetEnvironmentVariable("OneDrive"); try { Environment.SetEnvironmentVariable("OneDrive", Path.Combine(m.RomM, "Cloud")); Check("inside OneDrive", spot(Path.Combine(m.RomM, "Cloud", "x")).StartsWith("OneDrive") && spot(Path.Combine(m.RomM, "Cloudy")).StartsWith("New")); } finally { Environment.SetEnvironmentVariable("OneDrive", before); }
        });

        // ---- the parts of the work ----

        Case("Windows is asked once, and only for what is needed", delegate
        {
            m.Is.Features = false; m.Is.Wsl = null; Check("all of it at once", Do(Work.Permission) == Answer.Ok && m.All == "rights: features wsl rule=8080"); New(); Check("only the network", Do(Work.Permission) == Answer.Ok && m.All == "rights: rule=8080"); New(); with.Handhelds = false; Check("nothing, when handhelds are not to connect", Do(Work.Permission) == Answer.Ok && m.Did.Count == 0); New(); m.Wall.Rules.Add(new Rule { Ports = "8080", Allows = true, Networks = 2 }); Check("nothing, when the rule is there", Do(Work.Permission) == Answer.Ok && m.Did.Count == 0);
            New(); m.Ports.Add(8080); m.Wall.Rules.Add(new Rule { Ports = "8080", Allows = true, Networks = 2 }); Check("a rule for another port does not count", Do(Work.Permission) == Answer.Ok && m.All == "rights: rule=3000"); Check("the setup program from before does not open by itself any more", m.Ended == 1); New(); m.Rights0 = Answer.Refused; Check("the player says no", Do(Work.Permission) == Answer.Refused); New(); m.Is.MayNotAsk = true; Check("the PC's rules forbid it", Do(Work.Permission) == Answer.Forbidden && m.Did.Count == 0);
        });

        Case("Virtualization, and the restart that belongs to it", delegate
        {
            Action off = delegate { New(); m.Is.Features = false; m.Is.Wsl = null; m.Is.Virtualizes = false; m.OnRights = delegate { m.Is.Features = true; m.Is.Wsl = new Version(2, 6, 0); }; }; Func<Answer> both = delegate { Answer said = Do(Work.Permission); return said != Answer.Ok ? said : Do(Work.Virtualization); };
            Check("on already", Do(Work.Virtualization) == Answer.Ok && m.Did.Count == 0); off(); m.Ends = 0x2002; Check("turned on, it works after a restart", both() == Answer.Restart); Check("and that is known when the program is opened again", new PcSetup(m).Remembered.StartedThen == m.Is.Started);
            pc = new PcSetup(m); m.OnRights = delegate { }; with = pc.Remembered; Check("opened again without a restart, or after shutting down: the same", both() == Answer.Restart); m.Is.Started += TimeSpan.TicksPerHour; m.Is.Virtualizes = true; m.Ends = 0x2000; Check("after it, it is on", Do(Work.Virtualization) == Answer.Ok && with.StartedThen == 0);
            off(); m.Ends = 0x2002; both(); m.Is.Started += TimeSpan.TicksPerHour; Check("after a restart still nothing: another restart is not asked for", Do(Work.Virtualization) == Answer.NoVirtualization); off(); m.Ends = 0x2002; both(); m.Is.Started += TimeSpan.TicksPerSecond * 20; Check("a clock that was set right is no restart", Do(Work.Virtualization) == Answer.Restart);
            off(); m.OnRights = delegate { m.Is.Features = true; m.Is.Wsl = new Version(2, 6, 0); m.Is.Virtualizes = true; }; Check("no restart where none is needed", both() == Answer.Ok); New(); m.Is.Virtualizes = false; m.Is.Allowed = false; Check("off in the PC itself: that is said first, and Windows is not asked", both() == Answer.Bios && m.Did.Count == 0); New(); m.Is.Allowed = false; m.Is.Able = false; Check("where something virtualizes, Windows calls it off all the same", both() == Answer.Ok); New(); m.Is.Virtualizes = false; m.Is.Allowed = null; Check("not known: it goes on", both() == Answer.Restart);
            off(); m.OnRights = delegate { }; m.Ends = 0x2004 | 87 << 16; Check("Windows cannot turn it on", both() == Answer.Failed && written.Last().Contains("tool 87")); off(); m.Ends = null; Check("the part with rights was ended", both() == Answer.Failed); off(); m.Ends = 1; Check("or crashed", both() == Answer.Failed); off(); m.Ends = 0x2008; Check("the Linux layer did not come, without internet", both() == Answer.NoInternet); off(); m.Ends = 0x2008; m.Pages["https://github.com/"] = "x"; Check("and with it", both() == Answer.Failed); off(); m.Ends = 0x2012; Check("the rule alone went wrong: that stops nothing", both() == Answer.Restart);
        });

        Case("Docker is installed for this person, by winget or from its own page", delegate
        {
            m.Winget = "winget"; Check("by winget", Do(Work.Docker) == Answer.Ok && m.Did[0].StartsWith("Winget install --exact --id Docker.DockerDesktop") && m.Did[0].EndsWith("--override \"install --quiet --accept-license --user\"") && m.Did[1] == "Docker desktop start --detach" && m.Did.Count == 2);
            Check("the terms of winget's own source are not accepted for the player", !m.Did[0].Contains("--accept-source-agreements"));
            New(); with.Agreed = false; m.Winget = "winget"; Check("not without the yes to its terms", Do(Work.Docker) == Answer.Failed && m.Did.Count == 0); New(); Check("without winget, from docker.com, and only when Docker signed it", Do(Work.Docker) == Answer.Ok && m.Did[0] == "fetch https://desktop.docker.com/win/main/amd64/Docker%20Desktop%20Installer.exe signed by Docker Inc" && m.Did[1] == "DockerInstaller install --quiet --accept-license --user"); New(); m.Ports.Add(8080); Check("another person's Docker on this PC is not to be seen: this one gets its own", Do(Work.Docker) == Answer.Ok && m.Did.Any(d => d.StartsWith("DockerInstaller"))); New(); m.Is.IsArm = true; Do(Work.Docker); Check("the one for ARM", m.Did[0].Contains("/arm64/"));
            New(); m.Fetches = Answer.NoInternet; Check("no internet", Do(Work.Docker) == Answer.NoInternet && m.Did.Count == 1); New(); m.Fetches = Answer.Failed; Check("signed by somebody else: it is not run", Do(Work.Docker) == Answer.Failed && m.Did.Count == 1); New(); m.Winget = "winget"; m.Wingets = new Ran { Code = 5 }; Check("winget cannot: docker.com", Do(Work.Docker) == Answer.Ok && m.Did[1].StartsWith("fetch")); New(); m.Installs = new Ran { Code = 3010 }; Check("its installer wants a restart", Do(Work.Docker) == Answer.RestartForDocker); New(); m.Installs = new Ran { Code = 4 }; Check("its installer fails", Do(Work.Docker) == Answer.Failed);
            // What goes on is told by what is seen, and never by winget's words, which are in the language of the PC.
            List<Doing> way = new List<Doing>(); Action see = delegate { Doing now = pc.Doing; if (way.Count == 0 || way.Last() != now) way.Add(now); }; Action<string> does = said => { see(); if (said.StartsWith("Winget")) { System.Threading.Thread.Sleep(600); see(); m.Installer = true; for (int i = 0; i < 60 && pc.Doing != Doing.Installing; i++) System.Threading.Thread.Sleep(50); see(); m.Installer = false; System.Threading.Thread.Sleep(600); see(); } };
            New(); m.Winget = "winget"; m.OnDo = does; m.OnWait = see; Do(Work.Docker); Check("by winget it says when the installer itself is seen: " + string.Join(" ", way), way.SequenceEqual(new[] { Doing.Downloading, Doing.Installing, Doing.Starting }) && pc.Doing == Doing.Nothing); way.Clear();
            New(); m.OnDo = does; m.OnFetch = see; m.OnWait = see; Do(Work.Docker); Check("from docker.com as well: " + string.Join(" ", way), way.SequenceEqual(new[] { Doing.Downloading, Doing.Installing, Doing.Starting })); way.Clear(); New(); m.Desktop = true; m.OnDo = does; Do(Work.Docker); Check("one that is there is only started", way.SequenceEqual(new[] { Doing.Starting }));
            way.Clear(); New(); m.Desktop = m.Opened = m.Up = true; m.OnDo = said => see(); m.OnStart = delegate { Answers(8080, NoAccount); }; Do(Work.RomM); Check("RomM: " + string.Join(" ", way), way.SequenceEqual(new[] { Doing.Downloading, Doing.Starting }) && pc.Doing == Doing.Nothing);
            foreach (object[] one in new[] { new object[] { 0x8A15003A, Answer.Forbidden }, new object[] { 0x8A15010F, Answer.Forbidden }, new object[] { 0x8A150107, Answer.NoInternet }, new object[] { 0x8A150008, Answer.NoInternet }, new object[] { 0x8A150102, Answer.OtherInstallation }, new object[] { 0x8A150105, Answer.Full }, new object[] { 0x8A150109, Answer.RestartForDocker }, new object[] { 0x8A15010C, Answer.Refused } }) { New(); m.Winget = "winget"; m.Wingets = new Ran { Code = unchecked((int)(uint)one[0]) }; Check("winget says 0x" + ((uint)one[0]).ToString("X8") + ": " + one[1], Do(Work.Docker) == (Answer)one[1] && m.Did.Count == 1); }
        });

        Case("Docker is opened, and what it waits for is known", delegate
        {
            Func<Asking> asked = delegate { m.Stays = false; Asking last = Asking.Nothing; int n = 0; m.OnWait = delegate { if (pc.DockerAsks != Asking.Nothing) last = pc.DockerAsks; if (++n > 12) { m.Up = true; } }; return Do(Work.Docker) == Answer.Ok ? last : Asking.Nothing; }; Action there = delegate { New(); m.Desktop = true; }; string settings = Path.Combine("own", @"..\Roaming\Docker\settings-store.json");
            there(); m.Up = true; Check("running: nothing is done", Do(Work.Docker) == Answer.Ok && m.Did.Count == 0); there(); m.UpAfter = 5; Check("closed: it is opened, and waited for", Do(Work.Docker) == Answer.Ok && m.All == "Docker desktop start --detach"); there(); m.Opened = true; Check("open, but not ready: it is not opened again", Do(Work.Docker) == Answer.Ok && m.Did.Count == 0);
            there(); Check("its terms wait for a yes", asked() == Asking.Answer && pc.DockerAsks == Asking.Nothing); there(); m.Write(Path.Combine(m.Own, @"..\Roaming\Docker\settings-store.json"), "{\"LicenseTermsVersion\": 2}"); Check("agreed to: it only takes its time", asked() == Asking.Nothing);
            // Its sign-in, and whatever else it may ask: nobody says so but its window. No time is given to it for that, as it may be a slow start.
            Action agreed = delegate { there(); m.Window = true; m.Write(Path.Combine(m.Own, @"..\Roaming\Docker\settings-store.json"), "{\"LicenseTermsVersion\": 2}"); }; agreed(); Check("agreed to, and its window is open all the same: the player is told of it", asked() == Asking.Window && pc.DockerAsks == Asking.Nothing); agreed(); m.UpAfter = 5; int early = 0; m.OnWait = delegate { if (pc.DockerAsks != Asking.Nothing) early++; }; Check("not in its first moments", Do(Work.Docker) == Answer.Ok && early == 0); int waited0 = 0; agreed(); m.UpAfter = 0; m.OnWait = delegate { if (++waited0 > 400) m.Up = true; }; Check("as long as the player may be reading there, no time runs", Do(Work.Docker) == Answer.Ok && m.Waited > 1000000); agreed(); m.UpAfter = 0; waited0 = 0; m.OnWait = delegate { if (++waited0 == 30) m.Window = false; }; Check("its window closed and no answer: that has an end", Do(Work.Docker) == Answer.DockerSilent);
            there(); m.Paused = true; Check("paused", asked() == Asking.Start); there(); m.Write(Path.Combine(m.Own, @"..\Roaming\Docker\settings-store.json"), "{\"LicenseTermsVersion\": 2}"); m.Write(Path.Combine(m.Programs, @"..\ProgramData\DockerDesktop\registry.json"), "{\"allowedOrgs\":[\"x\"]}"); Check("an organization orders the sign-in", asked() == Asking.OrderedSignIn);
            there(); m.UpAfter = 0; m.Write(Path.Combine(m.Own, @"..\Roaming\Docker\settings-store.json"), "{\"LicenseTermsVersion\": 2}"); Check("it never comes: that has an end", Do(Work.Docker) == Answer.DockerSilent && m.Waited == 480000); there(); int waits = 0; m.UpAfter = 0; m.OnWait = delegate { if (++waits > 400) m.Up = true; }; Check("while the player is asked no time runs", Do(Work.Docker) == Answer.Ok && m.Waited > 1000000);
            there(); m.UpAfter = 0; waits = 0; m.OnWait = delegate { if (++waits == 3) m.Opened = false; }; Check("its window is closed by the player", Do(Work.Docker) == Answer.DockerClosed); there(); m.OpensIn = -1; Check("it does not open at all", Do(Work.Docker) == Answer.DockerClosed); there(); m.UpAfter = 0; m.Refuses = "permission denied while trying to connect"; Check("it belongs to somebody else", Do(Work.Docker) == Answer.DockerNoEntry);
            there(); m.Up = true; m.System0 = "windows"; Check("set to Windows programs, it is not switched without a word", Do(Work.Docker) == Answer.DockerForWindows && m.Did.Count == 0); Check("and is with one", pc.SwitchDocker() == Answer.Ok && Do(Work.Docker) == Answer.Ok && m.All == "Docker desktop engine use linux"); there(); m.Up = true; m.Compose = false; Check("too old", Do(Work.Docker) == Answer.DockerTooOld);
            New(); m.Other = "docker"; m.Up = true; with.OwnDocker = false; Check("the other Docker, when the player chose it", Do(Work.Docker) == Answer.Ok && m.Did.Count == 0); New(); m.Other = "docker"; m.Up = false; with.OwnDocker = true; Do(Work.Docker); Check("or Docker Desktop beside it", m.Did.Any(d => d.StartsWith("DockerInstaller")));
        });

        Case("A new server is made, and answers", delegate
        {
            m.Desktop = m.Up = true; m.OnStart = delegate { Answers(with.Port, NoAccount); }; Check("made", Do(Work.RomM) == Answer.Ok); Check("its folder, its file, fetched and then started: " + m.All, m.All == "write ~\\win\\RomM\\docker-compose.yml | write ~\\win\\RomM\\README.txt | Docker compose -p pixelrelay-romm -f \"~\\win\\RomM\\docker-compose.yml\" pull --quiet | Docker compose -p pixelrelay-romm -f \"~\\win\\RomM\\docker-compose.yml\" up -d"); Check("and it has no account yet", pc.HasAccount() == false && Directory.Exists(Path.Combine(m.RomM, "library", "roms")));
            string text = ServerFile.In(m.RomM).Text; Check("the version that was tested, here the one built in", text.Contains("rommapp/romm:" + PcSetup.DefaultVersion + "\n")); m.Did.Clear(); Check("done again nothing is written anew: the passwords stay", Do(Work.RomM) == Answer.Ok && ServerFile.In(m.RomM).Text == text && !m.All.Contains("write"));
            Action there = delegate { New(); m.Desktop = m.Up = true; m.OnStart = delegate { Answers(with.Port, NoAccount); }; }; there(); m.Pages["https://raw.githubusercontent.com/anakin06-labs/PixelRelay/main/server/romm-version.txt"] = "5.6.1\n"; Do(Work.RomM); Check("or the one the project names", ServerFile.In(m.RomM).Text.Contains("rommapp/romm:5.6.1")); there(); m.Pages["https://raw.githubusercontent.com/anakin06-labs/PixelRelay/main/server/romm-version.txt"] = "latest\"\n    privileged: true"; Do(Work.RomM); Check("and nothing else that stands there", ServerFile.In(m.RomM).Text.Contains("rommapp/romm:" + PcSetup.DefaultVersion + "\n") && !ServerFile.In(m.RomM).Text.Contains("privileged"));
            there(); m.Ports.UnionWith(new[] { 8080, 3000 }); Do(Work.RomM); Check("taken ports are passed over", ServerFile.In(m.RomM).Port == 80); there(); m.Ports.UnionWith(new[] { 8080, 3000, 80, 8081, 8082, 8083 }); Do(Work.RomM); Check("also all five", ServerFile.In(m.RomM).Port == 8084); there(); with.Handhelds = false; Do(Work.RomM); Check("tied to this PC when handhelds are not to connect", ServerFile.In(m.RomM).Text.Contains("- \"127.0.0.1:8080:8080\""));
            there(); int tries = 0; m.Starts = new Ran { Code = 1, Said = "Bind for 0.0.0.0:8080 failed: port is already allocated" }; m.OnWait = delegate { if (tries++ == 0) { m.Starts = new Ran(); Answers(3000, NoAccount); } }; Answer said = Do(Work.RomM); Check("a port that is taken in the last moment: it gets another", ServerFile.In(m.RomM).Port == 3000 && with.Port == 3000 && written.Any(l => l == "Port 8080 in use")); there(); m.Volumes = "pixelrelay-romm_mysql_data"; m.Boxes.Add(Box("pixelrelay-romm-2-db", "mariadb", "exited", "", "x")); Do(Work.RomM); Check("a name that no container and no data of an earlier server has", ServerFile.In(m.RomM).Name == "pixelrelay-romm-3");
        });

        Case("A server that is there is started and left as it is", delegate
        {
            m.Desktop = m.Up = true; string text = ByHand(m.RomM, "compose.yaml", "8080:8080"); m.Boxes.Add(Box("games", "rommapp/romm:5.4", "exited", Path.Combine(m.RomM, "compose.yaml"), "attic")); m.OnStart = delegate { Answers(8080, Beat); }; with.Handhelds = false; Check("by hand: its own project, started and not made anew", Do(Work.RomM) == Answer.Ok && m.All == "Docker compose -p attic -f \"~\\win\\RomM\\compose.yaml\" start"); Check("its file is as it was, also where handhelds are not to connect", File.ReadAllText(Path.Combine(m.RomM, "compose.yaml")) == text && Directory.GetFiles(m.RomM).Length == 1 && !Directory.Exists(Path.Combine(m.RomM, "library")));
            New(); m.Desktop = m.Up = true; Put(Path.Combine(m.RomM, "docker-compose.yml"), "# Written by PixelRelay Server Setup. x\n" + ByHand(m.RomM, "docker-compose.yml", "\"8080:8080\"")); m.Boxes.Add(Box("games", "rommapp/romm:5.4", "exited", Path.Combine(m.RomM, "docker-compose.yml"), "games")); m.OnStart = delegate { Answers(8080, Beat); }; with.Handhelds = false; Do(Work.RomM); Check("one of ours: its one line changes with the player's choice, and it is made anew for that", m.All.EndsWith("up -d") && ServerFile.In(m.RomM).OnlyHere && !m.All.Contains("pull"));
            New(); m.Desktop = m.Up = true; ByHand(m.RomM, "compose.yaml", "\"${PORT}:8080\""); m.Boxes.Add(Box("games", "rommapp/romm", "exited", Path.Combine(m.RomM, "compose.yaml"), "attic")); m.OnStart = delegate { Answers(3456, Beat); }; Check("where its file does not say the port, Docker does", Do(Work.RomM) == Answer.Ok && pc.HasAccount() == true);
        });

        Case("The server's folder went away, was moved, or has another name", delegate
        {
            m.Desktop = m.Up = true; m.OnStart = delegate { Answers(with.Port, NoAccount); }; Check("gone before the work began: it is made again", !Directory.Exists(m.RomM) && Do(Work.RomM) == Answer.Ok && Directory.Exists(Path.Combine(m.RomM, "assets"))); string was = m.RomM, now = Path.Combine(Path.GetDirectoryName(was), "Games $ server"), text = ServerFile.In(was).Text; Directory.Move(was, now);
            pc = new PcSetup(m); m.Did.Clear(); Check("not at its place: no server is found", pc.Look().Server == null); Check("pointed to, it is", pc.Spot(now).Is == SpotIs.Server && pc.Spot(now).Folder == now); with.Folder = now; Check("and started with its games", Do(Work.RomM) == Answer.Ok); string then = ServerFile.In(now).Text; Check("its file says where it is now, three times, and nothing else in it changed", Regex.Matches(then, @"Games \$\$ server/(library|assets|config):").Count == 3 && then.Replace("Games $$ server", "RomM") == text); Check("under its own name, with its own data", m.All.Contains("-p pixelrelay-romm -f \"~\\win\\Games $ server\\docker-compose.yml\" up -d"));
            Directory.CreateDirectory(was); m.Did.Clear(); ServerFile copy = ServerFile.In(now); Check("right as it is, it is left alone", copy.At(now) == null); Put(Path.Combine(was, "docker-compose.yml"), then); Directory.CreateDirectory(Path.Combine(was, "library")); Check("a file that was only copied, with the games still where it says, is left alone too", ServerFile.In(was).At(was) == null);
        });

        Case("A program that was installed after the helper was opened finds what lies beside it", delegate
        {
            // Docker's own words, as it said them when its folder was not in the PATH, and what it says to the same question when it is.
            string bin = Path.Combine(m.RomM, "Docker's own\\resources\\bin"), had = Environment.GetEnvironmentVariable("PATH"); Directory.CreateDirectory(bin); File.WriteAllText(Path.Combine(bin, "docker-credential-desktop.exe"), "");
            File.WriteAllText(Path.Combine(bin, "docker.cmd"), "@echo off\r\nwhere docker-credential-desktop.exe >nul 2>nul && (echo Error response from daemon: not found& exit /b 1)\r\necho error getting credentials - err: exec: \"docker-credential-desktop\": executable file not found in %%PATH%%, out: ``\r\nexit /b 1\r\n");
            Func<string> asks = delegate { using (System.Diagnostics.Process one = System.Diagnostics.Process.Start(Calls.Of(Path.Combine(bin, "docker.cmd"), "pull hello-world:no-such-tag"))) { string said = one.StandardOutput.ReadToEnd().Trim(); one.WaitForExit(); return said; } };
            try { Environment.SetEnvironmentVariable("PATH", Environment.SystemDirectory); string said = asks(); Check("with the PATH from before Docker was there: " + said, said == "Error response from daemon: not found"); Environment.SetEnvironmentVariable("PATH", null); Check("and with none at all", Calls.Of(Path.Combine(bin, "docker.cmd"), "").EnvironmentVariables["PATH"].StartsWith(bin + ";")); } finally { Environment.SetEnvironmentVariable("PATH", had); }
            Check("the PATH of the helper itself stays", Environment.GetEnvironmentVariable("PATH") == had); Check("a tool that is called by its name alone is called as before", Calls.Of("tool.exe", "").EnvironmentVariables["PATH"] == had);
        });

        Case("What Docker says when RomM does not come", delegate
        {
            Func<string, Answer> pulls = words => { New(); m.Desktop = m.Up = true; m.Pull = new Ran { Code = 1, Said = words }; return Do(Work.RomM); };
            Check("no internet", pulls("Error response from daemon: Get \"https://registry-1.docker.io/v2/\": dial tcp: lookup registry-1.docker.io: no such host") == Answer.NoInternet && pulls("net/http: TLS handshake timeout") == Answer.NoInternet && !m.All.Contains("up -d")); Check("a proxy or a filter in between", pulls("proxyconnect tcp: dial tcp 192.0.2.1:3128: connectex") == Answer.NoInternet && pulls("x509: certificate signed by unknown authority") == Answer.NoInternet && pulls("unexpected EOF") == Answer.NoInternet); Check("asked too often", pulls("toomanyrequests: You have reached your pull rate limit") == Answer.DownloadBusy); Check("full", pulls("write /var/lib/docker/tmp: no space left on device") == Answer.Full); Check("Docker went away", pulls("error during connect: open //./pipe/dockerDesktopLinuxEngine: The system cannot find the file") == Answer.DockerClosed && pulls("Cannot connect to the Docker daemon at npipe") == Answer.DockerClosed); Check("anything else, with its last lines", pulls("one\ntwo\nsomething new") == Answer.Failed && written.Last().EndsWith("something new"));
            written.Clear(); pulls("Image mariadb:latest Pulling\nImage rommapp/romm:5.5.2 Pulling\nerror getting credentials - err: exec: \"docker-credential-desktop\": executable file not found in %PATH%, out: ``\n"); Check("each line is written down for itself, the reason last", written.Last().StartsWith("error getting credentials") && written.Contains("Image mariadb:latest Pulling"));
            Action there = delegate { New(); m.Desktop = m.Up = true; m.Works = false; }; string file = Path.Combine(m.RomM, "docker-compose.yml"); there(); file = Path.Combine(m.RomM, "docker-compose.yml"); bool first = true; m.OnWait = delegate { if (first) m.Boxes.Add(Box("pixelrelay-romm", "rommapp/romm:5.5.2", "running", file, "pixelrelay-romm")); first = false; }; Check("it runs and does not answer yet", Do(Work.RomM) == Answer.RommSilent && m.Waited == 360000 && written.Last() == "the last line of RomM");
            there(); file = Path.Combine(m.RomM, "docker-compose.yml"); first = true; m.OnWait = delegate { if (first) m.Boxes.Add(Box("pixelrelay-romm", "rommapp/romm:5.5.2", "restarting", file, "pixelrelay-romm")); first = false; }; Check("it ends again and again", Do(Work.RomM) == Answer.Failed); there(); Answers(8080, "hello"); Check("another program answers there", Do(Work.RomM) != Answer.Ok); there(); m.OnWait = delegate { m.Up = false; }; Check("Docker is closed while it is waited for", Do(Work.RomM) == Answer.DockerClosed && m.Waited < 60000); Check("and then the account is not known", pc.HasAccount() == null);
        });

        Case("With Windows, and the network at the end", delegate
        {
            Check("it starts with Windows", Do(Work.Network) == Answer.Ok && m.All == "with Windows: ~\\win\\RomM"); with.StartWithWindows = false; Do(Work.Network); Check("or does not", m.Did.Last() == "with Windows: no"); m.Desktop = m.Up = true; m.OnStart = delegate { Answers(with.Port, NoAccount); }; Do(Work.RomM); m.Did.Clear();
            m.OnRights = delegate { m.Wall.Rules.Add(new Rule { Ports = "8080", Allows = true, Networks = 2 }); }; pc.Allow(with); Check("with the rule handhelds are let in, and no more is to be allowed", !pc.Look().KeptOut); m.OnRights = delegate { }; m.Did.Clear();
            m.Way.Public = true; Check("Allow asks for this network alone, and the rule", pc.Allow(with) == Answer.Ok && m.All == "rights: rule=8080 private=7"); m.Did.Clear(); m.Way.Public = false; pc.Allow(with); Check("a private one stays as it is", m.All == "rights: rule=8080"); m.Rights0 = Answer.Refused; Check("no", pc.Allow(with) == Answer.Refused); m.Rights0 = Answer.Ok; m.Ends = 0x2030; Check("it went wrong", pc.Allow(with) == Answer.Failed);
            string text = ServerFile.In(m.RomM).Text; New(); m.Desktop = true; Put(Path.Combine(m.RomM, "docker-compose.yml"), text); m.Boxes.Add(Box("pixelrelay-romm", "rommapp/romm:5.5.2", "exited", Path.Combine(m.RomM, "docker-compose.yml"), "pixelrelay-romm")); m.OnStart = delegate { Answers(8080, Beat); }; Check("when Windows starts it opens Docker and the server, and nothing else", pc.StartQuietly(m.RomM) == Answer.Ok && m.All == "Docker desktop start --detach | Docker compose -p pixelrelay-romm -f \"~\\win\\RomM\\docker-compose.yml\" start" && ServerFile.In(m.RomM).Text == text); New(); Check("where the server is gone it does nothing", pc.StartQuietly(m.RomM) == Answer.Failed && m.Did.Count == 0);
        });

        Case("What is opened, restarted and kept", delegate
        {
            pc.Look(); foreach (object[] one in new[] { new object[] { Thing.Terms, "show https://www.docker.com/legal/docker-subscription-service-agreement/" }, new object[] { Thing.Update, "show ms-settings:windowsupdate" }, new object[] { Thing.Log, "show ~\\own\\PixelRelay\\setup.log" } }) { pc.Open((Thing)one[0]); Check(one[0].ToString(), m.Did.Last() == (string)one[1]); } m.Desktop = true; pc.Open(Thing.Docker); Check("Docker's window", m.Did.Last() == "show ~\\own\\Programs\\DockerDesktop\\Docker Desktop.exe");
            string there = Path.Combine(m.RomM, "with a space"); Directory.CreateDirectory(there); m.Did.Clear(); Check("the server's folder is opened", pc.OpenFolder(there) && m.Did.Count == 1 && m.Did[0].EndsWith("with a space")); m.Did.Clear(); Check("one that is not there is not, and that is said", !pc.OpenFolder(there + " no more") && !pc.OpenFolder(null) && m.Did.Count == 0);
            m.Did.Clear(); Check("a restart", pc.Restart(false) == Answer.Ok && m.All == "restart"); m.Did.Clear(); Check("into the BIOS Windows asks first", pc.Restart(true) == Answer.Ok && m.All == "rights: bios"); m.Rights0 = Answer.Refused; Check("the player says no", pc.Restart(true) == Answer.Refused); m.Did.Clear(); m.Is.OpensBios = false; Check("where no restart leads into it, a plain one", pc.Restart(true) == Answer.Ok && m.All == "restart"); m.Reboots = false; Check("Windows does not", pc.Restart(false) == Answer.Failed);
            pc.Remembered = new Kept { Folder = "D:\\\u30b2\u30fc\u30e0", Handhelds = false, Agreed = true, Begun = true, Port = 3000, StartedThen = long.MaxValue / 3 }; Kept back = new PcSetup(m).Remembered; Check("what was chosen is known again", back.Folder == "D:\\\u30b2\u30fc\u30e0" && !back.Handhelds && back.StartWithWindows && back.Agreed && back.Begun && back.Port == 3000 && back.StartedThen == long.MaxValue / 3); Put(Path.Combine(m.Own, "PixelRelay", "setup.json"), "{half"); Check("a broken note counts as none", new PcSetup(m).Remembered == null);
        });

        Case("The whole way, from a PC with nothing to a server with an account, through the restart", delegate
        {
            m.Is.Features = false; m.Is.Wsl = null; m.Is.Virtualizes = false; m.Winget = "winget"; m.Ends = 0x2002; m.OnRights = delegate { m.Is.Features = true; m.Is.Wsl = new Version(2, 6, 0); }; m.OnStart = delegate { Answers(8080, NoAccount); m.Boxes.Add(Box("pixelrelay-romm", "rommapp/romm:5.5.2", "running", Path.Combine(m.RomM, "docker-compose.yml"), "pixelrelay-romm")); };
            Func<Func<bool>, bool> soon = so => { for (int i = 0; i < 600 && !so(); i++) System.Threading.Thread.Sleep(10); return so(); }; Setup setup = new Setup(pc) { Every = 20, Leaves0 = 100, Lingers = 0 }; Action begin = delegate { setup.Begin(); soon(() => setup.Here != At.Looking); };
            begin(); setup.Press("Next"); setup.Press("Accept Docker terms"); Check("asked before anything is done", setup.Here == At.Next && m.Did.Count == 0); setup.Press("Install"); Check("Windows is asked, and the restart comes before Docker", soon(() => setup.Here == At.Restart) && m.All == "rights: features wsl rule=8080"); setup.Press("Restart"); Check("asked for", soon(() => m.All.EndsWith("restart"))); Check("somebody holds it up: that is said", soon(() => setup.Show().Bits.Any(b => b.Kind == BitKind.Warn))); setup.Dispose();
            // The PC was restarted, and the program is opened again.
            m.Is.Started += TimeSpan.TicksPerHour; m.Is.Virtualizes = true; m.Did.Clear(); m.Wall.Rules.Add(new Rule { Ports = "8080", Allows = true, Networks = 2 }); setup = new Setup(pc = new PcSetup(m)) { Every = 20, Lingers = 0 }; begin(); Check("it goes on after one press, with Docker, and Windows is not asked again", soon(() => setup.Here == At.Account) && m.Did[0].StartsWith("Winget") && !m.All.Contains("rights"));
            Check("the server's page is opened", soon(() => m.Did.Contains("show http://localhost:8080"))); Answers(8080, Beat); Check("then it is ready, with its address", soon(() => setup.Here == At.Ready) && setup.Show().Bits.Any(b => b.Text == "192.0.2.20:8080")); setup.Dispose(); m.Did.Clear();
            setup = new Setup(pc = new PcSetup(m)) { Every = 20, Lingers = 0 }; begin(); Check("chosen once more it is ready at once, and nothing is done to show the address", setup.Here == At.Ready && m.Did.Count == 0); setup.Dispose();
        });

        System.Console.WriteLine(); System.Console.WriteLine(passed + " passed, " + failed + " failed");
        return failed;
    }

    static SpotIs With(Drive drive) { m.Any = drive; try { return pc.Spot(Path.Combine(m.RomM, "somewhere")).Is; } finally { m.Any = new Drive { Free = 420L << 30 }; } }
}
