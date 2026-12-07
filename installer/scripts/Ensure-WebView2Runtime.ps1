param(
    [Parameter(Mandatory = $true)]
    [string]$BootstrapperPath
)

$ErrorActionPreference = 'Stop'
$logDirectory = Join-Path $env:LOCALAPPDATA 'WippixSkin\Logs'
$logPath = Join-Path $logDirectory 'webview2-install.log'

function Write-Log {
    param([string]$Message)
    $line = "$(Get-Date -Format 'yyyy-MM-dd HH:mm:ss') $Message"
    Add-Content -LiteralPath $logPath -Value $line
}

function Test-WebView2Runtime {
    $registryRoots = @(
        'HKLM:\SOFTWARE\Microsoft\EdgeUpdate\Clients',
        'HKLM:\SOFTWARE\WOW6432Node\Microsoft\EdgeUpdate\Clients',
        'HKCU:\SOFTWARE\Microsoft\EdgeUpdate\Clients'
    )

    foreach ($root in $registryRoots) {
        if (Test-Path -LiteralPath $root) {
            $clients = Get-ChildItem -LiteralPath $root -ErrorAction SilentlyContinue
            foreach ($client in $clients) {
                $properties = Get-ItemProperty -LiteralPath $client.PSPath -ErrorAction SilentlyContinue
                if ($properties.name -match 'WebView2 Runtime' -and
                    $properties.pv -and $properties.pv -ne '0.0.0.0') {
                    return $true
                }
            }
        }
    }

    $programFilesX86 = [Environment]::GetEnvironmentVariable('ProgramFiles(x86)')
    $roots = @(
        (Join-Path $programFilesX86 'Microsoft\EdgeWebView\Application'),
        (Join-Path $env:ProgramFiles 'Microsoft\EdgeWebView\Application'),
        (Join-Path $env:LOCALAPPDATA 'Microsoft\EdgeWebView\Application')
    ) | Where-Object { $_ -and (Test-Path -LiteralPath $_) }

    foreach ($root in $roots) {
        $runtime = Get-ChildItem -LiteralPath $root -Directory -ErrorAction SilentlyContinue |
            Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName 'msedgewebview2.exe') } |
            Select-Object -First 1
        if ($runtime) { return $true }
    }

    return $false
}

try {
    New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null
    Write-Log 'Starting WebView2 prerequisite check.'

    if (Test-WebView2Runtime) {
        Write-Log 'A WebView2 Runtime installation was detected. Skipping bootstrapper.'
        exit 0
    }

    if (-not (Test-Path -LiteralPath $BootstrapperPath)) {
        throw "WebView2 bootstrapper was not found: $BootstrapperPath"
    }

    Write-Log 'No existing WebView2 Runtime detected. Launching Microsoft bootstrapper.'
    $process = Start-Process -FilePath $BootstrapperPath -ArgumentList '/silent', '/install' -Wait -PassThru
    Write-Log "WebView2 bootstrapper exit code: $($process.ExitCode)"

    if ($process.ExitCode -eq 0 -or $process.ExitCode -eq 3010) {
        exit 0
    }

    if (Test-WebView2Runtime) {
        Write-Log 'Runtime is present after bootstrapper exit; treating prerequisite as satisfied.'
        exit 0
    }

    throw "Microsoft WebView2 bootstrapper failed with exit code $($process.ExitCode)."
}
catch {
    try {
        New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null
        Write-Log "ERROR: $($_.Exception.Message)"
    } catch {}
    Write-Error $_.Exception.Message
    exit 1
}
