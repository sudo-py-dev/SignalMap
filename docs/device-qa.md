# Device QA checklist

Use a map-free build and, separately, an authorized keyed build. Do not claim that compiling a test APK ran device tests.

- Check Android 8+ and a current version, first launch, rotation and TalkBack. Verify the primary button and statuses are announced, selection does not rely on color, and feedback is announced once.
- Use English and Hebrew in light, dark and system modes. Verify Settings back direction and rows, bottom sheet controls, keyboard resizing, missing-pin count and an RTL label with signed dBm. Restart and verify both preferences persist. Check large font.
- Deny location, allow approximate only, turn GPS off, try indoors, then give an accurate outdoor fix. Check that only accurate fixes get pins, all checks remain saved, and an unpinned result is never reported as no radio contact.
- Short range: choose each status with no RSSI field. Long range: save blank and negative RSSI, reject invalid values, and check that disabling the option omits its value. Also test Android's hardware/back gesture.
- Upgrade a build with stored v1 rows. Confirm records remain and default to short range with no RSSI. Export CSV and confirm stored range, RSSI, GPS state, and status remain independent. Demo must not export or persist sample data.
