#!/usr/bin/env python3
"""Fails when an Android manifest requests a network or storage permission.

The same list release.yml checks on the finished APK, so a pull request fails where a release would.
Usage: scripts/check_permissions.py MANIFEST...
"""
import re
import sys
import xml.etree.ElementTree as ET

ANDROID = "{http://schemas.android.com/apk/res/android}"
TOOLS = "{http://schemas.android.com/tools}"
FORBIDDEN = re.compile(
    r"android\.permission\.(INTERNET|ACCESS_NETWORK_STATE|READ_EXTERNAL_STORAGE|WRITE_EXTERNAL_STORAGE"
    r"|MANAGE_EXTERNAL_STORAGE|READ_MEDIA_[A-Z_]+)"
)


def forbidden(manifest: str) -> list[str]:
    """The forbidden permissions [manifest] asks for; tools:node="remove" takes one out, so that is no request."""
    return [
        name
        for element in ET.parse(manifest).getroot()
        # startswith: uses-permission-sdk-23 requests a permission as well.
        if element.tag.startswith("uses-permission") and element.get(TOOLS + "node") != "remove"
        for name in [element.get(ANDROID + "name", "")]
        if FORBIDDEN.fullmatch(name)
    ]


def main(manifests: list[str]) -> int:
    if not manifests:
        print("no manifest to check", file=sys.stderr)
        return 2
    status = 0
    for manifest in manifests:
        for name in forbidden(manifest):
            print(f"{manifest}: {name}", file=sys.stderr)
            status = 1
    return status


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
