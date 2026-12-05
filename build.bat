@echo off
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0build.ps1"
set "RESULT=%ERRORLEVEL%"
if not "%RESULT%"=="0" echo Build failed. See the error above.
if "%RESULT%"=="0" echo Mod: build\libs\soulcrystal-1.1.1-bta8.0.1.jar
pause
exit /b %RESULT%
