// The server's own settings file: which of the files in a folder it is, what stands in it, and how a new one is written.
// The file of a server that is there is only read, but for the one line of ours that says who can reach it.
using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Security.Cryptography;
using System.Text;
using System.Text.RegularExpressions;

namespace PixelRelayHelper
{
    public sealed class ServerFile
    {
        /// <summary>The names Docker itself takes, in its order.</summary>
        static readonly string[] Called = { "compose.yaml", "compose.yml", "docker-compose.yaml", "docker-compose.yml" };
        const string Ours = "# Written by PixelRelay", Image = @"^\s*image:\s*[""']?(?:docker\.io/|ghcr\.io/)?rommapp/romm(?::|\s|[""']|$)";

        public string Path, Text;
        public string Folder { get { return System.IO.Path.GetDirectoryName(Path); } }
        public bool IsRomM { get { return Regex.IsMatch(Text, Image, RegexOptions.Multiline); } }
        /// <summary>Whether PixelRelay wrote it, now or earlier.</summary>
        public bool IsOurs { get { return Text.StartsWith(Ours, StringComparison.Ordinal); } }

        static readonly Regex Port0 = new Regex(@"^(?<before>\s*-\s*[""']?)(?<to>[0-9.]+:)?(?<port>\d{1,5}):8080(?<after>[""']?[ \t]*\r?)$", RegexOptions.Multiline);
        /// <summary>The port it answers at, or 0 where the file does not say it in a way that is known for sure.</summary>
        public int Port { get { MatchCollection all = Port0.Matches(Text); int n; return all.Count == 1 && int.TryParse(all[0].Groups["port"].Value, out n) && n > 0 && n < 65536 ? n : 0; } }
        /// <summary>Whether it answers this PC alone.</summary>
        public bool OnlyHere { get { Match m = Port0.Match(Text); return m.Success && m.Groups["to"].Value.StartsWith("127."); } }
        /// <summary>The name of RomM's container, or null.</summary>
        public string Name
        {
            get
            {
                // The service with RomM's image is meant, and not its database.
                foreach (string service in Regex.Split(Text, @"^  (?=[A-Za-z0-9_-]+:\s*$)", RegexOptions.Multiline)) if (Regex.IsMatch(service, Image, RegexOptions.Multiline)) { Match m = Regex.Match(service, @"^\s*container_name:\s*[""']?([A-Za-z0-9][A-Za-z0-9_.-]*)[""']?\s*$", RegexOptions.Multiline); return m.Success ? m.Groups[1].Value : null; }
                return null;
            }
        }

        /// <summary>The settings file in a folder, whosever it is, or null.</summary>
        public static ServerFile In(string folder)
        {
            foreach (string name in Called)
            {
                try { string at = System.IO.Path.Combine(folder, name); if (File.Exists(at)) return new ServerFile { Path = at, Text = File.ReadAllText(at) }; }
                catch (IOException) { }
                catch (UnauthorizedAccessException) { }
                catch (ArgumentException) { return null; }
                catch (NotSupportedException) { return null; }
            }
            return null;
        }

        /// <summary>The same file with its one port line for handhelds as well, or for this PC alone. Only for a file of ours.</summary>
        public string For(bool handhelds) { return Port0.Replace(Text, m => m.Groups["before"].Value + (handhelds ? "" : "127.0.0.1:") + m.Groups["port"].Value + ":8080" + m.Groups["after"].Value, 1); }

        /// <summary>
        /// A file of ours whose games, saves and settings lie beside it, though it names the folder they were in before: the same file with
        /// the folder it is in now. Null when it is right as it is, or when the folder it names is still there.
        /// </summary>
        public string At(string folder)
        {
            Match m = Regex.Match(Text, @"^\s*- ""(.+)/library:/romm/library""\s*$", RegexOptions.Multiline); if (!m.Success) return null; string was = m.Groups[1].Value, now = Place(folder);
            if (was.Equals(now, StringComparison.OrdinalIgnoreCase) || !Directory.Exists(System.IO.Path.Combine(folder, "library"))) return null;
            try { if (Directory.Exists(was.Replace("$$", "$").Replace('/', '\\'))) return null; } catch (ArgumentException) { return null; }
            return Regex.Replace(Text, @"(?m)^(\s*- "")" + Regex.Escape(was) + @"(/(?:library|assets|config):/romm/)", x => x.Groups[1].Value + now + x.Groups[2].Value);
        }

