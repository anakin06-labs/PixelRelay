// What the program is doing, without its window: the folders that were chosen, the look through them, the plan, the copying,
// and the handhelds that are connected by cable. The window asks for a View and shows it. All long work is on threads of its own.
using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Threading;

namespace PixelRelayHelper
{
    public enum Way { PcToServer, HandheldToServer, ServerToHandheld }
    public enum Stage { Idle, Looking, Ready, Copying, Stopped, Done }

    /// <summary>A handheld that is connected by cable.</summary>
    public sealed class Device { public string Name, Root; }

    /// <summary>Handhelds in "File transfer" mode.</summary>
    public interface ICable : IDisposable
    {
        /// <summary>Those that are connected now. One whose USB is set to charging alone shows no storage, and is not among them.</summary>
        List<Device> Look();
        /// <summary>Lets the player choose a folder on a handheld, in Windows' own window. Null when none was chosen.</summary>
        string Choose(IntPtr owner, Device on, out string why);
        /// <summary>Who answers for a path of a handheld, or null when it is not there.</summary>
        IPlace Of(string path);
    }

    /// <summary>One console with its games, for the window.</summary>
    public sealed class Tile { public string Id; public int Count, Done; public long Size; public bool Ticked; }

    /// <summary>The games of one console that were found in one folder, for the window: a row of the page of what was found on the ways from a PC.</summary>
    public sealed class Lot { public string Console, Folder; public int Count, Done; }

    /// <summary>How it all stands at one moment.</summary>
    public sealed class View
    {
        public Stage Stage; public Way Way; public bool ToHandheld { get { return Desk.ToHandheld(Way); } }
        public bool FromPc { get { return Way == Way.PcToServer; } }
        public List<string> Sources = new List<string>(); public Device Handheld;
        /// <summary>The files looked at so far.</summary>
        public int Files;
        /// <summary>The look is over and the games are compared with those that are there; and the files of this side that were compared so far.</summary>
        public bool Compares; public int Compared;
        /// <summary>The games go to a folder the player chose, and not to the server.</summary>
        public bool ToFolder;
        public List<Tile> Tiles = new List<Tile>();
        /// <summary>On the ways from a PC: where the games of each console were found, the consoles in the order of the tiles, and of one console the folder with the most games first.</summary>
        public List<Lot> Lots = new List<Lot>();
        /// <summary>The games to copy, of the ticked consoles where consoles are ticked; how much that is; and how many of them have arrived.</summary>
        public int Games, Arrived, Failed; public long Size;
        /// <summary>All games of the plan, ticked or not.</summary>
        public int All;
        public int ToCheck, Have;
        /// <summary>The folders whose console is asked for, and the files that stay where they are.</summary>
        public int Asked, Out;
        /// <summary>The free room where the games go, or long.MaxValue where it is not known.</summary>
        public long Free = long.MaxValue;
        /// <summary>The free room on the handheld its games come from, and how many games the server has, or -1 while that is not known.</summary>
        public long FreeFrom = long.MaxValue; public int OnServer = -1;
        public bool NoRoom, Gone, CanCopy;
        /// <summary>Why no game was found, where that is known, or null.</summary>
        public string Nothing;
        /// <summary>Whether games may be moved from there at all, whether they can be now, and whether the run that is or was on is a move.</summary>
        public bool MayMove, CanMove, Moves;
        /// <summary>Games that were copied by a move and whose originals are still there.</summary>
        public int Kept;
        /// <summary>It is the server's folder that is gone, and not the other side.</summary>
        public bool ServerGone;
        public string Now; public double Part;
        /// <summary>How far the copying is, from 0 to 1.</summary>
        public double Far { get { return Games == 0 ? 0 : Math.Min(1, (Arrived + Failed + Part) / Games); } }
    }

    public sealed class Desk : IDisposable
    {
        readonly object gate = new object(); readonly ICable cable; readonly Thread watcher;
        Server server; readonly Beside beside = new Beside();
        Way way; List<string> sources = new List<string>(); string folder; Device handheld;
        Stage stage = Stage.Idle; Sorting sorting; Shelf shelf; Plan plan; readonly HashSet<string> ticked = new HashSet<string>();
        long free = long.MaxValue, freeFrom = long.MaxValue; int onServer = -1; bool noRoom, gone, serverGone, closed, mayMove, moves; List<string> onOne = new List<string>(); int files, compared, turn; bool compares; Copying copying; Thread work;
        List<Device> connected = new List<Device>(); List<Stick> sticks = new List<Stick>(); volatile int watching; List<string> wanted = new List<string>(); HashSet<string> missing = new HashSet<string>(StringComparer.OrdinalIgnoreCase);

