// How everything in the window looks: colors, sizes, the typeface, the icons and Disko. All of it is drawn here, from
// lines and curves, so that it is sharp at every display scale. One set of measures, given for a display at 100 percent.
using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Drawing.Text;
using System.Globalization;
using System.IO;
using System.Runtime.InteropServices;

namespace PixelRelayHelper
{
    static class Style
    {
        public static readonly Color Page = Hex(0x12110F), Glow = Hex(0x40281A), Bar = Hex(0x1E1B18), card = Hex(0x24211E), CardUp = Hex(0x302C28), rim = Hex(0x35312D), RimUp = Hex(0x57514B), border = Hex(0x57514B), BorderUp = Hex(0x7A7269),
            Low = Hex(0x1A1715), Live = Hex(0x4CC271), Said = Hex(0xC9C0B6), Ink = Hex(0xF4F1EC), Soft = Hex(0xB5ACA2), Label = Hex(0x8F887F), Faint = Hex(0x6D6760), Title = Hex(0xC9C2BA), Accent = Hex(0xFF7A0A), AccentUp = Hex(0xFF9238), Ask = Hex(0xFF9A45), Ahead = Hex(0x4A443E), Off = Hex(0x262320), OffIcon = Hex(0x5D5750), Empty = Hex(0x1B1917), Well = Hex(0x0F0E0C), Chosen = Hex(0x3A291D), Number = Hex(0x3A3530), Good = Hex(0x4F9A2F), Edge = Hex(0x2B2723), Paper = Hex(0xF0EEEA), OnPaper = Hex(0x17130F);

        /// <summary>Whether the page has the workspace: one lighter surface below the bar, which stays while its content changes. What lies on it is darker than it.</summary>
        public static bool Desk;
        public const float DeskTop = 176;
        static readonly Color deskTop = Hex(0x3A322B), deskLow = Hex(0x2E2823), deskEdge = Hex(0x5A5047);
        public static Color Card { get { return Desk ? Bar : card; } }
        public static Color Rim { get { return Desk ? Hex(0x4A423B) : rim; } }
        public static Color Border { get { return Desk ? Hex(0x6B6158) : border; } }
        /// <summary>The color a part lies on that lies on nothing else.</summary>
        public static Color Ground { get { return Desk ? Mix(deskTop, deskLow, 0.5f) : Page; } }

        /// <summary>How much larger than drawn everything is. Set once, before anything is made.</summary>
        public static float Scale = 1;
        public static int S(float n) { return (int)Math.Round(n * Scale); }
        public static RectangleF R(float x, float y, float w, float h) { return new RectangleF(x * Scale, y * Scale, w * Scale, h * Scale); }

        public static Color Hex(int rgb) { return Color.FromArgb(255, Color.FromArgb(rgb)); }
        public static Color Mix(Color a, Color b, float t) { return Color.FromArgb(255, (int)Math.Round(a.R + (b.R - a.R) * t), (int)Math.Round(a.G + (b.G - a.G) * t), (int)Math.Round(a.B + (b.B - a.B) * t)); }

        // ---- the typeface: Roboto, carried in the program ----

        static readonly List<PrivateFontCollection> kept = new List<PrivateFontCollection>();
        // Each in a collection of its own: of two in one, Windows takes the first for both and only thickens it.
        static readonly FontFamily plainFace = Load("Roboto-Regular.ttf"), boldFace = Load("Roboto-Bold.ttf");
        static readonly Dictionary<string, Font> made = new Dictionary<string, Font>();

        // A field to type in is drawn by an older part of Windows, which has to be told of the typeface as well.
        [DllImport("gdi32.dll")] static extern IntPtr AddFontMemResourceEx(IntPtr font, uint size, IntPtr reserved, ref uint many);
        public static Font Typed(float size) { return Of(size, true); }