        // ---- a new one ----

        /// <summary>Letters and numbers alone, so that nothing in the file has to be written in another way.</summary>
        static string Secret(int length)
        {
            const string of = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"; StringBuilder said = new StringBuilder(); byte[] one = new byte[1];
            using (RandomNumberGenerator random = RandomNumberGenerator.Create()) while (said.Length < length) { random.GetBytes(one); if (one[0] < 256 - 256 % of.Length) said.Append(of[one[0] % of.Length]); }
            return said.ToString();
        }
        /// <summary>A path as the file takes it: in quotation marks, and a dollar sign twice, for one alone would begin a name of a setting.</summary>
        static string Place(string path) { return path.Replace('\\', '/').TrimEnd('/').Replace("$", "$$"); }

        public static string New(string folder, string name, int port, string version, bool handhelds)
        {
            string password = Secret(24), root = Secret(24), key = Secret(32), at = Place(folder);
            string[] lines = {
                Ours + " Helper. This is your RomM server's own settings file.", "# RomM's guide to every setting: https://docs.romm.app", "volumes:", "  mysql_data:", "  romm_resources:", "  romm_redis_data:", "",
                "services:", "  romm:", "    image: rommapp/romm:" + version, "    container_name: " + name, "    restart: unless-stopped", "    environment:", "      - DB_HOST=romm-db", "      - DB_NAME=romm", "      - DB_USER=romm-user", "      - DB_PASSWD=" + password,
                "      - ROMM_AUTH_SECRET_KEY=" + key, "      - HASHEOUS_API_ENABLED=true", "      - SCAN_WORKERS=4", "      - WEB_SERVER_CONCURRENCY=2", "    volumes:", "      - romm_resources:/romm/resources", "      - romm_redis_data:/redis-data",
                "      - \"" + at + "/library:/romm/library\"", "      - \"" + at + "/assets:/romm/assets\"", "      - \"" + at + "/config:/romm/config\"", "    ports:", "      - \"" + (handhelds ? "" : "127.0.0.1:") + port + ":8080\"",
                "    depends_on:", "      romm-db:", "        condition: service_healthy", "        restart: true", "",
                "  romm-db:", "    image: mariadb:latest", "    container_name: " + name + "-db", "    restart: unless-stopped", "    environment:", "      - MARIADB_ROOT_PASSWORD=" + root, "      - MARIADB_DATABASE=romm", "      - MARIADB_USER=romm-user", "      - MARIADB_PASSWORD=" + password,
                "    volumes:", "      - mysql_data:/var/lib/mysql", "    healthcheck:", "      test: [\"CMD\", \"healthcheck.sh\", \"--connect\", \"--innodb_initialized\"]", "      start_period: 30s", "      start_interval: 10s", "      interval: 10s", "      timeout: 5s", "      retries: 5", "" };
            return string.Join("\n", lines);
        }

        /// <summary>What lies beside the server for whoever looks into its folder.</summary>
        public static string Readme(string folder, string file, string name, int port)
        {
            string run = "docker compose -p " + name + " -f \"" + file + "\" ";
            return string.Join("\r\n", new[] {
                "Your RomM server", "================", "", "On this PC it is at http://localhost:" + port, "For your handhelds: open PixelRelay Helper and choose Set up server. It shows the address of today.", "",
                "Your games are in " + folder + "\\library", "Your saves are in " + folder + "\\assets", "Games that you put in yourself appear once you choose Scan in RomM.", "",
                "RomM runs in Docker. This PC has to be on, and you have to be signed in to Windows.", "If the server does not answer, open PixelRelay Helper and choose Set up server. It starts it again.", "",
                "This server is yours to look after:", "  Stop it:    " + run + "stop", "  Start it:   " + run + "up -d", "  Update it:  change the version after \"rommapp/romm:\" in the settings file, then start it.", "  Remove it:  " + run + "down", "              Your games and saves stay in the folder until you delete them.", "", "RomM's own guide: https://docs.romm.app", "" });
        }
    }
}
