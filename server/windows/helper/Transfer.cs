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

        internal static Guide Ways(bool server)
        {
            Guide g = new Guide { Title = "Transfer games" }.Foot(null, false, "Back"); if (!server) { g.Under = "Server required"; g.Says = "First, a server."; return g.Card("Server", "Set up server", "On this PC").Card("Network", "Connect server", "Existing RomM server"); }
            g.Under = "Between PC, handheld and server"; g.Says = "What do you want to do?"; return g.Card("Pc|Right|Server", "Add to server", "From a folder, drive or NAS").Card("Handheld|Both|Server", "Sync with handheld", "Games only \u00B7 Upload and download");
        }

        // ---- from where ----

        /// <summary>Of the three places the USB drive was chosen: then only drives are on the page.</summary>
        bool drives;
        void MakeSource(Scene s)
        {
            if (!s.Drives)
            {
                const float wide = (Inner - 32) / 3f; Action<int, string, string, string, string, EventHandler> tile = (at, icon, text, says, called, does) => { Tile0 one = Put(new Tile0(icon, text, says, 2), Margin0 + at * (wide + 16), Top0, wide, 262); one.Name = called; one.Click += does; };
                tile(0, "Pc", "This PC", "Select the folder\nwith your games", "Browse This PC", delegate { ChooseSource(PixelRelay.FolderWindow.ThisPc); }); tile(1, "Network", "NAS or network", "Select the shared folder\nwith your games", "Browse Network", delegate { ChooseSource(PixelRelay.FolderWindow.Network); });
                tile(2, "Usb", "USB drive", s.Sticks.Count > 0 ? Words.Number(s.Sticks.Count) + " connected" : "Plug a USB drive\ninto this PC", "way USB drive", delegate { drives = true; Refresh0(); }); back = Button("Back", false, false, Margin0, Foot, delegate { Go(Page.Games); }); return;
            }
            Put(new Head("Usb", "USB drive", s.Sticks.Count > 0 ? "Select your drive" : ""), Margin0, Top0, Inner, 32).Name = "head"; back = Button("Back", false, false, Margin0, Foot, delegate { drives = false; Refresh0(); });
            if (s.Sticks.Count == 0) { Put(new Todo("", "Plug a USB drive ", "into this PC", false, 20, 0), Margin0, 296, Inner, 64).Name = "ask"; return; }
            List0(); float y = 0; foreach (Stick one in s.Sticks) { Stick stick = one; Site0("Usb", one.Name, "", false, "Browse", "Browse " + one.Root, ref y, delegate { ChooseSource(stick.Root); }, 58); } middle.Fits(y - 9);
        }

        /// <summary>One place or device: with a button, or dashed while it is not there. What is connected has a green point.</summary>
        void Site0(string icon, string name, string says, bool? connected, string button, string called, ref float y, EventHandler does, float high = 50)
        {
            if (button != null) { float wide = Math.Max(84, (float)Math.Ceiling(Style.Wide(button, 14, true)) + 28); Press press = Middle(new Press(button, false, true) { Letter = 14, On = Style.Card, AccessibleName = button + ", " + name }, Inner - 14 - wide, y + (high - 32) / 2, wide, 32); press.Name = called; press.Click += does; }
            Middle(new Site(icon, name, says, connected), 0, y, Inner, high).Name = "site " + name; y += high == 50 ? 56 : high + 9;
        }

        void ChooseSource(string begins)
        {
            string[] chosen = Folders("Select game folders", true, begins); if (chosen.Length > 0) Source(chosen);
        }

        /// <summary>These folders are looked through for the server. One that cannot be used is said, and nothing is looked through.</summary>
        void Source(IEnumerable<string> chosen)
        {
            Server at = desk.Server; if (at == null) { Go(Page.Games); return; } adding = true; refused = null; List<string> all = new List<string>();
            foreach (string one in chosen) { string not; all = Sorting.With(all, one, at.Root, out not); if (not != null) { refused = not; refusedFolder = one; break; } }
            // A server that somebody else of this PC set up may not take anything from this person.
            if (refused == null && !beside.Ask("right at " + at.Root, at.Folder.MayWrite, true, true)) { refused = "No write access"; refusedFolder = all[0]; }
            desk.Begin(Way.PcToServer, null, refused == null ? all : null); Go(Page.Work);
        }

        /// <summary>Back from what was found: to where it was chosen. What arrived stays.</summary>
        void BackToSource() { refused = null; desk.Begin(Way.PcToServer, null); Go(Page.Source); }

        // ---- moving ----

        void MoveButton(float right, float least, EventHandler does) { ButtonTo("Move", false, false, right, Foot, does, least).NotByEnter = true; }

        /// <summary>Asked once, with what is deleted and what stays. There is no main button here: Enter does nothing.</summary>
        void MakeMove(Scene s)
        {
            List<string> all = s.View.Sources; string where = all.Count == 1 ? all[0] : all.Count + " folders"; string[][] rows = { new[] { SourceCell(all).Icon, where, "Games deleted after verified copy" }, new[] { "Save", "Saves and other files", "Remain in " + where } }; float y = Top0;
            foreach (string[] one in rows) { Put(new Site(one[0], one[1], one[2], false), Margin0, y, Inner, 56).Name = "site " + one[1]; y += 66; }
            Put(new Line(16, true, -1), Margin0, y + 4, Inner, 26).Show("This cannot be undone", Style.Ask, false).Name = "final"; Put(new Line(15, false, -1), Margin0, y + 30, Inner, 24).Show("Games and emptied folders are deleted permanently", Style.Soft, false).Name = "deleted";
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
            float x = Margin0; if (have) x = Said0("have", Words.Number(v.Have) + (v.ToHandheld ? " already on handheld" : " already on server"), x) + 16;
            if (v.Asked > 0) x = Shows0("folders", Folders0(v.Asked), false, x) + 16; if (v.Out > 0) Shows0("files", Out(v.Out), true, x);
        }
        static string Folders0(int n) { return "Select the console for " + Words.Number(n) + (n == 1 ? " folder" : " folders"); }
        static string Out(int n) { return Words.Files(n) + " not included"; }
        float Said0(string name, string text, float x) { float wide = (float)Math.Ceiling(Style.Wide(text, 15, false)) + 1; Line said = Put(new Line(15, false, -1), x, Notes, wide, 28); said.Name = name; said.Show(text, Style.Said, false); return x + wide; }
        float Shows0(string name, string text, bool which, float x)
        {
            x = Said0(name, text, x) + 10; float wide = (float)Math.Ceiling(Style.Wide("Show", 14, true)) + 28; Press show = Put(new Press("Show", false, true) { Letter = 14, AccessibleName = "Show, " + text }, x, Notes, wide, 28); show.Name = "Show " + name;
            show.Click += delegate { files = which; several = name == "cable"; asks = desk.Asks; Pair two = page == Page.Compared ? Compared0() : null; stays = two == null ? desk.Stays : several ? two.Several : two.Out; changed = false; listOf = page; Go(Page.Check); }; return x + wide;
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
}
