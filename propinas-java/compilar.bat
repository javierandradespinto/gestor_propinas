@echo off
setlocal
cd /d "%~dp0"
call mvnw.cmd clean package %*
if errorlevel 1 exit /b 1
echo Listo: target\propinas.jar
