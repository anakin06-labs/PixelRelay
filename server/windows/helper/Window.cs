// The one window. Every page has the same bar at its top (from where, how far, to where), what it holds in the middle, and
// its buttons at the foot. A page is made from a Scene, which says how everything stands at that moment, and from nothing else.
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
            if (bytes >= 100L << 30) return (bytes >> 30) + " GB";
            if (bytes >= 10L << 30) return (bytes / (double)(1L << 30)).ToString("0.#", CultureInfo.InvariantCulture) + " GB";
            if (bytes >= 1L << 30) return (bytes / (double)(1L << 30)).ToString("0.0", CultureInfo.InvariantCulture) + " GB";
            if (bytes >= 1L << 20) return (bytes >> 20) + " MB";
            return bytes > 0 ? Math.Max(1, bytes >> 10) + " KB" : "0 MB";
        }

        public static string Free(long bytes) { return bytes == long.MaxValue ? "" : Size(bytes) + " free"; }
        public static string Stopped(int arrived, int total) { return "Stopped \u00B7 " + Number(arrived) + " of " + Number(total); }
        public static string Copied(int arrived, int total) { return arrived == total ? Number(total) + " copied" : Number(arrived) + " of " + Number(total) + " copied"; }
    }

    public enum Page { Start, Connect, Folder, Work, Check, Wifi }

    /// <summary>Everything a page is made from.</summary>
    public sealed class Scene
    {
        public Page Page; public Way Way; public View View = new View(); public Picture Wifi = new Picture();
        public List<Device> Cable = new List<Device>(); public Device Handheld;
        public string Server; public long ServerFree = long.MaxValue; public bool Looked = true;
        public List<Ask> Asks = new List<Ask>(); public List<Stay> Stays = new List<Stay>();
    }

    public sealed class Window : Form
    {
        /// <summary>Its size at a display scale of 100 percent.</summary>
        public const int Wide = 784, High = 560;
        const int Margin0 = 36, Inner = Wide - 2 * Margin0, Body = 208, Foot = 484;

        readonly Desk desk; readonly Helper helper; readonly Func<Scene> scene; readonly Timer timer = new Timer { Interval = 150 }; readonly ToolTip tip = new ToolTip();
        readonly Bar bar = new Bar(); readonly List<Drawn> parts = new List<Drawn>();
        Scroller middle; Press main, back; string made; bool looked, stopping, changed;
        // Where the player is, and what is kept while that page is open.
        Page page = Page.Start; Way way = Way.PcToServer; Device handheld; List<Ask> asks = new List<Ask>(); List<Stay> stays = new List<Stay>(); Picture ended; bool passed; ITalk talk;

        // Windows' own windows that this one opens. The tests answer in their place.
        internal Func<string, bool, string[]> Folders; internal Action<string> Says; internal bool Quiet = false;

        public Window(Desk desk, Helper helper, bool find) : this()
        {
            this.desk = desk; this.helper = helper; talk = helper; scene = Now; looked = !find;
            Folders = delegate(string title, bool several) { try { return PixelRelay.FolderWindow.Ask(Handle, title, several); } catch (COMException) { return new string[0]; } };
            Says = delegate(string what) { MessageBox.Show(this, what, Words.Title, MessageBoxButtons.OK, MessageBoxIcon.Information); };
            timer.Tick += delegate { Refresh0(); }; timer.Start();
            if (find) new System.Threading.Thread(delegate() { GamesFolder found = GamesFolder.Find(); if (desk.Server == null && found != null) { desk.Server = found; helper.Folder = found; } looked = true; }) { IsBackground = true }.Start();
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
            bar.At(Margin0, 52, Inner, 112); bar.MouseMove += delegate(object from, MouseEventArgs e) { Tell(bar, bar.Whole(e.X)); };
            Controls.Add(bar); Controls.Add(less); Controls.Add(close);
        }

        // ---- how it stands ----

        Scene Now()
        {
            View view = desk.View; Picture wired = desk.Wired.Look(false), air = helper.Look(false);
            // Of the two ways the one that is ready is taken, Wi-Fi first; and while its page is open it stays that one.
            if (page != Page.Wifi) talk = air.Stand == Stand.Ready || wired.Stand != Stand.Ready ? (ITalk)helper : desk.Wired;
            Picture wifi = ended ?? talk.Look(page == Page.Wifi);
            if (page == Page.Wifi && ended == null && wifi.Stand == Stand.Done) ended = wifi;
            if (!air.Connected && !wired.Connected) passed = false;
            bool ready = wifi.Stand == Stand.Ready && ended == null && desk.Server != null;
            // A handheld with PixelRelay opens its page by itself, once for each time it connects.
            if ((page == Page.Start && ready && !passed) || ((page == Page.Connect || page == Page.Folder) && ready)) { Go(Page.Wifi); wifi = talk.Look(true); }
            if (page == Page.Wifi && ended == null && wifi.Stand == Stand.Waiting) Go(Page.Connect);
            List<Device> cable = desk.Connected;
            if (page == Page.Connect && cable.Count == 1) { handheld = cable[0]; Go(Page.Folder); }
            if (page == Page.Folder) { Device same = cable.FirstOrDefault(d => d.Root == handheld.Root); if (same == null) Go(Page.Connect); else handheld = same; }
            bool waits = page == Page.Connect || page == Page.Folder || (page == Page.Work && view.Gone) || (page == Page.Wifi && talk == desk.Wired && ended == null && wifi.Stand != Stand.Moving);
            desk.Watching = waits ? 1000 : page == Page.Start ? 2000 : 0;
            if (view.Stage != Stage.Copying && wifi.Stand != Stand.Moving) stopping = false;
            GamesFolder server = desk.Server;
            return new Scene { Page = page, Way = way, View = view, Wifi = wifi, Cable = cable, Handheld = handheld, Server = server == null ? null : server.Root, ServerFree = desk.ServerFree, Looked = looked, Asks = asks, Stays = stays };
        }

        void Go(Page to) { page = to; if (to != Page.Wifi) ended = null; }

        // ---- making a page ----

        /// <summary>What has to be the same for the parts of a page to stay as they are; only what they say changes.</summary>
        static string Kind(Scene s)
        {
            string key = s.Page + "|" + s.Way + "|" + (s.Server == null && s.Looked);
            switch (s.Page)
            {
                case Page.Work: return key + "|" + s.View.Stage + "|" + Tiles(s).Count + string.Join(",", Tiles(s).Select(t => t.Id).ToArray()) + "|" + (s.View.ToCheck > 0) + "|" + s.View.Have;
                case Page.Wifi: return key + "|" + s.Wifi.Stand + "|" + s.Wifi.Handheld + string.Join(",", Tiles(s).Select(t => t.Id).ToArray());
                case Page.Connect: return key + "|" + string.Join(",", s.Cable.Select(d => d.Root).ToArray());
                case Page.Folder: return key + "|" + s.Handheld.Root;
                case Page.Check: return key + "|" + s.Asks.Count + "|" + s.Stays.Count;
                default: return key;
            }
        }

        static bool Moves(Scene s) { return s.Page == Page.Wifi && (s.Wifi.Stand == Stand.Moving || s.Wifi.Stand == Stand.Done); }

        static List<Tile> Tiles(Scene s)
        {
            if (s.Page == Page.Work) return s.View.Tiles.Where(t => s.Way != Way.ServerToHandheld || s.View.Stage == Stage.Ready || t.Ticked).ToList();
            if (!Moves(s) || s.Wifi.Consoles == null) return new List<Tile>();
            return s.Wifi.Consoles.GroupBy(c => Id(c.Key)).Select(g => new Tile { Id = g.Key, Count = g.Sum(c => c.Value[0]), Done = g.Sum(c => c.Value[1]) }).OrderByDescending(t => t.Count).ThenBy(t => Consoles.Label(t.Id), StringComparer.OrdinalIgnoreCase).ToList();
        }
        // The app says the server's folder of a console; two of them may be one console.
        static string Id(string folder) { Console one = Consoles.OfFolder(folder); return one == null ? folder.ToLowerInvariant() : one.Id; }

        /// <summary>A part of the page that is shown, by its name.</summary>
        internal Drawn Part(string name) { return parts.Concat(middle == null ? new Drawn[0] : middle.All<Drawn>()).FirstOrDefault(p => p.Name == name); }
        internal Page Here { get { return page; } }
        internal string Told { get { return bar.AccessibleName; } }

        internal void Refresh0()
        {
            Scene s = scene(); string kind = Kind(s);
            if (kind != made) { made = kind; Make(s); }
            Say(s);
        }

        T Put<T>(T one, float x, float y, float w, float h) where T : Drawn { one.At(x, y, w, h); parts.Add(one); Controls.Add(one); return one; }
        Press Button(string text, bool isMain, bool small, float x, float y, EventHandler does) { Press one = Put(new Press(text, isMain, small), x, y, Press.Wide(text, small), small ? 36 : 48); one.Name = text; one.Click += does; return one; }
        /// <summary>A button whose right edge is here.</summary>
        Press ButtonTo(string text, bool isMain, bool small, float right, float y, EventHandler does) { return Button(text, isMain, small, right - Press.Wide(text, small), y, does); }
        void Tell(Control on, string text) { if (tip.GetToolTip(on) != (text ?? "")) tip.SetToolTip(on, text); }

        void Make(Scene s)
        {
            SuspendLayout(); string had = ActiveControl is Drawn ? ActiveControl.Name : "";
            foreach (Drawn one in parts) { Controls.Remove(one); one.Dispose(); } parts.Clear(); middle = null; main = back = null;
            switch (s.Page)
            {
                case Page.Start: if (s.Server == null && s.Looked) MakeChoice(delegate { ChooseServer(); }); else MakeStart(); break;
                case Page.Connect: MakeConnect(s); break;
                case Page.Folder: MakeFolder(s); break;
                case Page.Check: MakeCheck(s); break;
                case Page.Wifi: if (Moves(s)) MakeWork(s, s.Wifi.Stand == Stand.Moving ? Stage.Copying : Stage.Done); else MakeWifi(s); break;
                default: MakeWork(s, s.View.Stage); break;
            }
            // Tab goes on from where it was when that is still there, else from the page's first part.
            Drawn again = had.Length == 0 ? null : parts.Concat(middle == null ? new Drawn[0] : middle.All<Drawn>()).FirstOrDefault(p => p.Name == had && p.CanSelect); ActiveControl = again;
            ResumeLayout(); Invalidate(true);
        }

        void MakeStart()
        {
            string[][] cards = { new[] { "Pc", "This PC", "to server" }, new[] { "Handheld", "Handheld", "to server" }, new[] { "Server", "Server", "to handheld" } };
            for (int i = 0; i < 3; i++) { Card one = Put(new Card(cards[i][0], cards[i][1], cards[i][2]), Margin0 + i * 244, Body, 224, 240); one.Name = cards[i][1]; Way which = (Way)i; one.Click += delegate { Choose(which); }; }
            Press change = ButtonTo("Change", false, true, Margin0 + Inner, Foot + 6, delegate { ChooseServer(); });
            float left = Style.Wide("Server folder ", 16, false) + 5; Put(new Line(16, false, -1), Margin0, Foot, left, 48).Show("Server folder", Style.Soft, false);
            Put(new Line(16, false, -1), Margin0 + left, Foot, Inner - left - Press.Wide(change.Text, true) - 20, 48).Name = "server";
        }

        void MakeConnect(Scene s)
        {
            middle = Put(new Scroller(), Margin0, Body + 12, Inner + 16, Foot - Body - 20); float y = 0;
            foreach (Device one in s.Cable) { Device device = one; Wide row = Middle(new Wide("Handheld", one.Name, true, false), 0, y, Inner, 84); row.Name = one.Root; row.Show("By cable", false, false); row.Click += delegate { handheld = device; Go(Page.Folder); Refresh0(); }; y += 96; }
            if (s.Cable.Count == 0)
            {
                Middle(new Wide("Usb", "Cable", false, false), 0, 0, Inner, 84).Show("Choose File transfer on it", false, false);
                Middle(new Wide("Wifi", "Wi-Fi", false, false), 0, 96, Inner, 84).Show("Open Use helper in PixelRelay", false, false); y = 192;
            }
            middle.Fits(y - 12);
            back = Button("Back", false, false, Margin0, Foot, delegate { Home(); });
        }

        void MakeFolder(Scene s)
        {
            MakeChoice(delegate { ChooseOnHandheld(); });
            back = Button("Back", false, false, Margin0, Foot, delegate { Home(); });
            ButtonTo("Copy games", false, false, Margin0 + Inner, Foot, delegate { }).Enabled = false;
        }

        /// <summary>The one button of a page that waits for a folder.</summary>
        void MakeChoice(EventHandler does) { main = Button("Choose folder", true, false, (Wide - Press.Wide("Choose folder", false)) / 2, Body + 88, does); }

        void MakeWifi(Scene s)
        {
            Wide up = Put(new Wide(null, s.Wifi.Handheld + " to server", true, true), Margin0, Body + 24, Inner, 72), down = Put(new Wide(null, "Server to " + s.Wifi.Handheld, true, true), Margin0, Body + 108, Inner, 72);
            up.Name = "up"; down.Name = "down"; up.Click += delegate { talk.Tick(true, !talk.Look(false).Up); Refresh0(); }; down.Click += delegate { talk.Tick(false, !talk.Look(false).Down); Refresh0(); };
            back = Button("Back", false, false, Margin0, Foot, delegate { passed = true; Home(); });
            main = ButtonTo("Copy games", true, false, Margin0 + Inner, Foot, delegate { if (talk.Start(talk.Look(false).Handheld)) Refresh0(); });
        }

        T Middle<T>(T one, float x, float y, float w, float h) where T : Drawn { one.At(x, y, w, h); middle.Put(one); return one; }

        void MakeWork(Scene s, Stage stage)
        {
            List<Tile> tiles = Tiles(s); bool wifi = s.Page == Page.Wifi, ticks = !wifi && s.Way == Way.ServerToHandheld && stage == Stage.Ready;
            middle = Put(new Scroller(), Margin0, Body - Plate.Above, Inner + 16, Foot - Body); middle.TabStop = false; float y = 0;
            for (int i = 0; i < tiles.Count; i += 5)
            {
                List<Plate> row = tiles.Skip(i).Take(5).Select(t => new Plate(t.Id, ticks)).ToList(); int lines = row.Max(p => p.NameLines); float high = Plate.Above + 88 + 20 * lines;
                for (int n = 0; n < row.Count; n++) { Plate one = Middle(row[n], n * Inner / 5f, y, Inner / 5f, high); if (ticks) one.Click += delegate { desk.Tick(one.Id); Refresh0(); }; }
                y += high + 10;
            }
            middle.Fits(y - 10);
            if (tiles.Count == 0 && stage == Stage.Ready) { middle.Visible = false; Put(new Line(16, false, 0), Margin0, Body + 100, Inner, 24).Show(Nothing(s), Style.Soft, false).Name = "nothing"; }

            float right = Margin0 + Inner, left = Margin0;
            if (stage == Stage.Copying)
            {
                Press stop = ButtonTo("Stop", false, false, right, Foot, delegate { stopping = true; if (wifi) talk.Stop(); else desk.Stop(); Refresh0(); });
                Put(new Line(16, false, -1), left, Foot, right - left - Press.Wide("Stop", false) - 24, 48).Name = "now"; return;
            }
            if (stage == Stage.Done)
            {
                main = ButtonTo("Close", true, false, right, Foot, delegate { Close(); }); right -= Press.Wide("Close", false) + 12;
                ButtonTo("Copy more", false, false, right, Foot, delegate { passed = true; Home(); }); if (!wifi && s.View.ToCheck > 0) MakeToCheck(s.View.ToCheck, left, false); return;
            }
            back = Button("Back", false, false, left, Foot, delegate { Home(); }); left += Press.Wide("Back", false) + 12;
            if (stage == Stage.Stopped && s.View.All > 0) { main = ButtonTo("Copy games", true, false, right, Foot, delegate { if (desk.Copy()) Refresh0(); }); return; }
            if (s.Way == Way.PcToServer) { Button("Add folder", false, false, left, Foot, delegate { ChooseFolders(); }); left += Press.Wide("Add folder", false) + 12; }
            else { Button("Change folder", false, false, left, Foot, delegate { ChooseOnHandheld(); }); left += Press.Wide("Change folder", false) + 12; }
            main = ButtonTo("Copy games", true, false, right, Foot, delegate { if (desk.Copy()) Refresh0(); }); right -= Press.Wide("Copy games", false) + 12;
            if (s.View.ToCheck > 0) { float w = Style.Wide(Words.Number(s.View.ToCheck) + " to check", 16, false) + 12 + Press.Wide("Show", true); MakeToCheck(s.View.ToCheck, (left + right - w) / 2, true); }
        }

        void MakeToCheck(int count, float x, bool work)
        {
            string text = Words.Number(count) + " to check"; float w = (float)Math.Ceiling(Style.Wide(text, 16, false)) + 1; Line said = Put(new Line(16, false, -1), x, Foot, w, 48); said.Name = "check"; said.Show(text, Style.Ink, false);
            Button("Show", false, true, x + w + 11, Foot + 6, delegate { asks = desk.Asks; stays = desk.Stays; changed = false; Go(Page.Check); Refresh0(); });
        }

        static string Nothing(Scene s)
        {
            if (s.View.Have > 0) return (s.View.Have == 1 ? "The 1 game" : "All " + Words.Games(s.View.Have)) + (s.View.Have == 1 ? " is" : " are") + (s.Way == Way.ServerToHandheld ? " on it already" : " on your server already");
            return "No games in it";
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
            if (n < all) { Middle(new Row("and " + Words.Number(all - n) + " more", null, "", true), 0, y, Inner, 52); y += 52; }
            middle.Fits(y); back = Button("Back", false, false, Margin0, Foot, delegate { Go(Page.Work); if (changed) desk.Look(); Refresh0(); });
        }
        static string Few(List<string> files) { return string.Join(", ", files.Take(4).ToArray()); }

        // ---- what the parts say ----

        void Say(Scene s)
        {
            View v = s.View; Picture w = s.Wifi; Cell from = new Cell(), to = new Cell(); string count = ""; double far = 0; bool parcel = false, both = false, quiet = false;
            Cell server = new Cell { Kind = "Server", Icon = "Server", Name = "RomM", Under = Words.Free(s.ServerFree), Whole = s.Server };
            string name = s.Handheld == null ? "" : s.Handheld.Name; Cell pocket = new Cell { Kind = "Handheld", Icon = "Handheld", Name = name, Whole = name };
            switch (s.Page)
            {
                case Page.Start:
                    if (s.Server == null && s.Looked) { from = new Cell { Kind = "From", Name = "\u2013" }; to = new Cell { Kind = "Server", Icon = "Server", Name = "Not found", Under = "Pick its folder", Asks = true }; break; }
                    from = new Cell { Kind = "From", Name = "Pick below", Asks = true }; to = new Cell { Kind = "To", Name = "\u2013" };
                    Line folder = (Line)parts.First(p => p.Name == "server"); folder.Show(s.Server ?? "Looking for it", Style.Soft, s.Server != null); Tell(folder, folder.Cut ? s.Server : null);
                    break;
                case Page.Connect: pocket = new Cell { Kind = "Handheld", Icon = "Handheld", Name = s.Cable.Count > 1 ? "Pick one" : "Connect it", Asks = true }; Ends(s.Way, pocket, server, out from, out to); break;
                case Page.Folder: pocket.Under = "Pick its folder"; pocket.Asks = true; Ends(s.Way, pocket, server, out from, out to); break;
                case Page.Wifi:
                    pocket.Name = pocket.Whole = w.Handheld; bool here = w.Connected || w.Stand == Stand.Done; pocket.Under = !here ? "Not connected" : w.Free >= 0 ? Words.Free(w.Free) : w.By; pocket.UnderAsks = !here;
                    if (w.NoRoom != null) { if (w.NoRoom == w.Handheld) { pocket.Name = "Too full"; if (w.Free < 0) pocket.Under = w.Handheld; pocket.Asks = true; } else { server.Name = "Too full"; server.Asks = true; } }
                    if (w.ServerGone) { server.Under = "Not there"; server.UnderAsks = true; }
                    from = pocket; to = server;
                    if (w.Stand == Stand.Moving) { far = w.Total == 0 ? 0 : Math.Min(1, (w.Arrived + w.Part) / w.Total); parcel = true; count = Words.Number(w.Arrived) + " of " + Words.Number(w.Total); }
                    else if (w.Stand == Stand.Done) { far = 1; count = Words.Copied(w.Arrived, w.Total); }
                    else if (w.Stand == Stand.Stopped || w.Again) { int arrived = w.Again ? w.AgainArrived : w.Arrived, total = w.Again ? w.AgainTotal : w.Total; far = total == 0 ? 0 : arrived / (double)total; count = Words.Stopped(arrived, total); }
                    else { far = 0.5; quiet = true; both = w.Up && w.Down; count = Words.Games(w.Total); }
                    if (Moves(s)) { SayTiles(Tiles(s), w.Stand == Stand.Done ? Stage.Done : Stage.Copying, false); SayNow(w.Now == null ? "" : Path.GetFileNameWithoutExtension(w.Now)); }
                    else
                    {
                        Side("up", w.Up, w.UpGames, w.UpBytes); Side("down", w.Down, w.DownGames, w.DownBytes); main.Enabled = w.CanStart;
                    }
                    break;
                default:
                    if (s.Way == Way.PcToServer)
                    {
                        string one = v.Sources.Count == 0 ? "" : v.Sources[0]; bool long0 = Style.Wide(one, 20, true) > 124; string leaf = Path.GetFileName(one.TrimEnd('\\'));
                        from = new Cell { Kind = "This PC", Icon = "Pc", Name = v.Sources.Count > 1 ? v.Sources.Count + " folders" : long0 && leaf.Length > 0 ? leaf : one, Under = v.Size > 0 ? Words.Size(v.Size) : "", Whole = string.Join("\n", v.Sources.ToArray()) };
                        if (v.Gone && !v.ServerGone) { from.Under = "Not there"; from.UnderAsks = true; }
                        to = server;
                    }
                    else
                    {
                        if (v.Gone && !v.ServerGone) { pocket.Under = "Not connected"; pocket.UnderAsks = true; }
                        else pocket.Under = s.Way == Way.HandheldToServer ? Words.Free(v.FreeFrom) : Words.Free(v.Free);
                        Ends(s.Way, pocket, server, out from, out to);
                    }
                    if (s.Way != Way.ServerToHandheld && v.Stage != Stage.Looking) to.Under = Words.Free(v.Free);
                    if (v.NoRoom) { to.Name = "Too full"; to.Asks = true; }
                    if (v.ServerGone) { Cell lost = s.Way == Way.ServerToHandheld ? from : to; lost.Under = "Not there"; lost.UnderAsks = true; if (s.Way == Way.ServerToHandheld) from = lost; else to = lost; }
                    if (s.Page == Page.Check) { int n = s.Asks.Sum(a => a.Files.Count) + s.Stays.Sum(x => Math.Max(1, x.Files.Count)); count = Words.Number(n) + " to check"; break; }
                    far = v.Stage == Stage.Done ? 1 : v.Stage == Stage.Copying || v.Stage == Stage.Stopped ? v.Far : 0; parcel = v.Stage == Stage.Copying;
                    count = v.Stage == Stage.Looking ? "Looking" + (v.Files > 0 ? " \u00B7 " + Words.Files(v.Files) : "") : v.Stage == Stage.Copying ? Words.Number(v.Arrived) + " of " + Words.Number(v.Games) : v.Stage == Stage.Stopped ? (v.All == 0 ? "" : Words.Stopped(v.Arrived, v.Games)) : v.Stage == Stage.Done ? Words.Copied(v.Arrived, v.Games)
                        : (s.Way == Way.ServerToHandheld || v.NoRoom) && v.Games > 0 ? Words.Games(v.Games) + " \u00B7 " + Words.Size(v.Size) : Words.Games(v.Games);
                    SayTiles(Tiles(s), v.Stage, s.Way == Way.ServerToHandheld && v.Stage == Stage.Ready); SayNow(v.Now ?? "");
                    if (main != null && v.Stage != Stage.Done) main.Enabled = v.CanCopy;
                    foreach (Press one in parts.OfType<Press>()) if (one.Name == "Add folder" || one.Name == "Change folder") one.Enabled = v.Stage != Stage.Looking && !(v.Gone && s.Way != Way.PcToServer);
                    break;
            }
            if (s.Way == Way.ServerToHandheld && from.Kind == "Server" && s.Page != Page.Start && !(s.Page == Page.Work && v.ServerGone)) from.Under = v.OnServer < 0 ? "" : Words.Games(v.OnServer);
            foreach (Press one in parts.OfType<Press>()) if (one.Name == "Stop") one.Enabled = !stopping;
            bar.Show(from, to, far, count, parcel, both, quiet);
        }

        static void Ends(Way way, Cell pocket, Cell server, out Cell from, out Cell to) { if (way == Way.ServerToHandheld) { from = server; to = pocket; } else { from = pocket; to = server; } }

        void Side(string which, bool ticked, int games, long bytes) { ((Wide)parts.First(p => p.Name == which)).Show(games == 0 ? "0 games" : Words.Games(games) + " \u00B7 " + Words.Size(bytes), ticked, games == 0); }
        void SayNow(string text) { Line now = parts.FirstOrDefault(p => p.Name == "now") as Line; if (now != null) now.Show(text, Style.Soft, false); }

        void SayTiles(List<Tile> tiles, Stage stage, bool ticks)
        {
            if (middle == null) return; bool part = stage == Stage.Copying || stage == Stage.Stopped || stage == Stage.Done; Dictionary<string, Plate> plates = middle.All<Plate>().ToDictionary(p => p.Id);
            foreach (Tile one in tiles) { Plate plate; if (plates.TryGetValue(one.Id, out plate)) plate.Show(part && one.Done < one.Count && (one.Done > 0 || stage == Stage.Done) ? Words.Number(one.Done) + " of " + Words.Number(one.Count) : Words.Games(one.Count), !part || one.Done > 0, ticks && one.Ticked); }
        }

        // ---- what the player does ----

        void Home() { desk.Begin(Way.PcToServer, null); if (desk.Server != null) desk.Server = desk.Server; Go(Page.Start); Refresh0(); }

        void Choose(Way which)
        {
            if (desk.Server == null) { ChooseServer(); if (desk.Server == null) return; }
            way = which;
            if (which == Way.PcToServer) { desk.Begin(which, null); ChooseFolders(); }
            else { desk.Begin(which, null); passed = false; Go(Page.Connect); Refresh0(); }
        }

        void ChooseFolders()
        {
            string[] chosen = Folders("Choose the folders with your games", true);
            if (chosen.Length == 0) return;
            string why = desk.Add(chosen); if (desk.View.Sources.Count > 0) { Go(Page.Work); Refresh0(); }
            if (why != null) Says(why);
        }

        void ChooseServer()
        {
            string[] chosen = Folders("Choose the server's games folder", false);
            if (chosen.Length == 0) return; GamesFolder found = GamesFolder.Of(chosen[0]); looked = true;
            if (found == null) { Says("That is not the server's games folder. It holds a folder named roms."); return; }
            desk.Server = found; helper.Folder = found; Refresh0();
        }

        void ChooseOnHandheld()
        {
            string why, chosen = desk.Choose(Handle, handheld, out why);
            if (why != null) Says(why); if (chosen == null) return;
            desk.Begin(way, handheld); if (way == Way.HandheldToServer) desk.Add(new[] { chosen }); else desk.To(chosen);
            Go(Page.Work); Refresh0();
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
                // Enter is the main button's, unless Tab went to another one.
                Pressed on = ActiveControl as Pressed; if (Drawn.Framed && on != null && (on is Press || on is Card || on is Choice)) on.Press(); else if (main != null) main.Press();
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
            using (Graphics g = Graphics.FromImage(picture)) { DrawPage(g); foreach (Drawn one in Controls.OfType<Drawn>().Reverse()) if (parts.IndexOf(one) < 0 || one != middle || !(middle.All<Drawn>().Count() == 0)) one.Picture(g); }
            return picture;
        }

        protected override CreateParams CreateParams { get { CreateParams p = base.CreateParams; p.Style |= 0x20000 | 0x80000; p.ClassStyle |= 0x20000; return p; } }
        [DllImport("dwmapi.dll")] static extern int DwmSetWindowAttribute(IntPtr window, int what, ref int value, int size);
        protected override void OnHandleCreated(EventArgs e) { base.OnHandleCreated(e); int round = 2; try { DwmSetWindowAttribute(Handle, 33, ref round, 4); } catch (DllNotFoundException) { } }

        protected override void WndProc(ref Message m)
        {
            base.WndProc(ref m);
            // The line at the top moves the window, as in any other.
            if (m.Msg == 0x84 && m.Result == (IntPtr)1) { Point at = PointToClient(new Point(unchecked((int)(long)m.LParam))); if (at.Y < Style.S(40)) m.Result = (IntPtr)2; }
        }

        protected override void OnFormClosing(FormClosingEventArgs e)
        {
            base.OnFormClosing(e); if (e.Cancel || desk == null) return;
            // What is on its way is dropped first, so that nothing half is left.
            timer.Stop(); Hide(); helper.Dispose(); desk.Dispose();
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
