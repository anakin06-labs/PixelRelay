// A handheld with PixelRelay, by cable. While its page "Use helper" is open, the app keeps one file on the handheld's internal
// storage, PixelRelay/helper.json, which says what it says over Wi-Fi as well: its name and the games that are to go each way,
// and in addition where each game lies and which folder each console has. Read here, it fills in the page for both ways. The
// file is only read. One that is broken, or of a later form than this program knows, counts as not there.
using System;
using System.Collections;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;
using System.Web.Script.Serialization;

namespace PixelRelayHelper
{
    /// <summary>What the file says, with every place as this program reaches it.</summary>
    public sealed class Announced
    {
        public const int Form = 1; const string Folder = "PixelRelay", File0 = "helper.json"; const long Longest = 32L << 20;

        public string Name, Root; public long Free = -1; public List<Game> Up, Down;
        /// <summary>For each game to the server, where it lies; for each game to the handheld, the folder it goes to. Null for one that cannot be used.</summary>
        public string[] From, To;

        /// <summary>What a handheld says of itself, or null when it says nothing that can be used.</summary>
        public static Announced Of(IPlace place, Device on)
        {
            if (place == null) return null; List<Entry> storages = place.List(on.Root).Where(e => e.Folder).ToList();
            foreach (Entry storage in storages)
            {
                Entry folder = place.List(storage.Path).FirstOrDefault(e => e.Folder && e.Name.Equals(Folder, StringComparison.OrdinalIgnoreCase)); if (folder == null) continue;
                Entry file = place.List(folder.Path).FirstOrDefault(e => !e.Folder && e.Name.Equals(File0, StringComparison.OrdinalIgnoreCase)); if (file == null || file.Size < 2 || file.Size > Longest) continue;
                byte[] all = new byte[file.Size]; int n = 0; using (Stream read = place.Whole(file.Path)) for (int got; n < all.Length && (got = read.Read(all, n, all.Length - n)) > 0;) n += got;
                // The storage it lies on is the internal one: the app has no other place for it.
                if (n == all.Length) return Read(all, on, storage.Path, storages.Where(s => s.Path != storage.Path).Select(s => s.Path).ToList(), place);
            }
            return null;
        }

        static Announced Read(byte[] text, Device on, string own, List<string> others, IPlace place)
        {
            try
            {
                Dictionary<string, object> said = new JavaScriptSerializer { MaxJsonLength = (int)Longest, RecursionLimit = 8 }.DeserializeObject(new UTF8Encoding(false, true).GetString(text)) as Dictionary<string, object>;
                if (said == null || Helper.Number(said, "form") != Form) return null;
                string name = Helper.Text(said, "name"); Announced it = new Announced { Name = Helper.Called(string.IsNullOrEmpty(name) ? on.Name : name), Root = on.Root, Free = Helper.Room(said), Up = Helper.Games(said, "up", false), Down = Helper.Games(said, "down", true) };
                Func<string, string> at = path => Reached(path, own, others, place);
                it.From = Helper.List(said, "up").Cast<Dictionary<string, object>>().Select(one => at(Helper.Text(one, "path"))).ToArray();
                object map; Dictionary<string, object> folders = said.TryGetValue("folders", out map) ? map as Dictionary<string, object> : null; string root = at(Helper.Text(said, "root")); Dictionary<string, string> found = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
                it.To = it.Down.Select(game =>
                {
                    string to; if (game.Console == null) return null; if (found.TryGetValue(game.Console, out to)) return to;
                    to = folders == null ? null : at(Helper.Text(folders, game.Console));
                    // A console without a folder gets one in the main games folder, under the name the app would give it.
                    if (to == null && root != null) { Console known = Consoles.OfFolder(game.Console); if (known != null) to = root + "\\" + known.OnHandheld; }
                    return found[game.Console] = to;
                }).ToArray();
                return it;
            }
            catch (TalkException) { return null; }
            catch (ArgumentException) { return null; }
            catch (InvalidOperationException) { return null; }
            catch (InvalidCastException) { return null; }
        }

        /// <summary>A path as Android has it, as it is reached by cable: internal storage is where the file lies, any other is a card or a stick.</summary>
        static string Reached(string path, string own, List<string> others, IPlace place)
        {
            if (path == null) return null; Match inside = Regex.Match(path, @"\A/(?:storage/emulated/\d+|storage/self/primary|sdcard)((?:/[^/]+)*)/?\z"), card = Regex.Match(path, @"\A/storage/[^/]+((?:/[^/]+)*)/?\z");
            Match which = inside.Success ? inside : card; if (!which.Success) return null;
            string below = which.Groups[1].Value; if (below.Split('/').Skip(1).Any(p => !Names.IsFile(p))) return null; below = below.Replace('/', '\\');
            if (inside.Success) return own + below; if (others.Count <= 1) return others.Count == 0 ? null : others[0] + below;
            // Of several, the one that has the folder this begins with.
            string first = below.Length == 0 ? "" : "\\" + below.Split('\\')[1]; string on = others.FirstOrDefault(o => place.There(o + first)); return on == null ? null : on + below;
        }
    }

