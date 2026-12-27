# Recapp

Recapp is an Android app for voice notes. Record a thought or a meeting and get a transcript, a title and a summary, all produced on the phone by Gemma 4. Your recordings are not sent anywhere; the network is only used to download the models.

- Transcribe at night while charging, while charging, or right after recording
- Search your notes, including by meaning
- Import audio shared from other apps
- Start recording from a Quick Settings tile

<a href="https://play.google.com/store/apps/details?id=cz.recapp"><b>Get Recapp on Google Play</b></a>

## Screenshots

<p>
  <img src="docs/screenshots/record-light.png" alt="Record screen, light theme" width="200">
  <img src="docs/screenshots/notes-light.png" alt="Notes screen, light theme" width="200">
  <img src="docs/screenshots/record-dark.png" alt="Record screen, dark theme" width="200">
  <img src="docs/screenshots/notes-dark.png" alt="Notes screen, dark theme" width="200">
</p>

## Building a release

You need JDK 25 and the Android SDK with platform 37 (set `sdk.dir` in `local.properties` or the `ANDROID_HOME` variable). The app runs on Android 8.1 (API 27) or newer.

### Signing

Copy `keystore.properties.example` to `keystore.properties` and fill in your keystore and passwords, or set the `RECAPP_STORE_FILE`, `RECAPP_STORE_PASSWORD`, `RECAPP_KEY_ALIAS` and `RECAPP_KEY_PASSWORD` environment variables. Without them the release build is left unsigned.

If you don't have a keystore yet, create one:

```sh
keytool -genkeypair -keystore recapp.jks -alias recapp -keyalg RSA -keysize 4096 -validity 10000
```

### APK

```sh
./gradlew :app:assembleRelease
```

The APK is written to `app/build/outputs/apk/release/`. It contains no models; the app downloads them after installation.

### App bundle for Google Play

```sh
./gradlew :app:bundleRelease
```

The bundle is written to `app/build/outputs/bundle/release/app-release.aab`. It ships the models as asset packs; the model files are not in the repository, so they need to be in the `model_*/src/main/assets/` folders before building.

## License

[GNU GPL v3](LICENSE)