        public Desk(ICable cable)
        {
            this.cable = cable; if (cable == null) return;
            Places.Set(cable.Of);
            watcher = new Thread(Watch) { IsBackground = true, Name = "looks for a handheld" }; watcher.SetApartmentState(ApartmentState.STA); watcher.Start();
        }

        public static bool ToHandheld(Way way) { return way == Way.ServerToHandheld; }
        static bool WithHandheld(Way way) { return way != Way.PcToServer; }

        // ---- handhelds by cable, and folders that may go away ----

        /// <summary>How long after each look for handhelds the next one is, in milliseconds; 0 while no page waits for one.</summary>
        public int Watching { set { watching = value; } }
        /// <summary>Folders that a page names: whether each is there is looked at beside the window, for a drive that is gone can take its time.</summary>
        public void Watch(IEnumerable<string> folders) { lock (gate) { wanted = folders.ToList(); missing.RemoveWhere(m => !wanted.Contains(m)); } }
        public bool IsMissing(string folder) { lock (gate) return missing.Contains(folder); }
        /// <summary>The USB drives that are there. The tests answer in the place of Windows.</summary>
        public List<Stick> Sticks { get { lock (gate) return sticks.ToList(); } }
        internal Func<List<Stick>> Drives0 = Drives.Look;
        public List<Device> Connected { get { lock (gate) return connected.ToList(); } }

        /// <summary>A folder on a handheld, chosen by the player, or null. The word is why it could not be taken, or null.</summary>
        public string Choose(IntPtr owner, Device on, out string why) { why = null; return cable == null ? null : cable.Choose(owner, on, out why); }

        void Watch()
        {
            while (!closed)
            {
                if (watching > 0)
                {
                    List<Device> now; try { now = cable.Look(); } catch (Exception error) { if (!(error is IOException || error is System.Runtime.InteropServices.COMException || error is UnauthorizedAccessException)) throw; now = new List<Device>(); }
                    List<Stick> drives = Drives0(); lock (gate) sticks = drives;
                    bool again = false, back; int mine; List<string> from; Server at;
                    lock (gate)
                    {
                        connected = now; Device same = handheld == null ? null : now.FirstOrDefault(d => d.Root == handheld.Root);
                        // It is back: the copying can go on, and a look that was cut off is made again.
                        if (same != null) handheld = same;
                        back = stage == Stage.Stopped && gone && (!WithHandheld(way) || same != null); mine = turn; from = way == Way.PcToServer ? sources : new List<string>(); at = To(way);
                    }
                    if (back && (at == null || !Copying.IsGone(Files.IsFolder(at.Root) || at != place ? at.Root : placeAt)) && !from.Any(Copying.IsGone)) lock (gate) if (turn == mine) { gone = false; again = comparing ? two == null : plan == null || plan.Go.Count == 0; }
                    if (again && comparing) Compare(handheld, own); else if (again) Look();
                    List<string> asked; lock (gate) asked = wanted; HashSet<string> away = new HashSet<string>(asked.Where(f => Places.IsHandheld(f) ? !now.Any(n => (f + "\\").StartsWith(n.Root + "\\", StringComparison.OrdinalIgnoreCase)) : Copying.IsGone(f)), StringComparer.OrdinalIgnoreCase);
                    lock (gate) if (wanted == asked) missing = away;
                }
                for (int i = 0, most = Math.Max(500, watching); i < most && !closed; i += 100) Thread.Sleep(100);
            }
        }

        // ---- the server's folder ----

        public Server Server { get { lock (gate) return server; } set { lock (gate) server = value; } }

        // ---- a folder of the player's own in the place of the server ----

