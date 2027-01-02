// From a pile of files to a plan: which games there are, where each goes, what is there already, and what needs a look.
// Nothing here writes. A game is known by what is in its files, never by its name.
using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Text.RegularExpressions;
using Found = PixelRelay.Found;
using Sorted = PixelRelay.Game;

namespace PixelRelayHelper
{
    public sealed class Piece { public string From, Below; public long Size; }

    /// <summary>One game that goes: its files, and the place it gets. A game of several files is a folder.</summary>
    public sealed class Move
    {
        public string Title, Console, To; public bool Folder; public List<Piece> Pieces = new List<Piece>();
        /// <summary>The folder of the player's own that this game was found in, as the page names it: the one that holds the console's games, and not a folder that is this game's alone.</summary>
        public string Home;
        public bool Arrived; public string Failed;
        /// <summary>It was moved, and why its original is still there all the same, or null.</summary>
        public string Kept;
        /// <summary>The side it goes to.</summary>
        public Shelf On;
        public long Size { get { return Pieces.Sum(p => p.Size); } }
    }

    /// <summary>What stays where it is, with its one reason.</summary>
    public sealed class Stay { public string Name, Reason; public List<string> Files = new List<string>(), Paths = new List<string>(); }

    /// <summary>The files of one folder whose console only the player knows.</summary>
    public sealed class Ask { public string Folder, Name, Answer; public Console Suggested; public List<string> Files = new List<string>(), Paths = new List<string>(); }

    public sealed class Plan
    {
        public List<Move> Go = new List<Move>(); public List<Stay> Stays = new List<Stay>(); public List<Ask> Asks = new List<Ask>();
        /// <summary>Games that are there already, and games that stand twice in the pile. Nothing is to be done for them.</summary>
        public int Have, Twice;
        /// <summary>What was found to be there already: for games of the player's, the server's games by console and name; for those of the server, the files of the handheld.</summary>
        public HashSet<string> There = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        public long Size { get { return Go.Sum(m => m.Size); } }
        /// <summary>How many files stay until the player has looked at them.</summary>
        public int NeedLook { get { return Stays.Sum(s => Math.Max(1, s.Files.Count)) + Asks.Where(a => a.Answer == null).Sum(a => a.Files.Count); } }
    }

    /// <summary>The console folders games go to: the server's, in either of its two layouts, or those a handheld has.</summary>
    public sealed class Shelf
    {
        sealed class Known { public string Name; public List<Entry> Files; public bool New, Whole = true; }
        public sealed class Match { public string Name, Console; public bool New, Whole; public List<Entry> Files = new List<Entry>(); }

        public readonly string Root; readonly bool inside, handheld; public bool OnHandheld { get { return handheld; } }
        readonly List<Entry> folders;
        readonly Dictionary<string, string> folderOf = new Dictionary<string, string>(), keys = new Dictionary<string, string>();
        readonly Dictionary<string, HashSet<string>> taken = new Dictionary<string, HashSet<string>>();
        readonly Dictionary<string, List<Known>> sizes = new Dictionary<string, List<Known>>();
        readonly HashSet<string> newKeys = new HashSet<string>();

        /// <summary>Whoever answers for it now: a handheld that was away and is back is answered for anew.</summary>
        public IPlace Place { get { return Places.Of(Root); } }

        /// <summary>The folder itself is not there yet. It is made with the first game.</summary>
        public readonly bool Fresh;
        /// <summary>A folder the player chose in the place of the server: the games are sorted into it as into a server's games folder.</summary>
        public readonly bool Own;
        /// <summary>The folder that is there: the one the consoles are in, or the one above it until the first game has made it.</summary>
        public string Ground { get { return Fresh && !Place.There(Root) ? Root.Substring(0, Root.LastIndexOf('\\')) : Root; } }
        Shelf(string root, bool inside, bool handheld, bool own = false) { Root = root; this.inside = inside; this.handheld = handheld; Own = own; Fresh = (handheld || own) && !Place.There(root); folders = Fresh ? new List<Entry>() : Place.List(root).Where(e => e.Folder).ToList(); }
        /// <summary>A server's games folder, or with own a folder of the player's in its place, which need not be there yet.</summary>
        public static Shelf OfServer(GamesFolder at, bool own = false) { return new Shelf(at.Root, at.Inside, false, own); }
        /// <summary>A handheld's own games folder. Its console folders keep their names; a new one has the name the app would give it.</summary>
        public static Shelf OfHandheld(string root) { return new Shelf(root, false, true); }

