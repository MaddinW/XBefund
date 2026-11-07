#!/bin/bash
# Verwendet ausschließlich Produktions-JARs, Regeln und Runtime aus dem App-Bundle.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
BUNDLE="${1:-$ROOT/dist/macos/Rechnungslupe.app}"
if [[ ! -f target/test-classes/de/rechnungslupe/regression/Regression.class ]]; then
    echo 'Zuerst Maven package/test-compile ausführen.' >&2
    exit 2
fi
for SAMPLE in mustang xrechnung-testsuite; do
    if [[ ! -d "samples/$SAMPLE" ]]; then
        echo 'Testdaten fehlen: Stände und Bezugsquellen siehe packaging/samples.ps1 und README.' >&2
        exit 2
    fi
done
mkdir -p target
"$BUNDLE/Contents/runtime/Contents/Home/bin/java" \
    "-Drechnungslupe.home=$BUNDLE/Contents/app" \
    "-Dregression.results=$ROOT/target/macos-regression-results.tsv" \
    -cp "$BUNDLE/Contents/app/*:$ROOT/target/test-classes" \
    de.rechnungslupe.regression.Regression --check 2>&1 | tee target/macos-regression.log
