# Papanda Buds

**Experimental source release** · Ruslan Nazarov

Compare what a listener reports with the device telemetry actually observed.

## Architecture

A React Native screen uses a local Expo module for device access. Plain JavaScript functions summarize observations separately from the Android bridge.

## Author contribution

Ruslan Nazarov defined the observed-versus-reported model. Further individual attribution needs primary records. AI tools assisted with implementation, review and documentation.

## Build and run

Run `npm ci`, configure your own Expo project and use `npx expo run:android` with the Android SDK and a supported device.

## Provider configuration

No provider key. Use your own Expo credentials for builds.

## Verification

Five Node tests passed for offline telemetry analysis. Run `npm test`.

## Limitations

Bluetooth permissions, hardware and an Android build remain unverified. Use your own Expo account and an independent device profile.

## Rights

© 2026 Ruslan Nazarov. [All Rights Reserved](LICENSE). Third-party and previously licensed components retain their terms.

Expo and React Native packages are installed from the lockfile. This source edition omits the original artwork and includes no device logs.
