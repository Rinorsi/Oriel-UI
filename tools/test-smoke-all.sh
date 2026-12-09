#!/usr/bin/env bash
# Regression checks for result accounting; no Minecraft process is launched.
# Usage: bash tools/test-smoke-all.sh <temporary-directory-outside-repository>
set -euo pipefail
repo=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd -P)
root=${1:?Supply a temporary directory outside the repository}
if command -v cygpath >/dev/null 2>&1; then root=$(cygpath -u "$root"); fi
root=$(realpath -m -- "$root")
case ${root,,}/ in "${repo,,}/"*) echo 'Test files must stay outside the repository.' >&2; exit 2 ;; esac
mkdir -p -- "$root"
report_failure() {
  local status=$? log
  if ((status != 0)); then
    echo "Smoke accounting regression failed (exit $status); diagnostics:" >&2
    for log in "$root"/*.log "$root"/run/logs/*.log; do
      [[ -f $log ]] || continue
      echo "--- $log" >&2
      tail -n 30 -- "$log" >&2
    done
  fi
}
trap report_failure EXIT
fake=$root/fake-gradle.sh
cat >"$fake" <<'FAKE'
#!/usr/bin/env bash
set -eu
for arg; do
  if [[ $arg == compileJava ]]; then
    for loader in fabric neoforge; do
      for version in 26.1 26.2 26.3 26.4; do
        if [[ ${SMOKE_CASE:-} == compile && $loader-$version == fabric-26.2 ]]; then
          echo "> Task :$loader:$version:compileJava FAILED"
        else
          echo "> Task :$loader:$version:compileJava UP-TO-DATE"
        fi
      done
    done
    [[ ${SMOKE_CASE:-} != compile ]]; exit $?
  fi
  if [[ $arg == *:runClient ]]; then target=${arg#:}; target=${target%:runClient}; target=${target/:/-}; fi
done
echo 'Oriel smoke started'
if [[ ${SMOKE_CASE:-} != stale ]]; then
  mkdir -p "$ORIEL_RUN_DIR/$target/screenshots"
  printf PNG >"$ORIEL_RUN_DIR/$target/screenshots/oriel_smoke_gallery.png"
  printf PNG >"$ORIEL_RUN_DIR/$target/screenshots/oriel_smoke_catalog.png"
fi
if [[ ${SMOKE_CASE:-} == incomplete && $target == neoforge-26.4 ]]; then exit 0; fi
echo 'Oriel smoke finished: 0 page errors'
echo 'Oriel autopilot finished: 4 checks, 0 failed'
FAKE
export ORIEL_GRADLE=$fake
# A version producer must not be rejected merely because grep exits early under pipefail.
real_timeout=$(command -v timeout)
mkdir -p "$root/timeout-bin"
cat >"$root/timeout-bin/timeout" <<'TIMEOUT'
#!/usr/bin/env bash
if [[ ${1:-} == --version ]]; then
  printf '%s\n' "${SMOKE_TIMEOUT_VERSION:-timeout (GNU coreutils) regression fixture}"
  for ((i=0; i<256; i++)); do printf '%1024s\n' ''; done
  exit 0
fi
exec "$SMOKE_REAL_TIMEOUT" "$@"
TIMEOUT
chmod +x "$root/timeout-bin/timeout"
SMOKE_REAL_TIMEOUT=$real_timeout SMOKE_CASE=success PATH="$root/timeout-bin:$PATH" \
  bash "$repo/tools/smoke-all.sh" "$root/run" >"$root/timeout-version.log" 2>&1
SMOKE_REAL_TIMEOUT=$real_timeout SMOKE_CASE=success SMOKE_TIMEOUT_VERSION='compatible timeout fixture' \
  PATH="$root/timeout-bin:$PATH" bash "$repo/tools/smoke-all.sh" "$root/run" >"$root/timeout-compatible.log" 2>&1
mkdir -p "$root/broken-timeout-bin"
printf '#!/usr/bin/env bash\nexit 0\n' >"$root/broken-timeout-bin/timeout"
chmod +x "$root/broken-timeout-bin/timeout"
if PATH="$root/broken-timeout-bin:$PATH" bash "$repo/tools/smoke-all.sh" "$root/broken-timeout-run" >"$root/timeout-broken.log" 2>&1; then
  echo 'FAIL: a timeout that discards child status was accepted' >&2; exit 1
fi
grep -q 'preserves child exit codes' "$root/timeout-broken.log"
[[ ! -e $root/broken-timeout-run/logs/compile.log ]]
SMOKE_CASE=success bash "$repo/tools/smoke-all.sh" "$root/run" >"$root/success.log" 2>&1
[[ $(wc -l <"$root/run/summary.tsv") == 9 ]]
for scenario in stale incomplete compile; do
  if SMOKE_CASE=$scenario bash "$repo/tools/smoke-all.sh" "$root/run" >"$root/$scenario.log" 2>&1; then
    echo "FAIL: $scenario should fail" >&2; exit 1
  fi
  case $scenario in
    stale) grep -q $'fabric-26.1\tPASS\tYES\tNO' "$root/run/summary.tsv" ;;
    incomplete) grep -q $'neoforge-26.4\tPASS\tYES\tYES\tunknown' "$root/run/summary.tsv" ;;
    compile) grep -q $'fabric-26.2\tFAIL\tNO\tNO' "$root/run/summary.tsv" ;;
  esac
done
# Reject an in-repository root before any directory is created, including a Windows drive-path alias.
mkdir -p "$root/guard-bin"
cat >"$root/guard-bin/mkdir" <<'GUARD'
#!/usr/bin/env bash
echo 'Unexpected mkdir before repository guard' >&2
exit 99
GUARD
chmod +x "$root/guard-bin/mkdir"
inside=$repo
if command -v cygpath >/dev/null 2>&1; then inside=$(cygpath -m "$inside"); fi
if PATH="$root/guard-bin:$PATH" bash "$repo/tools/smoke-all.sh" "$inside" >"$root/guard.log" 2>&1; then
  echo 'FAIL: an in-repository root was accepted' >&2; exit 1
fi
grep -q 'The run root must be outside the repository' "$root/guard.log"
echo 'PASS: timeout contracts, success, stale screenshots, missing completion, per-target compilation failure, repository guard'
