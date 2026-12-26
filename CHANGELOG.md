# Changelog

All notable changes to the OwnPass Android app are listed here. The format is based on
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Folders: browse them, make, rename, move and delete them, and choose the folder of an item.
- The OwnPass mark in the header of the vault and on the account card in Settings.
- A layout for tablets and other wide windows: a sidebar, and the vault list next to the item. Tablets can be used in
  landscape.
- A setting to unlock with the pattern, PIN or password of the phone, for Android 11 and newer. It is off by default.

### Changed

- No website icons are asked for when you turned them off for your account.
- **Breaking:** the app ID is now `io.github.ownpass.android`. This version installs next to 0.1.0: remove the old app and
  set up the new one again, including autofill.
- The search fields are lower.

### Security

- Releases carry a signed build attestation, so you can check that a download was built from this code.

## [0.1.0] - 2026-12-23

### Added

- Website icons and a check of the browser's autofill setting.

### Changed

- The app is rewritten for the new server.
- A login starts with the website, then the username and the password, and has no one-time code field.

[Unreleased]: https://github.com/ownpass/android-app/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/ownpass/android-app/releases/tag/v0.1.0
