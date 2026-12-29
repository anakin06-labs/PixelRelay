// The pages as pictures, for looking at them: made-up games, no window, nothing that listens, no folder looked into.
using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Linq;

namespace PixelRelayHelper
{
    static class Samples
    {
        public static void Save(string folder)
        {
            Directory.CreateDirectory(folder);
            foreach (KeyValuePair<string, Scene> one in All()) using (Window window = new Window(one.Value)) using (Bitmap picture = window.Picture()) picture.Save(Path.Combine(folder, one.Key + ".png"));
        }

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
        static Scene At(Page page, Way way, View view) { return new Scene { Page = page, Way = way, View = view, Handheld = duo, Server = @"C:\RomM\library\roms", ServerFree = 420 * GB }; }
        static Scene Work(Way way, View view) { return At(Page.Work, way, view); }
        static View With(View view, Action<View> change) { change(view); return view; }
        static View Ticks(int few)
        {
            View view = Of(Stage.Ready, Ten(0), 0); foreach (int i in new[] { 0, 1, 6 }.Take(few)) view.Tiles[i].Ticked = true;
            view.Games = view.Tiles.Where(t => t.Ticked).Sum(t => t.Count); view.Size = view.Tiles.Where(t => t.Ticked).Sum(t => t.Size); view.Free = 203 * GB; view.CanCopy = few > 0; view.OnServer = 412; return view;
        }
        static Scene Wifi(Picture p) { Scene s = At(Page.Wifi, Way.PcToServer, new View()); s.Wifi = p; return s; }
        static Ask Asked(string name, string answer, params string[] files) { return new Ask { Name = name, Folder = name, Answer = answer, Files = files.ToList() }; }
        static Stay Stays(string name, string reason, params string[] files) { return new Stay { Name = name, Reason = reason, Files = files.Length == 0 ? new List<string> { name } : files.ToList() }; }

