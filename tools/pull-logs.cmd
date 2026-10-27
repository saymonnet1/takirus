@echo off
rem Wrapper so the log puller works without changing the PowerShell execution policy.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0pull-logs.ps1" %*
echo.
pause
