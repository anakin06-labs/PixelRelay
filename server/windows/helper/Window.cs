// The one window. Setting up has Disko at the left and the words at the right. The games have the
// same bar at the top (from where, how far, to where), what it holds in the middle, and its buttons at the foot. A page is made from a Scene, which says how everything stands at that moment, and from nothing else.
using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Text;
using System.Globalization;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Windows.Forms;

namespace PixelRelayHelper
{
    /// <summary>What the window says.</summary>
    public static class Words
    {
        public const string Title = "PixelRelay Helper";

        public static string Number(int n) { return n.ToString("N0", CultureInfo.InvariantCulture); }
        public static string Games(int n) { return Number(n) + (n == 1 ? " game" : " games"); }
        public static string Files(int n) { return Number(n) + (n == 1 ? " file" : " files"); }

        /// <summary>A size as the app says it.</summary>
        public static string Size(long bytes)
        {
            if (bytes >= 1L << 40) return (bytes / (double)(1L << 40)).ToString("0.0", CultureInfo.InvariantCulture) + " TB";
            if (bytes >= 100L << 30) return (bytes >> 30) + " GB";
            if (bytes >= 10L << 30) return (bytes / (double)(1L << 30)).ToString("0.#", CultureInfo.InvariantCulture) + " GB";
            if (bytes >= 1L << 30) return (bytes / (double)(1L << 30)).ToString("0.0", CultureInfo.InvariantCulture) + " GB";
            if (bytes >= 1L << 20) return (bytes >> 20) + " MB";
            return bytes > 0 ? Math.Max(1, bytes >> 10) + " KB" : "0 MB";
        }

        public static string Free(long bytes) { return bytes == long.MaxValue ? "" : Size(bytes) + " free"; }
        /// <summary>The line of "Wi-Fi" for the time in which Windows' own question may be open.</summary>
        public static readonly string WindowsAsks = "Waiting for permission";
        public static string Stopped(int arrived, int total, string done) { return "Stopped \u00B7 " + Number(arrived) + " of " + Number(total) + " " + done; }
        public static string Moved(int moved, int total) { return moved == total ? Number(total) + " moved" : Number(moved) + " of " + Number(total) + " moved"; }
        public static string Copied(int arrived, int total) { return arrived == total ? Number(total) + " copied" : Number(arrived) + " of " + Number(total) + " copied"; }
    }

    /// <summary>The first page and those of the setup, from and to, which handheld, what was found and what became of it, and what is to be checked.</summary>
    public enum Page { Start, Setup, Connect, Games, Source, Move, Handhelds, Homes, Compared, Work, Check, Failed }

    /// <summary>Everything a page is made from.</summary>
    public sealed class Scene
    {
        public Page Page; public Guide Guide; public View View = new View();
        /// <summary>The folder that is not looked through, and whether the handheld is reached over Wi-Fi.</summary>
        public string Folder; public bool OnAir;
        public List<Device> Cable = new List<Device>(); public string Air; public bool NoAir, Blocked;
        /// <summary>Windows keeps the program out since it began to listen: its own question may be open.</summary>
        public bool Question;
        public string Server, Named = "RomM"; public bool Far; public long ServerFree = long.MaxValue;
        public List<Ask> Asks = new List<Ask>(); public List<Stay> Stays = new List<Stay>();
        /// <summary>The folder the games from the PC go to in the place of the server, or null.</summary>
        public string Place;
        /// <summary>The way "Organize game folders" is gone: the games go to a folder that is chosen after the source.</summary>
        public bool Organizes;
        /// <summary>On the page of the two folders: the source that is chosen, the folder the games go to or null, and why the last choice was not taken.</summary>
        public List<string> From = new List<string>(); public string To, Wrong;
        /// <summary>The files whose folder was asked for and is not there.</summary>
        public List<string> NoFolder = new List<string>();
        public List<Stick> Sticks = new List<Stick>();
        /// <summary>The page to check shows the files, and not the folders. Games were copied, and the player goes on at the handheld. Why a folder is not looked through.</summary>
        public bool Files, Several, GoesOn; public string Refused;
        /// <summary>With a handheld: its name, its games folder as it is said, the places it may keep games in, what is missing where, and what the last way came to.</summary>
        public string Hand = "", HandFolder, Came; public List<Home> Homes; public Pair Pair; public bool Searching, Lost;
        /// <summary>The way to a handheld that was chosen, or null.</summary>
        public string By;
        /// <summary>Of the places games come from the USB drive was chosen.</summary>
        public bool Drives;
    }

    public sealed partial class Window : Form
    {
        /// <summary>Its size at a display scale of 100 percent.</summary>
        public const int Wide = 784, High = 560;
        const int Margin0 = 36, Inner = Wide - 2 * Margin0, Body = 208, Foot = 484;
        // The pages with Disko: he has the left, the words the right.
        const int Beside = 280, Words1 = Wide - 36 - Beside;

        readonly Desk desk; readonly Helper helper; readonly Setup setup; readonly Connect connect; readonly Func<Scene> scene; readonly Timer timer = new Timer { Interval = 150 }, moves = new Timer { Interval = 30 }; readonly System.Diagnostics.Stopwatch since = new System.Diagnostics.Stopwatch(); readonly ToolTip tip = new ToolTip();
        readonly Bar bar = new Bar(); readonly List<Drawn> parts = new List<Drawn>();
        Scroller middle; Press main, back; string made; bool stopping, changed, asked, noAir;
        // Where the player is, what was chosen, and what is kept while a page is open.
        Page page = Page.Start; List<Ask> asks = new List<Ask>(); List<Stay> stays = new List<Stay>(); View ended;

        // Windows' own windows that this one opens. The tests answer in their place.
        /// <summary>Opens the folder of a file in Windows with the file selected. False where Windows could not.</summary>
        internal Func<string, bool> Selects = Explorer.Select;
        internal Func<string, bool, string, string[]> Folders; internal Action<string> Says, Opens; internal bool Quiet = false; internal Func<bool> Listens, Blocked = () => false; DateTime blockedAt; volatile bool blocked;
        // Whether Windows kept the program out before it listened for the first time: 0 not looked at yet, 1 no, 2 yes. Windows asks when
        // a program listens, and keeps it out until it has its answer: a no that was there before is somebody's answer, one that came after may be the open question.
        int saidNo;
        // The ticks of the first page. Whether a server on this PC is there and ready, and whether a connected server answers, in use or not: 0 not
        // looked at yet, 1 no, 2 yes. Looked at beside the window, when the first page opens and then now and then, for a server can be stopped meanwhile.
        /// <summary>For a server on this PC, by its settings file: whether handhelds are kept out of it though it is meant for them.</summary>
        internal Func<string, bool> Shut = settings => false;
        /// <summary>Whether "Set up server" would say "Server ready" for this server: RomM answers at its address with an account, and no handheld is kept out that is meant to get in.</summary>
        internal bool ReadyHere(GamesFolder its) { string at = its == null ? null : its.Address(); return at != null && connect.Ready(at) && !Shut(its.Settings()); }
        internal Func<bool> ServerHere, ServerThere; internal double LooksEvery = 10; int setUp, connected, ticking; DateTime tickedAt;
        // The question is over when the player is back from it: Windows puts it in front of this window and gives the place back with the
        // answer. One who presses "Wi-Fi" once more is back as well. What keeps the program out after that is the answer, and is said.
        bool listened, left; volatile bool answered;
        internal void Fronted(bool front)
        {
            if (!front) { if (listened && saidNo == 1) left = true; return; } if (!left) return; left = false;
            // Windows writes the answer down as the question closes: it is read a moment after that.
            System.Threading.ThreadPool.QueueUserWorkItem(delegate { System.Threading.Thread.Sleep(700); bool now = Blocked(); blocked = now; if (now) answered = true; });
        }
        protected override void OnActivated(EventArgs e) { base.OnActivated(e); Fronted(true); }
        protected override void OnDeactivate(EventArgs e) { base.OnDeactivate(e); Fronted(false); }
        void LookedBefore() { if (saidNo == 0) System.Threading.Interlocked.CompareExchange(ref saidNo, Blocked() ? 2 : 1, 0); }

