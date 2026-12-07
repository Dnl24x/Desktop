# Wippix installation orchestration.
# The first installation saves the user's original appearance; later installs reuse that baseline.
# Run in the signed-in user's context. Administrator privileges are not required.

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
$stateDirectory = Join-Path $env:LOCALAPPDATA 'WippixSkin'
$stateFile = Join-Path $stateDirectory 'installation.json'
$hostExecutablePath = Join-Path (Split-Path -Parent $scriptDirectory) 'WippixDesktopHost.exe'

foreach ($requiredScript in @($backupScript, $applyScript, $restoreScript)) {
    if (-not (Test-Path -LiteralPath $requiredScript -PathType Leaf)) {
        throw "A required Wippix installer script is missing: $requiredScript"
    }
}

if (-not (Test-Path -LiteralPath $hostExecutablePath -PathType Leaf)) {
    throw "The Wippix desktop renderer is missing: $hostExecutablePath"
}

$backupFile = $null
$createdState = $false

if (Test-Path -LiteralPath $stateFile -PathType Leaf) {
    $state = Get-Content -LiteralPath $stateFile -Raw | ConvertFrom-Json
    if ($state.Product -ne 'Wippix Desktop Skin' -or $state.FormatVersion -ne 1 -or
        -not $state.BackupFile -or -not (Test-Path -LiteralPath ([string]$state.BackupFile) -PathType Leaf)) {
        throw 'An existing Wippix installation record is invalid or its backup is missing. It was not overwritten.'
    }

    $backupFile = [string]$state.BackupFile
    Write-Output "Wippix setup: reusing the original Windows appearance backup: $backupFile"
}
else {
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

    New-Item -ItemType Directory -Path $stateDirectory -Force | Out-Null
    $state = [pscustomobject]@{
        FormatVersion = 1
        Product = 'Wippix Desktop Skin'
        InstalledAt = (Get-Date).ToString('o')
        BackupFile = $backupFile
    }
    $temporaryState = "$stateFile.tmp"
    $state | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath $temporaryState -Encoding UTF8
    Move-Item -LiteralPath $temporaryState -Destination $stateFile -Force
    $createdState = $true
    Write-Output "Wippix setup: original appearance backup saved to $backupFile"
}

Write-Output 'Wippix setup: applying the initial appearance settings...'

try {
    & $applyScript -BackupFile $backupFile -HostExecutablePath $hostExecutablePath
    Write-Output 'Wippix setup completed. The original appearance backup is retained for Revert to Windows 11.'
}
catch {
    $installError = $_
    Write-Warning 'Wippix setup did not finish. Attempting to restore the saved Windows appearance...'

    try {
        & $restoreScript -BackupFile $backupFile
        if ($createdState -and (Test-Path -LiteralPath $stateFile -PathType Leaf)) {
            Remove-Item -LiteralPath $stateFile -Force
        }
        Write-Warning 'The original appearance settings were restored after the installation error.'
    }
    catch {
        Write-Warning "Automatic rollback also failed. Keep this backup file for recovery: $backupFile"
        Write-Warning "Rollback error: $($_.Exception.Message)"
    }

    throw "Wippix setup failed: $($installError.Exception.Message)"
}
