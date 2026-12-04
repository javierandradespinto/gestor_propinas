@echo off
setlocal
cd /d "%~dp0"
call mvnw.cmd test
if errorlevel 1 exit /b 1
where node >nul 2>&1
if errorlevel 1 (
  echo Pruebas Java correctas. Instala Node.js para ejecutar tambien las de la pantalla.
  exit /b 0
)
node --test src/test/js/app.test.cjs
exit /b %errorlevel%
