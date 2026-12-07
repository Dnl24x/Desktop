[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [ValidateScript({ Test-Path -LiteralPath $_ -PathType Leaf })]
    [string]$InstallerPath,
    [Parameter(Mandatory = $true)]
    [int]$HostProcessId,
    [Parameter(Mandatory = $true)]
    [ValidateScript({ Test-Path -LiteralPath $_ -PathType Leaf })]
    [string]$HostExecutablePath
)
$ErrorActionPreference = 'Stop'
try {
    $hostProcess = Get-Process -Id $HostProcessId -ErrorAction SilentlyContinue
    if ($hostProcess) {
        try { Wait-Process -Id $HostProcessId -Timeout 90 -ErrorAction Stop } catch {
            if (Get-Process -Id $HostProcessId -ErrorAction SilentlyContinue) {
                throw 'Wippix did not close in time. The update installer was not started.'
            }
        }
    }
    if (-not (Test-Path -LiteralPath $InstallerPath -PathType Leaf)) { throw 'The downloaded Wippix installer is missing.' }
    $installer = Start-Process -FilePath $InstallerPath -PassThru
    $installer.WaitForExit()
    if ($installer.ExitCode -ne 0) {
        Start-Process -FilePath $HostExecutablePath -WorkingDirectory (Split-Path -Parent $HostExecutablePath) -WindowStyle Hidden
        throw "Wippix update setup exited with code $($installer.ExitCode). The existing Wippix installation was started again."
    }
    Start-Sleep -Seconds 2
    $runningHost = Get-Process -Name ([IO.Path]::GetFileNameWithoutExtension($HostExecutablePath)) -ErrorAction SilentlyContinue
    if (-not $runningHost) {
        Start-Process -FilePath $HostExecutablePath -WorkingDirectory (Split-Path -Parent $HostExecutablePath) -WindowStyle Hidden
    }
}
catch { Write-Error $_; exit 1 }
finally {
    if (Test-Path -LiteralPath $InstallerPath -PathType Leaf) {
        try { Remove-Item -LiteralPath $InstallerPath -Force -ErrorAction Stop } catch { }
    }
}
