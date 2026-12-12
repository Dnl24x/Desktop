using Microsoft.Win32;
using System.Diagnostics;
using System.Text;
using System.Text.Json;
using System.Runtime.InteropServices;
using System.Globalization;
using System.Net.NetworkInformation;
using System.Windows.Forms;
using System.Net.Http;
using System.Security.Cryptography;
using System.Text.RegularExpressions;
using System.IO;
using System.Drawing;
using System.Drawing.Imaging;
using System.Security;

namespace WippixDesktopHost;

[ComVisible(true)]
[ClassInterface(ClassInterfaceType.AutoDual)]
public sealed class WindowsSystemBridge
{
    private readonly object _updateLock = new();
    private Task? _updateTask;
    private string? _downloadedUpdatePath;
    private string _updateStatus = JsonSerializer.Serialize(new { state = "idle", progress = 0, message = "Ready" });
    private readonly Dictionary<string, string> _installedAppShortcuts = new(StringComparer.OrdinalIgnoreCase);
    private readonly Dictionary<string, string> _installedAppProcessNames = new(StringComparer.OrdinalIgnoreCase);
    private readonly Dictionary<string, string> _installedAppNames = new(StringComparer.OrdinalIgnoreCase);
    private readonly Dictionary<string, (string Id, string Name, string? Icon, string ProcessName, string ExecutablePath)> _dynamicRunningApps = new(StringComparer.OrdinalIgnoreCase);
    private readonly object _appCatalogLock = new();
    // Window/app/status scans can involve cross-process Win32 or PowerShell calls.
    // Keep all heavy work off the WebView/UI thread and serve cached snapshots.
    private readonly object _installedAppsCacheLock = new();
    private string _installedAppsJsonCache = "[]";
    private bool _installedAppsReady;
    private bool _installedAppsRefreshInProgress;
    private readonly object _runningAppsCacheLock = new();
    private string _runningAppsJsonCache = "[]";
    private DateTime _runningAppsCacheUpdatedUtc = DateTime.MinValue;
    private bool _runningAppsRefreshInProgress;
    private readonly object _systemStatusCacheLock = new();
    private string _systemStatusJsonCache = "{}";
    private DateTime _systemStatusUpdatedUtc = DateTime.MinValue;
    private bool _systemStatusRefreshInProgress;
    private readonly object _processesCacheLock = new();
    private string _processesJsonCache = "[]";
    private DateTime _processesUpdatedUtc = DateTime.MinValue;
    private bool _processesRefreshInProgress;
    private readonly object _defenderCacheLock = new();
    private string _defenderStatusJsonCache = JsonSerializer.Serialize(new { available = false, pending = true, message = "Checking Windows Defender…" });
    private bool _defenderReady;
    private bool _defenderRefreshInProgress;
    private readonly object _backgroundAppsLock = new();
    private string _backgroundAppsJsonCache = "[]";
    private DateTime _backgroundAppsUpdatedUtc = DateTime.MinValue;
    private bool _backgroundAppsRefreshInProgress;
    private readonly object _brightnessLock = new();
    private int? _brightnessPercent;
    private bool _brightnessSupported;
    private bool _brightnessChecked;
    private bool _brightnessQueryInProgress;
    private int _pendingBrightness = -1;
    private bool _brightnessWriteInProgress;

    public void WarmUpCaches()
    {
        QueueInstalledAppsRefresh();
        QueueRunningAppsRefresh(force: true);
        QueueSystemStatusRefresh(force: true);
        QueueBrightnessRefresh();
    }

    public string BeginUpdateDownload(string installerUrl, string expectedSha256, string version)
    {
        if (!Uri.TryCreate(installerUrl, UriKind.Absolute, out var uri) ||
            uri.Scheme != Uri.UriSchemeHttps ||
            !uri.Host.Equals("github.com", StringComparison.OrdinalIgnoreCase) ||
            !uri.AbsolutePath.StartsWith("/Dnl24x/Desktop/releases/download/", StringComparison.OrdinalIgnoreCase) ||
            !uri.AbsolutePath.EndsWith("/Wippix-Desktop-Setup.exe", StringComparison.OrdinalIgnoreCase))
            throw new ArgumentException("The update URL is not an approved Wippix GitHub release asset.", nameof(installerUrl));
        if (!Regex.IsMatch(expectedSha256 ?? string.Empty, "^[a-fA-F0-9]{64}$"))
            throw new ArgumentException("The update manifest does not contain a valid SHA-256 checksum.", nameof(expectedSha256));
        if (!Regex.IsMatch(version ?? string.Empty, "^\\d+\\.\\d+\\.\\d+(?:\\.\\d+)?$"))
            throw new ArgumentException("The update version is invalid.", nameof(version));

        lock (_updateLock)
        {
            if (_updateTask is { IsCompleted: false }) return _updateStatus;
            _downloadedUpdatePath = null;
            _updateStatus = JsonSerializer.Serialize(new { state = "starting", progress = 0, message = "Checking saved verified download", version });
            _updateTask = Task.Run(() => DownloadUpdateAsync(uri, expectedSha256.ToLowerInvariant(), version));
            return _updateStatus;
        }
    }

    public string GetUpdateDownloadStatus()
    {
        lock (_updateLock) return _updateStatus;
    }

