@echo off
cd /d "%~dp0"
where python >nul 2>nul || (echo Install Python 3 first: https://www.python.org/downloads/ & pause & exit /b 1)
echo Close the game and the launcher first.
pause
python -I install.py %*
pause
