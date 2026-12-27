@echo off
rem PixelRelay Helper: the one file PixelRelay needs on a Windows PC. Double-click to run.
rem Everything below the marker line is PowerShell; this top part only starts it.
setlocal
title PixelRelay Helper
set "PR_SELF=%~f0"
set "PR_ARGS=%*"
powershell -NoProfile -ExecutionPolicy Bypass -Command "iex ((Get-Content -Raw -LiteralPath $env:PR_SELF) -split '(?m)^#PSSTART.*$',2)[1]"
set "PR_CODE=%ERRORLEVEL%"
rem Started at sign-in, and all went well: the window closes by itself.
if /i "%~1"=="-Start" if "%PR_CODE%"=="0" exit 0
echo.
if not defined PR_NOPAUSE if not defined PIXELRELAY_NOPAUSE pause
exit /b %PR_CODE%
#PSSTART ---------------------------------------------------------------------------------------

# What this does:
#   It reads the package PixelRelay wrote on the handheld (PixelRelay/package.json), and does what
#   the package says and nothing else. A package says one of two things:
#     "server"  set up a RomM server on this PC;
#     "games"   copy the chosen games over the cable, to the server's library and to the handheld,
#               both in one run.
#   Setting up the server and moving games are two runs of this same file.
#
# What it writes back to the handheld, besides the games: one small file, PixelRelay/helper-result.json,
#   after the last copy, that says how the run ended.
#
# What it never does:
#   It never deletes or replaces a file of yours, never touches a save, never changes RomM's settings
#   or its database, and never needs your password. A game that is already there with the same size
#   is passed over. One with another size is left as it is and listed at the end.
#
# What it downloads, and from where:
#   - Google's connection tool for Android (adb, "platform-tools"), from dl.google.com, into its own
#     folder, and only when this PC has none;
#   - for a server: Docker Desktop from Microsoft's package service or Docker, RomM's own images from
#     Docker Hub, and one small text file from the PixelRelay repository that names the RomM version
#     that was last tested.
#   It sends nothing about this PC anywhere.
#
# Run with -Start, as it is at sign-in, it only starts the server: it asks nothing, installs nothing
# and needs no administrator rights.
#
# For tests (a double-click uses none of them):
#   PIXELRELAY_LIBRARY   the server's library (the folder that holds "roms"), in place of looking for it
#   PIXELRELAY_ADB       a program to run in place of adb
#   PIXELRELAY_PACKAGE   a package file to read in place of the one on the handheld
#   PIXELRELAY_NOPAUSE   no key is waited for at the end
#   PIXELRELAY_WAIT      the most seconds to wait for the handheld (otherwise it waits until it is there)
#   PIXELRELAY_DRYRUN    says what it is about to do, and does nothing
#   PIXELRELAY_TEST_FREE the free room on this PC, in bytes, in place of asking Windows

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

# ---- options (for testing, and for the runs this file starts itself; a double-click uses none) ----
$opt = @{ Root = $null; Port = 0; Name = 'pixelrelay-romm'; Version = $null; Yes = $false; NoBrowser = $false; NoFirewall = $false; SkipDocker = $false; Resumed = $false; Start = $false; NoStartup = $false; Server = $false }
$tokens = @([regex]::Matches([string]$env:PR_ARGS, '"([^"]*)"|(\S+)') | ForEach-Object { if ($_.Groups[1].Success) { $_.Groups[1].Value } else { $_.Groups[2].Value } })
for ($i = 0; $i -lt $tokens.Count; $i++) {
    switch -Regex ($tokens[$i]) {
        '^-Root$'       { $i++; $opt.Root = $tokens[$i] }
        '^-Port$'       { $i++; $opt.Port = [int]$tokens[$i] }
        '^-Name$'       { $i++; $opt.Name = $tokens[$i] }
        '^-Version$'    { $i++; $opt.Version = $tokens[$i] }
        '^-Yes$'        { $opt.Yes = $true }
        '^-NoBrowser$'  { $opt.NoBrowser = $true }
        '^-NoFirewall$' { $opt.NoFirewall = $true }
        '^-SkipDocker$' { $opt.SkipDocker = $true }
        '^-Resumed$'    { $opt.Resumed = $true }
        '^-Start$'      { $opt.Start = $true }
        '^-NoStartup$'  { $opt.NoStartup = $true }
        '^-Server$'     { $opt.Server = $true }
    }
}
$unattended = [bool]($env:PIXELRELAY_NOPAUSE -or $env:PR_NOPAUSE)

# ---- the log: next to this file when that folder can be written, else in the temp folder ----
$self = $env:PR_SELF
$utf8 = New-Object System.Text.UTF8Encoding($false)
$logFile = Join-Path (Split-Path -Parent $self) 'PixelRelay-Helper.log'
try { [IO.File]::AppendAllText($logFile, '', $utf8) } catch { $logFile = Join-Path $env:TEMP 'PixelRelay-Helper.log' }
function Log([string]$text) { [IO.File]::AppendAllText($logFile, (Get-Date -Format 'yyyy-MM-dd HH:mm:ss') + '  ' + $text + "`r`n", $utf8) }
function Say([string]$text, [string]$color = 'Gray') { Write-Host $text -ForegroundColor $color; Log $text }
function Step([string]$text) { Write-Host ''; Write-Host ('== ' + $text) -ForegroundColor Cyan; Log ('== ' + $text) }
function Stop-Here([string]$text, [int]$code = 1) {
    Write-Host ''; Write-Host $text -ForegroundColor Yellow; Log ('STOPPED: ' + $text)
    Write-Host ''; Write-Host ('A log of this run is at: ' + $logFile) -ForegroundColor DarkGray
    exit $code
}
function Ask-Yes([string]$question) {
    if ($opt.Yes) { Log ($question + ' -> yes (not asked)'); return $true }
    $answer = Read-Host ($question + ' (Y/N)')
    Log ($question + ' -> ' + $answer)
    return $answer -match '^\s*y'
}

# ---- the screen: counts are in tables, what to do is in numbered steps, and what to know is in points ----
function Heading([string]$text, [string]$color = 'White') { Write-Host ''; Say $text.ToUpperInvariant() $color }
function Point([string]$text, [string]$color = 'Gray') { Say ('   - ' + $text) $color }
function Row([int[]]$widths, $cells, [string]$color = 'Gray') {
    # A width below zero is a number's: set to the right.
    $line = '   '; for ($i = 0; $i -lt $widths.Count; $i++) { $w = [Math]::Abs($widths[$i]); $t = [string]$cells[$i]; if ($t.Length -gt $w) { $t = $t.Substring(0, $w - 2) + '..' }; $line += $(if ($widths[$i] -lt 0) { $t.PadLeft($w) } else { $t.PadRight($w) }) + '  ' }
    Say $line.TrimEnd() $color
}
function Show-Size([long]$bytes) { if ($bytes -ge 1GB) { return ('{0:N1} GB' -f ($bytes / 1GB)) }; if ($bytes -ge 1MB) { return ('{0:N0} MB' -f ($bytes / 1MB)) }; return ('{0:N0} KB' -f [Math]::Ceiling($bytes / 1KB)) }
function Count-Games([int]$n) { if ($n -eq 1) { return '1 game' }; return ('{0:N0} games' -f $n) }

function Show-Name {
    # The one look of this window: Disko, and the name.
    $art = @(
        '    __________',
        '   |  |____|  \      ####  ### #   # ##### #     ####  ##### #      ###  #   #',
        '   |           |     #   #  #   # #  #     #     #   # #     #     #   #  # #',
        '   |   o   o   |     ####   #    #   ####  #     ####  ####  #     #####   #',
        '   |    \_/    |     #      #   # #  #     #     #  #  #     #     #   #   #',
        '   |___________|     #     ### #   # ##### ##### #   # ##### ##### #   #   #'
    )
    Write-Host ''
    foreach ($line in $art) {
        $disko = $line.Substring(0, [Math]::Min(19, $line.Length)); $name = if ($line.Length -gt 19) { $line.Substring(19) } else { '' }
        Write-Host $disko -ForegroundColor Yellow -NoNewline; Write-Host $name -ForegroundColor White
    }
    Write-Host ''
    Log '---- PixelRelay Helper'
}

# =====================================================================================================
# The server: a RomM server on this PC
# =====================================================================================================