        Server place; string placeAt;
        /// <summary>The folder the player chose for the games from the PC, or null for the server. Its games go below "roms" in it, by console, as in a RomM library; a folder that is a games folder already is used as it is. Nothing is made by choosing.</summary>
        public string Place
        {
            get { lock (gate) return placeAt; }
            set
            {
                Server its = null; if (value != null) { GamesFolder at = GamesFolder.In(value); its = Server.Of(at, Whose.Of(value)); }
                lock (gate) { place = its; placeAt = value; }
            }
        }
        /// <summary>Where the games of a way go: from the PC to the chosen folder where there is one, else to the server.</summary>
        Server To(Way which) { return which == Way.PcToServer && place != null ? place : server; }
        /// <summary>Where the games from the PC go.</summary>
        public Server Target { get { lock (gate) return To(Way.PcToServer); } }
        /// <summary>The free room where the games from the PC go, asked beside the window. A folder that the first game makes has the room of the one above it.</summary>
        public long TargetFree
        {
            get
            {
                Server at; string above; lock (gate) { at = place; above = placeAt; } if (at == null) return ServerFree;
                return beside.Ask("room of " + above, () => Files.Free(Files.IsFolder(at.Root) ? at.Root : above), long.MaxValue);
            }
        }
        /// <summary>Why a folder is no source for the chosen folder, or null: the two may not lie in each other.</summary>
        public string Refuses(string source)
        {
            string at; lock (gate) at = placeAt; if (at == null || Places.IsHandheld(source)) return null;
            string one; try { one = Path.GetFullPath(source); } catch (ArgumentException) { return null; } catch (NotSupportedException) { return null; } catch (PathTooLongException) { return null; }
            return Sorting.Below(one, at) || Sorting.Below(at, one) ? "Folder is the destination" : null;
        }
        /// <summary>The free room there, or long.MaxValue while it is not known. It is asked beside the window: a server that does not answer takes its time.</summary>
        public long ServerFree { get { Server at = Server; return at == null ? long.MaxValue : beside.Ask("room of " + at.Root, () => Files.Free(at.Root), long.MaxValue); } }

        // ---- a handheld and the server ----

        Comparing two; bool comparing; string own; List<Home> homes;

        /// <summary>Where a handheld keeps its games, once that was looked at, and null before.</summary>
        public List<Home> Homes { get { lock (gate) return homes; } }
        public void FindHomes(Device on)
        {
            lock (gate) homes = null;
            Thread one = new Thread(delegate() { List<Home> all; try { all = Comparing.Homes(on); } catch (IOException) { all = new List<Home>(); } lock (gate) if (handheld == null || handheld.Root == on.Root || stage == Stage.Idle) homes = all; }) { IsBackground = true, Name = "looks for a games folder" }; one.SetApartmentState(ApartmentState.STA); one.Start();
        }

        /// <summary>Compares the games in a folder of a handheld with the server's, for both ways at once.</summary>
        public void Compare(Device with, string folder)
        {
            Stop(true); int mine; Server at; lock (gate) { way = Way.HandheldToServer; handheld = with; own = folder; sources = new List<string> { folder }; sorting = null; plan = null; shelf = null; two = null; comparing = true; compares = false; ticked.Clear(); files = compared = 0; noRoom = gone = mayMove = moves = false; free = freeFrom = long.MaxValue; stage = Stage.Looking; mine = ++turn; at = server; }
            Run(delegate
            {
                Action asked = delegate { if (turn != mine) throw new StoppedException(); }; Comparing made = null; bool lost = false;
                try { made = Comparing.Of(folder, at.Folder, delegate(int n) { asked(); files = n; }, new Dictionary<string, bool>(), asked); } catch (StoppedException) { return; } catch (IOException) { lost = true; } catch (UnauthorizedAccessException) { lost = true; } catch (System.Runtime.InteropServices.COMException) { lost = true; }
                bool its = lost && Copying.IsGone(at.Root); lock (gate) { if (turn != mine) return; two = made; serverGone = its; gone = lost; stage = lost ? Stage.Stopped : Stage.Ready; }
            });
        }

        /// <summary>How the two stand, or null while they are compared.</summary>
        public Pair Pair { get { long room = ServerFree; lock (gate) { if (two == null) return null; Pair p = two.Now; p.Fits = p.UpSize == 0 || Copying.Fits(two.UpTo, room, p.UpSize); return p; } } }

