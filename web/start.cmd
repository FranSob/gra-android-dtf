@echo off
rem Podglad gry w przegladarce: http://127.0.0.1:8790
cd /d "%~dp0"
start "" http://127.0.0.1:8790
python -m http.server 8790 --bind 127.0.0.1
