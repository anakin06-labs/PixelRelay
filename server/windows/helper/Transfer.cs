// The pages of "Transfer games": which way, from where, what was found and what became of it. A part of the one window (Window.cs).
using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Linq;

namespace PixelRelayHelper
{
    public sealed partial class Window
    {
        /// <summary>The games go from this PC, a drive or the network to the server, by "Add to server".</summary>
        bool adding;
        /// <summary>Games went one way by cable since the handheld was picked: the player goes on there.</summary>
        bool brought;
        /// <summary>Which of the two lists is shown: the folders with a question, or the files that stay.</summary>
        bool files;
        /// <summary>Of a handheld on Wi-Fi: the list has the games that go by cable alone.</summary>
        bool several;
        /// <summary>The files of the list whose folder was asked for and was not there.</summary>
        readonly List<string> noFolder = new List<string>();
        List<string> NoFolder0() { lock (noFolder) return noFolder.ToList(); }

        /// <summary>The file a row of the list stands for, where it lies in a folder that Windows can open, or null: a handheld has none, and of a game on the server or over Wi-Fi only the name is known.</summary>
        static string FileOf(Stay one)
        {
            string at = one.Paths.FirstOrDefault(p => Path.GetFileName(p).Equals(one.Name, StringComparison.OrdinalIgnoreCase)) ?? one.Paths.FirstOrDefault();
            return at == null || Places.IsHandheld(at) ? null : at;
        }

        /// <summary>
        /// Opens the folder a file lies in, with the file selected. A file that is gone meanwhile leaves its folder, which is opened as the helper opens
        /// any folder; with the folder gone as well its row says so. It is asked beside the window: a drive that was taken out takes its time.
        /// </summary>
        void OpenFolder(string file, bool select)
        {
            System.Threading.Thread one = new System.Threading.Thread(delegate()
            {
                bool there = false;
                try
                {
                    string folder = select ? Path.GetDirectoryName(file) : file;
                    if (select && (File.Exists(file) || Directory.Exists(file)) && Selects(file)) there = true;
                    // With a backslash at its end it can only be the folder: without one Windows may take a program of the same name that lies beside it.
                    else if (folder != null && Directory.Exists(folder)) { Opens(folder.TrimEnd('\\') + "\\"); there = true; }
                }
                catch (IOException) { } catch (UnauthorizedAccessException) { } catch (ArgumentException) { }
                lock (noFolder) { noFolder.Remove(file); if (!there) noFolder.Add(file); }
            }) { IsBackground = true, Name = "opens a folder" }; one.SetApartmentState(System.Threading.ApartmentState.STA); one.Start();
        }

        /// <summary>The page a list was opened from.</summary>
        Page listOf = Page.Work;
        /// <summary>Why the folder that was chosen is not looked through, or null.</summary>
        string refused, refusedFolder;

        // ---- which way ----

        /// <summary>To the games. A server that was connected is looked for first; one on this PC is a folder, and that is enough.</summary>
        void ToGames()
        {
            if (!memory.IsUsed && (desk.Server != null || memory.Server == null)) { Fits(delegate { Go(Page.Games); }); return; }
            page = Page.Connect; connect.Begin(delegate { BeginInvoke((Action)WithConnected); }); if (!IsDisposed) Refresh0();
        }

        /// <summary>The server that is known to have a RomM the app can use, or that did not answer.</summary>
        Server fits;
        /// <summary>To the games of the server that is there now, once it was asked for its version. That is done once for each.</summary>
        void Fits(Action goes)
        {
            Server its = desk.Server; if (its == null || its == fits) { goes(); return; } Action go = delegate { fits = its; goes(); };
            page = Page.Connect; connect.Fits0(its, delegate { if (InvokeRequired) BeginInvoke(go); else go(); }); if (!IsDisposed) Refresh0();
        }

        /// <summary>The third way: the games of a folder are sorted by console into a folder or drive of the player's own, and not into the server.</summary>
        internal const string Organize = "Organize game folders";
        /// <summary>That way was taken: once the source is chosen the place is asked for, each time anew.</summary>
        bool organizing;

