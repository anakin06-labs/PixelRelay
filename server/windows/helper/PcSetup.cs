// Setting up the server on this PC: what is asked of Windows, Docker and RomM, what the answers mean, and what is done next. All of
// it reaches the PC through an IMachine. The real one is in Machine.cs; the tests have another, which does nothing.
//
// Everything here runs as the person who is signed in. What needs an administrator is in Rights.cs, and is asked for once.
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Globalization;
using System.IO;
using System.Linq;
using System.Net;
using System.Text.RegularExpressions;
using System.Threading;
using System.Web.Script.Serialization;

namespace PixelRelayHelper
{
    public enum Tool { Docker, Winget, DockerInstaller }

    /// <summary>What a tool ended with, and what it said.</summary>
    /// <summary>How a tool is called: without a window, and with what it says heard.</summary>
    public static class Calls
    {
        /// <summary>
        /// A program keeps the PATH it was started with. What was installed since is not in it, and Docker looks there for programs of its own that lie
        /// beside it. So every tool gets its own folder in front, whether it was there before or not.
        /// </summary>
        public static ProcessStartInfo Of(string program, string arguments)
        {
            ProcessStartInfo info = new ProcessStartInfo(program, arguments) { UseShellExecute = false, CreateNoWindow = true, RedirectStandardOutput = true, RedirectStandardError = true, RedirectStandardInput = true, WorkingDirectory = Environment.SystemDirectory, StandardOutputEncoding = new System.Text.UTF8Encoding(false), StandardErrorEncoding = new System.Text.UTF8Encoding(false) };
            info.EnvironmentVariables["WSL_UTF8"] = "1"; if (Path.IsPathRooted(program)) info.EnvironmentVariables["PATH"] = Path.GetDirectoryName(program) + ";" + info.EnvironmentVariables["PATH"]; return info;
        }
    }

    public sealed class Ran { public int Code; public string Said = ""; public bool OutOfTime; public bool Good { get { return Code == 0 && !OutOfTime; } } }

    /// <summary>What Windows says of this PC.</summary>
    public sealed class Facts
    {
        public bool Is64 = true, IsServer, IsArm; public int Build = 22631; public long Memory = 16L << 30;
        /// <summary>Something runs on virtualization right now. Where it does, Windows calls the PC's own setting off, whatever it is.</summary>
        public bool Virtualizes;
        /// <summary>The PC's own setting, and whether its processor can do it at all. Only to be believed while nothing virtualizes. Null where Windows does not say it.</summary>
        public bool? Allowed, Able;
        public bool Features; public Version Wsl;
        /// <summary>When Windows was last started anew, in ticks. Shutting down and turning on is no new start.</summary>
        public long Started;
        public bool OpensBios = true;
        /// <summary>Whether this person can say yes to Windows' question, and whether the PC's rules forbid asking.</summary>
        public bool IsAdministrator = true, MayNotAsk;
        /// <summary>The drive the person's own programs go to, with its colon, and that of Windows.</summary>
        public string OwnDrive = "C:", WindowsDrive = "C:";
    }

    /// <summary>The network that leads out of this PC.</summary>
    public sealed class Net { public string Address, Name; public int Connection; public bool Public; }

    public sealed class Drive { public DriveType Type = DriveType.Fixed; public string Format = "NTFS"; public bool Ready = true; public long Free = long.MaxValue; }

    /// <summary>The second part of the program, on its way: whether Windows let it begin, and what it ends with, or null.</summary>
    public sealed class Asked { public Answer Began; public Func<int?> Ends = () => null; }

    public interface IMachine
    {
        // ---- looking: nothing is changed by any of these ----
        Facts Facts();
        Net Net();
        Drive Drive(string path);
        bool Exists(string file);
        /// <summary>Where a program is that can be called by its name alone, or null.</summary>
        string OnPath(string program);
        /// <summary>The folder of this person's own programs and settings on this PC.</summary>
        string Own { get; }
        /// <summary>The Desktop of the person who is signed in, or nothing where there is none.</summary>
        string DesktopFolder { get; }
        string Programs { get; }
        /// <summary>Whether a program whose name begins so is open.</summary>
        bool Open(string program);
        /// <summary>Whether a program whose name begins so has a window that can be seen.</summary>
        bool Shows(string program);
        /// <summary>The ports that another program has or Windows keeps for itself.</summary>
        ICollection<int> Taken();
        /// <summary>What a page answers, or null.</summary>
        string Page(string address, int seconds);
        /// <summary>Asks a tool something. It changes nothing.</summary>
        Ran Ask(Tool tool, string program, string arguments, int seconds);
        /// <summary>What starts with Windows for this person under our name, or null.</summary>
        string Startup { get; }
        /// <summary>The rules in Windows' firewall, and which kinds of network it guards now.</summary>
        Firewall Firewall();
        string Guard();
        void Wait(int milliseconds);
        /// <summary>The PC does not go to sleep while the thread that says so is at work.</summary>
        void Awake(bool on);

