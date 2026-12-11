using System.Drawing;
using System.Drawing.Drawing2D;
using System.Runtime.InteropServices;
using System.Text;

namespace WippixDesktopHost;

internal sealed class WindowControlsOverlayManager : IDisposable
{
    private const int WmSysCommand = 0x0112;
    private const int ScMinimize = 0xF020;
    private const int ScMaximize = 0xF030;
    private const int ScClose = 0xF060;
    private const int ScRestore = 0xF120;

    private const int GwlStyle = -16;
    private const long WsChild = 0x40000000L;
    private const long WsCaption = 0x00C00000L;
    private const long WsSysMenu = 0x00080000L;
    private const long WsThickFrame = 0x00040000L;

    private readonly Func<IEnumerable<IntPtr>> _getIgnoredHandles;
    private readonly Action<IntPtr> _onMaximizeRequested;
    private readonly WindowControlsPillForm _pillForm;
    private IntPtr _targetHwnd;
    private Rectangle _lastTargetBounds;
    private bool _disposed;

    public WindowControlsOverlayManager(
        Func<IEnumerable<IntPtr>> getIgnoredHandles,
        Action<IntPtr> onMaximizeRequested)
    {
        _getIgnoredHandles = getIgnoredHandles;
        _onMaximizeRequested = onMaximizeRequested;
        _pillForm = new WindowControlsPillForm(HandleAction);
    }

    public IntPtr OverlayHandle => _pillForm.IsHandleCreated ? _pillForm.Handle : IntPtr.Zero;

    public void Refresh()
    {
        if (_disposed || _pillForm.IsDisposed)
            return;

        var fg = GetForegroundWindow();
        if (!TryResolveTargetWindow(fg, out var bounds, out var monitorBounds))
        {
            _targetHwnd = IntPtr.Zero;
            _lastTargetBounds = Rectangle.Empty;
            _pillForm.HideOverlay();
            return;
        }

        if (fg == _targetHwnd && bounds == _lastTargetBounds && _pillForm.Visible)
            return;

        _targetHwnd = fg;
        _lastTargetBounds = bounds;

        const int pillW = 70;
        const int pillH = 24;

        int x = bounds.Left + 10;
        int y;

        // Place directly on top of the top-left corner when floating with clearance;
        // otherwise dock cleanly at top-left inside maximized/full-height windows.
        if (bounds.Top - monitorBounds.Top >= pillH + 6)
            y = bounds.Top - pillH - 2;
        else
            y = Math.Max(monitorBounds.Top + 4, bounds.Top + 4);

        x = Math.Clamp(x, monitorBounds.Left + 4, Math.Max(monitorBounds.Left + 4, monitorBounds.Right - pillW - 4));
        y = Math.Clamp(y, monitorBounds.Top + 2, Math.Max(monitorBounds.Top + 2, monitorBounds.Bottom - pillH - 4));

        _pillForm.ShowAt(x, y, pillW, pillH, IsZoomed(fg));
    }

    private void HandleAction(WindowButtonAction action)
    {
        var hwnd = _targetHwnd;
        if (hwnd == IntPtr.Zero || !IsWindow(hwnd) || !IsWindowVisible(hwnd))
        {
            _pillForm.HideOverlay();
            return;
        }

        switch (action)
        {
            case WindowButtonAction.Close:
                PostMessage(hwnd, WmSysCommand, (IntPtr)ScClose, IntPtr.Zero);
                break;

            case WindowButtonAction.Minimize:
                PostMessage(hwnd, WmSysCommand, (IntPtr)ScMinimize, IntPtr.Zero);
                break;

            case WindowButtonAction.ToggleMaximize:
                var wasZoomed = IsZoomed(hwnd);
                PostMessage(hwnd, WmSysCommand, (IntPtr)(wasZoomed ? ScRestore : ScMaximize), IntPtr.Zero);
                if (!wasZoomed)
                    _onMaximizeRequested(hwnd);
                break;
        }
    }

