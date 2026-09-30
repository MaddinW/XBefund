# Holt die Beispielrechnungen für den Regressionstest nach samples\ (nicht Teil des Repositories).
# Die Stände sind festgelegt, damit regression\baseline.tsv dazu passt. Nach einem bewussten Wechsel
# des Stands hier die Commits anpassen und die Referenz neu erzeugen (packaging\regression.ps1 -Update).
param([string]$Target)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$samples = if ($Target) { $Target } else { Join-Path $root 'samples' }
New-Item -ItemType Directory -Force $samples | Out-Null

$sources = @(
    @{ Name = 'mustang'; Url = 'https://github.com/ZUGFeRD/mustangproject.git'
       Commit = 'dbc2a74eea7060a652471a34a1bc12e66097749b'
       Sparse = @('/Mustang-CLI/src/test/resources/', '/library/src/test/resources/', '/validator/src/test/resources/') },
    @{ Name = 'xrechnung-testsuite'; Url = 'https://github.com/itplr-kosit/xrechnung-testsuite.git'
       Commit = '1ce1dafffd035e5ce59a7ab0d3bf44ac14af16c9'; Sparse = @() }
)

foreach ($s in $sources) {
    $dir = Join-Path $samples $s.Name
    if (-not (Test-Path (Join-Path $dir '.git'))) {
        Write-Host "Lade $($s.Name) …"
        git init -q $dir
        git -C $dir remote add origin $s.Url
        if ($s.Sparse.Count -gt 0) {
            git -C $dir sparse-checkout set --no-cone @($s.Sparse)
        }
    }
    $current = git -C $dir rev-parse -q --verify HEAD 2>$null
    if ($current -eq $s.Commit) {
        Write-Host "$($s.Name): bereits auf dem festgelegten Stand"
        continue
    }
    git -C $dir fetch -q --depth 1 --filter=blob:none origin $s.Commit
    if ($LASTEXITCODE -ne 0) { throw "Abruf von $($s.Name) fehlgeschlagen" }
    git -C $dir checkout -q --detach FETCH_HEAD
    if ($LASTEXITCODE -ne 0) { throw "Checkout von $($s.Name) fehlgeschlagen" }
    Write-Host "$($s.Name): $($s.Commit.Substring(0, 10))"
}
