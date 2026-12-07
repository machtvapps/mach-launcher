# Mach Launcher

![Mach Launcher](app/src/main/res/drawable-xhdpi/banner.png)

A launcher for Android TV: a dock of favourite apps, a grid of every TV app, and titles from your streaming apps on Home.

## Screenshots

<p>
  <img src="fastlane/metadata/android/en-US/images/tvScreenshots/1.jpg" width="49%" alt="Home over the Peaks by day background">
  <img src="fastlane/metadata/android/en-US/images/tvScreenshots/2.jpg" width="49%" alt="Recommendations shown as a row of cards over Black Mirror">
</p>
<p>
  <img src="fastlane/metadata/android/en-US/images/tvScreenshots/3.jpg" width="49%" alt="Recommendations shown as the background">
  <img src="fastlane/metadata/android/en-US/images/tvScreenshots/4.jpg" width="49%" alt="The settings panel">
</p>

## Features

- **Dock:** up to six favourite apps on frosted glass, in the order you set. A "+" tile adds the next one.
- **Apps grid:** every app with a TV entry, six across, A to Z until you move a tile. Phone-only apps are left out.
- **Recommendations:** titles from Android's Play Next list and from apps that publish TV channel rows. They show as a row of cards, or as a full-screen hero with the title's artwork behind Home. Each source has its own switch, and every source starts off.
- **Backgrounds:** Black Mirror (dark glass) or White Frost (frosted light glass); a bundled picture of peaks by night, by day, or switching with the time of day; or a photo from the TV. The peaks pictures are bundled for 1080p and 4K screens.
- **Screensaver:** the peaks pictures, dimmed, with the time in a glass tile that crosses the sky. Choose Mach Peaks in the TV's screensaver settings.
- **Status bar:** the date and clock on the left; the TV's inputs menu, Android's Settings and Mach's settings on the right.
- **App panel:** hold OK on a tile to move it, open it, add it to or remove it from the dock, hide it, open its app info or uninstall it.
- **Updates:** About → Check for updates shows the latest release's changes, downloads it and opens Android's installer.

## Requirements

Android TV 7.0 or later.

## Install

Download `mach-launcher-universal-release.apk` from [Releases](https://github.com/machtvapps/mach-launcher/releases/latest) and install it on the TV.

Or add the Mach TV apps F-Droid repository to an F-Droid client, which then installs Mach and its updates. [machtvapps.github.io](https://machtvapps.github.io/) has its address.

Mach appears in the TV's app list. On devices that offer a choice of Home app, it can be chosen there.

## Permissions

- **TV listings:** reads other apps' channel rows for recommendations. Home shows a banner to grant it.
- **Photos:** asked the first time you choose a custom image.
- **Install unknown apps:** asked the first time you install an update from About.
- **Accessibility:** the Home screen switch below.

## Home screen

On many TVs the built-in launcher keeps the Home button even when another launcher is the default. Mach takes it over with an accessibility switch, set up on the TV with the remote:

1. Some TVs have an app that decides which apps may start by themselves. If yours does, allow Mach Launcher there.
2. Open Settings → Device Preferences → Accessibility, choose Mach Launcher and turn it on.

Mach's Settings → Home screen shows whether the switch is on, with shortcuts to the TV's settings and its default home app choice.

The TV warns that the switch can collect what you type; it shows that warning for every accessibility app. Mach's switch is only told which app has come to the front: it can't read the screen or see your key presses.

To go back, press Reset Home screen in Mach's Settings → Home screen.

## Build

Requires JDK 21 and the Android SDK.

    ./gradlew assembleDebug

The debug build installs beside a release as `io.github.machtvapps.machlauncher.debug`.

## Credits

Forked from [Arc Launcher](https://github.com/meddouribadis/arclauncher) 1.2.0 by Badis Meddouri, which builds on [LTvLauncher](https://github.com/LeanBitLab/LtvLauncher) and [FLauncher](https://gitlab.com/flauncher/flauncher). Text is set in [Inter](https://github.com/rsms/inter), under the SIL Open Font License. Icons are from Flutter's [cupertino_icons](https://pub.dev/packages/cupertino_icons), under the MIT License.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE).
