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
        Application.SetUnhandledExceptionMode(UnhandledExceptionMode.CatchException);
        Application.ThreadException += (_, eventArgs) => LogHostException("UIThread", eventArgs.Exception);
        AppDomain.CurrentDomain.UnhandledException += (_, eventArgs) =>
        {
            if (eventArgs.ExceptionObject is Exception ex)
                LogHostException("AppDomain", ex);
        };
        ApplicationConfiguration.Initialize();

        try
        {
            Application.Run(new DesktopLayerForm());
        }
        catch (Exception exception)
        {
            LogHostException("Main", exception);
            MessageBox.Show(
                "Wippix could not start its desktop layer. Windows Explorer and your Windows shell have not been replaced.\n\n" +
                exception.Message,
                "Wippix Desktop",
                MessageBoxButtons.OK,
                MessageBoxIcon.Warning);
        }
    }

    private static void LogHostException(string source, Exception exception)
    {
        try
        {
            var logDirectory = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                "WippixSkin");
            Directory.CreateDirectory(logDirectory);
            var logPath = Path.Combine(logDirectory, "host-crash.log");
            var entry = $"[{DateTime.UtcNow:O}] [{source}] {exception}\n\n";
            File.AppendAllText(logPath, entry);
        }
        catch
        {
            // Never throw from the crash logger.
        }
    }
}
