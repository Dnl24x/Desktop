using System.Diagnostics;
using System.Text.Json;
using System.Runtime.InteropServices;

namespace WippixDesktopHost;

[ComVisible(true)]
[ClassInterface(ClassInterfaceType.AutoDual)]
public sealed class WindowsSystemBridge
{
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
