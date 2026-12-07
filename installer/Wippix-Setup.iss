; Wippix Desktop Skin installer
#define MyAppName "Wippix Desktop"
#ifndef MyAppVersion
  #define MyAppVersion "0.5.8.2"
#endif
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
MinVersion=10.0.22000
OutputDir=Output
OutputBaseFilename=Wippix-Desktop-Setup
Compression=lzma2
SolidCompression=yes
WizardStyle=modern
Uninstallable=yes
UninstallDisplayName=Wippix Desktop Skin
CloseApplications=yes
RestartApplications=no
CloseApplicationsFilter=WippixDesktopHost.exe

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Files]
Source: "Install-Wippix.ps1"; DestDir: "{app}\scripts"; Flags: ignoreversion
Source: "Recovery-Guide.txt"; DestDir: "{app}"; Flags: ignoreversion
Source: "scripts\Stop-WippixHostForSetup.ps1"; Flags: dontcopy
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
Name: "{group}\Revert to Windows 11"; Filename: "{sys}\WindowsPowerShell\v1.0\powershell.exe"; Parameters: "-NoProfile -ExecutionPolicy Bypass -File ""{app}\scripts\Revert-Wippix.ps1"""; WorkingDir: "{app}\scripts"
Name: "{group}\Recovery Instructions"; Filename: "{sys}\notepad.exe"; Parameters: """{app}\Recovery-Guide.txt"""
Name: "{group}\Wippix Recovery Backups"; Filename: "{sys}\explorer.exe"; Parameters: """{localappdata}\WippixSkin\Backups"""

[UninstallRun]
Filename: "{sys}\WindowsPowerShell\v1.0\powershell.exe"; Parameters: "-NoProfile -NonInteractive -ExecutionPolicy Bypass -File ""{app}\scripts\Revert-Wippix.ps1"""; Flags: runhidden waituntilterminated

[Code]
function PrepareToInstall(var NeedsRestart: Boolean): String;
var
  ResultCode: Integer;
  PowerShellPath: String;
  ScriptPath: String;
  Params: String;
begin
  Result := '';
  ExtractTemporaryFile('Stop-WippixHostForSetup.ps1');
  ScriptPath := ExpandConstant('{tmp}\Stop-WippixHostForSetup.ps1');
  PowerShellPath := ExpandConstant('{sys}\WindowsPowerShell\v1.0\powershell.exe');
  Params := '-NoProfile -NonInteractive -ExecutionPolicy Bypass -File "' + ScriptPath + '"';
  if not Exec(PowerShellPath, Params, '', SW_HIDE, ewWaitUntilTerminated, ResultCode) then
    Result := 'Wippix could not be closed before the update. Close Wippix and try again.';
  if (Result = '') and (ResultCode <> 0) then
    Result := 'Wippix is still running. The installer has not replaced any files. Close Wippix from Task Manager, then run the installer again.';
end;

function ShellExecuteW(hwnd: HWND; lpOperation, lpFile, lpParameters, lpDirectory: string; nShowCmd: Integer): Integer;
  external 'ShellExecuteW@shell32.dll stdcall';

function IsUpdateMode(): Boolean;
var
  I: Integer;
begin
  Result := False;
  for I := 1 to ParamCount do
    if Uppercase(ParamStr(I)) = '/UPDATE' then
    begin
      Result := True;
      exit;
    end;
end;

function InitializeSetup(): Boolean;
begin
  // The 0.5.7.x updater launches the installer without /UPDATE. Detect an
  // existing Wippix installation and re-launch this same package silently.
  // Newer updater versions already pass /UPDATE and skip this hand-off.
  if (not IsUpdateMode()) and
     FileExists(ExpandConstant('{localappdata}\WippixSkin\installation.json')) then
  begin
    if ShellExecuteW(0, '', ExpandConstant('{srcexe}'),
      '/UPDATE /VERYSILENT /NORESTART /SP-', '', SW_HIDE) <= 32 then
      MsgBox('Wippix could not start the automatic update. Run the downloaded installer again.', mbError, MB_OK);
    Result := False;
    exit;
  end;

  if IsUpdateMode() then
  begin
    Result := FileExists(ExpandConstant('{localappdata}\WippixSkin\installation.json'));
    if not Result then
      MsgBox('The existing Wippix installation record was not found. Run the normal installer instead.', mbError, MB_OK);
    exit;
  end;

  Result := MsgBox(
    'Setup will first check Windows 11 compatibility, then request administrator approval to create a Windows System Restore point. It will also save the original appearance settings and wallpaper where possible before applying Wippix.' + #13#10 + #13#10 +
    'If the compatibility check or System Restore point creation fails, setup will stop before applying Wippix.' + #13#10 + #13#10 +
    'Important: the Wippix appearance backup and Windows System Restore point are recovery aids, NOT a complete disk image or personal-file backup. Keep important files backed up separately. A full system image is stronger protection.' + #13#10 + #13#10 +
    'Continue with Wippix installation?',
    mbConfirmation, MB_YESNO or MB_DEFBUTTON2) = IDYES;
end;

