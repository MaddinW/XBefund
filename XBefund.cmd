@echo off
rem XBefund (Entwicklungsstand): startet die Oberfläche.
rem Rechnungsdateien lassen sich auf diese Datei ziehen oder als Argumente übergeben.
rem Für die Konsole: XBefund.cmd --cli rechnung.pdf
setlocal
set "HOME_DIR=%~dp0"
set "CP=%HOME_DIR%target\xbefund.jar;%HOME_DIR%target\lib\*"
if /i "%~1"=="--cli" (
  chcp 65001 >nul
  "%HOME_DIR%tools\jdk\bin\java.exe" -Dxbefund.home="%HOME_DIR%." -Dfile.encoding=UTF-8 -cp "%CP%" de.xbefund.Main %*
  echo.
  pause
) else (
  start "" "%HOME_DIR%tools\jdk\bin\javaw.exe" -Dxbefund.home="%HOME_DIR%." -Dfile.encoding=UTF-8 -cp "%CP%" de.xbefund.Main %*
)
