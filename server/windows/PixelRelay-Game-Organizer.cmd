@echo off
rem PixelRelay: puts the games you already have into RomM's folders. Double-click to run.
rem Everything below the marker line is PowerShell; this top part only starts it.
setlocal
title PixelRelay: organize games
set "PR_SELF=%~f0"
set "PR_ARGS=%*"
powershell -NoProfile -ExecutionPolicy Bypass -Command "iex ((Get-Content -Raw -LiteralPath $env:PR_SELF) -split '(?m)^#PSSTART.*$',2)[1]"
set "PR_CODE=%ERRORLEVEL%"
echo.
if not defined PR_NOPAUSE pause
exit /b %PR_CODE%
#PSSTART ---------------------------------------------------------------------------------------

# What this does, in order:
#   1. asks which folders your games are in, and where RomM's games folder is;
#   2. looks at every file there to see which console it is for (it only reads);
#   3. says what has to be put right first, and looks again once it is;
#   4. asks about what it could not tell, once for each folder;
#   5. shows what goes where in a few lines; the rest is in the .log beside it. When you say yes, it
#      moves the games that passed every check. From another drive they are copied, and yours stay.
# It never renames, replaces or deletes a game. What it cannot tell stays where it is. Run it again
# to undo the last run. It uses no internet connection.

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

# ---- options (for testing; a double-click uses none of them) ----
$opt = @{ Source = @(); Library = $null; Answer = @(); Preview = $false; Yes = $false; Undo = $false; Desktop = $null }
$tokens = @([regex]::Matches([string]$env:PR_ARGS, '"([^"]*)"|(\S+)') | ForEach-Object { if ($_.Groups[1].Success) { $_.Groups[1].Value } else { $_.Groups[2].Value } })
for ($i = 0; $i -lt $tokens.Count; $i++) {
    switch -Regex ($tokens[$i]) {
        '^-Source$'  { $i++; $opt.Source += $tokens[$i] }
        '^-Library$' { $i++; $opt.Library = $tokens[$i] }
        '^-Answer$'  { $i++; $opt.Answer += $tokens[$i] }
        '^-Desktop$' { $i++; $opt.Desktop = $tokens[$i] }
        '^-Preview$' { $opt.Preview = $true }
        '^-Yes$'     { $opt.Yes = $true }
        '^-Undo$'    { $opt.Undo = $true }
    }
}
$asks = -not $opt.Yes -and -not $opt.Preview

Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
Add-Type -ReferencedAssemblies System.IO.Compression, System.IO.Compression.FileSystem, System.Core -TypeDefinition @'
using System;
using System.Collections.Generic;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Runtime.InteropServices;
using System.Text;
using System.Text.RegularExpressions;

namespace PixelRelay {

// ---- discs: read as the disc they hold, whatever way they are packed ----

public abstract class Image : IDisposable {
    public long Length;
    public string Said;                       // the console, when the image itself names it
    public int Stride = 0;                    // the size of a sector as it is kept, when known
    public abstract byte[] Read(long at, int count);
    public virtual void Dispose() { }
    protected static int BE32(byte[] b, int i) { return (b[i] << 24) | (b[i + 1] << 16) | (b[i + 2] << 8) | b[i + 3]; }
    protected static long BE64(byte[] b, int i) { return ((long)(uint)BE32(b, i) << 32) | (uint)BE32(b, i + 4); }

