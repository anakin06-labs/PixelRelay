// Copies the games of a plan. Every file is written under a name for what is not finished, compared with what was read, and
// only then named: a run that is stopped, or a window that is closed, leaves nothing half under a game's name.
using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;

namespace PixelRelayHelper
{
    public enum End { Done, Stopped, NoRoom, Gone }

    public sealed class Copying
    {
        /// <summary>Whether so much fits, with some room left whatever is copied: the server runs on this disk, a handheld on that one.</summary>
        public static bool Fits(Shelf to, long bytes) { return Fits(to, to.Place.Free(to.Root), bytes); }
        public static bool Fits(Shelf to, long free, long bytes) { return free == long.MaxValue || free - (Places.IsHandheld(to.Root) ? 1L << 28 : 1L << 30) >= bytes; }

        readonly List<Move> moves; volatile bool stop;
        volatile Move now; long part;

        /// <summary>Whether a game's original goes once its copy was compared: see Moving.cs.</summary>
        public bool Moves;

        /// <summary>Games for one side, or, where each says its own, for both.</summary>
        public Copying(List<Move> moves, Shelf to) { this.moves = moves; if (to != null) foreach (Move one in moves) one.On = to; }

        /// <summary>The folders of this PC the games come from. When one of them is gone the run ends: its games did not fail one by one.</summary>
        public List<string> From = new List<string>();

        /// <summary>Whether a folder of this PC cannot be reached any more.</summary>
        public static bool IsGone(string folder)
        {
            if (Places.IsHandheld(folder)) return false;
            try { ThisPc.Itself.List(folder); return false; } catch (IOException) { return true; } catch (UnauthorizedAccessException) { return false; }
        }

        /// <summary>The game that is being copied, and how much of it has been, from 0 to 1.</summary>
        public Move Now { get { return now; } }
        public double Part { get { Move at = now; long size = at == null ? 0 : at.Size; return size == 0 ? 0 : Math.Min(1, System.Threading.Interlocked.Read(ref part) / (double)size); } }

        public void Stop() { stop = true; }
        void Go() { if (stop) throw new StoppedException(); }

        [DllImport("kernel32.dll")] static extern uint SetThreadExecutionState(uint flags);

        /// <summary>Copies what has not arrived yet. Games that failed are left with their reason, and the next one goes on.</summary>
        public End Run()
        {
            // The PC stays awake while games are copied, and no longer.
            SetThreadExecutionState(0x80000001u);
            try
            {
                foreach (IGrouping<Shelf, Move> side in moves.Where(m => !m.Arrived && m.Failed == null).GroupBy(m => m.On)) side.Key.DropPartials(side.Select(m => Path.GetDirectoryName(m.To)).Distinct(StringComparer.OrdinalIgnoreCase).ToList());
                foreach (Move one in moves)
                {
                    if (one.Arrived || one.Failed != null) continue;
                    Go(); now = one; System.Threading.Interlocked.Exchange(ref part, 0);
                    try { One(one); one.Arrived = true; }
                    catch (StoppedException) { throw; }
                    catch (GoneException) { throw; }
                    catch (RoomException) { return End.NoRoom; }
                    catch (ReadException) { if (IsGone(one)) return End.Gone; one.Failed = "Read error"; }
                    catch (IOException) { if (IsGone(one)) return End.Gone; one.Failed = one.Failed ?? "Copy error"; }
                    catch (UnauthorizedAccessException) { one.Failed = "Copy error"; }
                    catch (NotSupportedException) { one.Failed = "Copy error"; }
                    catch (COMException) { if (IsGone(one)) return End.Gone; one.Failed = "Copy error"; }
                }
                return End.Done;
            }
            catch (StoppedException) { return End.Stopped; }
            catch (GoneException) { return End.Gone; }
            finally { now = null; SetThreadExecutionState(0x80000000u); }
        }

        // One file that fails is that file's own; a drive or a handheld that is not there any more ends the run.
        bool IsGone(Move one)
        {
            // One that is made with the first game is missing before that: then its storage is what has to be there.
            string root = one.On.Root; if (one.On.Fresh && !IsThere(one.On)) root = root.Substring(0, root.LastIndexOf('\\'));
            try { one.On.Place.List(root); } catch (IOException) { return true; } catch (UnauthorizedAccessException) { }
            return From.Any(IsGone);
        }

        static bool IsThere(Shelf on) { try { return on.Place.There(on.Root); } catch (IOException) { return false; } }

        void One(Move game)
        {
            IPlace place = game.On.Place;
            if (place.There(game.To)) { game.Failed = "Name used by another game"; throw new IOException("there"); }
            if (!Fits(game.On, game.Size)) throw new RoomException();
            string folder = Path.GetDirectoryName(game.To), partial = game.To + Names.Partial, down = game.On.Root;
            if (game.On.Fresh && !place.There(down)) place.MakeFolder(down);
            if (!place.There(folder)) foreach (string name in folder.Substring(down.Length).Split(new[] { '\\' }, StringSplitOptions.RemoveEmptyEntries)) { down = down.TrimEnd('\\') + "\\" + name; if (!place.There(down)) place.MakeFolder(down); }
            place.DropPartial(partial); Moving.Held held = Moves ? new Moving.Held(game) : null;
            try
            {
                if (!game.Folder) Whole(game.Pieces[0], place, partial, 0);
                else
                {
                    place.MakeFolder(partial); HashSet<string> made = new HashSet<string>(StringComparer.OrdinalIgnoreCase); long before = 0;
                    foreach (Piece piece in game.Pieces)
                    {
                        string at = Path.Combine(partial, piece.Below), below = Path.GetDirectoryName(at), next = partial;
                        foreach (string name in below.Substring(partial.Length).Split(new[] { '\\' }, StringSplitOptions.RemoveEmptyEntries)) { next += "\\" + name; if (made.Add(next)) place.MakeFolder(next); }
                        Whole(piece, place, at, before); before += piece.Size;
                    }
                }
                Go();
                place.Name(partial, game.To); if (Moves) game.Kept = Moving.Away(game, held, From);
            }
            catch { try { place.DropPartial(partial); } catch (IOException) { } throw; }
            finally { if (held != null) held.Dispose(); }
        }

        /// <summary>Copies one file and compares: what lies there now is read again, and has to be what was read.</summary>
        void Whole(Piece piece, IPlace place, string at, long before)
        {
            IPlace from = Places.Of(piece.From);
            byte[] read = place.Take(from, piece.From, at, delegate(long done) { Go(); System.Threading.Interlocked.Exchange(ref part, before + done); });
            System.Threading.Interlocked.Exchange(ref part, before + piece.Size); if (Moves) Moving.Step("written");
            // It has to be as long as it was when the games were looked at, and the same to the last byte as what was read.
            if (place.Size(at) != piece.Size) throw new ReadException(null);
            if (read == null) try { read = Places.Sum(from, piece.From, Go); } catch (IOException error) { throw new ReadException(error); }
            if (!read.SequenceEqual(Moves ? Moving.OnDrive(at, Go) : Places.Sum(place, at, Go))) throw new IOException("not the same"); if (Moves) { Moving.Step("compared"); Moving.Step("copied"); }
        }
    }
}
