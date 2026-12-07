using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;
using System.Diagnostics;
using System.Drawing;
using System.Runtime.InteropServices;
using System.Text;
using System.Text.Json;

namespace WippixDesktopHost;

internal sealed class DesktopLayerForm : Form
{
    private const int GwlStyle = -16;
    private const long WsChild = 0x40000000L;
    private const long WsPopup = unchecked((long)0x80000000);
    private const long WsVisible = 0x10000000L;
    private const long WsClipSiblings = 0x04000000L;
    private const long WsClipChildren = 0x02000000L;
    private const uint SwpNoActivate = 0x0010;
    private const uint SwpFrameChanged = 0x0020;
    private const uint SwpShowWindow = 0x0040;
    private const uint WmDisplayChange = 0x007E;
    private const int WsExToolWindow = 0x00000080;

    private readonly WebView2 _webView;
    private readonly WindowsSystemBridge _systemBridge = new();
    private bool _attachedToDesktop;
    private bool _taskbarHidden;

    public DesktopLayerForm()
    {
        Text = "Wippix Desktop Layer";
        FormBorderStyle = FormBorderStyle.None;
        ShowInTaskbar = false;
        StartPosition = FormStartPosition.Manual;
        WindowState = FormWindowState.Normal;
        BackColor = Color.Black;
        Bounds = new Rectangle(Point.Empty, Screen.PrimaryScreen?.Bounds.Size ?? new Size(1280, 720));

        _webView = new WebView2
        {
            Dock = DockStyle.Fill,
            DefaultBackgroundColor = Color.Black
        };

        Controls.Add(_webView);
        Shown += OnFirstShown;
    }

    protected override bool ShowWithoutActivation => true;

    protected override CreateParams CreateParams
    {
        get
        {
            var parameters = base.CreateParams;
            parameters.ExStyle |= WsExToolWindow;
            return parameters;
        }
    }