        /// <summary>One of the two ways is worked on from now on.</summary>
        public void Aim(Way which)
        {
            Comparing it; lock (gate) { if (two == null || stage == Stage.Copying) return; it = two; way = which; plan = ToHandheld(which) ? two.Down : two.Up; shelf = ToHandheld(which) ? two.DownTo : two.UpTo; ticked.Clear(); noRoom = gone = false; stage = Stage.Ready; free = long.MaxValue; turn++; }
            Shelf to = ToHandheld(which) ? it.DownTo : it.UpTo; long room = beside.Ask("room of " + to.Root, () => to.Place.Free(to.Root), long.MaxValue, true); lock (gate) if (two == it && way == which && stage == Stage.Ready) free = room;
        }
        public void TickAll() { lock (gate) if (stage == Stage.Ready && plan != null) foreach (Move one in plan.Go) ticked.Add(one.Console); }

        // ---- what is chosen ----

        /// <summary>Begins anew: which way, with which handheld, from which folders, and on a handheld to which one. Without folders nothing is looked through.</summary>
        public void Begin(Way which, Device with, IEnumerable<string> from = null, string to = null)
        {
            Stop(true);
            lock (gate) { comparing = compares = false; compared = 0; two = null; way = which; handheld = with; sources = from == null ? new List<string>() : from.ToList(); folder = to == null ? null : FromServer.GamesFolderOf(to); sorting = null; plan = null; shelf = null; ticked.Clear(); files = 0; noRoom = gone = false; free = freeFrom = long.MaxValue; stage = Stage.Idle; }
            if (which == Way.ServerToHandheld) Count(); if (from != null || to != null) Look();
        }

        void Count()
        {
            Server at; lock (gate) { at = server; onServer = -1; } if (at == null) return;
            Thread one = new Thread(delegate() { int n = -1; try { n = FromServer.Count(at.Folder); } catch (IOException) { } catch (UnauthorizedAccessException) { } lock (gate) if (server == at) onServer = n; }) { IsBackground = true, Name = "counts" }; one.Start();
        }

        /// <summary>Looks through these folders as well. Returns why one was not taken, or null.</summary>
        public string Add(IEnumerable<string> chosen)
        {
            string why = null; List<string> all; string root; lock (gate) { all = sources; root = server == null || ToHandheld(way) ? null : server.Root; }
            foreach (string one in chosen) { string not = Refuses(one); if (not == null) all = Sorting.With(all, one, root, out not); why = why ?? not; }
            lock (gate) { if (all.SequenceEqual(sources)) return why; sources = all; sorting = null; }
            Look(); return why;
        }

        /// <summary>The console of one folder's files. The plan is made anew by Look.</summary>
        public void Answer(string of, string console) { lock (gate) if (sorting != null) sorting.Answer(of, console); }

        public void Tick(string console) { lock (gate) if (stage == Stage.Ready && ToHandheld(way) && !ticked.Remove(console)) ticked.Add(console); }

        /// <summary>Looks through what is chosen, where that was not done, and makes the plan.</summary>
        public void Look()
        {
            Stop(true);
            int mine; List<string> roots; Sorting had; Server at; Way which; string on, its0; bool own; Dictionary<string, bool> known;
            lock (gate) { mine = ++turn; stage = Stage.Looking; roots = sources; had = sorting; at = To(way); own = at != null && at == place; its0 = server == null ? null : server.Root; which = way; on = folder; files = had == null ? 0 : had.Files; noRoom = gone = false; known = shelf == null ? null : shelf.Compared; compares = had != null && which != Way.ServerToHandheld; compared = 0; }
            Run(delegate
            {
                Action<int> step = delegate(int n) { if (turn != mine) throw new StoppedException(); files = n; }; Sorting now = had; Shelf to = null; Plan made = null; bool may = false; List<string> one = new List<string>(); long room = long.MaxValue, there = long.MaxValue; bool lost = false; string ground = at == null ? null : at.Root;
                try
                {
                    to = ToHandheld(which) ? Shelf.OfHandheld(on) : Shelf.OfServer(at.Folder, own); if (own) ground = to.Ground; if (known != null) to.Compared = known; to.Go = delegate { if (turn != mine) throw new StoppedException(); };
                    if (which == Way.ServerToHandheld) made = FromServer.Plan(at.Folder, to, step); else
                    {
                        // The server's own games folder inside a source is passed over, wherever the games go. A chosen folder needs none of that: a source that holds it is refused.
                        now = now ?? Sorting.Look(roots, own ? its0 : at.Root, step);
                        // Every file was looked at: from here on the games are compared with those that are there, and the page says so.
                        lock (gate) { if (turn != mine) throw new StoppedException(); compares = true; }
                        made = now.Plan(to, delegate(int n) { if (turn != mine) throw new StoppedException(); compared = n; });
                    }
                    if (which == Way.PcToServer) Sorting.Homes(made, roots);
                    if (which == Way.PcToServer) { may = Moving.May(roots, ground) && !made.Go.Any(m => m.Pieces.Any(p => PcSetup.InOneDrive(p.From))); if (may) one = roots.Where(r => Moving.OneDrive0(r, ground)).ToList(); }
                    room = to.Place.Free(own ? to.Ground : to.Root); if (which == Way.HandheldToServer) there = Places.Of(roots[0]).Free(roots[0]);
                }
                catch (StoppedException) { return; }
                catch (IOException) { lost = true; }
                catch (UnauthorizedAccessException) { lost = true; }
                catch (System.Runtime.InteropServices.COMException) { lost = true; }
                bool its = lost && at != null && Copying.IsGone(ground);
                lock (gate) { if (turn != mine) return; compares = false; serverGone = its; mayMove = may; onOne = one; moves = false; sorting = now; shelf = to; plan = made ?? new Plan(); free = room; freeFrom = there; gone = lost; stage = lost ? Stage.Stopped : Stage.Ready; }
            });
        }

