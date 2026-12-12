"""Work out how a device lays out its saves by reading the device.

Nothing here assumes an emulator's defaults when the device can say otherwise:
settings files are read, folders are listed, and a save's system is taken from
the game it belongs to. When the device cannot settle a point, the result
carries a question for the user that says what was found.

All access goes through a :class:`Probe`, so the same code runs against a
folder on the PC, a mounted SD card, or a device reached another way. Probes
only read.
"""

from __future__ import annotations

import posixpath
import re
from dataclasses import dataclass, field
from pathlib import Path
from typing import Protocol

from pixelrelay.emulator_map import Emulator, EmulatorMap, Layout

ANDROID_SHARED_ROOTS = ("/storage/emulated/0", "/sdcard")
ANDROID_PRIVATE_PART = "/Android/data/"
# A removable card is mounted under /storage by its volume ID, such as 1A2B-3C4D.
ANDROID_SD_CARD = re.compile(r"^/storage/[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}(/|$)")

# Defaults in RetroArch v1.22.2 (config.def.h), used only for keys the
# settings file leaves out.
RETROARCH_DEFAULTS = {
    "sort_savefiles_enable": "true",
    "sort_savefiles_by_content_enable": "false",
    "savefiles_in_content_dir": "false",
}

# NextUI stores the Save format setting as a number. The numbers follow the
# order of the enum in its config.h and still need confirming on a device.
NEXTUI_SAVE_FORMATS = {
    "0": "MinUI (default)",
    "1": "Retroarch (compressed)",
    "2": "Generic",
    "3": "Retroarch (uncompressed)",
}


@dataclass(frozen=True)
class Entry:
    name: str
    is_dir: bool


class Probe(Protocol):
    """Read-only access to a device's files, using forward-slash paths."""

    def read_text(self, path: str) -> str | None:
        """Return a file's text, or None when it is missing or unreadable."""

    def list_dir(self, path: str) -> list[Entry] | None:
        """Return a folder's entries, or None when it is missing or unreadable."""


class LocalProbe:
    """A probe over a folder on this computer, such as a mounted SD card."""

    def __init__(self, root: Path) -> None:
        self._root = root

    def _resolve(self, path: str) -> Path:
        return self._root.joinpath(*[part for part in path.split("/") if part not in ("", ".")])

    def read_text(self, path: str) -> str | None:
        target = self._resolve(path)
        if not target.is_file():
            return None
        return target.read_text(encoding="utf-8", errors="replace")

    def list_dir(self, path: str) -> list[Entry] | None:
        target = self._resolve(path)
        if not target.is_dir():
            return None
        return sorted(
            (Entry(child.name, child.is_dir()) for child in target.iterdir()),
            key=lambda entry: entry.name,
        )


@dataclass
class Detection:
    """What was learned about one emulator on one device.

    ``layout`` is None when no known layout fits. ``save_dir`` is the save
    folder's real path on the device. ``syncable`` is False when another app
    cannot read that folder. ``system_folders`` maps a system to the folder
    names the device uses for it. ``questions`` is empty when detection
    settled everything.
    """

    emulator: str
    platform: str
    layout: Layout | None = None
    save_dir: str | None = None
    syncable: bool | None = None
    settings: dict[str, str] = field(default_factory=dict)
    system_folders: dict[str, list[str]] = field(default_factory=dict)
    unknown_folders: list[str] = field(default_factory=list)
    evidence: list[str] = field(default_factory=list)
    questions: list[str] = field(default_factory=list)


def parse_settings(text: str) -> dict[str, str]:
    """Parse ``key = "value"`` or ``key=value`` lines; ``#`` starts a comment."""
    settings: dict[str, str] = {}
    for line in text.splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, _, value = line.partition("=")
        value = value.strip()
        if len(value) >= 2 and value[0] == value[-1] == '"':
            value = value[1:-1]
        settings[key.strip()] = value
    return settings


