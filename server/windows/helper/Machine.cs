// This PC itself. Only here is anything changed on it by the setup, and only here are Windows' own tools called with
// administrator rights. The tests are built without this file: what is not in them they cannot do.
using System;
using System.Collections;
using System.Collections.Generic;
using System.Diagnostics;
using System.Globalization;
using System.IO;
using System.Linq;
using System.Management;
using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Security.Cryptography.X509Certificates;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;
using Microsoft.Win32;

namespace PixelRelayHelper
{
    static class Tools
    {
        public static readonly string System32 = Environment.SystemDirectory;

        /// <summary>Runs a tool without a window, hears what it says, and waits for its end. One that only answers a question and takes too long is ended, and only that one. With 0 for the time it is never ended: what installs something is let come to its end.</summary>
        public static Ran Run(string program, string arguments, int milliseconds)
        {
            ProcessStartInfo info = Calls.Of(program, arguments); StringBuilder said = new StringBuilder(); DataReceivedEventHandler hear = delegate(object from, DataReceivedEventArgs e) { if (e.Data != null) lock (said) if (said.Length < 1 << 20) said.Append(e.Data).Append('\n'); };
            using (Process process = new Process { StartInfo = info })
            {
                process.OutputDataReceived += hear; process.ErrorDataReceived += hear;
                try { process.Start(); } catch (System.ComponentModel.Win32Exception error) { return new Ran { Code = error.NativeErrorCode == 0 ? -1 : error.NativeErrorCode, Said = error.Message }; }
                process.StandardInput.Close(); process.BeginOutputReadLine(); process.BeginErrorReadLine();
                if (!process.WaitForExit(milliseconds == 0 ? -1 : milliseconds)) { try { process.Kill(); } catch (InvalidOperationException) { } catch (System.ComponentModel.Win32Exception) { } lock (said) return new Ran { Code = -1, OutOfTime = true, Said = said.ToString() }; }
                process.WaitForExit(); lock (said) return new Ran { Code = process.ExitCode, Said = said.ToString() };
            }
        }

        public static IEnumerable<ManagementObject> Ask(string scope, string query)
        {
            using (ManagementObjectSearcher search = new ManagementObjectSearcher(scope, query)) using (ManagementObjectCollection all = search.Get()) foreach (ManagementObject one in all) yield return one;
        }
    }

    // ---- what needs an administrator: see Rights.cs for the words that lead here ----

    sealed class RightHands : IRightHands
    {
        [DllImport("kernel32.dll")] static extern bool SetDefaultDllDirectories(uint where);
        /// <summary>From here on parts of Windows are loaded from Windows' own folder alone, and not from the one the program lies in.</summary>
        public static void Guard() { try { SetDefaultDllDirectories(0x800); } catch (EntryPointNotFoundException) { } }

        static int Run(string tool, string arguments, int minutes) { Ran ran = Tools.Run(Path.Combine(Tools.System32, tool), arguments, minutes * 60000); return ran.OutOfTime ? 1460 : ran.Code; }

        public int Feature(string name) { return Run("dism.exe", "/Online /Enable-Feature /FeatureName:" + name + " /All /NoRestart /Quiet", 0); }
        public int Wsl() { return Run("wsl.exe", Machine.WslVersion() == null ? "--install --no-distribution" : "--update", 0); }
        public int Rule(int port)
        {
            const string name = "name=\"PixelRelay server\""; Run("netsh.exe", "advfirewall firewall delete rule " + name, 2);
            return Run("netsh.exe", "advfirewall firewall add rule " + name + " dir=in action=allow protocol=TCP localport=" + port.ToString(CultureInfo.InvariantCulture) + " profile=private", 2);
        }
        public int Private(int connection)
        {
            try
            {
                foreach (ManagementObject one in Tools.Ask(@"root\StandardCimv2", "SELECT * FROM MSFT_NetConnectionProfile WHERE InterfaceIndex = " + connection.ToString(CultureInfo.InvariantCulture)))
                {
                    if (Convert.ToUInt32(one["NetworkCategory"]) != 0) return 0; one["NetworkCategory"] = (uint)1; one.Put(); return 0;
                }
                return 1168;
            }
            catch (ManagementException error) { return (int)error.ErrorCode & 0x7FFF | 1; }
            catch (COMException error) { return error.ErrorCode & 0x7FFF | 1; }
            catch (UnauthorizedAccessException) { return 5; }
        }
        public int IntoBios() { return Run("shutdown.exe", "/r /fw /t 0", 1); }
    }

    // ---- everything else, as the person who is signed in ----