        void Run(ThreadStart body) { Thread one = new Thread(body) { IsBackground = true, Name = "at work" }; one.SetApartmentState(ApartmentState.STA); lock (gate) work = one; one.Start(); }

        List<Move> Chosen() { return plan == null ? new List<Move>() : ToHandheld(way) ? plan.Go.Where(m => ticked.Contains(m.Console)).ToList() : plan.Go; }

        // ---- copying ----

        /// <summary>Copies what goes. With move, each original goes once its copy was compared.</summary>
        public bool Copy(bool move = false)
        {
            Copying run; int mine;
            lock (gate)
            {
                View now = Read(long.MaxValue); if (!(move ? now.CanMove : now.CanCopy)) return false; moves = move;
                // Console by console, as they stand on the page.
                List<string> order = Order(Chosen()); mine = ++turn;
                copying = run = new Copying(Chosen().OrderBy(m => order.IndexOf(m.Console)).ToList(), shelf) { From = way == Way.ServerToHandheld ? new List<string> { server.Root }  : sources.ToList(), Moves = move }; stage = Stage.Copying; noRoom = gone = false;
            }
            Run(delegate
            {
                End end = run.Run(); long room = long.MaxValue; bool there = true;
                try { room = shelf.Place.Free(shelf.Own ? shelf.Ground : shelf.Root); } catch (IOException) { there = false; }
                Server at; lock (gate) at = To(way); bool its = end == End.Gone && at != null && Copying.IsGone(shelf.Own ? shelf.Ground : at.Root);
                lock (gate)
                {
                    serverGone = its; if (copying == run) copying = null; if (turn != mine) return;
                    if (there) free = room;
                    noRoom = end == End.NoRoom; gone = end == End.Gone; stage = end == End.Done ? Stage.Done : Stage.Stopped;
                }
            });
            return true;
        }

        /// <summary>Ends the copying: whole games stay, the one on its way is dropped. With forget, nothing that runs has a say any more.</summary>
        public void Stop(bool forget = false)
        {
            Thread one = null; lock (gate) { if (copying != null) { copying.Stop(); one = work; } if (forget) turn++; }
            if (forget && one != null && one != Thread.CurrentThread) one.Join(15000);
        }

        // ---- for the window ----

        static List<string> Order(IEnumerable<Move> go) { return go.GroupBy(m => m.Console).OrderByDescending(g => g.Count()).ThenBy(g => Consoles.Label(g.Key), StringComparer.OrdinalIgnoreCase).Select(g => g.Key).ToList(); }

        public View View { get { bool own; lock (gate) own = way == Way.PcToServer && place != null; long room = own ? TargetFree : ServerFree; lock (gate) return Read(room); } }