procedure CurStepChanged(CurStep: TSetupStep);
var
  ResultCode: Integer;
  PowerShellPath: String;
  Params: String;
  BootstrapperPath: String;
begin
  if CurStep = ssPostInstall then
  begin
    PowerShellPath := ExpandConstant('{sys}\WindowsPowerShell\v1.0\powershell.exe');

    if not IsUpdateMode() then
    begin
      WizardForm.StatusLabel.Caption := 'Checking Windows 11 compatibility...';
      Params := '-NoProfile -NonInteractive -ExecutionPolicy Bypass -File "' +
        ExpandConstant('{app}\scripts\\Test-WippixCompatibility.ps1') + '"';
  
      if not Exec(PowerShellPath, Params, ExpandConstant('{app}\scripts'),
        SW_HIDE, ewWaitUntilTerminated, ResultCode) then
        RaiseException('The Wippix Windows compatibility check could not be started.');
  
      if ResultCode <> 0 then
        RaiseException('This Windows installation did not pass the Wippix compatibility check. No Wippix appearance settings were applied.');
  
      WizardForm.StatusLabel.Caption := 'Requesting permission to create a Windows recovery point...';
      Params := '-NoProfile -NonInteractive -ExecutionPolicy Bypass -File "' +
        ExpandConstant('{app}\scripts\\Create-WindowsRestorePoint.ps1') + '"';
  
      if not ShellExec('runas', PowerShellPath, Params, ExpandConstant('{app}\scripts'),
        SW_HIDE, ewWaitUntilTerminated, ResultCode) then
        RaiseException('Windows System Restore point creation was not approved or could not be started. Wippix has not applied appearance changes.');
  
      if ResultCode <> 0 then
        RaiseException('Windows could not create a System Restore point. Setup has stopped before applying Wippix. Check System Protection and try again.');
  
  
    end;

    WizardForm.StatusLabel.Caption := 'Checking and preparing Microsoft WebView2 Runtime...';
    PowerShellPath := ExpandConstant('{sys}\WindowsPowerShell\v1.0\powershell.exe');
    Params := '-NoProfile -NonInteractive -ExecutionPolicy Bypass -File "' +
      ExpandConstant('{app}\scripts\Ensure-WebView2Runtime.ps1') + '" -BootstrapperPath "' +
      ExpandConstant('{app}\WebView2Setup.exe') + '"';

    if not Exec(PowerShellPath, Params, ExpandConstant('{app}\scripts'),
      SW_HIDE, ewWaitUntilTerminated, ResultCode) then
      RaiseException('The WebView2 prerequisite check could not be started. See %LOCALAPPDATA%\WippixSkin\Logs\webview2-install.log.');

    if ResultCode <> 0 then
      RaiseException('Microsoft WebView2 Runtime could not be confirmed or installed (exit code ' +
        IntToStr(ResultCode) + '). Details: %LOCALAPPDATA%\WippixSkin\Logs\webview2-install.log. No Wippix appearance settings were applied.');

    DeleteFile(ExpandConstant('{app}\WebView2Setup.exe'));

    if not IsUpdateMode() then
    begin
      WizardForm.StatusLabel.Caption := 'Creating and verifying the appearance backup, then applying Wippix...';
      PowerShellPath := ExpandConstant('{sys}\WindowsPowerShell\v1.0\powershell.exe');
      Params := '-NoProfile -NonInteractive -ExecutionPolicy Bypass -File "' +
        ExpandConstant('{app}\scripts\Install-Wippix.ps1') + '"';
  
      if not Exec(PowerShellPath, Params, ExpandConstant('{app}\scripts'),
        SW_HIDE, ewWaitUntilTerminated, ResultCode) then
        RaiseException('Windows PowerShell could not be started. No Wippix changes were applied.');
  
      if ResultCode <> 0 then
        RaiseException('Wippix setup did not complete. The installer attempted to restore your original appearance. Your backup has been kept for recovery.');
  
  
    end;

    WizardForm.StatusLabel.Caption := 'Starting Wippix and checking that it stays running...';
    Params := '-NoProfile -NonInteractive -ExecutionPolicy Bypass -File "' +
      ExpandConstant('{app}\scripts\Start-WippixHost.ps1') + '" -HostExecutablePath "' +
      ExpandConstant('{app}\WippixDesktopHost.exe') + '"';

    if not Exec(PowerShellPath, Params, ExpandConstant('{app}\scripts'),
      SW_HIDE, ewWaitUntilTerminated, ResultCode) then
      ResultCode := -1;

    if ResultCode <> 0 then
    begin
      if not IsUpdateMode() then
        Exec(PowerShellPath,
          '-NoProfile -NonInteractive -ExecutionPolicy Bypass -File "' +
          ExpandConstant('{app}\scripts\Revert-Wippix.ps1') + '"',
          ExpandConstant('{app}\scripts'), SW_HIDE, ewWaitUntilTerminated, ResultCode);
      RaiseException('Wippix could not stay running. Your existing appearance backup has been preserved. Use Start Menu > Wippix Desktop > Revert to Windows 11 if recovery is needed.');
    end;
  end;
end;
