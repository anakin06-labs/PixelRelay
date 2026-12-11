import copy

import jsonschema
import pytest

from pixelrelay import emulator_map
from pixelrelay.emulator_map import EmulatorMapError

REQUIRED_EMULATORS = {
    "retroarch",
    "armsx2",
    "pokedaisy",
    "ppsspp",
    "nextui",
    "minui",
    "knulli",
    "muos",
}


@pytest.fixture(scope="module")
def raw():
    return emulator_map.read_raw()


@pytest.fixture(scope="module")
def loaded():
    return emulator_map.load()


def minimal_map():
    return {
        "schema_version": 1,
        "systems": [{"id": "gba", "name": "Game Boy Advance", "rom_extensions": ["gba"]}],
        "emulators": [
            {
                "id": "example",
                "name": "Example",
                "kind": "emulator",
                "homepage": "https://example.invalid",
                "licence": "unknown",
                "layouts": [
                    {
                        "id": "example-default",
                        "platform": "android",
                        "summary": "One file per game.",
                        "default": True,
                        "root_base": "shared-storage",
                        "save_root": "Example/saves",
                        "root_configurable": True,
                        "path_pattern": "{system_folder}/{rom_stem}.srm",
                        "save_kind": "file",
                        "system_folders": {"gba": "GBA"},
                        "verification": "unverified",
                        "sources": [],
                    }
                ],
            }
        ],
    }


# --- the bundled data -------------------------------------------------------


def test_data_matches_schema(raw):
    schema = emulator_map.read_raw(emulator_map.SCHEMA_FILE)
    jsonschema.Draft202012Validator.check_schema(schema)
    jsonschema.validate(raw, schema, cls=jsonschema.Draft202012Validator)


def test_data_is_consistent(raw):
    assert emulator_map.find_problems(raw) == []


def test_every_planned_emulator_is_present(loaded):
    assert REQUIRED_EMULATORS <= loaded.emulators.keys()


def test_no_layout_keeps_saves_in_a_personal_path(raw):
    for emulator in raw["emulators"]:
        for layout in emulator["layouts"]:
            assert "/Users/" not in layout["save_root"]
            assert "/home/" not in layout["save_root"]


def test_minui_and_retroarch_name_the_same_save_differently(loaded):
    minui = loaded.emulators["minui"].default_layout("linux")
    retroarch = loaded.emulators["retroarch"].default_layout("android")
    assert minui.save_path(system="gba", rom_name="Game.gba") == "GBA/Game.gba.sav"
    assert retroarch.save_path(core="mGBA", rom_stem="Game") == "mGBA/Game.srm"


def test_nextui_can_be_set_to_retroarch_names(loaded):
    layout = loaded.layout("nextui-retroarch-uncompressed")
    assert layout.save_path(system="gba", rom_stem="Game") == "GBA/Game.srm"


def test_app_private_layouts_are_never_the_only_option_on_android(loaded):
    for emulator in loaded.emulators.values():
        android = [layout for layout in emulator.layouts if layout.platform == "android"]
        if android:
            assert any(layout.root_base != "app-private" for layout in android), emulator.id


# --- the checks themselves --------------------------------------------------


def test_minimal_map_is_accepted():
    parsed = emulator_map.parse(minimal_map())
    layout = parsed.layout("example-default")
    assert layout.save_path(system="gba", rom_stem="Game") == "GBA/Game.srm"


def test_duplicate_layout_id_is_reported():
    data = minimal_map()
    data["emulators"][0]["layouts"].append(copy.deepcopy(data["emulators"][0]["layouts"][0]))
    problems = emulator_map.find_problems(data)
    assert any("layout id 'example-default' is used more than once" in p for p in problems)
    assert any("2 default layouts for android" in p for p in problems)


def test_unknown_placeholder_is_reported():
    data = minimal_map()
    data["emulators"][0]["layouts"][0]["path_pattern"] = "{system_folder}/{title}.srm"
    assert any("unknown placeholder '{title}'" in p for p in emulator_map.find_problems(data))


def test_unknown_system_is_reported():
    data = minimal_map()
    data["emulators"][0]["layouts"][0]["system_folders"] = {"snes": "SFC"}
    assert any("unknown system 'snes'" in p for p in emulator_map.find_problems(data))


def test_system_folder_placeholder_needs_a_folder_table():
    data = minimal_map()
    del data["emulators"][0]["layouts"][0]["system_folders"]
    assert any("has no system_folders" in p for p in emulator_map.find_problems(data))


def test_verified_layout_needs_a_source():
    data = minimal_map()
    data["emulators"][0]["layouts"][0]["verification"] = "upstream-source"
    assert any("needs at least one source" in p for p in emulator_map.find_problems(data))


def test_backslashes_are_reported():
    data = minimal_map()
    data["emulators"][0]["layouts"][0]["save_root"] = "Example\\saves"
    assert any("use forward slashes" in p for p in emulator_map.find_problems(data))


def test_parse_refuses_inconsistent_data():
    data = minimal_map()
    data["emulators"][0]["layouts"][0]["path_pattern"] = "{nope}.srm"
    with pytest.raises(EmulatorMapError):
        emulator_map.parse(data)


def test_save_path_reports_missing_values():
    layout = emulator_map.parse(minimal_map()).layout("example-default")
    with pytest.raises(EmulatorMapError):
        layout.save_path(system="gba")
    with pytest.raises(EmulatorMapError):
        layout.save_path(rom_stem="Game")
