// A handheld for the tests: folders of this PC under a handheld's paths, which can be pulled, be full or go wrong when told so.
using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using PixelRelayHelper;

public sealed class StandIn : IPlace
{
    readonly string name, folder;
    /// <summary>It is not there any more.</summary>
    public bool Gone;
    /// <summary>It is gone once so many bytes were written to it, or read from it.</summary>
    public long GoneAfter = long.MaxValue;
    /// <summary>One byte of what is written comes out wrong.</summary>
    public bool Wrong;
    /// <summary>What is read comes from its start on, and cannot be gone back in.</summary>
    public bool OnlyOn;
    /// <summary>This file is held by something else on it, and no byte of it comes.</summary>
    public string Held;
    // A handheld lets one file be open at a time, whichever it is: from a second one nothing comes until the first is closed.
    Slow open; readonly Onward.Turn turn = new Onward.Turn();
    public long Room = long.MaxValue;
    /// <summary>Called as each file begins to be written to it: what is to happen in the middle of a run then does, however fast it runs.</summary>
    public Action Begins = delegate { };

    public StandIn(string name, string folder) { this.name = name; this.folder = folder; Directory.CreateDirectory(folder); }
    public string Root { get { return Places.Handheld + name; } }
    string At(string path) { if (Gone) throw new GoneException(); if (!(path + "\\").StartsWith(Root + "\\")) throw new IOException("not on it: " + path); return folder + path.Substring(Root.Length); }
    void Moved(int n) { GoneAfter -= n; if (GoneAfter < 0) { Gone = true; throw new GoneException(); } }

    public List<Entry> List(string at) { return ThisPc.Itself.List(At(at)).Select(e => new Entry { Name = e.Name, Folder = e.Folder, Size = e.Size, Path = at.TrimEnd('\\') + "\\" + e.Name }).ToList(); }
    public bool There(string path) { return ThisPc.Itself.There(At(path)); }
    public long Size(string file) { return Files.Size(At(file)); }
    public Stream Whole(string file) { return Read(file); }
    public Stream Read(string file) { string at = At(file); return new Onward(() => new Slow(this, ThisPc.Itself.Read(at), at), Files.Size(at), turn); }
    public byte[] Take(IPlace from, string file, string partial, Action<long> step)
    {
        if (!partial.Contains(Names.Partial)) throw new InvalidOperationException("written under its own name: " + partial); Begins();
        using (Stream read = from.Read(file)) using (FileStream to = new FileStream(@"\\?\" + At(partial), FileMode.CreateNew))
        {
            byte[] block = new byte[1 << 16]; long done = 0;
            for (int n; (n = read.Read(block, 0, block.Length)) > 0;) { step(done); Moved(n); if (Wrong && done == 0) block[n / 2] ^= 1; to.Write(block, 0, n); done += n; }
        }
        return null;
    }
    public void MakeFolder(string path) { ThisPc.Itself.MakeFolder(At(path)); }
    public void Name(string partial, string path) { ThisPc.Itself.Name(At(partial), At(path)); }
    public void DropPartial(string partial) { ThisPc.Itself.DropPartial(At(partial)); }
    public long Free(string at) { At(Root); return Room; }
    public bool CanName(string one) { return System.Text.Encoding.UTF8.GetByteCount(one + Names.Partial) <= 255; }

    sealed class Slow : Stream
    {
        readonly StandIn of; readonly Stream on; readonly bool held;
        public Slow(StandIn of, Stream on, string at) { this.of = of; this.on = on; held = of.Held != null && at.EndsWith(of.Held); if (of.open == null) of.open = this; }
        public override int Read(byte[] b, int at, int n) { if (of.Gone) throw new GoneException(); if (held || of.open != this) throw new IOException("not read", new System.Runtime.InteropServices.COMException("The requested resource is in use.", unchecked((int)0x800700AA))); int got = on.Read(b, at, n); of.Moved(got); return got; }
        public override long Position { get { return on.Position; } set { if (of.OnlyOn) throw new NotSupportedException(); on.Position = value; } }
        public override long Length { get { return on.Length; } }
        public override bool CanRead { get { return true; } } public override bool CanSeek { get { return !of.OnlyOn; } } public override bool CanWrite { get { return false; } }
        public override long Seek(long to, SeekOrigin from) { Position = from == SeekOrigin.Begin ? to : from == SeekOrigin.Current ? Position + to : Length + to; return Position; }
        public override void SetLength(long n) { throw new NotSupportedException(); } public override void Write(byte[] b, int at, int n) { throw new NotSupportedException(); } public override void Flush() { }
        protected override void Dispose(bool all) { if (of.open == this) of.open = null; if (all) on.Dispose(); base.Dispose(all); }
    }
}
