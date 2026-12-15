#!/usr/bin/env bash
# Run against one disposable CI emulator with the .glassqa APKs installed.
set -euo pipefail
pkg=dev.sudopy.signalmap.glassqa
runner="$pkg.test/androidx.test.runner.AndroidJUnitRunner"
fixture=dev.sudopy.signalmap.OfflineRuntimeQaTest
out=${RUNNER_TEMP:?}/offline-runtime
phase=${1:?Expected layer, background, or resume}
mkdir -p "$out"

instrument() {
    timeout 225 adb shell am instrument -w -r -e offlineRuntimeQa true -e class "$fixture#$1" "$runner"
}
run_test() {
    local log="$out/$1.log"
    instrument "$1" | tee "$log"
    grep -F 'OK (1 test)' "$log"
    if grep -Eq 'INSTRUMENTATION_STATUS_CODE: -[34]|INSTRUMENTATION_FAILED' "$log"; then
        return 1
    fi
}
marker() {
    adb logcat -d -s 'SignalMapOfflineQa:I' '*:S' | tr -d '\r' | grep -oE "$1=[0-9]+" | tail -n 1 | cut -d= -f2
}
stop_package() {
    adb shell am force-stop "$pkg"
    if adb shell pidof "$pkg" | grep -q '[0-9]'; then
        echo 'QA app process remained alive after force-stop' >&2
        return 1
    fi
}
verify_new_process() {
    local before=$1 after=$2
    [[ "$before" =~ ^[0-9]+$ && "$after" =~ ^[0-9]+$ && "$before" != "$after" ]]
    printf 'Verified distinct Android app processes: %s -> %s\n' "$before" "$after"
}

stop_package
adb shell pm clear "$pkg" | grep -Fx 'Success'
adb logcat -c
case "$phase" in
    layer)
        run_test chooseLayerAndView
        before=$(marker LAYER_SET_PID)
        stop_package
        run_test checkRestoredLayerAndView
        verify_new_process "$before" "$(marker LAYER_RESTORED_PID)"
        ;;
    background)
        set +e
        (set -e; run_test coastAdvancesWhileBackgroundedAndShowsRing)
        result=$?
        set -e
        adb exec-out run-as "$pkg" cat cache/coast-progress.png > "$out/coast-progress.png"
        test -s "$out/coast-progress.png"
        exit "$result"
        ;;
    resume)
        instrument beginCoastAndHoldForProcessStop > "$out/beginCoastAndHoldForProcessStop.log" 2>&1 &
        harness=$!
        until adb shell run-as "$pkg" test -s cache/coast-ready-to-stop; do
            kill -0 "$harness"
            sleep 0.25
        done
        before=$(marker COAST_READY_TO_STOP_PID)
        current=$(adb shell pidof "$pkg" | tr -d '\r')
        [[ "$current" == "$before" ]]
        stop_package
        wait "$harness" || true # This first instrumentation is deliberately interrupted.
        run_test retryCoastUsesCheckpointFromDeadProcess
        verify_new_process "$before" "$(marker COAST_RESUMED_PID)"
        ;;
    *) exit 2 ;;
esac
