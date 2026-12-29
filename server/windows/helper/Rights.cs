// The part that needs an administrator. The program starts itself once more with "-Rights" and a few words, and Windows asks
// the player whether it may. That second one has no window. It does what the words say, in one fixed order, and ends.
//
// It is kept small, for everything here may change the PC:
//   - It knows five words for what to do and nothing else: features, wsl, rule=<port>, private=<number of a network connection>,
//     bios. A sixth, asked=<number>, says which question of Windows it was started for, and has to be there.
//     One word it does not know, or one that does not fit, and it does nothing at all.
//   - It takes no path, no name, no address and no command from anybody. It reads and writes no file.
//   - Before each thing it does it looks whether that question is still wanted (Wanted.cs). If not, or if that cannot be found
//     out, it does no more. What it has begun it ends.
//   - Else it hears nothing while it runs. What it came to is one number, which it ends with.
//   - It installs no Docker, starts no server and knows nothing of them. All that belongs to the person who is signed in.
using System;
using System.Collections.Generic;
using System.Globalization;
using System.Linq;
using System.Text.RegularExpressions;

namespace PixelRelayHelper
{
    /// <summary>What only an administrator may do, one deed each. Each gives the number Windows' own tool ended with; 0 is good.</summary>
    public interface IRightHands
    {
        /// <summary>Turns on one of Windows' features. 3010 when it works after a restart.</summary>
        int Feature(string name);
        /// <summary>Windows' own Linux layer, without any Linux in it.</summary>
        int Wsl();
        /// <summary>The one rule of ours in Windows' firewall: devices in private networks reach this port. One of ours that was there is replaced.</summary>
        int Rule(int port);
        /// <summary>Treats one network connection as private, when it is a public one.</summary>
        int Private(int connection);
        /// <summary>Restarts the PC into its own settings.</summary>
        int IntoBios();
    }

    public static class Rights
    {
        public const string Option = "-Rights";
        /// <summary>The two features Docker runs on.</summary>
        public static readonly string[] Features = { "VirtualMachinePlatform", "Microsoft-Windows-Subsystem-Linux" };

        // What it ends with: the mark, so that a crash is never taken for a result; one bit for each thing that has to be said; and
        // above them the number of the tool that failed first, to be read by a person.
        const int Mark = 0x2000;
        [Flags] public enum Said { Good = 0, NotUnderstood = 1, RestartNeeded = 2, FeatureFailed = 4, WslFailed = 8, RuleFailed = 16, NetworkFailed = 32, BiosFailed = 64, NotWanted = 128 }

        /// <summary>The words for what is needed. Nothing else is ever put on the line.</summary>
        public static string Words(bool features, bool wsl, int port, int connection)
        {
            List<string> all = new List<string>(); if (features) all.Add("features"); if (wsl) all.Add("wsl"); if (port > 0) all.Add("rule=" + port.ToString(CultureInfo.InvariantCulture)); if (connection > 0) all.Add("private=" + connection.ToString(CultureInfo.InvariantCulture));
            return string.Join(" ", all.ToArray());
        }
        public const string Bios = "bios";
        /// <summary>The word that says for which question of Windows it is.</summary>
        public static string For(int asked) { return "asked=" + asked.ToString(CultureInfo.InvariantCulture); }

        /// <summary>Does what the words say, as long as it is wanted. Returns what the program ends with.</summary>
        public static int Run(string[] words, IRightHands hands, Func<int, bool> wanted)
        {
            bool features = false, wsl = false, bios = false; int port = 0, connection = 0, asked = 0; HashSet<string> seen = new HashSet<string>();
            // All of them are read before the first deed.
            foreach (string word in words)
            {
                Match m = Regex.Match(word, @"\A(?:(features|wsl|bios)|(rule|private|asked)=([1-9][0-9]{0,8}))\z", RegexOptions.CultureInvariant); string what = m.Groups[1].Success ? m.Groups[1].Value : m.Groups[2].Value;
                if (!m.Success || !seen.Add(what)) return End(Said.NotUnderstood, 0);
                switch (what) { case "features": features = true; break; case "wsl": wsl = true; break; case "bios": bios = true; break; case "asked": asked = int.Parse(m.Groups[3].Value, CultureInfo.InvariantCulture); break; case "rule": port = int.Parse(m.Groups[3].Value, CultureInfo.InvariantCulture); break; default: connection = int.Parse(m.Groups[3].Value, CultureInfo.InvariantCulture); break; }
            }
            if (asked == 0 || seen.Count == 1 || port > 65535 || (bios && seen.Count > 2)) return End(Said.NotUnderstood, 0);

            Said said = Said.Good; int first = 0; Action<Said, int> failed = delegate(Said what, int code) { said |= what; if (first == 0) first = code; };
            Func<bool> still = delegate { if ((said & Said.NotWanted) == 0 && !wanted(asked)) said |= Said.NotWanted; return (said & Said.NotWanted) == 0; };
            if (bios && still()) { int code = hands.IntoBios(); if (code != 0) failed(Said.BiosFailed, code); return End(said, first); }
            if (features) foreach (string one in Features) if (still()) { int code = hands.Feature(one); if (code == Restart) said |= Said.RestartNeeded; else if (code != 0) failed(Said.FeatureFailed, code); }
            if (wsl && (said & Said.FeatureFailed) == 0 && still()) { int code = hands.Wsl(); if (code == Restart) said |= Said.RestartNeeded; else if (code != 0) failed(Said.WslFailed, code); }
            // The network has nothing to do with the rest: it is done also where that went wrong.
            if (port > 0 && still()) { int code = hands.Rule(port); if (code != 0) failed(Said.RuleFailed, code); }
            if (connection > 0 && still()) { int code = hands.Private(connection); if (code != 0) failed(Said.NetworkFailed, code); }
            return End(said, first);
        }
        /// <summary>Windows' own number for "done, after a restart".</summary>
        public const int Restart = 3010;

        static int End(Said said, int tool) { return Mark | (int)said | ((tool & 0x7FFF) << 16); }

        /// <summary>What it ended with, or null when it did not come to its end.</summary>
        public static Said? Read(int code) { return (code & 0xF000) != Mark || code < 0 ? (Said?)null : (Said)(code & 0xFFF); }
        public static int Tool(int code) { return code >> 16; }
    }
}
