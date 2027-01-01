// What passes between the handheld and this program, and nothing else does.
//
// The handheld connects to one fixed port of this PC; this program never connects to anything. On that one connection the
// handheld asks and this program answers. A message is its length (four bytes, the highest first) and that many bytes of
// JSON. A file is its bytes, as many as was said, and after them the SHA-256 of what was read, 32 bytes.
//
//   hello  the handheld's name, whether it has room, its free room in bytes ("free", which may be left out), and two lists of games: "up", those it has and the server lacks, and
//          "down", those the server has and it lacks; how many are on both ("both") and the names of games of several files that stay ("left"), which may both be missing; for each its console, its name and its size, and for a game the server keeps as a folder each of its files.
//          Answer: ready, busy (another handheld is on) or other (another form of this talk).
//   ask    how it stands, with "room" and "free" as they are by now. Until Start is pressed: ready. After it: go, with the run's key and what is to move. One run goes one way: the other list is empty.
//   send   one game for this PC: go, then the game, then whether it was kept.
//   fetch  one file of a game for the handheld: go, then the file.
//   got    a game for the handheld has arrived whole there, or was left.
//   still  the handheld is at work on what it has: the connection stays.
//   end    the handheld has been through what was to move.
//
// Which way games go, and to a handheld which consoles, is chosen in this program's window.
//
// Before Start only hello and ask are answered, and nothing on this PC is read for the handheld or written. Start is for the
// handheld the window names and for one run: every message after it carries the key made for that run. A file is only ever one
// of the lists; where it lies is worked out here, never taken from the handheld.
using System;
using System.Collections;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Net;
using System.Net.Sockets;
using System.Runtime.InteropServices;
using System.Security.Cryptography;
using System.Text;
using System.Threading;
using System.Web.Script.Serialization;

namespace PixelRelayHelper
{
    public enum Stand { Waiting, Ready, Moving, Done, Stopped }

    /// <summary>One file of a game: its place below the game's own folder, or null for a game that is one file.</summary>
    public sealed class Part { public string Path; public long Bytes; }

    /// <summary>One game of the two lists.</summary>
    public sealed class Game
    {
        public string Console, Name;
        public List<Part> Parts = new List<Part>();
        public bool Folder;
        public long Bytes;
        /// <summary>It cannot be moved as it was announced: a name that cannot be used here.</summary>
        public bool Unusable;
        public bool Arrived, Left;
        /// <summary>Why it was not copied, in the words of the talk, or null.</summary>
        public string Why;
    }

    /// <summary>How it all stands, for the window: one picture of one moment.</summary>
    public sealed class Picture
    {
        public Stand Stand;
        public string Handheld, Folder;
        /// <summary>The free room on the handheld, or -1 when it did not say.</summary>
        public long Free = -1;
        public bool Connected;
        /// <summary>Whether games go to the server; else they go to the handheld.</summary>
        public bool ToServer;
        /// <summary>The games of this way, to a handheld those of the ticked consoles; how much that is; how many have arrived; and all games of this way.</summary>
        public int Total, Arrived, All; public long Bytes;
        /// <summary>The side that has no room for that: the handheld's name, or "this PC"; or null.</summary>
        public string NoRoom;
        public bool CanStart;
        /// <summary>The last run was stopped early, and this handheld is back: Start moves what is left.</summary>
        public bool Again;
        public int AgainArrived, AgainTotal;
        /// <summary>The last run went to its end, and some of its games were not copied: nobody stopped it.</summary>
        public bool Through;
        /// <summary>The game that is on its way, and how much of it has come, from 0 to 1.</summary>
        public string Now; public double Part;
        /// <summary>For each console of this way, by its id: how many games there are, how many have arrived, and whether it is ticked. Only when asked for.</summary>
        public Dictionary<string, int[]> Consoles;
    }

    /// <summary>The talk went wrong: this handheld is let go.</summary>
    public sealed class TalkException : IOException { public TalkException(string why) : base(why) { } }

    public sealed class Helper : IDisposable
    {
        /// <summary>The port the app tries on the server's PC.</summary>
        public const int Port = 28792;
        public const int Form = 1;
        const int LongestHello = 32 * 1024 * 1024, LongestMessage = 64 * 1024;
        const int MostGames = 60000, MostParts = 5000, MostAtOnce = 8;
        /// <summary>Room that is left whatever is moved: on this PC, where the server runs, and on the handheld.</summary>
        public const long Spare = 1L << 30, SpareThere = 1L << 28;

