import os
from datetime import datetime, timedelta, timezone

import pytest

from pixelrelay import hub
from pixelrelay.hub import Hub, Settings

GAME = ("gba", "Emerald", ".srm")


def save(seed: int, size: int = 4096, change_from: bytes | None = None, share: float = 0.1) -> bytes:
    """Make save contents. With ``change_from``, alter only ``share`` of it, like normal play."""
    if change_from is None:
        return bytes((seed * 31 + i * 7) % 251 + 1 for i in range(size))
    data = bytearray(change_from)
    for i in range(int(len(data) * share)):
        data[i] = (data[i] + seed) % 251 + 1
    return bytes(data)


class Clock:
    def __init__(self):
        self.now = datetime(2026, 12, 12, 9, 0, 0, tzinfo=timezone.utc)

    def __call__(self):
        self.now += timedelta(seconds=1)
        return self.now


@pytest.fixture
def box(tmp_path):
    return Hub(tmp_path / "hub", clock=Clock())


def test_first_save_becomes_current_and_is_in_history(box, tmp_path):
    v1 = save(1)
    assert box.receive("alpha", *GAME, v1).status == hub.FIRST
    assert (tmp_path / "hub" / "Saves" / "gba" / "Emerald.srm").read_bytes() == v1
    assert [v["hash"] for v in box.versions("gba", "Emerald")] == [hub.content_hash(v1)]


def test_normal_progress_on_one_device_is_accepted_and_reaches_the_other(box):
    v1 = save(1)
    box.receive("alpha", *GAME, v1)
    box.receive("beta", *GAME, v1)
    v2 = save(2, change_from=v1)
    assert box.receive("alpha", *GAME, v2).status == hub.ACCEPTED
    assert box.current("gba", "Emerald") == hub.content_hash(v2)
    assert box.to_send("beta") == [("gba/Emerald", hub.content_hash(v2))]
    assert box.to_send("alpha") == []
    # The other device still reporting its old copy is not a change.
    assert box.receive("beta", *GAME, v1).status == hub.BEHIND


def test_file_time_plays_no_part(box, tmp_path):
    v1 = save(1)
    box.receive("alpha", *GAME, v1)
    box.receive("beta", *GAME, v1)
    v2 = save(2, change_from=v1)
    box.receive("alpha", *GAME, v2)
    current_file = tmp_path / "hub" / "Saves" / "gba" / "Emerald.srm"
    os.utime(current_file, (1_000_000_000, 1_000_000_000))  # make the current file look ancient
    # beta's stale copy must still not win, however old the current file looks.
    assert box.receive("beta", *GAME, v1).status == hub.BEHIND
    assert box.current("gba", "Emerald") == hub.content_hash(v2)


def test_two_devices_changing_the_same_save_is_held_never_auto_resolved(box):
    v1 = save(1)
    box.receive("alpha", *GAME, v1)
    box.receive("beta", *GAME, v1)
    alpha = save(2, change_from=v1)
    beta = save(3, change_from=v1)
    box.receive("alpha", *GAME, alpha)
    outcome = box.receive("beta", *GAME, beta)
    assert outcome.status == hub.HELD
    assert "another device changed this save" in outcome.reasons[0]
    assert box.current("gba", "Emerald") == hub.content_hash(alpha)
    # While held: nothing is sent to the device whose change is waiting.
    assert box.to_send("beta") == []
    # Both branches are in history.
    assert {v["hash"] for v in box.versions("gba", "Emerald")} >= {
        hub.content_hash(alpha),
        hub.content_hash(beta),
    }


def test_an_accidental_new_game_is_held_even_though_it_is_the_newest_file(box):
    v1 = save(1)
    box.receive("alpha", *GAME, v1)
    restart = save(99)  # completely different content, same size: a fresh game
    outcome = box.receive("alpha", *GAME, restart)
    assert outcome.status == hub.HELD
    assert "changed in one step" in outcome.reasons[0]
    assert box.current("gba", "Emerald") == hub.content_hash(v1)