        public Window(Desk desk, Helper helper, ISetupPc pc, bool find, Memory memory = null) : this()
        {
            this.memory = memory ?? new Memory(null); if (this.memory.IsUsed) { desk.Server = this.memory.Server; helper.Folder = null; } this.desk = desk; this.helper = helper; scene = Now;
            Folders = delegate(string title, bool several, string begins) { try { return PixelRelay.FolderWindow.Ask(Handle, title, several, begins); } catch (COMException) { return new string[0]; } };
            Says = delegate(string what) { MessageBox.Show(this, what, Words.Title, MessageBoxButtons.OK, MessageBoxIcon.Information); };
            Opens = delegate(string what) { try { System.Diagnostics.Process.Start(what); } catch (System.ComponentModel.Win32Exception) { } };
            Listens = delegate { return helper.TryListen(System.Net.IPAddress.Any, Helper.Port); };
            if (pc != null) setup = new Setup(pc) { Leaves = delegate { Go(Page.Start); }, Closes = delegate { asked = true; Close(); }, Ends = AfterSetup, Clip = text => Clip(text), Asks = delegate { string[] one = Folders("Select server location", false, null); return one.Length == 0 ? null : one[0]; } };
            connect = new Connect(this.memory) { Leaves = delegate { Go(Page.Start); }, Transfers = AfterConnect, Clip = text => Clip(text), Chooses = delegate { string[] one = Folders("Select RomM library", false, PixelRelay.FolderWindow.Network); return one.Length == 0 ? null : one[0]; }, Opens = delegate(string what) { bool web = what.StartsWith("http"); if (web || Directory.Exists(what)) { Opens(what); return true; } return false; } };
            // "This PC" goes where "Set up server" goes when a server is there: ready, or stopped. Both find it the same way.
            if (setup != null) { connect.OnThisPc = delegate { return pc.Look().Server; }; connect.IsHere = address => System.Threading.ThreadPool.QueueUserWorkItem(delegate { pc.Shortcut(address); }); } connect.TakesThis = delegate { if (setup == null) return; page = Page.Setup; setup.Begin(); };
            timer.Tick += delegate { Refresh0(); }; timer.Start();
            // Everything that moves is moved from here, by the time that has really passed. After a longer wait it goes on from where it was seen last.
            moves.Tick += delegate { double passed = Math.Min(0.1, since.Elapsed.TotalSeconds); since.Restart(); if (WindowState != FormWindowState.Minimized) foreach (Drawn one in Every().ToList()) one.Pass(passed); }; since.Start(); moves.Start();
            ServerThere = delegate { Server its = this.memory.Server; return its != null && connect.Answers(its.Address); }; if (find && setup != null) ServerHere = delegate { return ReadyHere(GamesFolder.Find()); };
            if (find) new System.Threading.Thread(delegate() { Server found = GamesFolder.Find(); if (desk.Server == null && found != null) Serve(found); }) { IsBackground = true }.Start();
            Refresh0();
        }

        /// <summary>A window that shows one scene and does nothing: for pictures of the pages.</summary>
        public Window(Scene one) : this() { scene = () => one; Refresh0(); }

