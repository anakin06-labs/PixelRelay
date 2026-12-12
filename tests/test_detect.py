import pytest

from pixelrelay import detect, emulator_map

ANDROID_CFG = "storage/emulated/0/Android/data/com.retroarch.aarch64/files/retroarch.cfg"


@pytest.fixture(scope="module")
def emap():
    return emulator_map.load()


def write(root, path, text=""):
    target = root.joinpath(*path.split("/"))
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(text, encoding="utf-8")
    return target


# --- settings files ---------------------------------------------------------


def test_parse_settings_handles_quotes_comments_and_bare_values():
    text = '# comment\nsavefile_directory = "/storage/emulated/0/RetroArch/saves"\nsaveFormat=3\n\nbroken line\n'
    assert detect.parse_settings(text) == {
        "savefile_directory": "/storage/emulated/0/RetroArch/saves",
        "saveFormat": "3",
    }


# --- folder names -----------------------------------------------------------


@pytest.mark.parametrize(
    ("folder", "system"),
    [
        ("gba", "gba"),
        ("GBA", "gba"),
        ("Game Boy Advance", "gba"),
        ("Game Boy Advance (GBA)", "gba"),
        ("Game Boy Advance (MGBA)", "gba"),
        ("Super Nintendo Entertainment System (SFC)", "snes"),
        ("Sega Genesis (MD)", "genesis"),
        ("Sony PlayStation (PS)", "ps1"),
        ("psx", "ps1"),
        ("My Favourites", None),
    ],
)
def test_folder_names_map_to_systems(emap, folder, system):
    assert emap.system_for_folder(folder) == system


def test_save_folder_tag_follows_the_last_brackets():
    assert detect.save_folder_tag("Game Boy Advance (GBA)") == "GBA"
    assert detect.save_folder_tag("Hacks (USA) (GBA)") == "GBA"
    assert detect.save_folder_tag("Homebrew") == "Homebrew"


# --- RetroArch on Android ---------------------------------------------------


@pytest.mark.parametrize(
    ("by_core", "by_content", "layout_id"),
    [
        ("true", "false", "retroarch-android-by-core"),
        ("false", "false", "retroarch-android-flat"),
        ("false", "true", "retroarch-android-by-content"),
        ("true", "true", "retroarch-android-by-content-and-core"),
    ],
)
def test_retroarch_layout_follows_the_sort_settings(emap, tmp_path, by_core, by_content, layout_id):
    write(
        tmp_path,
        ANDROID_CFG,
        'savefile_directory = "/storage/emulated/0/RetroArch/saves"\n'
        f'sort_savefiles_enable = "{by_core}"\n'
        f'sort_savefiles_by_content_enable = "{by_content}"\n'
        'savefiles_in_content_dir = "false"\n',
    )
    found = detect.detect_retroarch_android(emap, detect.LocalProbe(tmp_path))
    assert found.layout.id == layout_id
    assert found.save_dir == "/storage/emulated/0/RetroArch/saves"
    assert found.syncable is True
    assert found.questions == []


def test_retroarch_missing_keys_fall_back_to_its_defaults_and_say_so(emap, tmp_path):
    write(tmp_path, ANDROID_CFG, 'savefile_directory = "/storage/emulated/0/RetroArch/saves"\n')
    found = detect.detect_retroarch_android(emap, detect.LocalProbe(tmp_path))
    assert found.layout.id == "retroarch-android-by-core"
    assert any("sort_savefiles_enable is not set" in line for line in found.evidence)


def test_retroarch_saves_in_android_data_are_flagged_as_not_syncable(emap, tmp_path):
    write(
        tmp_path,
        ANDROID_CFG,
        'savefile_directory = "/storage/emulated/0/Android/data/com.retroarch.aarch64/files/RetroArch/saves"\n',
    )
    found = detect.detect_retroarch_android(emap, detect.LocalProbe(tmp_path))
    assert found.syncable is False
    assert found.layout.id == "retroarch-android-play-store"


def test_retroarch_saves_beside_roms_are_recognised(emap, tmp_path):
    write(tmp_path, ANDROID_CFG, 'savefiles_in_content_dir = "true"\n')
    found = detect.detect_retroarch_android(emap, detect.LocalProbe(tmp_path))
    assert found.layout.id == "retroarch-android-in-content-dir"


def test_retroarch_unset_save_folder_is_found_by_looking(emap, tmp_path):
    write(tmp_path, ANDROID_CFG, 'savefile_directory = "default"\n')
    write(tmp_path, "storage/emulated/0/RetroArch/saves/mGBA/Game.srm")
    found = detect.detect_retroarch_android(emap, detect.LocalProbe(tmp_path))
    assert found.save_dir == "/storage/emulated/0/RetroArch/saves"
    assert found.questions == []


def test_retroarch_asks_only_when_it_cannot_tell_and_says_what_it_found(emap, tmp_path):
    missing = detect.detect_retroarch_android(emap, detect.LocalProbe(tmp_path))
    assert missing.layout is None
    assert "was not found" in missing.questions[0]
    assert "retroarch.cfg" in missing.questions[0]

    write(tmp_path, ANDROID_CFG, "")
    undecided = detect.detect_retroarch_android(emap, detect.LocalProbe(tmp_path))
    assert "no saves folder was found" in undecided.questions[0]


