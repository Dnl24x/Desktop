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
begin
  if CurStep = ssPostInstall then
  begin
    WizardForm.StatusLabel.Caption := 'Applying Wippix appearance settings...';
    PowerShellPath := ExpandConstant('{sys}\WindowsPowerShell\v1.0\powershell.exe');
    Params := '-NoProfile -NonInteractive -ExecutionPolicy Bypass -File "' +
      ExpandConstant('{app}\scripts\Install-Wippix.ps1') + '"';

    if not Exec(PowerShellPath, Params, ExpandConstant('{app}\scripts'),
      SW_HIDE, ewWaitUntilTerminated, ResultCode) then
      RaiseException('Windows PowerShell could not be started. No Wippix changes were applied.');

    if ResultCode <> 0 then
      RaiseException('Wippix setup did not complete. The installer attempted to restore your original appearance. Your backup has been kept for recovery.');
  end;
end;
