"""Load and check the emulator map.

The map is one JSON file, ``data/emulator_map.json``, described by
``data/emulator_map.schema.json``. It records where each emulator or handheld
firmware keeps in-game saves and how it names them. Save states are out of
scope.
"""

from __future__ import annotations

import json
import string
from dataclasses import dataclass, field
from importlib import resources
from typing import Any

DATA_FILE = "emulator_map.json"
SCHEMA_FILE = "emulator_map.schema.json"

PLACEHOLDERS = frozenset(
    {
        "rom_stem",
        "rom_name",
        "core",
        "content_dir",
        "system_folder",
        "game_id",
        "save_name",
        "card",
    }
)


class EmulatorMapError(ValueError):
    """The emulator map is inconsistent."""


@dataclass(frozen=True)
class System:
    id: str
    name: str
    rom_extensions: tuple[str, ...]


@dataclass(frozen=True)
class Layout:
    id: str
    platform: str
    summary: str
    default: bool
    root_base: str
    save_root: str
    root_configurable: bool
    path_pattern: str
    save_kind: str
    verification: str
    sources: tuple[str, ...]
    settings: dict[str, str] = field(default_factory=dict)
    systems: tuple[str, ...] = ()
    system_folders: dict[str, str] = field(default_factory=dict)
    exclude: tuple[str, ...] = ()
    tested_on: tuple[str, ...] = ()
    notes: str = ""

    @property
    def placeholders(self) -> frozenset[str]:
        return frozenset(_placeholders(self.path_pattern))

    def save_path(self, *, system: str | None = None, **values: str) -> str:
        """Return the path of one save below ``save_root``.

        ``system`` is a system id; it fills ``{system_folder}`` from
        ``system_folders``. Other placeholders are passed by name.
        """
        if "system_folder" in self.placeholders:
            if system is None:
                raise EmulatorMapError(f"{self.id}: a system is needed to build the path")
            if system not in self.system_folders:
                raise EmulatorMapError(f"{self.id}: no folder known for system '{system}'")
            values["system_folder"] = self.system_folders[system]
        missing = self.placeholders - values.keys()
        if missing:
            raise EmulatorMapError(f"{self.id}: missing values for {sorted(missing)}")
        return self.path_pattern.format(**values)


@dataclass(frozen=True)
class Emulator:
    id: str
    name: str
    kind: str
    homepage: str
    licence: str
    layouts: tuple[Layout, ...]
    notes: str = ""

    def default_layout(self, platform: str) -> Layout | None:
        for layout in self.layouts:
            if layout.platform == platform and layout.default:
                return layout
        return None


@dataclass(frozen=True)
class EmulatorMap:
    systems: dict[str, System]
    emulators: dict[str, Emulator]

    def layout(self, layout_id: str) -> Layout:
        for emulator in self.emulators.values():
            for layout in emulator.layouts:
                if layout.id == layout_id:
                    return layout
        raise KeyError(layout_id)


def _placeholders(pattern: str) -> list[str]:
    return [name for _, name, _, _ in string.Formatter().parse(pattern) if name is not None]


def read_raw(name: str = DATA_FILE) -> dict[str, Any]:
    """Return a bundled JSON file as plain data."""
    text = resources.files("pixelrelay.data").joinpath(name).read_text(encoding="utf-8")
    return json.loads(text)