        View Read(long serverFree)
        {
            View v = new View { Stage = stage, Way = way, Sources = way == Way.ServerToHandheld ? new List<string>() : sources.ToList(), Handheld = handheld, Files = files, Compares = stage == Stage.Looking && compares, Compared = compared, ToFolder = way == Way.PcToServer && place != null, Free = ToHandheld(way) || plan != null ? free : serverFree, NoRoom = noRoom, Gone = gone, ServerGone = gone && serverGone, FreeFrom = freeFrom, OnServer = onServer };
            if (plan == null || stage == Stage.Looking) return v;
            // What arrived earlier, before the page with both ways came back, is no part of this run.
            if (way == Way.PcToServer && plan.Go.Count == 0 && plan.Have + plan.Twice == 0 && server != null) v.Nothing = Sorting.Nothing(sources, server.Root);
            List<Move> go = Chosen(); v.Games = go.Count; v.Size = go.Sum(m => m.Size); v.Arrived = go.Count(m => m.Arrived); v.Failed = go.Count(m => m.Failed != null); v.Moves = moves; v.MayMove = mayMove; v.Kept = go.Count(m => m.Kept != null); v.All = plan.Go.Count; v.Have = plan.Have + plan.Twice; v.ToCheck = plan.NeedLook + v.Failed + v.Kept; v.Asked = plan.Asks.Count(a => a.Answer == null); v.Out = plan.Stays.Sum(s => Math.Max(1, s.Files.Count)) + v.Failed + v.Kept;
            foreach (string id in Order(plan.Go)) { List<Move> its = plan.Go.Where(m => m.Console == id).ToList(); v.Tiles.Add(new Tile { Id = id, Count = its.Count, Done = its.Count(m => m.Arrived), Size = its.Sum(m => m.Size), Ticked = ticked.Contains(id) }); }
            if (way == Way.PcToServer) foreach (string id in Order(plan.Go)) foreach (IGrouping<string, Move> at in plan.Go.Where(m => m.Console == id).GroupBy(m => m.Home ?? "", StringComparer.OrdinalIgnoreCase).OrderByDescending(g => g.Count()).ThenBy(g => g.Key, StringComparer.OrdinalIgnoreCase)) v.Lots.Add(new Lot { Console = id, Folder = at.Key, Count = at.Count(), Done = at.Count(m => m.Arrived) });
            Copying run = copying; Move now = run == null ? null : run.Now; if (now != null && !now.Arrived) { v.Now = now.Title; v.Part = run.Part; }
            if (stage == Stage.Ready || stage == Stage.Stopped)
            {
                long left = go.Where(m => !m.Arrived && m.Failed == null).Sum(m => m.Size);
                v.NoRoom = left > 0 && !Copying.Fits(shelf, free, left);
                v.CanCopy = !v.NoRoom && !gone && go.Any(m => !m.Arrived && m.Failed == null);
                // On one and the same drive each original makes room for the next game.
                List<Move> rest = go.Where(m => !m.Arrived && m.Failed == null).ToList(); Func<Move, bool> same = m => onOne.Any(f => m.Pieces[0].From.StartsWith(f.TrimEnd('\\') + "\\", StringComparison.OrdinalIgnoreCase));
                v.CanMove = mayMove && !gone && rest.Count > 0 && Copying.Fits(shelf, free, rest.Where(m => !same(m)).Sum(m => m.Size) + rest.Where(same).Select(m => m.Size).DefaultIfEmpty(0).Max()); if (moves && v.CanMove) v.NoRoom = false;
            }
            return v;
        }

        /// <summary>The folders whose console is asked for.</summary>
        public List<Ask> Asks { get { lock (gate) return plan == null ? new List<Ask>() : plan.Asks.Where(a => a.Answer == null).ToList(); } }
        /// <summary>What stays, with its reason, and what could not be copied.</summary>
        public List<Stay> Stays { get { lock (gate) return plan == null ? new List<Stay>() : plan.Stays.Concat(plan.Go.Where(m => m.Failed != null || m.Kept != null).Select(m => new Stay { Name = Path.GetFileName(m.To), Reason = m.Failed ?? m.Kept, Paths = way == Way.PcToServer ? m.Pieces.Select(p => p.From).ToList() : new List<string>() })).ToList(); } }

        public void Dispose() { closed = true; Stop(true); if (watcher != null) watcher.Join(5000); if (cable != null) cable.Dispose(); }
    }
}