        static FontFamily Load(string name)
        {
            using (Stream from = typeof(Style).Assembly.GetManifestResourceStream(name))
            {
                if (from == null) return new FontFamily("Segoe UI");
                byte[] all = new byte[from.Length]; from.Read(all, 0, all.Length); PrivateFontCollection fonts = new PrivateFontCollection();
                // Kept for as long as the program runs: Windows reads the letters from it.
                IntPtr at = Marshal.AllocCoTaskMem(all.Length); Marshal.Copy(all, 0, at, all.Length); fonts.AddMemoryFont(at, all.Length); kept.Add(fonts); uint many = 0; AddFontMemResourceEx(at, (uint)all.Length, IntPtr.Zero, ref many);
                return fonts.Families[0];
            }
        }

        static Font Of(float size, bool bold)
        {
            string key = size + (bold ? "b" : ""); Font font;
            if (!made.TryGetValue(key, out font)) made[key] = font = new Font(bold ? boldFace : plainFace, size * Scale, bold ? FontStyle.Bold : FontStyle.Regular, GraphicsUnit.Pixel);
            return font;
        }

        static readonly StringFormat plain = new StringFormat(StringFormat.GenericTypographic) { FormatFlags = StringFormatFlags.NoWrap | StringFormatFlags.NoClip | StringFormatFlags.MeasureTrailingSpaces | StringFormatFlags.FitBlackBox };
        static readonly Graphics ruler = Graphics.FromImage(new Bitmap(1, 1));

        /// <summary>How wide a text is, in the measures of 100 percent.</summary>
        public static float Wide(string text, float size, bool bold)
        {
            lock (ruler) { ruler.TextRenderingHint = TextRenderingHint.AntiAlias; return text.Length == 0 ? 0 : ruler.MeasureString(text, Of(size, bold), PointF.Empty, plain).Width / Scale; }
        }

        /// <summary>One line of text in a line's height, from the left (-1), in the middle (0) or to the right (1).</summary>
        public static void Say(Graphics g, string text, float size, bool bold, Color color, float x, float y, float w, float line, int side)
        {
            if (string.IsNullOrEmpty(text)) return;
            g.TextRenderingHint = TextRenderingHint.AntiAlias;
            float wide = side < 0 ? 0 : Wide(text, size, bold), left = side < 0 ? x : side == 0 ? x + (w - wide) / 2 : x + w - wide;
            // The line stands on the same foot as on any page: the letters' own height, in the middle of the line.
            float foot = y + (line - 1.172f * size) / 2 + 0.927f * size, up = (bold ? boldFace.GetCellAscent(FontStyle.Bold) * size / boldFace.GetEmHeight(FontStyle.Bold) : plainFace.GetCellAscent(FontStyle.Regular) * size / plainFace.GetEmHeight(FontStyle.Regular));
            using (Brush brush = new SolidBrush(color)) g.DrawString(text, Of(size, bold), brush, left * Scale, (float)Math.Round((foot - up) * Scale), plain);
        }

        /// <summary>A text that fits: the end gives way to dots. It never cuts a letter that is written as two.</summary>
        public static string Fit(string text, float size, bool bold, float room)
        {
            if (Wide(text, size, bold) <= room) return text;
            int[] at = StringInfo.ParseCombiningCharacters(text); int low = 0, high = at.Length - 1;
            while (low < high) { int mid = (low + high + 1) / 2; if (Wide(text.Substring(0, at[mid]).TrimEnd() + "\u2026", size, bold) <= room) low = mid; else high = mid - 1; }
            return text.Substring(0, at[low]).TrimEnd() + "\u2026";
        }

        /// <summary>
        /// A name on as many lines as it needs, and as large as it can be in this room: it is made smaller before a part of it would be
        /// left out. Lines break between words, and inside one only where it is too wide in every size.
        /// </summary>
        public static string[] Lines(string text, float room, float[][] sizes, out float size, out float line)
        {
            foreach (bool whole in new[] { true, false }) foreach (float[] one in sizes) { if (whole && Array.Exists(text.Split(' '), w => Wide(w, one[0], true) > room)) continue; List<string> all = Broken(text, one[0], room); if (all.Count <= (int)one[2]) { size = one[0]; line = one[1]; return all.ToArray(); } }
            float[] last = sizes[sizes.Length - 1]; size = last[0]; line = last[1]; List<string> some = Broken(text, size, room); int most = (int)last[2];
            string rest = string.Join(" ", some.GetRange(most - 1, some.Count - most + 1).ToArray()); some.RemoveRange(most - 1, some.Count - most + 1); some.Add(Fit(rest, size, true, room)); return some.ToArray();
        }

