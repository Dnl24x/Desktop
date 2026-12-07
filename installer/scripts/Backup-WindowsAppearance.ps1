# Back up only the Windows appearance values Wippix plans to modify.
# This script does not change Windows settings and does not require elevation.

[CmdletBinding()]
param(
    [string]$BackupRoot = (Join-Path $env:LOCALAPPDATA 'WippixSkin\Backups')
)

$ErrorActionPreference = 'Stop'

$allowedValues = @(
    @{ SubKey = 'Software\Microsoft\Windows\CurrentVersion\Themes\Personalize'; Name = 'AppsUseLightTheme' },
    @{ SubKey = 'Software\Microsoft\Windows\CurrentVersion\Themes\Personalize'; Name = 'SystemUsesLightTheme' },
    @{ SubKey = 'Software\Microsoft\Windows\CurrentVersion\Themes\Personalize'; Name = 'EnableTransparency' },
    @{ SubKey = 'Control Panel\Desktop'; Name = 'WallPaper' },
    @{ SubKey = 'Control Panel\Desktop'; Name = 'WallpaperStyle' },
    @{ SubKey = 'Control Panel\Desktop'; Name = 'TileWallpaper' },
    @{ SubKey = 'Software\Microsoft\Windows\DWM'; Name = 'ColorizationColor' },
    @{ SubKey = 'Software\Microsoft\Windows\DWM'; Name = 'ColorizationAfterglow' },
    @{ SubKey = 'Software\Microsoft\Windows\DWM'; Name = 'ColorizationColorBalance' },
    @{ SubKey = 'Software\Microsoft\Windows\DWM'; Name = 'EnableAeroPeek' },
    @{ SubKey = 'Software\Microsoft\Windows\CurrentVersion\Run'; Name = 'WippixDesktop' }
)

$timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$backupDirectory = Join-Path $BackupRoot $timestamp
New-Item -ItemType Directory -Path $backupDirectory -Force | Out-Null

$registryEntries = foreach ($item in $allowedValues) {
    $key = [Microsoft.Win32.Registry]::CurrentUser.OpenSubKey($item.SubKey, $false)
    $keyWasPresent = $null -ne $key
    $valueWasPresent = $false
    $value = $null
    $kind = $null

    if ($keyWasPresent) {
        try {
            $valueWasPresent = $key.GetValueNames() -contains $item.Name
            if ($valueWasPresent) {
                $kind = $key.GetValueKind($item.Name).ToString()
                $value = $key.GetValue($item.Name, $null, [Microsoft.Win32.RegistryValueOptions]::DoNotExpandEnvironmentNames)
            }
        }
        finally {
            $key.Dispose()
        }
    }

    [pscustomobject]@{
        SubKey = $item.SubKey
        Name = $item.Name
        KeyWasPresent = $keyWasPresent
        ValueWasPresent = $valueWasPresent
        Kind = $kind
        Value = $value
    }
}

$wallpaperEntry = $registryEntries | Where-Object {
    $_.SubKey -eq 'Control Panel\Desktop' -and $_.Name -eq 'WallPaper'
} | Select-Object -First 1

$wallpaperBackup = $null
if ($wallpaperEntry.ValueWasPresent -and $wallpaperEntry.Value -and (Test-Path -LiteralPath $wallpaperEntry.Value -PathType Leaf)) {
    $extension = [IO.Path]::GetExtension([string]$wallpaperEntry.Value)
    if (-not $extension -or $extension.Length -gt 12) { $extension = '.img' }
    $wallpaperBackup = Join-Path $backupDirectory ('original-wallpaper' + $extension)
    Copy-Item -LiteralPath $wallpaperEntry.Value -Destination $wallpaperBackup
}

$document = [pscustomobject]@{
    FormatVersion = 1
    Product = 'Wippix Desktop Skin'
    CreatedAt = (Get-Date).ToString('o')
    Registry = @($registryEntries)
    OriginalWallpaperPath = if ($wallpaperEntry.ValueWasPresent) { [string]$wallpaperEntry.Value } else { $null }
    WallpaperBackupPath = $wallpaperBackup
}

$backupFile = Join-Path $backupDirectory 'windows-appearance-backup.json'
$document | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath $backupFile -Encoding UTF8

Write-Output "Appearance backup created: $backupFile"
