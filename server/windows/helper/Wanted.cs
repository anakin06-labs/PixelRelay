// Whether what Windows is asking about is still wanted. Windows' question cannot be taken back: a Yes can come long after the
// player pressed Cancel, closed the program or chose something else. So the program holds a mark in Windows for each question,
// and the part with administrator rights looks for it before every single thing it does. The mark goes with the program.
//
// The mark says one thing, "still wanted", and nothing about what. What is to be done stands in the words Windows showed its
// question for. Another program could only keep up a mark, for what the player has said Yes to anyway.
using System;
using System.IO;
using System.Security.AccessControl;
using System.Security.Cryptography;
using System.Security.Principal;
using System.Threading;

namespace PixelRelayHelper
{
    public sealed class Wanted : IDisposable
    {
        // For the person who is signed in now, and for no other session on the PC.
        const string Named = "Local\\PixelRelay-Helper-Wanted-";
        readonly EventWaitHandle mark; bool over;
        /// <summary>The number of this one question. No other has it, and it is never used again.</summary>
        public readonly int Number;

        public Wanted()
        {
            // Somebody else's administrator account may look at it too, and no more.
            EventWaitHandleSecurity who = new EventWaitHandleSecurity(); using (WindowsIdentity me = WindowsIdentity.GetCurrent()) who.AddAccessRule(new EventWaitHandleAccessRule(me.User, EventWaitHandleRights.FullControl, AccessControlType.Allow));
            who.AddAccessRule(new EventWaitHandleAccessRule(new SecurityIdentifier(WellKnownSidType.BuiltinAdministratorsSid, null), EventWaitHandleRights.Synchronize, AccessControlType.Allow));
            byte[] some = new byte[4]; using (RandomNumberGenerator random = RandomNumberGenerator.Create())
                while (true)
                {
                    random.GetBytes(some); Number = (int)(BitConverter.ToUInt32(some, 0) % 999999999) + 1; bool mine; EventWaitHandle one;
                    try { one = new EventWaitHandle(false, EventResetMode.ManualReset, Named + Number, out mine, who); } catch (UnauthorizedAccessException) { continue; } catch (WaitHandleCannotBeOpenedException) { continue; }
                    if (mine) { mark = one; return; } one.Close();
                }
        }

        /// <summary>Not wanted any more, and never again.</summary>
        public void Dispose() { if (over) return; over = true; mark.Set(); mark.Close(); }

        /// <summary>Whether that question is still wanted. Whatever cannot be found out means no.</summary>
        public static bool Still(int number)
        {
            try { using (EventWaitHandle one = EventWaitHandle.OpenExisting(Named + number, EventWaitHandleRights.Synchronize)) return !one.WaitOne(0); }
            catch (WaitHandleCannotBeOpenedException) { return false; } catch (UnauthorizedAccessException) { return false; } catch (IOException) { return false; }
        }
    }
}
