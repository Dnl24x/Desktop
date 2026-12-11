# Desktop Tauri test (Windows 11)

This adds a separate native desktop-app wrapper around the existing Desktop frontend. It does **not** replace Explorer, change the Windows shell, or alter startup settings.

## Requirements

- Windows 10/11
- Node.js LTS (includes npm)
- Rust stable (install using rustup)
- Microsoft Edge WebView2 Runtime (normally already present on Windows 11)

## Run the development build

Open PowerShell in the repository folder and run:

```powershell
npm install
npm run dev
```

The first run compiles the Rust/Tauri host and can take a few minutes. A Desktop window should open separately from the normal Windows desktop.

## Build an installer

After the development test works:

```powershell
npm run build
```

Tauri will create Windows installer output under `src-tauri/target/release/bundle/` (NSIS and/or MSI).

## Notes

- This is an isolated proof of concept; it does not enable Windows shell replacement.
- Existing HTML, CSS, JavaScript and WebGL glass rendering remain the frontend.
- Native Windows controls (Wi-Fi, volume, brightness, file operations, etc.) are not connected yet.
- The current frontend uses browser APIs such as localStorage and timers; these continue to run inside WebView2.
