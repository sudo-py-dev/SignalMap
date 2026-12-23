#!/usr/bin/env bash
# Run against a disposable emulator with the isolated debug and test APKs installed.
set -euo pipefail
pkg=dev.sudopy.signalmap.glassqa
runner="$pkg.test/androidx.test.runner.AndroidJUnitRunner"
prefix=dev.sudopy.signalmap
out=${RUNNER_TEMP:?}/offline-runtime
mkdir -p "$out"

run_test() {
    local name=$1 expected=$2 classes=$3
    timeout 240 adb shell am instrument -w -r -e class "$classes" "$runner" | tee "$out/$name.log"
    grep -F "OK ($expected tests)" "$out/$name.log" || { [[ "$expected" == 1 ]] && grep -F 'OK (1 test)' "$out/$name.log"; }
    ! grep -Eq 'INSTRUMENTATION_STATUS_CODE: -[234]|INSTRUMENTATION_FAILED' "$out/$name.log"
}
copy_png() {
    adb exec-out run-as "$pkg" cat "cache/$1.png" > "$out/$1.png"
    test -s "$out/$1.png"
}
reset_app() {
    adb shell am force-stop "$pkg"
    adb shell pm clear "$pkg" | grep -Fx 'Success'
}

case "${1:?Expected interfaces, offline, png, street-pages, or labels}" in
    interfaces)
        reset_app
        run_test csv 4 "$prefix.CsvPickerTest,$prefix.CheckStoreTest#importsIntoSelectedProjectWithoutDuplicatingExistingChecks,$prefix.CheckStoreTest#rollsBackTheWholeImportWhenOneInsertFails,$prefix.CheckStoreTest#importRejectsMissingProjectAndRollsBackCancellation"
        reset_app
        run_test map-layer-reload 1 "$prefix.MapsIntegrationTest#liveMapRemainsReadyAfterChangingLayers"
        copy_png search-map-layer-reload
        reset_app
        run_test search-radio 3 "$prefix.MapsIntegrationTest#mapSearchCentersOnBundledPlace,$prefix.CheckStoreTest#v5ProjectsUpgradeAndFourRadioValuesSurviveReopenAndCsv,$prefix.CheckSheetTest#optionalRadioFieldsValidateAndSurviveRecreation"
        for screen in home results log-check radio-details; do copy_png "search-$screen"; done
        reset_app
        run_test settings 8 "$prefix.ToolbarPolishTest,$prefix.ThemePickerFeedbackTest,$prefix.SettingsScreenTest,$prefix.MoreSettingsVisualTest"
        copy_png more-he
        copy_png settings-he-dark
        ;;
    offline)
        result=0
        for phase in layer background resume; do
            if timeout 305 bash scripts/run-offline-runtime-qa.sh "$phase"; then
                echo "$phase: PASS" | tee -a "$out/results.txt" "${GITHUB_STEP_SUMMARY:?}"
            else
                echo "$phase: FAIL" | tee -a "$out/results.txt" "${GITHUB_STEP_SUMMARY:?}"
                result=1
            fi
            adb logcat -d -s AndroidRuntime:E SignalMapOfflineQa:I '*:S' > "$out/$phase-device.log" || true
        done
        exit "$result"
        ;;
    png)
        reset_app
        archive="$RUNNER_TEMP/israel-coast.pmtiles"
        curl --fail --silent --show-error --location --retry 3 \
            https://github.com/sudo-py-dev/SignalMap/releases/download/map-data-israel-regions-20261212/israel-coast-20261212.pmtiles \
            --output "$archive"
        printf '%s  %s\n' ec78799346ba95f61086ff6facccc07e506727259e39e8972192823b7643fb13 "$archive" | sha256sum -c
        adb shell run-as "$pkg" mkdir -p files/offline-maps
        adb shell -T "run-as $pkg sh -c 'cat > files/offline-maps/israel-coast.pmtiles'" < "$archive"
        run_test offline-layer-reload 1 "$prefix.MapsIntegrationTest#liveMapRemainsReadyAfterChangingLayers"
        copy_png search-map-layer-reload
        run_test png 3 "$prefix.SurveyPngQaTest"
        run_test image-layers 1 "$prefix.FullScreenExportTest"
        copy_png survey-street
        copy_png survey-dark
        for view in en he ar overflow-map overflow-list; do copy_png "weak-circles-$view"; done
        ;;
    labels)
        archive="$RUNNER_TEMP/israel-north.pmtiles"
        curl --fail --silent --show-error --location --retry 3 \
            https://github.com/sudo-py-dev/SignalMap/releases/download/map-data-israel-north-20261212/israel-north-20261212.pmtiles \
            --output "$archive"
        printf '%s  %s\n' 29b5f30b58bd033297640add858a1ddffa29487e3a5a18ea88179182d55600e9 "$archive" | sha256sum -c
        for variant in before after; do
            apk=app/build/outputs/apk/debug/app-debug.apk
            if [[ "$variant" == before ]]; then apk="$RUNNER_TEMP/label-baseline/$apk"; fi
            adb install -r "$apk"
            reset_app
            adb shell run-as "$pkg" mkdir -p files/offline-maps
            adb shell -T "run-as $pkg sh -c 'cat > files/offline-maps/israel-north.pmtiles'" < "$archive"
            timeout 130 adb shell am instrument -w -r -e liveMapLabelsQa "$variant" \
                -e class "$prefix.LiveMapLabelScreenshotTest" "$runner" | tee "$out/$variant-labels.log"
            adb logcat -d -s LiveLabelScreenshot:I '*:S' > "$out/$variant-labels-pixels.log"
            for view in wide mid close; do
                copy_png "live-labels-$view"
                mv "$out/live-labels-$view.png" "$out/$variant-$view.png"
            done
            grep -F 'OK (1 test)' "$out/$variant-labels.log"
        done
        run_test live-label-rules 3 "$prefix.LiveMapLabelDrawingTest"
        ;;
    street-pages)
        reset_app
        archive="$RUNNER_TEMP/israel-coast.pmtiles"
        curl --fail --silent --show-error --location --retry 3 \
            https://github.com/sudo-py-dev/SignalMap/releases/download/map-data-israel-regions-20261212/israel-coast-20261212.pmtiles \
            --output "$archive"
        printf '%s  %s\n' ec78799346ba95f61086ff6facccc07e506727259e39e8972192823b7643fb13 "$archive" | sha256sum -c
        adb shell run-as "$pkg" mkdir -p files/offline-maps
        adb shell -T "run-as $pkg sh -c 'cat > files/offline-maps/israel-coast.pmtiles'" < "$archive"
        run_test street-map-pages 1 "$prefix.StreetMapPagesDeviceTest"
        copy_png street-map-page-1
        copy_png street-map-page-2
        copy_png street-map-combined
        ;;
    *) exit 2 ;;
esac