        /// <summary>The folder of a console: the one that is there, or where a new one goes. Nothing is made by asking.</summary>
        public string FolderOf(string console) { Open(console); return folderOf[console]; }

        static bool IsPartial(string name) { return name.EndsWith(Names.Partial, StringComparison.OrdinalIgnoreCase); }

        void Open(string console)
        {
            if (folderOf.ContainsKey(console)) return;
            Console known = Consoles.Of(console); Func<string, Console> of = handheld ? (Func<string, Console>)Consoles.OfFolder : Consoles.OfServerFolder;
            List<Entry> have = folders.Where(f => { Console one = of(f.Name); return (one == null ? f.Name.ToLowerInvariant() : one.Id) == console; }).OrderBy(f => known == null ? 0 : Consoles.Rank(known, f.Name)).ThenBy(f => f.Name, StringComparer.OrdinalIgnoreCase).ToList();
            string first = have.Count > 0 ? have[0].Path : Path.Combine(Root, known == null ? console : handheld ? known.OnHandheld : known.OnServer);
            folderOf[console] = !inside ? first : Path.Combine(first, "roms");
            taken[console] = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
            foreach (Entry folder in have)
            {
                string at = inside ? Path.Combine(folder.Path, "roms") : folder.Path;
                if (inside && !Place.There(at)) continue;
                foreach (Entry one in Place.List(at))
                {
                    if (IsPartial(one.Name)) continue;
                    taken[console].Add(one.Folder ? one.Name : Path.GetFileNameWithoutExtension(one.Name));
                    Keep(console, one.Name, one.Folder ? Places.Walk(one.Path, null, null).ToList() : new List<Entry> { one }, false);
                    if (!one.Folder && one.Name.EndsWith(".zip", StringComparison.OrdinalIgnoreCase)) KeepZip(console, one);
                }
            }
        }

        // The one game in a .zip is known by the checksum the .zip keeps of it.
        void KeepZip(string console, Entry one)
        {
            try
            {
                List<Tuple<string, string, long>> held = PixelRelay.Look.List(one.Path).Where(e => e.Item3 > 0).ToList();
                if (held.Count == 1) keys[console + "|" + held[0].Item2 + "|" + held[0].Item3] = one.Name;
            }
            catch (GoneException) { throw; }
            catch (Exception) { }
        }

        internal static bool IsList(string path) { string ext = Path.GetExtension(path).ToLowerInvariant(); return ext == ".m3u" || ext == ".cue" || ext == ".gdi"; }

        void Keep(string console, string name, List<Entry> files, bool isNew)
        {
            // A playlist or a disc sheet only names the others.
            files = files.Where(f => !IsList(f.Path)).ToList(); if (files.Count == 0) return;
            Known game = new Known { Name = name, Files = files, New = isNew };
            foreach (long size in files.Select(f => f.Size).Distinct())
            {
                string key = console + "|" + size; List<Known> of;
                if (!sizes.TryGetValue(key, out of)) sizes[key] = of = new List<Known>();
                of.Add(game);
            }
        }

        /// <summary>What was compared already, so that a new plan of the same files does not read them again.</summary>
        public Dictionary<string, bool> Compared = new Dictionary<string, bool>();
        /// <summary>Asked before files are compared; it throws when nobody waits for the answer any more.</summary>
        public Action Go = delegate { };

        bool Same(Entry a, Entry b)
        {
            if (a.Size != b.Size) return false; string key = a.Path + "|" + b.Path; bool was;
            Go();
            if (!Compared.TryGetValue(key, out was)) Compared[key] = was = Compare(a, b);
            return was;
        }