    public sealed class Machine : IMachine
    {
        const string RunKey = @"Software\Microsoft\Windows\CurrentVersion\Run", Entry = "PixelRelayServer";
        readonly bool looks;
        /// <summary>One that only looks throws at whatever would change something.</summary>
        public Machine(bool onlyLooks) { looks = onlyLooks; }
        void Changes() { if (looks) throw new InvalidOperationException("this one only looks"); }

        [DllImport("advapi32.dll", SetLastError = true)] static extern bool GetTokenInformation(IntPtr token, int what, out int value, int size, out int needed);
        [DllImport("kernel32.dll")] static extern bool GetFirmwareType(out int type);

        static object Value(RegistryKey from, string key, string name) { try { using (RegistryKey at = from.OpenSubKey(key)) return at == null ? null : at.GetValue(name); } catch (System.Security.SecurityException) { return null; } catch (IOException) { return null; } catch (UnauthorizedAccessException) { return null; } }

        /// <summary>The version of Windows' own Linux layer that is installed, or null. It is read, and wsl.exe is not called: where it is missing, a call offers to install it.</summary>
        internal static Version WslVersion() { Version said; using (RegistryKey machine = RegistryKey.OpenBaseKey(RegistryHive.LocalMachine, RegistryView.Registry64)) return Version.TryParse(Value(machine, @"SOFTWARE\Microsoft\Windows\CurrentVersion\Lxss\MSI", "Version") as string, out said) ? said : null; }

        public Facts Facts()
        {
            Facts f = new Facts { Is64 = Environment.Is64BitOperatingSystem, Wsl = WslVersion(), WindowsDrive = Path.GetPathRoot(Tools.System32).TrimEnd('\\'), OwnDrive = Path.GetPathRoot(Own).TrimEnd('\\') }; int build; if (int.TryParse(Value(Registry.LocalMachine, @"SOFTWARE\Microsoft\Windows NT\CurrentVersion", "CurrentBuildNumber") as string, out build)) f.Build = build;
            try
            {
                foreach (ManagementObject one in Tools.Ask(@"root\cimv2", "SELECT ProductType, LastBootUpTime FROM Win32_OperatingSystem")) { f.IsServer = Convert.ToInt32(one["ProductType"]) != 1; f.Started = ManagementDateTimeConverter.ToDateTime((string)one["LastBootUpTime"]).ToUniversalTime().Ticks; }
                foreach (ManagementObject one in Tools.Ask(@"root\cimv2", "SELECT TotalPhysicalMemory, HypervisorPresent FROM Win32_ComputerSystem")) { f.Memory = Convert.ToInt64(one["TotalPhysicalMemory"]); f.Virtualizes = true.Equals(one["HypervisorPresent"]); }
                foreach (ManagementObject one in Tools.Ask(@"root\cimv2", "SELECT Architecture, VirtualizationFirmwareEnabled, SecondLevelAddressTranslationExtensions FROM Win32_Processor")) { f.IsArm = Convert.ToInt32(one["Architecture"]) == 12; f.Allowed = one["VirtualizationFirmwareEnabled"] as bool?; f.Able = one["SecondLevelAddressTranslationExtensions"] as bool?; break; }
                f.Features = Tools.Ask(@"root\cimv2", "SELECT Name, InstallState FROM Win32_OptionalFeature WHERE Name = '" + string.Join("' OR Name = '", Rights.Features) + "'").Count(one => Convert.ToInt32(one["InstallState"]) == 1) == Rights.Features.Length;
            }
            catch (ManagementException) { }
            catch (COMException) { }
            int type; f.OpensBios = GetFirmwareType(out type) && type == 2;
            // An administrator who was not asked yet has the smaller half of two tokens; whoever has one alone is one or is none.
            int half, size; using (System.Security.Principal.WindowsIdentity me = System.Security.Principal.WindowsIdentity.GetCurrent()) f.IsAdministrator = GetTokenInformation(me.Token, 18, out half, 4, out size) && half != 1 || new System.Security.Principal.WindowsPrincipal(me).IsInRole(System.Security.Principal.WindowsBuiltInRole.Administrator);
            f.MayNotAsk = !f.IsAdministrator && 0.Equals(Value(Registry.LocalMachine, @"SOFTWARE\Microsoft\Windows\CurrentVersion\Policies\System", "ConsentPromptBehaviorUser")); return f;
        }

