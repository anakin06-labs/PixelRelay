// The pages as pictures, for looking at them: made-up games, no window, nothing that listens, no folder looked into.
using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Linq;
using System.Threading;
using At0 = PixelRelayHelper.At;

namespace PixelRelayHelper
{
    static class Samples
    {
        public static void Save(string folder)
        {
            Directory.CreateDirectory(folder);
            foreach (KeyValuePair<string, Scene> one in All()) using (Window window = new Window(one.Value)) using (Bitmap picture = window.Picture()) picture.Save(Path.Combine(folder, one.Key + ".png"));
        }

        const string Install = "Install";
        const long GB = 1L << 30;
        static readonly Device duo = new Device { Name = "Pocket Duo", Root = Places.Handheld + "Pocket Duo" };

        static List<Tile> Tiles(int copied, params object[] all)
        {
            List<Tile> tiles = new List<Tile>();
            for (int i = 0; i < all.Length; i += 2) { int n = (int)all[i + 1], here = Math.Min(n, copied); copied -= here; tiles.Add(new Tile { Id = (string)all[i], Count = n, Done = here, Size = n * (GB / 45) }); }
            return tiles;
        }
        static List<Tile> Ten(int copied) { return Tiles(copied, "gba", 118, "snes", 74, "nes", 52, "psx", 41, "n64", 31, "psp", 28, "nds", 25, "ps2", 22, "genesis", 12, "ngc", 9); }
        static View Of(Stage stage, List<Tile> tiles, int toCheck, params string[] sources)
        {
            int all = tiles.Sum(t => t.Count);
            return new View { Stage = stage, Sources = sources.ToList(), Tiles = tiles, All = all, Games = all, Arrived = tiles.Sum(t => t.Done), Size = 38 * GB, ToCheck = toCheck, Free = 420 * GB, CanCopy = all > 0, Files = 1250 };
        }
        /// <summary>A page of "Sync with handheld".</summary>
        static Scene Hand(Page page, Action<Scene> with) { Scene s = At(page, Way.HandheldToServer, new View()); s.Hand = duo.Name; s.Lost = true; with(s); return s; }
        static Pair Two(int up, int down, int? both, int stays) { Pair p = new Pair { Up = up, UpSize = up * (GB / 7), Down = down, DownSize = down * (GB / 11), Both = both }; for (int i = 0; i < stays; i++) p.Out.Add(Stays("x", "Damaged")); return p; }
        /// <summary>Over Wi-Fi: so many more games of several files are missing on the server.</summary>
        static Pair Lacks(Pair two, int several) { for (int i = 0; i < several; i++) two.Several.Add(Stays("Game " + (i + 1), "Several files \u00B7 Use cable")); return two; }
        static Scene Goes(Way way, View view, Pair two) { Scene s = Work(way, view); s.Hand = duo.Name; s.Pair = two; return s; }
        static Scene At(Page page, Way way, View view) { view.Way = way; if (way != Way.PcToServer) view.Handheld = view.Handheld ?? duo; return new Scene { Page = page, View = view, Server = Library, ServerFree = 420 * GB }; }
        const string Library = @"C:\RomM\library";
        static Scene Work(Way way, View view) { return At(Page.Work, way, view); }
        static View Lists(View view) { view.Asked = 3; view.Out = 8; return view; }
        static View With(View view, Action<View> change) { change(view); return view; }
        static View Ticks(int few)
        {
            View view = Of(Stage.Ready, Ten(0), 0); foreach (int i in new[] { 0, 1, 6 }.Take(few)) view.Tiles[i].Ticked = true;
            view.Games = view.Tiles.Where(t => t.Ticked).Sum(t => t.Count); view.Size = view.Tiles.Where(t => t.Ticked).Sum(t => t.Size); view.Free = 203 * GB; view.CanCopy = few > 0; view.OnServer = 412; return view;
        }
        static Ask Asked(string name, string answer, params string[] files) { return new Ask { Name = name, Folder = name, Answer = answer, Files = files.ToList() }; }
        static Stay Stays(string name, string reason, params string[] files) { return new Stay { Name = name, Reason = reason, Files = files.Length == 0 ? new List<string> { name } : files.ToList() }; }