        // ---- doing ----
        /// <summary>With 0 minutes it is waited for without an end: an installation is never broken off.</summary>
        Ran Do(Tool tool, string program, string arguments, int minutes);
        Asked WithRights(string words);
        bool Show(string what);
        bool Restart();
        void Write(string file, string text);
        void MakeFolder(string folder);
        bool MayWrite(string folder);
        /// <summary>Fetches a program and keeps it only when it is signed by whom it should be.</summary>
        Answer Fetch(string address, string file, string signedBy);
        void StartWithWindows(string folder);
        void Append(string file, string line);
        /// <summary>The setup program from before would open by itself after a restart: that is taken back.</summary>
        void EndOldSetup();
    }

    public sealed class PcSetup : ISetupPc
    {
        /// <summary>The version of RomM that was tested when this program was built.</summary>
        internal static readonly string DefaultVersion = ServerFile.Carried("romm-version.txt").Trim();
        const string Versions = "https://raw.githubusercontent.com/anakin06-labs/PixelRelay/main/server/romm-version.txt", Usual = "pixelrelay-romm";
        /// <summary>The app looks for a server at these by itself.</summary>
        static readonly int[] Ports = { 8080, 3000, 80, 8081, 8082 };
        /// <summary>The oldest Windows 10 and 11 that Docker takes. When Docker takes less, its own installer says so.</summary>
        const int Ten = 19045, Eleven = 22000, ElevenNow = 22631;
        static readonly Version WslNeeded = new Version(2, 1, 5);

        readonly IMachine m; readonly string kept, log, ways; Asked asked; string docker; bool isDesktop; volatile Asking asks; volatile Doing doing; readonly object asking = new object(); Wanted mark; bool wanted = true; ServerFile server; int port, theirs;
        public PcSetup(IMachine machine) { m = machine; kept = Path.Combine(m.Own, "PixelRelay", "setup.json"); log = Path.Combine(m.Own, "PixelRelay", "setup.log"); ways = Path.Combine(m.Own, "PixelRelay", "shortcut.txt"); }

        // ---- what is there ----

        /// <summary>Docker Desktop, in either of its two places; or, when the player said so, the Docker that is there.</summary>
        void FindDocker(bool other)
        {
            docker = new[] { Path.Combine(m.Own, @"Programs\DockerDesktop\resources\bin\docker.exe"), Path.Combine(m.Programs, @"Docker\Docker\resources\bin\docker.exe") }.FirstOrDefault(m.Exists); isDesktop = docker != null;
            if (docker == null && other) docker = m.OnPath("docker.exe");
        }
        string Desktop { get { string at = docker; for (int i = 0; i < 3; i++) at = Path.GetDirectoryName(at); return Path.Combine(at, "Docker Desktop.exe"); } }
        Ran AskDocker(string what, int seconds = 15) { return docker == null ? new Ran { Code = -1 } : m.Ask(Tool.Docker, docker, what, seconds); }
        bool DockerRuns(out string system) { Ran said = AskDocker("version --format \"{{.Server.Os}}\""); system = said.Said.Trim(); return said.Good && Regex.IsMatch(system, @"\A[a-z]+\z"); }

        /// <summary>One container as Docker names it: its name, its picture, whether it runs, and the settings file and project it is from.</summary>
        sealed class Box { public string Name, Image, State, File, Project; }
        List<Box> Boxes()
        {
            Ran said = AskDocker("ps -a --format \"{{.Names}}\\t{{.Image}}\\t{{.State}}\\t{{.Label \\\"com.docker.compose.project.config_files\\\"}}\\t{{.Label \\\"com.docker.compose.project\\\"}}\""); if (!said.Good) return new List<Box>();
            return said.Said.Split('\n').Select(l => l.TrimEnd('\r').Split('\t')).Where(p => p.Length == 5).Select(p => new Box { Name = p[0], Image = p[1], State = p[2], File = p[3], Project = p[4] }).ToList();
        }
        static bool IsRomM(string image) { return Regex.IsMatch(image, @"(?:^|/)rommapp/romm(?::|@|$)"); }

        /// <summary>The server's settings file: of the folder that was chosen before, of what starts with Windows, of the usual folder, or of what Docker has.</summary>
        ServerFile FindServer(Kept with, List<Box> boxes)
        {
            Match run = Regex.Match(m.Startup ?? "", "-Root \"([^\"]+)\"");
            foreach (string folder in new[] { with == null ? null : with.Folder, run.Success ? run.Groups[1].Value : null, m.Facts().WindowsDrive + "\\RomM" }.Concat(boxes.Where(b => IsRomM(b.Image) && b.File.Length > 0).Select(b => Path.GetDirectoryName(b.File.Split(',')[0]))))
            {
                if (string.IsNullOrEmpty(folder)) continue; ServerFile one = ServerFile.In(folder); if (one != null && one.IsRomM) return one;
            }
            return null;
        }

        int PortOf(ServerFile of)
        {
            if (of.Port > 0) return of.Port; Ran said = AskDocker("compose -f \"" + of.Path + "\" port romm 8080"); Match m0 = Regex.Match(said.Said.Trim(), @":(\d{1,5})\s*$"); return said.Good && m0.Success ? int.Parse(m0.Groups[1].Value) : 0;
        }

        bool? Heard(int at) { string version; return Heard(at, out version); }
        /// <summary>What RomM says of itself at a port: null when it is not RomM, else whether it has an account. And its version.</summary>
        bool? Heard(int at, out string version)
        {
            version = ""; if (at <= 0) return null; string said = m.Page("http://localhost:" + at + "/api/heartbeat", 5); if (said == null || !Regex.IsMatch(said, "\"VERSION\"\\s*:")) return null;
            version = Regex.Match(said, "\"VERSION\"\\s*:\\s*\"([^\"]*)\"").Groups[1].Value; Match wizard = Regex.Match(said, "\"SHOW_SETUP_WIZARD\"\\s*:\\s*(true|false)"); return !wizard.Success || wizard.Groups[1].Value == "false";
        }

