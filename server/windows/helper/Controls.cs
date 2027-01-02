// The parts of the window. Each draws itself on the page behind it. Mouse: a part that can be pressed gets lighter under the
// pointer. Keyboard: Tab goes from one to the next, Space presses it, and a thin frame shows where it is, only after Tab.
using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Linq;
using System.Windows.Forms;

namespace PixelRelayHelper
{
    abstract class Drawn : Control
    {
        /// <summary>Whether the keyboard is in use: then what it is on has a frame.</summary>
        public static bool Framed;

        protected Drawn()
        {
            SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true); SetStyle(ControlStyles.Selectable, false);
            TabStop = false; AccessibleRole = AccessibleRole.StaticText;
        }

        public Drawn At(float x, float y, float w, float h) { Bounds = Rectangle.FromLTRB(Style.S(x), Style.S(y), Style.S(x + w), Style.S(y + h)); return this; }
        /// <summary>Its size in the measures of 100 percent.</summary>
        protected float W { get { return Width / Style.Scale; } }
        protected float H { get { return Height / Style.Scale; } }

        /// <summary>It is on the page and not shown now.</summary>
        internal bool Off;
        /// <summary>The color it lies on, where that is not the page.</summary>
        public Color? On;

        /// <summary>
        /// A moment has passed in the window that is open. The window says so to every part of its page, and no part has a clock of its own: one
        /// that is put into a window that is open already is told nothing of becoming visible, and would never start it.
        /// </summary>
        internal virtual void Pass(double seconds) { if (slid < 1) { slid = Math.Min(1, slid + seconds / 0.3); Left = home + (int)(from * Math.Pow(1 - slid, 3)); Invalidate(true); } if (Seen < 1) { Seen = (float)Math.Min(1, Seen + seconds / 0.2); Invalidate(); } }
        int home, from; double slid = 1;
        /// <summary>It comes to its place from the side, the right one when this is more than 0.</summary>
        internal void ComeFrom(float aside) { home = Left; from = Style.S(aside); slid = 0; Left = home + from; }
        /// <summary>How much of it is there while the page changes, from 0 to 1.</summary>
        internal float Seen = 1;

        public abstract void Draw(Graphics g);
        void Page(Graphics g) { if (On != null) g.Clear(On.Value); else Behind(g); }
        void Behind(Graphics g) { Point at = Location; for (Control up = Parent; up != null && !(up is Form); up = up.Parent) at.Offset(up.Location); Style.Behind(g, at.X, at.Y, Width, Height); }
        protected override void OnPaintBackground(PaintEventArgs e) { }
        protected override void OnPaint(PaintEventArgs e)
        {
            if (Seen >= 1 || Width < 1 || Height < 1) { Page(e.Graphics); Draw(e.Graphics); return; }
            Behind(e.Graphics); if (Seen <= 0) return;
            using (Bitmap whole = new Bitmap(Width, Height)) using (System.Drawing.Imaging.ImageAttributes some = new System.Drawing.Imaging.ImageAttributes())
            {
                using (Graphics g = Graphics.FromImage(whole)) { Page(g); Draw(g); } some.SetColorMatrix(new System.Drawing.Imaging.ColorMatrix { Matrix33 = Seen });
                e.Graphics.DrawImage(whole, new Rectangle(0, 0, Width, Height), 0, 0, Width, Height, GraphicsUnit.Pixel, some);
            }
        }

        /// <summary>Draws it and what is in it, for a picture of a page that is not shown.</summary>
        public void Picture(Graphics g)
        {
            GraphicsState before = g.Save(); g.TranslateTransform(Left, Top); g.SetClip(new Rectangle(0, 0, Width, Height), CombineMode.Intersect);
            GraphicsState inner = g.Save(); Draw(g); g.Restore(inner);
            foreach (Drawn one in Controls.OfType<Drawn>().Reverse()) if (one.Top < Height && one.Bottom > 0) one.Picture(g);
            g.Restore(before);
        }

