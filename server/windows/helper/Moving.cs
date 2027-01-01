// Moving games: a copy like any other, and only then the original goes. This is the one place where a file of the player's is ever
// deleted. The rules, game by game:
//   1. Its files are held from before they are read until they are deleted, so that nobody changes them in between.
//   2. Each is copied under a name for what is not finished, and the copy is read again from the drive itself and compared.
//   3. Only when all its files are the same does the copy get the game's name, and that is written through to the drive.
//   4. Only then are the originals deleted. An original never gets another name and never lies in a folder that may be dropped.
// So at any moment, also when the PC goes off, each game is whole in the old place, in the new one, or in both.
using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Security.Cryptography;
using System.Text;
using Microsoft.Win32.SafeHandles;

namespace PixelRelayHelper
{
    public static class Moving
    {
        /// <summary>For the tests: told at each step, to break it off there.</summary>
        internal static Action<string> Step = delegate { };

        // ---- where it is offered ----

        /// <summary>Whether both are on drives of this PC, a USB drive among them, and nothing of it is in OneDrive: a move out of that takes the games off every PC.</summary>
        public static bool May(IEnumerable<string> folders, string server) { return Drives.Of(server) != Place0.Network && folders.All(f => !Places.IsHandheld(f) && Drives.Of(f) != Place0.Network && !PcSetup.InOneDrive(f)); }

