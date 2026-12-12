# CodeOrdbit Commander

Manage Vercel, Supabase and GitHub from one Android app: connect accounts with tokens, redeploy, run SQL, browse repos and Actions, and push one environment variable to several services.

## Build

GitHub: open **Actions > Build APK > Run workflow**. The debug APK is attached to the run as an artifact.

Local: `gradle assembleDebug` (Gradle 8.9, JDK 17, Android SDK 34).

## Status

First version, not yet tested on a device. Tokens are stored with `EncryptedSharedPreferences` (AES-256).

Next: GitHub Secrets sync (needs libsodium sealed boxes), Room cache, Vercel env editing and domains.