        /// <summary>How long a handheld may be silent, in milliseconds.</summary>
        public int Silence = 30000, SilenceBeforeHello = 5000;
        /// <summary>After how many seconds a handheld that answers nothing at all is taken to be gone.</summary>
        public int Away = 15;
        /// <summary>For tests: the line to the handheld that is on.</summary>
        internal Socket Line { get { lock (gate) return on == null ? null : on.Client; } }
        /// <summary>For tests: the free room on this PC in place of Windows' answer.</summary>
        public Func<string, long> Free = Files.Free;

        readonly object gate = new object(); readonly Beside beside = new Beside();
        TcpListener listener;
        volatile bool closed;
        int atOnce;

        // What the window shows and sets, all of it under the gate.
        GamesFolder folder;
        bool toServer = true; readonly HashSet<string> ticked = new HashSet<string>();
        string name, ticksOf;
        TcpClient on;
        List<Game> up = new List<Game>(), down = new List<Game>();
        // How many games are on both, which an earlier app does not say, and what it leaves out.
        int? both; List<string> leaves = new List<string>(); Pair pair; string pairOf;
        bool roomThere = true; long freeThere = -1;
        Stand stand = Stand.Waiting;
        // The game on its way. Only looked at, so it needs no gate.
        volatile Game now; long nowBytes;
        /// <summary>Start was pressed, and the run has not ended.</summary>
        bool started;
        bool stop;
        string key;
        // What the run before this one came to, when it was stopped early, and whose it was.
        string stoppedOf; bool stoppedToServer, through; Picture stopped;

        /// <summary>The games a run went through and did not copy, each with its reason. They are kept while the handheld calls again, and until the next run is through.</summary>
        readonly Dictionary<string, string> failed = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase); string failedOf;
        static string Key0(bool up, Game game) { return (up ? "up/" : "down/") + game.Console + "/" + game.Name; }
        /// <summary>The words are those a copy by cable has.</summary>
        static string Reason(string why) { return why == "there" ? "Name used by another game" : why == "room" ? "Not enough storage" : why == "name" ? "Name not allowed in Windows" : why == "read" ? "Read error" : "Copy error"; }

        // ---- the window's side ----

        public GamesFolder Folder
        {
            get { lock (gate) return folder; }
            set { lock (gate) if (!started) { if (folder == null || value == null || folder.Root != value.Root) failed.Clear(); folder = value; } }
        }

        /// <summary>Which way games go. What was ticked before, and what a run before came to, is forgotten.</summary>
        public void Take(bool upward) { lock (gate) { if (started) return; ticked.Clear(); toServer = upward; stoppedOf = null; through = false; if (stand == Stand.Done || stand == Stand.Stopped) stand = on == null ? Stand.Waiting : stand; } }

        /// <summary>To a handheld: a console is taken along, or no longer.</summary>
        public void Tick(string console) { lock (gate) if (!started && stand == Stand.Ready && !toServer && !ticked.Remove(console)) ticked.Add(console); }

        /// <summary>The console a folder of the server is for, as the window knows it.</summary>
        static string Id(string folder) { Console one = PixelRelayHelper.Consoles.OfFolder(folder ?? ""); return one == null ? (folder ?? "").ToLowerInvariant() : one.Id; }
        List<Game> Chosen() { return toServer ? up : down.FindAll(g => ticked.Contains(Id(g.Console))); }

        /// <summary>Start: the consent, for the handheld the window named and for one run.</summary>
        public bool Start(string handheld)
        {
            Picture now = Look();
            lock (gate)
            {
                if (!now.CanStart || started || on == null || stand != Stand.Ready || name != handheld) return false;
                started = true; stand = Stand.Moving;
                return true;
            }
        }

        /// <summary>Stop: whole games stay, the one on its way is dropped.</summary>
        public void Stop() { TcpClient one; lock (gate) { if (!started) return; stop = true; one = on; } Close(one); }

        /// <summary>The room at the server's folder for whoever only shows it: a drive that does not answer holds up nobody. Before a game is written it is asked for itself.</summary>
        long Room(GamesFolder at) { return beside.Ask("room of " + at.Root, () => Free(at.Root), long.MaxValue); }

        public Picture Look() { return Look(false); }

