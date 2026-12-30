// The drives somebody plugs in, by their names, and what kind of place a folder is. Nothing on a drive is looked into for that.
using System;
using System.Collections.Generic;
using System.IO;
using System.Runtime.InteropServices;
using Microsoft.Win32.SafeHandles;

namespace PixelRelayHelper
{
    /// <summary>A USB drive that is connected.</summary>
    public sealed class Stick { public string Name, Root; }

    public enum Place0 { ThisPc, Usb, Network }

    public static class Drives
    {
        [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode)] static extern SafeFileHandle CreateFileW(string name, uint access, uint share, IntPtr security, uint how, uint flags, IntPtr like);
        [DllImport("kernel32.dll", SetLastError = true)] static extern bool DeviceIoControl(SafeFileHandle of, uint what, int[] ask, int askSize, byte[] said, int size, out int got, IntPtr later);

        /// <summary>Whether a drive hangs on a USB cable. A large one calls itself a fixed drive, so its connection is asked for, which needs no right to anything.</summary>
        static bool OnUsb(DriveInfo drive)
        {
            if (drive.DriveType == DriveType.Removable) return true; if (drive.DriveType != DriveType.Fixed) return false;
            using (SafeFileHandle at = CreateFileW(@"\\.\" + drive.Name.TrimEnd('\\'), 0, 3, IntPtr.Zero, 3, 0, IntPtr.Zero)) { byte[] said = new byte[1024]; int got; return !at.IsInvalid && DeviceIoControl(at, 0x2D1400, new int[3], 12, said, said.Length, out got, IntPtr.Zero) && got >= 32 && BitConverter.ToInt32(said, 28) == 7; }
        }

        /// <summary>Those that are connected now. A card reader without a card has nothing to show.</summary>
        public static List<Stick> Look()
        {
            List<Stick> all = new List<Stick>();
            foreach (DriveInfo one in DriveInfo.GetDrives()) try { if (!OnUsb(one) || !one.IsReady) continue; string letter = one.Name.TrimEnd('\\'); all.Add(new Stick { Name = (one.VolumeLabel.Length == 0 ? "USB drive" : one.VolumeLabel) + " (" + letter + ")", Root = one.Name }); } catch (IOException) { } catch (UnauthorizedAccessException) { }
            return all;
        }

        public static Place0 Of(string folder)
        {
            if (!Whose.Of(folder).ThisPc || folder.StartsWith(@"\\")) return Place0.Network;
            try { return OnUsb(new DriveInfo(Path.GetPathRoot(folder))) ? Place0.Usb : Place0.ThisPc; } catch (ArgumentException) { return Place0.ThisPc; } catch (IOException) { return Place0.ThisPc; }
        }
    }
}
