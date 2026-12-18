"""Validate the 18 upload sets and package them using only Python's standard library."""
import hashlib
import json
from pathlib import Path
import struct
import zipfile
import zlib

ROOT = Path(__file__).resolve().parent
locales = json.loads((ROOT / "i18n.json").read_text(encoding="utf-8"))
render = json.loads((ROOT / "render-validation.json").read_text(encoding="utf-8"))
tablet_render = json.loads((ROOT / "tablet-render-validation.json").read_text(encoding="utf-8"))
assert all(row["textFits"] for row in tablet_render)
assert {(row["locale"], row["card"]) for row in tablet_render} == {
    (item["locale"], f"tablet-{number:02}") for item in locales
    for number in range(1, len(item["headlines"]) + 1)
}
browser_data = json.loads((ROOT / "data.js").read_text(encoding="utf-8").removeprefix("window.storeLocales = ").strip().removesuffix(";"))

def add_workspace(bundle, items):
    for name in ("index.html", "gallery.js", "gallery.css", "README.md", "release-notes.xml"):
        bundle.write(ROOT / name, name)
    bundle.writestr("data.js", "window.storeStandalone = true;\nwindow.storeLocales = " + json.dumps(items, ensure_ascii=False) + ";\n")

assert all(row["textFits"] for row in render)
assert {(row["locale"], row["card"]) for row in render} == {
    (item["locale"], card) for item in locales
    for card in ["feature"] + [f"{number:02}" for number in range(1, len(item["headlines"]) + 1)]
}
reports = []
all_files = []
(ROOT / "bundles").mkdir(exist_ok=True)
for item in locales:
    folder = ROOT / "locales" / item["locale"]
    report = {"locale": item["locale"], "copy": {}, "images": []}
    files = []
    for field, limit in (("title", 30), ("short-description", 80), ("full-description", 4000)):
        p = folder / (field + ".txt")
        text = p.read_text(encoding="utf-8").strip()
        assert 0 < len(text) <= limit, (p, len(text))
        assert "{decide}" not in text and "{float}" not in text and "{new}" not in text
        report["copy"][field] = {"characters": len(text), "limit": limit}
        files.append(p)
    files.append(folder / "alt-text.json")
    files.append(folder / "index.html")
    numbers = range(1, len(item["headlines"]) + 1)
    for name, size in [(f"00-{item['locale']}-feature-1024x500.png", (1024, 500))] + [
        (f"phone/{number:02}-{item['locale']}-phone-1080x1920.png", (1080, 1920)) for number in numbers
    ] + [
        (f"tablet-10-landscape/{number:02}-{item['locale']}-tablet-10in-landscape-1920x1080.png", (1920, 1080)) for number in numbers
    ]:
        p = folder / name
        raw = p.read_bytes()
        assert raw[:8] == b"\x89PNG\r\n\x1a\n", p
        width, height, depth, color, compression, filtering, interlace = struct.unpack(">IIBBBBB", raw[16:29])
        assert (width, height) == size and (depth, color, interlace) == (8, 2, 0), p
        max_bytes = 8_000_000 if name.startswith("phone/") else 15_000_000
        assert len(raw) <= max_bytes, p
        offset, chunks = 8, []
        while offset < len(raw):
            length = struct.unpack_from(">I", raw, offset)[0]
            tag = raw[offset + 4:offset + 8]
            data = raw[offset + 8:offset + 8 + length]
            assert zlib.crc32(tag + data) == struct.unpack_from(">I", raw, offset + 8 + length)[0], p
            if tag == b"IDAT":
                chunks.append(data)
            offset += length + 12
        assert len(zlib.decompress(b"".join(chunks))) == height * (1 + width * 3), p
        report["images"].append({"file": name, "width": width, "height": height,
                                 "format": "RGB PNG", "bytes": len(raw), "sha256": hashlib.sha256(raw).hexdigest()})
        files.append(p)
    for capture in (
        "light", "dark", "floating", "modes", "editor", "history", "d6", "tally",
        "settings", "shake", "widget", "widget-dark", "widget-compact",
        "widget-compact-dark", "qs-tile", "sharecard", "languages",
        "wheel-light", "wheel-modes", "wheel-editor", "wheel-elim",
        "wheel-tally", "widget-wheel", "sharecard-wheel"
    ):
        assert (ROOT / "raw" / item["locale"] / (capture + ".png")).is_file()
        source = ROOT / "raw-tablet" / item["locale"] / (capture + ".png")
        assert source.is_file(), source
        width, height = struct.unpack(">II", source.read_bytes()[16:24])
        assert width > height or capture in ("floating", "sharecard", "sharecard-wheel"), source
    assert len(files) == 6 + 2 * len(numbers)
    with zipfile.ZipFile(ROOT / "bundles" / (item["locale"] + ".zip"), "w", zipfile.ZIP_DEFLATED) as bundle:
        for p in files:
            bundle.write(p, p.relative_to(ROOT).as_posix())
        add_workspace(bundle, [row for row in browser_data if row["locale"] == item["locale"]])
    with zipfile.ZipFile(ROOT / "bundles" / (item["locale"] + ".zip"), "r") as bundle:
        assert bundle.testzip() is None
    all_files.extend(files)
    reports.append(report)
with zipfile.ZipFile(ROOT / "all-locales.zip", "w", zipfile.ZIP_DEFLATED) as bundle:
    for p in all_files:
        bundle.write(p, p.relative_to(ROOT).as_posix())
    add_workspace(bundle, browser_data)
with zipfile.ZipFile(ROOT / "all-locales.zip", "r") as bundle:
    assert bundle.testzip() is None
image_count = sum(len(report["images"]) for report in reports)
(ROOT / "validation.json").write_text(json.dumps({"locales": len(reports), "images": image_count, "checks": "passed", "results": reports}, indent=2) + "\n", encoding="utf-8")
print(f"Validated {len(reports)} listings, {image_count} opaque PNGs, source captures, text fitting and ZIP integrity.")
print(f"All-locales ZIP: {(ROOT / 'all-locales.zip').stat().st_size:,} bytes")
