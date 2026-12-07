# Wippix installation orchestration.
# Creates a restore point for supported per-user appearance settings before applying Wippix.
# Run in the signed-in user's context; administrator privileges are not required.

[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'

if (-not $env:LOCALAPPDATA) {
    throw 'The current Windows user profile could not be located (LOCALAPPDATA is missing).'
}

$scriptDirectory = Split-Path -Parent $MyInvocation.MyCommand.Path
$backupScript = Join-Path $scriptDirectory 'Backup-WindowsAppearance.ps1'
$applyScript = Join-Path $scriptDirectory 'Apply-WindowsAppearance.ps1'
$restoreScript = Join-Path $scriptDirectory 'Restore-WindowsAppearance.ps1'
$backupRoot = Join-Path $env:LOCALAPPDATA 'WippixSkin\Backups'

foreach ($requiredScript in @($backupScript, $applyScript, $restoreScript)) {
    if (-not (Test-Path -LiteralPath $requiredScript -PathType Leaf)) {
        throw "A required Wippix installer script is missing: $requiredScript"
    }
}

Write-Output 'Wippix setup: creating a backup of the current Windows appearance...'
$backupOutput = @(& $backupScript -BackupRoot $backupRoot)
$backupLine = $backupOutput | Where-Object { [string]$_ -match '^Appearance backup created: ' } | Select-Object -Last 1

if (-not $backupLine) {
    throw 'The Windows appearance backup did not report a backup file. No Wippix settings were applied.'
}

$backupFile = ([string]$backupLine) -replace '^Appearance backup created: ', ''
if (-not (Test-Path -LiteralPath $backupFile -PathType Leaf)) {
    throw "The backup script reported a file that does not exist: $backupFile. No Wippix settings were applied."
}

Write-Output "Wippix setup: backup saved to $backupFile"
Write-Output 'Wippix setup: applying the initial appearance settings...'

try {
    & $applyScript -BackupFile $backupFile
    Write-Output 'Wippix setup completed. Your original appearance backup is retained for the Revert to Windows 11 option.'
}
catch {
    $installError = $_
    Write-Warning 'Wippix setup did not finish. Attempting to restore the appearance backup automatically...'

    try {
        & $restoreScript -BackupFile $backupFile
        Write-Warning 'The original appearance settings were restored after the installation error.'
    }
    catch {
        Write-Warning "Automatic rollback also failed. Keep this backup file for recovery: $backupFile"
        Write-Warning "Rollback error: $($_.Exception.Message)"
    }

    throw "Wippix setup failed: $($installError.Exception.Message)"
}
