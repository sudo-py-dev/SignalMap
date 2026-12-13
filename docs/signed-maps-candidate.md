# Signed Google Maps candidate

This manual workflow runs only for the repository owner on `main`. It is not a tag, release, app-store upload or PR check. It creates an Actions artifact in this repository, which readers signed into GitHub can download. The APK contains an extractable Android Maps key; use this workflow only with an API key restricted to Maps SDK for Android, the Android package `dev.sudopy.signalmap`, and the durable signer's verified SHA-1 fingerprint. Do not use an unrestricted key.

Configure these Actions secrets through the repository settings:

- `MAPS_API_KEY`: the restricted Android Maps key.
- `SIGNALMAP_RELEASE_STORE_B64`: the protected PKCS#12 keystore, base64 encoded for transport.
- `SIGNALMAP_RELEASE_STORE_PASSWORD`: the keystore password.
- `SIGNALMAP_RELEASE_CERT_SHA256`: the public SHA-256 of the certificate, as 64 lowercase hexadecimal digits without separators. Kept in an Actions secret so managing Actions Variables is not required. Obtain it from the confirmed recovery copy independently of the CI runner; it is not a replacement for backing up the key.

Verify the backup opens and the certificate matches before deleting any temporary local copy. The workflow must verify the APK's signer and package before uploading; compare the verified APK's SHA-1 to the Android restriction in Google Cloud. Download the candidate by its exact source commit and verify its checksum. Device testing of tiles, location opt-in, blue dot and recenter is required before calling it ready. If the installed preview has a different signer, export any stored checks before uninstalling it; uninstall deletes the local database.
