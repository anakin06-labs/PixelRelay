// Setting up the server: which page is there, what each button leads to, and in which order the work is done. What the work
// itself is, the program asks of an ISetupPc, which answers with a fixed result and never with a sentence. The pages are made
// from a Guide, which says what stands on them and nothing of how it looks.
using System;
using System.Collections.Generic;
using System.Globalization;
using System.IO;
using System.Linq;
using System.Text.RegularExpressions;
using System.Threading;

namespace PixelRelayHelper
{
    // ---- what a page holds ----

    public enum BitKind { Card, Label, Field, Hint, Warn, Note, Row, Log, Buttons, Entry, Place, Found, Aside }

    /// <summary>One part of a page, from the top down.</summary>
    public sealed class Bit
    {
        public BitKind Kind; public string Icon, Text, Under, Number; public Mark Mark; public bool Faint;
        /// <summary>The words on its buttons, for a link what it says.</summary>
        public string[] Buttons = new string[0];
        /// <summary>For a switch or a tick, whether it is on.</summary>
        public bool? On;
        /// <summary>For a row, what has to be agreed to in it.</summary>
        public string Agree;
        public override string ToString() { return string.Join("|", new object[] { Kind, Icon, Text, Under, Number, Mark, Faint, string.Join(",", Buttons), On, Agree }.Select(o => o == null ? "" : o.ToString()).ToArray()); }
    }

    /// <summary>A page with Disko at its left.</summary>
    public sealed class Guide
    {
        public string Title, Under = "", Says; public int Lights; public bool Carries, Wired; public List<Bit> Bits = new List<Bit>();
        /// <summary>The line under the title is what the player does next, and stands out.</summary>
        public bool Leads;
        /// <summary>The buttons at the foot: those at the left, and the one at the right.</summary>
        public string[] Left = new string[0]; public string Right; public bool RightIsMain = true, Can = true;

        /// <summary>
        /// For a page at work, which one it is. It stands while the work goes on: what its lines and rows say is filled into them, and only
        /// another set of parts makes another page.
        /// </summary>
        public string Live;

        Guide Add(Bit one) { Bits.Add(one); return this; }
        public Guide Card(string icon, string text, string says) { return Add(new Bit { Kind = BitKind.Card, Icon = icon, Text = text, Under = says }); }
        public Guide Label(string text) { return Add(new Bit { Kind = BitKind.Label, Text = text }); }
        public Guide Field(string text, string button) { return Add(new Bit { Kind = BitKind.Field, Text = text, Buttons = new[] { button } }); }
        public Guide Hint(string text) { return Add(new Bit { Kind = BitKind.Hint, Text = text }); }
        /// <summary>What has to stay as it is.</summary>
        public Guide Note(string text) { return Add(new Bit { Kind = BitKind.Note, Text = text }); }
        public Guide Warn(string text) { return Add(new Bit { Kind = BitKind.Warn, Text = text }); }
        public Guide Row(string number, string text, string says) { return Add(new Bit { Kind = BitKind.Row, Mark = Mark.Number, Number = number, Text = text, Under = says }); }
        public Guide Row(Mark mark, string text, string says) { return Add(new Bit { Kind = BitKind.Row, Mark = mark, Text = text, Under = says }); }
        public Guide Choice(string text, string says, string button) { return Add(new Bit { Kind = BitKind.Row, Text = text, Under = says, Buttons = new[] { button } }); }
        /// <summary>Whether something answers: by its value and one word, with a tick when it does.</summary>
        public Guide Reach(string icon, string text, string value, bool there) { return Add(new Bit { Kind = BitKind.Row, Mark = there ? Mark.Done : Mark.None, Icon = icon, Text = text, Number = value, Under = there ? "Reached" : "Not reached" }); }
        public Guide Switch(string text, string says, bool on) { return Add(new Bit { Kind = BitKind.Row, Text = text, Under = says, On = on }); }
        public Guide Foot(string right, bool isMain, params string[] left) { Right = right; RightIsMain = isMain; Left = left; return this; }
        /// <summary>All that stands on it: when that is the same, the page stays as it is.</summary>
        public string Parts
        {
            get { return Live == null ? ToString() : string.Join("\n", new object[] { Live, Title, string.Join(",", Left), Right, RightIsMain }.Concat(Bits.Select(b => b.Kind == BitKind.Row || b.Kind >= BitKind.Entry ? b.Kind + "|" + string.Join(",", b.Buttons) : (object)b)).Select(o => o == null ? "" : o.ToString()).ToArray()); }
        }
        public override string ToString() { return string.Join("\n", new object[] { Title, Under, Leads, Says, Lights, Carries, Wired, string.Join(",", Left), Right, RightIsMain, Can }.Concat(Bits.Cast<object>()).Select(o => o == null ? "" : o.ToString()).ToArray()); }
    }

    // ---- what is asked of the PC ----

    /// <summary>The parts of the work, in their order.</summary>
    public enum Work { Permission, Virtualization, Docker, RomM, Network }

    /// <summary>What a part of the work came to. Every one but Ok has its page.</summary>
    public enum Answer
    {
        Ok, Restart, RestartForDocker, Bios, CannotRun, WindowsTooOld, Forbidden, Refused, NoVirtualization, NoInternet, OtherInstallation, Full,
        DockerForWindows, DockerTooOld, DockerNoEntry, DockerClosed, DockerSilent, DownloadBusy, RommSilent, Failed
    }

    public enum SpotIs { New, Server, OtherProgram, Network, Removable, OnlySmallFiles, NoRight, OneDrive, NotThere }
    /// <summary>A folder for the server, as it was found: the one that is really used, the free room of its drive, and that of the drive Docker itself goes to.</summary>
    public sealed class Spot { public string Folder, DockerDrive = "C:"; public long Free = long.MaxValue, DockerFree = long.MaxValue; public SpotIs Is; }

    /// <summary>How the PC was found. Nothing is changed to find it out.</summary>
    public sealed class Standing
    {
        /// <summary>Ok, or why this PC cannot have a server at all, and for CannotRun the one reason in words.</summary>
        public Answer Fit; public string Why = "";
        public bool Virtualization, Docker;
        /// <summary>The folder of a server that is there, whether it runs, and whether it has an account.</summary>
        public string Server; public bool Runs, Account;
        /// <summary>Docker is there from another program than Docker Desktop. Docker still has the data of a server whose folder was deleted.</summary>
        public bool OtherDocker, OldData;
        /// <summary>Docker is there and closed. What it has could not be looked at.</summary>
        public bool Closed;
        /// <summary>Whether Windows has to be asked, and whether it will want the name and password of somebody else for it.</summary>
        public bool AsksForFeatures = true, AsksForNetwork = true, AsksForAdministrator;
        /// <summary>The version of its RomM where the app cannot use it, else null.</summary>
        public string TooOld;
        /// <summary>Whether that server is one PixelRelay set up, and whether it answers this PC alone.</summary>
        public bool Ours = true, OnlyHere;
        /// <summary>Whether it starts with Windows, as Windows has it; null where that is not known, as with a server somebody else set up.</summary>
        public bool? WithWindows;
        /// <summary>Whether a restart can open the BIOS by itself.</summary>
        public bool OpensBios = true;
        /// <summary>The PC's memory where it is little for a server, else 0.</summary>
        public long LittleMemory;
        /// <summary>The server's address for a handheld, null without a network; and for this PC itself.</summary>
        public string Address, Here = "localhost:8080";
        /// <summary>The name of the network, where it is why handhelds cannot reach the server.</summary>
        public string PublicNetwork;
        /// <summary>The network is private, and Windows' firewall keeps handhelds out all the same.</summary>
        public bool KeptOut;
        /// <summary>An organization orders the sign-in to Docker.</summary>
        public bool OrderedSignIn;
        /// <summary>Another security program that guards this PC, by its name.</summary>
        public string Guard;
    }

