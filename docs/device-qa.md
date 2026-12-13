# Device QA checklist

Use a map-free build and, separately, an authorized keyed build. Do not claim that compiling a test APK ran device tests.

- Check Android 8+ and a current version, first launch, rotation and TalkBack. Verify the primary button and statuses are announced, selection does not rely on color, and feedback is announced once.
- Use English, Hebrew and Arabic in light, dark and system modes. Verify Settings back direction and rows, bottom sheet controls, keyboard resizing, missing-pin count and an RTL label with signed dBm. Restart and verify both preferences persist. Check large font.
- Deny location, allow approximate only, turn GPS off, try indoors, then give an accurate outdoor fix. Check that only accurate fixes get pins, all checks remain saved, and an unpinned result is never reported as no radio contact.
- Short range: choose each status with no RSSI field. Long range: save blank and negative RSSI, reject invalid values, and check that disabling the option omits its value. Also test Android's hardware/back gesture.
- Upgrade a build with stored v1 rows. Confirm records remain and default to short range with no RSSI. Export CSV and confirm stored range, RSSI, GPS state, and status remain independent. A clean install starts with no checks. Verify no sample checks, pins, or demo menu appear, and export uses only real data.
- Export a PNG with different status layers, grid and RSSI options. Compare preview and saved output; cancel the picker, rotate during export, check Hebrew labels, and verify that coordinate labels are off by default. Confirm no Google basemap and no coverage area appears in the image.
- For an authorized signed minified APK, repeat GPS logging, upgrade/persistence, export and both the no-key and correctly restricted keyed map scenarios. Verify the APK's certificate and checksum before installing.
- First use: verify the explanation appears once, then allow precise, give approximate only, deny, and choose Not now in separate clean installs. Confirm all cases preserve saved checks; denial must not automatically prompt again. Turn off Location in device settings and confirm the distinct system-settings action, then reenable and permit precise separately. Verify that location presence and recentering never save a check, and the blue dot does not stay active in the background.
- Use a 320 dp-wide device or emulator at Android large text (200%) in Hebrew and English. Verify the explanation scrolls as needed, both stacked actions remain reachable, and labels wrap without clipping.

- On a keyed build, open saved checks from the map toolbar, rotate, then use Back to return to the map. With unavailable tiles, verify that the loading notice becomes a recovery card, retry can load tiles after reconnecting, and Saved checks remains reachable.
- Upgrade a database with saved checks and confirm they appear in General. Create two projects and verify that pins, saved checks, CSV, and PNG stay within the selected project. End a survey and verify logging stays paused after restarting the app.
- Verify tap and toggle feedback when opening menus or choosing options. Confirm a distinct haptic after a check is saved, including a check without a GPS pin. Turn off system touch feedback and confirm it stays off. Test on a recent device and Android 8–10.
