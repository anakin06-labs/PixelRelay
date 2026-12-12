"""The Hub's record of every save: what is current, what came before, and
whether a change may spread to other devices.

Rules this module keeps:

* File time never decides which save wins. A device's change is judged by
  lineage: which version the device last shared with the Hub.
* Every version is stored in history before anything else happens, and
  nothing is ever removed from history here.
* A change that clashes with another device, goes back to an older save, or
  looks like a restart is held for the user. It is not spread and not
  discarded.
* A decision is applied only if the save the user looked at is still the
  current one.

This module works on save contents under a canonical name
(``<system>/<game>``). Reading device folders and translating their folder
and file names happens elsewhere.
"""

from __future__ import annotations

import hashlib
import json
import os
import threading
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Callable

UNCHANGED = "unchanged"
BEHIND = "behind"
FIRST = "first"
ACCEPTED = "accepted"
HELD = "held"
STALE = "stale"

USE_NEW = "use-new"
KEEP_PREVIOUS = "keep-previous"

_UNSAFE = '<>:"/\\|?*'


@dataclass(frozen=True)
class Settings:
    """Tunable behaviour. The thresholds are first guesses, to be tuned on real saves."""

    # A change is "rewritten" when at least this share of the save differs.
    rewritten_share: float = 0.9
    # A save is "blank" when at least this share of it is 0x00 or 0xFF filler.
    blank_share: float = 0.98
    # A save "shrank" when it is smaller than this share of the previous size.
    shrink_share: float = 0.5
    # Saves smaller than this are not checked for rewriting; they change wholesale in normal play.
    min_checked_size: int = 512
    # History is never pruned. Past this size a warning is raised.
    history_warn_bytes: int = 2 * 1024**3
    # After "keep the previous save" or a restore, wait for confirmation on the device
    # before replacing its save.
    return_needs_confirmation: bool = True


@dataclass(frozen=True)
class Outcome:
    """What happened to a save a device sent, or to a decision."""

    status: str
    reasons: tuple[str, ...] = ()
    hold_id: str | None = None


class HubError(ValueError):
    pass


