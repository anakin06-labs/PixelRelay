// The one window (PR-PROJECT-2.9): the handheld, the games folder, the games to move and the status, then its buttons. The
// parts stay in their places in every state. What it says is worked out in Words, from one picture of how things stand.
using System;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Drawing.Text;
using System.Globalization;
using System.IO;
using System.Runtime.InteropServices;
using System.Windows.Forms;

namespace PixelRelayHelper
{
    /// <summary>What the window says of each state.</summary>
    public static class Words
    {
        public const string Title = "PixelRelay Helper", Nobody = "No handheld", OpenIt = "Open Use helper on it", Connected = "Connected", NotFound = "Not found";

        public static string Games(int n) { return n == 1 ? "1 game" : n.ToString("N0", CultureInfo.InvariantCulture) + " games"; }

        /// <summary>A size as the app says it.</summary>
        public static string Size(long bytes)
        {
            if (bytes >= 100L << 30) return (bytes >> 30) + " GB";
            if (bytes >= 10L << 30) return (bytes / (double)(1L << 30)).ToString("0.#", CultureInfo.InvariantCulture) + " GB";
            if (bytes >= 1L << 30) return (bytes / (double)(1L << 30)).ToString("0.0", CultureInfo.InvariantCulture) + " GB";
            if (bytes >= 1L << 20) return (bytes >> 20) + " MB";
            return bytes > 0 ? Math.Max(1, bytes >> 10) + " KB" : "0 MB";
        }

        static string Of(int arrived, int total) { return arrived.ToString("N0", CultureInfo.InvariantCulture) + " of " + Games(total); }

        public static string Status(Picture p)
        {
            switch (p.Stand)
            {
                case Stand.Ready: return p.NoRoom != null ? "Not enough room on " + p.NoRoom : p.Again ? "Stopped \u00B7 " + Of(p.AgainArrived, p.AgainTotal) : "Ready";
                case Stand.Moving: return Of(p.Arrived, p.Total);
                case Stand.Done: return "Done \u00B7 " + Games(p.Total);
                case Stand.Stopped: return "Stopped \u00B7 " + Of(p.Arrived, p.Total);
                default: return "Waiting for a handheld";
            }
        }
    }

    static class Style
    {
        public static readonly Color Page = Color.FromArgb(0xF3, 0xF1, 0xEC), Ink = Color.FromArgb(0x1A, 0x1A, 0x1A), Soft = Color.FromArgb(0x6B, 0x6B, 0x6B), Dim = Color.FromArgb(0xA5, 0xA2, 0x9A),
            Line = Color.FromArgb(0xCF, 0xCC, 0xC4), Edge = Color.FromArgb(0xB9, 0xB6, 0xAE), Accent = Color.FromArgb(0xE8, 0x87, 0x1E), Track = Color.FromArgb(0xDE, 0xDB, 0xD3),
            Fill = Color.FromArgb(0xF3, 0xB8, 0x71), Good = Color.FromArgb(0xCF, 0xE5, 0xC2), Green = Color.FromArgb(0x4C, 0x9F, 0x3A), Grey = Color.FromArgb(0xB5, 0xB2, 0xAA);
        public static float Scale = 1;
        public static int S(float n) { return (int)Math.Round(n * Scale); }
        public static Font Body, Bold, Small, Pixel;

        public static GraphicsPath Round(RectangleF r, float corner)
        {
            float d = corner * 2; GraphicsPath path = new GraphicsPath();
            path.AddArc(r.X, r.Y, d, d, 180, 90); path.AddArc(r.Right - d, r.Y, d, d, 270, 90); path.AddArc(r.Right - d, r.Bottom - d, d, d, 0, 90); path.AddArc(r.X, r.Bottom - d, d, d, 90, 90);
            path.CloseFigure(); return path;
        }

        public static void Panel(Graphics g, Rectangle at, Color fill, Color edge, float width, float corner)
        {
            g.SmoothingMode = SmoothingMode.AntiAlias; float w = width * Scale;
            using (GraphicsPath path = Round(new RectangleF(at.X + w / 2, at.Y + w / 2, at.Width - w - 0.5f, at.Height - w - 0.5f), corner * Scale))
            using (Brush brush = new SolidBrush(fill)) using (Pen pen = new Pen(edge, w)) { g.FillPath(brush, path); g.DrawPath(pen, path); }
        }