        [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode)] static extern bool GetVolumePathNameW(string path, StringBuilder volume, int length);
        [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode)] static extern bool GetVolumeNameForVolumeMountPointW(string at, StringBuilder name, int length);
        static string Volume(string folder) { StringBuilder at = new StringBuilder(1024), name = new StringBuilder(64); return GetVolumePathNameW(folder, at, at.Capacity) && GetVolumeNameForVolumeMountPointW(at.ToString(), name, name.Capacity) ? name.ToString() : null; }
        /// <summary>Whether two folders are on one drive, by the name Windows itself has for it. Where that is not known they are not.</summary>
        public static bool OneDrive0(string a, string b) { string one = Volume(a); return one != null && one == Volume(b); }

        // ---- the files of one game ----

        /// <summary>The originals of a game, open: others may read them, and nobody can write to them or put another file in their place.</summary>
        public sealed class Held : IDisposable
        {
            readonly List<FileStream> open = new List<FileStream>();
            public Held(Move game) { try { foreach (Piece one in game.Pieces) open.Add(new FileStream(Files.Long(one.From), FileMode.Open, FileAccess.Read, FileShare.Read | FileShare.Delete, 1)); } catch { Dispose(); throw; } }
            public void Dispose() { foreach (FileStream one in open) one.Dispose(); open.Clear(); }
        }

        [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode)] static extern SafeFileHandle CreateFileW(string name, uint access, uint share, IntPtr security, uint how, uint flags, IntPtr like);
        [DllImport("kernel32.dll", SetLastError = true)] static extern bool ReadFile(SafeFileHandle from, IntPtr to, int size, out int got, IntPtr later);
        /// <summary>The SHA-256 of a file as the drive has it. Windows would else answer from its memory, where the copy still lies.</summary>
        public static byte[] OnDrive(string file, Action go)
        {
            const int size = 1 << 20; IntPtr all = Marshal.AllocHGlobal(size + 4096);
            try
            {
                // Read past Windows' memory a file has to go to a place that begins at a whole page.
                IntPtr at = new IntPtr((all.ToInt64() + 4095) & ~4095L); byte[] block = new byte[size]; using (SafeFileHandle from = CreateFileW(Files.Long(file), 0x80000000, 1, IntPtr.Zero, 3, 0x28000000, IntPtr.Zero)) using (SHA256 sha = new SHA256CryptoServiceProvider())
                {
                    if (from.IsInvalid) throw new IOException("not opened to compare", Marshal.GetHRForLastWin32Error());
                    while (true) { go(); int got; if (!ReadFile(from, at, size, out got, IntPtr.Zero)) { int why = Marshal.GetLastWin32Error(); if (why == 38) break; throw new IOException("not read to compare", unchecked((int)0x80070000 | why)); } Marshal.Copy(at, block, 0, got); sha.TransformBlock(block, 0, got, null, 0); /* Less than was asked for is the end: from there on no whole sector begins. */ if (got < size) break; }
                    sha.TransformFinalBlock(block, 0, 0); return sha.Hash;
                }
            }
            finally { Marshal.FreeHGlobal(all); }
        }

        [StructLayout(LayoutKind.Sequential)] struct About { public uint Attributes; public long Made, Read, Written; public uint Volume, SizeHigh, SizeLow, Names, High, Low; }
        [DllImport("kernel32.dll", SetLastError = true)] static extern bool GetFileInformationByHandle(SafeFileHandle of, out About about);
        /// <summary>Whether two paths lead to two files. Where that cannot be told the answer is no, and nothing is deleted.</summary>
        static bool AreTwo(string a, string b)
        {
            using (FileStream one = new FileStream(Files.Long(a), FileMode.Open, FileAccess.Read, FileShare.ReadWrite | FileShare.Delete)) using (FileStream two = new FileStream(Files.Long(b), FileMode.Open, FileAccess.Read, FileShare.ReadWrite | FileShare.Delete))
            { About x, y; return GetFileInformationByHandle(one.SafeFileHandle, out x) && GetFileInformationByHandle(two.SafeFileHandle, out y) && (x.Volume != y.Volume || x.High != y.High || x.Low != y.Low); }
        }

        /// <summary>
        /// The copy has the game's name: the originals go. Returns why one of them is still there, or null. Once this begins it is not
        /// stopped any more, and whatever goes wrong here leaves an original too many and never one too few.
        /// </summary>
        public static string Away(Move game, Held held, IEnumerable<string> chosen)
        {
            const string stays = "Copied \u00B7 Original in use"; bool all = true;
            try
            {
                Step("named"); foreach (Piece one in game.Pieces)
                {
                    string there = game.Folder ? Path.Combine(game.To, one.Below) : game.To; if (Files.Size(there) != one.Size || !AreTwo(one.From, there)) return stays;
                    // The new name is on the drive before the old file goes.
                    using (FileStream to = new FileStream(Files.Long(there), FileMode.Open, FileAccess.ReadWrite, FileShare.Read)) to.Flush(true);
                }
                Step("safe"); foreach (Piece one in game.Pieces) { all &= Drop(one.From); Step("deleted"); }
            }
            catch (IOException) { all = false; } catch (UnauthorizedAccessException) { all = false; }
            held.Dispose(); foreach (string folder in game.Pieces.Select(p => Path.GetDirectoryName(p.From)).Distinct(StringComparer.OrdinalIgnoreCase)) Emptied(folder, chosen); return all ? null : stays;
        }

        /// <summary>Deletes one original. Files that came from a CD are often marked as not to be written to; that is no reason to stay.</summary>
        static bool Drop(string file)
        {
            string at = Files.Long(file); FileAttributes was = File.GetAttributes(at); bool marked = (was & FileAttributes.ReadOnly) != 0; if (marked) File.SetAttributes(at, was & ~FileAttributes.ReadOnly);
            try { File.Delete(at); return true; } catch (IOException) { } catch (UnauthorizedAccessException) { } if (marked) File.SetAttributes(at, was); return false;
        }

        /// <summary>A folder that has nothing in it any more goes as well, up to the chosen one, which stays. Windows itself refuses to delete one that is not empty.</summary>
        static void Emptied(string folder, IEnumerable<string> chosen)
        {
            for (string at = folder; at != null && chosen.Any(c => at.TrimEnd('\\').StartsWith(c.TrimEnd('\\') + "\\", StringComparison.OrdinalIgnoreCase)); at = Path.GetDirectoryName(at)) try { Directory.Delete(Files.Long(at), false); } catch (IOException) { return; } catch (UnauthorizedAccessException) { return; }
        }
    }
}