        static bool Compare(Entry a, Entry b)
        {
            // Between a handheld and this PC the same name and size is enough: reading both whole would take as long as copying them.
            if (Places.IsHandheld(a.Path) != Places.IsHandheld(b.Path) && Path.GetFileName(a.Path).Equals(Path.GetFileName(b.Path), StringComparison.OrdinalIgnoreCase)) return true;
            try { return PixelRelay.Files.Same(a.Path, b.Path); }
            catch (GoneException) { throw; }
            // What cannot be read is not known to be the same.
            catch (Exception) { return false; }
        }

        /// <summary>
        /// The game that has these very files, there or on its way there; the game's own file comes first. Where games have updates
        /// and DLC it may have more, for the server keeps those with it. One that has the game and not all that is with it here is not whole.
        /// </summary>
        public Match Find(string console, IEnumerable<Entry> game)
        {
            Open(console);
            List<Entry> files = game.Where(f => !IsList(f.Path)).ToList(); if (files.Count == 0) return null;
            Match part = null; bool adds = console == "switch" || console == "3ds"; List<Known> of;
            if (!sizes.TryGetValue(console + "|" + files[0].Size, out of)) return null;
            foreach (Known one in of)
            {
                List<Entry> left = one.Files.ToList(); int n = 0;
                foreach (Entry f in files)
                {
                    Entry hit = left.FirstOrDefault(o => Same(f, o));
                    if (hit != null) { n++; left.Remove(hit); } else if (n == 0) break;
                }
                if (n == files.Count && (adds || left.Count == 0)) return new Match { Name = one.Name, Console = console, New = one.New, Whole = true, Files = one.Files };
                if (adds && n > 0 && part == null) part = new Match { Name = one.Name, Console = console, New = one.New, Whole = false, Files = one.Files };
            }
            return part;
        }

        public Match FindZip(string key)
        {
            string name; if (key == null) return null;
            Open(key.Substring(0, key.IndexOf('|')));
            return keys.TryGetValue(key, out name) ? new Match { Name = name, Console = key.Substring(0, key.IndexOf('|')), New = newKeys.Contains(key), Whole = true } : null;
        }

        /// <summary>Whether the name is free; from then on it is this game's.</summary>
        public bool Claim(string console, string name) { Open(console); return taken[console].Add(name); }
        public void Add(string console, string name, List<Entry> files, string key) { Keep(console, name, files, true); if (key != null) { keys[key] = name; newKeys.Add(key); } }

        /// <summary>What an earlier run began and did not finish is taken away: from every console on the server, on a handheld from these folders alone, for each has to be asked for what is in it.</summary>
        public void DropPartials(IEnumerable<string> these)
        {
            foreach (string at in handheld ? these : folders.Select(f => inside ? Path.Combine(f.Path, "roms") : f.Path))
            {
                try { if (Place.There(at)) foreach (Entry one in Place.List(at)) if (IsPartial(one.Name)) Place.DropPartial(one.Path); }
                catch (GoneException) { throw; }
                catch (IOException) { }
                catch (UnauthorizedAccessException) { }
            }
        }
    }

    /// <summary>Folders of the player's own, looked through and sorted.</summary>
    public sealed class Sorting
    {
        readonly List<Found> all = new List<Found>(); readonly List<string> closed = new List<string>(), misnamed = new List<string>();
        List<Sorted> games = new List<Sorted>();
        readonly Dictionary<Sorted, string[]> told = new Dictionary<Sorted, string[]>();
        readonly Dictionary<string, string> answers = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);

        public int Files { get { return all.Count; } }

        /// <summary>Looks at every file below these folders. The step is told how many so far, and throws to stop it.</summary>
        public static Sorting Look(IEnumerable<string> roots, string server, Action<int> step)
        {
            Sorting it = new Sorting();
            foreach (string root in roots)
                foreach (Entry one in Places.Walk(root, server, it.closed.Add))
                {
                    step(it.all.Count);
                    // A handheld can have names that Windows cannot.
                    if (Places.IsHandheld(root) && !Names.IsPart(one.Path.Substring(root.Length).TrimStart('\\').Replace('\\', '/'))) { if (!PixelRelay.Look.IsNever(Ending(one.Name)) && !one.Name.EndsWith(Names.Partial, StringComparison.OrdinalIgnoreCase)) it.misnamed.Add(one.Name); continue; }
                    if (one.Name.EndsWith(Names.Partial, StringComparison.OrdinalIgnoreCase)) continue;
                    it.all.Add(PixelRelay.Look.File(one.Path, root, one.Size));
                }
            step(it.all.Count);
            // What went away meanwhile was not damaged: it is asked for once more.
            foreach (string root in roots) Places.Of(root).List(root);
            it.games = PixelRelay.Sort.Games(it.all);
            foreach (Sorted g in it.games) it.told[g] = new[] { g.Console, g.Why };
            return it;
        }