        public Picture Look(bool consoles)
        {
            Picture p = new Picture(); GamesFolder at; Game going = now;
            if (going != null) { p.Now = going.Name; p.Part = going.Bytes == 0 ? 0 : Math.Min(1, Interlocked.Read(ref nowBytes) / (double)going.Bytes); }
            lock (gate)
            {
                at = folder;
                p.Stand = stand; p.Handheld = name; p.Connected = on != null; p.Free = freeThere; p.Folder = at == null ? null : at.Root; p.ToServer = toServer;
                List<Game> all = toServer ? up : down, chosen = Chosen(); p.All = all.Count; p.Total = chosen.Count; p.Bytes = Bytes(chosen);
                foreach (Game one in chosen) if (one.Arrived) p.Arrived++;
                if (consoles) p.Consoles = Count(all);
                p.Through = through && (stand == Stand.Stopped || stand == Stand.Ready && stoppedOf == name); if (stand != Stand.Ready) return p;
                p.Again = stoppedOf != null && stoppedOf == name && stoppedToServer == toServer; if (p.Again) { p.AgainArrived = stopped.Arrived; p.AgainTotal = stopped.Total; if (consoles) p.Consoles = stopped.Consoles; }
                if (!toServer && p.Total > 0 && (freeThere < 0 ? !roomThere : freeThere - SpareThere < p.Bytes)) p.NoRoom = name;
            }
            if (at != null && p.ToServer && p.Total > 0 && Room(at) - Spare < p.Bytes) p.NoRoom = "this PC";
            p.CanStart = at != null && p.Total > 0 && p.NoRoom == null;
            return p;
        }

        /// <summary>What is missing where, as the app says it, and as it is by now. When the handheld is not there it is the last that was known.</summary>
        public Pair Compare(string handheld)
        {
            GamesFolder at; Pair p = null;
            lock (gate)
            {
                at = folder; bool its = name == handheld && stand != Stand.Waiting;
                if (its)
                {
                    List<Game> goes = up.FindAll(g => !g.Arrived), comes = down.FindAll(g => !g.Arrived); p = new Pair { Up = goes.Count, UpSize = Bytes(goes), Down = comes.Count, DownSize = Bytes(comes), Both = both == null ? (int?)null : both.Value + up.Count - goes.Count + down.Count - comes.Count, Connected = on != null && stand == Stand.Ready };
                    p.Several.AddRange(leaves.Select(n => new Stay { Name = Called(n), Reason = "Several files \u00B7 Use cable" })); p.Out.AddRange(Failed(true, goes)); p.Out.AddRange(Failed(false, comes)); pair = p; pairOf = handheld;
                }
                else if (pairOf == handheld && pair != null) { p = pair; p.Connected = false; }
            }
            if (p != null && at != null) p.Fits = p.UpSize == 0 || Room(at) - Spare >= p.UpSize; return p;
        }

        /// <summary>Those of the missing games that a run could not copy.</summary>
        IEnumerable<Stay> Failed(bool upward, List<Game> missing) { return missing.Where(g => failed.ContainsKey(Key0(upward, g))).Select(g => new Stay { Name = Called(g.Name), Reason = failed[Key0(upward, g)] }).ToList(); }

        public void TickAll() { lock (gate) if (!started && stand == Stand.Ready && !toServer) foreach (Game one in down) ticked.Add(Id(one.Console)); }

        /// <summary>How it stands with one handheld, as the window shows it for every other way as well.</summary>
        public View View(string handheld)
        {
            Picture p = Look(true); View v = new View { Way = p.ToServer ? Way.HandheldToServer : Way.ServerToHandheld, Handheld = new Device { Name = handheld }, Stage = Stage.Stopped }; bool its = p.Handheld == handheld;
            GamesFolder at = Folder; if (at != null) v.Free = Room(at); long there = p.Free < 0 || !its ? long.MaxValue : p.Free; if (p.ToServer) v.FreeFrom = there; else v.Free = there;
            // Until it comes, or comes back, there is nothing to say of its games.
            v.Gone = !its || !p.Connected; if (!its || p.Stand == Stand.Waiting) return v;
            v.Stage = p.Stand == Stand.Moving ? Stage.Copying : p.Stand == Stand.Done || p.Through ? Stage.Done : p.Stand == Stand.Stopped || p.Again ? Stage.Stopped : Stage.Ready; if (v.Stage == Stage.Done) v.Gone = false;
            v.All = p.All; v.Games = p.Again ? p.AgainTotal : p.Total; v.Arrived = p.Again ? p.AgainArrived : p.Arrived; v.Size = p.Bytes; v.Now = p.Now == null ? null : Path.GetFileNameWithoutExtension(p.Now); v.Part = p.Part;
            v.NoRoom = p.NoRoom != null; v.CanCopy = p.Stand == Stand.Ready && p.CanStart;
            foreach (KeyValuePair<string, int[]> one in p.Consoles) v.Tiles.Add(new Tile { Id = one.Key, Count = one.Value[0], Done = one.Value[1], Ticked = one.Value[2] == 1 });
            v.Tiles.Sort((a, b) => a.Count != b.Count ? b.Count - a.Count : string.Compare(PixelRelayHelper.Consoles.Label(a.Id), PixelRelayHelper.Consoles.Label(b.Id), StringComparison.OrdinalIgnoreCase)); return v;
        }

