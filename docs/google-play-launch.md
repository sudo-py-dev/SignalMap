# SignalMap Google Play launch plan

Prepared December 16, 2026. Working defaults for the first release are a free Android app, the Tools category, English (United States) as the default store language, Hebrew and Arabic listings, and Israel as the proposed first market. Confirm pricing, countries, public developer name and support contact before creating the production release. Radio-check logging works anywhere with a suitable GPS fix. Detailed downloadable maps cover selected areas in Israel.

## 1. Release gates

| Status | Gate | What closes it |
| --- | --- | --- |
| Implemented | Android target | The build uses `compileSdk` and `targetSdk` 36. The minimum remains API 26. Complete Android 16 device QA before production. |
| Pending signature | Play upload artifact | Build and sign the release `.aab` with the Play upload key. The signed APK candidate workflow is for direct installs. |
| Pending | Signing decision | Before enrolling, decide whether Play installs must upgrade existing direct installs signed with the current release key. If so, enroll with that app signing key and use a separate upload key. Otherwise, a Google-generated app signing key is an option. Test an upgrade on a spare device with sample data. |
| Published | Privacy policy | Use the [public policy URL](https://sudo-py-dev.github.io/SignalMap/privacy.html) in Play Console. The Settings link uses the same URL. |
| Pending | Review evidence | Capture final screenshots and the map-download declaration video. Verify precise-location scope and complete any declaration shown in the Console. |
| Pending | Device and Console checks | Validate native libraries for 16 KB pages, install the Play-distributed build, pass the device checks below, and confirm the account's production-access requirements. |

[Target API requirements](https://support.google.com/googleplay/android-developer/answer/11926878) · [Android 16 behavior changes](https://developer.android.com/about/versions/16/behavior-changes-16) · [Play App Signing](https://support.google.com/googleplay/android-developer/answer/9842756) · [16 KB page size testing](https://developer.android.com/guide/practices/page-sizes)

## 2. Main store listing

| Play field | Entry |
| --- | --- |
| App or game | App |
| Package name | `dev.sudopy.signalmap` |
| App name, all languages | SignalMap |
| Category | Tools |
| Tags | Choose only directly relevant tags available in Console. Skip unrelated navigation, Wi-Fi, cellular speed test and tracking tags. |
| Default language | English (United States) |
| Localized listings | Hebrew and Arabic |
| Pricing | Free, pending owner confirmation. Once offered free, the same package cannot be changed to paid. |
| Store contact email | Public support mailbox approved by the owner. Required. |
| Website and phone | Optional listing contact fields. Complete any separate account verification fields requested by Console. |
| Privacy policy URL | Public SignalMap policy page from section 4. |

Google Play allows 30 characters for the app name, 80 for the short description and 4,000 for the full description per language. [App setup and listing limits](https://support.google.com/googleplay/android-developer/answer/9859152) · [App pricing](https://support.google.com/googleplay/android-developer/answer/6334373)

### English

**Short description**

Log radio checks, plot GPS points offline, and export CSV or PNG.

**Full description**

SignalMap is a field log for radio checks. After a check, record whether contact was good, weak, or unavailable. When your phone gets an accurate GPS fix, SignalMap adds a pin where the check took place. You can still save a check without a location.

Keep separate projects for sites or test runs. For long-range checks, optionally record the raw RSSI reading shown by your radio. SignalMap plots the checks you enter, and each pin represents a recorded result.

Download a supported OpenStreetMap area before heading out, then view it offline. Detailed map downloads cover selected areas in Israel. GPS logging also works without a downloaded map.

Export field notes as CSV, import a previous SignalMap CSV into a project, or share a PNG survey image with the check results and layers you choose.

Checks are stored on your device. SignalMap is available in English, Hebrew, and Arabic.

### Hebrew

**Short description**

תעדו בדיקות קשר, הציגו נקודות GPS במפה לא מקוונת וייצאו CSV או PNG.

**Full description**

SignalMap הוא יומן שטח לבדיקות קשר. אחרי כל בדיקה, סמנו אם הקשר היה טוב, חלש או שלא נוצר קשר. כשהטלפון מקבל מיקום GPS מדויק, האפליקציה מסמנת במפה את מקום הבדיקה. אפשר לשמור בדיקה גם ללא מיקום.

נהלו פרויקטים נפרדים לאתרים ולסבבי בדיקה. בבדיקות לטווח ארוך אפשר להזין את ערך ה-RSSI הגולמי שמופיע במכשיר הקשר. כל סיכה במפה מייצגת תוצאה שתיעדתם.

הורידו מראש מפה של אזור נתמך מ-OpenStreetMap והשתמשו בה ללא חיבור לאינטרנט. מפות מפורטות זמינות להורדה באזורים נבחרים בישראל. אפשר לתעד מיקומי GPS גם ללא מפה שהורדתם.

ייצאו את הבדיקות לקובץ CSV, ייבאו לפרויקט קובץ CSV שיוצא בעבר מ-SignalMap או שתפו תמונת PNG של הסקר עם התוצאות והשכבות שתבחרו.

הבדיקות נשמרות במכשיר שלכם. האפליקציה זמינה בעברית, באנגלית ובערבית.

### Arabic

**Short description**

سجّل اختبارات الاتصال اللاسلكي واعرض نقاط GPS دون إنترنت وصدّر CSV أو PNG.

**Full description**

SignalMap هو سجل ميداني لاختبارات الاتصال اللاسلكي. بعد كل اختبار، سجّل ما إذا كان الاتصال جيدًا أو ضعيفًا أو تعذّر إجراؤه. عندما يحدّد هاتفك موقعًا دقيقًا عبر GPS، يضيف التطبيق علامة في مكان الاختبار. ويمكنك حفظ الاختبار دون موقع أيضًا.

نظّم المواقع وجولات الاختبار في مشاريع منفصلة. وفي الاختبارات بعيدة المدى، يمكنك إدخال قراءة RSSI الخام التي يعرضها جهاز الاتصال اللاسلكي. تمثّل كل علامة على الخريطة نتيجة سجّلتها بنفسك.

نزّل خريطة لمنطقة مدعومة من OpenStreetMap مسبقًا لعرضها دون اتصال بالإنترنت. تتوفر خرائط تفصيلية للتنزيل في مناطق محددة في إسرائيل. ويمكن تسجيل مواقع GPS حتى دون تنزيل خريطة.

صدّر نتائج الاختبارات بصيغة CSV، أو استورد إلى مشروع ملف CSV صدّرته سابقًا من SignalMap، أو شارك صورة PNG للمسح تتضمّن النتائج والطبقات التي تختارها.

تُحفظ الاختبارات على جهازك. التطبيق متاح بالعربية والعبرية والإنجليزية.

### First release notes

- **English** — Log radio checks by project, plot GPS-tagged results, download supported offline maps, and import or export CSV and share PNG survey images.
- **Hebrew** — תעדו בדיקות קשר לפי פרויקט, הציגו תוצאות עם מיקום GPS, הורידו מפות לא מקוונות לאזורים נתמכים, ייבאו וייצאו CSV ושתפו תמונות סקר ב-PNG.
- **Arabic** — سجّل اختبارات الاتصال اللاسلكي حسب المشروع، واعرض النتائج المرتبطة بمواقع GPS، ونزّل الخرائط المدعومة، واستورد ملفات CSV أو صدّرها وشارك صور المسح بصيغة PNG.

## 3. Store graphics and capture plan

| Upload | Specs | Art direction |
| --- | --- | --- |
| Store icon | Required. 512 × 512 px, 32-bit PNG, up to 1,024 KB. | Use the existing blue pin from [source artwork](../artwork/signalmap.svg). Extend the design to a square full-bleed background. Let Google apply its mask and shadow. |
| Feature graphic | Required. 1,024 × 500 px, JPEG or 24-bit PNG without alpha. | Use the existing blue palette, a subtle contour or grid texture, and the pin mark with a small set of three check markers. Keep the main subject in the center area. A text-free design can be reused across languages. |
| Phone screenshots | Provide five genuine screens. Aim for 1,080 × 1,920 px, 9:16. Play accepts up to eight per supported device type and requires at least two screenshots overall. | Use the actual release build and show the interface prominently. Add brief localized captions only if legible without obscuring controls or map attribution. |
| Tablet screenshots | Plan separate 7-inch and 10-inch captures if shipping a tested tablet experience. Follow the field-specific requirements shown for your form factors. | Capture the actual tablet layout. Start with the map and the export preview. |
| Promotional video | Optional YouTube URL. | A short store demo is optional. The foreground-service review recording below is a separate Console submission. |

Standard phone and tablet screenshots must be JPEG or 24-bit PNG without alpha, each side between 320 and 3,840 px, and the longer side at most 2.3 times the shorter side. Four screenshots at 1,080 × 1,920 or 1,920 × 1,080 qualify for screenshot-based recommendation formats when the other guidelines are met. [Google Play preview assets](https://support.google.com/googleplay/android-developer/answer/9866151) · [Google Play icon specification](https://developer.android.com/distribute/google-play/resources/icon-design-specifications)

| Order | File stem | Actual screen to capture | English caption if used |
| --- | --- | --- | --- |
| 1 | `01-survey-map` | Map with several distinct recorded points in one project and OpenStreetMap attribution visible | See where each check happened |
| 2 | `02-log-check` | Home map with the Good, Medium, Weak, and No contact buttons | Log a radio check |
| 3 | `03-offline-maps` | Offline maps sheet showing a real supported area installed | Take your map offline |
| 4 | `04-projects` | Project picker with two or three demo projects | Organize checks by project |
| 5 | `05-survey-export` | PNG preview showing survey points, with optional coordinate and RSSI labels off | Share a survey image |

Add localized screenshot alt text where Play Console offers the field. English drafts in order are “Map with pins for recorded radio checks,” “Map with the Good, Medium, Weak, and No contact buttons,” “Offline maps list with a downloaded region,” “Project picker showing separate field surveys,” and “PNG export preview with recorded check points.”

Capture English, Hebrew, and Arabic from the same build and sample data. Verify the RTL layout and text clipping. Use an isolated emulator or spare device with a clean profile. Import a synthetic SignalMap CSV created from the app's schema or log sample checks from emulator locations. Use generic project names such as Field Demo. Keep realistic spacing between pins. Remove personal locations, account notices, identifiers, and release/debug overlays from captures. Preserve map attribution in every asset showing OpenStreetMap. Check the final images in the Console preview at thumbnail size. [OpenStreetMap attribution guidelines](https://osmfoundation.org/wiki/Licence/Attribution_Guidelines)

## 4. App content and policy

| Console task | SignalMap working answer and evidence |
| --- | --- |
| Ads | **No**, subject to confirmation against the final artifact and runtime dependencies. |
| App access | **All functionality is available without special access.** There is no sign-in in the reviewed app. GPS can use a device or emulator location and map downloads need internet. Use the reviewer steps below if Console offers an instructions field. |
| Content rating | Complete the IARC questionnaire using the final app. Use the general utility category as applicable. Check that local CSV/PNG export uses Android sharing and there is no in-app messaging, public posting, or chat. Use the rating issued by IARC. |
| Target audience | Proposed first release targets adults who perform radio checks. Select age groups that reflect the intended audience. Review Families requirements if including children. |
| Updates | A copy installed by Google Play never asks GitHub for updates and shows no download link. The app looks at which store installed it (`update/Updates.kt`). |
| Data safety | Local survey entries, saved locations and optional RSSI appear to stay on-device under default use. Audit the signed release, merged manifest, SDK behavior and download requests before making a No collection or sharing submission. Check GitHub/CDN request metadata and applicable data types, any SDK traffic, and the user-initiated export/share exception. An expected user-initiated transfer may qualify for a sharing exception. Review collection separately. |
| Account deletion | Mark account creation as unavailable if the final build still has no accounts. Explain how to delete local checks or clear app storage in the privacy policy. |
| Background location | No background-location permission appears in the source manifest. Confirm the merged release manifest and that location updates stop when the UI goes into the background. |
| Precise foreground location | Complete the `ACCESS_FINE_LOCATION` declaration when shown. Demonstrate pin accuracy and optional foreground map following. Explain why coarse fixes cannot distinguish nearby check locations. Explain the continuous foreground use separately from one-time check tagging. Google lists January 27, 2027 for compliance and an Android Location Button requirement for one-time use at API 37+. |
| Foreground services | Declare `dataSync` for user-started offline map downloads. Select the matching download use case in Console, provide the explanation below, and attach a video URL Google reviewers can open. |
| Other declarations | Complete each Dashboard item that appears for the account and markets. SignalMap is a utility, with no news publication, health features, financial features, or government service identified in the reviewed repository. Confirm answers against the shipped build. Fill in EEA trader status or other market-specific requirements if applicable. |

[App content tasks](https://support.google.com/googleplay/android-developer/answer/9859455) · [Data safety definitions](https://support.google.com/googleplay/android-developer/answer/10787469) · [User data policy](https://support.google.com/googleplay/android-developer/answer/10144311) · [Precise location policy](https://support.google.com/googleplay/android-developer/answer/17033915) · [Foreground service declaration](https://support.google.com/googleplay/android-developer/answer/13392821)

### Foreground service declaration draft

The user opens Offline maps, chooses a supported region, and starts a download. The data sync foreground service continues that transfer if the user leaves the screen and exposes download progress through Android's foreground-service UI. It stops when the download succeeds, fails, or is stopped. Interrupting the transfer before completion leaves the selected region unavailable for offline use until it downloads successfully.

**Video to record** — From a fresh install, start a supported region download on a throttled network. Show in-app progress, background the app and show the service status or notification actually available on that device, then return and show completion. Turn off connectivity and display the installed map. Show the user-facing stop mechanism available on the test device if applicable. Use an accessible reviewer link. Check the flow after targeting API 36, including failure, retry and stopping.

### Reviewer instructions draft

Open SignalMap and tap a result, such as **Good**, to save a check. To see a GPS pin, enable precise location while using the app and try where the phone can obtain an accurate fix. You can also save without location. Open **Offline maps**, select a listed region, and start the download while online. After installation, zoom into the region and turn off connectivity to verify the map remains available. In **More → Export**, open **Map image** to preview the saved points or **Spreadsheet** to create a test file.

### Privacy policy hosting

The [HTML privacy policy](privacy.html) is hosted on GitHub Pages from the root of the dedicated [publishing branch](https://github.com/sudo-py-dev/SignalMap/tree/gh-pages). Keep both copies in sync when updating the policy. The [published page](https://sudo-py-dev.github.io/SignalMap/privacy.html) was verified over HTTPS without a GitHub login. Use that URL in Play Console.

## 5. Console upload and release sequence

1. **Finish developer setup.** Check account verification, identity and contact details, package availability, and any device verification prompted for a new personal account. Keep the public support address separate from private contact details where possible. Choose the proposed markets and pricing before creating the app.
2. **Build the Play candidate.** Keep package `dev.sudopy.signalmap`. The source declares version name `0.2.1` and version code `6`. Check Play Console and use a code greater than every previously uploaded code. Generate a signed release Android App Bundle using Android Studio's **Build → Generate Signed Bundle / APK**. For a local Gradle build, run `./gradlew :app:bundleRelease`, then sign `app/build/outputs/bundle/release/app-release.aab` using the command below. Store credentials outside the repo. Record the source commit, version, upload certificate fingerprint and artifact checksum. Keep the R8 mapping for the exact release.
3. **Check the bundle.** Verify the upload signature, package ID, version, target SDK, merged manifest, 64-bit ABIs, and native-library alignment for MapLibre and any other native dependency. Use bundletool and the Android 16 KB guide. Install and exercise the map on a 16 KB device or emulator. Check App Bundle Explorer and Play's warnings after upload.
4. **Create the listing and App content entries.** Enter the copy and translations, upload the icon, feature graphic and genuine screenshots, set the category and support email, and complete the privacy, Data safety, declarations and rating tasks. Verify the production countries, supported devices and listings in preview.
5. **Start with internal testing.** Install the Play-delivered build on a clean device. Verify first launch with precise, approximate and denied location, and that no-fix checks save without pins. Verify project separation, CSV round-trip, PNG sharing, map download completion and offline relaunch, map attribution, interrupted download recovery, background location stopping, permission revocation, and Hebrew and Arabic RTL. Exercise the oldest supported Android version and Android 16. Check the Play pre-launch report when available.
6. **Run closed testing if required.** For personal developer accounts created after November 13, 2023, keep at least 12 testers opted in continuously for 14 days, then apply for production access. Give testers the steps in item 5. Keep actual feedback and resolved issues for the application. Allow time after the test for production-access and release reviews.
7. **Submit the tested bundle to Production.** Promote the tested artifact, enter localized release notes, resolve Console warnings and send for review. Plan the timing of the first rollout accordingly. Play's staged rollout is for updates. Managed publishing is unavailable for the first publication.
8. **Check after launch.** Open the live listing from the intended market, verify languages, images, support and privacy links, then install the public build and test logging, downloads and exports. Watch Android vitals, reviews and map-download failures. For a bad update, halt the staged rollout when available and prepare a higher-version-code fix. Keep the previous signed artifact and mapping as references.

[Create and set up your app](https://support.google.com/googleplay/android-developer/answer/9859152) · [Prepare and roll out a release](https://support.google.com/googleplay/android-developer/answer/9859348) · [Personal-account testing](https://support.google.com/googleplay/android-developer/answer/14151465) · [Managed publishing](https://support.google.com/googleplay/android-developer/answer/9859654) · [Staged rollouts](https://support.google.com/googleplay/android-developer/answer/6346149)

### Sign the local bundle

Substitute your upload keystore path and alias. Enter the password when prompted. Verify the signed file and compare its SHA-256 certificate fingerprint to the upload certificate in Play Console if one is already registered.

```sh
jarsigner -keystore /path/to/play-upload-keystore.jks \
  -signedjar app/build/outputs/bundle/release/SignalMap-play.aab \
  app/build/outputs/bundle/release/app-release.aab upload
jarsigner -verify app/build/outputs/bundle/release/SignalMap-play.aab
keytool -printcert -jarfile app/build/outputs/bundle/release/SignalMap-play.aab
```

## Verification status

Verify Play Console account status, signing history, runtime data flows and map download reachability before submitting. The reviewer video and signed bundle are separate release deliverables.
