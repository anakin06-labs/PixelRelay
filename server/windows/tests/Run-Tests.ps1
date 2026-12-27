# Tests for PixelRelay-Helper.cmd. Run:  powershell -NoProfile -ExecutionPolicy Bypass -File Run-Tests.ps1
#
# The helper is run as a player runs it (the .cmd itself), against made-up folders: a "PC" with a
# library, a "handheld" behind a stand-in for adb (FakeAdb.cs), and made-up packages. It is never
# run against a real library or a real handheld, and the server's setup is never started.
# -Only runs the groups whose name matches; -Helper tests another copy of the file; -Show prints what each run said.
param([string]$Only = '', [string]$Helper = '', [switch]$Show)

$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$helperSource = if ($Helper) { $Helper } else { Join-Path (Split-Path -Parent $here) 'PixelRelay-Helper.cmd' }
$work = Join-Path ([IO.Path]::GetTempPath()) ('PixelRelay-Helper-Tests-' + [Guid]::NewGuid().ToString('N').Substring(0, 8))
New-Item -ItemType Directory -Force -Path $work | Out-Null
$utf8 = New-Object System.Text.UTF8Encoding($false)
$script:passed = 0; $script:failed = 0; $script:failures = @()

# ---- the stand-in for adb, built from FakeAdb.cs ----
$fakeAdb = Join-Path $work 'adb.exe'
Add-Type -TypeDefinition ([IO.File]::ReadAllText((Join-Path $here 'FakeAdb.cs'))) -OutputAssembly $fakeAdb -OutputType ConsoleApplication

# ---- names that are hard to carry: spaces, brackets, ampersands, quotes, percent signs, other alphabets ----
$e = [string][char]0xE9
$zelda = -join ([char]0x30BC, [char]0x30EB, [char]0x30C0)
$nameAccent = "Pok${e}mon Emerald (USA, Europe).gba"
$nameAmp = 'Tom & Jerry [!] (Rev 1).zip'
$nameJapan = "$zelda no Densetsu (Japan).sfc"
$nameOdd = "Don't Stop 100% ^caret !bang.gb"
$sd = '/storage/ABCD-1234/ROMs'