    private bool TryResolveTargetWindow(IntPtr hwnd, out Rectangle bounds, out Rectangle monitorBounds)
    {
        bounds = Rectangle.Empty;
        monitorBounds = Rectangle.Empty;

        if (hwnd == IntPtr.Zero || !IsWindow(hwnd) || !IsWindowVisible(hwnd) || IsIconic(hwnd))
            return false;

        if (_pillForm.IsHandleCreated && hwnd == _pillForm.Handle)
            return false;

        foreach (var ignored in _getIgnoredHandles())
        {
            if (ignored == hwnd)
                return false;
        }

        var className = new StringBuilder(128);
        if (GetClassName(hwnd, className, className.Capacity) > 0)
        {
            var cls = className.ToString();
            if (cls is "Progman" or "WorkerW" or "Shell_TrayWnd" or "Shell_SecondaryTrayWnd"
                or "Windows.UI.Core.CoreWindow" or "Xaml_WindowedPopupClass"
                or "NotifyIconOverflowWindow" or "#32768" or "tooltips_class32"
                or "ForegroundStaging" or "MultitaskingViewFrame")
            {
                return false;
            }
        }

        if (DwmGetWindowAttributeInt(hwnd, 14 /* DWMWA_CLOAKED */, out var cloaked, sizeof(int)) == 0 && cloaked != 0)
            return false;

        var style = GetWindowStyle(hwnd);
        if ((style & WsChild) != 0)
            return false;

        bool hasTitleChrome = (style & WsCaption) == WsCaption || (style & WsSysMenu) != 0 || (style & WsThickFrame) != 0;
        if (!hasTitleChrome)
            return false;

        if (!TryGetVisibleBounds(hwnd, out bounds))
            return false;

        if (bounds.Width < 260 || bounds.Height < 140)
            return false;

        if (!MonitorController.TryGetMonitorForWindow(hwnd, out var monitor))
            return false;

        monitorBounds = monitor.Bounds;

        // Avoid obscuring borderless fullscreen media/games (no titlebar caption & covers monitor).
        if ((style & WsCaption) == 0 && bounds == monitorBounds)
            return false;

        return true;
    }

    private static bool TryGetVisibleBounds(IntPtr hwnd, out Rectangle bounds)
    {
        bounds = Rectangle.Empty;
        if (DwmGetWindowAttributeRect(hwnd, 9 /* DWMWA_EXTENDED_FRAME_BOUNDS */,
            out MonitorController.NativeRect rect, Marshal.SizeOf<MonitorController.NativeRect>()) == 0)
        {
            bounds = Rectangle.FromLTRB(rect.Left, rect.Top, rect.Right, rect.Bottom);
            return bounds.Width > 0 && bounds.Height > 0;
        }

        if (!GetWindowRect(hwnd, out rect))
            return false;

        bounds = Rectangle.FromLTRB(rect.Left, rect.Top, rect.Right, rect.Bottom);
        return bounds.Width > 0 && bounds.Height > 0;
    }

    public void Dispose()
    {
        if (_disposed)
            return;
        _disposed = true;
        try
        {
            if (!_pillForm.IsDisposed)
            {
                _pillForm.Close();
                _pillForm.Dispose();
            }
        }
        catch { }
    }

    private enum WindowButtonAction
    {
        Close,
        Minimize,
        ToggleMaximize
    }

    private sealed class WindowControlsPillForm : Form
    {
        private const int WsExToolWindow = 0x00000080;
        private const int WsExNoActivate = 0x08000000;
        private const int WmMouseActivate = 0x0021;
        private const int MaNoActivate = 3;
        private const uint SwpNoActivate = 0x0010;
        private const uint SwpShowWindow = 0x0040;
        private static readonly IntPtr HwndTopmost = new(-1);

        private readonly Action<WindowButtonAction> _onAction;
        private int _hoverIndex = -1;
        private bool _isZoomed;

        private readonly Rectangle[] _hitRects =
        {
            new(9, 4, 15, 16),
            new(27, 4, 15, 16),
            new(45, 4, 15, 16)
        };

