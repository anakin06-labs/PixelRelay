# Tests for PixelRelay Helper. Run:  powershell -NoProfile -ExecutionPolicy Bypass -File Run-Helper-Tests.ps1
# Builds the program's parts with their tests in a temporary folder and runs them there: SortingTests.cs on made-up
# libraries, HelperTests.cs over this PC's own loopback, MoveTests.cs on moving games, ServerTests.cs on
# the server wherever it runs, ConnectTests.cs on connecting one that is there, WindowTests.cs on the window itself, and
# SetupTests.cs on setting up the server, with a made-up PC in the place of this one. PcTests.cs is about what is asked of
# Windows and Docker, and WholeTests.cs goes the whole way from the window's buttons to a made-up machine. The window is on no display while
# it is tried, but for one of its lists that opens for a moment. Nothing outside that folder is read or written, and no handheld is touched.
$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path; $helper = Join-Path (Split-Path -Parent $here) 'helper'
$discs = Join-Path $here '..\..\..\android\core\src\test\resources\discs'
$consoles = Join-Path $here '..\..\..\android\core\src\main\kotlin\io\github\anakin06labs\pixelrelay\core\Library.kt'
$work = Join-Path ([IO.Path]::GetTempPath()) ('PixelRelay-Helper-Tests-' + [Guid]::NewGuid().ToString('N').Substring(0, 8))
New-Item -ItemType Directory -Path $work | Out-Null
$csc = "$env:SystemRoot\Microsoft.NET\Framework64\v4.0.30319\csc.exe"
$parts = @(Get-ChildItem -LiteralPath $helper -Filter *.cs | Where-Object { $_.Name -notin 'Program.cs', 'Machine.cs' } | ForEach-Object { $_.FullName })
$uses = @('/reference:System.Web.Extensions.dll', '/reference:System.IO.Compression.dll', "/win32icon:$helper\helper.ico") + @('Roboto-Regular.ttf', 'Roboto-Bold.ttf' | ForEach-Object { "/resource:$helper\fonts\$_,$_" }) + @("/resource:$helper\romm-settings.yml,romm-settings.yml", "/resource:$(Join-Path $here '..\..\romm-version.txt'),romm-version.txt")
$code = 0
function Test-Part([string]$name, $with, $options) {
    & $csc /nologo /target:exe /warn:4 "/main:$name" "/out:$work\$name.exe" $uses $parts ($with | ForEach-Object { Join-Path $here $_ }) | Out-Host
    if ($LASTEXITCODE) { $script:code++; return }
    & "$work\$name.exe" $options | Out-Host; $script:code += $LASTEXITCODE
}
try {
    Test-Part 'SortingTests' @('SortingTests.cs', 'StandIn.cs') @((Join-Path $work 'sort'), $discs, $consoles)
    Test-Part 'HelperTests' @('HelperTests.cs') @(Join-Path $work 'pc')
    Test-Part 'MoveTests' @('MoveTests.cs') @(Join-Path $work 'move')
    Test-Part 'ServerTests' @('ServerTests.cs') @(Join-Path $work 'server')
    Test-Part 'ConnectTests' @('ConnectTests.cs') @(Join-Path $work 'connect')
    Test-Part 'WindowTests' @('WindowTests.cs', 'HelperTests.cs', 'StandIn.cs') @(Join-Path $work 'window')
    Test-Part 'SetupTests' @('SetupTests.cs') @()
    Test-Part 'PcTests' @('PcTests.cs') @((Join-Path $work 'made'), $helper)
    Test-Part 'WholeTests' @('WholeTests.cs', 'PcTests.cs') @(Join-Path $work 'whole')
} finally { cmd /c rd /s /q "\\?\$work" }
exit $code
