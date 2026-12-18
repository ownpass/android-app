# OwnPass for Android

The OwnPass Android application: your vault on your phone, for your own OwnPass server.

## Features

- Log in, register the phone as a device and activate it with the e-mailed code.
- Search, view, copy, add and delete passwords. Passwords are encrypted and decrypted on the phone,
  in the same format as the Chrome extension.
- Fill in and save passwords in other apps and browsers (Android autofill).
- Optional biometric unlock. The vault locks after five minutes away from the app.

Not included: editing an entry, notes, offline access and account recovery (use the control panel).

## Server setup

Register the app as an OAuth client once, on the server:

    php public/index.php ownpass:oauth:create-application --name="Android App" --client=android-app --force

The server must use HTTPS with a certificate that the phone trusts.

## Build

Only Docker is needed. Building the image accepts the Android SDK licence agreements.

    ./build.sh

This runs the unit tests and lint, and writes `dist/ownpass.apk`.

The first build creates a signing key in `keystore/`. Back that folder up and keep it private:
Android only installs an update over the app when it is signed with the same key.

## Install

Copy `dist/ownpass.apk` to the phone, open it and allow installing from that source. Or, with USB
debugging enabled and `adb` installed: `adb install -r dist/ownpass.apk`.

To fill in passwords, choose "Enable autofill" in the app's menu. Chrome also needs
Settings, Autofill services, "Autofill using another service".

## Requirements

Android 9 or newer.

## Credits

The Red Hat fonts and Source Code Pro are licensed under the SIL Open Font License:
[Red Hat](licenses/LICENSE-RedHat.txt), [Source Code Pro](licenses/LICENSE-SourceCodePro.md).