        Dictionary<string, int[]> Count(List<Game> games)
        {
            Dictionary<string, int[]> of = new Dictionary<string, int[]>(), byFolder = new Dictionary<string, int[]>();
            foreach (Game one in games)
            {
                int[] n; string folder = one.Console ?? "";
                if (!byFolder.TryGetValue(folder, out n)) { string id = Id(folder); if (!of.TryGetValue(id, out n)) of[id] = n = new[] { 0, 0, ticked.Contains(id) ? 1 : 0 }; byFolder[folder] = n; }
                n[0]++; if (one.Arrived) n[1]++;
            }
            return of;
        }

        // ---- the handheld's side ----

        /// <summary>Waits for a handheld on this address from now on. Throws when the port is taken.</summary>
        public void Listen(IPAddress address, int port)
        {
            listener = new TcpListener(address, port);
            listener.Server.ExclusiveAddressUse = true;
            listener.Start(MostAtOnce);
            new Thread(Accept) { IsBackground = true, Name = "waits for a handheld" }.Start();
        }

        /// <summary>Begins to wait for handhelds, once. False when another program has the port.</summary>
        public bool TryListen(IPAddress address, int port) { if (listener != null) return true; try { Listen(address, port); return true; } catch (SocketException) { listener = null; return false; } }

        public int ListensAt { get { return ((IPEndPoint)listener.LocalEndpoint).Port; } }

        /// <summary>An address of a home network or of a private network between devices (100.64.0.0/10), or this PC itself. Nobody else is answered.</summary>
        public static bool IsHome(IPAddress address)
        {
            if (IPAddress.IsLoopback(address)) return true;
            if (address.AddressFamily != AddressFamily.InterNetwork) return false;
            byte[] b = address.GetAddressBytes();
            return b[0] == 10 || (b[0] == 172 && b[1] >= 16 && b[1] <= 31) || (b[0] == 192 && b[1] == 168) || (b[0] == 100 && b[1] >= 64 && b[1] <= 127);
        }

        void Accept()
        {
            while (!closed)
            {
                TcpClient client;
                try { client = listener.AcceptTcpClient(); }
                catch (SocketException) { if (closed) return; Thread.Sleep(200); continue; }
                catch (ObjectDisposedException) { return; }
                catch (InvalidOperationException) { return; }
                bool home = false;
                try { home = IsHome(((IPEndPoint)client.Client.RemoteEndPoint).Address); } catch (SocketException) { }
                if (!home) { Close(client); continue; }
                if (Interlocked.Increment(ref atOnce) > MostAtOnce) { Interlocked.Decrement(ref atOnce); Close(client); continue; }
                new Thread(delegate() { try { Serve(client); } finally { Interlocked.Decrement(ref atOnce); } }) { IsBackground = true, Name = "a handheld" }.Start();
            }
        }

        static void Close(TcpClient client) { if (client != null) try { client.Close(); } catch (SocketException) { } }

        /// <summary>
        /// A handheld that left its Wi-Fi says nothing, and a line on which nothing comes looks the same as one that is slow. So Windows asks
        /// by itself whether the other side is there, after two seconds without a word and then every second, and gives up what it sent
        /// after the same time without an answer. One that is there answers by itself however slow or silent it is, and is kept.
        /// </summary>
        internal static void Watch(Socket line, int seconds)
        {
            const int Idle = 2, Apart = 1; int times = Math.Max(3, (seconds - Idle) / Apart);
            try { line.SetSocketOption(SocketOptionLevel.Socket, SocketOptionName.KeepAlive, true); } catch (SocketException) { return; }
            // By their numbers, as this framework has no names for them: 3 the seconds without a word, 17 the seconds apart, 16 how many times, 5 the seconds for what was sent.
            try { line.SetSocketOption(SocketOptionLevel.Tcp, (SocketOptionName)3, Idle); line.SetSocketOption(SocketOptionLevel.Tcp, (SocketOptionName)17, Apart); line.SetSocketOption(SocketOptionLevel.Tcp, (SocketOptionName)16, times); }
            catch (SocketException)
            {
                // A Windows that does not know these takes the first two in the older way, and asks ten times.
                byte[] values = new byte[12]; BitConverter.GetBytes(1u).CopyTo(values, 0); BitConverter.GetBytes((uint)Idle * 1000).CopyTo(values, 4); BitConverter.GetBytes((uint)Apart * 1000).CopyTo(values, 8);
                try { line.IOControl(IOControlCode.KeepAliveValues, values, null); } catch (SocketException) { }
            }
            try { line.SetSocketOption(SocketOptionLevel.Tcp, (SocketOptionName)5, seconds); } catch (SocketException) { }
        }

