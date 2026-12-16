# XEQM Panel for Android

A phone app that shows the status of your XEQM Node Panel servers: each server's 12 nodes, their allowed downtime, master, alerts and estimated rewards. It checks your servers in the background and sends a notification when a node goes down or stops, or a server can't be reached.

<p align="center">
  <img src="docs/screenshots/server-list.png" alt="Server list: one server OK, one with 2 problems, one unreachable" width="280">
  &nbsp;&nbsp;
  <img src="docs/screenshots/server-detail.png" alt="One server: alerts, the 12 node tiles, master and rewards" width="280">
</p>
<p align="center"><sub>Screenshots use sample data.</sub></p>

The app can only **read**. It can't start or stop nodes, change settings, or see any keys.

## Pair a server

1. In the panel, open **Server > App access**, type a name for the phone (like *My phone*) and click **Make key**.
2. Scan the QR code with the phone's camera app. It opens the XEQM Panel app, which asks you to confirm.
   No camera? Click **Copy pairing link** in the panel, then in the app tap **Add server** and paste it.
3. Repeat for each server. All your servers show on the app's first screen.

The QR code is shown only once. To pair again, make a new key. To stop a phone from reading a server, click **Revoke** next to its key in Server > App access.

## How it stays safe

- **Read-only keys.** An app key works on one endpoint only, `GET /api/app/summary`. It can't reach any other part of the panel.
- **Only a hash is kept on the server**, in `app-keys.json` (mode 600). The key itself is shown once, in the QR code.
- **On the phone, keys are encrypted** with a key held in the Android Keystore. The app is excluded from cloud backups.
- **Guessing is blocked.** A wrong key counts toward the panel's login lockout (3 tries, then a 1-minute wait) and goes to the auth log, which fail2ban watches.
- **HTTPS only.** A new panel uses a self-signed certificate. The QR code carries that certificate's SHA-256 fingerprint, and the app trusts exactly that certificate and nothing else. A Let's Encrypt certificate (Server > SSL certificate) is trusted the normal way. Certificate checks are never turned off.
- **No keys in the data.** The summary has no public or private keys, no wallet address and no settings.

If the panel's self-signed certificate is ever replaced, the app says the certificate doesn't match. Make a new key and pair again.

## What the app shows

| Colour | Meaning |
|---|---|
| Green | Running, synced and active on the network |
| Amber | Syncing, not registered yet, awaiting stake, or less than 24 hours (1,440 blocks) of allowed downtime left |
| Red | Stopped while it has keys, or down (decommissioned) on the network |
| Grey | Free slot |

The number on a node is its allowed downtime in blocks. A block is 1 minute, so 2,880 blocks is the full 48 hours.

## Build

You need JDK 17 and the Android SDK (platform 36).

```
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # unit tests
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

A release build (`./gradlew assembleRelease`) needs your own signing key. Keep it out of git: `*.jks`, `*.keystore` and `keystore.properties` are already gitignored.

## Panel API

`GET /api/app/summary` with the header `Authorization: Bearer <app key>`.

- **200:** the summary as JSON. `api` is the format version, currently 1.
- **401:** wrong or revoked key.
- **429:** too many wrong tries; wait a minute.

The panel caches the summary for 10 seconds and the network data for 1 minute. 
