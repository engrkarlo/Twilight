"""Run python -m unittest discover -s dialog-lab -p 'test_*.py'."""
import json
import struct
import tempfile
import unittest
import zipfile
from pathlib import Path
from build_phase2 import build, TITLE, IMAGE

class Phase2Test(unittest.TestCase):
    def test_additive_patch_and_exact_texture(self):
        with tempfile.TemporaryDirectory() as directory:
            source = Path(directory) / "input.zip"
            target = Path(directory) / "output.zip"
            # Minimal synthetic PNG header; build copies the original bytes unchanged.
            png = b"\x89PNG\r\n\x1a\n" + b"\x00" * 8 + struct.pack(">II", 185, 192)
            glyph = {"texture": "textures/twilight/dialog/g0001"}
            with zipfile.ZipFile(source, "w") as pack:
                pack.writestr("twilight/dialog-glyphs.json", json.dumps({"fonts":{"demo:book":{"65":glyph}}}))
                pack.writestr(glyph["texture"] + ".png", png)
            _, size = build(source, "demo:book", 65, target)
            self.assertEqual(size, [116,120])
            with zipfile.ZipFile(target) as pack:
                self.assertEqual(set(pack.namelist()), {"manifest.json", "ui/server_form.json", IMAGE + ".png"})
                self.assertEqual(pack.read(IMAGE + ".png"), png)
                ui = json.loads(pack.read("ui/server_form.json"))
                self.assertEqual(set(ui), {"namespace","long_form_scrolling_content"})
                modification = ui["long_form_scrolling_content"]["modifications"][0]
                self.assertEqual(modification["operation"], "insert_front")
                image = modification["value"][0]["dialog_lab_p2_art"]
                self.assertFalse(image["visible"])
                self.assertEqual(image["bindings"][1]["source_property_name"], "(#title_text = '" + TITLE + "')")
                self.assertNotIn("factory", json.dumps(ui))
