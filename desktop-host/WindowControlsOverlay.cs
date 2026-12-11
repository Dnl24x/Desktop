using System.Drawing;
using System.Drawing.Drawing2D;
using System.Runtime.InteropServices;
using System.Text;

namespace WippixDesktopHost;

/// <summary>
/// Draws Wippix's three round window controls on the top-RIGHT of the foreground Windows
/// window, directly over the native square minimise / maximise / close buttons.
/// The cover is painted with the title bar's own colour so it reads as a native replacement.
/// </summary>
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

    // Native Windows caption buttons: 3 buttons x 46 px wide, 32 px tall at 100% scaling.
    private const int NativeSlotWidth = 46;
    private const int NativeCaptionHeight = 32;

    private readonly Func<IEnumerable<IntPtr>> _getIgnoredHandles;
    private readonly Action<IntPtr> _onMaximizeRequested;
    private readonly WindowControlsPillForm _pillForm;
    private IntPtr _targetHwnd;
    private Rectangle _lastTargetBounds;
    private bool _lastZoomed;
    private bool _disposed;
    private Color _cachedBackground = Color.FromArgb(32, 34, 40);
    private IntPtr _cachedBackgroundHwnd;
    private int _cachedBackgroundWidth;
    private bool _cachedBackgroundZoomed;
    private DateTime _cachedBackgroundUtc = DateTime.MinValue;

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

        var zoomed = IsZoomed(fg);
        if (fg == _targetHwnd && bounds == _lastTargetBounds && zoomed == _lastZoomed && _pillForm.Visible)
            return;

        _targetHwnd = fg;
        _lastTargetBounds = bounds;
        _lastZoomed = zoomed;

        var dpi = GetDpiForWindowSafe(fg);
        var scale = dpi / 96.0;
        var width = (int)Math.Round(NativeSlotWidth * 3 * scale);
        var height = (int)Math.Round(NativeCaptionHeight * scale);

        var x = bounds.Right - width;
        var y = bounds.Top;
        x = Math.Clamp(x, monitorBounds.Left, Math.Max(monitorBounds.Left, monitorBounds.Right - width));
        y = Math.Clamp(y, monitorBounds.Top, Math.Max(monitorBounds.Top, monitorBounds.Bottom - height));

        // Re-sample only when the target changes or the cached colour is stale; dragging a window
        // fires Refresh constantly and a screen read on every move would be wasteful.
        var needsSample = _cachedBackgroundHwnd != fg ||
                          _cachedBackgroundWidth != width ||
                          _cachedBackgroundZoomed != zoomed ||
                          DateTime.UtcNow - _cachedBackgroundUtc > TimeSpan.FromSeconds(2);
        if (needsSample)
        {
            _cachedBackground = SampleTitleBarColor(x, y, width, height, scale, monitorBounds);
            _cachedBackgroundHwnd = fg;
            _cachedBackgroundWidth = width;
            _cachedBackgroundZoomed = zoomed;
            _cachedBackgroundUtc = DateTime.UtcNow;
        }

        _pillForm.ShowAt(x, y, width, height, zoomed, scale, _cachedBackground);
    }

    /// <summary>Samples a pixel just left of the native buttons so the cover matches the title bar.</summary>
    private Color SampleTitleBarColor(int x, int y, int width, int height, double scale, Rectangle monitorBounds)
    {
        try
        {
            var sampleX = x - (int)Math.Round(10 * scale);
            var sampleY = y + Math.Max(3, height / 2 - 2);
            if (sampleX < monitorBounds.Left || sampleX >= monitorBounds.Right ||
                sampleY < monitorBounds.Top || sampleY >= monitorBounds.Bottom)
                return _pillForm.FallbackColor;

            // Do not sample our own overlay if it is currently covering that pixel.
            if (_pillForm.Visible && _pillForm.Bounds.Contains(sampleX, sampleY))
                return _pillForm.CurrentBackground;

            using var bitmap = new Bitmap(1, 1);
            using (var g = Graphics.FromImage(bitmap))
                g.CopyFromScreen(sampleX, sampleY, 0, 0, new Size(1, 1));
            var pixel = bitmap.GetPixel(0, 0);
            return Color.FromArgb(255, pixel.R, pixel.G, pixel.B);
        }
        catch
        {
            return _pillForm.FallbackColor;
        }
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

        if (bounds.Width < 320 || bounds.Height < 160)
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

    private static int GetDpiForWindowSafe(IntPtr hwnd)
    {
        try
        {
            var dpi = (int)GetDpiForWindow(hwnd);
            return dpi >= 96 ? dpi : 96;
        }
        catch
        {
            return 96;
        }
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

        // Visual order on the right, matching Windows: minimise, maximise, close (close at the far right).
        private static readonly Color[] Fills =
        {
            Color.FromArgb(254, 188, 46),
            Color.FromArgb(40, 200, 64),
            Color.FromArgb(255, 95, 87)
        };

        private readonly Action<WindowButtonAction> _onAction;
        private readonly System.Windows.Forms.Timer _animationTimer = new() { Interval = 15 };
        private readonly float[] _hover = new float[3];
        private int _hoverIndex = -1;
        private int _pressedIndex = -1;
        private float _opacityTarget = 1f;
        private bool _isZoomed;
        private double _scale = 1.0;
        private Color _background = Color.FromArgb(32, 34, 40);

        public Color FallbackColor { get; } = Color.FromArgb(32, 34, 40);
        public Color CurrentBackground => _background;

        public WindowControlsPillForm(Action<WindowButtonAction> onAction)
        {
            _onAction = onAction;
            FormBorderStyle = FormBorderStyle.None;
            ShowInTaskbar = false;
            StartPosition = FormStartPosition.Manual;
            TopMost = true;
            DoubleBuffered = true;
            BackColor = _background;
            Size = new Size(138, 32);
            Cursor = Cursors.Hand;
            Opacity = 0;
            _animationTimer.Tick += (_, _) => AnimationTick();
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

        public void ShowAt(int x, int y, int width, int height, bool isZoomed, double scale, Color background)
        {
            _isZoomed = isZoomed;
            _scale = scale;
            _background = background;
            BackColor = background;
            _opacityTarget = 1f;
            if (!IsHandleCreated)
                CreateHandle();

            UpdateShapeRegion(width, height);
            DesktopLayerForm.SetWindowPos(
                Handle,
                HwndTopmost,
                x, y, width, height,
                SwpNoActivate | SwpShowWindow);
            Invalidate();
            if (!_animationTimer.Enabled)
                _animationTimer.Start();
        }

        public void HideOverlay()
        {
            if (!Visible)
                return;
            _hoverIndex = -1;
            _pressedIndex = -1;
            _opacityTarget = 0f;
            Hide();
            Opacity = 0;
        }

        private void AnimationTick()
        {
            var changed = false;

            for (var i = 0; i < _hover.Length; i++)
            {
                var target = _hoverIndex == i ? 1f : 0f;
                var delta = target - _hover[i];
                if (Math.Abs(delta) > 0.01f)
                {
                    _hover[i] += delta * 0.32f;
                    changed = true;
                }
                else if (_hover[i] != target)
                {
                    _hover[i] = target;
                    changed = true;
                }
            }

            if (Visible)
            {
                var opacityDelta = _opacityTarget - (float)Opacity;
                if (Math.Abs(opacityDelta) > 0.02f)
                {
                    Opacity = Math.Clamp(Opacity + opacityDelta * 0.35, 0, 1);
                    changed = true;
                }
                else if (Math.Abs(Opacity - _opacityTarget) > 0.001)
                {
                    Opacity = _opacityTarget;
                }
            }

            if (changed)
                Invalidate();
            else if (!Visible)
                _animationTimer.Stop();
        }

        private void UpdateShapeRegion(int width, int height)
        {
            using var path = CreateShapePath(new Rectangle(0, 0, width, height));
            Region?.Dispose();
            Region = new Region(path);
        }

        /// <summary>Square cover; only the top-right corner follows the window's rounded corner when not maximised.</summary>
        private GraphicsPath CreateShapePath(Rectangle rect)
        {
            var path = new GraphicsPath();
            var radius = _isZoomed ? 0 : (int)Math.Round(8 * _scale);
            if (radius <= 0)
            {
                path.AddRectangle(rect);
                return path;
            }

            var d = radius * 2;
            path.AddLine(rect.Left, rect.Top, rect.Right - d, rect.Top);
            path.AddArc(rect.Right - d, rect.Top, d, d, 270, 90);
            path.AddLine(rect.Right, rect.Top + radius, rect.Right, rect.Bottom);
            path.AddLine(rect.Right, rect.Bottom, rect.Left, rect.Bottom);
            path.CloseFigure();
            return path;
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
            var next = HitTestButton(e.Location);
            if (next != _hoverIndex)
            {
                _hoverIndex = next;
                if (!_animationTimer.Enabled)
                    _animationTimer.Start();
            }
        }

        protected override void OnMouseLeave(EventArgs e)
        {
            base.OnMouseLeave(e);
            _pressedIndex = -1;
            if (_hoverIndex != -1)
            {
                _hoverIndex = -1;
                if (!_animationTimer.Enabled)
                    _animationTimer.Start();
            }
        }

        protected override void OnMouseDown(MouseEventArgs e)
        {
            base.OnMouseDown(e);
            if (e.Button == MouseButtons.Left)
            {
                _pressedIndex = HitTestButton(e.Location);
                Invalidate();
            }
        }

        protected override void OnMouseUp(MouseEventArgs e)
        {
            base.OnMouseUp(e);
            if (e.Button != MouseButtons.Left)
                return;

            var idx = HitTestButton(e.Location);
            var pressed = _pressedIndex;
            _pressedIndex = -1;
            Invalidate();
            if (idx < 0 || idx != pressed)
                return;

            if (idx == 0) _onAction(WindowButtonAction.Minimize);
            else if (idx == 1) _onAction(WindowButtonAction.ToggleMaximize);
            else if (idx == 2) _onAction(WindowButtonAction.Close);
        }

        private int HitTestButton(Point p)
        {
            var slot = Width / 3.0;
            if (p.Y < 0 || p.Y >= Height || p.X < 0 || p.X >= Width)
                return -1;
            return Math.Min(2, (int)(p.X / slot));
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            var g = e.Graphics;
            g.SmoothingMode = SmoothingMode.AntiAlias;
            g.Clear(_background);

            var slot = Width / 3f;
            var baseDiameter = (float)(13 * _scale);

            for (var i = 0; i < 3; i++)
            {
                var h = _hover[i];
                var pressedShrink = _pressedIndex == i ? 0.88f : 1f;
                var d = baseDiameter * (1f + 0.14f * h) * pressedShrink;
                var cx = slot * i + slot / 2f;
                var cy = Height / 2f;
                var rect = new RectangleF(cx - d / 2f, cy - d / 2f, d, d);

                var color = Fills[i];
                if (h > 0.01f)
                    color = BlendToward(color, Color.White, 0.16f * h);

                // Soft glow under the active circle.
                if (h > 0.05f)
                {
                    var glow = RectangleF.Inflate(rect, 3f * (float)_scale, 3f * (float)_scale);
                    using var glowBrush = new SolidBrush(Color.FromArgb((int)(60 * h), color));
                    g.FillEllipse(glowBrush, glow);
                }

                using (var fill = new SolidBrush(color))
                    g.FillEllipse(fill, rect);

                using (var rim = new Pen(Color.FromArgb(70, 0, 0, 0), 1f))
                    g.DrawEllipse(rim, rect);

                using (var shine = new LinearGradientBrush(
                    rect,
                    Color.FromArgb(90, 255, 255, 255),
                    Color.FromArgb(0, 255, 255, 255),
                    LinearGradientMode.Vertical))
                    g.FillEllipse(shine, RectangleF.Inflate(rect, -1f, -1f));

                if (h > 0.05f)
                    DrawGlyph(g, i, rect, h);
            }
        }

        private void DrawGlyph(Graphics g, int index, RectangleF rect, float amount)
        {
            using var pen = new Pen(Color.FromArgb((int)(210 * amount), 45, 25, 15), (float)(1.5 * _scale))
            {
                StartCap = LineCap.Round,
                EndCap = LineCap.Round
            };
            var cx = rect.Left + rect.Width / 2f;
            var cy = rect.Top + rect.Height / 2f;
            var r = rect.Width * 0.22f;

            if (index == 2)
            {
                g.DrawLine(pen, cx - r, cy - r, cx + r, cy + r);
                g.DrawLine(pen, cx + r, cy - r, cx - r, cy + r);
            }
            else if (index == 0)
            {
                g.DrawLine(pen, cx - r, cy, cx + r, cy);
            }
            else if (_isZoomed)
            {
                g.DrawRectangle(pen, cx - r, cy - r * 0.55f, r * 1.7f, r * 1.7f);
            }
            else
            {
                g.DrawLine(pen, cx - r, cy, cx + r, cy);
                g.DrawLine(pen, cx, cy - r, cx, cy + r);
            }
        }

        private static Color BlendToward(Color source, Color target, float amount)
        {
            var a = Math.Clamp(amount, 0f, 1f);
            return Color.FromArgb(
                source.A,
                (int)(source.R + (target.R - source.R) * a),
                (int)(source.G + (target.G - source.G) * a),
                (int)(source.B + (target.B - source.B) * a));
        }

        protected override void Dispose(bool disposing)
        {
            if (disposing)
            {
                _animationTimer.Stop();
                _animationTimer.Dispose();
            }
            base.Dispose(disposing);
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
    private static extern uint GetDpiForWindow(IntPtr hwnd);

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
