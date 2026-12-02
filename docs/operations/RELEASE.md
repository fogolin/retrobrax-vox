# Releases

Living doc: versions, how a release happens, signing, installing.

---

## Versions

`version.properties` holds `versionName` (`MAJOR.MINOR.PATCH`), the only
source of truth. `app/build.gradle.kts` derives
`versionCode = MAJOR × 1 000 000 + MINOR × 1 000 + PATCH` (minor and patch
< 1000), so codes always increase with the version. `0.0.0` means
unreleased and never publishes. Debug builds are `com.retrobrax.vox.debug`,
`<version>-debug`, and install next to the release.

## How a release happens

**Publishing = bumping `versionName` on `main`, when the owner asks.** Nothing
else releases: merges don't, tags by hand don't.

1. A PR moves the "Unreleased" lines of [HISTORY.md](../HISTORY.md) under a
   `### <version> — <date>` heading and bumps `versionName`; title
   `chore(release): <version>`.
2. Merged to main, `release.yml` runs:
   - `version`: `scripts/release-plan.sh` — main only, not `0.0.0`, no tag
     `v<version>` yet, and the push changed the version.
   - `verify`: the whole PR suite again, on this exact commit.
   - `build` (GitHub Environment `release`): downloads the speech models
     (sha256 from `scripts/models.txt`), builds the signed release APK,
     **refuses it unless the signing certificate's SHA-256 matches
     `VOX_CERT_SHA256`**, names it `retrobrax-vox-<version>.apk` and writes its
     `.sha256`.
   - `publish`: tags `v<version>` and creates the GitHub Release with the
     commit subjects since the previous tag, the APK and its checksum.
3. A failed run cuts no tag. Fix, then Actions → Release → Run workflow on
   main (a manual run skips the "changed by this push" rule).

## Signing

One key for the app's whole life: Android only updates an installed app
signed with the same key. **Lose it and every installed copy must be
uninstalled to move to a new one.**

Create it once (owner, on a trusted machine, never in the repo — `*.jks` is
git-ignored):

```sh
keytool -genkeypair -v -keystore retrobrax-vox-release.jks -alias vox \
  -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=Retrobrax Vox"
keytool -list -v -keystore retrobrax-vox-release.jks -alias vox | grep 'SHA256:'
```

Keep two offline copies of the `.jks` and its passwords. Then in GitHub
(Settings → Environments → `release`; restrict it to required reviewers if you
want a click before each release):

| Kind | Name | Value |
| --- | --- | --- |
| Secret | `VOX_KEYSTORE_BASE64` | `base64 -w0 retrobrax-vox-release.jks` |
| Secret | `VOX_KEYSTORE_PASSWORD` | store password |
| Secret | `VOX_KEY_ALIAS` | `vox` |
| Secret | `VOX_KEY_PASSWORD` | key password |
| Variable | `VOX_CERT_SHA256` | the `SHA256:` fingerprint from `keytool -list` |

A local signed build reads the same names from the environment, with
`VOX_KEYSTORE_FILE` pointing at the `.jks`; without them `assembleRelease`
builds an unsigned APK.

## What's in the APK

ARM only (arm64-v8a, armeabi-v7a), every speech model in
`assets/models/<id>/` (pt-BR, en-US, es-419: ~140 MB total). On first start `ModelStore` unpacks the
active language's model to `Android/data/com.retrobrax.vox/files/models/<id>`
and re-unpacks only when the model's `uuid` changes.

## Installing

- From the release page: download the APK on the unit (or a USB stick), open
  it, allow installing from this source. Check the `.sha256` when it came
  through a stick.
- With ADB: `adb install -r retrobrax-vox-<version>.apk`.
