# Photo Guide

An Android camera app that guides you to take better photos.

- **8 shot modes:** Portrait, Selfie, Group, Landscape, Food, Night, Architecture, Product. Each one turns on the right grid and shows live hints.
- **Pose outlines (Portrait):** close-up, half body, full body, hand on hip, wave, walking, sitting, arms crossed, or Auto. Live body tracking compares the person to the outline, gives hints and can take the photo when the pose matches.
- **Live rule-of-thirds guides:** horizon finder for Landscape, object target dot for Food and Product, face oval for Selfie, group centring.
- **Live hints:** face position (eye line, headroom, chin), phone tilt, brightness and shake.
- **Grids:** rule of thirds, golden ratio, golden spiral, centre cross, diagonals, square, plus a level line and a food bubble level.
- **Looks:** Natural, Vivid, Warm Film, Soft Pastel, Cool Fade, Mono, Golden, with live preview and a strength slider.
- **Touch-ups:** smooth skin, brighten face, slim face, big eyes and soft background (person detection runs on the phone).
- **Full quality:** photos come from the camera sensor at the highest resolution the phone offers, and the untouched original is saved to `Pictures/PhotoGuide`. A styled copy is saved next to it when a look or touch-up is on.

Built with Kotlin, Jetpack Compose, CameraX and ML Kit (on-device).

## Install on your phone

1. Open the [Releases](../../releases) page on your phone.
2. Tap the newest `photo-guide-vX.apk` to download it.
3. When Android asks, allow **Install unknown apps** for the app you downloaded with.
4. Tap **Install**. If Play Protect warns about an unknown app, choose **Install anyway**.

New versions install over the old one and keep your settings.

## How builds work

GitHub Actions (`.github/workflows/build.yml`) builds the signed APK on every push to `main` and publishes it as a GitHub Release named after the version in the `VERSION` file. Change `VERSION` to start a new release.

The signing key is `signing/release.p12`. It's protected by a password stored only in the repository secret `SIGNING_PASSWORD`, so the key file alone can't sign anything.
