# PixelRelay

Self-hosted save sync for retro handhelds.

PixelRelay keeps your game saves in step between handhelds by passing them
through a Windows PC you already own. It is a setup layer, not a new sync
engine: [Syncthing](https://syncthing.net/) moves the files, and
[RomM](https://romm.app) can optionally manage your ROM library. PixelRelay's
job is to install and configure them, know where each emulator keeps its saves,
and pair your devices without hand-editing config files.

> **Status: pre-alpha.** The project has just started. The command below
> installs and runs, but it does not sync anything yet.

## Parts

| Part | Runs on | What it does |
| --- | --- | --- |
| PixelRelay Hub | Windows PC | Sets up Syncthing (and optionally RomM), serves the pairing page, keeps old versions of saves |
| PixelRelay for Android | Android 13+ handhelds | Pairs the handheld with the Hub |
| PixelRelay for Linux | Linux handhelds, starting with [NextUI](https://github.com/LoveRetro/NextUI) | Pairs the handheld with the Hub |

## Scope of the first version

- One Android handheld and one Anbernic RG35XX SP running NextUI, syncing
  through a Windows PC.
- Home network only.
- In-game saves only. Save states are not synced.
- ROM library and save sync are separate and switched on per system.
- Android 13 or newer, with emulators set to keep saves in shared storage.

## Install

You need Windows 10 or 11 and Python 3.11 or newer.

```powershell
git clone https://github.com/anakin06-labs/PixelRelay.git
cd PixelRelay
py -m venv .venv
.venv\Scripts\python -m pip install -e ".[dev]"
```

## Run

```powershell
.venv\Scripts\pixelrelay --version
```

Run the tests with:

```powershell
.venv\Scripts\python -m pytest
```

## Versioning

The version number lives in one place: the `version` field of
[pyproject.toml](pyproject.toml). Changes are recorded in
[CHANGELOG.md](CHANGELOG.md), and releases are tagged `vX.Y.Z`.

## Licence

PixelRelay is released under the [MIT License](LICENSE).

PixelRelay configures these projects but does not include or modify their code:

- [Syncthing](https://github.com/syncthing/syncthing), licensed MPL-2.0.
- [RomM](https://github.com/rommapp/romm), licensed AGPL-3.0, run unmodified
  from its official container image.

PixelRelay is an independent project and is not affiliated with or endorsed by
either of them.
