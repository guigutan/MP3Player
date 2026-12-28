"""Package reviewed project sources; exclude toolchains and private signing keys."""
from pathlib import Path
from html.parser import HTMLParser
import hashlib
import zipfile

ROOT = Path(__file__).resolve().parent
DOWNLOADS = ROOT / "downloads"
DOWNLOADS.mkdir(exist_ok=True)
source = DOWNLOADS / "ListenLoop-source-1.0.0.zip"
files = [ROOT / f for f in (
    "README.md", "LICENSE", "VERIFICATION.md", "build.ps1", "package-release.py",
    ".gitignore", "index.html",
)]
files += sorted((ROOT / "app").rglob("*"))
files += sorted((ROOT / "website").rglob("*"))
with zipfile.ZipFile(source, "w", zipfile.ZIP_DEFLATED) as archive:
    for item in files:
        if item.is_file():
            archive.write(item, "ListenLoop/" + item.relative_to(ROOT).as_posix())
with zipfile.ZipFile(source) as archive:
    assert archive.testzip() is None

artifacts = [DOWNLOADS / "ListenLoop-1.0.0.apk", source]
checksums = []
for item in artifacts:
    digest = hashlib.sha256(item.read_bytes()).hexdigest()
    checksums.append(f"{digest}  {item.name}")
    print(f"{item.name}: {item.stat().st_size:,} bytes")
(DOWNLOADS / "SHA256SUMS.txt").write_text("\n".join(checksums) + "\n", encoding="utf-8")

class Links(HTMLParser):
    def handle_starttag(self, tag, attrs):
        for name, value in attrs:
            if name in ("href", "src") and value and not value.startswith(("#", "https:", "http:", "data:")):
                assert (ROOT / value).is_file(), f"Missing linked file: {value}"

Links().feed((ROOT / "index.html").read_text(encoding="utf-8"))
with zipfile.ZipFile(artifacts[0]) as apk:
    assert apk.testzip() is None
    assert {"AndroidManifest.xml", "classes.dex", "res/drawable/icon.xml"} <= set(apk.namelist())
print("Source ZIP, APK structure, and local website links: PASS")