    /// <summary>The run with such a handheld: both ways, as over Wi-Fi, but all of the copying is done from here.</summary>
    public sealed class Wired : ITalk, IDisposable
    {
        readonly object gate = new object(); readonly Func<GamesFolder> server; Announced said; bool connected, wantUp = true, wantDown = true, room = true; long free = -1;
        Stand stand = Stand.Waiting; Copying run; Thread work; Dictionary<Move, Game> games = new Dictionary<Move, Game>(); string stoppedOf; int stoppedArrived, stoppedTotal;
        public Wired(Func<GamesFolder> server) { this.server = server; }

        /// <summary>What was found at the last look for handhelds, or null. While games are copied nothing of it counts.</summary>
        public void See(Announced now)
        {
            bool fits = true; long left = -1;
            if (now != null) { left = now.Free; try { Rooms(now, ref fits, ref left); } catch (IOException) { now = null; } catch (UnauthorizedAccessException) { } }
            lock (gate)
            {
                if (stand == Stand.Moving) return; connected = now != null;
                if (now == null) { if (stand == Stand.Ready) { stand = Stand.Waiting; said = null; } return; }
                if (stand != Stand.Ready || said.Root != now.Root) wantUp = wantDown = true;
                said = now; room = fits; free = left; stand = Stand.Ready;
            }
        }

        static string Storage(string path) { string[] parts = path.Substring(Places.Handheld.Length).Split('\\'); return Places.Handheld + parts[0] + "\\" + parts[1]; }

        // Each storage has to take what goes to it.
        static void Rooms(Announced now, ref bool fits, ref long left)
        {
            foreach (IGrouping<string, int> on in Enumerable.Range(0, now.Down.Count).Where(i => now.To[i] != null).GroupBy(i => Storage(now.To[i])))
            {
                long there = Places.Of(on.Key).Free(on.Key), need = on.Sum(i => now.Down[i].Bytes); if (there == long.MaxValue) continue;
                if (left < 0) left = there; if (!Copying.Fits(Shelf.OfHandheld(on.Key), there, need)) { fits = false; left = there; }
            }
        }

        public Picture Look(bool consoles)
        {
            GamesFolder at = server(); Picture p = new Picture { By = "Cable" };
            lock (gate)
            {
                p.Stand = stand; p.Connected = connected || stand == Stand.Moving; p.Folder = at == null ? null : at.Root; if (said == null) return p;
                foreach (KeyValuePair<Move, Game> one in games) one.Value.Arrived = one.Key.Arrived;
                p.Handheld = said.Name; p.Free = free; p.UpGames = said.Up.Count; p.DownGames = said.Down.Count; p.UpBytes = Helper.Bytes(said.Up); p.DownBytes = Helper.Bytes(said.Down); p.Up = wantUp && p.UpGames > 0; p.Down = wantDown && p.DownGames > 0;
                p.Total = (p.Up ? p.UpGames : 0) + (p.Down ? p.DownGames : 0); p.Arrived = said.Up.Concat(said.Down).Count(g => g.Arrived);
                Copying now = run; Move going = now == null ? null : now.Now; if (going != null && !going.Arrived) { p.Now = Path.GetFileName(going.To); p.Part = now.Part; }
                if (consoles) { p.Consoles = new Dictionary<string, int[]>(); if (p.Up) Helper.Count(p.Consoles, said.Up); if (p.Down) Helper.Count(p.Consoles, said.Down); }
                if (stand != Stand.Ready) return p;
                p.Again = stoppedOf == said.Root; p.AgainArrived = stoppedArrived; p.AgainTotal = stoppedTotal; if (p.Down && !room) p.NoRoom = p.Handheld;
            }
            if (at != null && p.Up && Files.Free(at.Root) - (1L << 30) < p.UpBytes) p.NoRoom = "this PC";
            p.ServerGone = at != null && Copying.IsGone(at.Root); p.CanStart = at != null && !p.ServerGone && p.Total > 0 && p.NoRoom == null; return p;
        }

        public void Tick(bool upward, bool ticked) { lock (gate) if (stand == Stand.Ready) { if (upward) wantUp = ticked; else wantDown = ticked; } }