def find_problems(raw: dict[str, Any]) -> list[str]:
    """Return the consistency problems the JSON Schema cannot express."""
    problems: list[str] = []

    system_ids = [system["id"] for system in raw["systems"]]
    for duplicate in _duplicates(system_ids):
        problems.append(f"system id '{duplicate}' is used more than once")
    known_systems = set(system_ids)

    emulator_ids = [emulator["id"] for emulator in raw["emulators"]]
    for duplicate in _duplicates(emulator_ids):
        problems.append(f"emulator id '{duplicate}' is used more than once")

    layout_ids = [layout["id"] for emulator in raw["emulators"] for layout in emulator["layouts"]]
    for duplicate in _duplicates(layout_ids):
        problems.append(f"layout id '{duplicate}' is used more than once")

    for emulator in raw["emulators"]:
        defaults: dict[str, int] = {}
        for layout in emulator["layouts"]:
            where = f"{emulator['id']}/{layout['id']}"
            if layout["default"]:
                defaults[layout["platform"]] = defaults.get(layout["platform"], 0) + 1

            names = _placeholders(layout["path_pattern"])
            for name in names:
                if name not in PLACEHOLDERS:
                    problems.append(f"{where}: unknown placeholder '{{{name}}}'")
            folders = layout.get("system_folders", {})
            if "system_folder" in names and not folders:
                problems.append(f"{where}: uses {{system_folder}} but has no system_folders")
            if folders and "system_folder" not in names:
                problems.append(f"{where}: has system_folders but never uses {{system_folder}}")

            for system_id in list(folders) + list(layout.get("systems", [])):
                if system_id not in known_systems:
                    problems.append(f"{where}: unknown system '{system_id}'")

            for value in (layout["save_root"], layout["path_pattern"]):
                if "\\" in value:
                    problems.append(f"{where}: use forward slashes in '{value}'")
            if layout["root_base"] != "absolute" and layout["save_root"].startswith("/"):
                problems.append(f"{where}: save_root must be relative to {layout['root_base']}")
            if layout["root_base"] == "absolute" and not layout["save_root"].startswith("/"):
                problems.append(f"{where}: an absolute save_root must start with '/'")
            if layout["path_pattern"].startswith("/"):
                problems.append(f"{where}: path_pattern must be relative to save_root")

            if layout["verification"] != "unverified" and not layout["sources"]:
                problems.append(f"{where}: a verified layout needs at least one source")

        for platform, count in defaults.items():
            if count > 1:
                problems.append(f"{emulator['id']}: {count} default layouts for {platform}")

    return problems


def _duplicates(values: list[str]) -> list[str]:
    seen: set[str] = set()
    duplicates: list[str] = []
    for value in values:
        if value in seen and value not in duplicates:
            duplicates.append(value)
        seen.add(value)
    return duplicates


def parse(raw: dict[str, Any]) -> EmulatorMap:
    """Turn plain data into an :class:`EmulatorMap`, refusing inconsistent data."""
    problems = find_problems(raw)
    if problems:
        raise EmulatorMapError("; ".join(problems))

    systems = {
        item["id"]: System(item["id"], item["name"], tuple(item["rom_extensions"]))
        for item in raw["systems"]
    }
    emulators = {}
    for item in raw["emulators"]:
        layouts = tuple(
            Layout(
                id=layout["id"],
                platform=layout["platform"],
                summary=layout["summary"],
                default=layout["default"],
                root_base=layout["root_base"],
                save_root=layout["save_root"],
                root_configurable=layout["root_configurable"],
                path_pattern=layout["path_pattern"],
                save_kind=layout["save_kind"],
                verification=layout["verification"],
                sources=tuple(layout["sources"]),
                settings=dict(layout.get("settings", {})),
                systems=tuple(layout.get("systems", ())),
                system_folders=dict(layout.get("system_folders", {})),
                exclude=tuple(layout.get("exclude", ())),
                tested_on=tuple(layout.get("tested_on", ())),
                notes=layout.get("notes", ""),
            )
            for layout in item["layouts"]
        )
        emulators[item["id"]] = Emulator(
            id=item["id"],
            name=item["name"],
            kind=item["kind"],
            homepage=item["homepage"],
            licence=item["licence"],
            layouts=layouts,
            notes=item.get("notes", ""),
        )
    return EmulatorMap(systems=systems, emulators=emulators)


def load() -> EmulatorMap:
    """Load the bundled emulator map."""
    return parse(read_raw())