def test_a_blanked_or_shrunken_save_is_held(box):
    v1 = save(1)
    box.receive("alpha", *GAME, v1)
    blank = box.receive("alpha", *GAME, b"\xff" * 4096)
    assert blank.status == hub.HELD
    assert any("blank" in reason for reason in blank.reasons)
    shrunk = box.receive("alpha", *GAME, v1[:1000])
    assert shrunk.status == hub.HELD
    assert any("shrank" in reason for reason in shrunk.reasons)


def test_going_back_to_an_earlier_save_is_held(box):
    v1 = save(1)
    box.receive("alpha", *GAME, v1)
    v2 = save(2, change_from=v1)
    box.receive("alpha", *GAME, v2)
    outcome = box.receive("alpha", *GAME, v1)
    assert outcome.status == hub.HELD
    assert "earlier save" in outcome.reasons[0]


def test_the_same_held_change_is_not_queued_twice(box):
    v1 = save(1)
    box.receive("alpha", *GAME, v1)
    first = box.receive("alpha", *GAME, save(99))
    again = box.receive("alpha", *GAME, save(99))
    assert again.hold_id == first.hold_id
    assert len(box.held()) == 1


def test_choosing_the_new_save_makes_it_current_and_keeps_the_old_one(box):
    v1 = save(1)
    box.receive("alpha", *GAME, v1)
    held = box.receive("alpha", *GAME, save(99))
    assert box.decide(held.hold_id, hub.USE_NEW, seen_current=hub.content_hash(v1)).status == hub.ACCEPTED
    assert box.current("gba", "Emerald") == hub.content_hash(save(99))
    assert box.read_version("gba", "Emerald", hub.content_hash(v1)) == v1
    assert box.held() == []


def test_keeping_the_previous_save_waits_for_confirmation_before_sending_it_back(box):
    v1 = save(1)
    box.receive("alpha", *GAME, v1)
    held = box.receive("alpha", *GAME, save(99))
    box.decide(held.hold_id, hub.KEEP_PREVIOUS, seen_current=hub.content_hash(v1))
    assert box.current("gba", "Emerald") == hub.content_hash(v1)
    assert box.to_send("alpha") == []  # not until confirmed on the device
    box.confirm_return("alpha", "gba", "Emerald")
    assert box.to_send("alpha") == [("gba/Emerald", hub.content_hash(v1))]
    # The rejected save is still in history.
    assert box.read_version("gba", "Emerald", hub.content_hash(save(99))) == save(99)


def test_send_back_without_confirmation_is_a_setting(tmp_path):
    box = Hub(tmp_path / "hub", settings=Settings(return_needs_confirmation=False), clock=Clock())
    v1 = save(1)
    box.receive("alpha", *GAME, v1)
    held = box.receive("alpha", *GAME, save(99))
    box.decide(held.hold_id, hub.KEEP_PREVIOUS, seen_current=hub.content_hash(v1))
    assert box.to_send("alpha") == [("gba/Emerald", hub.content_hash(v1))]


def test_a_decision_is_not_applied_if_the_current_save_changed_meanwhile(box):
    v1 = save(1)
    box.receive("alpha", *GAME, v1)
    box.receive("beta", *GAME, v1)
    held = box.receive("alpha", *GAME, save(99))
    seen = box.current("gba", "Emerald")
    v2 = save(2, change_from=v1)
    box.receive("beta", *GAME, v2)  # another device syncs while the user is deciding
    outcome = box.decide(held.hold_id, hub.USE_NEW, seen_current=seen)
    assert outcome.status == hub.STALE
    assert box.current("gba", "Emerald") == hub.content_hash(v2)
    assert len(box.held()) == 1


