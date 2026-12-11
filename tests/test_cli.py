import tomllib
from pathlib import Path

import pytest

import pixelrelay
from pixelrelay.cli import main


def test_version_matches_pyproject():
    pyproject = Path(__file__).resolve().parents[1] / "pyproject.toml"
    declared = tomllib.loads(pyproject.read_text(encoding="utf-8"))["project"]["version"]
    assert pixelrelay.__version__ == declared


def test_version_flag_prints_version(capsys):
    with pytest.raises(SystemExit) as exit_info:
        main(["--version"])
    assert exit_info.value.code == 0
    assert pixelrelay.__version__ in capsys.readouterr().out
