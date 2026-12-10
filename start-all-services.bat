@echo off
title BankTransfer - Start All Services
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0start-all-services.ps1"
pause
