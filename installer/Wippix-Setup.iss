; Wippix Desktop Skin installer
#define MyAppName "Wippix Desktop"
#define MyAppVersion "0.1.0"
#define MyAppPublisher "Dnl24x"

[Setup]
AppId={{A4C9F80B-37AE-4F52-AD0D-95F8F21A62A1}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppPublisher={#MyAppPublisher}
DefaultDirName={localappdata}\Programs\Wippix Desktop Skin
DefaultGroupName=Wippix Desktop
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64
ArchitecturesInstallIn64BitMode=x64
MinVersion=10.0
OutputDir=Output
OutputBaseFilename=Wippix-Desktop-Setup
Compression=lzma2
SolidCompression=yes
WizardStyle=modern
Uninstallable=yes
UninstallDisplayName=Wippix Desktop Skin

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "startmenuicon"; Description: "Create Start Menu shortcuts"; GroupDescription: "Shortcuts:"; Flags: checkedonce

[Files]
Source: "Install-Wippix.ps1"; DestDir: "{app}\scripts"; Flags: ignoreversion
Source: "scripts\*.ps1"; DestDir: "{app}\scripts"; Flags: ignoreversion
Source: "HostBuild\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "WebView2Setup.exe"; DestDir: "{app}"; Flags: ignoreversion
Source: "..\index.html"; DestDir: "{app}\desktop"; Flags: ignoreversion
Source: "..\*.js"; DestDir: "{app}\desktop"; Flags: ignoreversion
Source: "..\*.css"; DestDir: "{app}\desktop"; Flags: ignoreversion
Source: "..\*.png"; DestDir: "{app}\desktop"; Flags: ignoreversion skipifsourcedoesntexist
Source: "..\*.svg"; DestDir: "{app}\desktop"; Flags: ignoreversion skipifsourcedoesntexist
Source: "..\assets\*"; DestDir: "{app}\desktop\assets"; Flags: ignoreversion recursesubdirs createallsubdirs skipifsourcedoesntexist
Source: "..\public\*"; DestDir: "{app}\desktop\public"; Flags: ignoreversion recursesubdirs createallsubdirs skipifsourcedoesntexist
Source: "..\updates\*"; DestDir: "{app}\desktop\updates"; Flags: ignoreversion recursesubdirs createallsubdirs skipifsourcedoesntexist

[Icons]
Name: "{group}\Revert to Windows 11"; Filename: "{sys}\WindowsPowerShell\v1.0\powershell.exe"; Parameters: "-NoProfile -ExecutionPolicy Bypass -File ""{app}\scripts\Revert-Wippix.ps1"""; WorkingDir: "{app}\scripts"; Tasks: startmenuicon

[UninstallRun]
Filename: "{sys}\WindowsPowerShell\v1.0\powershell.exe"; Parameters: "-NoProfile -NonInteractive -ExecutionPolicy Bypass -File ""{app}\scripts\Revert-Wippix.ps1"""; Flags: runhidden waituntilterminated

[Code]
procedure CurStepChanged(CurStep: TSetupStep);
var
  ResultCode: Integer;
  PowerShellPath: String;
  Params: String;
  BootstrapperPath: String;
  HostPath: String;
begin
  if CurStep = ssPostInstall then
  begin
    WizardForm.StatusLabel.Caption := 'Preparing the Wippix desktop renderer...';
    BootstrapperPath := ExpandConstant('{app}\WebView2Setup.exe');

    if not Exec(BootstrapperPath, '/silent /install', ExpandConstant('{app}'),
      SW_HIDE, ewWaitUntilTerminated, ResultCode) then
      RaiseException('The Microsoft WebView2 Runtime installer could not be started.');

    if ResultCode <> 0 then
      RaiseException('The Microsoft WebView2 Runtime could not be installed. No Wippix appearance settings were applied.');

    DeleteFile(BootstrapperPath);

    WizardForm.StatusLabel.Caption := 'Applying Wippix and starting the desktop layer...';
    PowerShellPath := ExpandConstant('{sys}\WindowsPowerShell\v1.0\powershell.exe');
    Params := '-NoProfile -NonInteractive -ExecutionPolicy Bypass -File "' +
      ExpandConstant('{app}\scripts\Install-Wippix.ps1') + '"';

    if not Exec(PowerShellPath, Params, ExpandConstant('{app}\scripts'),
      SW_HIDE, ewWaitUntilTerminated, ResultCode) then
      RaiseException('Windows PowerShell could not be started. No Wippix changes were applied.');

    if ResultCode <> 0 then
      RaiseException('Wippix setup did not complete. The installer attempted to restore your original appearance. Your backup has been kept for recovery.');

    HostPath := ExpandConstant('{app}\WippixDesktopHost.exe');
    if not Exec(HostPath, '', ExpandConstant('{app}'), SW_HIDE, ewNoWait, ResultCode) then
    begin
      Exec(PowerShellPath,
        '-NoProfile -NonInteractive -ExecutionPolicy Bypass -File "' +
        ExpandConstant('{app}\scripts\Revert-Wippix.ps1') + '"',
        ExpandConstant('{app}\scripts'), SW_HIDE, ewWaitUntilTerminated, ResultCode);
      RaiseException('The Wippix desktop renderer could not be started. The installer attempted to revert the Windows appearance.');
    end;
  end;
end;
