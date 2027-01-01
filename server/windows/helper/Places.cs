// Where files are: on this PC, or on a handheld that is connected by cable. Sorting and copying know nothing but this.
using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Security.Cryptography;

namespace PixelRelayHelper
{
    public sealed class Entry { public string Path, Name; public bool Folder; public long Size; }

    /// <summary>The place itself is gone: its cable was pulled, its drive was taken out.</summary>
    public sealed class GoneException : IOException { public GoneException() : base("gone") { } }
    /// <summary>The player pressed Stop, or closed the window.</summary>
    public sealed class StoppedException : Exception { }
    /// <summary>The place has no room left.</summary>
    public sealed class RoomException : IOException { public RoomException() : base("no room") { } }
    /// <summary>The file a game is made from could not be read.</summary>
    public sealed class ReadException : IOException { public ReadException(Exception why) : base("not read", why) { } }

    public interface IPlace
    {
        /// <summary>What is in a folder. Throws when it cannot be read.</summary>
        List<Entry> List(string folder);
        bool There(string path);
        /// <summary>How long a file is, asked of the place itself. Throws when it is not there.</summary>
        long Size(string file);
        /// <summary>Opens a file to be read. A place that cannot go to a far part of it throws NotSupportedException there.</summary>
        Stream Read(string file);
        /// <summary>Opens a file to be read once, from its start to its end.</summary>
        Stream Whole(string file);
        /// <summary>Writes a file of another place here, under a name for what is not finished. The step is told the bytes so far, and throws to stop it.
        /// Returns the SHA-256 of what was read, or null where that is not known.</summary>
        byte[] Take(IPlace from, string file, string partial, Action<long> step);
        /// <summary>Makes one folder in one that is there. Where that is gone it fails: nothing is built up anew in the place of what went away.</summary>
        void MakeFolder(string path);
        /// <summary>Gives what is whole its name. Fails when something of that name is there.</summary>
        void Name(string partial, string path);
        /// <summary>Drops what this program itself began and did not finish, and nothing else.</summary>
        void DropPartial(string partial);
        /// <summary>The free room, or long.MaxValue where it is not known.</summary>
        long Free(string folder);
        /// <summary>Whether a file or folder can have this name here, also with the ending of what is not finished.</summary>
        bool CanName(string name);
    }

    /// <summary>This PC, and every drive it has.</summary>
    public class ThisPc : IPlace
    {
        public static readonly ThisPc Itself = new ThisPc();

        public virtual List<Entry> List(string folder)
        {
            List<Entry> all = new List<Entry>();
            foreach (FileSystemInfo one in new DirectoryInfo(Files.Long(folder)).GetFileSystemInfos())
            {
                // Windows' own files, and links that lead elsewhere, are nobody's games.
                if ((one.Attributes & (FileAttributes.System | FileAttributes.ReparsePoint)) != 0) continue;
                FileInfo file = one as FileInfo;
                all.Add(new Entry { Name = one.Name, Path = folder.TrimEnd('\\') + "\\" + one.Name, Folder = file == null, Size = file == null ? 0 : file.Length });
            }
            return all;
        }

        public virtual bool There(string path) { return Files.There(path); }
        public virtual long Size(string file) { return Files.Size(file); }
        public virtual Stream Whole(string file) { return Read(file); }
        public virtual Stream Read(string file) { return new FileStream(Files.Long(file), FileMode.Open, FileAccess.Read, FileShare.ReadWrite, 1 << 16); }

        public virtual byte[] Take(IPlace from, string file, string partial, Action<long> step)
        {
            using (Stream read = Opened(from, file))
            using (FileStream to = Created(partial))
            using (SHA256 sha = new SHA256CryptoServiceProvider())
            {
                byte[] block = new byte[1 << 20]; long done = 0;
                while (true)
                {
                    step(done);
                    int n; try { n = read.Read(block, 0, block.Length); } catch (GoneException) { throw; } catch (IOException error) { throw new ReadException(error); }
                    if (n <= 0) break;
                    try { to.Write(block, 0, n); } catch (IOException error) { throw Refused(error); }
                    sha.TransformBlock(block, 0, n, null, 0); done += n;
                }
                sha.TransformFinalBlock(block, 0, 0);
                try { to.Flush(true); } catch (IOException error) { throw Refused(error); }
                return sha.Hash;
            }
        }

        static Stream Opened(IPlace from, string file)
        {
            try { return from.Whole(file); }
            catch (GoneException) { throw; }
            catch (IOException error) { throw new ReadException(error); }
            catch (UnauthorizedAccessException error) { throw new ReadException(error); }
        }

        static FileStream Created(string partial)
        {
            try { return new FileStream(Files.Long(partial), FileMode.CreateNew, FileAccess.Write, FileShare.None, 1 << 16); }
            catch (IOException error) { throw Refused(error); }
        }

        static IOException Refused(IOException error)
        {
            int code = Marshal.GetHRForException(error) & 0xFFFF;
            return code == 112 || code == 39 ? new RoomException() : error;
        }

        public virtual void MakeFolder(string path)
        {
            if (!Files.IsFolder(Path.GetDirectoryName(path))) throw new DirectoryNotFoundException(Path.GetDirectoryName(path));
            try { Files.MakeFolder(path); } catch (IOException error) { throw Refused(error); }
        }
        public virtual void Name(string partial, string path) { Files.Name(partial, path); }
        public virtual void DropPartial(string partial) { Files.DropPartial(partial); }
        public virtual long Free(string folder) { return Files.Free(folder); }
        public virtual bool CanName(string name) { return Names.IsFile(name) && name.Length + Names.Partial.Length <= 255; }
    }

