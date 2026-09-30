# Regressionstest über die Beispielrechnungen in samples\.
#   packaging\regression.ps1            vergleicht mit der gespeicherten Referenz (Exit 1 bei Abweichungen)
#   packaging\regression.ps1 -Update    speichert die aktuellen Ergebnisse als neue Referenz
param([switch]$Update, [switch]$NoBuild)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
$env:JAVA_HOME = Join-Path $root 'tools\jdk'
# Niedrigere Priorität (wird an die Java-Prozesse vererbt), damit der Rechner bedienbar bleibt.
try { (Get-Process -Id $PID).PriorityClass = 'BelowNormal' } catch { }

if (-not $NoBuild) {
    & (Join-Path $root 'tools\maven\bin\mvn.cmd') -q -B -DskipTests package test-compile
    if ($LASTEXITCODE -ne 0) { throw 'Maven-Build fehlgeschlagen' }
}

$mode = if ($Update) { '--update' } else { '--check' }
& (Join-Path $env:JAVA_HOME 'bin\java.exe') "-Drechnungslupe.home=$root" -cp 'target\classes;target\test-classes;target\lib\*' de.rechnungslupe.regression.Regression $mode
exit $LASTEXITCODE
