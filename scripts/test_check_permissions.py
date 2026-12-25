#!/usr/bin/env python3
"""qa-gate.sh refuses network and storage permissions. Runs the real gate on a copy of the tracked files, without Gradle."""
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MANIFEST = "app/src/main/AndroidManifest.xml"


class PermissionGateTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.temp = tempfile.TemporaryDirectory()
        cls.repo = Path(cls.temp.name)
        # Only what the gate's invariants read: no fonts, models or screenshots.
        for path in ["scripts", "app/build.gradle.kts", MANIFEST, "app/src/main/java", "core/src/main"]:
            source, target = ROOT / path, cls.repo / path
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copytree(source, target) if source.is_dir() else shutil.copy2(source, target)
        subprocess.run(["git", "init", "-q"], cwd=cls.repo, check=True)
        subprocess.run(["git", "add", "-A"], cwd=cls.repo, check=True)
        cls.manifest = (cls.repo / MANIFEST).read_text(encoding="utf-8")

    @classmethod
    def tearDownClass(cls) -> None:
        cls.temp.cleanup()

    def gate(self, element: str = "") -> subprocess.CompletedProcess[str]:
        text = self.manifest.replace("    <application", f"    {element}\n    <application", 1)
        (self.repo / MANIFEST).write_text(text, encoding="utf-8")
        return subprocess.run(
            ["bash", "scripts/qa-gate.sh", "--skip-gradle"], cwd=self.repo, capture_output=True, text=True, check=False
        )

    def test_the_apps_own_manifest_passes(self) -> None:
        result = self.gate()
        self.assertEqual(0, result.returncode, result.stderr)

    def test_every_forbidden_permission_fails_the_gate(self) -> None:
        for name in [
            "INTERNET", "ACCESS_NETWORK_STATE", "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE",
            "MANAGE_EXTERNAL_STORAGE", "READ_MEDIA_IMAGES", "READ_MEDIA_VISUAL_USER_SELECTED",
        ]:
            with self.subTest(name):
                result = self.gate(f'<uses-permission android:name="android.permission.{name}" />')
                self.assertEqual(1, result.returncode, result.stdout)
                self.assertIn(f"{MANIFEST}: android.permission.{name}", result.stderr)

    def test_a_version_limit_or_the_sdk_23_tag_is_no_way_around(self) -> None:
        for element in [
            '<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" android:maxSdkVersion="32" />',
            '<uses-permission-sdk-23 android:name="android.permission.READ_EXTERNAL_STORAGE" />',
        ]:
            with self.subTest(element):
                self.assertEqual(1, self.gate(element).returncode)

    def test_stripping_a_librarys_permission_is_allowed(self) -> None:
        result = self.gate('<uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" tools:node="remove" />')
        self.assertEqual(0, result.returncode, result.stderr)


if __name__ == "__main__":
    unittest.main()