function New-Secret([int]$bytes = 32) {
    $buffer = New-Object byte[] $bytes
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($buffer)
    return -join ($buffer | ForEach-Object { $_.ToString('x2') })
}
function Test-Admin { return ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator) }
function Find-Docker {
    $found = Get-Command docker -ErrorAction SilentlyContinue
    if ($found) { return $found.Source }
    foreach ($path in @("$env:ProgramFiles\Docker\Docker\resources\bin\docker.exe", "$env:LOCALAPPDATA\Programs\DockerDesktop\resources\bin\docker.exe")) { if (Test-Path $path) { return $path } }
    return $null
}
function Find-DockerDesktop([string]$docker) {
    # Docker Desktop is installed for every user of the PC or for one, and its own program sits two folders above "docker".
    $places = @("$env:ProgramFiles\Docker\Docker\Docker Desktop.exe", "$env:LOCALAPPDATA\Programs\DockerDesktop\Docker Desktop.exe")
    if ($docker) { try { $places = @((Join-Path (Split-Path -Parent (Split-Path -Parent (Split-Path -Parent $docker))) 'Docker Desktop.exe')) + $places } catch { } }
    foreach ($path in $places) { if (Test-Path -LiteralPath $path) { return $path } }
    return $null
}
function Test-DockerOpen {
    return [bool](Get-Process -ErrorAction SilentlyContinue | Where-Object { $_.Name -like 'Docker Desktop*' -or $_.Name -like 'com.docker.*' })
}
function Test-DockerRuns([string]$docker) {
    if (-not $docker) { return $false }
    $old = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
    try {
        # The engine's own version has to come back. The program alone answering is not enough:
        # it does that even when the engine behind it never started.
        $version = (& $docker info --format '{{.ServerVersion}}' 2>$null | Out-String).Trim()
        return ($LASTEXITCODE -eq 0 -and $version -match '^\d+\.\d+')
    } catch { return $false } finally { $ErrorActionPreference = $old }
}
function Start-DockerDesktop([string]$docker, [int]$minutes, [bool]$quiet) {
    # Opens Docker Desktop and waits until its engine answers. True when it does.
    if (-not (Test-DockerOpen)) {
        $started = $false
        if ($quiet) {
            # Docker's own way to start without opening its window. Older versions do not have it.
            $old = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
            try { & $docker desktop start --detach 2>$null | Out-Null; $started = ($LASTEXITCODE -eq 0) } catch { } finally { $ErrorActionPreference = $old }
        }
        if (-not $started) {
            $desktop = Find-DockerDesktop $docker
            if ($desktop) { Start-Process -FilePath $desktop } else { Log 'Docker Desktop itself was not found.' }
        }
    }
    $deadline = (Get-Date).AddMinutes($minutes)
    while (-not (Test-DockerRuns $docker) -and (Get-Date) -lt $deadline) { Start-Sleep -Seconds 5; Write-Host '.' -NoNewline }
    Write-Host ''
    return (Test-DockerRuns $docker)
}
function Wait-RomM([int]$port, [int]$minutes) {
    # RomM's version once it answers, or null when it has not in time.
    $deadline = (Get-Date).AddMinutes($minutes)
    while ((Get-Date) -lt $deadline) {
        try {
            $reply = Invoke-WebRequest -Uri "http://localhost:$port/api/heartbeat" -UseBasicParsing -TimeoutSec 4
            if ($reply.StatusCode -eq 200 -and $reply.Content -match '"VERSION"\s*:\s*"([^"]+)"') { Write-Host ''; return $Matches[1] }
        } catch { }
        Start-Sleep -Seconds 4; Write-Host '.' -NoNewline
    }
    Write-Host ''
    return $null
}
function Read-Settings([string]$compose) {
    # The port and the name a server that is already set up goes by, from its own settings file.
    $text = Get-Content -Raw -LiteralPath $compose
    $found = @{ Port = 0; Name = $null }
    $match = [regex]::Match($text, '(?m)^\s*-\s*"?(\d+):8080"?')
    if ($match.Success) { $found.Port = [int]$match.Groups[1].Value }
    $match = [regex]::Match($text, '(?m)^\s*container_name:\s*"?([A-Za-z0-9][A-Za-z0-9_.-]*)')
    if ($match.Success) { $found.Name = $match.Groups[1].Value }
    return $found
}
function Keep-Helper([string]$root) {
    # A copy of this file beside the server, so it is still there when the one on the desktop has gone.
    $kept = Join-Path $root 'PixelRelay-Helper.cmd'
    if ([IO.Path]::GetFullPath($self) -ne [IO.Path]::GetFullPath($kept)) { Copy-Item -LiteralPath $self -Destination $kept -Force }
    return $kept
}
function Set-StartAtSignIn([string]$root, [string]$name) {
    # Windows runs this file, minimized, each time this person signs in. Docker Desktop's own setting is not relied on.
    $command = 'cmd /c start "" /min "' + (Keep-Helper $root) + '" -Start -Root "' + $root + '" -Name ' + $name
    New-ItemProperty -Path 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Run' -Name 'PixelRelayServer' -Value $command -PropertyType String -Force | Out-Null
    Log ('Set to start at sign-in: ' + $command)
}
function Start-Server {
    # Only starts a server that is already set up: nothing is asked, installed or changed.
    $root = [string]$opt.Root
    $compose = if ($root) { Join-Path $root 'docker-compose.yml' } else { $null }
    if (-not $compose -or -not (Test-Path -LiteralPath $compose)) { Stop-Here "No RomM server was found in '$root'. Run PixelRelay-Helper from the handheld to set one up." }
    $docker = Find-Docker
    if (-not $docker) { Stop-Here 'Docker Desktop is not on this PC any more. Run PixelRelay-Helper from the handheld to set the server up again. Your saves and games are kept.' }
    $settings = Read-Settings $compose
    $name = if ($settings.Name) { $settings.Name } else { $opt.Name }
    Say 'Starting your RomM server...'
    if (-not (Test-DockerRuns $docker)) {
        if (-not (Start-DockerDesktop $docker 6 $true)) {
            Stop-Here 'Docker Desktop did not start. Open Docker Desktop yourself. If it shows an error, choose Quit, restart this PC and sign in again.'
        }
    }
    $old = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
    & $docker compose -p $name -f $compose up -d
    $upCode = $LASTEXITCODE
    $ErrorActionPreference = $old
    Log ('docker compose up ended with ' + $upCode)
    if ($upCode -ne 0) { Stop-Here 'RomM did not start. The lines above say why; they are in the log too.' }
    if ($settings.Port -and -not (Wait-RomM $settings.Port 4)) { Stop-Here 'RomM started but did not answer in time. Running this again often gets it going.' }
    Say 'RomM is running.' 'Green'
    Log '---- started well'
    exit 0
}
function Resume-AfterRestart {
    # Runs this file once more after the next sign-in, so the user does not have to find it again.
    $command = 'cmd /c ""' + $self + '" -Server -Resumed"'
    New-ItemProperty -Path 'HKCU:\Software\Microsoft\Windows\CurrentVersion\RunOnce' -Name 'PixelRelayServerSetup' -Value $command -PropertyType String -Force | Out-Null
    Log 'Set to carry on after the next sign-in.'
}