    /// <summary>What the player chose, and what has to be known again when the program is opened after a restart.</summary>
    public sealed class Kept { public string Folder; public bool StartWithWindows = true, Handhelds = true, Agreed, Begun, SawBios, OwnDocker; /// <summary>The folder of the server that is there, or OfOld, when the player chose a new one beside it.</summary>
        public string Beside; /// <summary>The port a new server is to have, and when Windows had been started when a restart was asked for.</summary>
        public int Port; public long StartedThen; }

    /// <summary>What Docker's own window waits for.</summary>
    public enum Asking { Nothing, Answer, OrderedSignIn, Start, Window }

    /// <summary>What goes on inside a step that takes long.</summary>
    public enum Doing { Nothing, Downloading, Installing, Starting }

    public enum Thing { Terms, Account, Docker, Update, Log, Guide }

    public interface ISetupPc
    {
        /// <summary>How the PC stands. With a folder, the server in it is the one that is meant.</summary>
        Standing Look(string folder = null);
        /// <summary>What a folder would be as the server's, or for the first page with none chosen: where it is, or would be.</summary>
        Spot Spot(string folder);
        /// <summary>Does one part, and what is done already it passes over. It takes as long as it takes.</summary>
        Answer Do(Work work, Kept with, Action<string> write);
        /// <summary>Whether what Windows is asked for is still wanted. Off, nothing more of it is done, however late its Yes comes.</summary>
        bool Wants { set; }
        Asking DockerAsks { get; }
        /// <summary>What goes on in the step that is at work, as far as it was seen.</summary>
        Doing Doing { get; }
        /// <summary>Whether the server has an account, or null while it does not answer.</summary>
        bool? HasAccount();
        /// <summary>Lets handhelds in through a network that Windows holds for public.</summary>
        Answer Allow(Kept with);
        Answer SwitchDocker();
        /// <summary>Opens something for the player. False when that did not work.</summary>
        bool Open(Thing what);
        /// <summary>A shortcut on the Desktop that opens RomM: of the server that was looked at, or of the one at an address of this PC. Made once.</summary>
        void Shortcut(string address = null);
        /// <summary>Opens a folder in Windows. False when it is not there.</summary>
        bool OpenFolder(string folder);
        /// <summary>Restarts the PC, or restarts it into its own settings, for which Windows asks the player. Ok when Windows goes about it.</summary>
        Answer Restart(bool intoBios);
        void Log(string line);
        /// <summary>The PC does not go to sleep while the thread that says so is at work.</summary>
        void Awake(bool on);
        Kept Remembered { get; set; }
    }

    // ---- the pages, and what leads where ----

    public enum At { Looking, Folder, Already, Next, Options, Permission, Building, Restart, Bios, Account, Stopped, Ready, Problem, Stop }

    public sealed class Setup : IDisposable
    {
        // What is still to be done is said as a deed, what is there by its name.
        static readonly string[] Deeds = { "Enable virtualization", "Install Docker", "Set up RomM", "Create RomM account" }, There1 = { "Enabled", "Installed", "Installed", "Created" };
        static readonly string[][] Rows = { new[] { "Virtualization", "Required by Docker \u00B7 Restart may be needed" }, new[] { "Docker", "Runs the server" }, new[] { "RomM", "Game and save server" }, new[] { "Account", "Needed to connect handhelds" } };

        /// <summary>What a known problem says: its title, its line, the one button, and Disko.</summary>
        static readonly Dictionary<Answer, string[]> Known = new Dictionary<Answer, string[]> {
            { Answer.CannotRun, new[] { "PC not compatible", null, "Close", "Not on this one." } },
            { Answer.WindowsTooOld, new[] { "Windows update required", "Version not supported by Docker", "Windows Update", "I can wait." } },
            { Answer.Forbidden, new[] { "Installation blocked", "Policy of the organization", "Close", "Not on this one." } },
            { Answer.Refused, new[] { "Permission denied", "No changes made", "Try again", "I can wait." } },
            { Answer.NoVirtualization, new[] { "Virtualization unavailable", "Possible conflict: security software or emulator", "Try again", "I can wait." } },
            { Answer.NoInternet, new[] { "No internet connection", null, "Try again", "I can wait." } },
            { Answer.OtherInstallation, new[] { "Installation in progress", "Another program is being installed", "Try again", "I can wait." } },
            { Answer.Full, new[] { "Disk full", null, "Try again", "I can wait." } },
            { Answer.DockerForWindows, new[] { "Docker mode not supported", "Switch to Linux containers", "Switch", "I can wait." } },
            { Answer.DockerTooOld, new[] { "Docker update required", "Update in Docker window", "Show Docker", "I can wait." } },
            { Answer.DockerNoEntry, new[] { "Docker access denied", "Installed for another Windows user", "Close", "I can wait." } },
            { Answer.DockerClosed, new[] { "Docker not running", "Required by the server", "Open Docker", "I can wait." } },
            { Answer.DockerSilent, new[] { "Docker start failed", "Restart recommended", "Restart now", "I can wait." } },
            { Answer.DownloadBusy, new[] { "Docker download unavailable", "The download server is busy", "Try again", "I can wait." } },
            { Answer.RommSilent, new[] { "Server not responding", "First start may take longer", "Wait longer", "I can wait." } } };

        readonly object gate = new object(); readonly ISetupPc pc; At at = At.Looking; bool asking, thenClose, details, refusedRestart, refusedAllow, allowing, noFolder, opened = true; DateTime began; Answer problem;
        Standing found = new Standing(); Spot spot = new Spot { Folder = "" }; Kept kept = new Kept(); bool wish = true; Work now; readonly HashSet<Work> done = new HashSet<Work>(); /// <summary>The folder of the server that was set up while the program was open: no handheld can know it yet.</summary>
        string made;
        Thread worker; bool stopping, closed, taken, over, starts, two; At optionsOf; bool hadWindows, hadHandhelds; int turn; DateTime copied; readonly List<string> written = new List<string>();