        public Standing Look(string folder = null)
        {
            Facts f = m.Facts(); Kept with = folder == null ? Remembered : new Kept { Folder = folder }; FindDocker(true); string other = isDesktop ? null : m.OnPath("docker.exe"), system; bool runs = DockerRuns(out system); List<Box> boxes = runs ? Boxes() : new List<Box>();
            server = FindServer(with, boxes); port = theirs = server == null ? 0 : PortOf(server); string version; bool? account = Heard(port, out version); bool ready = f.Virtualizes && f.Features && WslReady(f), here = server != null && server.OnlyHere; Net net = m.Net(); Firewall wall = m.Firewall();
            Standing s = new Standing { Virtualization = ready, Docker = isDesktop, OtherDocker = other != null, Closed = docker != null && !runs, Server = server == null ? null : server.Folder, Ours = server == null || server.IsOurs, OnlyHere = here, Runs = account != null, Account = account == true, TooOld = Connect.IsOld(version) ? version : null, OpensBios = f.OpensBios, AsksForFeatures = !f.Features || !WslReady(f), AsksForAdministrator = !f.IsAdministrator };
            Match starts = Regex.Match(m.Startup ?? "", "-Root \"([^\"]+)\""); if (server != null) s.WithWindows = starts.Success && starts.Groups[1].Value.TrimEnd('\\').Equals(server.Folder.TrimEnd('\\'), StringComparison.OrdinalIgnoreCase) ? true : server.IsOurs ? false : (bool?)null;
            s.AsksForNetwork = !wall.LetsIn(DockersOwn, port > 0 ? port : Ports[0], false);
            // Also a server Docker has whose file is no longer where Docker knows it.
            s.OldData = server == null && runs && (boxes.Any(b => IsRomM(b.Image)) || AskDocker("volume ls --format \"{{.Name}}\"").Said.Split('\n').Any(v => v.Trim() == Usual + "_mysql_data"));
            s.Here = "localhost:" + (port > 0 ? port : Ports[0]); s.Address = net == null || port <= 0 ? null : net.Address + ":" + port;
            if (account != null && !here && net != null && !wall.LetsIn(DockersOwn, port, net.Public)) { if (net.Public) s.PublicNetwork = net.Name; else s.KeptOut = true; } s.Guard = m.Guard(); s.OrderedSignIn = SignInOrdered; Fits(f, s); return s;
        }
        const string DockersOwn = "com.docker.backend.exe";
        /// <summary>
        /// Whether handhelds are kept out of a server on this PC that is meant for them: its settings file opens its port to other devices, and the
        /// network is a public one or Windows' firewall lets nobody in. It is what makes "Set up server" say "Handheld access blocked". Only looked at.
        /// </summary>
        public static bool KeepsHandheldsOut(string settings, Net net, Firewall wall)
        {
            if (settings == null || net == null || wall == null) return false; ServerFile server = new ServerFile { Path = "docker-compose.yml", Text = settings };
            return server.Port > 0 && !server.OnlyHere && !wall.LetsIn(DockersOwn, server.Port, net.Public);
        }
        static bool WslReady(Facts f) { return f.Wsl != null && f.Wsl >= WslNeeded; }

        static void Fits(Facts f, Standing s)
        {
            // Seven and a half: a part of the memory is Windows' own before it counts.
            const long most = 7L << 30, least = 3L << 30; if (f.Memory < most) s.LittleMemory = f.Memory;
            string why = !f.Is64 ? "32-bit Windows \u00B7 64-bit required" : f.IsServer ? "Windows Server \u00B7 Not supported by Docker Desktop" : f.Memory < least ? "Memory: " + Words.Size(f.Memory) + " \u00B7 Not sufficient" : !f.Virtualizes && f.Allowed == true && f.Able == false ? "Processor \u00B7 Virtualization not supported" : null;
            if (why != null) { s.Fit = Answer.CannotRun; s.Why = why; } else if (f.Build < Ten || (f.Build >= Eleven && f.Build < ElevenNow)) s.Fit = Answer.WindowsTooOld;
        }

        // ---- the folder ----

