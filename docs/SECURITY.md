# Security Policy

## Supported Versions

| Version | Supported |
| --- | --- |
| v1.0.0 (Android) | ✅ Latest release only |

## Privacy & Permissions

- No accounts, no ads, no analytics or tracking — FragWeather contains no telemetry SDKs.
- Your wardrobe and weather cache stay 100% on your phone; backups are disabled (`allowBackup="false"`), so app data never leaves the device via backup.
- Location coordinates are sent only over HTTPS to Open-Meteo (`api.open-meteo.com`) when you refresh weather — nowhere else.

## Verify the APK

Download `FragWeather-v1.0.0.apk` only from the [Releases page](https://github.com/codeblocker28/fragweather/releases/latest) and verify SHA-256 `a47a4ad15772a7af547b6d35dab8962dced7c6333fb4ad66971741ba3d50c7e0` with `sha256sum` (Linux/macOS) or `Get-FileHash -Algorithm SHA256` (PowerShell) before installing.

## Reporting an Issue

Open a [GitHub Issue](https://github.com/codeblocker28/fragweather/issues) or contact [@codeblocker28](https://github.com/codeblocker28) — please keep personal data and signing details out of public reports.
