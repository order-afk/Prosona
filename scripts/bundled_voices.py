#!/usr/bin/env python3
"""
The voices that ship inside the Google Play bundle and Prosona-<tag>-with-voice.apk, never in git.

  scripts/bundled_voices.py fetch             download the pinned archives, stage voicepack/src/main/assets/voices/
  scripts/bundled_voices.py verify            the staged files are exactly those of voicepack/SHA256SUMS
  scripts/bundled_voices.py check FILE --voices bundled|none
                                              the same for a built .apk, .aab or bundletool .apks: every voice file is
                                              there and intact with .onnx stored, or no voice byte is there at all

Gradle runs `verify` before it packages voices, so a missing or altered file stops the build. An archive is taken from
the first source that has it, and its SHA-256 decides, so a mirror needs no trust:
  1. $PROSONA_VOICE_MIRROR/<archive>, when set   2. the sherpa-onnx release   3. our own copy (OWN_MIRROR)
"""

from __future__ import annotations

import argparse
import hashlib
import io
import os
import shutil
import sys
import tarfile
import urllib.request
import zipfile
from pathlib import Path, PurePosixPath
from typing import BinaryIO

ROOT = Path(__file__).resolve().parent.parent
PACK = ROOT / "voicepack"
ASSETS = PACK / "src/main/assets"
SUMS = PACK / "SHA256SUMS"

UPSTREAM = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models"
# A release of this repository that holds the same archives (see docs/bundled-voices.md). Its tag must not start with
# "v": release.yml runs on v* tags.
OWN_MIRROR = "https://github.com/order-afk/Prosona/releases/download/bundled-voices-1"

SUPERTONIC = "sherpa-onnx-supertonic-3-tts-int8-2026-05-11"
CORI = "vits-piper-en_GB-cori-medium"
NORMAN = "vits-piper-en_US-norman-medium"
ARCHIVES = {
    SUPERTONIC: "82fa96f91c4ef8abaae3a14a3f4153facf88bed821d1f7331cec2700f432c427",
    CORI: "49c9a5361bbdd95d7ca9687c4de11e5908481f65e7c7c368960df79949fdac2b",
    NORMAN: "1f32065d480abe9abc7c7f91442125d0b34c1cc065d1e600466cac408eabf3b8",
}
# Not needed on the phone.
SKIPPED = {f"{SUPERTONIC}/README.md"}
# Both Piper packs carry the same espeak-ng data: one copy ships. Not named espeak-ng-data, which the app's
# ignoreAssetsPatterns drops because the piper-phonemize AAR brings its own.
ESPEAK = "espeak-data"

# What a voice file looks like, whatever it is called: used to prove that the lightweight APK has none.
VOICE_NAMES = {"voice.bin", "unicode_indexer.bin", "tts.json", "phondata", "phonindex", "phontab"}


class VoiceError(Exception):
    pass


def sha256(stream: BinaryIO) -> str:
    digest = hashlib.sha256()
    while block := stream.read(1 << 20):
        digest.update(block)
    return digest.hexdigest()


def file_sha256(path: Path) -> str:
    with path.open("rb") as stream:
        return sha256(stream)


def read_sums(path: Path) -> dict[str, str]:
    """Path under assets/ -> SHA-256, from a sha256sum file."""
    sums = dict(reversed(line.split("  ", 1)) for line in path.read_text(encoding="utf-8").splitlines() if line)
    if not sums:
        raise VoiceError(f"{path} lists no files")
    return sums


# ------------------------------------------------------------------------------------------------------------- fetch


def download(name: str, digest: str, cache: Path) -> Path:
    target = cache / f"{name}.tar.bz2"
    if target.is_file() and file_sha256(target) == digest:
        return target
    cache.mkdir(parents=True, exist_ok=True)
    part = target.with_suffix(".part")
    errors = []
    for base in filter(None, (os.environ.get("PROSONA_VOICE_MIRROR", "").rstrip("/"), UPSTREAM, OWN_MIRROR)):
        url = f"{base}/{target.name}"
        try:
            print(f"downloading {url}", flush=True)
            with urllib.request.urlopen(url, timeout=60) as response, part.open("wb") as out:
                shutil.copyfileobj(response, out, 1 << 20)
            actual = file_sha256(part)
            if actual == digest:
                part.replace(target)
                return target
            errors.append(f"{url}: SHA-256 is {actual}, expected {digest}")
        except OSError as error:  # URLError and timeouts included
            errors.append(f"{url}: {error}")
    part.unlink(missing_ok=True)
    raise VoiceError(f"no source has {target.name}:\n  " + "\n  ".join(errors))