function Check([string]$name, [bool]$ok, [string]$detail = '') {
    if ($ok) { $script:passed++; Write-Host ('  ok    ' + $name) -ForegroundColor DarkGray }
    else { $script:failed++; $script:failures += ($script:case + ': ' + $name); Write-Host ('  FAIL  ' + $name + $(if ($detail) { '  [' + $detail + ']' })) -ForegroundColor Red }
}
function Put-File([string]$path, [int]$size, [int]$seed) {
    New-Item -ItemType Directory -Force -Path (Split-Path -Parent $path) | Out-Null
    $bytes = New-Object byte[] $size; (New-Object System.Random $seed).NextBytes($bytes)
    [IO.File]::WriteAllBytes($path, $bytes)
}
function Snapshot([string]$folder) {
    # Every file below a folder, with its size and what is in it.
    $all = @{}; $sha = [System.Security.Cryptography.SHA256]::Create()
    if (-not (Test-Path -LiteralPath $folder)) { return $all }
    # The helper's own result file is looked at by its own tests.
    foreach ($file in @(Get-ChildItem -LiteralPath $folder -Recurse -File -Force | Where-Object { $_.Name -ne 'helper-result.json' })) {
        $all[$file.FullName.Substring($folder.Length).TrimStart('\')] = ([string]$file.Length + ':' + [BitConverter]::ToString($sha.ComputeHash([IO.File]::ReadAllBytes($file.FullName))))
    }
    return $all
}
function Lost($before, $after) { return @($before.Keys | Where-Object { -not $after.ContainsKey($_) -or $after[$_] -ne $before[$_] } | Sort-Object) }
function Added($before, $after) { return @($after.Keys | Where-Object { -not $before.ContainsKey($_) } | Sort-Object) }
function Same-Set($a, $b) { return ((@($a | Sort-Object) -join '|') -eq (@($b | Sort-Object) -join '|')) }
function Same-File([string]$a, [string]$b) {
    if (-not (Test-Path -LiteralPath $a) -or -not (Test-Path -LiteralPath $b)) { return $false }
    return ([BitConverter]::ToString([IO.File]::ReadAllBytes($a)) -eq [BitConverter]::ToString([IO.File]::ReadAllBytes($b)))
}

function New-Case([string]$name) {
    $script:case = $name
    Write-Host ''; Write-Host $name -ForegroundColor Cyan
    $root = Join-Path $work ($name -replace '[^A-Za-z0-9]+', '-')
    $c = [pscustomobject]@{ Root = $root; Pc = (Join-Path $root 'pc'); Library = (Join-Path $root 'pc\RomM\library'); Roms = (Join-Path $root 'pc\RomM\library\roms'); Handheld = (Join-Path $root 'handheld'); Sd = (Join-Path $root 'handheld\storage\ABCD-1234\ROMs'); Desk = (Join-Path $root 'desk'); Helper = (Join-Path $root 'desk\PixelRelay-Helper.cmd'); Log = (Join-Path $root 'adb-calls.txt'); Temp = (Join-Path $root 'temp') }
    foreach ($folder in @($c.Roms, $c.Sd, $c.Desk, $c.Temp, (Join-Path $c.Handheld 'sdcard\PixelRelay'))) { New-Item -ItemType Directory -Force -Path $folder | Out-Null }
    Copy-Item -LiteralPath $helperSource -Destination $c.Helper
    # Saves on both sides: the helper has no business with them.
    Put-File (Join-Path $c.Pc 'RomM\assets\users\1\saves\gba\Old Save.srm') 300 901
    Put-File (Join-Path $c.Handheld 'storage\ABCD-1234\saves\Old Save.srm') 300 902
    return $c
}
function Write-Package([string]$file, $package) {
    [IO.File]::WriteAllText($file, (ConvertTo-Json $package -Depth 8), $utf8)
}
function Up([string]$path, [long]$bytes, [string]$console, [bool]$chosen) { return @{ path = $path; bytes = $bytes; console = $console; chosen = $chosen } }
function Down([string]$file, [long]$bytes, [string]$console, [string]$to, [bool]$chosen, $parts = @()) { return @{ file = $file; bytes = $bytes; console = $console; to = $to; chosen = $chosen; parts = @($parts) } }
function Package($upload, $download, [string]$run = 'games', $form = 1) {
    return @{ package = $form; run = $run; made = 1798350000000; handheld = 'Test Handheld'; folders = @(@{ path = $sd; storage = 'sd' }); onBoth = 1939; upload = @($upload); download = @($download) }
}
function Run-Helper($c, $package, $more = @{}) {
    # The .cmd itself, with nothing of the real PC in reach: library, tool, package and temp folder are the case's own.
    foreach ($name in @('PIXELRELAY_LIBRARY', 'PIXELRELAY_ADB', 'PIXELRELAY_PACKAGE', 'PIXELRELAY_NOPAUSE', 'PIXELRELAY_WAIT', 'PIXELRELAY_DRYRUN', 'PIXELRELAY_TEST_FREE', 'PR_NOPAUSE', 'FAKE_ADB_ROOT', 'FAKE_ADB_LOG', 'FAKE_ADB_DEVICES', 'FAKE_ADB_UNPLUG_AFTER', 'FAKE_ADB_PLANT', 'FAKE_ADB_FAIL_RESULT')) { [Environment]::SetEnvironmentVariable($name, $null) }
    $env:PIXELRELAY_LIBRARY = $c.Library; $env:PIXELRELAY_ADB = $fakeAdb; $env:PIXELRELAY_NOPAUSE = '1'; $env:PIXELRELAY_WAIT = '3'
    $env:FAKE_ADB_ROOT = $c.Handheld; $env:FAKE_ADB_LOG = $c.Log
    if ($null -ne $package) { $file = Join-Path $c.Root 'package.json'; Write-Package $file $package; $env:PIXELRELAY_PACKAGE = $file }
    foreach ($key in $more.Keys) { [Environment]::SetEnvironmentVariable($key, [string]$more[$key]) }
    if (-not $env:PIXELRELAY_ADB.StartsWith($work) -or -not $env:PIXELRELAY_LIBRARY.StartsWith($work)) { throw 'A test must never leave its own folders.' }
    $oldTemp = $env:TEMP; $oldTmp = $env:TMP; $env:TEMP = $c.Temp; $env:TMP = $c.Temp
    $old = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
    try { $out = (& cmd.exe /c $c.Helper 2>&1 | Out-String); $code = $LASTEXITCODE } finally { $ErrorActionPreference = $old; $env:TEMP = $oldTemp; $env:TMP = $oldTmp }
    if ($Show) { Write-Host $out }
    return [pscustomobject]@{ Code = $code; Out = $out }
}
function Calls($c) { if (Test-Path -LiteralPath $c.Log) { return @([IO.File]::ReadAllLines($c.Log, $utf8)) }; return @() }
function Copies($c) { return @(Calls $c | Where-Object { $_ -match '(^|\| )(pull|push) \|' -and $_ -notmatch 'helper-result\.json' }) }
function Result($c) { $file = Join-Path $c.Handheld 'sdcard\PixelRelay\helper-result.json'; if (Test-Path -LiteralPath $file) { return (ConvertFrom-Json ([IO.File]::ReadAllText($file, $utf8))) }; return $null }
function Partials($c) { return @(Get-ChildItem -LiteralPath $c.Root -Recurse -File -Force | Where-Object { $_.Name -like '*.pixelrelay-partial' }) }
function Wanted([string]$name) { return (-not $Only -or $name -match $Only) }

# The one scene most tests start from: games on both sides, some chosen, some not, some there already.
function Fill-Scene($c) {
    Put-File (Join-Path $c.Sd "gba\$nameAccent") 3000 1
    Put-File (Join-Path $c.Sd "gba\$nameAmp") 2000 2
    Put-File (Join-Path $c.Sd "gb\$nameOdd") 1500 3
    Put-File (Join-Path $c.Sd 'snes\Not Chosen (USA).sfc') 1000 4
    Put-File (Join-Path $c.Sd 'gba\Same Size.gba') 1200 5
    Put-File (Join-Path $c.Roms 'gba\Same Size.gba') 1200 55
    Put-File (Join-Path $c.Sd 'gba\Other Size.gba') 1300 6
    Put-File (Join-Path $c.Roms 'gba\Other Size.gba') 900 66
    Put-File (Join-Path $c.Roms "snes\$nameJapan") 2500 7
    Put-File (Join-Path $c.Roms 'psx\Final Quest (Disc 1 & 2)\Final Quest (Disc 1).bin') 4000 8
    Put-File (Join-Path $c.Roms 'psx\Final Quest (Disc 1 & 2)\Final Quest (Disc 2).bin') 4100 9
    Put-File (Join-Path $c.Roms 'psx\Final Quest (Disc 1 & 2)\Final Quest.m3u') 60 10
    Put-File (Join-Path $c.Roms "psx\Final Quest (Disc 1 & 2)\extras\R${e}sum${e} [notes].txt") 80 11
    Put-File (Join-Path $c.Roms 'n64\Unchosen 64.z64') 5000 12
    Put-File (Join-Path $c.Roms 'gb\Has Already.gb') 700 13
    Put-File (Join-Path $c.Sd 'gb\Has Already.gb') 700 133
    Put-File (Join-Path $c.Roms 'gb\Differs.gb') 800 14
    Put-File (Join-Path $c.Sd 'gb\Differs.gb') 500 144
    Put-File (Join-Path $c.Roms 'nes\Internal Game.nes') 600 15
    $upload = @(
        (Up "$sd/gba/$nameAccent" 3000 'gba' $true), (Up "$sd/gba/$nameAmp" 2000 'gba' $true), (Up "$sd/gb/$nameOdd" 1500 'gb' $true),
        (Up "$sd/snes/Not Chosen (USA).sfc" 1000 'snes' $false), (Up "$sd/gba/Same Size.gba" 1200 'gba' $true), (Up "$sd/gba/Other Size.gba" 1300 'gba' $true))
    $download = @(
        (Down $nameJapan 2500 'snes' "$sd/snes" $true),
        (Down 'Final Quest (Disc 1 & 2)' 8240 'psx' "$sd/psx" $true @('Final Quest (Disc 1).bin', 'Final Quest (Disc 2).bin', 'Final Quest.m3u', "extras/R${e}sum${e} [notes].txt")),
        (Down 'Unchosen 64.z64' 5000 'n64' "$sd/n64" $false), (Down 'Has Already.gb' 700 'gb' "$sd/gb" $true), (Down 'Differs.gb' 800 'gb' "$sd/gb" $true),
        (Down 'Internal Game.nes' 600 'nes' '/sdcard/ROMs/nes' $true))
    return (Package $upload $download)
}
$sceneNewOnPc = @("RomM\library\roms\gba\$nameAccent", "RomM\library\roms\gba\$nameAmp", "RomM\library\roms\gb\$nameOdd")
$sceneNewOnHandheld = @("storage\ABCD-1234\ROMs\snes\$nameJapan", 'storage\ABCD-1234\ROMs\psx\Final Quest (Disc 1 & 2)\Final Quest (Disc 1).bin', 'storage\ABCD-1234\ROMs\psx\Final Quest (Disc 1 & 2)\Final Quest (Disc 2).bin',
    'storage\ABCD-1234\ROMs\psx\Final Quest (Disc 1 & 2)\Final Quest.m3u', "storage\ABCD-1234\ROMs\psx\Final Quest (Disc 1 & 2)\extras\R${e}sum${e} [notes].txt", 'sdcard\ROMs\nes\Internal Game.nes')

try {
    # ------------------------------------------------------------------------------------------------
    if (Wanted 'file') {
        $script:case = 'The file itself'; Write-Host ''; Write-Host $script:case -ForegroundColor Cyan
        $text = [IO.File]::ReadAllText($helperSource)
        Check 'it is plain ASCII, so Windows reads it the same everywhere' (-not ($text -match '[^\x00-\x7F]'))
        $body = ($text -split '(?m)^#PSSTART.*$', 2)[1]
        $errors = $null; $tokens = $null
        [void][System.Management.Automation.Language.Parser]::ParseInput($body, [ref]$tokens, [ref]$errors)
        Check 'its script has no mistake in its grammar' (@($errors).Count -eq 0) (@($errors | Select-Object -First 3 | ForEach-Object { $_.Message }) -join '; ')
        Check 'the script begins after one marker line only' (@([regex]::Matches($text, '(?m)^#PSSTART')).Count -eq 1)
        Check 'it deletes nothing but what it began itself' (@([regex]::Matches($body, 'Remove-Item|\[IO\.File\]::Delete|rmdir|\bdel\b|rm -r')).Count -eq 0 -and @([regex]::Matches($body, 'File\.Delete\(')).Count -eq 1 -and $body -match 'EndsWith\("\.pixelrelay-partial"')
        Check 'it gets the connection tool from Google''s own address' ($body -match "https://dl\.google\.com/android/repository/platform-tools-latest-windows\.zip" -and @([regex]::Matches($body, 'Invoke-WebRequest[^\r\n]*-Uri ''https://([^/'']+)') | ForEach-Object { $_.Groups[1].Value } | Sort-Object -Unique | Where-Object { $_ -notin 'dl.google.com', 'desktop.docker.com', 'raw.githubusercontent.com' }).Count -eq 0)
        $script:dryRunFirst = ($body -match "(?s)Say 'Setting up a RomM server on this PC\.' 'White'\s+if \(\`$env:PIXELRELAY_DRYRUN\) \{ Say 'Dry run: nothing is done\.'; exit 0 \}\s+Invoke-ServerSetup")
        Check 'a dry run ends before the server''s setup begins' $script:dryRunFirst
    }

    # ------------------------------------------------------------------------------------------------
    if (Wanted 'both') {
        $c = New-Case 'Both directions in one run'
        $package = Fill-Scene $c
        $pcBefore = Snapshot $c.Pc; $hhBefore = Snapshot $c.Handheld
        $r = Run-Helper $c $package
        $pcAfter = Snapshot $c.Pc; $hhAfter = Snapshot $c.Handheld
        Check 'it ends well' ($r.Code -eq 0) ("code $($r.Code)`n$($r.Out)")
        Check 'the name and Disko are drawn in characters' ($r.Out -match '####  ### #   # #####' -and $r.Out -match '\|   o   o   \|' -and $r.Out -match '\\_/')
        Check 'one line says what it is about to do' (@([regex]::Matches($r.Out, 'Moving games over the cable: 5 games to the server, 5 games to the handheld\.')).Count -eq 1)
        Check 'the chosen games reached the library, and no other file did' (Same-Set (Added $pcBefore $pcAfter) $sceneNewOnPc) ((Added $pcBefore $pcAfter) -join ' ; ')
        Check 'the chosen games reached the handheld, and no other file did' (Same-Set (Added $hhBefore $hhAfter) $sceneNewOnHandheld) ((Added $hhBefore $hhAfter) -join ' ; ')
        Check 'nothing on the PC was deleted or replaced' ((Lost $pcBefore $pcAfter).Count -eq 0) ((Lost $pcBefore $pcAfter) -join ' ; ')
        Check 'nothing on the handheld was deleted or replaced' ((Lost $hhBefore $hhAfter).Count -eq 0) ((Lost $hhBefore $hhAfter) -join ' ; ')
        Check 'a name with an accent arrived whole' (Same-File (Join-Path $c.Sd "gba\$nameAccent") (Join-Path $c.Roms "gba\$nameAccent"))
        Check 'a name with an ampersand and brackets arrived whole' (Same-File (Join-Path $c.Sd "gba\$nameAmp") (Join-Path $c.Roms "gba\$nameAmp"))
        Check 'a name with a quote, a percent sign and a caret arrived whole' (Same-File (Join-Path $c.Sd "gb\$nameOdd") (Join-Path $c.Roms "gb\$nameOdd"))
        Check 'a name in another alphabet arrived whole' (Same-File (Join-Path $c.Roms "snes\$nameJapan") (Join-Path $c.Sd "snes\$nameJapan"))
        Check 'a game of several files arrived whole, folders and all' ((Same-File (Join-Path $c.Roms 'psx\Final Quest (Disc 1 & 2)\Final Quest (Disc 2).bin') (Join-Path $c.Sd 'psx\Final Quest (Disc 1 & 2)\Final Quest (Disc 2).bin')) -and (Same-File (Join-Path $c.Roms "psx\Final Quest (Disc 1 & 2)\extras\R${e}sum${e} [notes].txt") (Join-Path $c.Sd "psx\Final Quest (Disc 1 & 2)\extras\R${e}sum${e} [notes].txt")))
        Check 'a game goes to the folder its entry names' (Same-File (Join-Path $c.Roms 'nes\Internal Game.nes') (Join-Path $c.Handheld 'sdcard\ROMs\nes\Internal Game.nes'))
        Check 'a game that was not chosen stayed where it was' (-not (Test-Path -LiteralPath (Join-Path $c.Roms 'snes\Not Chosen (USA).sfc')) -and -not (Test-Path -LiteralPath (Join-Path $c.Sd 'n64\Unchosen 64.z64')))
        Check 'the summary counts each direction' ($r.Out -match 'To the server\s+5\s+3\s+1\s+1\s+1\s' -and $r.Out -match 'To the handheld\s+5\s+3\s+1\s+1\s+1\s') $r.Out
        Check 'a file of another size is listed with its reason, both ways' ($r.Out -match 'To the server\s+Other Size\.gba\s+A file with its name and another size is in the library' -and $r.Out -match 'To the handheld\s+Differs\.gb\s+A file with its name and another size is on the handheld')
        Check 'no half-copied file is left anywhere' ((Partials $c).Count -eq 0)
        $calls = Calls $c
        Check 'the handheld was asked only to list itself, copy, and the four small things' (@($calls | Where-Object { $_ -notmatch '^devices$' -and $_ -notmatch '^-s \| FAKE0001 \| (pull|push) \| ' -and $_ -notmatch '^-s \| FAKE0001 \| shell \| s\(\) \{.*: PXR; [smpr] ' }).Count -eq 0)
        Check 'each direction was copied: 3 pulled, 6 pushed' (@($calls | Where-Object { $_ -match '\| pull \|' }).Count -eq 3 -and @($calls | Where-Object { $_ -match '\| push \|' -and $_ -notmatch 'helper-result\.json' }).Count -eq 6)
        Check 'it kept a log beside itself' (Test-Path -LiteralPath (Join-Path $c.Desk 'PixelRelay-Helper.log'))

        # The same package once more: everything is there, so nothing moves.
        $script:case = 'The same run again'; Write-Host ''; Write-Host $script:case -ForegroundColor Cyan
        [IO.File]::Delete($c.Log)
        $r = Run-Helper $c $package
        Check 'it ends well' ($r.Code -eq 0) $r.Out
        Check 'nothing on the PC changed' ((Lost $pcAfter (Snapshot $c.Pc)).Count -eq 0 -and (Added $pcAfter (Snapshot $c.Pc)).Count -eq 0)
        Check 'nothing on the handheld changed' ((Lost $hhAfter (Snapshot $c.Handheld)).Count -eq 0 -and (Added $hhAfter (Snapshot $c.Handheld)).Count -eq 0)
        Check 'what is there with the same size is passed over' ($r.Out -match 'To the server\s+5\s+0\s+4\s+1\s+1\s' -and $r.Out -match 'To the handheld\s+5\s+0\s+4\s+1\s+1\s') $r.Out
        Check 'nothing was copied' ((Copies $c).Count -eq 0)
    }

    # ------------------------------------------------------------------------------------------------
    if (Wanted 'cable') {
        $c = New-Case 'The package is read over the cable'
        $package = Fill-Scene $c
        Write-Package (Join-Path $c.Handheld 'sdcard\PixelRelay\package.json') $package
        $pcBefore = Snapshot $c.Pc; $hhBefore = Snapshot $c.Handheld
        $r = Run-Helper $c $null
        Check 'it ends well' ($r.Code -eq 0) $r.Out
        Check 'the package was pulled from the handheld' (@(Calls $c | Where-Object { $_ -match '^-s \| FAKE0001 \| pull \| /sdcard/PixelRelay/package\.json \| ' }).Count -eq 1)
        Check 'the games moved both ways' ((Same-Set (Added $pcBefore (Snapshot $c.Pc)) $sceneNewOnPc) -and (Same-Set (Added $hhBefore (Snapshot $c.Handheld)) $sceneNewOnHandheld))
        Check 'nothing was deleted or replaced' ((Lost $pcBefore (Snapshot $c.Pc)).Count -eq 0 -and (Lost $hhBefore (Snapshot $c.Handheld)).Count -eq 0)

        $c = New-Case 'The handheld has no package'
        $r = Run-Helper $c $null
        Check 'it says so, waits, and does nothing' ($r.Code -ne 0 -and $r.Out -match 'The handheld has no package yet' -and (Added @{} (Snapshot $c.Pc)).Count -eq 1)

        $c = New-Case 'The file with Unix line ends'
        $package = Fill-Scene $c
        [IO.File]::WriteAllText($c.Helper, ([IO.File]::ReadAllText($helperSource) -replace "`r`n", "`n"), (New-Object System.Text.ASCIIEncoding))
        $pcBefore = Snapshot $c.Pc
        $r = Run-Helper $c $package
        Check 'it runs the same' ($r.Code -eq 0 -and (Same-Set (Added $pcBefore (Snapshot $c.Pc)) $sceneNewOnPc)) $r.Out
    }

    # ------------------------------------------------------------------------------------------------
    if (Wanted 'refuse') {
        $c = New-Case 'An unknown package number'
        $package = Fill-Scene $c; $package.package = 2
        $pcBefore = Snapshot $c.Pc; $hhBefore = Snapshot $c.Handheld
        $r = Run-Helper $c $package
        Check 'it is refused, in words' ($r.Code -ne 0 -and $r.Out -match "form number '2', which this helper does not know")
        Check 'nothing moved' ((Added $pcBefore (Snapshot $c.Pc)).Count -eq 0 -and (Added $hhBefore (Snapshot $c.Handheld)).Count -eq 0 -and (Lost $pcBefore (Snapshot $c.Pc)).Count -eq 0 -and (Lost $hhBefore (Snapshot $c.Handheld)).Count -eq 0)
        Check 'the handheld was not asked for anything' ((Calls $c).Count -eq 0)

        $c = New-Case 'A package with no number, and one that is not a package'
        $package = Fill-Scene $c; $package.Remove('package')
        $r = Run-Helper $c $package
        Check 'no number is refused' ($r.Code -ne 0 -and $r.Out -match 'does not know' -and (Copies $c).Count -eq 0)
        $package = Fill-Scene $c; $package.package = '1'
        $r = Run-Helper $c $package
        Check 'a number written as text is refused' ($r.Code -ne 0 -and $r.Out -match 'does not know' -and (Copies $c).Count -eq 0)
        $package = Fill-Scene $c; $package.run = 'sort'
        $r = Run-Helper $c $package
        Check 'an unknown job is refused' ($r.Code -ne 0 -and $r.Out -match "asks for 'sort', which this helper does not know" -and (Copies $c).Count -eq 0)
        $file = Join-Path $c.Root 'broken.json'; [IO.File]::WriteAllText($file, '{ "package": 1, "run": ')
        $r = Run-Helper $c $null @{ PIXELRELAY_PACKAGE = $file }
        Check 'a damaged package is refused' ($r.Code -ne 0 -and $r.Out -match 'could not be read' -and (Copies $c).Count -eq 0)
    }

    # ------------------------------------------------------------------------------------------------
    if (Wanted 'library') {
        $c = New-Case 'This PC does not hold the server''s games'
        $package = Fill-Scene $c
        $empty = Join-Path $c.Root 'no-library-here'; New-Item -ItemType Directory -Force -Path $empty | Out-Null
        $pcBefore = Snapshot $c.Pc; $hhBefore = Snapshot $c.Handheld
        $r = Run-Helper $c $package @{ PIXELRELAY_LIBRARY = $empty }
        Check 'it says so' ($r.Code -ne 0 -and $r.Out -match "This PC does not hold the server's games, so nothing was copied") $r.Out
        Check 'nothing was copied, either way' ((Copies $c).Count -eq 0 -and (Added $pcBefore (Snapshot $c.Pc)).Count -eq 0 -and (Added $hhBefore (Snapshot $c.Handheld)).Count -eq 0 -and @(Get-ChildItem -LiteralPath $empty -Force).Count -eq 0)
        $r = Run-Helper $c $package @{ PIXELRELAY_LIBRARY = (Join-Path $c.Root 'not-there-at-all') }
        Check 'a folder that is not there is the same' ($r.Code -ne 0 -and $r.Out -match 'does not hold' -and (Copies $c).Count -eq 0)

        $c = New-Case 'The library named by its roms folder'
        $package = Fill-Scene $c
        $pcBefore = Snapshot $c.Pc
        $r = Run-Helper $c $package @{ PIXELRELAY_LIBRARY = $c.Roms }
        Check 'it is taken as the same library' ($r.Code -eq 0 -and (Same-Set (Added $pcBefore (Snapshot $c.Pc)) $sceneNewOnPc)) $r.Out
    }

    # ------------------------------------------------------------------------------------------------
    if (Wanted 'handheld') {
        $c = New-Case 'A missing handheld'
        $package = Fill-Scene $c
        $states = Join-Path $c.Root 'states.txt'; [IO.File]::WriteAllText($states, "none`n")
        $pcBefore = Snapshot $c.Pc; $hhBefore = Snapshot $c.Handheld
        $r = Run-Helper $c $package @{ FAKE_ADB_DEVICES = $states; PIXELRELAY_WAIT = '4' }
        Check 'it says that it waits, and for what' ($r.Out -match 'Waiting for the handheld\.' -and $r.Out -match 'Connect the handheld to this PC with the cable' -and $r.Out -match 'turn on USB debugging')
        Check 'it gives up only because the test told it to' ($r.Code -ne 0 -and $r.Out -match 'The handheld was not found\. Nothing was copied\.')
        Check 'nothing was copied' ((Copies $c).Count -eq 0 -and (Added $pcBefore (Snapshot $c.Pc)).Count -eq 0 -and (Added $hhBefore (Snapshot $c.Handheld)).Count -eq 0)

        $c = New-Case 'Android asks Allow'
        $package = Fill-Scene $c
        $states = Join-Path $c.Root 'states.txt'; [IO.File]::WriteAllText($states, "unauthorized`nunauthorized`ndevice`n")
        $pcBefore = Snapshot $c.Pc
        $r = Run-Helper $c $package @{ FAKE_ADB_DEVICES = $states; PIXELRELAY_WAIT = '60' }
        Check 'it says that it waits for Allow' ($r.Out -match 'Choose Allow on the handheld')
        Check 'it goes on by itself once Allow is given' ($r.Code -eq 0 -and $r.Out -match 'The handheld is connected' -and (Same-Set (Added $pcBefore (Snapshot $c.Pc)) $sceneNewOnPc)) $r.Out

        $c = New-Case 'Two handhelds on the cable'
        $package = Fill-Scene $c
        $states = Join-Path $c.Root 'states.txt'; [IO.File]::WriteAllText($states, "two`n")
        $r = Run-Helper $c $package @{ FAKE_ADB_DEVICES = $states; PIXELRELAY_WAIT = '3' }
        Check 'it does not pick one: it says so and copies nothing' ($r.Code -ne 0 -and $r.Out -match 'More than one handheld is connected' -and (Copies $c).Count -eq 0)

        $c = New-Case 'The cable is pulled'
        $package = Fill-Scene $c
        $pcBefore = Snapshot $c.Pc; $hhBefore = Snapshot $c.Handheld
        $r = Run-Helper $c $package @{ FAKE_ADB_UNPLUG_AFTER = '2' }
        $pcAdded = Added $pcBefore (Snapshot $c.Pc)
        Check 'it stops, and says why' ($r.Code -ne 0 -and $r.Out -match 'The handheld was disconnected before everything was copied')
        Check 'what was copied before stays, whole' ((Same-Set $pcAdded @("RomM\library\roms\gba\$nameAccent", "RomM\library\roms\gba\$nameAmp")) -and (Same-File (Join-Path $c.Sd "gba\$nameAmp") (Join-Path $c.Roms "gba\$nameAmp"))) ($pcAdded -join ' ; ')
        Check 'the rest is listed as left, with the reason' ($r.Out -match 'To the server\s+5\s+2\s+1\s+2\s' -and $r.Out -match 'To the handheld\s+5\s+0\s+1\s+4\s' -and $r.Out -match 'The handheld was disconnected') $r.Out
        Check 'no half-copied file has a game''s name, and nothing was lost' ((Partials $c).Count -eq 0 -and (Lost $pcBefore (Snapshot $c.Pc)).Count -eq 0 -and (Lost $hhBefore (Snapshot $c.Handheld)).Count -eq 0 -and (Added $hhBefore (Snapshot $c.Handheld)).Count -eq 0)
    }

    # ------------------------------------------------------------------------------------------------
    if (Wanted 'appear') {
        $c = New-Case 'A file with the game''s name appears while the copy runs'
        Put-File (Join-Path $c.Sd 'gba\Good.gba') 400 21
        Put-File (Join-Path $c.Roms 'gba\Here.gba') 500 22
        $r = Run-Helper $c (Package @((Up "$sd/gba/Good.gba" 400 'gba' $true)) @((Down 'Here.gba' 500 'gba' "$sd/gba" $true))) @{ FAKE_ADB_PLANT = '1' }
        Check 'the file that appeared in the library is not replaced' ((Test-Path -LiteralPath (Join-Path $c.Roms 'gba\Good.gba')) -and [IO.File]::ReadAllText((Join-Path $c.Roms 'gba\Good.gba')) -eq 'planted')
        Check 'the file that appeared on the handheld is not replaced' ((Test-Path -LiteralPath (Join-Path $c.Sd 'gba\Here.gba')) -and [IO.File]::ReadAllText((Join-Path $c.Sd 'gba\Here.gba')) -eq 'planted')
        Check 'both games are left, with the reason' ($r.Code -eq 0 -and $r.Out -match 'Good\.gba\s+A file with its name appeared in the library' -and $r.Out -match 'Here\.gba\s+A file with its name appeared on the handheld') $r.Out
        Check 'the helper took away only what it began itself' ((Partials $c).Count -eq 0)
    }

    # ------------------------------------------------------------------------------------------------
    if (Wanted 'result') {
        $c = New-Case 'The result is written to the handheld at the end'
        $package = Fill-Scene $c
        $r = Run-Helper $c $package
        $result = Result $c; $calls = Calls $c
        Check 'it is there, for this package' ($null -ne $result -and $result.package -eq 1 -and [long]$result.made -eq 1798350000000) $r.Out
        Check 'it has the counts of the run' ($null -ne $result -and $result.toServer -eq 3 -and $result.toHandheld -eq 3 -and $result.passedOver -eq 2)
        Check 'it lists what was left, with the reason' ($null -ne $result -and @($result.left).Count -eq 2 -and (@($result.left | ForEach-Object { $_.name + ': ' + $_.why }) -join ' | ') -eq 'Other Size.gba: A file with its name and another size is in the library | Differs.gb: A file with its name and another size is on the handheld')
        Check 'it is written once, after the last copy' (@($calls | Where-Object { $_ -match 'helper-result\.json' }).Count -eq 1 -and $calls[-1] -match '^-s \| FAKE0001 \| push \| .* \| /sdcard/PixelRelay/helper-result\.json$') ($calls[-1])
        $r = Run-Helper $c $package
        $result = Result $c
        Check 'the next run writes its own in its place' ($r.Code -eq 0 -and $result.toServer -eq 0 -and $result.toHandheld -eq 0 -and $result.passedOver -eq 8 -and @($result.left).Count -eq 2)

        $c = New-Case 'Nothing left: the list is empty'
        Put-File (Join-Path $c.Sd "gba\$nameAccent") 3000 1
        $r = Run-Helper $c (Package @((Up "$sd/gba/$nameAccent" 3000 'gba' $true)) @())
        $text = [IO.File]::ReadAllText((Join-Path $c.Handheld 'sdcard\PixelRelay\helper-result.json'), $utf8)
        Check 'the file says so in the agreed form' ($r.Code -eq 0 -and $text -match '^\{"package":1,"made":1798350000000,"toServer":1,"toHandheld":0,"passedOver":0,"left":\[\]\}$') $text

        $c = New-Case 'The result cannot be written'
        $package = Fill-Scene $c
        $pcBefore = Snapshot $c.Pc; $hhBefore = Snapshot $c.Handheld
        $r = Run-Helper $c $package @{ FAKE_ADB_FAIL_RESULT = '1' }
        Check 'the run ends as it would have' ($r.Code -eq 0 -and (Same-Set (Added $pcBefore (Snapshot $c.Pc)) $sceneNewOnPc) -and (Same-Set (Added $hhBefore (Snapshot $c.Handheld)) $sceneNewOnHandheld) -and $r.Out -match 'To the server\s+5\s+3\s+1\s+1\s+1\s') $r.Out
        Check 'it was tried, and the window says nothing of it' ($null -eq (Result $c) -and @(Calls $c | Where-Object { $_ -match 'helper-result\.json' }).Count -eq 1 -and $r.Out -notmatch 'helper-result|not written|written to the handheld')

        $c = New-Case 'No result in a dry run, or with the cable gone'
        $package = Fill-Scene $c
        $r = Run-Helper $c $package @{ PIXELRELAY_DRYRUN = '1' }
        Check 'a dry run writes none' ($null -eq (Result $c) -and (Calls $c).Count -eq 0)
        $r = Run-Helper $c $package @{ FAKE_ADB_UNPLUG_AFTER = '2' }
        Check 'a pulled cable leaves none, and nothing is said about it' ($r.Code -ne 0 -and $null -eq (Result $c) -and @(Calls $c | Where-Object { $_ -match 'helper-result\.json' }).Count -eq 0 -and $r.Out -notmatch 'helper-result|not written|written to the handheld')

        $c = New-Case 'No library, with the handheld on the cable'
        $package = Fill-Scene $c
        Write-Package (Join-Path $c.Handheld 'sdcard\PixelRelay\package.json') $package
        $empty = Join-Path $c.Root 'no-library-here'; New-Item -ItemType Directory -Force -Path $empty | Out-Null
        $r = Run-Helper $c $null @{ PIXELRELAY_LIBRARY = $empty }
        $result = Result $c
        Check 'the handheld is told that nothing moved, and why' ($r.Code -ne 0 -and (Copies $c).Count -eq 1 -and $null -ne $result -and $result.toServer -eq 0 -and $result.toHandheld -eq 0 -and $result.passedOver -eq 0 -and @($result.left).Count -eq 10 -and $result.left[0].why -eq "This PC does not hold the server's games") $r.Out
    }

    # ------------------------------------------------------------------------------------------------
    if (Wanted 'room') {
        $c = New-Case 'No room on this PC'
        $package = Fill-Scene $c
        $pcBefore = Snapshot $c.Pc; $hhBefore = Snapshot $c.Handheld
        $r = Run-Helper $c $package @{ PIXELRELAY_TEST_FREE = '1073745000' }
        Check 'it says so before it copies' ($r.Out -match 'This PC has no room for the games chosen for the server')
        Check 'no game was copied to the PC' ((Added $pcBefore (Snapshot $c.Pc)).Count -eq 0 -and @(Calls $c | Where-Object { $_ -match '\| pull \|' }).Count -eq 0)
        Check 'the games for the handheld still went' ($r.Code -eq 0 -and (Same-Set (Added $hhBefore (Snapshot $c.Handheld)) $sceneNewOnHandheld))
        Check 'each is listed with the reason' ($r.Out -match 'To the server\s+5\s+0\s+1\s+4\s' -and $r.Out -match 'This PC has no room for it')
    }

    # ------------------------------------------------------------------------------------------------
    if (Wanted 'names') {
        $c = New-Case 'A package that names places it must not'
        Put-File (Join-Path $c.Sd 'gba\Good.gba') 400 21
        Put-File (Join-Path $c.Roms 'gba\Here.gba') 500 22
        Put-File (Join-Path $c.Pc 'outside\Secret.txt') 100 23
        $upload = @(
            (Up "$sd/gba/Good.gba" 400 '..\..\outside' $true), (Up "$sd/gba/Good.gba" 400 '../outside' $true), (Up "$sd/gba/Good.gba" 400 'C:' $true), (Up "$sd/gba/Good.gba" 400 '' $true),
            (Up "$sd/gba/../../../../pc/outside/Secret.txt" 100 'gba' $true), (Up 'gba/Good.gba' 400 'gba' $true), (Up '/data/local/tmp/Good.gba' 400 'gba' $true),
            (Up "$sd/gba/What?.gba" 400 'gba' $true), (Up "$sd/gba/CON.gba" 400 'gba' $true), (Up "$sd/gba/Ends with a dot." 400 'gba' $true))
        $download = @(
            (Down '..\..\..\outside\Secret.txt' 100 'gba' "$sd/gba" $true), (Down 'Here.gba' 500 '..' "$sd/gba" $true), (Down 'Here.gba' 500 'gba' '/data/local/tmp' $true), (Down 'Here.gba' 500 'gba' "$sd/../../../etc" $true),
            (Down 'Here.gba' 500 'gba' 'storage/ABCD-1234/ROMs' $true), (Down 'gba' 500 '.' "$sd/gba" $true), (Down 'Here.gba' 500 'gba' "$sd/gba" $true @('..\..\..\outside\Secret.txt')), (Down 'Here.gba' 500 'gba' "$sd/gba" $true @('/etc/hosts')))
        $before = Snapshot $c.Root
        $r = Run-Helper $c (Package $upload $download)
        $after = Snapshot $c.Root
        Check 'every one is left, and listed' ($r.Code -eq 0 -and $r.Out -match 'To the server\s+10\s+0\s+0\s+10\s' -and $r.Out -match 'To the handheld\s+8\s+0\s+0\s+8\s') $r.Out
        Check 'nothing was copied anywhere' ((Copies $c).Count -eq 0 -and (Lost $before $after).Count -eq 0 -and @(Added $before $after | Where-Object { $_ -notmatch '^(desk\\PixelRelay-Helper\.log|adb-calls\.txt|handheld\.copies|package\.json|temp\\)' }).Count -eq 0) ((Added $before $after) -join ' ; ')
        Check 'a name Windows cannot hold is said to be that' ($r.Out -match 'What\?\.gba\s+Its name cannot be used on Windows')

        $c = New-Case 'What the handheld has is not what the package says'
        Put-File (Join-Path $c.Sd 'gba\Grown.gba') 450 31
        Put-File (Join-Path $c.Sd 'psx\A Folder Game\disc.bin') 300 32
        $upload = @((Up "$sd/gba/Grown.gba" 400 'gba' $true), (Up "$sd/psx/A Folder Game" 300 'psx' $true), (Up "$sd/gba/Gone.gba" 400 'gba' $true))
        $pcBefore = Snapshot $c.Pc
        $r = Run-Helper $c (Package $upload @())
        Check 'a game of another size than the package says is left' ($r.Out -match 'Grown\.gba\s+Its size on the handheld is not the one in the package')
        Check 'a folder named as one file is left' ($r.Out -match 'A Folder Game\s+It is a folder on the handheld')
        Check 'a game that is gone is left' ($r.Out -match 'Gone\.gba\s+It is not on the handheld any more')
        Check 'nothing reached the library' ((Added $pcBefore (Snapshot $c.Pc)).Count -eq 0 -and (Copies $c).Count -eq 0)

        $c = New-Case 'What the library has is not what the package says'
        Put-File (Join-Path $c.Roms 'psx\Half There\one.bin') 300 41
        Put-File (Join-Path $c.Roms 'psx\Half There\two.bin') 310 42
        Put-File (Join-Path $c.Sd 'psx\Half There\one.bin') 300 41
        Put-File (Join-Path $c.Roms 'psx\Whole Folder\disc.bin') 200 43
        Put-File (Join-Path $c.Roms 'psx\Clash\one.bin') 100 44
        Put-File (Join-Path $c.Roms 'psx\Clash\two.bin') 110 45
        Put-File (Join-Path $c.Sd 'psx\Clash\two.bin') 999 46
        $download = @(
            (Down 'Half There' 610 'psx' "$sd/psx" $true @('one.bin', 'two.bin')), (Down 'Not In Library.iso' 100 'psx' "$sd/psx" $true), (Down 'Whole Folder' 200 'psx' "$sd/psx" $true),
            (Down 'Half There' 610 'psx' "$sd/psx" $true @('one.bin', 'three.bin')), (Down 'Clash' 210 'psx' "$sd/psx" $true @('one.bin', 'two.bin')))
        $hhBefore = Snapshot $c.Handheld
        $r = Run-Helper $c (Package @() $download)
        $hhAfter = Snapshot $c.Handheld
        Check 'a game that is half on the handheld gets only its missing files' ((Same-Set (Added $hhBefore $hhAfter) @('storage\ABCD-1234\ROMs\psx\Half There\two.bin')) -and (Copies $c).Count -eq 1 -and (Lost $hhBefore $hhAfter).Count -eq 0) ((Added $hhBefore $hhAfter) -join ' ; ')
        Check 'a game this library does not have is left' ($r.Out -match 'Not In Library\.iso\s+It is not in the server''s library on this PC')
        Check 'a folder named as one file is left' ($r.Out -match 'Whole Folder\s+It is a folder in the library')
        Check 'a game with a file missing in the library is left whole' ($r.Out -match 'Half There\s+One of its files is not in the server''s library on this PC')
        Check 'a game with one file of another size on the handheld is left whole' ($r.Out -match 'Clash\s+One of its files is on the handheld with another size' -and -not (Test-Path -LiteralPath (Join-Path $c.Sd 'psx\Clash\one.bin')))
    }

    # ------------------------------------------------------------------------------------------------
    if (Wanted 'empty') {
        $c = New-Case 'Nothing chosen'
        $package = Fill-Scene $c
        foreach ($entry in @($package.upload) + @($package.download)) { $entry.chosen = $false }
        $r = Run-Helper $c $package
        Check 'it says there is nothing to copy, and copies nothing' ($r.Code -eq 0 -and $r.Out -match 'Nothing is chosen in the package' -and (Calls $c).Count -eq 0)

        $c = New-Case 'A package for the server (a dry run: the setup itself is never started here)'
        if ($script:dryRunFirst) {
            $r = Run-Helper $c @{ package = 1; run = 'server'; made = 1798350000000; handheld = 'Test Handheld' } @{ PIXELRELAY_DRYRUN = '1' }
            Check 'the same file takes the server''s job from the package' ($r.Code -eq 0 -and $r.Out -match 'Setting up a RomM server on this PC\.' -and $r.Out -match 'Dry run: nothing is done' -and $r.Out -notmatch 'Moving games')
            Check 'it needs no handheld for it' ((Calls $c).Count -eq 0)
            $r = Run-Helper $c (Fill-Scene $c) @{ PIXELRELAY_DRYRUN = '1' }
            Check 'a dry run of a games package copies nothing' ($r.Code -eq 0 -and $r.Out -match 'Dry run: nothing is done' -and (Calls $c).Count -eq 0)
        } else { Check 'the dry run could be trusted to stop before the setup' $false 'not run' }
    }
} finally {
    foreach ($name in @('PIXELRELAY_LIBRARY', 'PIXELRELAY_ADB', 'PIXELRELAY_PACKAGE', 'PIXELRELAY_NOPAUSE', 'PIXELRELAY_WAIT', 'PIXELRELAY_DRYRUN', 'PIXELRELAY_TEST_FREE', 'FAKE_ADB_ROOT', 'FAKE_ADB_LOG', 'FAKE_ADB_DEVICES', 'FAKE_ADB_UNPLUG_AFTER', 'FAKE_ADB_PLANT', 'FAKE_ADB_FAIL_RESULT')) { [Environment]::SetEnvironmentVariable($name, $null) }
    # The tests' own folder, made above, and nothing else.
    if ($script:failed -eq 0 -and $work -like '*PixelRelay-Helper-Tests-*') { Remove-Item -LiteralPath $work -Recurse -Force -ErrorAction SilentlyContinue } elseif ($script:failed) { Write-Host ''; Write-Host ('Kept for a look: ' + $work) -ForegroundColor Yellow }
}

Write-Host ''
foreach ($failure in $script:failures) { Write-Host ('FAILED  ' + $failure) -ForegroundColor Red }
Write-Host ('PixelRelay-Helper tests: {0} passed, {1} failed' -f $script:passed, $script:failed) -ForegroundColor $(if ($script:failed) { 'Red' } else { 'Green' })
exit $(if ($script:failed) { 1 } else { 0 })