        public Net Net()
        {
            string address; try { using (Socket one = new Socket(AddressFamily.InterNetwork, SocketType.Dgram, ProtocolType.Udp)) { /* Nothing is sent: Windows only says which way it would go. */ one.Connect("192.0.2.1", 9); address = ((IPEndPoint)one.LocalEndPoint).Address.ToString(); } } catch (SocketException) { return null; }
            foreach (NetworkInterface one in NetworkInterface.GetAllNetworkInterfaces())
            {
                IPInterfaceProperties its = one.GetIPProperties(); if (!its.UnicastAddresses.Any(a => a.Address.ToString() == address)) continue; Net net = new Net { Address = address, Name = one.Name, Connection = its.GetIPv4Properties().Index };
                try { foreach (ManagementObject profile in Tools.Ask(@"root\StandardCimv2", "SELECT Name, NetworkCategory FROM MSFT_NetConnectionProfile WHERE InterfaceIndex = " + net.Connection)) { net.Name = profile["Name"] as string ?? net.Name; net.Public = Convert.ToUInt32(profile["NetworkCategory"]) == 0; } } catch (ManagementException) { } catch (COMException) { }
                return net;
            }
            return new Net { Address = address };
        }

        public Drive Drive(string path)
        {
            if (path.StartsWith(@"\\")) return new Drive { Type = DriveType.Network, Free = Files.Free(path) };
            try { DriveInfo d = new DriveInfo(Path.GetPathRoot(path)); return d.IsReady ? new Drive { Type = d.DriveType, Format = d.DriveFormat, Free = d.AvailableFreeSpace } : new Drive { Type = d.DriveType, Ready = false }; }
            catch (IOException) { return new Drive { Ready = false }; } catch (UnauthorizedAccessException) { return new Drive { Ready = false }; } catch (ArgumentException) { return new Drive { Ready = false }; }
        }