        /// <summary>A text on as many lines as it needs. Where it has an end of a line, a new one begins.</summary>
        public static List<string> Wrapped(string text, float size, bool bold, float room) { List<string> all = new List<string>(); foreach (string line in text.Split('\n')) all.AddRange(Broken(line, size, room, bold)); return all; }

        static List<string> Broken(string text, float size, float room, bool bold = true)
        {
            List<string> all = new List<string>(); string now = "";
            foreach (string word in text.Split(new[] { ' ' }, StringSplitOptions.RemoveEmptyEntries))
            {
                string with = now.Length == 0 ? word : now + " " + word;
                if (Wide(with, size, bold) <= room) { now = with; continue; }
                if (now.Length > 0) all.Add(now); now = word;
                while (Wide(now, size, bold) > room)
                {
                    int[] at = StringInfo.ParseCombiningCharacters(now); int n = at.Length - 1; while (n > 1 && Wide(now.Substring(0, at[n]), size, bold) > room) n--;
                    if (n < 1) break; all.Add(now.Substring(0, at[n])); now = now.Substring(at[n]);
                }
            }
            if (now.Length > 0 || all.Count == 0) all.Add(now); return all;
        }

        /// <summary>A path that fits: folders in its middle give way, and where it begins and ends stays.</summary>
        public static string FitPath(string path, float size, bool bold, float room)
        {
            if (Wide(path, size, bold) <= room) return path;
            string[] parts = path.Split('\\');
            for (int from = 2; from < parts.Length; from++)
            {
                string one = parts[0] + "\\\u2026\\" + string.Join("\\", parts, from, parts.Length - from);
                if (Wide(one, size, bold) <= room) return one;
            }
            return Fit("\u2026\\" + parts[parts.Length - 1], size, bold, room);
        }

        // ---- shapes ----

        public static GraphicsPath Round(RectangleF r, float corner)
        {
            float d = Math.Max(0.1f, Math.Min(corner * 2, Math.Min(r.Width, r.Height))); GraphicsPath path = new GraphicsPath();
            path.AddArc(r.X, r.Y, d, d, 180, 90); path.AddArc(r.Right - d, r.Y, d, d, 270, 90); path.AddArc(r.Right - d, r.Bottom - d, d, d, 0, 90); path.AddArc(r.X, r.Bottom - d, d, d, 90, 90);
            path.CloseFigure(); return path;
        }

        /// <summary>A rounded panel with a border inside its edge.</summary>
        public static void Panel(Graphics g, float x, float y, float w, float h, float corner, Color fill, Color border, float width)
        {
            g.SmoothingMode = SmoothingMode.AntiAlias; g.PixelOffsetMode = PixelOffsetMode.Half;
            RectangleF r = Whole(x, y, w, h); float b = width * Scale;
            using (GraphicsPath path = Round(r, corner * Scale)) using (Brush brush = new SolidBrush(border)) g.FillPath(brush, path);
            r.Inflate(-b, -b);
            using (GraphicsPath path = Round(r, (corner - width) * Scale)) using (Brush brush = new SolidBrush(fill)) g.FillPath(brush, path);
            g.PixelOffsetMode = PixelOffsetMode.Default;
        }

        /// <summary>Edges on whole points, so that they are sharp.</summary>
        static RectangleF Whole(float x, float y, float w, float h) { float l = S(x), t = S(y); return new RectangleF(l, t, S(x + w) - l, S(y + h) - t); }
        public static void Fill(Graphics g, Color color, float x, float y, float w, float h) { g.SmoothingMode = SmoothingMode.None; using (Brush brush = new SolidBrush(color)) g.FillRectangle(brush, Whole(x, y, w, h)); }

        /// <summary>The frame of what the keyboard is on.</summary>
        public static void Frame(Graphics g, float x, float y, float w, float h, float corner)
        {
            g.SmoothingMode = SmoothingMode.AntiAlias; float b = 1.5f;
            using (GraphicsPath path = Round(R(x + b / 2 + 0.5f, y + b / 2 + 0.5f, w - b - 1, h - b - 1), corner * Scale)) using (Pen pen = new Pen(Ink, b * Scale)) g.DrawPath(pen, path);
        }