        static Dictionary<string, Scene> All()
        {
            const string games = @"D:\Games"; string deep = @"D:\Backup of the old computer\Everything from the attic\Consoles and handhelds\Collections\Sorted by hand in winter\My games";
            Dictionary<string, Scene> all = new Dictionary<string, Scene>(); Func<Picture> nova = () => new Picture { Stand = Stand.Ready, Handheld = "Nova", Connected = true, Free = 203 * GB, UpGames = 235, DownGames = 308, UpBytes = (long)(6.1 * GB), DownBytes = (long)(12.9 * GB), Up = true, Down = true, Total = 543, CanStart = true };
            all["1-start"] = At(Page.Start, Way.PcToServer, new View());
            all["2-sorted"] = Work(Way.PcToServer, Of(Stage.Ready, Ten(0), 11, games));
            all["3-wifi"] = Wifi(nova());
            all["4-folder"] = At(Page.Folder, Way.HandheldToServer, new View());
            all["5-copying"] = Work(Way.PcToServer, With(Of(Stage.Copying, Ten(173), 11, games), v => { v.Now = "Golden Sun"; }));
            all["6-done"] = Work(Way.PcToServer, Of(Stage.Done, Ten(412), 0, games));
            Scene check = At(Page.Check, Way.PcToServer, Of(Stage.Ready, Ten(0), 11, games)); check.Asks = new List<Ask> { Asked("misc", "psx", "Track01.bin", "Game.bin", "a", "b", "c", "d"), Asked("new", null, "backup.iso", "untitled.iso", "c") }; check.Asks[0].Files = new List<string> { "Track01.bin", "Game.bin", "Disc.bin", "Data.bin", "Track02.bin", "Rom.bin" };
            check.Stays = new List<Stay> { Stays("Sonic Adventure.chd", "Damaged"), Stays("Mario Pack.zip", "Several games in one file") }; all["7-check"] = check;
            all["8-connect"] = At(Page.Connect, Way.HandheldToServer, new View());
            all["9-ticks"] = Work(Way.ServerToHandheld, Ticks(3));

            Scene none = At(Page.Start, Way.PcToServer, new View()); none.Server = null; all["a-no-server"] = none;
            Scene far = At(Page.Start, Way.PcToServer, new View()); far.Server = deep + @"\library\roms"; all["a-long-server"] = far;
            all["b-looking"] = Work(Way.PcToServer, With(new View(), v => { v.Stage = Stage.Looking; v.Sources = new List<string> { games }; v.Files = 1250; }));
            all["c-nothing"] = Work(Way.PcToServer, Of(Stage.Ready, Tiles(0), 0, games)); all["c-all-there"] = Work(Way.PcToServer, With(Of(Stage.Ready, Tiles(0), 3, games), v => { v.Have = 412; v.Size = 0; }));
            all["c-one"] = Work(Way.PcToServer, With(Of(Stage.Ready, Tiles(0, "gba", 1), 1, deep), v => { v.Size = 5 << 20; }));
            all["d-many"] = Work(Way.PcToServer, Of(Stage.Ready, Tiles(0, "ngpc", 2100, "fds", 1040, "wonderswan-color", 912, "gba", 800, "tg16", 700, "atari7800", 90, "sms", 88, "gbc", 80, "segacd", 70, "sega32", 60, "psvita", 51, "ps3", 50, "neogeocd", 40, "virtualboy", 30, "3ds", 29, "wii", 20, "switch", 19, "arcade", 18, "xbox", 17, "3do", 16, "lynx", 9, "jaguar", 8, "dc", 7, "saturn", 1), 1200, games, @"E:\More", @"F:\Old"));
            all["e-no-room"] = Work(Way.PcToServer, With(Of(Stage.Ready, Ten(0), 0, games), v => { v.NoRoom = true; v.CanCopy = false; v.Free = 26 * GB; }));
            all["f-stopped"] = Work(Way.PcToServer, Of(Stage.Stopped, Ten(88), 11, games)); all["f-pulled"] = Work(Way.HandheldToServer, With(Of(Stage.Stopped, Ten(88), 0), v => { v.FreeFrom = 203 * GB; v.Gone = true; v.CanCopy = false; }));
            all["f-server-gone"] = Work(Way.PcToServer, With(Of(Stage.Stopped, Ten(88), 0, games), v => { v.Gone = v.ServerGone = true; v.CanCopy = false; v.Free = long.MaxValue; }));
            all["g-some-failed"] = Work(Way.PcToServer, With(Of(Stage.Done, Ten(409), 3, games), v => { v.Failed = 3; }));
            Scene two = At(Page.Connect, Way.HandheldToServer, new View()); two.Cable = new List<Device> { new Device { Name = "Nova", Root = "n" }, duo }; all["h-two"] = two;
            all["h-to-folder"] = At(Page.Folder, Way.ServerToHandheld, new View { OnServer = 412 }); all["h-found"] = Work(Way.HandheldToServer, With(Of(Stage.Ready, Ten(0), 11), v => { v.FreeFrom = 203 * GB; }));
            all["i-too-full"] = Work(Way.ServerToHandheld, With(Ticks(3), v => { v.NoRoom = true; v.CanCopy = false; v.Free = 3 * GB; }));
            all["i-no-tick"] = Work(Way.ServerToHandheld, Ticks(0));
            Picture moving = nova(); moving.Stand = Stand.Moving; moving.Arrived = 203; moving.Now = "Pok\u00e9mon - Edici\u00f3n Esmeralda (Spain).gba"; moving.Consoles = Ten(203).ToDictionary(t => t.Id, t => new[] { t.Count, t.Done }); moving.Total = 412; all["j-wifi-copying"] = Wifi(moving);
            Picture stopped = nova(); stopped.Again = true; stopped.AgainArrived = 88; stopped.AgainTotal = 543; stopped.NoRoom = "Nova"; stopped.Free = 3 * GB; stopped.CanStart = false; stopped.Up = false; stopped.UpGames = 0; all["j-wifi-stopped"] = Wifi(stopped);
            Picture odd = nova(); odd.Handheld = "Retroid Pocket Flip 2 of somebody"; odd.Free = -1; odd.UpGames = 1; odd.Down = false; odd.Total = 1; all["j-wifi-long-name"] = Wifi(odd);
            Picture common = nova(); common.Handheld = "Retroid Pocket Duo"; all["j-wifi-two-lines"] = Wifi(common);
            Device flip = new Device { Name = "Retroid Pocket Duo", Root = duo.Root }; Scene ask = At(Page.Folder, Way.ServerToHandheld, new View { OnServer = 412 }); ask.Handheld = flip; all["h-long-name"] = ask;
            all["k-other-letters"] = Work(Way.PcToServer, With(Of(Stage.Copying, Ten(20), 0, @"D:\\u30b2\u30fc\u30e0"), v => { v.Sources = new List<string> { "D:\\\u30b2\u30fc\u30e0" }; v.Now = "\u30bc\u30eb\u30c0\u306e\u4f1d\u8aac \u795e\u3005\u306e\u30c8\u30e9\u30a4\u30d5\u30a9\u30fc\u30b9 (Japan)"; }));
            Scene much = At(Page.Check, Way.PcToServer, Of(Stage.Ready, Ten(0), 300, games)); for (int i = 1; i <= 30; i++) much.Asks.Add(Asked("A folder with quite a long name of its own, number " + i, i == 2 ? "ngpc" : null, "The first of its files with a long name (USA) (Rev 1).bin", "The second of its files.bin", "third.bin")); for (int i = 0; i < 700; i++) much.Stays.Add(Stays("Game " + i + ".cue", "Files of different consoles", "Game.cue", "Game.bin")); all["l-much-to-check"] = much;
            return all;
        }
    }
}
