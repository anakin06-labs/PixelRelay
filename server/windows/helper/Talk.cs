// What passes between the handheld and this program, and nothing else does.
//
// The handheld connects to one fixed port of this PC; this program never connects to anything. On that one connection the
// handheld asks and this program answers. A message is its length (four bytes, the highest first) and that many bytes of
// JSON. A file is its bytes, as many as was said, and after them the SHA-256 of what was read, 32 bytes.
//
//   hello  the handheld's name, whether it has room, its free room in bytes ("free", which may be left out), and the two lists of games: for each its console, its name and its
//          size, and for a game the server keeps as a folder each of its files.
//          Answer: ready, busy (another handheld is on) or other (another form of this talk).
//   ask    how it stands, with "room" and "free" as they are by now. Until Start is pressed: ready. After it: go, with the run's key and what is to move each way.
//   send   one game for this PC: go, then the game, then whether it was kept.
//   fetch  one file of a game for the handheld: go, then the file.
//   got    a game for the handheld has arrived whole there, or was left.
//   still  the handheld is at work on what it has: the connection stays.
//   end    the handheld has been through both lists.
//
// Before Start only hello and ask are answered, and nothing on this PC is read for the handheld or written. Start is for the
// handheld the window names and for one run: every message after it carries the key made for that run. A file is only ever one
// of the lists; where it lies is worked out here, never taken from the handheld.
using System;
using System.Collections;
using System.Collections.Generic;
using System.IO;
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
    }

    /// <summary>How it all stands, for the window: one picture of one moment.</summary>
    public sealed class Picture
    {
        public Stand Stand;
        public string Handheld, Folder;
        /// <summary>The free room on the handheld, or -1 when it did not say.</summary>
        public long Free = -1;
        /// <summary>How it is connected, as the window says it.</summary>
        public string By = "Wi-Fi";
        /// <summary>The server's folder is not there any more.</summary>
        public bool ServerGone;
        public bool Connected;
        public int UpGames, DownGames, Arrived, Total;
        public long UpBytes, DownBytes;
        /// <summary>Which directions are ticked.</summary>
        public bool Up, Down;
        /// <summary>The side that has no room for what is ticked, as the window names it, or null.</summary>
        public string NoRoom;
        public bool CanStart;
        /// <summary>The last run was stopped early, and this handheld is back: Start moves what is left.</summary>
        public bool Again;
        public int AgainArrived, AgainTotal;
        /// <summary>The game that is on its way, and how much of it has come, from 0 to 1.</summary>
        public string Now; public double Part;
        /// <summary>For each console, how many games of the ticked directions there are and how many have arrived. Only when asked for.</summary>
        public Dictionary<string, int[]> Consoles;
    }

    /// <summary>A handheld whose PixelRelay has said what is to go each way: over Wi-Fi, or by a file on it that is read by cable.</summary>
    public interface ITalk
    {
        Picture Look(bool consoles);
        void Tick(bool upward, bool ticked);
        /// <summary>The consent, for the handheld the window names and for one run.</summary>
        bool Start(string handheld);
        void Stop();
    }

    /// <summary>The talk went wrong: this handheld is let go.</summary>
    public sealed class TalkException : IOException { public TalkException(string why) : base(why) { } }

    public sealed class Helper : ITalk, IDisposable
    {
        /// <summary>The port the app tries on the server's PC.</summary>
        public const int Port = 28792;
        public const int Form = 1;
        const int LongestHello = 32 * 1024 * 1024, LongestMessage = 64 * 1024;
        const int MostGames = 60000, MostParts = 5000, MostAtOnce = 8;
        /// <summary>Room that is left on the disk whatever is moved.</summary>
        public const long Spare = 64L * 1024 * 1024;

        /// <summary>How long a handheld may be silent, in milliseconds.</summary>
        public int Silence = 30000, SilenceBeforeHello = 5000;
        /// <summary>For tests: the free room on this PC in place of Windows' answer.</summary>
        public Func<string, long> Free = Files.Free;

        readonly object gate = new object();
        TcpListener listener;
        volatile bool closed;
        int atOnce;

        // What the window shows and sets, all of it under the gate.
        GamesFolder folder;
        bool wantUp = true, wantDown = true;
        string name;
        TcpClient on;
        List<Game> up = new List<Game>(), down = new List<Game>();
        long upBytes, downBytes;
        bool roomThere = true; long freeThere = -1;
        Stand stand = Stand.Waiting;
        // The game on its way. Only looked at, so it needs no gate.
        volatile Game now; long nowBytes;
        /// <summary>Start was pressed, and the run has not ended.</summary>
        bool started;
        bool stop;
        string key;
        // What the run before this one came to, when it was stopped early, and whose it was.
        string stoppedOf; int stoppedArrived, stoppedTotal;

        // ---- the window's side ----

        public GamesFolder Folder
        {
            get { lock (gate) return folder; }
            set { lock (gate) if (!started) folder = value; }
        }

        public void Tick(bool upward, bool ticked) { lock (gate) if (!started && stand == Stand.Ready) { if (upward) wantUp = ticked; else wantDown = ticked; } }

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

        public Picture Look() { return Look(false); }

        public Picture Look(bool consoles)
        {
            Picture p = new Picture(); GamesFolder at; Game going = now;
            if (going != null) { p.Now = going.Name; p.Part = going.Bytes == 0 ? 0 : Math.Min(1, Interlocked.Read(ref nowBytes) / (double)going.Bytes); }
            lock (gate)
            {
                at = folder;
                p.Stand = stand; p.Handheld = name; p.Connected = on != null; p.Free = freeThere; p.Folder = at == null ? null : at.Root;
                p.UpGames = up.Count; p.DownGames = down.Count; p.UpBytes = upBytes; p.DownBytes = downBytes;
                p.Up = wantUp && up.Count > 0; p.Down = wantDown && down.Count > 0;
                p.Total = (p.Up ? up.Count : 0) + (p.Down ? down.Count : 0);
                foreach (Game one in up) if (one.Arrived) p.Arrived++;
                foreach (Game one in down) if (one.Arrived) p.Arrived++;
                if (consoles) { p.Consoles = new Dictionary<string, int[]>(); if (p.Up) Count(p.Consoles, up); if (p.Down) Count(p.Consoles, down); }
                if (stand != Stand.Ready) return p;
                p.Again = stoppedOf != null && stoppedOf == name; p.AgainArrived = stoppedArrived; p.AgainTotal = stoppedTotal;
                if (p.Down && !roomThere) p.NoRoom = name;
            }
            if (at != null && p.Up && Free(at.Root) - Spare < p.UpBytes) p.NoRoom = "this PC";
            p.CanStart = at != null && p.Total > 0 && p.NoRoom == null;
            return p;
        }

        internal static void Count(Dictionary<string, int[]> of, List<Game> games)
        {
            foreach (Game one in games)
            {
                int[] n; string console = one.Console ?? "";
                if (!of.TryGetValue(console, out n)) of[console] = n = new int[2];
                n[0]++; if (one.Arrived) n[1]++;
            }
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

        void Serve(TcpClient client)
        {
            bool mine = false;
            try
            {
                client.NoDelay = true; client.ReceiveTimeout = SilenceBeforeHello; client.SendTimeout = Silence;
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
                        mine = true; on = client; name = called; up = goesUp; down = goesDown; upBytes = Bytes(up); downBytes = Bytes(down);
                        roomThere = Flag(hello, "room"); freeThere = Room(hello); wantUp = wantDown = true; stand = Stand.Ready; stop = false; key = null;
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
                Picture last = mine ? Look() : null;
                if (mine)
                {
                    now = null;
                    if (last.Stand == Stand.Moving) Ended(false, last);
                    lock (gate)
                    {
                        on = null; key = null;
                        if (stand == Stand.Ready) { stand = Stand.Waiting; name = null; up = new List<Game>(); down = new List<Game>(); upBytes = downBytes = 0; }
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
                        lock (gate) { if (Flag(said, "ok")) got.Arrived = true; else got.Left = true; }
                        now = null;
                        Say(stream, "ok", true); break;
                    case "end":
                        Picture end = Look();
                        Ended(end.Arrived >= end.Total, end);
                        runs = false; Awake(false);
                        Say(stream, "state", end.Arrived >= end.Total ? "done" : "stopped"); break;
                    default: throw new TalkException("not a message");
                }
            }
        }

        /// <summary>The run is over, and its key with it.</summary>
        void Ended(bool whole, Picture last)
        {
            lock (gate)
            {
                stand = whole ? Stand.Done : Stand.Stopped; key = null; started = false;
                stoppedOf = whole ? null : name; stoppedArrived = last.Arrived; stoppedTotal = last.Total;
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
            string fresh = Hex(random); GamesFolder at; bool upward, downward;
            lock (gate) { key = fresh; at = folder; upward = wantUp; downward = wantDown; }
            Awake(true);
            at.DropPartials();
            List<object> goUp = new List<object>(), goDown = new List<object>();
            for (int i = 0; i < up.Count; i++)
            {
                Game game = up[i]; bool arrived = false, left = !upward || game.Unusable;
                if (!left)
                {
                    string place = PlaceOf(at, game, false);
                    if (place == null || !Files.There(place)) goUp.Add(i);
                    else if (IsAsSaid(place, game)) arrived = true; else left = true;
                }
                lock (gate) { game.Arrived = arrived; game.Left = left; }
            }
            for (int i = 0; i < down.Count; i++)
            {
                Game game = down[i]; bool left = !downward || game.Unusable;
                if (!left) { string place = PlaceOf(at, game, false); left = place == null || !IsAsSaid(place, game); }
                if (!left) goDown.Add(i);
                lock (gate) game.Left = left;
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
            lock (gate) { if (why == null) game.Arrived = true; else game.Left = true; }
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
            if (from == null) { Say(stream, "state", "none"); return; }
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
