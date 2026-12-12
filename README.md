# FundSpot

Personal finance planner: how much to invest each month, where to put it, the government schemes you can use, and a Portfolio tab to track what you own (saved on the phone only). Covers India, the six Gulf countries, and the US, Canada, UK, Germany, Australia, Singapore, Ireland and New Zealand.

## How updates reach the phone

```
docs/index.html  ──►  GitHub Pages  ──►  Android app (WebView)
     ▲                https://nalanbabu3-crypto.github.io/fundspot/
     │
evening update task (every day, ~6 pm IST) and edits made in Claude
```

The Android app is a thin shell. It loads the live page every time it opens, so any change committed to `docs/index.html` shows up in installed apps without a new APK. Pull down to refresh. With no internet it shows the last cached copy, or the copy bundled in `android/app/src/main/assets/`.

You need a new APK only when the Kotlin code, icon or app name changes. Pushing to `android/` builds one automatically (Actions tab, and Releases).

## Folders

- `docs/index.html`: the whole app (one file). GitHub Pages serves this folder.
- `android/`: Android Studio project (Kotlin, minSdk 24).
- `.github/workflows/android.yml`: builds the APK on every push to `android/`.

## One-time setup

1. Settings > Pages > Source: Deploy from a branch > `main` / `/docs` > Save.
2. Open `android/` in Android Studio, let Gradle sync, then Run on a phone or emulator.
