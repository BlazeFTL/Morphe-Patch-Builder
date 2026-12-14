<div align="center">

# MPP Builder

**Build and release Morphe patch bundles from your phone.**<br>
Pull a patches repo, build the `.mpp` in Termux, and publish it to Codeberg without touching a computer.

<br>

[![Release](https://img.shields.io/github/v/release/BlazeFTL/Morphe-Patch-Builder?style=flat-square&labelColor=1c1b1f&color=b3261e&label=release)](https://github.com/BlazeFTL/Morphe-Patch-Builder/releases/latest)
[![Build](https://img.shields.io/github/actions/workflow/status/BlazeFTL/Morphe-Patch-Builder/build.yml?style=flat-square&labelColor=1c1b1f&label=build&logo=githubactions&logoColor=white)](https://github.com/BlazeFTL/Morphe-Patch-Builder/actions/workflows/build.yml)
[![Downloads](https://img.shields.io/github/downloads/BlazeFTL/Morphe-Patch-Builder/total?style=flat-square&labelColor=1c1b1f&color=3b3b3d&label=downloads)](https://github.com/BlazeFTL/Morphe-Patch-Builder/releases)
![Android](https://img.shields.io/badge/Android-11%2B-3DDC84?style=flat-square&logo=android&logoColor=white&labelColor=1c1b1f)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=flat-square&logo=kotlin&logoColor=white&labelColor=1c1b1f)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white&labelColor=1c1b1f)

<br>

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/repository.png" width="190" alt="Repository tab"><br><sub><b>Repository</b></sub></td>
    <td align="center"><img src="docs/screenshots/build.png" width="190" alt="Build tab"><br><sub><b>Build</b></sub></td>
    <td align="center"><img src="docs/screenshots/release.png" width="190" alt="Release tab"><br><sub><b>Release</b></sub></td>
    <td align="center"><img src="docs/screenshots/setup.png" width="190" alt="Setup tab"><br><sub><b>Setup</b></sub></td>
  </tr>
</table>

</div>

<br>

## Features

- **Repository manager.** Add several patch repos, switch branches and see exactly which files differ from Codeberg (missing or changed). Get latest or upload your edits as a single commit.
- **On-device builds.** Runs your Gradle task (default `:patches:buildAndroid`) inside Termux and builds the working tree, including uncommitted edits. Optional version override and custom output folder.
- **One-tap releases.** Creates the tag, uploads the `.mpp` to Codeberg and writes release notes from your commit history.
- **Repo files stay in sync.** The release commit updates `patches-bundle.json`, `CHANGELOG.md`, `gradle.properties` and `patches-list.json` in one go.
- **Guided setup.** Checks Termux, the run-command permission and file access, installs the toolchain, and verifies your Codeberg token.
- **Material 3 Expressive UI.** Accent color, palette style, light, dark and pure black, docked or floating bottom bar, tab animation, text and interface scale.

## Getting started

1. Download the latest APK from [Releases](https://github.com/BlazeFTL/Morphe-Patch-Builder/releases/latest) and install it.
2. Install [Termux](https://github.com/termux/termux-app/releases) (the F-Droid or GitHub build, not the Play Store one).
3. Open the **Setup** tab, grant *All files access*, then paste the one-time command into Termux and tap **Install toolchain**.
4. In **Setup**, add a Codeberg access token with *repository (read and write)* and *user (read)*, then tap **Verify**.
5. If your patches project pulls the Morphe Gradle plugin from GitHub Packages, fill in the **GitHub Packages** card with a classic token that has `read:packages`.
6. Back in **Repository**, tap **Add**, pick a repo, then head to **Build** and **Release**.

> The toolchain installs OpenJDK 21, git, rsync, aapt2 and the Android SDK licenses inside Termux. The first build downloads Gradle dependencies, so expect it to take a while.

## Building this app

Everything runs in [GitHub Actions](.github/workflows/build.yml). Open **Actions > Build APK > Run workflow** and tick what you need:

| Option | What it does |
| --- | --- |
| **Shrink APK** | Builds with R8 minification, resource shrinking, PNG crunching and trimmed locales. Untick for a plain build. |
| **Bump version** | Increments `version.properties` and commits it (`0.5.9` becomes `0.6.0`, `0.9.9` becomes `1.0.0`). |
| **Publish a release** | Creates a `V<version>` release with the APK attached and a changelog generated from commits since the previous tag. Also prepends it to `CHANGELOG.md`. |

Every run uploads the APK as an unzipped artifact, so you can download the `.apk` directly from the run page. Pushes to `main` also build, using the shrunk configuration without bumping or releasing.

The changelog groups [Conventional Commits](https://www.conventionalcommits.org) (`feat:`, `fix:`, `perf:`, `docs:`, `ci:` and so on). Commits without a prefix land under *Other Changes*.

### Signing

All builds are signed with the committed [`app/ci.keystore`](app/ci.keystore), so every APK carries the same signature and installs over the previous one. No secrets to configure. The key is public, which makes this a convenience for updates, not a trust anchor.

### Local build

```bash
./gradlew assembleRelease              # shrunk
./gradlew assembleRelease -Poptimize=false
```

## Project layout

```text
app/src/main/java/app/ftl/mppbuilder/
  ui/            Compose screens (Repository, Build, Release, Setup, Theme)
  Codeberg.kt    Codeberg API client
  Releaser.kt    Release planning and publishing
  Changelog.kt   Conventional-commit changelog and version bumps
  TermuxBridge.kt
app/src/main/assets/   Shell scripts executed in Termux (setup, build, git, cancel)
```

## Requirements

- Android 11 or newer
- Termux with `allow-external-apps=true`
- A Codeberg account and access token
