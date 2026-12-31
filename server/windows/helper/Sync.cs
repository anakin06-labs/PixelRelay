// The pages of "Sync with handheld": which one, where its games are, what is missing where, and one way at a time. By cable the
// desk compares; over Wi-Fi the app has done it. A part of the one window (Window.cs).
using System;
using System.Collections.Generic;
using System.Drawing;
using System.Linq;

namespace PixelRelayHelper
{
    public sealed partial class Window
    {
        /// <summary>The handheld that was picked, over Wi-Fi or on the cable, and its games folder there.</summary>
        Device hand; bool air; string handFolder;
        /// <summary>Handhelds on Wi-Fi are waited for, since the player asked for that.</summary>
        bool searching;
        /// <summary>The way to a handheld that was chosen. Until then the page has both, and nothing else.</summary>
        const string ByCable = "USB cable", OnWifi = "Wi-Fi"; string chosen;
        /// <summary>What the last way came to, as in "23 uploaded" or "22 of 23 copied", or null before one.</summary>
        string came;
        /// <summary>When the handheld was there last over Wi-Fi, and for how many seconds it may be away before that is said.</summary>
        DateTime seen; int rests = 8;

        void ToSync() { adding = false; refused = null; if (saidNo == 0) System.Threading.ThreadPool.QueueUserWorkItem(delegate { LookedBefore(); }); Go(Page.Handhelds); }

        // ---- which handheld ----

        void MakeHandhelds(Scene s)
        {
            if (s.By == null)
            {
                Tile0 cable = Put(new Tile0("Cable", ByCable, s.Cable.Count > 0 ? Words.Number(s.Cable.Count) + " connected" : "Plug your handheld into this PC"), Margin0, Top0, 348, 262), wifi = Put(new Tile0("Wifi", OnWifi, s.Far ? "Not with this server" : "Use the PixelRelay app on your handheld"), Margin0 + Inner - 348, Top0, 348, 262);
                cable.Name = "way " + ByCable; wifi.Name = "way " + OnWifi; wifi.Enabled = !s.Far; cable.Click += delegate { chosen = ByCable; Refresh0(); }; wifi.Click += delegate { chosen = OnWifi; Search(); }; back = Button("Back", false, false, Margin0, Foot, delegate { Go(Page.Games); }); return;
            }
            bool wired = s.By == ByCable, any = Any(s); Put(new Head(wired ? "Cable" : "Wifi", s.By, any ? "Select your handheld" : ""), Margin0, Top0, Inner, 32).Name = "head"; back = Button("Back", false, false, Margin0, Foot, delegate { chosen = null; Refresh0(); });
            if (any)
            {
                // Three fit. From the fourth on they scroll.
                List0(); float y = 0; if (!wired) Hand0(s.Air, "Wi-Fi", "Select air", ref y, delegate { ByAir(s.Air); }); else foreach (Device one in s.Cable) { Device device = one; Hand0(one.Name, "Cable", "Select " + one.Root, ref y, delegate { ByCable0(device); }); }
                middle.Fits(y - 9); return;
            }
            Todo todo = wired ? new Todo("", "On the handheld, set USB to ", "File transfer", false, 20, 0) : s.NoAir ? new Todo("Port in use by another program", "", "", true, 20, 0) : s.Blocked ? new Todo("Blocked by Windows firewall", "Allow PixelRelay Helper there", "", true, 20, 0) : s.Question && Words.WindowsAsks != null ? new Todo(Words.WindowsAsks, "", "", true, 20, 0) : new Todo("In the PixelRelay app:", "Set up game library \u203A ", "Use helper", false, 20, 0);
            Put(todo, Margin0, 296, Inner, 64).Name = "ask"; if (wired) return;
            if (s.NoAir) { float wide = Press.Wide("Try again", true); Button("Try again", false, true, (Wide - wide) / 2, 376, delegate { Search(); }); } else if (!s.Blocked) Put(new Ring("Searching", false), Margin0, 372, Inner, 24).Name = "searching";
        }
        const float Top0 = 202, Under0 = 246;
        /// <summary>The rows of a page of the workspace, under its head.</summary>
        void List0() { middle = Put(new Scroller(), Margin0, Under0, Inner + 16, 194); middle.TabStop = false; }
        void Hand0(string name, string way, string called, ref float y, EventHandler does) { Site0("Handheld", name, "", false, "Select", called, ref y, does, 58); Drawn site = middle.All<Site>().First(p => p.Name == "site " + name); site.AccessibleName = name + ", " + way + ", Connected"; }
        void Search() { if (listened && blocked && saidNo == 1) answered = true; searching = true; LookedBefore(); noAir = !Listens(); if (!noAir) listened = true; Refresh0(); }
        /// <summary>Whether a handheld is there that way, or any way while none was chosen.</summary>
        static bool Any(Scene s) { return s.By != OnWifi && s.Cable.Count > 0 || s.By != ByCable && s.Air != null && !s.Far; }

