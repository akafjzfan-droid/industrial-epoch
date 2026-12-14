"""Apply the art06 release archive format to the offline Java build."""
import hashlib
import json
import os
from pathlib import Path
from tempfile import NamedTemporaryFile
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

dist = Path(__file__).resolve().parents[1] / "dist"
jar = dist / "industrial-epoch-0.75.2-art06.jar"


def package():
    with NamedTemporaryFile(dir=dist, suffix=".tmp", delete=False) as stream:
        staging = Path(stream.name)
    try:
        with ZipFile(jar) as source, ZipFile(staging, "w") as output:
            if json.loads(source.read("mod.json"))["version"] != "0.75.2-art06":
                raise ValueError("Unexpected mod version")
            for name in sorted(source.namelist()):
                entry = ZipInfo(name, (2026, 12, 1, 0, 0, 0))
                entry.create_system = 3
                entry.external_attr = 0o100644 << 16
                entry.compress_type = ZIP_DEFLATED
                output.writestr(entry, source.read(name), compresslevel=9)
        os.replace(staging, jar)
    finally:
        staging.unlink(missing_ok=True)
    print(hashlib.sha256(jar.read_bytes()).hexdigest(), jar.name)


if __name__ == "__main__":
    package()