        public Spot Spot(string chosen)
        {
            Facts f = m.Facts(); bool first = chosen == null; string folder = chosen ?? (server != null ? server.Folder : f.WindowsDrive + "\\RomM"); Spot s = new Spot { DockerDrive = f.OwnDrive, DockerFree = m.Drive(f.OwnDrive + "\\").Free };
            try { folder = Path.GetFullPath(folder); } catch (ArgumentException) { s.Folder = folder; s.Is = SpotIs.NotThere; return s; } catch (NotSupportedException) { s.Folder = folder; s.Is = SpotIs.NotThere; return s; } catch (PathTooLongException) { s.Folder = folder; s.Is = SpotIs.NotThere; return s; }
            if (folder.Length > 3) folder = folder.TrimEnd('\\'); Drive drive = m.Drive(folder); ServerFile has = ServerFile.In(folder);
            // A server in the folder is meant; else it gets a folder of its own there.
            if (has == null || !has.IsRomM) { if (!Path.GetFileName(folder).Equals("RomM", StringComparison.OrdinalIgnoreCase)) { folder = Path.Combine(folder, "RomM"); has = ServerFile.In(folder); } }
            s.Folder = folder; s.Free = drive.Free;
            if (folder.StartsWith(@"\\") || drive.Type == DriveType.Network) s.Is = SpotIs.Network; else if (!drive.Ready) s.Is = SpotIs.NotThere; else if (has != null) s.Is = has.IsRomM ? SpotIs.Server : SpotIs.OtherProgram;
            else if (drive.Type == DriveType.Removable) s.Is = SpotIs.Removable; else if (!first && !m.MayWrite(folder)) s.Is = SpotIs.NoRight; else if (InOneDrive(folder)) s.Is = SpotIs.OneDrive; else if (drive.Format.StartsWith("FAT", StringComparison.OrdinalIgnoreCase)) s.Is = SpotIs.OnlySmallFiles;
            return s;
        }
        internal static bool InOneDrive(string folder) { return new[] { "OneDrive", "OneDriveConsumer", "OneDriveCommercial" }.Select(Environment.GetEnvironmentVariable).Any(one => !string.IsNullOrEmpty(one) && (folder + "\\").StartsWith(one.TrimEnd('\\') + "\\", StringComparison.OrdinalIgnoreCase)); }

        // ---- the parts of the work ----

        public Answer Do(Work work, Kept with, Action<string> write)
        {
            switch (work) { case Work.Permission: return Permission(with, write); case Work.Virtualization: return Virtualization(with, write); case Work.Docker: return Docker(with, write); case Work.RomM: return RomM(with, write); default: return Network(with, write); }
        }

        /// <summary>The server's file for what the player chose, and the port it has or will have.</summary>
        void Settle(Kept with) { ServerFile has = with.Folder == null ? null : ServerFile.In(with.Folder); server = has != null && has.IsRomM ? has : null; if (server != null) port = PortOf(server); else if (with.Port <= 0 || with.Port == theirs || m.Taken().Contains(with.Port)) port = with.Port = FreePort(); else port = with.Port; }
        int FreePort(int but = 0)
        {
            // The port of a server that is there and does not run now is not free either.
            ICollection<int> taken = new HashSet<int>(m.Taken()) { theirs }; foreach (int one in Ports) if (one != but && !taken.Contains(one)) return one;
            for (int one = 8083; one < 9000; one++) if (one != but && !taken.Contains(one)) return one; return 0;
        }

        Answer Permission(Kept with, Action<string> write)
        {
            // What an earlier question began comes to its end first.
            if (asked != null) { asked.Ends(); asked = null; } m.EndOldSetup(); Facts f = m.Facts(); if (Off(f)) return Answer.Bios;
            Settle(with); bool network = with.Handhelds && !m.Firewall().LetsIn(DockersOwn, port, false); string words = Rights.Words(!f.Features, !WslReady(f), network ? port : 0, 0); if (words.Length == 0) return Answer.Ok;
            if (f.MayNotAsk) return Answer.Forbidden; write("Administrator part: " + words); Asked one = Ask(words); if (one.Began == Answer.Ok) asked = one; return one.Began;
        }
        /// <summary>
        /// Whether what Windows is asked for is wanted. Off, a question that is still open leads to nothing any more, whatever it is
        /// answered, and no other is asked. On again counts for new questions alone.
        /// </summary>
        public bool Wants { set { lock (asking) { wanted = value; if (!value && mark != null) { mark.Dispose(); mark = null; } } } }
        /// <summary>Windows' question. It is wanted until the next one, until it is taken back, or until this program ends.</summary>
        Asked Ask(string words)
        {
            Wanted mine; lock (asking) { if (!wanted) return new Asked { Began = Answer.Failed }; if (mark != null) mark.Dispose(); mark = mine = new Wanted(); }
            return m.WithRights(words + " " + Rights.For(mine.Number));
        }
        /// <summary>Off in the PC's own settings: only where nothing runs on it is that known.</summary>
        static bool Off(Facts f) { return !f.Virtualizes && f.Allowed == false; }

        Answer Virtualization(Kept with, Action<string> write)
        {
            Rights.Said said = Rights.Said.Good;
            if (asked != null)
            {
                int? code = asked.Ends(); asked = null; Rights.Said? read = code == null ? null : Rights.Read(code.Value); write("Administrator part ended: " + (code == null ? "nothing" : read == null ? code.Value.ToString() : read + (Rights.Tool(code.Value) == 0 ? "" : ", tool " + Rights.Tool(code.Value))));
                if (read == null || (read & (Rights.Said.FeatureFailed | Rights.Said.NotUnderstood | Rights.Said.NotWanted)) != 0) return Answer.Failed; if ((read & Rights.Said.WslFailed) != 0) return Online() ? Answer.Failed : Answer.NoInternet; said = read.Value;
            }
            Facts f = m.Facts(); if (f.Virtualizes && f.Features && WslReady(f) && (said & Rights.Said.RestartNeeded) == 0) { Then(with, 0); return Answer.Ok; } if (Off(f)) return Answer.Bios;
            // It works after a restart. When there was one since it was asked for, another would not help.
            bool since = with.StartedThen != 0 && Math.Abs(f.Started - with.StartedThen) > TimeSpan.TicksPerMinute * 2; if (since && (said & Rights.Said.RestartNeeded) == 0) { Then(with, 0); return f.Virtualizes ? Answer.Failed : Answer.NoVirtualization; }
            if (with.StartedThen == 0 || since) Then(with, f.Started); return Answer.Restart;
        }
        void Then(Kept with, long started) { if (with.StartedThen == started) return; with.StartedThen = started; Remembered = with; }