        internal static Guide Ways(bool server)
        {
            Guide g = new Guide { Title = "Transfer games" }.Foot(null, false, "Back"); if (!server) { g.Under = "Server required"; g.Says = "First, a server."; return g.Card("Server", "Set up server", "On this PC").Card("Network", "Connect server", "Existing RomM server"); }
            g.Says = "What do you want to do?"; return g.Card("Pc|Right|Server", "Add to server", "From a folder, drive or NAS").Card("Handheld|Both|Server", "Sync with handheld", "Games only").Card("Pc|Right|Folder", Organize, "To a folder or drive");
        }

        // ---- from where ----

        /// <summary>The folders chosen as the source on the page of the two folders, before anything is searched; and why the last choice there was not taken.</summary>
        List<string> from = new List<string>(); string wrong;

        /// <summary>What the source's row says: the folder, or with several each of them as far as they fit.</summary>
        static string Several0(List<string> folders) { return folders.Count == 0 ? "Not selected" : string.Join(" \u00B7 ", folders.ToArray()); }

        /// <summary>
        /// One page for where the games are and where they go. Each has a row with its own "Browse"; on the way to the server the second row
        /// names the server and has none. Nothing starts by itself: the search begins with "Scan", which is lit once both are there.
        /// </summary>
        void MakeSource(Scene s)
        {
            float wide = Press.Wide("Browse", true), y = Top0 + 8; bool ready = s.From.Count > 0 && (!s.Organizes || s.To != null);
            Action<string, string, string, bool, bool, EventHandler> row = (label, name, says, chosen, isPath, does) =>
            {
                // The button is a part of the page, in front of its row: so the keyboard reaches it in the page's own order.
                if (does != null) { Press press = Put(new Press("Browse", false, true) { On = Style.Well, AccessibleName = "Browse, " + label }, Margin0 + Inner - 18 - wide, y + 18, wide, 36); press.Name = "Browse " + name; press.Click += does; }
                Field field = Put(new Field(18, true) { Label = label, Aside = does == null ? 18 : wide + 34 }, Margin0, y, Inner, 72); field.Name = name; field.Show(says, isPath, !chosen);
                y += 84;
            };
            row("Games from", "from", Several0(s.From), s.From.Count > 0, s.From.Count == 1, delegate { BrowseFrom(); });
            if (s.Organizes) row("Games to", "to", s.To ?? "Not selected", s.To != null, s.To != null, delegate { BrowseTo(); }); else row("Games to", "to", s.Named == "RomM" ? "RomM server" : s.Named, true, false, null);
            if (s.Wrong != null) Put(new Line(16, true, 0), Margin0, y + 4, Inner, 24).Show(s.Wrong, Style.Ask, false).Name = "wrong";
            back = Button("Back", false, false, Margin0, Foot, delegate { ToServer(); from = new List<string>(); wrong = null; Go(Page.Games); });
            main = ButtonTo("Scan", true, false, Margin0 + Inner, Foot, delegate { Scan(); }, 124); main.Enabled = ready;
        }

        /// <summary>The source, chosen in Windows' own window: one folder or several. One that cannot be used is said, and the row stays as it was.</summary>
        void BrowseFrom()
        {
            string[] chosen = Folders("Select game folders", true, PixelRelay.FolderWindow.ThisPc); if (chosen.Length == 0) return; Server its = desk.Server; if (its == null) { Go(Page.Games); return; }
            List<string> all = new List<string>(); string not = null;
            // The server's own games folder is no source on either way; on the way to a folder neither is a folder that lies in that one or holds it.
            foreach (string one in chosen) { not = desk.Refuses(one); if (not == null) all = Sorting.With(all, one, its.Root, out not); if (not != null) { if (not == "Folder not found") not += " \u00B7 " + one; break; } }
            if (not == null) { string gone = all.FirstOrDefault(f => !Directory.Exists(f)); if (gone != null) not = "Folder not found \u00B7 " + gone; }
            wrong = not; if (not == null) from = all; Refresh0();
        }

        /// <summary>The folder the games go to, chosen in Windows' own window. One that cannot be used is said, and the row stays as it was.</summary>
        void BrowseTo()
        {
            string[] chosen = Folders("Select destination", false, PixelRelay.FolderWindow.ThisPc); if (chosen.Length == 0) return;
            string had = dest, why = Destination(chosen[0]);
            // The two may not lie in each other, whichever was chosen last.
            if (why == null && from.Any(f => desk.Refuses(f) != null)) { why = "Folder is the destination"; dest = had; desk.Place = had; }
            wrong = why; Refresh0();
        }

