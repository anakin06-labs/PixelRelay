"""A short name for the app exactly as it is now: the same for the same code, another after any change to it.

Results are kept with it, so a check passed on an earlier build is never counted for this one. It covers what the app is
made of (its code, its resources, its build files), not the checks or the documents.
"""
import hashlib, os, sys

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))


def build_id():
    total, files = hashlib.sha256(), []
    for part in ("android/app/src/main", "android/core/src/main"):
        for folder, _, names in os.walk(os.path.join(ROOT, part)):
            files += [os.path.join(folder, name) for name in names]
    # PixelRelay-Helper.exe is published with the app, in the same release: a change to it is a change to the release. Its sources
    # and what it carries count, and not what is built from them.
    helper = os.path.join(ROOT, "server", "windows", "helper")
    files += [os.path.join(helper, name) for name in sorted(os.listdir(helper)) if name.lower().endswith((".cs", ".cmd", ".ico", ".manifest", ".yml"))]
    files += [os.path.join(helper, "fonts", name) for name in sorted(os.listdir(os.path.join(helper, "fonts")))] + [os.path.join(ROOT, "server", "romm-version.txt")]
    for name in ("android/build.gradle.kts", "android/settings.gradle.kts", "android/gradle.properties", "android/app/build.gradle.kts",
                 "android/core/build.gradle.kts", "android/app/proguard-rules.pro", "android/gradle/libs.versions.toml"):
        if os.path.isfile(os.path.join(ROOT, name)):
            files.append(os.path.join(ROOT, name))
    for path in sorted(files, key=lambda p: os.path.relpath(p, ROOT).replace("\\", "/")):
        data = open(path, "rb").read()
        # Line endings differ between computers for the same code.
        if b"\0" not in data:
            data = data.replace(b"\r\n", b"\n")
        total.update(os.path.relpath(path, ROOT).replace("\\", "/").encode() + b"\0" + hashlib.sha256(data).digest())
    return total.hexdigest()[:12]


if __name__ == "__main__":
    print(build_id())
