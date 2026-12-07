namespace WippixDesktopHost;

internal static class Program
{
    [STAThread]
    private static void Main(string[] args)
    {
        if (args.Length == 2 && args[0] == "--restore-taskbar-on-exit" && int.TryParse(args[1], out var hostProcessId))
        {
            TaskbarRecoveryWatchdog.Run(hostProcessId);
            return;
        }
        using var mutex = new Mutex(
            initiallyOwned: true,
            name: @"Local\WippixDesktopHost",
            createdNew: out var createdNew);

        if (!createdNew)
            return;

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
