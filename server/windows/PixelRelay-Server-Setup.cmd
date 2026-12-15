@echo off
rem PixelRelay: sets up a RomM server on this Windows PC. Double-click to run.
rem Everything below the marker line is PowerShell; this top part only starts it.
setlocal
title PixelRelay: set up RomM
set "PR_SELF=%~f0"
set "PR_ARGS=%*"
powershell -NoProfile -ExecutionPolicy Bypass -Command "iex ((Get-Content -Raw -LiteralPath $env:PR_SELF) -split '(?m)^#PSSTART.*$',2)[1]"
set "PR_CODE=%ERRORLEVEL%"
echo.
if not defined PR_NOPAUSE pause
exit /b %PR_CODE%
#PSSTART ---------------------------------------------------------------------------------------

# What this does, in order:
#   1. checks this PC can run it;
#   2. installs Docker Desktop if it is missing (asks first);
#   3. makes a folder for RomM and writes its settings, with passwords made up on the spot;
#   4. starts RomM and waits until it answers;
#   5. lets other devices on the home network reach it (asks first);
#   6. shows the address and opens the page where the account is made.
# It never sends anything about this PC anywhere. It downloads Docker Desktop from Microsoft's
# package service or Docker, RomM's own images from Docker Hub, and one small text file from the
# PixelRelay repository that says which RomM version was last tested.
#
# Run again at any time: a RomM it has already set up is started, never set up afresh.

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

# ---- options (for testing; a double-click uses none of them) ----
$opt = @{ Root = $null; Port = 0; Name = 'pixelrelay-romm'; Version = $null; Yes = $false; NoBrowser = $false; NoFirewall = $false; SkipDocker = $false; Resumed = $false }
$tokens = [regex]::Matches([string]$env:PR_ARGS, '"([^"]*)"|(\S+)') | ForEach-Object { if ($_.Groups[1].Success) { $_.Groups[1].Value } else { $_.Groups[2].Value } }
for ($i = 0; $i -lt @($tokens).Count; $i++) {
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
    }
}

