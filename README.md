# User apps

Android app that lists the apps installed on the phone and serves that list, plus the installed APKs, over HTTPS. The certificate is created on the phone. A browser on the same network signs in with the pin shown on the screen. curl, wget, and rclone use the day cookie from the same screen.

Requires Android 14 or newer.

The code was generated in Cursor with Grok 4.7.

## Build

The Android SDK must be available (`local.properties` with `sdk.dir`, or `ANDROID_HOME`).

```bash
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

## On the phone

Open **User apps**. The server starts on its own. The screen shows a pin and a status icon.

- Tap the pin. The dialog is the browser link for this phone. Accept the certificate warning only if you trust this phone on this network.
- **Save** writes `user-apps-YYYYMMDD-HHMMSS.csv` into the backup folder.
- The backup menu lists those files. Each row shows the icon, name, version, and one of `uninstalled`, `outdated`, or `installed`. Checkboxes filter those three states. The store button opens F-Droid, Play, or Aurora. **Aurora only** sends Play rows to Aurora Store.
- The overflow menu copies or shares the shell commands, opens settings, rebuilds the icon cache, and starts or stops the server.

**Settings**, **Backup folder** comes first. **Default** uses `Android/media/local.userapps`, which needs no storage permission. **Custom** opens the system folder picker. A custom folder is used only when that tree is a real writable directory. The same screen sets the port (8443 unless you change it) and, after a confirmation, resets the day-cookie salt or the TLS certificate. A new certificate means clients have to trust it again.

Icons on `/apks/` come from `meta.bin` after **Build cache**.

## Browser

Open the link from the pin dialog, `https://PHONE_IP:8443/?pin=PIN`. A matching pin sets an `auth` cookie for that host. The pin on the screen changes on every `?pin=` request, including a wrong one. The cookie then opens `/apks/` and `/user-apps.csv` until local midnight.

## Download

Copy the commands from the overflow menu, or fill in the address and cookie yourself:

```bash
export IP='PHONE_IP'
export COOKIE='COOKIE'

curl -k \
  -H "Cookie: auth=$COOKIE" \
  -o user-apps.csv \
  "https://$IP:8443/user-apps.csv"

wget --mirror --no-parent --no-check-certificate \
  --header "Cookie: auth=$COOKIE" \
  "https://$IP:8443/apks/"

rclone copy :http: apks \
  --http-url "https://$IP:8443/apks/" \
  --no-check-certificate \
  --http-headers "Cookie,auth=$COOKIE" \
  --multi-thread-streams 0
```

`curl` downloads the CSV. `wget --mirror` downloads each user app's base APK and its splits. `rclone copy` reads `/apks/` as a link list. `--multi-thread-streams 0` keeps each download to one GET. The server ignores `Range`, so a chunked GET would save a whole APK where rclone asked for a piece.

Each APK has a sibling `name.apk.sha256` in `sha256sum` form (`hash  name`). Its `Last-Modified` is the APK time, so a repeat download skips the hash when that time is unchanged. From the download directory:

```bash
find . -name '*.sha256' -not -execdir sha256sum --status -c {} \; -print
```

`find` prints each `.sha256` whose APK does not match. An empty run means every file matched.

A missing or wrong cookie gets `401`. Copy the commands again after midnight, or after **Reset salt**. The cookie is a hash of a salt stored on the phone and today's date.

`-k` and `--no-check-certificate` skip the normal certificate check. The certificate is self-signed and its name is `user-apps`, not the phone's IP.

Over USB, forward the port and use localhost:

```bash
adb reverse tcp:8443 tcp:8443
export IP='127.0.0.1'
```

## CSV columns

`name`, `package`, `version`, `version code`, `source`, `page`, `apk`

F-Droid rows include a page URL and a direct store APK URL in `apk`. Google Play and Aurora Store rows include the Play page only. Play does not publish a stable direct APK link, so `apk` is empty. The phone still serves the installed files under `/apks/`. An app with no installer is `unknown`. File sizes are on `/apks/`, not in the CSV. They cover the base APK and its splits, not the app's data or cache.

## License

Copyright (C) 2026 Yehor Panasenko

Licensed under the GNU General Public License v3.0. See [LICENSE](LICENSE).
