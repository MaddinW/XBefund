# Prüft, ob es neuere Versionen von XRechnung-Prüfregeln, KoSIT-Validator und Mustang gibt,
# und spielt sie auf Wunsch ein.
#
#   packaging\update.ps1                 nur anzeigen (ändert nichts)
#   packaging\update.ps1 -Apply          Updates einspielen, neu bauen, Regressionstest ausführen
#   packaging\update.ps1 -Apply -Force   auch ohne neuere Version neu einspielen (z. B. zum Testen)
#   packaging\update.ps1 -Rollback       letzte Sicherung wiederherstellen
#   Zusatz: -SkipRegression              Regressionstest nach dem Update überspringen
param([switch]$Apply, [switch]$Force, [switch]$Rollback, [switch]$SkipRegression)
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
$env:JAVA_HOME = Join-Path $root 'tools\jdk'
$mvn = Join-Path $root 'tools\maven\bin\mvn.cmd'
$java = Join-Path $env:JAVA_HOME 'bin\java.exe'
$configDir = Join-Path $root 'config\xrechnung'
$kositJar = Join-Path $root 'libs\kosit-validator-standalone.jar'
$pom = Join-Path $root 'pom.xml'
$backupRoot = Join-Path $root 'backup'
$headers = @{ 'User-Agent' = 'xbefund-update' }

function Get-Latest-Release($repo) {
    try { Invoke-RestMethod "https://api.github.com/repos/$repo/releases/latest" -Headers $headers }
    catch { throw "GitHub nicht erreichbar oder Abfragelimit erreicht ($repo): $($_.Exception.Message)" }
}

function Build-Project {
    # Maven räumt target\lib nicht auf; ohne Löschen lägen nach einem Update alte und neue JARs nebeneinander.
    $lib = Join-Path $root 'target\lib'
    if (Test-Path $lib) { Remove-Item $lib -Recurse -Force }
    & $mvn -q -B -DskipTests package test-compile
    if ($LASTEXITCODE -ne 0) { throw 'Maven-Build fehlgeschlagen' }
}

# ---------------------------------------------------------------- Rollback
if ($Rollback) {
    $last = Get-ChildItem $backupRoot -Directory -ErrorAction SilentlyContinue | Sort-Object Name | Select-Object -Last 1
    if (-not $last) { throw 'Keine Sicherung vorhanden.' }
    Write-Host "Stelle Sicherung $($last.Name) wieder her"
    if (Test-Path $configDir) { Remove-Item $configDir -Recurse -Force }
    Copy-Item (Join-Path $last.FullName 'xrechnung') $configDir -Recurse
    Copy-Item (Join-Path $last.FullName 'kosit-validator-standalone.jar') $kositJar -Force
    # Nur die Mustang-Version übernehmen: Eine ältere POM hätte noch andere Projektangaben (Name, Version).
    $oldMustang = ([regex]::Match((Get-Content (Join-Path $last.FullName 'pom.xml') -Raw), '<mustang\.version>([^<]+)</mustang\.version>')).Groups[1].Value
    if (-not $oldMustang) { throw 'Mustang-Version in der Sicherung nicht gefunden.' }
    $text = Get-Content $pom -Raw -Encoding UTF8
    $text = $text -replace '<mustang\.version>[^<]+</mustang\.version>', "<mustang.version>$oldMustang</mustang.version>"
    [IO.File]::WriteAllText($pom, $text, (New-Object Text.UTF8Encoding($false)))
    Build-Project
    Write-Host 'Fertig. Zum Ausliefern: packaging\package.ps1'
    return
}

# ------------------------------------------------------- Aktuelle Versionen
if (-not (Test-Path (Join-Path $root 'target\classes'))) { Build-Project }
$cur = @{}
& $java "-Dxbefund.home=$root" -cp 'target\classes;target\lib\*' de.xbefund.Main --versions |
    ForEach-Object { $k, $v = $_ -split '=', 2; $cur[$k] = $v }

$releaseFile = Join-Path $configDir 'RELEASE.txt'
$curConfigTag = if (Test-Path $releaseFile) { (Get-Content $releaseFile -Raw).Trim() } else { '' }
$curMustang = ([regex]::Match((Get-Content $pom -Raw), '<mustang\.version>([^<]+)</mustang\.version>')).Groups[1].Value

# --------------------------------------------------------- Neueste Versionen
Write-Host 'Frage neueste Versionen ab …'
$cfgRel = Get-Latest-Release 'itplr-kosit/validator-configuration-xrechnung'
$valRel = Get-Latest-Release 'itplr-kosit/validator'
$meta = [xml](Invoke-WebRequest 'https://repo1.maven.org/maven2/org/mustangproject/validator/maven-metadata.xml' -UseBasicParsing -Headers $headers).Content
$latestMustang = $meta.metadata.versioning.release
$latestKosit = $valRel.tag_name.TrimStart('v')

function Newer($current, $latest) { $current -ne $latest }
$cfgNew = ($curConfigTag -ne $cfgRel.tag_name)
$valNew = Newer $cur['kosit'] $latestKosit
$musNew = Newer $curMustang $latestMustang

