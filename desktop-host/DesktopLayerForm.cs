using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;
using System.Diagnostics;
using System.Drawing;
using System.Runtime.InteropServices;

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
    private bool _attachedToDesktop;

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
            core.AddHostObjectToScript("wippixSystem", new WindowsSystemBridge());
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