        bool Online() { return m.Page("https://www.docker.com/", 10) != null || m.Page(Versions, 10) != null || m.Page("https://github.com/", 10) != null; }

        // ---- Docker ----

        Answer Docker(Kept with, Action<string> write)
        {
            try
            {
                FindDocker(!with.OwnDocker); if (docker == null) { if (!with.Agreed) return Answer.Failed; Answer said = Install(write); if (said != Answer.Ok) return said; FindDocker(false); if (docker == null) { write("Docker not found after installation"); return Answer.Failed; } }
                string system; if (!DockerRuns(out system)) { Answer said = isDesktop ? StartDocker(write) : Answer.DockerClosed; if (said != Answer.Ok) return said; DockerRuns(out system); }
                if (system == "windows") return Answer.DockerForWindows; if (!AskDocker("compose version").Good) return Answer.DockerTooOld; return Answer.Ok;
            }
            finally { asks = Asking.Nothing; doing = Doing.Nothing; }
        }

        // For the person who is signed in alone: that way it needs no administrator. Docker's own words for its installer.
        const string Quietly = "install --quiet --accept-license --user";

        Answer Install(Action<string> write)
        {
            doing = Doing.Downloading; string winget = m.OnPath("winget.exe");
            if (winget != null)
            {
                Ran ran; using (Seeing()) ran = m.Do(Tool.Winget, winget, "install --exact --id Docker.DockerDesktop --source winget --silent --accept-package-agreements --accept-source-agreements --disable-interactivity --override \"" + Quietly + "\"", 0); write("winget ended: 0x" + ran.Code.ToString("X8"));
                Answer said = OfWinget(ran); if (said != Answer.Failed) return said; write("Downloading Docker from docker.com");
            }
            doing = Doing.Downloading; string file = Path.Combine(m.Own, "PixelRelay", "Docker Desktop Installer.exe"); Answer got = m.Fetch("https://desktop.docker.com/win/main/" + (m.Facts().IsArm ? "arm64" : "amd64") + "/Docker%20Desktop%20Installer.exe", file, "Docker Inc"); if (got != Answer.Ok) return got;
            doing = Doing.Installing; Ran end = m.Do(Tool.DockerInstaller, file, Quietly, 0); write("Docker installer ended: " + end.Code); return end.Good ? Answer.Ok : end.Code == Rights.Restart ? Answer.RestartForDocker : Answer.Failed;
        }

        /// <summary>
        /// winget fetches and installs in one call, and what it says meanwhile is in the language of the PC. So it is looked for Docker's own
        /// installer among the programs that run: from when it is seen, that is what goes on.
        /// </summary>
        IDisposable Seeing()
        {
            ManualResetEvent ends = new ManualResetEvent(false); Thread sees = new Thread(delegate() { while (!ends.WaitOne(300)) if (m.Open("Docker Desktop Installer")) { doing = Doing.Installing; return; } }) { IsBackground = true, Name = "looks for the installer" }; sees.Start(); return new Ending { Ends = delegate { ends.Set(); sees.Join(); } };
        }
        sealed class Ending : IDisposable { public Action Ends; public void Dispose() { Ends(); } }

        /// <summary>What winget's numbers mean. Those that are not here lead to Docker's own page.</summary>
        internal static Answer OfWinget(Ran ran)
        {
            if (ran.Good) return Answer.Ok;
            switch (unchecked((uint)ran.Code))
            {
                case 0x8A150061: case 0x8A15010D: case 0x8A15010E: return Answer.Ok;
                case 0x8A150008: case 0x8A150086: case 0x8A150107: return Answer.NoInternet;
                case 0x8A150101: case 0x8A150102: case 0x8A150103: case 0x8A150111: return Answer.OtherInstallation;
                case 0x8A150105: return Answer.Full;
                case 0x8A150109: case 0x8A15010A: case 0x8A15010B: case 3010: return Answer.RestartForDocker;
                case 0x8A15003A: case 0x8A15010F: return Answer.Forbidden;
                case 0x8A15010C: return Answer.Refused;
                default: return Answer.Failed;
            }
        }

        bool DockerOpen { get { return m.Open("Docker Desktop") || m.Open("com.docker."); } }

