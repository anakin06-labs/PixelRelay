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

    public enum BitKind { Card, Label, Field, Hint, Warn, Row, Agree, Progress, Log, Buttons }

    /// <summary>One part of a page, from the top down.</summary>
    public sealed class Bit
    {
        public BitKind Kind; public string Icon, Text, Under, Number; public Mark Mark; public bool Faint;
        /// <summary>The words on its buttons, for a link what it says.</summary>
        public string[] Buttons = new string[0];
        /// <summary>For a switch or a tick, whether it is on.</summary>
        public bool? On; public double Far;
        public override string ToString() { return string.Join("|", new object[] { Kind, Icon, Text, Under, Number, Mark, Faint, string.Join(",", Buttons), On, Far }.Select(o => o == null ? "" : o.ToString()).ToArray()); }
    }

    /// <summary>A page with Disko at its left.</summary>
    public sealed class Guide
    {
        public string Title, Under = "", Says; public int Lights; public bool Carries, Wired; public List<Bit> Bits = new List<Bit>();
        /// <summary>The buttons at the foot: those at the left, and the one at the right.</summary>
        public string[] Left = new string[0]; public string Right; public bool RightIsMain = true, Can = true;

        Guide Add(Bit one) { Bits.Add(one); return this; }
        public Guide Card(string icon, string text, string says) { return Add(new Bit { Kind = BitKind.Card, Icon = icon, Text = text, Under = says }); }
        public Guide Label(string text) { return Add(new Bit { Kind = BitKind.Label, Text = text }); }
        public Guide Field(string text, string button) { return Add(new Bit { Kind = BitKind.Field, Text = text, Buttons = new[] { button } }); }
        public Guide Hint(string text) { return Add(new Bit { Kind = BitKind.Hint, Text = text }); }
        public Guide Warn(string text) { return Add(new Bit { Kind = BitKind.Warn, Text = text }); }
        public Guide Row(string number, string text, string says) { return Add(new Bit { Kind = BitKind.Row, Mark = Mark.Number, Number = number, Text = text, Under = says }); }
        public Guide Row(Mark mark, string text, string says) { return Add(new Bit { Kind = BitKind.Row, Mark = mark, Text = text, Under = says }); }
        public Guide Choice(string text, string says, string button) { return Add(new Bit { Kind = BitKind.Row, Text = text, Under = says, Buttons = new[] { button } }); }
        public Guide Switch(string text, string says, bool on) { return Add(new Bit { Kind = BitKind.Row, Text = text, Under = says, On = on }); }
        public Guide Foot(string right, bool isMain, params string[] left) { Right = right; RightIsMain = isMain; Left = left; return this; }
        /// <summary>All that stands on it: when that is the same, the page stays as it is.</summary>
        public override string ToString() { return string.Join("\n", new object[] { Title, Under, Says, Lights, Carries, Wired, string.Join(",", Left), Right, RightIsMain, Can }.Concat(Bits.Cast<object>()).Select(o => o == null ? "" : o.ToString()).ToArray()); }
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
        /// <summary>Whether Windows has to be asked, and whether it will want the name and password of somebody else for it.</summary>
        public bool AsksForFeatures = true, AsksForNetwork = true, AsksForAdministrator;
        /// <summary>Whether that server is one PixelRelay set up, and whether it answers this PC alone.</summary>
        public bool Ours = true, OnlyHere;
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
        /// <summary>Another security program that guards this PC, by its name.</summary>
        public string Guard;
    }

    /// <summary>What the player chose, and what has to be known again when the program is opened after a restart.</summary>
    public sealed class Kept { public string Folder; public bool StartWithWindows = true, Handhelds = true, Agreed, Begun, SawBios, OwnDocker; /// <summary>The port a new server is to have, and when Windows had been started when a restart was asked for.</summary>
        public int Port; public long StartedThen; }

    /// <summary>What Docker's own window waits for.</summary>
    public enum Asking { Nothing, Answer, OrderedSignIn, Start }

    public enum Thing { Terms, Account, Docker, Update, Log }

    public interface ISetupPc
    {
        Standing Look();
        /// <summary>What a folder would be as the server's, or for the first page with none chosen: where it is, or would be.</summary>
        Spot Spot(string folder);
        /// <summary>Does one part, and what is done already it passes over. It takes as long as it takes.</summary>
        Answer Do(Work work, Kept with, Action<string> write);
        Asking DockerAsks { get; }
        /// <summary>Whether the server has an account, or null while it does not answer.</summary>
        bool? HasAccount();
        /// <summary>Lets handhelds in through a network that Windows holds for public.</summary>
        Answer Allow(Kept with);
        Answer SwitchDocker();
        /// <summary>Opens something for the player. False when that did not work.</summary>
        bool Open(Thing what);
        /// <summary>Restarts the PC, or restarts it into its own settings, for which Windows asks the player. Ok when Windows goes about it.</summary>
        Answer Restart(bool intoBios);
        void Log(string line);
        /// <summary>The PC does not go to sleep while the thread that says so is at work.</summary>
        void Awake(bool on);
        Kept Remembered { get; set; }
    }

    // ---- the pages, and what leads where ----

    public enum At { Looking, Folder, Already, Next, Options, Permission, Building, Restart, Bios, Account, Ready, Problem, Stop }

    public sealed class Setup : IDisposable
    {
        static readonly string[][] Rows = { new[] { "Turn on virtualization", "Docker needs it to run. Your PC may have to restart." }, new[] { "Install Docker", "The program your server runs in." }, new[] { "Install RomM", "The server itself. It keeps your games and saves." }, new[] { "Make your account", "You sign in to your server with it." } };

        /// <summary>What a known problem says: its title, its line, the one button, and Disko.</summary>
        static readonly Dictionary<Answer, string[]> Known = new Dictionary<Answer, string[]> {
            { Answer.CannotRun, new[] { "This PC cannot run it", null, "Close", "Not on this one." } },
            { Answer.WindowsTooOld, new[] { "Windows is too old for Docker", "Update Windows, then open PixelRelay Helper again.", "Windows Update", "I can wait." } },
            { Answer.Forbidden, new[] { "Your organization does not allow it", "Its rules for this PC stopped the installation.", "Close", "Not on this one." } },
            { Answer.Refused, new[] { "Windows needs your permission", "Nothing was changed.", "Try again", "I can wait." } },
            { Answer.NoVirtualization, new[] { "Virtualization does not start", "Another program may keep it off: a security program or an emulator.", "Try again", "I can wait." } },
            { Answer.NoInternet, new[] { "No internet", "Connect this PC to the internet, then try again. It goes on where it stopped.", "Try again", "I can wait." } },
            { Answer.OtherInstallation, new[] { "Another installation is running", "Let it end, then try again.", "Try again", "I can wait." } },
            { Answer.Full, new[] { "", "", "Try again", "I can wait." } },
            { Answer.DockerForWindows, new[] { "Docker is set to Windows programs", "Your server needs Linux programs.", "Switch", "I can wait." } },
            { Answer.DockerTooOld, new[] { "Docker is too old", "Update it in its window, then try again.", "Show Docker", "I can wait." } },
            { Answer.DockerNoEntry, new[] { "Docker does not let you in", "Sign in to Windows as the person who installed it.", "Close", "I can wait." } },
            { Answer.DockerClosed, new[] { "Docker was closed", "Your server runs in it.", "Open Docker", "I can wait." } },
            { Answer.DockerSilent, new[] { "Docker does not start", "A restart often helps.", "Restart now", "I can wait." } },
            { Answer.DownloadBusy, new[] { "Docker\u2019s download page is busy", "Try again later.", "Try again", "I can wait." } },
            { Answer.RommSilent, new[] { "Your server does not answer yet", "The first start can take longer.", "Wait longer", "I can wait." } } };

        readonly object gate = new object(); readonly ISetupPc pc; At at = At.Looking; bool asking, thenClose, details, refusedRestart, refusedAllow, opened = true; DateTime began; Answer problem;
        Standing found = new Standing(); Spot spot = new Spot { Folder = "" }; Kept kept = new Kept(); Work now; readonly HashSet<Work> done = new HashSet<Work>();
        Thread worker; bool stopping, closed; int turn; DateTime copied; readonly List<string> written = new List<string>();

        /// <summary>Told when the player leaves for the first page, closes the program, or goes on to copy games.</summary>
        public Action Leaves = delegate { }, Closes = delegate { }, Copies = delegate { };
        /// <summary>Puts a text on Windows' clipboard; asks for a folder, and gives null when none was chosen.</summary>
        public Action<string> Clip = delegate { }; public Func<string> Asks = () => null;
        /// <summary>How long between two looks for the account, in milliseconds.</summary>
        public int Every = 3000;
        /// <summary>After how long the page says that Windows is still at work, in milliseconds.</summary>
        public int Still = 180000;

        public Setup(ISetupPc pc) { this.pc = pc; }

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
                Standing all = pc.Look(); Kept before = pc.Remembered ?? new Kept(); if (all.Server != null && before.Folder == null) before.Folder = all.Server; Spot its = pc.Spot(before.Folder); bool go; if (all.Server != null) before.Handhelds = !all.OnlyHere;
                lock (gate)
                {
                    if (mine != turn) return; found = all; kept = before; spot = its; kept.Folder = its.Folder; Settle(); go = kept.Begun && !(found.Runs && found.Account);
                    at = found.Server != null && Same(found.Server, kept.Folder) ? At.Next : At.Folder;
                }
                if (go && all.Fit == Answer.Ok) Go();
            });
        }

        // What is there is not done again.
        void Settle() { done.Clear(); if (found.Virtualization) done.Add(Work.Virtualization); if (Its && found.Runs) foreach (Work one in Enum.GetValues(typeof(Work))) done.Add(one); if (!Permits) done.Add(Work.Permission); }
        /// <summary>Whether Windows has to be asked, by how the PC is and what the player chose.</summary>
        bool Permits { get { return found.AsksForFeatures || (found.AsksForNetwork && kept.Handhelds); } }
        bool Its { get { return found.Server != null && Same(found.Server, kept.Folder); } }
        const string Another = "You have another Docker", Old = "An old server\u2019s data is still in Docker", There = "You have a server already";
        /// <summary>What has to be asked before the steps are shown, or null.</summary>
        string Question() { return found.Server != null && !Same(found.Server, spot.Folder) && spot.Is != SpotIs.Server ? There : found.OldData && spot.Is != SpotIs.Server ? Old : found.OtherDocker && !found.Docker ? Another : null; }
        static bool Same(string a, string b) { return string.Equals((a ?? "").TrimEnd('\\'), (b ?? "").TrimEnd('\\'), StringComparison.OrdinalIgnoreCase); }

        void Beside(Action does) { Thread one = new Thread(delegate() { does(); }) { IsBackground = true, Name = "setting up" }; one.SetApartmentState(ApartmentState.STA); one.Start(); }

        // ---- the work ----

        void Go()
        {
            lock (gate)
            {
                stopping = asking = details = refusedRestart = false; kept.Begun = true; pc.Remembered = kept;
                // What still runs from before is not begun a second time.
                at = Page(worker != null ? now : Next()); if (worker != null) { Monitor.PulseAll(gate); return; }
                worker = new Thread(Run) { IsBackground = true, Name = "builds the server" }; worker.SetApartmentState(ApartmentState.STA); worker.Start();
            }
        }
        Work Next() { foreach (Work one in Enum.GetValues(typeof(Work))) if (!done.Contains(one)) return one; return Work.Network; }
        At Page(Work work) { return done.Count == 5 ? At.Account : work == Work.Permission ? At.Permission : At.Building; }

        void Run() { pc.Awake(true); bool all; try { all = Works(); } finally { pc.Awake(false); } if (all) Account(); }

        /// <summary>One part after the other. Whether all of them are done.</summary>
        bool Works()
        {
            foreach (Work work in Enum.GetValues(typeof(Work)))
            {
                lock (gate)
                {
                    if (done.Contains(work)) continue;
                    // While the player is asked whether to stop, nothing new begins.
                    while (asking && !closed) Monitor.Wait(gate); if (stopping || closed) { worker = null; return false; }
                    now = work; at = Page(work); began = DateTime.UtcNow;
                }
                Write(Told(work)); Answer said; try { said = pc.Do(work, kept, Write); } catch (Exception error) { if (!(error is IOException || error is UnauthorizedAccessException || error is InvalidOperationException || error is System.ComponentModel.Win32Exception || error is System.Runtime.InteropServices.COMException)) throw; Write(error.Message); said = Answer.Failed; }
                Spot room = said == Answer.Full ? pc.Spot(kept.Folder) : null;
                lock (gate)
                {
                    if (said == Answer.Ok) { done.Add(work); continue; }
                    if (said == Answer.Full) spot = room; Write("Stopped: " + said); worker = null; if (said == Answer.Refused && work == Work.Permission) { kept.Begun = false; pc.Remembered = kept; } if (closed || stopping) return false; asking = false;
                    if (said == Answer.Restart || said == Answer.RestartForDocker) { problem = said; at = At.Restart; } else if (said == Answer.Bios) at = At.Bios; else Fail(said); return false;
                }
            }
            return true;
        }

        void Account()
        {
            bool first = true; int silent = 0;
            while (true)
            {
                bool? has = pc.HasAccount(); silent = has == null ? silent + 1 : 0;
                lock (gate)
                {
                    if (closed || stopping) { worker = null; return; }
                    if (silent >= 5) { worker = null; done.Remove(Work.Docker); done.Remove(Work.RomM); Fail(Answer.DockerClosed); return; }
                }
                if (has == true) break;
                if (has == false && first) { first = false; bool there = pc.Open(Thing.Account); lock (gate) { opened = there; if (at != At.Stop) at = At.Account; } }
                lock (gate) if (!closed && !stopping) Monitor.Wait(gate, Every);
            }
            Standing all = pc.Look(); lock (gate) { worker = null; if (closed || stopping) return; found = all; kept.Begun = false; pc.Remembered = kept; at = At.Ready; }
        }

        void Fail(Answer why) { problem = why; at = At.Problem; details = why == Answer.Failed; }

        static string Told(Work work) { switch (work) { case Work.Permission: return "Asking Windows for permission"; case Work.Virtualization: return "Turning on virtualization"; case Work.Docker: return "Installing Docker"; case Work.RomM: return "Starting RomM"; default: return "Letting handhelds connect"; } }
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
                if (asking) { if (what == "Go on") { asking = thenClose = false; Monitor.PulseAll(gate); } else if (what == "Stop") { asking = false; stopping = true; at = At.Next; Monitor.PulseAll(gate); if (thenClose) after = Closes; } }
                else switch (at)
                {
                    case At.Folder:
                        if (what == "Back") after = Leaves; else if (what == "Change") after = Choose;
                        else if (what == "Next") { if (found.Fit != Answer.Ok) { Fail(found.Fit); break; } at = Question() == null ? At.Next : At.Already; Settle(); }
                        break;
                    case At.Already:
                        if (what == "Back") at = At.Folder; else if (what == "Use it") { if (Question() == Another) kept.OwnDocker = false; else kept.Folder = found.Server; Settle(); at = At.Next; } else if (what == "New one") at = At.Next; else if (what == "Install it") { kept.OwnDocker = true; at = At.Next; }
                        break;
                    case At.Next:
                        // Beside a server that runs no second one is offered.
                        if (what == "Back") { if (Its && found.Runs) after = Leaves; else at = At.Folder; } else if (what == "Options") at = At.Options; else if (what == Terms) kept.Agreed = !kept.Agreed; else if (what == "Read") after = delegate { pc.Open(Thing.Terms); }; else if (what == Main) after = Go;
                        break;
                    case At.Options: if (what == "Back") at = At.Next; else if (what == "Start with Windows") kept.StartWithWindows = !kept.StartWithWindows; else if (what == "Let my handhelds connect") { kept.Handhelds = !kept.Handhelds; Settle(); } break;
                    // Windows' question cannot be taken back; a Yes that comes later changes nothing by itself.
                    case At.Permission: if (what == "Cancel") { stopping = true; at = At.Next; } break;
                    case At.Building: if (what == "Cancel") asking = true; else if (what == "Show Docker") after = delegate { pc.Open(Thing.Docker); }; break;
                    case At.Restart: if (what == "Later") after = Closes; else after = delegate { Restarts(false); }; break;
                    case At.Bios: if (what == "Back") at = At.Next; else after = delegate { kept.SawBios = true; pc.Remembered = kept; Restarts(true); }; break;
                    case At.Account: if (what == "Close") after = Closes; else if (what == "Copy" || what == "Copied") { copied = DateTime.UtcNow; string text = found.Here; after = delegate { Clip(text); }; } else after = delegate { bool there = pc.Open(Thing.Account); lock (gate) opened = there; }; break;
                    case At.Ready:
                        if (what == "Close") after = Closes; else if (what == "Copy games") after = Copies; else if (what == "Copy" || what == "Copied") { copied = DateTime.UtcNow; string text = Address; after = delegate { Clip(text); }; }
                        else if (what == "Allow") after = delegate { lock (gate) refusedAllow = false; Beside(delegate { Answer said = pc.Allow(kept); Standing all = pc.Look(); lock (gate) { found = all; refusedAllow = said != Answer.Ok; } }); };
                        break;
                    case At.Problem: after = Solve(what); break;
                }
            }
            if (after != null) after();
        }

        Action Solve(string what)
        {
            if (what == "Back") { at = found.Fit != Answer.Ok ? At.Folder : At.Next; return null; }
            if (what == "Details") { details = true; return null; }
            if (what == "Copy" || what == "Copied") { copied = DateTime.UtcNow; string all = string.Join("\r\n", written.ToArray()); return delegate { Clip(all); }; }
            if (what == "Open log") return delegate { pc.Open(Thing.Log); };
            switch (what)
            {
                case "Close": return Closes; case "Windows Update": return delegate { pc.Open(Thing.Update); }; case "Show Docker": return delegate { pc.Open(Thing.Docker); };
                case "Restart now": return delegate { lock (gate) { problem = Answer.RestartForDocker; at = At.Restart; } Restarts(false); };
                case "Switch": return delegate { Beside(delegate { Answer said = pc.SwitchDocker(); if (said == Answer.Ok) Go(); else lock (gate) Fail(said); }); };
                default: return Go;
            }
        }

        /// <summary>How long after a restart was asked for Windows is still given, in milliseconds.</summary>
        public int Leaves0 = 60000;
        void Restarts(bool intoBios)
        {
            lock (gate) refusedRestart = false;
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
            string chosen = Asks(); if (chosen == null) return; int mine; lock (gate) mine = ++turn;
            Beside(delegate { Spot its = pc.Spot(chosen); lock (gate) if (mine == turn && at == At.Folder) { spot = its; kept.Folder = its.Folder; Settle(); } });
        }

        public void Dispose() { lock (gate) { closed = true; Monitor.PulseAll(gate); } }

        // ---- what stands on each page ----

        const string Terms = "I agree to Docker\u2019s terms";
        string Main { get { return !Its ? "Install" : found.Runs ? "Next" : "Start"; } }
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
                    case At.Looking: { Guide g = First(); g.Says = "One moment."; return g; }
                    case At.Folder: return Folder0();
                    case At.Already: return Already();
                    case At.Next: return Next0();
                    case At.Options: { Guide g = new Guide { Title = "Options", Under = Its && !found.Ours ? "You can leave it on." : "You can leave both on.", Says = "Good as they are." }.Switch("Start with Windows", "The server starts when you sign in to this PC. Off: you start it here, with Set up server.", kept.StartWithWindows); if (!Its || found.Ours) g.Switch("Let my handhelds connect", "Devices on your home network can reach the server. Off: only this PC can.", kept.Handhelds); return g.Foot(null, false, "Back"); }
                    case At.Permission: return new Guide { Title = "Windows asks you", Under = "May PixelRelay Helper change this PC?", Says = "Say yes, and I begin." }.Row(Mark.Works, "Waiting for your permission", "You do not see it? It may be behind another window.").Foot("Cancel", false);
                    case At.Building: return Building();
                    case At.Restart: { Guide g = new Guide { Title = "Restart your PC", Under = problem == Answer.Restart ? "Windows needs it to turn on virtualization." : "Docker needs it.", Says = "I\u2019ll keep my place.", Lights = 1 }.Row("1", "Save your work", "A restart closes everything that is open.").Row("2", "Restart, do not shut down", "Shutting down is not enough for this.").Row("3", "Open PixelRelay Helper again", "Choose Set up server. It goes on with Docker."); if (refusedRestart) g.Warn("Windows did not restart. Restart it yourself from the Start menu."); return g.Foot("Restart now", true, "Later"); }
                    case At.Bios: { Guide g = new Guide { Title = kept.SawBios ? "It is still off" : "Turn on virtualization", Under = "It is off in your PC\u2019s own settings, called BIOS. Only you can change it there.", Says = "I\u2019ll wait here." }.Row("1", "Press Restart", (found.OpensBios ? "Your PC restarts and opens the BIOS." : "As it starts, press the key it names. Often that is F2, F10 or Del.") + " Take a photo of this page first.").Row("2", "Look for \u201CVirtualization\u201D", "It may be called Intel VT-x or AMD SVM. Turn it on.").Row("3", "Save and exit", "Your PC restarts. Then open PixelRelay Helper again."); if (refusedRestart) g.Warn("Windows did not restart. Restart it yourself from the Start menu."); else g.Hint("Is this PC encrypted? Have its recovery key ready."); return g.Foot("Restart", true, "Back"); }
                    case At.Account: { Guide g = new Guide { Title = "Make your account", Under = opened ? "Your server opened in the browser and guides you." : "Your browser did not open. Type this address in it:", Says = "Take your time.", Lights = 4, Wired = true }; if (!opened) g.Field(found.Here, WasCopied ? "Copied" : "Copy"); g.Row("1", "Pick your consoles", "The ones you have games for.").Row("2", "Choose a name and password", "Keep them safe. PixelRelay never sees them.").Row(Mark.Works, "Waiting for your account", "The browser is closed? Press Open again."); return g.Foot("Open again", true, "Close"); }
                    case At.Ready: return Ready();
                    default: return Problem();
                }
            }
        }

        /// <summary>The page the program opens with.</summary>
        public static Guide First() { return new Guide { Title = "What do you want to do?", Under = "You can come back for the other one later.", Says = "Hi, I\u2019m Disko." }.Card("Server", "Set up server", "Make a home for your games and saves on this PC.").Card("Cartridge", "Copy games", "Between your PC, your handhelds and your server."); }

        Guide Already()
        {
            string what = Question(); Guide g = new Guide { Title = what, Under = "Which one do you want?", Says = "Look what I found." }.Foot(null, false, "Back");
            if (what == Another) return g.Choice("Use it", "Your server runs in the Docker that is there.", "Use it").Choice("Install Docker Desktop", "Both stay on this PC.", "Install it");
            if (what == Old) { g.Under = "Its folder was deleted, and with it the password for that data."; return g.Choice("Set up another", "The old data stays where it is. Nothing is deleted.", "New one"); }
            return g.Choice("Use it", "It is in " + found.Server + ". Nothing in it is changed.", "Use it").Choice("Set up another", "Both stay on this PC, each in its own folder.", "New one");
        }

        /// <summary>Below the first a drive is too full to go on; below the second its room is said in orange.</summary>
        const long TooLittle = 5L << 30, Little = 20L << 30;

        Guide Folder0()
        {
            Guide g = new Guide { Title = "Your own game server", Under = "It keeps your games and saves on this PC, and your handhelds get them from here.", Says = "I\u2019ll build it for you." }.Label("Where should it keep them?").Field(spot.Folder, "Change").Foot("Next", true, "Back"); string room = spot.Free == long.MaxValue ? null : Words.Size(spot.Free) + " free on this drive.", warns = null, first = null; bool ends = true, tight = spot.Free < Little;
            switch (spot.Is)
            {
                case SpotIs.New: first = "A new folder is made here."; break; case SpotIs.Server: first = "Your server is here already."; break;
                case SpotIs.OtherProgram: warns = "Another program\u2019s server is in this folder. Choose another folder."; break; case SpotIs.Network: warns = "Choose a drive of this PC."; break; case SpotIs.Removable: warns = "Choose a drive that stays in this PC."; break;
                case SpotIs.NoRight: warns = "You cannot write in this folder."; break; case SpotIs.NotThere: warns = "This folder is not there."; break;
                case SpotIs.OnlySmallFiles: warns = "This drive takes no file over 4 GB."; ends = false; break; case SpotIs.OneDrive: warns = "OneDrive would copy your games to the internet. Choose a folder outside it."; ends = false; break;
            }
            // A server that is there needs no more room than it has.
            bool docker = !found.Docker && spot.Is != SpotIs.Server, elsewhere = !(spot.Folder ?? "").StartsWith(spot.DockerDrive, StringComparison.OrdinalIgnoreCase); string dockers = spot.DockerDrive + " is nearly full: " + Words.Size(spot.DockerFree) + " free. Docker goes there.";
            // Another folder is no help where it is the room for Docker itself that is missing.
            if (docker && !elsewhere && spot.DockerFree < TooLittle) { warns = dockers; ends = true; first = null; } else if (spot.Is == SpotIs.New && spot.Free < TooLittle) { warns = "This drive is nearly full: " + Words.Size(spot.Free) + " free. Choose another."; first = null; }
            if (first != null) { if (room == null || !tight) g.Hint((first + " " + room).Trim()); else { g.Hint(first); g.Warn(room); } }
            if (docker && elsewhere && spot.DockerFree != long.MaxValue)
            {
                string says = "Docker itself goes on " + spot.DockerDrive + ". " + Words.Size(spot.DockerFree) + " free."; if (spot.DockerFree >= Little) g.Hint(says); else if (spot.DockerFree >= TooLittle) g.Warn(says); else if (warns == null || !ends) { warns = dockers; ends = true; }
            }
            if (warns != null) { g.Warn(warns); g.Says = "Another one, maybe?"; g.Can = !ends; }
            if (found.LittleMemory > 0) g.Hint("This PC has " + Words.Size(found.LittleMemory) + " of memory. The server may be slow.");
            return g;
        }

        Guide Next0()
        {
            Guide g = new Guide { Title = "What happens next", Says = "I do the heavy lifting.", Lights = Its && found.Runs ? 4 : 0, Wired = Its && found.Runs, Under = Its && found.Runs ? "Your server is there, and it runs." : Its ? "Your server is there. It only has to start." : (Permits && found.AsksForAdministrator ? "Windows asks for an administrator\u2019s password first. Then most" : Permits ? "Windows asks for your permission first. Then most" : "Most") + " of it runs by itself." };
            bool docker = found.Docker || done.Contains(Work.Docker);
            bool[] has = { done.Contains(Work.Virtualization), docker, Its || done.Contains(Work.RomM), Its && found.Account };
            for (int i = 0; i < 4; i++) if (stopping && worker != null && i == (int)now - 1) g.Row(Mark.Works, Rows[i][0], "This still runs to its end."); else if (has[i]) g.Row(Mark.Done, Rows[i][0], i == 0 ? "Already on." : i == 3 ? "You have one already." : "Already on this PC."); else g.Row((i + 1).ToString(), Rows[i][0], Rows[i][1]);
            if (!docker) { g.Bits.Add(new Bit { Kind = BitKind.Agree, Text = Terms, On = kept.Agreed, Buttons = new[] { "Read" } }); g.Can = kept.Agreed; }
            return Its && found.Runs ? g.Foot(Main, true, "Back") : g.Foot(Main, true, "Back", "Options");
        }

        Guide Building()
        {
            Asking asks = pc.DockerAsks; if (asks == Asking.Start) return new Guide { Title = "Docker is paused", Under = "Start it in its window.", Says = "Then I go on.", Lights = 2 }.Foot("Show Docker", true, "Cancel");
            if (asks != Asking.Nothing) return new Guide { Title = "Docker needs an answer", Under = "Look at its window. It may ask one of these.", Says = "Then I go on.", Lights = 2 }.Row("1", "To accept its terms", found.Docker ? "Docker does not run without it." : "You agreed to them before the installation.").Row("2", "To sign in", asks == Asking.OrderedSignIn ? "Your organization asks for it." : "You can skip it. Your server does not need it.").Foot("Show Docker", true, "Cancel");
            int row = now == Work.Virtualization ? 0 : now == Work.Docker ? 1 : 2; Guide g = new Guide { Title = "Building your server", Under = row == 0 && (DateTime.UtcNow - began).TotalMilliseconds >= Still ? "Windows is still working. You can keep using this PC." : "You can keep using this PC.", Says = new[] { "Getting things ready.", "Carrying Docker in.", "Carrying RomM in." }[row], Lights = now == Work.Network ? 3 : row, Carries = row > 0 };
            for (int i = 0; i < 4; i++) g.Bits.Add(new Bit { Kind = BitKind.Row, Mark = i < row ? Mark.Done : i == row ? Mark.Works : Mark.Number, Number = (i + 1).ToString(), Text = Rows[i][0], Under = Rows[i][1], Faint = i > row });
            // It goes by the parts that are over: nobody says how far one of them is.
            g.Bits.Add(new Bit { Kind = BitKind.Progress, Far = now == Work.Network ? 0.9 : new[] { 0.08, 0.4, 0.72 }[row] }); return g.Foot("Cancel", false);
        }

        Guide Stop()
        {
            Guide g = new Guide { Title = "Stop here?", Under = "You can go on later. What is done stays done.", Says = "Shall I stop?", Lights = Lights };
            if (done.Contains(Work.Virtualization)) g.Row(Mark.Done, "Virtualization is on", "It stays on."); if (done.Contains(Work.Docker)) g.Row(Mark.Done, "Docker is on this PC", "It stays there."); if (done.Contains(Work.RomM)) g.Row(Mark.Done, "RomM is on this PC", "It stays there.");
            if (worker != null && !done.Contains(now)) switch (now) { case Work.Virtualization: g.Row(Mark.Works, "Virtualization is being turned on", "Windows finishes this, also if you stop."); break; case Work.Docker: if (found.Docker) g.Row(Mark.Works, "Docker is starting", "It goes on, also if you stop."); else g.Row(Mark.Works, "Docker is being installed", "Windows finishes this, also if you stop."); break; case Work.RomM: g.Row(Mark.Works, "RomM is being installed", "What has arrived so far stays."); break; }
            return g.Foot("Go on", true, "Stop");
        }

        Guide Ready()
        {
            Guide g = new Guide { Title = "Your server is ready", Says = "Now, your games.", Lights = 4, Wired = true }.Foot("Copy games", true, "Close"); string copy = WasCopied ? "Copied" : "Copy";
            if (kept.Handhelds && found.PublicNetwork != null) { g.Under = "But your handhelds cannot reach it yet."; g.Says = "One more door to open."; g.Choice("Allow this network", "Windows treats \u201C" + found.PublicNetwork + "\u201D as public. Allow it only if this is your own network.", "Allow"); return refusedAllow ? g.Warn("Windows did not change it.") : g.Hint("On this PC it works already."); }
            if (kept.Handhelds && found.KeptOut) { g.Under = "But your handhelds cannot reach it yet."; g.Says = "One more door to open."; g.Choice("Let handhelds in", "Windows\u2019 firewall keeps them out.", "Allow"); return refusedAllow ? g.Warn("Windows did not change it.") : g.Hint("On this PC it works already."); }
            if (!kept.Handhelds) { g.Under = "Only this PC can reach it, as you chose."; g.Label("Its address on this PC:").Field(found.Here, copy); }
            else if (found.Address == null) { g.Under = "This PC is not in a network. Your handhelds reach the server once it is."; g.Label("Its address on this PC:").Field(found.Here, copy); }
            else { g.Under = "Open PixelRelay on your handheld. It looks for the server by itself."; g.Label("If it does not find it, type this address:").Field(found.Address, copy).Hint("The address can change. Set up server shows the current one."); }
            if (kept.Handhelds && found.Address != null && found.Guard != null) g.Hint("If a handheld does not find it, allow port " + found.Address.Substring(found.Address.LastIndexOf(':') + 1) + " in " + found.Guard + ".");
            return kept.StartWithWindows ? g : g.Hint("After a restart, choose Set up server to start it.");
        }

        Guide Problem()
        {
            string[] says; Guide g = new Guide { Lights = Lights }; bool known = Known.TryGetValue(problem, out says);
            if (known) { g.Title = says[0]; g.Under = says[1] ?? found.Why; g.Says = says[3]; if (problem == Answer.Full) { g.Title = spot.DockerDrive + " is full"; g.Under = "Docker goes there. Make room, then try again."; } } else { g.Title = "Something went wrong"; g.Under = Broken(now) + " Your games were not touched."; g.Says = "Hm. That is new to me."; }
            if (details)
            {
                g.Bits.Add(new Bit { Kind = BitKind.Log, Text = string.Join("\n", written.Skip(Math.Max(0, written.Count - 4)).ToArray()) }); g.Bits.Add(new Bit { Kind = BitKind.Buttons, Buttons = new[] { WasCopied ? "Copied" : "Copy", "Open log" } });
                if (!known || says[2] == "Try again") g.Hint("Trying again begins at this step.");
            }
            // Before anything was done there is nothing to read about it.
            return details || found.Fit != Answer.Ok ? g.Foot(known ? says[2] : "Try again", true, "Back") : g.Foot(known ? says[2] : "Try again", true, "Back", "Details");
        }
        static string Broken(Work work) { switch (work) { case Work.Virtualization: return "Virtualization could not be turned on."; case Work.Docker: return "Docker could not be installed."; case Work.RomM: return "RomM could not be started."; case Work.Network: return "Your handhelds could not be let in."; default: return "Windows could not be asked."; } }
    }
}
