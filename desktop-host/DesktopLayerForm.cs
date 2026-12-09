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
    private readonly System.Windows.Forms.Timer _desktopIntegrationTimer = new() { Interval = 2000 };
    private bool _attachedToDesktop;
    private bool _taskbarHidden;
    private Rectangle _originalWorkArea;
    private bool _workAreaCaptured;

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
            if (!TaskbarController.TryGetWorkArea(out _originalWorkArea))
                throw new InvalidOperationException("Windows did not return the original desktop work area.");
            _workAreaCaptured = true;

            var startInfo = new ProcessStartInfo(Application.ExecutablePath,
                $"--restore-taskbar-on-exit {Environment.ProcessId} {_originalWorkArea.Left} {_originalWorkArea.Top} {_originalWorkArea.Right} {_originalWorkArea.Bottom}")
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

            var fullScreen = Screen.PrimaryScreen?.Bounds ?? SystemInformation.VirtualScreen;
            if (!TaskbarController.SetWorkArea(fullScreen))
                throw new InvalidOperationException("Windows refused to expand the desktop work area.");

            // Resize only maximized top-level app windows that still end at the
            // old taskbar boundary. Async positioning avoids blocking Wippix's UI
            // thread and does not restore/minimize/re-maximize the user's windows.
            TaskbarController.ExpandMaximizedWindows(_originalWorkArea, fullScreen);

            if (TaskbarController.SetVisible(false) == 0)
                throw new InvalidOperationException("Windows did not expose its taskbar window to Wippix.");

            _taskbarHidden = true;
            _desktopIntegrationTimer.Tick += (_, _) => MaintainDesktopIntegration();
            _desktopIntegrationTimer.Start();

        }
        catch (Exception exception)
        {
            if (_workAreaCaptured)
                TaskbarController.SetWorkArea(_originalWorkArea);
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

    private void MaintainDesktopIntegration()
    {
        if (!_taskbarHidden || IsDisposed || !IsHandleCreated)
            return;

        var fullScreen = Screen.PrimaryScreen?.Bounds ?? SystemInformation.VirtualScreen;
        if (!TaskbarController.TryGetWorkArea(out var currentWorkArea) ||
            currentWorkArea != fullScreen)
        {
            TaskbarController.SetWorkArea(fullScreen);
        }

        // Recheck against the original taskbar edge, not the already-expanded
        // work area. This catches maximized windows that retained their old
        // visible bottom edge after the first work-area change.
        if (_workAreaCaptured)
            TaskbarController.ExpandMaximizedWindows(_originalWorkArea, fullScreen);

        // Only issue SW_HIDE if Explorer actually made a taskbar window visible.
        TaskbarController.SetVisible(false);
    }

    protected override void OnFormClosed(FormClosedEventArgs e)
    {
        _desktopIntegrationTimer.Stop();
        _desktopIntegrationTimer.Dispose();
        if (_workAreaCaptured)
        {
            TaskbarController.SetWorkArea(_originalWorkArea);
            _workAreaCaptured = false;
        }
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
                var bounds = Screen.PrimaryScreen?.Bounds ?? new Rectangle(Point.Empty, SystemInformation.PrimaryMonitorSize);
                SetWindowPos(
                    Handle,
                    new IntPtr(0),
                    bounds.Left,
                    bounds.Top,
                    bounds.Width,
                    bounds.Height,
                    SwpNoActivate | SwpShowWindow);
                if (_taskbarHidden)
                    TaskbarController.SetWorkArea(bounds);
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
    private const uint SpiGetWorkArea = 0x0030;
    private const uint SpiSetWorkArea = 0x002F;
    private const uint SpifSendChange = 0x0002;
    private const uint WmSettingChange = 0x001A;
    private const uint SmtoAbortIfHung = 0x0002;

    public static bool TryGetWorkArea(out Rectangle area)
    {
        area = Rectangle.Empty;
        if (!SystemParametersInfoGetWorkArea(SpiGetWorkArea, 0, out NativeRect rect, 0))
            return false;
        area = Rectangle.FromLTRB(rect.Left, rect.Top, rect.Right, rect.Bottom);
        return area.Width > 0 && area.Height > 0;
    }

    public static bool SetWorkArea(Rectangle area)
    {
        if (area.Width <= 0 || area.Height <= 0)
            return false;
        var rect = new NativeRect { Left = area.Left, Top = area.Top, Right = area.Right, Bottom = area.Bottom };
        if (!SystemParametersInfoSetWorkArea(SpiSetWorkArea, 0, ref rect, SpifSendChange))
            return false;
        var settingName = Marshal.StringToHGlobalUni("WorkArea");
        try
        {
            SendMessageTimeout(new IntPtr(0xffff), WmSettingChange, IntPtr.Zero,
                settingName, SmtoAbortIfHung, 1000, out _);
        }
        finally { Marshal.FreeHGlobal(settingName); }
        return true;
    }

    public static int ExpandMaximizedWindows(Rectangle previousWorkArea, Rectangle fullScreen)
    {
        var extraHeight = fullScreen.Bottom - previousWorkArea.Bottom;
        if (extraHeight <= 0)
            return 0;

        var adjusted = 0;
        EnumWindows((window, _) =>
        {
            if (!IsWindowVisible(window) || !IsZoomed(window))
                return true;

            var className = new StringBuilder(128);
            if (GetClassName(window, className, className.Capacity) > 0)
            {
                var name = className.ToString();
                if (name is "Progman" or "WorkerW" or "Shell_TrayWnd" or "Shell_SecondaryTrayWnd")
                    return true;
            }

            // GetWindowRect includes invisible resize borders and is DPI-virtualized.
            // DWM_EXTENDED_FRAME_BOUNDS gives the actual visible frame in screen pixels.
            if (!TryGetVisibleFrameBounds(window, out var bounds))
                return true;

            // DWM visible bounds are used only to detect the old taskbar edge.
            // SetWindowPos must receive GetWindowRect's outer bounds, including
            // invisible resize borders. Passing DWM bounds here can leave a
            // visible strip at the bottom of maximized Chrome windows.
            if (Math.Abs(bounds.Bottom - previousWorkArea.Bottom) > 16 ||
                bounds.Top < fullScreen.Top ||
                bounds.Top >= fullScreen.Bottom)
                return true;

            if (!GetWindowRect(window, out var outerRect))
                return true;

            var outer = Rectangle.FromLTRB(outerRect.Left, outerRect.Top, outerRect.Right, outerRect.Bottom);
            var extraHeight = fullScreen.Bottom - previousWorkArea.Bottom;
            var targetHeight = outer.Height + extraHeight;
            if (targetHeight <= outer.Height)
                return true;

            const uint flags = 0x0004 /* SWP_NOZORDER */ |
                               0x0010 /* SWP_NOACTIVATE */ |
                               0x0020 /* SWP_FRAMECHANGED */ |
                               0x0200 /* SWP_NOOWNERZORDER */ |
                               0x4000 /* SWP_ASYNCWINDOWPOS */;
            if (SetWindowPos(window, IntPtr.Zero, outer.Left, outer.Top,
                outer.Width, targetHeight, flags))
                adjusted++;

            return true;
        }, IntPtr.Zero);

        return adjusted;
    }

    public static int SetVisible(bool visible)
    {
        // Find taskbar windows by class instead of enumerating every top-level
        // application window on each desktop-integration timer tick.
        var count = 0;
        foreach (var className in new[] { "Shell_TrayWnd", "Shell_SecondaryTrayWnd" })
        {
            var previous = IntPtr.Zero;
            while (true)
            {
                var window = FindWindowEx(IntPtr.Zero, previous, className, null);
                if (window == IntPtr.Zero)
                    break;

                previous = window;
                if (IsWindowVisible(window) != visible)
                    ShowWindow(window, visible ? SwShow : SwHide);
                count++;
            }
        }
        return count;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct NativeRect { public int Left; public int Top; public int Right; public int Bottom; }

    [DllImport("user32.dll", EntryPoint = "SystemParametersInfoW", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool SystemParametersInfoGetWorkArea(uint action, uint param, out NativeRect value, uint flags);

    [DllImport("user32.dll", EntryPoint = "SystemParametersInfoW", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool SystemParametersInfoSetWorkArea(uint action, uint param, ref NativeRect value, uint flags);

    [DllImport("user32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    private static extern IntPtr SendMessageTimeout(IntPtr window, uint message, IntPtr wParam, IntPtr lParam, uint flags, uint timeout, out IntPtr result);

    [DllImport("user32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool EnumWindows(EnumWindowsCallback callback, IntPtr lParam);

    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    private static extern int GetClassName(IntPtr window, StringBuilder className, int maxCount);

    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    private static extern IntPtr FindWindowEx(IntPtr parent, IntPtr childAfter, string className, string? windowName);

    [DllImport("user32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool ShowWindow(IntPtr window, int command);

    [DllImport("user32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool IsWindowVisible(IntPtr window);

    [DllImport("user32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool IsZoomed(IntPtr window);

    private static bool TryGetVisibleFrameBounds(IntPtr window, out Rectangle bounds)
    {
        bounds = Rectangle.Empty;
        if (DwmGetWindowAttribute(window, 9 /* DWMWA_EXTENDED_FRAME_BOUNDS */,
            out NativeRect rect, Marshal.SizeOf<NativeRect>()) == 0)
        {
            bounds = Rectangle.FromLTRB(rect.Left, rect.Top, rect.Right, rect.Bottom);
            return bounds.Width > 0 && bounds.Height > 0;
        }

        if (!GetWindowRect(window, out rect))
            return false;
        bounds = Rectangle.FromLTRB(rect.Left, rect.Top, rect.Right, rect.Bottom);
        return bounds.Width > 0 && bounds.Height > 0;
    }

    [DllImport("user32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool GetWindowRect(IntPtr window, out NativeRect rect);

    [DllImport("dwmapi.dll", PreserveSig = true)]
    private static extern int DwmGetWindowAttribute(
        IntPtr window, int attribute, out NativeRect value, int valueSize);

    [DllImport("user32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool SetWindowPos(
        IntPtr window, IntPtr insertAfter, int x, int y, int width, int height, uint flags);

    private delegate bool EnumWindowsCallback(IntPtr window, IntPtr lParam);
}

internal static class TaskbarRecoveryWatchdog
{
    public static void Run(int hostProcessId, Rectangle originalWorkArea)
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
            if (originalWorkArea.Width > 0 && originalWorkArea.Height > 0)
                TaskbarController.SetWorkArea(originalWorkArea);
            TaskbarController.SetVisible(true);
        }
    }
}