def match_layout(
    emulator: Emulator, platform: str, settings: dict[str, str], root_base: str | None = None
) -> Layout | None:
    """Pick the layout whose listed settings all agree with the device's.

    A layout on the same ``root_base`` is preferred; failing that, the first
    one that agrees on settings is returned.
    """
    fits = [
        layout
        for layout in emulator.layouts
        if layout.platform == platform
        and layout.settings
        and all(settings.get(key) == value for key, value in layout.settings.items())
    ]
    for layout in fits:
        if root_base is None or layout.root_base == root_base:
            return layout
    return fits[0] if fits else None


def _android_root_base(path: str) -> str | None:
    on_shared = any(path == root or path.startswith(root + "/") for root in ANDROID_SHARED_ROOTS)
    if on_shared or ANDROID_SD_CARD.match(path):
        return "app-private" if ANDROID_PRIVATE_PART in path + "/" else "shared-storage"
    return None


def detect_retroarch_android(emulator_map: EmulatorMap, probe: Probe) -> Detection:
    """Read RetroArch's settings file on an Android device."""
    emulator = emulator_map.emulators["retroarch"]
    result = Detection(emulator="retroarch", platform="android")

    candidates = emulator.config_files.get("android", ())
    config_path = None
    text = None
    for candidate in candidates:
        text = probe.read_text(candidate)
        if text is not None:
            config_path = candidate
            break
    if text is None:
        result.questions.append(
            "RetroArch's settings file was not found. Looked in: " + ", ".join(candidates)
        )
        return result
    result.evidence.append(f"read {config_path}")

    raw = parse_settings(text)
    for key, default in RETROARCH_DEFAULTS.items():
        if key in raw:
            result.settings[key] = raw[key]
        else:
            result.settings[key] = default
            result.evidence.append(f"{key} is not set; using RetroArch's default, {default}")

    if result.settings["savefiles_in_content_dir"] == "true":
        result.layout = match_layout(emulator, "android", result.settings, "rom-folder")
        result.evidence.append("saves are written beside the ROMs")
        return result

    save_dir = raw.get("savefile_directory", "")
    if save_dir in ("", "default"):
        result.evidence.append("savefile_directory is not set")
        found = [
            path
            for path in (
                posixpath.join(posixpath.dirname(config_path), "saves"),
                "/storage/emulated/0/RetroArch/saves",
            )
            if probe.list_dir(path) is not None
        ]
        if len(found) == 1:
            save_dir = found[0]
            result.evidence.append(f"found a saves folder at {save_dir}")
        else:
            result.questions.append(
                "RetroArch does not say where it keeps saves, and "
                + (f"{len(found)} saves folders exist: " + ", ".join(found) if found else "no saves folder was found")
                + ". Which folder holds the saves?"
            )
            return result
    save_dir = save_dir.rstrip("/")
    result.save_dir = save_dir

    root_base = _android_root_base(save_dir)
    if root_base is None:
        result.questions.append(
            f"RetroArch keeps saves in {save_dir}, which is not on shared storage or an SD card. "
            "Where is that folder?"
        )
    elif ANDROID_SD_CARD.match(save_dir):
        result.evidence.append("the saves folder is on a removable SD card")
    result.syncable = None if root_base is None else root_base != "app-private"
    result.layout = match_layout(emulator, "android", result.settings, root_base)
    if result.layout is None:
        result.questions.append("RetroArch's save settings do not match any known layout.")
    if result.syncable is False:
        result.evidence.append("the saves folder is inside Android/data, which other apps cannot read")
    return result


def detect_nextui(emulator_map: EmulatorMap, probe: Probe) -> Detection:
    """Read NextUI's settings and ROM folders from the root of its SD card."""
    emulator = emulator_map.emulators["nextui"]
    result = Detection(emulator="nextui", platform="linux", save_dir="Saves", syncable=True)

    number = "0"
    text = None
    for candidate in emulator.config_files.get("linux", ()):
        text = probe.read_text(candidate)
        if text is not None:
            result.evidence.append(f"read {candidate}")
            break
    if text is None:
        result.evidence.append("no settings file; using NextUI's default save format")
    else:
        number = parse_settings(text).get("saveFormat", "0")
    label = NEXTUI_SAVE_FORMATS.get(number)
    if label is None:
        result.questions.append(f"NextUI's save format setting has an unknown value, {number}.")
    else:
        result.settings["Save format"] = label
        result.layout = match_layout(emulator, "linux", result.settings)

    rom_folders = probe.list_dir("Roms")
    if rom_folders is None:
        result.questions.append("No Roms folder was found on the SD card.")
        return result
    for entry in rom_folders:
        if not entry.is_dir:
            continue
        tag = save_folder_tag(entry.name)
        system = emulator_map.system_for_folder(entry.name)
        if system is None:
            result.unknown_folders.append(entry.name)
        else:
            folders = result.system_folders.setdefault(system, [])
            if tag not in folders:
                folders.append(tag)
    return result


