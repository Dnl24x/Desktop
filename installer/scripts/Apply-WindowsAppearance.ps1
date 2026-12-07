# Apply the initial Wippix appearance using only backed-up, per-user settings.
# This script does not replace Explorer or modify Windows services, security, or system files.

[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [ValidateScript({ Test-Path -LiteralPath $_ -PathType Leaf })]
    [string]$BackupFile,

    [Parameter(Mandatory = $true)]
    [ValidateScript({ Test-Path -LiteralPath $_ -PathType Leaf })]
    [string]$HostExecutablePath
)

$ErrorActionPreference = 'Stop'

$targetValues = @(
    @{ SubKey = 'Software\Microsoft\Windows\CurrentVersion\Themes\Personalize'; Name = 'AppsUseLightTheme'; Value = 0 },
    @{ SubKey = 'Software\Microsoft\Windows\CurrentVersion\Themes\Personalize'; Name = 'SystemUsesLightTheme'; Value = 0 },
    @{ SubKey = 'Software\Microsoft\Windows\CurrentVersion\Themes\Personalize'; Name = 'EnableTransparency'; Value = 1 },
    @{ SubKey = 'Software\Microsoft\Windows\CurrentVersion\Run'; Name = 'WippixDesktop'; Value = '"' + $HostExecutablePath + '"' }
)

$allowedNames = @{
    'Software\Microsoft\Windows\CurrentVersion\Themes\Personalize' = @('AppsUseLightTheme', 'SystemUsesLightTheme', 'EnableTransparency')
    'Control Panel\Desktop' = @('WallPaper', 'WallpaperStyle', 'TileWallpaper')
    'Software\Microsoft\Windows\DWM' = @('ColorizationColor', 'ColorizationAfterglow', 'ColorizationColorBalance', 'EnableAeroPeek')
    'Software\Microsoft\Windows\CurrentVersion\Run' = @('WippixDesktop')
}

$backup = Get-Content -LiteralPath $BackupFile -Raw | ConvertFrom-Json
if ($backup.FormatVersion -ne 1 -or $backup.Product -ne 'Wippix Desktop Skin' -or $null -eq $backup.Registry) {
    throw 'A valid Wippix appearance backup is required before applying settings.'
}

foreach ($entry in $backup.Registry) {
    $subKey = [string]$entry.SubKey
    $name = [string]$entry.Name
    if (-not $allowedNames.ContainsKey($subKey) -or $allowedNames[$subKey] -notcontains $name) {
        throw "Backup contains an unexpected registry value: $subKey\$name"
    }
}

foreach ($target in $targetValues) {
    $wasBackedUp = @($backup.Registry | Where-Object {
        $_.SubKey -eq $target.SubKey -and $_.Name -eq $target.Name
    }).Count -eq 1

    if (-not $wasBackedUp) {
        throw "The required setting was not included in the backup: $($target.SubKey)\$($target.Name)"
    }
}

foreach ($target in $targetValues) {
    $key = [Microsoft.Win32.Registry]::CurrentUser.CreateSubKey($target.SubKey)
    if ($null -eq $key) {
        throw "Could not open the current-user registry key: $($target.SubKey)"
    }

    try {
        if ($target.Value -is [string]) {
            $key.SetValue($target.Name, [string]$target.Value, [Microsoft.Win32.RegistryValueKind]::String)
        }
        else {
            $key.SetValue($target.Name, [int]$target.Value, [Microsoft.Win32.RegistryValueKind]::DWord)
        }
    }
    finally {
        $key.Dispose()
    }
}

Write-Output 'Wippix appearance settings applied and the desktop renderer registered to start at sign-in.'
Write-Output 'Windows may require the user to sign out and back in before every visual change is reflected.'
