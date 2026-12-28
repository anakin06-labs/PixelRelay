// The consoles: their names, the folders the server and handhelds have for them, and which picture and color each has.
using System;
using System.Collections.Generic;
using System.Drawing;
using System.Linq;
using System.Text.RegularExpressions;

namespace PixelRelayHelper
{
    public enum Kind { Cartridge, Card, Pocket, Disc }

    public sealed class Console
    {
        /// <summary>The name of a new folder on the server.</summary>
        public string Id;
        /// <summary>What it is called in the window.</summary>
        public string Label;
        /// <summary>Other names it goes by, among them those of folders.</summary>
        public string[] Names;
        public Kind Kind;
        public Color Color;
    }

    public static class Consoles
    {
        /// <summary>By the folder names the server knows.</summary>
        public static readonly Console[] All = {
            One("nes", "NES", Kind.Cartridge, 0xCF4B3F, "famicom", "nintendo entertainment system", "fc"), One("fds", "Famicom Disk System", Kind.Card, 0xBF9A40),
            One("snes", "Super Nintendo", Kind.Cartridge, 0xB9558A, "snes", "super famicom", "sfc", "snesna"), One("n64", "Nintendo 64", Kind.Cartridge, 0x3F9A5C), One("ngc", "GameCube", Kind.Disc, 0x7A63CF, "gc", "gamecube", "game cube"),
            One("wii", "Wii", Kind.Disc, 0x40BFB2), One("wiiu", "Wii U", Kind.Disc, 0xBF408A), One("switch", "Switch", Kind.Card, 0x62BF40, "nintendo switch", "nsw"),
            One("gb", "Game Boy", Kind.Pocket, 0x59BF40, "gameboy"), One("gbc", "Game Boy Color", Kind.Pocket, 0x4A4FD1, "gameboy color"), One("gba", "Game Boy Advance", Kind.Pocket, 0x7D5FE0, "gameboy advance"),
            One("nds", "Nintendo DS", Kind.Card, 0x8F97A6, "ds"), One("3ds", "Nintendo 3DS", Kind.Card, 0xBF4540, "n3ds"), One("virtualboy", "Virtual Boy", Kind.Cartridge, 0xBF4069, "vb"), One("pokemini", "Pokemon Mini", Kind.Pocket, 0x40BF7F),
            One("psx", "PlayStation", Kind.Disc, 0xC9A13A, "ps1", "ps", "playstation 1", "psone"), One("ps2", "PlayStation 2", Kind.Disc, 0x3F7BD0), One("ps3", "PlayStation 3", Kind.Disc, 0xBF4073), One("psp", "PSP", Kind.Disc, 0x35A3AC, "playstation portable"),
            One("psvita", "PS Vita", Kind.Card, 0x4051BF, "vita", "playstation vita"),
            One("genesis", "Genesis", Kind.Cartridge, 0x5474B8, "sega genesis mega drive", "megadrive", "mega drive", "sega genesis", "md"), One("sms", "Master System", Kind.Cartridge, 0xBF5640, "mastersystem", "ms"),
            One("gamegear", "Game Gear", Kind.Pocket, 0x40BF9C, "gg"), One("segacd", "Sega CD", Kind.Disc, 0x40A7BF, "megacd", "mega cd"), One("sega32", "Sega 32X", Kind.Cartridge, 0xBF7340, "sega32x", "32x"),
            One("saturn", "Saturn", Kind.Disc, 0xA240BF, "sega saturn"), One("dc", "Dreamcast", Kind.Disc, 0xE08A3C, "dreamcast"),
            One("arcade", "Arcade", Kind.Cartridge, 0xBF406F, "mame", "fbneo", "fba", "cps1", "cps2", "cps3"), One("neogeo", "Neo Geo", Kind.Cartridge, 0x40BF56, "neogeoaes"), One("neogeocd", "Neo Geo CD", Kind.Disc, 0xBFB040, "neo-geo-cd"),
            One("ngp", "Neo Geo Pocket", Kind.Pocket, 0x4090BF, "neo-geo-pocket"), One("ngpc", "Neo Geo Pocket Color", Kind.Pocket, 0xBF40B0, "neo-geo-pocket-color"),
            One("tg16", "TurboGrafx-16", Kind.Cartridge, 0x7940BF, "pc engine turbografx 16", "pcengine", "pc engine", "pce", "turbografx"),
            One("atari2600", "Atari 2600", Kind.Cartridge, 0xBF6040, "atari"), One("atari5200", "Atari 5200", Kind.Cartridge, 0x40BFA8), One("atari7800", "Atari 7800", Kind.Cartridge, 0x8540BF),
            One("lynx", "Atari Lynx", Kind.Pocket, 0x9ABF40, "atarilynx"), One("jaguar", "Atari Jaguar", Kind.Cartridge, 0xBF4840, "atarijaguar"), One("wonderswan", "WonderSwan", Kind.Pocket, 0x40BF78, "wswan"),
            One("wonderswan-color", "WonderSwan Color", Kind.Pocket, 0x5C40BF, "wswanc", "wonderswancolor"), One("xbox", "Xbox", Kind.Disc, 0x7BBF40), One("3do", "3DO", Kind.Disc, 0xBF8A40),
        };