        /// <summary>Opens Docker and waits until it answers. While its window waits for the player, or may do so, no time runs.</summary>
        Answer StartDocker(Action<string> write)
        {
            doing = Doing.Starting; string system; if (!DockerOpen) { write("Starting Docker"); if (!m.Do(Tool.Docker, docker, "desktop start --detach", 1).Good && !m.Show(Desktop)) return Answer.Failed; }
            bool seen = false; int gone = 0, waited = 0, all = 0; const int each = 3000, most = 8 * 60 * 1000, settles = 20000;
            while (true)
            {
                m.Wait(each); if (DockerRuns(out system)) return Answer.Ok;
                Ran why = AskDocker("info --format \"{{.ServerVersion}}\""); if (Regex.IsMatch(why.Said, "access is denied|permission denied", RegexOptions.IgnoreCase)) return Answer.DockerNoEntry;
                // Its first moments are its own: what it has not written down yet is no question to the player.
                all += each; asks = all < settles ? Asking.Nothing : Asks(); if (asks == Asking.Nothing) waited += each;
                if (DockerOpen) { seen = true; gone = 0; } else if (++gone >= (seen ? 5 : 20)) { write("Docker closed"); return Answer.DockerClosed; }
                if (waited >= most) return Answer.DockerSilent;
            }
        }

        /// <summary>
        /// What Docker's window waits for, by its own settings and what it says of itself. For all else it may ask there is no list: that its
        /// window can be seen while it does not answer is what is known, and that is said. It may be a slow start as well.
        /// </summary>
        Asking Asks()
        {
            if (Regex.IsMatch(AskDocker("desktop status").Said, @"\bpaused\b", RegexOptions.IgnoreCase)) return Asking.Start; if (!DockerOpen) return Asking.Nothing;
            string settings = Text(Path.Combine(m.Own, @"..\Roaming\Docker\settings-store.json")); if (settings != null && Regex.IsMatch(settings, "\"LicenseTermsVersion\"\\s*:\\s*[1-9]")) return SignInOrdered ? Asking.OrderedSignIn : m.Shows("Docker Desktop") ? Asking.Window : Asking.Nothing; return Asking.Answer;
        }
        bool SignInOrdered { get { return m.Exists(Path.Combine(m.Programs, @"..\ProgramData\DockerDesktop\registry.json")); } }
        static string Text(string file) { try { return File.Exists(file) ? File.ReadAllText(file) : null; } catch (IOException) { return null; } catch (UnauthorizedAccessException) { return null; } }

        public Asking DockerAsks { get { return asks; } }
        public Doing Doing { get { return doing; } }
        public Answer SwitchDocker() { FindDocker(false); return docker != null && m.Do(Tool.Docker, docker, "desktop engine use linux", 5).Good ? Answer.Ok : Answer.Failed; }

        // ---- RomM ----

        Answer RomM(Kept with, Action<string> write) { try { return RomM0(with, write); } finally { doing = Doing.Nothing; } }
        Answer RomM0(Kept with, Action<string> write)
        {
            if (docker == null) FindDocker(!with.OwnDocker); Settle(with); List<Box> boxes = Boxes(); string project = null; bool changed = false; Box its = null;
            if (server == null)
            {
                if (port == 0) { write("No free port"); return Answer.Failed; } string name = Unused(boxes), version = m.Page(Versions, 8); version = version != null && Regex.IsMatch(version.Trim(), @"\A\d+\.\d+\.\d+\z") ? version.Trim() : DefaultVersion;
                try
                {
                    foreach (string sub in new[] { @"library\roms", "assets", "config" }) m.MakeFolder(Path.Combine(with.Folder, sub)); string file = Path.Combine(with.Folder, "docker-compose.yml");
                    m.Write(file, ServerFile.New(with.Folder, name, port, version, with.Handhelds)); m.Write(Path.Combine(with.Folder, "README.txt"), ServerFile.Readme(with.Folder, file, name, port));
                }
                catch (IOException error) { write(error.Message); return Answer.Failed; } catch (UnauthorizedAccessException error) { write(error.Message); return Answer.Failed; }
                server = ServerFile.In(with.Folder); project = name; Forget(); if (server == null) return Answer.Failed; write("RomM " + version + " as " + name + ", port " + port);
            }
            else
            {
                its = boxes.FirstOrDefault(b => b.File.Split(',').Any(f => f.Equals(server.Path, StringComparison.OrdinalIgnoreCase))); project = its != null && its.Project.Length > 0 ? its.Project : server.IsOurs ? server.Name : null;
                // The folder was moved or given another name: a file of ours still says where it was.
                string moved = server.IsOurs ? server.At(server.Folder) : null; if (moved != null) { m.Write(server.Path, moved); server = ServerFile.In(with.Folder); changed = true; write("Server folder moved"); }
                // The one line of ours that says who can reach it, when the player changed that. A server of somebody else stays as it is.
                if (server.IsOurs && server.Port > 0 && server.OnlyHere == with.Handhelds) { m.Write(server.Path, server.For(with.Handhelds)); server = ServerFile.In(with.Folder); changed = true; }
            }
            string compose = "compose " + (project == null ? "" : "-p " + project + " ") + "-f \"" + server.Path + "\" ";
            // A server that was made before is only started: nothing newer is fetched for it. A new one is fetched first, so that a stop in the middle leaves nothing half started.
            Ran ran; if (its == null) { doing = Doing.Downloading; ran = m.Do(Tool.Docker, docker, compose + "pull --quiet", 240); if (!ran.Good) { Last(ran.Said, write); return OfDocker(ran); } }
            doing = Doing.Starting; string start = its != null && !changed ? "start" : "up -d"; ran = m.Do(Tool.Docker, docker, compose + start, 30);
            if (!ran.Good && its == null && server.IsOurs && server.Port > 0 && Regex.IsMatch(ran.Said, "port is already allocated|ports are not available|address already in use", RegexOptions.IgnoreCase))
            {
                // Another program took the port meanwhile. This server was never reached at it, so it gets another.
                write("Port " + port + " in use"); int other = FreePort(port); if (other == 0) return Answer.Failed; m.Write(server.Path, Regex.Replace(server.Text, @"(?m)^(\s*- ""(?:127\.0\.0\.1:)?)" + port + ":8080\"", x => x.Groups[1].Value + other + ":8080\"")); server = ServerFile.In(with.Folder); port = with.Port = other; Forget(); ran = m.Do(Tool.Docker, docker, compose + "up -d", 30);
            }
            if (!ran.Good) { Last(ran.Said, write); return OfDocker(ran); }
            if (port <= 0) port = PortOf(server); for (int waited = 0; waited < 6 * 60 * 1000; waited += 4000)
            {
                if (Heard(port) != null) return Answer.Ok; m.Wait(4000); string system; if (waited % 20000 == 0 && !DockerRuns(out system)) return Answer.DockerClosed;
            }
            Box now = Boxes().FirstOrDefault(b => IsRomM(b.Image) && b.File.Split(',').Any(f => f.Equals(server.Path, StringComparison.OrdinalIgnoreCase))); if (now != null) Last(AskDocker("logs --tail 20 " + now.Name).Said, write);
            return now != null && now.State == "running" ? Answer.RommSilent : Answer.Failed;
        }

