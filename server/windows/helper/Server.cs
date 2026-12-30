// The server the games go to, wherever it runs: where it answers, which folder holds its games, and whose device it is on. What is
// remembered of a connected one is here as well, and how a server is asked without anybody waiting for it.
using System;
using System.Collections.Generic;
using System.IO;
using System.Net;
using System.Text;
using System.Threading;
using System.Web.Script.Serialization;

namespace PixelRelayHelper
{
    /// <summary>Whose device a folder is on, as far as its path says: this PC, or one in the network, by its name or without one.</summary>
    public sealed class Whose
    {
        public bool ThisPc; public string Name;

        public static Whose Of(string path) { return Of(path, Files.Mapped); }
        /// <summary>The second says where a drive's letter leads in the network, or null for a drive of this PC.</summary>
        public static Whose Of(string path, Func<string, string> mapped)
        {
            if (path.StartsWith(@"\\?\UNC\", StringComparison.OrdinalIgnoreCase)) path = @"\\" + path.Substring(8);
            if (!path.StartsWith(@"\\") && path.Length > 1 && path[1] == ':') path = mapped(path.Substring(0, 2)) ?? path;
            if (!path.StartsWith(@"\\") || path.StartsWith(@"\\?\")) return new Whose { ThisPc = true };
            // A folder that is reached over the web has more behind its name.
            string host = path.Substring(2).Split('\\')[0].Split('@')[0]; IPAddress number;
            if (IPAddress.TryParse(host, out number)) return new Whose { ThisPc = IPAddress.IsLoopback(number) };
            if (host.EndsWith(".ipv6-literal.net", StringComparison.OrdinalIgnoreCase)) return new Whose();
            // Windows shows its own Linux systems as devices of the network.
            string name = host.Split('.')[0]; foreach (string here in new[] { "localhost", "wsl", "wsl$", Environment.MachineName }) if (name.Equals(here, StringComparison.OrdinalIgnoreCase)) return new Whose { ThisPc = true };
            return new Whose { Name = name };
        }
    }

    public sealed class Server
    {
        /// <summary>Where RomM is opened in the browser, or null where that is not known.</summary>
        public readonly string Address;
        public readonly GamesFolder Folder; readonly Whose whose;
        public Server(string address, GamesFolder folder, Whose whose) { Address = address; Folder = folder; this.whose = whose; }

        /// <summary>The server of a games folder alone. The settings file beside it says the address, which is one of the PC it runs on and of no use from another.</summary>
        public static Server Of(GamesFolder folder, Whose whose) { return folder == null ? null : new Server(whose.ThisPc ? folder.Address() : null, folder, whose); }
        public static implicit operator Server(GamesFolder folder) { return folder == null ? null : Of(folder, Whose.Of(folder.Root)); }

        /// <summary>It runs on this PC.</summary>
        public bool Here { get { return whose.ThisPc; } }
        /// <summary>The name of its device in the network, or null.</summary>
        public string Name { get { return whose.Name; } }
        public string Root { get { return Folder.Root; } }
        public string Library { get { return Folder.Library; } }
        public string Called { get { return Here ? "RomM on this PC" : "RomM on " + (Name ?? "network"); } }
        /// <summary>Its name in the bar.</summary>
        public string Short { get { return Here ? "RomM" : Name ?? "RomM"; } }
        /// <summary>RomM's own page for the scan. Whoever is not signed in is asked to first, and comes there after that.</summary>
        public string Scan { get { return Address == null ? null : Address.TrimEnd('/') + "/scan"; } }
    }

    /// <summary>
    /// What is kept of a connected server: its address, its games folder and the name of its device, and whether it is the one that games
    /// were last transferred with. It has a file of its own: in the setup's the folder would be taken for a server on this PC.
    /// </summary>
    public sealed class Memory
    {
        public sealed class Line { public string Address, Root, Name; public bool Inside, Here, Used; }
        readonly string file; Server server; bool used;

        /// <summary>Without a file it is kept for as long as the program is open.</summary>
        public Memory(string file)
        {
            this.file = file; if (file == null) return;
            // The folder is not looked at: a server that does not answer now is remembered all the same.
            try { if (!File.Exists(file)) return; Line one = new JavaScriptSerializer().Deserialize<Line>(File.ReadAllText(file)); if (one == null || string.IsNullOrEmpty(one.Root)) return; server = new Server(one.Address, GamesFolder.Known(one.Root, one.Inside), new Whose { ThisPc = one.Here, Name = one.Name }); used = one.Used; }
            catch (IOException) { } catch (UnauthorizedAccessException) { } catch (ArgumentException) { } catch (InvalidOperationException) { }
        }

        /// <summary>The connected server. One that was just connected is the one games go to, for the player chose it by hand.</summary>
        public Server Server { get { return server; } set { server = value; used = value != null; Keep(); } }
        /// <summary>Whether "Transfer games" is about the connected server, and not about the one on this PC: whichever it was about last.</summary>
        public bool IsUsed { get { return used && server != null; } set { used = value; Keep(); } }

        void Keep()
        {
            if (file == null) return;
            try
            {
                Files.MakeFolder(Path.GetDirectoryName(file)); if (server == null) { File.Delete(file); return; }
                // Written beside it first, so that it is never half there.
                string beside = file + ".new"; File.WriteAllText(beside, new JavaScriptSerializer().Serialize(new Line { Address = server.Address, Root = server.Root, Name = server.Name, Inside = server.Folder.Inside, Here = server.Here, Used = used }), new UTF8Encoding(false));
                if (File.Exists(file)) File.Replace(beside, file, null); else File.Move(beside, file);
            }
            catch (IOException) { } catch (UnauthorizedAccessException) { }
        }
    }

    /// <summary>
    /// Asks what may take long, as everything about a folder in the network can: half a minute was measured for a device that is not
    /// there. The question goes on beside whoever asks, who gets the last answer there was. The same thing is never asked twice at once.
    /// </summary>
    public sealed class Beside
    {
        sealed class One { public object Said; public bool Has, Asks; public DateTime At; }
        readonly Dictionary<string, One> all = new Dictionary<string, One>();
        /// <summary>For so long an answer is waited for, in milliseconds: a drive of this PC has said it by then. And for so long it holds.</summary>
        const int Moment = 40, Holds = 400;

        /// <summary>For a press it is asked anew, however fresh the last answer is.</summary>
        public T Ask<T>(string what, Func<T> does, T none, bool anew = false)
        {
            One one; ManualResetEvent said = null;
            lock (all)
            {
                if (!all.TryGetValue(what, out one)) all[what] = one = new One();
                if (!one.Asks && (anew || !one.Has || (DateTime.UtcNow - one.At).TotalMilliseconds > Holds)) { one.Asks = true; said = new ManualResetEvent(false); }
            }
            if (said != null)
            {
                Thread asks = new Thread(delegate()
                {
                    object got = null; bool has = false; try { got = does(); has = true; } catch (IOException) { } catch (UnauthorizedAccessException) { }
                    lock (all) { one.Asks = false; one.At = DateTime.UtcNow; one.Has = has; one.Said = got; } said.Set();
                }) { IsBackground = true, Name = "asks a folder" }; asks.Start(); said.WaitOne(Moment);
            }
            lock (all) return one.Has ? (T)one.Said : none;
        }
    }
}
