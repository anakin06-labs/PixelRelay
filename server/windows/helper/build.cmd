@echo off
rem Builds PixelRelay-Helper.exe into the folder bin, with the compiler that every Windows 10 and 11 has.
setlocal
cd /d "%~dp0"
set "CSC=%SystemRoot%\Microsoft.NET\Framework64\v4.0.30319\csc.exe"
if not exist bin mkdir bin
"%CSC%" /nologo /target:winexe /platform:anycpu /optimize+ /warn:4 /out:bin\PixelRelay-Helper.exe /win32icon:helper.ico /win32manifest:helper.manifest ^
  /resource:..\..\..\docs\ux\fonts\silkscreen_bold.ttf,silkscreen_bold.ttf /reference:System.Web.Extensions.dll Library.cs Talk.cs Window.cs Program.cs
exit /b %ERRORLEVEL%