        /// <summary>The search begins, for what the two rows say.</summary>
        void Scan()
        {
            if (desk.Server == null) { Go(Page.Games); return; } if (from.Count == 0 || organizing && dest == null) return; Server at = desk.Target;
            // A server that somebody else of this PC set up may not take anything from this person.
            if (!beside.Ask("right at " + at.Root, at.Folder.MayWrite, true, true)) { wrong = "No write access"; Refresh0(); return; }
            adding = true; refused = null; wrong = null; desk.Begin(Way.PcToServer, null, from.ToList()); Go(Page.Work);
        }

        /// <summary>Of the three places the USB drive was chosen: then only drives are on the page.</summary>
        bool drives;
        /// <summary>The page of three cards that asked for the source before the page of the two folders. No way leads to it.</summary>
        void MakeSourceCards(Scene s)
        {
            if (!s.Drives)
            {
                const float wide = (Inner - 32) / 3f; Action<int, string, string, string, string, EventHandler> tile = (at, icon, text, says, called, does) => { Tile0 one = Put(new Tile0(icon, text, says, 2), Margin0 + at * (wide + 16), Top0, wide, 262); one.Name = called; one.Click += does; };
                tile(0, "Pc", "This PC", "Folder with games", "Browse This PC", delegate { ChooseSource(PixelRelay.FolderWindow.ThisPc); }); tile(1, "Network", "NAS or network", "Shared folder with games", "Browse Network", delegate { ChooseSource(PixelRelay.FolderWindow.Network); });
                tile(2, "Usb", "USB drive", s.Sticks.Count > 0 ? Words.Number(s.Sticks.Count) + " connected" : "Not connected", "way USB drive", delegate { drives = true; Refresh0(); }); back = Button("Back", false, false, Margin0, Foot, delegate { ToServer(); Go(Page.Games); }); return;
            }
            Put(new Head("Usb", "USB drive", ""), Margin0, Top0, Inner, 32).Name = "head"; back = Button("Back", false, false, Margin0, Foot, delegate { drives = false; Refresh0(); });
            if (s.Sticks.Count == 0) { Put(new Todo("", "Plug a USB drive ", "into this PC", false, 20, 0), Margin0, 296, Inner, 64).Name = "ask"; return; }
            List0(); float y = 0; foreach (Stick one in s.Sticks) { Stick stick = one; Site0("Usb", one.Name, "", false, "Browse", "Browse " + one.Root, ref y, delegate { ChooseSource(stick.Root); }, 58); } middle.Fits(y - 9);
        }

        /// <summary>One place or device: with a button, or dashed while it is not there. What is connected has a green point.</summary>
        void Site0(string icon, string name, string says, bool? connected, string button, string called, ref float y, EventHandler does, float high = 50)
        {
            if (button != null) { float wide = Math.Max(84, (float)Math.Ceiling(Style.Wide(button, 14, true)) + 28); Press press = Middle(new Press(button, false, true) { Letter = 14, On = Style.Card, AccessibleName = button + ", " + name }, Inner - 14 - wide, y + (high - 32) / 2, wide, 32); press.Name = called; press.Click += does; }
            Middle(new Site(icon, name, says, connected), 0, y, Inner, high).Name = "site " + name; y += high == 50 ? 56 : high + 9;
        }

        /// <summary>The folder the games from the PC go to in the place of the server, or null.</summary>
        string dest;
        /// <summary>The server is where the games go again: a folder holds for one visit of this path.</summary>
        void ToServer() { dest = null; desk.Place = null; from = new List<string>(); wrong = null; }