        /// <summary>Told when the player leaves for the first page, closes the program, or goes on to copy games.</summary>
        public Action Leaves = delegate { }, Closes = delegate { }, Copies = delegate { };
        /// <summary>Puts a text on Windows' clipboard; asks for a folder, and gives null when none was chosen.</summary>
        public Action<string> Clip = delegate { }; public Func<string> Asks = () => null;
        /// <summary>How long between two looks for the account, in milliseconds.</summary>
        public int Every = 3000;
        /// <summary>After how long the page says that Windows is still at work, in milliseconds.</summary>
        public int Still = 180000;
        /// <summary>How long the last step is seen done before the next page comes, in milliseconds.</summary>
        public int Lingers = 900;

        public Setup(ISetupPc pc) { this.pc = pc; }

        internal bool Over { get { lock (gate) return over; } }
        public At Here { get { lock (gate) return asking ? At.Stop : at; } }
        /// <summary>The folder of the server that was set up, for what comes next.</summary>
        public string Folder { get { lock (gate) return kept.Folder; } }

        // ---- coming in ----

        /// <summary>"Set up server": it looks how the PC stands, and goes on at the step that is next.</summary>
        public void Begin()
        {
            int mine; lock (gate) { mine = ++turn; at = At.Looking; asking = thenClose = details = refusedRestart = false; }
            Beside(delegate
            {
                Standing all = pc.Look(); Kept before = pc.Remembered ?? new Kept(); if (all.Server != null && (before.Folder == null || !before.Begun)) before.Folder = all.Server; Spot its = pc.Spot(before.Folder); bool go;
                lock (gate)
                {
                    if (mine != turn) return; found = all; kept = before; spot = its; kept.Folder = its.Folder;
                    // What was chosen before a restart still holds. Else a server keeps the access it has, and a new one begins with the usual one.
                    wish = !kept.Begun || Its || kept.Handhelds; if (!kept.Begun) { kept.Beside = null; Access0(); if (Its && found.WithWindows != null) kept.StartWithWindows = found.WithWindows.Value; }
                    Settle(); go = kept.Begun && !(found.Runs && found.Account); if (kept.Begun && !go) made = kept.Folder;
                    at = Its ? At.Stopped : At.Folder; if (go && Unasked) { go = false; Asks0(); } else if (Its && found.Runs) go = Leads() != null;
                }
                if (go && all.Fit == Answer.Ok) Go();
            });
        }

        /// <summary>
        /// The page that is about the server as it is: one that runs is ready, or waits for its account, or is too old for the app, and one
        /// that is stopped is started with one press. Without one it is the steps of an installation. What is returned is to be done to get there, or null.
        /// </summary>
        Action Leads()
        {
            if (!Its) { at = At.Next; return null; } if (!found.Runs) { at = At.Stopped; return null; } if (!found.Account && found.TooOld == null) return Go;
            // The Desktop may be a folder in the network that takes its time: the shortcut is made beside the window, which goes on.
            at = At.Ready; if (found.TooOld == null) Beside(delegate { pc.Shortcut(); }); if (kept.Begun) { kept.Begun = false; pc.Remembered = kept; } return null;
        }
        // What is there is not done again.
        void Settle() { done.Clear(); if (found.Virtualization) done.Add(Work.Virtualization); if (Its && found.Runs) foreach (Work one in Enum.GetValues(typeof(Work))) done.Add(one); if (!Permits) done.Add(Work.Permission); }
        /// <summary>Who can reach the server: for one that is there what its file says, for a new one what the player chose.</summary>
        void Access0() { kept.Handhelds = Its ? !found.OnlyHere : wish; }
        /// <summary>Whether Windows has to be asked, by how the PC is and what the player chose.</summary>
        bool Permits { get { return found.AsksForFeatures || (found.AsksForNetwork && kept.Handhelds); } }
        bool Its { get { return found.Server != null && Same(found.Server, kept.Folder); } }
        const string Another = "Existing Docker found", Old = "Previous server data found", There = "Existing server found", Fresh = "Install new server", Server0 = "Use existing server", Access = "Handheld access";
        /// <summary>What has to be asked before the steps are shown, or null.</summary>
        string Question() { return found.Server != null && !Same(found.Server, spot.Folder) && spot.Is != SpotIs.Server ? There : found.OldData && spot.Is != SpotIs.Server ? Old : found.OtherDocker && !found.Docker ? Another : null; }
        const string OfOld = "data"; string There0 { get { return found.Server ?? OfOld; } }
        /// <summary>Whether something is there that a new server would stand beside, and the player was not asked about it.</summary>
        bool Unasked { get { string what = Question(); return !Its && (what == There || what == Old) && kept.Beside != There0; } }
        /// <summary>The page that asks. Nothing goes on by itself behind it, now or the next time.</summary>
        void Asks0() { kept.Begun = false; pc.Remembered = kept; at = At.Already; }
        static bool Same(string a, string b) { return string.Equals((a ?? "").TrimEnd('\\'), (b ?? "").TrimEnd('\\'), StringComparison.OrdinalIgnoreCase); }

        void Beside(Action does) { Thread one = new Thread(delegate() { does(); }) { IsBackground = true, Name = "setting up" }; one.SetApartmentState(ApartmentState.STA); one.Start(); }

        // ---- the work ----

        void Go()
        {
            lock (gate)
            {
                stopping = asking = details = refusedRestart = false; kept.Begun = true; pc.Remembered = kept;
                // What still runs from before is not begun a second time.
                if (worker == null) Turn(Next()); if (done.Count == 5) over = false; at = Page(worker != null ? now : Next()); if (worker != null) { Monitor.PulseAll(gate); return; }
                worker = new Thread(Run) { IsBackground = true, Name = "builds the server" }; worker.SetApartmentState(ApartmentState.STA); worker.Start();
            }
        }
        /// <summary>
        /// What is next. Docker comes before Windows is asked where it was closed when it was looked for a server, and can run: what
        /// it has says whether there is one already, and nothing is changed for a new one before that is known.
        /// </summary>
        Work Next()
        {
            if (found.Closed && !Its && !kept.OwnDocker && done.Contains(Work.Virtualization) && !done.Contains(Work.Docker)) return Work.Docker;
            foreach (Work one in Enum.GetValues(typeof(Work))) if (!done.Contains(one)) return one; return Work.Network;
        }
        /// <summary>A step begins. For a server that is there, on a PC that has what it needs, it is a start and no installation.</summary>
        void Turn(Work work) { over = false; now = work; two = OnTwo; starts = Its && two; }
        /// <summary>The first page of an installation is Docker with what it needs. With both there only the second one is left, RomM.</summary>
        bool OnTwo { get { return done.Contains(Work.Virtualization) && HasDocker; } }
        bool HasDocker { get { return found.Docker || done.Contains(Work.Docker) || (found.OtherDocker && !kept.OwnDocker); } }
        /// <summary>The one rule for every change of page after work: the last step is seen done first.</summary>
        void Linger() { over = true; for (DateTime until = DateTime.UtcNow.AddMilliseconds(Lingers); !closed && !stopping && DateTime.UtcNow < until;) Monitor.Wait(gate, Math.Max(1, (int)(until - DateTime.UtcNow).TotalMilliseconds)); }
        At Page(Work work) { return done.Count == 5 ? (found.Account ? At.Building : At.Account) : work == Work.Permission ? At.Permission : At.Building; }