        public static void Tick(Graphics g, float x, float y, float size, bool on, bool up, bool asks = false)
        {
            float corner = size * 0.29f;
            if (!on) { Panel(g, x, y, size, size, corner, Empty, asks ? up ? AccentUp : Accent : up ? BorderUp : Faint, 2); return; }
            Panel(g, x, y, size, size, corner, up ? AccentUp : Accent, up ? AccentUp : Accent, 0);
            g.SmoothingMode = SmoothingMode.AntiAlias; Func<float, float, PointF> at = (a, b) => new PointF((x + size * a) * Scale, (y + size * b) * Scale);
            using (Pen pen = new Pen(Color.White, size * 0.083f * Scale) { StartCap = LineCap.Round, EndCap = LineCap.Round, LineJoin = LineJoin.Round }) g.DrawLines(pen, new[] { at(0.33f, 0.54f), at(0.45f, 0.67f), at(0.68f, 0.34f) });
        }

        /// <summary>A dashed line of so many whole dashes that it ends with one.</summary>
        public static void Dashes(Graphics g, Color color, float x, float y, float wide, float until, float from = 0)
        {
            int n = (int)Math.Round((wide + 4) / 12f); float gap = (wide - n * 8) / (n - 1);
            for (int i = 0; i < n; i++) { float at = i * (8 + gap), end = Math.Min(at + 8, until); at = Math.Max(at, from); if (end > at) Fill(g, color, x + at, y, end - at, 4); }
        }

        // ---- the page behind everything: dark, with the accent's glow from its top edge ----

        static readonly Bitmap[] behinds = new Bitmap[2];
        /// <summary>The page's color at this place, in the measures of 100 percent.</summary>
        public static Color At(float x, float y) { Bitmap all = Whole0(); return all.GetPixel(Math.Max(0, Math.Min(all.Width - 1, S(x))), Math.Max(0, Math.Min(all.Height - 1, S(y)))); }
        public static void Behind(Graphics g, int x, int y, int w, int h) { g.DrawImage(Whole0(), new Rectangle(0, 0, w, h), new Rectangle(x, y, w, h), GraphicsUnit.Pixel); }
        static Bitmap Whole0()
        {
            int which = Desk ? 1 : 0; Bitmap behind = behinds[which]; if (behind != null) return behind;
            int wide = S(Window.Wide), high = S(Window.High); behind = new Bitmap(wide, high, System.Drawing.Imaging.PixelFormat.Format32bppRgb); int[] row = new int[wide * high];
            for (int py = 0; py < high; py++) for (int px = 0; px < wide; px++)
            {
                double dx = (px / Scale - Window.Wide / 2f) / 900, dy = (py / Scale + 40) / 300, t = Math.Min(1, Math.Sqrt(dx * dx + dy * dy) / 0.78);
                row[py * wide + px] = Mix(Glow, Page, (float)t).ToArgb();
            }
            System.Drawing.Imaging.BitmapData data = behind.LockBits(new Rectangle(0, 0, wide, high), System.Drawing.Imaging.ImageLockMode.WriteOnly, behind.PixelFormat); Marshal.Copy(row, 0, data.Scan0, row.Length); behind.UnlockBits(data);
            // Its lower corners lie outside the window.
            if (Desk) using (Graphics g = Graphics.FromImage(behind)) using (GraphicsPath edge = Round(R(0, DeskTop, Window.Wide, Window.High - DeskTop + 60), 30 * Scale)) using (GraphicsPath path = Round(R(0, DeskTop + 2, Window.Wide, Window.High - DeskTop + 60), 30 * Scale))
            using (Brush rimmed = new SolidBrush(deskEdge)) using (LinearGradientBrush brush = new LinearGradientBrush(R(0, DeskTop - 1, Window.Wide, Window.High - DeskTop + 2), deskTop, deskLow, LinearGradientMode.Vertical) { WrapMode = WrapMode.TileFlipXY }) { g.SmoothingMode = SmoothingMode.AntiAlias; g.FillPath(rimmed, edge); g.FillPath(brush, path); }
            behinds[which] = behind; return behind;
        }
    }

