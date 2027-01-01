// Connecting a server that is there already, on a NAS, another PC or this one: its address and its games folder are asked for, each is
// checked, and both have to belong together. Nothing is set up or changed on it. The sign-in to a folder in the network is
// Windows' own: it is not asked for here, not kept and not written down.
using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Net;
using System.Text.RegularExpressions;
using System.Threading;
using System.Web.Script.Serialization;

namespace PixelRelayHelper
{
    /// <summary>What an address answered: its text and where that came from in the end, or null; and whether its certificate was why there is none.</summary>
    public sealed class Said { public string Text, Address; public bool Untrusted; }

    public static class Web
    {
        /// <summary>Whether an address is one of the home network, which no proxy knows.</summary>
        internal static bool IsNear(Uri address) { IPAddress number; return address.IsLoopback || (IPAddress.TryParse(address.Host, out number) ? Helper.IsHome(number) : !address.Host.Contains(".") || address.Host.EndsWith(".local", StringComparison.OrdinalIgnoreCase)); }

        public static Said Ask(string address, int seconds)
        {
            try
            {
                ServicePointManager.SecurityProtocol |= (SecurityProtocolType)3072; HttpWebRequest ask = (HttpWebRequest)WebRequest.Create(address); ask.Timeout = ask.ReadWriteTimeout = seconds * 1000; ask.UserAgent = "PixelRelay-Helper"; if (IsNear(ask.RequestUri)) ask.Proxy = null;
                using (WebResponse said = ask.GetResponse()) using (StreamReader read = new StreamReader(said.GetResponseStream())) { char[] all = new char[1 << 20]; int n = read.ReadBlock(all, 0, all.Length); return new Said { Text = new string(all, 0, n), Address = said.ResponseUri.ToString() }; }
            }
            catch (WebException error) { return new Said { Untrusted = error.Status == WebExceptionStatus.TrustFailure }; }
            catch (IOException) { return new Said(); }
        }
    }

    public sealed class Connect
    {
        enum At { Form, Looking, Away, Ready, Searching, Choice, Old }
        internal const string Guide0 = "https://docs.romm.app/latest/install/"; const string Beat = "/api/heartbeat"; static readonly int[] Ports = { 8080, 80, 3000, 8081, 8082 };

        /// <summary>What one field came to: nothing yet, at work, right or wrong, and the line that says so.</summary>
        sealed class Result { public Mark Mark; public string Line; public bool Bad; public string Address; public GamesFolder Folder; }

        readonly object gate = new object(); readonly Memory memory; At at; int turn; string typed = "", chosen = ""; Result address = new Result(), folder = new Result(); bool reachedAddress, reachedFolder, noFolder; DateTime copied; Action then; string here;
        /// <summary>The server that is asked where it is not the connected one, and the version of one that is too old for the app.</summary>
        Server about; string old;

        /// <summary>Told when the player leaves for the first page, and when they are done with this server, which is the one in use from then on.</summary>
        public Action Leaves = delegate { }, Transfers = delegate { };
        /// <summary>Opens something in the browser or in Windows. False when that did not work.</summary>
        public Func<string, bool> Opens = delegate { return false; };
        public Action<string> Clip = delegate { }; public Func<string> Chooses = () => null;
        /// <summary>This PC's own address in the network, or null.</summary>
        public Func<string> Mine = () => null;
        /// <summary>The folder of the server on this PC, or null. Without it only a server elsewhere can be connected. And what takes that one.</summary>
        public Func<string> OnThisPc; public Action TakesThis = delegate { };
        /// <summary>Told when a connected server that runs on this PC is ready, with its address.</summary>
        public Action<string> IsHere = delegate { };
        internal Func<string, int, Said> Asks = Web.Ask; internal Func<string, Whose> WhoseIs = Whose.Of;

        public Connect(Memory memory) { this.memory = memory; }

