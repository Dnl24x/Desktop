# Restore the original Windows appearance saved by the first Wippix installation.
# This does not uninstall or modify Windows system components.

[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'

$stateFile = Join-Path $env:LOCALAPPDATA 'WippixSkin\installation.json'
$restoreScript = Join-Path (Split-Path -Parent $MyInvocation.MyCommand.Path) 'Restore-WindowsAppearance.ps1'

if (-not (Test-Path -LiteralPath $stateFile -PathType Leaf)) {
    Write-Output 'No active Wippix appearance changes were found. Windows is already reverted.'
    return
}
if (-not (Test-Path -LiteralPath $restoreScript -PathType Leaf)) {
    throw "The Wippix restore component is missing: $restoreScript"
}

$state = Get-Content -LiteralPath $stateFile -Raw | ConvertFrom-Json
if ($state.Product -ne 'Wippix Desktop Skin' -or $state.FormatVersion -ne 1 -or
    -not $state.BackupFile -or -not (Test-Path -LiteralPath ([string]$state.BackupFile) -PathType Leaf)) {
    throw 'The Wippix installation record is invalid or its original backup is missing. The record has been kept.'
}

Get-Process -Name 'WippixDesktopHost' -ErrorAction SilentlyContinue |
    Stop-Process -Force -ErrorAction SilentlyContinue

& $restoreScript -BackupFile ([string]$state.BackupFile)

Remove-Item -LiteralPath $stateFile -Force
Write-Output 'Wippix appearance has been reverted to the saved Windows appearance. The backup itself was kept.'