    public string PrepareUpdateInstall()
    {
        string installerPath;
        lock (_updateLock)
        {
            if (_downloadedUpdatePath is null || !File.Exists(_downloadedUpdatePath))
                throw new InvalidOperationException("A verified Wippix update has not finished downloading.");
            installerPath = _downloadedUpdatePath;
        }

        var scriptPath = Path.Combine(AppContext.BaseDirectory, "scripts", "Install-WippixUpdate.ps1");
        if (!File.Exists(scriptPath))
            throw new FileNotFoundException("The Wippix update installer helper is missing.", scriptPath);
        var powershell = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.System),
            "WindowsPowerShell", "v1.0", "powershell.exe");
        var hostPath = Environment.ProcessPath ?? Path.Combine(AppContext.BaseDirectory, "WippixDesktopHost.exe");
        var startInfo = new ProcessStartInfo
        {
            FileName = powershell, UseShellExecute = false, CreateNoWindow = true,
            WindowStyle = ProcessWindowStyle.Hidden
        };
        foreach (var argument in new[] {
            "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", scriptPath,
            "-InstallerPath", installerPath, "-HostProcessId", Environment.ProcessId.ToString(CultureInfo.InvariantCulture),
            "-HostExecutablePath", hostPath
        }) startInfo.ArgumentList.Add(argument);

        var installerHelper = Process.Start(startInfo);
        if (installerHelper is null)
            throw new InvalidOperationException("The Wippix update installer could not be started.");
        installerHelper.Dispose();
        lock (_updateLock)
            _updateStatus = JsonSerializer.Serialize(new { state = "installing", progress = 100, message = "Closing Wippix and opening the installer" });
        return GetUpdateDownloadStatus();
    }

    public void ExitForUpdate() => Application.Exit();

    private async Task DownloadUpdateAsync(Uri uri, string expectedSha256, string version)
    {
        var directory = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "WippixSkin", "Updates");
        var safeVersion = Regex.Replace(version, "[^0-9.]", string.Empty);
        var destination = Path.Combine(directory, "Wippix-Desktop-Setup-" + safeVersion + ".exe");
        var temporary = destination + ".download";
        try
        {
            Directory.CreateDirectory(directory);

            // Reuse a saved installer only after verifying it against the current release manifest.
            if (File.Exists(destination))
            {
                string cachedHash;
                await using (var cached = File.OpenRead(destination))
                    cachedHash = Convert.ToHexString(await SHA256.HashDataAsync(cached)).ToLowerInvariant();

                if (CryptographicOperations.FixedTimeEquals(
                    Convert.FromHexString(cachedHash), Convert.FromHexString(expectedSha256)))
                {
                    lock (_updateLock)
                    {
                        _downloadedUpdatePath = destination;
                        _updateStatus = JsonSerializer.Serialize(new { state = "ready", progress = 100, message = "Reused saved verified installer", version });
                    }
                    return;
                }

                File.Delete(destination);
            }

            if (File.Exists(temporary)) File.Delete(temporary);
            using var client = new HttpClient(new HttpClientHandler { AllowAutoRedirect = true }) { Timeout = TimeSpan.FromMinutes(15) };
            client.DefaultRequestHeaders.UserAgent.ParseAdd("WippixDesktopUpdater/1.0");
            using var response = await client.GetAsync(uri, HttpCompletionOption.ResponseHeadersRead);
            response.EnsureSuccessStatusCode();
            var total = response.Content.Headers.ContentLength;
            if (total is > 1073741824) throw new InvalidOperationException("The update installer exceeds the 1 GB download limit.");

            await using (var input = await response.Content.ReadAsStreamAsync())
            await using (var output = new FileStream(temporary, FileMode.CreateNew, FileAccess.Write, FileShare.None, 81920, true))
            {
                var buffer = new byte[81920];
                long received = 0;
                int read;
                while ((read = await input.ReadAsync(buffer)) > 0)
                {
                    await output.WriteAsync(buffer.AsMemory(0, read));
                    received += read;
                    var progress = total is > 0 ? (int)Math.Clamp(received * 100 / total.Value, 0, 99) : 0;
                    lock (_updateLock)
                        _updateStatus = JsonSerializer.Serialize(new { state = "downloading", progress, message = "Downloading Wippix installer", version });
                }
                await output.FlushAsync();
            }

            string actualHash;
            await using (var stream = File.OpenRead(temporary))
                actualHash = Convert.ToHexString(await SHA256.HashDataAsync(stream)).ToLowerInvariant();
            if (!CryptographicOperations.FixedTimeEquals(Convert.FromHexString(actualHash), Convert.FromHexString(expectedSha256)))
                throw new InvalidDataException("The downloaded installer failed its SHA-256 integrity check.");

            if (File.Exists(destination)) File.Delete(destination);
            File.Move(temporary, destination);
            lock (_updateLock)
            {
                _downloadedUpdatePath = destination;
                _updateStatus = JsonSerializer.Serialize(new { state = "ready", progress = 100, message = "Update downloaded and verified", version });
            }
        }
        catch (Exception exception)
        {
            try { if (File.Exists(temporary)) File.Delete(temporary); } catch { }
            lock (_updateLock)
                _updateStatus = JsonSerializer.Serialize(new { state = "error", progress = 0, message = exception.Message, version });
        }
    }



    private static readonly HashSet<string> HiddenLauncherProcesses = new(StringComparer.OrdinalIgnoreCase)
    {
        "powershell", "pwsh", "cmd", "conhost", "wscript", "cscript", "mshta",
        "rundll32", "regsvr32", "dllhost", "explorer", "control", "mmc",
        "msiexec", "unins000", "uninstall", "setup", "updater", "update",
        "crashhandler", "elevate", "werfault", "taskhostw", "sihost"
    };

    private static bool IsHiddenLauncher(string name)
    {
        var value = (name ?? string.Empty).Trim();
        return HiddenLauncherProcesses.Contains(value) ||
            value.StartsWith("unins", StringComparison.OrdinalIgnoreCase) ||
            value.StartsWith("uninstall", StringComparison.OrdinalIgnoreCase) ||
            value.StartsWith("powershell", StringComparison.OrdinalIgnoreCase) ||
            value.StartsWith("windows powershell", StringComparison.OrdinalIgnoreCase);
    }

    private static bool IsWindowsSystemExecutable(string target)
    {
        var windows = Environment.GetFolderPath(Environment.SpecialFolder.Windows);
        if (string.IsNullOrWhiteSpace(windows)) return false;
        var full = Path.GetFullPath(target);
        var system = Path.Combine(windows, "System32") + Path.DirectorySeparatorChar;
        var sysWow = Path.Combine(windows, "SysWOW64") + Path.DirectorySeparatorChar;
        return full.StartsWith(system, StringComparison.OrdinalIgnoreCase) ||
            full.StartsWith(sysWow, StringComparison.OrdinalIgnoreCase);
    }

    [DllImport("user32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    private static extern uint PrivateExtractIcons(string fileName, int iconIndex, int iconWidth, int iconHeight, [Out] IntPtr[] icons, [Out] uint[] iconIds, uint iconCount, uint flags);

    [DllImport("user32.dll", SetLastError = true)]
    private static extern bool DestroyIcon(IntPtr icon);

    [DllImport("gdi32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool DeleteObject(IntPtr hObject);

    [DllImport("shell32.dll", CharSet = CharSet.Unicode, PreserveSig = true)]
    private static extern int SHCreateItemFromParsingName(
        string pszPath,
        IntPtr pbc,
        ref Guid riid,
        [MarshalAs(UnmanagedType.Interface)] out IShellItemImageFactory ppv);

    [StructLayout(LayoutKind.Sequential)]
    private struct NativeSize { public int Width; public int Height; }

    [ComImport]
    [Guid("BCC18B79-BA16-442F-80C4-8A59C30C463B")]
    [InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    private interface IShellItemImageFactory
    {
        [PreserveSig]
        int GetImage(NativeSize size, int flags, out IntPtr phbm);
    }

    private static readonly string IconCacheDir = Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
        "WippixSkin",
        "IconCache");

    private static string? SaveBitmapToIconCache(Bitmap source, string cacheKey)
    {
        try
        {
            Directory.CreateDirectory(IconCacheDir);
            var hash = Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(cacheKey.ToLowerInvariant())))[..20].ToLowerInvariant();
            var fileName = hash + ".png";
            var fullPath = Path.Combine(IconCacheDir, fileName);
            if (!File.Exists(fullPath))
            {
                using var resized = new Bitmap(64, 64);
                using (var g = Graphics.FromImage(resized))
                {
                    g.InterpolationMode = System.Drawing.Drawing2D.InterpolationMode.HighQualityBicubic;
                    g.SmoothingMode = System.Drawing.Drawing2D.SmoothingMode.HighQuality;
                    g.Clear(Color.Transparent);
                    g.DrawImage(source, 0, 0, 64, 64);
                }
                resized.Save(fullPath, ImageFormat.Png);
            }
            return "https://icons.wippix.local/" + fileName;
        }
        catch { return null; }
    }

    private static string? TryGetCachedIconUrl(string cacheKey)
    {
        try
        {
            var hash = Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(cacheKey.ToLowerInvariant())))[..20].ToLowerInvariant();
            var fileName = hash + ".png";
            var fullPath = Path.Combine(IconCacheDir, fileName);
            return File.Exists(fullPath) ? "https://icons.wippix.local/" + fileName : null;
        }
        catch { return null; }
    }

    private static string? ExtractShellItemIconUrl(string parsingPath, string cacheKey)
    {
        var cached = TryGetCachedIconUrl(cacheKey);
        if (cached is not null) return cached;
        try
        {
            var iid = new Guid("BCC18B79-BA16-442F-80C4-8A59C30C463B");
            if (SHCreateItemFromParsingName(parsingPath, IntPtr.Zero, ref iid, out var factory) != 0 || factory is null)
                return null;
            try
            {
                if (factory.GetImage(new NativeSize { Width = 64, Height = 64 }, 0x00000008 /* SIIGBF_BIGGERSIZEOK */, out var hbm) != 0 || hbm == IntPtr.Zero)
                    return null;
                try
                {
                    using var bmp = Image.FromHbitmap(hbm);
                    return SaveBitmapToIconCache(bmp, cacheKey);
                }
                finally { DeleteObject(hbm); }
            }
            finally { Marshal.ReleaseComObject(factory); }
        }
        catch { return null; }
    }

    private static string? ExtractIconDataUri(string path, int iconIndex = 0)
    {
        if (string.IsNullOrWhiteSpace(path) || !File.Exists(path)) return null;
        var cacheKey = path + "#" + iconIndex;
        var cached = TryGetCachedIconUrl(cacheKey);
        if (cached is not null) return cached;

        foreach (int size in new[] { 64, 48, 128, 32 })
        {
            IntPtr[] handles = { IntPtr.Zero };
            uint[] iconIds = { 0 };
            try
            {
                uint count = PrivateExtractIcons(path, iconIndex, size, size, handles, iconIds, 1, 0);
                if (count == 0 || handles[0] == IntPtr.Zero) continue;
                try
                {
                    using var icon = Icon.FromHandle(handles[0]);
                    using var bitmap = icon.ToBitmap();
                    if (bitmap.Width < 16 || bitmap.Height < 16) continue;
                    return SaveBitmapToIconCache(bitmap, cacheKey);
                }
                finally { DestroyIcon(handles[0]); }
            }
            catch { if (handles[0] != IntPtr.Zero) DestroyIcon(handles[0]); }
        }
        try
        {
            using var extracted = Icon.ExtractAssociatedIcon(path);
            if (extracted is null) return null;
            using var bitmap = extracted.ToBitmap();
            return SaveBitmapToIconCache(bitmap, cacheKey);
        }
        catch { return null; }
    }

    private static string? ExtractShortcutIcon(string? iconLocation, string target)
    {
        try
        {
            var location = Environment.ExpandEnvironmentVariables((iconLocation ?? string.Empty).Trim().Trim('"'));
            int index = 0;
            int comma = location.LastIndexOf(',');
            if (comma > 0 && int.TryParse(location[(comma + 1)..].Trim(), out int parsedIndex))
            {
                index = parsedIndex;
                location = location[..comma].Trim().Trim('"');
            }
            if (!string.IsNullOrWhiteSpace(location) && File.Exists(location))
            {
                var shortcutIcon = ExtractIconDataUri(location, index);
                if (!string.IsNullOrWhiteSpace(shortcutIcon)) return shortcutIcon;
            }
        }
        catch { }
        return ExtractIconDataUri(target);
    }

    public string GetInstalledAppsJson()
    {
        QueueInstalledAppsRefresh();
        lock (_installedAppsCacheLock)
            return _installedAppsJsonCache;
    }

    public string GetInstalledAppsStateJson()
    {
        QueueInstalledAppsRefresh();
        lock (_installedAppsCacheLock)
            return $"{{\"ready\":{(_installedAppsReady ? "true" : "false")},\"apps\":{_installedAppsJsonCache}}}";
    }

    public void QueueInstalledAppsRefresh(bool force = false)
    {
        lock (_installedAppsCacheLock)
        {
            if (_installedAppsRefreshInProgress || (_installedAppsReady && !force))
                return;
            _installedAppsRefreshInProgress = true;
        }

        // WScript.Shell COM shortcut resolution requires an STA thread.
        var worker = new Thread(() =>
        {
            try
            {
                var json = BuildInstalledAppsJson();
                lock (_installedAppsCacheLock)
                {
                    _installedAppsJsonCache = json;
                    _installedAppsReady = true;
                }
            }
            catch
            {
                lock (_installedAppsCacheLock)
                    _installedAppsReady = true;
            }
            finally
            {
                lock (_installedAppsCacheLock)
                    _installedAppsRefreshInProgress = false;
            }
        })
        {
            IsBackground = true,
            Name = "WippixInstalledAppsScan"
        };
        worker.SetApartmentState(ApartmentState.STA);
        worker.Start();
    }

    private string BuildInstalledAppsJson()
    {
        var programFolders = new[]
        {
            Environment.GetFolderPath(Environment.SpecialFolder.CommonPrograms),
            Environment.GetFolderPath(Environment.SpecialFolder.Programs)
        }.Where(Directory.Exists).Distinct(StringComparer.OrdinalIgnoreCase).ToArray();
        var taskbarFolder = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData),
            "Microsoft", "Internet Explorer", "Quick Launch", "User Pinned", "TaskBar");
        var shellType = Type.GetTypeFromProgID("WScript.Shell");
        if (shellType is null) return "[]";
        dynamic shell = Activator.CreateInstance(shellType)!;
        var entries = new Dictionary<string, (string Name, string? Icon, bool TaskbarPinned)>(StringComparer.OrdinalIgnoreCase);
        var identityToId = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
        var launchTargets = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
        var processNames = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);

        void AddShortcut(string shortcut, bool taskbarPinned)
        {
            try
            {
                dynamic link = shell.CreateShortcut(shortcut);
                string target = Convert.ToString(link.TargetPath) ?? string.Empty;
                if (string.IsNullOrWhiteSpace(target) || !Path.IsPathRooted(target)) return;
                target = Path.GetFullPath(target);
                if (!File.Exists(target) || !Path.GetExtension(target).Equals(".exe", StringComparison.OrdinalIgnoreCase)) return;
                string processName = Path.GetFileNameWithoutExtension(target);
                if (IsHiddenLauncher(processName) || IsWindowsSystemExecutable(target)) return;

                string name = Path.GetFileNameWithoutExtension(shortcut).Trim();
                if (string.IsNullOrWhiteSpace(name) ||
                    name.StartsWith("Uninstall", StringComparison.OrdinalIgnoreCase) ||
                    name.StartsWith("Update", StringComparison.OrdinalIgnoreCase) ||
                    name.StartsWith("Setup", StringComparison.OrdinalIgnoreCase) ||
                    name.Contains("Readme", StringComparison.OrdinalIgnoreCase) ||
                    name.Contains("Documentation", StringComparison.OrdinalIgnoreCase) ||
                    name.Contains("Manual", StringComparison.OrdinalIgnoreCase) ||
                    name.Contains("Website", StringComparison.OrdinalIgnoreCase) ||
                    name.Contains("License", StringComparison.OrdinalIgnoreCase) ||
                    IsHiddenLauncher(name)) return;

                // Collapse shortcuts to the same executable, even when their arguments differ.
                string identity = target.ToLowerInvariant();
                if (identityToId.TryGetValue(identity, out string? existingId))
                {
                    if (taskbarPinned)
                    {
                        var existing = entries[existingId];
                        entries[existingId] = (name, existing.Icon, true);
                    }
                    return;
                }

                string id = Convert.ToHexString(SHA256.HashData(System.Text.Encoding.UTF8.GetBytes(identity)))[..20].ToLowerInvariant();
                string? icon = ExtractShortcutIcon(Convert.ToString(link.IconLocation), target);

                identityToId[identity] = id;
                entries[id] = (name, icon, taskbarPinned);
                launchTargets[id] = shortcut;
                processNames[id] = processName;
            }
            catch { }
        }

        foreach (var folder in programFolders)
        {
            try
            {
                foreach (var shortcut in Directory.EnumerateFiles(folder, "*.lnk", SearchOption.AllDirectories))
                    AddShortcut(shortcut, false);
            }
            catch { }
        }

        // Import only the user's real taskbar pins; never change the Windows pins.
        if (Directory.Exists(taskbarFolder))
        {
            try
            {
                foreach (var shortcut in Directory.EnumerateFiles(taskbarFolder, "*.lnk", SearchOption.TopDirectoryOnly))
                    AddShortcut(shortcut, true);
            }
            catch { }
        }

        // Store apps are included only when they are user-facing and not already represented by a shortcut.
        try
        {
            using var process = new Process
            {
                StartInfo = new ProcessStartInfo
                {
                    FileName = "powershell.exe",
                    Arguments = "-NoProfile -NonInteractive -Command \"Get-StartApps | Select-Object Name, AppID | ConvertTo-Json -Compress\"",
                    UseShellExecute = false,
                    CreateNoWindow = true,
                    RedirectStandardOutput = true,
                    RedirectStandardError = false
                }
            };
            process.Start();
            var outputTask = process.StandardOutput.ReadToEndAsync();
            if (process.WaitForExit(12000) && process.ExitCode == 0)
            {
                string output = outputTask.GetAwaiter().GetResult();
                if (!string.IsNullOrWhiteSpace(output))
                {
                    using var document = JsonDocument.Parse(output);
                    var appItems = document.RootElement.ValueKind == JsonValueKind.Array
                        ? document.RootElement.EnumerateArray().ToArray()
                        : new[] { document.RootElement };
                    foreach (var item in appItems)
                    {
                        if (item.ValueKind != JsonValueKind.Object) continue;
                        string name = item.TryGetProperty("Name", out var nameValue) ? nameValue.GetString() ?? string.Empty : string.Empty;
                        string appId = item.TryGetProperty("AppID", out var idValue) ? idValue.GetString() ?? string.Empty : string.Empty;
                        if (string.IsNullOrWhiteSpace(name) || string.IsNullOrWhiteSpace(appId) ||
                            IsHiddenLauncher(name) ||
                            name.Contains("uninstall", StringComparison.OrdinalIgnoreCase) ||
                            name.Contains("setup", StringComparison.OrdinalIgnoreCase) ||
                            name.Contains("update", StringComparison.OrdinalIgnoreCase)) continue;
                        if (entries.Values.Any(value => value.Name.Equals(name, StringComparison.OrdinalIgnoreCase))) continue;

                        string id = "uwp-" + Convert.ToHexString(SHA256.HashData(System.Text.Encoding.UTF8.GetBytes(appId.ToLowerInvariant())))[..20].ToLowerInvariant();
                        string? uwpIcon = ExtractShellItemIconUrl("shell:AppsFolder\\" + appId, "uwp:" + appId);
                        entries[id] = (name, uwpIcon, false);
                        launchTargets[id] = "uwp:" + appId;
                    }
                }
            }
            else if (!process.HasExited) process.Kill(true);
        }
        catch { }

        // A single visible app entry per display name; prefer a taskbar-pinned shortcut.
        var selected = entries.OrderByDescending(pair => pair.Value.TaskbarPinned)
            .ThenBy(pair => pair.Value.Name, StringComparer.CurrentCultureIgnoreCase)
            .GroupBy(pair => pair.Value.Name.Trim(), StringComparer.OrdinalIgnoreCase)
            .Select(group => group.First())
            .ToArray();

        lock (_appCatalogLock)
        {
            _installedAppShortcuts.Clear();
            _installedAppProcessNames.Clear();
            _installedAppNames.Clear();
            foreach (var pair in selected)
            {
                if (launchTargets.TryGetValue(pair.Key, out var target)) _installedAppShortcuts[pair.Key] = target;
                if (processNames.TryGetValue(pair.Key, out var processName)) _installedAppProcessNames[pair.Key] = processName;
                _installedAppNames[pair.Key] = pair.Value.Name;
            }
            foreach (var dyn in _dynamicRunningApps.Values.ToArray())
            {
                if (_installedAppProcessNames.Values.Any(p => p.Equals(dyn.ProcessName, StringComparison.OrdinalIgnoreCase)))
                {
                    _dynamicRunningApps.Remove(dyn.Id);
                    continue;
                }
                _installedAppShortcuts[dyn.Id] = dyn.ExecutablePath;
                _installedAppProcessNames[dyn.Id] = dyn.ProcessName;
                _installedAppNames[dyn.Id] = dyn.Name;
            }
        }

        // The dock's running-app state is refreshed in the background after the
        // catalogue is ready, so the first poll does not enumerate windows on the UI thread.
        QueueRunningAppsRefresh(force: true);
        return JsonSerializer.Serialize(selected.Select(item => new
        {
            id = item.Key,
            name = item.Value.Name,
            icon = item.Value.Icon,
            taskbarPinned = item.Value.TaskbarPinned
        }));
    }

    private delegate bool EnumWindowsCallback(IntPtr window, IntPtr lParam);
    private const uint GwOwner = 4;
    private const int GwlExStyle = -20;
    private const long WsExToolWindow = 0x00000080L;
    private const int DwmwaCloaked = 14;
    private const int SwMinimize = 6;
    private const int SwRestore = 9;
    private const uint ProcessQueryLimitedInformation = 0x1000;

    [DllImport("kernel32.dll", SetLastError = true)]
    private static extern IntPtr OpenProcess(uint desiredAccess, bool inheritHandle, uint processId);
    [DllImport("kernel32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool CloseHandle(IntPtr handle);
    [DllImport("kernel32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool QueryFullProcessImageName(IntPtr process, uint flags, StringBuilder exeName, ref int size);
    [DllImport("user32.dll", EntryPoint = "GetWindowLongPtrW")]
    private static extern IntPtr GetWindowLongPtr64(IntPtr hwnd, int index);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    private static extern int GetClassName(IntPtr window, StringBuilder className, int maxCount);
    [DllImport("dwmapi.dll", PreserveSig = true)]
    private static extern int DwmGetWindowAttribute(IntPtr window, int attribute, out int value, int valueSize);

    [DllImport("user32.dll")]
    private static extern bool EnumWindows(EnumWindowsCallback callback, IntPtr lParam);
    [DllImport("user32.dll")]
    private static extern bool EnumChildWindows(IntPtr hWndParent, EnumWindowsCallback callback, IntPtr lParam);
    [DllImport("user32.dll")]
    private static extern bool IsWindowVisible(IntPtr window);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    private static extern int GetWindowTextLength(IntPtr window);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    private static extern int GetWindowText(IntPtr window, StringBuilder text, int maxCount);
    [DllImport("user32.dll")]
    private static extern IntPtr GetWindow(IntPtr window, uint command);
    [DllImport("user32.dll")]
    private static extern uint GetWindowThreadProcessId(IntPtr window, out uint processId);
    [DllImport("user32.dll")]
    private static extern bool IsIconic(IntPtr window);
    [DllImport("user32.dll")]
    private static extern bool ShowWindowAsync(IntPtr window, int command);
    [DllImport("user32.dll")]
    private static extern bool SetForegroundWindow(IntPtr window);

    private static string ReadWindowTitle(IntPtr window)
    {
        int length = GetWindowTextLength(window);
        if (length <= 0) return string.Empty;
        var title = new StringBuilder(Math.Min(length + 1, 2048));
        GetWindowText(window, title, title.Capacity);
        return title.ToString().Trim();
    }

    private static bool WindowTitleMatchesApp(string title, string appName)
    {
        if (string.IsNullOrWhiteSpace(title) || string.IsNullOrWhiteSpace(appName)) return false;
        return title.Equals(appName, StringComparison.OrdinalIgnoreCase) ||
            title.StartsWith(appName + " - ", StringComparison.OrdinalIgnoreCase) ||
            title.EndsWith(" - " + appName, StringComparison.OrdinalIgnoreCase);
    }

    private static string? ResolveCurrentWindowsWallpaperPath()
    {
        try
        {
            using var key = Registry.CurrentUser.OpenSubKey(@"Control Panel\Desktop");
            var path = Convert.ToString(key?.GetValue("WallPaper"))?.Trim();
            if (!string.IsNullOrWhiteSpace(path) && File.Exists(path))
                return path;
        }
        catch { }

        var transcoded = Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData),
            "Microsoft", "Windows", "Themes", "TranscodedWallpaper");
        return File.Exists(transcoded) ? transcoded : null;
    }

    public string GetCurrentWindowsWallpaperDataUri()
    {
        try
        {
            var path = ResolveCurrentWindowsWallpaperPath();
            if (string.IsNullOrWhiteSpace(path))
                return string.Empty;

            using var source = Image.FromFile(path);
            var scale = Math.Min(1.0, Math.Min(1920.0 / source.Width, 1200.0 / source.Height));
            var targetW = Math.Max(1, (int)Math.Round(source.Width * scale));
            var targetH = Math.Max(1, (int)Math.Round(source.Height * scale));

            using var resized = new Bitmap(targetW, targetH);
            using (var g = Graphics.FromImage(resized))
            {
                g.InterpolationMode = System.Drawing.Drawing2D.InterpolationMode.HighQualityBicubic;
                g.DrawImage(source, 0, 0, targetW, targetH);
            }

            using var stream = new MemoryStream();
            resized.Save(stream, ImageFormat.Jpeg);
            return "data:image/jpeg;base64," + Convert.ToBase64String(stream.ToArray());
        }
        catch
        {
            return string.Empty;
        }
    }

    public string GetWindowsEnvironmentProfileJson()
    {
        var userName = Environment.UserName;
        try
        {
            using var identity = System.Security.Principal.WindowsIdentity.GetCurrent();
            var full = identity?.Name;
            if (!string.IsNullOrWhiteSpace(full))
            {
                var slash = full.LastIndexOf('\\');
                userName = slash >= 0 ? full[(slash + 1)..] : full;
            }
        }
        catch { }

        var theme = "dark";
        try
        {
            using var key = Registry.CurrentUser.OpenSubKey(@"Software\Microsoft\Windows\CurrentVersion\Themes\Personalize");
            if (key?.GetValue("AppsUseLightTheme") is int light && light == 1)
                theme = "light";
        }
        catch { }

        var displayVersion = string.Empty;
        try
        {
            using var verKey = Registry.LocalMachine.OpenSubKey(@"SOFTWARE\Microsoft\Windows NT\CurrentVersion");
            displayVersion = Convert.ToString(verKey?.GetValue("DisplayVersion")) ?? string.Empty;
        }
        catch { }

        var build = Environment.OSVersion.Version.Build;
        var osName = build >= 22000 ? "Windows 11" : "Windows 10";
        var hasBattery = SystemInformation.PowerStatus.BatteryChargeStatus != BatteryChargeStatus.NoSystemBattery;
        var bounds = MonitorController.GetPrimaryMonitorBounds();
        var openWindows = EnumerateUserOpenWindows(includeMinimized: true);
        var openAppNames = openWindows
            .Select(w => w.ProcessName)
            .Distinct(StringComparer.OrdinalIgnoreCase)
            .Take(12)
            .ToArray();

        return JsonSerializer.Serialize(new
        {
            userName,
            osName,
            osBuild = build,
            displayVersion,
            theme,
            hasBattery,
            screenWidth = bounds.Width,
            screenHeight = bounds.Height,
            openAppsCount = openAppNames.Length,
            openAppNames,
            hasWindowsWallpaper = ResolveCurrentWindowsWallpaperPath() is not null
        });
    }

    public int MinimizeOpenWindows()
    {
        var minimized = 0;
        foreach (var win in EnumerateUserOpenWindows(includeMinimized: false))
        {
            if (ShowWindowAsync(win.Handle, SwMinimize))
                minimized++;
        }
        return minimized;
    }

    public string GetDockSnapshotJson()
    {
        QueueInstalledAppsRefresh();
        QueueRunningAppsRefresh();

        string appsJson;
        bool ready;
        lock (_installedAppsCacheLock)
        {
            appsJson = _installedAppsJsonCache;
            ready = _installedAppsReady;
        }

        string dynamicJson;
        lock (_appCatalogLock)
        {
            dynamicJson = JsonSerializer.Serialize(_dynamicRunningApps.Values.Select(d => new
            {
                id = d.Id,
                name = d.Name,
                icon = d.Icon,
                taskbarPinned = false,
                dynamicRunning = true
            }));
        }

        string runningJson;
        lock (_runningAppsCacheLock)
            runningJson = _runningAppsJsonCache;

        return $"{{\"ready\":{(ready ? "true" : "false")},\"apps\":{appsJson},\"dynamicApps\":{dynamicJson},\"runningIds\":{runningJson}}}";
    }

    private static string? TryGetProcessExecutablePath(uint processId)
    {
        var handle = OpenProcess(ProcessQueryLimitedInformation, false, processId);
        if (handle == IntPtr.Zero)
            return null;
        try
        {
            var sb = new StringBuilder(1024);
            var size = sb.Capacity;
            return QueryFullProcessImageName(handle, 0, sb, ref size) ? sb.ToString() : null;
        }
        finally
        {
            CloseHandle(handle);
        }
    }

    private static bool IsRealUserAppWindow(IntPtr window, bool includeMinimized)
    {
        if (!IsWindowVisible(window) || GetWindow(window, GwOwner) != IntPtr.Zero)
            return false;
        if (!includeMinimized && IsIconic(window))
            return false;

        // Exclude floating toolbars / overlays and DWM-cloaked suspended UWP windows.
        if ((GetWindowLongPtr64(window, GwlExStyle).ToInt64() & WsExToolWindow) != 0)
            return false;
        if (DwmGetWindowAttribute(window, DwmwaCloaked, out var cloaked, sizeof(int)) == 0 && cloaked != 0)
            return false;

        var clsBuilder = new StringBuilder(128);
        if (GetClassName(window, clsBuilder, clsBuilder.Capacity) > 0)
        {
            var cls = clsBuilder.ToString();
            if (cls is "Progman" or "WorkerW" or "Shell_TrayWnd" or "Shell_SecondaryTrayWnd"
                or "Windows.UI.Core.CoreWindow" or "Xaml_WindowedPopupClass"
                or "ForegroundStaging" or "MultitaskingViewFrame")
                return false;
        }

        return true;
    }

    public string GetRunningAppsDeltaJson()
    {
        QueueRunningAppsRefresh();

        string dynamicJson;
        lock (_appCatalogLock)
        {
            dynamicJson = JsonSerializer.Serialize(_dynamicRunningApps.Values.Select(d => new
            {
                id = d.Id,
                name = d.Name,
                icon = d.Icon,
                taskbarPinned = false,
                dynamicRunning = true
            }));
        }

        string runningJson;
        lock (_runningAppsCacheLock)
            runningJson = _runningAppsJsonCache;

        return $"{{\"dynamicApps\":{dynamicJson},\"runningIds\":{runningJson}}}";
    }

    public string GetLiveAudioBrightnessJson()
    {
        var volume = CoreAudioHelper.TryGetMasterVolume(out var vol, out var muted) ? vol : (int?)null;
        int? brightness;
        bool brightnessSupported;
        lock (_brightnessLock)
        {
            brightness = _brightnessPercent;
            brightnessSupported = _brightnessSupported;
        }
        return JsonSerializer.Serialize(new
        {
            masterVolumePercent = volume,
            masterMuted = muted,
            brightnessPercent = brightness,
            brightnessSupported
        });
    }

    public string GetBackgroundAppsJson()
    {
        QueueBackgroundAppsRefresh();
        lock (_backgroundAppsLock)
            return _backgroundAppsJsonCache;
    }

    public void RefreshBackgroundApps() => QueueBackgroundAppsRefresh(force: true);

    public bool EndBackgroundProcess(int pid)
    {
        if (pid <= 4 || pid == Environment.ProcessId)
            return false;
        try
        {
            using var proc = Process.GetProcessById(pid);
            if (IsHiddenLauncher(proc.ProcessName))
                return false;
            proc.Kill();
            QueueBackgroundAppsRefresh(force: true);
            return true;
        }
        catch { return false; }
    }

    private void QueueBackgroundAppsRefresh(bool force = false)
    {
        lock (_backgroundAppsLock)
        {
            if (_backgroundAppsRefreshInProgress)
                return;
            if (!force && DateTime.UtcNow - _backgroundAppsUpdatedUtc < TimeSpan.FromSeconds(5))
                return;
            _backgroundAppsRefreshInProgress = true;
        }

        _ = Task.Run(() =>
        {
            try
            {
                var currentSession = Process.GetCurrentProcess().SessionId;
                var currentPid = Environment.ProcessId;
                var visiblePids = new HashSet<uint>(EnumerateUserOpenWindows(includeMinimized: true).Select(w => w.ProcessId));
                var byExe = new Dictionary<string, (int Pid, string Name, string? Icon, double MemoryMb)>(StringComparer.OrdinalIgnoreCase);

                foreach (var proc in Process.GetProcesses())
                {
                    using (proc)
                    {
                        try
                        {
                            if (proc.SessionId != currentSession || proc.Id == currentPid || visiblePids.Contains((uint)proc.Id))
                                continue;
                            if (IsHiddenLauncher(proc.ProcessName) ||
                                proc.ProcessName.Equals("WippixDesktopHost", StringComparison.OrdinalIgnoreCase) ||
                                proc.ProcessName.Equals("msedgewebview2", StringComparison.OrdinalIgnoreCase) ||
                                proc.ProcessName.Equals("svchost", StringComparison.OrdinalIgnoreCase))
                                continue;

                            var exePath = TryGetProcessExecutablePath((uint)proc.Id);
                            if (string.IsNullOrWhiteSpace(exePath) || !File.Exists(exePath) || IsWindowsSystemExecutable(exePath))
                                continue;

                            var memMb = Math.Round(proc.WorkingSet64 / 1024d / 1024d, 1);
                            if (byExe.TryGetValue(exePath, out var existing))
                            {
                                byExe[exePath] = (existing.Pid, existing.Name, existing.Icon, Math.Round(existing.MemoryMb + memMb, 1));
                                continue;
                            }

                            var name = proc.ProcessName;
                            try
                            {
                                var desc = FileVersionInfo.GetVersionInfo(exePath).FileDescription;
                                if (!string.IsNullOrWhiteSpace(desc)) name = desc.Trim();
                            }
                            catch { }
                            var icon = ExtractIconDataUri(exePath);
                            byExe[exePath] = (proc.Id, name, icon, memMb);
                        }
                        catch { }
                    }
                }

                var list = byExe.Values
                    .OrderByDescending(item => item.MemoryMb)
                    .Take(32)
                    .Select(item => new { pid = item.Pid, name = item.Name, icon = item.Icon, memoryMb = item.MemoryMb })
                    .ToArray();

                lock (_backgroundAppsLock)
                {
                    _backgroundAppsJsonCache = JsonSerializer.Serialize(list);
                    _backgroundAppsUpdatedUtc = DateTime.UtcNow;
                }
            }
            catch { }
            finally
            {
                lock (_backgroundAppsLock)
                    _backgroundAppsRefreshInProgress = false;
            }
        });
    }

    private static uint ResolveEffectiveWindowProcessId(IntPtr window, uint topPid)
    {
        var clsBuilder = new StringBuilder(64);
        if (GetClassName(window, clsBuilder, clsBuilder.Capacity) > 0 &&
            clsBuilder.ToString().Equals("ApplicationFrameWindow", StringComparison.Ordinal))
        {
            uint childPid = 0;
            EnumChildWindows(window, (child, _) =>
            {
                GetWindowThreadProcessId(child, out uint pid);
                if (pid != 0 && pid != topPid)
                {
                    childPid = pid;
                    return false;
                }
                return true;
            }, IntPtr.Zero);
            if (childPid != 0)
                return childPid;
        }
        return topPid;
    }

    private List<(IntPtr Handle, uint ProcessId, string ProcessName, string Title)> EnumerateUserOpenWindows(bool includeMinimized)
    {
        var currentPid = (uint)Environment.ProcessId;
        var results = new List<(IntPtr Handle, uint ProcessId, string ProcessName, string Title)>();

        EnumWindows((window, _) =>
        {
            if (!IsRealUserAppWindow(window, includeMinimized))
                return true;

            var title = ReadWindowTitle(window);
            if (string.IsNullOrWhiteSpace(title))
                return true;

            GetWindowThreadProcessId(window, out uint topPid);
            if (topPid == 0 || topPid == currentPid)
                return true;

            var processId = ResolveEffectiveWindowProcessId(window, topPid);
            if (processId == 0 || processId == currentPid)
                return true;

            try
            {
                using var process = Process.GetProcessById((int)processId);
                var procName = process.ProcessName;
                if (IsHiddenLauncher(procName) ||
                    procName.Equals("WippixDesktopHost", StringComparison.OrdinalIgnoreCase) ||
                    procName.Equals("TextInputHost", StringComparison.OrdinalIgnoreCase) ||
                    procName.Equals("SearchHost", StringComparison.OrdinalIgnoreCase) ||
                    procName.Equals("StartMenuExperienceHost", StringComparison.OrdinalIgnoreCase) ||
                    procName.Equals("ShellExperienceHost", StringComparison.OrdinalIgnoreCase) ||
                    procName.Equals("LockApp", StringComparison.OrdinalIgnoreCase) ||
                    procName.Equals("ApplicationFrameHost", StringComparison.OrdinalIgnoreCase))
                    return true;

                results.Add((window, processId, procName, title));
            }
            catch { }
            return true;
        }, IntPtr.Zero);

        return results;
    }

    public string GetRunningAppsJson()
    {
        QueueRunningAppsRefresh();
        lock (_runningAppsCacheLock)
            return _runningAppsJsonCache;
    }

    private void QueueRunningAppsRefresh(bool force = false)
    {
        lock (_runningAppsCacheLock)
        {
            if (_runningAppsRefreshInProgress)
                return;
            if (!force && DateTime.UtcNow - _runningAppsCacheUpdatedUtc < TimeSpan.FromSeconds(2))
                return;
            _runningAppsRefreshInProgress = true;
        }

        _ = Task.Run(() =>
        {
            try
            {
                var snapshot = BuildRunningAppsJson();
                lock (_runningAppsCacheLock)
                {
                    _runningAppsJsonCache = snapshot;
                    _runningAppsCacheUpdatedUtc = DateTime.UtcNow;
                }
            }
            catch
            {
                // Keep the last good snapshot if Windows temporarily rejects enumeration.
            }
            finally
            {
                lock (_runningAppsCacheLock)
                    _runningAppsRefreshInProgress = false;
            }
        });
    }

    private string BuildRunningAppsJson()
    {
        var visibleWindows = EnumerateUserOpenWindows(includeMinimized: true);
        var runningIds = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        var unmatched = new List<(uint ProcessId, string ProcessName, string Title)>();

        lock (_appCatalogLock)
        {
            foreach (var win in visibleWindows)
            {
                var matched = false;
                foreach (var pair in _installedAppProcessNames)
                {
                    if (win.ProcessName.Equals(pair.Value, StringComparison.OrdinalIgnoreCase))
                    {
                        runningIds.Add(pair.Key);
                        matched = true;
                    }
                }
                if (!matched)
                {
                    foreach (var pair in _installedAppNames)
                    {
                        if (WindowTitleMatchesApp(win.Title, pair.Value))
                        {
                            runningIds.Add(pair.Key);
                            matched = true;
                        }
                    }
                }
                if (!matched)
                    unmatched.Add((win.ProcessId, win.ProcessName, win.Title));
            }
        }

        foreach (var item in unmatched)
        {
            var exePath = TryGetProcessExecutablePath(item.ProcessId);
            if (string.IsNullOrWhiteSpace(exePath) || !File.Exists(exePath) || IsWindowsSystemExecutable(exePath))
                continue;

            var identity = exePath.ToLowerInvariant();
            var id = "run-" + Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(identity)))[..20].ToLowerInvariant();
            runningIds.Add(id);

            bool alreadyTracked;
            lock (_appCatalogLock)
                alreadyTracked = _dynamicRunningApps.ContainsKey(id);

            if (!alreadyTracked)
            {
                string displayName = item.ProcessName;
                try
                {
                    var desc = FileVersionInfo.GetVersionInfo(exePath).FileDescription;
                    if (!string.IsNullOrWhiteSpace(desc))
                        displayName = desc.Trim();
                }
                catch { }
                var icon = ExtractIconDataUri(exePath);

                lock (_appCatalogLock)
                {
                    _dynamicRunningApps[id] = (id, displayName, icon, item.ProcessName, exePath);
                    _installedAppShortcuts[id] = exePath;
                    _installedAppProcessNames[id] = item.ProcessName;
                    _installedAppNames[id] = displayName;
                }
            }
        }

        return JsonSerializer.Serialize(runningIds);
    }

    public bool ActivateInstalledApp(string appId)
    {
        string processName = string.Empty;
        string appName = string.Empty;
        lock (_appCatalogLock)
        {
            if (!_installedAppShortcuts.ContainsKey(appId ?? string.Empty))
                throw new ArgumentException("This application is not in the current Windows app catalogue.", nameof(appId));
            _installedAppProcessNames.TryGetValue(appId, out processName!);
            _installedAppNames.TryGetValue(appId, out appName!);
        }

        var visibleWindows = EnumerateUserOpenWindows(includeMinimized: true);
        var matches = visibleWindows.Where(w =>
            (!string.IsNullOrWhiteSpace(processName) && w.ProcessName.Equals(processName, StringComparison.OrdinalIgnoreCase)) ||
            WindowTitleMatchesApp(w.Title, appName)).ToList();

        var targetWindow = matches.OrderByDescending(match =>
            string.Equals(match.Title, appName, StringComparison.OrdinalIgnoreCase)).FirstOrDefault();
        if (targetWindow.Handle != IntPtr.Zero)
        {
            if (IsIconic(targetWindow.Handle))
                ShowWindowAsync(targetWindow.Handle, SwRestore);
            SetForegroundWindow(targetWindow.Handle);
            return true;
        }

        return false;
    }

    public bool LaunchInstalledApp(string appId)
    {
        string target;
        lock (_appCatalogLock)
        {
            if (!_installedAppShortcuts.TryGetValue(appId ?? string.Empty, out target!))
                throw new ArgumentException("This application is not in the current Windows app catalogue.", nameof(appId));
        }

        try
        {
            if (target.StartsWith("uwp:", StringComparison.Ordinal))
            {
                var appUserModelId = target[4..];
                if (string.IsNullOrWhiteSpace(appUserModelId))
                    throw new InvalidOperationException("The Windows app identifier is empty.");
                Process.Start(new ProcessStartInfo("explorer.exe", "shell:AppsFolder\\" + appUserModelId) { UseShellExecute = true });
                return true;
            }

            if (!File.Exists(target))
                throw new FileNotFoundException("The Windows app shortcut is no longer available.", target);
            Process.Start(new ProcessStartInfo(target) { UseShellExecute = true });
            return true;
        }
        catch (Exception exception)
        {
            throw new InvalidOperationException("Windows could not open this app. Wippix will remain running.", exception);
        }
    }

    public string GetFileSystemRootsJson()
    {
        var roots = new List<object>();
        var knownPaths = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        foreach (var drive in DriveInfo.GetDrives())
        {
            try
            {
                if (!drive.IsReady) continue;
                roots.Add(new { name = drive.Name.TrimEnd('\\'), path = drive.RootDirectory.FullName, kind = "drive", detail = drive.DriveType.ToString() });
            }
            catch { }
        }
        AddKnownFolder(roots, knownPaths, Environment.SpecialFolder.Desktop, "Desktop");
        AddKnownFolder(roots, knownPaths, Environment.SpecialFolder.MyDocuments, "Documents");
        AddKnownFolder(roots, knownPaths, Environment.SpecialFolder.MyPictures, "Pictures");
        AddKnownFolder(roots, knownPaths, Environment.SpecialFolder.MyMusic, "Music");
        AddKnownFolder(roots, knownPaths, Environment.SpecialFolder.MyVideos, "Videos");
        AddKnownFolderPath(roots, knownPaths, Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.UserProfile), "Downloads"), "Downloads");
        return JsonSerializer.Serialize(roots);
    }

    private static void AddKnownFolder(List<object> roots, HashSet<string> knownPaths, Environment.SpecialFolder folder, string name)
    {
        var path = Environment.GetFolderPath(folder);
        if (!string.IsNullOrWhiteSpace(path) && Directory.Exists(path) && knownPaths.Add(path))
            roots.Add(new { name, path, kind = "folder", detail = "User folder" });
    }

    private static void AddKnownFolderPath(List<object> roots, HashSet<string> knownPaths, string path, string name)
    {
        if (!string.IsNullOrWhiteSpace(path) && Directory.Exists(path) && knownPaths.Add(path))
            roots.Add(new { name, path, kind = "folder", detail = "User folder" });
    }

    public string BrowseDirectoryJson(string path)
    {
        var fullPath = Path.GetFullPath(path ?? string.Empty);
        if (!Directory.Exists(fullPath)) throw new DirectoryNotFoundException("This folder is unavailable.");
        var entries = new List<(int Sort, string Name, object Payload)>();
        foreach (var directory in Directory.EnumerateDirectories(fullPath).Take(500))
        {
            try
            {
                var info = new DirectoryInfo(directory);
                if ((info.Attributes & FileAttributes.Hidden) != 0) continue;
                entries.Add((0, info.Name, new { name = info.Name, path = info.FullName, kind = "folder", size = (long?)null, modified = info.LastWriteTime }));
            }
            catch { }
        }
        foreach (var file in Directory.EnumerateFiles(fullPath).Take(1000))
        {
            try
            {
                var info = new FileInfo(file);
                if ((info.Attributes & FileAttributes.Hidden) != 0) continue;
                entries.Add((1, info.Name, new { name = info.Name, path = info.FullName, kind = "file", size = info.Length, modified = info.LastWriteTime }));
            }
            catch { }
        }
        return JsonSerializer.Serialize(new { path = fullPath, parent = Directory.GetParent(fullPath)?.FullName, items = entries.OrderBy(item => item.Sort).ThenBy(item => item.Name, StringComparer.CurrentCultureIgnoreCase).Select(item => item.Payload) });
    }

    public void OpenFileSystemItem(string path)
    {
        var fullPath = Path.GetFullPath(path ?? string.Empty);
        if (!File.Exists(fullPath) && !Directory.Exists(fullPath)) throw new FileNotFoundException("This item is no longer available.", fullPath);
        Process.Start(new ProcessStartInfo(fullPath) { UseShellExecute = true });
    }

    public void CreateFileSystemFolder(string parentPath, string name)
    {
        var parent = Path.GetFullPath(parentPath ?? string.Empty);
        var clean = ValidateFileName(name);
        Directory.CreateDirectory(Path.Combine(parent, clean));
    }

    public void CreateFileSystemTextFile(string parentPath, string name)
    {
        var parent = Path.GetFullPath(parentPath ?? string.Empty);
        var clean = ValidateFileName(name);
        if (!clean.Contains('.')) clean += ".txt";
        using var stream = new FileStream(Path.Combine(parent, clean), FileMode.CreateNew, FileAccess.Write, FileShare.None);
    }

    public void RenameFileSystemItem(string path, string newName)
    {
        var fullPath = Path.GetFullPath(path ?? string.Empty);
        var clean = ValidateFileName(newName);
        var parent = Path.GetDirectoryName(fullPath) ?? throw new InvalidOperationException("This item cannot be renamed.");
        var destination = Path.Combine(parent, clean);
        if (Directory.Exists(fullPath)) Directory.Move(fullPath, destination);
        else if (File.Exists(fullPath)) File.Move(fullPath, destination);
        else throw new FileNotFoundException("This item no longer exists.", fullPath);
    }

    public void DeleteFileSystemItem(string path)
    {
        var fullPath = Path.GetFullPath(path ?? string.Empty);
        var root = Path.GetPathRoot(fullPath);
        if (string.Equals(fullPath.TrimEnd('\\'), root?.TrimEnd('\\'), StringComparison.OrdinalIgnoreCase))
            throw new InvalidOperationException("A drive root cannot be deleted.");
        if (Directory.Exists(fullPath)) Directory.Delete(fullPath, true);
        else if (File.Exists(fullPath)) File.Delete(fullPath);
    }

    private static string ValidateFileName(string name)
    {
        var clean = (name ?? string.Empty).Trim();
        if (string.IsNullOrWhiteSpace(clean) || clean is "." or ".." ||
            clean.IndexOfAny(Path.GetInvalidFileNameChars()) >= 0 ||
            clean.Contains('/') || clean.Contains('\\'))
            throw new ArgumentException("Enter a valid file or folder name.", nameof(name));
        return clean;
    }

    public string GetSystemStatusJson()
    {
        QueueSystemStatusRefresh();
        lock (_systemStatusCacheLock)
        {
            if (_systemStatusUpdatedUtc == DateTime.MinValue)
                _systemStatusJsonCache = BuildSystemStatusJson();
            return _systemStatusJsonCache;
        }
    }

    private void QueueSystemStatusRefresh(bool force = false)
    {
        lock (_systemStatusCacheLock)
        {
            if (_systemStatusRefreshInProgress)
                return;
            if (!force && DateTime.UtcNow - _systemStatusUpdatedUtc < TimeSpan.FromSeconds(4))
                return;
            _systemStatusRefreshInProgress = true;
        }

        _ = Task.Run(() =>
        {
            try
            {
                var snapshot = BuildSystemStatusJson();
                lock (_systemStatusCacheLock)
                {
                    _systemStatusJsonCache = snapshot;
                    _systemStatusUpdatedUtc = DateTime.UtcNow;
                }
            }
            catch
            {
                // Keep the last good snapshot if a query temporarily fails.
            }
            finally
            {
                lock (_systemStatusCacheLock)
                    _systemStatusRefreshInProgress = false;
            }
        });
    }

    private string BuildSystemStatusJson()
    {
        QueueBrightnessRefresh();

        var interfaces = NetworkInterface.GetAllNetworkInterfaces();
        var wifiConnected = interfaces.Any(item =>
            item.NetworkInterfaceType == NetworkInterfaceType.Wireless80211 &&
            item.OperationalStatus == OperationalStatus.Up);
        var ethernetConnected = interfaces.Any(item =>
            item.NetworkInterfaceType == NetworkInterfaceType.Ethernet &&
            item.OperationalStatus == OperationalStatus.Up);
        var power = SystemInformation.PowerStatus;
        var batteryPercent = power.BatteryChargeStatus == BatteryChargeStatus.NoSystemBattery
            ? (int?)null
            : (int)Math.Round(power.BatteryLifePercent * 100);
        var inputLanguage = InputLanguage.CurrentInputLanguage?.Culture?.Name ?? CultureInfo.CurrentCulture.Name;
        var culture = CultureInfo.CurrentCulture;
        var volumePercent = CoreAudioHelper.TryGetMasterVolume(out var vol, out var muted) ? vol : (int?)null;

        int? brightnessPercent;
        bool brightnessSupported;
        lock (_brightnessLock)
        {
            brightnessPercent = _brightnessPercent;
            brightnessSupported = _brightnessSupported;
        }

        var build = Environment.OSVersion.Version.Build;
        var osName = build >= 22000 ? "Windows 11" : "Windows 10";

        return JsonSerializer.Serialize(new
        {
            wifiConnected,
            ethernetConnected,
            batteryPercent,
            batteryCharging = power.BatteryChargeStatus.HasFlag(BatteryChargeStatus.Charging),
            hasBattery = batteryPercent.HasValue,
            masterVolumePercent = volumePercent,
            masterMuted = muted,
            brightnessPercent,
            brightnessSupported,
            osName,
            osBuild = build,
            inputLanguage,
            locale = culture.Name,
            datePattern = culture.DateTimeFormat.ShortDatePattern,
            timePattern = culture.DateTimeFormat.ShortTimePattern,
            timeZone = TimeZoneInfo.Local.StandardName
        });
    }

    public bool SetMasterVolumePercent(int percent)
    {
        var clamped = Math.Clamp(percent, 0, 100);
        var ok = CoreAudioHelper.TrySetMasterVolume(clamped);
        if (ok)
            QueueSystemStatusRefresh(force: true);
        return ok;
    }

    public bool SetMasterMute(bool muted)
    {
        var ok = CoreAudioHelper.TrySetMasterMute(muted);
        if (ok)
            QueueSystemStatusRefresh(force: true);
        return ok;
    }

    public bool SetBrightnessPercent(int percent)
    {
        var clamped = Math.Clamp(percent, 5, 100);
        lock (_brightnessLock)
        {
            _pendingBrightness = clamped;
            if (_brightnessWriteInProgress)
                return _brightnessSupported;
            _brightnessWriteInProgress = true;
        }

        _ = Task.Run(() =>
        {
            while (true)
            {
                int target;
                lock (_brightnessLock)
                {
                    target = _pendingBrightness;
                    _pendingBrightness = -1;
                    if (target < 0)
                    {
                        _brightnessWriteInProgress = false;
                        return;
                    }
                }

                if (DisplayBrightnessHelper.TrySetBrightness(target))
                {
                    lock (_brightnessLock)
                    {
                        _brightnessPercent = target;
                        _brightnessSupported = true;
                        _brightnessChecked = true;
                    }
                }
            }
        });

        lock (_brightnessLock)
            return _brightnessSupported;
    }

    private void QueueBrightnessRefresh()
    {
        lock (_brightnessLock)
        {
            if (_brightnessQueryInProgress)
                return;
            if (_brightnessChecked && !_brightnessSupported)
                return;
            _brightnessQueryInProgress = true;
        }

        _ = Task.Run(() =>
        {
            try
            {
                var supported = DisplayBrightnessHelper.TryGetBrightness(out var percent);
                lock (_brightnessLock)
                {
                    _brightnessSupported = supported;
                    _brightnessPercent = supported ? percent : null;
                    _brightnessChecked = true;
                }
            }
            catch
            {
                lock (_brightnessLock)
                    _brightnessChecked = true;
            }
            finally
            {
                lock (_brightnessLock)
                    _brightnessQueryInProgress = false;
            }
        });
    }

    public string GetRecycleBinStatusJson()
    {
        var info = new ShQueryRbInfo { cbSize = Marshal.SizeOf<ShQueryRbInfo>() };
        var hr = SHQueryRecycleBin(null, ref info);
        if (hr != 0)
            return JsonSerializer.Serialize(new { available = false, itemCount = 0L, sizeBytes = 0L });
        return JsonSerializer.Serialize(new { available = true, itemCount = info.i64NumItems, sizeBytes = info.i64Size });
    }

    public void OpenWindowsRecycleBin()
    {
        Process.Start(new ProcessStartInfo("explorer.exe", "shell:RecycleBinFolder") { UseShellExecute = true });
    }

    public bool EmptyWindowsRecycleBin()
    {
        const uint SherbNoConfirmation = 0x00000001;
        const uint SherbNoProgressUi = 0x00000002;
        const uint SherbNoSound = 0x00000004;
        return SHEmptyRecycleBin(IntPtr.Zero, null, SherbNoConfirmation | SherbNoProgressUi | SherbNoSound) == 0;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct ShQueryRbInfo
    {
        public int cbSize;
        public long i64Size;
        public long i64NumItems;
    }

    [DllImport("shell32.dll", CharSet = CharSet.Unicode)]
    private static extern int SHQueryRecycleBin(string? rootPath, ref ShQueryRbInfo queryInfo);

    [DllImport("shell32.dll", CharSet = CharSet.Unicode)]
    private static extern int SHEmptyRecycleBin(IntPtr hwnd, string? rootPath, uint flags);

    public void OpenWindowsSettings(string page)
    {
        var allowedPages = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase)
        {
            ["network"] = "ms-settings:network-status",
            ["wifi"] = "ms-settings:network-wifi",
            ["bluetooth"] = "ms-settings:bluetooth",
            ["display"] = "ms-settings:display",
            ["sound"] = "ms-settings:sound",
            ["personalization"] = "ms-settings:personalization",
            ["lockscreen"] = "ms-settings:lockscreen",
            ["taskbar"] = "ms-settings:taskbar",
            ["notifications"] = "ms-settings:notifications",
            ["power"] = "ms-settings:powersleep",
            ["storage"] = "ms-settings:storagesense",
            ["apps"] = "ms-settings:appsfeatures",
            ["accounts"] = "ms-settings:yourinfo",
            ["privacy"] = "ms-settings:privacy",
            ["update"] = "ms-settings:windowsupdate",
            ["language"] = "ms-settings:regionlanguage",
            ["time"] = "ms-settings:dateandtime",
            ["accessibility"] = "ms-settings:easeofaccess",
            ["about"] = "ms-settings:about",
            ["security"] = "ms-settings:windowsdefender",
            ["printers"] = "ms-settings:printers",
            ["mousetouchpad"] = "ms-settings:mousetouchpad",
            ["typing"] = "ms-settings:typing",
            ["mobile-devices"] = "ms-settings:mobile-devices",
            ["colors"] = "ms-settings:colors"
        };

        if (!allowedPages.TryGetValue(page ?? string.Empty, out var uri))
            throw new ArgumentException("This Windows Settings page is not available through Wippix.", nameof(page));

        Process.Start(new ProcessStartInfo(uri) { UseShellExecute = true });
    }

    public string ExecutePowerAction(string action)
    {
        switch ((action ?? string.Empty).ToLowerInvariant())
        {
            case "shutdown":
                Process.Start(new ProcessStartInfo("shutdown.exe", "/s /t 30 /c \"Wippix requested Windows shutdown\"") { UseShellExecute = false, CreateNoWindow = true });
                return "Windows will shut down in 30 seconds. Use shutdown /a in Windows to cancel.";
            case "restart":
                Process.Start(new ProcessStartInfo("shutdown.exe", "/r /t 30 /c \"Wippix requested Windows restart\"") { UseShellExecute = false, CreateNoWindow = true });
                return "Windows will restart in 30 seconds. Use shutdown /a in Windows to cancel.";
            case "sleep":
                if (!SetSuspendState(false, false, false))
                    throw new InvalidOperationException("Windows could not enter sleep mode.");
                return "Windows is entering sleep mode.";
            case "lock":
                if (!LockWorkStation())
                    throw new InvalidOperationException("Windows could not lock this session.");
                return "Windows session locked.";
            default:
                throw new ArgumentException("Unsupported Windows power action.", nameof(action));
        }
    }

    [DllImport("powrprof.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool SetSuspendState(bool hibernate, bool forceCritical, bool disableWakeEvent);

    [DllImport("user32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool LockWorkStation();

    public string GetProcessesJson()
    {
        QueueProcessesRefresh();
        lock (_processesCacheLock)
            return _processesJsonCache;
    }

    public string GetProcessesStateJson()
    {
        QueueProcessesRefresh();
        lock (_processesCacheLock)
            return $"{{\"ready\":{(_processesUpdatedUtc != DateTime.MinValue ? "true" : "false")},\"processes\":{_processesJsonCache}}}";
    }

    public void RefreshProcesses() => QueueProcessesRefresh(force: true);

    private void QueueProcessesRefresh(bool force = false)
    {
        lock (_processesCacheLock)
        {
            if (_processesRefreshInProgress)
                return;
            if (!force && DateTime.UtcNow - _processesUpdatedUtc < TimeSpan.FromSeconds(2))
                return;
            _processesRefreshInProgress = true;
        }

        _ = Task.Run(() =>
        {
            try
            {
                var snapshot = BuildProcessesJson();
                lock (_processesCacheLock)
                {
                    _processesJsonCache = snapshot;
                    _processesUpdatedUtc = DateTime.UtcNow;
                }
            }
            catch
            {
                // Retain last valid snapshot.
            }
            finally
            {
                lock (_processesCacheLock)
                    _processesRefreshInProgress = false;
            }
        });
    }

    private static string BuildProcessesJson()
    {
        var processes = Process.GetProcesses()
            .Select(process =>
            {
                try
                {
                    return new
                    {
                        name = process.ProcessName,
                        id = process.Id,
                        memoryMb = Math.Round(process.WorkingSet64 / 1024d / 1024d, 1)
                    };
                }
                catch
                {
                    return null;
                }
                finally
                {
                    process.Dispose();
                }
            })
            .Where(process => process is not null)
            .OrderByDescending(process => process!.memoryMb)
            .Take(200);

        return JsonSerializer.Serialize(processes);
    }

    public void OpenTaskManager()
    {
        Process.Start(new ProcessStartInfo("taskmgr.exe") { UseShellExecute = true });
    }

    public void OpenWindowsSecurity()
    {
        Process.Start(new ProcessStartInfo("windowsdefender:") { UseShellExecute = true });
    }

    public string GetDefenderStatusJson()
    {
        QueueDefenderStatusRefresh();
        lock (_defenderCacheLock)
            return _defenderStatusJsonCache;
    }

    public void RefreshDefenderStatus() => QueueDefenderStatusRefresh(force: true);

    private void QueueDefenderStatusRefresh(bool force = false)
    {
        lock (_defenderCacheLock)
        {
            if (_defenderRefreshInProgress || (_defenderReady && !force))
                return;
            _defenderRefreshInProgress = true;
        }

        _ = Task.Run(() =>
        {
            try
            {
                var snapshot = BuildDefenderStatusJson();
                lock (_defenderCacheLock)
                {
                    _defenderStatusJsonCache = snapshot;
                    _defenderReady = true;
                }
            }
            catch (Exception exception)
            {
                lock (_defenderCacheLock)
                {
                    _defenderStatusJsonCache = Unavailable(exception.Message);
                    _defenderReady = true;
                }
            }
            finally
            {
                lock (_defenderCacheLock)
                    _defenderRefreshInProgress = false;
            }
        });
    }

    private static string BuildDefenderStatusJson()
    {
        const string command =
            "$s = Get-MpComputerStatus -ErrorAction Stop; " +
            "[pscustomobject]@{ available = $true; " +
            "antivirusEnabled = [bool]$s.AntivirusEnabled; " +
            "realTimeProtectionEnabled = [bool]$s.RealTimeProtectionEnabled; " +
            "behaviorMonitorEnabled = [bool]$s.BehaviorMonitorEnabled; " +
            "antispywareEnabled = [bool]$s.AntispywareEnabled; " +
            "signatureLastUpdated = if ($s.AntivirusSignatureLastUpdated) { $s.AntivirusSignatureLastUpdated.ToString('o') } else { $null } } " +
            "| ConvertTo-Json -Compress";

        try
        {
            using var process = new Process
            {
                StartInfo = new ProcessStartInfo
                {
                    FileName = Path.Combine(
                        Environment.GetFolderPath(Environment.SpecialFolder.System),
                        "WindowsPowerShell",
                        "v1.0",
                        "powershell.exe"),
                    UseShellExecute = false,
                    CreateNoWindow = true,
                    RedirectStandardOutput = true,
                    RedirectStandardError = true
                }
            };

            process.StartInfo.ArgumentList.Add("-NoProfile");
            process.StartInfo.ArgumentList.Add("-NonInteractive");
            process.StartInfo.ArgumentList.Add("-Command");
            process.StartInfo.ArgumentList.Add(command);

            if (!process.Start())
                return Unavailable("Windows Defender status could not be queried.");

            var outputTask = process.StandardOutput.ReadToEndAsync();
            var errorTask = process.StandardError.ReadToEndAsync();

            if (!process.WaitForExit(12000))
            {
                process.Kill(entireProcessTree: true);
                return Unavailable("Windows Defender status query timed out.");
            }

            var output = outputTask.GetAwaiter().GetResult().Trim();
            var error = errorTask.GetAwaiter().GetResult().Trim();

            if (process.ExitCode != 0 || string.IsNullOrWhiteSpace(output))
                return Unavailable(string.IsNullOrWhiteSpace(error)
                    ? "Windows Defender did not return a status."
                    : error);

            using var parsed = JsonDocument.Parse(output);
            if (parsed.RootElement.ValueKind != JsonValueKind.Object ||
                !parsed.RootElement.TryGetProperty("available", out var available) ||
                available.ValueKind != JsonValueKind.True)
                return Unavailable("Windows Defender returned an unexpected response.");

            return output;
        }
        catch (Exception exception)
        {
            return Unavailable(exception.Message);
        }
    }

    private static string Unavailable(string message) =>
        JsonSerializer.Serialize(new { available = false, message });
}

internal static class CoreAudioHelper
{
    private const int DataFlowRender = 0;
    private const int RoleMultimedia = 1;
    private const uint ClsCtxAll = 0x17;
    private static readonly Guid ClsidMMDeviceEnumerator = new("BCDE0395-E52F-467C-8E3D-C4579291692E");
    private static readonly Guid IidIAudioEndpointVolume = new("5CDF2C82-841E-4546-9722-0CF74078229A");

    public static bool TryGetMasterVolume(out int percent, out bool muted)
    {
        percent = 0;
        muted = false;
        try
        {
            var endpoint = GetDefaultVolumeEndpoint();
            if (endpoint is null)
                return false;
            try
            {
                if (endpoint.GetMasterVolumeLevelScalar(out var level) != 0)
                    return false;
                if (endpoint.GetMute(out muted) != 0)
                    muted = false;
                percent = Math.Clamp((int)Math.Round(level * 100f), 0, 100);
                return true;
            }
            finally
            {
                Marshal.ReleaseComObject(endpoint);
            }
        }
        catch
        {
            return false;
        }
    }

    public static bool TrySetMasterVolume(int percent)
    {
        try
        {
            var endpoint = GetDefaultVolumeEndpoint();
            if (endpoint is null)
                return false;
            try
            {
                var context = Guid.Empty;
                var scalar = Math.Clamp(percent, 0, 100) / 100f;
                return endpoint.SetMasterVolumeLevelScalar(scalar, ref context) == 0;
            }
            finally
            {
                Marshal.ReleaseComObject(endpoint);
            }
        }
        catch
        {
            return false;
        }
    }

    public static bool TrySetMasterMute(bool muted)
    {
        try
        {
            var endpoint = GetDefaultVolumeEndpoint();
            if (endpoint is null)
                return false;
            try
            {
                var context = Guid.Empty;
                return endpoint.SetMute(muted, ref context) == 0;
            }
            finally
            {
                Marshal.ReleaseComObject(endpoint);
            }
        }
        catch
        {
            return false;
        }
    }

    private static IAudioEndpointVolume? GetDefaultVolumeEndpoint()
    {
        var enumeratorType = Type.GetTypeFromCLSID(ClsidMMDeviceEnumerator);
        if (enumeratorType is null)
            return null;

        var enumeratorObj = Activator.CreateInstance(enumeratorType);
        if (enumeratorObj is not IMMDeviceEnumerator enumerator)
            return null;

        try
        {
            if (enumerator.GetDefaultAudioEndpoint(DataFlowRender, RoleMultimedia, out var device) != 0 || device is null)
                return null;
            try
            {
                var iid = IidIAudioEndpointVolume;
                if (device.Activate(ref iid, ClsCtxAll, IntPtr.Zero, out var endpointObj) != 0)
                    return null;
                return endpointObj as IAudioEndpointVolume;
            }
            finally
            {
                Marshal.ReleaseComObject(device);
            }
        }
        finally
        {
            Marshal.ReleaseComObject(enumeratorObj);
        }
    }

    [ComImport]
    [Guid("A95664D2-9614-4F35-A746-DE8DB63617E6")]
    [InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    private interface IMMDeviceEnumerator
    {
        [PreserveSig]
        int EnumAudioEndpoints(int dataFlow, uint stateMask, out IntPtr devices);
        [PreserveSig]
        int GetDefaultAudioEndpoint(int dataFlow, int role, out IMMDevice? endpoint);
        [PreserveSig]
        int GetDevice([MarshalAs(UnmanagedType.LPWStr)] string id, out IMMDevice? device);
        [PreserveSig]
        int RegisterEndpointNotificationCallback(IntPtr client);
        [PreserveSig]
        int UnregisterEndpointNotificationCallback(IntPtr client);
    }

    [ComImport]
    [Guid("D666063F-1587-4E43-81F1-B948E807363F")]
    [InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    private interface IMMDevice
    {
        [PreserveSig]
        int Activate(ref Guid iid, uint clsCtx, IntPtr activationParams, [MarshalAs(UnmanagedType.IUnknown)] out object interfacePtr);
        [PreserveSig]
        int OpenPropertyStore(uint stgmAccess, out IntPtr properties);
        [PreserveSig]
        int GetId([MarshalAs(UnmanagedType.LPWStr)] out string id);
        [PreserveSig]
        int GetState(out uint state);
    }

    [ComImport]
    [Guid("5CDF2C82-841E-4546-9722-0CF74078229A")]
    [InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    private interface IAudioEndpointVolume
    {
        [PreserveSig]
        int RegisterControlChangeNotify(IntPtr notify);
        [PreserveSig]
        int UnregisterControlChangeNotify(IntPtr notify);
        [PreserveSig]
        int GetChannelCount(out uint channelCount);
        [PreserveSig]
        int SetMasterVolumeLevel(float levelDb, ref Guid eventContext);
        [PreserveSig]
        int SetMasterVolumeLevelScalar(float level, ref Guid eventContext);
        [PreserveSig]
        int GetMasterVolumeLevel(out float levelDb);
        [PreserveSig]
        int GetMasterVolumeLevelScalar(out float level);
        [PreserveSig]
        int SetChannelVolumeLevel(uint channelNumber, float levelDb, ref Guid eventContext);
        [PreserveSig]
        int SetChannelVolumeLevelScalar(uint channelNumber, float level, ref Guid eventContext);
        [PreserveSig]
        int GetChannelVolumeLevel(uint channelNumber, out float levelDb);
        [PreserveSig]
        int GetChannelVolumeLevelScalar(uint channelNumber, out float level);
        [PreserveSig]
        int SetMute([MarshalAs(UnmanagedType.Bool)] bool mute, ref Guid eventContext);
        [PreserveSig]
        int GetMute([MarshalAs(UnmanagedType.Bool)] out bool mute);
    }
}

internal static class DisplayBrightnessHelper
{
    public static bool TryGetBrightness(out int percent)
    {
        percent = 100;
        if (TryGetWmiBrightness(out percent))
            return true;
        return TryGetDxvaBrightness(out percent);
    }

    public static bool TrySetBrightness(int percent)
    {
        var clamped = Math.Clamp(percent, 5, 100);
        if (TrySetWmiBrightness(clamped))
            return true;
        return TrySetDxvaBrightness(clamped);
    }

    private static bool TryGetWmiBrightness(out int percent)
    {
        percent = 100;
        try
        {
            var output = RunPowerShell(
                "$b = Get-CimInstance -Namespace root/wmi -ClassName WmiMonitorBrightness -ErrorAction Stop | Select-Object -First 1 -ExpandProperty CurrentBrightness; if ($null -ne $b) { [int]$b }");
            if (int.TryParse(output, NumberStyles.Integer, CultureInfo.InvariantCulture, out var value))
            {
                percent = Math.Clamp(value, 0, 100);
                return true;
            }
        }
        catch { }
        return false;
    }

    private static bool TrySetWmiBrightness(int percent)
    {
        try
        {
            var output = RunPowerShell(
                $"$m = Get-CimInstance -Namespace root/wmi -ClassName WmiMonitorBrightnessMethods -ErrorAction Stop | Select-Object -First 1; if ($m) {{ Invoke-CimMethod -InputObject $m -MethodName WmiSetBrightness -Arguments @{{ Timeout = 1; Brightness = {percent} }} | Out-Null; 'OK' }}");
            return string.Equals(output, "OK", StringComparison.Ordinal);
        }
        catch { return false; }
    }

    private static string RunPowerShell(string script)
    {
        using var process = new Process
        {
            StartInfo = new ProcessStartInfo
            {
                FileName = Path.Combine(
                    Environment.GetFolderPath(Environment.SpecialFolder.System),
                    "WindowsPowerShell", "v1.0", "powershell.exe"),
                UseShellExecute = false,
                CreateNoWindow = true,
                RedirectStandardOutput = true,
                RedirectStandardError = true
            }
        };
        process.StartInfo.ArgumentList.Add("-NoProfile");
        process.StartInfo.ArgumentList.Add("-NonInteractive");
        process.StartInfo.ArgumentList.Add("-Command");
        process.StartInfo.ArgumentList.Add(script);
        if (!process.Start())
            return string.Empty;
        var outputTask = process.StandardOutput.ReadToEndAsync();
        if (!process.WaitForExit(5000))
        {
            process.Kill(entireProcessTree: true);
            return string.Empty;
        }
        return process.ExitCode == 0 ? outputTask.GetAwaiter().GetResult().Trim() : string.Empty;
    }

    private static bool TryGetDxvaBrightness(out int percent)
    {
        percent = 100;
        var hMonitor = MonitorFromPoint(new NativePoint { X = 0, Y = 0 }, 1 /* MONITOR_DEFAULTTOPRIMARY */);
        if (hMonitor == IntPtr.Zero || !GetNumberOfPhysicalMonitorsFromHMONITOR(hMonitor, out var count) || count == 0)
            return false;

        var monitors = new PhysicalMonitor[count];
        if (!GetPhysicalMonitorsFromHMONITOR(hMonitor, count, monitors))
            return false;

        try
        {
            foreach (var monitor in monitors)
            {
                if (GetMonitorBrightness(monitor.hPhysicalMonitor, out var min, out var current, out var max) && max > min)
                {
                    percent = Math.Clamp((int)Math.Round((current - min) * 100.0 / (max - min)), 0, 100);
                    return true;
                }
            }
            return false;
        }
        finally
        {
            DestroyPhysicalMonitors(count, monitors);
        }
    }

    private static bool TrySetDxvaBrightness(int percent)
    {
        var hMonitor = MonitorFromPoint(new NativePoint { X = 0, Y = 0 }, 1 /* MONITOR_DEFAULTTOPRIMARY */);
        if (hMonitor == IntPtr.Zero || !GetNumberOfPhysicalMonitorsFromHMONITOR(hMonitor, out var count) || count == 0)
            return false;

        var monitors = new PhysicalMonitor[count];
        if (!GetPhysicalMonitorsFromHMONITOR(hMonitor, count, monitors))
            return false;

        var updated = false;
        try
        {
            foreach (var monitor in monitors)
            {
                if (GetMonitorBrightness(monitor.hPhysicalMonitor, out var min, out _, out var max) && max > min)
                {
                    var target = (uint)Math.Round(min + (max - min) * (percent / 100.0));
                    if (SetMonitorBrightness(monitor.hPhysicalMonitor, target))
                        updated = true;
                }
            }
            return updated;
        }
        finally
        {
            DestroyPhysicalMonitors(count, monitors);
        }
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct NativePoint { public int X; public int Y; }

    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
    private struct PhysicalMonitor
    {
        public IntPtr hPhysicalMonitor;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 128)]
        public string szPhysicalMonitorDescription;
    }

    [DllImport("user32.dll")]
    private static extern IntPtr MonitorFromPoint(NativePoint pt, uint flags);

    [DllImport("dxva2.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool GetNumberOfPhysicalMonitorsFromHMONITOR(IntPtr hMonitor, out uint numberOfPhysicalMonitors);

    [DllImport("dxva2.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool GetPhysicalMonitorsFromHMONITOR(IntPtr hMonitor, uint physicalMonitorArraySize, [Out] PhysicalMonitor[] physicalMonitorArray);

    [DllImport("dxva2.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool DestroyPhysicalMonitors(uint physicalMonitorArraySize, [In] PhysicalMonitor[] physicalMonitorArray);

    [DllImport("dxva2.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool GetMonitorBrightness(IntPtr hMonitor, out uint minimumBrightness, out uint currentBrightness, out uint maximumBrightness);

    [DllImport("dxva2.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool SetMonitorBrightness(IntPtr hMonitor, uint newBrightness);
}