def test_a_remembered_rule_settles_later_clashes_but_not_restarts(box):
    v1 = save(1)
    box.receive("alpha", *GAME, v1)
    box.receive("beta", *GAME, v1)
    box.receive("beta", *GAME, save(2, change_from=v1))
    clash = box.receive("alpha", *GAME, save(3, change_from=v1))
    box.decide(clash.hold_id, hub.USE_NEW, seen_current=box.current("gba", "Emerald"), remember=True)
    assert box.rules() == {"gba/Emerald": "alpha"}

    # Next clash: beta moves on from its old copy, alpha moves on from the current one.
    now = box.read_version("gba", "Emerald", box.current("gba", "Emerald"))
    box.delivered("beta", "gba", "Emerald", box.current("gba", "Emerald"))
    box.receive("beta", *GAME, save(4, change_from=now))
    again = box.receive("alpha", *GAME, save(5, change_from=now))
    assert again.status == hub.ACCEPTED
    assert "remembered rule" in again.reasons[0]
    history = {v["hash"] for v in box.versions("gba", "Emerald")}
    assert hub.content_hash(save(4, change_from=now)) in history  # the losing branch is kept

    # The rule does not wave through something that looks like a restart.
    assert box.receive("alpha", *GAME, save(77)).status == hub.HELD

    box.clear_rule("gba", "Emerald")
    assert box.rules() == {}


def test_restoring_an_old_version_is_recorded_and_can_be_undone(box):
    v1 = save(1)
    box.receive("alpha", *GAME, v1)
    v2 = save(2, change_from=v1)
    box.receive("alpha", *GAME, v2)
    h1, h2 = hub.content_hash(v1), hub.content_hash(v2)
    assert box.restore("gba", "Emerald", h1, seen_current=h2).status == hub.ACCEPTED
    assert box.current("gba", "Emerald") == h1
    assert box.restore("gba", "Emerald", h2, seen_current=h1).status == hub.ACCEPTED
    assert box.current("gba", "Emerald") == h2
    assert box.restore("gba", "Emerald", h1, seen_current=h1).status == hub.STALE


def test_state_survives_a_restart(tmp_path):
    first = Hub(tmp_path / "hub", clock=Clock())
    v1 = save(1)
    first.receive("alpha", *GAME, v1)
    held = first.receive("alpha", *GAME, save(99))
    second = Hub(tmp_path / "hub", clock=Clock())
    assert second.current("gba", "Emerald") == hub.content_hash(v1)
    assert [item["id"] for item in second.held()] == [held.hold_id]


def test_history_is_never_pruned_and_a_large_history_warns(tmp_path):
    box = Hub(tmp_path / "hub", settings=Settings(history_warn_bytes=10_000), clock=Clock())
    data = save(1)
    box.receive("alpha", *GAME, data)
    for seed in range(2, 6):
        data = save(seed, change_from=data)
        box.receive("alpha", *GAME, data)
    assert len(box.versions("gba", "Emerald")) == 5
    assert len(list((tmp_path / "hub" / "History" / "gba" / "Emerald").iterdir())) == 5
    assert "Nothing is deleted automatically" in box.warnings()[0]


def test_awkward_game_names_are_stored_safely(box, tmp_path):
    box.receive("alpha", "ps1", "Game: The Sequel? (USA)", ".srm", save(1))
    assert (tmp_path / "hub" / "Saves" / "ps1" / "Game_ The Sequel_ (USA).srm").is_file()


def test_a_restore_reaches_a_handheld_only_after_it_is_confirmed_there(box):
    v1 = save(1)
    box.receive("alpha", *GAME, v1)
    box.receive("beta", *GAME, v1)
    v2 = save(2, change_from=v1)
    box.receive("alpha", *GAME, v2)
    box.delivered("beta", "gba", "Emerald", hub.content_hash(v2))
    h1, h2 = hub.content_hash(v1), hub.content_hash(v2)
    box.restore("gba", "Emerald", h1, seen_current=h2)
    assert box.to_send("alpha") == []
    assert box.to_send("beta") == []
    box.confirm_return("beta", "gba", "Emerald")
    assert box.to_send("beta") == [("gba/Emerald", h1)]
    assert box.to_send("alpha") == []
    box.delivered("beta", "gba", "Emerald", h1)
    assert box.to_send("beta") == []