    public static Image Open(string path) {
        var file = new FileStream(Files.Long(path), FileMode.Open, FileAccess.Read, FileShare.ReadWrite);
        try {
            var plain = new Plain(file);
            string magic = plain.Length >= 8 ? Encoding.ASCII.GetString(plain.Read(0, 8)) : "";
            if (magic == "MComprHD") return new Chd(plain);
            if (magic.StartsWith("CISO")) {
                int size = BitConverter.ToInt32(plain.Read(4, 4), 0);
                return size >= 0x8000 ? (Image)new Part(plain, 0x8000) : new Cso(plain);
            }
            return plain;
        } catch { file.Dispose(); throw; }
    }
}

public class Plain : Image {
    readonly Stream file;
    public Plain(Stream f) { file = f; Length = f.Length; }
    public override byte[] Read(long at, int count) {
        if (at < 0 || count < 0 || at + count > Length) throw new EndOfStreamException();
        var b = new byte[count]; file.Position = at; int done = 0;
        while (done < count) { int got = file.Read(b, done, count - done); if (got <= 0) throw new EndOfStreamException(); done += got; }
        return b;
    }
    public override void Dispose() { file.Dispose(); }
}

// A disc that starts further on in its file: a GameCube or Wii .ciso.
public class Part : Image {
    readonly Image on; readonly long from;
    public Part(Image o, long f) { on = o; from = f; Length = o.Length - f; }
    public override byte[] Read(long at, int count) { return on.Read(from + at, count); }
    public override void Dispose() { on.Dispose(); }
}

// The start of a file inside a .zip, unpacked no further than is asked for.
public class Unzipped : Image {
    readonly Stream from; byte[] held = new byte[0]; const int Most = 16 << 20;
    public Unzipped(Stream s, long length) { from = s; Length = length; }
    public override byte[] Read(long at, int count) {
        if (at < 0 || at + count > Length || at + count > Most) throw new EndOfStreamException();
        if (held.Length < at + count) {
            int want = (int)Math.Min(Length, Math.Max(at + count, 65536)); var more = new byte[want]; held.CopyTo(more, 0); int done = held.Length;
            while (done < want) { int got = from.Read(more, done, want - done); if (got <= 0) throw new EndOfStreamException(); done += got; }
            held = more;
        }
        var b = new byte[count]; Array.Copy(held, at, b, 0, count); return b;
    }
    public override void Dispose() { from.Dispose(); }
}

public abstract class Packed : Image {
    protected Image disc; protected int block; int last = -1; byte[] lastData;
    protected abstract byte[] Block(int index);
    public override byte[] Read(long at, int count) {
        if (at < 0 || at + count > Length) throw new EndOfStreamException();
        var b = new byte[count]; int done = 0;
        while (done < count) {
            int index = (int)((at + done) / block), from = (int)((at + done) % block);
            if (index != last) { lastData = Block(index); last = index; }
            int part = Math.Min(count - done, block - from); Array.Copy(lastData, from, b, done, part); done += part;
        }
        return b;
    }
    protected static byte[] Inflate(byte[] data, int from, int count, int size) {
        using (var s = new DeflateStream(new MemoryStream(data, from, count), CompressionMode.Decompress)) {
            var b = new byte[size]; int done = 0;
            while (done < size) { int got = s.Read(b, done, size - done); if (got <= 0) throw new EndOfStreamException(); done += got; }
            return b;
        }
    }
    public override void Dispose() { disc.Dispose(); }
}

public class Cso : Packed {
    readonly int shift;
    public Cso(Image d) {
        disc = d; var h = d.Read(0, 24); Length = BitConverter.ToInt64(h, 8); block = BitConverter.ToInt32(h, 16); shift = h[21];
        if (h[20] > 1 || block < 2048 || block > 1 << 20 || shift > 15 || Length < 0 || Length > 1L << 40) throw new IOException("not a known layout");
    }
    protected override byte[] Block(int index) {
        var ends = disc.Read(24 + 4L * index, 8); uint a = BitConverter.ToUInt32(ends, 0), z = BitConverter.ToUInt32(ends, 4);
        long from = (long)(a & 0x7fffffff) << shift, to = (long)(z & 0x7fffffff) << shift;
        if (to < from || to - from > 2L * block) throw new IOException("not a known layout");
        int size = (int)Math.Min(block, Length - (long)index * block); var data = disc.Read(from, (int)(to - from));
        var b = (a & 0x80000000) != 0 ? data : Inflate(data, 0, data.Length, size); Array.Resize(ref b, block); return b;
    }
}

// .chd, version 5. Its map says where each block is; a block is packed with deflate, LZMA or Huffman codes.
public class Chd : Packed {
    readonly string[] codecs = new string[4]; readonly byte[] kind; readonly long[] place; readonly int[] size; readonly int blocks;
    public Chd(Image d) {
        disc = d; var h = d.Read(0, 124); int unit = BE32(h, 60); Length = BE64(h, 32); block = BE32(h, 56);
        if (BE32(h, 12) != 5 || block < 512 || block > 1 << 20 || unit < 1 || unit > block || Length <= 0) throw new IOException("not a known layout");
        for (int i = 0; i < 4; i++) codecs[i] = Encoding.ASCII.GetString(h, 16 + 4 * i, 4);
        long count = (Length + block - 1) / block; if (count > 8000000) throw new IOException("not a disc");
        blocks = (int)count; kind = new byte[blocks]; place = new long[blocks]; size = new int[blocks];
        if (unit == 2448) Stride = 2448;
        // What it says of itself: a Dreamcast's disc is of a kind of its own.
        long at = BE64(h, 48);
        for (int n = 0; at > 0 && n < 200; n++) {
            byte[] m; try { m = d.Read(at, 16); } catch (EndOfStreamException) { break; }
            string tag = Encoding.ASCII.GetString(m, 0, 4); if (tag == "CHGD" || tag == "CHGT") Said = "dc";
            at = BE64(m, 8);
        }
        long map = BE64(h, 40);
        if (BE32(h, 16) == 0) {
            var list = d.Read(map, checked(blocks * 4));
            for (int i = 0; i < blocks; i++) { kind[i] = 4; place[i] = (long)(uint)BE32(list, 4 * i) * block; size[i] = block; }
        } else ReadMap(map);
    }
    void ReadMap(long at) {
        var h = disc.Read(at, 16); int length = BE32(h, 0); if (length < 0 || length > 1 << 27) throw new IOException("not a known layout");
        var bits = new Bits(disc.Read(at + 16, length)); long next = (long)(uint)BE32(h, 4) * 65536 + h[8] * 256 + h[9];
        int sizeBits = h[12], sameBits = h[13], parentBits = h[14]; var codes = Huffman.OfRuns(bits, 16, 8);
        for (int i = 0, before = 0; i < blocks;) {
            int code = codes.Next(bits), again = 1;
            if (code == 7) again = 3 + codes.Next(bits); else if (code == 8) { again = 19 + (codes.Next(bits) << 4); again += codes.Next(bits); } else before = code;
            for (; again > 0 && i < blocks; again--) kind[i++] = (byte)before;
        }
        long same = 0;
        for (int i = 0; i < blocks; i++) switch (kind[i]) {
            case 0: case 1: case 2: case 3: size[i] = bits.Read(sizeBits); bits.Read(16); place[i] = next; next += size[i]; break;
            case 4: bits.Read(16); size[i] = block; place[i] = next; next += block; break;
            case 5: same = bits.Long(sameBits); place[i] = same; break;
            case 9: place[i] = same; kind[i] = 5; break;
            case 10: place[i] = ++same; kind[i] = 5; break;
            case 6: bits.Long(parentBits); kind[i] = 99; break;
            default: kind[i] = 99; break;
        }
    }
    protected override byte[] Block(int at) {
        if (kind[at] == 5) { long same = place[at]; if (same < 0 || same >= blocks) throw new IOException("no such block"); at = (int)same; }
        if (kind[at] == 4) return disc.Read(place[at], block);
        if (kind[at] > 3) throw new IOException("kept in another file");
        var data = disc.Read(place[at], size[at]); string codec = codecs[kind[at]];
        if (codec == "zlib") return Inflate(data, 0, data.Length, block);
        if (codec == "lzma") return Lzma.Unpack(data, 0, data.Length, block);
        if (codec == "huff") { var bits = new Bits(data); var codes = Huffman.OfCodes(bits, 256, 16); var b = new byte[block]; for (int i = 0; i < block; i++) b[i] = (byte)codes.Next(bits); return b; }
        if (codec == "cdzl" || codec == "cdlz") {
            int frames = block / 2448, start = (frames + 7) / 8 + (block < 65536 ? 2 : 3), length = 0;
            for (int i = (frames + 7) / 8; i < start; i++) length = (length << 8) | data[i];
            if (start + length > data.Length) throw new EndOfStreamException();
            var s = codec == "cdzl" ? Inflate(data, start, length, frames * 2352) : Lzma.Unpack(data, start, length, frames * 2352);
            var b = new byte[block]; for (int i = 0; i < frames; i++) Array.Copy(s, i * 2352, b, i * 2448, 2352);
            // The first bytes of a sector are left out where they can be worked out again.
            for (int i = 0; i < frames; i++) if ((data[i / 8] >> (i % 8) & 1) != 0) { for (int j = 1; j < 11; j++) b[i * 2448 + j] = 255; b[i * 2448] = 0; b[i * 2448 + 11] = 0; }
            return b;
        }
        throw new NotSupportedException("packed with " + codec);
    }
}

class Bits {
    readonly byte[] data; long at;
    public Bits(byte[] d) { data = d; }
    public int Peek(int count) {
        ulong held = 0; long first = at >> 3; for (long i = first; i < first + 4; i++) held = (held << 8) | (i < data.Length ? data[i] : (byte)0);
        return (int)((held >> (32 - (int)(at & 7) - count)) & ((1UL << count) - 1));
    }
    public void Skip(int count) { at += count; }
    public int Read(int count) { if (count < 0 || count > 24) throw new IOException("not a known layout"); if (count == 0) return 0; int v = Peek(count); at += count; return v; }
    public long Long(int count) { long v = 0; while (count > 0) { int part = Math.Min(count, 16); v = (v << part) + Read(part); count -= part; } return v; }
    public bool Over { get { return at > data.Length * 8L + 64; } }
}

class Huffman {
    readonly int[] table; readonly int longest;
    Huffman(int[] lengths, int most) {
        longest = most; table = new int[1 << most]; var count = new int[most + 1]; foreach (int l in lengths) count[l]++;
        var start = new int[most + 1]; int at = 0; for (int l = most; l >= 1; l--) { start[l] = at; at = (at + count[l]) >> 1; }
        for (int v = 0; v < lengths.Length; v++) {
            int l = lengths[v]; if (l == 0) continue;
            int from = start[l]++ << (most - l); for (int i = from; i < Math.Min(table.Length, from + (1 << (most - l))); i++) table[i] = (v << 5) | l;
        }
    }
    public int Next(Bits bits) { int f = table[bits.Peek(longest)]; if (f == 0 || bits.Over) throw new IOException("not a code"); bits.Skip(f & 31); return f >> 5; }
    public static Huffman OfRuns(Bits bits, int codes, int most) {
        int wide = most >= 16 ? 5 : most >= 8 ? 4 : 3; var lengths = new int[codes];
        for (int at = 0; at < codes;) {
            int l = bits.Read(wide), again = 1; if (l == 1) { l = bits.Read(wide); if (l != 1) again = bits.Read(wide) + 3; }
            if (l > most) throw new IOException("not a code");
            for (; again > 0 && at < codes; again--) lengths[at++] = l;
        }
        return new Huffman(lengths, most);
    }
    public static Huffman OfCodes(Bits bits, int codes, int most) {
        var small = new int[24]; small[0] = bits.Read(3); int start = bits.Read(3) + 1, count = 0;
        for (int i = 1; i < 24; i++) if (i >= start && count != 7) { count = bits.Read(3); small[i] = count == 7 ? 0 : count; }
        var of = new Huffman(small, 7); int run = 0; for (int v = codes - 9; v > 0; v >>= 1) run++;
        var lengths = new int[codes]; int last = 0;
        for (int at = 0; at < codes;) {
            int v = of.Next(bits);
            if (v != 0) { last = v - 1; if (last > most) throw new IOException("not a code"); lengths[at++] = last; }
            else { int again = bits.Read(3) + 2; if (again == 9) again += bits.Read(run); for (; again > 0 && at < codes; again--) lengths[at++] = last; }
        }
        return new Huffman(lengths, most);
    }
}

// LZMA as chdman writes it: no header, always the usual settings (lc 3, lp 0, pb 2).
class Lzma {
    readonly byte[] data; int at; readonly int end; uint range = 0xFFFFFFFF, code;
    Lzma(byte[] d, int from, int count) { data = d; at = from; end = from + count; Next(); for (int i = 0; i < 4; i++) code = (code << 8) | Next(); }
    byte Next() { if (at >= end + 8) throw new EndOfStreamException(); byte b = at < end ? data[at] : (byte)0; at++; return b; }
    int Bit(ushort[] p, int i) {
        uint bound = (range >> 11) * p[i]; int bit;
        if (code < bound) { range = bound; p[i] += (ushort)((2048 - p[i]) >> 5); bit = 0; } else { range -= bound; code -= bound; p[i] -= (ushort)(p[i] >> 5); bit = 1; }
        if (range < 1u << 24) { range <<= 8; code = (code << 8) | Next(); }
        return bit;
    }
    static ushort[] Odds(int n) { var p = new ushort[n]; for (int i = 0; i < n; i++) p[i] = 1024; return p; }
    int Tree(ushort[] p, int from, int bits) { int m = 1; for (int i = 0; i < bits; i++) m = (m << 1) | Bit(p, from + m); return m - (1 << bits); }
    int Back(ushort[] p, int from, int bits) { int m = 1, v = 0; for (int i = 0; i < bits; i++) { int b = Bit(p, from + m); m = (m << 1) | b; v |= b << i; } return v; }
    int Length(ushort[] p, int pos) { if (Bit(p, 0) == 0) return Tree(p, 2 + (pos << 3), 3); if (Bit(p, 1) == 0) return 8 + Tree(p, 130 + (pos << 3), 3); return 16 + Tree(p, 258, 8); }
    public static byte[] Unpack(byte[] data, int from, int count, int size) {
        var z = new Lzma(data, from, count); var o = new byte[size]; int n = 0, state = 0, r0 = 0, r1 = 0, r2 = 0, r3 = 0;
        ushort[] lit = Odds(0x300 << 3), match = Odds(192), rep = Odds(12), g0 = Odds(12), g1 = Odds(12), g2 = Odds(12), r0l = Odds(192), slot = Odds(256), spec = Odds(128), align = Odds(16), len = Odds(514), rlen = Odds(514);
        while (n < size) {
            int pos = n & 3;
            if (z.Bit(match, (state << 4) + pos) == 0) {
                int b = n > 0 ? o[n - 1] : 0, p = 0x300 * (b >> 5), m = 1;
                if (state >= 7) {
                    if (r0 >= n) throw new IOException("damaged"); int w = o[n - r0 - 1];
                    do { int mb = (w >> 7) & 1; w <<= 1; int bit = z.Bit(lit, p + ((1 + mb) << 8) + m); m = (m << 1) | bit; if (mb != bit) break; } while (m < 0x100);
                }
                while (m < 0x100) m = (m << 1) | z.Bit(lit, p + m);
                o[n++] = (byte)m; state = state < 4 ? 0 : state < 10 ? state - 3 : state - 6; continue;
            }
            int length;
            if (z.Bit(rep, state) != 0) {
                if (n == 0) throw new IOException("damaged");
                if (z.Bit(g0, state) == 0) {
                    if (z.Bit(r0l, (state << 4) + pos) == 0) { if (r0 >= n) throw new IOException("damaged"); state = state < 7 ? 9 : 11; o[n] = o[n - r0 - 1]; n++; continue; }
                } else {
                    int d; if (z.Bit(g1, state) == 0) d = r1; else { if (z.Bit(g2, state) == 0) d = r2; else { d = r3; r3 = r2; } r2 = r1; }
                    r1 = r0; r0 = d;
                }
                length = z.Length(rlen, pos); state = state < 7 ? 8 : 11;
            } else {
                r3 = r2; r2 = r1; r1 = r0; length = z.Length(len, pos); state = state < 7 ? 7 : 10;
                int s = z.Tree(slot, Math.Min(length, 3) << 6, 6);
                if (s < 4) r0 = s;
                else {
                    int extra = (s >> 1) - 1; uint d = (uint)(2 | (s & 1)) << extra;
                    if (s < 14) d += (uint)z.Back(spec, (int)d - s, extra);
                    else { uint v = 0; for (int i = 0; i < extra - 4; i++) { z.range >>= 1; uint t = z.code - z.range; if (t < 0x80000000) { z.code = t; v = (v << 1) | 1; } else v <<= 1; if (z.range < 1u << 24) { z.range <<= 8; z.code = (z.code << 8) | z.Next(); } } d += v << 4; d += (uint)z.Back(align, 0, 4); }
                    if (d == 0xFFFFFFFF) throw new IOException("cut short"); if (d > int.MaxValue) throw new IOException("damaged"); r0 = (int)d;
                }
            }
            if (r0 >= n) throw new IOException("damaged");
            for (length += 2; length > 0 && n < size; length--) { o[n] = o[n - r0 - 1]; n++; }
        }
        return o;
    }
}

// ---- Windows' own way to move and copy: also for long paths, and never over a file that is there ----

public static class Files {
    [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode)] static extern bool MoveFileExW(string from, string to, int flags);
    [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode)] static extern bool CopyFileW(string from, string to, bool failIfThere);
    public static string Long(string path) { return path.StartsWith(@"\\?\") ? path : path.StartsWith(@"\\") ? @"\\?\UNC\" + path.Substring(2) : @"\\?\" + path; }
    public static void Move(string from, string to) { if (!MoveFileExW(Long(from), Long(to), 0)) throw new System.ComponentModel.Win32Exception(); }
    public static void Copy(string from, string to) {
        // What an earlier run that was cut off left of its own is not a file of the user's: it is begun again.
        string part = to + ".pixelrelay-partial";
        if (File.Exists(Long(part))) File.Delete(Long(part));
        if (!CopyFileW(Long(from), Long(part), true)) throw new System.ComponentModel.Win32Exception();
        if (!MoveFileExW(Long(part), Long(to), 0)) throw new System.ComponentModel.Win32Exception();
    }
    public static bool There(string path) { return File.Exists(Long(path)); }
    public static void MakeFolder(string path) { Directory.CreateDirectory(Long(path)); }
    public static long Size(string path) { return new FileInfo(Long(path)).Length; }
    // Only ever an empty folder: Windows refuses any other.
    public static void DropEmpty(string path) { try { Directory.Delete(Long(path), false); } catch (IOException) { } catch (UnauthorizedAccessException) { } }
    public static void Delete(string path) { File.Delete(Long(path)); }
    static int Fill(Stream s, byte[] b) { int n = 0, k; while (n < b.Length && (k = s.Read(b, n, b.Length - n)) > 0) n += k; return n; }
    // Whether two files hold the same, to the last byte. A few places are looked at first, so that two large discs are read whole only when they agree there.
    public static bool Same(string a, string b) {
        using (var x = new FileStream(Long(a), FileMode.Open, FileAccess.Read, FileShare.ReadWrite)) using (var y = new FileStream(Long(b), FileMode.Open, FileAccess.Read, FileShare.ReadWrite)) {
            if (x.Length != y.Length) return false;
            byte[] p = new byte[65536], q = new byte[65536];
            for (int i = 0; i < 5; i++) { x.Position = y.Position = Math.Max(0, Math.Min(x.Length - p.Length, x.Length / 4 * i)); int n = Fill(x, p); if (Fill(y, q) != n) return false; for (int k = 0; k < n; k++) if (p[k] != q[k]) return false; }
            x.Position = y.Position = 0; p = new byte[1 << 20]; q = new byte[1 << 20];
            while (true) { int n = Fill(x, p); if (Fill(y, q) != n) return false; for (int k = 0; k < n; k++) if (p[k] != q[k]) return false; if (n < p.Length) return true; }
        }
    }
}

// ---- Windows' own window for choosing folders, which .NET only offers in a form that takes one ----

public static class FolderWindow {
    [ComImport, Guid("43826d1e-e718-42ee-bc55-a1e261c37bfe"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IItem { void BindToHandler(IntPtr a, ref Guid b, ref Guid c, out IntPtr d); void GetParent(out IItem a); void GetDisplayName(uint kind, [MarshalAs(UnmanagedType.LPWStr)] out string name); }
    [ComImport, Guid("b63ea76d-1f85-456f-a19c-48159efa858b"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IItems { void BindToHandler(IntPtr a, ref Guid b, ref Guid c, out IntPtr d); void GetPropertyStore(int a, ref Guid b, out IntPtr c); void GetPropertyDescriptionList(IntPtr a, ref Guid b, out IntPtr c); void GetAttributes(int a, uint b, out uint c); void GetCount(out uint count); void GetItemAt(uint index, out IItem item); }
    [ComImport, Guid("d57c7288-d4ad-4768-be02-9d969532d960"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IDialog {
        [PreserveSig] int Show(IntPtr owner); void SetFileTypes(uint a, IntPtr b); void SetFileTypeIndex(uint a); void GetFileTypeIndex(out uint a); void Advise(IntPtr a, out uint b); void Unadvise(uint a);
        void SetOptions(uint options); void GetOptions(out uint options); void SetDefaultFolder(IItem a); void SetFolder(IItem a); void GetFolder(out IItem a); void GetCurrentSelection(out IItem a);
        void SetFileName([MarshalAs(UnmanagedType.LPWStr)] string a); void GetFileName([MarshalAs(UnmanagedType.LPWStr)] out string a); void SetTitle([MarshalAs(UnmanagedType.LPWStr)] string title);
        void SetOkButtonLabel([MarshalAs(UnmanagedType.LPWStr)] string a); void SetFileNameLabel([MarshalAs(UnmanagedType.LPWStr)] string a); void GetResult(out IItem a); void AddPlace(IItem a, int b); void SetDefaultExtension([MarshalAs(UnmanagedType.LPWStr)] string a);
        void Close(int a); void SetClientGuid(ref Guid a); void ClearClientData(); void SetFilter(IntPtr a); void GetResults(out IItems items);
    }
    [ComImport, Guid("DC1C5A9C-E88A-4dde-A5A1-60F82A20AEF7")] class Dialog { }

    static IDialog Make(string title, bool several) {
        var d = (IDialog)new Dialog(); uint had; d.GetOptions(out had);
        // Folders, that are really on a disk, and more than one of them.
        d.SetOptions(had | 0x20 | 0x40 | (several ? 0x200u : 0)); d.SetTitle(title); return d;
    }
    // None when the window was closed.
    public static string[] Ask(IntPtr owner, string title, bool several) {
        var d = Make(title, several); int said = d.Show(owner);
        if (said == unchecked((int)0x800704C7)) return new string[0]; Marshal.ThrowExceptionForHR(said);
        IItems items; d.GetResults(out items); return Paths(items);
    }
    static string[] Paths(IItems items) {
        uint count; items.GetCount(out count); var all = new string[count];
        for (uint i = 0; i < count; i++) { IItem one; items.GetItemAt(i, out one); one.GetDisplayName(0x80058000, out all[i]); }
        return all;
    }
}

// ---- what a file is ----

public class Found {
    public string Path, Name, Folder, Root, Console, Why, Key;
    public string Pack, Form, Fit, Inside;   // the archive it is, the packed form of a disc, the ending it should have, and the ending of the one game in it
    public long Size;
    public char What;           // g: a game, s: a list of discs, u: cannot be told, n: not a game
    public bool Unsure, Locked; public string Title; public int Kind = -1;   // Switch: 0 the game, 1 an update, 2 DLC
    public string Stem { get { return System.IO.Path.GetFileNameWithoutExtension(Name); } }
    public string Ext { get { return System.IO.Path.GetExtension(Name).ToLowerInvariant(); } }
    public string Rel { get { return Path.Substring(Root.Length).TrimStart('\\'); } }
}

public static class Look {
    // Endings only one console's games have. They count when the file itself says nothing, as some old consoles' games never do.
    static readonly Dictionary<string, string> Own = new Dictionary<string, string> {
        {".a26","atari2600"},{".a52","atari5200"},{".a78","atari7800"},{".lnx","lynx"},{".j64","jaguar"},{".pce","tg16"},{".ws","wonderswan"},{".wsc","wonderswan-color"},{".vb","virtualboy"},{".min","pokemini"},{".ngp","ngp"},{".ngc","ngpc"},
        {".nes","nes"},{".unf","nes"},{".unif","nes"},{".fds","fds"},{".sfc","snes"},{".smc","snes"},{".n64","n64"},{".z64","n64"},{".v64","n64"},{".gb","gb"},{".gbc","gbc"},{".gba","gba"},{".nds","nds"},{".md","genesis"},{".smd","genesis"},{".32x","sega32"},{".sms","sms"},{".gg","gamegear"} };
    static readonly HashSet<string> Never = new HashSet<string> {
        ".txt",".nfo",".diz",".log",".pdf",".doc",".docx",".rtf",".htm",".html",".url",".xml",".json",".yml",".yaml",".csv",".ini",".cfg",".conf",".config",".jpg",".jpeg",".png",".gif",".bmp",".webp",".svg",".ico",".mp3",".wav",".ogg",".flac",".mp4",".mkv",".avi",".mov",
        ".exe",".dll",".bat",".cmd",".sh",".ps1",".py",".msi",".apk",".jar",".lnk",".db",".dat",".sav",".srm",".state",".dkey",".keys",".nca",".md5",".sha1",".sfv",".torrent",".crdownload",".part",".partial",".tmp",".bak",".ips",".bps",".ups",".xdelta",".cht",".tik",".cert",".ttf",".css",".js",".pdb",".dylib",".so" };
    static readonly HashSet<string> Beside = new HashSet<string> { ".sbi", ".sub", ".ccd", ".img", ".mds", ".mdf" };
    static readonly string[] Lists = { ".m3u", ".cue", ".gdi" };
    // The kinds of file the emulators of each console open, by their endings; + is a .zip or .7z. This is about the consoles' files, not about what PixelRelay syncs.
    static readonly Dictionary<string, string> Opens = new Dictionary<string, string> {
        {"gb", "gb gbc sgb dmg +"}, {"gbc", "gbc gb cgb +"}, {"gba", "gba agb srl bin gb gbc +"}, {"nes", "nes fds unf unif +"}, {"fds", "fds nes unf unif +"}, {"snes", "sfc smc fig swc bs st +"}, {"n64", "z64 n64 v64 ndd bin rom +"}, {"nds", "nds dsi ids srl +"},
        {"3ds", "3ds 3dsx cci cxi cia app elf axf zcci zcxi zcia z3dsx +"}, {"ngc", "iso gcm rvz wia gcz ciso tgc dol elf +"}, {"wii", "iso wbfs rvz wia gcz ciso wad dol elf +"}, {"wiiu", "wud wux wua rpx iso"}, {"switch", "nup nsp xci nsz xcz nca nro nso"},
        {"psx", "cue bin chd iso img ccd mds mdf toc pbp ecm cbn exe +"}, {"ps2", "cue bin chd iso img ccd mds mdf toc cso zso gz nrg elf +"}, {"ps3", "iso pkg ps3"}, {"psp", "iso cso zso chd pbp elf prx +"}, {"psvita", "vpk pkg psvita +"},
        {"genesis", "md gen smd bin 68k sgd sms +"}, {"sms", "sms bin sg +"}, {"gamegear", "gg sms bin +"}, {"saturn", "cue bin chd iso img ccd mds mdf toc +"}, {"dc", "cue bin chd iso img ccd mds mdf toc gdi cdi elf +"}, {"segacd", "cue bin chd iso img ccd mds mdf toc +"}, {"sega32", "32x bin md smd +"},
        {"tg16", "cue bin chd iso img ccd mds mdf toc pce sgx +"}, {"neogeo", "cue bin chd iso img ccd mds mdf toc neo +"}, {"arcade", "chd +"}, {"atari2600", "a26 bin rom +"}, {"atari7800", "a78 bin cdf +"}, {"lynx", "lnx lyx bll o +"},
        {"ngp", "ngp ngc ngpc npc +"}, {"ngpc", "ngc ngpc ngp npc +"}, {"wonderswan", "ws wsc pc2 +"}, {"wonderswan-color", "wsc ws pc2 +"}, {"virtualboy", "vb vboy bin +"},
        {"pokemini", "min +"}, {"atari5200", "a52 bin +"}, {"jaguar", "j64 jag rom +"}, {"neogeocd", "cue bin chd iso img ccd mds mdf toc +"}, {"xbox", "iso xiso"}, {"3do", "cue bin chd iso img ccd mds mdf toc +"} };
    // A disc packed in one of these ways has an ending of its own, and that ending means nothing else.
    static readonly Dictionary<string, string> Forms = new Dictionary<string, string> { {"chd","chd"}, {"cso","cso ciso"}, {"rvz","rvz"}, {"wia","wia"}, {"wbfs","wbfs"} };

    /// What is wrong with the files of a game, for the emulators of its console; null when nothing is.
    public static string Check(Game g) {
        string opens; if (!Opens.TryGetValue(g.Console, out opens)) return null; var all = opens.Split(' ');
        foreach (var f in g.Files) {
            if (f.Locked) return "is an encrypted disc"; string ext = f.Ext.TrimStart('.'); if (f.What == 's' || (f.What == 'u' && g.Files.Count > 1)) continue;
            if (f.Pack != null) {
                if (f.Pack == "rar" || !all.Contains("+")) return "is an archive to extract";
                if (ext != f.Pack) { f.Fit = f.Pack; return "has another ending than its kind"; }
                if (f.Inside != null && !all.Contains(f.Inside)) return "is an archive to extract";
                continue;
            }
            bool good = f.Form != null ? Forms[f.Form].Split(' ').Contains(ext) : !new[] { "chd", "rvz", "wia", "wbfs" }.Contains(ext);
            if (!good || !all.Contains(ext)) { f.Fit = f.Form ?? f.Fit ?? all[0]; return "has another ending than its kind"; }
        }
        return null;
    }
    static string Fits(byte[] h, string console) {
        if (Has(h, 0, 0, 0xFF, 0xFF, 0xFF, 0xFF)) return "bin"; if (Has(h, 0, 0, 0x50, 0x42, 0x50)) return "pbp"; string at = Ascii(h, 0x100, 4), m = Ascii(h, 0, 4);
        if (console == "3ds") return at == "NCSD" ? "cci" : at == "NCCH" ? "cxi" : "cia"; if (console == "switch") return at == "HEAD" ? "xci" : m == "PFS0" ? "nsp" : "nup"; if (console == "wiiu") return m == "WUX0" ? "wux" : "wua";
        if (console == "n64") return Has(h, 0, 0x37) ? "v64" : Has(h, 0, 0x40) ? "n64" : "z64";
        return Opens.ContainsKey(console) && !Opens[console].StartsWith("cue") ? Opens[console].Split(' ')[0] : "iso";
    }
    public static bool IsBeside(string ext) { return Beside.Contains(ext); }
    static string Ascii(byte[] b, int at, int n) { return at + n <= b.Length ? Encoding.ASCII.GetString(b, at, n) : ""; }
    static bool Has(byte[] b, int at, params int[] v) { if (at + v.Length > b.Length) return false; for (int i = 0; i < v.Length; i++) if (b[at + i] != v[i]) return false; return true; }
    // Notes for people. A disc may start with one letter over and over, so only a small file can be one.
    static bool IsText(Image d) { return !(d is Chd) && d.Length < 1 << 20 && IsText(d.Read(0, (int)Math.Min(d.Length, 1024))); }
    static bool IsText(byte[] b) { int n = Math.Min(b.Length, 1024); int high = 0; for (int i = 0; i < n; i++) { if (b[i] < 9 || (b[i] > 13 && b[i] < 32 && b[i] != 27)) return false; if (b[i] > 126) high++; } return high * 4 <= n; }

    public static Found File(string path, string root, long size) {
        var f = new Found { Path = path, Root = root, Name = System.IO.Path.GetFileName(path), Folder = System.IO.Path.GetDirectoryName(path), Size = size };
        try { Tell(f); }
        catch (InvalidOperationException) { f.What = 'u'; f.Console = null; f.Why = "is an archive to extract"; }
        catch (UnauthorizedAccessException) { f.What = 'u'; f.Console = null; f.Why = "could not be opened"; }
        catch (NotSupportedException) { f.What = 'u'; f.Console = null; f.Why = "cannot be looked into"; }
        catch (Exception) { f.What = 'u'; f.Console = null; f.Why = "could not be read, or is damaged"; }
        return f;
    }

    static void Tell(Found f) {
        string ext = f.Ext;
        if (Lists.Contains(ext)) { f.What = 's'; return; }
        if (f.Name.StartsWith("[BIOS]", StringComparison.OrdinalIgnoreCase)) { f.What = 'n'; return; }
        for (string p = f.Folder; p.Length > f.Root.Length; p = System.IO.Path.GetDirectoryName(p)) { string n = System.IO.Path.GetFileName(p).ToLowerInvariant(); if (n == "bios" || n == "firmware") { f.What = 'n'; return; } }
        if (f.Size == 0) { f.What = 'u'; f.Why = "is empty"; return; }
        // What it is, is told by what is in it, and only then by its ending. The rest of the name has no say in that.
        bool never = Never.Contains(ext);
        try {
            using (var disc = Image.Open(f.Path)) {
                var h = disc is Chd ? new byte[0] : disc.Read(0, (int)Math.Min(disc.Length, 1024));
                f.Form = disc is Chd ? "chd" : disc is Cso || disc is Part ? "cso" : Ascii(h, 0, 4) == "WBFS" ? "wbfs" : Ascii(h, 0, 4) == "RVZ\u0001" ? "rvz" : Ascii(h, 0, 4) == "WIA\u0001" ? "wia" : null;
                if (Has(h, 0, 80, 75, 3, 4)) { f.Pack = "zip"; disc.Dispose(); Zip(f); if (never && f.What == 'u') f.What = 'n'; return; }
                if (Has(h, 0, 0x52, 0x61, 0x72, 0x21)) { f.Pack = "rar"; throw new InvalidOperationException(); }
                if (Has(h, 0, 0x37, 0x7A, 0xBC, 0xAF)) { f.Pack = "7z"; throw new NotSupportedException(); }
                if (IsText(disc)) { f.What = 'n'; return; }
                f.Console = Console(disc, ext); if (f.Console == null) Own.TryGetValue(ext, out f.Console);
                if (f.Console != null) f.Fit = Fits(h, f.Console); if (f.Console == "3ds") Three(f, disc, h); if (f.Console == "ps3") f.Locked = Encrypted(disc);
            }
        } catch (Exception) { if (!never) throw; }
        if (f.Console != null) { f.What = 'g'; if (f.Console == "switch") Switch(f); return; }
        if (never) { f.What = 'n'; return; }
        f.What = 'u'; f.Why = "does not say which console it is for";
    }

    static void Zip(Found f) {
        using (var s = new FileStream(Files.Long(f.Path), FileMode.Open, FileAccess.Read, FileShare.ReadWrite))
        using (var z = new ZipArchive(s, ZipArchiveMode.Read)) {
            // Programs are kept this way too.
            if (z.Entries.Any(e => e.FullName == "META-INF/MANIFEST.MF")) { f.What = 'n'; return; } if (z.Entries.Any(e => e.FullName == "sce_sys/param.sfo")) { f.What = 'g'; f.Console = "psvita"; return; }
            var inside = z.Entries.Where(e => e.Length > 0 && !Never.Contains(System.IO.Path.GetExtension(e.Name).ToLowerInvariant())).ToList();
            if (inside.Count == 0) { f.What = 'n'; return; }
            f.What = 'u'; f.Why = "does not say which console it is for"; if (inside.Count > 60) return;
            bool list = inside.Any(e => Lists.Contains(System.IO.Path.GetExtension(e.Name).ToLowerInvariant())); var said = new List<string>(); ZipArchiveEntry game = null;
            foreach (var e in inside) {
                string ext = System.IO.Path.GetExtension(e.Name).ToLowerInvariant(), c = null; if (Lists.Contains(ext)) continue;
                try { using (var u = new Unzipped(e.Open(), e.Length)) { c = Console(u, ext); if (c == null && !IsText(u)) Own.TryGetValue(ext, out c); } } catch (Exception) { }
                if (c != null) { said.Add(c); game = e; } else if (!list) said.Add("?");
            }
            var all = said.Distinct().ToList();
            if (said.Count > 1 && !list && !all.Contains("?")) { f.Why = "holds more than one game"; return; }
            if (all.Count == 1 && all[0] != "?") { f.Console = all[0]; f.What = 'g'; f.Why = null; if (said.Count == 1 && game != null) f.Inside = System.IO.Path.GetExtension(game.Name).TrimStart('.').ToLowerInvariant(); if (said.Count == 1 && game != null) f.Key = f.Console + "|" + Crc(f.Path, game.FullName) + "|" + game.Length; }
        }
    }

    // The checksum a .zip keeps of each file in it. .NET does not hand it out, so it is read from the list at the end.
    public static string Crc(string path, string entry) {
        foreach (var e in List(path)) if (e.Item1 == entry) return e.Item2; return "";
    }
    public static List<Tuple<string, string, long>> List(string path) {
        var all = new List<Tuple<string, string, long>>();
        using (var s = new Plain(new FileStream(Files.Long(path), FileMode.Open, FileAccess.Read, FileShare.ReadWrite))) {
            int tail = (int)Math.Min(s.Length, 66000); var b = s.Read(s.Length - tail, tail); int at = tail - 22; while (at >= 0 && !Has(b, at, 80, 75, 5, 6)) at--; if (at < 0) return all;
            int size = BitConverter.ToInt32(b, at + 12); long from = BitConverter.ToUInt32(b, at + 16); if (size < 0 || size > 1 << 24 || from + size > s.Length) return all;
            var c = s.Read(from, size); int p = 0;
            while (p + 46 <= c.Length && Has(c, p, 80, 75, 1, 2)) {
                int n = BitConverter.ToUInt16(c, p + 28), x = BitConverter.ToUInt16(c, p + 30), k = BitConverter.ToUInt16(c, p + 32); if (p + 46 + n > c.Length) break;
                var how = (BitConverter.ToUInt16(c, p + 8) & 0x800) != 0 ? Encoding.UTF8 : Encoding.GetEncoding(437);
                all.Add(Tuple.Create(how.GetString(c, p + 46, n), BitConverter.ToUInt32(c, p + 16).ToString("x8"), (long)BitConverter.ToUInt32(c, p + 24))); p += 46 + n + x + k;
            }
        }
        return all;
    }

    // The console, or null when the file does not say. Only one thing is taken from the ending here: a Game Boy game made
    // for both kinds is at home in either folder, and stays in the one its ending is for.
    static string Console(Image disc, string ext) {
        if (disc.Said != null) return disc.Said; if (disc is Chd) return Disc(disc);
        var h = disc.Read(0, (int)Math.Min(disc.Length, 0x400)); string m = Ascii(h, 0, 4); if (IsText(disc)) return null;
        if (Has(h, 0, 0x4E, 0x45, 0x53, 0x1A)) return "nes"; if (Has(h, 0, 0x46, 0x44, 0x53, 0x1A) || Ascii(h, 1, 14) == "*NINTENDO-HVC*") return "fds";
        if (Has(h, 0x104, 0xCE, 0xED, 0x66, 0x66)) return (h[0x143] & 0xC0) == 0xC0 ? "gbc" : (h[0x143] & 0x80) != 0 && ext != ".gb" ? "gbc" : "gb";
        if (Has(h, 4, 0x24, 0xFF, 0xAE, 0x51) && Has(h, 0xB2, 0x96)) return "gba"; if (Has(h, 0xC0, 0x24, 0xFF, 0xAE, 0x51)) return "nds";
        if (Has(h, 0, 0x80, 0x37, 0x12, 0x40) || Has(h, 0, 0x37, 0x80, 0x40, 0x12) || Has(h, 0, 0x40, 0x12, 0x37, 0x80)) return "n64";
        if (Ascii(h, 0x100, 4) == "NCSD" || Ascii(h, 0x100, 4) == "NCCH" || Has(h, 0, 0x20, 0x20, 0, 0, 0, 0)) return "3ds";
        if (m == "PFS0" || Ascii(h, 0x100, 4) == "HEAD" || m == "NUP\u0001") return "switch";
        string sega = Ascii(h, 0x100, 16); if (sega.StartsWith("SEGA 32X")) return "sega32"; if (sega.Contains("PICO")) return null;
        if (sega.StartsWith("SEGA") || sega.Substring(sega.Length > 0 ? 1 : 0).StartsWith("SEGA") || Has(h, 8, 0xAA, 0xBB, 6)) return "genesis";
        if (Ascii(h, 1, 9) == "ATARI7800") return "atari7800"; if (m == "LYNX") return "lynx";
        if (Ascii(h, 0, 28).EndsWith("BY SNK CORPORATION")) return h[0x23] == 0x10 ? "ngpc" : "ngp";
        if (m == "WBFS") return "wii"; if (Has(h, 0, 1, 0xC0, 0x0B, 0xB1)) return Has(h, 4, 1) ? "wii" : "ngc"; if (m == "WUX0" || m == "WUP-") return "wiiu";
        if (m == "RVZ\u0001" || m == "WIA\u0001") return Has(h, 0x48, 0, 0, 0, 1) ? "ngc" : Has(h, 0x48, 0, 0, 0, 2) ? "wii" : null;
        if (Has(h, 0, 0, 0x50, 0x42, 0x50)) { int at = BitConverter.ToInt32(h, 0x24); string p = at > 0 && at + 8 <= disc.Length ? Ascii(disc.Read(at, 8), 0, 8) : ""; return p.StartsWith("PSISO") || p.StartsWith("PSTITLE") ? "psx" : "psp"; }
        if (!(disc is Unzipped) && disc.Length > 64 && Has(disc.Read(disc.Length - 8, 8), 0, 0x61, 0xBF, 0x3A, 0x01, 0x16, 0x9F, 0x52, 0xD6)) return "wiiu";
        if (disc.Length <= 17 << 20) {
            // Some copiers put 512 bytes before the game. A few Master System games were sold as Mega Drive cartridges: their ending says so.
            int extra = disc.Length % 1024 == 512 ? 512 : 0;
            foreach (int at in new[] { 0x7FF0, 0x3FF0, 0x1FF0 }) if (disc.Length >= extra + at + 16) { var t = disc.Read(extra + at, 16); if (Ascii(t, 0, 8) == "TMR SEGA") return ext == ".md" ? "genesis" : (t[15] >> 4) >= 5 ? "gamegear" : "sms"; }
            if (disc.Length >= 0x21B0 && Ascii(disc.Read(0x21A4, 8), 0, 8) == "NINTENDO") return "pokemini";
            // A SNES game has its checksum twice, the second time turned over, and how it is laid out beside it.
            foreach (int at in new[] { 0x7FC0, 0xFFC0, 0x40FFC0 }) if (disc.Length >= extra + at + 64) { var t = disc.Read(extra + at, 64); if ((BitConverter.ToUInt16(t, 0x1C) ^ BitConverter.ToUInt16(t, 0x1E)) == 0xFFFF && (t[0x15] & 0xC0) == 0 && t[0x15] >= 0x20 && t[0x17] < 16) return "snes"; }
        }
        return Disc(disc);
    }

    static byte[] Sector(Image d, long n) {
        int stride = d.Stride != 0 ? d.Stride : Raw(d) ? 2352 : 2048;
        if (stride == 2048) return d.Read(n * 2048, 2048);
        var s = d.Read(n * stride, 2352); bool sync = s[0] == 0 && s[1] == 255 && s[10] == 255 && s[11] == 0;
        return s.Skip(!sync ? 0 : s[15] == 2 ? 24 : 16).Take(2048).ToArray();
    }
    // A part that is packed in a way that is not known holds none of what is looked for there.
    static byte[] Maybe(Image d, long n) { try { return Sector(d, n); } catch (NotSupportedException) { return new byte[2048]; } }
    static bool Raw(Image d) { return !(d is Chd) && d.Length > 2352 && Has(d.Read(0, 12), 0, 0, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255, 0); }

    // What is in a folder of a disc, and where each begins.
    static Dictionary<string, long> Names(Image d, long lba, int size) {
        var names = new Dictionary<string, long>(); size = Math.Min(size, 32 * 2048);
        for (int n = 0; n * 2048 < size; n++) {
            var dir = Sector(d, lba + n);
            for (int p = 0; p + 33 < 2048 && dir[p] != 0; p += dir[p]) names[Ascii(dir, p + 33, dir[p + 32]).Split(';')[0].ToUpperInvariant()] = BitConverter.ToUInt32(dir, p + 2);
        }
        return names;
    }
    // A PlayStation 3 disc as it is copied from the console's drive is encrypted: its program does not begin as one does.
    static bool Encrypted(Image d) {
        var v = Sector(d, 16); if (Ascii(v, 1, 5) != "CD001") return false; long at = BitConverter.ToUInt32(v, 158);
        foreach (string part in new[] { "PS3_GAME", "USRDIR", "EBOOT.BIN" }) if (!Names(d, at, 2048).TryGetValue(part, out at)) return false;
        return !Has(Sector(d, at), 0, 0x53, 0x43, 0x45, 0);
    }
    static string Disc(Image d) {
        if (d.Length < 17 * 2048) return null;
        var s = Maybe(d, 0); string a = Ascii(s, 0, 16);
        if (a.StartsWith("SEGADISCSYSTEM") || a.StartsWith("SEGABOOTDISC")) return "segacd"; if (a.StartsWith("SEGA SEGASATURN")) return "saturn"; if (a.StartsWith("SEGA SEGAKATANA")) return "dc";
        if (Has(s, 0x1C, 0xC2, 0x33, 0x9F, 0x3D)) return "ngc"; if (Has(s, 0x18, 0x5D, 0x1C, 0x9E, 0xA3)) return "wii"; if (Has(s, 0, 1, 0x5A, 0x5A, 0x5A, 0x5A, 0x5A, 1)) return "3do";
        if (d.Length > 33 * 2048 && Ascii(Maybe(d, 32), 0, 20) == "MICROSOFT*XBOX*MEDIA") return "xbox";
        var v = Sector(d, 16); if (Ascii(v, 1, 5) != "CD001") return null;
        if (Ascii(v, 8, 8) == "PSP GAME") return "psp";
        var names = Names(d, BitConverter.ToUInt32(v, 158), BitConverter.ToInt32(v, 166));
        if (names.ContainsKey("SYSTEM.CNF")) { string t = Ascii(Sector(d, names["SYSTEM.CNF"]), 0, 2048).ToUpperInvariant(); return t.Contains("BOOT2") ? "ps2" : t.Contains("BOOT") ? "psx" : null; }
        if (names.ContainsKey("PSX.EXE")) return "psx"; if (names.ContainsKey("PS3_GAME") || names.ContainsKey("PS3_DISC.SFB")) return "ps3"; if (names.ContainsKey("UMD_DATA.BIN") || names.ContainsKey("PSP_GAME")) return "psp";
        if (names.ContainsKey("IPL.TXT")) return "neogeocd"; return null;
    }

    // A 3DS file says what it is in the number of its title: the first half is the kind, the second the game it is for.
    static void Three(Found f, Image s, byte[] h) {
        byte[] n; string at = Ascii(h, 0x100, 4);
        if (at == "NCSD") n = h.Skip(0x108).Take(8).Reverse().ToArray(); else if (at == "NCCH") n = h.Skip(0x118).Take(8).Reverse().ToArray();
        else { Func<int, long> up = x => (BitConverter.ToUInt32(h, x) + 63L) & ~63L; n = s.Read(0x2040 + up(8) + up(12) + 0x18C, 8); }
        string id = BitConverter.ToString(n).Replace("-", ""); if (id.Length != 16) return;
        f.Kind = id.StartsWith("0004000E") ? 1 : id.StartsWith("0004008C") ? 2 : 0; f.Title = id.Substring(8);
    }

    // Which Switch game it belongs to, by the number in the list of what it holds, or else in its name.
    static void Switch(Found f) {
        string id = null; bool card = false;
        using (var s = Image.Open(f.Path)) {
            var h = s.Read(0, (int)Math.Min(s.Length, 0x104)); card = Ascii(h, 0x100, 4) == "HEAD";
            if (Ascii(h, 0, 4) == "PFS0") {
                int count = BitConverter.ToInt32(h, 4), names = BitConverter.ToInt32(h, 8);
                if (count > 0 && count < 5000 && names > 0 && names < 1 << 20 && 16 + 24L * count + names <= s.Length) {
                    var tickets = Encoding.ASCII.GetString(s.Read(16 + 24L * count, names)).Split('\0').Where(n => Regex.IsMatch(n, @"^01[0-9A-Fa-f]{30}\.tik$")).Select(n => n.Substring(0, 16).ToUpperInvariant()).Distinct().ToList();
                    if (tickets.Count == 1) id = tickets[0];
                }
            }
        }
        var m = Regex.Match(f.Name, @"(?<![0-9A-Fa-f])(01[0-9A-Fa-f]{14})(?![0-9A-Fa-f])"); if (id == null && m.Success) id = m.Groups[1].Value;
        if (id != null) {
            ulong n = Convert.ToUInt64(id, 16); f.Kind = (n & 0xFFF) == 0x800 ? 1 : (n & 0x1FFF) == 0 ? 0 : 2;
            f.Title = (f.Kind == 1 ? n - 0x800 : f.Kind == 0 ? n : (n & ~0xFFFUL) - 0x1000).ToString("X16"); return;
        }
        if (Regex.IsMatch(f.Name, @"(?<![A-Za-z])DLC(?![A-Za-z])", RegexOptions.IgnoreCase)) f.Kind = 2;
        else if (Regex.IsMatch(f.Name, @"(?<![A-Za-z])(update|upd)(?![A-Za-z])|(?<![A-Za-z0-9])v[1-9]\d{4,}(?!\d)", RegexOptions.IgnoreCase)) f.Kind = 1;
        else { f.Kind = 0; f.Unsure = !card; }
    }
}

// ---- files that are one game ----

public class Game {
    public string Name, Console, Why; public List<Found> Files = new List<Found>(); public Dictionary<Found, string> To = new Dictionary<Found, string>();
    public bool Alone { get { return Files.Count == 1; } }
    public long Size { get { return Files.Sum(f => f.Size); } }
    public Found First { get { return Files[0]; } }
}

public static class Sort {
    // A folder that is named for the console, or for nothing at all, is a pile and not one game's own.
    static readonly HashSet<string> Plain = new HashSet<string> { "switch", "nintendo", "nsw", "ns", "n", "ds", "cia", "cci", "game", "games", "rom", "roms", "my", "new", "folder", "all", "nsp", "xci", "nsz", "xcz", "full", "set", "collection", "backup", "backups", "other", "misc", "download", "downloads", "update", "updates", "dlc", "dlcs", "base", "the", "and" };
    static bool Pile(string name) { return Regex.Split(name.ToLowerInvariant(), "[^a-z]+").All(w => w.Length == 0 || Plain.Contains(w)); }

    public static IEnumerable<string[]> Walk(string root, string except) {
        var next = new Stack<string>(); next.Push(root);
        while (next.Count > 0) {
            string at = next.Pop(); FileInfo[] files = null; DirectoryInfo[] folders = null; bool closed = false;
            try { var d = new DirectoryInfo(Files.Long(at)); files = d.GetFiles(); folders = d.GetDirectories(); } catch (Exception) { closed = true; }
            if (closed) { yield return new[] { at, null }; continue; }
            foreach (var f in files) if ((f.Attributes & (FileAttributes.System | FileAttributes.ReparsePoint)) == 0) yield return new[] { at.TrimEnd('\\') + "\\" + f.Name, f.Length.ToString() };
            foreach (var d in folders.Reverse()) { string p = at.TrimEnd('\\') + "\\" + d.Name; if ((d.Attributes & (FileAttributes.System | FileAttributes.ReparsePoint)) == 0 && !p.Equals(except, StringComparison.OrdinalIgnoreCase)) next.Push(p); }
        }
    }

    static IEnumerable<string> Named(Found list) {
        foreach (string raw in File.ReadAllLines(Files.Long(list.Path), Encoding.UTF8)) {
            string t = raw.Trim(); if (t.Length == 0) continue;
            if (list.Ext == ".m3u") { if (!t.StartsWith("#")) yield return t; }
            else if (list.Ext == ".cue") { var m = Regex.Match(t, @"^FILE\s+(?:""([^""]+)""|(\S+))", RegexOptions.IgnoreCase); if (m.Success) yield return m.Groups[1].Success ? m.Groups[1].Value : m.Groups[2].Value; }
            else { var m = Regex.Match(t, @"^\d+\s+\d+\s+\d+\s+\d+\s+(?:""([^""]+)""|(\S+))"); if (m.Success) yield return m.Groups[1].Success ? m.Groups[1].Value : m.Groups[2].Value; }
        }
    }

    public static List<Game> Games(List<Found> all) {
        var games = new List<Game>(); var use = all.Where(f => f.What != 'n').ToList(); var by = new Dictionary<string, Found>(StringComparer.OrdinalIgnoreCase); foreach (var f in all) by[f.Path] = f;
        var up = new Dictionary<Found, Found>(); foreach (var f in use) up[f] = f; Func<Found, Found> top = null; top = f => up[f] == f ? f : top(up[f]); var gone = new Dictionary<Found, string>();
        // What a list of discs names, and the files that go with one of them.
        foreach (var f in use.Where(x => x.What == 's')) {
            int n = 0; List<string> named; try { named = Named(f).ToList(); } catch (Exception) { gone[f] = "could not be read"; continue; }
            foreach (string t in named) {
                n++; Found on; string p; try { p = Path.GetFullPath(Path.Combine(f.Folder, t.Replace('/', '\\'))); } catch (Exception) { gone[f] = "names a file in a way that is not known"; continue; }
                if (!by.TryGetValue(p, out on)) gone[f] = "names a file that is not there: " + t;
                else if (!p.StartsWith(f.Folder.TrimEnd('\\') + "\\", StringComparison.OrdinalIgnoreCase)) gone[f] = "names a file in another place: " + t;
                else { if (!up.ContainsKey(on)) up[on] = on; up[top(on)] = top(f); }
            }
            if (n == 0) gone[f] = "names no disc";
        }
        foreach (var same in use.Where(f => f.Kind < 0).GroupBy(f => f.Folder + "\\" + f.Stem, StringComparer.OrdinalIgnoreCase)) {
            var side = same.Where(f => Look.IsBeside(f.Ext)).ToList(); if (side.Count == 0) continue; foreach (var f in same) up[top(f)] = top(side[0]);
        }
        Func<Found, bool> main = f => f.What == 's' || f.What == 'g';
        foreach (var set in up.Keys.Where(f => f.Kind < 0).GroupBy(f => top(f))) {
            var g = new Game { Files = set.OrderBy(f => f.Path, StringComparer.OrdinalIgnoreCase).ToList() }; g.Console = ConsoleOf(g.Files);
            var lists = g.Files.Where(f => f.Ext == ".m3u").ToList(); var sheets = g.Files.Where(f => f.Ext == ".cue" || f.Ext == ".gdi").ToList(); var mains = g.Files.Where(main).ToList(); var lead = lists.Concat(sheets).Concat(mains).Concat(g.Files).First();
            g.Name = lead.Stem;
            string wrong = g.Files.Where(f => gone.ContainsKey(f)).Select(f => gone[f]).FirstOrDefault();
            if (wrong != null) { g.Why = wrong; g.Console = null; }
            else if (g.Console == null) g.Why = g.Files.Select(f => f.Console).Where(c => c != null).Distinct().Count() > 1 ? "its files are for different consoles" : g.Files.Where(f => f.Why != null).Select(f => f.Why).FirstOrDefault() ?? "does not say which console it is for";
            // Below the list that names them, as they were; else beside each other.
            foreach (var f in g.Files) { string b = lists.Count > 0 ? lists[0].Folder : f.Folder; g.To[f] = f.Path.StartsWith(b.TrimEnd('\\') + "\\", StringComparison.OrdinalIgnoreCase) ? f.Path.Substring(b.TrimEnd('\\').Length + 1) : f.Name; }
            if (g.To.Values.Distinct(StringComparer.OrdinalIgnoreCase).Count() != g.Files.Count) { g.Why = "two of its files have the same name"; g.Console = null; }
            games.Add(g);
        }
        foreach (var set in use.Where(f => f.Kind >= 0).GroupBy(f => f.Console)) games.AddRange(Titles(set.ToList(), set.Key));
        foreach (var g in games) if (g.Console != null && g.Why == null) g.Why = Look.Check(g);
        return games;
    }

    static string ConsoleOf(IEnumerable<Found> files) { var c = files.Select(f => f.Console).Where(x => x != null).Distinct().ToList(); return c.Count == 1 ? c[0] : null; }

    // The consoles whose updates and DLC are files of their own.
    static IEnumerable<Game> Titles(List<Found> all, string console) {
        var games = new List<Game>(); var left = new List<Found>(); var of = new Dictionary<Found, Game>();
        // One that does not say what it is, in the folder of another game, may be an update of that one.
        foreach (var f in all.Where(x => x.Unsure && x.Folder.Length > x.Root.Length && !Pile(Path.GetFileName(x.Folder)) && all.Any(o => o != x && o.Kind == 0 && o.Folder == x.Folder)).ToList()) { f.Kind = 3; f.Why = "does not say whether it is a game, an update or DLC"; left.Add(f); }
        foreach (var f in all.Where(x => x.Kind == 0)) { var g = new Game { Console = console, Name = f.Stem }; g.Files.Add(f); g.To[f] = f.Name; games.Add(g); of[f] = g; }
        foreach (var f in all.Where(x => x.Kind == 1 || x.Kind == 2)) {
            var same = f.Title == null ? new List<Found>() : of.Keys.Where(b => b.Title == f.Title).ToList(); Found to = same.Count == 1 ? same[0] : null;
            // It does not say: the one game of the folder that is that game's own.
            for (string p = f.Folder; to == null && same.Count == 0 && p.Length > f.Root.Length && !Pile(Path.GetFileName(p)); p = Path.GetDirectoryName(p)) {
                var near = of.Keys.Where(b => (b.Folder + "\\").StartsWith(p + "\\", StringComparison.OrdinalIgnoreCase)).ToList(); if (near.Count == 0) continue;
                if (near.Count == 1 && (near[0].Title == null || f.Title == null)) to = near[0]; break;
            }
            if (to == null) { left.Add(f); continue; }
            var g = of[to]; g.Files.Add(f); string at = (f.Kind == 1 ? "update\\" : "dlc\\") + f.Name; if (g.To.Values.Contains(at, StringComparer.OrdinalIgnoreCase)) { g.Files.Remove(f); left.Add(f); f.Why = "is there twice"; } else g.To[f] = at;
        }
        // A game that already has a folder of its own keeps that folder's name.
        foreach (var g in games.Where(x => !x.Alone)) { var b = g.First; string n = Path.GetFileName(b.Folder); if (b.Folder.Length > b.Root.Length && !Pile(n) && of.Keys.Count(x => (x.Folder + "\\").StartsWith(b.Folder + "\\", StringComparison.OrdinalIgnoreCase)) == 1) g.Name = n; }
        foreach (var f in left) { var g = new Game { Name = f.Stem, Why = f.Why ?? (f.Kind == 1 ? "is an update, and its game was not found" : "is DLC, and its game was not found") }; g.Files.Add(f); g.To[f] = f.Name; games.Add(g); }
        return games;
    }
}
}
'@

# ---- the consoles, by the folder names RomM knows. The first is used for a new folder ----
$consoles = @(
    @('nes', 'NES', 'famicom', 'nintendo entertainment system', 'fc'), @('fds', 'Famicom Disk System'), @('snes', 'SNES', 'super nintendo', 'super famicom', 'sfc'), @('n64', 'Nintendo 64'), @('ngc', 'GameCube', 'gc', 'gamecube', 'game cube'), @('wii', 'Wii'), @('wiiu', 'Wii U'), @('switch', 'Switch', 'nintendo switch', 'nsw'),
    @('gb', 'Game Boy', 'gameboy'), @('gbc', 'Game Boy Color', 'gameboy color'), @('gba', 'Game Boy Advance', 'gameboy advance'), @('nds', 'Nintendo DS', 'ds'), @('3ds', 'Nintendo 3DS', 'n3ds'), @('virtualboy', 'Virtual Boy'), @('pokemini', 'Pokemon Mini'),
    @('psx', 'PlayStation', 'ps1', 'ps', 'playstation 1'), @('ps2', 'PlayStation 2'), @('ps3', 'PlayStation 3'), @('psp', 'PSP', 'playstation portable'), @('psvita', 'PS Vita', 'vita'),
    @('genesis', 'Sega Genesis / Mega Drive', 'megadrive', 'mega drive', 'sega genesis', 'md'), @('sms', 'Master System', 'mastersystem', 'ms'), @('gamegear', 'Game Gear', 'gg'), @('segacd', 'Sega CD', 'megacd', 'mega cd'), @('sega32', 'Sega 32X', 'sega32x', '32x'), @('saturn', 'Saturn', 'sega saturn'), @('dc', 'Dreamcast', 'dreamcast'),
    @('arcade', 'Arcade', 'mame', 'fbneo', 'fba', 'cps1', 'cps2', 'cps3'), @('neogeo', 'Neo Geo', 'neogeoaes'), @('neogeocd', 'Neo Geo CD', 'neo-geo-cd'), @('ngp', 'Neo Geo Pocket', 'neo-geo-pocket'), @('ngpc', 'Neo Geo Pocket Color', 'neo-geo-pocket-color'), @('tg16', 'PC Engine / TurboGrafx-16', 'pcengine', 'pc engine', 'pce', 'turbografx'),
    @('atari2600', 'Atari 2600', 'atari'), @('atari5200', 'Atari 5200'), @('atari7800', 'Atari 7800'), @('lynx', 'Atari Lynx', 'atarilynx'), @('jaguar', 'Atari Jaguar', 'atarijaguar'), @('wonderswan', 'WonderSwan', 'wswan'), @('wonderswan-color', 'WonderSwan Color', 'wswanc', 'wonderswancolor'), @('xbox', 'Xbox'), @('3do', '3DO')
)
# Names that mean a console to people, but another one, or none, to RomM: never taken for its folder in the library.
$notFolders = @('fc', 'sfc', 'famicom', 'ds', 'ps1', 'md', 'ms', 'gg', 'pce', 'atari', 'mame', 'fbneo', 'fba', '32x', 'vita', 'nsw', 'gameboy', 'cps1', 'cps2', 'cps3')
$label = @{}; $wordsOf = @{}
foreach ($c in $consoles) { $label[$c[0]] = $c[1]; foreach ($w in @($c[0], $c[1]) + @($c | Select-Object -Skip 2)) { $wordsOf[(($w.ToLowerInvariant() -replace '[^a-z0-9]+', ' ').Trim())] = $c[0] } }
function Get-Console([string]$text, [bool]$whole) {
    # The console a name stands for: the whole of it, or else the longest part of it that is one.
    if (-not $whole) { $text = $text -replace '\([^)]*\)|\[[^\]]*\]', ' ' }
    $t = ($text.ToLowerInvariant() -replace '[^a-z0-9]+', ' ').Trim()
    if ($wordsOf.ContainsKey($t)) { return $wordsOf[$t] }
    if ($whole) { return $null }
    $best = @($wordsOf.Keys | Where-Object { (' ' + $t + ' ').Contains(' ' + $_ + ' ') } | Sort-Object Length -Descending)
    if ($best.Count) { return $wordsOf[$best[0]] }
    return $null
}

# ---- what is written down: beside this file when that folder can be written, else in the temp folder ----
$beside = Split-Path -Parent $env:PR_SELF
$probe = Join-Path $beside 'PixelRelay-Game-Organizer.log'
try { Add-Content -LiteralPath $probe -Value '' -ErrorAction Stop } catch { $beside = $env:TEMP }
$logFile = Join-Path $beside 'PixelRelay-Game-Organizer.log'
$leftFile = Join-Path $beside 'PixelRelay-Game-Organizer-Left.txt'
$undoFile = Join-Path $beside 'PixelRelay-Game-Organizer-Undo.txt'
$utf8 = New-Object System.Text.UTF8Encoding($false)
function Log([string]$text) { [IO.File]::AppendAllText($logFile, (Get-Date -Format 'yyyy-MM-dd HH:mm:ss') + '  ' + $text + "`r`n", $utf8) }
function Say([string]$text, [string]$colour = 'Gray') { Write-Host $text -ForegroundColor $colour; Log $text }
function Step([string]$text) { Write-Host ''; Write-Host ('== ' + $text) -ForegroundColor Cyan; Log ('== ' + $text) }
function Stop-Here([string]$text, [int]$code = 1) { Write-Host ''; Write-Host $text -ForegroundColor Yellow; Log ('STOPPED: ' + $text); exit $code }
function Ask-Yes([string]$question) { if ($opt.Yes) { return $true }; $answer = Read-Host ($question + ' (Y/N)'); Log ($question + ' -> ' + $answer); return $answer -match '^\s*y' }
function Show-Size([long]$bytes) { if ($bytes -ge 1GB) { return ('{0:N1} GB' -f ($bytes / 1GB)) }; if ($bytes -ge 1MB) { return ('{0:N0} MB' -f ($bytes / 1MB)) }; return ('{0:N0} KB' -f [Math]::Ceiling($bytes / 1KB)) }
function Pick-Folders([string]$title, [bool]$several) {
    Add-Type -AssemblyName System.Windows.Forms
    $owner = New-Object System.Windows.Forms.Form; $owner.TopMost = $true
    try { return @([PixelRelay.FolderWindow]::Ask($owner.Handle, $title, $several)) } finally { $owner.Dispose() }
}
function Full([string]$path) { $p = [IO.Path]::GetFullPath($path); if ($p.Length -gt 3) { $p = $p.TrimEnd('\') }; return $p }

# ---- the screen: counts are in tables, what to do is in numbered steps, and what to know is in points ----
function Heading([string]$text, [string]$colour = 'White') { Write-Host ''; Say $text.ToUpperInvariant() $colour }
function Field([string]$name, $value, [string]$colour = 'Gray') { Say ('   {0,-16}{1}' -f $name, $value) $colour }
function Point([string]$text, [string]$colour = 'Gray') { Say ('   - ' + $text) $colour }
function Row([int[]]$widths, $cells, [string]$colour = 'Gray') {
    # A width below zero is a number's: set to the right.
    $line = '   '; for ($i = 0; $i -lt $widths.Count; $i++) { $w = [Math]::Abs($widths[$i]); $t = [string]$cells[$i]; if ($t.Length -gt $w) { $t = $t.Substring(0, $w - 2) + '..' }; $line += $(if ($widths[$i] -lt 0) { $t.PadLeft($w) } else { $t.PadRight($w) }) + '  ' }
    Say $line.TrimEnd() $colour
}
function Pick-Key([string]$question, [string]$key) { $typed = Read-Host $question; Log ($question + ' -> ' + $typed); return $typed -match ('^\s*' + $key) }
function Reason([string]$why) {
    switch -Regex ($why) {
        'which console' { return 'Console unknown' } 'looked into' { return 'Format not supported' } 'opened' { return 'File locked' } 'damaged|not be read|no disc|not known' { return 'File damaged' } 'is empty' { return 'File empty' }
        'archive to extract|more than one game' { return 'Extract the archive' } 'another ending' { return 'Change the file ending' } 'encrypted' { return 'Decrypt the disc' } 'different consoles' { return 'Mixed consoles' } 'same name|there twice' { return 'Duplicate file' } 'whether it is' { return 'Game, update or DLC unknown' }
        'without some of' { return 'In RomM, but not all of it' } 'has its name' { return 'Name is taken: rename it' } 'is an update' { return 'Update without its game' } 'is DLC' { return 'DLC without its game' } 'in another place' { return 'Disc in another folder' } 'not there' { return 'Disc file missing' }
    }
    return 'Not sorted'
}

# ---- where RomM is: its settings are beside the library, and say which port it is on ----
function Find-RomM {
    $found = @{ Address = $null; Starter = $null; Settings = $null; Tried = $null }; $ports = @(); $where = 'localhost'
    if ($library.StartsWith('\\')) { return $found }
    $root = Split-Path -Parent (Split-Path -Parent $library)
    foreach ($name in @('docker-compose.yml', 'docker-compose.yaml', 'compose.yml', 'compose.yaml')) {
        if (-not $root -or $found.Settings) { break }
        $file = Join-Path $root $name; if (-not (Test-Path -LiteralPath $file)) { continue }
        $match = [regex]::Match([IO.File]::ReadAllText($file), '(?m)^\s*-\s*["'']?(?:([\d.]+):)?(\d+):8080\b'); if ($match.Success) { $found.Settings = $file; $ports = @($match.Groups[2].Value); if ($match.Groups[1].Success -and $match.Groups[1].Value -ne '0.0.0.0') { $where = $match.Groups[1].Value }; $found.Tried = 'http://' + $where + ':' + $ports[0] }
    }
    if ($found.Settings) { $starter = Join-Path $root 'PixelRelay-Server-Setup.cmd'; if (Test-Path -LiteralPath $starter) { $found.Starter = $starter } } else { $ports = @(8080, 3000, 80, 8081, 8082) }
    foreach ($port in $ports) {
        $at = "http://${where}:$port"
        try { if ((Invoke-WebRequest -Uri "$at/api/heartbeat" -UseBasicParsing -TimeoutSec 4).Content -match '"VERSION"') { $found.Address = $at; break } } catch { }
    }
    return $found
}

# ---- a way back to RomM once this window is closed: a shortcut on the Desktop. One that is there is left as it is ----
function Add-Shortcut([string]$address) {
    $desktop = if ($opt.Desktop) { $opt.Desktop } elseif ($asks) { [Environment]::GetFolderPath('Desktop') } else { $null }
    if (-not $address -or -not $desktop) { return $false }
    $file = Join-Path $desktop 'RomM.url'
    try {
        if (-not (Test-Path -LiteralPath $file)) { [IO.File]::WriteAllText($file, "[InternetShortcut]`r`nURL=$address`r`n") }
        return [IO.File]::ReadAllText($file) -match ('(?m)^URL=' + [regex]::Escape($address) + '/?\s*$')
    } catch { Log ('No shortcut: ' + $_.Exception.Message); return $false }
}

# ---- undo ----
function Undo-Last {
    $lines = @([IO.File]::ReadAllLines($undoFile, $utf8) | Where-Object { $_ }); [Array]::Reverse($lines)
    $back = 0; $kept = @(); $folders = @()
    foreach ($line in $lines) {
        $p = $line.Split("`t")
        if ($p[0] -eq 'folder') { $folders += $p[1]; continue }
        try {
            if (-not [PixelRelay.Files]::There($p[2])) { throw 'It is no longer there.' }
            if ($p[0] -eq 'move') {
                [PixelRelay.Files]::MakeFolder((Split-Path -Parent $p[1])); [PixelRelay.Files]::Move($p[2], $p[1])
            } else {
                # A copy this helper made goes only while the file it was made from is still there, the same to the last byte.
                if (-not [PixelRelay.Files]::There($p[1]) -or -not [PixelRelay.Files]::Same($p[1], $p[2])) { throw 'The file it was copied from has changed or gone, so the copy stays.' }
                [PixelRelay.Files]::Delete($p[2])
            }
            $back++
        } catch { $kept += $line; Field 'Not undone' ($p[2] + '  (' + $_.Exception.Message + ')') 'Yellow' }
    }
    foreach ($f in $folders) { [PixelRelay.Files]::DropEmpty($f) }
    if ($kept.Count) { [Array]::Reverse($kept); [IO.File]::WriteAllLines($undoFile, [string[]]$kept, $utf8) } else { [IO.File]::Delete($undoFile) }
    Heading 'Undo result' 'Green'; Field 'Files restored' $back; Field 'Not restored' $kept.Count
}

Write-Host ''; Write-Host 'PixelRelay: organize games for RomM' -ForegroundColor White
if ($opt.Undo) {
    if (-not (Test-Path -LiteralPath $undoFile)) { Stop-Here 'No previous run to undo.' }
    if (Ask-Yes 'Undo the previous run?') { Undo-Last }
    exit 0
}
if ($asks -and (Test-Path -LiteralPath $undoFile)) {
    $when = (Get-Item -LiteralPath $undoFile).LastWriteTime.ToString('d MMM yyyy, HH:mm'); $count = @([IO.File]::ReadAllLines($undoFile, $utf8) | Where-Object { $_ -match '^(move|copy)\t' }).Count
    Heading 'Previous run'; Field 'Date' $when; Field 'Files moved' $count
    Write-Host ''; if (Pick-Key 'Press Enter to start a new run, or type U to undo the previous run' 'u') { Undo-Last; exit 0 }
}

# ---- 1: where from, and where to ----
Step 'Step 1 of 5: Select folders'
$sources = @($opt.Source)
if (-not $sources.Count) {
    Say 'Select the folders that contain your games. A folder window will open.'
    Write-Host ''
    Say '   1. Click a main folder once, for example "PlayStation 1". You do not need to open it.'
    Say '   2. To select more than one folder, hold Ctrl and click each one.'
    Say '   3. Click Select Folder.'
    Write-Host ''
    Say 'All subfolders are included automatically.'
    Write-Host ''
    while ($true) {
        $picked = @(Pick-Folders 'Select your main game folders. Subfolders are included.' $true); $sources += $picked
        foreach ($one in $picked) { Field 'Selected' $one 'White' }
        if (-not $picked.Count -or $opt.Yes -or -not (Pick-Key 'Press Enter to continue, or type A to add more folders' 'a')) { break }
    }
    if (-not $sources.Count) { Stop-Here 'No folder selected. Nothing was changed.' 0 }
}
$library = $opt.Library
if (-not $library) {
    $library = 'C:\RomM\library\roms'
    $is = Test-Path -LiteralPath $library; if ($is) { Write-Host ''; Say 'Your games will be moved to this RomM folder:'; Say ('   ' + $library) 'White'; $is = Ask-Yes 'Is this the correct folder?' }
    if (-not $is) { $library = @(Pick-Folders "Select RomM's games folder (named roms)" $false)[0]; Field 'RomM folder' $library 'White' }
    if (-not $library) { Stop-Here 'No folder selected. Nothing was changed.' 0 }
}
$library = Full $library
foreach ($in in @('library\roms', 'roms')) { if ((Split-Path -Leaf $library) -ne 'roms' -and (Test-Path -LiteralPath (Join-Path $library $in))) { $library = Join-Path $library $in } }
if (-not (Test-Path -LiteralPath $library -PathType Container)) { Stop-Here "Folder not found: $library" }
if ((Split-Path -Leaf $library) -ne 'roms') { Stop-Here "Not a RomM games folder (must be named roms): $library" }
# A folder inside another that was chosen is looked through once.
$sources = @($sources | ForEach-Object { Full $_ } | Sort-Object { $_.Length }, { $_ } -Unique); $kept = @()
foreach ($s in $sources) {
    if (-not (Test-Path -LiteralPath $s -PathType Container)) { Stop-Here "Folder not found: $s" }
    if (($s + '\').StartsWith($library + '\', 'OrdinalIgnoreCase')) { Stop-Here "Folder is already inside RomM: $s" }
    if ($s.TrimEnd('\') -eq $env:SystemDrive) { Stop-Here 'Whole Windows drive not supported. Select a folder.' }
    if (-not @($kept | Where-Object { ($s + '\').StartsWith($_.TrimEnd('\') + '\', 'OrdinalIgnoreCase') }).Count) { $kept += $s }
}
$sources = $kept

# ---- 2 and 3: look, and say what has to be put right first. Once it is, look again ----
$fixes = @(
    @('Extract these archives', 'archive to extract|more than one game', @('Emulators cannot open these archives.', 'Extract each one into the folder it is in. If you have already extracted it, you can ignore it.')),
    @('Change these file endings', 'another ending', @('The ending does not match what is in the file, so emulators will not open it.', 'Rename each file so that it has the correct ending.')),
    @('Decrypt these discs', 'encrypted', @('Emulators cannot open an encrypted PlayStation 3 disc.', 'Decrypt each one with the tool and the key you have for it.')),
    @('Add the missing files', '^names (a|no)|was not found', @('A playlist names a disc that is not there, or an update or DLC has no game.', 'Put the missing file in the same folder as the file listed here.')),
    @('Replace these files', 'damaged|is empty|be read$', @('These files are empty or damaged.', 'Get a new copy of each one.')),
    @('Check access to these files', 'be opened', @('These files could not be opened.', 'Close any program that is using them.')),
    @('Check these files', 'different consoles|same name|there twice|whether it is', @('It is not clear which game these files belong to.', 'Put each game, with its own updates and DLC, in a folder of its own.'))
)
function Show-Fix([string]$title, $text, $titles, $rows) {
    $rows = @($rows); Heading "$title ($($rows.Count))" 'Yellow'; foreach ($t in $text) { Say ('   ' + $t) }
    $w = @(56, 28, 16); Row $w $titles 'DarkGray'; foreach ($x in ($rows | Select-Object -First 6)) { Row $w $x.Cells }; if ($rows.Count -gt 6) { Row $w @("(+$($rows.Count - 6) more)") }
}
function Words([string]$name) { return @([regex]::Matches(($name -replace '\([^)]*\)|\[[^\]]*\]', ' ').ToLowerInvariant(), '[\p{L}\p{N}]{2,}') | ForEach-Object { $_.Value }) }
function Show-Fixes {
    $n = 0
    foreach ($fix in $fixes) {
        $of = @($games | Where-Object { $_.Why -match $fix[1] }); if (-not $of.Count) { continue }; $n += $of.Count
        if ($fix[1] -eq 'another ending') { Show-Fix $fix[0] $fix[2] @('File', 'Detected console', 'Correct ending') @($of | ForEach-Object { $b = @($_.Files | Where-Object { $_.Fit -and $_.What -eq 'g' -or $_.Pack })[0]; if (-not $b) { $b = $_.First }; @{ Cells = @($b.Name, $label[$_.Console], ('.' + $b.Fit)) } }) }
        else { Show-Fix $fix[0] $fix[2] @('File', 'Folder') @($of | ForEach-Object { @{ Cells = @($_.First.Name, (Split-Path -Leaf $_.First.Folder)) } }) }
    }
    # These can move as they are.
    $own = @($games | Where-Object { $_.Console -and -not $_.Why -and -not $_.Alone -and $_.First.Kind -ge 0 })
    $named = @($own | Where-Object { $a = Words $_.Name; $b = Words $_.First.Stem; $b.Count -gt $a.Count -and -not @($a | Where-Object { $_ -in $b -or ($b -join '').Contains($_) -or $_.Contains($b -join '') }).Count })
    if ($named.Count) { $n += $named.Count; Show-Fix 'Rename these folders' @('Recommended. RomM uses the folder name to find the cover and details of a game.', 'Rename each folder to the name of its game.') @('Game', 'Folder') @($named | ForEach-Object { @{ Cells = @($_.First.Stem, $_.Name) } }) }
    $many = @($own | Where-Object { @($_.Files | Where-Object { $_.Kind -eq 1 }).Count -gt 1 })
    if ($many.Count) { $n += $many.Count; Show-Fix 'Keep only the newest update' @('Recommended. These games have more than one update, and only the newest is needed.', 'Move the others out of the folder.') @('Game', 'Folder', 'Updates') @($many | ForEach-Object { @{ Cells = @($_.First.Stem, (Split-Path -Leaf $_.First.Folder), @($_.Files | Where-Object { $_.Kind -eq 1 }).Count) } }) }
    return $n
}
while ($true) {
    Step 'Step 2 of 5: Scan'
    $all = New-Object 'System.Collections.Generic.List[PixelRelay.Found]'
    foreach ($s in $sources) {
        if (-not (Test-Path -LiteralPath $s -PathType Container)) { Stop-Here "Folder not found: $s" }
        foreach ($entry in [PixelRelay.Sort]::Walk($s, $library)) {
            if ($null -eq $entry[1]) { Field 'Not readable' $entry[0] 'Yellow'; continue }
            $all.Add([PixelRelay.Look]::File($entry[0], $s, [long]$entry[1]))
            if ($all.Count % 250 -eq 0) { Write-Host ("`r$($all.Count) files") -NoNewline }
        }
    }
    Write-Host "`r" -NoNewline; Field 'Files scanned' $all.Count
    if (-not $all.Count) { Stop-Here ('No files found: ' + ($sources -join ', ')) 0 }
    $games = @([PixelRelay.Sort]::Games($all))
    Step 'Step 3 of 5: Fix problems'
    if (-not (Show-Fixes)) { Say 'No problems found.' 'Green'; break }
    if (-not $asks) { break }
    Write-Host ''; Say 'Fix these before you continue. This window can stay open while you do.' 'White'
    Say '   - To scan again after fixing them, press Enter.'
    Say '   - To continue without fixing them, type C. Files with a problem will stay where they are,'
    Say '     except those marked Recommended.'
    if (Pick-Key 'Press Enter to scan again, or type C to continue' 'c') { break }
}

# ---- 4: ask about what could not be told ----
$open = @($games | Where-Object { -not $_.Console -and $_.Why -match 'which console|looked into' } | Group-Object { $_.First.Folder })
if ($open.Count -and $asks) { Step 'Step 4 of 5: Identify the console'; Say 'The console could not be detected for the files below. Enter the console for each folder.' }
foreach ($group in $open) {
    $folder = $group.Name; $root = $group.Group[0].First.Root; $says = $null
    foreach ($a in $opt.Answer) { $k, $v = $a.Split('=', 2); if ((Full (Join-Path $root $k)) -eq $folder) { $says = Get-Console $v $true } }
    if ($asks) {
        $guess = $null; for ($p = $folder; $p.Length -ge $root.Length -and -not $guess; $p = Split-Path -Parent $p) { $guess = Get-Console (Split-Path -Leaf $p) $false; if ($p -eq $root) { break } }
        Write-Host ''; Field 'Folder' $folder 'White'; Field 'Files' $group.Count
        Field 'Examples' ((@($group.Group | Select-Object -First 3 | ForEach-Object { $_.First.Name })) -join ', '); Field 'Suggested' $(if ($guess) { $label[$guess] } else { '-' })
        while ($true) {
            $typed = Read-Host $(if ($guess) { "   Type Y for $($label[$guess]), type another console, or press Enter to skip" } else { '   Type the console, or press Enter to skip' })
            Log ("$folder -> $typed")
            if (-not $typed.Trim()) { break }
            $says = if ($guess -and $typed -match '^\s*y(es)?\s*$') { $guess } else { Get-Console $typed $true }
            if ($says) { break }
            Say "   `"$typed`" is not a recognized console. Use one of these names:" 'Yellow'; Say ('   ' + (($consoles | ForEach-Object { $_[0] }) -join ', '))
        }
    }
    if ($says) { foreach ($g in $group.Group) { $g.Console = $says; $g.Why = [PixelRelay.Look]::Check($g) } }
}

# ---- 5: the plan ----
$folderOf = @{}; $there = @{}; $keys = @{}; $sizes = @{}; $moves = New-Object System.Collections.ArrayList
# A game is told by what is in its files, whatever they are called. A playlist or a disc sheet only names the others.
function Is-List([string]$path) { return [IO.Path]::GetExtension($path) -in '.m3u', '.cue', '.gdi' }
function Keep-Game([string]$c, [string]$name, $files, [bool]$new) {
    $files = @($files | Where-Object { -not (Is-List $_.Path) }); if (-not $files.Count) { return }
    $game = [pscustomobject]@{ Name = $name; Files = $files; New = $new; Whole = $true }
    foreach ($size in @($files | ForEach-Object { $_.Size } | Select-Object -Unique)) { $k = "$c|$size"; if (-not $sizes.ContainsKey($k)) { $sizes[$k] = New-Object System.Collections.ArrayList }; [void]$sizes[$k].Add($game) }
}
function Find-Same([string]$c, $files) {
    # The game that has these very files, there or on its way there. Where games have updates and DLC, it may have more: RomM keeps
    # those with it. One that has the game itself and not all that is with it here is then given too, as not whole. One that cannot be read is not known to be the same.
    $files = @($files | Where-Object { -not (Is-List $_.Path) }); if (-not $files.Count) { return $null }
    $part = $null; $adds = $c -in 'switch', '3ds'
    foreach ($one in @($sizes["$c|$($files[0].Size)"])) {
        if (-not $one) { continue }
        $left = New-Object System.Collections.ArrayList; foreach ($f in $one.Files) { [void]$left.Add($f) }
        $n = 0
        foreach ($f in $files) { $hit = $null; foreach ($o in $left) { if ($o.Size -eq $f.Size) { try { if ([PixelRelay.Files]::Same($f.Path, $o.Path)) { $hit = $o; break } } catch { } } }; if ($hit) { $n++; $left.Remove($hit) } elseif ($n -eq 0) { break } }
        if ($n -eq $files.Count -and ($adds -or -not $left.Count)) { return $one }
        if ($adds -and $n -gt 0 -and -not $part) { $part = [pscustomobject]@{ Name = $one.Name; New = $one.New; Whole = $false } }
    }
    return $part
}
function Open-Console([string]$c) {
    # The library's own folder for a console, and what is in it.
    if ($folderOf.ContainsKey($c)) { return }
    $names = @($consoles | Where-Object { $_[0] -eq $c } | ForEach-Object { @($_[0]) + @($_ | Select-Object -Skip 2) } | Where-Object { $_ -notin $notFolders -and $_ -notmatch ' ' })
    $have = @(Get-ChildItem -LiteralPath $library -Directory -Force | Where-Object { $_.Name -in $names })
    $pick = @($have | Sort-Object { [Array]::IndexOf($names, $_.Name.ToLowerInvariant()) } | Select-Object -First 1)
    $folderOf[$c] = Join-Path $library $(if ($pick.Count) { $pick[0].Name } else { $c })
    $set = New-Object 'System.Collections.Generic.HashSet[string]' ([StringComparer]::OrdinalIgnoreCase); $there[$c] = $set
    foreach ($dir in $have) { foreach ($e in (New-Object IO.DirectoryInfo ([PixelRelay.Files]::Long($dir.FullName))).GetFileSystemInfos()) {
        $isDir = ($e.Attributes -band [IO.FileAttributes]::Directory) -ne 0
        [void]$set.Add($(if ($isDir) { $e.Name } else { [IO.Path]::GetFileNameWithoutExtension($e.Name) }))
        if ($isDir) { Keep-Game $c $e.Name @([PixelRelay.Sort]::Walk((Join-Path $dir.FullName $e.Name), '') | Where-Object { $_[1] } | ForEach-Object { [pscustomobject]@{ Path = $_[0]; Size = [long]$_[1] } }) $false }
        else { Keep-Game $c $e.Name @([pscustomobject]@{ Path = (Join-Path $dir.FullName $e.Name); Size = [long]$e.Length }) $false }
        if (-not $isDir -and $e.Extension -eq '.zip') { try { $in = @([PixelRelay.Look]::List($e.FullName) | Where-Object { $_.Item3 -gt 0 }); if ($in.Count -eq 1) { $keys["$c|$($in[0].Item2)|$($in[0].Item3)"] = $e.Name } } catch { } }
    } }
}
# What this run itself puts there, to tell a second copy from a game RomM has.
$new = New-Object 'System.Collections.Generic.HashSet[string]' ([StringComparer]::OrdinalIgnoreCase)
foreach ($g in $games) {
    if (-not $g.Console -or $g.Why) { continue }
    $c = $g.Console; Open-Console $c
    $name = if ($g.Alone) { $g.First.Stem } else { $g.Name }
    if ($g.First.Key -and $keys.ContainsKey($g.First.Key)) { $g.Why = $(if ($new.Contains($g.First.Key)) { 'is a second copy of ' } else { 'is the same game as ' }) + $keys[$g.First.Key]; continue }
    # The game itself first, then what is with it.
    $same = Find-Same $c (@($g.First) + @($g.Files | Where-Object { $_ -ne $g.First }))
    if ($same -and -not $same.Whole) { $g.Why = 'is there already without some of its files, as ' + $same.Name; continue }
    if ($same) { $g.Why = $(if ($same.New) { 'is a second copy of ' } else { 'is the same game as ' }) + $same.Name; continue }
    # Another game under a name that is taken: nothing is renamed here, so that is left to the user.
    if (-not $there[$c].Add($name)) { $g.Why = 'a different game there has its name'; continue }
    Keep-Game $c $name $g.Files $true; if ($g.First.Key) { $keys[$g.First.Key] = $g.First.Name; [void]$new.Add($g.First.Key) }
    $base = if ($g.Alone) { $folderOf[$c] } else { Join-Path $folderOf[$c] $name }
    foreach ($f in $g.Files) { [void]$moves.Add([pscustomobject]@{ File = $f; To = $base + '\' + $(if ($g.Alone) { $f.Name } else { $g.To[$f] }); Copy = ([IO.Path]::GetPathRoot($f.Path) -ne [IO.Path]::GetPathRoot($library)) }) }
}
$go = @($games | Where-Object { $_.Console -and -not $_.Why }); $have = @($games | Where-Object { $_.Why -match 'same game as' }); $twice = @($games | Where-Object { $_.Why -match '^is a second copy' }); $stay = @($games | Where-Object { $_.Why -and $_.Why -notmatch 'same game as|^is a second copy' }); $not = @($all | Where-Object { $_.What -eq 'n' })
$copied = @($moves | Where-Object { $_.Copy }); $need = [long]0; foreach ($m in $copied) { $need += $m.File.Size }

# Every file, for the record. It is not for reading: the user is shown the few lines below.
$text = New-Object System.Collections.Generic.List[string]
foreach ($m in $moves) { $text.Add('PLAN  ' + $m.File.Path + '  ->  ' + $m.To) }
foreach ($g in $have + $twice) { foreach ($f in $g.Files) { $text.Add('HAVE  ' + $f.Path + '  ' + $g.Why) } }
foreach ($f in $not) { $text.Add('NOT A GAME  ' + $f.Path) }
[IO.File]::AppendAllLines($logFile, $text, $utf8)

# What the user's own folders say otherwise. The file decides; this is only what is worth a look.
$odd = New-Object System.Collections.ArrayList; $named = @{}
foreach ($g in $go) {
    $b = $g.First; $folder = $b.Folder
    if (-not $named.ContainsKey($folder)) {
        $n = $null; for ($p = $folder; $p.Length -ge $b.Root.Length -and -not $n; $p = Split-Path -Parent $p) { $n = Get-Console (Split-Path -Leaf $p) $false; if ($p -eq $b.Root) { break } }
        $named[$folder] = $n
    }
    # A folder of the game's own is named after the game, not after a console.
    if ($named[$folder] -and $named[$folder] -ne $g.Console -and ($g.Alone -or $g.Name -ne (Split-Path -Leaf $folder))) { [void]$odd.Add([pscustomobject]@{ Game = $g; Set = "$folder|$($g.Console)"; Yours = $label[$named[$folder]]; Is = $label[$g.Console] }) }
}
function Show-Rows([int[]]$widths, $titles, $sets, [scriptblock]$cells) {
    # A few rows at the most, the largest first.
    Row $widths $titles 'DarkGray'; $sets = @($sets); foreach ($set in ($sets | Select-Object -First 6)) { Row $widths (& $cells $set) }
    if ($sets.Count -gt 6) { $more = 0; foreach ($set in ($sets | Select-Object -Skip 6)) { $more += $set.Count }; Row $widths @("(+$more more)") }
}
function Sum-Size($list) { $n = [long]0; foreach ($g in $list) { $n += $g.Size }; return Show-Size $n }
function Count-Files($list) { $n = 0; foreach ($g in $list) { $n += $g.Files.Count }; return $n }

Step 'Step 5 of 5: Review'
# Every file that was scanned is in one of these rows, always the same ones, so they add up to the total.
$haveFiles = Count-Files $have; $twiceFiles = Count-Files $twice; $stayFiles = Count-Files $stay; $verb = $(if ($copied.Count -and $copied.Count -eq $moves.Count) { 'copy' } else { 'move' })
$w = @(28, -7, -7, -10)
Heading 'Summary'
Row $w @('Status', 'Games', 'Files', 'Size') 'DarkGray'
Row $w @("Safe to $verb", $go.Count, $moves.Count, (Sum-Size $go)) 'White'
Row $w @('Already in RomM', $have.Count, $haveFiles, (Sum-Size $have))
Row $w @('Duplicate', $twice.Count, $twiceFiles, (Sum-Size $twice))
Row $w @('Action needed', '-', $stayFiles, (Sum-Size $stay)) $(if ($stayFiles) { 'Yellow' } else { 'Gray' })
Row $w @('Not a game', '-', ($all.Count - $moves.Count - $haveFiles - $twiceFiles - $stayFiles), (Sum-Size $not))
Row $w @('Total', '-', $all.Count, (Sum-Size $all)) 'White'
if ($go.Count) {
    Heading 'By console'
    Row ($w + 16) @('Console', 'Games', 'Files', 'Size', 'RomM folder') 'DarkGray'
    foreach ($set in ($go | Group-Object Console | Sort-Object Count -Descending)) { Row ($w + 16) @($label[$set.Name], $set.Count, (Count-Files $set.Group), (Sum-Size $set.Group), (Split-Path -Leaf $folderOf[$set.Name])) }
}
if ($odd.Count) {
    Heading "Check these games ($($odd.Count))" 'Yellow'
    Say '   The detected console is different from the folder the game is in. The detected console will be used.'
    Show-Rows @(44, 26, 26) @('Game', 'Your folder', 'Detected console') ($odd | Group-Object Set | Sort-Object Count -Descending) { param($x) $n = $x.Group[0].Game.First.Stem; if ($x.Count -gt 1) { $n = $(if ($n.Length -gt 34) { $n.Substring(0, 32) + '..' } else { $n }) + " (+$($x.Count - 1))" }; @($n, $x.Group[0].Yours, $x.Group[0].Is) }
}
if ($stay.Count) {
    Heading "Action needed ($stayFiles)" 'Yellow'
    Say '   These files did not pass every check, so they will stay where they are.'
    Show-Rows @(28, -6, 28, 32) @('Folder', 'Files', 'Reason', 'Example') ($stay | Group-Object { $_.First.Folder + '|' + (Reason $_.Why) } | Sort-Object Count -Descending) { param($x) @((Split-Path -Leaf $x.Group[0].First.Folder), (Count-Files $x.Group), (Reason $x.Group[0].Why), $x.Group[0].First.Name) }
    # Only what is left for the user is written in a list of its own.
    $text = New-Object System.Collections.Generic.List[string]; $text.Add('ACTION NEEDED'); $text.Add("RomM folder: $library")
    foreach ($set in ($stay | Group-Object { $_.First.Folder })) { $text.Add(''); $text.Add("Folder: $($set.Name)"); foreach ($g in $set.Group) { foreach ($f in $g.Files) { $text.Add('   ' + (Reason $g.Why).PadRight(30) + $f.Path.Substring($set.Name.TrimEnd('\').Length).TrimStart('\') + $(if ($g.Why -match 'another ending' -and $f.Fit) { "   -> .$($f.Fit) ($($label[$g.Console]))" })) } } }
    [IO.File]::WriteAllLines($leftFile, $text, $utf8); Say "   The full list is saved in $(Split-Path -Leaf $leftFile)."
} else { [IO.File]::Delete($leftFile) }
if ($opt.Preview -or -not $go.Count) { Write-Host ''; Say $(if ($go.Count) { 'Preview only. No files were moved.' } else { 'There are no new games to move.' }) 'White'; exit 0 }
Heading "Safe to $verb" 'Green'
Say "   $(if ($go.Count -eq 1) { 'This game' } else { "All $($go.Count) games" }) passed every check:"
Point 'The console is known.'
Point 'Emulators for that console can open this type of file.'
Point 'Discs, updates and DLC are together with their game.'
Point 'RomM does not have the game yet.'
Say '   The games are not played as part of this, so a faulty copy can still pass.'
Heading "Before you $verb" 'Yellow'
if ($verb -eq 'copy') { Point 'Your games are on another drive, so they will be copied. The originals will stay where they are.' } else {
    Point 'Your games will be moved, not copied. They will no longer be in their current folders.'
    if ($copied.Count) { Point "$($copied.Count) files are on another drive. These will be copied, and the originals will stay." }
}
Point 'You can undo only the most recent run. Once you move more games, this run can no longer be undone.'
Point 'No files will be renamed, overwritten or deleted.'
if ($copied.Count) {
    try { $free = (New-Object IO.DriveInfo ([IO.Path]::GetPathRoot($library))).AvailableFreeSpace; Point "Copying needs $(Show-Size $need). $(Show-Size $free) is free."; if ($need + 1GB -gt $free) { Stop-Here 'Not enough free space. Nothing was moved.' } } catch [System.ArgumentException] { }
}
Write-Host ''
if (-not (Ask-Yes "$($verb.Substring(0, 1).ToUpperInvariant() + $verb.Substring(1)) $($go.Count) $(if ($go.Count -eq 1) { 'game' } else { 'games' })?")) { Write-Host ''; Say 'Canceled. No files were moved.' 'White'; exit 0 }

# ---- do it. What was done is written down before the next file, so it can be undone from anywhere ----
# The record of the run before is replaced by the first file that goes, and not before: a run that moves nothing leaves it.
$done = 0; $failed = 0; $made = @(); $begun = $false
function Write-Undo([string]$line) { if ($script:begun) { [IO.File]::AppendAllText($undoFile, $line, $utf8) } else { [IO.File]::WriteAllText($undoFile, $line, $utf8) }; $script:begun = $true }
foreach ($m in $moves) {
    try {
        $new = @(); for ($p = Split-Path -Parent $m.To; $p.Length -gt $library.Length -and -not [IO.Directory]::Exists([PixelRelay.Files]::Long($p)); $p = Split-Path -Parent $p) { $new = @($p) + $new }
        foreach ($p in $new) { [PixelRelay.Files]::MakeFolder($p); $made += "folder`t$p`r`n" }
        if ($m.Copy) { [PixelRelay.Files]::Copy($m.File.Path, $m.To) } else { [PixelRelay.Files]::Move($m.File.Path, $m.To) }
        Write-Undo (($made -join '') + $(if ($m.Copy) { 'copy' } else { 'move' }) + "`t$($m.File.Path)`t$($m.To)`r`n"); $done++; $made = @()
        if ($done % 25 -eq 0) { Write-Host ("`r$done of $($moves.Count) files") -NoNewline }
    } catch {
        # A folder made for a file that then could not go is let go of again.
        for ($i = $made.Count - 1; $i -ge 0; $i--) { [PixelRelay.Files]::DropEmpty($made[$i].Trim().Split("`t")[1]) }; $made = @()
        $failed++; Write-Host ''; Field 'Failed' "$($m.File.Path)  ($($_.Exception.Message))" 'Yellow' }
}
Write-Host "`r" -NoNewline
Heading 'Result' 'Green'
Field $(if ($verb -eq 'copy') { 'Files copied' } else { 'Files moved' }) $done
Field 'Failed' $failed $(if ($failed) { 'Yellow' } else { 'Gray' })
Heading 'Next steps'
$romm = Find-RomM
if ($romm.Address) {
    Say "   RomM is running on this PC, at $($romm.Address)"
    Say '   1. Open RomM and sign in.'
} elseif ($romm.Starter) {
    Say "   RomM did not answer at $($romm.Tried)"
    Say "   1. Double-click $($romm.Starter) to start it."
} elseif ($romm.Settings) {
    Say "   RomM did not answer at $($romm.Tried)"
    Say '   1. Open Docker Desktop and start RomM there.'
} else { Say '   1. Open RomM in your browser, at the address you use for it.' }
Say '   2. Choose Scan. Your games appear in RomM once it has finished.'
if ($done -and (Add-Shortcut $(if ($romm.Address) { $romm.Address } else { $romm.Tried }))) { Write-Host ''; Say 'To open RomM later, use the RomM shortcut on your Desktop.' 'Green' }
Write-Host ''
Say 'To undo this run, type U now. After you close this window, you can still undo it:'
Say "open $(Split-Path -Leaf $env:PR_SELF) again and type U when asked."
if ($asks -and $done) {
    Write-Host ''
    if (Pick-Key $(if ($romm.Address) { 'Press Enter to open RomM, or type U to undo' } else { 'Press Enter to finish, or type U to undo' }) 'u') { Undo-Last }
    elseif ($romm.Address) { Start-Process $romm.Address }
}
exit 0
