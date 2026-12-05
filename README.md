# PurePhone 🛡️📱

**PurePhone** is a modern Android call screening and spam blocking application built with Kotlin, Jetpack Compose, and Material 3 design principles. It leverages Android system services to silently intercept and block unwanted calls while keeping your line clean and safe.

---

## ✨ Features

- **🛡️ Real-time Call Screening**: Uses Android's native `CallScreeningService` API to evaluate incoming calls and automatically reject spam callers.
- **⚡ Quick Settings Tile**: Easily toggle call protection on/off directly from your Android Quick Settings panel via `PurePhoneTileService`.
- **📋 Whitelist Management**: Manage trusted numbers with intuitive options to add, view, and remove contacts from your whitelist.
- **📜 Blocked Call History**: View detailed logs of blocked calls with instant options to remove entries or trust numbers by adding them to your Whitelist.
- **☁️ Firebase Sync & Auth**: Optional Google Sign-In and Cloud Firestore integration to securely sync your trusted contacts across devices.
- **🔒 Encrypted Data & Local DataStore**: Robust local persistence with Android Jetpack DataStore Preferences and custom encryption utilities.
- **🎨 Modern Material 3 UI**: Clean, responsive, light/dark theme aware user interface built entirely with Jetpack Compose.

---

## 🏗️ Architecture & Tech Stack

- **Language**: Kotlin
- **UI Framework**: Jetpack Compose, Material 3, Compose Navigation
- **Architecture**: MVVM with Kotlin Coroutines & `StateFlow`
- **System Services**:
  - `CallScreeningService` (`PureCallScreeningService`) for native incoming call interception.
  - `TileService` (`PurePhoneTileService`) for Quick Settings tile control.
  - `RoleManager` (Android Q+) for default Call Screening role handling.
- **Backend & Cloud**:
  - Firebase Authentication (Google Sign-In)
  - Cloud Firestore for remote contact synchronization
- **Persistence**: Jetpack DataStore Preferences & Gson serialization

---

## 🛠️ Project Setup & Configuration

Follow these steps to configure and build **PurePhone** locally:

### 1. Prerequisites
- Android Studio (Ladybug or newer recommended)
- JDK 11 or higher
- Android SDK level 37 (Min SDK 26)

### 2. Clone the Repository
```bash
git clone https://github.com/your-username/PurePhone.git
cd PurePhone
```

### 3. Local Properties & Secrets Setup
Copy `local.properties.example` to `local.properties`:

```bash
cp local.properties.example local.properties
```

Open `local.properties` and configure your credentials:
```properties
# Your Android SDK location (automatically set by Android Studio)
sdk.dir=/path/to/android/sdk

# Google OAuth Web Client ID (from Firebase / Google Cloud Console)
GOOGLE_WEB_CLIENT_ID=your_actual_google_web_client_id_here
```

### 4. Firebase Setup (Optional for Cloud Sync)
1. Register an Android App in your [Firebase Console](https://console.firebase.google.com/) with package name `com.lexnicholls.purephone`.
2. Download `google-services.json` and place it inside the `app/` directory (`app/google-services.json`).
3. Enable **Google Sign-In** under *Firebase Authentication* and **Cloud Firestore** under *Firestore Database*.

### 5. Build & Run
Open the project in Android Studio, sync Gradle, and run it on an Android device running Android 8.0 (API 26) or higher. Make sure to grant the required **Call Screening** role when prompted on launch.

---

## 🗺️ Roadmap & Future Improvements

- [ ] **Room Database Migration**: Replace DataStore JSON string serialization with Room Database for faster querying, indexing, and scalable pagination of blocked call logs.
- [ ] **E.164 Phone Number Normalization**: Integrate Google's `libphonenumber` library to normalize incoming phone numbers into standard E.164 format, eliminating number matching edge-cases across different country formats.
- [ ] **Temporary Protection Pause Timer**: Allow users to pause call screening for a preset duration (e.g., 15 minutes, 1 hour, or until tomorrow) with automatic re-activation.
- [ ] **Caller ID & Community Spam Database**: Cloud-based community spam database lookup for automatic labeling and blocking of reported telemarketers.

---

## 📄 License

This project is licensed under the [MIT License](LICENSE).
