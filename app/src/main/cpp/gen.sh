#!/bin/sh
# Extract the set-up helpers from Epson's filter.c for jni.c to include.
set -eu
src="${1}"
out="${2}"
tr -d '\r' <"${src}/src/filter.c" >"${out}/f.c"
grep '^extern' "${out}/f.c" >"${out}/externs.inc"
sed -n '/^void\* context;/,/^EPS_ERR_CODE epsInitVariable/p;/^EPS_ERR_CODE epsInitVariable/,/^void eps_toupper/p' "${out}/f.c" >"${out}/helpers.tmp"
awk '!/^void eps_toupper/ && !(/^EPS_ERR_CODE epsInitVariable/ && s++)' "${out}/helpers.tmp" >"${out}/helpers.inc"
grep -h '^#define ESCPR_\(HEADER\|SEND_DATA\)_LENGTH' "${out}/f.c" "${src}"/lib/*.c >"${out}/defines.tmp"
sort -u "${out}/defines.tmp" >>"${out}/externs.inc"
