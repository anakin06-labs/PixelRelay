// The server's games folder on this PC: where it is, which places in it may be used, and how a file is put there.
// Every name that comes from a handheld goes through here before it is used as a place.
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Runtime.InteropServices;
using System.Text.RegularExpressions;

// Without this line Windows' own long form of a path (Files.Long) is refused.
[assembly: System.Runtime.Versioning.TargetFramework(".NETFramework,Version=v4.6.2")]

namespace PixelRelayHelper
{
    /// <summary>Which names may be used as places on this PC.</summary>
    public static class Names
    {
        /// <summary>What a game still arriving is named with. It gets its own name only once it is whole.</summary>
        public const string Partial = ".pixelrelay-partial";

        static readonly Regex Reserved = new Regex(@"^(CON|PRN|AUX|NUL|COM[0-9]|LPT[0-9])(\.|$)", RegexOptions.IgnoreCase | RegexOptions.CultureInvariant);
        static readonly Regex Folder = new Regex(@"\A[A-Za-z0-9][A-Za-z0-9._-]{0,63}\z", RegexOptions.CultureInvariant);

        /// <summary>A name that can only ever be one file in the folder it is put in.</summary>
        public static bool IsFile(string name)
        {
            if (string.IsNullOrEmpty(name) || name.Length > 240) return false;
            foreach (char c in name) if (c < ' ' || c == 127 || "<>:\"/\\|?*".IndexOf(c) >= 0) return false;
            if (name.EndsWith(" ") || name.EndsWith(".")) return false;
            return !Reserved.IsMatch(name) && !name.EndsWith(Partial, StringComparison.OrdinalIgnoreCase);
        }

        /// <summary>A file of a game that is a folder: names below that folder, with forward slashes.</summary>
        public static bool IsPart(string path)
        {
            if (string.IsNullOrEmpty(path) || path.Length > 400) return false;
            string[] pieces = path.Split('/');
            if (pieces.Length > 6) return false;
            foreach (string piece in pieces) if (!IsFile(piece)) return false;
            return true;
        }

        /// <summary>A console's folder name, as RomM writes it.</summary>
        public static bool IsConsole(string name) { return name != null && Folder.IsMatch(name) && !name.EndsWith(".") && IsFile(name); }

        /// <summary>Whether a folder of this name is a console's. Only for those one is made when the server has none yet.</summary>
        public static bool Known(string console) { return Consoles.OfFolder(console) != null; }
    }