Write-Host ''
'{0,-28} {1,-34} {2,-24} {3}' -f 'Baustein', 'eingesetzt', 'neueste', 'Status' | Write-Host
'{0,-28} {1,-34} {2,-24} {3}' -f 'XRechnung-Prüfregeln', ($(if ($curConfigTag) { $curConfigTag } else { $cur['config'] })), $cfgRel.tag_name, ($(if ($cfgNew) { 'NEU' } else { 'aktuell' })) | Write-Host
'{0,-28} {1,-34} {2,-24} {3}' -f 'KoSIT-Validator', $cur['kosit'], $latestKosit, ($(if ($valNew) { 'NEU' } else { 'aktuell' })) | Write-Host
'{0,-28} {1,-34} {2,-24} {3}' -f 'Mustang', $curMustang, $latestMustang, ($(if ($musNew) { 'NEU' } else { 'aktuell' })) | Write-Host
Write-Host ''
Write-Host "Release-Hinweise (Kompatibilität von Regeln und Validator beachten):"
Write-Host "  Prüfregeln:    $($cfgRel.html_url)"
Write-Host "  KoSIT:         $($valRel.html_url)"
Write-Host "  Mustang:       https://github.com/ZUGFeRD/mustangproject/releases"

if (-not ($cfgNew -or $valNew -or $musNew) -and -not $Force) {
    Write-Host "`nAlles aktuell."
    return
}
if (-not $Apply) {
    Write-Host "`nNichts geändert. Zum Einspielen: packaging\update.ps1 -Apply"
    return
}

# ------------------------------------------------------------------ Sicherung
$backup = Join-Path $backupRoot (Get-Date -Format 'yyyyMMdd-HHmmss')
New-Item -ItemType Directory -Force $backup | Out-Null
Copy-Item $configDir (Join-Path $backup 'xrechnung') -Recurse
Copy-Item $kositJar $backup
Copy-Item $pom $backup
Write-Host "`nSicherung: $backup"

$tmp = Join-Path $env:TEMP ('xbefund-update-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force $tmp | Out-Null
try {
    if ($cfgNew -or $Force) {
        $asset = $cfgRel.assets | Where-Object { $_.name -like '*validator-configuration*.zip' } | Select-Object -First 1
        if (-not $asset) { throw 'Kein Konfigurations-ZIP im Release gefunden.' }
        Write-Host "Lade $($asset.name) …"
        $zip = Join-Path $tmp 'config.zip'
        Invoke-WebRequest $asset.browser_download_url -OutFile $zip -Headers $headers
        $new = Join-Path $tmp 'config'
        Expand-Archive $zip $new
        if (-not (Test-Path (Join-Path $new 'scenarios.xml'))) { throw 'scenarios.xml fehlt im heruntergeladenen ZIP.' }
        Remove-Item $configDir -Recurse -Force
        Move-Item $new $configDir
        Set-Content $releaseFile $cfgRel.tag_name -Encoding ASCII
    }
    if ($valNew -or $Force) {
        $asset = $valRel.assets | Where-Object { $_.name -like '*-standalone.jar' } | Select-Object -First 1
        if (-not $asset) { throw 'Kein Standalone-JAR im Release gefunden.' }
        Write-Host "Lade $($asset.name) …"
        Invoke-WebRequest $asset.browser_download_url -OutFile $kositJar -Headers $headers
    }
    if ($musNew -or $Force) {
        Write-Host "Setze Mustang auf $latestMustang"
        $text = Get-Content $pom -Raw -Encoding UTF8
        $text = $text -replace '<mustang\.version>[^<]+</mustang\.version>', "<mustang.version>$latestMustang</mustang.version>"
        [IO.File]::WriteAllText($pom, $text, (New-Object Text.UTF8Encoding($false)))
    }
}
catch {
    Write-Host "Fehler beim Einspielen: $($_.Exception.Message)" -ForegroundColor Red
    Write-Host 'Stelle die Sicherung wieder her …'
    & $PSCommandPath -Rollback
    throw
}
finally {
    Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
}

# ---------------------------------------------------------- Bauen und prüfen
Write-Host "`nBaue neu …"
try { Build-Project }
catch {
    Write-Host 'Der Build ist nach dem Update fehlgeschlagen (vermutlich hat Mustang seine Schnittstelle geändert).' -ForegroundColor Red
    Write-Host "Zurück zum alten Stand:  packaging\update.ps1 -Rollback   (Sicherung: $backup)"
    throw
}

Write-Host 'Neue Versionen:'
& $java "-Dxbefund.home=$root" -cp 'target\classes;target\lib\*' de.xbefund.Main --versions | ForEach-Object { "  $_" }

if ($SkipRegression) {
    Write-Host "`nRegressionstest übersprungen."
    return
}
Write-Host "`nRegressionstest (dauert einige Minuten) …"
& (Join-Path $PSScriptRoot 'regression.ps1') -NoBuild
$rc = $LASTEXITCODE
Write-Host ''
if ($rc -eq 0) {
    Write-Host 'Keine Abweichungen. Zum Ausliefern: packaging\package.ps1' -ForegroundColor Green
}
else {
    Write-Host 'Es gibt Abweichungen (siehe oben). Prüfe, ob sie durch das Update erklärbar sind, dann:' -ForegroundColor Yellow
    Write-Host '  packaging\regression.ps1 -Update   (neue Referenz übernehmen)'
    Write-Host '  packaging\package.ps1              (neu ausliefern)'
    Write-Host "Oder zurück zum alten Stand: packaging\update.ps1 -Rollback   (Sicherung: $backup)"
}