        void Run() { pc.Awake(true); bool all; try { all = Works(); } finally { pc.Awake(false); } if (all) Account(); }

        /// <summary>One part after the other. Whether all of them are done.</summary>
        bool Works()
        {
            while (true)
            {
                Work work;
                lock (gate)
                {
                    if (done.Count == 5) return true;
                    // While the player is asked whether to stop, nothing new begins.
                    while (asking && !closed) Monitor.Wait(gate); if (stopping || closed) { worker = null; return false; }
                    work = Next(); if (!over && now != Work.Permission && done.Contains(now) && work != Work.Permission && two != OnTwo) { Linger(); continue; }
                    taken = false; pc.Wants = true; Turn(work); at = Page(work); began = DateTime.UtcNow;
                }
                Write(Told(work)); Answer said; try { said = pc.Do(work, kept, Write); } catch (Exception error) { if (!(error is IOException || error is UnauthorizedAccessException || error is InvalidOperationException || error is System.ComponentModel.Win32Exception || error is System.Runtime.InteropServices.COMException)) throw; Write(error.Message); said = Answer.Failed; }
                // Taken back meanwhile, as Cancel and Stop do. How far it came is looked at, and Install begins with a new question.
                bool again; lock (gate) again = taken && said != Answer.Refused; if (again) { Write("Taken back"); Standing how = pc.Look(); lock (gate) { found = how; Settle(); } continue; }
                Spot room = said == Answer.Full ? pc.Spot(kept.Folder) : null;
                // Docker answers: only now everything it has can be seen. A new server is not put beside another without being asked for.
                Standing all = said == Answer.Ok && work == Work.Docker && !Its ? pc.Look() : null;
                lock (gate)
                {
                    if (said == Answer.Ok)
                    {
                        done.Add(work); if (all == null) continue; found = all; if (!Permits) done.Add(Work.Permission);
                        if (stopping || closed || !Unasked) continue; Linger(); if (stopping || closed) continue; worker = null; asking = false; Asks0(); return false;
                    }
                    if (said == Answer.Restart || said == Answer.RestartForDocker) Linger();
                    if (said == Answer.Full) spot = room; Write("Stopped (" + said + ")"); worker = null; if (said == Answer.Refused && work == Work.Permission) { kept.Begun = false; pc.Remembered = kept; } if (closed || stopping) return false; asking = false;
                    if (said == Answer.Restart || said == Answer.RestartForDocker) { problem = said; at = At.Restart; } else if (said == Answer.Bios) at = At.Bios; else Fail(said); return false;
                }
            }
        }

        void Account()
        {
            bool first = true, fresh; int silent = 0; lock (gate) fresh = !Its;
            while (true)
            {
                // An older RomM is of no use with an account either.
                bool? has = pc.HasAccount(); if (has == false && first && pc.Look().TooOld != null) break; silent = has == null ? silent + 1 : 0;
                lock (gate)
                {
                    if (closed || stopping) { worker = null; return; }
                    if (silent >= 5) { worker = null; done.Remove(Work.Docker); done.Remove(Work.RomM); Fail(Answer.DockerClosed); return; }
                }
                if (has == true) break;
                if (has == false && first) { first = false; fresh = true; lock (gate) if (at != At.Account) Linger(); lock (gate) if (closed || stopping) { worker = null; return; } bool there = pc.Open(Thing.Account); lock (gate) { opened = there; over = false; if (at != At.Stop) at = At.Account; } }
                lock (gate) if (!closed && !stopping) Monitor.Wait(gate, Every);
            }
            Standing all = pc.Look(); lock (gate) { if (!closed && !stopping) Linger(); if (closed || stopping) { worker = null; return; } }
            // The shortcut is made before the page says that the server is ready, and while the window is free to go on.
            if (all.TooOld == null) pc.Shortcut();
            lock (gate) { worker = null; if (closed || stopping) return; found = all; kept.Begun = false; pc.Remembered = kept; at = At.Ready; if (fresh) made = kept.Folder; }
        }

        /// <summary>What Windows still asks, or still does with administrator rights, is not wanted any more.</summary>
        void TakeBack() { pc.Wants = false; if (worker != null && (now == Work.Permission || now == Work.Virtualization)) taken = true; if (now == Work.Permission) { kept.Begun = false; pc.Remembered = kept; } }

        void Fail(Answer why) { problem = why; at = At.Problem; details = why == Answer.Failed; }

        static string Told(Work work) { switch (work) { case Work.Permission: return "Requesting permission"; case Work.Virtualization: return "Enabling virtualization"; case Work.Docker: return "Installing Docker"; case Work.RomM: return "Starting RomM"; default: return "Setting up network"; } }
        // People show it to others: the name of the Windows user is not in it.
        static readonly string home = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile), user = Environment.UserName;
        internal static string Clean(string line) { if (home.Length > 3) line = Regex.Replace(line, Regex.Escape(home), "%USERPROFILE%", RegexOptions.IgnoreCase); return user.Length < 2 ? line : Regex.Replace(line, @"(?<![\w])" + Regex.Escape(user) + @"(?![\w])", "(user)", RegexOptions.IgnoreCase); }
        void Write(string line) { lock (gate) { written.Add(DateTime.Now.ToString("HH:mm:ss", CultureInfo.InvariantCulture) + "  " + Clean(line)); pc.Log(written[written.Count - 1]); if (written.Count > 500) written.RemoveAt(0); } }

        // ---- what the player does ----

        /// <summary>Whether closing the window has to be asked for first: something is at work. The page that asks is then there.</summary>
        public bool AsksToClose() { lock (gate) { if (worker == null || stopping || (at != At.Permission && at != At.Building)) return false; asking = thenClose = true; return true; } }

