# Release signing key

Android installs an update only when it is signed with the same key as the app already on the
phone. This folder keeps Nomi's release key so every release uses the same one.

`release.jks.enc` is the keystore, encrypted with AES-256 (PBKDF2, 200,000 rounds) using the
`NOMI_SIGNING_PASSWORD` repository secret. The release workflow made it the first time that
secret existed, and decrypts it for every release since
(see `.github/scripts/signing-key.sh`).

- The file is public, so the password must be long and random (at least 16 characters; the
  workflow refuses shorter ones). Keep a copy of it in a password manager.
- Never change or delete the secret or this file. A new key means everyone has to uninstall
  Nomi to update, which deletes what they saved.
- Forks have no password, so their builds are test builds signed with a temporary key.