        public bool Exists(string file) { return File.Exists(file); }
        public string OnPath(string program)
        {
            foreach (string folder in (Environment.GetEnvironmentVariable("PATH") ?? "").Split(';').Select(f => f.Trim().Trim('"')).Where(f => f.Length > 0)) try { string at = Path.Combine(folder, program); if (File.Exists(at)) return at; } catch (ArgumentException) { }
            return null;
        }
        public string Own { get { return Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData); } }
        public string DesktopFolder { get { return Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory); } }
        public string Programs { get { return Environment.GetEnvironmentVariable("ProgramW6432") ?? Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles); } }
        public bool Shows(string program) { bool there = false; foreach (Process one in Process.GetProcesses()) using (one) try { if (one.ProcessName.StartsWith(program, StringComparison.OrdinalIgnoreCase) && one.MainWindowHandle != IntPtr.Zero) there = true; } catch (InvalidOperationException) { } return there; }
        // winget may keep the name as it stands in the address.
        public bool Open(string program) { bool there = false; foreach (Process one in Process.GetProcesses()) using (one) if (one.ProcessName.Replace("%20", " ").StartsWith(program, StringComparison.OrdinalIgnoreCase)) there = true; return there; }

        public ICollection<int> Taken()
        {
            HashSet<int> all = new HashSet<int>(IPGlobalProperties.GetIPGlobalProperties().GetActiveTcpListeners().Select(e => e.Port));
            foreach (Match m in Regex.Matches(Tools.Run(Path.Combine(Tools.System32, "netsh.exe"), "int ipv4 show excludedportrange protocol=tcp", 10000).Said, @"^\s*(\d{1,5})\s+(\d{1,5})\b", RegexOptions.Multiline)) for (int one = int.Parse(m.Groups[1].Value), to = int.Parse(m.Groups[2].Value); one <= to; one++) all.Add(one);
            return all;
        }

        static HttpWebRequest Request(string address, int seconds)
        {
            ServicePointManager.SecurityProtocol |= (SecurityProtocolType)3072; HttpWebRequest ask = (HttpWebRequest)WebRequest.Create(address); ask.Timeout = ask.ReadWriteTimeout = seconds * 1000; ask.UserAgent = "PixelRelay-Helper"; if (Web.IsNear(ask.RequestUri)) ask.Proxy = null; else if (ask.Proxy != null) ask.Proxy.Credentials = CredentialCache.DefaultCredentials; return ask;
        }
        public string Page(string address, int seconds)
        {
            try { using (WebResponse said = Request(address, seconds).GetResponse()) using (StreamReader read = new StreamReader(said.GetResponseStream())) { char[] all = new char[1 << 18]; int n = read.ReadBlock(all, 0, all.Length); return new string(all, 0, n); } }
            catch (WebException) { return null; } catch (IOException) { return null; }
        }

        public Ran Ask(Tool tool, string program, string arguments, int seconds) { return Tools.Run(program, arguments, seconds * 1000); }
        public string Startup { get { return Value(Registry.CurrentUser, RunKey, Entry) as string; } }

        static object Get(object of, string name, params object[] with) { return of.GetType().InvokeMember(name, BindingFlags.GetProperty, null, of, with.Length == 0 ? null : with, CultureInfo.InvariantCulture); }
        public Firewall Firewall()
        {
            Firewall wall = new Firewall(); Type kind = Type.GetTypeFromProgID("HNetCfg.FwPolicy2"); if (kind == null) return wall; object policy = null;
            try
            {
                policy = Activator.CreateInstance(kind); wall.Now = Convert.ToInt32(Get(policy, "CurrentProfileTypes")); wall.Guards = 0; foreach (int one in new[] { 1, 2, 4 }) if (true.Equals(Get(policy, "FirewallEnabled", one))) wall.Guards |= one;
                foreach (object rule in (IEnumerable)Get(policy, "Rules"))
                {
                    // Those that count, that are about what comes in, and that are for one program or for some ports.
                    if (true.Equals(Get(rule, "Enabled")) && Convert.ToInt32(Get(rule, "Direction")) == 1)
                    {
                        int protocol = Convert.ToInt32(Get(rule, "Protocol")); string program = Get(rule, "ApplicationName") as string ?? "", ports = protocol == 6 ? Get(rule, "LocalPorts") as string ?? "*" : "*";
                        if ((protocol == 6 || protocol == 256) && string.IsNullOrEmpty(Get(rule, "ServiceName") as string) && (program.Length > 0 || ports != "*")) wall.Rules.Add(new Rule { Program = Environment.ExpandEnvironmentVariables(program), Ports = ports, Allows = Convert.ToInt32(Get(rule, "Action")) == 1, Networks = Convert.ToInt32(Get(rule, "Profiles")) & 7 });
                    }
                    Marshal.ReleaseComObject(rule);
                }
            }
            catch (COMException) { } catch (TargetInvocationException) { } catch (UnauthorizedAccessException) { }
            finally { if (policy != null) Marshal.ReleaseComObject(policy); }
            return wall;
        }

        public string Guard() { try { foreach (ManagementObject one in Tools.Ask(@"root\SecurityCenter2", "SELECT displayName, productState FROM FirewallProduct")) if ((Convert.ToInt32(one["productState"]) & 0xF000) == 0x1000) return one["displayName"] as string; } catch (ManagementException) { } catch (COMException) { } return null; }
        [DllImport("kernel32.dll")] static extern uint SetThreadExecutionState(uint flags);
        public void Awake(bool on) { SetThreadExecutionState(on ? 0x80000001u : 0x80000000u); }
        public void Wait(int milliseconds) { Thread.Sleep(milliseconds); }

        // ---- doing ----

        public Ran Do(Tool tool, string program, string arguments, int minutes) { Changes(); return Tools.Run(program, arguments, minutes * 60000); }

        public Asked WithRights(string words)
        {
            Changes(); Process process;
            try { process = Process.Start(new ProcessStartInfo(Assembly.GetExecutingAssembly().Location, Rights.Option + " " + words) { UseShellExecute = true, Verb = "runas", WindowStyle = ProcessWindowStyle.Hidden, WorkingDirectory = Tools.System32 }); }
            // 1223: the player said no. 1260 and 5: the PC's rules did.
            catch (System.ComponentModel.Win32Exception error) { return new Asked { Began = error.NativeErrorCode == 1223 ? Answer.Refused : error.NativeErrorCode == 1260 || error.NativeErrorCode == 5 ? Answer.Forbidden : Answer.Failed }; }
            return new Asked { Began = Answer.Ok, Ends = delegate { using (process) { process.WaitForExit(); return process.ExitCode; } } };
        }

        public bool Show(string what) { Changes(); try { using (Process.Start(new ProcessStartInfo(what) { UseShellExecute = true })) return true; } catch (System.ComponentModel.Win32Exception) { return false; } catch (FileNotFoundException) { return false; } }
        public bool Restart() { Changes(); return Tools.Run(Path.Combine(Tools.System32, "shutdown.exe"), "/r /t 0", 30000).Good; }

        public void MakeFolder(string folder) { Changes(); Files.MakeFolder(folder); }
        /// <summary>Written beside it first, so that a file is never half there.</summary>
        public void Write(string file, string text)
        {
            Changes(); Files.MakeFolder(Path.GetDirectoryName(file)); string beside = file + ".new"; File.WriteAllText(beside, text, new UTF8Encoding(false)); if (File.Exists(file)) File.Replace(beside, file, null); else File.Move(beside, file);
        }
        public void Append(string file, string line)
        {
            if (looks) return; try { Files.MakeFolder(Path.GetDirectoryName(file)); if (File.Exists(file) && new FileInfo(file).Length > 1 << 20) File.Delete(file); File.AppendAllText(file, line + "\r\n", new UTF8Encoding(false)); } catch (IOException) { } catch (UnauthorizedAccessException) { }
        }
        public bool MayWrite(string folder)
        {
            if (looks) return true; string at = folder; while (at != null && !Directory.Exists(at)) at = Path.GetDirectoryName(at); if (at == null) return false; string mine = Path.Combine(at, ".pixelrelay-" + Guid.NewGuid().ToString("N").Substring(0, 8));
            try { Directory.CreateDirectory(mine); Directory.Delete(mine); return true; } catch (IOException) { return false; } catch (UnauthorizedAccessException) { return false; }
        }

        public void StartWithWindows(string folder)
        {
            Changes(); using (RegistryKey run = Registry.CurrentUser.CreateSubKey(RunKey))
            {
                if (folder == null) { run.DeleteValue(Entry, false); return; }
                // The program may have been opened from the downloads, which people empty: what starts with Windows is a copy of its own.
                string mine = Assembly.GetExecutingAssembly().Location, kept = Path.Combine(Own, "PixelRelay", "PixelRelay-Helper.exe"); if (!mine.Equals(kept, StringComparison.OrdinalIgnoreCase)) try { Files.MakeFolder(Path.GetDirectoryName(kept)); File.Copy(mine, kept, true); } catch (IOException) { if (!File.Exists(kept)) kept = mine; } catch (UnauthorizedAccessException) { if (!File.Exists(kept)) kept = mine; }
                run.SetValue(Entry, "\"" + kept + "\" -Start -Root \"" + folder + "\"");
            }
        }
        public void EndOldSetup() { Changes(); using (RegistryKey once = Registry.CurrentUser.OpenSubKey(RunKey + "Once", true)) if (once != null) once.DeleteValue("PixelRelayServerSetup", false); }

        public Answer Fetch(string address, string file, string signedBy)
        {
            Changes(); string part = file + ".partial"; Files.MakeFolder(Path.GetDirectoryName(file));
            try
            {
                using (WebResponse said = Request(address, 60).GetResponse()) using (Stream from = said.GetResponseStream()) using (FileStream to = new FileStream(part, FileMode.Create))
                {
                    byte[] block = new byte[1 << 17]; long all = 0; for (int n; (n = from.Read(block, 0, block.Length)) > 0; all += n) try { to.Write(block, 0, n); } catch (IOException) { return Answer.Full; }
                    if (said.ContentLength > 0 && all != said.ContentLength) return Answer.NoInternet;
                }
                if (!Signed(part, signedBy)) return Answer.Failed; File.Delete(file); File.Move(part, file); return Answer.Ok;
            }
            catch (WebException) { return Answer.NoInternet; } catch (IOException) { return Answer.NoInternet; }
            finally { try { File.Delete(part); } catch (IOException) { } }
        }

        // ---- who signed a program ----

        [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)] sealed class FileInfo0 { public int Size = Marshal.SizeOf(typeof(FileInfo0)); public string Path; public IntPtr Handle, Subject; }
        [StructLayout(LayoutKind.Sequential)] sealed class TrustData { public int Size = Marshal.SizeOf(typeof(TrustData)); public IntPtr Policy, Sip; public uint Ui = 2, Revocation = 0, Choice = 1; public IntPtr File; public uint State = 0; public IntPtr StateData, Url; public uint Flags = 0x10; public uint Context = 0; public IntPtr Signature; }
        [DllImport("wintrust.dll", ExactSpelling = true, CharSet = CharSet.Unicode)] static extern int WinVerifyTrust(IntPtr window, [MarshalAs(UnmanagedType.LPStruct)] Guid action, TrustData data);

        internal static bool Signed(string file, string by)
        {
            FileInfo0 about = new FileInfo0 { Path = file }; IntPtr at = Marshal.AllocHGlobal(about.Size); Marshal.StructureToPtr(about, at, false);
            try
            {
                if (WinVerifyTrust(new IntPtr(-1), new Guid("00AAC56B-CD44-11d0-8CC2-00C04FC295EE"), new TrustData { File = at }) != 0) return false;
                using (X509Certificate2 whose = new X509Certificate2(X509Certificate.CreateFromSignedFile(file))) return whose.GetNameInfo(X509NameType.SimpleName, false) == by;
            }
            catch (System.Security.Cryptography.CryptographicException) { return false; }
            finally { Marshal.DestroyStructure(at, typeof(FileInfo0)); Marshal.FreeHGlobal(at); }
        }
    }
}
