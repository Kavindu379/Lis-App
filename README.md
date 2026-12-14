# 🩺 Life Care LIS — Patient Android App

![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-UI-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Material 3](https://img.shields.io/badge/Material-3-6750A4?style=for-the-badge&logo=materialdesign&logoColor=white)

A patient-focused **Android companion** to the Life Care Laboratory Information System. Patients can manage laboratory visits, view results, access saved appointment details offline, and keep track of their care from their phone. The web application and backend are maintained separately.

> **Project status:** In development. The app builds, but connected workflows and device-specific behavior still need end-to-end testing with test accounts before production use.

---

## 🌟 Key Features

- **Account access:** registration, sign-in, sign-out, and two-factor authentication screens for the backend's current API.
- **Appointments:** view visits, book a test appointment, and request cancellation.
- **Health overview:** see scheduled and completed visits, ordered tests, and invoices marked pending.
- **Check-in pass:** show appointment details at reception and optionally reveal the server-provided receipt QR code. Reception still performs check-in.
- **Laboratory contact:** open directions to the laboratory or choose a phone number to open in the dialer.
- **Results:** view available reports for completed visits and save or share the official PDF when the server provides it.
- **Profile:** view and edit patient details and change a password.
- **Offline appointments:** after a successful online sign-in and appointment refresh, open an encrypted saved copy using the same email and password and confirm the phone screen lock if the server cannot be reached. The saved copy shows when it was last updated and can be removed from the offline screen.
- **Appointment reminders:** opt in to a local reminder approximately 24 hours before an eligible scheduled visit.
- **Result alerts:** opt in to checks for newly completed visits while signed in and the app is open. This is not a background push-notification service.
- **Patient interface:** a mobile-friendly health overview, compact appointment cards, and patient-only navigation.

The Android app is for patient accounts. Staff use the separate web application.

---

## 🛠️ Built With

| Component | Technology |
| --- | --- |
| Language and UI | Kotlin, Jetpack Compose, Material 3 |
| Minimum Android version | Android 8.0 (API 26) |
| Compile / target SDK | API 37 |
| Networking | OkHttp |
| Local reminders | Android WorkManager |
| Build | Gradle wrapper (9.5.0), Kotlin DSL |

---

## 🚀 Getting Started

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

---

## 🔗 Backend Configuration

The Android app talks to a separate HTTPS backend. `gradle.properties` currently supplies the hosted API root via `LIS_API_BASE_URL`. To use another environment, override that Gradle property; the value must include the `/api` path:

```bash
# macOS / Linux
./gradlew assembleDebug -PLIS_API_BASE_URL=https://example.com/api

# Windows PowerShell
.\gradlew.bat assembleDebug -PLIS_API_BASE_URL=https://example.com/api
```

The URL is compiled into the app, so rebuild and reinstall after changing it. It is not a secret. Do not put database credentials, JWT signing secrets, production account credentials, or signing keys in the app or this repository. Android SDK paths belong in the ignored `local.properties` file.

---

## 📱 Offline Access and Notifications

The app keeps the active bearer token in memory. Offline copies are stored separately for accounts on the device, excluded from backup, and encrypted with a key derived from the account password. If the login request cannot reach the server, the app asks for the phone screen lock before attempting to unlock the corresponding saved appointment copy. A screen lock must be configured. An explicit server rejection does not trigger offline access.

Offline access requires the phone screen lock as well as the account password, but it does not perform the server's two-factor verification. The screen-lock check gates access in the app; the saved copy itself is encrypted with the password, rather than with a screen-lock-bound encryption key. Offline access cannot verify a remotely changed password or account status while disconnected. Saved information can also be out of date; booking, cancellation, profile changes, and result retrieval require the server. Review this design before using real patient data.

Appointment reminders require notification permission where applicable. WorkManager delivery is approximate, and changes made elsewhere are reflected after the app refreshes. Signing out cancels local appointment reminders. Result alerts currently check while the app is open and must be turned on again after signing in; server-backed push notifications are not implemented.

---

## 📂 Project Layout

```text
app/src/main/java/com/lifecare/lis/  Compose screens, API client, offline access, reminders
app/src/main/res/                    Android resources and branding
app/src/test/                        Local unit tests
app/src/androidTest/                 Android instrumented tests
gradle/                              Version catalog and wrapper configuration
```