        static string Ending(string name) { int dot = name.LastIndexOf('.'); return dot < 0 ? "" : name.Substring(dot).ToLowerInvariant(); }

        static bool IsAsked(string console, string why) { return console == null && why != null && Regex.IsMatch(why, "which console|looked into"); }

        /// <summary>The player's word for one folder, and for that folder alone; null takes it back.</summary>
        public void Answer(string folder, string console) { if (console == null) answers.Remove(folder); else answers[folder] = console; }

        /// <summary>What goes and what stays. The step is told how many of these files were compared with those that are there so far, and throws to stop it.</summary>
        public Plan Plan(Shelf shelf, Action<int> step = null) { lock (told) return Make(shelf, step ?? delegate { }); }

        Plan Make(Shelf shelf, Action<int> step)
        {
            int compared = 0; Plan plan = new Plan(); Dictionary<string, Ask> asks = new Dictionary<string, Ask>(StringComparer.OrdinalIgnoreCase);
            foreach (string at in closed) plan.Stays.Add(new Stay { Name = Path.GetFileName(at.TrimEnd('\\')), Reason = "File not readable" });
            foreach (string name in misnamed) plan.Stays.Add(new Stay { Name = name, Reason = "Name not allowed in Windows", Files = { name } });
            foreach (Sorted g in games)
            {
                g.Console = told[g][0]; g.Why = told[g][1];
                if (IsAsked(g.Console, g.Why))
                {
                    string folder = g.First.Folder; Ask ask;
                    if (!asks.TryGetValue(folder, out ask)) { asks[folder] = ask = new Ask { Folder = folder, Name = Path.GetFileName(folder.TrimEnd('\\')), Suggested = Suggest(g.First) }; if (ask.Name.Length == 0) ask.Name = folder; plan.Asks.Add(ask); }
                    ask.Files.AddRange(g.Files.Select(f => f.Name)); ask.Paths.AddRange(g.Files.Select(f => f.Path)); string says;
                    if (answers.TryGetValue(folder, out says)) { ask.Answer = says; g.Console = says; g.Why = PixelRelay.Look.Check(g); } else continue;
                }
                // A playlist or a disc sheet only names the others, and is not compared.
                if (g.Why == null && g.Console != null) { Place(g, shelf, plan); step(compared += g.Files.Count(f => !Shelf.IsList(f.Path))); }
                if (g.Why == null) continue;
                Found worst = g.Why.Contains("another ending") ? g.Files.FirstOrDefault(f => f.Fit != null && (f.What == 'g' || f.Pack != null)) ?? g.First : g.First;
                plan.Stays.Add(new Stay { Name = worst.Name, Reason = shelf.OnHandheld ? Reason(g.Why, worst.Fit).Replace("on server", "on handheld") : shelf.Own ? Reason(g.Why, worst.Fit).Replace("on server", "in folder") : Reason(g.Why, worst.Fit), Files = g.Files.Select(f => f.Name).ToList(), Paths = g.Files.Select(f => f.Path).ToList() });
            }
            return plan;
        }

        // The console the folder is named for, or one of the folders above it, up to the one that was chosen.
        static Console Suggest(Found f)
        {
            for (string at = f.Folder; at != null && at.Length >= f.Root.TrimEnd('\\').Length; at = Path.GetDirectoryName(at)) { Console one = Consoles.Guess(Path.GetFileName(at)); if (one != null) return one; }
            return null;
        }