        protected bool Set<T>(ref T was, T now) { if (EqualityComparer<T>.Default.Equals(was, now)) return false; was = now; Invalidate(); return true; }
    }

    /// <summary>A part that can be pressed, with the mouse, with Space, or by a screen reader.</summary>
    abstract class Pressed : Drawn
    {
        protected bool Up, Down;
        protected Pressed() { SetStyle(ControlStyles.Selectable, true); SetStyle(ControlStyles.StandardDoubleClick, false); TabStop = true; Cursor = Cursors.Hand; AccessibleRole = AccessibleRole.PushButton; }

        public void Press() { if (Enabled) OnClick(EventArgs.Empty); }
        protected bool HasFrame { get { ContainerControl window = Framed ? FindForm() : null; return window != null && window.ActiveControl == this; } }
        protected override void OnMouseEnter(EventArgs e) { Set(ref Up, true); base.OnMouseEnter(e); }
        protected override void OnMouseLeave(EventArgs e) { Set(ref Up, false); Set(ref Down, false); base.OnMouseLeave(e); }
        protected override void OnMouseDown(MouseEventArgs e) { if (e.Button == MouseButtons.Left) { Set(ref Down, true); Focus(); } base.OnMouseDown(e); }
        protected override void OnMouseUp(MouseEventArgs e) { Set(ref Down, false); base.OnMouseUp(e); }
        protected override void OnGotFocus(EventArgs e) { Invalidate(); base.OnGotFocus(e); }
        protected override void OnLostFocus(EventArgs e) { Invalidate(); base.OnLostFocus(e); }
        protected override void OnEnabledChanged(EventArgs e) { Up = Down = false; Invalidate(); base.OnEnabledChanged(e); }
        protected override void OnKeyDown(KeyEventArgs e) { if (e.KeyCode == Keys.Space) { e.Handled = true; Press(); } base.OnKeyDown(e); }

        /// <summary>For parts with a tick, whether it is on; null for the others.</summary>
        protected virtual bool? Ticked { get { return null; } }
        protected override AccessibleObject CreateAccessibilityInstance() { return new Voice(this); }
        sealed class Voice : ControlAccessibleObject
        {
            readonly Pressed of; public Voice(Pressed of) : base(of) { this.of = of; }
            public override string DefaultAction { get { return of.Ticked == null ? "Press" : of.Ticked.Value ? "Uncheck" : "Check"; } }
            public override void DoDefaultAction() { of.Press(); }
            public override AccessibleStates State { get { return base.State | (of.Ticked == true ? AccessibleStates.Checked : 0) | (of.Enabled ? 0 : AccessibleStates.Unavailable); } }
        }
    }

    /// <summary>A button: at most two words. The main one is filled with the accent.</summary>
    sealed class Press : Pressed
    {
        readonly bool main, small;
        internal bool IsMain { get { return main; } }
        /// <summary>How large its text is.</summary>
        public float Letter = 16;
        /// <summary>Enter never presses it, also where the keyboard is on it: what it does is not to happen by a key too many.</summary>
        public bool NotByEnter;
        public Press(string text, bool main, bool small) { Text = text; AccessibleName = text; this.main = main; this.small = small; }
        /// <summary>How wide a button with this text is.</summary>
        public static float Wide(string text, bool small) { return (float)Math.Ceiling(Style.Wide(text, 16, true)) + (small ? 36 : 52); }
        public override void Draw(Graphics g)
        {
            Color fill = main ? (Up ? Style.AccentUp : Style.Accent) : Up ? Style.CardUp : Style.Card, border = main ? fill : Up ? Style.BorderUp : Style.Border, ink = Style.Ink, under = On ?? Style.Ground;
            if (!Enabled) { fill = Style.Mix(under, Style.Card, 0.4f); border = Style.Mix(under, Style.Border, 0.4f); ink = Style.Mix(under, Style.Ink, 0.4f); }
            else if (Down) fill = Style.Mix(fill, Style.Page, 0.15f);
            Style.Panel(g, 0, 0, W, H, small ? 12 : 14, fill, border, 2);
            Style.Say(g, Text, Letter, true, ink, 0, 0, W, H, 0);
            if (HasFrame) Style.Frame(g, 3, 3, W - 6, H - 6, small ? 9 : 11);
        }
    }

    /// <summary>One of the two buttons in the window's corner.</summary>
    sealed class Corner : Pressed
    {
        readonly bool close; public Corner(bool close) { this.close = close; AccessibleName = close ? "Close" : "Minimize"; TabStop = false; SetStyle(ControlStyles.Selectable, false); Cursor = Cursors.Default; }
        public override void Draw(Graphics g)
        {
            if (Up) Style.Fill(g, close ? Style.Hex(0xC42B1C) : Style.CardUp, 0, 0, W, H);
            g.SmoothingMode = SmoothingMode.AntiAlias; float x = 13, y = 20, r = 4.8f;
            using (Pen pen = new Pen(Up ? Color.White : Style.Title, 1.4f * Style.Scale))
                if (close) { g.DrawLine(pen, (x - r) * Style.Scale, (y - r) * Style.Scale, (x + r) * Style.Scale, (y + r) * Style.Scale); g.DrawLine(pen, (x - r) * Style.Scale, (y + r) * Style.Scale, (x + r) * Style.Scale, (y - r) * Style.Scale); }
                else Style.Fill(g, pen.Color, x - 4, y - 0.5f, 8, 1.2f);
        }
    }

    /// <summary>One line of text. A path gives way in its middle, anything else at its end; the whole of it is told on the pointer.</summary>
    sealed class Line : Drawn
    {
        string text = ""; Color color; bool path; readonly float size; readonly int side; readonly bool bold;
        public Line(float size, bool bold, int side) { this.size = size; this.bold = bold; this.side = side; AccessibleName = ""; }
        public Line Show(string said, Color ink, bool isPath) { path = isPath; Set(ref color, ink); if (Set(ref text, said ?? "")) AccessibleName = text; return this; }
        public bool Cut { get { return Style.Wide(text, size, bold) > W; } }
        public override void Draw(Graphics g) { Style.Say(g, path ? Style.FitPath(text, size, bold, W) : Style.Fit(text, size, bold, W), size, bold, color, 0, 0, W, H, side); }
    }

    /// <summary>One end of the way: what it is, its name, and its size or room. That line is orange while it waits for the player.</summary>
    struct Cell { public string Kind, Icon, Name, Under; public bool UnderAsks, UnderIsPath; public string Whole; }

    /// <summary>The bar at the top of every page: from where, Disko on the line with one count under it, and to where.</summary>
    sealed class Bar : Drawn
    {
        Cell from, to; float at; string count = ""; bool carries, left, still;
        const float CellWide = 200, Line0 = 214, LineWide = 284, H0 = 112, NameWide = 138;

        /// <summary>Disko stands so far along the line, from 0 to 1, and the way behind him is orange.</summary>
        /// <summary>He goes to the left where the games do, and where nothing goes there is no way behind him.</summary>
        public void Show(Cell a, Cell b, double far, string said, bool parcel, bool toLeft = false, bool stands = false)
        {
            Set(ref left, toLeft); Set(ref still, stands); Set(ref from, a); Set(ref to, b); Set(ref at, (float)Math.Round(far, 3)); Set(ref carries, parcel); Set(ref count, said ?? "");
            string all = "From " + Told(a) + ". To " + Told(b) + ". " + count; if (AccessibleName != all) AccessibleName = all;
        }
        static string Told(Cell c) { return string.Join(", ", new[] { c.Kind, c.Whole ?? c.Name, c.Under }.Where(t => !string.IsNullOrEmpty(t)).ToArray()); }
        /// <summary>What is cut short in a cell, for the pointer, or null.</summary>
        public string Whole(int x) { Cell c = x < Style.S(CellWide) ? from : x > Width - Style.S(CellWide) ? to : new Cell(); return c.Whole != null && c.Whole != c.Name ? c.Whole : null; }

        public override void Draw(Graphics g)
        {
            One(g, from, 0); One(g, to, W - 60 - NameWide);
            float line = 71, wide = Pixels.DiskoWide, go = left ? 1 - at : at, x = Line0 + go * (LineWide - wide), stand = go * (LineWide - wide) + wide / 2;
            Style.Dashes(g, Style.Ahead, Line0, line, LineWide, LineWide); if (at > 0 && !still) { if (left) Style.Dashes(g, Style.Accent, Line0, line, LineWide, LineWide, stand); else Style.Dashes(g, Style.Accent, Line0, line, LineWide, stand); }
            Pixels.Disko(g, x, 72, carries);
            Style.Say(g, count, 16, true, Style.Ink, CellWide, 81, W - 2 * CellWide, 22, 0);
        }

        void One(Graphics g, Cell c, float x)
        {
            if (c.Kind == null) return;
            // Nothing is chosen for it yet: its icon is there, and pale.
            Color lies = Style.At(Left / Style.Scale + x + 22, Top / Style.Scale + 56); Icons.Draw(g, c.Icon ?? (c.Kind == "Handheld" ? "Handheld" : "Folder"), x, 34, 44, c.Icon == null ? Style.Mix(lies, Style.Ink, 0.35f) : Style.Ink, lies);
            // A long name goes on two lines, and gets smaller before a letter of it is left out.
            float size, line; string[] name = Style.Lines(c.Name ?? "", NameWide, new[] { new float[] { 18, 24, 1 }, new float[] { 18, 22, 2 }, new float[] { 16, 20, 2 }, new float[] { 16, 19, 3 }, new float[] { 13, 15, 4 } }, out size, out line);
            bool under = !string.IsNullOrEmpty(c.Under); float left = x + 60, y = (H0 - 16 - line * name.Length - (under ? 20 : 0)) / 2; string kind = c.Kind.ToUpperInvariant();
            // Its letters stand a little apart.
            for (int i = 0; i < kind.Length; i++) Style.Say(g, kind[i].ToString(), 13, true, Style.Label, left + Style.Wide(kind.Substring(0, i), 13, true) + 0.8f * i, y, 60, 16, -1);
            for (int i = 0; i < name.Length; i++) Style.Say(g, name[i], size, true, c.Icon == null ? Style.Label : Style.Ink, left, y + 16 + i * line, NameWide, line, -1);
            float small = under && Style.Wide(c.Under, 16, false) > 130 ? 15 : 16; if (under) Style.Say(g, c.UnderIsPath ? Style.FitPath(c.Under, small, false, 132) : Style.Fit(c.Under, small, false, 132), small, false, c.UnderAsks ? Style.Ask : Style.Soft, left, y + 16 + line * name.Length, 130, 20, -1);
        }
    }

    /// <summary>A console with its games: an icon on a plate in its color, gray until its first game has arrived. Some have a tick.</summary>
    sealed class Plate : Pressed
    {
        public readonly string Id; readonly Console console; readonly string[] name; readonly bool ticks; bool lit = true, ticked; string count = "";
        public const float Above = 8;
        public Plate(string id, bool ticks)
        {
            Id = id; Name = "console " + id; console = Consoles.Of(id) ?? new Console { Id = id, Label = id, Kind = Kind.Cartridge, Color = Style.Faint }; this.ticks = ticks; name = Lines(console.Label);
            if (!ticks) { TabStop = false; SetStyle(ControlStyles.Selectable, false); Cursor = Cursors.Default; AccessibleRole = AccessibleRole.StaticText; } else AccessibleRole = AccessibleRole.CheckButton;
        }
        /// <summary>A name that is wider than its place is written on two lines.</summary>
        static string[] Lines(string label)
        {
            // The widest name that stands on one line fills its place. Any other as wide would touch it.
            float room = label == "Game Boy Advance" ? 142 : 132; if (Style.Wide(label, 16, true) <= room) return new[] { label };
            for (int at = label.LastIndexOf(' '); at > 0; at = label.LastIndexOf(' ', at - 1)) if (Style.Wide(label.Substring(0, at), 16, true) <= room) return new[] { label.Substring(0, at), Style.Fit(label.Substring(at + 1), 16, true, room) };
            return new[] { Style.Fit(label, 16, true, room) };
        }
        public int NameLines { get { return name.Length; } }
        public void Show(string said, bool on, bool tick) { Set(ref count, said); Set(ref lit, on); Set(ref ticked, tick); AccessibleName = console.Label + ", " + said; }
        protected override bool? Ticked { get { return ticks ? ticked : (bool?)null; } }
        protected override void OnMouseEnter(EventArgs e) { if (ticks) base.OnMouseEnter(e); }
        public override void Draw(Graphics g)
        {
            bool dim = ticks && !ticked; float x = (W - 60) / 2, t = dim ? (Up ? 0.92f : 0.75f) : !lit ? 0.62f : 1; Func<Color, Color> over = c => Style.Mix(Style.Ground, c, t);
            Color plate = over(lit ? Style.Mix(console.Color, Style.Page, 0.18f) : Style.Off); if (Up && !dim) plate = Style.Mix(plate, Color.White, 0.12f);
            Style.Panel(g, x, Above, 60, 60, 17, plate, plate, 0); Icons.Draw(g, console.Kind.ToString(), x + 13, Above + 13, 34, over(lit ? Color.White : Style.OffIcon), plate);
            for (int i = 0; i < name.Length; i++) Style.Say(g, name[i], 16, true, over(Style.Ink), 0, Above + 68 + 20 * i, W, 20, 0);
            Style.Say(g, count, 16, false, over(Style.Soft), 0, Above + 68 + 20 * name.Length, W, 20, 0);
            if (ticks) Style.Tick(g, W / 2 + 20, 0, 24, ticked, Up);
            if (HasFrame) Style.Frame(g, 0, 0, W, H, 12);
        }
    }

    /// <summary>A place games can come from, or a device: what it is and one line under that. Dashed, it is not there yet.</summary>
    sealed class Site : Drawn
    {
        readonly string icon, name, says; readonly bool? connected;
        public Site(string icon, string name, string says, bool? connected) { this.icon = icon; this.name = name; this.says = says; this.connected = connected; AccessibleName = name + (says.Length == 0 ? "" : ", " + says) + (connected == true ? ", Connected" : ""); }
        public override void Draw(Graphics g)
        {
            bool none = connected == null; Style.Panel(g, 0, 0, W, H, 14, none ? Style.Ground : Style.Card, none ? Style.Ground : Style.Rim, 2);
            if (none) using (GraphicsPath path = Style.Round(Style.R(1, 1, W - 2, H - 2), 13 * Style.Scale)) using (Pen pen = new Pen(Style.Ahead, 2 * Style.Scale) { DashPattern = new[] { 2f, 1.6f } }) { g.SmoothingMode = SmoothingMode.AntiAlias; g.DrawPath(pen, path); }
            Icons.Draw(g, icon, 16, (H - 28) / 2, 28, none ? Style.OffIcon : Style.Ink, none ? Style.Ground : Style.Card); float top = (H - 50) / 2; Style.Say(g, H != 56 ? Style.Fit(name, 16, true, W - 58 - 150) : Style.FitPath(name, 16, true, W - 58 - 20), 16, true, none ? Style.Soft : Style.Ink, 58, says.Length == 0 ? (H - 20) / 2 : top + 6, W, 20, -1); if (says.Length == 0) return;
            string text = says + (connected == true ? " \u00B7 " : ""); Style.Say(g, H != 56 ? text : Style.Fit(text, 14, false, W - 78), 14, false, Style.Soft, 58, top + 25, W, 18, -1);
            if (connected == true) { float x = 58 + Style.Wide(text, 14, false); Style.Panel(g, x + 1, 30, 8, 8, 4, Style.Live, Style.Live, 0); Style.Say(g, "Connected", 14, false, Style.Soft, x + 14, 25, W, 18, -1); }
        }
    }

    /// <summary>What is missing on one side, or on neither: the two sides with the way between them, and how many games.</summary>
    sealed class Between : Drawn
    {
        readonly string way, name, says, asks; readonly bool done;
        // The room beside its button. What needs more is written smaller.
        const float Most = 424; float size { get { return Style.Wide(says + (asks == null ? "" : " \u00B7 " + asks), 15.5f, false) <= Most ? 15.5f : 13.5f; } }
        internal float Ends { get { return 162 + Style.Wide(says, size, false) + (asks == null ? 0 : Style.Wide(" \u00B7 " + asks, size, false)); } }
        /// <summary>What keeps it from going stands behind its size, in orange: it is about this way alone.</summary>
        public Between(string way, string name, string says, bool done, string asks = null) { this.way = way; this.name = name; this.says = says; this.done = done; this.asks = asks; AccessibleName = name + ", " + says + (asks == null ? "" : " \u00B7 " + asks) + (done ? ". Done." : ""); }
        public override void Draw(Graphics g)
        {
            Style.Panel(g, 0, 0, W, H, 18, Style.Card, Style.Rim, 2); Icons.Draw(g, "Handheld", 24, (H - 36) / 2, 36, Style.Ink, Style.Card); Icons.Draw(g, way, 70, (H - 26) / 2, 26, way == "Equal" ? Style.Soft : Style.Accent, Style.Card); Icons.Draw(g, "Server", 104, (H - 36) / 2, 36, Style.Ink, Style.Card);
            Style.Say(g, name, 19, true, Style.Ink, 162, (H - 48) / 2, W, 26, -1); Style.Say(g, says, size, false, Style.Soft, 162, (H - 48) / 2 + 26, W, 20, -1); if (asks != null) { string dot = " \u00B7 "; Style.Say(g, dot + asks, size, false, Style.Ask, 162 + Style.Wide(says, size, false), (H - 48) / 2 + 26, W, 20, -1); } if (!done) return;
            float x = W - 88, y = (H - 28) / 2; Style.Panel(g, x, y, 28, 28, 14, Style.Good, Style.Good, 0); g.SmoothingMode = SmoothingMode.AntiAlias; Func<float, float, PointF> at = (a, b) => new PointF((x + a) * Style.Scale, (y + b) * Style.Scale); using (Pen pen = new Pen(Color.White, 2.4f * Style.Scale) { StartCap = LineCap.Round, EndCap = LineCap.Round, LineJoin = LineJoin.Round }) g.DrawLines(pen, new[] { at(8.8f, 14.6f), at(12.4f, 18.4f), at(19.4f, 10) });
        }
    }

    /// <summary>What a page of the workspace is about: an icon with its name, and at the right what is to be done there.</summary>
    sealed class Head : Drawn
    {
        readonly string icon, text, aside; public Head(string icon, string text, string aside) { this.icon = icon; this.text = text; this.aside = aside; AccessibleName = text + (aside.Length == 0 ? "" : ", " + aside); }
        public override void Draw(Graphics g) { Icons.Draw(g, icon, 0, (H - 28) / 2, 28, Style.Ink, Style.Ground); Style.Say(g, text, 20, true, Style.Ink, 42, 0, W, H, -1); Style.Say(g, aside, 15, false, Style.Soft, 0, 0, W, H, 1); }
    }

    /// <summary>One of the ways to a handheld, as a large card: its icon, its name, and what it means.</summary>
    sealed class Tile0 : Pressed
    {
        readonly string icon; readonly string[] says; readonly int rows;
        /// <summary>Its line may be of two. Of several cards all have the room for as many as the longest has.</summary>
        public Tile0(string icon, string text, string says, int rows = 1) { this.icon = icon; Text = text; this.says = says.Split('\n'); this.rows = rows; AccessibleName = text + ". " + says.Replace('\n', ' '); }
        public override void Draw(Graphics g)
        {
            float t = Enabled ? 1 : 0.4f; Func<Color, Color> over = c => Style.Mix(Style.Ground, c, t); Color fill = over(Up ? Style.CardUp : Style.Card); if (Down) fill = Style.Mix(fill, Style.Page, 0.15f);
            Style.Panel(g, 0, 0, W, H, 22, fill, Up ? Style.Accent : over(Style.Rim), 2); float y = (H - 122 - 22 * rows) / 2; Icons.Draw(g, icon, (W - 64) / 2, y, 64, over(Style.Ink), fill); Style.Say(g, Text, rows == 1 ? 24 : 21, true, over(Style.Ink), 0, y + 80, W, 32, 0); for (int i = 0; i < says.Length; i++) Style.Say(g, says[i], 16, false, over(Style.Soft), 0, y + 121 + 22 * i, W, 22, 0);
            if (HasFrame) Style.Frame(g, 5, 5, W - 10, H - 10, 17);
        }
    }

    /// <summary>What the player has to do now, a line or two, with the word that counts in bold at the end. It is orange where something is in the way.</summary>
    sealed class Todo : Drawn
    {
        readonly string first, plain, bold; readonly bool asks; readonly float size; readonly int side;
        public Todo(string first, string plain, string bold, bool asks, float size, int side) { this.first = first; this.plain = plain; this.bold = bold; this.asks = asks; this.size = size; this.side = side; AccessibleName = first + (first.Length == 0 || plain.Length + bold.Length == 0 ? "" : first.EndsWith(":") ? " " : ", ") + plain + bold; }
        public override void Draw(Graphics g)
        {
            float line = size * 1.5f, y = first.Length == 0 ? (H - line) / 2 : plain.Length + bold.Length == 0 ? (H - line) / 2 : (H - 2 * line) / 2; if (first.Length > 0) { Style.Say(g, first, size, asks, asks ? Style.Ask : Style.Said, 0, y, W, line, side); y += line; }
            float a = Style.Wide(plain, size, false), b = Style.Wide(bold, size, true), x = side == 0 ? (W - a - b) / 2 : W - a - b; Style.Say(g, plain, size, false, Style.Said, x, y, a, line, -1); Style.Say(g, bold, size, true, Style.Ink, x + a, y, b, line, -1);
        }
    }

    /// <summary>A ring that turns for as long as something is waited for, with a word beside it, or between the two that are compared with the word below.</summary>
    sealed class Ring : Drawn
    {
        string text, from = "Handheld", to = "Server"; readonly bool two; float turn; public Ring(string text, bool two) { this.two = two; Show(text); }
        /// <summary>The picture at the left, where there are two: what is compared with the server.</summary>
        public string From { get { return from; } set { Set(ref from, value ?? "Handheld"); } }
        /// <summary>The picture at the right: the server, or the folder the games go to in its place.</summary>
        public string To { get { return to; } set { Set(ref to, value ?? "Server"); } }
        public void Show(string said) { if (Set(ref text, said)) AccessibleName = said; }
        internal override void Pass(double seconds) { base.Pass(seconds); turn = (turn + (float)(360 * seconds)) % 360; Invalidate(); }
        public override void Draw(Graphics g)
        {
            float wide = Style.Wide(text, 16, false), x = two ? W / 2 - 11 : (W - wide - 34) / 2, y = two ? 9 : (H - 22) / 2; RectangleF ring = Style.R(x + 1.5f, y + 1.5f, 19, 19); g.SmoothingMode = SmoothingMode.AntiAlias;
            using (Pen pen = new Pen(Style.Border, 3 * Style.Scale)) g.DrawEllipse(pen, ring); using (Pen pen = new Pen(Style.Accent, 3 * Style.Scale)) g.DrawArc(pen, ring, 45 + turn, 270);
            if (two) { Icons.Draw(g, from, W / 2 - 78, 0, 40, Style.Ink, Style.Ground); Icons.Draw(g, to, W / 2 + 38, 0, 40, Style.Ink, Style.Ground); Style.Say(g, text, 18, false, Style.Said, 0, 56, W, 28, 0); } else Style.Say(g, text, 16, false, Style.Soft, x + 34, 0, wide + 2, H, -1);
        }
    }

    /// <summary>A folder that was chosen, or what is to be done to choose one. The whole of it is told on the pointer.</summary>
    sealed class Field : Drawn
    {
        string text = ""; bool path, hint; readonly float full; readonly bool bold; public float Aside = 18; /// <summary>Whether a path that is too long gets smaller before it is shortened, as any other text does.</summary>
        public bool Shrinks; float size { get { return (path && !Shrinks) || Style.Wide(text, full, bold) <= Room ? full : full - 3; } }
        /// <summary>What the field is for, in small capitals above what it says, inside it. Null for a field that has its label outside.</summary>
        public string Label;
        public Field(float size, bool bold) { full = size; this.bold = bold; }
        public void Show(string said, bool isPath, bool isHint) { Set(ref path, isPath); Set(ref hint, isHint); if (Set(ref text, said ?? "")) AccessibleName = text; }
        float Room { get { return W - 18 - Aside; } }
        public bool Cut { get { return Style.Wide(text, size, bold) > Room; } }
        public override void Draw(Graphics g)
        {
            if (Label != null)
            {
                Style.Panel(g, 0, 0, W, H, 16, Style.Well, Style.Ahead, 2); string caps = Label.ToUpperInvariant(); float top = (H - 44) / 2;
                for (int i = 0; i < caps.Length; i++) Style.Say(g, caps[i].ToString(), 13, true, Style.Label, 20 + Style.Wide(caps.Substring(0, i), 13, true) + 0.8f * i, top, 60, 16, -1);
                Style.Say(g, path ? Style.FitPath(text, size, bold, Room) : Style.Fit(text, size, bold && !hint, Room), size, bold && !hint, hint ? Style.Label : Style.Ink, 20, top + 18, W, 26, -1); return;
            }
            Draw0(g);
        }
        void Draw0(Graphics g) { Style.Panel(g, 0, 0, W, H, bold ? 16 : 14, Style.Well, Style.Ahead, 2); Style.Say(g, path ? Style.FitPath(text, size, bold, Room) : Style.Fit(text, size, bold && !hint, Room), size, bold && !hint, hint ? Style.Label : Style.Ink, bold ? 20 : 18, 0, W, H, -1); }
    }

    // ---- the pages with Disko at their left ----

    /// <summary>Disko and the server he builds: one light for each part that is done, and a cable once it runs.</summary>
    sealed class Stagehand : Drawn
    {
        string says = ""; int lights; bool carries, wired;
        public void Show(string said, int on, bool parcel, bool cable) { Set(ref lights, on); Set(ref carries, parcel); Set(ref wired, cable); if (Set(ref says, said ?? "")) AccessibleName = "Disko: " + says; }
        public override void Draw(Graphics g)
        {
            // Its own top is 36 below the window's.
            const float foot = 400; Style.Fill(g, Style.Edge, W - 2, 0, 2, H); Pixels.Name(g, 28, 24); Style.Fill(g, Style.Hex(0x050505), 18, foot, 212, 4);
            if (wired) Style.Fill(g, Style.Hex(0xD9D6D0), 100, foot - 27, 40, 5); Pixels.Disko(g, 26, foot, carries, 78 / 10.6f);
            const float cell = 126 / 34f, x = 134, y = foot - 126; Action<Color, float, float, float, float> box = (c, a, b, w, h) => Style.Fill(g, c, x + a * cell, y + b * cell, w * cell, h * cell);
            box(Color.Black, 1, 1, 21, 33); box(Color.Black, 0, 0, 21, 33); box(Style.Hex(0x2B2A31), 1, 1, 19, 31);
            for (int k = 0; k < 4; k++) { box(Color.Black, 3, 3 + k * 7, 15, 5); box(k < lights ? Style.Accent : Style.Hex(0x3B3A40), 15, 5 + k * 7, 2, 1.6f); }
            List<string> lines = Style.Wrapped(says, 15, true, 178); float wide = lines.Max(l => Style.Wide(l, 15, true)) + 26, high = 16 + 20 * lines.Count, top = 264 - high;
            if (says.Length == 0) return; Style.Panel(g, 24, top, wide, high, 14, Style.Paper, Style.Paper, 0); Style.Fill(g, Style.Paper, 50, 264, 12, 8); for (int i = 0; i < lines.Count; i++) Style.Say(g, lines[i], 15, true, Style.OnPaper, 37, top + 8 + 20 * i, 184, 20, -1);
        }
    }

    /// <summary>A mark or an icon with a few words after it: "!" for what is wrong or has to be known before, or one of the icons.</summary>
    sealed class Sign : Drawn
    {
        readonly string mark; readonly bool warns;
        public Sign(string mark, string text, bool warns) { this.mark = mark; this.warns = warns; AccessibleName = text; }
        public override void Draw(Graphics g)
        {
            g.SmoothingMode = SmoothingMode.AntiAlias;
            if (mark == "!") { Style.Panel(g, 1, 1, 20, 20, 10, Style.Accent, Style.Accent, 0); Style.Say(g, "!", 14, true, Style.Page, 1, 1, 20, 20, 0); }
            else Icons.Draw(g, mark, 0, 0, 22, warns ? Style.Ask : Style.Soft, Style.At(Left / Style.Scale + 11, Top / Style.Scale + 11));
            Style.Say(g, Style.Fit(AccessibleName, 15, warns, W - 30), 15, warns, warns ? Style.Ask : Style.Soft, 30, 0, W, H, -1);
        }
    }

    /// <summary>One line that says what has to stay as it is.</summary>
    sealed class Note : Drawn
    {
        readonly string icon;
        public Note(string text, string icon = null) { AccessibleName = text; this.icon = icon; }
        public override void Draw(Graphics g) { Style.Panel(g, 0, 0, W, H, 10, Style.Low, Style.Low, 0); Style.Fill(g, Style.Low, 0, 0, 12, H); Style.Fill(g, Style.Ahead, 0, 0, 4, H); if (icon != null) Icons.Draw(g, icon, 18, (H - 22) / 2, 22, Style.Said, Style.Low); Style.Say(g, AccessibleName, 15.5f, false, Style.Said, icon == null ? 18 : 50, 0, W, H, -1); }
    }

    /// <summary>A field to type in. What is typed is Windows' own to edit: copying, pasting and marking work as anywhere.</summary>
    sealed class Typing : Drawn
    {
        readonly TextBox box; readonly string hint; readonly float aside; public event Action Typed;
        public Typing(string name, string hint, float aside)
        {
            this.hint = hint; this.aside = aside; box = new TextBox { BorderStyle = BorderStyle.None, BackColor = Style.Well, ForeColor = Style.Ink, Font = Style.Typed(18), AccessibleName = name + ", " + hint, MaxLength = 200, TabIndex = 0 }; AccessibleName = box.AccessibleName;
            box.TextChanged += delegate { Seen0(); if (Typed != null) Typed(); }; box.GotFocus += delegate { Seen0(); }; box.LostFocus += delegate { Seen0(); }; Controls.Add(box); Cursor = Cursors.IBeam; Seen0();
        }
        public string Text0 { get { return box.Text; } set { box.Text = value; } }
        // Empty and not typed in, the field says what belongs there.
        void Seen0() { box.Visible = true; box.Width = box.Text.Length == 0 && !box.Focused ? 1 : Wide0; Invalidate(); }
        int Wide0 { get { return Math.Max(1, Width - Style.S(20 + aside)); } }
        protected override void OnResize(EventArgs e) { base.OnResize(e); if (box == null) return; box.Left = Style.S(20); box.Top = (Height - box.Height) / 2; Seen0(); }
        protected override void OnMouseDown(MouseEventArgs e) { base.OnMouseDown(e); box.Width = Wide0; box.Focus(); }
        public override void Draw(Graphics g)
        {
            Style.Panel(g, 0, 0, W, H, 16, Style.Well, box.Focused ? Style.BorderUp : Style.Ahead, 2); string says = box.Text.Length == 0 ? hint : box.Text;
            // In the window the text is the box's own; it stands here for a picture of the page.
            if (box.Text.Length == 0 && !box.Focused || !box.IsHandleCreated) Style.Say(g, Style.Fit(says, 18, box.Text.Length > 0, W - 20 - aside), 18, box.Text.Length > 0, box.Text.Length == 0 ? Style.Label : Style.Ink, 20, 0, W, H, -1);
        }
    }

    /// <summary>What a field came to: a green tick with what was measured, or in orange what is wrong.</summary>
    sealed class Verdict : Drawn
    {
        string text = ""; Mark mark; bool bad; float turn;
        public void Show(string said, Mark how, bool wrong) { bool is0 = Set(ref text, said) | Set(ref mark, how) | Set(ref bad, wrong); if (is0) AccessibleName = text; }
        internal override void Pass(double seconds) { base.Pass(seconds); if (mark != Mark.Works) return; turn = (turn + (float)(360 * seconds)) % 360; Invalidate(); }
        public override void Draw(Graphics g)
        {
            if (text.Length == 0) return; g.SmoothingMode = SmoothingMode.AntiAlias;
            if (mark == Mark.Works) { RectangleF ring = Style.R(4, 4, 14, 14); using (Pen pen = new Pen(Style.Ahead, 3 * Style.Scale)) g.DrawEllipse(pen, ring); using (Pen pen = new Pen(Style.Accent, 3 * Style.Scale)) g.DrawArc(pen, ring, 45 + turn, 270); }
            else if (bad) { Style.Panel(g, 1, 1, 20, 20, 10, Style.Accent, Style.Accent, 0); Style.Say(g, "!", 14, true, Style.Page, 1, 1, 20, 20, 0); }
            else { Style.Panel(g, 2, 2, 18, 18, 9, Style.Good, Style.Good, 0); Func<float, float, PointF> at = (a, b) => new PointF((2 + a) * Style.Scale, (2 + b) * Style.Scale); using (Pen pen = new Pen(Color.White, 1.8f * Style.Scale) { StartCap = LineCap.Round, EndCap = LineCap.Round, LineJoin = LineJoin.Round }) g.DrawLines(pen, new[] { at(5.6f, 9.4f), at(8, 12), at(12.4f, 6.4f) }); }
            Style.Say(g, Style.Fit(text, 15, false, W - 29), 15, false, bad ? Style.Ask : Style.Said, 29, 0, W, H, -1);
        }
    }

    /// <summary>One of the cards that lead on.</summary>
    sealed class Card : Pressed
    {
        readonly string icon; readonly List<string> under; bool ticked;
        /// <summary>A green tick at its right: what this card leads to is done.</summary>
        public bool IsDone { get { return ticked; } set { if (value && !ticked) AccessibleName += " Done."; ticked = value; Invalidate(); } }
        public Card(string icon, string text, string says) { this.icon = icon; Text = text; under = Style.Wrapped(says, 16, false, 468 - (icon.Contains("|") ? 162 + 16 : 44 + 68)); AccessibleName = text + ". " + says; }
        public override void Draw(Graphics g)
        {
            Color fill = Up ? Style.CardUp : Style.Card; if (Down) fill = Style.Mix(fill, Style.Page, 0.15f); float y = (H - 28 - 22 * under.Count) / 2;
            Color ink = Style.Ink, soft = Style.Soft; if (!Enabled) { fill = Style.Mix(Style.Page, fill, 0.4f); ink = Style.Mix(Style.Page, ink, 0.4f); soft = Style.Mix(Style.Page, soft, 0.4f); }
            // A way is shown by its two ends and an arrow, or two.
            string[] way = icon.Split('|'); float x = way.Length == 1 ? 90 : 162; Style.Panel(g, 0, 0, W, H, 20, fill, Up ? Style.RimUp : Style.Rim, 2);
            if (way.Length == 1) Icons.Draw(g, icon, 22, (H - 52) / 2, 52, ink, fill); else { Icons.Draw(g, way[0], 24, (H - 36) / 2, 36, ink, fill); Icons.Draw(g, way[1], 70, (H - 26) / 2, 26, Style.Accent, fill); Icons.Draw(g, way[2], 104, (H - 36) / 2, 36, ink, fill); }
            Style.Say(g, Text, 20, true, ink, x, y, W, 26, -1);
            for (int i = 0; i < under.Count; i++) Style.Say(g, under[i], 16, false, soft, x, y + 28 + 22 * i, W, 22, -1);
            if (ticked) { g.SmoothingMode = SmoothingMode.AntiAlias; float left = W - 54, top = (H - 28) / 2; Style.Panel(g, left, top, 28, 28, 14, Style.Good, Style.Good, 0); Func<float, float, PointF> at = (a, b) => new PointF((left + a * 28 / 24) * Style.Scale, (top + b * 28 / 24) * Style.Scale); using (Pen pen = new Pen(Color.White, 2.6f * Style.Scale) { StartCap = LineCap.Round, EndCap = LineCap.Round, LineJoin = LineJoin.Round }) g.DrawLines(pen, new[] { at(7.4f, 12.6f), at(10.7f, 16.2f), at(16.8f, 8) }); }
            if (HasFrame) Style.Frame(g, 5, 5, W - 10, H - 10, 15);
        }
    }

    /// <summary>Some lines of text.</summary>
    sealed class Words0 : Drawn
    {
        List<string> lines; readonly float size, line, room; readonly bool bold; readonly Color ink;
        public Words0(string text, float size, float line, bool bold, Color ink, float room) { this.size = size; this.line = line; this.bold = bold; this.ink = ink; this.room = room; Show(text); }
        public void Show(string text) { if (AccessibleName == text) return; lines = Style.Wrapped(text, size, bold, room); AccessibleName = text; Invalidate(); }
        public float High { get { return line * lines.Count; } }
        public override void Draw(Graphics g) { for (int i = 0; i < lines.Count; i++) Style.Say(g, lines[i], size, bold, ink, 0, i * line, W, line, -1); }
    }

    /// <summary>How far a row of a page is: it has a number until its turn, turns while it is at work, and has a green tick when it is done.</summary>
    public enum Mark { None, Number, Works, Done }

    /// <summary>One row: what it is, and under it one line that says what it is for.</summary>
    sealed class Step : Drawn
    {
        string title, number, says; List<string> under; Mark mark; float t, turn; readonly float right, wide, below;
        /// <summary>What a row holds below its two lines, where there is something to agree to.</summary>
        public const float Agrees = 36;
        public Step(string title, string says, Mark mark, string number, bool faint, float right, float wide, float below)
        {
            this.below = below; this.right = right; this.wide = wide; Show(title, says, mark, number, faint);
        }
        /// <summary>What it says now. While it is at work the ring goes on turning.</summary>
        public void Show(string title, string says, Mark mark, string number, bool faint)
        {
            float light = faint ? 0.5f : 1; if (this.title == title && this.says == says && this.mark == mark && this.number == number && t == light) return;
            this.title = title; this.says = says; this.number = number; this.mark = mark; t = light; Name = "row " + title; Invalidate(); under = string.IsNullOrEmpty(says) ? new List<string>() : Style.Wrapped(says, 15, false, wide - Lead - 16 - (right == 0 ? 0 : right + 28));
            AccessibleName = title + (string.IsNullOrEmpty(says) ? "" : ". " + says) + (mark == Mark.Done ? " Done." : mark == Mark.Works ? " At work." : "");
        }
        public float High { get { return Math.Max(57, 16 + 22 + 20 * under.Count) + below; } }
        /// <summary>A picture in the place of a mark, or null.</summary>
        public string Icon;
        /// <summary>A green tick at the right: it is there and answers.</summary>
        public bool Ticked { get { return ticked; } set { if (value && !ticked) AccessibleName += " Connected"; ticked = value; Invalidate(); } }
        bool ticked;
        public float Lead { get { return mark == Mark.None && Icon == null ? 16 : 58; } }
        /// <summary>The ring goes round once in a second.</summary>
        internal override void Pass(double seconds) { base.Pass(seconds); if (mark != Mark.Works) return; turn = (turn + (float)(360 * seconds)) % 360; Invalidate(new Rectangle(Style.S(14), 0, Style.S(34), Height)); }
        public override void Draw(Graphics g)
        {
            Color fill = Style.Mix(Style.Page, Style.Card, t); Func<Color, Color> over = c => Style.Mix(fill, c, t); Style.Panel(g, 0, 0, W, H, 17, fill, Style.Mix(Style.Page, Style.Rim, t), 2); float high = H - below, y = (high - 28) / 2;
            if (mark == Mark.Works)
            {
                g.SmoothingMode = SmoothingMode.AntiAlias; RectangleF ring = Style.R(18, y + 2, 24, 24);
                using (Pen pen = new Pen(Style.Ahead, 4 * Style.Scale)) g.DrawEllipse(pen, ring); using (Pen pen = new Pen(Style.Accent, 4 * Style.Scale)) g.DrawArc(pen, ring, 45 + turn, 270);
            }
            else if (mark == Mark.None && Icon != null) Icons.Draw(g, Icon, 16, (high - 30) / 2, 30, over(Style.Ink), fill);
            else if (mark != Mark.None)
            {
                Color dot = mark == Mark.Done ? Style.Good : over(Style.Number); Style.Panel(g, 16, y, 28, 28, 14, dot, dot, 0);
                if (mark == Mark.Number) Style.Say(g, number, 15, true, over(Color.White), 16, y, 28, 28, 0);
                else { g.SmoothingMode = SmoothingMode.AntiAlias; Func<float, float, PointF> at = (a, b) => new PointF((16 + a) * Style.Scale, (y + b) * Style.Scale); using (Pen pen = new Pen(Color.White, 2.2f * Style.Scale) { StartCap = LineCap.Round, EndCap = LineCap.Round, LineJoin = LineJoin.Round }) g.DrawLines(pen, new[] { at(9.4f, 14.6f), at(12.7f, 18.2f), at(18.8f, 10) }); }
            }
            if (Ticked) { g.SmoothingMode = SmoothingMode.AntiAlias; float x = W - 44, at0 = (high - 24) / 2; Style.Panel(g, x, at0, 24, 24, 12, Style.Good, Style.Good, 0); Func<float, float, PointF> at = (a, b) => new PointF((x + a) * Style.Scale, (at0 + b) * Style.Scale); using (Pen pen = new Pen(Color.White, 2.2f * Style.Scale) { StartCap = LineCap.Round, EndCap = LineCap.Round, LineJoin = LineJoin.Round }) g.DrawLines(pen, new[] { at(7.4f, 12.6f), at(10.7f, 16.2f), at(16.8f, 8) }); }
            float top = (high - 22 - 20 * under.Count) / 2; Style.Say(g, title, 17, true, over(Style.Ink), Lead, top, W, 22, -1); for (int i = 0; i < under.Count; i++) Style.Say(g, under[i], 15, false, over(Style.Soft), Lead, top + 22 + 20 * i, W, 20, -1);
        }
    }

    /// <summary>On or off.</summary>
    sealed class Switch : Pressed
    {
        readonly bool on; public Switch(string text, bool on) { this.on = on; Text = text; AccessibleName = text; AccessibleRole = AccessibleRole.CheckButton; On = Style.Card; }
        protected override bool? Ticked { get { return on; } }
        public override void Draw(Graphics g)
        {
            Color fill = on ? Up ? Style.AccentUp : Style.Accent : Up ? Style.BorderUp : Style.Border; Style.Panel(g, 4, 4, W - 8, H - 8, (H - 8) / 2, fill, fill, 0);
            Style.Panel(g, on ? W - 29 : 7, 7, 22, 22, 11, Color.White, Color.White, 0); if (HasFrame) Style.Frame(g, 0, 0, W, H, H / 2);
        }
    }

    /// <summary>A tick with its sentence. Empty it is orange: the page waits for it.</summary>
    sealed class Agree : Pressed
    {
        readonly bool on; public Agree(string text, bool on) { this.on = on; Text = text; AccessibleName = text; AccessibleRole = AccessibleRole.CheckButton; }
        protected override bool? Ticked { get { return on; } }
        public override void Draw(Graphics g) { Style.Tick(g, 4, 4, 24, on, Up, true); Style.Say(g, Text, 16, true, Style.Ink, 40, 4, W, 24, -1); if (HasFrame) Style.Frame(g, 0, 0, W, H, 9); }
    }

    /// <summary>A word that leads to a page in the browser.</summary>
    sealed class Link : Pressed
    {
        /// <summary>Beside a small line it is as small.</summary>
        public bool Small; float Size0 { get { return Small ? 15 : 16; } }
        public Link(string text) { Text = text; AccessibleName = text; AccessibleRole = AccessibleRole.Link; }
        public override void Draw(Graphics g) { Color ink = Up ? Style.AccentUp : Style.Ink; Style.Say(g, Text, Size0, true, ink, 4, 0, W, H, -1); Style.Fill(g, ink, 4, H - 3, W - 9, 1.2f); if (HasFrame) Style.Frame(g, 0, 0, W, H, 6); }
    }

    /// <summary>The last lines of what was written down.</summary>
    sealed class Written : Drawn
    {
        readonly List<string> lines = new List<string>(); static Font font; const int Most = 9, Lead = 10;
        /// <summary>A long line goes on under itself, a little to the right. What has no place is what came before.</summary>
        public Written(IEnumerable<string> said, float wide)
        {
            // Every letter of this typeface has the same width.
            int room = (int)((wide - 32) / (13 * 0.55f)); AccessibleName = string.Join("\n", said.ToArray());
            foreach (string one in said)
            {
                string rest = one, lead = ""; while (rest.Length > room - lead.Length) { int at = rest.LastIndexOf(' ', room - lead.Length); if (at <= (lead.Length == 0 ? Lead : 0)) at = room - lead.Length; lines.Add(lead + rest.Substring(0, at)); rest = rest.Substring(at).TrimStart(); lead = new string(' ', Lead); }
                lines.Add(lead + rest);
            }
            if (lines.Count > Most) lines.RemoveRange(Most, lines.Count - Most);
        }
        public float High { get { return Math.Max(100, 20 + 20 * lines.Count); } }
        /// <summary>What can be read, line by line.</summary>
        internal string Read { get { return string.Join("\n", lines.ToArray()); } }
        public override void Draw(Graphics g)
        {
            Style.Panel(g, 0, 0, W, H, 14, Style.Hex(0x0B0A09), Style.Rim, 2); if (font == null) font = new Font("Consolas", 13 * Style.Scale, FontStyle.Regular, GraphicsUnit.Pixel);
GraphicsState before = g.Save(); g.SetClip(Style.R(16, 0, W - 32, H), CombineMode.Intersect); g.TextRenderingHint = System.Drawing.Text.TextRenderingHint.AntiAlias;
            using (Brush ink = new SolidBrush(Style.Soft)) for (int i = 0; i < lines.Count; i++) g.DrawString(lines[i], font, ink, 16 * Style.Scale, (12 + 20 * i) * Style.Scale, StringFormat.GenericTypographic); g.Restore(before);
        }
    }

    /// <summary>One row of the page "to check": what it is, and at its right the reason, or room for a choice.</summary>
    sealed class Row : Drawn
    {
        readonly string name; string under, reason; readonly bool last; bool dim, path;
        /// <summary>The room at the right end that a button of the row has: the reason ends before it.</summary>
        public float Aside;
        /// <summary>As a line of a table: where the second column begins, which has what else stands under the name, and how wide the last one is, whose words end at its right. 0 for a row of two lines.</summary>
        public float Column, Last;
        public Row(string name, string under, string reason, bool last) { this.name = name; this.under = under; this.reason = reason; this.last = last; Say(); }
        void Say() { AccessibleName = name + (under == null ? "" : ", " + under) + (reason == null ? "" : ", " + reason); }
        /// <summary>What stands at the right end, what stands under the name (a folder where isPath), and whether the name is gray: nothing of it has happened yet.</summary>
        public void Show(string said, string below, bool isPath, bool gray) { bool is0 = Set(ref reason, said) | Set(ref under, below) | Set(ref path, isPath) | Set(ref dim, gray); if (is0) Say(); }
        public override void Draw(Graphics g)
        {
            if (Column > 0)
            {
                float end = W - Aside, at = (H - 1 - 22) / 2, wide = end - Last - 12 - Column;
                Style.Say(g, Style.Fit(name, 16, true, Column - 12), 16, true, dim ? Style.Soft : Style.Ink, 0, at, Column - 12, 22, -1);
                if (under != null) Style.Say(g, path ? Style.FitPath(under, 15, false, wide) : Style.Fit(under, 15, false, wide), 15, false, Style.Soft, Column, at, wide, 22, -1);
                if (reason != null) Style.Say(g, reason, 15, false, Style.Soft, end - Last, at, Last, 22, 1);
                if (!last) Style.Fill(g, Style.Rim, 0, H - 1, W, 1); return;
            }
            float right = reason == null ? 200 : Style.Wide(reason, 16, false), room = W - Aside - right - 16, y = (H - 1 - (under == null ? 22 : 44)) / 2;
            Style.Say(g, Style.Fit(name, 16, true, room), 16, true, dim ? Style.Soft : Style.Ink, 0, y, room, 22, -1); if (under != null) Style.Say(g, path ? Style.FitPath(under, 16, false, room) : Style.Fit(under, 16, false, room), 16, false, Style.Soft, 0, y + 22, room, 22, -1);
            if (reason != null) Style.Say(g, reason, 16, false, Style.Soft, 0, (H - 23) / 2, W - Aside, 22, 1);
            if (!last) Style.Fill(g, Style.Rim, 0, H - 1, W, 1);
        }
    }

    /// <summary>The choice of a console: it opens a list, in which letters lead to a name.</summary>
    sealed class Choice : Pressed
    {
        readonly Console first; string picked; public event Action<string> Picked;
        /// <summary>The console that is suggested stands first in the list. It is not chosen by that.</summary>
        public Choice(string what, Console suggested) { first = suggested; Text = what; AccessibleRole = AccessibleRole.ComboBox; Say(); }
        void Say() { AccessibleName = "Console for " + Text + ", " + (picked == null ? "not chosen" : Consoles.Label(picked)); }
        public void Show(string id) { if (Set(ref picked, id)) Say(); }
        public override void Draw(Graphics g)
        {
            Style.Panel(g, 0, 0, W, H, 12, Up || Down ? Style.CardUp : Style.Card, Up ? Style.BorderUp : Style.Border, 2);
            Color ink = picked == null ? Style.Soft : Style.Ink; Style.Say(g, Style.Fit(picked == null ? "Select console" : Consoles.Label(picked), 16, true, W - 56), 16, true, ink, 18, 0, W, H, -1);
            g.SmoothingMode = SmoothingMode.AntiAlias; float x = W - 25, y = H / 2; using (Brush b = new SolidBrush(ink)) g.FillPolygon(b, new[] { new PointF((x - 3.5f) * Style.Scale, (y - 2.5f) * Style.Scale), new PointF((x + 3.5f) * Style.Scale, (y - 2.5f) * Style.Scale), new PointF(x * Style.Scale, (y + 3) * Style.Scale) });
            if (HasFrame) Style.Frame(g, 3, 3, W - 6, H - 6, 9);
        }

        protected override void OnKeyDown(KeyEventArgs e) { if (e.KeyCode == Keys.Down || e.KeyCode == Keys.F4) { e.Handled = true; Press(); } base.OnKeyDown(e); }
        protected override bool IsInputKey(Keys key) { return key == Keys.Down || base.IsInputKey(key); }

        protected override void OnClick(EventArgs e)
        {
            base.OnClick(e);
            List<Console> all = Consoles.All.OrderBy(c => c.Label, StringComparer.OrdinalIgnoreCase).ToList(); if (first != null) { all.Remove(first); all.Insert(0, first); }
            ListBox list = new ListBox { DrawMode = DrawMode.OwnerDrawFixed, ItemHeight = Style.S(32), BorderStyle = BorderStyle.None, BackColor = Style.Card, IntegralHeight = false, Size = new Size(Width, Style.S(32) * 8), AccessibleName = AccessibleName };
            foreach (Console one in all) list.Items.Add(one.Label); list.SelectedIndex = Math.Max(0, all.FindIndex(c => c.Id == picked));
            list.DrawItem += delegate(object from, DrawItemEventArgs d)
            {
                if (d.Index < 0) return; bool on = (d.State & DrawItemState.Selected) != 0; using (Brush b = new SolidBrush(on ? Style.Border : Style.Card)) d.Graphics.FillRectangle(b, d.Bounds);
                d.Graphics.TranslateTransform(d.Bounds.X, d.Bounds.Y); Style.Say(d.Graphics, all[d.Index].Label, 16, all[d.Index].Id == picked, Style.Ink, 18, 0, d.Bounds.Width / Style.Scale, 32, -1); d.Graphics.ResetTransform();
            };
            // Windows' own slide would be a light one: it lies outside the frame, and a small one of the window's own shows the place.
            Panel frame = new Panel { Size = list.Size, BackColor = Style.Card }; list.Width += SystemInformation.VerticalScrollBarWidth + 2; Panel slide = new Panel { BackColor = Style.Border, Width = Style.S(4), Left = Width - Style.S(7), Enabled = false };
            Action place = delegate { int seen = frame.Height / list.ItemHeight; slide.Height = Math.Max(Style.S(24), frame.Height * seen / all.Count); slide.Top = (frame.Height - slide.Height) * list.TopIndex / Math.Max(1, all.Count - seen); };
            frame.Controls.Add(slide); frame.Controls.Add(list); place(); list.DrawItem += delegate { place(); };
            ToolStripControlHost host = new ToolStripControlHost(frame) { Margin = Padding.Empty, Padding = Padding.Empty, AutoSize = false, Size = frame.Size };
            ToolStripDropDown open = new ToolStripDropDown { Padding = new Padding(1), Margin = Padding.Empty, BackColor = Style.Border, DropShadowEnabled = true, AutoSize = true }; open.Items.Add(host);
            Action<int> choose = delegate(int at) { if (at < 0) return; open.Close(ToolStripDropDownCloseReason.ItemClicked); Show(all[at].Id); if (Picked != null) Picked(all[at].Id); };
            list.MouseMove += delegate(object from, MouseEventArgs m) { int at = list.IndexFromPoint(m.Location); if (at >= 0 && at != list.SelectedIndex) list.SelectedIndex = at; };
            list.MouseClick += delegate(object from, MouseEventArgs m) { choose(list.IndexFromPoint(m.Location)); };
            list.KeyDown += delegate(object from, KeyEventArgs k) { if (k.KeyCode == Keys.Enter || k.KeyCode == Keys.Space) { k.Handled = true; k.SuppressKeyPress = true; choose(list.SelectedIndex); } };
            open.Closed += delegate { if (IsHandleCreated) BeginInvoke((Action)delegate { open.Dispose(); if (!IsDisposed && CanFocus) Focus(); }); };
            open.Show(this, new Point(0, Height + Style.S(4))); list.Focus();
        }
    }

    /// <summary>What a page holds between the bar and its foot. When it is longer than its place it scrolls: wheel, keys, or the slide at its right.</summary>
    sealed class Scroller : Drawn
    {
        sealed class Sheet : Drawn { public Sheet() { AccessibleRole = AccessibleRole.Client; } public override void Draw(Graphics g) { } }
        readonly Sheet sheet = new Sheet(); int held = -1; bool up;
        const float Slide = 16;
        /// <summary>How wide the part is that shows how far the list is scrolled.</summary>
        public float Thumb0 = 6;
        public Scroller() { AccessibleRole = AccessibleRole.Client; Controls.Add(sheet); }

        public void Put(Drawn one) { sheet.Controls.Add(one); Drawn on = one.Controls.OfType<Drawn>().FirstOrDefault() ?? one; on.GotFocus += delegate { if (Framed) Reach(one); }; }
        public IEnumerable<T> All<T>() where T : Drawn { return sheet.Controls.OfType<Drawn>().SelectMany(c => new[] { c }.Concat(c.Controls.OfType<Drawn>())).OfType<T>(); }
        /// <summary>How high all of it is.</summary>
        public void Fits(float high) { sheet.Bounds = new Rectangle(0, sheet.Top, Width - Style.S(Slide), Math.Max(Style.S(high), 1)); Go(sheet.Top); }
        bool Long { get { return sheet.Height > Height; } }
        void Go(int top) { top = Math.Max(Math.Min(0, Height - sheet.Height), Math.Min(0, top)); if (top == sheet.Top) return; sheet.Top = top; sheet.Invalidate(true); Invalidate(); }
        public int Top0 { get { return sheet.Top; } set { Go(value); } }
        void Reach(Control one) { if (one.Top + sheet.Top < 0) Go(-one.Top); else if (one.Bottom + sheet.Top > Height) Go(Height - one.Bottom); }
        public void Wheel(int turns) { Go(sheet.Top + turns * Style.S(60) / 120); }
        public bool Key(Keys key)
        {
            if (!Long) return false;
            switch (key) { case Keys.Down: Go(sheet.Top - Style.S(60)); return true; case Keys.Up: Go(sheet.Top + Style.S(60)); return true; case Keys.PageDown: Go(sheet.Top - Height); return true; case Keys.PageUp: Go(sheet.Top + Height); return true; case Keys.Home: Go(0); return true; case Keys.End: Go(int.MinValue / 2); return true; }
            return false;
        }

        RectangleF Thumb() { float high = Math.Max(Style.S(28), Height * (float)Height / sheet.Height), at = (Height - high) * -sheet.Top / Math.Max(1, sheet.Height - Height); return new RectangleF(Width - Style.S(Thumb0 + 2), at, Style.S(Thumb0), high); }
        public override void Draw(Graphics g)
        {
            if (!Long) return; g.SmoothingMode = SmoothingMode.AntiAlias;
            using (GraphicsPath path = Style.Round(Thumb(), 3 * Style.Scale)) using (Brush b = new SolidBrush(up || held >= 0 ? Style.BorderUp : Style.Border)) g.FillPath(b, path);
        }
        protected override void OnMouseDown(MouseEventArgs e) { if (Long && e.X >= Width - Style.S(Slide)) { RectangleF t = Thumb(); held = e.Y >= t.Top && e.Y <= t.Bottom ? e.Y - (int)t.Top : (int)t.Height / 2; Drag(e.Y); } base.OnMouseDown(e); }
        protected override void OnMouseMove(MouseEventArgs e) { Set(ref up, Long && e.X >= Width - Style.S(Slide)); if (held >= 0) Drag(e.Y); base.OnMouseMove(e); }
        protected override void OnMouseUp(MouseEventArgs e) { held = -1; Invalidate(); base.OnMouseUp(e); }
        protected override void OnMouseLeave(EventArgs e) { Set(ref up, false); base.OnMouseLeave(e); }
        void Drag(int y) { float high = Thumb().Height; Go(-(int)((y - held) / Math.Max(1f, Height - high) * (sheet.Height - Height))); }
    }
}
