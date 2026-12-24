#!/usr/bin/env python3
"""Tests of scripts/bundled_voices.py with tiny stand-in files: python3 scripts/test_bundled_voices.py"""

import hashlib
import io
import re
import sys
import tarfile
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parent))
import bundled_voices as bv  # noqa: E402

FILES = {"voices/a/model.onnx": b"weights" * 99, "voices/a/tokens.txt": b"_ 0\n", "voices/espeak-data/phontab": b"tab"}


class Case(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.dir = Path(folder.name)
        self.sums = self.dir / "SHA256SUMS"
        self.sums.write_text("".join(f"{hashlib.sha256(d).hexdigest()}  {p}\n" for p, d in FILES.items()))
        mock.patch("builtins.print").start()
        self.addCleanup(mock.patch.stopall)


class Verify(Case):
    def staged(self, files):
        for path, data in files.items():
            target = self.dir / "assets" / path
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(data)
        bv.verify(self.dir / "assets", self.sums)

    def test_complete(self):
        self.staged(FILES)

    def test_nothing_staged(self):
        with self.assertRaisesRegex(bv.VoiceError, "missing: voices/a/model.onnx"):
            self.staged({})

    def test_one_file_missing(self):
        with self.assertRaisesRegex(bv.VoiceError, "missing: voices/a/tokens.txt"):
            self.staged({p: d for p, d in FILES.items() if p != "voices/a/tokens.txt"})

    def test_truncated_and_altered(self):
        for data in (b"weights" * 98, b"weightz" * 99, b""):
            with self.assertRaisesRegex(bv.VoiceError, "SHA-256 differs: voices/a/model.onnx"):
                self.staged({**FILES, "voices/a/model.onnx": data})

    def test_stray_file(self):
        with self.assertRaisesRegex(bv.VoiceError, "not in SHA256SUMS: voices/b/other.onnx"):
            self.staged({**FILES, "voices/b/other.onnx": b"x"})

    def test_empty_list_is_no_pass(self):
        self.sums.write_text("")
        with self.assertRaises(bv.VoiceError):
            self.staged({})


class Check(Case):
    def artifact(self, name, files, prefix="assets/", compress=zipfile.ZIP_STORED):
        path = self.dir / name
        with zipfile.ZipFile(path, "w", compress) as out:
            for entry, data in {"classes.dex": b"dex", **{prefix + p: d for p, d in files.items()}}.items():
                out.writestr(entry, data)
        return path

    def check(self, path, voices):
        bv.check(path, voices, self.sums)

    def test_bundled_apk_and_aab(self):
        self.check(self.artifact("a.apk", FILES), "bundled")
        self.check(self.artifact("a.aab", FILES, "voicepack/assets/", zipfile.ZIP_DEFLATED), "bundled")

    def test_apks_are_opened(self):
        inner = self.artifact("voicepack-master.apk", FILES).read_bytes()
        self.check(self.artifact("a.apks", {"asset-slices/voicepack-master.apk": inner}, ""), "bundled")
        with self.assertRaisesRegex(bv.VoiceError, "voice file in"):
            self.check(self.dir / "a.apks", "none")

    def test_compressed_model_in_an_apk(self):
        with self.assertRaisesRegex(bv.VoiceError, "compressed, must be stored"):
            self.check(self.artifact("a.apk", FILES, compress=zipfile.ZIP_DEFLATED), "bundled")

    def test_voiceless_or_damaged(self):
        with self.assertRaisesRegex(bv.VoiceError, "missing"):
            self.check(self.artifact("a.apk", {}), "bundled")
        with self.assertRaisesRegex(bv.VoiceError, "SHA-256 differs"):
            self.check(self.artifact("a.apk", {**FILES, "voices/a/model.onnx": b"short"}), "bundled")

    def test_lightweight_is_clean(self):
        self.check(self.artifact("a.apk", {}), "none")

    def test_any_leak_into_the_lightweight_apk(self):
        leaks = (
            {"voices/a/tokens.txt": b"x"},  # the voices folder, whatever is in it
            {"other/renamed.dat": FILES["voices/a/model.onnx"]},  # known bytes under another name
            {"other/unknown.onnx": b"x"},
            {"other/phondata": b"x"},
        )
        for leak in leaks:
            with self.subTest(leak=list(leak)), self.assertRaisesRegex(bv.VoiceError, "voice file in"):
                self.check(self.artifact("a.apk", leak), "none")


class Fetch(Case):
    def setUp(self):
        super().setUp()
        packed = io.BytesIO()
        with tarfile.open(fileobj=packed, mode="w:bz2") as tar:
            tar.addfile(tarfile.TarInfo("x/MODEL_CARD"))
        self.archive = packed.getvalue()
        self.digest = hashlib.sha256(self.archive).hexdigest()

    def download(self, sources):
        def urlopen(url, timeout):
            data = next((d for base, d in sources.items() if url.startswith(base)), None)
            if data is None:
                raise OSError("404")
            return io.BytesIO(data)

        with mock.patch.object(bv.urllib.request, "urlopen", urlopen):
            return bv.download("x", self.digest, self.dir / "cache")

    def test_upstream_gone_uses_our_copy(self):
        self.assertEqual(self.download({bv.OWN_MIRROR: self.archive}).read_bytes(), self.archive)

    def test_a_wrong_archive_is_never_kept(self):
        with self.assertRaisesRegex(bv.VoiceError, "SHA-256 is"):
            self.download({bv.UPSTREAM: b"tampered"})
        self.assertEqual(list((self.dir / "cache").iterdir()), [])
        self.assertEqual(self.download({bv.UPSTREAM: b"tampered", bv.OWN_MIRROR: self.archive}).read_bytes(), self.archive)

    def test_a_damaged_cache_is_replaced(self):
        self.download({bv.UPSTREAM: self.archive}).write_bytes(b"cut")
        self.assertEqual(self.download({bv.UPSTREAM: self.archive}).read_bytes(), self.archive)

    def test_the_mirror_tag_does_not_start_a_release(self):
        self.assertFalse(bv.OWN_MIRROR.rsplit("/", 1)[1].startswith("v"))


class Pins(unittest.TestCase):
    def test_every_pinned_archive_has_its_model_in_the_list(self):
        paths = bv.read_sums(bv.SUMS)
        self.assertTrue(all(re.fullmatch(r"[0-9a-f]{64}", d) for d in [*paths.values(), *bv.ARCHIVES.values()]))
        for name in bv.ARCHIVES:
            self.assertTrue(any(p.startswith(f"voices/{name}/") and p.endswith(".onnx") for p in paths), name)


if __name__ == "__main__":
    unittest.main()
