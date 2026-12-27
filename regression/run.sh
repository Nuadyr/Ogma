#!/usr/bin/env bash
# Runs the real Printer, Enhance and Comparison code on a desktop JVM. Needs kotlinc and java.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")"
src=../app/src/main/java/io/github/nuadyr/ogma
out=$(mktemp -d)
trap 'rm -rf "${out}"' EXIT
for test in Seams Previews; do
  kotlinc "${src}/Enhance.kt" "${src}/Printer.kt" "${src}/Comparison.kt" stubs/*.kt "${test}.kt" \
    -include-runtime -nowarn -d "${out}/${test}.jar"
  java -Xmx2g -jar "${out}/${test}.jar"
done
