# Wippix Desktop — Native Windows app test

This milestone wraps the existing Wippix frontend in a native Tauri 2 window. It does **not** replace Explorer, change the Windows shell, or alter Windows sign-in settings.

## Requirements

- Windows 10 or 11
- Node.js LTS and npm
- Rust stable with the MSVC toolchain (install using rustup)
- Microsoft Edge WebView2 Runtime (normally already present on Windows 11)
- Tauri CLI 2: install once with `cargo install tauri-cli --version "^2" --locked`

## First-time setup

Open PowerShell in the repository folder:

```powershell
npm install
rustup default stable-x86_64-pc-windows-msvc
cargo tauri info
```

If the Rust MSVC build tools are missing, install the Visual Studio Build Tools C++ workload before continuing.

## Run Wippix in its native desktop window

```powershell
npm run tauri:dev
```

Tauri starts the existing local frontend server on port 3000 and opens Wippix in a standalone WebView2 window. The normal browser-based Website Test Hub workflow remains separate.

## Build the Windows installer

```powershell
npm run build
```

This runs JavaScript syntax checks and then asks Tauri to create Windows installer bundles under `src-tauri/target/release/bundle/`.

## Current limitations

- This is an installed desktop application proof of concept, **not yet an Explorer replacement or Windows shell**.
- The native Rust host currently has no Windows system-control commands.
- Wi-Fi, Bluetooth, volume, brightness, native file operations, running-process information and window management are not connected yet.
- The frontend still uses browser storage and simulated system controls.
- Installer branding icons and signing still need to be added before a public beta.
- Do not enable shell replacement or change Windows startup shell settings during this milestone.

## Recovery

Closing the Wippix window returns to the ordinary Windows desktop. Explorer and Windows startup settings are not modified by this prototype.