def save_folder_tag(rom_folder: str) -> str:
    """Return the Saves subfolder MinUI and NextUI use for a ROM folder.

    It is the text in the last pair of brackets, or the whole name when there
    are none.
    """
    if "(" in rom_folder:
        tail = rom_folder[rom_folder.rindex("(") + 1 :]
        if ")" in tail:
            return tail[: tail.index(")")]
    return rom_folder


@dataclass
class RomIndex:
    """Which systems each game name was found under."""

    systems_by_stem: dict[str, set[str]] = field(default_factory=dict)
    unknown_folders: list[str] = field(default_factory=list)

    def add(self, rom_name: str, system: str) -> None:
        self.systems_by_stem.setdefault(posixpath.splitext(rom_name)[0], set()).add(system)

    def system_for(self, save_stem: str) -> str | None:
        """Return the save's system when exactly one fits, else None."""
        systems = self.systems_by_stem.get(save_stem, set())
        return next(iter(systems)) if len(systems) == 1 else None

    def candidates(self, save_stem: str) -> list[str]:
        return sorted(self.systems_by_stem.get(save_stem, set()))


def index_roms(emulator_map: EmulatorMap, probe: Probe, rom_roots: list[str]) -> RomIndex:
    """List the games under each ROM root and note which system each belongs to.

    A game's system comes from its folder's name. When the folder name is not
    recognised, the file extension decides, but only if a single system uses it.
    """
    index = RomIndex()
    for root in rom_roots:
        for entry in probe.list_dir(root) or []:
            if not entry.is_dir:
                continue
            folder = posixpath.join(root, entry.name)
            folder_system = emulator_map.system_for_folder(entry.name)
            used = False
            for rom in probe.list_dir(folder) or []:
                if rom.is_dir:
                    continue
                system = folder_system
                if system is None:
                    by_extension = emulator_map.systems_for_extension(
                        posixpath.splitext(rom.name)[1]
                    )
                    system = by_extension[0] if len(by_extension) == 1 else None
                if system is not None:
                    index.add(rom.name, system)
                    used = True
            if folder_system is None and not used:
                index.unknown_folders.append(folder)
    return index


@dataclass(frozen=True)
class Resolution:
    """The system a save was matched to, and why. ``system`` is None when undecided."""

    system: str | None
    reason: str
    candidates: tuple[str, ...] = ()


def resolve_save_system(
    emulator_map: EmulatorMap, index: RomIndex, save_stem: str, core: str | None = None
) -> Resolution:
    """Decide which system a save belongs to.

    The game decides first: the systems its ROM was found under. The core
    only narrows the choice, because one core can run several systems. A save
    whose game is gone is placed by its core when that core runs one system.
    """
    core_systems = emulator_map.cores.get(core, ()) if core else ()
    found = index.candidates(save_stem)
    if len(found) == 1:
        return Resolution(found[0], "its game was found under one system")
    if found:
        narrowed = [system for system in found if system in core_systems]
        if len(narrowed) == 1:
            return Resolution(
                narrowed[0], f"its game exists under {len(found)} systems; the core runs only this one"
            )
        return Resolution(None, "its game exists under several systems", tuple(found))
    if len(core_systems) == 1:
        return Resolution(core_systems[0], "its game was not found; the core runs only this system")
    if core_systems:
        return Resolution(
            None, "its game was not found and the core runs several systems", tuple(core_systems)
        )
    return Resolution(None, "its game was not found and the core is not known")