        public WindowControlsPillForm(Action<WindowButtonAction> onAction)
        {
            _onAction = onAction;
            FormBorderStyle = FormBorderStyle.None;
            ShowInTaskbar = false;
            StartPosition = FormStartPosition.Manual;
            TopMost = true;
            DoubleBuffered = true;
            BackColor = Color.FromArgb(20, 32, 52);
            Size = new Size(70, 24);
            Cursor = Cursors.Hand;
        }

        protected override bool ShowWithoutActivation => true;

        protected override CreateParams CreateParams
        {
            get
            {
                var cp = base.CreateParams;
                cp.ExStyle |= WsExToolWindow | WsExNoActivate;
                return cp;
            }
        }

        public void ShowAt(int x, int y, int width, int height, bool isZoomed)
        {
            _isZoomed = isZoomed;
            if (!IsHandleCreated)
                CreateHandle();

            UpdateRoundedRegion(width, height);
            DesktopLayerForm.SetWindowPos(
                Handle,
                HwndTopmost,
                x, y, width, height,
                SwpNoActivate | SwpShowWindow);
            Invalidate();
        }

        public void HideOverlay()
        {
            if (Visible)
                Hide();
            _hoverIndex = -1;
        }

        private void UpdateRoundedRegion(int width, int height)
        {
            using var path = CreateRoundedRectPath(new Rectangle(0, 0, width, height), height);
            Region?.Dispose();
            Region = new Region(path);
        }

        protected override void WndProc(ref Message m)
        {
            if (m.Msg == WmMouseActivate)
            {
                m.Result = (IntPtr)MaNoActivate;
                return;
            }
            base.WndProc(ref m);
        }

        protected override void OnMouseMove(MouseEventArgs e)
        {
            base.OnMouseMove(e);
            int next = HitTestButton(e.Location);
            if (next != _hoverIndex)
            {
                _hoverIndex = next;
                Invalidate();
            }
        }

        protected override void OnMouseLeave(EventArgs e)
        {
            base.OnMouseLeave(e);
            if (_hoverIndex != -1)
            {
                _hoverIndex = -1;
                Invalidate();
            }
        }

        protected override void OnMouseUp(MouseEventArgs e)
        {
            base.OnMouseUp(e);
            if (e.Button != MouseButtons.Left)
                return;

            int idx = HitTestButton(e.Location);
            if (idx == 0) _onAction(WindowButtonAction.Close);
            else if (idx == 1) _onAction(WindowButtonAction.Minimize);
            else if (idx == 2) _onAction(WindowButtonAction.ToggleMaximize);
        }

