// A handheld and the server, compared once for both ways: what the server lacks, what the handheld lacks, and what is on both. A
// game counts once in all of it, by its contents: each side has what is on both and what the other lacks, and so the numbers add up.
using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;

namespace PixelRelayHelper
{
    /// <summary>What a comparison came to, for the window. Without a number for both the handheld did not say it.</summary>
    public sealed class Pair
    {
        public int Up, Down; public int? Both; public long UpSize, DownSize; public List<Stay> Out = new List<Stay>();
        /// <summary>Over Wi-Fi, the games of several files that the server lacks: they go by cable alone, and are counted in its row.</summary>
        public List<Stay> Several = new List<Stay>(); public int ByCable { get { return Several.Count; } }
        /// <summary>The handheld is there, and what is missing on the server has room there.</summary>
        public bool Connected = true, Fits = true;
        public int NotIncluded { get { return Out.Sum(s => Math.Max(1, s.Files.Count)); } }
    }

    /// <summary>A place for games on a handheld: the folder that was found, or a storage in which one would be made.</summary>
    public sealed class Home { public string Name, Root; public bool Found; public long Free = long.MaxValue; }

    public sealed class Comparing
    {
        public Plan Up, Down; public Shelf UpTo, DownTo;
        int both; readonly List<Stay> stays = new List<Stay>();

        /// <summary>Compares a handheld's games folder with the server's. The handheld's files are told apart by what is in them, the server's games by the folder they are in; what one look finds to be the same counts for the other as well.</summary>
        public static Comparing Of(string folder, GamesFolder server, Action<int> step, Dictionary<string, bool> compared, Action go)
        {
            Comparing it = new Comparing { UpTo = Shelf.OfServer(server), DownTo = Shelf.OfHandheld(folder) }; it.UpTo.Go = it.DownTo.Go = go; it.UpTo.Compared = it.DownTo.Compared = compared; int looked = 0;
            Sorting own = it.DownTo.Fresh ? null : Sorting.Look(new[] { folder }, null, n => step(looked = n)); it.Up = own == null ? new Plan() : own.Plan(it.UpTo); it.Down = FromServer.Plan(server, it.DownTo, n => step(looked + n), it.Up.There); HashSet<string> same = it.Down.There;
            // A game that the handheld keeps in the folder of its console and the server has under that console is on both, also where its contents do not tell it.
            it.Up.Go.RemoveAll(m => m.Pieces.All(p => same.Contains(p.From))); it.both = it.Down.Have;
            foreach (Ask one in it.Up.Asks) one.Paths.RemoveAll(same.Contains); foreach (Stay one in it.Up.Stays) if (one.Paths.Count > 0 && one.Paths.All(same.Contains)) one.Files.Clear();
            it.stays.AddRange(it.Up.Stays.Where(s => s.Files.Count > 0 || s.Paths.Count == 0)); it.stays.AddRange(it.Up.Asks.Where(a => a.Paths.Count > 0).Select(a => new Stay { Name = a.Name, Reason = "Console unknown", Files = a.Paths.Select(Path.GetFileName).ToList() })); it.stays.AddRange(it.Down.Stays); return it;
        }

        /// <summary>How it stands by now: a game that arrived is on both, and one that could not be copied is not included.</summary>
        public Pair Now
        {
            get
            {
                List<Move> up = Up.Go.Where(m => !m.Arrived && m.Failed == null).ToList(), down = Down.Go.Where(m => !m.Arrived && m.Failed == null).ToList(); Pair p = new Pair { Up = up.Count, UpSize = up.Sum(m => m.Size), Down = down.Count, DownSize = down.Sum(m => m.Size), Both = both + Up.Go.Count(m => m.Arrived) + Down.Go.Count(m => m.Arrived) };
                p.Out.AddRange(stays); p.Out.AddRange(Up.Go.Concat(Down.Go).Where(m => m.Failed != null).Select(m => new Stay { Name = Path.GetFileName(m.To), Reason = m.Failed })); return p;
            }
        }

        // ---- where a handheld keeps its games ----

        static bool Named(string folder) { string name = folder.ToLowerInvariant(); return name == "roms" || name == "games"; }

        /// <summary>
        /// The games folder of each storage: the one with the most consoles' folders in it, at the top of the storage or one folder down. A
        /// handheld without any gets a folder "ROMs" in the storage that is picked, with the first game that comes.
        /// </summary>
        public static List<Home> Homes(Device on)
        {
            IPlace place = Places.Of(on.Root); List<Home> all = new List<Home>(); List<Entry> storages = place.List(on.Root).Where(e => e.Folder).ToList();
            foreach (Entry storage in storages)
            {
                List<Entry> top = Below(place, storage.Path).Where(e => e.Name != "Android").ToList(); Entry best = storage; int most = Consoles0(top); if (most < 2) most = 0;
                Action<Entry> look = delegate(Entry one) { int n = Consoles0(Below(place, one.Path)); if (n < 2 && !Named(one.Name)) return; if (Named(one.Name)) n++; if (n > most) { most = n; best = one; } }; foreach (Entry one in top) look(one);
                if (most == 0) foreach (Entry one in top) foreach (Entry inner in Below(place, one.Path).Where(e => Named(e.Name))) look(inner);
                if (most > 0) all.Add(new Home { Name = best.Path.Substring(on.Root.Length + 1).Replace("\\", " \\ "), Root = best.Path, Found = true });
            }
            return all.Count > 0 ? all : storages.Select(s => new Home { Name = s.Name, Root = s.Path + "\\ROMs", Free = place.Free(s.Path) }).ToList();
        }
        static List<Entry> Below(IPlace place, string folder) { try { return place.List(folder).Where(e => e.Folder).ToList(); } catch (GoneException) { throw; } catch (IOException) { return new List<Entry>(); } }
        static int Consoles0(IEnumerable<Entry> folders) { return folders.Count(f => Consoles.OfFolder(f.Name) != null); }
    }
}