        static void Place(Sorted g, Shelf shelf, Plan plan)
        {
            string c = g.Console, name = g.Alone ? g.First.Stem : g.Name; Func<Found, Entry> entry = f => new Entry { Path = f.Path, Name = f.Name, Size = f.Size };
            // The game itself first, then what is with it.
            Shelf.Match same = shelf.FindZip(g.First.Key) ?? shelf.Find(c, new[] { g.First }.Concat(g.Files.Where(f => f != g.First)).Select(entry));
            if (same != null && !same.Whole) { g.Why = "is there already without some of its files"; return; }
            if (same != null) { if (same.New) plan.Twice++; else { plan.Have++; plan.There.Add(same.Console + "|" + same.Name); } return; }
            if (!shelf.Place.CanName(g.Alone ? g.First.Name : name)) { g.Why = "has a name that is too long"; return; }
            // Another game under a name that is taken: nothing is renamed here, so that is left to the player.
            if (!shelf.Claim(c, name)) { g.Why = "a different game there has its name"; return; }
            shelf.Add(c, name, g.Files.Select(entry).ToList(), g.First.Key);
            string at = shelf.FolderOf(c);
            plan.Go.Add(new Move { Title = name, Console = c, Folder = !g.Alone, To = at + "\\" + (g.Alone ? g.First.Name : name), Pieces = g.Files.Select(f => new Piece { From = f.Path, Below = g.To[f], Size = f.Size }).ToList() });
        }

        /// <summary>
        /// Says of each game that goes in which folder it was found. That is the folder its files lie in. A folder that holds this one game
        /// and nothing else of what goes is the game's own: then it is the folder above, where another game of the console is found there
        /// as well. So a console whose games each have a folder of their own has one place, and games that lie in several places have each of them.
        /// </summary>
        public static void Homes(Plan plan, IEnumerable<string> roots)
        {
            List<string> tops = roots.Select(r => r.TrimEnd('\\')).ToList(); Func<string, bool> top = at => at == null || tops.Any(t => t.Equals(at.TrimEnd('\\'), StringComparison.OrdinalIgnoreCase));
            Dictionary<string, int> below = new Dictionary<string, int>(StringComparer.OrdinalIgnoreCase); Dictionary<Move, string> at0 = new Dictionary<Move, string>();
            foreach (Move m in plan.Go)
            {
                List<string> folders = m.Pieces.Select(p => Path.GetDirectoryName(p.From)).Where(f => f != null).ToList(); if (folders.Count == 0) continue;
                // The folder all its files are in or below.
                string all = folders[0]; while (!folders.All(f => Below(f, all)) && Path.GetDirectoryName(all) != null) all = Path.GetDirectoryName(all); at0[m] = all;
                foreach (string f in folders) for (string up = f; up != null; up = top(up) ? null : Path.GetDirectoryName(up)) { int n; below.TryGetValue(up, out n); below[up] = n + 1; }
            }
            // A folder of its own, and the folder above it, which counts when another game of the console is found there too.
            Dictionary<Move, string> above = at0.Where(x => !top(x.Value) && below[x.Value] == x.Key.Pieces.Count && Path.GetDirectoryName(x.Value) != null).ToDictionary(x => x.Key, x => Path.GetDirectoryName(x.Value));
            Dictionary<string, int> found = new Dictionary<string, int>(StringComparer.OrdinalIgnoreCase);
            foreach (KeyValuePair<Move, string> one in at0) { string key = one.Key.Console + "|" + (above.ContainsKey(one.Key) ? above[one.Key] : one.Value); int n; found.TryGetValue(key, out n); found[key] = n + 1; }
            foreach (KeyValuePair<Move, string> one in at0) one.Key.Home = above.ContainsKey(one.Key) && found[one.Key.Console + "|" + above[one.Key]] > 1 ? above[one.Key] : one.Value;
        }

        /// <summary>Why a game stays, in the player's words.</summary>
        public static string Reason(string why, string ending)
        {
            foreach (string[] one in new[] {
                new[] { "which console", "Console unknown" }, new[] { "looked into", "File type unknown" }, new[] { "be opened", "File not readable" }, new[] { "different consoles", "Files of different consoles" },
                new[] { "damaged|not be read|no disc|not known", "Damaged" }, new[] { "is empty", "Empty" }, new[] { "archive to extract", "Extraction required" }, new[] { "more than one game", "Several games in one file" },
                new[] { "encrypted", "Encrypted disc" }, new[] { "same name|there twice", "Duplicate file name" }, new[] { "whether it is", "Game, update or DLC unknown" }, new[] { "without some of", "Incomplete on server" },
                new[] { "too long", "Name too long" }, new[] { "has its name", "Name used by another game" }, new[] { "is an update", "Update without game" }, new[] { "is DLC", "DLC without game" },
                new[] { "in another place", "Disc in another folder" }, new[] { "not there", "Disc file missing" } })
                if (Regex.IsMatch(why, one[0])) return one[1];
            return why.Contains("another ending") ? "Required extension: ." + ending : why.Contains("not a game file") ? "Not a game file" : "Not sorted";
        }