# --- NextUI -----------------------------------------------------------------


def test_nextui_reads_the_save_format_and_the_rom_folders(emap, tmp_path):
    write(tmp_path, ".userdata/shared/minuisettings.txt", "saveFormat=3\n")
    for folder in ("Game Boy Advance (GBA)", "Game Boy Advance (MGBA)", "Sony PlayStation (PS)", "Ports (PORTS)"):
        (tmp_path / "Roms" / folder).mkdir(parents=True)
    found = detect.detect_nextui(emap, detect.LocalProbe(tmp_path))
    assert found.layout.id == "nextui-retroarch-uncompressed"
    assert found.system_folders == {"gba": ["GBA", "MGBA"], "ps1": ["PS"]}
    assert found.unknown_folders == ["Ports (PORTS)"]
    assert found.questions == []


def test_nextui_without_a_settings_file_uses_its_default(emap, tmp_path):
    (tmp_path / "Roms").mkdir()
    found = detect.detect_nextui(emap, detect.LocalProbe(tmp_path))
    assert found.layout.id == "nextui-minui-format"


def test_nextui_reports_an_unknown_save_format(emap, tmp_path):
    write(tmp_path, ".userdata/shared/minuisettings.txt", "saveFormat=9\n")
    (tmp_path / "Roms").mkdir()
    found = detect.detect_nextui(emap, detect.LocalProbe(tmp_path))
    assert found.layout is None
    assert "unknown value, 9" in found.questions[0]


# --- which system a save belongs to -----------------------------------------


def test_a_per_core_save_is_resolved_from_its_game_not_its_core(emap, tmp_path):
    # One core (mGBA) can hold saves for GB, GBC and GBA games.
    write(tmp_path, "roms/gba/Advance Game.gba")
    write(tmp_path, "roms/Game Boy Color/Colour Game.gbc")
    write(tmp_path, "roms/misc/Loose Game.gb")
    index = detect.index_roms(emap, detect.LocalProbe(tmp_path), ["roms"])
    assert index.system_for("Advance Game") == "gba"
    assert index.system_for("Colour Game") == "gbc"
    assert index.system_for("Loose Game") == "gb"  # folder unknown, extension decides
    assert index.system_for("Never Seen") is None


def test_a_game_name_under_two_systems_is_left_undecided(emap, tmp_path):
    write(tmp_path, "roms/gb/Twin.gb")
    write(tmp_path, "roms/gbc/Twin.gbc")
    index = detect.index_roms(emap, detect.LocalProbe(tmp_path), ["roms"])
    assert index.system_for("Twin") is None
    assert index.candidates("Twin") == ["gb", "gbc"]


def test_an_ambiguous_extension_in_an_unknown_folder_is_not_guessed(emap, tmp_path):
    write(tmp_path, "roms/stuff/Disc.chd")  # .chd is used by both ps1 and ps2
    index = detect.index_roms(emap, detect.LocalProbe(tmp_path), ["roms"])
    assert index.system_for("Disc") is None
    assert index.unknown_folders == ["roms/stuff"]


def test_a_name_shared_by_two_systems_is_settled_by_what_the_core_can_run(emap, tmp_path):
    write(tmp_path, "roms/gba/Fighter.gba")
    write(tmp_path, "roms/psx/Fighter.chd")
    index = detect.index_roms(emap, detect.LocalProbe(tmp_path), ["roms"])
    assert detect.resolve_save_system(emap, index, "Fighter", "Beetle PSX").system == "ps1"
    assert detect.resolve_save_system(emap, index, "Fighter", "mGBA").system == "gba"
    undecided = detect.resolve_save_system(emap, index, "Fighter")
    assert undecided.system is None
    assert undecided.candidates == ("gba", "ps1")


def test_a_save_whose_game_is_gone_is_placed_by_a_single_system_core_only(emap, tmp_path):
    (tmp_path / "roms").mkdir()
    index = detect.index_roms(emap, detect.LocalProbe(tmp_path), ["roms"])
    assert detect.resolve_save_system(emap, index, "Old Game", "Mesen").system == "nes"
    gambatte = detect.resolve_save_system(emap, index, "Old Game", "Gambatte")
    assert gambatte.system is None
    assert gambatte.candidates == ("gb", "gbc")
    assert detect.resolve_save_system(emap, index, "Old Game", "Mystery Core").system is None


def test_the_game_outranks_the_core(emap, tmp_path):
    # mGBA lists gba first, but this game is a Game Boy Color one.
    write(tmp_path, "roms/gbc/Colour Game.gbc")
    index = detect.index_roms(emap, detect.LocalProbe(tmp_path), ["roms"])
    assert detect.resolve_save_system(emap, index, "Colour Game", "mGBA").system == "gbc"


def test_retroarch_saves_on_an_sd_card_are_recognised(emap, tmp_path):
    write(
        tmp_path,
        ANDROID_CFG,
        'savefile_directory = "/storage/1A2B-3C4D/saves"\nsort_savefiles_enable = "true"\n',
    )
    found = detect.detect_retroarch_android(emap, detect.LocalProbe(tmp_path))
    assert found.layout.id == "retroarch-android-by-core"
    assert found.syncable is True
    assert found.questions == []
    assert any("SD card" in line for line in found.evidence)