        /// <summary>A button, a card, a switch or a link was pressed, by its name.</summary>
        public void Press(string what)
        {
            Action after = null;
            lock (gate)
            {
                if (asking) { if (what == "Continue") { asking = thenClose = false; Monitor.PulseAll(gate); } else if (what == "Stop") { asking = false; stopping = true; TakeBack(); at = Its ? At.Stopped : At.Next; Monitor.PulseAll(gate); if (thenClose) after = Closes; } }
                else switch (at)
                {
                    case At.Folder:
                        if (what == "Back") after = Leaves; else if (what == "Change") after = Choose;
                        else if (what == "Next") { if (found.Fit != Answer.Ok) { Fail(found.Fit); break; } Settle(); if (Question() == null) after = Leads(); else at = At.Already; }
                        break;
                    case At.Already:
                        if (what == "Back") at = At.Folder; else if (what == Server0 && found.Server == null) after = Choose; else if (what == Server0) { kept.Folder = found.Server; Access0(); Settle(); after = Leads(); } else if (what == Fresh) { kept.Folder = spot.Folder; kept.Beside = There0; Access0(); Settle(); at = At.Next; } else if (what == "Use existing Docker" || what == "Install Docker Desktop") { kept.OwnDocker = what != "Use existing Docker"; at = At.Next; }
                        break;
                    case At.Next:
                        if (what == "Back") at = At.Folder; else if (what == "Options") Options0(); else if (what == Terms) kept.Agreed = !kept.Agreed; else if (what == "View") after = delegate { pc.Open(Thing.Terms); }; else if (what == Main) after = Go;
                        break;
                    case At.Options: if (what == "Back") after = Chosen(); else if (what == "Open folder") after = Shows0(); else if (what == "Start with Windows") kept.StartWithWindows = !kept.StartWithWindows; else if (what == Access) { kept.Handhelds = !kept.Handhelds; if (!Its) wish = kept.Handhelds; Settle(); } break;
                    // Windows' question stays on the screen. A Yes that comes later changes nothing.
                    // What the look finds after that is dropped.
                    case At.Looking: if (what == "Back") { turn++; after = Leaves; } break;
                    case At.Permission: if (what == "Cancel" && allowing) { turn++; allowing = false; pc.Wants = false; at = At.Ready; } else if (what == "Cancel") { stopping = true; TakeBack(); at = At.Next; } break;
                    case At.Building: if (what == "Cancel") asking = true; else if (what == "Show Docker") after = delegate { pc.Open(Thing.Docker); }; break;
                    case At.Restart: if (what == "Later") after = Closes; else after = delegate { Restarts(false); }; break;
                    case At.Bios: if (what == "Back") { pc.Wants = false; at = At.Next; } else after = delegate { kept.SawBios = true; pc.Remembered = kept; Restarts(true); }; break;
                    case At.Account: if (what == "Close") after = Closes; else if (what == "Copy" || what == "Copied") { copied = DateTime.UtcNow; string text = found.Here; after = delegate { Clip(text); }; } else after = delegate { bool there = pc.Open(Thing.Account); lock (gate) opened = there; }; break;
                    case At.Stopped:
                        if (what == "Back") after = Leaves; else if (what == "Options") Options0(); else if (what == "Start server") after = Go; else if (what == "Open folder") after = Shows0();
                        break;
                    case At.Ready:
                        if (what == "Back") after = Leaves; else if (what == "Try again") after = Again; else if (what == "RomM guide") after = delegate { pc.Open(Thing.Guide); }; else if (what == "Options") Options0(); else if (what == "Transfer games") after = Copies; else if (what == "Copy" || what == "Copied") { copied = DateTime.UtcNow; string text = Address; after = delegate { Clip(text); }; }
                        else if (what == "Open folder") after = Shows0(); else if (what == "Allow") after = Allows;
                        break;
                    case At.Problem: after = Solve(what); break;
                }
            }
            if (after != null) after();
        }

        /// <summary>Windows is asked to let handhelds in. Until it was answered the page says that it waits, and the player can take it back.</summary>
        void Allows()
        {
            int mine; lock (gate) { mine = ++turn; refusedAllow = false; allowing = pc.Wants = true; at = At.Permission; }
            Beside(delegate { Answer said = pc.Allow(kept); Standing all = pc.Look(); lock (gate) { if (mine != turn) return; found = all; allowing = false; refusedAllow = said != Answer.Ok; at = At.Ready; } });
        }

        /// <summary>The same server is looked at once more.</summary>
        void Again()
        {
            int mine; string its; lock (gate) { mine = ++turn; at = At.Looking; its = Where; }
            Beside(delegate { Standing all = pc.Look(its); Action after; lock (gate) { if (mine != turn) return; found = all; Access0(); Settle(); after = Leads(); } if (after != null) after(); });
        }

        Action Shows0() { string folder = Where; return delegate { bool there = pc.OpenFolder(folder); lock (gate) noFolder = !there; }; }

        void Options0() { noFolder = false; optionsOf = at; hadWindows = kept.StartWithWindows; hadHandhelds = kept.Handhelds; at = At.Options; }
        /// <summary>Back from the options. On the way to a start they only count for it. A server that runs is told: who can reach it by starting it anew, the start with Windows without that.</summary>
        Action Chosen()
        {
            at = optionsOf; if (at == At.Next) return null; bool access = kept.Handhelds != hadHandhelds, windows = kept.StartWithWindows != hadWindows; if (access || windows) pc.Remembered = kept;
            if (at == At.Ready && access) { found.OnlyHere = !kept.Handhelds; done.Remove(Work.RomM); done.Remove(Work.Network); if (Permits) done.Remove(Work.Permission); return Go; }
            if (!windows) return null; return delegate { Beside(delegate { pc.Do(Work.Network, kept, Write); }); };
        }

        Action Solve(string what)
        {
            if (what == "Back") { at = Its ? At.Stopped : found.Fit != Answer.Ok ? At.Folder : At.Next; return null; }
            if (what == "Details") { details = true; return null; }
            if (what == "Copy" || what == "Copied") { copied = DateTime.UtcNow; string all = string.Join("\r\n", written.ToArray()); return delegate { Clip(all); }; }
            if (what == "Open log") return delegate { pc.Open(Thing.Log); };
            switch (what)
            {
                case "Close": return Closes; case "Windows Update": return delegate { pc.Open(Thing.Update); }; case "Show Docker": return delegate { pc.Open(Thing.Docker); };
                // The page that says what a restart does comes first, and has a button of its own.
                case "Restart now": problem = Answer.RestartForDocker; at = At.Restart; return null;
                case "Switch": return delegate { Beside(delegate { Answer said = pc.SwitchDocker(); if (said == Answer.Ok) Go(); else lock (gate) Fail(said); }); };
                default: return Go;
            }
        }

        /// <summary>How long after a restart was asked for Windows is still given, in milliseconds.</summary>
        public int Leaves0 = 60000;
        void Restarts(bool intoBios)
        {
            lock (gate) { refusedRestart = false; pc.Wants = true; }
            Beside(delegate
            {
                At from; lock (gate) from = at; Answer said = pc.Restart(intoBios);
                // Another program can hold it up. Whoever is still here after a while is told.
                if (said == Answer.Ok) { lock (gate) if (!closed) Monitor.Wait(gate, Leaves0); }
                lock (gate) { if (closed || at != from) return; if (said == Answer.Refused || said == Answer.Forbidden) Fail(said); else refusedRestart = true; }
            });
        }

