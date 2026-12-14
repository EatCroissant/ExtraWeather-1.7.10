@echo off
cd /d "%~dp0"
call gradlew.bat build || exit /b 1
python tools\run_weather.py
