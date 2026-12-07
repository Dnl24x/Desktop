# Preflight check for the Wippix Windows desktop host.
# This checks the declared Windows 11 baseline; it cannot certify runtime behaviour.

$ErrorActionPreference = 'Stop'

try {
    if (-not [Environment]::Is64BitOperatingSystem) {
        throw 'Wippix currently requires 64-bit Windows.'
    }

    $os = Get-CimInstance -ClassName Win32_OperatingSystem -ErrorAction Stop
    if ([int]$os.ProductType -ne 1) {
        throw 'Wippix requires a Windows client edition, not Windows Server.'
    }

    $build = [int]$os.BuildNumber
    if ($build -lt 22000) {
        throw "Wippix requires Windows 11. Detected OS build: $build."
    }

    $currentVersion = Get-ItemProperty -LiteralPath 'HKLM:\SOFTWARE\Microsoft\Windows NT\CurrentVersion' -ErrorAction Stop
    $displayVersion = [string]$currentVersion.DisplayVersion
    $ubr = [int]$currentVersion.UBR

    Write-Output "Detected Windows build: $build.$ubr"
    Write-Output "Detected Windows display version: $displayVersion"

    if ($displayVersion -eq '26H2' -and $build -ge 26300) {
        Write-Output 'Windows 11 26H2 detected. The OS meets the Wippix Windows 11 baseline.'
    }
    else {
        Write-Warning 'Windows 11 detected, but this is not identified as Windows 11 26H2. Runtime compatibility is not confirmed.'
    }

    Write-Output 'WIPPIX_COMPATIBILITY_CHECK_PASSED'
    exit 0
}
catch {
    Write-Error $_.Exception.Message
    exit 1
}