        void Choose()
        {
            string chosen = Asks(); if (chosen == null) return; int mine; At from; lock (gate) { mine = ++turn; from = at; }
            Beside(delegate
            {
                // A folder with a server in it is looked at like one that was found at the beginning.
                Spot its = pc.Spot(chosen); Standing all = its.Is == SpotIs.Server ? pc.Look(its.Folder) : null;
                Action after = null; lock (gate) { if (mine != turn || at != from) return; spot = its; kept.Folder = its.Folder; if (all != null) found = all; Access0(); Settle(); if (from == At.Already) { if (Its) after = Leads(); else at = At.Folder; } } if (after != null) after();
            });
        }

        public void Dispose() { lock (gate) { closed = true; pc.Wants = false; Monitor.PulseAll(gate); } }

        // ---- what stands on each page ----

        const string Terms = "Accept Docker terms";
        const string Main = "Install";
        /// <summary>Where the server really is: a server that was found says it itself.</summary>
        string Where { get { return found.Server ?? kept.Folder; } }
        string Address { get { return kept.Handhelds && found.Address != null ? found.Address : found.Here; } }
        bool WasCopied { get { return (DateTime.UtcNow - copied).TotalSeconds < 2; } }
        int Lights { get { return (done.Contains(Work.Virtualization) ? 1 : 0) + (done.Contains(Work.Virtualization) && (done.Contains(Work.Docker)) ? 1 : 0) + (done.Contains(Work.RomM) ? 2 : 0); } }

        public Guide Show()
        {
            lock (gate)
            {
                if (asking) return Stop();
                switch (at)
                {
                    case At.Looking: return Looks0();
                    case At.Folder: return Folder0();
                    case At.Already: return Already();
                    case At.Next: return Next0();
                    case At.Options: { Guide g = new Guide { Title = "Options", Under = Its && !found.Ours ? "Recommended: on" : "Recommended: both on", Says = "Good as they are." }.Switch("Start with Windows", "On: server starts at sign-in\nOff: manual start in Set up server", kept.StartWithWindows); if (!Its || found.Ours) g.Switch(Access, "On: devices on the home network\nOff: this PC only", kept.Handhelds); if (optionsOf == At.Ready) { g.Label("Server location").Field(Where, "Open folder"); if (noFolder) g.Warn("Folder not found"); } return g.Foot(null, false, "Back"); }
                    case At.Permission: if (allowing) return Waits(new Guide { Says = "One more door to open.", Lights = 4, Wired = true }); return Waits(new Guide { Says = "Say yes, and I begin." });
                    case At.Building: return Building();
                    case At.Restart: { Guide g = new Guide { Title = "Restart required", Under = problem == Answer.Restart ? "Completes virtualization setup" : "Required by Docker", Says = "I\u2019ll keep my place.", Lights = 1 }.Row("1", "Save open work", "Restart closes all programs").Row("2", "Select Restart", "Shut down is not sufficient").Row("3", "Reopen PixelRelay Helper", "Select Set up server to continue"); if (refusedRestart) g.Warn("Restart failed \u00B7 Use the Start menu"); return g.Foot("Restart now", true, "Later"); }
                    case At.Bios: { Guide g = new Guide { Title = kept.SawBios ? "Virtualization still disabled" : "Virtualization disabled", Under = "Change required in BIOS settings", Says = "I\u2019ll wait here." }.Row("1", "Take a photo of this page", "Not available during restart").Row("2", "Select Restart", found.OpensBios ? "Opens BIOS settings" : "Press the key shown at startup \u00B7 Often F2, F10 or Del").Row("3", "Enable virtualization", "Possible names: Intel VT-x, AMD SVM").Row("4", "Save and exit", "Then reopen PixelRelay Helper"); if (refusedRestart) g.Warn("Restart failed \u00B7 Use the Start menu"); else g.Hint("Save open work \u00B7 Restart closes all programs").Hint("Have the BitLocker recovery key ready before restarting"); return g.Foot("Restart", true, "Back"); }
                    case At.Account: { Guide g = new Guide { Live = "account", Title = "Create RomM account", Under = opened ? "Continue in the browser" : "Browser not opened \u00B7 Open this address", Says = "Take your time.", Lights = 4, Wired = true }; if (!opened) g.Field(found.Here, WasCopied ? "Copied" : "Copy"); g.Row("1", "Select consoles", "Consoles with games").Row("2", "Set username and password", "Not visible to PixelRelay"); if (over) g.Row(Mark.Done, "Account", "Created"); else g.Row(Mark.Works, "Waiting for account", "If the browser was closed, select Open again"); return g.Foot("Open again", !opened, "Close"); }
                    case At.Stopped: { Guide g = new Guide { Title = "Server stopped", Under = "RomM on this PC", Says = "It sleeps." }.Label("Server location").Field(Where, "Open folder"); if (noFolder) g.Warn("Folder not found"); return g.Foot("Start server", true, "Back", "Options"); }
                    case At.Ready: return Ready();
                    default: return Problem();
                }
            }
        }

        static Guide Waits(Guide g) { g.Title = "Permission required"; g.Under = "Windows security prompt"; return g.Row(Mark.Works, "Waiting for permission", "Prompt may be behind another window").Foot("Cancel", false); }

        /// <summary>While it is looked how the PC stands. How far that is, nobody knows.</summary>
        internal static Guide Looks0() { return new Guide { Live = "looking", Title = "Set up server", Under = "Looking for a server", Says = "One moment." }.Row(Mark.Works, "Checking this PC", "Docker and existing server").Foot(null, false, "Back"); }

        /// <summary>The page the program opens with.</summary>
        public static Guide First() { return new Guide { Title = "PixelRelay Helper", Under = "Server and games", Says = "Hi, I\u2019m Disko." }.Card("Server", "Set up server", "On this PC").Card("Network", "Connect server", "Existing RomM server").Card("Cartridge", "Transfer games", "PC, handheld and server"); }

        Guide Already()
        {
            string what = Question(); Guide g = new Guide { Title = what, Under = what == Another ? "Select Docker" : what == Old ? "Folder and password missing" : "Select server", Says = "Look what I found." }.Foot(null, false, "Back");
            if (what == Another) return g.Choice("Use existing Docker", "No installation", "Select").Choice("Install Docker Desktop", "Separate", "Select");
            if (what == Old) return g.Choice(Fresh, "Starts empty \u00B7 Previous data is kept but not used", "Select").Choice(Server0, "Select server location", "Change");
            return g.Choice(Server0, found.Server + " \u00B7 No changes", "Select").Choice(Fresh, "Separate folder", "Select");
        }

        /// <summary>Below the first a drive is too full to go on; below the second its room is said in orange.</summary>
        const long TooLittle = 5L << 30, Little = 20L << 30;