def content_hash(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def suspicious_reasons(previous: bytes, new: bytes, settings: Settings) -> list[str]:
    """Say why a change looks like a restart or a damaged save, if it does."""
    reasons: list[str] = []
    if previous and len(new) < len(previous) * settings.shrink_share:
        reasons.append(f"the save shrank from {len(previous)} to {len(new)} bytes")
    if new and _blank_share(new) >= settings.blank_share > _blank_share(previous or b"\x01"):
        reasons.append("the save is now almost entirely blank")
    if min(len(previous), len(new)) >= settings.min_checked_size:
        share = _changed_share(previous, new)
        if share >= settings.rewritten_share:
            reasons.append(f"{share:.0%} of the save changed in one step")
    return reasons


def _blank_share(data: bytes) -> float:
    return (data.count(0) + data.count(255)) / len(data)


def _changed_share(previous: bytes, new: bytes) -> float:
    longer = max(len(previous), len(new))
    differing = sum(a != b for a, b in zip(previous, new)) + abs(len(previous) - len(new))
    return differing / longer


def _safe(name: str) -> str:
    cleaned = "".join("_" if ch in _UNSAFE or ord(ch) < 32 else ch for ch in name).strip(" .")
    if not cleaned:
        raise HubError(f"'{name}' cannot be used as a name")
    return cleaned


class Hub:
    """Version history and hold-or-accept decisions for saves, stored under ``root``.

    Layout: ``Saves/<system>/<game><ext>`` is the current version,
    ``History/<system>/<game>/`` holds every version, ``state.json`` records
    lineage, held changes and remembered rules.
    """

    def __init__(
        self,
        root: Path,
        settings: Settings = Settings(),
        clock: Callable[[], datetime] = lambda: datetime.now(timezone.utc),
    ) -> None:
        self.root = root
        self.settings = settings
        self._clock = clock
        self._state_file = root / "state.json"
        self._state_lock = threading.Lock()
        self._game_locks: dict[str, threading.Lock] = {}
        self._state = {"games": {}, "next_hold": 1}
        if self._state_file.is_file():
            self._state = json.loads(self._state_file.read_text(encoding="utf-8"))

    # --- receiving a save from a device -------------------------------------

    def receive(self, device: str, system: str, game: str, ext: str, data: bytes) -> Outcome:
        """Record the save a device now has, and decide whether it becomes current."""
        key = f"{_safe(system)}/{_safe(game)}"
        new = content_hash(data)
        with self._lock_game(key):
            record = self._state["games"].get(key)
            if record is None:
                record = {"ext": ext, "current": None, "versions": [], "bases": {}, "held": [],
                          "rules": {}, "returns": {}}
                self._state["games"][key] = record
            known = {version["hash"] for version in record["versions"]}
            self._store_version(key, record, device, new, data)

            current = record["current"]
            base = record["bases"].get(device)
            if current is None:
                self._make_current(key, record, new)
                record["bases"][device] = new
                return self._done(Outcome(FIRST))
            if new == current:
                record["bases"][device] = new
                record["returns"].pop(device, None)
                return self._done(Outcome(UNCHANGED))
            if new == base:
                return self._done(Outcome(BEHIND))
            for held in record["held"]:
                if held["device"] == device and held["hash"] == new:
                    return self._done(Outcome(HELD, tuple(held["reasons"]), held["id"]))

            reasons: list[str] = []
            clash = False
            if new in known:
                reasons.append("this device went back to an earlier save")
            elif base != current:
                clash = True
                reasons.append(
                    "another device changed this save since this device last synced"
                    if base is not None
                    else "this device has its own save for a game the Hub already tracks"
                )
            else:
                reasons.extend(suspicious_reasons(self._read(key, record, current), data, self.settings))

            if clash and record["rules"].get("winner") == device:
                self._make_current(key, record, new)
                record["bases"][device] = new
                return self._done(Outcome(ACCEPTED, ("a remembered rule lets this device win",)))
            if not reasons:
                self._make_current(key, record, new)
                record["bases"][device] = new
                return self._done(Outcome(ACCEPTED))

            hold_id = f"h{self._state['next_hold']}"
            self._state["next_hold"] += 1
            record["held"].append(
                {"id": hold_id, "device": device, "hash": new, "reasons": reasons,
                 "received": self._clock().isoformat()}
            )
            return self._done(Outcome(HELD, tuple(reasons), hold_id))

    # --- deciding a held change ---------------------------------------------

    def held(self) -> list[dict]:
        """List held changes, each with the game, device, reasons and both versions."""
        found = []
        for key, record in self._state["games"].items():
            for item in record["held"]:
                found.append({**item, "game": key, "current": record["current"]})
        return found

    def decide(self, hold_id: str, choice: str, seen_current: str, remember: bool = False) -> Outcome:
        """Apply the user's choice for a held change.

        ``seen_current`` is the current version's hash as the user saw it. If
        the current version has changed since, nothing is applied and the
        outcome is ``stale`` so the new situation can be shown.
        """
        if choice not in (USE_NEW, KEEP_PREVIOUS):
            raise HubError(f"unknown choice '{choice}'")
        key, record, item = self._find_hold(hold_id)
        with self._lock_game(key):
            if record["current"] != seen_current:
                return Outcome(STALE, ("the current save changed while this was waiting",), hold_id)
            record["held"].remove(item)
            device = item["device"]
            if choice == USE_NEW:
                self._make_current(key, record, item["hash"])
                record["bases"][device] = item["hash"]
                if remember:
                    record["rules"]["winner"] = device
            else:
                record["returns"][device] = {
                    "confirmed": not self.settings.return_needs_confirmation
                }
            return self._done(Outcome(ACCEPTED))

    def confirm_return(self, device: str, system: str, game: str) -> None:
        """Record that the user agreed, on the device, to take the previous save back."""
        record = self._record(system, game)
        if device in record["returns"]:
            record["returns"][device]["confirmed"] = True
            self._save_state()

    # --- what a device should be sent ---------------------------------------

    def to_send(self, device: str) -> list[tuple[str, str]]:
        """List ``(game key, hash)`` for saves the device should be given.

        A device is sent the current version when it is simply behind. It is
        not sent anything for a game while its own change is held. When the
        current version would replace progress on the device (after "keep the
        previous save" or a restore), it is sent only once that has been
        confirmed on the device.
        """
        sending = []
        for key, record in self._state["games"].items():
            current = record["current"]
            if any(item["device"] == device for item in record["held"]):
                continue
            pending = record["returns"].get(device)
            if pending is not None:
                if pending["confirmed"]:
                    sending.append((key, current))
                continue
            base = record["bases"].get(device)
            if base is not None and base != current:
                sending.append((key, current))
        return sending

    def delivered(self, device: str, system: str, game: str, version: str) -> None:
        """Record that a device now holds a version the Hub sent it."""
        record = self._record(system, game)
        record["bases"][device] = version
        record["returns"].pop(device, None)
        self._save_state()

    # --- history, rules, warnings -------------------------------------------

    def versions(self, system: str, game: str) -> list[dict]:
        return list(self._record(system, game)["versions"])

    def current(self, system: str, game: str) -> str | None:
        return self._record(system, game)["current"]

    def read_version(self, system: str, game: str, version: str) -> bytes:
        key = f"{_safe(system)}/{_safe(game)}"
        return self._read(key, self._record(system, game), version)

    def restore(self, system: str, game: str, version: str, seen_current: str) -> Outcome:
        """Make an older version current again. The replaced one stays in history.

        Devices holding a different version are not sent the restored one
        until that is confirmed on each device.
        """
        key = f"{_safe(system)}/{_safe(game)}"
        record = self._record(system, game)
        with self._lock_game(key):
            if record["current"] != seen_current:
                return Outcome(STALE, ("the current save changed while this was waiting",))
            if version not in {item["hash"] for item in record["versions"]}:
                raise HubError("that version is not in this game's history")
            self._make_current(key, record, version)
            for device, base in record["bases"].items():
                if base != version:
                    record["returns"][device] = {
                        "confirmed": not self.settings.return_needs_confirmation
                    }
            return self._done(Outcome(ACCEPTED))

    def rules(self) -> dict[str, str]:
        """Return remembered rules as ``game key -> device that wins a clash``."""
        return {
            key: record["rules"]["winner"]
            for key, record in self._state["games"].items()
            if "winner" in record["rules"]
        }

    def clear_rule(self, system: str, game: str) -> None:
        self._record(system, game)["rules"].pop("winner", None)
        self._save_state()

    def warnings(self) -> list[str]:
        size = sum(
            version["size"] for record in self._state["games"].values() for version in record["versions"]
        )
        if size > self.settings.history_warn_bytes:
            return [f"Save history has grown to {size / 1024**3:.1f} GB. Nothing is deleted automatically."]
        return []

    # --- internals ----------------------------------------------------------

    def _lock_game(self, key: str) -> threading.Lock:
        with self._state_lock:
            return self._game_locks.setdefault(key, threading.Lock())

    def _record(self, system: str, game: str) -> dict:
        key = f"{_safe(system)}/{_safe(game)}"
        if key not in self._state["games"]:
            raise HubError(f"no save is tracked for {key}")
        return self._state["games"][key]

    def _find_hold(self, hold_id: str) -> tuple[str, dict, dict]:
        for key, record in self._state["games"].items():
            for item in record["held"]:
                if item["id"] == hold_id:
                    return key, record, item
        raise HubError(f"no held change '{hold_id}'")

    def _store_version(self, key: str, record: dict, device: str, version: str, data: bytes) -> None:
        if any(item["hash"] == version for item in record["versions"]):
            return
        stamp = self._clock().strftime("%Y%m%dT%H%M%S")
        name = f"{stamp}_{_safe(device)}_{version[:8]}{record['ext']}"
        folder = self.root / "History" / key
        folder.mkdir(parents=True, exist_ok=True)
        (folder / name).write_bytes(data)
        record["versions"].append(
            {"hash": version, "size": len(data), "device": device,
             "received": self._clock().isoformat(), "file": name}
        )

    def _read(self, key: str, record: dict, version: str) -> bytes:
        for item in record["versions"]:
            if item["hash"] == version:
                return (self.root / "History" / key / item["file"]).read_bytes()
        raise HubError("that version is not in this game's history")

    def _make_current(self, key: str, record: dict, version: str) -> None:
        target = self.root / "Saves" / (key + record["ext"])
        target.parent.mkdir(parents=True, exist_ok=True)
        _replace_file(target, self._read(key, record, version))
        record["current"] = version

    def _done(self, outcome: Outcome) -> Outcome:
        self._save_state()
        return outcome

    def _save_state(self) -> None:
        with self._state_lock:
            self.root.mkdir(parents=True, exist_ok=True)
            _replace_file(self._state_file, json.dumps(self._state, indent=2).encode("utf-8"))


def _replace_file(target: Path, data: bytes) -> None:
    """Write a file so that a crash leaves either the old content or the new, never half."""
    temporary = target.with_name(target.name + ".part")
    temporary.write_bytes(data)
    os.replace(temporary, target)