        void Serve(TcpClient client)
        {
            bool mine = false;
            try
            {
                client.NoDelay = true; client.ReceiveTimeout = SilenceBeforeHello; client.SendTimeout = Silence; Watch(client.Client, Away);
                NetworkStream stream = client.GetStream();
                Dictionary<string, object> hello = Read(stream, LongestHello);
                if (Text(hello, "say") != "hello") return;
                if (Number(hello, "form") != Form) { Say(stream, "state", "other"); return; }
                List<Game> goesUp = Games(hello, "up", false), goesDown = Games(hello, "down", true);
                string called = Called(Text(hello, "name"));
                lock (gate)
                {
                    if (on == null && !closed)
                    {
                        mine = true; on = client; name = called; up = goesUp; down = goesDown; both = hello.ContainsKey("both") ? (int)Math.Max(0, Number(hello, "both")) : (int?)null; leaves = List(hello, "left").OfType<string>().Take(MostGames).ToList(); if (called != ticksOf) ticked.Clear(); ticksOf = called; if (called != failedOf) failed.Clear(); failedOf = called;
                        roomThere = Flag(hello, "room"); freeThere = Room(hello); stand = Stand.Ready; stop = false; key = null;
                    }
                }
                Say(stream, "state", mine ? "ready" : "busy");
                if (!mine) return;
                client.ReceiveTimeout = Silence;
                Talk(stream);
            }
            // Whatever a handheld sends, or stops sending: it is let go, and the window goes on.
            catch (Exception error)
            {
                if (!(error is IOException || error is SocketException || error is ObjectDisposedException || error is InvalidOperationException || error is ArgumentException || error is UnauthorizedAccessException)) throw;
            }
            finally
            {
                Close(client);
                Picture last = mine ? Look(true) : null;
                if (mine)
                {
                    now = null;
                    if (last.Stand == Stand.Moving) Ended(false, last, false);
                    lock (gate)
                    {
                        on = null; key = null;
                        if (stand == Stand.Ready) { stand = Stand.Waiting; name = null; up = new List<Game>(); down = new List<Game>(); }
                    }
                    Awake(false);
                }
            }
        }

        internal static long Bytes(List<Game> games) { long n = 0; foreach (Game one in games) n += one.Bytes; return n; }

        /// <summary>A handheld's name as the window shows it: letters that can be seen, and not many.</summary>
        internal static string Called(string text)
        {
            StringBuilder said = new StringBuilder();
            foreach (char c in text ?? "") if (!char.IsControl(c) && char.GetUnicodeCategory(c) != System.Globalization.UnicodeCategory.Format && said.Length < 48) said.Append(c);
            string name = said.ToString().Trim();
            return name.Length == 0 ? "Handheld" : name;
        }

        internal static List<Game> Games(Dictionary<string, object> hello, string list, bool folders)
        {
            List<Game> games = new List<Game>(); IList all = List(hello, list);
            if (all.Count > MostGames) throw new TalkException("too many games");
            HashSet<string> seen = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
            foreach (object one in all)
            {
                Dictionary<string, object> said = one as Dictionary<string, object>;
                if (said == null) throw new TalkException("not a game");
                Game game = new Game { Console = Text(said, "console"), Name = Text(said, "name") };
                IList parts = List(said, "parts");
                if (parts.Count > (folders ? MostParts : 0)) throw new TalkException("too many files");
                game.Folder = parts.Count > 0;
                if (!game.Folder) game.Parts.Add(new Part { Bytes = Size(said) });
                foreach (object file in parts)
                {
                    Dictionary<string, object> its = file as Dictionary<string, object>;
                    if (its == null) throw new TalkException("not a file");
                    Part part = new Part { Path = Text(its, "path"), Bytes = Size(its) };
                    game.Parts.Add(part);
                    if (!Names.IsPart(part.Path)) game.Unusable = true;
                }
                foreach (Part part in game.Parts) game.Bytes += part.Bytes;
                // Two games of one name have one place between them: the second is left.
                if (!Names.IsFile(game.Name) || !Names.IsConsole(game.Console) || !seen.Add(game.Console + "/" + game.Name)) game.Unusable = true;
                games.Add(game);
            }
            return games;
        }