        // ---- which folders may be looked through ----

        /// <summary>The folders with one more: what is inside another is looked through once. The word is why it was not taken, or null.</summary>
        public static List<string> With(List<string> had, string added, string server, out string why)
        {
            why = null; string one = added;
            if (!Places.IsHandheld(added)) { one = Path.GetFullPath(added); if (one.Length > 3) one = one.TrimEnd('\\'); }
            why = Not(one, server); if (why != null) return had;
            if (had.Any(h => Below(one, h))) return had;
            return had.Where(h => !Below(h, one)).Concat(new[] { one }).ToList();
        }

        /// <summary>Why a folder is not looked through for the server, or null. Without the server's own folder only the folder itself counts.</summary>
        public static string Not(string folder, string server)
        {
            if (server != null && Below(folder, server)) return "Folder is the server\u2019s games folder";
            return folder.TrimEnd('\\').Equals(Environment.GetEnvironmentVariable("SystemDrive"), StringComparison.OrdinalIgnoreCase) ? "Entire drive not supported" : null;
        }
        internal static bool Below(string path, string folder) { return (path.TrimEnd('\\') + "\\").StartsWith(folder.TrimEnd('\\') + "\\", StringComparison.OrdinalIgnoreCase); }
        /// <summary>Why nothing was found in these folders, where the server's own library lies in each of them: it is passed over, and it was all there is.</summary>
        public static string Nothing(IEnumerable<string> folders, string server) { return server != null && folders.Any() && folders.All(f => !Places.IsHandheld(f) && Below(server, f)) ? Not(server, server) : null; }
    }

    /// <summary>The server's games for a handheld without PixelRelay: every console of the server.</summary>
    public static class FromServer
    {
        static bool IsGame(Entry one)
        {
            if (one.Name.EndsWith(Names.Partial, StringComparison.OrdinalIgnoreCase) || one.Name.StartsWith(".") || one.Name.StartsWith("[BIOS]", StringComparison.OrdinalIgnoreCase)) return false;
            return one.Folder ? !one.Name.Equals("bios", StringComparison.OrdinalIgnoreCase) : !PixelRelay.Look.IsNever(Path.GetExtension(one.Name).ToLowerInvariant()) && one.Size > 0;
        }

        /// <summary>How many games the server has.</summary>
        public static int Count(GamesFolder server)
        {
            return ThisPc.Itself.List(server.Root).Where(e => e.Folder).Select(e => server.Inside ? Path.Combine(e.Path, "roms") : e.Path).Where(ThisPc.Itself.There).Sum(at => ThisPc.Itself.List(at).Count(IsGame));
        }

        /// <summary>
        /// The folder that holds the console folders: the one that was chosen, or the one above it when a console's own folder was.
        /// </summary>
        public static string GamesFolderOf(string chosen)
        {
            string leaf = chosen.Substring(chosen.LastIndexOf('\\') + 1), above = chosen.Substring(0, chosen.LastIndexOf('\\'));
            // Above a storage there is no folder.
            return Consoles.OfFolder(leaf) != null && above.Substring(Places.Handheld.Length).Contains("\\") ? above : chosen;
        }

        /// <summary>One game as the server keeps it: a file, a folder, or files side by side that a list of discs holds together.</summary>
        sealed class Kept0 { public string Name; public bool Folder; public List<Entry> Files; public Func<Entry, string> Below; }

        static IEnumerable<Kept0> Games(string at)
        {
            List<Entry> all = ThisPc.Itself.List(at).Where(IsGame).ToList(); Dictionary<string, Entry> loose = all.Where(e => !e.Folder).ToDictionary(e => e.Name, StringComparer.OrdinalIgnoreCase); Dictionary<string, string> up = loose.Keys.ToDictionary(n => n, n => n, StringComparer.OrdinalIgnoreCase); Func<string, string> top = null; top = n => up[n] == n ? n : top(up[n]);
            foreach (Entry list in loose.Values.Where(e => Shelf.IsList(e.Name)))
            {
                List<string> named; try { named = PixelRelay.Sort.Named(list.Path, Path.GetExtension(list.Name).ToLowerInvariant()).ToList(); } catch (IOException) { continue; } catch (UnauthorizedAccessException) { continue; }
                foreach (string one in named) if (loose.ContainsKey(one)) up[top(one)] = top(list.Name);
            }
            foreach (Entry one in all.Where(e => e.Folder)) { Entry folder = one; yield return new Kept0 { Name = one.Name, Folder = true, Files = Places.Walk(one.Path, null, null).ToList(), Below = f => f.Path.Substring(folder.Path.Length).TrimStart('\\') }; }
            foreach (IGrouping<string, Entry> set in loose.Values.GroupBy(e => top(e.Name)))
            {
                List<Entry> files = set.ToList(); if (files.Count == 1) { yield return new Kept0 { Name = files[0].Name, Files = files, Below = f => f.Name }; continue; }
                Entry lead = files.OrderBy(f => f.Name.EndsWith(".m3u", StringComparison.OrdinalIgnoreCase) ? 0 : Shelf.IsList(f.Name) ? 1 : 2).ThenBy(f => f.Name, StringComparer.OrdinalIgnoreCase).First(); yield return new Kept0 { Name = Path.GetFileNameWithoutExtension(lead.Name), Folder = true, Files = files, Below = f => f.Name };
            }
        }

        /// <summary>The server's consoles, with the games the handheld lacks of each. Those that were found on it already, by console and name, are not looked for again.</summary>
        public static Plan Plan(GamesFolder server, Shelf handheld, Action<int> step, HashSet<string> there = null)
        {
            Plan plan = new Plan(); int seen = 0;
            foreach (Entry console in ThisPc.Itself.List(server.Root).Where(e => e.Folder))
            {
                Console known = Consoles.OfServerFolder(console.Name); string id = known == null ? console.Name.ToLowerInvariant() : known.Id;
                string to = handheld.FolderOf(id), at = server.Inside ? Path.Combine(console.Path, "roms") : console.Path;
                if (!ThisPc.Itself.There(at)) continue;
                foreach (Kept0 one in Games(at))
                {
                    List<Entry> files = one.Files; if (files.Count == 0) continue; step(seen += files.Count);
                    string name = one.Folder ? one.Name : Path.GetFileNameWithoutExtension(one.Name), why = null; if (there != null && files.Select(f => f.Path.Substring(at.TrimEnd('\\').Length + 1).Split('\\')[0]).Any(n => there.Contains(id + "|" + n))) { plan.Have++; continue; }
                    Shelf.Match same = handheld.Find(id, files.OrderBy(f => f.Path.Count(c => c == '\\')).ThenBy(f => f.Path, StringComparer.OrdinalIgnoreCase));
                    if (same != null && same.Whole) { plan.Have++; plan.There.UnionWith(same.Files.Select(f => f.Path)); continue; }
                    if (same != null) why = "Incomplete on handheld";
                    else if (!handheld.Place.CanName(one.Name) || files.Any(f => !handheld.Place.CanName(f.Name))) why = "Name too long";
                    else if (!handheld.Claim(id, name)) why = "Name used by another game";
                    if (why != null) { plan.Stays.Add(new Stay { Name = one.Name, Reason = why, Files = files.Select(f => f.Name).ToList() }); continue; }
                    handheld.Add(id, name, files, null);
                    plan.Go.Add(new Move { Title = name, Console = id, Folder = one.Folder, To = to + "\\" + one.Name, Pieces = files.Select(f => new Piece { From = f.Path, Below = one.Below(f), Size = f.Size }).ToList() });
                }
            }
            foreach (Move m in plan.Go) if (!m.Folder) m.Pieces[0].Below = Path.GetFileName(m.To);
            return plan;
        }
    }
}
