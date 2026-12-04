@echo off
setlocal
cd /d "%~dp0"
rem Recompilar evita ejecutar una copia vieja despues de editar en IntelliJ.
call mvnw.cmd -q -DskipTests package
if errorlevel 1 goto error
java -jar target\propinas.jar %*
if errorlevel 1 goto error
exit /b 0
:error
echo No se pudo iniciar. Revisa el error anterior.
pause
exit /b 1