        void Talk(NetworkStream stream)
        {
            bool runs = false;
            while (true)
            {
                Dictionary<string, object> said = Read(stream, LongestMessage);
                string what = Text(said, "say"); bool begins; string now;
                lock (gate)
                {
                    if (closed || stop) throw new TalkException("stopped");
                    if (what == "ask" && said.ContainsKey("room")) roomThere = Flag(said, "room");
                    if (what == "ask" && Room(said) >= 0) freeThere = Room(said);
                    begins = started && !runs; now = stand == Stand.Done ? "done" : stand == Stand.Stopped ? "stopped" : "ready";
                }
                if (what == "ask" && !runs) { if (begins) { runs = true; Begin(stream); } else Say(stream, "state", now); continue; }
                // Everything else belongs to a run, and carries the key of this one.
                if (!runs || !IsKey(Text(said, "key"))) throw new TalkException("not in a run");
                switch (what)
                {
                    case "still": Say(stream, "ok", true); break;
                    case "send": Take(stream, Pick(up, said)); break;
                    case "fetch": Give(stream, Pick(down, said), said); break;
                    case "got":
                        Game got = Pick(down, said);
                        lock (gate) { if (Flag(said, "ok")) got.Arrived = true; else { got.Left = true; got.Why = got.Why ?? "write"; } }
                        now = null;
                        Say(stream, "ok", true); break;
                    case "end":
                        Picture end = Look(true);
                        Ended(end.Arrived >= end.Total, end, true);
                        runs = false; Awake(false);
                        Say(stream, "state", end.Arrived >= end.Total ? "done" : "stopped"); break;
                    default: throw new TalkException("not a message");
                }
            }
        }

        /// <summary>The run is over, and its key with it. One that went to its end was not stopped, also when not all of its games were copied.</summary>
        void Ended(bool whole, Picture last, bool toItsEnd)
        {
            lock (gate)
            {
                through = toItsEnd && !whole;
                // What the handheld did not even send it could not read.
                if (toItsEnd) foreach (Game one in Chosen()) if (one.Arrived) failed.Remove(Key0(toServer, one)); else failed[Key0(toServer, one)] = Reason(one.Why ?? "read");
                stand = whole ? Stand.Done : Stand.Stopped; key = null; started = false;
                stoppedOf = whole ? null : name; stoppedToServer = toServer; stopped = last;
            }
        }

        bool IsKey(string given)
        {
            string wanted; lock (gate) wanted = key;
            if (wanted == null || given == null || given.Length != wanted.Length) return false;
            int other = 0; for (int i = 0; i < wanted.Length; i++) other |= wanted[i] ^ given[i];
            return other == 0;
        }

        /// <summary>
        /// Start was pressed: what is to move is settled, and the handheld is told, with the key of this run. A game that is here
        /// already with the same size is passed over and counted. One with another size keeps its place, and the game is left.
        /// </summary>
        void Begin(NetworkStream stream)
        {
            byte[] random = new byte[32]; using (RandomNumberGenerator source = RandomNumberGenerator.Create()) source.GetBytes(random);
            string fresh = Hex(random); GamesFolder at; HashSet<Game> chosen;
            lock (gate) { key = fresh; at = folder; chosen = new HashSet<Game>(Chosen()); }
            Awake(true);
            at.DropPartials();
            List<object> goUp = new List<object>(), goDown = new List<object>();
            for (int i = 0; i < up.Count; i++)
            {
                Game game = up[i]; bool arrived = false, left = !chosen.Contains(game) || game.Unusable; string why = game.Unusable ? "name" : null;
                if (!left)
                {
                    string place = PlaceOf(at, game, false);
                    if (place == null || !Files.There(place)) goUp.Add(i);
                    else if (IsAsSaid(place, game)) arrived = true; else { left = true; why = "there"; }
                }
                lock (gate) { game.Arrived = arrived; game.Left = left; game.Why = why; }
            }
            for (int i = 0; i < down.Count; i++)
            {
                Game game = down[i]; bool left = !chosen.Contains(game) || game.Unusable;
                if (!left) { string place = PlaceOf(at, game, false); left = place == null || !IsAsSaid(place, game); }
                if (!left) goDown.Add(i);
                lock (gate) { game.Arrived = false; game.Left = left; game.Why = !left ? null : game.Unusable ? "name" : "read"; }
            }
            Picture now = Look();
            Dictionary<string, object> answer = new Dictionary<string, object>();
            answer["state"] = "go"; answer["key"] = fresh; answer["total"] = now.Total; answer["arrived"] = now.Arrived; answer["up"] = goUp; answer["down"] = goDown;
            Send(stream, answer);
        }

        static string PlaceOf(GamesFolder at, Game game, bool make)
        {
            string console = at.Console(game.Console, make);
            return console == null ? null : Path.Combine(console, game.Name);
        }

        internal static string FileOf(string place, Game game, int file) { return game.Folder ? Path.Combine(place, game.Parts[file].Path.Replace('/', '\\')) : place; }

