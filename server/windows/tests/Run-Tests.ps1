# Tests for PixelRelay-Helper.cmd. Run:  powershell -NoProfile -ExecutionPolicy Bypass -File Run-Tests.ps1
#
# The file is read, and run as a player runs it from a made-up folder, but as a dry run alone: the
# server's setup is never started here. Setting up a real server is tried by hand and by server/try-romm.py.
param([switch]$Show)

$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$source = Join-Path (Split-Path -Parent $here) 'PixelRelay-Helper.cmd'
$work = Join-Path ([IO.Path]::GetTempPath()) ('PixelRelay-Helper-Tests-' + [Guid]::NewGuid().ToString('N').Substring(0, 8))
New-Item -ItemType Directory -Force -Path (Join-Path $work 'desk & co') | Out-Null
$script:passed = 0; $script:failed = 0

function Check([string]$name, [bool]$ok, [string]$detail = '') {
    if ($ok) { $script:passed++; Write-Host ('  ok    ' + $name) } else { $script:failed++; Write-Host ('  FAIL  ' + $name + $(if ($detail) { '  ' + $detail })) -ForegroundColor Red }
}

try {
    $text = [IO.File]::ReadAllText($source)
    Check 'it is plain ASCII, so Windows reads it the same everywhere' (-not ($text -match '[^\x00-\x7F]'))
    $body = ($text -split '(?m)^#PSSTART.*$', 2)[1]
    $errors = $null; $tokens = $null
    [void][System.Management.Automation.Language.Parser]::ParseInput($body, [ref]$tokens, [ref]$errors)
    Check 'its script has no mistake in its grammar' (@($errors).Count -eq 0) (@($errors | Select-Object -First 3 | ForEach-Object { $_.Message }) -join '; ')
    Check 'it deletes nothing' (@([regex]::Matches($body, 'Remove-Item|File\]?(::|\.)Delete|rmdir|\bdel\b|rm -r')).Count -eq 0)
    # Every function it calls is one it has: a run that stops halfway leaves a server half set up.
    $tree = [System.Management.Automation.Language.Parser]::ParseInput($body, [ref]$tokens, [ref]$errors)
    $own = @($tree.FindAll({ param($n) $n -is [System.Management.Automation.Language.FunctionDefinitionAst] }, $true) | ForEach-Object { $_.Name })
    $called = @($tree.FindAll({ param($n) $n -is [System.Management.Automation.Language.CommandAst] }, $true) | ForEach-Object { $_.GetCommandName() } | Where-Object { $_ -match '^[A-Z][A-Za-z]+(-[A-Za-z]+)?$' } | Sort-Object -Unique)
    $gone = @($called | Where-Object { $_ -notin $own -and -not (Get-Command $_ -ErrorAction SilentlyContinue) })
    Check 'it calls nothing that is not there' ($gone.Count -eq 0) ($gone -join ', ')

    # The dry run is trusted only while it ends before the setup begins.
    $first = $body.IndexOf("if (`$env:PIXELRELAY_DRYRUN) { Say 'Dry run: nothing is done.'; exit 0 }"); $setup = $body.LastIndexOf('Invoke-ServerSetup')
    Check 'a dry run ends before the setup begins' ($first -ge 0 -and $first -lt $setup)
    if ($first -ge 0 -and $first -lt $setup) {
        $copy = Join-Path $work 'desk & co\PixelRelay-Helper.cmd'; Copy-Item -LiteralPath $source -Destination $copy
        $env:PIXELRELAY_DRYRUN = '1'; $env:PIXELRELAY_NOPAUSE = '1'
        $old = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
        try { $out = (& $copy 2>&1 | Out-String); $code = $LASTEXITCODE } finally { $ErrorActionPreference = $old; $env:PIXELRELAY_DRYRUN = $null; $env:PIXELRELAY_NOPAUSE = $null }
        if ($Show) { Write-Host $out }
        Check 'a double-click sets up a server, from a folder with a space and an ampersand' ($code -eq 0 -and $out -match 'Setting up a RomM server on this PC' -and $out -match 'Dry run') ("code $code")
    }
} finally {
    # The tests' own folder, made above, and nothing else.
    if ($work -like '*PixelRelay-Helper-Tests-*') { Remove-Item -LiteralPath $work -Recurse -Force -ErrorAction SilentlyContinue }
}

Write-Host ('PixelRelay-Helper tests: {0} passed, {1} failed' -f $script:passed, $script:failed) -ForegroundColor $(if ($script:failed) { 'Red' } else { 'Green' })
exit $(if ($script:failed) { 1 } else { 0 })
