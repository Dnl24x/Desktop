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
    private readonly object _appCatalogLock = new();

    public string GetLatestReleaseJson()
    {
        using var client = new HttpClient { Timeout = TimeSpan.FromSeconds(20) };
        client.DefaultRequestHeaders.UserAgent.ParseAdd("WippixDesktop/1.0");
        client.DefaultRequestHeaders.Accept.ParseAdd("application/vnd.github+json");
        using var response = client.GetAsync("https://api.github.com/repos/Dnl24x/Desktop/releases/latest").GetAwaiter().GetResult();
        response.EnsureSuccessStatusCode();
        using var document = JsonDocument.Parse(response.Content.ReadAsStringAsync().GetAwaiter().GetResult());
        var root = document.RootElement;
        if (root.TryGetProperty("draft", out var draft) && draft.GetBoolean()) throw new InvalidOperationException("The latest Wippix release is still a draft.");
        if (root.TryGetProperty("prerelease", out var prerelease) && prerelease.GetBoolean()) throw new InvalidOperationException("The latest Wippix release is a prerelease.");
        var version = root.GetProperty("tag_name").GetString()?.TrimStart('v', 'V') ?? "";
        if (!Regex.IsMatch(version, "^\\d+\\.\\d+\\.\\d+(?:\\.\\d+)?$")) throw new InvalidOperationException("GitHub returned an invalid Wippix release version.");
        var assets = root.GetProperty("assets").EnumerateArray().ToArray();
        var installer = assets.FirstOrDefault(a => string.Equals(a.GetProperty("name").GetString(), "Wippix-Desktop-Setup.exe", StringComparison.Ordinal));
        if (installer.ValueKind == JsonValueKind.Undefined) throw new InvalidOperationException("The latest release does not include the Wippix installer.");
        var installerUrl = installer.GetProperty("browser_download_url").GetString() ?? "";
        var digest = installer.TryGetProperty("digest", out var digestElement) ? digestElement.GetString() ?? "" : "";
        if (digest.StartsWith("sha256:", StringComparison.OrdinalIgnoreCase)) digest = digest.Substring(7);
        if (!Regex.IsMatch(digest, "^[a-fA-F0-9]{64}$")) throw new InvalidOperationException("GitHub did not provide a valid SHA-256 digest for the installer.");
        var notes = root.TryGetProperty("body", out var body) ? body.GetString() ?? "" : "";
        return JsonSerializer.Serialize(new { product = "Wippix Desktop", version, installerUrl, sha256 = digest.ToLowerInvariant(), notes });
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

    private static string? ExtractIconDataUri(string path, int iconIndex = 0)
    {
        if (string.IsNullOrWhiteSpace(path) || !File.Exists(path)) return null;
        foreach (int size in new[] { 256, 128, 64, 32 })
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
                    using var stream = new MemoryStream();
                    bitmap.Save(stream, ImageFormat.Png);
                    return "data:image/png;base64," + Convert.ToBase64String(stream.ToArray());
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
            using var stream = new MemoryStream();
            bitmap.Save(stream, ImageFormat.Png);
            return "data:image/png;base64," + Convert.ToBase64String(stream.ToArray());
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
                        entries[id] = (name, null, false);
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
        }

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
    private const int SwRestore = 9;

    [DllImport("user32.dll")]
    private static extern bool EnumWindows(EnumWindowsCallback callback, IntPtr lParam);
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

    public string GetRunningAppsJson()
    {
        var visibleWindows = new List<(string ProcessName, string Title)>();
        EnumWindows((window, _) =>
        {
            if (!IsWindowVisible(window) || GetWindow(window, GwOwner) != IntPtr.Zero) return true;
            string title = ReadWindowTitle(window);
            if (string.IsNullOrWhiteSpace(title)) return true;
            GetWindowThreadProcessId(window, out uint processId);
            if (processId == 0) return true;
            try
            {
                using var process = Process.GetProcessById((int)processId);
                if (!IsHiddenLauncher(process.ProcessName))
                    visibleWindows.Add((process.ProcessName, title));
            }
            catch { }
            return true;
        }, IntPtr.Zero);

        var runningIds = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        lock (_appCatalogLock)
        {
            foreach (var pair in _installedAppProcessNames)
                if (visibleWindows.Any(window => window.ProcessName.Equals(pair.Value, StringComparison.OrdinalIgnoreCase)))
                    runningIds.Add(pair.Key);
            foreach (var pair in _installedAppNames)
                if (visibleWindows.Any(window => WindowTitleMatchesApp(window.Title, pair.Value)))
                    runningIds.Add(pair.Key);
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

        var matches = new List<(IntPtr Handle, string Title)>();
        EnumWindows((window, _) =>
        {
            if (!IsWindowVisible(window) || GetWindow(window, GwOwner) != IntPtr.Zero) return true;
            string title = ReadWindowTitle(window);
            GetWindowThreadProcessId(window, out uint processId);
            if (processId == 0) return true;
            try
            {
                using var process = Process.GetProcessById((int)processId);
                bool processMatch = !string.IsNullOrWhiteSpace(processName) &&
                    process.ProcessName.Equals(processName, StringComparison.OrdinalIgnoreCase);
                if (processMatch || WindowTitleMatchesApp(title, appName))
                    matches.Add((window, title));
            }
            catch { }
            return true;
        }, IntPtr.Zero);

        var targetWindow = matches.OrderByDescending(match =>
            string.Equals(match.Title, appName, StringComparison.OrdinalIgnoreCase)).FirstOrDefault();
        if (targetWindow.Handle != IntPtr.Zero)
        {
            ShowWindowAsync(targetWindow.Handle, SwRestore);
            SetForegroundWindow(targetWindow.Handle);
            return true;
        }

        // Avoid starting a second copy while the first process is still opening its window.
        if (!string.IsNullOrWhiteSpace(processName))
        {
            try
            {
                foreach (var process in Process.GetProcessesByName(processName))
                {
                    using (process)
                    {
                        try { if (!process.HasExited) return true; }
                        catch { }
                    }
                }
            }
            catch { }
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
        var wireless = NetworkInterface.GetAllNetworkInterfaces()
            .Where(item => item.NetworkInterfaceType == NetworkInterfaceType.Wireless80211)
            .ToArray();
        var wifiConnected = wireless.Any(item => item.OperationalStatus == OperationalStatus.Up);
        var ethernetConnected = NetworkInterface.GetAllNetworkInterfaces()
            .Any(item => item.NetworkInterfaceType == NetworkInterfaceType.Ethernet &&
                         item.OperationalStatus == OperationalStatus.Up);
        var power = SystemInformation.PowerStatus;
        var batteryPercent = power.BatteryChargeStatus == BatteryChargeStatus.NoSystemBattery
            ? (int?)null
            : (int)Math.Round(power.BatteryLifePercent * 100);
        var inputLanguage = InputLanguage.CurrentInputLanguage?.Culture?.Name ?? CultureInfo.CurrentCulture.Name;
        var culture = CultureInfo.CurrentCulture;
        return JsonSerializer.Serialize(new
        {
            wifiConnected,
            ethernetConnected,
            batteryPercent,
            batteryCharging = power.BatteryChargeStatus.HasFlag(BatteryChargeStatus.Charging),
            hasBattery = batteryPercent.HasValue,
            inputLanguage,
            locale = culture.Name,
            datePattern = culture.DateTimeFormat.ShortDatePattern,
            timePattern = culture.DateTimeFormat.ShortTimePattern,
            timeZone = TimeZoneInfo.Local.StandardName
        });
    }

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
        var processes = Process.GetProcesses()
            .Select(process =>
            {
                try
                {
                    process.Refresh();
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
