namespace WippixDesktopHost;

internal static class Program
{
    [STAThread]
    private static void Main(string[] args)
    {
        if (args.Length >= 6 && args[0] == "--restore-taskbar-on-exit" &&
            int.TryParse(args[1], out var hostProcessId) &&
            int.TryParse(args[2], out var left) &&
            int.TryParse(args[3], out var top) &&
            int.TryParse(args[4], out var right) &&
            int.TryParse(args[5], out var bottom))
        {
            var extraWorkAreas = args.Length >= 7 ? args[6] : string.Empty;
            uint? originalTaskbarState = args.Length >= 8 && uint.TryParse(args[7], out var state)
                ? state
                : null;
            TaskbarRecoveryWatchdog.Run(
                hostProcessId,
                System.Drawing.Rectangle.FromLTRB(left, top, right, bottom),
                extraWorkAreas,
                originalTaskbarState);
            return;
        }
        using var mutex = new Mutex(
            initiallyOwned: true,
            name: @"Local\WippixDesktopHost",
            createdNew: out var createdNew);

        if (!createdNew)
            return;

        Application.SetHighDpiMode(HighDpiMode.PerMonitorV2);
        ApplicationConfiguration.Initialize();

        try
        {
            Application.Run(new DesktopLayerForm());
        }
        catch (Exception exception)
        {
            MessageBox.Show(
                "Wippix could not start its desktop layer. Windows Explorer and your Windows shell have not been replaced.\n\n" +
                exception.Message,
                "Wippix Desktop",
                MessageBoxButtons.OK,
                MessageBoxIcon.Warning);
        }
    }
}