        private int HitTestButton(Point p)
        {
            for (int i = 0; i < _hitRects.Length; i++)
            {
                if (_hitRects[i].Contains(p))
                    return i;
            }
            return -1;
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
            var bounds = new Rectangle(0, 0, Width - 1, Height - 1);

            using (var bgPath = CreateRoundedRectPath(bounds, Height - 1))
            using (var bgBrush = new LinearGradientBrush(
                new Point(0, 0),
                new Point(0, Height),
                Color.FromArgb(238, 30, 48, 74),
                Color.FromArgb(238, 14, 24, 42)))
            using (var borderPen = new Pen(Color.FromArgb(135, 225, 240, 255), 1f))
            {
                e.Graphics.FillPath(bgBrush, bgPath);
                e.Graphics.DrawPath(borderPen, bgPath);
            }

            Color[] fills =
            {
                Color.FromArgb(255, 95, 87),
                Color.FromArgb(254, 188, 46),
                Color.FromArgb(40, 200, 64)
            };

            for (int i = 0; i < 3; i++)
            {
                int cx = 10 + i * 18;
                int cy = 6;
                const int d = 12;

                var color = fills[i];
                if (_hoverIndex == i)
                    color = ControlPaint.Light(color, 0.14f);

                using (var dotBrush = new SolidBrush(color))
                    e.Graphics.FillEllipse(dotBrush, cx, cy, d, d);

                using (var rimPen = new Pen(Color.FromArgb(90, 0, 0, 0), 1f))
                    e.Graphics.DrawEllipse(rimPen, cx, cy, d, d);

                if (_hoverIndex != -1)
                {
                    using var glyphPen = new Pen(Color.FromArgb(200, 45, 25, 15), 1.45f)
                    {
                        StartCap = LineCap.Round,
                        EndCap = LineCap.Round
                    };

                    if (i == 0)
                    {
                        e.Graphics.DrawLine(glyphPen, cx + 3.5f, cy + 3.5f, cx + d - 3.5f, cy + d - 3.5f);
                        e.Graphics.DrawLine(glyphPen, cx + d - 3.5f, cy + 3.5f, cx + 3.5f, cy + d - 3.5f);
                    }
                    else if (i == 1)
                    {
                        e.Graphics.DrawLine(glyphPen, cx + 3.2f, cy + d / 2f, cx + d - 3.2f, cy + d / 2f);
                    }
                    else
                    {
                        if (_isZoomed)
                        {
                            e.Graphics.DrawLine(glyphPen, cx + 3.5f, cy + 6f, cx + d - 3.5f, cy + 6f);
                        }
                        else
                        {
                            e.Graphics.DrawLine(glyphPen, cx + 3.5f, cy + d / 2f, cx + d - 3.5f, cy + d / 2f);
                            e.Graphics.DrawLine(glyphPen, cx + d / 2f, cy + 3.5f, cx + d / 2f, cy + d - 3.5f);
                        }
                    }
                }
            }
        }

        private static GraphicsPath CreateRoundedRectPath(Rectangle rect, int diameter)
        {
            var path = new GraphicsPath();
            int r = Math.Min(diameter, Math.Min(rect.Width, rect.Height));
            var arc = new Rectangle(rect.Location, new Size(r, r));

            path.AddArc(arc, 180, 90);
            arc.X = rect.Right - r;
            path.AddArc(arc, 270, 90);
            arc.Y = rect.Bottom - r;
            path.AddArc(arc, 0, 90);
            arc.X = rect.Left;
            path.AddArc(arc, 90, 90);
            path.CloseFigure();
            return path;
        }
    }

    private static long GetWindowStyle(IntPtr hwnd)
    {
        return IntPtr.Size == 8
            ? GetWindowLongPtr64(hwnd, GwlStyle).ToInt64()
            : GetWindowLong32(hwnd, GwlStyle);
    }

    [DllImport("user32.dll")]
    private static extern IntPtr GetForegroundWindow();

    [DllImport("user32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool IsWindow(IntPtr hwnd);

    [DllImport("user32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool IsWindowVisible(IntPtr hwnd);

    [DllImport("user32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool IsIconic(IntPtr hwnd);

    [DllImport("user32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool IsZoomed(IntPtr hwnd);

    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    private static extern int GetClassName(IntPtr window, StringBuilder className, int maxCount);

    [DllImport("user32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool GetWindowRect(IntPtr window, out MonitorController.NativeRect rect);

    [DllImport("user32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool PostMessage(IntPtr hWnd, int msg, IntPtr wParam, IntPtr lParam);

    [DllImport("user32.dll", EntryPoint = "GetWindowLong")]
    private static extern int GetWindowLong32(IntPtr hWnd, int nIndex);

    [DllImport("user32.dll", EntryPoint = "GetWindowLongPtr")]
    private static extern IntPtr GetWindowLongPtr64(IntPtr hWnd, int nIndex);

    [DllImport("dwmapi.dll", EntryPoint = "DwmGetWindowAttribute", PreserveSig = true)]
    private static extern int DwmGetWindowAttributeRect(
        IntPtr window, int attribute, out MonitorController.NativeRect value, int valueSize);

    [DllImport("dwmapi.dll", EntryPoint = "DwmGetWindowAttribute", PreserveSig = true)]
    private static extern int DwmGetWindowAttributeInt(
        IntPtr window, int attribute, out int value, int valueSize);
}