        /// <summary>A name that no container has and no data of an earlier server: with a new password those could not be opened.</summary>
        string Unused(List<Box> boxes)
        {
            HashSet<string> data = new HashSet<string>(AskDocker("volume ls --format \"{{.Name}}\"").Said.Split('\n').Select(v => v.Trim()));
            for (int n = 1; ; n++) { string name = n == 1 ? Usual : Usual + "-" + n; if (!boxes.Any(b => b.Name == name || b.Name == name + "-db" || b.Project == name) && !data.Contains(name + "_mysql_data")) return name; }
        }

        /// <summary>The last lines of what a tool said, each for itself: the reason is the last of them.</summary>
        static void Last(string said, Action<string> write) { foreach (string line in said.Split('\n').Select(l => l.Trim()).Where(l => l.Length > 0).Reverse().Take(6).Reverse()) write(line); }

        /// <summary>What Docker's own words mean. It says them in English everywhere.</summary>
        internal static Answer OfDocker(Ran ran)
        {
            string s = ran.Said; Func<string, bool> says = what => Regex.IsMatch(s, what, RegexOptions.IgnoreCase); if (says("no space left on device|not enough space")) return Answer.Full; if (says("toomanyrequests|429 Too Many")) return Answer.DownloadBusy;
            if (says("no such host|i/o timeout|TLS handshake|connection refused|network is unreachable|unexpected EOF|context deadline exceeded|proxyconnect|certificate signed by unknown")) return says("docker daemon|dockerDesktopLinuxEngine") ? Answer.DockerClosed : Answer.NoInternet;
            return says("cannot connect to the docker daemon|error during connect|dockerDesktopLinuxEngine") ? Answer.DockerClosed : Answer.Failed;
        }

        // ---- the network, and after a restart ----

        Answer Network(Kept with, Action<string> write)
        {
            m.StartWithWindows(with.StartWithWindows ? with.Folder : null); Net net = m.Net();
            if (with.Handhelds && net != null && !m.Firewall().LetsIn(DockersOwn, port, net.Public)) write("Handheld access blocked: network " + (net.Public ? "public" : "private")); return Answer.Ok;
        }

        public Answer Allow(Kept with)
        {
            Net net = m.Net(); if (net == null || port <= 0) return Answer.Failed; Asked one = Ask(Rights.Words(false, false, port, net.Public ? net.Connection : 0)); if (one.Began != Answer.Ok) return one.Began;
            int? code = one.Ends(); return code != null && Rights.Read(code.Value) == Rights.Said.Good ? Answer.Ok : Answer.Failed;
        }

        public bool? HasAccount() { return Heard(port); }

        /// <summary>When Windows starts: opens Docker and the server, without a window and without a question.</summary>
        public Answer StartQuietly(string folder)
        {
            Action<string> write = Log; ServerFile its = ServerFile.In(folder); if (its == null || !its.IsRomM) return Answer.Failed; Kept with = Remembered ?? new Kept(); with.Folder = its.Folder; with.Handhelds = !its.OnlyHere; Answer said = Docker(with, write); return said != Answer.Ok ? said : RomM(with, write);
        }

        // ---- the way back to it ----

        const string Shortcut0 = "RomM.url"; readonly object way = new object();
        static string Local(int at) { return "http://localhost:" + at; }
        string[] Ways { get { return (Text(ways) ?? "").Split(new[] { '\r', '\n' }, StringSplitOptions.RemoveEmptyEntries); } }

