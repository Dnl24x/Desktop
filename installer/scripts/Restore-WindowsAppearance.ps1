# Restore only the appearance values captured by Backup-WindowsAppearance.ps1.
# No Explorer shell, Windows security, services, or system applications are modified.

[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [ValidateScript({ Test-Path -LiteralPath $_ -PathType Leaf })]
    [string]$BackupFile
)

$ErrorActionPreference = 'Stop'

$allowedNames = @{
    'Software\Microsoft\Windows\CurrentVersion\Themes\Personalize' = @('AppsUseLightTheme', 'SystemUsesLightTheme', 'EnableTransparency')
    'Control Panel\Desktop' = @('WallPaper', 'WallpaperStyle', 'TileWallpaper')
    'Software\Microsoft\Windows\DWM' = @('ColorizationColor', 'ColorizationAfterglow', 'ColorizationColorBalance', 'EnableAeroPeek')
}

$backup = Get-Content -LiteralPath $BackupFile -Raw | ConvertFrom-Json
if ($backup.FormatVersion -ne 1 -or $backup.Product -ne 'Wippix Desktop Skin' -or $null -eq $backup.Registry) {
    throw 'This is not a supported Wippix appearance backup.'
}

foreach ($entry in $backup.Registry) {
    if (-not $allowedNames.ContainsKey([string]$entry.SubKey) -or $allowedNames[[string]$entry.SubKey] -notcontains [string]$entry.Name) {
        throw "Backup contains an unexpected registry value: $($entry.SubKey)\$($entry.Name)"
    }
}

foreach ($entry in $backup.Registry) {
    $subKey = [string]$entry.SubKey
    $name = [string]$entry.Name
    $key = [Microsoft.Win32.Registry]::CurrentUser.OpenSubKey($subKey, $true)

    if ($entry.ValueWasPresent) {
        if ($null -eq $key) {
            $key = [Microsoft.Win32.Registry]::CurrentUser.CreateSubKey($subKey)
        }

        try {
            $kind = [Microsoft.Win32.RegistryValueKind][Enum]::Parse([Microsoft.Win32.RegistryValueKind], [string]$entry.Kind)
            $value = $entry.Value

            switch ($kind) {
                DWord { $value = [int]$value }
                QWord { $value = [long]$value }
                MultiString { $value = [string[]]$value }
                Binary { $value = [byte[]]$value }
                String { $value = [string]$value }
                ExpandString { $value = [string]$value }
            }

            $key.SetValue($name, $value, $kind)
        }
        finally {
            $key.Dispose()
        }
    }
    elseif ($null -ne $key) {
        try {
            if ($key.GetValueNames() -contains $name) {
                $key.DeleteValue($name, $false)
            }
        }
        finally {
            $key.Dispose()
        }
    }
}

if ($backup.WallpaperBackupPath -and $backup.OriginalWallpaperPath -and
    (Test-Path -LiteralPath $backup.WallpaperBackupPath -PathType Leaf)) {
    $originalDirectory = Split-Path -Parent ([string]$backup.OriginalWallpaperPath)
    if (Test-Path -LiteralPath $originalDirectory -PathType Container) {
        Copy-Item -LiteralPath $backup.WallpaperBackupPath -Destination ([string]$backup.OriginalWallpaperPath) -Force
    }
}

# Ask Windows to refresh per-user appearance settings.
if (-not ('Wippix.NativeMethods' -as [type])) {
    Add-Type -Namespace Wippix -Name NativeMethods -MemberDefinition @'
[System.Runtime.InteropServices.DllImport("user32.dll", SetLastError = true)]
public static extern bool SystemParametersInfo(int action, int param, System.IntPtr value, int winIni);
'@
}
[void][Wippix.NativeMethods]::SystemParametersInfo(0x0014, 0, [IntPtr]::Zero, 0x01 -bor 0x02)

Write-Output 'Windows appearance settings have been restored from the selected Wippix backup.'