        /// <summary>"Connect server": a connected one is looked for, and without one the two fields come. With something to do then, that is done once it is there.</summary>
        public void Begin(Action then = null) { lock (gate) { this.then = then; here = null; about = null; if (memory.Server != null) Look(); else if (OnThisPc == null) Form(""); else at = At.Searching; } if (memory.Server == null && OnThisPc != null) Search(); }
        /// <summary>
        /// Before games go to a server that was found by its folder it is asked for its version, as the app would refuse an older one after all of
        /// them were copied. One that does not answer takes them all the same: for that its folder is enough.
        /// </summary>
        public void Fits0(Server its, Action goes)
        {
            int mine; lock (gate) { mine = ++turn; at = At.Looking; about = its; then = goes; noFolder = false; } Action ready = null; bool waits = true; ManualResetEvent end = new ManualResetEvent(false);
            Beside0(delegate
            {
                string version = its.Address == null ? "" : Version0(Romm(Asks(its.Address + Beat, 10).Text)); Action next = null;
                lock (gate) if (mine == turn) { if (IsOld(version)) { old = version; at = At.Old; } else if (waits) ready = then; else next = then; } end.Set(); if (next != null) next();
            });
            end.WaitOne(250); lock (gate) waits = false; if (ready != null) ready();
        }
        /// <summary>Whether a server is on this PC. That is known at once as a rule, and then no page says that it is looked for.</summary>
        void Search()
        {
            int mine; lock (gate) mine = ++turn; ManualResetEvent end = new ManualResetEvent(false);
            Beside0(delegate { string its = OnThisPc(); lock (gate) if (mine == turn) { here = its; Choose(""); } end.Set(); }); end.WaitOne(250);
        }
        /// <summary>This PC's server or another one; without one here there is nothing to choose.</summary>
        void Choose(string with) { if (here == null) { Form(with); return; } turn++; typed = with; at = At.Choice; }
        void Form(string with) { turn++; at = At.Form; typed = with; chosen = ""; address = new Result(); folder = new Result(); }
        static void Beside0(Action does) { new Thread(delegate() { does(); }) { IsBackground = true, Name = "asks a server" }.Start(); }

        // ---- what is asked ----

        /// <summary>The addresses that may be meant, the likeliest first: without a scheme both, and without a port those RomM is usually at.</summary>
        internal static List<string> Meant(string typed)
        {
            string text = typed.Trim(); Match scheme = Regex.Match(text, "^(https?)://", RegexOptions.IgnoreCase); if (scheme.Success) text = text.Substring(scheme.Length); text = Regex.Split(text, @"[/?#\s]")[0]; List<string> all = new List<string>(); if (text.Length == 0) return all;
            if (scheme.Success) all.Add(scheme.Groups[1].Value.ToLowerInvariant() + "://" + text); else { all.Add("http://" + text); all.Add("https://" + text); }
            if (!Regex.IsMatch(text, @":\d+$")) all.AddRange(Ports.Where(p => p != 80).Select(p => "http://" + text + ":" + p)); Uri ok; return all.Where(a => Uri.TryCreate(a, UriKind.Absolute, out ok)).ToList();
        }
        static string Shown(string address) { return address.StartsWith("http://") ? address.Substring(7) : address; }
        /// <summary>What RomM says of itself, or null when it is something else that answers.</summary>
        static Dictionary<string, object> Romm(string text)
        {
            if (text == null || !text.Contains("\"SYSTEM\"")) return null; try { Dictionary<string, object> all = new JavaScriptSerializer { MaxJsonLength = int.MaxValue }.DeserializeObject(text) as Dictionary<string, object>; return all != null && all.ContainsKey("SYSTEM") ? all : null; } catch (ArgumentException) { return null; } catch (InvalidOperationException) { return null; }
        }
        static string Version0(object romm) { return In(In(romm, "SYSTEM"), "VERSION") as string ?? ""; }
        static object In(object of, string name) { Dictionary<string, object> all = of as Dictionary<string, object>; object one; return all != null && all.TryGetValue(name, out one) ? one : null; }

