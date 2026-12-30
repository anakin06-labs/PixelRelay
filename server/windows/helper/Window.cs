// The one window. Setting up has Disko at the left and the words at the right. Copying has a page for from and to, and then the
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
        public static string Stopped(int arrived, int total) { return "Stopped \u00B7 " + Number(arrived) + " of " + Number(total); }
        public static string Moved(int moved, int total) { return moved == total ? Number(total) + " moved" : Number(moved) + " of " + Number(total) + " moved"; }
        public static string Copied(int arrived, int total) { return arrived == total ? Number(total) + " copied" : Number(arrived) + " of " + Number(total) + " copied"; }
    }

    /// <summary>The first page and those of the setup, from and to, which handheld, what was found and what became of it, and what is to be checked.</summary>
    public enum Page { Start, Setup, Connect, Games, Source, Move, Handhelds, Homes, Compared, Ends, Which, Work, Check, Failed }

    public enum Kind0 { None, Pc, Handheld, Server }

    /// <summary>One side of the way as the player chose it.</summary>
    public sealed class Side0
    {
        public Kind0 Kind; public List<string> Folders = new List<string>(); public Device On; public bool Air;
        /// <summary>Why what was chosen cannot be used, or null.</summary>
        public string Wrong;
        public bool Set { get { return Kind != Kind0.None && (Air || Folders.Count > 0) && Wrong == null; } }
    }

    /// <summary>Everything a page is made from.</summary>
    public sealed class Scene
    {
        public Page Page; public Guide Guide; public View View = new View(); public Side0 From = new Side0(), To = new Side0();
        /// <summary>What is wrong with the way that was chosen, or null.</summary>
        public string Wrong;
        public List<Device> Cable = new List<Device>(); public string Air; public bool NoAir, NoCableOnly, Blocked;
        public string Server, Named = "RomM"; public bool Far; public string Opens; public long ServerFree = long.MaxValue;
        public List<Ask> Asks = new List<Ask>(); public List<Stay> Stays = new List<Stay>();
        public List<Stick> Sticks = new List<Stick>();
        /// <summary>The page to check shows the files, and not the folders. RomM has not scanned what came. Why a folder is not looked through.</summary>
        public bool Files, Scan; public string Refused;
        /// <summary>With a handheld: its name, its games folder as it is said, the places it may keep games in, what is missing where, and what the last way came to.</summary>
        public string Hand = "", HandFolder, Came; public List<Home> Homes; public Pair Pair; public bool Searching, Lost;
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
        Page page = Page.Start; Side0 from = new Side0(), to = new Side0(), choosing; List<Ask> asks = new List<Ask>(); List<Stay> stays = new List<Stay>(); View ended;

        // Windows' own windows that this one opens. The tests answer in their place.
        internal Func<string, bool, string, string[]> Folders; internal Action<string> Says, Opens; internal bool Quiet = false; internal Func<bool> Listens, Blocked = () => false; DateTime blockedAt; volatile bool blocked;

        public Window(Desk desk, Helper helper, ISetupPc pc, bool find, Memory memory = null) : this()
        {
            this.memory = memory ?? new Memory(null); if (this.memory.IsUsed) { desk.Server = this.memory.Server; helper.Folder = null; } this.desk = desk; this.helper = helper; scene = Now;
            Folders = delegate(string title, bool several, string begins) { try { return PixelRelay.FolderWindow.Ask(Handle, title, several, begins); } catch (COMException) { return new string[0]; } };
            Says = delegate(string what) { MessageBox.Show(this, what, Words.Title, MessageBoxButtons.OK, MessageBoxIcon.Information); };
            Opens = delegate(string what) { try { System.Diagnostics.Process.Start(what); } catch (System.ComponentModel.Win32Exception) { } };
            Listens = delegate { return helper.TryListen(System.Net.IPAddress.Any, Helper.Port); };
            if (pc != null) setup = new Setup(pc) { Leaves = delegate { Go(Page.Start); }, Closes = delegate { asked = true; Close(); }, Copies = CopyAfterSetup, Clip = text => Clip(text), Asks = delegate { string[] one = Folders("Select server location", false, null); return one.Length == 0 ? null : one[0]; } };
            connect = new Connect(this.memory) { Leaves = delegate { Go(Page.Start); }, Transfers = WithConnected, Clip = text => Clip(text), Chooses = delegate { string[] one = Folders("Select RomM library", false, PixelRelay.FolderWindow.Network); return one.Length == 0 ? null : one[0]; }, Opens = delegate(string what) { bool web = what.StartsWith("http"); if (web || Directory.Exists(what)) { Opens(what); return true; } return false; } };
            timer.Tick += delegate { Refresh0(); }; timer.Start();
            // Everything that moves is moved from here, by the time that has really passed. After a longer wait it goes on from where it was seen last.
            moves.Tick += delegate { double passed = Math.Min(0.1, since.Elapsed.TotalSeconds); since.Restart(); if (WindowState != FormWindowState.Minimized) foreach (Drawn one in Every().ToList()) one.Pass(passed); }; since.Start(); moves.Start();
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

        bool Air { get { return from.Air || to.Air; } }

        Scene Now()
        {
            // The server's folder may be found while the page is open already.
            foreach (Side0 side in new[] { from, to }) if (side.Kind == Kind0.Server && side.Folders.Count == 0 && desk.Server != null) side.Folders.Add(desk.Server.Root);
            if (page == Page.Failed) return new Scene { Page = page, Guide = Broken() };
            // Over Wi-Fi all is as by cable, but for who does the copying. Once it is done it stays on the page when the handheld has gone.
            View view = desk.View; if (!Air && Over(view)) view = desk.View;
            if (Air && (page == Page.Work || page == Page.Check))
            {
                View air = ended ?? helper.View((from.Air ? from : to).On.Name); air.OnServer = view.OnServer; if (air.Stage == Stage.Done) ended = air;
                if (ended == null && desk.Server != null && desk.IsMissing(desk.Server.Root)) { air.ServerGone = air.Gone = true; air.CanCopy = false; if (air.Stage == Stage.Ready) air.Stage = Stage.Stopped; }
                view = air; if (Over(view)) view = desk.View;
            }
            bool names = page == Page.Ends || (page == Page.Work && Air); desk.Watching = names || page == Page.Which || page == Page.Source || page == Page.Handhelds || page == Page.Homes || page == Page.Compared || (page == Page.Work && view.Gone) ? 1000 : 0;
            if (names) desk.Watch(from.Folders.Concat(to.Folders).Concat(Air && desk.Server != null ? new[] { desk.Server.Root } : new string[0]).Distinct().ToList());
            // Windows' firewall may keep this program from being reached, since somebody once said no. It is looked at beside the window, and again while the list is open.
            if ((page == Page.Which || page == Page.Handhelds && searching) && (DateTime.UtcNow - blockedAt).TotalSeconds > 3) { blockedAt = DateTime.UtcNow; System.Threading.ThreadPool.QueueUserWorkItem(delegate { blocked = Blocked(); }); }
            if (view.Stage != Stage.Copying) stopping = false;
            Picture one = helper.Look(); Server server = desk.Server;
            return new Scene { Page = page, Guide = page == Page.Start ? Setup.First() : page == Page.Games ? Ways(desk.Server != null) : page == Page.Setup ? setup.Show() : page == Page.Connect ? connect.Show() : page == Page.Failed ? Broken() : null, View = view, From = from, To = to, Wrong = page == Page.Ends ? Wrong() : null, Cable = desk.Connected, Air = one.Connected ? one.Handheld : null, NoAir = noAir, Blocked = blocked, NoCableOnly = from.Kind == Kind0.Pc && choosing == to,
                Server = server == null ? null : server.Library, Named = server == null ? "RomM" : server.Short, Far = server != null && !server.Here, Opens = opens, ServerFree = desk.ServerFree, Asks = page == Page.Check && files ? new List<Ask>() : asks, Stays = page == Page.Check && !files ? new List<Stay>() : stays, Files = files, Sticks = desk.Sticks, Scan = scan, Refused = page == Page.Work || page == Page.Homes ? refused : null, Searching = searching,
                Hand = hand == null ? "" : hand.Name, HandFolder = handFolder == null || hand == null ? null : handFolder.Substring(Math.Min(handFolder.Length, hand.Root.Length + 1)).Replace("\\", " \\ "), Homes = page == Page.Homes ? desk.Homes : null, Pair = hand != null && !adding && (page == Page.Compared || page == Page.Work || page == Page.Check && listOf == Page.Compared) ? Compared0() : null, Came = came, Lost = Lost };
        }
        string opens; bool barShown;

        void Go(Page next) { page = next; ended = null; Refresh0(); }

        /// <summary>What is wrong with the way as it was chosen: the first thing, from left to right.</summary>
        string Wrong()
        {
            foreach (Side0 one in new[] { from, to })
            {
                if (one.Wrong != null) return one.Wrong; if (!one.Set) continue;
                if (one.Air) { Picture there = helper.Look(); if (!there.Connected || there.Handheld != one.On.Name) return one.On.Name + " not connected \u00B7 Open Use helper in PixelRelay"; continue; }
                string gone = one.Folders.FirstOrDefault(desk.IsMissing); if (gone == null) continue;
                return one.Kind == Kind0.Handheld ? (desk.Connected.Any(d => d.Root == one.On.Root) ? "Folder not found" : one.On.Name + " not connected") : "Folder not found \u00B7 " + (one.Kind == Kind0.Server ? desk.Server.Library : gone);
            }
            return from.Kind != Kind0.Pc || !from.Set ? null : from.Folders.Select(f => Sorting.Not(f, to.Kind == Kind0.Server && desk.Server != null ? desk.Server.Root : null)).FirstOrDefault(w => w != null);
        }

        // ---- making a page ----

        /// <summary>What has to be the same for the parts of a page to stay as they are; only what they say changes.</summary>
        static string Kind(Scene s)
        {
            string key = s.Page + "|" + s.View.Way + "|";
            switch (s.Page)
            {
                case Page.Start: case Page.Setup: case Page.Connect: case Page.Games: case Page.Failed: return key + s.Guide.Parts;
                case Page.Which: return key + string.Join(",", s.Cable.Select(d => d.Root).ToArray()) + "|" + s.Air + "|" + s.NoAir + "|" + s.Blocked + "|" + s.NoCableOnly;
                case Page.Handhelds: return key + string.Join(",", s.Cable.Select(d => d.Root).ToArray()) + "|" + s.Air + "|" + s.NoAir + s.Blocked + s.Searching + s.Far;
                case Page.Homes: return key + s.Refused + "|" + (s.Homes == null ? "?" : string.Join(",", s.Homes.Select(h => h.Root + h.Free).ToArray()));
                case Page.Compared: { Pair p = s.Pair; return key + (p == null ? "?" : string.Join("|", new object[] { p.Up, p.UpSize, p.Down, p.DownSize, p.Both, p.NotIncluded, p.Connected, p.Fits, s.Scan, s.Came })); }
                case Page.Source: return key + string.Join(",", s.Cable.Select(d => d.Root).ToArray()) + "|" + string.Join(",", s.Sticks.Select(d => d.Root + d.Name).ToArray());
                case Page.Work: return key + s.Refused + "|" + s.Scan + "|" + s.View.Stage + "|" + s.View.MayMove + s.View.Moves + "|" + string.Join(",", Tiles(s).Select(t => t.Id).ToArray()) + "|" + s.View.Asked + "|" + s.View.Out + "|" + s.View.Have + "|" + s.Opens;
                case Page.Check: return key + s.Files + "|" + s.Asks.Count + "|" + s.Stays.Count;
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
        void Tell(Control on, string text) { if (tip.GetToolTip(on) != (text ?? "")) tip.SetToolTip(on, text); }

        void Make(Scene s)
        {
            SuspendLayout(); string had = ActiveControl is Drawn ? ActiveControl.Name : "", old = guide; bool live = lives; guide = s.Guide == null ? null : s.Guide.Title; lives = s.Guide != null && s.Guide.Live != null;
            HashSet<string> stood = new HashSet<string>(parts.Select(Same));
            foreach (Drawn one in parts) { Controls.Remove(one); one.Dispose(); } parts.Clear(); middle = null; main = back = null;
            // A window that is not shown yet calls every part of it not visible: what it shows is kept beside that.
            bar.Visible = barShown = s.Page == Page.Work || s.Page >= Page.Source && s.Page <= Page.Compared || s.Page == Page.Check;
            switch (s.Page)
            {
                case Page.Start: case Page.Setup: case Page.Connect: case Page.Games: case Page.Failed: MakeGuide(s.Guide); break;
                case Page.Source: MakeSource(s); break;
                case Page.Move: MakeMove(s); break;
                case Page.Handhelds: MakeHandhelds(s); break;
                case Page.Homes: MakeHomes(s); break;
                case Page.Compared: MakeCompared(s); break;
                case Page.Ends: MakeEnds(); break;
                case Page.Which: MakeWhich(s); break;
                case Page.Check: MakeCheck(s); break;
                default: MakeWork(s, s.View.Stage); break;
            }
            // Tab goes on from where it was when that is still there, else from the page's first part.
            Drawn again = had.Length == 0 ? null : parts.Concat(middle == null ? new Drawn[0] : middle.All<Drawn>()).FirstOrDefault(p => p.Name == had && p.CanSelect); ActiveControl = again;
            // Another page fades in where the old one was. What stands on both stays as it is, and so do Disko and the heading.
            if (desk != null && old != null && guide != null && (old != guide || live || lives)) foreach (Drawn one in parts) if (!(one is Stagehand) && one.Name != "title" && one.Name != "under" && !stood.Contains(Same(one))) one.Seen = 0;
            ResumeLayout(); Invalidate(true);
        }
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
            else if (bit.Kind == BitKind.Found) ((Verdict)Part("found " + bit.Icon)).Show(bit.Text, bit.Mark, bit.Faint);
            else { Drawn text = Part("aside"), link = Part(bit.Buttons[0]); if (link.Off != bit.Faint) { text.Off = link.Off = bit.Faint; text.Visible = link.Visible = !bit.Faint; } }
        }

        // ---- the pages with Disko ----

        /// <summary>Tells the page what was pressed: the first page leads on, any other is the setup's.</summary>
        void Pressed0(string what)
        {
            if (page == Page.Failed) { if (what == "Close") { asked = true; Close(); } else if (what == "Details") details = true; else if (what == "Copy") Clip(failure); if (!IsDisposed) Refresh0(); return; }
            if (page == Page.Connect) { connect.Press(what); Connected(); if (!IsDisposed) Refresh0(); return; }
            if (page == Page.Games && what == "Back") { Go(Page.Start); return; } if (page == Page.Games && what == "Add to server") { Go(Page.Source); return; } if (page == Page.Games && what == "Sync with handheld") { ToSync(); return; }
            if (page == Page.Start || page == Page.Games) { if (what == "Transfer games") { ToGames(); return; } else if (what == "Connect server") { page = Page.Connect; connect.Begin(); } else if (setup != null) { page = Page.Setup; setup.Begin(); } }
            else setup.Press(what);
            if (!IsDisposed) Refresh0();
        }
        /// <summary>The server that was just connected is the one from now on.</summary>
        void Connected() { if (memory.IsUsed && desk.Server != memory.Server) Serve(memory.Server); }
        /// <summary>To the games, with the connected server. One that was looked for and is there goes on only while that page is open still.</summary>
        void WithConnected() { if (page != Page.Connect) return; memory.IsUsed = true; Serve(memory.Server); Go(Page.Games); }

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
            float y = 60; y = Text0(g.Title, 28, 36, true, Style.Ink, y, "title") + 4; if (g.Under.Length > 0) y = Text0(g.Under, 16, 23, false, Style.Soft, y, "under"); y += 18; BitKind last = BitKind.Label; string label = null; bool fields = false;
            foreach (Bit one in g.Bits)
            {
                // Under a row its own space below is part of the space there.
                if ((one.Kind == BitKind.Hint || one.Kind == BitKind.Warn) && last == BitKind.Row) y -= 7; if (one.Kind == BitKind.Row && last == BitKind.Field) y += 12; BitKind above = last; last = one.Kind;
                Bit bit = one; string button = bit.Buttons.FirstOrDefault();
                switch (bit.Kind)
                {
                    case BitKind.Card: { float high = g.Bits.Count > 2 ? 88 : bit.Icon.Contains("|") ? 112 : 104; Put(Named(new Card(bit.Icon, bit.Text, bit.Under), bit.Text), Beside, y, Words1, high).Enabled = desk == null || setup != null || bit.Text != "Set up server"; y += high + 12; break; }
                    case BitKind.Label: label = fields ? bit.Text : null; if (fields) y += 14; y = Text0(bit.Text, 16, 19, true, Style.Ink, y, "label") + 8; break;
                    case BitKind.Hint: y = Text0(bit.Text, 15, 20, false, Style.Soft, y + 8, "hint"); break;
                    case BitKind.Warn: y = Text0(bit.Text, 15, 20, true, Style.Ask, y + 8, "warn"); break;
                    case BitKind.Note: if (above == BitKind.Row) y -= 9; Put(new Note(bit.Text), Beside, y + 19, Words1, 44).Name = "note"; y += 63; break;
                    case BitKind.Field:
                    {
                        float wide = Press.Wide(button, true); Press press = Put(Named(new Press(button, false, true) { On = Style.Well }, button), Beside + Words1 - 10 - wide, y + 9, wide, 36);
                        Field field = Put(new Field(18, true) { Aside = wide + 18, Shrinks = label != null }, Beside, y, Words1, 54);
                        // The second one of a page goes by its label.
                        field.Name = label == null ? "field" : "field " + label; field.Show(bit.Text, bit.Text.Contains("\\"), false); if (field.Cut) Tell(field, bit.Text); fields = true; y += 54; break;
                    }
                    case BitKind.Row:
                    {
                        bool agrees = bit.Agree != null; float right = agrees ? 0 : bit.On != null ? 56 : button != null ? Press.Wide(button, true) : 0; string says = bit.Icon == null ? bit.Under : Style.FitPath(bit.Number, 15, false, Words1 - 74 - Style.Wide(" \u00B7 " + bit.Under, 15, false)) + " \u00B7 " + bit.Under; Step row = new Step(bit.Text, says, bit.Mark, bit.Number, bit.Faint, right, Words1, agrees ? Step.Agrees : 0) { Icon = bit.Icon }; float high = row.High;
                        if (agrees)
                        {
                            // The parts that can be pressed lie on the row, and come before it for the keyboard.
                            float x = Beside + row.Lead - 4, top = y + high - Step.Agrees - 7, wide = Style.Wide(bit.Agree, 16, true) + 44; Put(Named(new Agree(bit.Agree, bit.On == true) { On = Style.Card }, bit.Agree), x, top, wide, 32); Put(Named(new Link(button) { On = Style.Card }, button), x + wide + 6, top + 4, Style.Wide(button, 16, true) + 9, 24);
                        }
                        else if (bit.On != null) Put(Named(new Switch(bit.Text, bit.On.Value), bit.Text), Beside + Words1 - 14 - 52, y + (high - 36) / 2, 56, 36); else if (button != null) Put(Named(new Press(button, false, true) { On = Style.Card, AccessibleName = button + ", " + bit.Text }, bit.Text), Beside + Words1 - 16 - right, y + (high - 36) / 2, right, 36);
                        Put(row, Beside, y, Words1, high).Name = "row " + bit.Text; y += high + 7; break;
                    }
                    case BitKind.Entry: case BitKind.Place:
                    {
                        float wide = Press.Wide(button, true); Put(Named(new Press(button, false, true) { On = Style.Well }, button), Beside + Words1 - 10 - wide, y + 9, wide, 36); fields = true;
                        if (bit.Kind == BitKind.Place) Put(new Field(18, true) { Aside = wide + 18 }, Beside, y, Words1, 54).Name = "field Games folder"; else { Typing entry = Put(new Typing(label ?? "Server address", bit.Under, wide + 18), Beside, y, Words1, 54); entry.Name = "entry"; entry.Text0 = bit.Text; entry.Typed += delegate { connect.Write(entry.Text0); Refresh0(); }; }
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

        // ---- from and to ----

        void MakeTitle(string text) { Line one = Put(new Line(28, true, -1), Margin0, 56, Inner, 36); one.Name = "title"; one.Show(text, Style.Ink, false); }

        void MakeEnds()
        {
            MakeTitle("Copy games"); MakeSide("From", Margin0, new[] { Kind0.Pc, Kind0.Handheld, Kind0.Server }); MakeSide("To", Margin0 + 366, new[] { Kind0.Handheld, Kind0.Server });
            Put(new Line(16, true, -1), Margin0, 366, Inner, 20).Name = "wrong";
            back = Button("Back", false, false, Margin0, Foot, delegate { Go(Page.Games); }); main = ButtonTo("Find games", true, false, Margin0 + Inner, Foot, delegate { Find(); });
        }

        static string Called(Kind0 kind) { return kind == Kind0.Pc ? "PC" : kind.ToString(); }

        void MakeSide(string name, float x, Kind0[] kinds)
        {
            // What lies on the panel is put before it: Windows shows the first one on top.
            float wide = (302 - 10 * (kinds.Length - 1)) / (float)kinds.Length, at = x + 22; foreach (Kind0 one in kinds) { Kind0 kind = one; Pick pick = Put(new Pick(kind.ToString(), Called(kind), name), at, 162, wide, 104); pick.Name = name + " " + Called(kind); pick.Click += delegate { Take(name == "From", kind); }; at += wide + 10; }
            float browse = Press.Wide("Browse", false); Press press = Put(new Press("Browse", false, false) { On = Style.Bar }, x + 324 - browse, 284, browse, 44); press.Name = name + " Browse"; press.AccessibleName = "Browse " + name; press.Click += delegate { Browse(name == "From" ? from : to); };
            Put(new Field(16, false) { On = Style.Bar }, x + 22, 284, 302 - browse - 10, 44).Name = name + " folder"; Put(new Side(name), x, 116, 346, 234).Name = name;
        }

        void SayEnds(Scene s)
        {
            foreach (string name in new[] { "From", "To" })
            {
                Side0 side = name == "From" ? s.From : s.To; foreach (Pick one in parts.OfType<Pick>().Where(p => p.Name.StartsWith(name + " "))) one.Show(one.Name == name + " " + Called(side.Kind) && side.Kind != Kind0.None, name == "From" || s.From.Kind == Kind0.None || one.Name != "To " + Called(s.From.Kind));
                Field field = (Field)parts.First(p => p.Name == name + " folder"); string says = Folder(s, side); bool has = side.Air || side.Folders.Count > 0; field.Show(says, has && !side.Air && side.Kind != Kind0.Handheld && side.Folders.Count == 1, !has);
                // A handheld's name is not cut: where both do not fit, its folder is told on the pointer alone.
                if (side.Kind == Kind0.Handheld && has && field.Cut) field.Show(side.On.Name, false, false); Tell(field, !has ? null : side.Air ? says : side.Kind == Kind0.Server ? s.Server : side.Kind == Kind0.Handheld ? side.Folders[0].Substring(Places.Handheld.Length) : string.Join("\n", side.Folders.ToArray()));
                parts.First(p => p.Name == name + " Browse").Enabled = side.Kind != Kind0.None;
            }
            ((Line)parts.First(p => p.Name == "wrong")).Show(s.Wrong ?? "", Style.Ask, false); main.Enabled = s.From.Set && s.To.Set && s.Wrong == null;
        }

        static string Folder(Scene s, Side0 side)
        {
            if (side.Kind == Kind0.None) return "No selection"; if (side.Air) return side.On.Name + " \u00B7 Wi-Fi";
            if (side.Folders.Count == 0) return side.Kind == Kind0.Handheld ? "Select handheld" : "Select folder";
            if (side.Kind == Kind0.Server) return side.Wrong != null ? side.Folders[0] : s.Server; if (side.Kind == Kind0.Handheld) return side.On.Name + " \u00B7 " + side.Folders[0].Substring(side.Folders[0].LastIndexOf('\\') + 1);
            return side.Folders.Count == 1 ? side.Folders[0] : side.Folders.Count + " folders";
        }

        /// <summary>A kind was picked for a side. What was chosen for another kind there is let go, and the same kind on the other side with it.</summary>
        void Take(bool isFrom, Kind0 kind)
        {
            Side0 side = isFrom ? from : to; if (side.Kind == kind) return; Side0 now = new Side0 { Kind = kind }; if (kind == Kind0.Server && desk.Server != null) now.Folders.Add(desk.Server.Root);
            if (isFrom) { from = now; if (to.Kind == kind || (kind == Kind0.Pc && to.Air)) to = to.Kind == kind ? new Side0() : new Side0 { Kind = to.Kind }; } else to = now;
            Refresh0();
        }

        void Browse(Side0 side)
        {
            if (side.Kind == Kind0.Handheld) { choosing = side; if (!NoWifi(side)) noAir = !Listens(); Go(Page.Which); return; }
            string[] chosen = Folders(side.Kind == Kind0.Server ? "Select RomM library" : "Select game folders", side.Kind == Kind0.Pc, null); if (chosen.Length == 0) return;
            side.Wrong = null;
            if (side.Kind == Kind0.Pc) { side.Folders = new List<string>(); foreach (string one in chosen) { string not; side.Folders = Sorting.With(side.Folders, one, null, out not); if (not != null) { side.Folders.Add(one); break; } } }
            else { GamesFolder found = GamesFolder.Of(chosen[0]); if (found == null) { side.Folders = new List<string> { chosen[0] }; side.Wrong = "Not a RomM library"; } else { Serve(found); side.Folders = new List<string> { found.Root }; } }
            Refresh0();
        }
        // The talk over Wi-Fi knows the server's games alone: from the PC a handheld is reached by cable.
        bool NoWifi(Side0 side) { return side == to && from.Kind == Kind0.Pc; }

        void MakeWhich(Scene s)
        {
            MakeTitle("Select handheld"); middle = Put(new Scroller(), Margin0, 116, Inner + 16, Foot - 116 - 12); float y = 0;
            foreach (Device one in s.Cable) { Device device = one; Wide row = Middle(new Wide(one.Name, "Cable", false), 0, y, Inner, 72); row.Name = one.Root; row.Click += delegate { ByCable(device); }; y += 82; }
            if (s.Air != null && !s.NoCableOnly) { string name = s.Air; Wide row = Middle(new Wide(name, "Wi-Fi", false), 0, y, Inner, 72); row.Name = "air"; row.Click += delegate { choosing.On = new Device { Name = name }; choosing.Air = true; choosing.Wrong = null; choosing.Folders = new List<string>(); Go(Page.Ends); }; y += 82; }
            if (y == 0) { Middle(new Wide("No handheld found", "Searching", true), 0, 0, Inner, 72).Name = "none"; y = 82; }
            y += 4; How("Cable:", "USB mode File transfer", ref y); if (s.NoCableOnly) How("Wi-Fi:", "Not available from PC", ref y); else if (s.NoAir) How("Wi-Fi:", "Port in use by another program", ref y); else if (s.Blocked) How("Wi-Fi:", "Blocked by Windows firewall \u00B7 Allow PixelRelay Helper", ref y); else How("Wi-Fi:", "Use helper in PixelRelay", ref y);
            middle.Fits(y); back = Button("Back", false, false, Margin0, Foot, delegate { Go(Page.Ends); });
        }
        void How(string what, string says, ref float y) { float wide = Style.Wide(what, 16, true); Middle(new Line(16, true, -1), 0, y, wide + 2, 26).Show(what, Color.White, false); Middle(new Line(16, false, -1), wide + 5, y, Inner - wide - 5, 26).Show(says, Style.Soft, false); y += 26; }

        void ByCable(Device device)
        {
            string why, chosen = desk.Choose(Handle, device, out why); if (chosen == null && why == null) return;
            choosing.On = device; choosing.Air = false; choosing.Wrong = why; choosing.Folders = chosen == null ? new List<string>() : new List<string> { choosing == to ? FromServer.GamesFolderOf(chosen) : chosen }; Go(Page.Ends);
        }

        void Find()
        {
            // A server that somebody else of this PC set up may not take anything from this person.
            Server at = desk.Server; if (to.Kind == Kind0.Server && at != null && !beside.Ask("right at " + at.Root, at.Folder.MayWrite, true, true)) { to.Wrong = "No write access"; Refresh0(); return; }
            adding = false; Way way = from.Kind == Kind0.Pc ? to.Kind == Kind0.Server ? Way.PcToServer : Way.PcToHandheld : from.Kind == Kind0.Handheld ? Way.HandheldToServer : Way.ServerToHandheld; opens = to.Kind == Kind0.Server && !from.Air && at != null ? at.Scan : null;
            if (Air) { desk.Begin(way, null); if (at != null && at.Here) helper.Folder = at.Folder; helper.Take(from.Air); }
            else desk.Begin(way, from.On ?? to.On, from.Kind == Kind0.Server ? null : from.Folders, Desk.ToHandheld(way) ? to.Folders[0] : null);
            Go(Page.Work);
        }

        void CopyAfterSetup()
        {
            GamesFolder its = GamesFolder.Served(setup.Folder); if (its != null) { Serve(its); memory.IsUsed = false; } Go(Page.Games);
        }

        T Middle<T>(T one, float x, float y, float w, float h) where T : Drawn { one.At(x, y, w, h); middle.Put(one); return one; }

        void MakeWork(Scene s, Stage stage)
        {
            List<Tile> tiles = Tiles(s); bool ticks = s.View.ToHandheld && stage == Stage.Ready; float right = Margin0 + Inner, left = Margin0;
            if (s.Refused != null) { Put(new Line(16, true, 0), Margin0, Body + 100, Inner, 24).Show(s.Refused, Style.Ask, false).Name = "nothing"; back = Button("Back", false, false, left, Foot, delegate { BackToSource(); }); return; }
            // The line above the buttons has its place: what is long scrolls above it.
            bool notes = stage == Stage.Done || stage == Stage.Ready; middle = Put(new Scroller(), Margin0, Body - Plate.Above, Inner + 16, (notes ? Notes - 2 : Foot - 8) - Body + Plate.Above); middle.TabStop = false; float y = 0;
            for (int i = 0; i < tiles.Count; i += 5)
            {
                // Fewer than a whole row stand in the middle.
                List<Plate> row = tiles.Skip(i).Take(5).Select(t => new Plate(t.Id, ticks)).ToList(); int lines = row.Max(p => p.NameLines); float high = Plate.Above + 88 + 20 * lines, first = tiles.Count < 5 ? (5 - tiles.Count) * Inner / 10f : 0;
                for (int n = 0; n < row.Count; n++) { Plate one = Middle(row[n], first + n * Inner / 5f, y, Inner / 5f, high); if (ticks) one.Click += delegate { if (Air) helper.Tick(one.Id); else desk.Tick(one.Id); Refresh0(); }; }
                y += high + 10;
            }
            middle.Fits(y - 10); bool toServer = s.View.Way == Way.PcToServer; string goes = s.View.FromPc ? "Copy" : s.View.ToHandheld ? "Download" : "Upload";
            if (tiles.Count == 0 && stage == Stage.Ready) { middle.Visible = false; Put(new Line(16, false, 0), Margin0, Body + 100, Inner, 24).Show(Nothing(s), Style.Soft, false).Name = "nothing"; }

            if (stage == Stage.Copying)
            {
                ButtonTo("Stop", false, false, right, Foot, delegate { stopping = true; if (Air) helper.Stop(); else desk.Stop(); Refresh0(); }); string keep = Air ? null : s.View.Way == Way.PcToServer ? "Keep this window open" : "Keep cable connected";
                Put(new Line(16, false, -1), left, Foot, keep == null ? right - left - Press.Wide("Stop", false) - 24 : 200, 48).Name = "now"; if (keep != null) Put(new Line(16, false, 0), 240, Foot, 400, 48).Show(keep, Style.Soft, false).Name = "keep"; return;
            }
            if (stage == Stage.Done)
            {
                bool scans = s.Scan && Scans(s), leads = s.Opens != null && Scans(s); MakeNotes(s.View, scans ? "Next: Scan in RomM" : null);
                if (leads) { main = ButtonTo("Open RomM", true, false, right, Foot, delegate { OpenRomm(); }); Button("Close", false, false, left, Foot, delegate { Close(); }); left += Press.Wide("Close", false) + 12; } else main = ButtonTo("Close", true, false, right, Foot, delegate { Close(); });
                Button(toServer ? "Add more" : "Copy more", false, false, left, Foot, delegate { if (adding) Go(Page.Source); else if (hand != null) ToSync(); else Go(Page.Ends); }); return;
            }
            // A move that was broken off goes on as one, and by a press of its own.
            if (stage == Stage.Stopped && s.View.Moves && s.View.All > 0) { MoveButton(right, 124, delegate { Move0(); }); back = Button("Back", false, false, left, Foot, delegate { BackToSource(); }); return; }
            back = Button("Back", false, false, left, Foot, delegate { if (adding) BackToSource(); else if (hand != null) { seen = DateTime.UtcNow; Go(Page.Compared); } else BackToEnds(); }); if (stage == Stage.Looking && toServer) return; left += Press.Wide("Back", false) + 12;
            bool halfway = stage == Stage.Stopped && s.View.All > 0; if (s.View.FromPc && !halfway) Button("Add folder", false, false, left, Foot, delegate { AddFolders(); });
            if (ticks) Button("Select all", false, false, left, Foot, delegate { if (Air) helper.TickAll(); else desk.TickAll(); Refresh0(); });
            main = ButtonTo(goes, true, false, right, Foot, delegate { if (Air ? helper.Start(helper.Look().Handheld) : desk.Copy()) { if (Scans0(s.View.Way)) scan = true; Refresh0(); } }, toServer ? 124 : 142); if (s.View.MayMove && toServer && !halfway) MoveButton(right - Math.Max(124, Press.Wide(goes, false)) - 12, 106, delegate { Go(Page.Move); }); if (stage == Stage.Ready) MakeNotes(s.View, null);
        }

        /// <summary>Whether RomM has to be told of games that go this way. Over Wi-Fi the app does it.</summary>
        bool Scans0(Way way) { return way == Way.PcToServer || way == Way.HandheldToServer && !Air; }
        static bool Scans(Scene s) { return s.View.Stage == Stage.Done && s.View.Arrived > 0 && (s.View.Way == Way.PcToServer || (s.View.Way == Way.HandheldToServer && !s.From.Air)); }

        static string Nothing(Scene s)
        {
            if (s.View.Have > 0) return "No games to copy \u00B7 " + Words.Number(s.View.Have) + (s.View.ToHandheld ? " already on handheld" : " already on server");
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
            foreach (Stay one in s.Stays.Take(Math.Max(0, MostRows - n))) { bool many = one.Files.Count > 1; Middle(new Row(one.Name, many ? Words.Files(one.Files.Count) + " \u00B7 " + Few(one.Files) : null, one.Reason, ++n == all), 0, y, Inner, many ? 64 : 52); y += many ? 64 : 52; }
            if (n < all) { Middle(new Row(Words.Number(all - n) + " more", null, "", true), 0, y, Inner, 52); y += 52; }
            middle.Fits(y); back = Button("Back", false, false, Margin0, Foot, delegate { if (changed) desk.Look(); Go(listOf); });
        }
        static string Few(List<string> files) { return string.Join(", ", files.Take(4).ToArray()); }

        // ---- what the parts say ----

        void Say(Scene s)
        {
            if (s.Page == Page.Ends) { SayEnds(s); return; } if (s.Page != Page.Work && s.Page != Page.Check && !(s.Page >= Page.Source && s.Page <= Page.Compared)) return;
            View v = s.View; Cell server = new Cell { Kind = "Server", Icon = s.Far ? "Network" : "Server", Name = s.Named, Whole = s.Far ? s.Named + ", " + s.Server : s.Server }, pocket = new Cell { Kind = "Handheld", Icon = "Handheld", Name = v.Handheld == null ? "" : v.Handheld.Name }, pc = SourceCell(v.Sources); pocket.Whole = pocket.Name;
            if (s.Page >= Page.Handhelds && s.Page <= Page.Compared) { SaySync(s, server); return; }
            if (s.Page == Page.Source) { server.Under = s.Far ? Words.Free(s.ServerFree) : Lies(s.Server); bar.Show(new Cell { Kind = "Games from", Name = "Not selected" }, server, 0, "Select source", false); return; }
            if (s.Refused != null) pc = SourceCell(s.From.Folders); pc.Under = v.Moves && v.Stage == Stage.Done && v.Arrived - v.Kept == v.Games ? "Games moved" : v.Size > 0 ? Words.Size(v.Size) : "";
            pocket.Under = v.ToHandheld ? Words.Free(v.Free) : Words.Free(v.FreeFrom); server.Under = v.ToHandheld ? v.OnServer < 0 ? "" : Words.Games(v.OnServer) : Words.Free(v.Stage == Stage.Looking ? s.ServerFree : v.Free);
            if (s.Scan && Scans(s)) { server.Under = "Scan required"; server.UnderAsks = true; }
            // With a handheld each side says how many games it has, and the handheld its room where games go to it.
            bool pair = s.Hand.Length > 0 && !v.FromPc; if (pair) { string room = pocket.Under; Numbers(ref pocket, ref server, s); if (v.ToHandheld) pocket.Under = room; }
            if (v.ToHandheld && v.NoRoom) { pocket.Name = "Too full"; pocket.Asks = true; } else if (v.NoRoom) { server.Name = "Too full"; server.Under = Words.Free(v.Free); server.Asks = true; server.UnderAsks = false; }
            // The side that is gone is the one that says so. From a PC to a handheld it is the PC when the handheld is there.
            if (v.Gone && v.ServerGone) { server.Under = "Not found"; server.UnderAsks = true; }
            else if (v.Gone && (v.Way == Way.PcToServer || (v.Way == Way.PcToHandheld && s.Cable.Any(d => v.Handheld != null && d.Root == v.Handheld.Root)))) { pc.Under = "Not found"; pc.UnderAsks = true; }
            else if (v.Gone) { pocket.Under = "Not connected"; pocket.UnderAsks = true; }
            Cell from = v.FromPc ? pc : pair || v.Way == Way.HandheldToServer ? pocket : server, to = v.ToHandheld && !pair ? pocket : server; string count; double far = 0;
            if (s.Page == Page.Move) { pc.Under = Words.Size(v.Size); bar.Show(pc, server, 0, "Move " + Words.Games(v.Games) + "?", false); return; }
            if (s.Page == Page.Check) { bar.Show(from, to, 0, s.Files ? Out(s.Stays.Sum(x => Math.Max(1, x.Files.Count))) : Folders0(s.Asks.Count), false); return; }
            far = v.Stage == Stage.Done ? 1 : v.Stage == Stage.Copying || v.Stage == Stage.Stopped ? v.Far : 0;
            count = s.Refused != null ? "" : v.Stage == Stage.Looking ? "Searching" + (v.Files > 0 ? " \u00B7 " + Words.Files(v.Files) : "") : v.Stage == Stage.Copying ? Words.Number(v.Arrived) + " of " + Words.Number(v.Games) : v.Stage == Stage.Stopped ? (v.All == 0 ? "" : Words.Stopped(v.Arrived, v.Games)) : v.Stage == Stage.Done ? (v.Moves ? Words.Moved(v.Arrived - v.Kept, v.Games) : Words.Copied(v.Arrived, v.Games))
                : (v.ToHandheld || v.NoRoom) && v.Games > 0 ? Words.Games(v.Games) + " \u00B7 " + Words.Size(v.Size) : Words.Games(v.Games);
            SayTiles(Tiles(s), v.Stage, v.ToHandheld && v.Stage == Stage.Ready); SayNow(v.Now ?? ""); if (main != null && v.Stage != Stage.Done) main.Enabled = v.CanCopy;
            foreach (Press one in parts.OfType<Press>()) { if (one.Name == "Add folder") one.Enabled = v.Stage != Stage.Looking && !v.Gone; if (one.Name == "Stop") one.Enabled = !stopping; if (one.Name == "Move") one.Enabled = v.CanMove; }
            bar.Show(from, to, far, count, v.Stage == Stage.Copying, pair && v.ToHandheld);
        }

        void SayNow(string text) { Line now = parts.FirstOrDefault(p => p.Name == "now") as Line; if (now != null) now.Show(text, Style.Soft, false); }

        void SayTiles(List<Tile> tiles, Stage stage, bool ticks)
        {
            if (middle == null) return; bool part = stage == Stage.Copying || stage == Stage.Stopped || stage == Stage.Done; Dictionary<string, Plate> plates = middle.All<Plate>().ToDictionary(p => p.Id);
            foreach (Tile one in tiles) { Plate plate; if (plates.TryGetValue(one.Id, out plate)) plate.Show(part && one.Done < one.Count && (one.Done > 0 || stage == Stage.Done) ? Words.Number(one.Done) + " of " + Words.Number(one.Count) : Words.Games(one.Count), !part || one.Done > 0, ticks && one.Ticked); }
        }

        // ---- what the player does ----

        /// <summary>Back from what was found: to from and to, as they were chosen. What arrived stays.</summary>
        void BackToEnds() { if (!Air) desk.Begin(Way.PcToServer, null); if (desk.Server != null) desk.Server = desk.Server; Go(Page.Ends); }

        void AddFolders()
        {
            string[] chosen = Folders("Select game folders", true, null); if (chosen.Length == 0) return;
            string why = desk.Add(chosen); from.Folders = desk.View.Sources; Refresh0(); if (why != null) Says(why);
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
                Pressed on = ActiveControl as Pressed; if (Drawn.Framed && on != null && (on is Press || on is Card || on is Choice)) { Press one = on as Press; if (one == null || !one.NotByEnter) on.Press(); } else if (main != null) main.Press();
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
            Bitmap picture = new Bitmap(ClientSize.Width, ClientSize.Height);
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