        /// <summary>Whether every file of a game is at its place, each with the size that was said.</summary>
        internal static bool IsAsSaid(string place, Game game)
        {
            for (int i = 0; i < game.Parts.Count; i++)
            {
                string file = FileOf(place, game, i);
                if (!Files.IsFile(file) || Files.Size(file) != game.Parts[i].Bytes) return false;
            }
            return true;
        }

        /// <summary>A game of the list that still is to move in this run.</summary>
        static Game Pick(List<Game> games, Dictionary<string, object> said)
        {
            long at = Number(said, "game");
            if (at < 0 || at >= games.Count || games[(int)at].Left || games[(int)at].Arrived) throw new TalkException("not a game of this run");
            return games[(int)at];
        }

        // ---- a game for this PC ----

        void Take(NetworkStream stream, Game game)
        {
            GamesFolder at = Folder; string place = null, part = null, why = null;
            try
            {
                place = PlaceOf(at, game, true);
                if (place == null) why = "name";
                else if (Files.There(place)) why = "there";
                else if (Free(at.Root) - Spare < game.Bytes) why = "room";
                else { part = place + Names.Partial; Files.DropPartial(part); }
            }
            catch (IOException) { why = "write"; }
            catch (UnauthorizedAccessException) { why = "write"; }
            if (why == null)
            {
                FileStream to = null;
                try { to = new FileStream(Files.Long(part), FileMode.CreateNew, FileAccess.Write, FileShare.None, 1 << 16); }
                catch (IOException) { why = "write"; }
                catch (UnauthorizedAccessException) { why = "write"; }
                if (to != null)
                {
                    bool whole = false;
                    try { now = game; Interlocked.Exchange(ref nowBytes, 0); Say(stream, "state", "go"); why = Receive(stream, to, game.Bytes); whole = why == null; }
                    finally { try { to.Dispose(); } catch (IOException) { whole = false; why = why ?? "write"; } if (!whole) Files.DropPartial(part); }
                    if (whole)
                    {
                        // Its own name is given last, and only when no file has it.
                        try { Files.Name(part, place); } catch (IOException) { why = Files.There(place) ? "there" : "write"; Files.DropPartial(part); }
                    }
                }
            }
            // The server's folder went away: the run ends, and its games did not fail one by one.
            if (why != null && Copying.IsGone(at.Root)) throw new TalkException("the folder is gone");
            lock (gate) { if (why == null) game.Arrived = true; else { game.Left = true; game.Why = why; } }
            now = null;
            Dictionary<string, object> answer = new Dictionary<string, object>(); answer["ok"] = why == null; if (why != null) answer["why"] = why;
            Send(stream, answer);
        }

        /// <summary>Reads exactly the bytes that were announced, and their sum after them. Returns why they were not kept, or null.</summary>
        string Receive(Stream stream, FileStream to, long bytes)
        {
            string why = null; byte[] block = new byte[1 << 17];
            using (SHA256 sha = new SHA256CryptoServiceProvider())
            {
                for (long left = bytes; left > 0;)
                {
                    int n = stream.Read(block, 0, (int)Math.Min(block.Length, left));
                    if (n <= 0) throw new TalkException("cut off");
                    left -= n; sha.TransformBlock(block, 0, n, null, 0); Interlocked.Add(ref nowBytes, n);
                    // After the disk refused, the rest is read and dropped, so that the answer is heard.
                    if (why == null) try { to.Write(block, 0, n); } catch (IOException error) { why = Refused(error); }
                }
                sha.TransformFinalBlock(block, 0, 0);
                byte[] said = Exactly(stream, 32);
                if (why == null) try { to.Flush(true); } catch (IOException error) { why = Refused(error); }
                return why ?? (Hex(sha.Hash) == Hex(said) ? null : "sum");
            }
        }

        static string Refused(IOException error) { int code = Marshal.GetHRForException(error) & 0xFFFF; return code == 112 || code == 39 ? "room" : "write"; }

        // ---- a game for the handheld ----

