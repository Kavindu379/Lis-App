# Life Care LIS — Android App

An Android companion to the Life Care Laboratory Information System. Patients can manage laboratory visits, view available results, and update their profile from their phone. This repository contains the **Android app**; the web application and backend are maintained separately.

> **Project status:** In development. The app builds, but connected workflows and device-specific behavior still need end-to-end testing with test accounts before production use.

## Patient features

- **Account access:** registration, sign-in, sign-out, and two-factor authentication screens for the backend's current API.
- **Appointments:** view visits, book a test appointment, and request cancellation.
- **Health overview:** see scheduled and completed visits, ordered tests, and invoices marked pending.
- **Check-in pass:** show appointment details at reception and optionally reveal the server-provided receipt QR code. Reception still performs check-in.
- **Results:** view available reports for completed visits.
- **Profile:** view and edit patient details and change a password.
- **Offline appointments:** after a successful online sign-in and appointment refresh, open an encrypted saved copy using the same email and password if the server cannot be reached. The saved copy shows when it was last updated.
- **Appointment reminders:** opt in to a local reminder approximately 24 hours before an eligible scheduled visit.
- **Result alerts:** opt in to checks for newly completed visits while signed in and the app is open. This is not a background push-notification service.

The app also includes early, limited staff workspaces for receptionists, technicians, and administrators. They do not yet provide full feature parity with the web application.

## Built with

| Component | Technology |
| --- | --- |
| Language and UI | Kotlin, Jetpack Compose, Material 3 |
| Minimum Android version | Android 8.0 (API 26) |
| Compile / target SDK | API 37 |
| Networking | OkHttp |
| Local reminders | Android WorkManager |
| Build | Gradle wrapper (9.5.0), Kotlin DSL |

## Getting started

### Requirements

- Android Studio with support for the Android Gradle plugin and SDK versions in this project.
- Android SDK Platform 37, plus the SDK components requested by Android Studio during sync.
- An Android device or emulator running API 26 or newer.
- A network connection for Gradle dependency downloads and connected app features.

The Gradle daemon is configured to use **JDK 25** in `gradle/gradle-daemon-jvm.properties`. Gradle may download the configured toolchain when needed. Android Studio also needs a working Gradle JVM to start the build.

### Run in Android Studio

1. Clone the repository:

   ```bash
   git clone https://github.com/Kavindu379/Lis-App.git
   ```

2. Open the `Lis-App` directory in Android Studio and allow Gradle to sync.
3. Install any missing SDK or toolchain components when prompted.
4. Select an Android emulator or a connected phone with USB debugging enabled.
5. Select the `app` run configuration and click **Run**.

Use a test account and test records when validating connected workflows.

### Build and test from the command line

From the project root:

```bash
# macOS / Linux
./gradlew assembleDebug testDebugUnitTest

# Windows PowerShell
.\gradlew.bat assembleDebug testDebugUnitTest
```

The debug APK is written to `app/build/outputs/apk/debug/`. Instrumented Android tests require a connected device or emulator and can be run with `connectedDebugAndroidTest`.

## Backend configuration

The Android app talks to a separate HTTPS backend. `gradle.properties` currently supplies the hosted API root via `LIS_API_BASE_URL`. To use another environment, override that Gradle property; the value must include the `/api` path:

```bash
# macOS / Linux
./gradlew assembleDebug -PLIS_API_BASE_URL=https://example.com/api

# Windows PowerShell
.\gradlew.bat assembleDebug -PLIS_API_BASE_URL=https://example.com/api
```

The URL is compiled into the app, so rebuild and reinstall after changing it. It is not a secret. Do not put database credentials, JWT signing secrets, production account credentials, or signing keys in the app or this repository. Android SDK paths belong in the ignored `local.properties` file.

## Offline access and notifications

The app keeps the active bearer token in memory. Offline copies are stored separately for accounts on the device, excluded from backup, and encrypted with a key derived from the account password. If the login request cannot reach the server, the app attempts to unlock the corresponding saved appointment copy. An explicit server rejection does not trigger offline access.

Offline access currently uses **only the password**, even for an account with two-factor authentication. It cannot verify a remotely changed password or account status while disconnected. Saved information can also be out of date; booking, cancellation, profile changes, and result retrieval require the server. Review this design before using real patient data.

Appointment reminders require notification permission where applicable. WorkManager delivery is approximate, and changes made elsewhere are reflected after the app refreshes. Signing out cancels local appointment reminders. Result alerts currently check while the app is open and must be turned on again after signing in; server-backed push notifications are not implemented.

## Backend and security checks

- A backend version inspected during development returned appointment results without an apparent patient-ownership check. Verify that the deployed backend enforces authorization for each report and invoice before using real patient data.
- A backend version inspected during development accepted a user ID and one-time code for two-factor verification without an apparent proof of the preceding password step. Confirm that the deployed flow binds verification to a short-lived login challenge and update the app if its API contract changes.
- The inspected profile endpoint does not clear existing values when an empty value is submitted. The app warns when an existing field is cleared.
- If an appointment submission cannot be confirmed, refresh and check the appointment list before retrying.

These observations are based on source inspected during development; they are not a current security audit of the hosted service.

## Project layout

```text
app/src/main/java/com/lifecare/lis/  Compose screens, API client, offline access, reminders
app/src/main/res/                    Android resources and branding
app/src/test/                        Local unit tests
app/src/androidTest/                 Android instrumented tests
gradle/                              Version catalog and wrapper configuration
```
