# CGPA Planner for UIU Students

An independent, offline Android planning application in Kotlin, Jetpack Compose and Material 3.

**Version:** 1.0.0 (version code 1)  
**Application ID:** `com.ahmedimrankabir.cgpaplanner`  
**Android:** API 23+; compile/target SDK 36  
**Developer:** Ahmed Imran Kabir, Assistant Professor, United International University.

This is a source project with a pinned toolchain and tests. Android CI builds the debug APK, runs the unit tests and lint, and checks that the app has no Internet permission. The app has also been tested automatically on Android 6 and Android 16 emulators. Complete the manual checklist and build a signed version before you distribute a release.

## Screens

| Screen | Function |
|---|---|
| Home | Quick start (current CGPA and completed credits), backup reminder, CGPA, latest trimester GPA, GPA/earned/remaining credits, target, line chart |
| Records | Add/edit/delete and reorder trimesters; add/edit/delete course attempts, "Save + next" for fast entry, courses in progress and withdrawn |
| Plan → Target | Required average for planned new credits, target feasibility, retakes that help most |
| Plan → What-if | Temporary future trimester with new grades or retakes |
| Plan → Suggestions | Prerequisite-aware ranking within a chosen credit load |
| Courses | Import and manually edit curriculum, view eligibility |
| Profile | Student details, target, retake policy, credit limit |
| Profile → Data / About | JSON backup/restore, PDF/CSV export, grade scale, developer/disclaimer |

## Data model and academic calculation

See [data model and rules](docs/DATA_MODEL.md) for the complete field definitions, calculations, ranking and assumptions.

- Completed grades are counted using the supplied UIU scale, without intermediate rounding.
- F counts in attempted GPA credits as 0.00 points and earns no credits.
- I, In progress and W are excluded from the GPA denominator and numerator. When a final grade arrives, edit the original attempt.
- Quick start stores one total for everything before the first recorded trimester. A course retaken from that period can be marked with its old grade, so it replaces the old grade instead of being counted twice.
- CGPA and earned credits count one completed attempt for every normalized course code. The chosen policy is best or latest completed grade. Trimester GPA always reflects every completed attempt in that trimester.
- The course list is empty by default. No official UIU course codes, prerequisites or program requirements have been invented.
- All personal academic data lives under Android app-private storage in `planner.json`. Android's `AtomicFile` is used to commit edits; JSON is validated before each write and after a restore. No database or login.
- App includes no INTERNET permission, analytics, remote SDK, ads or server.

## Build the project

1. Extract this ZIP. Open the directory containing `settings.gradle.kts` in Android Studio, or upload that directory's **contents** to your GitHub repository root. Include the hidden `.github` folder.
2. Use **JDK 17**, Android SDK Platform 36, Build Tools 35.0.0 and Gradle 8.13. Android Gradle Plugin is 8.11.1; Kotlin is 2.0.21.
3. If Gradle 8.13 is installed locally, run:

   ```sh
   gradle wrapper --gradle-version 8.13 --distribution-type bin
   ./gradlew testDebugUnitTest lintDebug assembleDebug
   ```

   Windows: use `gradlew.bat` after generating the wrapper. If you choose not to generate the wrapper, run `gradle testDebugUnitTest lintDebug assembleDebug`. The wrapper JAR is not supplied because the Gradle distribution could not be downloaded in this environment. Android Studio can also be configured to use an installed Gradle 8.13 distribution (Settings → Build, Execution, Deployment → Gradle).

4. Install `app/build/outputs/apk/debug/app-debug.apk` on a test Android device or emulator and follow [TEST_CHECKLIST.md](docs/TEST_CHECKLIST.md).

Gradle/Android dependencies must be downloaded during first build. The installed Android app works offline and does not have the INTERNET permission.

## Build using GitHub Actions (no local Gradle needed)

You control your own repository and publication. This project has no workflow that pushes commits or creates a GitHub release.

1. Upload every extracted project file to your repository, including `.github/workflows/android-build.yml` and `.github/workflows/signed-release.yml`.
2. Open the repository's **Actions** tab. Enable Actions if prompted.
3. Run **Android CI**. It runs unit tests, lint, a debug build, verifies that the APK has no INTERNET permission, and creates the **cgpa-planner-debug** and **verification-reports** artifacts.
4. Download the debug artifact and test it before signing or publishing.
5. Use [BUILD_AND_RELEASE.md](docs/BUILD_AND_RELEASE.md) to configure signing, create a signed APK and AAB, and manually publish GitHub release assets. For Play Console, use the signed AAB, not the debug APK.

## Curriculum CSV

See `examples/curriculum-template.csv` (header only). Fill rows using actual curriculum information obtained from UIU. The separate `synthetic-example.csv` is a fictional **test fixture only**; it is never imported automatically.

Required columns: `code,title,credits,prerequisites,core/elective,recommended trimester`. Prerequisites use semicolons between course codes; leave blank if none. Use `core` or `elective`. Recommended trimester can be blank. Words such as `None` or `N/A` in the prerequisites column mean no prerequisite, and extra empty columns are ignored. The importer handles quoted fields and rejects malformed rows, duplicate course codes and circular prerequisites. Import replaces only the curriculum after validation; it does not replace academic records.

## Release documentation

- [Build & signing instructions](docs/BUILD_AND_RELEASE.md)
- [Release notes](docs/RELEASE_NOTES.md)
- [Privacy policy](docs/PRIVACY_POLICY.md)
- [Test checklist](docs/TEST_CHECKLIST.md)
- [Data model](docs/DATA_MODEL.md)

## Disclaimer

This is an unofficial planning tool. Results and suggestions are estimates based on data you enter. Official grades, CGPA and course requirements are those issued by United International University. Consult your academic advisor before registration.

No university logo is used. No license is assigned to this source by default; the repository owner may choose a license before public distribution.
