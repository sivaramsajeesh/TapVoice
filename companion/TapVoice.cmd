@echo off
cd /d "%~dp0"
start "" "%~dp0runtime\bin\javaw.exe" -Xmx768m -cp "classes;lib\*" in.tapvoice.app.Viewer
