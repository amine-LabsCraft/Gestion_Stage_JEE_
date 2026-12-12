@echo off
rem Lance StageENSA (MySQL, Mailpit, backend, frontend). Options : voir docs\RUNBOOK.md, ex. start-stageensa.cmd -Seed
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0start-stageensa.ps1" %*
