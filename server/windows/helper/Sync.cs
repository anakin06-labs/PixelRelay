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
        /// <summary>What the last way came to, as in "23 uploaded", or null before one.</summary>
        string came;
        DateTime seen;

        void ToSync() { adding = false; from = new Side0(); to = new Side0(); refused = null; Go(Page.Handhelds); }

        // ---- which handheld ----

        void MakeHandhelds(Scene s)
        {
            middle = Put(new Scroller(), Margin0, 184, Inner + 16, Foot - 184 - 12); middle.TabStop = false; float y = 4; Middle(new Heading("Handhelds"), 0, y, Inner, 20).Name = "handhelds"; y += 26;
            foreach (Device one in s.Cable) { Device device = one; Site0("Handheld", one.Name, "Cable", true, "Select", "Select " + one.Root, ref y, delegate { ByCable0(device); }); }
            if (s.Air != null && !s.Far) { string name = s.Air; Site0("Handheld", name, "Wi-Fi", true, "Select", "Select air", ref y, delegate { ByAir(name); }); }
            if (s.Cable.Count == 0 && (s.Air == null || s.Far)) Site0("Handheld", "Handheld on cable", "Connect, unlock, set USB mode to File transfer", null, null, null, ref y, null);
            y += 22; const string wifi = "Handheld on Wi-Fi"; string says = s.Far ? "Not available with this server \u00B7 Use cable" : s.NoAir ? "Port in use by another program" : s.Blocked ? "Blocked by Windows firewall \u00B7 Allow PixelRelay Helper" : "PixelRelay: Settings \u203A Games \u203A Set up game library \u203A Use helper";
            if (s.Far) Site0("Handheld", wifi, says, null, null, null, ref y, null); else if (s.Searching && !s.NoAir) { Middle(new Site("Handheld", wifi, says, false) { Waits = true }, 0, y, Inner, 50).Name = "site " + wifi; y += 56; } else Site0("Handheld", wifi, says, false, "Search", "Search", ref y, delegate { searching = true; noAir = !Listens(); Refresh0(); });
            middle.Fits(y - 6); back = Button("Back", false, false, Margin0, Foot, delegate { Go(Page.Games); });
        }

        void ByAir(string name) { hand = new Device { Name = name }; air = true; handFolder = null; came = null; seen = DateTime.UtcNow; Go(Page.Compared); }
        void ByCable0(Device device) { hand = device; air = false; came = null; refused = null; desk.FindHomes(device); Go(Page.Homes); }

        // ---- its games folder ----

        void MakeHomes(Scene s)
        {
            middle = Put(new Scroller(), Margin0, 184, Inner + 16, Foot - 184 - 12); middle.TabStop = false; float y = 4;
            foreach (Home one in s.Homes ?? new List<Home>()) { Home home = one; Site0("Storage", one.Name, one.Found ? "Games folder found" : "New folder ROMs" + (one.Free == long.MaxValue ? "" : " \u00B7 " + Words.Free(one.Free)), false, "Select", "Select " + one.Name, ref y, delegate { Compare0(home.Root); }); }
            Site0("Folder", "Other folder", "On " + s.Hand, false, "Browse", "Other folder", ref y, delegate { string why, chosen = desk.Choose(Handle, hand, out why); refused = why; if (chosen != null) Compare0(FromServer.GamesFolderOf(chosen)); else Refresh0(); });
            if (s.Refused != null) { Middle(new Line(16, true, -1), 4, y + 6, Inner, 24).Show(s.Refused, Style.Ask, false).Name = "wrong"; y += 36; } middle.Fits(y - 6); back = Button("Back", false, false, Margin0, Foot, delegate { ToSync(); });
        }

        void Compare0(string folder) { handFolder = folder; came = null; refused = null; desk.Compare(hand, folder); Go(Page.Compared); }

        // ---- what is missing where ----

        /// <summary>Whether the page waits for the comparison, or for a handheld that went away in the middle of it.</summary>
        static bool Compares(Scene s) { return s.Pair == null; }

        void MakeCompared(Scene s)
        {
            float right = Margin0 + Inner, left = Margin0; back = Button("Back", false, false, left, Foot, delegate { if (!air) desk.Begin(Way.HandheldToServer, null); ToSync(); }); left += Press.Wide("Back", false) + 12; if (Compares(s)) return; Pair p = s.Pair; bool there = p.Connected, first = s.Came == null;
            Press up = Between0("Right", "Missing on server", p.Up, p.UpSize, 184, "Upload", p.Up > 0 && first, delegate { Upload(); }), down = Between0("Left", "Missing on handheld", p.Down, p.DownSize, 268, "Download", p.Up == 0 && p.Down > 0 && first, delegate { Download(); });
            if (up != null) up.Enabled = there && p.Fits; if (down != null) down.Enabled = there; if (p.Both != null) Put(new Between("Equal", "On both", Words.Games(p.Both.Value), false), Margin0, 352, Inner, 76).Name = "between On both";
            if (p.NotIncluded > 0) Shows0("files", Out(p.NotIncluded), true, Margin0); Put(new Line(15, false, 1), right - 360, Notes, 360, 28).Show(s.Scan ? "Next: Scan in RomM \u00B7 Games appear after scan" : "Games only \u00B7 Saves sync in PixelRelay", Style.Said, false).Name = "next";
            // The first time the way that is there is Enter's. After one way what comes next is, and with nothing left to do the end.
            if (first && (p.Up > 0 || p.Down > 0)) { main = p.Up > 0 ? up : down; return; }
            if (s.Scan && s.Opens != null) { Button("Close", false, false, left, Foot, delegate { Close(); }); main = ButtonTo("Open RomM", true, false, right, Foot, delegate { OpenRomm(); }); } else main = ButtonTo("Close", true, false, right, Foot, delegate { Close(); }, 130);
        }

        /// <summary>One row: what is missing, how much, and the way that brings it. With nothing missing it has its tick.</summary>
        Press Between0(string arrow, string what, int games, long size, float y, string button, bool isMain, EventHandler does)
        {
            Press press = null; if (games > 0) { float wide = Math.Max(104, Press.Wide(button, true)); press = Put(new Press(button, isMain, true) { Letter = 15, On = Style.Card }, Margin0 + Inner - 22 - wide, y + 20, wide, 36); press.Name = button; press.Click += does; }
            Put(new Between(arrow, what, Words.Games(games) + (games > 0 ? " \u00B7 " + Words.Size(size) : ""), games == 0), Margin0, y, Inner, 76).Name = "between " + what; return press;
        }

        void Aim(bool up)
        {
            Side0 there = new Side0 { Kind = Kind0.Handheld, On = hand, Air = air }, server = new Side0 { Kind = Kind0.Server, Folders = { desk.Server.Root } }; if (handFolder != null) there.Folders.Add(handFolder); from = up ? there : server; to = up ? server : there; opens = desk.Server.Scan;
            if (air) { helper.Folder = desk.Server.Folder; helper.Take(up); } else desk.Aim(up ? Way.HandheldToServer : Way.ServerToHandheld);
        }
        void Upload() { Aim(true); Moves0(); Go(Page.Work); }
        void Download() { Aim(false); Go(Page.Work); }
        /// <summary>The press that lets the games go, for the handheld that was picked and for one way.</summary>
        void Moves0() { if (air ? helper.Start(hand.Name) : desk.Copy()) { if (Scans0(from.Kind == Kind0.Handheld ? Way.HandheldToServer : Way.ServerToHandheld)) scan = true; } Refresh0(); }

        /// <summary>One way is over: back to what is missing where, with the new numbers. After an upload over Wi-Fi the app has the server look through its library first, and that has a page of its own.</summary>
        bool Over(View v)
        {
            if (page != Page.Work || hand == null || adding || v.Stage != Stage.Done || air && !v.ToHandheld) return false;
            string word = v.ToHandheld ? " downloaded" : " uploaded"; came = (v.Arrived == v.Games ? Words.Number(v.Games) : Words.Number(v.Arrived) + " of " + Words.Number(v.Games)) + word; seen = DateTime.UtcNow; if (v.Arrived == 0 && !v.ToHandheld) scan = false; page = Page.Compared; ended = null; return true;
        }

        /// <summary>How the two stand, or null while that is not known.</summary>
        Pair Compared0()
        {
            if (air) { Pair p = helper.Compare(hand.Name); if (p != null && p.Connected) seen = DateTime.UtcNow; return p; }
            Pair one = desk.Pair; if (one != null) one.Connected = desk.Connected.Any(d => d.Root == hand.Root); return one;
        }
        /// <summary>Between two ways the app looks at its games anew and calls again: a few seconds without it are no reason to say that it is gone.</summary>
        bool Lost { get { return !air || (DateTime.UtcNow - seen).TotalSeconds > 8; } }

        // ---- the bar ----

        /// <summary>The handheld is always at the left and the server at the right. Disko goes from where the games come from, and stands in the middle while the two are compared.</summary>
        void SaySync(Scene s, Cell server)
        {
            Cell pocket = new Cell { Kind = "Handheld", Name = "Not selected" }; if (s.Page == Page.Handhelds) { server.Under = Words.Free(s.ServerFree); bar.Show(pocket, server, 0, "Select handheld", false); return; }
            pocket = new Cell { Kind = "Handheld", Icon = "Handheld", Name = s.Hand, Whole = s.Hand, Under = s.Page == Page.Homes ? "Cable" : "" }; if (s.Page == Page.Homes) { server.Under = Words.Free(s.ServerFree); bar.Show(pocket, server, 0, s.Homes == null ? "Searching" : "Select folder", false); return; }
            if (s.Pair == null)
            {
                string at = s.HandFolder ?? ""; pocket.Under = Style.Wide(at, 15, false) <= 130 ? at : at.Substring(at.LastIndexOf('\\') + 1).Trim(); if (s.View.Gone) { if (s.View.ServerGone) { server.Under = "Not found"; server.UnderAsks = true; } else { pocket.Under = "Not connected"; pocket.UnderAsks = true; } } else server.Under = Words.Free(s.ServerFree);
                bar.Show(pocket, server, 0.5, s.HandFolder == null ? "Waiting for handheld" : s.View.Gone ? "Stopped" : "Comparing" + (s.View.Files > 0 ? " \u00B7 " + Words.Files(s.View.Files) : ""), false, false, true); return;
            }
            Pair p = s.Pair; Numbers(ref pocket, ref server, s); if (!p.Connected && s.Lost) { pocket.Under = "Not connected"; pocket.UnderAsks = true; } if (!p.Fits) { server.Name = "Too full"; server.Under = Words.Free(s.ServerFree); server.Asks = true; server.UnderAsks = false; }
            bar.Show(pocket, server, 0.5, s.Came ?? "Compared", false, false, true);
        }
        /// <summary>How many games each side has, as far as that is known.</summary>
        static void Numbers(ref Cell pocket, ref Cell server, Scene s) { Pair p = s.Pair; pocket.Under = p == null || p.Both == null ? "Wi-Fi" : Words.Games(p.Both.Value + p.Up); server.Under = p == null || p.Both == null ? Words.Free(s.ServerFree) : Words.Games(p.Both.Value + p.Down); if (s.Scan) { server.Under = "Scan required"; server.UnderAsks = true; } }
    }
}