        public bool Start(string handheld)
        {
            Picture now = Look(false); GamesFolder at = server();
            lock (gate)
            {
                if (!now.CanStart || stand != Stand.Ready || said.Name != handheld) return false;
                stand = Stand.Moving; foreach (Game one in said.Up.Concat(said.Down)) one.Arrived = false; Announced this0 = said; bool up = wantUp, down = wantDown; stopping = false;
                work = new Thread(delegate() { Run(this0, at, up, down); }) { IsBackground = true, Name = "both ways" }; work.SetApartmentState(ApartmentState.STA); work.Start(); return true;
            }
        }

        bool stopping;
        public void Stop() { lock (gate) { stopping = true; if (run != null) run.Stop(); } }

        void Run(Announced this0, GamesFolder at, bool up, bool down)
        {
            End end = End.Gone;
            try
            {
                Dictionary<Move, Game> all = new Dictionary<Move, Game>(); Shelf here = Shelf.OfServer(at); Dictionary<string, Shelf> there = new Dictionary<string, Shelf>();
                if (down) for (int i = 0; i < this0.Down.Count; i++) { Game game = this0.Down[i]; Move one = Coming(game, this0.To[i], at, there); all[one] = game; }
                if (up) for (int i = 0; i < this0.Up.Count; i++) { Game game = this0.Up[i]; Move one = Going(game, this0.From[i], at, here); all[one] = game; }
                // Console by console, the one with the most games first, as they stand on the page.
                List<Move> order = all.GroupBy(m => Consoles.OfFolder(m.Value.Console ?? "")).OrderByDescending(g => g.Count()).SelectMany(g => g.Select(m => m.Key)).ToList();
                Copying mine = new Copying(order, null) { From = new List<string> { at.Root } }; lock (gate) { games = all; run = mine; if (stopping) mine.Stop(); }
                end = mine.Run();
            }
            catch (IOException) { }
            catch (UnauthorizedAccessException) { }
            catch (NotSupportedException) { }
            catch (System.Runtime.InteropServices.COMException) { }
            Picture last = Look(false); bool its = Copying.IsGone(at.Root);
            lock (gate)
            {
                bool whole = end == End.Done && last.Arrived >= last.Total; run = null; stand = whole ? Stand.Done : Stand.Stopped; if (end == End.Gone && !its) connected = false;
                stoppedOf = whole ? null : this0.Root; stoppedArrived = last.Arrived; stoppedTotal = last.Total;
            }
        }

        static Move Coming(Game game, string to, GamesFolder at, Dictionary<string, Shelf> there)
        {
            Move one = Of(game); string console = game.Unusable || to == null ? null : at.Console(game.Console, false); if (console == null) { one.Failed = "Could not be read"; return one; }
            string from = Path.Combine(console, game.Name); if (!Helper.IsAsSaid(from, game)) { one.Failed = "Could not be read"; return one; }
            for (int i = 0; i < game.Parts.Count; i++) one.Pieces.Add(new Piece { From = Helper.FileOf(from, game, i), Below = (game.Folder ? game.Parts[i].Path : game.Name).Replace('/', '\\'), Size = game.Parts[i].Bytes });
            string storage = Storage(to); Shelf on; if (!there.TryGetValue(storage, out on)) there[storage] = on = Shelf.OfHandheld(storage);
            one.On = on; one.To = to + "\\" + game.Name; Already(one); return one;
        }

        static Move Going(Game game, string from, GamesFolder at, Shelf here)
        {
            Move one = Of(game); string console = game.Unusable || from == null ? null : at.Console(game.Console, false) ?? at.New(game.Console); if (console == null) { one.Failed = "Could not be read"; return one; }
            one.Pieces.Add(new Piece { From = from, Below = game.Name, Size = game.Bytes }); one.On = here; one.To = Path.Combine(console, game.Name); Already(one); return one;
        }

        static Move Of(Game game) { return new Move { Title = Path.GetFileNameWithoutExtension(game.Name ?? ""), Console = game.Console, Folder = game.Folder, To = game.Name }; }

        // What is there already as it was said is counted and not copied again. Another game of that name keeps its place.
        static void Already(Move one)
        {
            IPlace place = one.On.Place; if (!place.There(one.To)) return;
            try { if (one.Pieces.All(p => place.Size(one.Folder ? one.To + "\\" + p.Below : one.To) == p.Size)) { one.Arrived = true; return; } } catch (GoneException) { throw; } catch (IOException) { }
            one.Failed = "Another game has its name";
        }

        public void Dispose() { Stop(); Thread one; lock (gate) one = work; if (one != null) one.Join(15000); }
    }
}