    /// <summary>
    /// A file that comes from its start on and cannot be gone back in, as a handheld hands them out. Its first part is kept, a
    /// near part further on is waited for, and a far one is NotSupportedException: a large disc is never fetched for a few bytes.
    /// A handheld lets one file be open at a time. Those of one handheld share a turn: the one that is read is open, and the one before it
    /// is closed and opened again where it was, once it is read on.
    /// </summary>
    public sealed class Onward : Stream
    {
        const int Kept = 1 << 20; const long Far = 8L << 20;
        /// <summary>Which file of a handheld is open now.</summary>
        public sealed class Turn { internal Onward Has; }
        readonly Turn turn; readonly Func<Stream> open; readonly long length; Stream on; long at, wanted; readonly MemoryStream head = new MemoryStream();
        public Onward(Func<Stream> open, long length, Turn turn) { this.open = open; this.length = length; this.turn = turn; lock (turn) Start(); }

        void Start() { if (turn.Has != null) turn.Has.Rest(); turn.Has = this; at = 0; on = open(); }
        void Rest() { Stream one = on; on = null; if (turn.Has == this) turn.Has = null; if (one != null) one.Dispose(); }

        // Everything that comes by goes through here, so that the first part is kept.
        int Next(byte[] to, int from, int count)
        {
            int n = on.Read(to, from, count);
            if (n > 0 && at == head.Length && at < Kept) { head.Position = at; head.Write(to, from, (int)Math.Min(n, Kept - at)); }
            at += n; return n;
        }

        public override int Read(byte[] to, int from, int count) { lock (turn) return Read0(to, from, count); }
        int Read0(byte[] to, int from, int count)
        {
            if (wanted >= length || count == 0) return 0;
            if (wanted < head.Length) { head.Position = wanted; int had = head.Read(to, from, count); wanted += had; return had; }
            if (on == null) Start();
            if (wanted != at)
            {
                if (on.CanSeek) { on.Position = wanted; at = wanted; }
                else
                {
                    if (wanted - (wanted < at ? 0 : at) > Far) throw new NotSupportedException("too far");
                    if (wanted < at) { Rest(); Start(); }
                    byte[] past = new byte[1 << 16]; while (at < wanted) if (Next(past, 0, (int)Math.Min(past.Length, wanted - at)) <= 0) return 0;
                }
            }
            int n = Next(to, from, count); wanted += n; return n;
        }

        public override long Position { get { return wanted; } set { if (value < 0) throw new ArgumentOutOfRangeException(); wanted = value; } }
        public override long Length { get { return length; } }
        public override long Seek(long to, SeekOrigin from) { return Position = from == SeekOrigin.Begin ? to : from == SeekOrigin.Current ? wanted + to : length + to; }
        public override bool CanRead { get { return true; } }
        public override bool CanSeek { get { return true; } }
        public override bool CanWrite { get { return false; } }
        public override void Flush() { }
        public override void SetLength(long value) { throw new NotSupportedException(); }
        public override void Write(byte[] from, int at, int count) { throw new NotSupportedException(); }
        protected override void Dispose(bool all) { if (all) lock (turn) Rest(); base.Dispose(all); }
    }

    public static class Places
    {
        /// <summary>How the paths of a handheld begin, in the form of a path of another PC. No PC has such a name.</summary>
        public const string Handheld = @"\\pixelrelay.cable\";

        static volatile Func<string, IPlace> handheld;
        /// <summary>Who answers for the files of a handheld.</summary>
        public static void Set(Func<string, IPlace> of)
        {
            handheld = of;
            PixelRelay.Files.Elsewhere = delegate(string path) { return IsHandheld(path) ? Of(path).Read(path) : null; };
        }

        public static bool IsHandheld(string path) { return path.StartsWith(Handheld, StringComparison.Ordinal); }

        public static IPlace Of(string path)
        {
            if (!IsHandheld(path)) return ThisPc.Itself;
            IPlace at = handheld == null ? null : handheld(path);
            if (at == null) throw new GoneException();
            return at;
        }

        /// <summary>Every file below a folder, the folder's own first. What cannot be looked into is told to the last.</summary>
        public static IEnumerable<Entry> Walk(string root, string except, Action<string> closed)
        {
            Stack<string> next = new Stack<string>(); next.Push(root);
            while (next.Count > 0)
            {
                string at = next.Pop(); List<Entry> all = null;
                try { all = Of(at).List(at); }
                catch (GoneException) { throw; }
                catch (IOException) { }
                catch (UnauthorizedAccessException) { }
                if (all == null) { if (closed != null) closed(at); continue; }
                foreach (Entry one in all) if (!one.Folder) yield return one;
                foreach (Entry one in Enumerable.Reverse(all)) if (one.Folder && !one.Path.Equals(except, StringComparison.OrdinalIgnoreCase)) next.Push(one.Path);
            }
        }

        public static byte[] Sum(IPlace at, string file, Action step)
        {
            using (Stream read = at.Whole(file)) using (SHA256 sha = new SHA256CryptoServiceProvider())
            {
                byte[] block = new byte[1 << 20];
                for (int n; (n = read.Read(block, 0, block.Length)) > 0;) { step(); sha.TransformBlock(block, 0, n, null, 0); }
                sha.TransformFinalBlock(block, 0, 0); return sha.Hash;
            }
        }
    }
}