        internal static Dictionary<string, Scene> All()
        {
            const string games = @"D:\Games"; string deep = @"D:\Backup of the old computer\Everything from the attic\Consoles and handhelds\Collections\Sorted by hand in winter\My games";
            Dictionary<string, Scene> all = new Dictionary<string, Scene>(); Action<string, Guide> guide = (name, g) => all[name] = new Scene { Page = Page.Setup, Guide = g };
            // ---- setting up ----
            guide("1-1-start", Setup.First()); guide("1-1-start-set-up", Setup.First(true)); guide("1-1-start-connected", Setup.First(false, true)); guide("1-1-start-both", Setup.First(true, true)); guide("1-2-folder", MadeUpPc.Page(At0.Folder, null)); guide("1-3-next", MadeUpPc.Page(At0.Next, null, "Next")); guide("1-4-options", MadeUpPc.Page(At0.Options, null, "Next", "Options"));
            guide("1-5-building", MadeUpPc.Page(At0.Building, p => p.Holds = PixelRelayHelper.Work.Docker, Install)); guide("1-6-restart", MadeUpPc.Page(At0.Restart, p => p.Says[PixelRelayHelper.Work.Virtualization] = Answer.Restart, Install)); guide("1-7-account", MadeUpPc.Page(At0.Account, null, Install)); guide("1-8-ready", MadeUpPc.Page(At0.Ready, p => p.Has = true, Install));
            guide("2-1-full", MadeUpPc.Page(At0.Folder, p => p.Its = new Spot { Folder = @"E:\Games", Free = 2 * GB })); guide("2-2-already", MadeUpPc.Page(At0.Already, p => { p.There.Server = @"C:\RomM"; p.Remembered = new Kept { Folder = @"D:\RomM", Begun = true }; })); guide("2-3-permission", MadeUpPc.Page(At0.Permission, p => p.Holds = PixelRelayHelper.Work.Permission, Install)); guide("2-4-bios", MadeUpPc.Page(At0.Bios, p => p.Says[PixelRelayHelper.Work.Virtualization] = Answer.Bios, Install));
            guide("2-5-docker-asks", MadeUpPc.Page(At0.Building, p => { p.Holds = PixelRelayHelper.Work.Docker; p.DockerAsks = Asking.Answer; }, Install)); guide("2-6-not-reached", MadeUpPc.Page(At0.Ready, p => { p.Has = true; p.There.PublicNetwork = "Home Wi-Fi"; }, Install)); guide("2-7-no-internet", MadeUpPc.Page(At0.Problem, p => p.Says[PixelRelayHelper.Work.Docker] = Answer.NoInternet, Install));
            guide("2-a-details", MadeUpPc.Page(At0.Problem, p => { p.Writes = "error getting credentials - err: exec: \"docker-credential-desktop\": executable file not found in %PATH%, out: ``"; p.Says[PixelRelayHelper.Work.RomM] = Answer.Failed; }, Install, "Details"));
            guide("2-8-wrong", MadeUpPc.Page(At0.Problem, p => { p.Writes = "Port in use by another program"; p.Says[PixelRelayHelper.Work.RomM] = Answer.Failed; }, Install)); guide("2-9-stop", MadeUpPc.Page(At0.Stop, p => p.Holds = PixelRelayHelper.Work.Docker, Install, "Cancel"));
            guide("4-1-server-there", MadeUpPc.Page(At0.Ready, p => { p.There = new Standing { Server = @"C:\RomM", Virtualization = true, Docker = true, Runs = true, Account = true, AsksForFeatures = false, AsksForNetwork = false, Address = "192.0.2.20:8080" }; })); guide("4-2-server-stopped", MadeUpPc.Page(At0.Stopped, p => { p.There = new Standing { Server = @"C:\RomM", Virtualization = true, Docker = true, AsksForFeatures = false, AsksForNetwork = false }; }));
            guide("4-3-drive", MadeUpPc.Page(At0.Folder, p => { p.Its = new Spot { Folder = @"D:\A folder with a long name of its own\In another one\RomM", Free = 90 * GB, Is = SpotIs.OneDrive }; p.There.LittleMemory = 6 * GB; })); guide("4-4-still-off", MadeUpPc.Page(At0.Bios, p => { p.Goes = false; p.There.OpensBios = false; p.Says[PixelRelayHelper.Work.Virtualization] = Answer.Bios; }, Install, "Restart")); guide("4-5-no-restart", MadeUpPc.Page(At0.Restart, p => { p.Goes = false; p.Says[PixelRelayHelper.Work.Docker] = Answer.RestartForDocker; }, Install, "Restart"));
            guide("4-a-little-room", MadeUpPc.Page(At0.Folder, p => p.Its = new Spot { Folder = @"D:\Games\RomM", Free = 12 * GB, DockerFree = 143 * GB })); guide("4-b-docker-room", MadeUpPc.Page(At0.Folder, p => p.Its = new Spot { Folder = @"D:\Games\RomM", Free = 420 * GB, DockerFree = 3 * GB })); guide("4-c-other-docker", MadeUpPc.Page(At0.Already, p => p.There.OtherDocker = true, "Next")); guide("4-d-old-data", MadeUpPc.Page(At0.Already, p => p.There.OldData = true, "Next"));
            guide("2-5-docker-window", MadeUpPc.Page(At0.Building, p => { p.Holds = PixelRelayHelper.Work.Docker; p.DockerAsks = Asking.Window; }, Install)); guide("4-e-paused", MadeUpPc.Page(At0.Building, p => { p.Holds = PixelRelayHelper.Work.Docker; p.DockerAsks = Asking.Start; }, Install)); guide("4-h-ready-long", MadeUpPc.Page(At0.Ready, p => { const string at = @"D:\Games\Emulation\My game server"; p.Has = true; p.Its = new Spot { Folder = at, Is = SpotIs.Server }; p.There = new Standing { Server = at, Virtualization = true, Docker = true, Runs = true, Account = true, OnlyHere = true, AsksForFeatures = false, AsksForNetwork = false }; p.Remembered = new Kept { Folder = at, StartWithWindows = false }; }, "Next")); guide("4-i-ready-all", MadeUpPc.Page(At0.Ready, p => { p.Has = true; p.There.Guard = "Norton 360"; }, "Next", "Options", "Start with Windows", "Back", "Accept Docker terms", "Install"));
            // The page at work, at each of its steps, and as it is seen last before the next one.
            Standing stopped = new Standing { Server = @"C:\RomM", Virtualization = true, Docker = true, AsksForFeatures = false, AsksForNetwork = false }; guide("1-0-looking", Setup.Looks0());
            foreach (PixelRelayHelper.Work one in new[] { PixelRelayHelper.Work.Virtualization, PixelRelayHelper.Work.Docker, PixelRelayHelper.Work.RomM, PixelRelayHelper.Work.Network }) { PixelRelayHelper.Work step = one; guide("1-5-" + (int)step + "-installing", MadeUpPc.Page(At0.Building, p => { p.Holds = step; if (step == PixelRelayHelper.Work.Docker || step == PixelRelayHelper.Work.RomM) p.Doing = Doing.Downloading; }, Install)); if (step != PixelRelayHelper.Work.Virtualization) guide("4-2-" + (int)step + "-starting", MadeUpPc.Page(At0.Building, p => { p.There = stopped; p.Holds = step; }, "Start server")); }
            guide("1-5-1-over", MadeUpPc.Page(At0.Building, p => { p.Lingers = 60000; p.Says[PixelRelayHelper.Work.Virtualization] = Answer.Restart; }, Install)); guide("1-5-2-over", MadeUpPc.Page(At0.Building, p => p.Lingers = 60000, Install)); guide("4-2-5-over", MadeUpPc.Page(At0.Building, p => { p.There = stopped; p.Has = true; p.Lingers = 60000; }, "Start server"));
            guide("1-3-agreed", MadeUpPc.Page(At0.Next, null, "Next", "Accept Docker terms")); guide("1-3-virtual-there", MadeUpPc.Page(At0.Next, p => p.There.Virtualization = true, "Next")); guide("1-3-docker-there", MadeUpPc.Page(At0.Next, p => { p.There.Virtualization = p.There.Docker = true; p.There.AsksForFeatures = p.There.AsksForNetwork = false; }, "Next"));
            guide("4-f-guard", MadeUpPc.Page(At0.Ready, p => { p.Has = true; p.There.Guard = "Norton 360"; }, Install));
            guide("4-6-only-here", MadeUpPc.Page(At0.Ready, p => { p.Has = true; }, "Next", "Options", "Sync over Wi-Fi", "Start with Windows", "Back", "Accept Docker terms", "Install")); guide("4-7-no-network", MadeUpPc.Page(At0.Ready, p => { p.Has = true; p.There.Address = null; }, Install)); guide("4-8-no-browser", MadeUpPc.Page(At0.Account, p => p.Goes = false, Install)); guide("4-9-administrator", MadeUpPc.Page(At0.Next, p => { p.There.AsksForAdministrator = true; p.There.Docker = true; p.There.Virtualization = true; }, "Next"));
            foreach (Answer one in new[] { Answer.CannotRun, Answer.WindowsTooOld, Answer.Forbidden, Answer.Refused, Answer.NoVirtualization, Answer.OtherInstallation, Answer.Full, Answer.DockerForWindows, Answer.DockerTooOld, Answer.DockerNoEntry, Answer.DockerClosed, Answer.DockerSilent, Answer.DownloadBusy, Answer.RommSilent }) { Answer said = one; guide("5-" + one, said == Answer.CannotRun ? MadeUpPc.Page(At0.Problem, p => { p.There.Fit = said; p.There.Why = "32-bit Windows \u00B7 64-bit required"; }, "Next") : MadeUpPc.Page(At0.Problem, p => { p.Says[PixelRelayHelper.Work.Docker] = said; p.Its = new Spot { Folder = @"C:\RomM", Free = 420 * GB, DockerFree = GB / 4 }; if (said == Answer.Full) p.There.Docker = true; }, Install)); }

            guide("4-k-options", MadeUpPc.Page(At0.Options, p => { p.There = new Standing { Server = @"C:\RomM", Virtualization = true, Docker = true, Runs = true, Account = true, AsksForFeatures = false, AsksForNetwork = false, Address = "192.0.2.20:8080" }; }, "Options"));
            guide("4-j-too-old", MadeUpPc.Page(At0.Ready, p => { p.There = new Standing { Server = @"C:\RomM", Virtualization = true, Docker = true, Runs = true, Account = true, TooOld = "5.4.1", AsksForFeatures = false, AsksForNetwork = false, Address = "192.0.2.20:8080" }; }));

            // ---- connecting one that is there ----
            Server nas = new Server("http://192.0.2.40:8080", GamesFolder.Known(@"\\DISKSTATION\romm\library\roms", false), new Whose { Name = "DISKSTATION" }); const string there = "192.0.2.40:8080", its = @"\\DISKSTATION\romm\library", found = "RomM 5.5.2 found"; Action<string, string, string, string, string, string> connect = (name, page, typed, chosen, a, f) => guide(name, Connect.Sample(nas, page, typed, chosen, a, f));
            guide("8-0-found", Connect.Sample(@"C:\RomM")); connect("8-1-empty", "Form", "", "", null, null); connect("8-2-both", "Form", there, its, found, "1.2 TB free"); connect("8-3-not-reached", "Form", there, "", "!Not reached", null); connect("8-4-not-that", "Form", there, @"\\DISKSTATION\movies", found, "!Not a RomM library"); connect("8-5-ready", "Ready", "", "", null, null); guide("8-5-ready-long", Connect.Sample(new Server("http://192.0.2.40:8080", GamesFolder.Known(@"\\DISKSTATION\media\games and emulation\collections\retro handhelds\romm\library\roms", false), new Whose { Name = "DISKSTATION" }), "Ready", "", "", null, null)); connect("8-6-away", "Away", "", "", null, null); connect("8-7-checking", "Form", there, its, "Checking", "Checking"); connect("8-8-looking", "Looking", "", "", null, null);

            // ---- copying ----
            all["3-7-found"] = Work(Way.PcToServer, Lists(Of(Stage.Ready, Ten(0), 11, games))); all["3-b-second"] = Work(Way.PcToServer, With(Of(Stage.Ready, Tiles(0, "gba", 7, "snes", 5), 0, games), v => { v.Have = 400; v.MayMove = v.CanMove = true; })); all["3-7-found"].View.MayMove = all["3-7-found"].View.CanMove = true;
            all["a-1-ask"] = At(Page.Move, Way.PcToServer, Of(Stage.Ready, Ten(0), 0, games)); all["a-2-moved"] = Work(Way.PcToServer, With(Lists(Of(Stage.Done, Ten(412), 11, games)), v => v.Moves = true)); all["a-2-moved"].GoesOn = true; all["a-3-moved-second"] = Work(Way.PcToServer, With(Of(Stage.Done, Tiles(12, "gba", 7, "snes", 5), 0, games), v => { v.Moves = true; v.Have = 400; v.Out = 8; })); all["a-3-moved-second"].GoesOn = true;
            all["a-4-stopped"] = Work(Way.PcToServer, With(Of(Stage.Stopped, Ten(88), 0, games), v => v.Moves = v.MayMove = v.CanMove = true)); all["a-5-nearly-full"] = Work(Way.PcToServer, With(Of(Stage.Ready, Ten(0), 0, games), v => { v.NoRoom = v.MayMove = v.CanMove = true; v.CanCopy = false; v.Free = 26 * GB; })); all["a-6-folders"] = At(Page.Move, Way.PcToServer, Of(Stage.Ready, Ten(0), 0, deep, @"E:\More"));
            Func<Action<Scene>, Scene> source = with => { Scene one = At(Page.Source, Way.PcToServer, new View()); with(one); return one; }; guide("9-1-ways", Window.Ways(true)); guide("9-2-no-server", Window.Ways(false)); all["9-3-source"] = source(x => { }); all["9-4-source-both"] = source(x => { x.Sticks.Add(new Stick { Name = "SANDISK (E:)", Root = @"E:\" }); }); all["9-4-usb-none"] = source(x => x.Drives = true); all["9-4-usb"] = source(x => { x.Drives = true; x.Sticks.Add(new Stick { Name = "SANDISK (E:)", Root = @"E:\" }); }); all["9-6-source-folder"] = source(x => { x.Place = @"D:\Sorted games"; x.ServerFree = 512 * GB; }); all["9-5-source-nas"] = source(x => { x.Far = true; x.Named = "DISKSTATION"; x.ServerFree = 1230 * GB; x.Drives = true; for (int i = 0; i < 4; i++) x.Sticks.Add(new Stick { Name = "Backup " + i + " (" + (char)('E' + i) + ":)", Root = "" + i }); });
            all["9-6-refused"] = Work(Way.PcToServer, new View()); all["9-6-refused"].Refused = "Folder is the server\u2019s games folder"; all["9-6-refused"].Folder = @"C:\RomM\library\roms";
            all["3-9-copying"] = Work(Way.PcToServer, With(Of(Stage.Copying, Ten(173), 11, games), v => { v.Now = "Super Mario World"; })); all["3-a-done"] = Work(Way.PcToServer, Lists(Of(Stage.Done, Ten(412), 11, games))); all["3-a-done"].GoesOn = true;
            Scene check = At(Page.Check, Way.PcToServer, Of(Stage.Ready, Ten(0), 11, games)); check.Asks = new List<Ask> { Asked("misc", "psx", "Track01.bin", "Game.bin", "a", "b", "c", "d"), Asked("new", null, "backup.iso", "untitled.iso", "c") }; check.Asks[0].Files = new List<string> { "Track01.bin", "Game.bin", "Disc.bin", "Data.bin", "Track02.bin", "Rom.bin" };
            Scene stays = At(Page.Check, Way.PcToServer, Of(Stage.Ready, Ten(0), 11, games)); stays.Files = true; all["7-files"] = stays; stays.Stays = new List<Stay> { Stays("Sonic Adventure.chd", "Damaged"), Stays("Mario Pack.zip", "Several games in one file") }; foreach (Stay one in stays.Stays) one.Paths.Add(games + "\\" + one.Name); all["7-check"] = check;
            guide("2-6-waits-for-windows", MadeUpPc.Page(At0.Permission, p => { p.HoldsAllow = true; p.There = new Standing { Server = @"C:\RomM", Virtualization = true, Docker = true, Runs = true, Account = true, AsksForFeatures = false, AsksForNetwork = false, Address = "192.0.2.20:8080", PublicNetwork = "Home Wi-Fi" }; }, "Allow"));
            guide("4-g-kept-out", MadeUpPc.Page(At0.Ready, p => { p.Has = true; p.There.KeptOut = true; }, Install));
            // ---- a handheld and the server ----
            const string wired = "USB cable", wifi = "Wi-Fi"; Func<int, Action<Scene>> several = n => s => { s.By = wired; for (int i = 0; i < n; i++) s.Cable.Add(new Device { Name = new[] { "Pocket Nova", "Pocket Duo", "Pocket Classic", "Pocket Mini" }[i], Root = "" + i }); };
            all["h-1-none"] = Hand(Page.Handhelds, s => { }); all["h-1-there"] = Hand(Page.Handhelds, s => s.Cable.Add(duo)); all["h-2-cable-none"] = Hand(Page.Handhelds, s => s.By = wired); all["h-2-cable"] = Hand(Page.Handhelds, several(2)); all["h-2-cable-many"] = Hand(Page.Handhelds, several(4)); all["h-3-air-none"] = Hand(Page.Handhelds, s => { s.By = wifi; s.Searching = true; }); all["h-3-air"] = Hand(Page.Handhelds, s => { s.By = wifi; s.Air = "Nova"; s.Searching = true; }); all["h-5-port"] = Hand(Page.Handhelds, s => { s.By = wifi; s.NoAir = true; }); all["h-4-far"] = Hand(Page.Handhelds, s => { s.Far = true; s.Named = "DISKSTATION"; s.ServerFree = 1230 * GB; }); all["h-5-firewall"] = Hand(Page.Handhelds, s => { s.By = wifi; s.Searching = s.Blocked = true; });
            all["h-6-folder"] = Hand(Page.Homes, s => s.Homes = new List<Home> { new Home { Name = "SD card \\ ROMs", Root = "x", Found = true } }); all["h-7-empty"] = Hand(Page.Homes, s => s.Homes = new List<Home> { new Home { Name = "SD card", Root = "x", Free = 203 * GB }, new Home { Name = "Internal shared storage", Root = "y", Free = 58 * GB } });
            all["h-8-comparing"] = Hand(Page.Compared, s => { s.HandFolder = "SD card \\ ROMs"; s.View.Stage = Stage.Looking; s.View.Files = 640; }); all["h-9-compared"] = Hand(Page.Compared, s => s.Pair = Two(23, 412, 72, 2)); all["h-a-uploaded"] = Hand(Page.Compared, s => { s.Pair = Two(0, 412, 95, 2); s.Came = "23 uploaded"; s.GoesOn = true; }); all["h-b-downloaded"] = Hand(Page.Compared, s => { s.Pair = Two(0, 195, 312, 2); s.Came = "217 downloaded"; s.GoesOn = true; }); all["h-c-downloaded-alone"] = Hand(Page.Compared, s => { s.Pair = Two(0, 267, 217, 0); s.Came = "217 downloaded"; s.GoesOn = true; });
            all["h-d-air"] = Hand(Page.Compared, s => { s.Hand = "Nova"; s.OnAir = true; s.Pair = Lacks(Two(23, 412, null, 0), 3); }); all["h-e-gone"] = Hand(Page.Compared, s => { s.Pair = Two(23, 412, 72, 0); s.Pair.Connected = false; }); all["h-e-gone-air"] = Hand(Page.Compared, s => { s.Hand = "Nova"; s.OnAir = true; s.Pair = Two(23, 412, null, 0); s.Pair.Connected = false; }); all["h-f-full"] = Hand(Page.Compared, s => { s.Pair = Two(23, 412, 72, 0); s.Pair.Fits = false; s.ServerFree = 2 * GB; }); all["h-g-same"] = Hand(Page.Compared, s => s.Pair = Two(0, 0, 95, 0));
             all["h-d-air-several"] = Hand(Page.Compared, s => { s.Hand = "Nova"; s.OnAir = true; s.Pair = Lacks(Two(0, 0, 40, 0), 3); }); all["h-d-air-full"] = Hand(Page.Compared, s => { s.Hand = "Nova"; s.OnAir = true; s.Pair = Lacks(Two(1223, 412, 40, 0), 113); s.Pair.Fits = false; s.ServerFree = 2 * GB; });
            all["i-7-air-some-failed"] = Hand(Page.Compared, s => { s.Hand = "Nova"; s.OnAir = true; s.Pair = Two(23, 3, 412, 3); s.Came = Words.Copied(305, 308); });
            all["7-several"] = At(Page.Check, Way.HandheldToServer, new View()); all["7-several"].Files = all["7-several"].Several = true; all["7-several"].Stays = Lacks(new Pair(), 3).Several; all["7-failed"] = At(Page.Check, Way.HandheldToServer, new View()); all["7-failed"].Files = true; all["7-failed"].Stays = new List<Stay> { Stays("Metroid Fusion (USA).gba", "Name used by another game"), Stays("Golden Sun (USA).gba", "Not enough storage"), Stays("Advance Wars (USA).gba", "Copy error") };
            all["i-1-upload"] = Goes(Way.HandheldToServer, With(Of(Stage.Copying, Tiles(14, "gba", 9, "snes", 14), 0), v => v.Now = "Chrono Trigger"), Two(23, 412, 72, 0)); all["i-2-ticks"] = Goes(Way.ServerToHandheld, Ticks(3), Two(0, 412, 95, 0)); all["i-3-download"] = Goes(Way.ServerToHandheld, With(Of(Stage.Copying, Tiles(173, "gba", 118, "snes", 74, "nds", 25), 0), v => { v.Now = "Super Mario World"; v.Free = 203 * GB; foreach (Tile t in v.Tiles) t.Ticked = true; }), Two(0, 412, 95, 0)); all["i-4-stopped"] = Goes(Way.ServerToHandheld, With(Of(Stage.Stopped, Tiles(88, "gba", 118, "snes", 74, "nds", 25), 0), v => { v.Free = 203 * GB; v.Gone = true; v.CanCopy = false; foreach (Tile t in v.Tiles) t.Ticked = true; }), Two(0, 412, 95, 0));
            all["b-looking"] = Work(Way.PcToServer, With(new View(), v => { v.Stage = Stage.Looking; v.Sources = new List<string> { games }; v.Files = 1250; }));
            all["b-comparing"] = Work(Way.PcToServer, With(new View(), v => { v.Stage = Stage.Looking; v.Sources = new List<string> { games }; v.Files = 1250; v.Compares = true; v.Compared = 640; }));
            all["c-nothing"] = Work(Way.PcToServer, Of(Stage.Ready, Tiles(0), 0, games)); all["c-all-there"] = Work(Way.PcToServer, With(Of(Stage.Ready, Tiles(0), 3, games), v => { v.Have = 412; v.Size = 0; }));
            all["c-one"] = Work(Way.PcToServer, With(Of(Stage.Ready, Tiles(0, "gba", 1), 1, deep), v => { v.Size = 5 << 20; }));
            all["d-many"] = Work(Way.PcToServer, Of(Stage.Ready, Tiles(0, "ngpc", 2100, "fds", 1040, "wonderswan-color", 912, "gba", 800, "tg16", 700, "atari7800", 90, "sms", 88, "gbc", 80, "segacd", 70, "sega32", 60, "psvita", 51, "ps3", 50, "neogeocd", 40, "virtualboy", 30, "3ds", 29, "wii", 20, "switch", 19, "arcade", 18, "xbox", 17, "3do", 16, "lynx", 9, "jaguar", 8, "dc", 7, "saturn", 1), 1200, games, @"E:\More", @"F:\Old")); all["d-many"].View.Asked = 1250; all["d-many"].View.Out = 12500; all["d-many"].View.Have = 4120;
            all["e-no-room"] = Work(Way.PcToServer, With(Of(Stage.Ready, Ten(0), 0, games), v => { v.NoRoom = true; v.CanCopy = false; v.Free = 26 * GB; }));
            all["f-stopped"] = Work(Way.PcToServer, Of(Stage.Stopped, Ten(88), 11, games));
            all["f-server-gone"] = Work(Way.PcToServer, With(Of(Stage.Stopped, Ten(88), 0, games), v => { v.Gone = v.ServerGone = true; v.CanCopy = false; v.Free = long.MaxValue; }));
            all["g-some-failed"] = Work(Way.PcToServer, With(Of(Stage.Done, Ten(409), 3, games), v => { v.Failed = v.Out = 3; })); all["g-some-failed"].GoesOn = true;
            all["i-5-too-full"] = Goes(Way.ServerToHandheld, With(Ticks(3), v => { v.NoRoom = true; v.CanCopy = false; v.Free = 3 * GB; }), Two(0, 412, 95, 0)); all["i-6-air-uploaded"] = Hand(Page.Compared, s => { s.Hand = "Nova"; s.OnAir = true; s.Pair = Lacks(Two(0, 412, 95, 0), 3); s.Came = "23 uploaded"; });
            all["k-other-letters"] = Work(Way.PcToServer, With(Of(Stage.Copying, Ten(20), 0, @"D:\\u30b2\u30fc\u30e0"), v => { v.Sources = new List<string> { "D:\\\u30b2\u30fc\u30e0" }; v.Now = "\u30bc\u30eb\u30c0\u306e\u4f1d\u8aac \u795e\u3005\u306e\u30c8\u30e9\u30a4\u30d5\u30a9\u30fc\u30b9 (Japan)"; }));
            Scene much = At(Page.Check, Way.PcToServer, Of(Stage.Ready, Ten(0), 300, games)); for (int i = 1; i <= 30; i++) much.Asks.Add(Asked("A folder with quite a long name of its own, number " + i, i == 2 ? "ngpc" : null, "The first of its files with a long name (USA) (Rev 1).bin", "The second of its files.bin", "third.bin")); for (int i = 0; i < 700; i++) much.Stays.Add(Stays("Game " + i + ".cue", "Files of different consoles", "Game.cue", "Game.bin")); much.Asks.Clear(); much.Files = true; all["l-much-to-check"] = much;
            return all;
        }
    }

    /// <summary>
    /// A PC that is made up, in the place of the real one: it says what it is told to say, writes down what would have been done, and
    /// does nothing. The pictures of the setup's pages and its tests are made with it.
    /// </summary>
    public sealed class MadeUpPc : ISetupPc
    {
        public Standing There = new Standing { Address = "192.0.2.20:8080" }; public Spot Its; public readonly Dictionary<Work, Answer> Says = new Dictionary<Work, Answer>(); public readonly List<string> Did = new List<string>(); public string Writes;
        /// <summary>The part that does not come to its end until it is let go.</summary>
        public Work? Holds; public readonly ManualResetEvent Free = new ManualResetEvent(false); public bool? Has = false; public bool Goes = true, Remembers = true;
        void Note(string what) { lock (Did) Did.Add(what); }
        public string All { get { lock (Did) return string.Join(" ", Did.ToArray()); } }

        /// <summary>How the PC is looked at. A test lets it take its time.</summary>
        public Action Looks = delegate { };
        public Standing Look(string folder = null) { Looks(); return There; }
        public readonly List<string> Shortcuts = new List<string>(); public void Shortcut(string address = null) { lock (Shortcuts) Shortcuts.Add(address ?? There.Here); }
        public Spot Spot(string folder) { return Its ?? new Spot { Folder = folder ?? @"C:\RomM", Free = 420L << 30, Is = There.Server != null && There.Server == (folder ?? @"C:\RomM") ? SpotIs.Server : SpotIs.New }; }
        public Answer Do(Work work, Kept with, Action<string> write) { Note(work.ToString()); if (Holds == work) Free.WaitOne(); if (Takes > 0) Thread.Sleep(Takes); if (Writes != null) write(Writes); Answer said; return Says.TryGetValue(work, out said) ? said : Answer.Ok; }
        /// <summary>How long each part takes, in milliseconds.</summary>
        public int Takes;
        /// <summary>For a picture of a step that is over.</summary>
        public int Lingers;
        /// <summary>Whether Allow waits for Windows until it is let go, and whether what Windows is asked for is still wanted.</summary>
        public bool HoldsAllow, IsWanted = true; public bool Wants { set { IsWanted = value; } }
        public Asking DockerAsks { get; set; }
        public Doing Doing { get; set; }
        public bool? HasAccount() { return Has; }
        public Answer Allow(Kept with) { Note("Allow"); if (HoldsAllow) { Free.WaitOne(); if (!IsWanted) return Answer.Failed; } if (!Goes) return Answer.Failed; There.PublicNetwork = null; There.KeptOut = false; return Answer.Ok; }
        public Answer SwitchDocker() { Note("Switch"); Says.Remove(Work.Docker); return Answer.Ok; }
        public bool Open(Thing what) { Note("Open:" + what); return Goes; }
        public bool OpenFolder(string folder) { Note("OpenFolder:" + folder); return Goes; }
        public Answer Restart(bool intoBios) { Note(intoBios ? "RestartIntoBios" : "Restart"); return Goes ? Answer.Ok : Answer.Failed; }
        public void Log(string line) { }
        public int Wakes; public void Awake(bool on) { if (on) Interlocked.Increment(ref Wakes); else Interlocked.Decrement(ref Wakes); }
        Kept kept; public Kept Remembered { get { return kept; } set { if (Remembers) kept = value; } }

        /// <summary>A page as the setup itself makes it, after these buttons were pressed.</summary>
        internal static Guide Page(At until, Action<MadeUpPc> with, params string[] presses)
        {
            MadeUpPc pc = new MadeUpPc(); if (with != null) with(pc); Setup setup = new Setup(pc) { Every = 20, Lingers = pc.Lingers }; Func<Func<bool>, bool> soon = so => { for (int i = 0; i < 500 && !so(); i++) Thread.Sleep(10); return so(); };
            setup.Begin(); soon(() => setup.Here != At.Looking);
            foreach (string one in presses)
            {
                if (one == "Install" && setup.Here == At.Folder) { setup.Press("Next"); if (setup.Show().Can == false) setup.Press("Accept Docker terms"); }
                setup.Press(one); if (pc.Lingers > 0) soon(() => setup.Over); else if (one == "Install" || one == "Start server") soon(() => setup.Here == until || (pc.Holds != null && pc.All.EndsWith(pc.Holds.ToString()) && setup.Here != At.Next));
            }
            soon(() => setup.Here == until); if (until == At.Building && pc.Holds != null) soon(() => pc.All.EndsWith(pc.Holds.ToString())); if (!pc.Goes && until != At.Account) soon(() => setup.Show().Bits.Any(b => b.Kind == BitKind.Warn)); if (setup.Here != until) throw new InvalidOperationException(until + " did not come: " + setup.Here); Guide shown = setup.Show(); setup.Dispose(); pc.Free.Set(); return shown;
        }
    }
}