        Guide Folder0()
        {
            Guide g = new Guide { Title = "Server location", Under = "Storage for games and saves", Says = "I\u2019ll build it for you." }.Label("Folder").Field(spot.Folder, "Change").Foot("Next", true, "Back"); string room = spot.Free == long.MaxValue ? null : Words.Size(spot.Free) + " free", warns = null, first = null; bool ends = true, tight = spot.Free < Little;
            switch (spot.Is)
            {
                case SpotIs.New: first = "New folder"; break; case SpotIs.Server: first = "Existing server \u00B7 Settings kept"; room = null; break;
                case SpotIs.OtherProgram: warns = "Folder in use by another server"; break; case SpotIs.Network: warns = "Network folder not supported"; break; case SpotIs.Removable: warns = "Removable drive not supported"; break;
                case SpotIs.NoRight: warns = "No write access"; break; case SpotIs.NotThere: warns = "Folder not found"; break;
                case SpotIs.OnlySmallFiles: warns = "File size limit: 4 GB"; ends = false; break; case SpotIs.OneDrive: warns = "OneDrive folder \u00B7 Games would be uploaded"; ends = false; break;
            }
            // A server that is there needs no more room than it has.
            bool docker = !found.Docker && spot.Is != SpotIs.Server, elsewhere = !(spot.Folder ?? "").StartsWith(spot.DockerDrive, StringComparison.OrdinalIgnoreCase); string dockers = "Low disk space on " + spot.DockerDrive + " \u00B7 " + Words.Size(spot.DockerFree) + " free \u00B7 Docker location";
            // Another folder is no help where it is the room for Docker itself that is missing.
            if (docker && !elsewhere && spot.DockerFree < TooLittle) { warns = dockers; ends = true; first = null; } else if (spot.Is == SpotIs.New && spot.Free < TooLittle) { warns = "Not enough storage \u00B7 " + Words.Size(spot.Free) + " free \u00B7 Select another folder"; first = null; }
            if (first != null) { if (room == null || !tight) g.Hint(first + (room == null ? "" : " \u00B7 " + room)); else { g.Hint(first); g.Warn("Low disk space \u00B7 " + room); } }
            if (docker && elsewhere && spot.DockerFree != long.MaxValue)
            {
                string says = "Docker location: " + spot.DockerDrive + " \u00B7 " + Words.Size(spot.DockerFree) + " free"; if (spot.DockerFree >= Little) g.Hint(says); else if (spot.DockerFree >= TooLittle) g.Warn(says); else if (warns == null || !ends) { warns = dockers; ends = true; }
            }
            if (warns != null) { g.Warn(warns); g.Says = "Another one, maybe?"; g.Can = !ends; }
            if (found.LittleMemory > 0) g.Hint("Memory: " + Words.Size(found.LittleMemory) + " \u00B7 Server may be slow");
            return g;
        }

        /// <summary>One of the four steps. The two of a page are counted from 1.</summary>
        Bit Step0(int step, Mark mark, bool faint, string finishing = null, string goes = null) { bool there = mark == Mark.Done; return new Bit { Kind = BitKind.Row, Mark = mark, Number = (step % 2 + 1).ToString(), Faint = faint, Text = there || finishing != null ? Rows[step][0] : Deeds[step], Under = finishing ?? (there ? There1[step] : goes ?? Rows[step][1]) }; }

        Guide Next0()
        {
            bool docker = HasDocker, ends = stopping && worker != null && now != Work.Permission, second = ends ? two : OnTwo, romm = done.Contains(Work.RomM), virtual0 = done.Contains(Work.Virtualization);
            Guide g = new Guide { Title = "Installation steps", Says = "I do the heavy lifting.", Lights = (virtual0 ? 1 : 0) + (virtual0 && docker ? 1 : 0), Under = Permits && found.AsksForAdministrator ? "Administrator password required" : Permits ? "Administrator permission required" : "Ready to install" };
            // What still runs after Stop comes to its end where it was.
            if (!second)
            {
                g.Bits.Add(ends && now == Work.Virtualization ? Step0(0, Mark.Works, false, "Finishing in Windows") : Step0(0, virtual0 ? Mark.Done : Mark.Number, false)); Bit it = ends && now == Work.Docker ? Step0(1, Mark.Works, false, "Finishing in Windows") : Step0(1, docker ? Mark.Done : Mark.Number, false);
                if (it.Mark == Mark.Number) { it.Agree = Terms; it.On = kept.Agreed; it.Buttons = new[] { "View" }; g.Can = kept.Agreed; } g.Bits.Add(it);
            }
            else
            {
                g.Bits.Add(ends ? Step0(2, Mark.Works, false, "Finishing in Docker") : Step0(2, romm ? Mark.Done : Mark.Number, false)); g.Bits.Add(Step0(3, Mark.Number, false));
            }
            return g.Foot(Main, true, "Back", "Options");
        }

        Guide Building()
        {
            Asking asks = pc.DockerAsks; if (asks == Asking.Start) return new Guide { Title = "Docker paused", Under = "Resume in Docker window", Says = "Then I go on.", Lights = 2 }.Foot("Show Docker", true, "Cancel");
            // Docker does not answer yet, and its window is open: it may ask something there. That it does is not known, so it is not said.
            if (asks == Asking.Window) { Guide open = new Guide { Title = starts ? "Starting server" : "Installing server", Under = "See Docker window", Says = "Then I go on.", Lights = 2 }.Row(Mark.Works, "Starting Docker", Rows[1][1]); open.Bits.Add(new Bit { Kind = BitKind.Row, Text = "Sign-in", Under = "Can be skipped" }); return open.Foot("Show Docker", true, "Cancel"); }
            if (asks != Asking.Nothing) return new Guide { Title = "Docker action required", Under = "See Docker window", Says = "Then I go on.", Lights = 2 }.Row("1", "Terms", "Accept to continue").Row("2", "Sign-in", asks == Asking.OrderedSignIn ? "Required by the organization" : "Can be skipped").Foot("Show Docker", true, "Cancel");
            if (starts) return Starting();
            bool virtual0 = done.Contains(Work.Virtualization) || (over && now == Work.Virtualization), docker = now != Work.Docker ? HasDocker : over;
            Guide g = new Guide { Live = two ? "RomM" : "Docker", Title = "Installing server", Says = now == Work.Docker && !two ? "Carrying Docker in." : now == Work.RomM || now == Work.Network ? "Carrying RomM in." : "Getting things ready.", Lights = now == Work.Network ? 3 : two ? 2 : virtual0 ? 1 : 0 }; g.Carries = !g.Says.StartsWith("Getting");
            g.Under = "";
            string goes = now == Work.Virtualization ? "Installing Windows components" + ((DateTime.UtcNow - began).TotalMilliseconds >= Still && !over ? " \u00B7 Windows still working" : "") : (now == Work.Docker) != two && pc.Doing != Doing.Nothing ? pc.Doing.ToString() : null;
            if (!two) { g.Bits.Add(Step0(0, virtual0 ? Mark.Done : Mark.Works, false, null, goes)); g.Bits.Add(Step0(1, docker ? Mark.Done : now == Work.Docker ? Mark.Works : Mark.Number, !docker && now != Work.Docker, null, now == Work.Docker ? goes : null)); if (now == Work.Docker && !over && !found.OrderedSignIn) g.Note("Docker may ask for a sign-in \u00B7 Can be skipped"); }
            else { g.Bits.Add(Step0(2, over ? Mark.Done : Mark.Works, false, null, goes)); g.Bits.Add(Step0(3, Mark.Number, true)); }
            return g.Foot("Cancel", false);
        }