        /// <summary>
        /// Takes a folder of the player's own as the place for the games from the PC. Returns why it cannot be used, and then the place stays
        /// as it was; null when it is taken.
        /// </summary>
        internal string Destination(string chosen)
        {
            string folder; try { folder = Path.GetFullPath(chosen); } catch (ArgumentException) { return "Folder not found"; } catch (NotSupportedException) { return "Folder not found"; } catch (PathTooLongException) { return "Folder not found"; } if (folder.Length > 3) folder = folder.TrimEnd('\\');
            string why = Sorting.Not(folder, null) ?? (Directory.Exists(folder) ? null : "Folder not found");
            if (why == null && !beside.Ask("right at " + folder, GamesFolder.Known(folder, false).MayWrite, true, true)) why = "No write access";
            if (why != null) return why;
            // The server's own games folder, chosen by hand, is the server. A folder inside it is no place for games of another kind.
            Server at = desk.Server; bool same = at != null && (folder.Equals(at.Root, StringComparison.OrdinalIgnoreCase) || GamesFolder.In(folder).Root.Equals(at.Root, StringComparison.OrdinalIgnoreCase));
            if (!same && at != null && Sorting.Not(folder, at.Root) != null) return Sorting.Not(folder, at.Root);
            dest = same ? null : folder; desk.Place = dest; Refresh0(); return null;
        }

        void ChooseSource(string begins)
        {
            string[] chosen = Folders("Select game folders", true, begins); if (chosen.Length > 0) Source(chosen);
        }

        /// <summary>These folders are looked through for the server. One that cannot be used is said, and nothing is looked through.</summary>
        void Source(IEnumerable<string> chosen)
        {
            if (desk.Server == null) { Go(Page.Games); return; }
            if (organizing)
            {
                // Where they go is asked once the source is known, in Windows' own window. With nothing chosen nothing is kept.
                ToServer(); string[] to = Folders("Select destination", false, PixelRelay.FolderWindow.ThisPc); if (to.Length == 0) { Refresh0(); return; }
                string why = Destination(to[0]); if (why != null) { adding = true; refused = why; refusedFolder = chosen.First(); dest = to[0]; desk.Begin(Way.PcToServer, null); Go(Page.Work); return; }
            }
            // The server's own games folder is no source on either way; on the way to a folder neither is a folder that lies in that one or holds it.
            Server at = desk.Target, its = desk.Server; adding = true; refused = null; List<string> all = new List<string>();
            foreach (string one in chosen) { string not = desk.Refuses(one); if (not == null) all = Sorting.With(all, one, its.Root, out not); if (not != null) { refused = not; refusedFolder = one; break; } }
            // A server that somebody else of this PC set up may not take anything from this person.
            if (refused == null && !beside.Ask("right at " + at.Root, at.Folder.MayWrite, true, true)) { refused = "No write access"; refusedFolder = all[0]; }
            desk.Begin(Way.PcToServer, null, refused == null ? all : null); Go(Page.Work);
        }

        /// <summary>Back from what was found: to where it was chosen. What arrived stays.</summary>
        void BackToSource() { refused = null; wrong = null; desk.Begin(Way.PcToServer, null); Go(Page.Source); }

        // ---- moving ----

        void MoveButton(float right, float least, EventHandler does) { ButtonTo("Move", false, false, right, Foot, does, least).NotByEnter = true; }

        /// <summary>Asked once, with what is deleted and what stays. There is no main button here: Enter does nothing.</summary>
        void MakeMove(Scene s)
        {
            List<string> all = s.View.Sources; string where = all.Count == 1 ? all[0] : all.Count + " folders"; string[][] rows = { new[] { SourceCell(all).Icon, where, "Games and emptied folders deleted after verified copy" }, new[] { "Save", "Saves and other files", "Remain in " + where } }; float y = Top0;
            foreach (string[] one in rows) { Put(new Site(one[0], one[1], one[2], false), Margin0, y, Inner, 56).Name = "site " + one[1]; y += 66; }
            Put(new Line(16, true, -1), Margin0, y + 4, Inner, 26).Show("This cannot be undone", Style.Ask, false).Name = "final";
            back = Button("Cancel", false, false, Margin0, Foot, delegate { Go(Page.Work); }); MoveButton(Margin0 + Inner, 124, delegate { Move0(); });
        }

        void Move0() { desk.Copy(true); Go(Page.Work); }

        // ---- the foot ----

