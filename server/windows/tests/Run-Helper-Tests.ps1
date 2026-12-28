# Tests for PixelRelay Helper. Run:  powershell -NoProfile -ExecutionPolicy Bypass -File Run-Helper-Tests.ps1
# Builds the program's parts with their tests in a temporary folder and runs them there: SortingTests.cs on made-up
# libraries, HelperTests.cs over this PC's own loopback. Nothing outside that folder is read or written.
$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path; $helper = Join-Path (Split-Path -Parent $here) 'helper'
$discs = Join-Path $here '..\..\..\android\core\src\test\resources\discs'
$work = Join-Path ([IO.Path]::GetTempPath()) ('PixelRelay-Helper-Tests-' + [Guid]::NewGuid().ToString('N').Substring(0, 8))
New-Item -ItemType Directory -Path $work | Out-Null
$csc = "$env:SystemRoot\Microsoft.NET\Framework64\v4.0.30319\csc.exe"
$parts = @('Library', 'Talk', 'Recognize', 'Consoles', 'Places', 'Sorting', 'Copying') | ForEach-Object { Join-Path $helper "$_.cs" }
$uses = '/reference:System.Web.Extensions.dll', '/reference:System.IO.Compression.dll'
$code = 0
try {
    & $csc /nologo /target:exe /warn:4 "/out:$work\SortingTests.exe" $uses $parts "$here\StandIn.cs" "$here\SortingTests.cs"
    if ($LASTEXITCODE) { exit 1 }
    & "$work\SortingTests.exe" (Join-Path $work 'sort') $discs; $code += $LASTEXITCODE
    & $csc /nologo /target:exe "/out:$work\HelperTests.exe" "/win32icon:$helper\helper.ico" "/resource:$here\..\..\..\docs\ux\fonts\silkscreen_bold.ttf,silkscreen_bold.ttf" $uses "$helper\Library.cs" "$helper\Talk.cs" "$helper\Window.cs" "$here\HelperTests.cs"
    if ($LASTEXITCODE) { exit 1 }
    & "$work\HelperTests.exe" (Join-Path $work 'pc'); $code += $LASTEXITCODE
} finally { cmd /c rd /s /q "\\?\$work" }
exit $code
