import os
from datetime import datetime

from pixelrelay import conflicts


def test_parses_a_conflict_name_with_an_extension():
    parsed = conflicts.parse_conflict_name("Game.sync-conflict-20261211-153000-ABCDEF2.srm")
    assert parsed.original_name == "Game.srm"
    assert parsed.stamp == datetime(2026, 12, 11, 15, 30, 0)
    assert parsed.device == "ABCDEF2"


def test_parses_a_minui_style_name_with_two_extensions():
    parsed = conflicts.parse_conflict_name("Game.gba.sync-conflict-20261211-153000-ABCDEF2.sav")
    assert parsed.original_name == "Game.gba.sav"


def test_parses_a_name_without_an_extension():
    parsed = conflicts.parse_conflict_name("Mcd001.sync-conflict-20261211-153000-ABCDEF2")
    assert parsed.original_name == "Mcd001"


def test_ordinary_and_malformed_names_are_ignored():
    assert conflicts.parse_conflict_name("Game.srm") is None
    assert conflicts.parse_conflict_name("Game.sync-conflict-notes.srm") is None
    assert conflicts.parse_conflict_name("Game.sync-conflict-20261341-153000-ABCDEF2.srm") is None


def test_conflicts_are_compared_by_content_not_by_time(tmp_path):
    system = tmp_path / "gba"
    system.mkdir()

    same = system / "Same.srm"
    same.write_bytes(b"save-A")
    same_copy = system / "Same.sync-conflict-20261211-153000-ABCDEF2.srm"
    same_copy.write_bytes(b"save-A")
    # A much newer timestamp on an identical copy must not make it "different".
    os.utime(same_copy, (2_000_000_000, 2_000_000_000))

    changed = system / "Changed.srm"
    changed.write_bytes(b"save-A")
    changed_copy = system / "Changed.sync-conflict-20261211-153000-ABCDEF2.srm"
    changed_copy.write_bytes(b"save-B")
    # Identical timestamps on different content must not make it "identical".
    os.utime(changed, (1_700_000_000, 1_700_000_000))
    os.utime(changed_copy, (1_700_000_000, 1_700_000_000))

    orphan_copy = system / "Gone.sync-conflict-20261211-153000-ABCDEF2.srm"
    orphan_copy.write_bytes(b"save-C")

    found = {copy.path.name: copy for copy in conflicts.find_conflicts(tmp_path)}

    assert found[same_copy.name].status == conflicts.IDENTICAL
    assert found[changed_copy.name].status == conflicts.DIFFERENT
    assert found[orphan_copy.name].status == conflicts.ORPHAN
    assert found[changed_copy.name].original == changed
    assert len(found) == 3


def test_finding_conflicts_changes_nothing(tmp_path):
    original = tmp_path / "Game.srm"
    original.write_bytes(b"one")
    copy = tmp_path / "Game.sync-conflict-20261211-153000-ABCDEF2.srm"
    copy.write_bytes(b"two")

    conflicts.find_conflicts(tmp_path)

    assert sorted(p.name for p in tmp_path.iterdir()) == sorted([original.name, copy.name])
    assert original.read_bytes() == b"one"
    assert copy.read_bytes() == b"two"


def test_a_folder_without_conflicts_gives_an_empty_list(tmp_path):
    (tmp_path / "Game.srm").write_bytes(b"one")
    assert conflicts.find_conflicts(tmp_path) == []