    /// <summary>One piece of an icon: filled, cut out of what is under it, a line, or a line cut out.</summary>
    enum Piece24 { Fill, Cut, Line, CutLine }

    /// <summary>
    /// The icons, in a field of 24 by 24, as the app has them: each is a few pieces, given as paths of lines, curves and arcs.
    /// To change an icon is to change its paths.
    /// </summary>
    static class Icons
    {
        sealed class Shape { public Piece24 Kind; public float Width; public GraphicsPath Path; }
        static readonly Dictionary<string, Shape[]> all = new Dictionary<string, Shape[]>();

        static Icons()
        {
            all["Pc"] = new[] { Fill(Box(1.8f, 3.6f, 20.4f, 13.4f, 2.4f)), Cut(Box(4.2f, 6, 15.6f, 8.6f, 0.9f)), Fill(Box(9.6f, 16.6f, 4.8f, 2.8f, 0.2f)), Fill(Box(7, 19, 10, 2.2f, 1)) };
            all["Handheld"] = new[] { Fill(Box(1.6f, 5.4f, 20.8f, 13.2f, 3.4f)), Cut(Box(7, 7.8f, 10, 8.4f, 1)), Cut(Dot(4.4f, 12, 1.2f)), Cut(Dot(19.6f, 12, 1.2f)) };
            all["Server"] = new[] { Fill(Box(2.5f, 3.6f, 19, 7.4f, 2.2f)), Fill(Box(2.5f, 13, 19, 7.4f, 2.2f)), Cut(Dot(6.8f, 7.3f, 1.4f)), Cut(Dot(6.8f, 16.7f, 1.4f)) };
            all["Network"] = new[] { Line(1.9f, "M12 8v8M5 18.5V16h14v2.5"), Fill(Box(8.4f, 2.2f, 7.2f, 6.4f, 1.2f)), Fill(Box(1.6f, 17.4f, 6.8f, 5, 1.2f)), Fill(Box(15.6f, 17.4f, 6.8f, 5, 1.2f)), CutLine(1.2f, "M10.9 4.6v1.6M13.1 4.6v1.6") };
            all["Folder"] = new[] { Line(2, "M3.2 6h5.8l2 2.5h9.800V18.800H3.200z") };
            all["Save"] = new[] { Line(1.9f, "M5 3h11l3 3v15H5zM8 3v6h7V3M8 21v-7h8v7") };
            all["Equal"] = new[] { Line(2.4f, "M6 9.500h12M6 14.500h12") };
            all["Shield"] = new[] { Line(1.9f, "M12 2.8l7.2 2.8v5.6c0 4.6 -2.9 8.2 -7.2 10c-4.3 -1.8 -7.2 -5.4 -7.2 -10V5.6z") };
            all["Storage"] = new[] { Line(1.9f, "M6 3h8l4 4v14H6zM9 6v3M12 6v3M15 8v2") };
            all["Right"] = new[] { Line(2.6f, "M4 12h15M13 6l6 6-6 6") };
            all["Left"] = new[] { Line(2.6f, "M20 12H5M11 6l-6 6 6 6") };
            all["Both"] = new[] { Line(2.3f, "M3 8.500h15M13.500 4l4.500 4.500-4.500 4.500M21 16H6M10.500 11.500L6 16l4.500 4.500") };
            all["Usb"] = new[] { Line(1.9f, "M7 9h10v10a2.4 2.4 0 0 1-2.400 2.400H9.400A2.4 2.4 0 0 1 7 19zM8.800 9V2.800h6.400V9M11 5.700h.1M13 5.700h.1") };
            all["Cable"] = new[] { Line(1.9f, "M12 20V4M12 16.500L6.500 12.500V9.500M12 14L17.500 10.500V7.500"), Fill("M12 0.800l3 4.600H9z"), Fill(Dot(12, 20.500f, 2.4f)), Fill(Dot(6.5f, 8.6f, 2)), Fill(Box(15.6f, 4, 3.8f, 3.8f, 0.3f)) };
            all["Wifi"] = new[] { Line(2.9f, "M2.8 9.4a13.4 13.4 0 0 1 18.4 0M6.6 13.6a7.8 7.8 0 0 1 10.8 0"), Fill(Dot(12, 18, 2.1f)) };
            all["Cartridge"] = new[] { Fill("M6 2.6h12a2 2 0 0 1 2 2v14.8a2 2 0 0 1-2 2h-2.2v-2.2H8.2v2.2H6a2 2 0 0 1-2-2V4.6a2 2 0 0 1 2-2z"), Cut(Box(7, 5.6f, 10, 7.6f, 1)) };
            all["Disc"] = new[] { Fill(Dot(12, 12, 10)), Cut(Dot(12, 12, 3)), CutLine(1.5f, "M6.4 12A5.6 5.6 0 0 1 12 6.4") };
            all["Pocket"] = new[] { Fill(Box(5.2f, 1.8f, 13.6f, 20.4f, 2.8f)), Cut(Box(7.6f, 4.4f, 8.8f, 7, 1)), CutLine(1.7f, "M9.4 14.2v3.6M7.6 16h3.6"), Cut(Dot(15.4f, 15, 1.15f)), Cut(Dot(13.6f, 17.4f, 1.15f)) };
            all["Card"] = new[] { Fill(Box(4.4f, 1.8f, 15.2f, 9.6f, 2.2f)), Fill(Box(4.4f, 12.6f, 15.2f, 9.6f, 2.2f)), Cut(Box(7.6f, 4, 8.8f, 5.2f, 0.8f)), Cut(Box(8.8f, 14.8f, 6.4f, 5.2f, 0.8f)) };
        }