def staged_path(member: str) -> str | None:
    """Where an archive member goes under assets/, or None when it does not ship."""
    name, _, inner = member.partition("/")
    if member in SKIPPED or not inner:
        return None
    if inner.startswith("espeak-ng-data/"):
        return f"voices/{ESPEAK}/{inner.removeprefix('espeak-ng-data/')}" if name == CORI else None
    return f"voices/{member}"


def fetch() -> None:
    archives = [download(name, digest, PACK / ".cache") for name, digest in ARCHIVES.items()]
    shutil.rmtree(ASSETS / "voices", ignore_errors=True)
    for archive in archives:
        with tarfile.open(archive) as tar:
            for member in tar:
                path = staged_path(member.name.removeprefix("./")) if member.isfile() else None
                if path is None:
                    continue
                if ".." in PurePosixPath(path).parts:
                    raise VoiceError(f"{archive.name}: {member.name} escapes the archive")
                target = ASSETS / path
                target.parent.mkdir(parents=True, exist_ok=True)
                with target.open("wb") as out:
                    shutil.copyfileobj(tar.extractfile(member), out, 1 << 20)
    verify()


# ------------------------------------------------------------------------------------------------------------ verify


def compare(expected: dict[str, str], actual: dict[str, str]) -> list[str]:
    problems = [f"missing: {path}" for path in sorted(expected.keys() - actual.keys())]
    problems += [f"not in SHA256SUMS: {path}" for path in sorted(actual.keys() - expected.keys())]
    problems += [f"SHA-256 differs: {path}" for path in sorted(expected.keys() & actual.keys()) if expected[path] != actual[path]]
    return problems


def report(what: str, problems: list[str]) -> None:
    if problems:
        shown = problems[:10] + ([f"and {len(problems) - 10} more"] if len(problems) > 10 else [])
        raise VoiceError(f"{what}:\n  " + "\n  ".join(shown))


def verify(assets: Path = ASSETS, sums: Path = SUMS) -> None:
    expected = read_sums(sums)
    actual = {p.relative_to(assets).as_posix(): file_sha256(p) for p in assets.rglob("*") if p.is_file()}
    report("the bundled voices are not ready (run scripts/bundled_voices.py fetch)", compare(expected, actual))
    print(f"OK: {len(expected)} bundled voice files match {sums.name}")


# ------------------------------------------------------------------------------------------------- check an artifact


def walk(archive: zipfile.ZipFile, label: str):
    """(where, entry, open zip) of every file, looking into the APKs of a bundletool .apks too."""
    for info in archive.infolist():
        if info.filename.endswith(".apk"):
            with zipfile.ZipFile(io.BytesIO(archive.read(info))) as inner:
                yield from walk(inner, f"{label}!{info.filename}")
        elif not info.is_dir():
            yield label, info, archive


def check(artifact: Path, voices: str, sums: Path = SUMS) -> None:
    expected = read_sums(sums)
    digests = set(expected.values())
    found: dict[str, str] = {}
    problems: list[str] = []
    with zipfile.ZipFile(artifact) as archive:
        for where, info, source in walk(archive, artifact.name):
            # "assets/voices/…" in an APK, "voicepack/assets/voices/…" in a bundle.
            _, marker, inner = f"/{info.filename}".partition("/assets/voices/")
            with source.open(info) as stream:
                digest = sha256(stream)
            if voices == "none":
                name = PurePosixPath(info.filename).name
                if marker or name.endswith((".onnx", ".ort")) or name in VOICE_NAMES or (digest in digests and info.file_size > 0):
                    problems.append(f"voice file in {where}: {info.filename} ({info.file_size} bytes)")
            elif marker:
                path = f"voices/{inner}"
                if path in found:
                    problems.append(f"packaged twice: {path}")
                found[path] = digest
                # A bundle is only the upload format: what counts is how the APKs made from it store the model.
                if path.endswith(".onnx") and info.compress_type != zipfile.ZIP_STORED and artifact.suffix != ".aab":
                    problems.append(f"compressed, must be stored: {info.filename}")
    if voices == "bundled":
        problems += compare(expected, found)
    report(f"{artifact.name} fails the voice check ({voices})", problems)
    print(f"OK: {artifact.name} " + (f"carries all {len(expected)} voice files" if voices == "bundled" else "has no voice file"))


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("fetch")
    commands.add_parser("verify")
    checker = commands.add_parser("check")
    checker.add_argument("artifact", type=Path)
    checker.add_argument("--voices", choices=("bundled", "none"), required=True)
    args = parser.parse_args(argv)
    try:
        if args.command == "fetch":
            fetch()
        elif args.command == "verify":
            verify()
        else:
            check(args.artifact, args.voices)
    except (VoiceError, OSError, zipfile.BadZipFile, tarfile.TarError) as error:
        print(f"bundled voices: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
