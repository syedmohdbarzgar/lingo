#!/usr/bin/env python3
"""Bundle the downloaded model files into the flat archives the app can install.

Why flat: `KittenArchive.extract` refuses any entry that is not a plain file name,
because a zip is the only download that can name a path outside the voice directory.
So a nested layout is flattened here, with the source path folded into the name
(`g2p/cmu_misaki_us.json` -> `g2p-cmu_misaki_us.json`) instead of being dropped.

Also writes one manifest per archive — the exact document `KittenManifest.parse`
accepts (version + one `{name, bytes, sha256}`), so the owner only has to upload the
`.zip` files and point `KittenCatalog` at these manifests.

Usage: python scripts/zip_tts_models.py [models_dir]
"""
from __future__ import annotations

import hashlib
import json
import sys
import zipfile
from pathlib import Path

# The app's own rules — failing here beats failing on a phone. `KittenManifest` caps the
# manifest at 8 *files* (one archive is one file), while `KittenArchive` caps what it
# unpacks at 32 entries, which is the limit this bundle has to respect.
MAX_FILES = 32
MAX_FILE_BYTES = 256 * 1024 * 1024
MAX_TOTAL_BYTES = 512 * 1024 * 1024

BUNDLES = [
    ("kitten-tts-2-nano", "kitten-tts-2-nano", "kitten-tts-2-nano-2026-12-06"),
    ("kitten-tts-2-pico", "kitten-tts-2-pico", "kitten-tts-2-pico-2026-12-06"),
    ("phonon-31m-en", "phonon-31m-en", "phonon-31m-en-q8-2026-12-06"),
]


def flat_name(relative: Path) -> str:
    parts = [p for p in relative.parts if p not in (".", "")]
    return "-".join(parts)


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def build(models: Path, source_name: str, archive_stem: str, version: str) -> None:
    source = models / "src" / source_name
    files = sorted(p for p in source.rglob("*") if p.is_file())
    if not files:
        raise SystemExit(f"nothing to bundle in {source} — run scripts/fetch_tts_models.sh first")

    entries = []
    for path in files:
        name = flat_name(path.relative_to(source))
        if not all(ch.isalnum() or ch in "._-" for ch in name) or ".." in name:
            raise SystemExit(f"archive entry would be refused by the app: {name}")
        entries.append((name, path))

    total = sum(p.stat().st_size for _, p in entries)
    if len(entries) > MAX_FILES:
        raise SystemExit(f"{archive_stem}: {len(entries)} entries, the app accepts {MAX_FILES}")
    if total > MAX_TOTAL_BYTES:
        raise SystemExit(f"{archive_stem}: {total} bytes exceeds the app's ceiling")
    for name, path in entries:
        if path.stat().st_size > MAX_FILE_BYTES:
            raise SystemExit(f"{archive_stem}: {name} is larger than a model file may be")

    archive = models / f"{archive_stem}.zip"
    with zipfile.ZipFile(archive, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=6) as bundle:
        for name, path in entries:
            bundle.write(path, arcname=name)

    digest = sha256(archive)
    manifest = {
        "version": version,
        "files": [{"name": archive.name, "bytes": archive.stat().st_size, "sha256": digest}],
    }
    (models / f"manifest.{archive_stem}.json").write_text(
        json.dumps(manifest, indent=2) + "\n", encoding="utf-8"
    )

    print(f"{archive.name}: {len(entries)} files, {archive.stat().st_size / 1048576:.1f} MiB")
    print(f"  sha256 {digest}")
    for name, path in entries:
        print(f"  - {name} ({path.stat().st_size / 1048576:.2f} MiB)")


def main() -> None:
    models = Path(sys.argv[1] if len(sys.argv) > 1 else "models")
    for source_name, archive_stem, version in BUNDLES:
        build(models, source_name, archive_stem, version)


if __name__ == "__main__":
    main()
