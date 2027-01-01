@echo off
rem Builds PixelRelay-Helper.exe into the folder bin, with the compiler that every Windows 10 and 11 has. The typeface it
rem carries is under the Apache License, whose text lies beside the program and in it.
setlocal
cd /d "%~dp0"
set "CSC=%SystemRoot%\Microsoft.NET\Framework64\v4.0.30319\csc.exe"
if not exist bin mkdir bin
rem The file says of itself which version it is: the app's, read from where that is kept.
set "VERSION="
for /f tokens^=2^ delims^=^" %%v in ('findstr /c:"versionName = " ..\..\..\android\app\build.gradle.kts') do set "VERSION=%%v"
if not defined VERSION (echo The app's version was not found.& exit /b 1)
> bin\Version.cs echo [assembly: System.Reflection.AssemblyFileVersion("%VERSION%.0")]
>> bin\Version.cs echo [assembly: System.Reflection.AssemblyInformationalVersion("%VERSION%")]
"%CSC%" /nologo /target:winexe /platform:anycpu /optimize+ /warn:4 /out:bin\PixelRelay-Helper.exe /win32icon:helper.ico /win32manifest:helper.manifest ^
  /resource:fonts\Roboto-Regular.ttf,Roboto-Regular.ttf /resource:fonts\Roboto-Bold.ttf,Roboto-Bold.ttf /resource:fonts\Roboto-LICENSE.txt,Roboto-LICENSE.txt /resource:romm-settings.yml,romm-settings.yml /resource:..\..\romm-version.txt,romm-version.txt ^
  /reference:System.Web.Extensions.dll /reference:System.IO.Compression.dll /reference:System.Management.dll *.cs bin\Version.cs
if errorlevel 1 exit /b 1
copy /y fonts\Roboto-LICENSE.txt bin\Roboto-LICENSE.txt >nul
exit /b 0
