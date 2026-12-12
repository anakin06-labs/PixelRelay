"""Find Syncthing conflict copies of saves and compare them by content.

When two devices change the same file between syncs, Syncthing keeps one
version under the original name and renames the other to
``<name>.sync-conflict-<date>-<time>-<device>.<ext>``. Handhelds often have no
reliable clock, so this module never trusts file times: a conflict copy is
compared with the kept file by SHA-256 hash only.

Nothing here deletes or renames files. It only reports.
"""

from __future__ import annotations

import hashlib
import re
from dataclasses import dataclass
from datetime import datetime
from pathlib import Path

_CONFLICT_NAME = re.compile(
    r"^(?P<stem>.+)\.sync-conflict-(?P<date>\d{8})-(?P<time>\d{6})-(?P<device>[A-Z2-7]{7})"
    r"(?P<ext>\.[^.]+)?$"
)

IDENTICAL = "identical"
DIFFERENT = "different"
ORPHAN = "orphan"


@dataclass(frozen=True)
class ConflictName:
    """The parts of a conflict copy's file name."""

    original_name: str
    stamp: datetime
    device: str


@dataclass(frozen=True)
class ConflictCopy:
    """One conflict copy and how it compares with the file Syncthing kept.

    ``status`` is ``identical`` when both files have the same content,
    ``different`` when they do not, and ``orphan`` when the kept file is gone.
    ``stamp`` is the time Syncthing put in the name, as reported by a device
    clock; it is shown to the user but never used to pick a winner.
    """

    path: Path
    original: Path
    stamp: datetime
    device: str
    status: str


def parse_conflict_name(name: str) -> ConflictName | None:
    """Split a Syncthing conflict file name, or return None for any other name."""
    match = _CONFLICT_NAME.match(name)
    if match is None:
        return None
    try:
        stamp = datetime.strptime(match["date"] + match["time"], "%Y%m%d%H%M%S")
    except ValueError:
        return None
    return ConflictName(
        original_name=match["stem"] + (match["ext"] or ""),
        stamp=stamp,
        device=match["device"],
    )


def file_hash(path: Path) -> str:
    """Return the SHA-256 hash of a file's content."""
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def find_conflicts(folder: Path) -> list[ConflictCopy]:
    """List every conflict copy under ``folder``, sorted by path."""
    copies: list[ConflictCopy] = []
    hashes: dict[Path, str] = {}

    def cached_hash(path: Path) -> str:
        if path not in hashes:
            hashes[path] = file_hash(path)
        return hashes[path]

    for path in sorted(folder.rglob("*.sync-conflict-*")):
        if not path.is_file():
            continue
        parsed = parse_conflict_name(path.name)
        if parsed is None:
            continue
        original = path.with_name(parsed.original_name)
        if not original.is_file():
            status = ORPHAN
        elif cached_hash(original) == cached_hash(path):
            status = IDENTICAL
        else:
            status = DIFFERENT
        copies.append(
            ConflictCopy(
                path=path,
                original=original,
                stamp=parsed.stamp,
                device=parsed.device,
                status=status,
            )
        )
    return copies
