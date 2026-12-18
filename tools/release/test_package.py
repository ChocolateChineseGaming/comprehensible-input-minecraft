"""Packaging checks that need neither a voice library nor any third-party modules."""
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import package


class PackageTest(unittest.TestCase):
    CLIENT = "com/plortinus/comprehensibleinput/client/Screen.class"

    def add_client(self, archive, declared=CLIENT):
        mixins = "comprehensible-input.client.mixins.json"
        archive.writestr(self.CLIENT, b"class")
        archive.writestr(mixins, b"{}")
        archive.writestr("META-INF/MANIFEST.MF", f"Fabric-Loom-Client-Only-Entries: {mixins};\r\n {declared}\r\n")

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        env = patch.multiple(package, BUILD=self.root, TOOLS=self.root)
        env.start()
        self.addCleanup(env.stop)
        self.source = self.root / "source.jar"
        self.clip = "sounds/pack_" + "a" * 32 + ".ogg"
        with ZipFile(self.source, "w") as archive:
            archive.writestr("fabric.mod.json", json.dumps({"version": "example"}))
            for name in [*package.INDEX.values(), "sounds.json", self.clip,
                         "sounds/private.ogg", "language/object-levels.json", "other.class"]:
                archive.writestr(package.ASSETS + name, b"example")
            archive.writestr("sounds.json", b"unrelated")
        self.pin = package.digest(self.source) + "  voice-example.jar\n"
        (self.root / "beta.sha256").write_text(self.pin)
        (self.root / "release.sha256").write_text("wrong  voice-example.jar\n")
        self.stage = self.root / "resources"

    def test_serena_never_accepts_a_beta_digest(self):
        with self.assertRaisesRegex(ValueError, "SHA-256 mismatch"):
            package.restore(self.stage, self.source, serena=True)
        self.assertFalse(self.stage.exists())

    def test_modrinth_pack_is_independent_of_build_time(self):
        first, second = self.root / "first.mrpack", self.root / "second.mrpack"
        manifest = {"game": "minecraft", "name": "中文"}
        package.write_mrpack(first, manifest, self.source)
        os.utime(self.source, (1_600_000_000, 1_600_000_000))
        package.write_mrpack(second, manifest, self.source)
        self.assertEqual(first.read_bytes(), second.read_bytes())
        with ZipFile(second) as archive:
            self.assertEqual(json.loads(archive.read("modrinth.index.json")), manifest)
            self.assertEqual(archive.read("overrides/mods/source.jar"), self.source.read_bytes())
            self.assertEqual({i.date_time for i in archive.infolist()}, {(1980, 1, 1, 0, 0, 0)})

    def test_serena_rejects_an_incomplete_recording_set(self):
        (self.root / "release.sha256").write_text(self.pin)
        with self.assertRaisesRegex(ValueError, "recording count"):
            package.restore(self.stage, self.source, serena=True)

    def test_restore_copies_only_the_index_sound_map_and_pack_clips(self):
        package.restore(self.stage, self.source)
        files = {f.relative_to(self.stage).as_posix() for f in self.stage.rglob("*") if f.is_file()}
        expected = {*package.INDEX.values(), "sounds.json", self.clip}
        self.assertEqual(files, {package.ASSETS + name for name in expected})

    def test_client_manifest_requires_every_class_and_no_obsolete_ones(self):
        for declared in ["", self.CLIENT, self.CLIENT + ";Old.class"]:
            with self.subTest(declared=declared), ZipFile(self.root / "classes.jar", "w") as archive:
                self.add_client(archive, declared)
                if declared == self.CLIENT:
                    package.verify_client_entries(archive)
                else:
                    with self.assertRaisesRegex(ValueError, "client manifest"):
                        package.verify_client_entries(archive)

    def test_default_rejects_recordings_in_either_archive_and_unexpected_narrators(self):
        libs = self.root / "libs"
        libs.mkdir()
        version = package.VERSIONS["version"]
        jar = libs / f"comprehensible-input-{version}.jar"
        sources = libs / f"comprehensible-input-{version}-sources.jar"
        for contaminated in (jar, sources, None):
            with ZipFile(jar, "w") as archive:
                archive.writestr("fabric.mod.json", json.dumps({"version": version}))
                events = {"system_voice": {}}
                if contaminated is None:
                    events["personal"] = {}
                archive.writestr(package.ASSETS + "sounds.json", json.dumps(events))
                self.add_client(archive)
            with ZipFile(sources, "w") as archive:
                archive.writestr("Example.java", b"")
            if contaminated:
                with ZipFile(contaminated, "a") as archive:
                    archive.writestr(package.ASSETS + "sounds/private.ogg", b"OggS")
            with self.assertRaisesRegex(ValueError, "Unexpected"):
                package.verify_default()