        void ByAir(string name) { hand = new Device { Name = name }; air = true; handFolder = null; came = null; brought = false; seen = DateTime.UtcNow; rests = 8; Go(Page.Compared); }
        void ByCable0(Device device) { hand = device; air = false; came = null; brought = false; refused = null; desk.FindHomes(device); Go(Page.Homes); }

        // ---- its games folder ----

        void MakeHomes(Scene s)
        {
            Put(new Head("Folder", "Games folder", ""), Margin0, Top0, Inner, 32).Name = "head"; List0(); middle.Height = Style.S(Foot - Under0 - 12); float y = 0;
            foreach (Home one in s.Homes ?? new List<Home>()) { Home home = one; Site0("Storage", one.Name, one.Found ? "Games folder found" : "New folder ROMs" + (one.Free == long.MaxValue ? "" : " \u00B7 " + Words.Free(one.Free)), false, "Select", "Select " + one.Name, ref y, delegate { Compare0(home.Root); }, 58); }
            Site0("Folder", "Other folder", "On " + s.Hand, false, "Browse", "Other folder", ref y, delegate { string why, chosen = desk.Choose(Handle, hand, out why); refused = why; if (chosen != null) Compare0(FromServer.GamesFolderOf(chosen)); else Refresh0(); }, 58);
            if (s.Refused != null) { Middle(new Line(16, true, -1), 4, y + 6, Inner, 24).Show(s.Refused, Style.Ask, false).Name = "wrong"; y += 36; } middle.Fits(y - 9); back = Button("Back", false, false, Margin0, Foot, delegate { ToSync(); });
        }

        void Compare0(string folder) { handFolder = folder; came = null; brought = false; refused = null; desk.Compare(hand, folder); Go(Page.Compared); }

        // ---- what is missing where ----

        /// <summary>Whether the page waits for the comparison, or for a handheld that went away in the middle of it.</summary>
        static bool Compares(Scene s) { return s.Pair == null; }

        void MakeCompared(Scene s)
        {
            float right = Margin0 + Inner, left = Margin0; back = Button("Back", false, false, left, Foot, delegate { if (!air) desk.Begin(Way.HandheldToServer, null); ToSync(); }); left += Press.Wide("Back", false) + 12; if (Compares(s)) { if (!s.View.Gone && s.HandFolder != null) Put(new Ring("", true), Margin0, 270, Inner, 90).Name = "comparing"; return; } Pair p = s.Pair; bool there = p.Connected, first = s.Came == null;
            Press up = Between0("Right", "Missing on server", p.Up, p.UpSize, Top0, "Upload", p.Up > 0 && first, delegate { Upload(); }, !p.Fits, p.ByCable), down = Between0("Left", "Missing on handheld", p.Down, p.DownSize, Top0 + 67, "Download", p.Up == 0 && p.Down > 0 && first, delegate { Download(); });
            if (up != null) up.Enabled = there && p.Fits; if (down != null) down.Enabled = there; if (p.Both != null) Put(new Between("Equal", "On both", Words.Games(p.Both.Value), false), Margin0, Top0 + 134, Inner, 58).Name = "between On both";
            float x = Margin0; if (p.ByCable > 0) x = Shows0("cable", "Several files", true, x) + 16; if (p.NotIncluded > 0) Shows0("files", Out(p.NotIncluded), true, x); if (!there && s.OnAir && s.Lost) Put(new Todo("In the PixelRelay app:", "Set up game library \u203A ", "Use helper", false, 15, 1), right - 500, Notes - 20, 500, 48).Name = "ask"; else Put(new Line(15, false, 1), right - 360, Notes, 360, 28).Show("Games only \u00B7 Saves sync in PixelRelay", Style.Said, false).Name = "next";
            // The first time the way that is there is Enter's. After one way what comes next is, and with nothing left to do the end.
            if (first && (p.Up > 0 || p.Down > 0)) { main = p.Up > 0 ? up : down; return; }
            Ends(s);
        }

        /// <summary>One row: what is missing, how much, and the way that brings it. With nothing missing it has its tick. What only a cable brings is missing as well.</summary>
        Press Between0(string arrow, string what, int games, long size, float y, string button, bool isMain, EventHandler does, bool noRoom = false, int byCable = 0)
        {
            string says = Words.Games(games == 0 ? byCable : games) + (games > 0 ? " \u00B7 " + Words.Size(size) : ""), room = noRoom && games > 0 ? "Not enough storage" : null, cable = byCable == 0 ? null : games > 0 ? Words.Number(byCable) + " more: Use cable" : "Use cable", asks = room == null || cable == null ? room ?? cable : room + " \u00B7 " + cable;
            Press press = null; if (games > 0) { float wide = Math.Max(104, Press.Wide(button, true)); press = Put(new Press(button, isMain, true) { Letter = 15, On = Style.Card }, Margin0 + Inner - 22 - wide, y + 11, wide, 36); press.Name = button; press.Click += does; }
            Put(new Between(arrow, what, says, games + byCable == 0, asks), Margin0, y, Inner, 58).Name = "between " + what; return press;
        }

