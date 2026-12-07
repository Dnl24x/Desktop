# Start the Wippix desktop host and verify that it survives initial startup.
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [ValidateScript({ Test-Path -LiteralPath $_ -PathType Leaf })]
    [string]$HostExecutablePath
)

$ErrorActionPreference = 'Stop'

$process = Start-Process -FilePath $HostExecutablePath -WorkingDirectory (Split-Path -Parent $HostExecutablePath) -WindowStyle Hidden -PassThru
Start-Sleep -Seconds 3
$process.Refresh()

if ($process.HasExited) {
    throw "WippixDesktopHost exited during startup with code $($process.ExitCode)."
}

Write-Output "Wippix desktop host started and remained active (PID $($process.Id))."