        /// <summary>All that may be meant are asked at once, so that a wrong guess costs no time. The first in their order that is RomM counts.</summary>
        Result Heard(string typed)
        {
            List<string> all = Meant(typed); Said[] said = new Said[all.Count]; Thread[] ask = all.Select((one, i) => new Thread(delegate() { said[i] = Asks(one + Beat, 6); }) { IsBackground = true }).ToArray(); foreach (Thread one in ask) one.Start(); foreach (Thread one in ask) one.Join();
            foreach (Said one in said)
            {
                Dictionary<string, object> romm = one == null ? null : Romm(one.Text); if (romm == null) continue; object system = In(romm, "SYSTEM"); string version = Version0(romm); int cut = one.Address.IndexOf(Beat, StringComparison.Ordinal); string where = cut < 0 ? one.Address : one.Address.Substring(0, cut);
                string wrong = IsOld(version) ? Needed : true.Equals(In(system, "SHOW_SETUP_WIZARD")) ? "No RomM account \u00B7 Create in RomM" : null;
                return new Result { Mark = wrong == null ? Mark.Done : Mark.None, Bad = wrong != null, Line = wrong ?? "RomM " + version + " found", Address = wrong == null ? where : null };
            }
            return new Result { Bad = true, Line = said.Any(s => s != null && s.Untrusted) ? "Certificate not trusted" : "Not reached" };
        }
        internal const string Needed = "RomM 5.5 or newer required";
        /// <summary>The app's own rule: pairing and save sync need RomM 5.5. A version that is no number is taken.</summary>
        /// <summary>Whether a RomM the app can use answers at this address, with its account made.</summary>
        internal bool Ready(string address) { Dictionary<string, object> romm = address == null ? null : Romm(Asks(address + Beat, 3).Text); return romm != null && !IsOld(Version0(romm)) && !true.Equals(In(In(romm, "SYSTEM"), "SHOW_SETUP_WIZARD")); }
        /// <summary>Whether RomM answers at this address.</summary>
        internal bool Answers(string address) { return address != null && Romm(Asks(address + Beat, 3).Text) != null; }
        internal static bool IsOld(string version) { Match m = Regex.Match(version, @"^(\d+)\.(\d+)"); if (!m.Success) return false; int major = int.Parse(m.Groups[1].Value); return major < 5 || major == 5 && int.Parse(m.Groups[2].Value) < 5; }

        /// <summary>What is wrong with a folder, or its room. Whether it is this server's is asked of the server, which lists the folders of its library: one that is made for a moment has to be among them.</summary>
        Result Held(string chosen, string address)
        {
            GamesFolder one = GamesFolder.Of(chosen); if (one == null) return new Result { Bad = true, Line = "Not a RomM library" }; string mark = ".helper" + Guid.NewGuid().ToString("N").Substring(0, 8) + Names.Partial, made = Path.Combine(one.Root, mark); HashSet<string> has = null, there;
            try
            {
                Directory.CreateDirectory(Files.Long(made)); try { if (address != null) { object[] all = In(In(Romm(Asks(address + Beat, 10).Text), "FILESYSTEM"), "FS_PLATFORMS") as object[]; has = all == null ? null : new HashSet<string>(all.OfType<string>()); } } finally { Directory.Delete(Files.Long(made)); }
                there = new HashSet<string>(Directory.GetDirectories(one.Root).Select(Path.GetFileName));
            }
            catch (UnauthorizedAccessException) { return new Result { Bad = true, Line = "No write access" }; } catch (IOException) { return new Result { Bad = true, Line = "Not reached" }; }
            // A server may be set to pass over such a folder: then it has to have the very same consoles.
            if (address != null && (has == null || !has.Contains(mark) && !(has.Count > 0 && has.SetEquals(there)))) return new Result { Bad = true, Line = "Library of another server" };
            string room = Words.Free(Files.Free(one.Root)); return new Result { Mark = Mark.Done, Line = room.Length == 0 ? "Writing allowed" : room, Folder = one };
        }

        void Check(bool newAddress)
        {
            int mine; string what, where; Result had; lock (gate)
            {
                mine = ++turn; what = typed; where = chosen; had = address; if (newAddress && what.Trim().Length > 0) address = new Result { Mark = Mark.Works, Line = "Checking" }; if (where.Length > 0) folder = new Result { Mark = Mark.Works, Line = "Checking" }; if (what.Trim().Length == 0 && where.Length == 0) return;
            }
            Beside0(delegate
            {
                Result said = !newAddress ? had : what.Trim().Length == 0 ? new Result() : Heard(what); lock (gate) { if (mine != turn) return; address = said; }
                if (where.Length == 0) return; Result held = Held(where, said.Address); lock (gate) if (mine == turn) folder = held;
            });
        }

        /// <summary>Whether the connected server is there: its address and its folder, each by itself, for one can answer without the other.</summary>
        void Look()
        {
            int mine; Server its; lock (gate) { mine = ++turn; at = At.Looking; its = memory.Server; about = null; old = ""; noFolder = reachedAddress = reachedFolder = false; } ManualResetEvent[] ends = { new ManualResetEvent(false), new ManualResetEvent(false) };
            Beside0(delegate { Dictionary<string, object> romm = Romm(Asks(its.Address + Beat, 10).Text); lock (gate) if (mine == turn) { reachedAddress = romm != null; old = Version0(romm); } ends[0].Set(); }); Beside0(delegate { bool ok = Files.IsFolder(its.Root); lock (gate) if (mine == turn) reachedFolder = ok; ends[1].Set(); });
            Beside0(delegate { foreach (ManualResetEvent one in ends) one.WaitOne(20000); Action goes = null; lock (gate) { if (mine != turn) return; at = IsOld(old) ? At.Old : reachedAddress && reachedFolder ? At.Ready : At.Away; if (at == At.Ready) { if (its.Here) IsHere(its.Address); goes = then; then = null; } } if (goes != null) goes(); });
        }