    /// <summary>Windows' own way to look at, make and name files: also for long paths, and never over a file that is there.</summary>
    public static class Files
    {
        [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
        static extern bool MoveFileExW(string from, string to, int flags);
        [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
        static extern bool GetDiskFreeSpaceExW(string folder, out ulong free, out ulong total, out ulong totalFree);

        public static string Long(string path)
        {
            if (path.StartsWith(@"\\?\")) return path;
            return path.StartsWith(@"\\") ? @"\\?\UNC\" + path.Substring(2) : @"\\?\" + path;
        }

        /// <summary>Gives a file or folder its name. Fails when something of that name is there: nothing is ever replaced.</summary>
        public static void Name(string from, string to) { if (!MoveFileExW(Long(from), Long(to), 0)) throw new IOException("not named", Marshal.GetHRForLastWin32Error()); }

        public static bool IsFile(string path) { return File.Exists(Long(path)); }
        public static bool IsFolder(string path) { return Directory.Exists(Long(path)); }
        public static bool There(string path) { return IsFile(path) || IsFolder(path); }
        public static long Size(string path) { return new FileInfo(Long(path)).Length; }
        public static void MakeFolder(string path) { Directory.CreateDirectory(Long(path)); }
        /// <summary>For the tests: how one file takes the place of another.</summary>
        internal static Action<string, string> Replaces = (beside, file) => File.Replace(beside, file, null);
        /// <summary>
        /// Written beside it first, so that a file is never half there. What was written beside it does not stay when it cannot take its
        /// place, as long as the file itself is there: where Windows took that away and failed then, the one beside it is the only copy and stays.
        /// </summary>
        public static void Write(string file, string text)
        {
            MakeFolder(Path.GetDirectoryName(file)); string beside = file + ".new";
            try { File.WriteAllText(beside, text, new System.Text.UTF8Encoding(false)); if (File.Exists(file)) Replaces(beside, file); else File.Move(beside, file); }
            finally { try { if (File.Exists(beside) && File.Exists(file)) File.Delete(beside); } catch (IOException) { } catch (UnauthorizedAccessException) { } }
        }

        /// <summary>For the tests: told before a folder is asked for its room or for the right to write, as one that does not answer would hold that up.</summary>
        internal static Action<string> Asks = delegate { };
        /// <summary>For the tests: what is said of the room of a folder, in the place of what Windows says.</summary>
        internal static Func<string, long, long> Says = (folder, free) => free;
        [DllImport("mpr.dll", CharSet = CharSet.Unicode)] static extern int WNetGetConnectionW(string drive, System.Text.StringBuilder leads, ref int length);
        /// <summary>Where a drive's letter, as in "Z:", leads in the network, or null for a drive of this PC. The network is not asked.</summary>
        public static string Mapped(string drive) { int length = 1024; System.Text.StringBuilder leads = new System.Text.StringBuilder(length); return WNetGetConnectionW(drive, leads, ref length) == 0 && leads.Length > 0 ? leads.ToString() : null; }

        public static long Free(string folder)
        {
            Asks(folder);
            ulong free, total, all;
            if (!GetDiskFreeSpaceExW(folder.TrimEnd('\\') + "\\", out free, out total, out all)) return long.MaxValue;
            return Says(folder, (long)Math.Min(free, (ulong)long.MaxValue));
        }

        /// <summary>Drops what this program itself began and did not finish, and nothing else.</summary>
        public static void DropPartial(string path)
        {
            if (!path.EndsWith(Names.Partial, StringComparison.Ordinal)) return;
            try
            {
                if (IsFile(path)) File.Delete(Long(path));
                else if (IsFolder(path)) Directory.Delete(Long(path), true);
            }
            catch (IOException) { }
            catch (UnauthorizedAccessException) { }
        }
    }

    /// <summary>The server's games folder, in either of RomM's two layouts: roms\console, or console\roms.</summary>
    public sealed class GamesFolder
    {
        /// <summary>The folder the consoles are in, as the window shows it.</summary>
        public readonly string Root;
        /// <summary>True for console\roms.</summary>
        public readonly bool Inside;

        GamesFolder(string root, bool inside) { Root = root; Inside = inside; }

        /// <summary>One that is known from before. Whether it is there now is not looked at.</summary>
        public static GamesFolder Known(string root, bool inside) { return new GamesFolder(root, inside); }

        /// <summary>The games folder that belongs to a folder: itself, in it, or in its library. Null when there is none.</summary>
        public static GamesFolder Of(string folder)
        {
            if (string.IsNullOrEmpty(folder)) return null;
            try { folder = Path.GetFullPath(folder.Trim().Trim('"')); }
            catch (Exception) { return null; }
            if (folder.Length > 3) folder = folder.TrimEnd('\\');
            if (!Directory.Exists(folder)) return null;
            string name = Path.GetFileName(folder), above = Path.GetDirectoryName(folder);
            if (Same(name, "roms"))
            {
                // One console's own folder of the second layout was pointed at: the library is two folders up.
                if (above != null && Names.Known(Path.GetFileName(above)) && Path.GetDirectoryName(above) != null) return new GamesFolder(Path.GetDirectoryName(above), true);
                return new GamesFolder(folder, false);
            }
            string[] places = { folder, Path.Combine(folder, "library") };
            foreach (string one in places) if (Directory.Exists(Path.Combine(one, "roms"))) return new GamesFolder(Path.Combine(one, "roms"), false);
            foreach (string one in places) if (Any(one, delegate(string below) { return Directory.Exists(Path.Combine(below, "roms")); })) return new GamesFolder(one, true);
            return null;
        }

        /// <summary>
        /// Where the games go in a folder the player chose for them: the folder itself when it is named "roms", the "roms" it holds,
        /// or the one in its "library"; else a "roms" that the first game makes in it. Nothing further down is looked at, and nothing is made.
        /// </summary>
        public static GamesFolder In(string folder)
        {
            if (Same(Path.GetFileName(folder.TrimEnd('\\')), "roms")) return new GamesFolder(folder, false);
            foreach (string one in new[] { folder, Path.Combine(folder, "library") }) if (Directory.Exists(Path.Combine(one, "roms"))) return new GamesFolder(Path.Combine(one, "roms"), false);
            return new GamesFolder(Path.Combine(folder, "roms"), false);
        }

        static bool Same(string a, string b) { return string.Equals(a, b, StringComparison.OrdinalIgnoreCase); }

        static bool Any(string folder, Predicate<string> wanted)
        {
            try { foreach (string below in Directory.GetDirectories(folder)) if (wanted(below)) return true; }
            catch (IOException) { }
            catch (UnauthorizedAccessException) { }
            return false;
        }

        /// <summary>
        /// The folder of a console's games: the one of this name, else the one the library has for the same console under another
        /// of its names, else a new one with the server's own name, for a console this program knows. Null for any other name: a
        /// handheld never says where a folder is made.
        /// </summary>
        public string Console(string console, bool make)
        {
            if (!Names.IsConsole(console)) return null;
            Console known = Consoles.OfServerFolder(console); string at = null; int best = int.MaxValue;
            try
            {
                foreach (string one in Directory.GetDirectories(Root))
                {
                    string name = Path.GetFileName(one); int rank = Same(name, console) ? -1 : known != null && Consoles.OfServerFolder(name) == known ? Consoles.Rank(known, name) : int.MaxValue;
                    if (rank < best && (!Inside || Files.IsFolder(Path.Combine(one, "roms")))) { best = rank; at = one; }
                }
            }
            catch (IOException) { return null; }
            catch (UnauthorizedAccessException) { return null; }
            if (at == null && make) return MadeFor(console);
            if (at == null) return null;
            if (Inside) at = Path.Combine(at, "roms");
            return at;
        }

        string MadeFor(string console) { string at = Files.IsFolder(Root) ? New(console) : null; if (at != null) Files.MakeFolder(at); return at; }

        /// <summary>Where the folder of a console goes that the library has none for, or null for a name that is no console's.</summary>
        public string New(string console)
        {
            Console known = Names.IsConsole(console) ? Consoles.OfServerFolder(console) : null; if (known == null) return null;
            string at = Path.Combine(Root, known.OnServer); return Inside ? Path.Combine(at, "roms") : at;
        }

        /// <summary>What an earlier run began and did not finish is taken away, in every console's folder.</summary>
        public void DropPartials()
        {
            string[] consoles;
            try { consoles = Directory.GetDirectories(Root); } catch (IOException) { return; } catch (UnauthorizedAccessException) { return; }
            foreach (string one in consoles)
            {
                string folder = Inside ? Path.Combine(one, "roms") : one;
                try { foreach (string part in Directory.GetFileSystemEntries(folder, "*" + Names.Partial)) Files.DropPartial(part); }
                catch (IOException) { }
                catch (UnauthorizedAccessException) { }
            }
        }

        /// <summary>Whether this person may put something there. It is tried, with a folder that is gone again at once.</summary>
        public bool MayWrite()
        {
            Files.Asks(Root);
            string mine = Path.Combine(Root, ".helper" + Guid.NewGuid().ToString("N").Substring(0, 8) + Names.Partial);
            // One that is gone is not built up anew: that it is gone is said later, by its own word.
            if (!Files.IsFolder(Root)) return true; try { Directory.CreateDirectory(Files.Long(mine)); Directory.Delete(Files.Long(mine)); return true; } catch (UnauthorizedAccessException) { return false; } catch (IOException) { return !Files.IsFolder(Root); }
        }

        // ---- finding it ----

        /// <summary>The library folder a server's settings file names, or null. The file is only read.</summary>
        public static string Named(string settings)
        {
            Match match = Regex.Match(settings, @"^\s*-\s*""?([^""\r\n]+?):/romm/library""?\s*$", RegexOptions.Multiline);
            return match.Success ? match.Groups[1].Value.Replace('/', '\\') : null;
        }

        /// <summary>The library as people name it: the folder RomM is given, with the consoles' folders in it or in its folder roms.</summary>
        public string Library { get { return Inside ? Root : Path.GetDirectoryName(Root) ?? Root; } }

        /// <summary>Where RomM is opened in the browser on this PC, by the settings file beside the library, or null where that does not say it. The file is only read.</summary>
        public string Address()
        {
            string all = Settings(); if (all == null) return null; Match port = Regex.Match(all, @"^\s*-\s*[""']?(?:[0-9.]+:)?(\d{1,5}):8080[""']?\s*$", RegexOptions.Multiline); return all.Contains("rommapp/romm") && port.Success ? "http://localhost:" + port.Groups[1].Value : null;
        }
        /// <summary>What the settings file beside the library says, or null where there is none or it cannot be read. The file is only read.</summary>
        public string Settings()
        {
            for (string at = Library; at != null; at = Path.GetDirectoryName(at))
            {
                string settings = Path.Combine(at, "docker-compose.yml");
                try { if (File.Exists(settings)) return File.ReadAllText(settings); }
                catch (IOException) { return null; }
                catch (UnauthorizedAccessException) { return null; }
            }
            return null;
        }

        /// <summary>The games folder of a server whose settings file is in this folder, or null.</summary>
        public static GamesFolder Served(string folder)
        {
            try
            {
                string settings = Path.Combine(folder, "docker-compose.yml");
                if (!File.Exists(settings)) return null;
                string library = Named(File.ReadAllText(settings)) ?? "library";
                return Of(Path.IsPathRooted(library) ? library : Path.Combine(folder, library));
            }
            catch (IOException) { return null; }
            catch (UnauthorizedAccessException) { return null; }
            catch (ArgumentException) { return null; }
        }

        /// <summary>
        /// Looks for the server's games folder: where the set-up helper made the server, the folder RomM on Windows' own drive,
        /// and what Docker, when it is open, says of that server. Nothing is started and nothing is changed for it.
        /// </summary>
        public static GamesFolder Find()
        {
            string run = null;
            try { run = Microsoft.Win32.Registry.GetValue(@"HKEY_CURRENT_USER\Software\Microsoft\Windows\CurrentVersion\Run", "PixelRelayServer", null) as string; } catch (Exception) { }
            Match root = Regex.Match(run ?? "", "-Root \"([^\"]+)\"");
            GamesFolder found = root.Success ? Served(root.Groups[1].Value) : null;
            found = found ?? Served((Environment.GetEnvironmentVariable("SystemDrive") ?? "C:") + "\\RomM");
            if (found != null) return found;
            string settings = AskDocker();
            try { return settings == null ? null : Served(Path.GetDirectoryName(settings)); } catch (ArgumentException) { return null; }
        }

        /// <summary>The settings file the server was started from, as Docker remembers it. Docker is not started for this.</summary>
        static string AskDocker()
        {
            bool open = false;
            foreach (Process one in Process.GetProcesses()) using (one) { if (one.ProcessName.StartsWith("Docker Desktop") || one.ProcessName.StartsWith("com.docker.")) open = true; }
            if (!open) return null;
            string[] places = {
                Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles), @"Docker\Docker\resources\bin\docker.exe"),
                Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), @"Programs\DockerDesktop\resources\bin\docker.exe") };
            foreach (string place in places)
            {
                if (!File.Exists(place)) continue;
                string said = Said(place, "inspect --format \"{{index .Config.Labels \\\"com.docker.compose.project.config_files\\\"}}\" pixelrelay-romm");
                if (said != null && said.Trim().Length > 2) return said.Trim();
            }
            return null;
        }

        static string Said(string program, string arguments)
        {
            try
            {
                ProcessStartInfo info = new ProcessStartInfo(program, arguments) { UseShellExecute = false, CreateNoWindow = true, RedirectStandardOutput = true };
                using (Process process = Process.Start(info))
                {
                    System.Threading.Tasks.Task<string> said = process.StandardOutput.ReadToEndAsync();
                    if (!process.WaitForExit(8000)) { process.Kill(); return null; }
                    return process.ExitCode == 0 ? said.Result : null;
                }
            }
            catch (Exception) { return null; }
        }
    }
}