        static Shape Fill(string path) { return new Shape { Kind = Piece24.Fill, Path = Path(path) }; }
        static Shape Cut(string path) { return new Shape { Kind = Piece24.Cut, Path = Path(path) }; }
        static Shape Line(float width, string path) { return new Shape { Kind = Piece24.Line, Width = width, Path = Path(path) }; }
        static Shape CutLine(float width, string path) { return new Shape { Kind = Piece24.CutLine, Width = width, Path = Path(path) }; }
        static string N(float n) { return n.ToString("0.###", CultureInfo.InvariantCulture); }
        static string Box(float x, float y, float w, float h, float r)
        {
            string c = "a" + N(r) + " " + N(r) + " 0 0 1 ";
            return "M" + N(x + r) + " " + N(y) + "h" + N(w - 2 * r) + c + N(r) + " " + N(r) + "v" + N(h - 2 * r) + c + N(-r) + " " + N(r) + "h" + N(2 * r - w) + c + N(-r) + " " + N(-r) + "v" + N(2 * r - h) + c + N(r) + " " + N(-r) + "z";
        }
        static string Dot(float x, float y, float r) { string c = "a" + N(r) + " " + N(r) + " 0 1 0 "; return "M" + N(x - r) + " " + N(y) + c + N(2 * r) + " 0" + c + N(-2 * r) + " 0z"; }

        /// <summary>Draws an icon. What is cut out has the color of what is behind it.</summary>
        public static void Draw(Graphics g, string name, float x, float y, float size, Color color, Color behind)
        {
            GraphicsState before = g.Save(); g.SmoothingMode = SmoothingMode.AntiAlias; g.PixelOffsetMode = PixelOffsetMode.Half;
            g.TranslateTransform(x * Style.Scale, y * Style.Scale); g.ScaleTransform(size * Style.Scale / 24, size * Style.Scale / 24);
            foreach (Shape one in all[name])
            {
                Color c = one.Kind == Piece24.Fill || one.Kind == Piece24.Line ? color : behind;
                if (one.Kind == Piece24.Fill || one.Kind == Piece24.Cut) using (Brush brush = new SolidBrush(c)) g.FillPath(brush, one.Path);
                else using (Pen pen = new Pen(c, one.Width) { StartCap = LineCap.Round, EndCap = LineCap.Round, LineJoin = LineJoin.Round }) g.DrawPath(pen, one.Path);
            }
            g.Restore(before);
        }