        // ---- what the player does ----

        public string Typed { get { lock (gate) return typed; } }
        /// <summary>Something else stands in the field: what was found for the old address does not count any more.</summary>
        public void Write(string text) { lock (gate) { if (text == typed) return; typed = text; turn++; address = new Result(); if (folder.Mark == Mark.Works || folder.Folder != null) folder = new Result(); } }

        public void Press(string what)
        {
            Action after = null;
            lock (gate)
                switch (at)
                {
                    case At.Form:
                        if (what == "Back") { if (here != null) at = At.Choice; else if (memory.Server != null) Look(); else after = Leaves; } else if (what == "Check") after = delegate { Check(true); }; else if (what == "RomM guide") after = delegate { Opens(Guide0); };
                        else if (what == "Browse") after = delegate { string one = Chooses(); if (one == null) return; bool open; lock (gate) { chosen = one; open = address.Address == null; } Check(open); };
                        else if (what == "Connect" && Fits) { memory.Server = Made(); at = At.Ready; if (memory.Server.Here) IsHere(memory.Server.Address); after = then; then = null; }
                        break;
                    case At.Choice: if (what == "Back") { if (memory.Server != null) Look(); else after = Leaves; } else if (what == ThisPc0) { turn++; after = TakesThis; } else if (what == Else0) Form(typed); break;
                    case At.Searching: case At.Looking: if (what == "Back") { turn++; after = Leaves; } break;
                    case At.Old:
                        if (what == "Back") { turn++; after = Leaves; } else if (what == "RomM guide") after = delegate { Opens(Guide0); }; else if (what == "Open folder") { string its = Place(about ?? memory.Server); after = delegate { bool there = Opens(its); lock (gate) noFolder = !there; }; }
                        else if (what == "Try again") { if (about == null) Look(); else { Server its = about; Action goes = then; after = delegate { Fits0(its, goes); }; } }
                        break;
                    case At.Away: if (what == "Back") after = Leaves; else if (what == "Other server") Other(); else if (what == "Try again") Look(); break;
                    default:
                        if (what == "Back") after = Leaves; else if (what == "Other server") Other(); else if (what == "Done") after = Transfers;
                        else if (what == "Copy" || what == "Copied") { copied = DateTime.UtcNow; string text = Shown(memory.Server.Address); after = delegate { Clip(text); }; } else if (what == "Open folder") { string its = memory.Server.Library; after = delegate { bool there = Opens(its); lock (gate) noFolder = !there; }; }
                        break;
                }
            if (after != null) after();
        }
        const string ThisPc0 = "This PC", Else0 = "NAS or another PC";
        /// <summary>Another one in the place of the connected one. This PC's is offered as well, as far as it is there.</summary>
        void Other() { string with = Shown(memory.Server.Address); if (OnThisPc == null) { Form(with); return; } at = At.Searching; typed = with; int mine = ++turn; Beside0(delegate { string its = OnThisPc(); lock (gate) if (mine == turn) { here = its; Choose(with); } }); }
        bool Fits { get { return address.Address != null && folder.Folder != null && folder.Mark == Mark.Done; } }

        /// <summary>The server of the two fields. One on this PC gets this PC's address in the network: "localhost" is of no use to a handheld.</summary>
        Server Made()
        {
            Uri where = new Uri(address.Address); string mine = Mine(); bool here = where.IsLoopback || where.Host == mine; Whose whose = WhoseIs(folder.Folder.Root); if (here) whose = new Whose { ThisPc = true };
            return new Server(where.IsLoopback && mine != null ? where.Scheme + "://" + mine + (where.IsDefaultPort ? "" : ":" + where.Port) : address.Address, folder.Folder, whose);
        }

        // ---- what stands on each page ----