# ---- the log: next to this file when that folder can be written, else in the temp folder ----
$self = $env:PR_SELF
$logFile = Join-Path (Split-Path -Parent $self) 'PixelRelay-Server-Setup.log'
try { Add-Content -LiteralPath $logFile -Value '' -ErrorAction Stop } catch { $logFile = Join-Path $env:TEMP 'PixelRelay-Server-Setup.log' }
function Log([string]$text) { Add-Content -LiteralPath $logFile -Value ((Get-Date -Format 'yyyy-MM-dd HH:mm:ss') + '  ' + $text) }
function Say([string]$text, [string]$colour = 'Gray') { Write-Host $text -ForegroundColor $colour; Log $text }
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
function New-Secret([int]$bytes = 32) {
    $buffer = New-Object byte[] $bytes
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($buffer)
    return -join ($buffer | ForEach-Object { $_.ToString('x2') })
}
function Test-Admin { return ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator) }
function Find-Docker {
    $found = Get-Command docker -ErrorAction SilentlyContinue
    if ($found) { return $found.Source }
    foreach ($path in @("$env:ProgramFiles\Docker\Docker\resources\bin\docker.exe")) { if (Test-Path $path) { return $path } }
    return $null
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
function Resume-AfterRestart {
    # Runs this file once more after the next sign-in, so the user does not have to find it again.
    $command = 'cmd /c ""' + $self + '" -Resumed"'
    New-ItemProperty -Path 'HKCU:\Software\Microsoft\Windows\CurrentVersion\RunOnce' -Name 'PixelRelayServerSetup' -Value $command -PropertyType String -Force | Out-Null
    Log 'Set to carry on after the next sign-in.'
}

try {
    Log ('---- run started; options: ' + [string]$env:PR_ARGS)
    Write-Host ''
    Write-Host 'PixelRelay: set up a RomM server on this PC' -ForegroundColor White
    Write-Host 'Your saves will be kept on this PC, and your handhelds will sync through it.' -ForegroundColor Gray
    Write-Host 'This helper is part of PixelRelay. It is not made by or affiliated with the RomM project.' -ForegroundColor DarkGray

    if (-not $opt.SkipDocker -and -not (Test-Admin)) {
        Say 'Setting up needs administrator rights. Windows will ask you to allow it, and setup carries on in a new window.'
        try { Start-Process -FilePath 'cmd.exe' -ArgumentList ('/c ""' + $self + '" ' + [string]$env:PR_ARGS + '"') -Verb RunAs }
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
    if ($ramGb -lt 8) { Say 'Less than 8 GB of memory: it will work, but this PC may feel slower while RomM runs.' 'Yellow' }

    $docker = Find-Docker
    $dockerRuns = Test-DockerRuns $docker
    if (-not $dockerRuns -and -not $computer.HypervisorPresent) {
        $firmware = (Get-CimInstance Win32_Processor | Select-Object -First 1).VirtualizationFirmwareEnabled
        Log ("Virtualisation switched on in firmware: " + $firmware)
        if ($firmware -eq $false) {
            Stop-Here ("Virtualisation is switched off on this PC, and Docker cannot run without it.`n" +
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
            Say 'RomM runs inside Docker Desktop, which is not on this PC yet.'
            Say 'Docker Desktop is free for personal use. Installing it means you accept its terms: https://www.docker.com/legal/docker-subscription-service-agreement'
            Say 'It is a download of about 600 MB, and Windows may need one restart.'
            if (-not (Ask-Yes 'Install Docker Desktop now?')) { Stop-Here 'Nothing was installed. Run this again when you are ready.' 0 }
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
                Say "Switching on Windows' Linux layer (WSL), which Docker Desktop runs on..."
                $ErrorActionPreference = 'Continue'; & wsl.exe --install --no-distribution; $wslCode = $LASTEXITCODE; $ErrorActionPreference = $old
                Log ("wsl --install ended with " + $wslCode)
            }
            Say 'Downloading and installing Docker Desktop. This takes a few minutes...'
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
            Say 'Windows has to restart before Docker can run.' 'Yellow'
            if (Ask-Yes 'Restart this PC now? This setup carries on by itself after you sign in.') { Restart-Computer -Force; exit 0 }
            Stop-Here 'Restart the PC when you can. This setup carries on by itself after you sign in.' 0
        }
        # Start it and wait until it answers.
        $desktop = "$env:ProgramFiles\Docker\Docker\Docker Desktop.exe"
        if (Test-Path $desktop) { Start-Process -FilePath $desktop }
        Say 'Docker Desktop is opening. Two things it may ask:' 'Yellow'
        Say '  - An agreement: choose Accept.' 'Yellow'
        Say '  - To sign in or make an account: you do not need one. Choose Skip, or "Continue without signing in".' 'Yellow'
        Say 'Then leave it open. This window carries on by itself once Docker is running.' 'Yellow'
        Say 'Waiting for Docker to be ready (up to 8 minutes)...'
        $deadline = (Get-Date).AddMinutes(8)
        while (-not (Test-DockerRuns $docker) -and (Get-Date) -lt $deadline) { Start-Sleep -Seconds 5; Write-Host '.' -NoNewline }
        Write-Host ''
        if (-not (Test-DockerRuns $docker)) {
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
    Step 'A home for RomM'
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
            Say 'RomM needs one folder on this PC. Your saves are kept in it, and your game files go in it too.'
            Say "The usual choice is $root. You do not need to make it; this does."
            $typed = Read-Host "Press Enter to use $root (or type a different folder)"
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
        Say 'RomM was already set up in this folder. Its settings are kept as they are.' 'Green'
        $match = [regex]::Match((Get-Content -Raw -LiteralPath $compose), '(?m)^\s*-\s*"?(\d+):8080"?')
        if ($match.Success) { $port = [int]$match.Groups[1].Value }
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
# Written by PixelRelay's setup helper. This is your RomM server's own settings file.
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
    Say 'The first start downloads RomM (about 1 GB). Later starts take seconds.'
    $old = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
    & $docker compose -p $opt.Name -f $compose up -d
    $upCode = $LASTEXITCODE
    $ErrorActionPreference = $old
    Log ("docker compose up ended with " + $upCode)
    if ($upCode -ne 0) { Stop-Here 'RomM did not start. The lines above say why; they are in the log too.' }

    Say 'Waiting for RomM to answer (up to 6 minutes on a first start)...'
    $answered = $null
    $deadline = (Get-Date).AddMinutes(6)
    while (-not $answered -and (Get-Date) -lt $deadline) {
        try {
            $reply = Invoke-WebRequest -Uri "http://localhost:$port/api/heartbeat" -UseBasicParsing -TimeoutSec 4
            if ($reply.StatusCode -eq 200 -and $reply.Content -match '"VERSION"\s*:\s*"([^"]+)"') { $answered = $Matches[1] }
        } catch { Start-Sleep -Seconds 4; Write-Host '.' -NoNewline }
    }
    Write-Host ''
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
        Step 'Letting your handhelds reach it'
        if (-not (Test-Admin)) {
            Say 'Skipped: this window has no administrator rights. If your handheld cannot find RomM, run this file again and allow it when Windows asks.' 'Yellow'
        } else {
            if (-not (Get-NetFirewallRule -DisplayName 'PixelRelay server' -ErrorAction SilentlyContinue)) {
                New-NetFirewallRule -DisplayName 'PixelRelay server' -Direction Inbound -Protocol TCP -LocalPort $port -Action Allow -Profile Private | Out-Null
                Say 'Windows will now let devices on your home network reach RomM.'
            }
            if ($profile -and $profile.NetworkCategory -eq 'Public') {
                Say ("Windows has this network ('" + $profile.Name + "') set to Public.") 'Yellow'
                Say 'On a Public network, Windows blocks other devices from connecting to this PC, so your handheld cannot reach RomM.' 'Yellow'
                Say 'Only switch it on a network you trust, such as your home network.' 'Yellow'
                if (Ask-Yes 'Switch this network to Private?') {
                    Set-NetConnectionProfile -InterfaceIndex $profile.InterfaceIndex -NetworkCategory Private
                    Say 'This network is now set to Private.'
                } else { Say 'Left as Public. Your handheld cannot reach RomM on this network until that changes.' 'Yellow' }
            }
        }
    }

    # ---------------------------------------------------------------- 6. what next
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
  The address can change if your router gives this PC a new number. Run the setup
  file again at any time to see the current one; it changes nothing.

WHERE YOUR GAMES GO
  $games
  One folder per console inside it, for example:
      $games\gba
      $games\snes
      $games\psx
  Copy your game files in, then open RomM in the browser and choose Scan.
  The folder names RomM knows: https://docs.romm.app

WHERE YOUR SAVES ARE KEPT
  $root\assets

GOOD TO KNOW
  RomM runs inside Docker Desktop, which starts when you sign in to Windows, and
  RomM starts with it. This PC has to be on for your handhelds to sync.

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
    $oldNotes = Join-Path $root 'READ ME.txt'
    if (Test-Path -LiteralPath $oldNotes) { Remove-Item -LiteralPath $oldNotes -Force }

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
    if ($desktopNote) { Say 'The address is saved on your Desktop, in RomM-Server-Info.txt. A shortcut named RomM is there too.' }
    else { Say "The address is saved in $readme" }

    if (Test-NeedsAccount) {
        Step 'Step 1 of 2: make your RomM account (on this PC)'
        Say 'A page is opening in your browser. Choose a name and a password of your own there.'
        Say "If no page opens, type this into your browser's address bar:  http://localhost:$port"
        if (-not $opt.NoBrowser) { Start-Process "http://localhost:$port" }
        if (-not $opt.Yes) {
            Say 'This window is waiting. It carries on by itself when your account is made...' 'Yellow'
            $deadline = (Get-Date).AddMinutes(30)
            while ((Test-NeedsAccount) -and (Get-Date) -lt $deadline) { Start-Sleep -Seconds 3 }
            if (Test-NeedsAccount) { Say 'No account yet. Make it when you are ready; the next step is the same.' 'Yellow' }
            else { Say 'Account made.' 'Green' }
        }
        Step 'Step 2 of 2: connect your handheld'
    } else {
        Say 'Your RomM account is already made.'
        Step 'Connect your handheld'
    }
    Say '1. Pick up your handheld and open PixelRelay. Be on the same Wi-Fi as this PC.'
    Say '2. PixelRelay finds this server by itself. Choose Connect.'
    Say "   If it does not find it, choose Type and enter:  $shown"
    Say '3. PixelRelay shows a short code. Approve it in RomM, where you just signed in.'
    Write-Host ''
    Say 'Your games go in this folder, one folder per console (gba, snes, psx...):'
    Say "   $games"
    Say 'Then choose Scan in RomM.'
    Log '---- run finished well'
    Write-Host ''; Write-Host ('A log of this run is at: ' + $logFile) -ForegroundColor DarkGray
    exit 0
} catch {
    Log ('FAILED: ' + $_.Exception.Message + "`n" + $_.ScriptStackTrace)
    Write-Host ''
    Write-Host ('Something went wrong: ' + $_.Exception.Message) -ForegroundColor Red
    Write-Host ('A log of this run is at: ' + $logFile) -ForegroundColor DarkGray
    exit 1
}