        /// <summary>A path as drawings give it: M, L, H, V, C, Q, A and Z, in capitals for places and small for steps.</summary>
        public static GraphicsPath Path(string text)
        {
            GraphicsPath path = new GraphicsPath(FillMode.Winding); int at = 0; char what = ' '; float x = 0, y = 0, fromX = 0, fromY = 0;
            Func<float> number = delegate
            {
                while (at < text.Length && (text[at] == ' ' || text[at] == ',')) at++;
                int start = at; if (at < text.Length && (text[at] == '-' || text[at] == '+')) at++;
                bool dot = false; while (at < text.Length && (char.IsDigit(text[at]) || (text[at] == '.' && !dot))) { dot |= text[at] == '.'; at++; }
                return float.Parse(text.Substring(start, at - start), CultureInfo.InvariantCulture);
            };
            while (true)
            {
                while (at < text.Length && (text[at] == ' ' || text[at] == ',')) at++;
                if (at >= text.Length) return path;
                if (char.IsLetter(text[at])) what = text[at++];
                bool step = char.IsLower(what); float dx = step ? x : 0, dy = step ? y : 0;
                switch (char.ToUpperInvariant(what))
                {
                    case 'M': x = number() + dx; y = number() + dy; fromX = x; fromY = y; path.StartFigure(); what = step ? 'l' : 'L'; break;
                    case 'L': { float a = number() + dx, b = number() + dy; path.AddLine(x, y, a, b); x = a; y = b; break; }
                    case 'H': { float a = number() + dx; path.AddLine(x, y, a, y); x = a; break; }
                    case 'V': { float b = number() + dy; path.AddLine(x, y, x, b); y = b; break; }
                    case 'C': { float a = number() + dx, b = number() + dy, c = number() + dx, d = number() + dy, e = number() + dx, f = number() + dy; path.AddBezier(x, y, a, b, c, d, e, f); x = e; y = f; break; }
                    case 'Q': { float a = number() + dx, b = number() + dy, e = number() + dx, f = number() + dy; path.AddBezier(x, y, x + (a - x) * 2 / 3, y + (b - y) * 2 / 3, e + (a - e) * 2 / 3, f + (b - f) * 2 / 3, e, f); x = e; y = f; break; }
                    case 'A': { float r = number(), s = number(), turn = number(); bool large = number() != 0, right = number() != 0; float e = number() + dx, f = number() + dy; Arc(path, x, y, r, s, large, right, e, f); x = e; y = f; break; }
                    case 'Z': path.CloseFigure(); x = fromX; y = fromY; break;
                    default: throw new FormatException("not a path: " + text);
                }
            }
        }

        // An arc from one place to another on an ellipse of these two sizes, not turned.
        static void Arc(GraphicsPath path, double x, double y, double r, double s, bool large, bool right, double e, double f)
        {
            double mx = (x - e) / 2, my = (y - f) / 2, wide = mx * mx / (r * r) + my * my / (s * s);
            if (wide > 1) { r *= Math.Sqrt(wide); s *= Math.Sqrt(wide); }
            double under = r * r * my * my + s * s * mx * mx, k = Math.Sqrt(Math.Max(0, (r * r * s * s - under) / under)) * (large == right ? -1 : 1);
            double ox = k * r * my / s, oy = -k * s * mx / r, cx = ox + (x + e) / 2, cy = oy + (y + f) / 2;
            double start = Math.Atan2((my - oy) / s, (mx - ox) / r), sweep = Math.Atan2((-my - oy) / s, (-mx - ox) / r) - start;
            if (right && sweep < 0) sweep += 2 * Math.PI; else if (!right && sweep > 0) sweep -= 2 * Math.PI;
            path.AddArc((float)(cx - r), (float)(cy - s), (float)(2 * r), (float)(2 * s), (float)(start * 180 / Math.PI), (float)(sweep * 180 / Math.PI));
        }
    }