    private async void OnFirstShown(object? sender, EventArgs e)
    {
        Shown -= OnFirstShown;

        try
        {
            await AttachToWindowsDesktopAsync();

            var desktopDirectory = Path.Combine(AppContext.BaseDirectory, "desktop");
            var indexFile = Path.Combine(desktopDirectory, "index.html");

            if (!File.Exists(indexFile))
                throw new FileNotFoundException("The Wippix desktop files are missing.", indexFile);

            var userDataDirectory = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                "WippixSkin",
                "WebView2");

            Directory.CreateDirectory(userDataDirectory);

            var environment = await CoreWebView2Environment.CreateAsync(
                browserExecutableFolder: null,
                userDataFolder: userDataDirectory);

            await _webView.EnsureCoreWebView2Async(environment);

            var core = _webView.CoreWebView2;
            core.AddHostObjectToScript("wippixSystem", _systemBridge);
            core.Settings.AreDefaultContextMenusEnabled = false;
            core.Settings.AreDevToolsEnabled = false;
            core.Settings.IsStatusBarEnabled = false;
            core.Settings.IsZoomControlEnabled = false;
            core.Settings.AreBrowserAcceleratorKeysEnabled = false;

            core.SetVirtualHostNameToFolderMapping(
                "wippix.local",
                desktopDirectory,
                CoreWebView2HostResourceAccessKind.Allow);

            core.NavigationStarting += OnNavigationStarting;
            core.WebMessageReceived += OnWebMessageReceived;
            core.DownloadStarting += (_, args) => args.Cancel = true;
            core.Navigate("https://wippix.local/index.html");
        }
        catch (Exception exception)
        {
            MessageBox.Show(
                "The Wippix desktop layer could not start. Your normal Windows desktop and Explorer remain available.\n\n" +
                exception.Message,
                "Wippix Desktop",
                MessageBoxButtons.OK,
                MessageBoxIcon.Warning);

            Close();
        }
    }


    private void OnWebMessageReceived(object? sender, CoreWebView2WebMessageReceivedEventArgs e)
    {
        try
        {
            using var message = JsonDocument.Parse(e.WebMessageAsJson);
            if (message.RootElement.TryGetProperty("type", out var type) &&
                type.GetString() == "wippix-ready" && !_taskbarHidden && !IsDisposed)
            {
                BeginInvoke(new Action(() => _ = HideTaskbarAfterReadyAsync()));
            }
        }
        catch
        {
            // Ignore unrelated or malformed page messages.
        }
    }

    private async Task HideTaskbarAfterReadyAsync()
    {
        if (_taskbarHidden || IsDisposed)
            return;

        Process? watchdog = null;
        try
        {
            var startInfo = new ProcessStartInfo(Application.ExecutablePath,
                $"--restore-taskbar-on-exit {Environment.ProcessId}")
            {
                UseShellExecute = false,
                CreateNoWindow = true,
                WindowStyle = ProcessWindowStyle.Hidden
            };
            watchdog = Process.Start(startInfo);
            if (watchdog is null)
                throw new InvalidOperationException("The taskbar recovery monitor could not be started.");

            await Task.Delay(350);
            watchdog.Refresh();
            if (watchdog.HasExited)
                throw new InvalidOperationException("The taskbar recovery monitor did not stay running.");

            if (TaskbarController.SetVisible(false) == 0)
                throw new InvalidOperationException("Windows did not expose its taskbar window to Wippix.");

            _taskbarHidden = true;
        }
        catch (Exception exception)
        {
            TaskbarController.SetVisible(true);
            if (watchdog is { HasExited: false })
            {
                try { watchdog.Kill(); } catch { }
            }

            MessageBox.Show(
                "Wippix loaded, but it could not safely take over the Windows taskbar. The Windows taskbar has been left visible.\n\n" +
                exception.Message,
                "Wippix Desktop",
                MessageBoxButtons.OK,
                MessageBoxIcon.Information);
        }
    }

    protected override void OnFormClosed(FormClosedEventArgs e)
    {
        if (_taskbarHidden)
        {
            TaskbarController.SetVisible(true);
            _taskbarHidden = false;
        }

        base.OnFormClosed(e);
    }

    private static void OnNavigationStarting(object? sender, CoreWebView2NavigationStartingEventArgs e)
    {
        if (!Uri.TryCreate(e.Uri, UriKind.Absolute, out var uri))
        {
            e.Cancel = true;
            return;
        }

        if (uri.Scheme == Uri.UriSchemeHttps &&
            uri.Host.Equals("wippix.local", StringComparison.OrdinalIgnoreCase))
            return;

        e.Cancel = true;

        if (uri.Scheme == Uri.UriSchemeHttps || uri.Scheme == Uri.UriSchemeHttp)
        {
            try
            {
                Process.Start(new ProcessStartInfo(uri.AbsoluteUri) { UseShellExecute = true });
            }
            catch
            {
                // A failed external launch must not interrupt the desktop renderer.
            }
        }
    }

    private async Task AttachToWindowsDesktopAsync()
    {
        var progman = IntPtr.Zero;

        // Explorer may still be starting when Windows launches the per-user startup entry.
        for (var attempt = 0; attempt < 20 && progman == IntPtr.Zero; attempt++)
        {
            progman = FindWindow("Progman", null);
            if (progman == IntPtr.Zero)
                await Task.Delay(500);
        }

        if (progman == IntPtr.Zero)
            throw new InvalidOperationException("Windows did not expose the desktop host window after waiting for Explorer to start.");

        var style = GetWindowLongPtr(Handle, GwlStyle).ToInt64();
        style &= ~WsPopup;
        style |= WsChild | WsVisible | WsClipSiblings | WsClipChildren;
        SetWindowLongPtr(Handle, GwlStyle, new IntPtr(style));

        SetParent(Handle, progman);

        var size = Screen.PrimaryScreen?.Bounds.Size ?? SystemInformation.PrimaryMonitorSize;
        if (!SetWindowPos(
                Handle,
                new IntPtr(0),
                0,
                0,
                size.Width,
                size.Height,
                SwpNoActivate | SwpFrameChanged | SwpShowWindow))
            throw new InvalidOperationException("Windows refused to attach the Wippix desktop layer.");

        _attachedToDesktop = true;
    }

    protected override void WndProc(ref Message message)
    {
        base.WndProc(ref message);

        if (message.Msg == WmDisplayChange && _attachedToDesktop && !IsDisposed)
        {
            BeginInvoke(new Action(() =>
            {
                var size = Screen.PrimaryScreen?.Bounds.Size ?? SystemInformation.PrimaryMonitorSize;
                SetWindowPos(
                    Handle,
                    new IntPtr(0),
                    0,
                    0,
                    size.Width,
                    size.Height,
                    SwpNoActivate | SwpShowWindow);
            }));
        }
    }

    [DllImport("user32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    private static extern IntPtr FindWindow(string className, string? windowName);

    [DllImport("user32.dll", SetLastError = true)]
    private static extern IntPtr SetParent(IntPtr child, IntPtr newParent);

    [DllImport("user32.dll", EntryPoint = "GetWindowLongPtrW", SetLastError = true)]
    private static extern IntPtr GetWindowLongPtr(IntPtr window, int index);

    [DllImport("user32.dll", EntryPoint = "SetWindowLongPtrW", SetLastError = true)]
    private static extern IntPtr SetWindowLongPtr(IntPtr window, int index, IntPtr value);

    [DllImport("user32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool SetWindowPos(
        IntPtr window,
        IntPtr insertAfter,
        int x,
        int y,
        int width,
        int height,
        uint flags);
}

internal static class TaskbarController
{
    private const int SwHide = 0;
    private const int SwShow = 5;

    public static int SetVisible(bool visible)
    {
        var targetClasses = new HashSet<string>(StringComparer.Ordinal)
        {
            "Shell_TrayWnd",
            "Shell_SecondaryTrayWnd"
        };
        var count = 0;
        EnumWindows((window, _) =>
        {
            var className = new StringBuilder(128);
            if (GetClassName(window, className, className.Capacity) > 0 &&
                targetClasses.Contains(className.ToString()))
            {
                ShowWindow(window, visible ? SwShow : SwHide);
                count++;
            }
            return true;
        }, IntPtr.Zero);
        return count;
    }

    [DllImport("user32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool EnumWindows(EnumWindowsCallback callback, IntPtr lParam);

    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    private static extern int GetClassName(IntPtr window, StringBuilder className, int maxCount);

    [DllImport("user32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool ShowWindow(IntPtr window, int command);

    private delegate bool EnumWindowsCallback(IntPtr window, IntPtr lParam);
}

internal static class TaskbarRecoveryWatchdog
{
    public static void Run(int hostProcessId)
    {
        try
        {
            using var host = Process.GetProcessById(hostProcessId);
            host.WaitForExit();
        }
        catch
        {
            // If the host already exited, restore the taskbar immediately.
        }
        finally
        {
            TaskbarController.SetVisible(true);
        }
    }
}

