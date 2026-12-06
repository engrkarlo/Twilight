#!/usr/bin/env python3
"""Build an isolated P2 resource pack from an administrator's extracted Twilight glyph.
No assets are embedded in the repository. Python standard library only."""
import argparse
import hashlib
import json
import struct
import uuid
import zipfile
from pathlib import Path

TITLE = "Twilight Lab P2 r1"
IMAGE = "textures/dialog_lab_p2/page"

def build(source, font, codepoint, output):
    with zipfile.ZipFile(source) as src:
        catalog = json.loads(src.read("twilight/dialog-glyphs.json"))
        glyph = catalog["fonts"][font][str(codepoint)]
        name = glyph["texture"]
        if not name.startswith("textures/twilight/dialog/g") or not name.rsplit("/", 1)[-1][1:].isdigit():
            raise ValueError("Not a converted bitmap glyph")
        entry = src.getinfo(name + ".png")
        if entry.file_size > 1_000_000:
            raise ValueError("Oversized lab texture")
        png = src.read(entry)
    if len(png) < 24 or png[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("Expected PNG")
    w, h = struct.unpack(">II", png[16:24])
    if not (1 <= w <= 2048 and 1 <= h <= 2048):
        raise ValueError("Invalid dimensions")
    # Fit inside native 225x200 form, keeping source proportions.
    scale = min(120 / w, 120 / h)
    size = [max(1, round(w * scale)), max(1, round(h * scale))]
    ui = {"namespace": "server_form", "long_form_scrolling_content": {
        "modifications": [{"array_name": "controls", "operation": "insert_front",
          "value": [{"dialog_lab_p2_art": {
            "type": "image", "size": size, "texture": IMAGE,
            "anchor_from": "top_middle", "anchor_to": "top_middle",
            "visible": False, "bindings": [
                {"binding_name": "#title_text", "binding_type": "global"},
                {"binding_type": "view", "source_property_name": "(#title_text = '" + TITLE + "')",
                 "target_property_name": "#visible"}
            ]
          }}]}]}}
    identity = hashlib.sha256(png + json.dumps(ui, sort_keys=True).encode()).hexdigest()
    header_id = str(uuid.uuid5(uuid.NAMESPACE_URL, "dialog-lab-p2-header:" + identity))
    module_id = str(uuid.uuid5(uuid.NAMESPACE_URL, "dialog-lab-p2-module:" + identity))
    manifest = {"format_version": 2, "header": {"name": "Dialog Lab P2", "description": "Isolated texture experiment r1", "uuid": header_id, "version": [1,0,0], "min_engine_version": [1,21,0]},
        "modules": [{"type": "resources", "uuid": module_id, "version": [1,0,0]}]}
    files = {"manifest.json": json.dumps(manifest).encode(), "ui/server_form.json": json.dumps(ui).encode(), IMAGE + ".png": png}
    with zipfile.ZipFile(output, "w", zipfile.ZIP_DEFLATED) as dest:
        for path, data in files.items():
            info = zipfile.ZipInfo(path)
            info.compress_type = zipfile.ZIP_DEFLATED
            dest.writestr(info, data)
    return identity, size

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, help="Previously extracted Twilight pack.zip containing dialog-glyphs.json")
    parser.add_argument("font")
    parser.add_argument("codepoint", type=int)
    parser.add_argument("--output", type=Path, default=Path("dialog-lab-p2.zip"))
    args = parser.parse_args()
    identity, size = build(args.source, args.font, args.codepoint, args.output)
    print("Lab asset identity:", identity, "UI size:", size)
