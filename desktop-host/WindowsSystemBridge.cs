using System.Diagnostics;
using System.Text.Json;
using System.Runtime.InteropServices;
using System.Globalization;
using System.Net.NetworkInformation;
using System.Windows.Forms;
using System.Net.Http;
using System.Security.Cryptography;
using System.Text.RegularExpressions;

namespace WippixDesktopHost;

[ComVisible(true)]
[ClassInterface(ClassInterfaceType.AutoDual)]
public sealed class WindowsSystemBridge
{
    private readonly object _updateLock = new();
    private Task? _updateTask;
    private string? _downloadedUpdatePath;
    private string _updateStatus = JsonSerializer.Serialize(new { state = "idle", progress = 0, message = "Ready" });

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
            _updateStatus = JsonSerializer.Serialize(new { state = "starting", progress = 0, message = "Preparing secure download", version });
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
            ["security"] = "ms-settings:windowsdefender"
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