        public static void Say(Graphics g, string text, Font font, Rectangle at, Color color, TextFormatFlags how)
        {
            TextRenderer.DrawText(g, text, font, at, color, how | TextFormatFlags.NoPrefix | TextFormatFlags.SingleLine | TextFormatFlags.NoPadding);
        }
    }

    abstract class Drawn : Control
    {
        protected Drawn() { SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true); TabStop = false; BackColor = Style.Page; AccessibleRole = AccessibleRole.StaticText; }
        protected void Set(ref string what, string text) { if (what == text) return; what = text; Invalidate(); }
    }

    /// <summary>A field that states one thing: a dot where there is one, the text, and a small line at its right end.</summary>
    sealed class Field : Drawn
    {
        string text = "", right = ""; bool? on; bool path;
        public void Show(bool? dot, string said, string end, bool isPath) { if (dot != on) { on = dot; Invalidate(); } path = isPath; Set(ref text, said); Set(ref right, end); AccessibleName = said + " " + end; }
        protected override void OnPaint(PaintEventArgs e)
        {
            Style.Panel(e.Graphics, ClientRectangle, Color.White, Style.Line, 1, 6);
            int x = Style.S(11), end = Width - Style.S(11);
            if (on.HasValue) { int d = Style.S(9); using (Brush b = new SolidBrush(on.Value ? Style.Green : Style.Grey)) e.Graphics.FillEllipse(b, x, (Height - d) / 2, d, d); x += d + Style.S(8); }
            if (right.Length > 0)
            {
                int w = TextRenderer.MeasureText(e.Graphics, right, Style.Small, Size.Empty, TextFormatFlags.NoPadding).Width;
                Style.Say(e.Graphics, right, Style.Small, new Rectangle(end - w, 0, w, Height), Style.Soft, TextFormatFlags.VerticalCenter); end -= w + Style.S(8);
            }
            Style.Say(e.Graphics, text, Style.Body, new Rectangle(x, 0, end - x, Height), Style.Ink, TextFormatFlags.VerticalCenter | (path ? TextFormatFlags.PathEllipsis : TextFormatFlags.EndEllipsis));
        }
    }

    /// <summary>The status: its words, over a bar that fills while games move and is green when they are done.</summary>
    sealed class Bar : Drawn
    {
        string text = ""; float part; bool good;
        public void Show(string said, float filled, bool done) { if (filled != part || done != good) { part = filled; good = done; Invalidate(); } Set(ref text, said); AccessibleName = said; }
        protected override void OnPaint(PaintEventArgs e)
        {
            Graphics g = e.Graphics; g.SmoothingMode = SmoothingMode.AntiAlias;
            using (GraphicsPath path = Style.Round(new RectangleF(0, 0, Width - 1, Height - 1), 5 * Style.Scale))
            {
                using (Brush b = new SolidBrush(good ? Style.Good : Style.Track)) g.FillPath(b, path);
                if (part > 0) { g.SetClip(path); using (Brush b = new SolidBrush(Style.Fill)) g.FillRectangle(b, 0, 0, Width * part, Height); g.ResetClip(); }
            }
            Style.Say(g, text, Style.Body, ClientRectangle, Style.Ink, TextFormatFlags.VerticalCenter | TextFormatFlags.HorizontalCenter | TextFormatFlags.EndEllipsis);
        }
    }

    sealed class Press : Button
    {
        readonly bool main;
        public Press(string text, bool main) { Text = text; this.main = main; SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer, true); BackColor = Style.Page; Cursor = Cursors.Hand; }
        protected override void OnPaint(PaintEventArgs e)
        {
            e.Graphics.Clear(Style.Page);
            Color fill = main ? (Enabled ? Style.Accent : Color.FromArgb(0xEF, 0xC7, 0x9A)) : Color.White;
            Style.Panel(e.Graphics, ClientRectangle, fill, main ? fill : Style.Edge, 1, 6);
            if (Focused && ShowFocusCues) { Rectangle r = ClientRectangle; r.Inflate(-Style.S(4), -Style.S(4)); ControlPaint.DrawFocusRectangle(e.Graphics, r); }
            Style.Say(e.Graphics, Text, main ? Style.Bold : Style.Body, ClientRectangle, main ? Color.White : Enabled ? Style.Ink : Style.Dim, TextFormatFlags.VerticalCenter | TextFormatFlags.HorizontalCenter);
        }
    }

    /// <summary>One direction: which way, how many games, how much, and its tick.</summary>
    sealed class Way : CheckBox
    {
        string count = "", size = ""; bool lit;
        public Way() { SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer, true); AutoCheck = false; BackColor = Style.Page; }
        public void Show(string way, string games, string much, bool ticked, bool can, bool dim)
        {
            if (Text == way && count == games && size == much && Checked == ticked && Enabled == can && lit == !dim) return;
            Text = way; count = games; size = much; Checked = ticked; Enabled = can; lit = !dim; AccessibleName = way + " " + games + " " + much; Invalidate();
        }
        protected override void OnPaint(PaintEventArgs e)
        {
            Graphics g = e.Graphics; g.Clear(Style.Page);
            Style.Panel(g, ClientRectangle, Color.White, Checked ? Style.Accent : Style.Line, Checked ? 2 : 1, 8);
            int box = Style.S(18), x = Style.S(11), y = Style.S(9), h = Style.S(18); Rectangle tick = new Rectangle(Width - Style.S(9) - box, Style.S(9), box, box);
            Style.Panel(g, tick, Checked ? Style.Accent : Color.White, Checked ? Style.Accent : Style.Edge, 1, 4);
            if (Checked) using (Pen pen = new Pen(Color.White, 1.8f * Style.Scale)) g.DrawLines(pen, new[] { new PointF(tick.X + box * 0.26f, tick.Y + box * 0.52f), new PointF(tick.X + box * 0.43f, tick.Y + box * 0.7f), new PointF(tick.X + box * 0.75f, tick.Y + box * 0.3f) });
            Style.Say(g, Text, Style.Bold, new Rectangle(x, y, tick.X - x - Style.S(4), h), lit ? Style.Ink : Style.Dim, TextFormatFlags.VerticalCenter | TextFormatFlags.EndEllipsis);
            Style.Say(g, count, Style.Small, new Rectangle(x, y + h, Width - x, h), lit ? Style.Soft : Style.Dim, TextFormatFlags.VerticalCenter);
            Style.Say(g, size, Style.Small, new Rectangle(x, y + 2 * h, Width - x, h), lit ? Style.Soft : Style.Dim, TextFormatFlags.VerticalCenter);
            if (Focused && ShowFocusCues) { Rectangle r = ClientRectangle; r.Inflate(-Style.S(4), -Style.S(4)); ControlPaint.DrawFocusRectangle(g, r); }
        }
    }

    public sealed class HelperWindow : Form
    {
        readonly Helper helper;
        readonly Field handheld = new Field(), folder = new Field();
        readonly Way toPc = new Way(), toHandheld = new Way();
        readonly Bar status = new Bar();
        readonly Press change = new Press("Change", false), start = new Press("Start", true), close = new Press("Close", false), stop = new Press("Stop", false);
        readonly Timer timer = new Timer { Interval = 250 };
        string named; bool looked;

        [DllImport("gdi32.dll")] static extern IntPtr AddFontMemResourceEx(IntPtr font, uint length, IntPtr reserved, out uint count);
        static readonly PrivateFontCollection fonts = new PrivateFontCollection();

        static Font PixelFont(float size)
        {
            using (Stream from = typeof(HelperWindow).Assembly.GetManifestResourceStream("silkscreen_bold.ttf"))
            {
                byte[] all = new byte[from.Length]; from.Read(all, 0, all.Length);
                // Kept for as long as the window is there: Windows reads the letters from it.
                IntPtr at = Marshal.AllocCoTaskMem(all.Length); Marshal.Copy(all, 0, at, all.Length); uint count;
                fonts.AddMemoryFont(at, all.Length); AddFontMemResourceEx(at, (uint)all.Length, IntPtr.Zero, out count);
            }
            FontFamily family = fonts.Families[0];
            return new Font(family, size, family.IsStyleAvailable(FontStyle.Regular) ? FontStyle.Regular : FontStyle.Bold, GraphicsUnit.Pixel);
        }

        public HelperWindow(Helper helper, bool find)
        {
            this.helper = helper; looked = !find;
            using (Graphics g = CreateGraphics()) Style.Scale = g.DpiX / 96f;
            Style.Body = new Font("Segoe UI", 13 * Style.Scale, GraphicsUnit.Pixel); Style.Bold = new Font("Segoe UI Semibold", 13 * Style.Scale, GraphicsUnit.Pixel);
            Style.Small = new Font("Segoe UI", 12 * Style.Scale, GraphicsUnit.Pixel); Style.Pixel = PixelFont(13 * Style.Scale);
            Text = Words.Title; Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath);
            FormBorderStyle = FormBorderStyle.FixedSingle; MaximizeBox = false; StartPosition = FormStartPosition.CenterScreen; AutoScaleMode = AutoScaleMode.None;
            BackColor = Style.Page; DoubleBuffered = true; ClientSize = new Size(Style.S(341), Style.S(358));
            Put(handheld, 14, 33, 313, 34); Put(folder, 14, 100, 226, 34); Put(change, 248, 100, 79, 34);
            Put(toPc, 14, 167, 152, 72); Put(toHandheld, 174, 167, 153, 72); Put(status, 14, 272, 313, 26);
            Put(start, 135, 310, 92, 34); Put(close, 235, 310, 92, 34); Put(stop, 235, 310, 92, 34);
            change.Click += delegate { Choose(); };
            toPc.Click += delegate { helper.Tick(true, !toPc.Checked); Draw(); };
            toHandheld.Click += delegate { helper.Tick(false, !toHandheld.Checked); Draw(); };
            start.Click += delegate { if (helper.Start(named)) { Draw(); stop.Focus(); } };
            stop.Click += delegate { helper.Stop(); };
            close.Click += delegate { Close(); };
            timer.Tick += delegate { Draw(); }; timer.Start();
            if (find) new System.Threading.Thread(delegate() { GamesFolder found = GamesFolder.Find(); if (helper.Folder == null) helper.Folder = found; looked = true; }) { IsBackground = true }.Start();
            Draw();
        }

        void Put(Control one, int x, int y, int w, int h) { one.Bounds = new Rectangle(Style.S(x), Style.S(y), Style.S(w), Style.S(h)); Controls.Add(one); }

        /// <summary>Everything the window shows, from one picture. The parts never move.</summary>
        void Draw()
        {
            Picture p = helper.Look(); bool moving = p.Stand == Stand.Moving, ready = p.Stand == Stand.Ready;
            named = p.Handheld;
            handheld.Show(p.Connected, p.Connected ? p.Handheld : Words.Nobody, p.Connected ? Words.Connected : Words.OpenIt, false);
            folder.Show(null, p.Folder ?? (looked ? Words.NotFound : ""), "", true);
            Show(toPc, "To this PC", p.Connected, p.UpGames, p.UpBytes, p.Up, ready);
            Show(toHandheld, "To " + (p.Connected ? p.Handheld : "handheld"), p.Connected, p.DownGames, p.DownBytes, p.Down, ready);
            status.Show(Words.Status(p), moving && p.Total > 0 ? p.Arrived / (float)p.Total : 0, p.Stand == Stand.Done);
            change.Enabled = !moving; start.Enabled = p.CanStart; start.Visible = close.Visible = !moving; stop.Visible = moving;
        }

        static void Show(Way way, string name, bool there, int games, long bytes, bool ticked, bool ready)
        {
            bool some = there && games > 0;
            way.Show(name, there ? Words.Games(games) : "\u2013", some ? Words.Size(bytes) : "", some && ticked, some && ready, !some);
        }

        void Choose()
        {
            using (FolderBrowserDialog ask = new FolderBrowserDialog { Description = "The server's games folder", ShowNewFolderButton = false })
            {
                if (helper.Folder != null) ask.SelectedPath = helper.Folder.Root;
                if (ask.ShowDialog(this) == DialogResult.OK) { helper.Folder = GamesFolder.Of(ask.SelectedPath); looked = true; }
            }
            Draw();
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            base.OnPaint(e);
            Label(e.Graphics, "HANDHELD", 10); Label(e.Graphics, "GAMES FOLDER", 77); Label(e.Graphics, "GAMES TO MOVE", 144); Label(e.Graphics, "STATUS", 249);
        }

        static void Label(Graphics g, string text, int y)
        {
            g.TextRenderingHint = TextRenderingHint.AntiAliasGridFit;
            float w; using (Brush ink = new SolidBrush(Style.Ink)) { w = g.MeasureString(text, Style.Pixel, PointF.Empty, StringFormat.GenericTypographic).Width; g.DrawString(text, Style.Pixel, ink, Style.S(14), Style.S(y + 1), StringFormat.GenericTypographic); }
            using (Pen line = new Pen(Style.Line, Style.Scale)) g.DrawLine(line, Style.S(14) + w + Style.S(8), Style.S(y + 9), Style.S(327), Style.S(y + 9));
        }

        protected override void OnFormClosed(FormClosedEventArgs e) { timer.Stop(); helper.Dispose(); base.OnFormClosed(e); }
    }
}