    /// <summary>Disko and the picture of the program itself: made of points, as in the app.</summary>
    static class Pixels
    {
        static readonly string[] disko = { "KKKKKKKKK.", "KASSSSSAKK", "KASSSKSAAK", "KASSSSSAAK", "KAAAAAAAAK", "KAWWWWWWAK", "KAWDWWWDAK", "KAWDWWWDAK", "KAWWDDDWAK", "KKKKKKKKKK", "..FF..FF.." };
        static readonly string[] carrying = { "...PQP....", "...PPQ....", "KKKKKKKKK.", "KASSSSSAKK", "KASSSKSAAK", "KASSSSSAAK", "KAAAAAAAAK", "KAWWWWWWAK", "KAWDWWWDAK", "KAWWWWWWAK", "KAWWWDDWAK", "KKKFFFFKKK" };
        // The name as the app writes it, with the orange block that stands for where one writes.
        static readonly string[] name = {
            "XXXX...XX..XX..XX..XXXX..XX....XXXX...XXXX..XX.....XXX...XX..XX", "XX.XX..XX...XXXX...XX....XX....XX.XX..XX....XX....XX.XX...XXXX.",
            "XXXX...XX....XX....XXXX..XX....XXXX...XXXX..XX....XXXXX....XX..", "XX.....XX...XXXX...XX....XX....XXXX...XX....XX....XX.XX....XX..", "XX.....XX..XX..XX..XXXX..XXXX..XX.XX..XXXX..XXXX..XX.XX....XX.." };
        /// <summary>The program's name, in a height of 20 with the block.</summary>
        public static void Name(Graphics g, float x, float y)
        {
            const float cell = 2.41f; g.SmoothingMode = SmoothingMode.None;
            using (Brush ink = new SolidBrush(Style.Ink)) for (int r = 0; r < name.Length; r++) for (int c = 0; c < name[r].Length; c++)
                if (name[r][c] == 'X') g.FillRectangle(ink, Rectangle.FromLTRB(Style.S(x + (c + 0.7f) * cell), Style.S(y + (r + 2.2f) * cell), Style.S(x + (c + 1.7f) * cell), Style.S(y + (r + 3.2f) * cell)));
            Style.Fill(g, Style.Accent, x + 160.7f, y + 1.9f, 7.7f, 16.1f);
        }

        static readonly string[] floppy = { "XXXXXXXXXXXX..", "XAAWWWWWWXAAX.", "XAAWWWWXWXAAAX", "XAAWWWWXWXAAAX", "XAAWWWWWWXAAAX", "XAAAAAAAAAAAAX", "XAAAAAAAAAAAAX", "XAWWWWWWWWWWAX", "XAWWWWWWWWWWAX", "XAWWWWWWWWWWAX", "XAWWWWWWWWWWAX", "XXXXXXXXXXXXXX" };

        static Color Of(char c)
        {
            switch (c) { case 'K': return Color.Black; case 'A': return Style.Hex(0xFF7A00); case 'S': return Style.Hex(0xB0B0B0); case 'W': return Color.White; case 'D': return Style.Hex(0x2A2A2A); case 'F': return Style.Hex(0x8E8E96); case 'P': return Style.Hex(0xF3EFEA); case 'Q': return Style.Hex(0xB8B1A8); default: return Style.Hex(0x6A6A74); }
        }

        // Each point goes from one whole point of the display to another, so that nothing is blurred.
        static void Draw(Graphics g, string[] rows, float x, float y, float cell, float lastRow)
        {
            g.SmoothingMode = SmoothingMode.None; Func<int, int> across = c => Style.S(x + c * cell), down = r => Style.S(y + (r == rows.Length ? r - 1 + lastRow : r) * cell);
            for (int r = 0; r < rows.Length; r++) for (int c = 0; c < rows[r].Length; c++)
                if (rows[r][c] != '.') using (Brush brush = new SolidBrush(Of(rows[r][c]))) g.FillRectangle(brush, Rectangle.FromLTRB(across(c), down(r), across(c + 1), down(r + 1)));
        }

        /// <summary>How wide Disko is.</summary>
        public const float DiskoWide = 53;
        /// <summary>Disko with his feet at this height, with or without a parcel on his head.</summary>
        public static void Disko(Graphics g, float x, float foot, bool carries, float cell = DiskoWide / 10) { if (carries) Draw(g, carrying, x, foot - 11.7f * cell, cell, 0.7f); else Draw(g, disko, x, foot - 10.6f * cell, cell, 0.6f); }
        public static void Floppy(Graphics g, float x, float y, float high) { Draw(g, floppy, x, y, high / 12, 1); }
    }
}