        public Guide Show()
        {
            lock (gate)
            {
                Server its = about ?? memory.Server;
                if (at == At.Searching) return new Guide { Live = "looking here", Title = "Connect server", Under = "Existing RomM server", Says = "One moment." }.Row(Mark.Works, "Looking for server", "On this PC").Foot(null, false, "Back");
                if (at == At.Choice) return new Guide { Title = "Connect server", Says = "Look what I found." }.Card("Pc", ThisPc0, here).Card("Network", Else0, "Address and games folder").Foot(null, false, "Back");
                if (at == At.Old) return TooOld(old, its.Here ? "Server location" : "Games folder", Place(its), noFolder);
                if (at == At.Looking) return new Guide { Live = "looking for it", Title = about == null ? "Connect server" : "Transfer games", Under = its.Called, Says = "One moment." }.Row(Mark.Works, "Looking for server", "").Foot(null, false, "Back");
                if (at == At.Away) return new Guide { Title = "Server not reached", Under = its.Called, Says = "Hm, no answer." }.Reach("Network", "Address", Shown(its.Address), reachedAddress).Reach("Folder", "Games folder", its.Library, reachedFolder).Foot("Try again", true, "Back", "Other server");
                if (at == At.Ready)
                {
                    Guide r = new Guide { Title = "Server connected", Says = "Found it.", Lights = 4, Wired = true }; r.Bits.Add(new Bit { Kind = BitKind.Row, Icon = "Server", Text = "RomM", Number = its.Here ? "This PC" : its.Name ?? "Network", Under = Shown(its.Address), Ticked = true });
                    // Where the games are, said as the server is: a row with its tick. A long path keeps its beginning and its end.
                    r.Bits.Add(new Bit { Kind = BitKind.Row, Icon = "Folder", Text = "Games folder", Number = its.Library, Ticked = !noFolder });
                    if (noFolder) r.Warn("Folder not found");
                    // What save sync needs of the player from here on: the one note of this page, as "Server ready" has its own.
                    if (its.Here) r.Note("Pc", "Keep on and signed in to sync"); else r.Note("Server", "Keep server on to sync"); return r.Foot("Done", true, "Back", "Other server");
                }
                Guide g = new Guide { Live = "connect", Title = "Connect server", Under = "NAS or another PC", Says = address.Line == null && folder.Line == null ? "Where does it live?" : address.Mark == Mark.Works || folder.Mark == Mark.Works ? "One moment." : address.Bad ? address.Line.StartsWith("Not reached") ? "Hm, no answer." : "Not that one." : folder.Bad ? "Not that one." : "Found it.", Can = Fits }.Foot("Connect", true, "Back");
                g.Label("Address"); g.Bits.Add(new Bit { Kind = BitKind.Entry, Text = typed, Under = "Address used in the browser", Buttons = new[] { "Check" } }); g.Bits.Add(Found("address", address)); g.Label("Games folder"); g.Bits.Add(new Bit { Kind = BitKind.Place, Text = chosen, Under = "RomM library folder", Buttons = new[] { "Browse" } }); g.Bits.Add(Found("folder", folder));
                g.Bits.Add(new Bit { Kind = BitKind.Aside, Text = "RomM setup on a NAS \u00B7", Buttons = new[] { "RomM guide" }, Faint = address.Line != null || folder.Line != null }); return g;
            }
        }
        static string Place(Server its) { return its.Here ? Window.Lies(its.Library) : its.Library; }
        /// <summary>The page of a server whose RomM the app would refuse: what is needed, what is there, and where it is updated.</summary>
        internal static Guide TooOld(string version, string label, string folder, bool noFolder)
        {
            Guide g = new Guide { Title = Needed, Under = "RomM " + version + " found", Says = "I can wait.", Lights = 4 }.Label(label).Field(folder, "Open folder"); if (noFolder) g.Warn("Folder not found"); return g.Foot("Try again", true, "Back", "RomM guide");
        }
        /// <summary>A page as it stands with this in it, for a picture. Nothing is asked.</summary>
        internal static Guide Sample(Server its, string page, string typed, string chosen, string address, string folder)
        {
            Func<string, Result> of = line => line == null ? new Result() : new Result { Line = line.TrimStart('!'), Bad = line[0] == '!', Mark = line[0] == '!' ? Mark.None : line == "Checking" ? Mark.Works : Mark.Done, Address = "x", Folder = GamesFolder.Known("x", false) };
            Connect one = new Connect(new Memory(null) { Server = its }) { at = (At)Enum.Parse(typeof(At), page), typed = typed, chosen = chosen, address = of(address), folder = of(folder) }; return one.Show();
        }
        internal static Guide Sample(string here) { return new Connect(new Memory(null)) { at = At.Choice, here = here }.Show(); }
        static Bit Found(string of, Result one) { return new Bit { Kind = BitKind.Found, Icon = of, Text = one.Line ?? "", Mark = one.Mark, Faint = one.Bad }; }
    }
}
