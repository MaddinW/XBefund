@echo off
rem Rechnungslupe (Entwicklungsstand): startet die Oberfläche.
rem Rechnungsdateien lassen sich auf diese Datei ziehen oder als Argumente übergeben.
rem Für die Konsole: Rechnungslupe.cmd --cli rechnung.pdf
setlocal
set "HOME_DIR=%~dp0"
set "CP=%HOME_DIR%target\rechnungslupe-0.1.0.jar;%HOME_DIR%target\lib\*"
if /i "%~1"=="--cli" (
  chcp 65001 >nul
  "%HOME_DIR%tools\jdk\bin\java.exe" -Drechnungslupe.home="%HOME_DIR%." -Dfile.encoding=UTF-8 -cp "%CP%" de.rechnungslupe.Main %*
  echo.
  pause
) else (
  start "" "%HOME_DIR%tools\jdk\bin\javaw.exe" -Drechnungslupe.home="%HOME_DIR%." -Dfile.encoding=UTF-8 -cp "%CP%" de.rechnungslupe.Main %*
)