        void Aim(bool up)
        {
            if (air) { helper.Folder = desk.Server.Folder; helper.Take(up); } else desk.Aim(up ? Way.HandheldToServer : Way.ServerToHandheld);
        }
        void Upload() { Aim(true); if (air) helper.Start(hand.Name); else desk.Copy(); Go(Page.Work); }
        void Download() { Aim(false); Go(Page.Work); }
        /// <summary>One way is over: back to what is missing where, with the new numbers. By cable the app knows nothing of it, so from then on the page says that the player goes on there.</summary>
        bool Over(View v)
        {
            if (page != Page.Work || hand == null || adding || v.Stage != Stage.Done) return false;
            string word = v.ToHandheld ? " downloaded" : " uploaded"; came = v.Arrived == v.Games ? Words.Number(v.Games) + word : Words.Copied(v.Arrived, v.Games); seen = DateTime.UtcNow; rests = !air ? 8 : v.ToHandheld ? 60 : 180; brought |= !air && v.Arrived > 0; page = Page.Compared; ended = null; return true;
        }

        /// <summary>One way by cable was stopped, and the player goes back: what arrived until then is said, and where the player goes on, as after a whole one.</summary>
        void Halfway() { View v = desk.View; if (air || v.Stage != Stage.Stopped || v.Arrived == 0) return; came = Words.Copied(v.Arrived, v.Games); brought = true; }

        /// <summary>How the two stand, or null while that is not known.</summary>
        Pair Compared0()
        {
            if (air) { Pair p = helper.Compare(hand.Name); if (p != null && p.Connected) seen = DateTime.UtcNow; return p; }
            Pair one = desk.Pair; if (one != null) one.Connected = desk.Connected.Any(d => d.Root == hand.Root); return one;
        }
        /// <summary>Between two ways the app looks at its games anew and calls again, after an upload only once the server has looked through its library: until then nobody says that it is gone.</summary>
        bool Lost { get { return !air || (DateTime.UtcNow - seen).TotalSeconds > rests; } }

        // ---- the bar ----

        /// <summary>The handheld is always at the left and the server at the right. Disko goes from where the games come from, and stands in the middle while the two are compared.</summary>
        void SaySync(Scene s, Cell server)
        {
            Cell pocket = new Cell { Kind = "Handheld", Name = Any(s) ? "Not selected" : "Not connected" }; if (s.Page == Page.Handhelds) { server.Under = Words.Free(s.ServerFree); bar.Show(pocket, server, 0, s.By != null && Any(s) ? "Select handheld" : "Connect handheld", false); return; }
            pocket = new Cell { Kind = "Handheld", Icon = "Handheld", Name = s.Hand, Whole = s.Hand, Under = s.Page == Page.Homes ? "Cable" : "" }; if (s.Page == Page.Homes) { server.Under = Words.Free(s.ServerFree); bar.Show(pocket, server, 0, s.Homes == null ? "Searching" : "Select folder", false); return; }
            if (s.Pair == null)
            {
                string at = s.HandFolder ?? ""; pocket.Under = Style.Wide(at, 15, false) <= 130 ? at : at.Substring(at.LastIndexOf('\\') + 1).Trim(); if (s.View.Gone) { if (s.View.ServerGone) { server.Under = "Not found"; server.UnderAsks = true; } else { pocket.Under = "Not connected"; pocket.UnderAsks = true; } } else server.Under = Words.Free(s.ServerFree);
                bar.Show(pocket, server, 0.5, s.HandFolder == null ? "Waiting for handheld" : s.View.Gone ? "Stopped" : "Comparing", false, false, true); Ring ring = Part("comparing") as Ring; if (ring != null) ring.Show(s.View.Files > 0 ? Words.Files(s.View.Files) : ""); return;
            }
            Pair p = s.Pair; Numbers(ref pocket, ref server, s); if (!p.Connected && s.Lost) { pocket.Under = "Not connected"; pocket.UnderAsks = true; } if (!p.Fits) { server.Under = Words.Free(s.ServerFree); server.UnderAsks = false; }
            bar.Show(pocket, server, 0.5, s.Came ?? "Compared", false, false, true);
        }
        /// <summary>Where the games do not fit the room is said as too little, and nothing takes the place of the name.</summary>
        static string Only(long free) { return "Only " + Words.Free(free); }
        /// <summary>How many games each side has, as far as that is known.</summary>
        static void Numbers(ref Cell pocket, ref Cell server, Scene s) { Pair p = s.Pair; if (s.OnAir) { pocket.Under = "Wi-Fi"; server.Under = Words.Free(s.ServerFree); return; } pocket.Under = p == null || p.Both == null ? "" : Words.Games(p.Both.Value + p.Up); server.Under = p == null || p.Both == null ? Words.Free(s.ServerFree) : Words.Games(p.Both.Value + p.Down); }
    }
}