        /// <summary>Names that mean a console to people, but another one, or none, to the server: never taken for its folder there.</summary>
        static readonly string[] NotFolders = { "fc", "sfc", "famicom", "ds", "ps1", "md", "ms", "gg", "pce", "atari", "mame", "fbneo", "fba", "32x", "vita", "nsw", "gameboy", "cps1", "cps2", "cps3", "snesna", "psone", "vb" };
        static readonly string[] Makers = { "nintendo", "sony", "sega", "nec", "snk", "atari", "bandai" };

        static readonly Dictionary<string, Console> byWords = new Dictionary<string, Console>(), byLetters = new Dictionary<string, Console>();

        static Consoles()
        {
            foreach (Console one in All) foreach (string name in new[] { one.Id, one.Label }.Concat(one.Names)) { byWords[Spaced(name)] = one; byLetters[Letters(name)] = one; }
        }

        static Console One(string id, string label, Kind kind, int color, params string[] names) { return new Console { Id = id, Label = label, Kind = kind, Color = Color.FromArgb(255, Color.FromArgb(color)), Names = names }; }

        static string Spaced(string text) { return Regex.Replace(text.ToLowerInvariant(), "[^a-z0-9]+", " ").Trim(); }
        static string Letters(string text) { return Regex.Replace(text.ToLowerInvariant(), "[^a-z0-9]+", ""); }

        public static Console Of(string id) { foreach (Console one in All) if (one.Id == id) return one; return null; }
        public static string Label(string id) { Console one = Of(id); return one == null ? id : one.Label; }

        /// <summary>The console a folder of the player's may be for, by the longest part of its name that is one. A suggestion, and never more.</summary>
        public static Console Guess(string text)
        {
            string words = Spaced(Regex.Replace(text, @"\([^)]*\)|\[[^\]]*\]", " ")); Console found;
            if (byWords.TryGetValue(words, out found)) return found;
            string best = byWords.Keys.Where(k => (" " + words + " ").Contains(" " + k + " ")).OrderByDescending(k => k.Length).ThenBy(k => k, StringComparer.Ordinal).FirstOrDefault();
            return best == null ? null : byWords[best];
        }

        /// <summary>The console a handheld's folder is for, by the whole of its name, however it is written: "GBA", "Game Boy Advance", "nintendo-gba roms". Null when it is none.</summary>
        public static Console OfHandheldFolder(string name)
        {
            string all = Letters(name); Console found;
            foreach (string end in new[] { "", "games", "roms" })
            {
                if (!all.EndsWith(end, StringComparison.Ordinal)) continue;
                string at = all.Substring(0, all.Length - end.Length);
                if (byLetters.TryGetValue(at, out found)) return found;
                foreach (string maker in Makers) if (at.StartsWith(maker, StringComparison.Ordinal) && byLetters.TryGetValue(at.Substring(maker.Length), out found)) return found;
            }
            return null;
        }

        /// <summary>The names the server's folder of a console may have, the one for a new folder first.</summary>
        public static List<string> ServerFolders(Console console)
        {
            return new[] { console.Id }.Concat(console.Names).Where(n => !NotFolders.Contains(n) && n.IndexOf(' ') < 0).Distinct().ToList();
        }

        /// <summary>The console a folder on the server is for, or null.</summary>
        public static Console OfServerFolder(string name)
        {
            foreach (Console one in All) if (ServerFolders(one).Contains(name, StringComparer.OrdinalIgnoreCase)) return one;
            return null;
        }
    }
}
