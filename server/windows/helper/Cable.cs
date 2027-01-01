// A handheld by cable, in Android's "File transfer" mode. It is reached through Windows' own Shell, as Explorer reaches it: it
// needs no driver, no developer setting and nothing on the handheld. All of it runs on one thread, as the Shell wants it.
//
// A file for the handheld is given to Windows' own copying, without its windows, under a name for what is not finished. Then
// the handheld is asked how long the file is, and it is read back and compared. Only then does it get its name.
using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Runtime.InteropServices.ComTypes;
using System.Text;
using System.Threading;

namespace PixelRelayHelper
{
    /// <summary>The parts of Windows' Shell that are used, in the order the Shell has them.</summary>
    static class Shell
    {
        [ComImport, Guid("7e9fb0d3-919f-4307-ab2e-9b1860310c93"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        public interface IItem
        {
            [PreserveSig] int BindToHandler(IBindCtx with, ref Guid what, ref Guid kind, [MarshalAs(UnmanagedType.IUnknown)] out object got);
            [PreserveSig] int GetParent(out IItem parent);
            [PreserveSig] int GetDisplayName(uint kind, out IntPtr name);
            [PreserveSig] int GetAttributes(uint wanted, out uint got);
            [PreserveSig] int Compare(IItem other, uint how, out int order);
            [PreserveSig] int GetPropertyStore(int how, ref Guid kind, out IntPtr store);
            [PreserveSig] int GetPropertyStoreWithCreateObject(int how, IntPtr make, ref Guid kind, out IntPtr store);
            [PreserveSig] int GetPropertyStoreForKeys(IntPtr keys, uint count, int how, ref Guid kind, out IntPtr store);
            [PreserveSig] int GetPropertyDescriptionList(ref Key type, ref Guid kind, out IntPtr list);
            [PreserveSig] int Update(IBindCtx with);
            [PreserveSig] int GetProperty(ref Key key, IntPtr value);
            [PreserveSig] int GetCLSID(ref Key key, out Guid value);
            [PreserveSig] int GetFileTime(ref Key key, out long value);
            [PreserveSig] int GetInt32(ref Key key, out int value);
            [PreserveSig] int GetString(ref Key key, out IntPtr value);
            [PreserveSig] int GetUInt32(ref Key key, out uint value);
            [PreserveSig] int GetUInt64(ref Key key, out ulong value);
        }

        [ComImport, Guid("70629033-e363-4a28-a567-0db78006e6d7"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        public interface IItems { [PreserveSig] int Next(uint count, out IItem one, out uint got); [PreserveSig] int Skip(uint count); [PreserveSig] int Reset(); [PreserveSig] int Clone(out IItems other); }

        [ComImport, Guid("947aab5f-0a5c-4c13-b4d6-4bf7836fc9f8"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        public interface IOperation
        {
            void Advise(ISink sink, out uint cookie); void Unadvise(uint cookie); void SetOperationFlags(uint flags); void SetProgressMessage([MarshalAs(UnmanagedType.LPWStr)] string text); void SetProgressDialog(IntPtr dialog);
            void SetProperties(IntPtr changes); void SetOwnerWindow(IntPtr owner); void ApplyPropertiesToItem(IItem item); void ApplyPropertiesToItems(IntPtr items);
            void RenameItem(IItem item, [MarshalAs(UnmanagedType.LPWStr)] string name, ISink sink); void RenameItems(IntPtr items, [MarshalAs(UnmanagedType.LPWStr)] string name);
            void MoveItem(IItem item, IItem to, [MarshalAs(UnmanagedType.LPWStr)] string name, ISink sink); void MoveItems(IntPtr items, IItem to);
            void CopyItem(IItem item, IItem to, [MarshalAs(UnmanagedType.LPWStr)] string name, ISink sink); void CopyItems(IntPtr items, IItem to);
            void DeleteItem(IItem item, ISink sink); void DeleteItems(IntPtr items);
            void NewItem(IItem to, uint attributes, [MarshalAs(UnmanagedType.LPWStr)] string name, [MarshalAs(UnmanagedType.LPWStr)] string template, ISink sink);
            [PreserveSig] int PerformOperations(); void GetAnyOperationsAborted([MarshalAs(UnmanagedType.Bool)] out bool aborted);
        }

        [ComImport, Guid("04b0f1a7-9490-44bc-96e1-4296a31252e2"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        public interface ISink
        {
            [PreserveSig] int StartOperations(); [PreserveSig] int FinishOperations(int result);
            [PreserveSig] int PreRenameItem(uint flags, IItem item, [MarshalAs(UnmanagedType.LPWStr)] string name); [PreserveSig] int PostRenameItem(uint flags, IItem item, [MarshalAs(UnmanagedType.LPWStr)] string name, int result, IItem made);
            [PreserveSig] int PreMoveItem(uint flags, IItem item, IItem to, [MarshalAs(UnmanagedType.LPWStr)] string name); [PreserveSig] int PostMoveItem(uint flags, IItem item, IItem to, [MarshalAs(UnmanagedType.LPWStr)] string name, int result, IItem made);
            [PreserveSig] int PreCopyItem(uint flags, IItem item, IItem to, [MarshalAs(UnmanagedType.LPWStr)] string name); [PreserveSig] int PostCopyItem(uint flags, IItem item, IItem to, [MarshalAs(UnmanagedType.LPWStr)] string name, int result, IItem made);
            [PreserveSig] int PreDeleteItem(uint flags, IItem item); [PreserveSig] int PostDeleteItem(uint flags, IItem item, int result, IItem made);
            [PreserveSig] int PreNewItem(uint flags, IItem to, [MarshalAs(UnmanagedType.LPWStr)] string name); [PreserveSig] int PostNewItem(uint flags, IItem to, [MarshalAs(UnmanagedType.LPWStr)] string name, [MarshalAs(UnmanagedType.LPWStr)] string template, uint attributes, int result, IItem made);
            [PreserveSig] int UpdateProgress(uint total, uint done); [PreserveSig] int ResetTimer(); [PreserveSig] int PauseTimer(); [PreserveSig] int ResumeTimer();
        }

        [ComImport, Guid("42f85136-db7e-439c-85f1-e4075d135fc8"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        public interface IDialog
        {
            [PreserveSig] int Show(IntPtr owner); void SetFileTypes(uint a, IntPtr b); void SetFileTypeIndex(uint a); void GetFileTypeIndex(out uint a); void Advise(IntPtr a, out uint b); void Unadvise(uint a);
            void SetOptions(uint options); void GetOptions(out uint options); void SetDefaultFolder(IItem a); void SetFolder(IItem a); void GetFolder(out IItem a); void GetCurrentSelection(out IItem a);
            void SetFileName([MarshalAs(UnmanagedType.LPWStr)] string a); void GetFileName([MarshalAs(UnmanagedType.LPWStr)] out string a); void SetTitle([MarshalAs(UnmanagedType.LPWStr)] string title);
            void SetOkButtonLabel([MarshalAs(UnmanagedType.LPWStr)] string a); void SetFileNameLabel([MarshalAs(UnmanagedType.LPWStr)] string a); void GetResult(out IItem a);
        }

        [StructLayout(LayoutKind.Sequential, Pack = 4)] public struct Key { public Guid Format; public uint Id; public Key(string format, uint id) { Format = new Guid(format); Id = id; } }

        [DllImport("shell32.dll", CharSet = CharSet.Unicode)] public static extern int SHCreateItemFromParsingName(string path, IBindCtx with, ref Guid kind, out IItem item);
        [DllImport("shell32.dll")] public static extern int SHGetKnownFolderItem(ref Guid folder, uint flags, IntPtr token, ref Guid kind, out IItem item);

        public static Guid IItemId = typeof(IItem).GUID, IItemsId = typeof(IItems).GUID, IStreamId = typeof(IStream).GUID, ComputerFolder = new Guid("0ac0837c-bbf8-452a-850d-79d08e667ca7"), Children = new Guid("94f60519-2850-4924-aa5a-d15e84868039"), AsStream = new Guid("1cebb3ab-7c10-499a-a417-92ca16c4cb83");
        public static Key FileName = new Key("41cf5ae0-f75a-4806-bd87-59c7d9248eb9", 100), OriginalName = new Key("ef6b490d-5cd8-437a-affc-da8b60ee4a3c", 12), Size = new Key("b725f130-47ef-101a-a5f1-02608c9eebac", 12), ObjectSize = new Key("ef6b490d-5cd8-437a-affc-da8b60ee4a3c", 11),
            FreeSpace = new Key("9b174b35-40ff-11d2-a27e-00c04fc30871", 2), StorageFree = new Key("01a3057a-74d6-4e80-bea7-dc4c212ce50a", 5);
        const uint IsFolder = 0x20000000, IsStream = 0x00400000, IsOnDisk = 0x40000000;

        static string Taken(int result, IntPtr text) { if (result < 0 || text == IntPtr.Zero) return null; string said = Marshal.PtrToStringUni(text); Marshal.FreeCoTaskMem(text); return said; }
        public static string Shown(IItem item) { IntPtr text; return Taken(item.GetDisplayName(0, out text), text); }
        public static string Parsing(IItem item) { IntPtr text; return Taken(item.GetDisplayName(0x80028000, out text), text) ?? ""; }
        static string Said(IItem item, Key key) { IntPtr text; return Taken(item.GetString(ref key, out text), text); }
        /// <summary>The name with its ending, also where Explorer is set to hide endings.</summary>
        public static string Name(IItem item) { string said = Said(item, FileName); if (string.IsNullOrEmpty(said)) said = Said(item, OriginalName); return string.IsNullOrEmpty(said) ? Shown(item) : said; }
        public static long Number(IItem item, long none, params Key[] keys) { foreach (Key one in keys) { Key key = one; ulong n; if (item.GetUInt64(ref key, out n) >= 0) return (long)Math.Min(n, long.MaxValue); } return none; }
        public static bool Folder(IItem item) { uint got; item.GetAttributes(IsFolder | IsStream, out got); return (got & IsFolder) != 0 && (got & IsStream) == 0; }
        /// <summary>A handheld, a phone or a camera: Windows reaches it as a portable device and not as a drive.</summary>
        public static bool Portable(IItem item) { uint got; item.GetAttributes(IsOnDisk, out got); return (got & IsOnDisk) == 0 && Parsing(item).IndexOf("{6ac27878-a6fa-4155-ba85-f98f491d4f33}", StringComparison.OrdinalIgnoreCase) >= 0; }

        /// <summary>What is in a folder, or null when that cannot be told.</summary>
        public static List<IItem> Below(IItem folder)
        {
            object got; if (folder.BindToHandler(null, ref Children, ref IItemsId, out got) < 0) return null;
            IItems all = (IItems)got; List<IItem> below = new List<IItem>();
            while (true) { IItem one; uint n; int result = all.Next(1, out one, out n); if (result < 0) return null; if (result != 0 || n == 0) return below; below.Add(one); }
        }
    }

    public sealed class Cable : ICable
    {
        // ---- one thread for all of the Shell ----

        sealed class Work { public Action Does; public Exception Failed; public readonly ManualResetEvent Done = new ManualResetEvent(false); }
        readonly Queue<Work> queue = new Queue<Work>(); readonly AutoResetEvent some = new AutoResetEvent(false); readonly Thread thread; volatile bool closed;

        readonly Func<Dictionary<string, Shell.IItem>> portables;
        /// <summary>For the tests: a handheld whose files cannot be opened as they lie.</summary>
        internal bool NoStreams = false;
        public Cable() : this(null) { }
        /// <summary>For the tests: folders of this PC in the place of handhelds, by name. Their folders stand for the storages.</summary>
        internal Cable(Dictionary<string, string> folders)
        {
            if (folders == null) portables = Portables; else portables = delegate { return folders.Where(f => Directory.Exists(f.Value)).ToDictionary(f => f.Key, f => ItemOf(f.Value), StringComparer.OrdinalIgnoreCase); };
            thread = new Thread(Loop) { IsBackground = true, Name = "the cable" }; thread.SetApartmentState(ApartmentState.STA); thread.Start();
        }
        static Shell.IItem ItemOf(string path) { Shell.IItem item; int said = Shell.SHCreateItemFromParsingName(path, null, ref Shell.IItemId, out item); if (said < 0) throw new IOException("not found: " + Path.GetFileName(path), said); return item; }

        void Loop()
        {
            while (!closed)
            {
                Work one = null; lock (queue) if (queue.Count > 0) one = queue.Dequeue();
                if (one == null) { some.WaitOne(500); continue; }
                try { one.Does(); } catch (Exception error) { one.Failed = error; }
                one.Done.Set();
            }
        }

        T On<T>(Func<T> does)
        {
            if (closed) throw new GoneException();
            T got = default(T); if (Thread.CurrentThread == thread) return does();
            Work one = new Work { Does = delegate { got = does(); } }; lock (queue) queue.Enqueue(one); some.Set();
            while (!one.Done.WaitOne(1000)) if (!thread.IsAlive) throw new GoneException();
            one.Done.Dispose(); if (one.Failed == null) return got;
            if (one.Failed is GoneException) throw new GoneException(); if (one.Failed is StoppedException) throw new StoppedException(); if (one.Failed is RoomException) throw new RoomException(); if (one.Failed is NotSupportedException) throw new NotSupportedException(one.Failed.Message);
            throw new IOException(one.Failed.Message, one.Failed);
        }

        public void Dispose() { closed = true; some.Set(); thread.Join(3000); }

        // ---- which handhelds there are ----

        static Dictionary<string, Shell.IItem> Portables()
        {
            Dictionary<string, Shell.IItem> all = new Dictionary<string, Shell.IItem>(StringComparer.OrdinalIgnoreCase); Shell.IItem pc;
            if (Shell.SHGetKnownFolderItem(ref Shell.ComputerFolder, 0, IntPtr.Zero, ref Shell.IItemId, out pc) < 0) return all;
            foreach (Shell.IItem one in Shell.Below(pc) ?? new List<Shell.IItem>())
            {
                if (!Shell.Portable(one)) continue;
                // Two of one name are told apart by a number.
                all[Free(Plain(Shell.Shown(one) ?? "Handheld"), all.Keys)] = one;
            }
            return all;
        }
        internal static string Free(string name, ICollection<string> taken) { string said = name; for (int n = 2; taken.Contains(said, StringComparer.OrdinalIgnoreCase); n++) said = name + " (" + n + ")"; return said; }
        /// <summary>A name that can stand in a path.</summary>
        internal static string Plain(string name) { StringBuilder said = new StringBuilder(); foreach (char c in name) said.Append(c < ' ' || "<>:\"/\\|?*".IndexOf(c) >= 0 ? ' ' : c); string text = said.ToString().Trim().TrimEnd('.'); return text.Length == 0 ? "Handheld" : text; }

        public List<Device> Look()
        {
            return On(delegate
            {
                List<Device> all = new List<Device>();
                // Without storage it is set to charging alone, or still locked: to the player it is not connected yet.
                foreach (KeyValuePair<string, Shell.IItem> one in portables()) { List<Shell.IItem> storages = Shell.Below(one.Value); if (storages != null && storages.Count > 0) all.Add(new Device { Name = one.Key, Root = Places.Handheld + one.Key }); }
                return all;
            });
        }

        readonly Dictionary<string, Pocket> pockets = new Dictionary<string, Pocket>(StringComparer.OrdinalIgnoreCase);
        public IPlace Of(string path)
        {
            string name = path.Substring(Places.Handheld.Length).Split('\\')[0];
            lock (pockets) { Pocket one; if (!pockets.TryGetValue(name, out one)) pockets[name] = one = new Pocket(this, name); return one; }
        }

        public string Choose(IntPtr owner, Device on, out string why)
        {
            why = null; Shell.IItem device; if (!portables().TryGetValue(on.Name, out device)) { why = on.Name + " not connected"; return null; }
            Shell.IDialog ask = (Shell.IDialog)Activator.CreateInstance(Type.GetTypeFromCLSID(new Guid("DC1C5A9C-E88A-4dde-A5A1-60F82A20AEF7")));
            // Folders, and also those that are on no drive.
            uint had; ask.GetOptions(out had); ask.SetOptions((had | 0x20) & ~0x40u); ask.SetTitle("Select game folder on " + on.Name); try { ask.SetFolder(device); } catch (COMException) { }
            int said = ask.Show(owner); if (said < 0) return null; Shell.IItem at; ask.GetResult(out at);
            List<string> names = new List<string>();
            while (at != null)
            {
                int same; if (at.Compare(device, 0x10000000, out same) >= 0 && same == 0) return names.Count == 0 ? Not(on, out why) : on.Root + "\\" + string.Join("\\", Enumerable.Reverse(names).ToArray());
                names.Add(Shell.Name(at)); Shell.IItem up; if (at.GetParent(out up) < 0) break; at = up;
            }
            return Not(on, out why);
        }
        static string Not(Device on, out string why) { why = "Folder on another device"; return null; }

        // ---- the files of one handheld ----

        sealed class Pocket : IPlace
        {
            sealed class Known { public Shell.IItem Item; public Entry Entry; }
            readonly Cable cable; readonly string name, root;
            // The folders that were looked into, by path: to go to a file by its names from the top each time would take far longer.
            readonly Dictionary<string, Dictionary<string, Known>> seen = new Dictionary<string, Dictionary<string, Known>>(StringComparer.OrdinalIgnoreCase);
            /// <summary>Whether this handheld's files can be opened as they lie. Where they cannot, they are fetched whole first.</summary>
            bool opens = true;
            readonly Onward.Turn turn = new Onward.Turn();

            public Pocket(Cable cable, string name) { this.cable = cable; this.name = name; root = Places.Handheld + name; }

            static void Gone() { throw new GoneException(); }
            /// <summary>After something failed: whether the handheld is still there. If not, all that was known of it is forgotten.</summary>
            void StillThere() { Shell.IItem device; List<Shell.IItem> storages; if (cable.portables().TryGetValue(name, out device) && (storages = Shell.Below(device)) != null && storages.Count > 0) return; seen.Clear(); Gone(); }

            Dictionary<string, Known> Inside(string folder, bool anew)
            {
                folder = folder.TrimEnd('\\'); Dictionary<string, Known> all; if (!anew && seen.TryGetValue(folder, out all)) return all;
                Shell.IItem at;
                if (folder.Equals(root, StringComparison.OrdinalIgnoreCase)) { if (!cable.portables().TryGetValue(name, out at)) { seen.Clear(); Gone(); } }
                else { Known known = Find(folder); if (known == null || !known.Entry.Folder) { StillThere(); throw new DirectoryNotFoundException(folder); } at = known.Item; }
                List<Shell.IItem> below = Shell.Below(at); if (below == null) { StillThere(); throw new IOException("not listed: " + folder); }
                all = new Dictionary<string, Known>(StringComparer.OrdinalIgnoreCase);
                foreach (Shell.IItem one in below)
                {
                    string its = Shell.Name(one); if (string.IsNullOrEmpty(its)) continue; bool isFolder = Shell.Folder(one);
                    all[its] = new Known { Item = one, Entry = new Entry { Name = its, Path = folder + "\\" + its, Folder = isFolder, Size = isFolder ? 0 : Shell.Number(one, 0, Shell.Size, Shell.ObjectSize) } };
                }
                // An empty answer may also be a handheld that has just gone.
                if (all.Count == 0) StillThere();
                seen[folder] = all; return all;
            }

            Known Find(string path)
            {
                path = path.TrimEnd('\\'); int cut = path.LastIndexOf('\\'); Known found;
                return Inside(path.Substring(0, cut), false).TryGetValue(path.Substring(cut + 1), out found) ? found : null;
            }

            static string Up(string path) { return path.Substring(0, path.TrimEnd('\\').LastIndexOf('\\')); }
            static string Leaf(string path) { return path.Substring(path.TrimEnd('\\').LastIndexOf('\\') + 1); }

            public List<Entry> List(string folder) { return cable.On(() => Inside(folder, true).Values.Select(k => k.Entry).ToList()); }
            // What is in a folder is asked for once and then kept in step with what is done here: a large folder takes a handheld seconds.
            public bool There(string path) { return cable.On(delegate { try { return Find(path) != null; } catch (DirectoryNotFoundException) { return false; } }); }
            public long Size(string file)
            {
                return cable.On(delegate { Known k = Find(file); if (k == null) throw new FileNotFoundException(file); k.Item.Update(null); return k.Entry.Size = Shell.Number(k.Item, k.Entry.Size, Shell.Size, Shell.ObjectSize); });
            }

            /// <summary>Takes in what was made under a path. Without a word of it from Windows the folder is asked anew. Null when it has not that name.</summary>
            Known Made(Ear ear, string path)
            {
                string leaf = Leaf(path); Dictionary<string, Known> all; Known found;
                if (ear.Item == null || !seen.TryGetValue(Up(path), out all)) return Inside(Up(path), true).TryGetValue(leaf, out found) ? found : null;
                string its = Shell.Name(ear.Item); bool isFolder = Shell.Folder(ear.Item);
                all[its] = new Known { Item = ear.Item, Entry = new Entry { Name = its, Path = Up(path) + "\\" + its, Folder = isFolder, Size = isFolder ? 0 : Shell.Number(ear.Item, 0, Shell.Size, Shell.ObjectSize) } };
                return its.Equals(leaf, StringComparison.OrdinalIgnoreCase) ? all[its] : null;
            }
            public bool CanName(string one) { return Names.IsFile(one) && Encoding.UTF8.GetByteCount(one + Names.Partial) <= 255; }

            public long Free(string folder)
            {
                return cable.On(delegate
                {
                    string[] parts = folder.Substring(root.Length).Split(new[] { '\\' }, StringSplitOptions.RemoveEmptyEntries); if (parts.Length == 0) return long.MaxValue;
                    // Asked of the storage itself, and anew: what was known of it is from before the last copy.
                    Known storage; if (!Inside(root, true).TryGetValue(parts[0], out storage)) { StillThere(); return long.MaxValue; }
                    storage.Item.Update(null); return Shell.Number(storage.Item, long.MaxValue, Shell.FreeSpace, Shell.StorageFree);
                });
            }

            // ---- reading ----

            public Stream Read(string file)
            {
                long size = 0; bool direct = opens;
                Known known = cable.On(delegate { Known k = Find(file); if (k == null) throw new FileNotFoundException(file); size = k.Entry.Size; return k; });
                if (direct)
                    try { return new Onward(() => Opened(known), size, turn); }
                    catch (NotSupportedException) { opens = false; }
                // Only small files are fetched to be looked at; a copy goes another way.
                if (size > 8L << 20) throw new NotSupportedException("cannot be opened on it");
                return Fetched(known);
            }

            public Stream Whole(string file) { if (opens) try { return Read(file); } catch (NotSupportedException) { opens = false; } return Fetched(cable.On(delegate { Known k = Find(file); if (k == null) throw new FileNotFoundException(file); return k; })); }

            Stream Opened(Known known)
            {
                return cable.On(delegate
                {
                    if (cable.NoStreams) throw new NotSupportedException(); object got; int said = known.Item.BindToHandler(null, ref Shell.AsStream, ref Shell.IStreamId, out got);
                    if (said >= 0 && got is IStream) return (Stream)new Coming(this, (IStream)got);
                    StillThere(); throw new NotSupportedException("cannot be opened on it");
                });
            }

            /// <summary>The bytes of a file as the handheld hands them out.</summary>
            sealed class Coming : Stream
            {
                readonly Pocket of; IStream from; readonly IntPtr count = Marshal.AllocCoTaskMem(8); readonly bool seeks; long at;
                public Coming(Pocket of, IStream from) { this.of = of; this.from = from; try { from.Seek(1, 0, count); bool there = Marshal.ReadInt64(count) == 1; from.Seek(0, 0, count); seeks = there && Marshal.ReadInt64(count) == 0; } catch (COMException) { } catch (NotImplementedException) { } catch (InvalidCastException) { } }
                public override int Read(byte[] to, int start, int n)
                {
                    return of.cable.On(delegate
                    {
                        byte[] block = start == 0 ? to : new byte[n]; Marshal.WriteInt32(count, 0);
                        try { from.Read(block, n, count); } catch (COMException error) { of.StillThere(); throw new IOException("not read", error); }
                        int got = Marshal.ReadInt32(count); if (start != 0) Buffer.BlockCopy(block, 0, to, start, got); at += got;
                        return got;
                    });
                }
                public override long Position { get { return at; } set { of.cable.On(delegate { try { from.Seek(value, 0, count); } catch (COMException error) { of.StillThere(); throw new NotSupportedException(error.Message); } if (Marshal.ReadInt64(count) != value) throw new NotSupportedException("did not go there"); at = value; return 0; }); } }
                public override bool CanRead { get { return true; } }
                public override bool CanSeek { get { return seeks; } }
                public override bool CanWrite { get { return false; } }
                public override long Length { get { throw new NotSupportedException(); } }
                public override long Seek(long to, SeekOrigin origin) { throw new NotSupportedException(); }
                public override void SetLength(long value) { throw new NotSupportedException(); }
                public override void Write(byte[] block, int start, int n) { throw new NotSupportedException(); }
                public override void Flush() { }
                protected override void Dispose(bool all)
                {
                    if (all && from != null) { IStream old = from; from = null; try { of.cable.On(delegate { Marshal.ReleaseComObject(old); return 0; }); } catch (GoneException) { } Marshal.FreeCoTaskMem(count); }
                    base.Dispose(all);
                }
            }

            /// <summary>A file fetched by Windows' own copying into the temporary folder, and gone from there once it is closed.</summary>
            Stream Fetched(Known known)
            {
                string folder = Path.Combine(Path.GetTempPath(), "PixelRelay-Helper-" + Guid.NewGuid().ToString("N").Substring(0, 8)); Directory.CreateDirectory(folder);
                try { cable.On(delegate { Copy(known.Item, ItemOf(folder), "file", delegate { }); return 0; }); return new Passing(Path.Combine(folder, "file"), folder); }
                catch { Directory.Delete(folder, true); throw; }
            }
            sealed class Passing : FileStream
            {
                readonly string folder; public Passing(string file, string folder) : base(file, FileMode.Open, FileAccess.Read, FileShare.Read) { this.folder = folder; }
                protected override void Dispose(bool all) { base.Dispose(all); if (all) try { Directory.Delete(folder, true); } catch (IOException) { } }
            }

            // ---- writing ----

            /// <summary>Hears how a piece of work of Windows' own goes, and ends it when it is to stop.</summary>
            [ComVisible(true), ClassInterface(ClassInterfaceType.None)]
            sealed class Ear : Shell.ISink
            {
                public Action<double> Step; public Exception Stopped; public int Result; public Shell.IItem Item;
                int Go(double part) { try { if (Stopped == null) Step(part); } catch (Exception error) { Stopped = error; } return Stopped == null ? 0 : unchecked((int)0x800704C7); }
                int Kept(int result, Shell.IItem made) { Result = result; if (result >= 0) Item = made; return 0; }
                public int StartOperations() { return 0; } public int FinishOperations(int result) { return 0; }
                public int PreRenameItem(uint f, Shell.IItem i, string n) { return Go(0); } public int PostRenameItem(uint f, Shell.IItem i, string n, int r, Shell.IItem m) { return Kept(r, m); }
                public int PreMoveItem(uint f, Shell.IItem i, Shell.IItem t, string n) { return 0; } public int PostMoveItem(uint f, Shell.IItem i, Shell.IItem t, string n, int r, Shell.IItem m) { return 0; }
                public int PreCopyItem(uint f, Shell.IItem i, Shell.IItem t, string n) { return Go(0); } public int PostCopyItem(uint f, Shell.IItem i, Shell.IItem t, string n, int r, Shell.IItem m) { return Kept(r, m); }
                public int PreDeleteItem(uint f, Shell.IItem i) { return 0; } public int PostDeleteItem(uint f, Shell.IItem i, int r, Shell.IItem m) { Result = r; return 0; }
                public int PreNewItem(uint f, Shell.IItem t, string n) { return Go(0); } public int PostNewItem(uint f, Shell.IItem t, string n, string p, uint a, int r, Shell.IItem m) { return Kept(r, m); }
                public int UpdateProgress(uint total, uint done) { return Go(total == 0 ? 0 : done / (double)total); }
                public int ResetTimer() { return 0; } public int PauseTimer() { return 0; } public int ResumeTimer() { return 0; }
            }

            /// <summary>One piece of work by Windows, without a window and without a question. Nothing is ever replaced: a taken name would get a number, and that is found out after.</summary>
            Ear Run(Action<Shell.IOperation, Ear> what, Action<double> step)
            {
                Shell.IOperation work = (Shell.IOperation)Activator.CreateInstance(Type.GetTypeFromCLSID(new Guid("3ad05575-8857-4850-9277-11b85bdb8e09"))); Ear ear = new Ear { Step = step };
                try
                {
                    // Silent, no question, no window for an error, no window for a new folder, a number for a taken name, and an end at the first error.
                    work.SetOperationFlags(0x4 | 0x8 | 0x10 | 0x200 | 0x400 | 0x100000); what(work, ear); int said = work.PerformOperations(); bool aborted; work.GetAnyOperationsAborted(out aborted);
                    if (ear.Stopped != null) throw ear.Stopped;
                    if (said < 0 || ear.Result < 0 || aborted)
                    {
                        StillThere(); throw new IOException("Windows could not do it: " + (ear.Result < 0 ? ear.Result : said).ToString("x8"));
                    }
                    return ear;
                }
                finally { Marshal.ReleaseComObject(work); }
            }

            Ear Copy(Shell.IItem item, Shell.IItem to, string called, Action<double> step) { return Run(delegate(Shell.IOperation w, Ear e) { w.CopyItem(item, to, called, e); }, step); }

            Shell.IItem Folder(string path) { if (path.Equals(root, StringComparison.OrdinalIgnoreCase)) throw new IOException("not in a storage"); Known at = Find(path); if (at == null) { Inside(Up(path), true); at = Find(path); } if (at == null || !at.Entry.Folder) throw new DirectoryNotFoundException(path); return at.Item; }

            public byte[] Take(IPlace from, string file, string partial, Action<long> step)
            {
                if (Places.IsHandheld(file)) throw new NotSupportedException("from one handheld to another"); long size = Files.Size(file);
                // The Shell does not take a path as long as the server may have: then a copy with a short one goes.
                string folder = null; if (file.Length >= 260) { folder = Path.Combine(Path.GetTempPath(), "PixelRelay-Helper-" + Guid.NewGuid().ToString("N").Substring(0, 8)); Directory.CreateDirectory(folder); string near = Path.Combine(folder, "file"); ThisPc.Itself.Take(from, file, near, step); file = near; }
                try { cable.On(delegate
                {
                    Copy(ItemOf(file), Folder(Up(partial)), Leaf(partial), delegate(double part) { step((long)(part * size)); });
                    // It has to lie there under this very name. What Windows hands over for it as it is made says 0 bytes for good and cannot be
                    // deleted, so the folder is asked anew.
                    if (!Inside(Up(partial), true).ContainsKey(Leaf(partial))) throw new IOException("not under its name"); return 0;
                }); }
                // Why it could not, Windows says in many ways. That there is no room is seen from the room there is.
                catch (IOException error) { if (error is GoneException || Free(partial) >= size) throw; throw new RoomException(); }
                finally { if (folder != null) Directory.Delete(folder, true); }
                return null;
            }

            public void MakeFolder(string path)
            {
                cable.On(delegate { if (Find(path) != null) return 0; if (Made(Run(delegate(Shell.IOperation w, Ear e) { w.NewItem(Folder(Up(path)), 0x10, Leaf(path), null, e); }, delegate { }), path) == null) throw new IOException("not made"); return 0; });
            }

            public void Name(string partial, string path)
            {
                cable.On(delegate
                {
                    Dictionary<string, Known> all = Inside(Up(path), false); if (all.ContainsKey(Leaf(path))) throw new IOException("something of that name is there"); Known half; if (!all.TryGetValue(Leaf(partial), out half)) throw new FileNotFoundException(partial);
                    if (half.Entry.Folder) Forget(partial);
                    Ear ear = Run(delegate(Shell.IOperation w, Ear e) { w.RenameItem(half.Item, Leaf(path), e); }, delegate { }); all.Remove(Leaf(partial)); Known now = Made(ear, path); if (now != null) return 0;
                    // Something of that name came up meanwhile, and this one got a number: it becomes unfinished again, to be dropped.
                    if (ear.Item != null) Run(delegate(Shell.IOperation w, Ear e) { w.RenameItem(ear.Item, Leaf(partial), e); }, delegate { }); Inside(Up(path), true); throw new IOException("not named");
                });
            }

            /// <summary>Lets go of what is below a folder. While something of it is held, Windows does not name the folder anew.</summary>
            void Forget(string path)
            {
                foreach (string one in seen.Keys.Where(k => (k + "\\").StartsWith(path + "\\", StringComparison.OrdinalIgnoreCase)).ToList()) { foreach (Known known in seen[one].Values) Marshal.ReleaseComObject(known.Item); seen.Remove(one); }
                GC.Collect(); GC.WaitForPendingFinalizers();
            }

            public void DropPartial(string partial)
            {
                if (!partial.EndsWith(Names.Partial, StringComparison.Ordinal)) return;
                cable.On(delegate
                {
                    Known half; try { half = Find(partial); } catch (DirectoryNotFoundException) { return 0; } if (half == null) return 0;
                    if (half.Entry.Folder) Forget(partial);
                    try { Run(delegate(Shell.IOperation w, Ear e) { w.DeleteItem(half.Item, e); }, delegate { }); } catch (GoneException) { throw; } catch (IOException) { }
                    Inside(Up(partial), true); return 0;
                });
            }
        }
    }
}