        /// <summary>
        /// One shortcut on the Desktop that opens RomM in the browser. It is made once for each address, and that is written down: one the
        /// player deleted, or gave another name, does not come back. A shortcut of that name that leads elsewhere is the player's own and stays.
        /// </summary>
        public void Shortcut(string address = null)
        {
            lock (way) try
            {
                Uri at; if (address == null) { if (port <= 0) return; address = Local(port); }
                // This PC may get another address in its network. Its own name for itself stays.
                else if (Uri.TryCreate(address, UriKind.Absolute, out at) && at.Scheme == "http" && Heard(at.Port) != null) address = Local(at.Port);
                string folder = m.DesktopFolder; string[] had = Ways; if (string.IsNullOrEmpty(folder) || had.Contains(address)) return; string file = Path.Combine(folder, Shortcut0), has = File.Exists(file) ? File.ReadAllText(file) : null;
                string leads = has == null ? null : Regex.Match(has, @"(?m)^URL=(.*?)/?\s*$").Groups[1].Value; if (leads != null && leads != address && !Regex.IsMatch(has, @"\A\[InternetShortcut\]\s+URL=http://localhost:\d+/?\s*\z")) return;
                if (leads != address) m.Write(file, "[InternetShortcut]\r\nURL=" + address + "\r\n"); m.Write(ways, string.Join("\r\n", had.Concat(new[] { address }).ToArray()) + "\r\n");
            }
            catch (IOException error) { Log("No shortcut: " + error.GetType().Name); } catch (UnauthorizedAccessException error) { Log("No shortcut: " + error.GetType().Name); }
        }
        /// <summary>A new server is set up at this port: its shortcut is made, whatever became of an earlier one.</summary>
        void Forget() { lock (way) try { string[] had = Ways; if (had.Contains(Local(port))) m.Write(ways, string.Join("\r\n", had.Where(one => one != Local(port)).ToArray())); } catch (IOException) { } catch (UnauthorizedAccessException) { } }

        // ---- what is opened, and what is kept ----

        public bool Open(Thing what)
        {
            switch (what)
            {
                case Thing.Terms: return m.Show("https://www.docker.com/legal/docker-subscription-service-agreement/"); case Thing.Account: return m.Show("http://localhost:" + port); case Thing.Update: return m.Show("ms-settings:windowsupdate"); case Thing.Log: return m.Show(log); case Thing.Guide: return m.Show(Connect.Guide0);
                default: if (docker == null) FindDocker(true); return isDesktop && m.Show(Desktop);
            }
        }

        public bool OpenFolder(string folder) { return !string.IsNullOrEmpty(folder) && Directory.Exists(folder) && m.Show(folder); }

        public Answer Restart(bool intoBios)
        {
            if (!intoBios || !m.Facts().OpensBios) return m.Restart() ? Answer.Ok : Answer.Failed;
            Asked one = Ask(Rights.Bios); if (one.Began != Answer.Ok) return one.Began; int? code = one.Ends(); return code != null && Rights.Read(code.Value) == Rights.Said.Good ? Answer.Ok : Answer.Failed;
        }

        public void Awake(bool on) { m.Awake(on); }
        public void Log(string line) { m.Append(log, line); }

        public Kept Remembered
        {
            get { string said = Text(kept); if (said == null) return null; try { return new JavaScriptSerializer().Deserialize<Kept>(said); } catch (ArgumentException) { return null; } catch (InvalidOperationException) { return null; } }
            set { try { m.Write(kept, new JavaScriptSerializer().Serialize(value)); } catch (IOException) { } catch (UnauthorizedAccessException) { } }
        }
    }

    /// <summary>One rule for programs or ports that others may reach, as Windows' firewall has it.</summary>
    public sealed class Rule { public string Program = "", Ports = "*"; public bool Allows, Tcp = true; /// <summary>1 for a network of a company, 2 private, 4 public.</summary>
        public int Networks = 7; }

    /// <summary>The rules that count now. They are only read.</summary>
    public sealed class Firewall
    {
        public List<Rule> Rules = new List<Rule>();
        /// <summary>The kinds of network this PC is in now, and those the firewall guards.</summary>
        public int Now = 2, Guards = 7;

        static bool Named(Rule r, string program) { return r.Program.Length > 0 && r.Program.EndsWith("\\" + program, StringComparison.OrdinalIgnoreCase) || r.Program.Equals(program, StringComparison.OrdinalIgnoreCase); }
        static bool Has(string ports, int port)
        {
            if (string.IsNullOrEmpty(ports) || ports == "*") return true;
            foreach (string one in ports.Split(',')) { string[] ends = one.Trim().Split('-'); int from, to; if (int.TryParse(ends[0], out from) && int.TryParse(ends[ends.Length - 1], out to) && port >= from && port <= to) return true; }
            return false;
        }

        /// <summary>Whether others reach a port of this program in such a network. A rule that keeps out counts before one that lets in.</summary>
        public bool LetsIn(string program, int port, bool isPublic)
        {
            int network = isPublic ? 4 : 2; if ((Guards & network) == 0) return true;
            List<Rule> its = Rules.Where(r => r.Tcp && (r.Networks & network) != 0 && (Named(r, program) ? Has(r.Ports, port) : r.Program.Length == 0 && r.Ports.Length > 0 && r.Ports != "*" && Has(r.Ports, port))).ToList();
            return its.Count > 0 && its.All(r => r.Allows);
        }

        /// <summary>Whether a rule keeps this very program from being reached in a network this PC is in: the player, or somebody, said no when Windows asked.</summary>
        public bool KeepsOut(string program) { return Rules.Any(r => !r.Allows && r.Tcp && (r.Networks & Now & Guards) != 0 && r.Program.Equals(program, StringComparison.OrdinalIgnoreCase)); }
    }
}
