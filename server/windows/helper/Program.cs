// PixelRelay Helper: sets up a RomM server on this PC (PR-SETUP-4), and copies games between this PC, a handheld and the
// server's games folder, each into its console's folder (PR-PROJECT-2). One window, nothing to install. Copying changes no
// setting of Windows and sends nothing to anybody but the handheld. Setting up changes only what its pages say, after Install.
//
// Started by itself, never by a person: "-Rights <words>" for what needs an administrator (Rights.cs), and with Windows
// "-Start -Root <folder>", which opens the server there and shows nothing.
//
// For trying it out (a double-click uses none of them):
//   -Library <folder>   the server's games folder, in place of looking for it
//   -Here               answers this PC alone, not the network
//   -Port <number>      another port than the app's
//   -Pages <folder>     saves a picture of every page there, and shows, looks for and listens to nothing
//   -Scale <number>     the display scale, 1.5 for 150 percent, in place of the display's own
using System;
using System.Drawing;
using System.Globalization;
using System.Linq;
using System.Net;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Threading;
using System.Windows.Forms;

[assembly: AssemblyTitle("PixelRelay Helper")]
[assembly: AssemblyProduct("PixelRelay")]
[assembly: AssemblyCompany("PixelRelay")]
[assembly: AssemblyCopyright("The PixelRelay contributors. GNU General Public License, version 3.")]
[assembly: AssemblyVersion("1.0.0.0")]

namespace PixelRelayHelper
{
    static class Program
    {
        [STAThread]
        static void Main(string[] options)
        {
            // The second one of this program, which Windows let have administrator rights: no window, a few words, one number.
            if (options.Length > 0 && options[0] == Rights.Option) { RightHands.Guard(); Environment.Exit(Rights.Run(options.Skip(1).ToArray(), new RightHands(), Wanted.Still)); }
            // With Windows: the server is opened, and nothing is shown.
            if (options.Length == 3 && options[0] == "-Start" && options[1] == "-Root") { new PcSetup(new Machine(false)).StartQuietly(options[2]); return; }
            string library = null, pages = null; bool here = false; int port = Helper.Port; float scale = 0;
            for (int i = 0; i < options.Length; i++)
            {
                if (options[i] == "-Here") here = true; else if (i + 1 == options.Length) break;
                else if (options[i] == "-Library") library = options[++i];
                else if (options[i] == "-Port") int.TryParse(options[++i], out port);
                else if (options[i] == "-Pages") pages = options[++i];
                else if (options[i] == "-Scale") float.TryParse(options[++i], NumberStyles.Float, CultureInfo.InvariantCulture, out scale);
            }
            Application.SetUnhandledExceptionMode(UnhandledExceptionMode.CatchException); Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);
            Style.Scale = scale > 0 ? scale : pages != null ? 1 : Fitting();
            if (pages != null) { Samples.Save(pages); return; }
            // Opened a second time, the window that is there comes to the front.
            bool first; Mutex only = new Mutex(true, "Local\\PixelRelay Helper", out first); if (!first) { IntPtr open = FindWindow(null, Words.Title); if (open != IntPtr.Zero) { ShowWindow(open, 9); SetForegroundWindow(open); } return; }
            Helper helper = new Helper();
            Desk desk = new Desk(new Cable());
            if (library != null) desk.Server = helper.Folder = GamesFolder.Of(library);
            Application.AddMessageFilter(new Clicks());
            Window window = new Window(desk, helper, new PcSetup(new Machine(false)), library == null, new Memory(System.IO.Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "PixelRelay", "server.json"))) { Blocked = () => new Machine(true).Firewall().KeepsOut(Application.ExecutablePath), Shut = settings => { Machine looks = new Machine(true); return PcSetup.KeepsHandheldsOut(settings, looks.Net(), looks.Firewall()); }, Mine = () => { Net net = new Machine(true).Net(); return net == null ? null : net.Address; }, Listens = () => helper.TryListen(here ? IPAddress.Loopback : IPAddress.Any, port) };
            // What nobody thought of has a page of its own in place of Windows' message. A thread that failed waits there, for after its end Windows would end the program.
            Application.ThreadException += delegate(object from, ThreadExceptionEventArgs e) { window.Fails(e.Exception); };
            AppDomain.CurrentDomain.UnhandledException += delegate(object from, UnhandledExceptionEventArgs e) { try { window.BeginInvoke((Action)delegate { window.Fails(e.ExceptionObject as Exception ?? new Exception("unknown")); }); } catch (InvalidOperationException) { return; } Thread.Sleep(Timeout.Infinite); };
            Application.Run(window); GC.KeepAlive(only);
        }

        [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern IntPtr FindWindow(string kind, string title);
        [DllImport("user32.dll")] static extern bool ShowWindow(IntPtr window, int how);
        [DllImport("user32.dll")] static extern bool SetForegroundWindow(IntPtr window);

        /// <summary>The display's own scale, or a smaller one where the window would not fit on the display.</summary>
        static float Fitting()
        {
            Rectangle room = Screen.PrimaryScreen.WorkingArea; float own; using (Graphics g = Graphics.FromHwnd(IntPtr.Zero)) own = g.DpiX / 96;
            return Math.Min(own, Math.Min(room.Width / (float)Window.Wide, room.Height / (float)Window.High));
        }
    }
}
