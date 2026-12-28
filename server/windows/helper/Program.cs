// PixelRelay Helper: moves games between a handheld and the server's games folder on this PC, over Wi-Fi (PR-PROJECT-2.7).
// One window, nothing to install. It changes no setting of Windows, keeps no log and sends nothing to anybody but the handheld.
//
// For trying it out (a double-click uses none of them):
//   -Library <folder>   the server's games folder, in place of looking for it
//   -Here               answers this PC alone, not the network
//   -Port <number>      another port than the app's
using System;
using System.Net;
using System.Net.Sockets;
using System.Reflection;
using System.Threading;
using System.Windows.Forms;

[assembly: AssemblyTitle("PixelRelay Helper")]
[assembly: AssemblyProduct("PixelRelay")]
[assembly: AssemblyVersion("1.0.0.0")]

namespace PixelRelayHelper
{
    static class Program
    {
        [STAThread]
        static void Main(string[] options)
        {
            string library = null; bool here = false; int port = Helper.Port;
            for (int i = 0; i < options.Length; i++)
            {
                if (options[i] == "-Here") here = true;
                else if (options[i] == "-Library" && i + 1 < options.Length) library = options[++i];
                else if (options[i] == "-Port" && i + 1 < options.Length) int.TryParse(options[++i], out port);
            }
            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);
            Helper helper = new Helper();
            try { helper.Listen(here ? IPAddress.Loopback : IPAddress.Any, port); }
            catch (SocketException)
            {
                // Open already, or another program has the port.
                MessageBox.Show("PixelRelay Helper is open already, or another program uses port " + port + ".", Words.Title, MessageBoxButtons.OK, MessageBoxIcon.Information);
                return;
            }
            if (library != null) helper.Folder = GamesFolder.Of(library);
            Application.Run(new HelperWindow(helper, library == null));
        }
    }
}