function Invoke-ServerSetup {
    # In order: checks this PC can run it; installs Docker Desktop if it is missing (asks first); makes
    # a folder for RomM and writes its settings, with passwords made up on the spot; starts RomM and
    # waits until it answers; lets other devices on the home network reach it; sees to it that RomM
    # starts again at sign-in (asks first); shows the address and says what is left to do.
    # Run again at any time: a RomM it has already set up is started, never set up afresh.
    Say 'Your saves and games are kept on this PC.'
    Write-Host 'Not affiliated with the RomM project.' -ForegroundColor DarkGray

    if (-not $opt.SkipDocker -and -not (Test-Admin)) {
        Say 'Allow administrator rights when Windows asks. Setup continues in a new window.'
        try { Start-Process -FilePath 'cmd.exe' -ArgumentList ('/c ""' + $self + '" -Server ' + [string]$env:PR_ARGS + '"') -Verb RunAs }
        catch { Stop-Here 'Administrator rights were not given, so nothing was changed. Run this again and choose Yes when Windows asks.' 0 }
        Say 'You can close this window.'
        exit 0
    }

    # ---------------------------------------------------------------- 1. can this PC run it?
    Step 'Checking this PC'
    $os = Get-CimInstance Win32_OperatingSystem
    $computer = Get-CimInstance Win32_ComputerSystem
    $ramGb = [math]::Round($computer.TotalPhysicalMemory / 1GB)
    Say ("{0}, build {1}, {2} GB of memory" -f $os.Caption, $os.BuildNumber, $ramGb)
    if (-not [Environment]::Is64BitOperatingSystem) { Stop-Here 'This PC runs 32-bit Windows. RomM needs 64-bit Windows.' }
    if ([int]$os.BuildNumber -lt 19044) { Stop-Here 'This Windows is too old for Docker Desktop. Update Windows 10 to version 21H2 or newer, or use Windows 11, then run this again.' }
    if ($ramGb -lt 4) { Stop-Here "This PC has $ramGb GB of memory. RomM under Docker needs at least 4 GB, and 8 GB to be comfortable." }
    if ($ramGb -lt 8) { Say 'Less than 8 GB of memory: this PC may be slower while RomM runs.' 'Yellow' }

    $docker = Find-Docker
    $dockerRuns = Test-DockerRuns $docker
    if (-not $dockerRuns -and -not $computer.HypervisorPresent) {
        $firmware = (Get-CimInstance Win32_Processor | Select-Object -First 1).VirtualizationFirmwareEnabled
        Log ("Virtualization switched on in firmware: " + $firmware)
        if ($firmware -eq $false) {
            Stop-Here ("Virtualization is switched off on this PC, and Docker cannot run without it.`n" +
                "Restart the PC, open its BIOS or UEFI settings (often F2, F10 or Del as it starts), and switch on the setting`n" +
                "called 'Intel Virtualization Technology', 'VT-x', 'AMD-V' or 'SVM Mode'. Then run this again.")
        }
    }
    Say 'This PC can run it.' 'Green'

    # ---------------------------------------------------------------- 2. Docker Desktop
    if ($opt.SkipDocker -and -not $dockerRuns) { Stop-Here 'Docker is not running, and this run was told not to install it.' }
    if (-not $dockerRuns) {
        Step 'Docker Desktop'
        if (-not $docker) {
            Say 'RomM needs Docker Desktop. It is free for personal use.'
            Say 'Installing it means you accept its terms: https://www.docker.com/legal/docker-subscription-service-agreement'
            Say 'About 600 MB. Windows may need one restart.'
            if (-not (Ask-Yes 'Install Docker Desktop now?')) { Stop-Here 'Nothing was installed.' 0 }
        }
        # The two Windows features Docker Desktop runs on. They only work after a restart.
        $needRestart = $false
        foreach ($feature in @('VirtualMachinePlatform', 'Microsoft-Windows-Subsystem-Linux')) {
            $state = [string](Get-WindowsOptionalFeature -Online -FeatureName $feature).State
            Log ("Windows feature " + $feature + ": " + $state)
            if ($state -ne 'Enabled') {
                Say "Switching on the Windows feature '$feature'..."
                $result = Enable-WindowsOptionalFeature -Online -FeatureName $feature -All -NoRestart -WarningAction SilentlyContinue
                $needRestart = $true
                Log ("Switched on; restart needed: " + $result.RestartNeeded)
            }
        }
        if (-not $docker) {
            # Windows' own Linux layer first: Docker Desktop runs on it.
            $old = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
            & wsl.exe --status 2>$null | Out-Null; $wslReady = $LASTEXITCODE -eq 0
            $ErrorActionPreference = $old
            if (-not $wslReady) {
                Say 'Switching on the Windows feature WSL...'
                $ErrorActionPreference = 'Continue'; & wsl.exe --install --no-distribution; $wslCode = $LASTEXITCODE; $ErrorActionPreference = $old
                Log ("wsl --install ended with " + $wslCode)
            }
            Say 'Installing Docker Desktop. This takes a few minutes...'
            $winget = Get-Command winget -ErrorAction SilentlyContinue
            $ErrorActionPreference = 'Continue'
            if ($winget) {
                & winget install -e --id Docker.DockerDesktop --accept-package-agreements --accept-source-agreements
                Log ("winget ended with " + $LASTEXITCODE)
            } else {
                $installer = Join-Path $env:TEMP 'DockerDesktopInstaller.exe'
                Invoke-WebRequest -Uri 'https://desktop.docker.com/win/main/amd64/Docker%20Desktop%20Installer.exe' -OutFile $installer -UseBasicParsing
                Start-Process -FilePath $installer -ArgumentList 'install', '--quiet', '--accept-license' -Wait
                Log 'Docker Desktop installer finished.'
            }
            $ErrorActionPreference = $old
            $docker = Find-Docker
            if (-not $docker) { Stop-Here 'Docker Desktop did not install. Install it from https://www.docker.com/products/docker-desktop/ and run this again.' }
        }
        if ($needRestart) {
            Resume-AfterRestart
            Say 'Windows needs a restart.' 'Yellow'
            if (Ask-Yes 'Restart this PC now? This setup carries on by itself after you sign in.') { Restart-Computer -Force; exit 0 }
            Stop-Here 'Restart the PC when you can. This setup carries on by itself after you sign in.' 0
        }
        # Start it and wait until it answers.
        Say 'Docker Desktop is opening. If it asks:' 'Yellow'
        Say '  - Agreement: Accept' 'Yellow'
        Say '  - Sign in: Skip, or "Continue without signing in"' 'Yellow'
        Say 'Then leave it open. This window carries on by itself once Docker is running.' 'Yellow'
        Say 'Waiting for Docker (up to 8 minutes)...'
        if (-not (Start-DockerDesktop $docker 8 $false)) {
            Resume-AfterRestart
            Say 'Docker is installed but not running yet. That usually means Windows needs a restart.' 'Yellow'
            if (Ask-Yes 'Restart this PC now? This setup carries on by itself after you sign in.') { Restart-Computer -Force; exit 0 }
            Stop-Here 'Restart the PC when you can. This setup carries on by itself after you sign in.' 0
        }
        Say 'Docker is ready.' 'Green'
    } else {
        Say 'Docker is already on this PC and running.' 'Green'
    }

    # ---------------------------------------------------------------- 3. the folder and the settings
    Step 'Folder'
    $root = $opt.Root
    if (-not $root) {
        # Set up before? Docker remembers which settings file the server was started from.
        $old = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
        try {
            $labels = (& $docker inspect --format '{{json .Config.Labels}}' $opt.Name 2>$null | Out-String).Trim()
            if ($LASTEXITCODE -eq 0 -and $labels) {
                $settings = [string](ConvertFrom-Json $labels).'com.docker.compose.project.config_files'
                if ($settings -and (Test-Path -LiteralPath $settings)) { $root = Split-Path -Parent $settings; Log ('Found the earlier setup at ' + $root) }
            }
        } catch { Log ('Could not look for an earlier setup: ' + $_.Exception.Message) } finally { $ErrorActionPreference = $old }
    }
    if (-not $root) {
        $root = Join-Path $env:SystemDrive 'RomM'
        if (-not $opt.Yes -and -not $opt.Resumed -and -not (Test-Path (Join-Path $root 'docker-compose.yml'))) {
            Say 'Saves and games are kept in one folder.'
            $typed = Read-Host "Press Enter for $root, or type another"
            if ($typed.Trim()) { $root = $typed.Trim().Trim('"') }
        }
    }
    $root = [IO.Path]::GetFullPath($root).TrimEnd('\')
    if ($root.Length -eq 2) { $root += '\' }
    $compose = Join-Path $root 'docker-compose.yml'
    foreach ($sub in @('library\roms', 'assets', 'config')) { New-Item -ItemType Directory -Force -Path (Join-Path $root $sub) | Out-Null }
    Say "Folder: $root"

    $port = 0
    if (Test-Path $compose) {
        # Already set up here: start it as it is. New passwords would lock it out of its own database.
        Say 'RomM is already set up here. Its settings are kept.' 'Green'
        $settings = Read-Settings $compose
        $port = $settings.Port
        # The name it was set up under, which is not always this helper's usual one.
        if ($settings.Name) { $opt.Name = $settings.Name }
    } else {
        # Which RomM: the newest version PixelRelay has been tested against, read from PixelRelay's repository.
        $version = $opt.Version
        if (-not $version) {
            $version = '5.5.2'
            try {
                $listed = (Invoke-WebRequest -Uri 'https://raw.githubusercontent.com/anakin06-labs/PixelRelay/main/server/romm-version.txt' -UseBasicParsing -TimeoutSec 8).Content.Trim()
                if ($listed -match '^\d+\.\d+\.\d+$') { $version = $listed }
            } catch { Log ('Could not read the tested version; using ' + $version + '. ' + $_.Exception.Message) }
        }
        Say "RomM version: $version"

        # A port the PixelRelay app looks on by itself, if one is free.
        $port = $opt.Port
        if (-not $port) {
            foreach ($candidate in @(8080, 3000, 80, 8081, 8082)) {
                if (-not (Get-NetTCPConnection -State Listen -LocalPort $candidate -ErrorAction SilentlyContinue)) { $port = $candidate; break }
            }
        }
        if (-not $port) { Stop-Here 'No free port was found for RomM (8080, 3000, 80, 8081 and 8082 are all in use).' }

        $dbPassword = New-Secret 24
        $rootPassword = New-Secret 24
        $authKey = New-Secret 32
        $mount = ($root -replace '\\', '/')
        $name = $opt.Name
        $yaml = @"
# Written by PixelRelay's helper. This is your RomM server's own settings file.
# RomM's guide to every setting: https://docs.romm.app
volumes:
  mysql_data:
  romm_resources:
  romm_redis_data:

services:
  romm:
    image: rommapp/romm:$version
    container_name: $name
    restart: unless-stopped
    environment:
      - DB_HOST=romm-db
      - DB_NAME=romm
      - DB_USER=romm-user
      - DB_PASSWD=$dbPassword
      - ROMM_AUTH_SECRET_KEY=$authKey
      - HASHEOUS_API_ENABLED=true
      - SCAN_WORKERS=4
      - WEB_SERVER_CONCURRENCY=2
    volumes:
      - romm_resources:/romm/resources
      - romm_redis_data:/redis-data
      - "$mount/library:/romm/library"
      - "$mount/assets:/romm/assets"
      - "$mount/config:/romm/config"
    ports:
      - "${port}:8080"
    depends_on:
      romm-db:
        condition: service_healthy
        restart: true

  romm-db:
    image: mariadb:latest
    container_name: $name-db
    restart: unless-stopped
    environment:
      - MARIADB_ROOT_PASSWORD=$rootPassword
      - MARIADB_DATABASE=romm
      - MARIADB_USER=romm-user
      - MARIADB_PASSWORD=$dbPassword
    volumes:
      - mysql_data:/var/lib/mysql
    healthcheck:
      test: ["CMD", "healthcheck.sh", "--connect", "--innodb_initialized"]
      start_period: 30s
      start_interval: 10s
      interval: 10s
      timeout: 5s
      retries: 5
"@
        [IO.File]::WriteAllText($compose, $yaml, (New-Object Text.UTF8Encoding($false)))
        Log 'Settings written, with passwords made up for this install. They are in that file and nowhere else.'
        Say 'Settings written.'
    }

    # ---------------------------------------------------------------- 4. start it
    Step 'Starting RomM'
    Say 'The first start downloads about 1 GB.'
    $old = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
    & $docker compose -p $opt.Name -f $compose up -d
    $upCode = $LASTEXITCODE
    $ErrorActionPreference = $old
    Log ("docker compose up ended with " + $upCode)
    if ($upCode -ne 0) { Stop-Here 'RomM did not start. The lines above say why; they are in the log too.' }

    Say 'Waiting for RomM (up to 6 minutes)...'
    $answered = Wait-RomM $port 6
    if (-not $answered) {
        $ErrorActionPreference = 'Continue'; $tail = (& $docker logs --tail 25 $opt.Name 2>&1 | Out-String); $ErrorActionPreference = $old
        Log ("RomM's last lines:`n" + $tail)
        Stop-Here 'RomM started but did not answer in time. Its last lines are in the log. Running this again often gets it going.'
    }
    Say "RomM $answered is running." 'Green'

    # ---------------------------------------------------------------- 5. let the handhelds reach it
    $address = $null
    try {
        $route = Get-NetRoute -DestinationPrefix '0.0.0.0/0' -ErrorAction Stop | Sort-Object RouteMetric | Select-Object -First 1
        $address = (Get-NetIPAddress -InterfaceIndex $route.InterfaceIndex -AddressFamily IPv4 -ErrorAction Stop | Select-Object -First 1).IPAddress
        $profile = Get-NetConnectionProfile -InterfaceIndex $route.InterfaceIndex -ErrorAction SilentlyContinue | Select-Object -First 1
    } catch { Log ('Could not work out this PC''s address: ' + $_.Exception.Message) }

    if (-not $opt.NoFirewall) {
        Step 'Network'
        if (-not (Test-Admin)) {
            Say 'Skipped: no administrator rights. If your handheld cannot find RomM, run this again and allow them.' 'Yellow'
        } else {
            if (-not (Get-NetFirewallRule -DisplayName 'PixelRelay server' -ErrorAction SilentlyContinue)) {
                New-NetFirewallRule -DisplayName 'PixelRelay server' -Direction Inbound -Protocol TCP -LocalPort $port -Action Allow -Profile Private | Out-Null
                Say 'Devices on your home network can reach RomM.'
            }
            if ($profile -and $profile.NetworkCategory -eq 'Public') {
                Say ("This network ('" + $profile.Name + "') is set to Public, so your handheld cannot reach RomM.") 'Yellow'
                Say 'Switch it only if you trust this network.' 'Yellow'
                if (Ask-Yes 'Switch this network to Private?') {
                    Set-NetConnectionProfile -InterfaceIndex $profile.InterfaceIndex -NetworkCategory Private
                    Say 'This network is now set to Private.'
                } else { Say 'Left as Public. Your handheld cannot reach RomM.' 'Yellow' }
            }
        }
    }

    # ---------------------------------------------------------------- 6. back after a restart
    $kept = Keep-Helper $root
    if (-not $opt.NoStartup) {
        Step 'After a restart'
        $already = Get-ItemProperty -Path 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Run' -Name 'PixelRelayServer' -ErrorAction SilentlyContinue
        if ($already -or (Ask-Yes 'Start RomM when you sign in to Windows?')) {
            Set-StartAtSignIn $root $opt.Name
            Say 'RomM starts when you sign in to Windows.' 'Green'
        } else { Say "Left off. After a restart, double-click $kept and RomM starts." 'Yellow' }
    }

    # ---------------------------------------------------------------- 7. what next
    $shown = if ($address) { "http://${address}:$port" } else { "http://<this PC's address>:$port" }
    $games = Join-Path $root 'library\roms'
    $readme = Join-Path $root 'README.txt'
    $notes = @"
Your RomM server
================

ITS ADDRESS
  For your handhelds, and anything else at home:  $shown
  On this PC:                                     http://localhost:$port

  If PixelRelay does not find the server by itself, type the first address into it.
  The address can change if your router gives this PC a new number. Run the helper
  again at any time to see the current one; it changes nothing.

WHERE YOUR GAMES ARE KEPT
  $games
  One folder per console inside it. RomM makes them for the consoles you pick when you make
  your account. PixelRelay's setup on the handheld moves games here over the cable. Games you
  put in yourself appear once you choose Scan in RomM.
  How RomM lays them out: https://docs.romm.app/latest/getting-started/folder-structure/

WHERE YOUR SAVES ARE KEPT
  $root\assets

GOOD TO KNOW
  RomM runs inside Docker Desktop. For your handhelds to sync, this PC has to be on
  and you have to be signed in to Windows.

  Server not answering? Double-click this file:
      $kept
  It starts the server again and changes nothing else.

  This server is yours to look after. PixelRelay set it up and does not change it again.

  Stop it:    docker compose -p $($opt.Name) -f "$compose" stop
  Start it:   docker compose -p $($opt.Name) -f "$compose" up -d
  Update it:  change the version after "rommapp/romm:" in docker-compose.yml, then run the Start line.
              RomM's release notes: https://github.com/rommapp/romm/releases
  Remove it:  docker compose -p $($opt.Name) -f "$compose" down
              Your saves and games stay in the folder above until you delete it.

  RomM's own guide: https://docs.romm.app
"@
    [IO.File]::WriteAllText($readme, ($notes -replace "`r?`n", "`r`n"), (New-Object Text.UTF8Encoding($false)))

    # On the Desktop: a shortcut that opens RomM, and the notes with the address.
    $desktopNote = $null
    if (-not $opt.NoBrowser) {
        try {
            $desktop = [Environment]::GetFolderPath('Desktop')
            [IO.File]::WriteAllText((Join-Path $desktop 'RomM.url'), "[InternetShortcut]`r`nURL=http://localhost:$port`r`n")
            $desktopNote = Join-Path $desktop 'RomM-Server-Info.txt'
            Copy-Item -LiteralPath $readme -Destination $desktopNote -Force
        } catch { $desktopNote = $null; Log ('Could not write to the Desktop: ' + $_.Exception.Message) }
    }

    function Test-NeedsAccount {
        try { return ((Invoke-WebRequest -Uri "http://localhost:$port/api/heartbeat" -UseBasicParsing -TimeoutSec 4).Content -match '"SHOW_SETUP_WIZARD"\s*:\s*true') } catch { return $false }
    }

    Step 'RomM is running'
    Say "Its address:  $shown" 'Green'
    if ($desktopNote) { Say 'Also on your Desktop: RomM-Server-Info.txt and a RomM shortcut.' }
    else { Say "The address is saved in $readme" }

    if (Test-NeedsAccount) {
        Step 'Step 1 of 2: Make your RomM account (on this PC)'
        Say 'In the page that opens, pick your consoles, then choose a name and password.'
        Say "No page? Open  http://localhost:$port"
        if (-not $opt.NoBrowser) { Start-Process "http://localhost:$port" }
        if (-not $opt.Yes) {
            Say 'Waiting for your account...' 'Yellow'
            $deadline = (Get-Date).AddMinutes(30)
            while ((Test-NeedsAccount) -and (Get-Date) -lt $deadline) { Start-Sleep -Seconds 3 }
            if (Test-NeedsAccount) { Say 'No account yet. Make it before the next step.' 'Yellow' }
            else { Say 'Account made.' 'Green' }
        }
    } else {
        Step 'Step 1 of 2: Make your RomM account'
        Say 'Done already.' 'Green'
    }
    Step 'Step 2 of 2: Go on with your handheld'
    Say '1. PixelRelay on the handheld shows "Server found" by itself, on the same Wi-Fi as this PC.'
    Say '2. Choose Continue, then Connect.'
    Say "   Not found? Choose Type and enter:  $shown"
    Say '3. Approve the code in RomM.'
    Say 'Your games are moved in the next step on the handheld, with this same file.'
    Log '---- run finished well'
    Write-Host ''; Write-Host ('A log of this run is at: ' + $logFile) -ForegroundColor DarkGray
    exit 0
}

# =====================================================================================================
# The cable: the handheld, the package, and the games
# =====================================================================================================

$partial = '.pixelrelay-partial'
$script:adb = $null; $script:adbOwn = $false; $script:serial = $null; $script:stopped = $false

function Add-FileTools {
    # Windows' own way to look at, make and rename: also for long paths, and never over a file that is there.
    Add-Type -TypeDefinition @'
using System;
using System.IO;
using System.Runtime.InteropServices;
namespace PixelRelayHelper {
public static class Files {
    [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode)] static extern bool MoveFileExW(string from, string to, int flags);
    [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode)] static extern bool GetDiskFreeSpaceExW(string folder, out ulong free, out ulong total, out ulong totalFree);
    public static string Long(string path) { return path.StartsWith(@"\\?\") ? path : path.StartsWith(@"\\") ? @"\\?\UNC\" + path.Substring(2) : @"\\?\" + path; }
    // Fails when a file of that name is there: nothing is ever replaced.
    public static void Move(string from, string to) { if (!MoveFileExW(Long(from), Long(to), 0)) throw new System.ComponentModel.Win32Exception(); }
    public static bool There(string path) { return File.Exists(Long(path)); }
    public static bool IsFolder(string path) { return Directory.Exists(Long(path)); }
    public static void MakeFolder(string path) { Directory.CreateDirectory(Long(path)); }
    public static long Size(string path) { return new FileInfo(Long(path)).Length; }
    public static long Free(string folder) { ulong free, total, totalFree; if (!GetDiskFreeSpaceExW(folder.TrimEnd('\\') + "\\", out free, out total, out totalFree)) throw new System.ComponentModel.Win32Exception(); return (long)Math.Min(free, (ulong)long.MaxValue); }
    // Only ever what this helper itself began and did not finish.
    public static void DropPartial(string path) { if (path.EndsWith(".pixelrelay-partial", StringComparison.Ordinal) && File.Exists(Long(path))) File.Delete(Long(path)); }
}
}
'@
}

# ---- the connection tool ----
function Quote-Arg([string]$a) {
    # One argument, as Windows programs read their command line.
    if ($a -ne '' -and $a -notmatch '[\s"]') { return $a }
    $b = [regex]::Replace($a, '(\\*)"', '$1$1\"')
    $b = [regex]::Replace($b, '(\\+)$', '$1$1')
    return '"' + $b + '"'
}
function Invoke-Tool([string[]]$arguments) {
    $info = New-Object System.Diagnostics.ProcessStartInfo
    $info.FileName = $script:adb
    $info.Arguments = (@($arguments | ForEach-Object { Quote-Arg $_ }) -join ' ')
    $info.UseShellExecute = $false; $info.CreateNoWindow = $true
    $info.RedirectStandardOutput = $true; $info.RedirectStandardError = $true
    $info.StandardOutputEncoding = [Text.Encoding]::UTF8; $info.StandardErrorEncoding = [Text.Encoding]::UTF8
    $process = New-Object System.Diagnostics.Process; $process.StartInfo = $info
    [void]$process.Start()
    $out = $process.StandardOutput.ReadToEndAsync(); $err = $process.StandardError.ReadToEndAsync()
    $process.WaitForExit()
    $result = @{ Code = $process.ExitCode; Out = [string]$out.Result; Err = [string]$err.Result }
    $process.Dispose()
    return $result
}
function Test-Google([string]$file) {
    # The tool is used only as Google signed it.
    try { $sign = Get-AuthenticodeSignature -LiteralPath $file; return ($sign.Status -eq 'Valid' -and $sign.SignerCertificate.Subject -match 'O=Google LLC') } catch { return $false }
}
function Get-Tool {
    # The connection tool: the one this PC has, or else Google's own, fetched into this helper's folder.
    if ($env:PIXELRELAY_ADB) {
        if (-not (Test-Path -LiteralPath $env:PIXELRELAY_ADB -PathType Leaf)) { Stop-Here ('The connection tool was not found: ' + $env:PIXELRELAY_ADB) }
        $script:adb = $env:PIXELRELAY_ADB; return
    }
    $ownFolder = Join-Path $env:LOCALAPPDATA 'PixelRelay'
    $onPath = Get-Command adb.exe -ErrorAction SilentlyContinue
    $places = @()
    if ($onPath) { $places += $onPath.Source }
    $places += (Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe')
    foreach ($place in $places) { if (Test-Path -LiteralPath $place -PathType Leaf) { $script:adb = $place; Log ('Connection tool: ' + $place); return } }
    if (Test-Path -LiteralPath $ownFolder) {
        foreach ($own in @(Get-ChildItem -LiteralPath $ownFolder -Recurse -Filter adb.exe -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending)) {
            if (Test-Google $own.FullName) { $script:adb = $own.FullName; $script:adbOwn = $true; Log ('Connection tool: ' + $own.FullName); return }
        }
    }
    Say 'This PC has no connection tool for the handheld. Getting it from Google (dl.google.com)...'
    Say 'It is Google''s "platform-tools" for Android. Its terms: https://developer.android.com/studio/terms'
    $into = Join-Path $ownFolder ('tool-' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
    $zip = $into + '.zip'
    try {
        New-Item -ItemType Directory -Force -Path $ownFolder | Out-Null
        [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
        Invoke-WebRequest -Uri 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip' -OutFile $zip -UseBasicParsing
        Add-Type -AssemblyName System.IO.Compression.FileSystem
        [IO.Compression.ZipFile]::ExtractToDirectory($zip, $into)
    } catch {
        Log ('Download failed: ' + $_.Exception.Message)
        Stop-Here 'The connection tool could not be downloaded. Check this PC''s internet connection, then run this again. Nothing was copied.'
    }
    $got = Join-Path $into 'platform-tools\adb.exe'
    if (-not (Test-Path -LiteralPath $got -PathType Leaf) -or -not (Test-Google $got)) { Stop-Here 'What was downloaded is not the connection tool as Google signs it, so it was not used. Nothing was copied.' }
    $script:adb = $got; $script:adbOwn = $true
    Say 'The connection tool is ready.' 'Green'
}
function Get-Handhelds {
    $result = Invoke-Tool @('devices')
    $all = @()
    foreach ($line in ($result.Out -split "`r?`n")) { if ($line -match '^(\S+)\t(\S+)') { $all += [pscustomobject]@{ Serial = $Matches[1]; State = $Matches[2] } } }
    return $all
}
function Test-Connected {
    foreach ($one in @(Get-Handhelds)) { if ($one.Serial -eq $script:serial -and $one.State -eq 'device') { return $true } }
    return $false
}
function Read-KeyS {
    # True when S was pressed in this window. A window that cannot be asked says no.
    try { while ([Console]::KeyAvailable) { if ([Console]::ReadKey($true).Key -eq 'S') { return $true } } } catch { }
    return $false
}
function Read-PackageByFileTransfer {
    # With USB debugging off, the handheld still shows its storage to Windows, as it did when this file
    # was copied from it. The package is read from there. It only reads; null when it is not found.
    try {
        $shell = New-Object -ComObject Shell.Application
        $found = @()
        foreach ($device in @($shell.Namespace(17).Items())) {
            if ($device.IsFileSystem -or -not $device.IsFolder) { continue }
            foreach ($storage in @($device.GetFolder.Items())) {
                if (-not $storage.IsFolder) { continue }
                $folder = $storage.GetFolder.ParseName('PixelRelay'); if (-not $folder -or -not $folder.IsFolder) { continue }
                $file = $folder.GetFolder.ParseName('package.json'); if ($file) { $found += $file }
            }
        }
        if ($found.Count -ne 1) { return $null }
        $into = Join-Path $env:TEMP ('PixelRelay-Helper-' + [Guid]::NewGuid().ToString('N'))
        New-Item -ItemType Directory -Force -Path $into | Out-Null
        # No window, no question, and never over a file.
        $shell.Namespace($into).CopyHere($found[0], 0x614)
        $got = Join-Path $into 'package.json'
        for ($i = 0; $i -lt 40 -and -not (Test-Path -LiteralPath $got); $i++) { Start-Sleep -Milliseconds 250 }
        if (Test-Path -LiteralPath $got) { Log 'The package was read from the handheld''s storage as Windows shows it.'; return $got }
    } catch { Log ('Could not read the handheld''s storage as Windows shows it: ' + $_.Exception.Message) }
    return $null
}
function Wait-Handheld([bool]$forPackage) {
    # The one handheld on the cable, once it lets this PC in. While it waits, it says what it waits for.
    # With no package yet, the package may also be found without the tool; then its path is given back.
    $said = ''; $began = Get-Date; $most = 0; if ($env:PIXELRELAY_WAIT) { $most = [int]$env:PIXELRELAY_WAIT }
    $round = 0
    while ($true) {
        $all = @(Get-Handhelds)
        if ($all.Count -eq 1 -and $all[0].State -eq 'device') { if ($said) { Write-Host '' }; $script:serial = $all[0].Serial; Say 'The handheld is connected.' 'Green'; return $null }
        $now = if ($all.Count -gt 1) { 'many' } elseif ($all.Count -eq 0) { 'none' } elseif ($all[0].State -eq 'unauthorized') { 'allow' } else { 'busy' }
        if ($now -ne $said) {
            if ($said) { Write-Host '' }
            switch ($now) {
                'none' {
                    Say 'Waiting for the handheld.' 'Yellow'
                    Say '   1. Connect the handheld to this PC with the cable.'
                    Say '   2. On the handheld, turn on USB debugging. PixelRelay shows the button "Open" when it is off.'
                    if ($forPackage) { Say '   Setting up a server needs no USB debugging. To set one up on this PC now, press S.' }
                }
                'allow' { Say 'Waiting for the handheld: it asks "Allow USB debugging?". Choose Allow on the handheld.' 'Yellow' }
                'many' { Say 'More than one handheld is connected. Leave only the one whose games are to move. Waiting.' 'Yellow' }
                'busy' { Say 'Waiting for the handheld to answer.' 'Yellow' }
            }
            $said = $now
        } else { Write-Host '.' -NoNewline }
        if ($forPackage -and $now -eq 'none') {
            if (Read-KeyS) { Write-Host ''; return 'server' }
            if (-not $env:PIXELRELAY_ADB -and ($round % 3) -eq 0) { $got = Read-PackageByFileTransfer; if ($got) { Write-Host ''; return $got } }
        }
        if ($most -gt 0 -and ((Get-Date) - $began).TotalSeconds -ge $most) { Write-Host ''; Stop-Here 'The handheld was not found. Nothing was copied.' }
        $round++
        Start-Sleep -Seconds 2
    }
}

# ---- the package ----
function Get-Key($map, [string]$key) { if ($map -is [System.Collections.Generic.Dictionary[string,object]] -and $map.ContainsKey($key)) { return $map[$key] }; return $null }
function Read-Package([string]$file) {
    try {
        Add-Type -AssemblyName System.Web.Extensions
        $reader = New-Object System.Web.Script.Serialization.JavaScriptSerializer; $reader.MaxJsonLength = [int]::MaxValue
        $package = $reader.DeserializeObject([IO.File]::ReadAllText($file, [Text.Encoding]::UTF8))
    } catch { Log ('The package could not be read: ' + $_.Exception.Message); $package = $null }
    if ($package -isnot [System.Collections.IDictionary]) { Stop-Here 'The package from the handheld could not be read. In PixelRelay on the handheld, open the helper''s page again, then run this again. Nothing was done.' }
    $form = Get-Key $package 'package'
    if (-not (($form -is [int] -or $form -is [long]) -and $form -eq 1)) {
        Stop-Here ("This package has the form number '" + [string]$form + "', which this helper does not know. Nothing was done.`n" +
            'In PixelRelay on the handheld, open the helper''s page again: it fetches the newest helper. Copy that one to this PC and run it.')
    }
    $run = Get-Key $package 'run'
    if ($run -isnot [string] -or ($run -cne 'games' -and $run -cne 'server')) { Stop-Here ("This package asks for '" + [string]$run + "', which this helper does not know. Nothing was done.") }
    return $package
}

# ---- names: what comes from the package is checked before it is used as a place ----
function Test-Remote([string]$path) {
    # A place on the handheld's storage, with no way out of it.
    if (-not $path -or $path -match '[\x00-\x1f]') { return $false }
    if (-not ($path.StartsWith('/storage/') -or $path.StartsWith('/sdcard/') -or $path.StartsWith('/mnt/'))) { return $false }
    foreach ($part in $path.Substring(1).TrimEnd('/').Split('/')) { if ($part -eq '' -or $part -eq '.' -or $part -eq '..') { return $false } }
    return $true
}
function Test-WindowsName([string]$name) {
    if (-not $name -or $name.Length -gt 240 -or $name -match '[<>:"/\\|?*\x00-\x1f]' -or $name -match '[ .]$' -or $name -eq '.' -or $name -eq '..') { return $false }
    return $name -notmatch '^(CON|PRN|AUX|NUL|COM[0-9]|LPT[0-9])(\.|$)'
}
function Test-Console([string]$name) { return ($name -match '^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$' -and $name -notmatch '\.$') }
function Quote-Sh([string]$text) { return "'" + $text.Replace("'", "'\''") + "'" }

# ---- the handheld's own shell: four small things, and nothing else is ever asked of it ----
#   s  the size of a file, DIR for a folder, NONE when it is not there
#   m  makes a folder
#   p  gives a file this helper copied its name, when it arrived whole and no file has that name
#   r  drops what this helper itself began and did not finish, and nothing else
$prelude = 's() { if [ -d "$1" ]; then echo DIR; elif [ -e "$1" ]; then stat -c %s "$1"; else echo NONE; fi; }; ' +
    'm() { if mkdir -p "$1" 2>/dev/null; then echo OK; else echo FAIL; fi; }; ' +
    'p() { if [ "$(stat -c %s "$1" 2>/dev/null)" != "$3" ]; then echo SHORT; elif [ -e "$2" ]; then echo THERE; elif mv -n "$1" "$2" 2>/dev/null; then echo MOVED; else echo FAIL; fi; }; ' +
    'r() { case "$1" in *.pixelrelay-partial) rm -f "$1";; esac; echo OK; }; : PXR; '
function Invoke-Shell([string[]]$calls) {
    # One answer for each call, in order; null when the handheld did not answer as expected.
    $result = Invoke-Tool @('-s', $script:serial, 'shell', ($prelude + ($calls -join '; ')))
    $lines = @(($result.Out -split "`r?`n") | ForEach-Object { $_.Trim() } | Where-Object { $_ })
    if ($result.Code -ne 0 -or $lines.Count -ne $calls.Count) { Log ('The handheld answered ' + $result.Code + ': ' + $result.Out + ' ' + $result.Err); return $null }
    return ,$lines
}
function Get-RemoteSizes([string[]]$paths) {
    # For each place on the handheld: its size, 'DIR', or 'NONE'. Null when the handheld stopped answering.
    $sizes = @{}; $calls = @(); $asked = @(); $length = 0
    for ($i = 0; $i -lt $paths.Count; $i++) {
        $call = 's ' + (Quote-Sh $paths[$i]); $calls += $call; $asked += $paths[$i]; $length += $call.Length + 2
        if ($length -gt 6000 -or $calls.Count -ge 40 -or $i -eq $paths.Count - 1) {
            $lines = Invoke-Shell $calls; if ($null -eq $lines) { return $null }
            for ($k = 0; $k -lt $asked.Count; $k++) { $sizes[$asked[$k]] = $(if ($lines[$k] -match '^\d+$') { [long]$lines[$k] } else { $lines[$k] }) }
            $calls = @(); $asked = @(); $length = 0
        }
    }
    return $sizes
}

# ---- where the server's games are on this PC ----
function Resolve-Roms([string]$folder) {
    # The folder named roms that belongs to the folder given: itself, in it, or in its library.
    if (-not $folder) { return $null }
    try { $folder = [IO.Path]::GetFullPath($folder.Trim().Trim('"')).TrimEnd('\') } catch { return $null }
    $tries = @()
    if ((Split-Path -Leaf $folder) -eq 'roms') { $tries += $folder }
    $tries += (Join-Path $folder 'roms'); $tries += (Join-Path $folder 'library\roms')
    foreach ($try in $tries) { if (Test-Path -LiteralPath $try -PathType Container) { return $try } }
    return $null
}
function Find-Library {
    # Given for a test: that folder and no other is looked at.
    if ($env:PIXELRELAY_LIBRARY) { return (Resolve-Roms $env:PIXELRELAY_LIBRARY) }
    $roots = @()
    # Where this helper set the server up: Windows was told to start it from there at sign-in.
    try {
        $run = [string](Get-ItemProperty -Path 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Run' -Name 'PixelRelayServer' -ErrorAction Stop).PixelRelayServer
        if ($run -match '-Root "([^"]+)"') { $roots += $Matches[1] }
    } catch { }
    $roots += (Join-Path $env:SystemDrive 'RomM')
    # Docker remembers which settings file the server was started from. Docker is not started for this.
    $docker = Find-Docker
    if ($docker -and (Test-DockerOpen) -and (Test-DockerRuns $docker)) {
        $old = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
        try {
            $labels = (& $docker inspect --format '{{json .Config.Labels}}' $opt.Name 2>$null | Out-String).Trim()
            if ($LASTEXITCODE -eq 0 -and $labels) { $settings = [string](ConvertFrom-Json $labels).'com.docker.compose.project.config_files'; if ($settings) { $roots += (Split-Path -Parent $settings) } }
        } catch { } finally { $ErrorActionPreference = $old }
    }
    foreach ($root in $roots) {
        $compose = Join-Path $root 'docker-compose.yml'
        if (-not (Test-Path -LiteralPath $compose -PathType Leaf)) { continue }
        # The server's settings say which folder of this PC it sees as its library. They are only read.
        $match = [regex]::Match((Get-Content -Raw -LiteralPath $compose), '(?m)^\s*-\s*"?([^"\r\n]+?):/romm/library"?\s*$')
        $library = if ($match.Success) { $match.Groups[1].Value -replace '/', '\' } else { Join-Path $root 'library' }
        $roms = Resolve-Roms $library; if ($roms) { return $roms }
    }
    return $null
}

# ---- one game of the package, and what became of it ----
function New-Game([string]$way, $entry) {
    $game = [pscustomobject]@{ Way = $way; Name = '(no name)'; Chosen = $false; Bytes = [long]0; Files = @(); Outcome = $null; Why = $null }
    $chosen = Get-Key $entry 'chosen'; $game.Chosen = ($chosen -is [bool] -and $chosen)
    try { $game.Bytes = [long](Get-Key $entry 'bytes') } catch { }
    $console = [string](Get-Key $entry 'console')
    if ($way -eq 'up') {
        $path = [string](Get-Key $entry 'path'); $leaf = $path.Substring($path.LastIndexOf('/') + 1); if ($leaf) { $game.Name = $leaf }
        if (-not $game.Chosen) { return $game }
        if (-not (Test-Remote $path) -or -not $leaf) { $game.Outcome = 'left'; $game.Why = 'The package names a place on the handheld that cannot be used' }
        elseif (-not (Test-Console $console)) { $game.Outcome = 'left'; $game.Why = 'The package names a console folder that cannot be used' }
        elseif (-not (Test-WindowsName $leaf)) { $game.Outcome = 'left'; $game.Why = 'Its name cannot be used on Windows' }
        else { $game.Files = @([pscustomobject]@{ From = $path; To = ($roms + '\' + $console + '\' + $leaf); Size = $game.Bytes }) }
        return $game
    }
    $file = [string](Get-Key $entry 'file'); if ($file) { $game.Name = $file }
    if (-not $game.Chosen) { return $game }
    $to = ([string](Get-Key $entry 'to')).TrimEnd('/'); $parts = @(Get-Key $entry 'parts' | Where-Object { $null -ne $_ })
    if (-not (Test-WindowsName $file)) { $game.Outcome = 'left'; $game.Why = 'The package names a game in a way that cannot be used' }
    elseif (-not (Test-Console $console)) { $game.Outcome = 'left'; $game.Why = 'The package names a console folder that cannot be used' }
    elseif (-not (Test-Remote ($to + '/' + $file))) { $game.Outcome = 'left'; $game.Why = 'The package names a place on the handheld that cannot be used' }
    else {
        $from = $roms + '\' + $console + '\' + $file; $files = @()
        if ($parts.Count -eq 0) { $files += [pscustomobject]@{ From = $from; To = ($to + '/' + $file); Size = [long]-1 } }
        foreach ($part in $parts) {
            $pieces = @(([string]$part) -split '[/\\]')
            if (@($pieces | Where-Object { -not (Test-WindowsName $_) }).Count) { $game.Outcome = 'left'; $game.Why = 'The package names one of its files in a way that cannot be used'; return $game }
            $files += [pscustomobject]@{ From = ($from + '\' + ($pieces -join '\')); To = ($to + '/' + $file + '/' + ($pieces -join '/')); Size = [long]-1 }
        }
        $game.Files = $files
    }
    return $game
}
function Set-Left($game, [string]$why) { $game.Outcome = 'left'; $game.Why = $why }
function Test-Lost {
    # After something failed: is the handheld still there? When it is not, the run stops here.
    if (-not (Test-Connected)) { $script:stopped = $true; return $true }
    return $false
}
function Copy-Up($game) {
    # One game from the handheld into the library. It gets its name only once it has arrived whole.
    $file = $game.Files[0]; $part = $file.To + $partial
    try {
        [PixelRelayHelper.Files]::MakeFolder((Split-Path -Parent $file.To))
        $result = Invoke-Tool @('-s', $script:serial, 'pull', $file.From, $part)
        if ($result.Code -ne 0) { Log ('pull: ' + $result.Out + ' ' + $result.Err); [PixelRelayHelper.Files]::DropPartial($part); Set-Left $game $(if (Test-Lost) { 'The handheld was disconnected' } else { 'It could not be copied from the handheld' }); return }
        if (-not [PixelRelayHelper.Files]::There($part) -or [PixelRelayHelper.Files]::Size($part) -ne $file.Size) { [PixelRelayHelper.Files]::DropPartial($part); Set-Left $game 'It did not arrive whole'; return }
        [PixelRelayHelper.Files]::Move($part, $file.To)
        $game.Outcome = 'copied'
    } catch {
        Log ('Copy to the library failed: ' + $_.Exception.Message)
        try { [PixelRelayHelper.Files]::DropPartial($part) } catch { }
        Set-Left $game $(if ([PixelRelayHelper.Files]::There($file.To)) { 'A file with its name appeared in the library' } else { 'It could not be written to the library' })
    }
}
function Copy-Down($game, $sizes, $made) {
    # One game from the library to the handheld: the files of it that are not there yet.
    $copied = 0
    foreach ($file in $game.Files) {
        if ($sizes[$file.To] -ne 'NONE') { continue }
        $folder = $file.To.Substring(0, $file.To.LastIndexOf('/')); $part = $file.To + $partial
        if (-not $made.ContainsKey($folder)) {
            $answer = Invoke-Shell @('m ' + (Quote-Sh $folder))
            if ($null -eq $answer -or $answer[0] -ne 'OK') { Set-Left $game $(if (Test-Lost) { 'The handheld was disconnected' } else { 'Its folder could not be made on the handheld' }); return }
            $made[$folder] = $true
        }
        $result = Invoke-Tool @('-s', $script:serial, 'push', $file.From, $part)
        if ($result.Code -ne 0) {
            Log ('push: ' + $result.Out + ' ' + $result.Err)
            if (Test-Lost) { Set-Left $game 'The handheld was disconnected' } else { [void](Invoke-Shell @('r ' + (Quote-Sh $part))); Set-Left $game 'It could not be copied to the handheld' }
            return
        }
        $answer = Invoke-Shell @('p ' + (Quote-Sh $part) + ' ' + (Quote-Sh $file.To) + ' ' + (Quote-Sh ([string]$file.Size)))
        if ($null -eq $answer -or $answer[0] -ne 'MOVED') {
            if (Test-Lost) { Set-Left $game 'The handheld was disconnected'; return }
            [void](Invoke-Shell @('r ' + (Quote-Sh $part)))
            Set-Left $game $(if ($null -ne $answer -and $answer[0] -eq 'THERE') { 'A file with its name appeared on the handheld' } elseif ($null -ne $answer -and $answer[0] -eq 'SHORT') { 'It did not arrive whole' } else { 'It could not be copied to the handheld' })
            return
        }
        $copied++
    }
    $game.Outcome = 'copied'
}

function Write-Result($package, [int]$toServer, [int]$toHandheld, [int]$passedOver, $left) {
    # The one thing written back: how the run ended, for PixelRelay on the handheld. It is written after
    # the last copy, never before. With the cable gone it cannot be, and whether it was written changes
    # nothing about the run.
    if (-not $script:serial -or $script:stopped) { return }
    try {
        Add-Type -AssemblyName System.Web.Extensions
        $writer = New-Object System.Web.Script.Serialization.JavaScriptSerializer; $writer.MaxJsonLength = [int]::MaxValue
        $list = New-Object System.Collections.ArrayList
        foreach ($one in @($left)) { $entry = New-Object 'System.Collections.Generic.Dictionary[string,object]'; $entry['name'] = [string]$one.Name; $entry['why'] = [string]$one.Why; [void]$list.Add($entry) }
        $result = New-Object 'System.Collections.Generic.Dictionary[string,object]'
        $result['package'] = 1; $result['made'] = (Get-Key $package 'made'); $result['toServer'] = $toServer; $result['toHandheld'] = $toHandheld; $result['passedOver'] = $passedOver; $result['left'] = $list.ToArray()
        $file = Join-Path $env:TEMP 'PixelRelay-Helper-result.json'
        [IO.File]::WriteAllText($file, $writer.Serialize($result), $utf8)
        $pushed = Invoke-Tool @('-s', $script:serial, 'push', $file, '/sdcard/PixelRelay/helper-result.json')
        Log ('The result was ' + $(if ($pushed.Code -eq 0) { 'written to the handheld.' } else { 'not written to the handheld: ' + $pushed.Out + ' ' + $pushed.Err }))
    } catch { Log ('The result was not written to the handheld: ' + $_.Exception.Message) }
}

function Invoke-GamesRun($package) {
    Add-FileTools
    $upload = @(Get-Key $package 'upload' | Where-Object { $null -ne $_ }); $download = @(Get-Key $package 'download' | Where-Object { $null -ne $_ })
    $wantUp = @($upload | Where-Object { (Get-Key $_ 'chosen') -is [bool] -and (Get-Key $_ 'chosen') }).Count
    $wantDown = @($download | Where-Object { (Get-Key $_ 'chosen') -is [bool] -and (Get-Key $_ 'chosen') }).Count
    Say ('Moving games over the cable: {0} to the server, {1} to the handheld.' -f (Count-Games $wantUp), (Count-Games $wantDown)) 'White'
    if ($env:PIXELRELAY_DRYRUN) { Say 'Dry run: nothing is done.'; exit 0 }
    if ($wantUp + $wantDown -eq 0) { Say 'Nothing is chosen in the package, so there is nothing to copy.'; Log '---- run finished well'; exit 0 }

    # ---- the server's games on this PC
    $script:roms = Find-Library
    if (-not $script:roms -and -not $env:PIXELRELAY_LIBRARY -and -not $unattended) {
        Say 'The server''s games were not found on this PC.' 'Yellow'
        Say 'If the RomM server keeps its games on this PC, type the folder that holds "roms" and press Enter.'
        $typed = Read-Host 'Press Enter alone to end'
        Log ('Library typed: ' + $typed)
        if ($typed.Trim()) { $script:roms = Resolve-Roms $typed }
    }
    if (-not $script:roms) {
        # A handheld that is already on the cable is told, so that it does not wait.
        $none = @(@($upload) + @($download) | Where-Object { (Get-Key $_ 'chosen') -is [bool] -and (Get-Key $_ 'chosen') } | ForEach-Object { $path = [string](Get-Key $_ 'path'); [pscustomobject]@{ Name = $(if ($path) { $path.Substring($path.LastIndexOf('/') + 1) } else { [string](Get-Key $_ 'file') }); Why = 'This PC does not hold the server''s games' } })
        Write-Result $package 0 0 0 $none
        Stop-Here ("This PC does not hold the server's games, so nothing was copied.`n" +
            'Copy this file to the PC where the RomM server keeps its games, and run it there.')
    }
    $roms = $script:roms
    Say ('The server''s games on this PC: ' + $roms)

    # ---- the handheld
    if (-not $script:serial) { Get-Tool; [void](Wait-Handheld $false) }

    $games = New-Object System.Collections.ArrayList
    foreach ($entry in $upload) { [void]$games.Add((New-Game 'up' $entry)) }
    foreach ($entry in $download) { [void]$games.Add((New-Game 'down' $entry)) }
    $chosen = @($games | Where-Object { $_.Chosen })
    $ups = @($chosen | Where-Object { $_.Way -eq 'up' -and -not $_.Outcome }); $downs = @($chosen | Where-Object { $_.Way -eq 'down' -and -not $_.Outcome })

    # ---- to the server: what is in the library already, then whether the rest fits, then what the handheld has
    foreach ($game in $ups) {
        $to = $game.Files[0].To
        if ([PixelRelayHelper.Files]::IsFolder($to)) { Set-Left $game 'A folder with its name is in the library' }
        elseif ([PixelRelayHelper.Files]::There($to)) { if ([PixelRelayHelper.Files]::Size($to) -eq $game.Bytes) { $game.Outcome = 'passed' } else { Set-Left $game 'A file with its name and another size is in the library' } }
    }
    $pending = @($ups | Where-Object { -not $_.Outcome })
    if ($pending.Count) {
        $need = [long]0; foreach ($game in $pending) { $need += $game.Bytes }
        $free = if ($env:PIXELRELAY_TEST_FREE) { [long]$env:PIXELRELAY_TEST_FREE } else { [PixelRelayHelper.Files]::Free($roms) }
        Log ("Room: $need needed, $free free")
        if ($need + 1GB -gt $free) {
            Say ('This PC has no room for the games chosen for the server: they need {0}, and {1} is free. None of them is copied.' -f (Show-Size $need), (Show-Size $free)) 'Yellow'
            foreach ($game in $pending) { Set-Left $game 'This PC has no room for it' }
        } else {
            $sizes = Get-RemoteSizes @($pending | ForEach-Object { $_.Files[0].From })
            if ($null -eq $sizes) { [void](Test-Lost) }
            foreach ($game in $pending) {
                if ($null -eq $sizes) { Set-Left $game $(if ($script:stopped) { 'The handheld was disconnected' } else { 'The handheld did not answer' }); continue }
                $is = $sizes[$game.Files[0].From]
                if ($is -eq 'NONE') { Set-Left $game 'It is not on the handheld any more' }
                elseif ($is -eq 'DIR') { Set-Left $game 'It is a folder on the handheld, and the package names it as one file' }
                elseif ($is -ne $game.Bytes) { Set-Left $game 'Its size on the handheld is not the one in the package' }
            }
        }
    }

    # ---- to the handheld: what the library has, then what the handheld has already
    foreach ($game in $downs) {
        foreach ($file in $game.Files) {
            if ([PixelRelayHelper.Files]::There($file.From)) { $file.Size = [PixelRelayHelper.Files]::Size($file.From) }
            elseif ($game.Files.Count -eq 1 -and [PixelRelayHelper.Files]::IsFolder($file.From)) { Set-Left $game 'It is a folder in the library, and the package names it as one file'; break }
            else { Set-Left $game $(if ($game.Files.Count -eq 1) { 'It is not in the server''s library on this PC' } else { 'One of its files is not in the server''s library on this PC' }); break }
        }
    }
    $pending = @($downs | Where-Object { -not $_.Outcome }); $there = @{}
    if ($pending.Count -and -not $script:stopped) {
        $there = Get-RemoteSizes @($pending | ForEach-Object { $_.Files | ForEach-Object { $_.To } })
        if ($null -eq $there) { [void](Test-Lost) }
        foreach ($game in $pending) {
            if ($null -eq $there) { Set-Left $game $(if ($script:stopped) { 'The handheld was disconnected' } else { 'The handheld did not answer' }); continue }
            $same = 0
            foreach ($file in $game.Files) {
                $is = $there[$file.To]
                if ($is -eq 'DIR') { Set-Left $game 'A folder with its name is on the handheld'; break }
                elseif ($is -eq 'NONE') { }
                elseif ($is -eq $file.Size) { $same++ }
                else { Set-Left $game $(if ($game.Files.Count -eq 1) { 'A file with its name and another size is on the handheld' } else { 'One of its files is on the handheld with another size' }); break }
            }
            if (-not $game.Outcome -and $same -eq $game.Files.Count) { $game.Outcome = 'passed' }
        }
    }

    # ---- the copying, one line for each game
    Write-Host ''
    $made = @{}; $n = 0
    foreach ($game in $chosen) {
        $n++
        $line = '   {0,5} of {1}  {2}  {3}' -f $n, $chosen.Count, $(if ($game.Way -eq 'up') { 'To the server  ' } else { 'To the handheld' }), $game.Name
        if ($game.Way -eq 'up' -or $game.Bytes -gt 0) { $line += '  (' + (Show-Size $game.Bytes) + ')' }
        Write-Host $line -NoNewline
        if (-not $game.Outcome) {
            if ($script:stopped) { Set-Left $game 'The handheld was disconnected' }
            elseif ($game.Way -eq 'up') { Copy-Up $game }
            else { Copy-Down $game $there $made }
        }
        $word = switch ($game.Outcome) { 'copied' { 'copied' } 'passed' { 'passed over' } default { 'left as it is' } }
        Write-Host ('  ' + $word) -ForegroundColor $(if ($game.Outcome -eq 'left') { 'Yellow' } elseif ($game.Outcome -eq 'copied') { 'Green' } else { 'Gray' })
        Log ($line.Trim() + '  ' + $word + $(if ($game.Why) { ': ' + $game.Why }))
    }

    # ---- the handheld is told how it ended, now that the last copy is done
    Write-Result $package @($games | Where-Object { $_.Way -eq 'up' -and $_.Outcome -eq 'copied' }).Count @($games | Where-Object { $_.Way -eq 'down' -and $_.Outcome -eq 'copied' }).Count @($games | Where-Object { $_.Outcome -eq 'passed' }).Count @($games | Where-Object { $_.Outcome -eq 'left' })

    # ---- what was done
    $w = @(18, -8, -8, -12, -17, -11)
    Heading 'Summary' $(if ($script:stopped) { 'Yellow' } else { 'Green' })
    Row $w @('Direction', 'Chosen', 'Copied', 'Passed over', 'Left as they are', 'Not chosen') 'DarkGray'
    foreach ($way in @('up', 'down')) {
        $of = @($games | Where-Object { $_.Way -eq $way })
        Row $w @($(if ($way -eq 'up') { 'To the server' } else { 'To the handheld' }), @($of | Where-Object { $_.Chosen }).Count, @($of | Where-Object { $_.Outcome -eq 'copied' }).Count, @($of | Where-Object { $_.Outcome -eq 'passed' }).Count, @($of | Where-Object { $_.Outcome -eq 'left' }).Count, @($of | Where-Object { -not $_.Chosen }).Count)
    }
    $both = Get-Key $package 'onBoth'; if ($both -is [int] -or $both -is [long]) { Say ('   On the handheld and on the server already: ' + (Count-Games ([int]$both)) + '.') }
    Say '   Passed over: it is there already, with the same size.'
    $left = @($games | Where-Object { $_.Outcome -eq 'left' })
    if ($left.Count) {
        Heading ('Left as they are (' + $left.Count + ')') 'Yellow'
        $w = @(16, 38, 62)
        Row $w @('Direction', 'Game', 'Reason') 'DarkGray'
        foreach ($game in ($left | Select-Object -First 20)) { Row $w @($(if ($game.Way -eq 'up') { 'To the server' } else { 'To the handheld' }), $game.Name, $game.Why) }
        if ($left.Count -gt 20) { Row $w @('', ('(+' + ($left.Count - 20) + ' more, in the log)'), '') }
    }
    if ($script:adbOwn) { try { [void](Invoke-Tool @('kill-server')) } catch { } }
    Heading 'Next'
    if ($script:stopped) {
        Say '   The handheld was disconnected before everything was copied.' 'Yellow'
        Say '   1. Connect the handheld again.'
        Say '   2. In PixelRelay on the handheld, choose Continue, then Move games.'
        Say '   3. Run this file again. What is copied already is passed over.'
        Log '---- run stopped early'
        Write-Host ''; Write-Host ('A log of this run is at: ' + $logFile) -ForegroundColor DarkGray
        exit 1
    }
    Say '   1. On the handheld, choose Continue.'
    if (@($games | Where-Object { $_.Way -eq 'up' -and $_.Outcome -eq 'copied' }).Count) { Say '   2. The server shows the new games once it has looked through its library. PixelRelay asks it to.' }
    Say '   Nothing was deleted or replaced, on this PC or on the handheld.'
    Log '---- run finished well'
    Write-Host ''; Write-Host ('A log of this run is at: ' + $logFile) -ForegroundColor DarkGray
    exit 0
}

# =====================================================================================================
# The run
# =====================================================================================================
try {
    Log ('---- run started; options: ' + [string]$env:PR_ARGS)
    if ($opt.Start) { Start-Server }
    Show-Name

    $package = $null
    if ($opt.Server -or $opt.Resumed) {
        # A run this file started itself: after the administrator question, or after a restart.
        Log 'Carrying on with the server.'
    } else {
        $file = $env:PIXELRELAY_PACKAGE
        if ($file -and -not (Test-Path -LiteralPath $file -PathType Leaf)) { Stop-Here ('The package was not found: ' + $file) }
        if (-not $file) {
            # Over the cable: the package PixelRelay wrote on the handheld.
            Get-Tool
            $got = Wait-Handheld $true
            if ($got -eq 'server') { $opt.Server = $true; Log 'S was pressed: a server, without a package.' }
            elseif ($got) { $file = $got }
            else {
                $file = Join-Path $env:TEMP 'PixelRelay-Helper-package.json'
                $told = $false; $began = Get-Date
                while ($true) {
                    $pulled = Invoke-Tool @('-s', $script:serial, 'pull', '/sdcard/PixelRelay/package.json', $file)
                    if ($pulled.Code -eq 0) { break }
                    Log ('pull package: ' + $pulled.Out + ' ' + $pulled.Err)
                    if (-not $told) {
                        Say 'The handheld has no package yet.' 'Yellow'
                        Say '   In PixelRelay on the handheld, choose "Move games", or "I need a server". Waiting.'
                        $told = $true
                    } else { Write-Host '.' -NoNewline }
                    if ($env:PIXELRELAY_WAIT -and ((Get-Date) - $began).TotalSeconds -ge [int]$env:PIXELRELAY_WAIT) { Write-Host ''; Stop-Here 'The handheld has no package. Nothing was done.' }
                    Start-Sleep -Seconds 3
                    if (-not (Test-Connected)) { Write-Host ''; $script:serial = $null; [void](Wait-Handheld $false) }
                }
                if ($told) { Write-Host '' }
            }
        }
        if ($file) { $package = Read-Package $file }
    }

    if ($opt.Server -or $opt.Resumed -or (Get-Key $package 'run') -ceq 'server') {
        Say 'Setting up a RomM server on this PC.' 'White'
        if ($env:PIXELRELAY_DRYRUN) { Say 'Dry run: nothing is done.'; exit 0 }
        Invoke-ServerSetup
    } else {
        Invoke-GamesRun $package
    }
    exit 0
} catch {
    Log ('FAILED: ' + $_.Exception.Message + "`n" + $_.ScriptStackTrace)
    Write-Host ''
    Write-Host ('Something went wrong: ' + $_.Exception.Message) -ForegroundColor Red
    Write-Host ('A log of this run is at: ' + $logFile) -ForegroundColor DarkGray
    exit 1
}
