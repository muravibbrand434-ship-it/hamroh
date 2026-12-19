@echo off
rem 8788-port Jarvis iPhone serveriniki, shuning uchun admin 8790 da
rem Internetga ochish uchun cloudflared.exe.ochiq-emas nomini cloudflared.exe ga qaytaring
cd /d "%~dp0"
set HAMROH_ADMIN_PORT=8790
python "%~dp0server.py"
pause
