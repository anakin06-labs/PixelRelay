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

        public abstract void Draw(Graphics g);
        void Page(Graphics g) { Point at = Location; for (Control up = Parent; up != null && !(up is Form); up = up.Parent) at.Offset(up.Location); Style.Behind(g, at.X, at.Y, Width, Height); }
        protected override void OnPaintBackground(PaintEventArgs e) { }
        protected override void OnPaint(PaintEventArgs e) { Page(e.Graphics); Draw(e.Graphics); }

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
        public Press(string text, bool main, bool small) { Text = text; AccessibleName = text; this.main = main; this.small = small; }
        /// <summary>How wide a button with this text is.</summary>
        public static float Wide(string text, bool small) { return (float)Math.Ceiling(Style.Wide(text, 16, true)) + (small ? 36 : 52); }
        public override void Draw(Graphics g)
        {
            Color fill = main ? (Up ? Style.AccentUp : Style.Accent) : Up ? Style.CardUp : Style.Card, border = main ? fill : Up ? Style.BorderUp : Style.Border, ink = Style.Ink;
            if (!Enabled) { fill = Style.Mix(Style.Page, Style.Card, 0.4f); border = Style.Mix(Style.Page, Style.Border, 0.4f); ink = Style.Mix(Style.Page, Style.Ink, 0.4f); }
            else if (Down) fill = Style.Mix(fill, Style.Page, 0.15f);
            Style.Panel(g, 0, 0, W, H, small ? 12 : 14, fill, border, 2);
            Style.Say(g, Text, 16, true, ink, 0, 0, W, H, 0);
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
        public Line(float size, bool bold, int side) { this.size = size; this.bold = bold; this.side = side; }
        public Line Show(string said, Color ink, bool isPath) { path = isPath; Set(ref color, ink); if (Set(ref text, said ?? "")) AccessibleName = text; return this; }
        public bool Cut { get { return Style.Wide(text, size, bold) > W; } }
        public override void Draw(Graphics g) { Style.Say(g, path ? Style.FitPath(text, size, bold, W) : Style.Fit(text, size, bold, W), size, bold, color, 0, 0, W, H, side); }
    }

    /// <summary>One end of the way: what it is, its name, and its size or room. It is orange while it waits for the player.</summary>
    struct Cell { public string Kind, Icon, Name, Under; public bool Asks, UnderAsks; public string Whole; }

    /// <summary>The bar at the top of every page: from where, Disko on the line with one count under it, and to where.</summary>
    sealed class Bar : Drawn
    {
        Cell from, to; float at; string count = ""; bool carries, both, still;
        const float CellWide = 226, Line0 = 248, LineWide = 216, H0 = 112;

        /// <summary>Disko stands so far along the line, from 0 to 1, and the way behind him is orange unless it is told to be quiet.</summary>
        public void Show(Cell a, Cell b, double far, string said, bool parcel, bool twoWays, bool quiet)
        {
            Set(ref from, a); Set(ref to, b); Set(ref at, (float)Math.Round(far, 3)); Set(ref carries, parcel); Set(ref both, twoWays); Set(ref still, quiet); Set(ref count, said ?? "");
            string all = "From " + Told(a) + ". To " + Told(b) + ". " + count; if (AccessibleName != all) AccessibleName = all;
        }
        static string Told(Cell c) { return string.Join(", ", new[] { c.Kind, c.Whole ?? c.Name, c.Asks && c.Whole != null && c.Whole != c.Name ? c.Name : null, c.Under }.Where(t => !string.IsNullOrEmpty(t)).ToArray()); }
        /// <summary>What is cut short in a cell, for the pointer, or null.</summary>
        public string Whole(int x) { Cell c = x < Style.S(CellWide) ? from : x > Width - Style.S(CellWide) ? to : new Cell(); return c.Whole != null && c.Whole != c.Name ? c.Whole : null; }

        public override void Draw(Graphics g)
        {
            Style.Panel(g, 0, 0, W, H, 20, Style.Bar, Style.Rim, 2);
            Style.Fill(g, Style.Rim, 224, 2, 2, H - 4); Style.Fill(g, Style.Rim, W - 226, 2, 2, H - 4);
            One(g, from, 22); One(g, to, W - 204);
            float line = 71, wide = Pixels.DiskoWide, x = Line0 + at * (LineWide - wide), until = both ? LineWide : at <= 0 || still ? 0 : at * (LineWide - wide) + wide / 2;
            Style.Dashes(g, Style.Ahead, Line0, line, LineWide, LineWide); Style.Dashes(g, Style.Accent, Line0, line, LineWide, until);
            Pixels.Disko(g, x, 72, carries);
            Style.Say(g, count, 16, true, Style.Ink, CellWide, 81, W - 2 * CellWide, 22, 0);
        }

        static void One(Graphics g, Cell c, float x)
        {
            if (c.Kind == null) return;
            if (c.Icon != null) Icons.Draw(g, c.Icon, x, 34, 44, c.Asks ? Style.Accent : Style.Ink, Style.Bar);
            else
            {
                g.SmoothingMode = SmoothingMode.AntiAlias;
                using (GraphicsPath path = Style.Round(Style.R(x + 1, 35, 42, 42), 11 * Style.Scale)) using (Pen pen = new Pen(Style.Faint, 2 * Style.Scale) { DashPattern = new[] { 2f, 1.6f } }) g.DrawPath(pen, path);
            }
            // A long name goes on two lines, and gets smaller before a letter of it is left out.
            float size, line; string[] name = Style.Lines(c.Name ?? "", 124, new[] { new float[] { 20, 26, 1 }, new float[] { 20, 24, 2 }, new float[] { 16, 20, 2 }, new float[] { 16, 19, 3 }, new float[] { 13, 15, 4 } }, out size, out line);
            bool under = !string.IsNullOrEmpty(c.Under); float left = x + 60, y = (H0 - 16 - line * name.Length - (under ? 20 : 0)) / 2; string kind = c.Kind.ToUpperInvariant();
            // Its letters stand a little apart.
            for (int i = 0; i < kind.Length; i++) Style.Say(g, kind[i].ToString(), 13, true, Style.Label, left + Style.Wide(kind.Substring(0, i), 13, true) + 0.8f * i, y, 60, 16, -1);
            for (int i = 0; i < name.Length; i++) Style.Say(g, name[i], size, true, c.Asks ? Style.Ask : Style.Ink, left, y + 16 + i * line, 124, line, -1);
            if (under) Style.Say(g, Style.Fit(c.Under, 16, false, 130), 16, false, c.UnderAsks ? Style.Ask : Style.Soft, left, y + 16 + line * name.Length, 130, 20, -1);
        }
    }

    /// <summary>One of the three cards of the first page.</summary>
    sealed class Card : Pressed
    {
        readonly string icon, under;
        public Card(string icon, string text, string under) { this.icon = icon; Text = text; this.under = under; AccessibleName = text + " " + under; }
        public override void Draw(Graphics g)
        {
            Color fill = Up ? Style.CardUp : Style.Card; if (Down) fill = Style.Mix(fill, Style.Page, 0.15f);
            Style.Panel(g, 0, 0, W, H, 20, fill, Up ? Style.RimUp : Style.Rim, 2); Icons.Draw(g, icon, (W - 84) / 2, 42, 84, Style.Ink, fill);
            Style.Say(g, Text, 20, true, Style.Ink, 0, 148, W, 26, 0); Style.Say(g, under, 16, false, Style.Soft, 0, 178, W, 22, 0);
            if (HasFrame) Style.Frame(g, 5, 5, W - 10, H - 10, 15);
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
            bool dim = ticks && !ticked; float x = (W - 60) / 2, t = dim ? (Up ? 0.92f : 0.75f) : !lit ? 0.62f : 1; Func<Color, Color> over = c => Style.Mix(Style.Page, c, t);
            Color plate = over(lit ? Style.Mix(console.Color, Style.Page, 0.18f) : Style.Off); if (Up && !dim) plate = Style.Mix(plate, Color.White, 0.12f);
            Style.Panel(g, x, Above, 60, 60, 17, plate, plate, 0); Icons.Draw(g, console.Kind.ToString(), x + 13, Above + 13, 34, over(lit ? Color.White : Style.OffIcon), plate);
            for (int i = 0; i < name.Length; i++) Style.Say(g, name[i], 16, true, over(Style.Ink), 0, Above + 68 + 20 * i, W, 20, 0);
            Style.Say(g, count, 16, false, over(Style.Soft), 0, Above + 68 + 20 * name.Length, W, 20, 0);
            if (ticks) Style.Tick(g, W / 2 + 20, 0, 24, ticked, Up);
            if (HasFrame) Style.Frame(g, 0, 0, W, H, 12);
        }
    }

    /// <summary>A card across the page: with a tick, or with an icon. One without a deed only says something.</summary>
    sealed class Wide : Pressed
    {
        readonly string icon; readonly bool ticks; string right = ""; bool ticked, none;
        public Wide(string icon, string text, bool presses, bool ticks)
        {
            this.icon = icon; this.ticks = ticks; Text = text; AccessibleName = text; if (ticks) AccessibleRole = AccessibleRole.CheckButton;
            if (!presses) { TabStop = false; SetStyle(ControlStyles.Selectable, false); Cursor = Cursors.Default; AccessibleRole = AccessibleRole.StaticText; }
            quiet = !presses;
        }
        readonly bool quiet;
        public void Show(string said, bool tick, bool nothing) { Set(ref right, said); Set(ref ticked, tick); Set(ref none, nothing); Enabled = !nothing; AccessibleName = Text + ", " + said; }
        protected override bool? Ticked { get { return ticks ? ticked : (bool?)null; } }
        protected override void OnMouseEnter(EventArgs e) { if (!quiet) base.OnMouseEnter(e); }
        public override void Draw(Graphics g)
        {
            Color fill = Up ? Style.CardUp : Style.Card; if (Down) fill = Style.Mix(fill, Style.Page, 0.15f); float t = none ? 0.4f : 1, x = 26;
            Style.Panel(g, 0, 0, W, H, 20, fill, Up ? Style.RimUp : Style.Rim, 2);
            if (ticks) { Style.Tick(g, x, (H - 28) / 2, 28, ticked, Up); x += 44; } else { Icons.Draw(g, icon, x, (H - 40) / 2, 40, quiet ? Style.Accent : Style.Ink, fill); x += 56; }
            float end = Style.Wide(right, 16, false);
            // A long name of a handheld is written smaller, not cut.
            float room = W - x - end - 50, size = Style.Wide(Text, 20, true) <= room ? 20 : 16;
            Style.Say(g, Style.Fit(Text, size, true, room), size, true, Style.Mix(fill, Style.Ink, t), x, 0, W, H, -1); Style.Say(g, right, 16, false, Style.Mix(fill, Style.Soft, t), 0, 0, W - 26, H, 1);
            if (HasFrame) Style.Frame(g, 5, 5, W - 10, H - 10, 15);
        }
    }

    /// <summary>One row of the page "to check": what it is, and at its right the reason, or room for a choice.</summary>
    sealed class Row : Drawn
    {
        readonly string name, under, reason; readonly bool last;
        public Row(string name, string under, string reason, bool last) { this.name = name; this.under = under; this.reason = reason; this.last = last; AccessibleName = name + (under == null ? "" : ", " + under) + (reason == null ? "" : ", " + reason); }
        public override void Draw(Graphics g)
        {
            float right = reason == null ? 200 : Style.Wide(reason, 16, false), room = W - right - 16, y = (H - 1 - (under == null ? 22 : 44)) / 2;
            Style.Say(g, Style.Fit(name, 16, true, room), 16, true, Style.Ink, 0, y, room, 22, -1); if (under != null) Style.Say(g, Style.Fit(under, 16, false, room), 16, false, Style.Soft, 0, y + 22, room, 22, -1);
            if (reason != null) Style.Say(g, reason, 16, false, Style.Soft, 0, (H - 23) / 2, W, 22, 1);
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
            Color ink = picked == null ? Style.Soft : Style.Ink; Style.Say(g, Style.Fit(picked == null ? "Console" : Consoles.Label(picked), 16, true, W - 56), 16, true, ink, 18, 0, W, H, -1);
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

        RectangleF Thumb() { float high = Math.Max(Style.S(28), Height * (float)Height / sheet.Height), at = (Height - high) * -sheet.Top / Math.Max(1, sheet.Height - Height); return new RectangleF(Width - Style.S(8), at, Style.S(6), high); }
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
