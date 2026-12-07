# Create a Windows System Restore point before Wippix changes appearance settings.
# This script is intentionally run through UAC by the installer.
$ErrorActionPreference = 'Stop'

try {
    $identity = [Security.Principal.WindowsIdentity]::GetCurrent()
    $principal = New-Object Security.Principal.WindowsPrincipal($identity)
    if (-not $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
        throw 'Administrator approval is required to create a Windows System Restore point.'
    }

    $os = Get-CimInstance -ClassName Win32_OperatingSystem -ErrorAction Stop
    if ([int]$os.ProductType -ne 1 -or [int]$os.BuildNumber -lt 22000) {
        throw 'A supported Windows 11 client installation is required.'
    }

    Checkpoint-Computer -Description 'Before Wippix Desktop Skin installation' -RestorePointType 'APPLICATION_INSTALL' -ErrorAction Stop

    Write-Output 'WIPPIX_SYSTEM_RESTORE_POINT_CREATED'
    exit 0
}
catch {
    Write-Error ("Windows could not create the required System Restore point: " + $_.Exception.Message)
    Write-Error 'System Protection may be disabled, or Windows may have reached its restore-point creation frequency limit.'
    exit 1
}
