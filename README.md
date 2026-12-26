# OwnPass for Android

The OwnPass Android application: your vault on your phone, for your own OwnPass server.

Status: rewritten for the new OwnPass server and its cryptography. The unit tests and lint pass, and the app has been tried on a real phone.

## Features

- Log in to your own server, approve the phone with the e-mailed code, two-step verification.
- Folders, shared with the web app and the extensions.
- Search and filter the vault; view, add, edit and delete items of every type, including one-time codes and loyalty
  card barcodes. Everything is encrypted and decrypted on the phone.
- Share items with other accounts after checking their key fingerprint.
- Password, word and sentence generator.
- Locks when the screen goes off and after one minute away. Copied secrets are cleared from the clipboard.
- Unlock with your fingerprint or face, or on Android 11 and newer with your screen lock.
- Autofill in other apps and in browsers, and save the logins you type there.

Not yet: scanning a setup QR code, offline access. Account recovery, the master password and devices are managed in the web
control panel.

## Autofill and biometric unlock

Turn both on under Settings. In Chrome, Vivaldi and other Chromium browsers, also choose "Autofill using another
service" in the browser's autofill settings and restart it, or the browser does not ask OwnPass. Settings lists the
browsers that say they still use their own autofill.

A website has to match exactly (scheme, host and port), an app by its package name. Picking another login from the
search asks first, and can remember the app or website on the item.

Biometric unlock keeps a copy of your vault key on the phone, encrypted with an Android Keystore key that only works
after a biometric check. Logging out removes it, and so does enrolling a new fingerprint. It unlocks a locked app:
after Android has closed the app you log in with your master password again.

On Android 11 and newer you can turn on "Unlock with screen lock" instead. The pattern, PIN or password of the phone then
opens that copy too, so anyone who knows it can open your vault. A new fingerprint does not remove this copy, removing
the screen lock does.

## Server setup

The server knows the app by the client id `android-app`; nothing has to be registered. It must use HTTPS with a
certificate that the phone trusts.

## Build

The tests read the shared crypto test vectors from the [`ownpass/spec`](https://github.com/ownpass/spec) repository. Check it out next to this one, under the name `docs`: `git clone https://github.com/ownpass/spec ../docs`.

Only Docker is needed. Building the image accepts the Android SDK licence agreements.

    ./build.sh

This runs the unit tests and lint, and writes `dist/ownpass.apk`.

The first build creates a signing key in `keystore/`. Back that folder up and keep it private:
Android only installs an update over the app when it is signed with the same key.

GitHub Actions runs the same script for every push to `master` and attaches the signed APK to the run. Download the
latest one with `gh run download --name ownpass-apk`. It signs with the `ANDROID_KEYSTORE_BASE64` (the base64 of
`keystore/release.jks`) and `ANDROID_KEYSTORE_PASSWORD` repository secrets.

## Install

Copy `dist/ownpass.apk` to the phone, open it and allow installing from that source. Or, with USB
debugging enabled and `adb` installed: `adb install -r dist/ownpass.apk`.

## Requirements

Android 9 or newer.

## Credits

The Red Hat fonts and Source Code Pro are licensed under the SIL Open Font License:
[Red Hat](licenses/LICENSE-RedHat.txt), [Source Code Pro](licenses/LICENSE-SourceCodePro.md).
