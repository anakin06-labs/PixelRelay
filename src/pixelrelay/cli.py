"""Command-line entry point for the PixelRelay Hub."""

import argparse

from pixelrelay import __version__


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        prog="pixelrelay",
        description="Self-hosted save sync for retro handhelds.",
    )
    parser.add_argument("--version", action="version", version=f"pixelrelay {__version__}")
    return parser


def main(argv: list[str] | None = None) -> int:
    parser = build_parser()
    parser.parse_args(argv)
    parser.print_help()
    return 0
