# Tests for PixelRelay Helper. Run:  powershell -NoProfile -ExecutionPolicy Bypass -File Run-Helper-Tests.ps1
# Builds the program's parts with the tests (HelperTests.cs) in a temporary folder and runs them there, over this PC's own
# loopback only. -Pictures <folder> draws the window in each of its states instead.
param([string]$Pictures = '')
$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path; $helper = Join-Path (Split-Path -Parent $here) 'helper'
$font = Join-Path $here '..\..\..\docs\ux\fonts\silkscreen_bold.ttf'
$work = Join-Path ([IO.Path]::GetTempPath()) ('PixelRelay-Helper-Tests-' + [Guid]::NewGuid().ToString('N').Substring(0, 8))
New-Item -ItemType Directory -Path $work | Out-Null
try {
    $exe = Join-Path $work 'HelperTests.exe'
    & "$env:SystemRoot\Microsoft.NET\Framework64\v4.0.30319\csc.exe" /nologo /target:exe "/out:$exe" "/win32icon:$helper\helper.ico" "/resource:$font,silkscreen_bold.ttf" /reference:System.Web.Extensions.dll "$helper\Library.cs" "$helper\Talk.cs" "$helper\Window.cs" "$here\HelperTests.cs"
    if ($LASTEXITCODE) { exit 1 }
    if ($Pictures) { & $exe -Pictures $Pictures } else { & $exe (Join-Path $work 'pc') }
    $code = $LASTEXITCODE
} finally { Remove-Item -LiteralPath $work -Recurse -Force }
exit $code