        void Give(NetworkStream stream, Game game, Dictionary<string, object> said)
        {
            long file = Number(said, "file");
            if (file < 0 || file >= game.Parts.Count) throw new TalkException("not a file of this game");
            long bytes = game.Parts[(int)file].Bytes; string place = PlaceOf(Folder, game, false); FileStream from = null;
            try
            {
                if (place != null) from = new FileStream(Files.Long(FileOf(place, game, (int)file)), FileMode.Open, FileAccess.Read, FileShare.Read, 1 << 16);
                if (from != null && from.Length != bytes) { from.Dispose(); from = null; }
            }
            catch (IOException) { }
            catch (UnauthorizedAccessException) { }
            if (from == null) { if (Copying.IsGone(Folder.Root)) throw new TalkException("the folder is gone"); lock (gate) game.Why = "read"; Say(stream, "state", "none"); return; }
            using (from)
            using (SHA256 sha = new SHA256CryptoServiceProvider())
            {
                if (now != game) { Interlocked.Exchange(ref nowBytes, 0); now = game; }
                Say(stream, "state", "go");
                byte[] block = new byte[1 << 17];
                for (long left = bytes; left > 0;)
                {
                    int n = from.Read(block, 0, (int)Math.Min(block.Length, left));
                    if (n <= 0) throw new TalkException("the file became shorter");
                    stream.Write(block, 0, n); sha.TransformBlock(block, 0, n, null, 0); left -= n; Interlocked.Add(ref nowBytes, n);
                }
                sha.TransformFinalBlock(block, 0, 0);
                stream.Write(sha.Hash, 0, 32); stream.Flush();
            }
        }

        // ---- messages ----

        static byte[] Exactly(Stream stream, int count)
        {
            // Room is taken only as the bytes come: a length alone takes none.
            MemoryStream all = new MemoryStream(); byte[] block = new byte[1 << 14];
            while (all.Length < count)
            {
                int n = stream.Read(block, 0, (int)Math.Min(block.Length, count - all.Length));
                if (n <= 0) throw new TalkException("cut off");
                all.Write(block, 0, n);
            }
            return all.ToArray();
        }

        static Dictionary<string, object> Read(Stream stream, int longest)
        {
            byte[] head = Exactly(stream, 4);
            long length = ((long)head[0] << 24) | ((long)head[1] << 16) | ((long)head[2] << 8) | head[3];
            if (length < 2 || length > longest) throw new TalkException("a message of that length is not read");
            string text = new UTF8Encoding(false, true).GetString(Exactly(stream, (int)length));
            Dictionary<string, object> said = new JavaScriptSerializer { MaxJsonLength = longest, RecursionLimit = 8 }.DeserializeObject(text) as Dictionary<string, object>;
            if (said == null) throw new TalkException("not a message");
            return said;
        }

        static void Send(Stream stream, Dictionary<string, object> answer)
        {
            byte[] body = new UTF8Encoding(false).GetBytes(new JavaScriptSerializer { MaxJsonLength = int.MaxValue }.Serialize(answer));
            byte[] all = new byte[body.Length + 4];
            all[0] = (byte)(body.Length >> 24); all[1] = (byte)(body.Length >> 16); all[2] = (byte)(body.Length >> 8); all[3] = (byte)body.Length;
            Buffer.BlockCopy(body, 0, all, 4, body.Length);
            stream.Write(all, 0, all.Length); stream.Flush();
        }

        static void Say(Stream stream, string what, object how) { Dictionary<string, object> one = new Dictionary<string, object>(); one[what] = how; Send(stream, one); }

        internal static string Text(Dictionary<string, object> said, string name) { object one; return said.TryGetValue(name, out one) ? one as string : null; }
        static bool Flag(Dictionary<string, object> said, string name) { object one; return said.TryGetValue(name, out one) && one is bool && (bool)one; }
        internal static long Number(Dictionary<string, object> said, string name)
        {
            object one; if (!said.TryGetValue(name, out one)) return -1;
            return one is int ? (int)one : one is long ? (long)one : -1;
        }
        /// <summary>The free room as the handheld says it. It is only shown, so what is no size is as if it was not said.</summary>
        internal static long Room(Dictionary<string, object> said) { long n = Number(said, "free"); return n < 0 || n > 1L << 50 ? -1 : n; }
        static long Size(Dictionary<string, object> said)
        {
            long n = Number(said, "bytes");
            if (n < 0 || n > 1L << 40) throw new TalkException("not a size");
            return n;
        }
        internal static IList List(Dictionary<string, object> said, string name)
        {
            object one; if (!said.TryGetValue(name, out one) || one == null) return new object[0];
            IList list = one as IList; if (list == null) throw new TalkException("not a list"); return list;
        }
        static string Hex(byte[] bytes) { StringBuilder text = new StringBuilder(bytes.Length * 2); foreach (byte b in bytes) text.Append(b.ToString("x2")); return text.ToString(); }

        // ---- the PC stays awake while games move, and no longer ----

        [DllImport("kernel32.dll")] static extern uint SetThreadExecutionState(uint flags);
        static void Awake(bool on) { SetThreadExecutionState(on ? 0x80000001u : 0x80000000u); }

        public void Dispose()
        {
            closed = true;
            if (listener != null) try { listener.Stop(); } catch (SocketException) { }
            TcpClient one; lock (gate) one = on; Close(one);
        }
    }
}