        const float Notes = 446;
        /// <summary>
        /// The line above the buttons, from the left: what is there already, the folders with a question and the files that stay, each list with
        /// its button.
        /// </summary>
        void MakeNotes(View v, bool done)
        {
            // After a move what the server had already is still in the old folder, and is said.
            bool have = v.Have > 0 && v.Games > 0 && (!done || v.Moves);
            float x = Margin0; if (have) x = Said0("have", Words.Number(v.Have) + (v.ToHandheld ? " already on handheld" : v.ToFolder ? " already in folder" : " already on server"), x) + 16;
            if (v.Asked > 0) x = Shows0("folders", Folders0(v.Asked), false, x) + 16; if (v.Out > 0) Shows0("files", Out(v.Out), true, x);
        }
        static string Folders0(int n) { return Words.Number(n) + (n == 1 ? " folder" : " folders") + " without a console"; }
        static string Out(int n) { return Words.Files(n) + " not included"; }
        float Said0(string name, string text, float x) { float wide = (float)Math.Ceiling(Style.Wide(text, 15, false)) + 1; Line said = Put(new Line(15, false, -1), x, Notes, wide, 28); said.Name = name; said.Show(text, Style.Said, false); return x + wide; }
        float Shows0(string name, string text, bool which, float x)
        {
            x = Said0(name, text, x) + 10; float wide = (float)Math.Ceiling(Style.Wide("Show", 14, true)) + 28; Press show = Put(new Press("Show", false, true) { Letter = 14, AccessibleName = "Show, " + text }, x, Notes, wide, 28); show.Name = "Show " + name;
            show.Click += delegate { lock (noFolder) noFolder.Clear(); files = which; several = name == "cable"; asks = desk.Asks; Pair two = page == Page.Compared ? Compared0() : null; stays = two == null ? desk.Stays : several ? two.Several : two.Out; changed = false; listOf = page; Go(Page.Check); }; return x + wide;
        }

        // ---- what the bar says of the folders ----

        /// <summary>The left end for games of the player's own: what kind of place it is, and under that the folder.</summary>
        Cell SourceCell(List<string> sources)
        {
            string first = sources.Count == 0 ? "" : sources[0]; Place0 kind = Place0.ThisPc;
            if (desk != null && sources.Count > 0) { List<Place0> all = sources.Select(f => beside.Ask("kind of " + f, () => Kinds(f), Place0.ThisPc)).Distinct().ToList(); if (all.Count == 1) kind = all[0]; } else if (first.StartsWith(@"\\")) kind = Place0.Network;
            Cell c = new Cell { Kind = kind == Place0.Usb ? "USB drive" : kind == Place0.Network ? "Network" : "This PC", Icon = kind == Place0.Usb ? "Usb" : kind == Place0.Network ? "Network" : "Pc", Whole = string.Join("\n", sources.ToArray()) };
            bool wide = Style.Wide(first, 20, true) > 124; string leaf = Path.GetFileName(first.TrimEnd('\\')); c.Name = sources.Count > 1 ? sources.Count + " folders" : wide && leaf.Length > 0 ? leaf : first; return c;
        }
        internal Func<string, Place0> Kinds = Drives.Of;

        /// <summary>Where a server on this PC lies, as its own pages say it: the folder its library is in.</summary>
        internal static string Lies(string library) { return library != null && library.EndsWith(@"\library", StringComparison.OrdinalIgnoreCase) && library.Length > 11 ? library.Substring(0, library.Length - 8) : library; }
    }

    /// <summary>Windows' own way to open a folder with one of its files selected. The file is named by its path as it is; no command line is made from it.</summary>
    static class Explorer
    {
        [System.Runtime.InteropServices.DllImport("shell32.dll", CharSet = System.Runtime.InteropServices.CharSet.Unicode, ExactSpelling = true)] static extern IntPtr ILCreateFromPathW(string path);
        [System.Runtime.InteropServices.DllImport("shell32.dll", ExactSpelling = true)] static extern void ILFree(IntPtr item);
        [System.Runtime.InteropServices.DllImport("shell32.dll", ExactSpelling = true)] static extern int SHOpenFolderAndSelectItems(IntPtr item, uint count, IntPtr items, uint flags);

        /// <summary>False where Windows does not know the file, or could not open its folder.</summary>
        public static bool Select(string file)
        {
            IntPtr item = ILCreateFromPathW(file); if (item == IntPtr.Zero) return false;
            // With no list of items, the one that is named is selected in the folder it lies in.
            try { return SHOpenFolderAndSelectItems(item, 0, IntPtr.Zero, 0) == 0; } finally { ILFree(item); }
        }
    }
}
