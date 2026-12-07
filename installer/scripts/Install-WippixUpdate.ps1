[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][ValidateNotNullOrEmpty()][string]$InstallerPath,
    [Parameter(Mandatory = $true)][ValidateRange(1, 2147483647)][int]$HostProcessId,
    [Parameter(Mandatory = $true)][ValidateNotNullOrEmpty()][string]$HostExecutablePath
)
$ErrorActionPreference = 'Stop'
$logDirectory = Join-Path $env:LOCALAPPDATA 'WippixSkin\Logs'
$logFile = Join-Path $logDirectory 'desktop-update-install.log'
New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null
function Write-UpdateLog {
    param([string]$Message)
    Add-Content -LiteralPath $logFile -Value ("[{0}] {1}" -f (Get-Date -Format o), $Message)
}
try {
    $expectedRoot = Join-Path $env:LOCALAPPDATA 'WippixSkin\Updates'
    $resolvedInstaller = (Resolve-Path -LiteralPath $InstallerPath -ErrorAction Stop).Path
    if (-not $resolvedInstaller.StartsWith($expectedRoot, [StringComparison]::OrdinalIgnoreCase)) { throw 'Installer is outside the Wippix update cache.' }
    if ([IO.Path]::GetFileName($resolvedInstaller) -notmatch '^Wippix-Desktop-Setup-[0-9.]+\.exe$') { throw 'Downloaded installer filename is invalid.' }
    if (-not (Test-Path -LiteralPath $HostExecutablePath -PathType Leaf)) { throw 'Installed Wippix desktop host could not be found.' }
    Write-UpdateLog "Waiting for Wippix process $HostProcessId to close."
    if (Get-Process -Id $HostProcessId -ErrorAction SilentlyContinue) { Wait-Process -Id $HostProcessId -Timeout 90 -ErrorAction Stop }
    if (Get-Process -Id $HostProcessId -ErrorAction SilentlyContinue) { throw 'Wippix did not close in time. Installer was not started.' }
    Write-UpdateLog "Starting verified installer: $resolvedInstaller"
    $installer = Start-Process -FilePath $resolvedInstaller -ArgumentList @('/UPDATE', '/VERYSILENT', '/SUPPRESSMSGBOXES', '/NORESTART', '/SP-') -PassThru -Wait
    Write-UpdateLog "Installer finished with exit code $($installer.ExitCode)."
    if ($installer.ExitCode -ne 0) { throw "Wippix installer returned exit code $($installer.ExitCode)." }
} catch {
    Write-UpdateLog "Update hand-off failed: $($_.Exception.Message)"
    throw
}
