@echo off
rem Arrete frontend, backend et conteneurs StageENSA (volumes conserves).
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0start-stageensa.ps1" -Stop %*
