[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'
$logDirectory = Join-Path $env:LOCALAPPDATA 'WippixSkin\Logs'
$logFile = Join-Path $logDirectory 'installer-host-stop.log'
New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null
function Write-Log([string]$Message) {
    Add-Content -LiteralPath $logFile -Value ("[{0}] {1}" -f (Get-Date -Format o), $Message)
}
try {
    Add-Type -TypeDefinition @'
using System;
using System.Runtime.InteropServices;
public static class WippixWindowCloser {
    public delegate bool EnumWindowsProc(IntPtr hWnd, IntPtr lParam);
    [DllImport("user32.dll")] public static extern bool EnumWindows(EnumWindowsProc callback, IntPtr lParam);
    [DllImport("user32.dll")] public static extern uint GetWindowThreadProcessId(IntPtr hWnd, out uint processId);
    [DllImport("user32.dll")] public static extern bool PostMessage(IntPtr hWnd, uint msg, IntPtr wParam, IntPtr lParam);
}
'@

    $all = @(Get-CimInstance Win32_Process -Filter "Name = 'WippixDesktopHost.exe'" -ErrorAction SilentlyContinue)
    $hosts = @($all | Where-Object { $_.CommandLine -notmatch '--restore-taskbar-on-exit' })
    if ($hosts.Count -eq 0) {
        Write-Log 'No running Wippix desktop host was found.'
        exit 0
    }

    foreach ($hostProcess in $hosts) {
        Write-Log "Sending graceful close to Wippix host PID $($hostProcess.ProcessId)."
        $targetPid = [uint32]$hostProcess.ProcessId
        $callback = [WippixWindowCloser+EnumWindowsProc]{
            param([IntPtr]$window, [IntPtr]$state)
            [uint32]$windowPid = 0
            [void][WippixWindowCloser]::GetWindowThreadProcessId($window, [ref]$windowPid)
            if ($windowPid -eq $targetPid) {
                [void][WippixWindowCloser]::PostMessage($window, 0x0010, [IntPtr]::Zero, [IntPtr]::Zero)
            }
            return $true
        }
        [void][WippixWindowCloser]::EnumWindows($callback, [IntPtr]::Zero)
    }

    $deadline = (Get-Date).AddSeconds(12)
    do {
        Start-Sleep -Milliseconds 300
        $remainingHosts = @(Get-CimInstance Win32_Process -Filter "Name = 'WippixDesktopHost.exe'" -ErrorAction SilentlyContinue |
            Where-Object { $_.CommandLine -notmatch '--restore-taskbar-on-exit' })
    } while ($remainingHosts.Count -gt 0 -and (Get-Date) -lt $deadline)

    foreach ($remaining in $remainingHosts) {
        Write-Log "Host PID $($remaining.ProcessId) did not respond; stopping only the Wippix host process."
        Stop-Process -Id $remaining.ProcessId -Force -ErrorAction Stop
    }

    $deadline = (Get-Date).AddSeconds(15)
    do {
        Start-Sleep -Milliseconds 300
        $remainingProcesses = @(Get-CimInstance Win32_Process -Filter "Name = 'WippixDesktopHost.exe'" -ErrorAction SilentlyContinue)
    } while ($remainingProcesses.Count -gt 0 -and (Get-Date) -lt $deadline)

    if ($remainingProcesses.Count -gt 0) {
        $ids = ($remainingProcesses | ForEach-Object { $_.ProcessId }) -join ', '
        throw "Wippix host/recovery monitor processes are still running (PIDs: $ids). The installer was stopped before replacing files."
    }

    Write-Log 'Wippix host and taskbar recovery monitor have exited.'
    exit 0
}
catch {
    Write-Log "Could not stop Wippix cleanly: $($_.Exception.Message)"
    Write-Error "Wippix could not be closed for the update. Close Wippix from Task Manager and retry. Details: $logFile. $($_.Exception.Message)"
    exit 1
}
