// A stand-in for adb, for the helper's tests. It copies between a made-up "handheld" folder and the PC,
// and answers the few things the helper asks of a handheld. It never talks to a real device.
//
//   FAKE_ADB_ROOT          the folder that stands for the handheld's "/"
//   FAKE_ADB_LOG           every call is written here, one line each
//   FAKE_ADB_DEVICES       a file of states, one a line (none, unauthorized, offline, device, two):
//                          each "devices" call uses the first line and drops it while more follow
//   FAKE_ADB_UNPLUG_AFTER  after this many copies the handheld is gone
//   FAKE_ADB_FAIL_RESULT   the helper's result file cannot be written
//   FAKE_ADB_PLANT         while a copy runs, a file with the game's own name appears where it is going
using System;
using System.Collections.Generic;
using System.IO;
using System.Text;

static class FakeAdb {
    static string root, log;

    static string Env(string name) { return Environment.GetEnvironmentVariable(name); }
    static string Local(string remote) { return Path.Combine(root, remote.TrimStart('/').Replace('/', '\\')); }
    static string Count { get { return root.TrimEnd('\\') + ".copies"; } }
    static int Copies() { return File.Exists(Count) ? int.Parse(File.ReadAllText(Count)) : 0; }
    static bool Unplugged() { string after = Env("FAKE_ADB_UNPLUG_AFTER"); return after != null && Copies() >= int.Parse(after); }
    static void Plant(string copy) { if (Env("FAKE_ADB_PLANT") != null && copy.EndsWith(".pixelrelay-partial")) File.WriteAllText(copy.Substring(0, copy.Length - 19), "planted"); }
    static int Gone() { Console.Error.WriteLine("adb: no devices/emulators found"); return 1; }

    static int Main(string[] a) {
        Console.OutputEncoding = new UTF8Encoding(false);
        root = Env("FAKE_ADB_ROOT"); log = Env("FAKE_ADB_LOG");
        if (root == null) { Console.Error.WriteLine("fake adb: FAKE_ADB_ROOT is not set"); return 9; }
        if (log != null) File.AppendAllText(log, string.Join(" | ", a) + "\n", new UTF8Encoding(false));
        var args = new List<string>(a);
        if (args.Count >= 2 && args[0] == "-s") args.RemoveRange(0, 2);
        if (args.Count == 0) return 9;
        switch (args[0]) {
            case "start-server": case "kill-server": return 0;
            case "devices": return Devices();
            case "pull": return args.Count == 3 ? Pull(args[1], args[2]) : 9;
            case "push": return args.Count == 3 ? Push(args[1], args[2]) : 9;
            case "shell": return args.Count == 2 ? Shell(args[1]) : 9;
        }
        Console.Error.WriteLine("fake adb: unknown command " + args[0]);
        return 9;
    }

    static int Devices() {
        string state = "device", file = Env("FAKE_ADB_DEVICES");
        if (file != null && File.Exists(file)) {
            var lines = new List<string>(File.ReadAllLines(file)); lines.RemoveAll(l => l.Trim().Length == 0);
            if (lines.Count > 0) { state = lines[0].Trim(); if (lines.Count > 1) { lines.RemoveAt(0); File.WriteAllLines(file, lines.ToArray()); } }
        }
        if (Unplugged()) state = "none";
        Console.Out.Write("List of devices attached\n");
        if (state == "two") Console.Out.Write("FAKE0001\tdevice\nFAKE0002\tdevice\n");
        else if (state != "none") Console.Out.Write("FAKE0001\t" + state + "\n");
        Console.Out.Write("\n");
        return 0;
    }

    static int Pull(string remote, string local) {
        if (Unplugged()) return Gone();
        string from = Local(remote);
        if (!File.Exists(from)) { Console.Error.WriteLine("adb: error: failed to stat remote object '" + remote + "': No such file or directory"); return 1; }
        File.Copy(from, local, true);
        Plant(local);
        File.WriteAllText(Count, (Copies() + 1).ToString());
        Console.Out.Write(remote + ": 1 file pulled.\n");
        return 0;
    }

    static int Push(string local, string remote) {
        if (Unplugged()) return Gone();
        if (!File.Exists(local)) { Console.Error.WriteLine("adb: error: cannot stat '" + local + "': No such file or directory"); return 1; }
        if (Env("FAKE_ADB_FAIL_RESULT") != null && remote.EndsWith("/helper-result.json")) { Console.Error.WriteLine("adb: error: failed to copy: remote write failed"); return 1; }
        string to = Local(remote);
        Directory.CreateDirectory(Path.GetDirectoryName(to));
        File.Copy(local, to, true);
        Plant(to);
        File.WriteAllText(Count, (Copies() + 1).ToString());
        Console.Out.Write(local + ": 1 file pushed.\n");
        return 0;
    }

    // What the helper asks of the handheld's shell: its four small things, after the mark ": PXR; ".
    static int Shell(string command) {
        if (Unplugged()) return Gone();
        int mark = command.IndexOf(": PXR; ", StringComparison.Ordinal);
        if (mark < 0) { Console.Error.WriteLine("fake adb: unknown shell command"); return 2; }
        string rest = command.Substring(mark + 7); int at = 0;
        while (at < rest.Length) {
            char what = rest[at]; at++;
            var words = new List<string>();
            while (at < rest.Length && rest[at] == ' ') {
                at++;
                if (at >= rest.Length || rest[at] != '\'') { Console.Error.WriteLine("fake adb: unknown shell command"); return 2; }
                var word = new StringBuilder();
                // A quoted word, where '\'' stands for one quote.
                while (true) {
                    at++; int end = rest.IndexOf('\'', at); if (end < 0) { Console.Error.WriteLine("fake adb: quote not closed"); return 2; }
                    word.Append(rest, at, end - at); at = end + 1;
                    if (at + 2 < rest.Length && rest[at] == '\\' && rest[at + 1] == '\'' && rest[at + 2] == '\'') { word.Append('\''); at += 2; continue; }
                    break;
                }
                words.Add(word.ToString());
            }
            if (at < rest.Length) { if (rest[at] != ';') { Console.Error.WriteLine("fake adb: unknown shell command"); return 2; } at++; if (at < rest.Length && rest[at] == ' ') at++; }
            string answer;
            if (what == 's' && words.Count == 1) { string p = Local(words[0]); answer = Directory.Exists(p) ? "DIR" : File.Exists(p) ? new FileInfo(p).Length.ToString() : "NONE"; }
            else if (what == 'm' && words.Count == 1) { Directory.CreateDirectory(Local(words[0])); answer = "OK"; }
            else if (what == 'p' && words.Count == 3) {
                string from = Local(words[0]), to = Local(words[1]);
                if (!File.Exists(from) || new FileInfo(from).Length.ToString() != words[2]) answer = "SHORT";
                else if (File.Exists(to) || Directory.Exists(to)) answer = "THERE";
                else { File.Move(from, to); answer = "MOVED"; }
            }
            else if (what == 'r' && words.Count == 1) { string p = Local(words[0]); if (p.EndsWith(".pixelrelay-partial") && File.Exists(p)) File.Delete(p); answer = "OK"; }
            else { Console.Error.WriteLine("fake adb: unknown shell command"); return 2; }
            Console.Out.Write(answer + "\n");
        }
        return 0;
    }
}
