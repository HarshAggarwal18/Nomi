#!/usr/bin/env bash
# Finds the key that signs release APKs. Android only installs an update over an app signed
# with the same key, so every release must use the same one. In order:
#
#  1. NOMI_KEYSTORE_BASE64 (with NOMI_KEYSTORE_PASSWORD, NOMI_KEY_ALIAS, NOMI_KEY_PASSWORD):
#     a keystore you made yourself, stored whole in repository secrets.
#  2. NOMI_SIGNING_PASSWORD: a keystore kept in this repo at signing/release.jks.enc, encrypted
#     with that password. The first release that has the password creates the keystore and
#     sets NEW_SIGNING_KEY=true, so the workflow commits the encrypted file.
#  3. Neither: the build falls back to a temporary key. That is a test build, which cannot
#     update an earlier install.
#
# Writes NOMI_KEYSTORE_FILE, SIGNED_WITH and NEW_SIGNING_KEY to $GITHUB_ENV. Never prints a secret.
set -euo pipefail

out="${RUNNER_TEMP:-$(mktemp -d)}/nomi-release.jks"
env_file="${GITHUB_ENV:-/dev/null}"
enc="signing/release.jks.enc"

if [ -n "${NOMI_KEYSTORE_BASE64:-}" ]; then
  printf '%s' "$NOMI_KEYSTORE_BASE64" | base64 --decode > "$out"
  { echo "NOMI_KEYSTORE_FILE=$out"; echo "SIGNED_WITH=release"; echo "NEW_SIGNING_KEY=false"; } >> "$env_file"
  echo "Signing with the keystore from NOMI_KEYSTORE_BASE64."
  exit 0
fi

if [ -n "${NOMI_SIGNING_PASSWORD:-}" ]; then
  if [ "${#NOMI_SIGNING_PASSWORD}" -lt 16 ]; then
    echo "::error::NOMI_SIGNING_PASSWORD is shorter than 16 characters. The encrypted key is public, so use a long random password."
    exit 1
  fi
  new=false
  if [ -f "$enc" ]; then
    if ! openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -in "$enc" -out "$out" -pass env:NOMI_SIGNING_PASSWORD 2>/dev/null; then
      echo "::error::Could not decrypt $enc. Is NOMI_SIGNING_PASSWORD the password it was made with?"
      exit 1
    fi
  else
    keytool -genkeypair -keystore "$out" -storetype PKCS12 -alias nomi \
      -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=Nomi, O=Nomi open source" \
      -storepass:env NOMI_SIGNING_PASSWORD -keypass:env NOMI_SIGNING_PASSWORD > /dev/null 2>&1
    mkdir -p "$(dirname "$enc")"
    openssl enc -aes-256-cbc -salt -pbkdf2 -iter 200000 -in "$out" -out "$enc" -pass env:NOMI_SIGNING_PASSWORD
    new=true
    echo "Made a new signing key and encrypted it into $enc."
  fi
  # Fails here, before anything is built, if the keystore or password is wrong.
  if ! keytool -list -keystore "$out" -storepass:env NOMI_SIGNING_PASSWORD -alias nomi > /dev/null 2>&1; then
    echo "::error::The signing keystore does not open with NOMI_SIGNING_PASSWORD."
    exit 1
  fi
  { echo "NOMI_KEYSTORE_FILE=$out"; echo "SIGNED_WITH=release"; echo "NEW_SIGNING_KEY=$new"; } >> "$env_file"
  echo "Signing with the key in $enc."
  exit 0
fi

echo "::warning::No NOMI_SIGNING_PASSWORD secret, so this APK is signed with a temporary key and cannot update an earlier install."
{ echo "SIGNED_WITH=debug"; echo "NEW_SIGNING_KEY=false"; } >> "$env_file"
