"""Compare the ZIP payload of the CI build and the signed APK."""
import sys
from zipfile import ZipFile


def payload(path):
    with ZipFile(path) as apk:
        entries = [name for name in apk.namelist() if not name.startswith("META-INF/")]
        if len(entries) != len(set(entries)):
            raise ValueError("Duplicate APK entry")
        return {name: apk.read(name) for name in entries}


fresh, signed = map(payload, sys.argv[1:])
different = sorted(name for name in fresh.keys() | signed.keys() if fresh.get(name) != signed.get(name))
if different:
    sys.exit(f"Signed payload differs from CI build: {different}")