        Window()
        {
            Text = Words.Title; try { Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch (IOException) { }
            FormBorderStyle = FormBorderStyle.None; MaximizeBox = false; StartPosition = FormStartPosition.CenterScreen; AutoScaleMode = AutoScaleMode.None; KeyPreview = true;
            BackColor = Style.Page; DoubleBuffered = true; ClientSize = new Size(Style.S(Wide), Style.S(High));
            Corner less = new Corner(false), close = new Corner(true); less.At(726, 0, 24, 40); close.At(750, 0, 34, 40); less.Click += delegate { WindowState = FormWindowState.Minimized; }; close.Click += delegate { Close(); };
            bar.At(Margin0, 52, Inner, 112); bar.MouseMove += delegate(object at, MouseEventArgs e) { Tell(bar, bar.Whole(e.X)); };
            Controls.Add(bar); Controls.Add(less); Controls.Add(close);
        }

        // The handhelds call the server's own device. Only where that is this PC do they find this program.
        void Serve(Server found) { desk.Server = found; helper.Folder = found == null || !found.Here ? null : found.Folder; }
        readonly Beside beside = new Beside(); readonly Memory memory;

        // ---- how it stands ----

        bool Air { get { return !adding && hand != null && air; } }

        Scene Now()
        {
            if (page == Page.Failed) return new Scene { Page = page, Guide = Broken() };
            // Over Wi-Fi all is as by cable, but for who does the copying. Once it is done it stays on the page when the handheld has gone.
            View view = desk.View; if (!Air && Over(view)) view = desk.View;
            if (Air && (page == Page.Work || page == Page.Check))
            {
                View by = ended ?? helper.View(hand.Name); if (by.Stage == Stage.Done) ended = by;
                if (ended == null && desk.Server != null && desk.IsMissing(desk.Server.Root)) { by.ServerGone = by.Gone = true; by.CanCopy = false; if (by.Stage == Stage.Ready) by.Stage = Stage.Stopped; }
                view = by; if (Over(view)) view = desk.View;
            }
            bool names = page == Page.Work && Air; desk.Watching = names || page == Page.Source || page == Page.Handhelds || page == Page.Homes || page == Page.Compared || (page == Page.Work && view.Gone) ? 1000 : 0;
            if (names && desk.Server != null) desk.Watch(new[] { desk.Server.Root });
            // Windows' firewall may keep this program from being reached, since somebody once said no. It is looked at beside the window, and again while the list is open.
            if (page == Page.Handhelds && searching && chosen == OnWifi && (DateTime.UtcNow - blockedAt).TotalSeconds > 3) { blockedAt = DateTime.UtcNow; System.Threading.ThreadPool.QueueUserWorkItem(delegate { blocked = Blocked(); }); }
            if (view.Stage != Stage.Copying) stopping = false;
            if (page == Page.Start && (DateTime.UtcNow - tickedAt).TotalSeconds > LooksEvery && System.Threading.Interlocked.CompareExchange(ref ticking, 1, 0) == 0) { tickedAt = DateTime.UtcNow; System.Threading.ThreadPool.QueueUserWorkItem(delegate { try { Func<bool> here = ServerHere, there = ServerThere; if (here != null) setUp = here() ? 2 : 1; connected = there != null && there() ? 2 : 1; } finally { ticking = 0; } }); }
            Picture one = helper.Look(); Server server = desk.Server;
            // The chosen folder stands for the server on the pages of the way from the PC, and on no other.
            bool toFolder = dest != null && (page == Page.Source || (page == Page.Work || page == Page.Check || page == Page.Move) && view.Way == Way.PcToServer && !Air);
            return new Scene { Page = page, Guide = page == Page.Start ? Setup.First(setUp == 2, memory.Server != null && connected == 2) : page == Page.Games ? Ways(desk.Server != null) : page == Page.Setup ? setup.Show() : page == Page.Connect ? connect.Show() : page == Page.Failed ? Broken() : null, View = view, Folder = refusedFolder, OnAir = Air, Cable = desk.Connected, Air = one.Connected ? one.Handheld : null, NoAir = noAir, Blocked = blocked && (saidNo == 2 || answered), Question = blocked && saidNo != 2 && !answered,
                Server = server == null ? null : server.Library, Named = server == null ? "RomM" : server.Short, Far = server != null && !server.Here, ServerFree = toFolder ? desk.TargetFree : desk.ServerFree, Place = toFolder ? dest : null, Organizes = organizing && page == Page.Source, From = page == Page.Source ? from.ToList() : new List<string>(), To = page == Page.Source ? dest : null, Wrong = page == Page.Source ? wrong : null, Asks = page == Page.Check && files ? new List<Ask>() : asks, Stays = page == Page.Check && !files ? new List<Stay>() : stays, NoFolder = NoFolder0(), Files = files, Several = files && several, Sticks = desk.Sticks, GoesOn = page == Page.Work ? view.Way == Way.PcToServer && view.Stage == Stage.Done && view.Arrived > 0 : brought, Refused = page == Page.Work || page == Page.Homes ? refused : null, Searching = searching, Drives = page == Page.Source && drives, By = chosen == OnWifi && server != null && !server.Here ? null : chosen,
                Hand = hand == null ? "" : hand.Name, HandFolder = handFolder == null || hand == null ? null : handFolder.Substring(Math.Min(handFolder.Length, hand.Root.Length + 1)).Replace("\\", " \\ "), Homes = page == Page.Homes ? desk.Homes : null, Pair = hand != null && !adding && (page == Page.Compared || page == Page.Work || page == Page.Check && listOf == Page.Compared) ? Compared0() : null, Came = came, Lost = Lost };
        }
        bool barShown;

        void Go(Page next) { page = next; ended = null; if (next == Page.Start) tickedAt = DateTime.MinValue; Refresh0(); }

        // ---- making a page ----

        /// <summary>What has to be the same for the parts of a page to stay as they are; only what they say changes.</summary>
        static string Kind(Scene s)
        {
            string key = s.Page + "|" + s.View.Way + "|";
            switch (s.Page)
            {
                case Page.Start: case Page.Setup: case Page.Connect: case Page.Games: case Page.Failed: return key + s.Guide.Parts;
                case Page.Handhelds: return key + s.By + "|" + string.Join(",", s.Cable.Select(d => d.Root).ToArray()) + "|" + s.Air + "|" + s.NoAir + s.Blocked + s.Question + s.Searching + s.Far;
                case Page.Homes: return key + s.Refused + "|" + (s.Homes == null ? "?" : string.Join(",", s.Homes.Select(h => h.Root + h.Free).ToArray()));
                case Page.Compared: { Pair p = s.Pair; return key + s.Lost + (p == null ? "?" + s.View.Gone : string.Join("|", new object[] { p.Up, p.UpSize, p.Down, p.DownSize, p.Both, p.ByCable, p.NotIncluded, p.Connected, p.Fits, s.GoesOn, s.Came })); }
                case Page.Source: return key + s.Organizes + "|" + string.Join("|", s.From.ToArray()) + "|" + s.To + "|" + s.Wrong + "|" + s.Named;
                case Page.Work: return key + s.Refused + "|" + s.GoesOn + "|" + s.View.Stage + s.View.Compares + "|" + s.View.MayMove + s.View.Moves + "|" + string.Join(",", Tiles(s).Select(t => t.Id).ToArray()) + "|" + (s.View.FromPc ? string.Join("|", s.View.Lots.Select(x => x.Console + "*" + x.Folder).ToArray()) : "") + "|" + s.View.Asked + "|" + s.View.Out + "|" + s.View.Have;
                case Page.Check: return key + s.Files + "|" + s.Asks.Count + "|" + s.Stays.Count + "|" + string.Join("|", s.NoFolder.ToArray());
                default: return key;
            }
        }

        static List<Tile> Tiles(Scene s) { return s.View.Tiles.Where(t => !s.View.ToHandheld || s.View.Stage == Stage.Ready || t.Ticked).ToList(); }

        /// <summary>A part of the page that is shown, by its name.</summary>
        internal Drawn Part(string name) { return parts.Concat(middle == null ? new Drawn[0] : middle.All<Drawn>()).FirstOrDefault(p => p.Name == name); }
        internal IEnumerable<Drawn> Every() { return parts.Concat(middle == null ? new Drawn[0] : middle.All<Drawn>()); }
        internal Page Here { get { return page; } }
        internal string Told { get { return bar.AccessibleName; } }
        internal Setup Setting { get { return setup; } }
        /// <summary>This PC's own address in the network.</summary>
        internal Func<string> Mine { set { connect.Mine = value; } }
        internal Connect Connecting { get { return connect; } }

        internal void Refresh0()
        {
            Scene s = scene(); string kind = Kind(s);
            if (kind != made) { made = kind; Make(s); } else if (s.Guide != null && s.Guide.Live != null) Renew(s.Guide);
            Say(s);
        }

        T Put<T>(T one, float x, float y, float w, float h) where T : Drawn { one.At(x, y, w, h); parts.Add(one); Controls.Add(one); return one; }
        Press Button(string text, bool isMain, bool small, float x, float y, EventHandler does) { Press one = Put(new Press(text, isMain, small), x, y, Press.Wide(text, small), small ? 36 : 48); one.Name = text; one.Click += does; return one; }
        /// <summary>A button whose right edge is here.</summary>
        Press ButtonTo(string text, bool isMain, bool small, float right, float y, EventHandler does, float least = 0) { Press one = Button(text, isMain, small, right - Math.Max(least, Press.Wide(text, small)), y, does); if (one.Width < Style.S(least)) one.Width = Style.S(least); return one; }
        /// <summary>A folder in one line: the middle gives way, the end stays, and a folder on another device keeps that device's name.</summary>
        static string FitFolder(string path, float room)
        {
            if (Style.Wide(path, 15, false) <= room || !path.StartsWith(@"\\")) return Style.FitPath(path, 15, false, room); int end = path.IndexOf('\\', 2); if (end < 0) return path;
            string device = path.Substring(0, end); return device + Style.FitPath(path.Substring(end), 15, false, room - Style.Wide(device, 15, false));
        }
        void Tell(Control on, string text) { if (tip.GetToolTip(on) != (text ?? "")) tip.SetToolTip(on, text); }

        void Make(Scene s)
        {
            SuspendLayout(); string had = ActiveControl is Drawn ? ActiveControl.Name : "", old = guide; bool live = lives; guide = s.Guide == null ? null : s.Guide.Title; lives = s.Guide != null && s.Guide.Live != null;
            HashSet<string> stood = new HashSet<string>(parts.Select(Same));
            foreach (Drawn one in parts) { Controls.Remove(one); one.Dispose(); } parts.Clear(); middle = null; main = back = null;
            // A window that is not shown yet calls every part of it not visible: what it shows is kept beside that.
            bar.Visible = barShown = s.Page == Page.Work || s.Page >= Page.Source && s.Page <= Page.Compared || s.Page == Page.Check;
            bool desked = Style.Desk; Style.Desk = barShown; HashSet<string> feet = new HashSet<string>(footed); footed.Clear();
            switch (s.Page)
            {
                case Page.Start: case Page.Setup: case Page.Connect: case Page.Games: case Page.Failed: MakeGuide(s.Guide); break;
                case Page.Source: MakeSource(s); break;
                case Page.Move: MakeMove(s); break;
                case Page.Handhelds: MakeHandhelds(s); break;
                case Page.Homes: MakeHomes(s); break;
                case Page.Compared: MakeCompared(s); break;
                case Page.Check: MakeCheck(s); break;
                default: MakeWork(s, s.View.Stage); break;
            }
            // Tab goes on from where it was when that is still there, else from the page's first part.
            Drawn again = had.Length == 0 ? null : parts.Concat(middle == null ? new Drawn[0] : middle.All<Drawn>()).FirstOrDefault(p => p.Name == had && p.CanSelect); ActiveControl = again;
            // Another page fades in where the old one was. What stands on both stays as it is, and so do Disko and the heading.
            if (desk != null && old != null && guide != null && (old != guide || live || lives)) foreach (Drawn one in parts) if (!(one is Stagehand) && one.Name != "title" && one.Name != "under" && !stood.Contains(Same(one))) one.Seen = 0;
            // In the workspace the next page comes from the right, and on the way back from the left. A button at the foot that stood there stays.
            string now = s.Page + "|" + s.By + s.Drives; int step = Depth(s); footed.UnionWith(parts.Where(p => p is Press && p.Top >= Style.S(Foot)).Select(p => p.Name));
            if (barShown && desk != null && now != stands) foreach (Drawn one in parts) if (!(one is Press && one.Top >= Style.S(Foot) && desked && feet.Contains(one.Name))) { one.ComeFrom(step < deep ? -160 : 160); one.Seen = 0; }
            stands = now; deep = step; ResumeLayout(); Invalidate(true);
        }
        string stands = ""; int deep; readonly HashSet<string> footed = new HashSet<string>();
        /// <summary>How far on the way a page is.</summary>
        static int Depth(Scene s) { switch (s.Page) { case Page.Handhelds: return s.By == null ? 1 : 2; case Page.Source: return s.Drives ? 2 : 1; case Page.Homes: return 3; case Page.Compared: return 4; case Page.Work: return 5; case Page.Move: case Page.Check: return 6; default: return 0; } }
        string guide; bool lives;
        static string Same(Drawn one) { return one.GetType().Name + "|" + one.Name + "|" + one.AccessibleName + "|" + one.Bounds + "|" + one.Enabled; }

        /// <summary>The page stands, and what it says is new.</summary>
        void Renew(Guide g)
        {
            Stagehand disko = Part("disko") as Stagehand; if (disko != null) disko.Show(g.Says, g.Lights, g.Carries, g.Wired); Words0 under = Part("under") as Words0; if (under != null) under.Show(g.Under);
            List<Step> rows = parts.OfType<Step>().ToList(); int row = 0;
            if (main != null) main.Enabled = g.Can; foreach (Bit bit in g.Bits) if (bit.Kind >= BitKind.Entry) Fill(bit); else if (bit.Kind == BitKind.Row) rows[row++].Show(bit.Text, bit.Under, bit.Mark, bit.Number, bit.Faint);
        }

        /// <summary>The parts of a page that is being filled in.</summary>
        void Fill(Bit bit)
        {
            if (bit.Kind == BitKind.Entry) { Typing entry = (Typing)Part("entry"); if (entry.Text0 != bit.Text) entry.Text0 = bit.Text; }
            else if (bit.Kind == BitKind.Place) { Field field = (Field)Part("field Games folder"); field.Show(bit.Text.Length > 0 ? bit.Text : bit.Under, bit.Text.Length > 0, bit.Text.Length == 0); Tell(field, field.Cut ? bit.Text : null); }
            // With nothing to say it is not there: every part is a window of its own and covers what lies in the same place.
            else if (bit.Kind == BitKind.Found) { Verdict found = (Verdict)Part("found " + bit.Icon); found.Show(bit.Text, bit.Mark, bit.Faint); found.Off = bit.Text.Length == 0; found.Visible = !found.Off; }
            else { Drawn text = Part("aside"), link = Part(bit.Buttons[0]); if (link.Off != bit.Faint) { text.Off = link.Off = bit.Faint; text.Visible = link.Visible = !bit.Faint; } }
        }

        // ---- the pages with Disko ----

        /// <summary>Tells the page what was pressed: the first page leads on, any other is the setup's.</summary>
        void Pressed0(string what)
        {
            if (page == Page.Failed) { if (what == "Close") { asked = true; Close(); } else if (what == "Details") details = true; else if (what == "Copy") Clip(failure); if (!IsDisposed) Refresh0(); return; }
            if (page == Page.Connect) { connect.Press(what); Connected(); if (!IsDisposed) Refresh0(); return; }
            if (page == Page.Games && what == "Back") { Go(Page.Start); return; } if (page == Page.Games && what == "Add to server") { organizing = false; ToServer(); Fits(delegate { drives = false; Go(Page.Source); }); return; } if (page == Page.Games && what == Organize) { organizing = true; ToServer(); drives = false; Go(Page.Source); return; } if (page == Page.Games && what == "Sync with handheld") { Fits(delegate { chosen = null; ToSync(); }); return; }
            if (page == Page.Start || page == Page.Games) { if (what == "Transfer games") { ToGames(); return; } else if (what == "Connect server") { page = Page.Connect; connect.Begin(); } else if (setup != null) { page = Page.Setup; setup.Begin(); } }
            else setup.Press(what);
            if (!IsDisposed) Refresh0();
        }
        /// <summary>The server that was just connected is the one from now on.</summary>
        void Connected() { if (memory.IsUsed && desk.Server != memory.Server) Serve(memory.Server); }
        /// <summary>To the games, with the connected server. One that was looked for and is there goes on only while that page is open still.</summary>
        /// <summary>The player is done with a connected server that is ready: it is the one the games go to from now on, and the first page is next.</summary>
        void AfterConnect() { if (page != Page.Connect) return; memory.IsUsed = true; Serve(memory.Server); fits = desk.Server; Go(Page.Start); }
        void WithConnected() { if (page != Page.Connect) return; memory.IsUsed = true; Serve(memory.Server); fits = desk.Server; Go(Page.Games); }

        // ---- when the program itself fails ----

        string failure; bool details; internal Action<string> Clip = delegate(string text) { try { Clipboard.SetText(text); } catch (ExternalException) { } };
        /// <summary>Something went wrong that nobody thought of. The page says so, and the program can only be closed: what it would do next is not known.</summary>
        internal void Fails(Exception error)
        {
            if (failure != null) return; failure = Setup.Clean(error.ToString()); if (desk != null) desk.Stop(); helper.Stop(); page = Page.Failed; Refresh0();
        }
        Guide Broken()
        {
            Guide g = new Guide { Title = "Program error", Under = "Copying stopped \u00B7 Copied games complete", Says = "Hm. That is new to me." };
            if (!details) return g.Foot("Close", true, "Details"); g.Bits.Add(new Bit { Kind = BitKind.Log, Text = string.Join("\n", failure.Split('\n').Select(l => l.Trim()).Where(l => l.Length > 0).Take(4).ToArray()) }); g.Bits.Add(new Bit { Kind = BitKind.Buttons, Buttons = new[] { "Copy" } }); return g.Foot("Close", true);
        }

        T Named<T>(T one, string name) where T : Pressed { one.Name = name; one.Click += delegate { Pressed0(name); }; return one; }

        void MakeGuide(Guide g)
        {
            Stagehand disko = Put(new Stagehand(), 0, 36, 250, High - 36); disko.Name = "disko"; disko.Show(g.Says, g.Lights, g.Carries, g.Wired);
            float y = 60; y = Text0(g.Title, 28, 36, true, Style.Ink, y, "title") + 4; if (g.Under.Length > 0) y = Text0(g.Under, 16, 23, g.Leads, g.Leads ? Style.Ink : Style.Soft, y, "under"); y += 18; BitKind last = BitKind.Label; string label = null; bool fields = false;
            foreach (Bit one in g.Bits)
            {
                // Under a row its own space below is part of the space there.
                if ((one.Kind == BitKind.Hint || one.Kind == BitKind.Warn) && last == BitKind.Row) y -= 7; if (one.Kind == BitKind.Row && last == BitKind.Field) y += 12; if (one.Kind == BitKind.Row && last == BitKind.Hint) y += 8; BitKind above = last; last = one.Kind;
                Bit bit = one; string button = bit.Buttons.FirstOrDefault();
                switch (bit.Kind)
                {
                    case BitKind.Card: { float high = g.Bits.Count > 2 ? 88 : bit.Icon.Contains("|") ? 112 : 104; Put(Named(new Card(bit.Icon, bit.Text, bit.Under) { IsDone = bit.Ticked }, bit.Text), Beside, y, Words1, high).Enabled = desk == null || setup != null || bit.Text != "Set up server"; y += high + 12; break; }
                    case BitKind.Label: label = fields ? bit.Text : null; if (fields) y += 14; else if (above == BitKind.Row) y += 12; y = Text0(bit.Text, 16, 19, true, Style.Ink, y, "label") + 8; break;
                    case BitKind.Hint: if (bit.Icon != null) { Put(new Sign(bit.Icon, bit.Text, false), Beside, y + 8, Words1, 22).Name = "hint"; y += 30; } else y = Text0(bit.Text, 15, 20, false, Style.Soft, y + 8, "hint"); break;
                    case BitKind.Warn: if (bit.Icon != null) { Put(new Sign(bit.Icon, bit.Text, true), Beside, y + 8, Words1, 22).Name = "warn"; y += 30; } else y = Text0(bit.Text, 15, 20, true, Style.Ask, y + 8, "warn"); break;
                    case BitKind.Note: if (above == BitKind.Row) y -= 9; Put(new Note(bit.Text, bit.Icon), Beside, y + 19, Words1, 44).Name = "note"; y += 63; break;
                    case BitKind.Field:
                    {
                        float wide = Press.Wide(button, true); Press press = Put(Named(new Press(button, false, true) { On = Style.Well }, button), Beside + Words1 - 10 - wide, y + 9, wide, 36);
                        Field field = Put(new Field(18, true) { Aside = wide + 18, Shrinks = label != null }, Beside, y, Words1, 54);
                        // The second one of a page goes by its label.
                        field.Name = label == null ? "field" : "field " + label; field.Show(bit.Text, bit.Text.Contains("\\"), false); if (field.Cut) Tell(field, bit.Text); fields = true; y += 54; break;
                    }
                    case BitKind.Row:
                    {
                        bool agrees = bit.Agree != null; float right = agrees ? 0 : bit.On != null ? 56 : button != null ? Press.Wide(button, true) : 0; string says = bit.Icon == null ? bit.Under : string.IsNullOrEmpty(bit.Under) ? FitFolder(bit.Number, Words1 - 74 - 48) : Style.FitPath(bit.Number, 15, false, Words1 - 74 - Style.Wide(" \u00B7 " + bit.Under, 15, false)) + " \u00B7 " + bit.Under; Step row = new Step(bit.Text, says, bit.Mark, bit.Number, bit.Faint, right, Words1, agrees ? Step.Agrees : 0) { Icon = bit.Icon, Ticked = bit.Ticked }; float high = row.High;
                        if (agrees)
                        {
                            // The parts that can be pressed lie on the row, and come before it for the keyboard.
                            float x = Beside + row.Lead - 4, top = y + high - Step.Agrees - 7, wide = Style.Wide(bit.Agree, 16, true) + 44; Put(Named(new Agree(bit.Agree, bit.On == true) { On = Style.Card }, bit.Agree), x, top, wide, 32); Put(Named(new Link(button) { On = Style.Card }, button), x + wide + 6, top + 4, Style.Wide(button, 16, true) + 9, 24);
                        }
                        else if (bit.On != null) Put(Named(new Switch(bit.Text, bit.On.Value), bit.Text), Beside + Words1 - 14 - 52, y + (high - 36) / 2, 56, 36); else if (button != null) Put(Named(new Press(button, false, true) { On = Style.Card, AccessibleName = button + ", " + bit.Text }, bit.Text), Beside + Words1 - 16 - right, y + (high - 36) / 2, right, 36);
                        Put(row, Beside, y, Words1, high).Name = "row " + bit.Text; if (bit.Icon != null && bit.Number != null && !says.Contains(bit.Number)) Tell(row, bit.Number); y += high + 7; break;
                    }
                    case BitKind.Entry: case BitKind.Place:
                    {
                        float wide = Press.Wide(button, true); Put(Named(new Press(button, false, true) { On = Style.Well }, button), Beside + Words1 - 10 - wide, y + 9, wide, 36); fields = true;
                        if (bit.Kind == BitKind.Place) Put(new Field(18, true) { Aside = wide + 18 }, Beside, y, Words1, 54).Name = "field Games folder"; else { Typing entry = Put(new Typing(label ?? "Address", bit.Under, wide + 18), Beside, y, Words1, 54); entry.Name = "entry"; entry.Text0 = bit.Text; entry.Typed += delegate { connect.Write(entry.Text0); Refresh0(); }; }
                        Fill(bit); y += 54; break;
                    }
                    case BitKind.Found: Put(new Verdict(), Beside, y + 9, Words1, 22).Name = "found " + bit.Icon; Fill(bit); y += bit.Icon == "folder" ? 0 : 33; break;
                    case BitKind.Aside: { Words0 text = new Words0(bit.Text, 15, 20, false, Style.Soft, Words1); Put(text, Beside, y + 10, Style.Wide(bit.Text, 15, false) + 2, 20).Name = "aside"; Put(Named(new Link(button) { Small = true }, button), Beside + Style.Wide(bit.Text, 15, false) + 1, y + 8, Style.Wide(button, 15, true) + 9, 23); Fill(bit); break; }
                    case BitKind.Log: { Written log = new Written(bit.Text.Split('\n'), Words1); Put(log, Beside, y + 4, Words1, log.High).Name = "log"; y += log.High + 4; break; }
                    case BitKind.Buttons: { float x = Beside; foreach (string name in bit.Buttons) { float wide = Press.Wide(name, true); Put(Named(new Press(name, false, true), name), x, y + 10, wide, 36); x += wide + 10; } y += 46; break; }
                }
            }
            float left = Beside; foreach (string name in g.Left) { string its = name; Press one = Button(name, false, false, left, Foot, delegate { Pressed0(its); }); if (name == "Back") back = one; left += Press.Wide(name, false) + 12; }
            if (g.Right != null) { Press one = ButtonTo(g.Right, g.RightIsMain, false, Beside + Words1, Foot, delegate { Pressed0(g.Right); }); one.Enabled = g.Can; if (g.RightIsMain) main = one; }
        }

        float Text0(string text, float size, float line, bool bold, Color ink, float y, string name) { Words0 one = new Words0(text, size, line, bold, ink, Words1); float high = one.High; Put(one, Beside, y, Words1, high).Name = name; return y + high; }

        /// <summary>The player is done with a server on this PC that is ready: it is the one the games go to from now on, and the first page is next.</summary>
        void AfterSetup()
        {
            GamesFolder its = GamesFolder.Served(setup.Folder); if (its != null) { Serve(its); fits = desk.Server; memory.IsUsed = false; } Go(Page.Start);
        }

        T Middle<T>(T one, float x, float y, float w, float h) where T : Drawn { one.At(x, y, w, h); middle.Put(one); return one; }

        /// <summary>How high a line of the table of consoles is. Its button is as high as the line allows.</summary>
        const float LotHigh = 32;
        const float LotHead = 24, LotColumn = 196, LotLast = 104, LotPress = LotHigh >= 40 ? 32 : LotHigh - 6;
        /// <summary>The name of a row: the console's first row has the name its tile had, any further one the folder as well.</summary>
        static string LotName(List<Lot> all, int at) { return "console " + all[at].Console + (at > 0 && all[at - 1].Console == all[at].Console ? " " + all[at].Folder : ""); }

        void MakeWork(Scene s, Stage stage)
        {
            List<Tile> tiles = Tiles(s); bool ticks = s.View.ToHandheld && stage == Stage.Ready; float right = Margin0 + Inner, left = Margin0;
            if (s.Refused != null) { Put(new Line(16, true, 0), Margin0, Body + 100, Inner, 24).Show(s.Refused, Style.Ask, false).Name = "nothing"; back = Button("Back", false, false, left, Foot, delegate { BackToSource(); }); return; }
            // The line above the buttons has its place: what is long scrolls above it.
            // From a PC the consoles stand as the lines of a table, each with the folder its games were found in and the way to it. With a handheld they are tiles, which are ticked.
            bool rows = s.View.FromPc && s.View.Lots.Count > 0; float head = rows ? LotHead : 0;
            bool notes = stage == Stage.Done || stage == Stage.Ready; float room = (notes ? Notes - 2 : Foot - 8) - Body + Plate.Above - head;
            // The list ends with a whole line, so that none stands cut in half above the foot.
            if (rows) room = (float)Math.Floor(room / LotHigh) * LotHigh;
            middle = Put(new Scroller(), Margin0, Body - Plate.Above + head, Inner + 16, room); middle.TabStop = false; float y = 0;
            float open = (float)Math.Ceiling(Style.Wide("Open folder", 14, true)) + 28;
            if (rows)
            {
                // The names of the columns stand above the list, and stay while it is scrolled.
                middle.Thumb0 = 10; float top = Body - Plate.Above, end = Margin0 + Inner - open - 12;
                Put(new Line(13, true, -1), Margin0, top, LotColumn - 12, LotHead - 4).Show("CONSOLE", Style.Label, false).Name = "head console"; Put(new Line(13, true, -1), Margin0 + LotColumn, top, 200, LotHead - 4).Show("FOLDER", Style.Label, false).Name = "head folder"; Put(new Line(13, true, 1), end - LotLast, top, LotLast, LotHead - 4).Show("GAMES", Style.Label, false).Name = "head games";
            }
            for (int i = 0; rows && i < s.View.Lots.Count; i++)
            {
                Lot one = s.View.Lots[i]; string at = one.Folder; Console known = Consoles.Of(one.Console);
                Row row = Middle(new Row(known == null ? one.Console : known.Label, at, "", i == s.View.Lots.Count - 1) { Aside = open + 12, Column = LotColumn, Last = LotLast }, 0, y, Inner, LotHigh); row.Name = LotName(s.View.Lots, i); y += LotHigh;
                if (at.Length > 0) { Press press = new Press("Open folder", false, true) { Letter = 14, On = Style.Card, AccessibleName = "Open folder" }; press.At(Inner - open, (LotHigh - LotPress) / 2, open, LotPress); press.Name = "Open " + at; press.Click += delegate { OpenFolder(at, false); }; row.Controls.Add(press); }
            }
            if (rows) y += 10;   // taken off again below, as for the tiles
            for (int i = 0; !rows && i < tiles.Count; i += 5)
            {
                // Fewer than a whole row stand in the middle.
                List<Plate> row = tiles.Skip(i).Take(5).Select(t => new Plate(t.Id, ticks)).ToList(); int lines = row.Max(p => p.NameLines); float high = Plate.Above + 88 + 20 * lines, first = tiles.Count < 5 ? (5 - tiles.Count) * Inner / 10f : 0;
                for (int n = 0; n < row.Count; n++) { Plate one = Middle(row[n], first + n * Inner / 5f, y, Inner / 5f, high); if (ticks) one.Click += delegate { if (Air) helper.Tick(one.Id); else desk.Tick(one.Id); Refresh0(); }; }
                y += high + 10;
            }
            middle.Fits(y - 10); bool toServer = s.View.Way == Way.PcToServer; string goes = s.View.FromPc ? "Copy" : s.View.ToHandheld ? "Download" : "Upload";
            if (tiles.Count == 0 && stage == Stage.Ready) { middle.Visible = false; bool why = s.View.Nothing != null; Put(new Line(16, why, 0), Margin0, Body + 100, Inner, 24).Show(s.View.Nothing ?? Nothing(s), why ? Style.Ask : Style.Soft, false).Name = "nothing"; }

            if (stage == Stage.Copying)
            {
                ButtonTo("Stop", false, false, right, Foot, delegate { stopping = true; if (Air) helper.Stop(); else desk.Stop(); Refresh0(); }); string keep = s.OnAir ? "Keep this window and PixelRelay open" : s.View.Way == Way.PcToServer ? "Keep this window open" : "Keep cable connected";
                Put(new Line(16, false, -1), left, Foot, keep == null ? right - left - Press.Wide("Stop", false) - 24 : 200, 48).Name = "now"; if (keep != null) Put(new Line(16, false, 0), 240, Foot, 400, 48).Show(keep, Style.Soft, false).Name = "keep"; return;
            }
            if (stage == Stage.Done)
            {
                MakeNotes(s.View, true); Ends(s);
                Button("Add more", false, false, left, Foot, delegate { drives = false; from = new List<string>(); wrong = null; Go(Page.Source); }); return;
            }
            // A move that was broken off goes on as one, and by a press of its own.
            if (stage == Stage.Stopped && s.View.Moves && s.View.All > 0) { MoveButton(right, 124, delegate { Move0(); }); back = Button("Back", false, false, left, Foot, delegate { BackToSource(); }); return; }
            back = Button("Back", false, false, left, Foot, delegate { if (adding) BackToSource(); else { Halfway(); seen = DateTime.UtcNow; Go(Page.Compared); } });
            // While the games are compared a ring turns in the workspace, as it does for a handheld.
            if (stage == Stage.Looking && s.View.Compares) { middle.Visible = false; Put(new Ring("", true), Margin0, 270, Inner, 90).Name = "comparing"; }
            if (stage == Stage.Looking && toServer) return; left += Press.Wide("Back", false) + 12;
            bool halfway = stage == Stage.Stopped && s.View.All > 0; if (s.View.FromPc && !halfway) Button("Add folder", false, false, left, Foot, delegate { AddFolders(); });
            if (ticks) Button("Select all", false, false, left, Foot, delegate { if (Air) helper.TickAll(); else desk.TickAll(); Refresh0(); });
            main = ButtonTo(goes, true, false, right, Foot, delegate { if (Air ? helper.Start(helper.Look().Handheld) : desk.Copy()) Refresh0(); }, toServer ? 124 : 142); if (s.View.MayMove && toServer && !halfway) MoveButton(right - Math.Max(124, Press.Wide(goes, false)) - 12, 106, delegate { Go(Page.Move); }); if (stage == Stage.Ready) MakeNotes(s.View, false);
        }

        /// <summary>The end on this PC: Done. The path ends here, and leads back to the first page, so that it can be seen that it is over.</summary>
        void Ends(Scene s)
        {
            main = ButtonTo("Done", true, false, Margin0 + Inner, Foot, delegate { Finished(); }, 130);
        }
        /// <summary>What was copied is put away as "Back" puts it away, and the first page is next. The window stays open.</summary>
        void Finished() { if (page == Page.Compared) { if (!air) desk.Begin(Way.HandheldToServer, null); } else { refused = null; desk.Begin(Way.PcToServer, null); ToServer(); } Go(Page.Start); }

        static string Nothing(Scene s)
        {
            if (s.View.Have > 0) return Words.Number(s.View.Have) + (s.View.ToHandheld ? " already on handheld" : s.View.ToFolder ? " already in folder" : " already on server");
            return "No games in folder";
        }

        /// <summary>The most rows the page "to check" has: more are only counted.</summary>
        const int MostRows = 400;

        void MakeCheck(Scene s)
        {
            middle = Put(new Scroller(), Margin0, Body, Inner + 16, Foot - Body - 8); float y = 0; int n = 0, all = s.Asks.Count + s.Stays.Count;
            foreach (Ask one in s.Asks.Take(MostRows))
            {
                Ask ask = one; Row row = new Row(one.Name, Words.Files(one.Files.Count) + " \u00B7 " + Few(one.Files), null, ++n == all);
                Choice choice = new Choice(one.Name, one.Suggested); choice.At(Inner - 200, 14, 200, 36); choice.Name = one.Folder; choice.Show(one.Answer); choice.Picked += delegate(string id) { ask.Answer = id; changed = true; desk.Answer(ask.Folder, id); };
                row.Controls.Add(choice); Middle(row, 0, y, Inner, 64); y += 64;
            }
            foreach (Stay one in s.Stays.Take(Math.Max(0, MostRows - n)))
            {
                bool many = one.Files.Count > 1; string at = FileOf(one); float high = many ? 64 : 52, wide = at == null ? 0 : Press.Wide("Open folder", true);
                Row row = Middle(new Row(one.Name, many ? Words.Files(one.Files.Count) + " \u00B7 " + Few(one.Files) : null, at != null && s.NoFolder.Contains(at) ? "Folder not found" : one.Reason, ++n == all) { Aside = at == null ? 0 : wide + 12 }, 0, y, Inner, high); y += high;
                // The way to the folder the file lies in, where Windows can open one: there the player does what the helper does not.
                if (at != null) { Press open = new Press("Open folder", false, true); open.At(Inner - wide, (high - 36) / 2, wide, 36); open.Name = "Open " + at; open.Click += delegate { OpenFolder(at, true); }; row.Controls.Add(open); }
            }
            if (n < all) { Middle(new Row(Words.Number(all - n) + " more", null, "", true), 0, y, Inner, 52); y += 52; }
            middle.Fits(y); back = Button("Back", false, false, Margin0, Foot, delegate { if (changed) desk.Look(); Go(listOf); }); if (s.Asks.Count > 0) Put(new Line(16, false, 0), 192, Foot, 400, 48).Show("Without a console: not copied", Style.Soft, false).Name = "unanswered";
        }
        static string Few(List<string> files) { return string.Join(", ", files.Take(4).ToArray()); }

        // ---- what the parts say ----

        void Say(Scene s)
        {
            if (s.Page != Page.Work && s.Page != Page.Check && !(s.Page >= Page.Source && s.Page <= Page.Compared)) return;
            View v = s.View; Cell server = new Cell { Kind = "Server", Icon = s.Far ? "Network" : "Server", Name = s.Named, Whole = s.Far ? s.Named + ", " + s.Server : s.Server }, pocket = new Cell { Kind = "Handheld", Icon = "Handheld", Name = v.Handheld == null ? "" : v.Handheld.Name }, pc = SourceCell(v.Sources); pocket.Whole = pocket.Name;
            if (s.Page >= Page.Handhelds && s.Page <= Page.Compared) { SaySync(s, server); return; }
            // A folder of the player's own is said as a source is: what kind of place, its name, and its free room.
            if (s.Place != null) { server = SourceCell(new List<string> { s.Place }); server.Whole = s.Place; }
            // Before the folder is chosen the right part says so, as the left part does of the source.
            if (s.Page == Page.Source)
            {
                // Each end says what is chosen for it, or that nothing is yet; the line under Disko says what is still to do.
                Cell left = s.From.Count > 0 ? SourceCell(s.From) : new Cell { Kind = "Games from", Name = "Not selected" }, right = server;
                if (s.Organizes && s.Place == null) right = new Cell { Kind = "Games to", Name = "Not selected" }; else { bool room = s.Far || s.Place != null; right.Under = room ? Words.Free(s.ServerFree) : Lies(s.Server); right.UnderIsPath = !room; }
                bool ready = s.From.Count > 0 && (!s.Organizes || s.Place != null); bar.Show(left, right, 0, ready ? "Ready to scan" : s.Organizes ? "Select both folders" : "Select games folder", false); return;
            }
            if (s.Refused != null) pc = SourceCell(new List<string> { s.Folder }); pc.Under = v.Moves && v.Stage == Stage.Done && v.Arrived - v.Kept == v.Games ? "Games moved" : v.Size > 0 ? Words.Size(v.Size) : "";
            pocket.Under = v.ToHandheld ? Words.Free(v.Free) : Words.Free(v.FreeFrom); server.Under = v.ToHandheld ? v.OnServer < 0 ? "" : Words.Games(v.OnServer) : Words.Free(v.Stage == Stage.Looking ? s.ServerFree : v.Free);
            // With a handheld each side says how many games it has, and the handheld its room where games go to it.
            if (!v.FromPc) { string room = pocket.Under; Numbers(ref pocket, ref server, s); if (v.ToHandheld) pocket.Under = room; }
            if (v.ToHandheld && v.NoRoom) { pocket.Under = Only(v.Free); pocket.UnderAsks = true; } else if (v.NoRoom) { server.Under = Only(v.Free); server.UnderAsks = true; }
            // The side that is gone is the one that says so.
            if (v.Gone && v.ServerGone) { server.Under = "Not found"; server.UnderAsks = true; }
            else if (v.Gone && v.FromPc) { pc.Under = "Not found"; pc.UnderAsks = true; }
            else if (v.Gone) { pocket.Under = "Not connected"; pocket.UnderAsks = true; }
            Cell from = v.FromPc ? pc : pocket, to = server; string count; double far = 0;
            if (s.Page == Page.Move) { pc.Under = Words.Size(v.Size); bar.Show(pc, server, 0, "Move " + Words.Games(v.Games) + "?", false); return; }
            if (s.Page == Page.Check) { bar.Show(from, to, 0, s.Several ? "Several files" : s.Files ? Out(s.Stays.Sum(x => Math.Max(1, x.Files.Count))) : Folders0(s.Asks.Count), false); return; }
            far = v.Stage == Stage.Done ? 1 : v.Stage == Stage.Copying || v.Stage == Stage.Stopped ? v.Far : 0;
            count = s.Refused != null ? "" : v.Stage == Stage.Looking ? v.Compares ? "Comparing" : "Searching" + (v.Files > 0 ? " \u00B7 " + Words.Files(v.Files) : "") : v.Stage == Stage.Copying ? Words.Number(v.Arrived) + " of " + Words.Number(v.Games) : v.Stage == Stage.Stopped ? (v.All == 0 ? "" : Words.Stopped(v.Arrived, v.Games, v.Moves ? "moved" : v.FromPc ? "copied" : v.ToHandheld ? "downloaded" : "uploaded")) : v.Stage == Stage.Done ? (v.Moves ? Words.Moved(v.Arrived - v.Kept, v.Games) : Words.Copied(v.Arrived, v.Games))
                : (v.ToHandheld || v.NoRoom) && v.Games > 0 ? Words.Games(v.Games) + " \u00B7 " + Words.Size(v.Size) : Words.Games(v.Games);
            SayTiles(Tiles(s), v.Stage, v.ToHandheld && v.Stage == Stage.Ready); SayLots(s); SayNow(v.Now ?? ""); if (main != null && v.Stage != Stage.Done) main.Enabled = v.CanCopy;
            foreach (Press one in parts.OfType<Press>()) { if (one.Name == "Add folder") one.Enabled = v.Stage != Stage.Looking && !v.Gone; if (one.Name == "Stop") one.Enabled = !stopping; if (one.Name == "Move") one.Enabled = v.CanMove; }
            bar.Show(from, to, far, count, v.Stage == Stage.Copying, v.ToHandheld);
            Ring ring = Part("comparing") as Ring; if (ring != null) { ring.From = from.Icon; ring.To = s.Place != null ? to.Icon : null; ring.Show(v.Compared > 0 ? Words.Files(v.Compared) : ""); }
        }

        void SayNow(string text) { Line now = parts.FirstOrDefault(p => p.Name == "now") as Line; if (now != null) now.Show(text, Style.Soft, false); }

        /// <summary>A row says what its tile said: how many games, while they go how many of how many, and it is gray until its first game has arrived. A folder that was asked for and is gone says so under the name.</summary>
        void SayLots(Scene s)
        {
            if (middle == null || !s.View.FromPc) return; Stage stage = s.View.Stage; bool part = stage == Stage.Copying || stage == Stage.Stopped || stage == Stage.Done; Dictionary<string, Row> all = middle.All<Row>().Where(r => r.Name != null).GroupBy(r => r.Name).ToDictionary(g => g.Key, g => g.First());
            for (int i = 0; i < s.View.Lots.Count; i++)
            {
                Lot one = s.View.Lots[i]; Row row; if (!all.TryGetValue(LotName(s.View.Lots, i), out row)) continue; bool gone = s.NoFolder.Contains(one.Folder);
                row.Show(part && one.Done < one.Count && (one.Done > 0 || stage == Stage.Done) ? Words.Number(one.Done) + " of " + Words.Number(one.Count) : Words.Games(one.Count), gone ? "Folder not found" : one.Folder, !gone, part && one.Done == 0);
            }
        }

        void SayTiles(List<Tile> tiles, Stage stage, bool ticks)
        {
            if (middle == null) return; bool part = stage == Stage.Copying || stage == Stage.Stopped || stage == Stage.Done; Dictionary<string, Plate> plates = middle.All<Plate>().ToDictionary(p => p.Id);
            foreach (Tile one in tiles) { Plate plate; if (plates.TryGetValue(one.Id, out plate)) plate.Show(part && one.Done < one.Count && (one.Done > 0 || stage == Stage.Done) ? Words.Number(one.Done) + " of " + Words.Number(one.Count) : Words.Games(one.Count), !part || one.Done > 0, ticks && one.Ticked); }
        }

        // ---- what the player does ----

        void AddFolders()
        {
            string[] chosen = Folders("Select game folders", true, null); if (chosen.Length == 0) return;
            string why = desk.Add(chosen); Refresh0(); if (why != null) Says(why);
        }

        // ---- keyboard, mouse and the window itself ----

        protected override bool ProcessDialogKey(Keys key) { return Key(key) || base.ProcessDialogKey(key); }
        protected override bool ShowWithoutActivation { get { return Quiet; } }

        internal bool Key(Keys key)
        {
            Keys plain = key & Keys.KeyCode;
            if (plain == Keys.Tab && (key & (Keys.Control | Keys.Alt)) == 0) { bool first = !Drawn.Framed; Drawn.Framed = true; SelectNextControl(ActiveControl, (key & Keys.Shift) == 0, true, true, true); if (first) Invalidate(true); return true; }
            if (key == Keys.Enter)
            {
                // In a field it is the end of what is typed.
                if (page == Page.Connect && ActiveControl is TextBox) { Pressed0("Check"); return true; }
                // Enter is the main button's, unless Tab went to another one.
                Pressed on = ActiveControl as Pressed; if (Drawn.Framed && on != null && (on is Press || on is Card || on is Tile0 || on is Choice)) { Press one = on as Press; if (one == null || !one.NotByEnter) on.Press(); } else if (main != null) main.Press();
                return true;
            }
            if (key == Keys.Escape) { if (back != null) back.Press(); return true; }
            return middle != null && middle.Key(key);
        }

        protected override void OnMouseWheel(MouseEventArgs e) { if (middle != null) middle.Wheel(e.Delta); base.OnMouseWheel(e); }

        protected override void OnPaintBackground(PaintEventArgs e) { }
        protected override void OnPaint(PaintEventArgs e) { DrawPage(e.Graphics); }
        void DrawPage(Graphics g)
        {
            Style.Behind(g, 0, 0, Width, Height); Pixels.Floppy(g, 16, 10, 20); Style.Say(g, Words.Title, 14, false, Style.Title, 49, 0, 300, 40, -1);
        }

        /// <summary>The page as a picture, without a window.</summary>
        public Bitmap Picture()
        {
            Style.Desk = barShown; Bitmap picture = new Bitmap(ClientSize.Width, ClientSize.Height);
            using (Graphics g = Graphics.FromImage(picture)) { DrawPage(g); foreach (Drawn one in Controls.OfType<Drawn>().Reverse()) if (one.Off) continue; else if (one == bar && !barShown) continue; else if (parts.IndexOf(one) < 0 || one != middle || !(middle.All<Drawn>().Count() == 0)) one.Picture(g); }
            return picture;
        }

        protected override void Dispose(bool all) { if (all) { timer.Dispose(); moves.Dispose(); } base.Dispose(all); }
        protected override CreateParams CreateParams { get { CreateParams p = base.CreateParams; p.Style |= 0x20000 | 0x80000; p.ClassStyle |= 0x20000; return p; } }
        [DllImport("dwmapi.dll")] static extern int DwmSetWindowAttribute(IntPtr window, int what, ref int value, int size);
        protected override void OnHandleCreated(EventArgs e) { base.OnHandleCreated(e); int round = 2; try { DwmSetWindowAttribute(Handle, 33, ref round, 4); } catch (DllNotFoundException) { } }

        protected override void WndProc(ref Message m)
        {
            base.WndProc(ref m);
            // The line at the top moves the window, as in any other.
            if (m.Msg == 0x84 && m.Result == (IntPtr)1) { Point at = PointToClient(new Point(unchecked((int)(long)m.LParam))); if (at.Y < Style.S(40)) m.Result = (IntPtr)2; }
        }

        internal bool AsksFirst(CloseReason why) { return !asked && page == Page.Setup && why == CloseReason.UserClosing && setup.AsksToClose(); }

        protected override void OnFormClosing(FormClosingEventArgs e)
        {
            base.OnFormClosing(e); if (e.Cancel || desk == null) return;
            // While the server is being built the player is asked first; when Windows itself shuts down, nobody is.
            if (AsksFirst(e.CloseReason)) { e.Cancel = true; Refresh0(); return; }
            // What is on its way is dropped first, so that nothing half is left.
            timer.Stop(); moves.Stop(); Hide(); if (setup != null) setup.Dispose(); helper.Dispose(); desk.Dispose();
        }
    }

    /// <summary>A click with the mouse, wherever it is, ends the time of the frame.</summary>
    sealed class Clicks : IMessageFilter
    {
        public bool PreFilterMessage(ref Message m)
        {
            if ((m.Msg == 0x201 || m.Msg == 0x204 || m.Msg == 0xA1) && Drawn.Framed) { Drawn.Framed = false; foreach (Form one in Application.OpenForms) one.Invalidate(true); }
            return false;
        }
    }
}