        /// <summary>A server that is there: each part says when it answers. The address is the last, and it is looked at until the end.</summary>
        Guide Starting()
        {
            int row = now == Work.RomM ? 1 : now == Work.Network ? 2 : 0; string[] doing = { "Starting Docker", "Starting RomM", "Checking server address" };
            Guide g = new Guide { Live = "starting", Title = "Starting server", Under = doing[row], Says = "Getting things ready.", Lights = row + 1 };
            string[][] all = { Rows[1], Rows[2], new[] { "Server address", "For browser and handheld" } };
            for (int i = 0; i < 3; i++) { bool runs = i < row || (over && i == row); g.Bits.Add(new Bit { Kind = BitKind.Row, Mark = runs ? Mark.Done : i == row ? Mark.Works : Mark.Number, Number = (i + 1).ToString(), Text = all[i][0], Under = runs ? "Running" : all[i][1], Faint = i > row }); }
            return g.Foot("Cancel", false);
        }

        Guide Stop()
        {
            Guide g = new Guide { Title = "Stop installation?", Under = "Can be resumed at any time", Says = "Shall I stop?", Lights = Lights };
            if (done.Contains(Work.Virtualization)) g.Row(Mark.Done, "Virtualization", "Remains enabled"); if (done.Contains(Work.Docker)) g.Row(Mark.Done, "Docker", "Remains installed"); if (done.Contains(Work.RomM)) g.Row(Mark.Done, "RomM", "Remains installed");
            if (worker != null && !done.Contains(now)) switch (now) { case Work.Virtualization: g.Row(Mark.Works, "Virtualization", "Finishing in Windows"); break; case Work.Docker: if (found.Docker) g.Row(Mark.Works, "Docker", "Start continues"); else g.Row(Mark.Works, "Docker", "Installation completes in Windows"); break; case Work.RomM: g.Row(Mark.Works, "RomM", "Downloaded files remain"); break; }
            return g.Foot("Continue", true, "Stop");
        }

        Guide Ready()
        {
            // The app would refuse it, after all the games were copied.
            if (found.TooOld != null) return Connect.TooOld(found.TooOld, "Server location", Where, noFolder);
            // While Windows keeps handhelds out there is one thing to do, and nothing leads past it.
            if (kept.Handhelds && (found.PublicNetwork != null || found.KeptOut))
            {
                Guide shut = new Guide { Title = "Handheld access blocked", Under = "Server ready", Says = "One more door to open.", Lights = 4, Wired = true }.Foot("Allow", true, "Back", "Options");
                if (found.PublicNetwork != null) shut.Row(Mark.None, "Public network", "\u201C" + found.PublicNetwork + "\u201D \u00B7 Select Allow only on a home network"); else shut.Row(Mark.None, "Windows firewall", "Handhelds blocked"); return refusedAllow ? shut.Warn("Change failed") : shut.Hint("Access on this PC: available");
            }
            // A new server waits for its first handheld, and that comes before any games. One that was ready before is opened for the games.
            bool next = made != null && Same(made, Where) && kept.Handhelds && found.Address != null; Guide g = new Guide { Title = "Server ready", Leads = next, Says = next ? "I\u2019ll wait here." : "Now, your games.", Lights = 4, Wired = true }.Foot("Transfer games", !next, "Back", "Options"); string copy = WasCopied ? "Copied" : "Copy";
            if (!kept.Handhelds) { g.Under = "Access: this PC only"; g.Label("Server address on this PC").Field(found.Here, copy); }
            else if (found.Address == null) { g.Under = "No network connection"; g.Label("Server address on this PC").Field(found.Here, copy); }
            else { g.Under = next ? "Next: continue in the PixelRelay app" : "RomM on this PC"; g.Label("Server address").Field(found.Address, copy).Hint("If the server is not found, enter this address in PixelRelay"); }
            if (kept.Handhelds && found.Address != null && found.Guard != null) g.Hint("If still not found: allow port " + found.Address.Substring(found.Address.LastIndexOf(':') + 1) + " in " + found.Guard);
            if (!kept.StartWithWindows) g.Hint("After a restart: start in Set up server"); g.Hint(next ? "Server setup complete \u00B7 You can switch to your handheld" : "Server setup complete"); return kept.Handhelds ? g.Note("Keep PC on and signed in \u00B7 Required for save sync") : g;
        }

        Guide Problem()
        {
            string[] says; Guide g = new Guide { Lights = Lights }; bool known = Known.TryGetValue(problem, out says);
            if (known) { g.Title = says[0]; g.Under = says[1] ?? found.Why; g.Says = says[3]; if (problem == Answer.Full) g.Under = spot.DockerDrive + " \u00B7 Docker location" + (spot.DockerFree == long.MaxValue ? "" : " \u00B7 " + Words.Size(spot.DockerFree) + " free"); if (problem == Answer.NoInternet) g.Under = "Installation paused at " + (now == Work.Virtualization ? "Virtualization" : now == Work.Docker ? "Docker" : "RomM"); } else { g.Title = "Installation error"; g.Under = Broken(now) + " \u00B7 Games unchanged"; g.Says = "Hm. That is new to me."; }
            if (details)
            {
                g.Bits.Add(new Bit { Kind = BitKind.Log, Text = string.Join("\n", Reasons().ToArray()) }); g.Bits.Add(new Bit { Kind = BitKind.Buttons, Buttons = new[] { WasCopied ? "Copied" : "Copy", "Open log" } });
            }
            // Before anything was done there is nothing to read about it.
            return details || found.Fit != Answer.Ok ? g.Foot(known ? says[2] : "Try again", true, "Back") : g.Foot(known ? says[2] : "Try again", true, "Back", "Details");
        }
        /// <summary>The last things that were written down, the newest first. Before that it stopped stands why.</summary>
        IEnumerable<string> Reasons() { List<string> last = written.Skip(Math.Max(0, written.Count - 4)).Reverse().ToList(); if (last.Count > 1 && last[0].Contains("  Stopped (")) { string why = last[1]; last[1] = last[0]; last[0] = why; } return last; }
        string Broken(Work work) { switch (work) { case Work.Virtualization: return "Virtualization setup failed"; case Work.Docker: return found.Docker ? "Docker start failed" : "Docker installation failed"; case Work.RomM: return "RomM start failed"; case Work.Network: return "Network setup failed"; default: return "Permission request failed"; } }
    }
}
