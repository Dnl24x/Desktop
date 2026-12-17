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
    private const int WmSysCommand = 0x0112;
    private const int WmWindowPosChanging = 0x0046;
    private const int WmDisplayChange = 0x007E;
    private const int WmDpiChanged = 0x02E0;
    private const int ScMinimize = 0xF020;

    private const uint SwpNoSize = 0x0001;
    private const uint SwpNoMove = 0x0002;
    private const uint SwpNoZOrder = 0x0004;
    private const uint SwpNoActivate = 0x0010;
    private const uint SwpShowWindow = 0x0040;
    private const int WsExToolWindow = 0x00000080;
    private const uint GwHwndPrev = 3;
    private const int WmWtsSessionChange = 0x02B1;
    private const int WmHotkey = 0x0312;
    private const int WtsSessionUnlock = 0x8;
    private const uint NotifyForThisSession = 0;
    private const int HotkeySpotlightId = 0x5701;
    private const int HotkeyMissionControlId = 0x5702;
    private const uint ModAlt = 0x0001;
    private const uint ModControl = 0x0002;
    private const uint ModNoRepeat = 0x4000;
    private const uint VkSpace = 0x20;
    private const uint VkUp = 0x26;
    private const uint EventSystemForeground = 0x0003;
    private const uint EventSystemMinimizeEnd = 0x0017;
    private const uint EventObjectLocationChange = 0x800B;
    private const uint WineventOutOfContext = 0x0000;

    private static readonly IntPtr HwndTop = IntPtr.Zero;
    private static readonly IntPtr HwndBottom = new(1);
    private static readonly IntPtr HwndTopMost = new(-1);
    private static readonly IntPtr HwndNoTopMost = new(-2);

    private bool _sessionNotificationRegistered;
    private bool _alwaysOnLockEnabled;
    private bool _lockOverlayActive;
    private bool _spotlightOverlayActive;
    private bool _hotkeysRegistered;
    private bool IsTopOverlayActive => _lockOverlayActive || _spotlightOverlayActive;

    private readonly WebView2 _webView;
    private readonly WindowsSystemBridge _systemBridge = new();
    private readonly System.Windows.Forms.Timer _desktopIntegrationTimer = new() { Interval = 2500 };
    private DateTime _lastLocationEventUtc = DateTime.MinValue;
    private readonly List<SecondaryDesktopForm> _secondaryBackdrops = new();
    private readonly List<(Rectangle Monitor, Rectangle WorkArea)> _originalWorkAreas = new();
    private readonly Dictionary<IntPtr, DateTime> _lastRefitAttemptUtc = new();
    private WindowControlsOverlayManager? _windowControlsOverlay;
    private WinEventDelegate? _foregroundEventCallback;
    private WinEventDelegate? _locationEventCallback;
    private IntPtr _foregroundEventHook;
    private IntPtr _locationEventHook;

    private bool _desktopReady;
    private bool _taskbarHidden;
    private bool _workAreasCaptured;
    private uint? _originalTaskbarState;
    private bool _allowZOrderAdjustment;

    public DesktopLayerForm()
    {
        Text = "Wippix Desktop Layer";
        FormBorderStyle = FormBorderStyle.None;
        ShowInTaskbar = false;
        StartPosition = FormStartPosition.Manual;
        WindowState = FormWindowState.Normal;
        BackColor = Color.FromArgb(8, 22, 42);
        Bounds = MonitorController.GetPrimaryMonitorBounds();

        _webView = new WebView2
        {
            Dock = DockStyle.Fill,
            DefaultBackgroundColor = Color.FromArgb(8, 22, 42)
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
            // Warm app/system caches on background threads before WebView2 finishes loading
            // so the UI thread never stalls when the dock initializes.
            _systemBridge.WarmUpCaches();

            PositionPrimaryDesktopForm();
            SyncSecondaryBackdrops();
            _sessionNotificationRegistered = WTSRegisterSessionNotification(Handle, NotifyForThisSession);
            RegisterGlobalHotkeys();
            _windowControlsOverlay = new WindowControlsOverlayManager(
                GetOwnWindowHandles,
                hwnd =>
                {
                    if (IsDisposed || !IsHandleCreated)
                        return;
                    BeginInvoke(new Action(() => RefitMaximizedWindowAsync(hwnd)));
                });
            InstallForegroundHook();
            _desktopReady = true;

            var desktopDirectory = Path.Combine(AppContext.BaseDirectory, "desktop");
            var indexFile = Path.Combine(desktopDirectory, "index.html");

            if (!File.Exists(indexFile))
                throw new FileNotFoundException("The Wippix desktop files are missing.", indexFile);

            var userDataDirectory = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                "WippixSkin",
                "WebView2");

            Directory.CreateDirectory(userDataDirectory);

            // GPU-accelerated WebView2 flags + prevent Windows occlusion throttling + generous JS heap to eliminate GC stutters.
            var options = new CoreWebView2EnvironmentOptions(
                "--autoplay-policy=no-user-gesture-required " +
                "--disable-background-networking " +
                "--disable-component-update " +
                "--disable-extensions " +
                "--disable-sync " +
                "--enable-gpu-rasterization " +
                "--enable-zero-copy " +
                "--disable-features=CalculateNativeWinOcclusion " +
                "--js-flags=--max-old-space-size=384");
            var environment = await CoreWebView2Environment.CreateAsync(
                browserExecutableFolder: null,
                userDataFolder: userDataDirectory,
                options: options);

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

            var iconCacheDirectory = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                "WippixSkin",
                "IconCache");
            Directory.CreateDirectory(iconCacheDirectory);
            core.SetVirtualHostNameToFolderMapping(
                "icons.wippix.local",
                iconCacheDirectory,
                CoreWebView2HostResourceAccessKind.Allow);

            core.NavigationStarting += OnNavigationStarting;
            core.WebMessageReceived += OnWebMessageReceived;
            core.DownloadStarting += (_, args) => args.Cancel = true;
            core.ProcessFailed += (_, args) =>
            {
                if (IsDisposed || !IsHandleCreated) return;
                BeginInvoke(new Action(() =>
                {
                    try
                    {
                        if (args.ProcessFailedKind == CoreWebView2ProcessFailedKind.BrowserProcessExited)
                        {
                            Close();
                        }
                        else
                        {
                            _webView.CoreWebView2?.Reload();
                        }
                    }
                    catch { }
                }));
            };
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
            if (!message.RootElement.TryGetProperty("type", out var type))
                return;

            var messageType = type.GetString();
            if (messageType == "wippix-ready" && !_taskbarHidden && !IsDisposed)
            {
                BeginInvoke(new Action(() => _ = HideTaskbarAfterReadyAsync()));
            }
            else if (messageType == "wippix-lock-state" && !IsDisposed)
            {
                var isOpen = message.RootElement.TryGetProperty("open", out var openProp) &&
                             openProp.ValueKind == JsonValueKind.True;
                var alwaysOn = message.RootElement.TryGetProperty("alwaysOn", out var alwaysProp) &&
                               alwaysProp.ValueKind == JsonValueKind.True;
                BeginInvoke(new Action(() => ApplyLockOverlayState(isOpen, alwaysOn)));
            }
            else if (messageType == "wippix-overlay-state" && !IsDisposed)
            {
                var isOpen = message.RootElement.TryGetProperty("open", out var openProp) &&
                             openProp.ValueKind == JsonValueKind.True;
                BeginInvoke(new Action(() => ApplySpotlightOverlayState(isOpen)));
            }
        }
        catch
        {
            // Ignore unrelated or malformed page messages.
        }
    }

    /// <summary>
    /// While the Wippix lock screen is open it must sit above every app (the second layer after
    /// the Windows lock screen). When it closes the desktop layer returns to the very bottom.
    /// </summary>
    private void ApplyLockOverlayState(bool isOpen, bool alwaysOn)
    {
        _alwaysOnLockEnabled = alwaysOn;
        if (_lockOverlayActive == isOpen || IsDisposed || !IsHandleCreated)
            return;

        _lockOverlayActive = isOpen;
        _allowZOrderAdjustment = true;
        try
        {
            if (isOpen)
            {
                SetWindowPos(Handle, HwndTopMost, 0, 0, 0, 0, SwpNoMove | SwpNoSize | SwpShowWindow);
                Activate();
            }
            else
            {
                SetWindowPos(Handle, HwndNoTopMost, 0, 0, 0, 0, SwpNoMove | SwpNoSize | SwpNoActivate);
                SetWindowPos(Handle, HwndBottom, 0, 0, 0, 0, SwpNoMove | SwpNoSize | SwpNoActivate);
            }
        }
        finally
        {
            _allowZOrderAdjustment = false;
        }

        if (isOpen)
            _windowControlsOverlay?.Refresh();
    }

    private void ApplySpotlightOverlayState(bool isOpen)
    {
        if (_spotlightOverlayActive == isOpen || IsDisposed || !IsHandleCreated)
            return;

        _spotlightOverlayActive = isOpen;
        if (_lockOverlayActive)
            return;

        _allowZOrderAdjustment = true;
        try
        {
            if (isOpen)
            {
                SetWindowPos(Handle, HwndTopMost, 0, 0, 0, 0, SwpNoMove | SwpNoSize | SwpShowWindow);
                Activate();
                _webView.Focus();
            }
            else
            {
                SetWindowPos(Handle, HwndNoTopMost, 0, 0, 0, 0, SwpNoMove | SwpNoSize | SwpNoActivate);
                SetWindowPos(Handle, HwndBottom, 0, 0, 0, 0, SwpNoMove | SwpNoSize | SwpNoActivate);
            }
        }
        finally
        {
            _allowZOrderAdjustment = false;
        }
    }

    private void RegisterGlobalHotkeys()
    {
        if (_hotkeysRegistered || IsDisposed || !IsHandleCreated)
            return;
        var spotOk = RegisterHotKey(Handle, HotkeySpotlightId, ModAlt | ModNoRepeat, VkSpace);
        var mcOk = RegisterHotKey(Handle, HotkeyMissionControlId, ModControl | ModAlt | ModNoRepeat, VkUp);
        _hotkeysRegistered = spotOk || mcOk;
    }

    private async Task HideTaskbarAfterReadyAsync()
    {
        if (_taskbarHidden || IsDisposed)
            return;

        Process? watchdog = null;
        try
        {
            var monitors = MonitorController.GetMonitors();
            if (monitors.Count == 0)
                throw new InvalidOperationException("Windows did not return any display work area.");

            _originalWorkAreas.Clear();
            foreach (var monitor in monitors)
                _originalWorkAreas.Add((monitor.Bounds, monitor.WorkArea));
            _workAreasCaptured = true;
            _originalTaskbarState = TaskbarController.GetTaskbarState();

            var primary = monitors.FirstOrDefault(m => m.IsPrimary);
            var primaryWork = primary.WorkArea.Width > 0 ? primary.WorkArea : monitors[0].WorkArea;
            var extraWorkArg = string.Join(";",
                monitors
                    .Where(m => m.WorkArea != primaryWork)
                    .Select(m => $"{m.WorkArea.Left},{m.WorkArea.Top},{m.WorkArea.Right},{m.WorkArea.Bottom}"));

            var startInfo = new ProcessStartInfo(Application.ExecutablePath,
                $"--restore-taskbar-on-exit {Environment.ProcessId} {primaryWork.Left} {primaryWork.Top} {primaryWork.Right} {primaryWork.Bottom} \"{extraWorkArg}\" {_originalTaskbarState ?? 0}")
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

            // Disable Explorer's non-autohide taskbar reservation and hide the taskbar
            // before expanding work areas so Windows stops snapping maximized apps back.
            TaskbarController.SetTaskbarAutoHide(true);
            if (TaskbarController.SetVisible(false) == 0)
                throw new InvalidOperationException("Windows did not expose its taskbar window to Wippix.");

            foreach (var monitor in monitors)
            {
                if (monitor.WorkArea != monitor.Bounds &&
                    !TaskbarController.SetWorkArea(monitor.Bounds))
                {
                    throw new InvalidOperationException("Windows refused to expand the desktop work area.");
                }
            }

            // Re-maximize pre-existing zoomed windows cleanly after rcWork == Bounds
            // so Chrome/Edge/Explorer recalculate MINMAXINFO with zero taskbar gap.
            TaskbarController.RefitClippedMaximizedWindows(
                monitors,
                new HashSet<IntPtr>(GetOwnWindowHandles()),
                _lastRefitAttemptUtc,
                forceAll: true);

            _taskbarHidden = true;
            _desktopIntegrationTimer.Tick += (_, _) => MaintainDesktopIntegration();
            _desktopIntegrationTimer.Start();
            _windowControlsOverlay?.Refresh();
        }
        catch (Exception exception)
        {
            RestoreCapturedWorkAreas();
            if (_originalTaskbarState.HasValue)
                TaskbarController.SetTaskbarState(_originalTaskbarState.Value);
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

        if (WindowState == FormWindowState.Minimized)
            WindowState = FormWindowState.Normal;

        EnsureDesktopLayerZOrder();
        foreach (var backdrop in _secondaryBackdrops)
            backdrop.EnsureDesktopLayerZOrder();

        TaskbarController.SetTaskbarAutoHide(true);
        TaskbarController.SetVisible(false);

        var monitors = MonitorController.GetMonitors();
        foreach (var monitor in monitors)
        {
            if (monitor.WorkArea != monitor.Bounds)
                TaskbarController.SetWorkArea(monitor.Bounds);
        }

        TaskbarController.RefitClippedMaximizedWindows(
            monitors,
            new HashSet<IntPtr>(GetOwnWindowHandles()),
            _lastRefitAttemptUtc,
            forceAll: false);

        _windowControlsOverlay?.Refresh();
    }

    private void RefitMaximizedWindowAsync(IntPtr targetWindow)
    {
        if (!_taskbarHidden || IsDisposed || !IsHandleCreated)
            return;

        _ = Task.Run(async () =>
        {
            await Task.Delay(90);
            if (IsDisposed || !IsHandleCreated)
                return;
            BeginInvoke(new Action(() =>
            {
                if (IsDisposed || !IsHandleCreated)
                    return;
                var monitors = MonitorController.GetMonitors();
                foreach (var monitor in monitors)
                {
                    if (monitor.WorkArea != monitor.Bounds)
                        TaskbarController.SetWorkArea(monitor.Bounds);
                }
                TaskbarController.RefitClippedMaximizedWindows(
                    monitors,
                    new HashSet<IntPtr>(GetOwnWindowHandles()),
                    _lastRefitAttemptUtc,
                    forceAll: false,
                    onlyWindow: targetWindow);
                _windowControlsOverlay?.Refresh();
            }));
        });
    }

    private void RestoreCapturedWorkAreas()
    {
        if (!_workAreasCaptured)
            return;

        foreach (var (_, workArea) in _originalWorkAreas)
        {
            if (workArea.Width > 0 && workArea.Height > 0)
                TaskbarController.SetWorkArea(workArea);
        }
    }

    private IEnumerable<IntPtr> GetOwnWindowHandles()
    {
        if (IsHandleCreated)
            yield return Handle;
        if (_windowControlsOverlay is { OverlayHandle: var overlayHandle } && overlayHandle != IntPtr.Zero)
            yield return overlayHandle;
        foreach (var backdrop in _secondaryBackdrops)
        {
            if (backdrop.IsHandleCreated)
                yield return backdrop.Handle;
        }
    }

    private void PositionPrimaryDesktopForm()
    {
        if (!IsHandleCreated)
            return;

        var bounds = MonitorController.GetPrimaryMonitorBounds();
        _allowZOrderAdjustment = true;
        try
        {
            SetWindowPos(
                Handle,
                IsTopOverlayActive ? HwndTopMost : HwndBottom,
                bounds.Left,
                bounds.Top,
                bounds.Width,
                bounds.Height,
                SwpNoActivate | SwpShowWindow);
        }
        finally
        {
            _allowZOrderAdjustment = false;
        }
    }

    private void SyncSecondaryBackdrops()
    {
        var secondaryMonitors = MonitorController.GetMonitors()
            .Where(m => !m.IsPrimary)
            .ToList();

        while (_secondaryBackdrops.Count > secondaryMonitors.Count)
        {
            var last = _secondaryBackdrops[^1];
            _secondaryBackdrops.RemoveAt(_secondaryBackdrops.Count - 1);
            last.Close();
            last.Dispose();
        }

        for (var i = 0; i < secondaryMonitors.Count; i++)
        {
            var bounds = secondaryMonitors[i].Bounds;
            if (i >= _secondaryBackdrops.Count)
            {
                var backdrop = new SecondaryDesktopForm(bounds);
                _secondaryBackdrops.Add(backdrop);
                backdrop.Show();
            }
            else
            {
                _secondaryBackdrops[i].UpdateBounds(bounds);
            }
        }
    }

    private void EnsureDesktopLayerZOrder()
    {
        if (!IsHandleCreated || IsTopOverlayActive)
            return;

        var desktopHost = FindNativeDesktopWindow();
        if (desktopHost != IntPtr.Zero && IsWindowAbove(desktopHost, Handle))
        {
            var insertAfter = GetWindow(desktopHost, GwHwndPrev);
            if (insertAfter == Handle)
                return;

            _allowZOrderAdjustment = true;
            try
            {
                SetWindowPos(
                    Handle,
                    insertAfter != IntPtr.Zero ? insertAfter : HwndTop,
                    0, 0, 0, 0,
                    SwpNoMove | SwpNoSize | SwpNoActivate);
            }
            finally
            {
                _allowZOrderAdjustment = false;
            }
        }
    }

    internal static IntPtr FindNativeDesktopWindow()
    {
        var progman = FindWindow("Progman", null);
        if (progman != IntPtr.Zero && FindWindowEx(progman, IntPtr.Zero, "SHELLDLL_DefView", null) != IntPtr.Zero)
            return progman;

        var worker = IntPtr.Zero;
        while (true)
        {
            worker = FindWindowEx(IntPtr.Zero, worker, "WorkerW", null);
            if (worker == IntPtr.Zero)
                break;

            if (FindWindowEx(worker, IntPtr.Zero, "SHELLDLL_DefView", null) != IntPtr.Zero)
                return worker;
        }

        return progman;
    }

    internal static bool IsWindowAbove(IntPtr target, IntPtr reference)
    {
        var current = GetWindow(reference, GwHwndPrev);
        var steps = 0;
        while (current != IntPtr.Zero && steps++ < 512)
        {
            if (current == target)
                return true;
            current = GetWindow(current, GwHwndPrev);
        }
        return false;
    }

    protected override void OnFormClosed(FormClosedEventArgs e)
    {
        if (_sessionNotificationRegistered)
        {
            WTSUnRegisterSessionNotification(Handle);
            _sessionNotificationRegistered = false;
        }

        if (_hotkeysRegistered)
        {
            try { UnregisterHotKey(Handle, HotkeySpotlightId); } catch { }
            try { UnregisterHotKey(Handle, HotkeyMissionControlId); } catch { }
            _hotkeysRegistered = false;
        }

        if (_foregroundEventHook != IntPtr.Zero)
        {
            UnhookWinEvent(_foregroundEventHook);
            _foregroundEventHook = IntPtr.Zero;
        }
        if (_locationEventHook != IntPtr.Zero)
        {
            UnhookWinEvent(_locationEventHook);
            _locationEventHook = IntPtr.Zero;
        }
        _foregroundEventCallback = null;
        _locationEventCallback = null;

        _windowControlsOverlay?.Dispose();
        _windowControlsOverlay = null;

        _desktopIntegrationTimer.Stop();
        _desktopIntegrationTimer.Dispose();

        foreach (var backdrop in _secondaryBackdrops)
        {
            try
            {
                backdrop.Close();
                backdrop.Dispose();
            }
            catch { }
        }
        _secondaryBackdrops.Clear();

        if (_originalTaskbarState.HasValue)
        {
            TaskbarController.SetTaskbarState(_originalTaskbarState.Value);
            _originalTaskbarState = null;
        }

        if (_workAreasCaptured)
        {
            RestoreCapturedWorkAreas();
            _workAreasCaptured = false;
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

    protected override void WndProc(ref Message message)
    {
        if (message.Msg == WmSysCommand &&
            (message.WParam.ToInt64() & 0xFFF0) == ScMinimize)
        {
            return;
        }

        if (message.Msg == WmWindowPosChanging &&
            !_allowZOrderAdjustment &&
            !IsTopOverlayActive &&
            message.LParam != IntPtr.Zero)
        {
            var wp = Marshal.PtrToStructure<WindowPos>(message.LParam);
            if ((wp.flags & SwpNoZOrder) == 0)
            {
                // Keep Wippix below normal application windows even when clicked/focused.
                wp.hwndInsertAfter = HwndBottom;
                Marshal.StructureToPtr(wp, message.LParam, fDeleteOld: false);
            }
        }

        base.WndProc(ref message);

        if (message.Msg == WmHotkey && !IsDisposed)
        {
            var id = message.WParam.ToInt32();
            var action = id == HotkeySpotlightId ? "spotlight"
                : id == HotkeyMissionControlId ? "mission-control"
                : null;
            if (action is not null)
            {
                BeginInvoke(new Action(() =>
                {
                    if (IsDisposed || _webView.CoreWebView2 is null || _lockOverlayActive)
                        return;
                    ApplySpotlightOverlayState(isOpen: true);
                    _webView.CoreWebView2.PostWebMessageAsJson($"{{\"type\":\"wippix-hotkey\",\"action\":\"{action}\"}}");
                }));
            }
        }

        // Second lock layer: after the user unlocks Windows 10/11, raise the Wippix lock screen.
        if (message.Msg == WmWtsSessionChange &&
            message.WParam.ToInt32() == WtsSessionUnlock &&
            _alwaysOnLockEnabled &&
            !IsDisposed)
        {
            BeginInvoke(new Action(() =>
            {
                if (IsDisposed || _webView.CoreWebView2 is null)
                    return;
                ApplyLockOverlayState(isOpen: true, alwaysOn: _alwaysOnLockEnabled);
                _webView.CoreWebView2.PostWebMessageAsJson("{\"type\":\"windows-session-unlocked\"}");
            }));
        }

        if ((message.Msg == WmDisplayChange || message.Msg == WmDpiChanged) &&
            _desktopReady && !IsDisposed)
        {
            BeginInvoke(new Action(() =>
            {
                if (IsDisposed)
                    return;

                PositionPrimaryDesktopForm();
                SyncSecondaryBackdrops();

                if (_taskbarHidden)
                {
                    foreach (var monitor in MonitorController.GetMonitors())
                    {
                        if (monitor.WorkArea != monitor.Bounds)
                            TaskbarController.SetWorkArea(monitor.Bounds);
                    }
                    TaskbarController.SetVisible(false);
                }
            }));
        }
    }

    private void InstallForegroundHook()
    {
        if (_foregroundEventHook == IntPtr.Zero)
        {
            _foregroundEventCallback = (_, _, hwnd, _, _, _, _) =>
            {
                if (IsDisposed || !IsHandleCreated)
                    return;

                BeginInvoke(new Action(() =>
                {
                    if (IsDisposed || !IsHandleCreated)
                        return;
                    EnsureDesktopLayerZOrder();
                    foreach (var backdrop in _secondaryBackdrops)
                        backdrop.EnsureDesktopLayerZOrder();
                    if (_taskbarHidden && hwnd != IntPtr.Zero)
                    {
                        var monitors = MonitorController.GetMonitors();
                        foreach (var monitor in monitors)
                        {
                            if (monitor.WorkArea != monitor.Bounds)
                                TaskbarController.SetWorkArea(monitor.Bounds);
                        }
                        TaskbarController.RefitClippedMaximizedWindows(
                            monitors,
                            new HashSet<IntPtr>(GetOwnWindowHandles()),
                            _lastRefitAttemptUtc,
                            forceAll: false,
                            onlyWindow: hwnd);
                    }
                    _windowControlsOverlay?.Refresh();
                }));
            };

            _foregroundEventHook = SetWinEventHook(
                EventSystemForeground,
                EventSystemMinimizeEnd,
                IntPtr.Zero,
                _foregroundEventCallback,
                0,
                0,
                WineventOutOfContext);
        }

        if (_locationEventHook == IntPtr.Zero)
        {
            _locationEventCallback = (_, _, hwnd, idObject, idChild, _, _) =>
            {
                if (IsDisposed || !IsHandleCreated || idObject != 0 || idChild != 0 || hwnd == IntPtr.Zero)
                    return;

                // Ignore background/non-foreground window moves and throttle to ~20 Hz to keep CPU < 0.5%.
                if (hwnd != GetForegroundWindow())
                    return;
                var now = DateTime.UtcNow;
                if ((now - _lastLocationEventUtc).TotalMilliseconds < 50)
                    return;
                _lastLocationEventUtc = now;

                BeginInvoke(new Action(() =>
                {
                    if (IsDisposed || !IsHandleCreated)
                        return;
                    if (_taskbarHidden && TaskbarController.NeedsWorkAreaRefit(hwnd))
                    {
                        var monitors = MonitorController.GetMonitors();
                        foreach (var monitor in monitors)
                        {
                            if (monitor.WorkArea != monitor.Bounds)
                                TaskbarController.SetWorkArea(monitor.Bounds);
                        }
                        TaskbarController.RefitClippedMaximizedWindows(
                            monitors,
                            new HashSet<IntPtr>(GetOwnWindowHandles()),
                            _lastRefitAttemptUtc,
                            forceAll: false,
                            onlyWindow: hwnd);
                    }
                    _windowControlsOverlay?.Refresh();
                }));
            };

            _locationEventHook = SetWinEventHook(
                EventObjectLocationChange,
                EventObjectLocationChange,
                IntPtr.Zero,
                _locationEventCallback,
                0,
                0,
                WineventOutOfContext);
        }
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct WindowPos
    {
        public IntPtr hwnd;
        public IntPtr hwndInsertAfter;
        public int x;
        public int y;
        public int cx;
        public int cy;
        public uint flags;
    }

    [DllImport("wtsapi32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool WTSRegisterSessionNotification(IntPtr hWnd, uint dwFlags);

    [DllImport("wtsapi32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool WTSUnRegisterSessionNotification(IntPtr hWnd);

    [DllImport("user32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool RegisterHotKey(IntPtr hWnd, int id, uint fsModifiers, uint vk);

    [DllImport("user32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool UnregisterHotKey(IntPtr hWnd, int id);

    [DllImport("user32.dll")]
    private static extern IntPtr GetForegroundWindow();

    [DllImport("user32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    private static extern IntPtr FindWindow(string className, string? windowName);

    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    private static extern IntPtr FindWindowEx(IntPtr parent, IntPtr childAfter, string className, string? windowName);

    [DllImport("user32.dll")]
    private static extern IntPtr GetWindow(IntPtr window, uint command);

    private delegate void WinEventDelegate(
        IntPtr hWinEventHook,
        uint eventType,
        IntPtr hwnd,
        int idObject,
        int idChild,
        uint dwEventThread,
        uint dwmsEventTime);

    [DllImport("user32.dll")]
    private static extern IntPtr SetWinEventHook(
        uint eventMin,
        uint eventMax,
        IntPtr hmodWinEventProc,
        WinEventDelegate lpfnWinEventProc,
        uint idProcess,
        uint idThread,
        uint dwFlags);

    [DllImport("user32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool UnhookWinEvent(IntPtr hWinEventHook);

    [DllImport("user32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    internal static extern bool SetWindowPos(
        IntPtr window,
        IntPtr insertAfter,
        int x,
        int y,
        int width,
        int height,
        uint flags);
}

internal sealed class SecondaryDesktopForm : Form
{
    private const int WmSysCommand = 0x0112;
    private const int WmWindowPosChanging = 0x0046;
    private const int ScMinimize = 0xF020;
    private const uint SwpNoSize = 0x0001;
    private const uint SwpNoMove = 0x0002;
    private const uint SwpNoZOrder = 0x0004;
    private const uint SwpNoActivate = 0x0010;
    private const uint SwpShowWindow = 0x0040;
    private const int WsExToolWindow = 0x00000080;
    private const uint GwHwndPrev = 3;

    private static readonly IntPtr HwndTop = IntPtr.Zero;
    private static readonly IntPtr HwndBottom = new(1);
    private bool _allowZOrderAdjustment;

    public SecondaryDesktopForm(Rectangle bounds)
    {
        Text = "Wippix Desktop Backdrop";
        FormBorderStyle = FormBorderStyle.None;
        ShowInTaskbar = false;
        StartPosition = FormStartPosition.Manual;
        WindowState = FormWindowState.Normal;
        BackColor = Color.FromArgb(8, 22, 42);
        Bounds = bounds;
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

    public void UpdateBounds(Rectangle bounds)
    {
        if (!IsHandleCreated)
            return;

        _allowZOrderAdjustment = true;
        try
        {
            DesktopLayerForm.SetWindowPos(
                Handle,
                HwndBottom,
                bounds.Left,
                bounds.Top,
                bounds.Width,
                bounds.Height,
                SwpNoActivate | SwpShowWindow);
        }
        finally
        {
            _allowZOrderAdjustment = false;
        }
    }

    public void EnsureDesktopLayerZOrder()
    {
        if (!IsHandleCreated)
            return;

        if (WindowState == FormWindowState.Minimized)
            WindowState = FormWindowState.Normal;

        var desktopHost = DesktopLayerForm.FindNativeDesktopWindow();
        if (desktopHost != IntPtr.Zero && DesktopLayerForm.IsWindowAbove(desktopHost, Handle))
        {
            var insertAfter = GetWindow(desktopHost, GwHwndPrev);
            if (insertAfter == Handle)
                return;

            _allowZOrderAdjustment = true;
            try
            {
                DesktopLayerForm.SetWindowPos(
                    Handle,
                    insertAfter != IntPtr.Zero ? insertAfter : HwndTop,
                    0, 0, 0, 0,
                    SwpNoMove | SwpNoSize | SwpNoActivate);
            }
            finally
            {
                _allowZOrderAdjustment = false;
            }
        }
    }

    protected override void WndProc(ref Message message)
    {
        if (message.Msg == WmSysCommand &&
            (message.WParam.ToInt64() & 0xFFF0) == ScMinimize)
        {
            return;
        }

        if (message.Msg == WmWindowPosChanging &&
            !_allowZOrderAdjustment &&
            message.LParam != IntPtr.Zero)
        {
            var wp = Marshal.PtrToStructure<WindowPos>(message.LParam);
            if ((wp.flags & SwpNoZOrder) == 0)
            {
                wp.hwndInsertAfter = HwndBottom;
                Marshal.StructureToPtr(wp, message.LParam, fDeleteOld: false);
            }
        }

        base.WndProc(ref message);
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct WindowPos
    {
        public IntPtr hwnd;
        public IntPtr hwndInsertAfter;
        public int x;
        public int y;
        public int cx;
        public int cy;
        public uint flags;
    }

    [DllImport("user32.dll")]
    private static extern IntPtr GetWindow(IntPtr window, uint command);
}

internal readonly record struct MonitorDetails(
    IntPtr Handle,
    Rectangle Bounds,
    Rectangle WorkArea,
    bool IsPrimary);

internal static class MonitorController
{
    private const uint MonitorInfoPrimary = 0x00000001;
    private const uint MonitorDefaultToNearest = 0x00000002;

    public static List<MonitorDetails> GetMonitors()
    {
        var list = new List<MonitorDetails>();
        EnumDisplayMonitors(IntPtr.Zero, IntPtr.Zero, (IntPtr hMonitor, IntPtr _, ref NativeRect _, IntPtr _) =>
        {
            var info = new MonitorInfo { cbSize = Marshal.SizeOf<MonitorInfo>() };
            if (GetMonitorInfo(hMonitor, ref info))
            {
                var bounds = Rectangle.FromLTRB(info.rcMonitor.Left, info.rcMonitor.Top, info.rcMonitor.Right, info.rcMonitor.Bottom);
                var work = Rectangle.FromLTRB(info.rcWork.Left, info.rcWork.Top, info.rcWork.Right, info.rcWork.Bottom);
                list.Add(new MonitorDetails(hMonitor, bounds, work, (info.dwFlags & MonitorInfoPrimary) != 0));
            }
            return true;
        }, IntPtr.Zero);
        return list;
    }

    public static Rectangle GetPrimaryMonitorBounds()
    {
        var monitors = GetMonitors();
        var primary = monitors.FirstOrDefault(m => m.IsPrimary);
        if (primary.Bounds.Width > 0 && primary.Bounds.Height > 0)
            return primary.Bounds;
        if (monitors.Count > 0)
            return monitors[0].Bounds;
        return Screen.PrimaryScreen?.Bounds ?? new Rectangle(0, 0, 1280, 720);
    }

    public static bool TryGetMonitorForWindow(IntPtr window, out MonitorDetails details)
    {
        var hMonitor = MonitorFromWindow(window, MonitorDefaultToNearest);
        if (hMonitor != IntPtr.Zero)
        {
            var info = new MonitorInfo { cbSize = Marshal.SizeOf<MonitorInfo>() };
            if (GetMonitorInfo(hMonitor, ref info))
            {
                var bounds = Rectangle.FromLTRB(info.rcMonitor.Left, info.rcMonitor.Top, info.rcMonitor.Right, info.rcMonitor.Bottom);
                var work = Rectangle.FromLTRB(info.rcWork.Left, info.rcWork.Top, info.rcWork.Right, info.rcWork.Bottom);
                details = new MonitorDetails(hMonitor, bounds, work, (info.dwFlags & MonitorInfoPrimary) != 0);
                return true;
            }
        }
        details = default;
        return false;
    }

    [StructLayout(LayoutKind.Sequential)]
    internal struct NativeRect { public int Left; public int Top; public int Right; public int Bottom; }

    [StructLayout(LayoutKind.Sequential)]
    private struct MonitorInfo
    {
        public int cbSize;
        public NativeRect rcMonitor;
        public NativeRect rcWork;
        public uint dwFlags;
    }

    private delegate bool MonitorEnumProc(IntPtr hMonitor, IntPtr hdcMonitor, ref NativeRect lprcMonitor, IntPtr dwData);

    [DllImport("user32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool EnumDisplayMonitors(IntPtr hdc, IntPtr lprcClip, MonitorEnumProc callback, IntPtr dwData);

    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool GetMonitorInfo(IntPtr hMonitor, ref MonitorInfo info);

    [DllImport("user32.dll")]
    private static extern IntPtr MonitorFromWindow(IntPtr window, uint flags);
}

internal static class TaskbarController
{
    private const int SwHide = 0;
    private const int SwShowNormal = 1;
    private const int SwShowMaximized = 3;
    private const int SwShow = 5;
    private const uint SpiSetWorkArea = 0x002F;
    private const uint SpifSendChange = 0x0002;
    private const uint SwpNoSize = 0x0001;
    private const uint SwpNoMove = 0x0002;
    private const uint SwpNoZOrder = 0x0004;
    private const uint SwpNoActivate = 0x0010;
    private const uint SwpFrameChanged = 0x0020;

    private const uint AbmGetState = 0x00000004;
    private const uint AbmSetState = 0x0000000A;
    private const int AbsAutohide = 0x0000001;

    public static uint GetTaskbarState()
    {
        var data = new AppBarData { cbSize = (uint)Marshal.SizeOf<AppBarData>() };
        return (uint)SHAppBarMessage(AbmGetState, ref data).ToInt64();
    }

    public static void SetTaskbarState(uint state)
    {
        var taskbar = FindWindowEx(IntPtr.Zero, IntPtr.Zero, "Shell_TrayWnd", null);
        var data = new AppBarData
        {
            cbSize = (uint)Marshal.SizeOf<AppBarData>(),
            hWnd = taskbar,
            lParam = (IntPtr)state
        };
        SHAppBarMessage(AbmSetState, ref data);
    }

    public static void SetTaskbarAutoHide(bool autoHide)
    {
        var current = GetTaskbarState();
        var desired = autoHide
            ? (uint)((current | (uint)AbsAutohide) & ~2u)
            : (uint)(current & ~(uint)AbsAutohide);
        if (current != desired)
            SetTaskbarState(desired);
    }

    public static bool SetWorkArea(Rectangle area)
    {
        if (area.Width <= 0 || area.Height <= 0)
            return false;
        var rect = new MonitorController.NativeRect
        {
            Left = area.Left,
            Top = area.Top,
            Right = area.Right,
            Bottom = area.Bottom
        };
        return SystemParametersInfoSetWorkArea(SpiSetWorkArea, 0, ref rect, SpifSendChange);
    }

    public static bool NeedsWorkAreaRefit(IntPtr window)
    {
        if (window == IntPtr.Zero || !IsWindowVisible(window) || !IsZoomed(window))
            return false;

        if (!MonitorController.TryGetMonitorForWindow(window, out var monitor))
            return false;

        if (!TryGetVisibleFrameBounds(window, out var visibleBounds))
            return false;

        return visibleBounds.Bottom < monitor.Bounds.Bottom - 6 ||
               visibleBounds.Top > monitor.Bounds.Top + 6;
    }

    public static int RefitClippedMaximizedWindows(
        IReadOnlyList<MonitorDetails> monitors,
        IReadOnlySet<IntPtr> ignoredHandles,
        Dictionary<IntPtr, DateTime> cooldownByWindow,
        bool forceAll,
        IntPtr? onlyWindow = null)
    {
        var now = DateTime.UtcNow;
        var stale = cooldownByWindow.Where(kv => (now - kv.Value).TotalSeconds > 30).Select(kv => kv.Key).ToList();
        foreach (var key in stale)
            cooldownByWindow.Remove(key);

        var toRefit = new List<(IntPtr Window, MonitorDetails Monitor)>();

        bool CheckCandidate(IntPtr window)
        {
            if (ignoredHandles.Contains(window) || !IsWindowVisible(window) || !IsZoomed(window))
                return true;

            var className = new StringBuilder(128);
            if (GetClassName(window, className, className.Capacity) > 0)
            {
                var name = className.ToString();
                if (name is "Progman" or "WorkerW" or "Shell_TrayWnd" or "Shell_SecondaryTrayWnd")
                    return true;
            }

            if (!forceAll &&
                cooldownByWindow.TryGetValue(window, out var lastAttempt) &&
                (now - lastAttempt).TotalMilliseconds < 1200)
            {
                return true;
            }

            if (!MonitorController.TryGetMonitorForWindow(window, out var currentMonitor))
                return true;

            if (!TryGetVisibleFrameBounds(window, out var visibleBounds))
                return true;

            // Only refit when the maximized window actually failed to expand to the full monitor edge
            // (for example, snapped back to the old Windows 10/11 taskbar space).
            if (visibleBounds.Bottom < currentMonitor.Bounds.Bottom - 6 ||
                visibleBounds.Top > currentMonitor.Bounds.Top + 6 ||
                visibleBounds.Left > currentMonitor.Bounds.Left + 8 ||
                visibleBounds.Right < currentMonitor.Bounds.Right - 8)
            {
                toRefit.Add((window, currentMonitor));
            }

            return true;
        }

        if (onlyWindow.HasValue)
        {
            CheckCandidate(onlyWindow.Value);
        }
        else
        {
            EnumWindows((window, _) => CheckCandidate(window), IntPtr.Zero);
        }

        if (toRefit.Count == 0)
            return 0;

        foreach (var monitor in monitors)
        {
            if (monitor.WorkArea != monitor.Bounds)
                SetWorkArea(monitor.Bounds);
        }

        var previousForeground = GetForegroundWindow();
        var adjusted = 0;

        foreach (var (window, monitor) in toRefit)
        {
            if (!IsWindowVisible(window) || !IsZoomed(window))
                continue;

            cooldownByWindow[window] = now;
            if (monitor.WorkArea != monitor.Bounds)
                SetWorkArea(monitor.Bounds);

            // Synchronous restore + maximize after rcWork == monitor.Bounds forces Windows'
            // WM_GETMINMAXINFO to allow the full monitor rect instead of snapping back.
            if (ShowWindow(window, SwShowNormal))
            {
                ShowWindow(window, SwShowMaximized);
                DesktopLayerForm.SetWindowPos(
                    window,
                    IntPtr.Zero,
                    monitor.Bounds.Left,
                    monitor.Bounds.Top,
                    monitor.Bounds.Width,
                    monitor.Bounds.Height,
                    SwpNoMove | SwpNoSize | SwpNoZOrder | SwpNoActivate | SwpFrameChanged);
                adjusted++;
            }
        }

        if (previousForeground != IntPtr.Zero && !ignoredHandles.Contains(previousForeground))
            SetForegroundWindow(previousForeground);

        return adjusted;
    }

    public static int SetVisible(bool visible)
    {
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
    private struct AppBarData
    {
        public uint cbSize;
        public IntPtr hWnd;
        public uint uCallbackMessage;
        public uint uEdge;
        public MonitorController.NativeRect rc;
        public IntPtr lParam;
    }

    [DllImport("shell32.dll", CallingConvention = CallingConvention.StdCall)]
    private static extern IntPtr SHAppBarMessage(uint dwMessage, ref AppBarData pData);

    [DllImport("user32.dll", EntryPoint = "SystemParametersInfoW", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool SystemParametersInfoSetWorkArea(uint action, uint param, ref MonitorController.NativeRect value, uint flags);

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

    [DllImport("user32.dll")]
    private static extern IntPtr GetForegroundWindow();

    [DllImport("user32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool SetForegroundWindow(IntPtr window);

    private static bool TryGetVisibleFrameBounds(IntPtr window, out Rectangle bounds)
    {
        bounds = Rectangle.Empty;
        if (DwmGetWindowAttribute(window, 9 /* DWMWA_EXTENDED_FRAME_BOUNDS */,
            out MonitorController.NativeRect rect, Marshal.SizeOf<MonitorController.NativeRect>()) == 0)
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
    private static extern bool GetWindowRect(IntPtr window, out MonitorController.NativeRect rect);

    [DllImport("dwmapi.dll", PreserveSig = true)]
    private static extern int DwmGetWindowAttribute(
        IntPtr window, int attribute, out MonitorController.NativeRect value, int valueSize);

    private delegate bool EnumWindowsCallback(IntPtr window, IntPtr lParam);
}

internal static class TaskbarRecoveryWatchdog
{
    public static void Run(int hostProcessId, Rectangle primaryWorkArea, string extraWorkAreas = "", uint? originalTaskbarState = null)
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
            if (originalTaskbarState.HasValue)
                TaskbarController.SetTaskbarState(originalTaskbarState.Value);

            if (primaryWorkArea.Width > 0 && primaryWorkArea.Height > 0)
                TaskbarController.SetWorkArea(primaryWorkArea);

            if (!string.IsNullOrWhiteSpace(extraWorkAreas))
            {
                foreach (var segment in extraWorkAreas.Split(';', StringSplitOptions.RemoveEmptyEntries))
                {
                    var parts = segment.Split(',');
                    if (parts.Length == 4 &&
                        int.TryParse(parts[0], out var l) &&
                        int.TryParse(parts[1], out var t) &&
                        int.TryParse(parts[2], out var r) &&
                        int.TryParse(parts[3], out var b))
                    {
                        var area = Rectangle.FromLTRB(l, t, r, b);
                        if (area.Width > 0 && area.Height > 0)
                            TaskbarController.SetWorkArea(area);
                    }
                }
            }

            TaskbarController.SetVisible(true);
        }
    }
}
