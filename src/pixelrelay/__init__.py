"""PixelRelay: self-hosted save sync for retro handhelds."""

from importlib.metadata import PackageNotFoundError, version

try:
    __version__ = version("pixelrelay")
except PackageNotFoundError:  # running from a source tree that was never installed
    __version__ = "0+unknown"

__all__ = ["__version__"]
