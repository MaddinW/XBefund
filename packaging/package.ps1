# Baut das auslieferbare XBefund: dist\XBefund\XBefund.exe (mit eigener Java-Runtime).
# Aufruf aus dem Projektordner:  powershell -ExecutionPolicy Bypass -File packaging\package.ps1
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

$jdk = Join-Path $root 'tools\jdk'
$mvn = Join-Path $root 'tools\maven\bin\mvn.cmd'
$env:JAVA_HOME = $jdk

$build = Join-Path $root 'build\windows'
$runtime = Join-Path $build 'runtime'
$input = Join-Path $build 'input'
$dist = Join-Path $root 'dist'
$app = Join-Path $dist 'XBefund'

# Module: Ergebnis von jdeps für Programm, Bibliotheken und KoSIT-Validator, ergänzt um dynamisch geladene.
$modules = 'java.base,java.compiler,java.desktop,java.logging,java.management,java.naming,java.net.http,java.prefs,java.sql,java.xml,jdk.httpserver,jdk.xml.dom,jdk.unsupported,jdk.zipfs,jdk.crypto.ec,jdk.crypto.mscapi'

Write-Host '1/5 Maven-Build'
# Maven räumt target\lib nicht auf; ohne Löschen lägen nach einem Update alte und neue JARs nebeneinander.
$lib = Join-Path $root 'target\lib'
if (Test-Path $lib) { Remove-Item $lib -Recurse -Force }
& $mvn -q -B -DskipTests package
if ($LASTEXITCODE -ne 0) { throw 'Maven-Build fehlgeschlagen' }
$mainJar = Get-Item (Join-Path $root 'target\xbefund.jar')
$version = ([xml](Get-Content (Join-Path $root 'pom.xml') -Raw)).project.version

foreach ($d in $build, $app) { if (Test-Path $d) { Remove-Item $d -Recurse -Force } }
New-Item -ItemType Directory -Force $build, $input, $dist | Out-Null

Write-Host '2/5 Runtime mit jlink'
& "$jdk\bin\jlink.exe" --add-modules $modules --strip-debug --no-header-files --no-man-pages --compress zip-6 --output $runtime
if ($LASTEXITCODE -ne 0) { throw 'jlink fehlgeschlagen' }

Write-Host '3/5 Programm zusammenstellen'
Copy-Item $mainJar.FullName (Join-Path $input 'xbefund.jar')
Copy-Item (Join-Path $root 'target\lib\*.jar') $input

Write-Host '4/5 jpackage'
& "$jdk\bin\jpackage.exe" --type app-image --name XBefund --dest $dist `
    --input $input --main-jar xbefund.jar --main-class de.xbefund.Main `
    --runtime-image $runtime --app-version $version --vendor 'XBefund' `
    --java-options '-Dxbefund.home=$APPDIR' --java-options '-Dfile.encoding=UTF-8'
if ($LASTEXITCODE -ne 0) { throw 'jpackage fehlgeschlagen' }

Write-Host '5/5 Prüfkonfiguration und KoSIT-Validator hinzufügen'
$appDir = Join-Path $app 'app'
Copy-Item (Join-Path $root 'LICENSE'), (Join-Path $root 'NOTICE'), (Join-Path $root 'THIRD-PARTY-NOTICES.md') $appDir
Copy-Item (Join-Path $root 'licenses') $appDir -Recurse
Copy-Item (Join-Path $root 'src\main\resources\fonts\OFL.txt') (Join-Path $appDir 'licenses\NotoSans-OFL.txt')
New-Item -ItemType Directory -Force (Join-Path $appDir 'libs'), (Join-Path $appDir 'config') | Out-Null
Copy-Item (Join-Path $root 'libs\kosit-validator-standalone.jar') (Join-Path $appDir 'libs')
Copy-Item (Join-Path $root 'config\xrechnung') (Join-Path $appDir 'config') -Recurse

$size = (Get-ChildItem $app -Recurse -File | Measure-Object Length -Sum).Sum / 1MB
Write-Host ("Fertig: {0} ({1:N0} MB)" -f (Join-Path $app 'XBefund.exe'), $size)
