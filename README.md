<p align="center"><img src="logo/suare-ikon.svg" width="96" alt=""></p>
<h1 align="center">Suare</h1>
<p align="center">A home screen for Android TV that puts what you were watching first.</p>
<p align="center">English · <a href="README.tr.md">Türkçe</a></p>

![Suare home screen](docs/home.gif)

Suare collects the titles your apps share with Android TV and shows them in one Continue Watching row. The room takes its color from whatever is in focus. Your apps sit below, in the layout you choose.

I built it to use with my other project, [Nuvio Alpha](https://github.com/se7enfloor/NuvioAlpha). The two are separate apps and Suare works without it, but they fit together well: put Nuvio Alpha in the Spotlight and its logo opens the row, while its unfinished titles appear with their own artwork and progress.

## Layouts

| Radio | Tube |
|---|---|
| ![Radio layout](docs/radio.gif) | ![Tube layout](docs/tube.gif) |
| Apps are stations on a dial. Turn to one and its titles appear above. | One old screen, with your apps as channel buttons. Apps with nothing to show get static. |

The third layout, Standard, is the grid in the first recording.

## Features

- **Continue Watching** from every app that shares its progress, plus a Discover row with their suggestions
- **183 icons** drawn for Suare in one style. You can also use an app's own banner, an icon pack or your own image

  ![Changing an icon](docs/icons.gif)
- **Manage from Phone**: scan a QR code to reorder apps, upload backgrounds, posters and fonts, send an APK or make a backup
- **Ambient** screen with the clock, weather and artwork, also available as the Android screen saver
- PIN lock, hidden apps, and a performance mode for slower boxes
- **Updates**: Suare checks GitHub once a day, tells you when a new version is out and installs it after you approve. You can turn this off
- English and Turkish
- No ads, accounts or tracking

What appears in the row depends on your apps. Some share nothing with Android TV. For those, Playback Tracking can remember where you left off.

## Install

You need Android 7.0 or later. One APK covers ARM and x86, 32-bit and 64-bit. It has been tested on 32-bit ARM boxes with Android 9 and 11; x86 is untested. Continue Watching from other apps needs Android 8.0 or later.

1. In the **Downloader** app on your TV, enter the code **4975488**. It always gets the latest version. Versions before 1.0.2 can't check for updates, so install 1.0.2 this way once; your settings are kept.

   You can also download the APK from [Releases](../../releases), or use adb:

   ```sh
   adb connect TV_IP
   adb install -r Suare.apk
   ```

2. Open Suare and go to **Settings > Content** to allow **Read TV Listings** and **Playback Tracking**. If your box doesn't have those screens, use adb:

   ```sh
   adb shell pm grant com.suare.launcher android.permission.READ_TV_LISTINGS
   adb shell cmd notification allow_listener com.suare.launcher/com.suare.launcher.data.MediaWatcher
   ```

   The second command needs Android 8.1 or later.

3. If the Home button still opens the old home screen, turn on **Settings > System > Set as Home Screen > Home Button Service**. It is an accessibility service that only handles the button and the power menu. It can't read the screen.

<details>
<summary>No accessibility screen on your box?</summary>

Check the current value first. If the first command prints something other than `null`, keep it and add Suare after a `:`.

```sh
adb shell settings get secure enabled_accessibility_services
adb shell settings put secure enabled_accessibility_services com.suare.launcher/com.suare.launcher.system.HomeKeyService
adb shell settings put secure accessibility_enabled 1
```
</details>

## Build

You need JDK 17 and the Android SDK, with `sdk.dir` set in `local.properties`.

```sh
./gradlew :app:assembleRelease
```

Without a `keystore/` folder the build is signed with your debug key, so it can't be installed over a release APK.

<details>
<summary>Where things are</summary>

| Path | What it does |
|---|---|
| `app/…/data/Shelf.kt` | Reads and merges Watch Next and preview channels |
| `app/…/data/MediaWatcher.kt` | Playback Tracking |
| `app/…/remote/PhoneServer.kt` | Manage from Phone |
| `app/…/ui/Home.kt` | Draws the home screen on a single surface |
| `app/…/ui/HomeState.kt` | Focus and motion |
| `ikon/uret.py` | Source of the icons; writes `ikon/svg` and `Faces.kt` |
| `logo/uret.py` | Source of the logo and banner |
| `demofeed/` | Test apps that publish sample titles |

Code comments are in Turkish.
</details>

## Credits

- Fonts: Figtree and Funnel Display (OFL)
- Interface icons: Phosphor (MIT)
- Weather: Open-Meteo (CC BY 4.0)
- This product uses the TMDB API but is not endorsed or certified by TMDB.
- The recordings use sample data in placeholder apps. The artwork is from the Blender Foundation's open films *Spring*, *Cosmos Laundromat*, *Tears of Steel*, *Sintel*, *Big Buck Bunny* and *Elephants Dream* (CC BY and CC BY-SA, via Wikimedia Commons). The recordings are shared under CC BY-SA 4.0.

Suare is an independent project. App names and trademarks belong to their owners, and the icons are Suare's own interpretations, not official logos.

## License

[GPL-3.0](LICENSE). See [THIRD_PARTY.md](THIRD_PARTY.md) for bundled fonts and icons.
