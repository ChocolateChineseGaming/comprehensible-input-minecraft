"""Build or verify the paired recognition decks using only disposable Anki collections."""

import argparse
from contextlib import contextmanager
from hashlib import sha256
from html import escape
import json
import os
from pathlib import Path
import re
import shutil
import tempfile

from anki.collection import (
    Collection,
    DeckIdLimit,
    ExportAnkiPackageOptions,
    ImportAnkiPackageOptions,
    ImportAnkiPackageRequest,
)
from anki.utils import base91


SOURCE = Path(__file__).resolve().parent
MODEL = "Mandarin Immersion · Core Recognition"
# Anki assigns fresh note type IDs on creation. Reuse the published Core schema
# across independent builds so importing a revision will not create "Recognition+".
MODEL_ID = 1797583037604
FIELD_IDS = {
    "SentenceKey": -618868694741903667,
    "Chinese": -5896506518158886048,
    "Pinyin": 36085109296964652,
    "Annotated": -12739981556082047,
    "English": 1218139901435814497,
    "Audio": 3196074318803722532,
    "Action": -8620778766865550337,
}
TEMPLATE_ID = -5933169460533837151
LEVELS = {"Beginner": "HSK 1–3", "Intermediate": "HSK 4–6"}
FIELDS = tuple(FIELD_IDS)
FRONT = "<div class='zh' lang='zh-Hans'>{{Chinese}}</div>{{Audio}}"
BACK = "<div class='zh' lang='zh-Hans'>{{Annotated}}</div><div>{{English}}</div>{{Audio}}"
CSS = (SOURCE / "card.css").read_text(encoding="utf-8")


def require(ok, message):
    if not ok:
        raise ValueError(message)


def title(level):
    return f"Chinese in Minecraft · {level} ({LEVELS[level]})"


def filename(level):
    return f"Mandarin-Immersion-Core-{level}.apkg"


def guid(ref):
    # The scene ID survives a change of wording, topic or position. The level is part of ref.
    raw = sha256(f"chocolate.chinese/mi/core-scenes-v1/{ref}".encode()).digest()
    return base91(int.from_bytes(raw[:8], "big"))


def annotate(phrases, pinyin):
    words = pinyin.replace(",", "").split()
    hanzi = "".join(phrases)
    require(re.fullmatch(r"[\u4e00-\u9fff，]+。", hanzi), hanzi)
    require(len(words) == len(hanzi.replace("，", "")) - 1, f"Check pinyin for {hanzi}")
    syllables = iter(words)
    spans = []
    for phrase in phrases:
        require(bool(phrase) and phrase[0] not in "。，", hanzi)
        content = "".join(
            c if c in "，。" else f"<ruby>{c}<rt>{escape(next(syllables))}</rt></ruby>"
            for c in phrase
        )
        spans.append(f'<span class="mi-phrase">{content}</span>')
    return "<wbr>".join(spans)


def media_file(folder, name, image):
    pattern = r"mi_scene_([0-9a-f]{20})\.(?:gif|png|jpg)" if image else r"mi_core_([0-9a-f]{20})\.mp3"
    match = re.fullmatch(pattern, name)
    require(match and not (folder / name).is_symlink(), f"Unexpected resource {name}")
    data = (folder / name).read_bytes()
    require(data and sha256(data).hexdigest().startswith(match[1]), f"Media mismatch for {name}")
    return data


def catalog(media):
    content = json.loads((SOURCE / "core.json").read_text(encoding="utf-8"))
    expected = content["scene_count"]
    objects = content["objects"]
    require(len(content["scenes"]) == expected > 0, "Incomplete scene list")
    require(all(re.fullmatch(r"[a-z]+(?:_[a-z]+)*", key) for key in objects), "Invalid object tag")
    consumed = set()
    current = None
    last_unit = 0
    seen = set()
    recordings = set()
    groups = {level: {} for level in LEVELS}
    for scene in content["scenes"]:
        number, action, image = scene["id"], scene["action"], scene["image"]
        require(re.fullmatch(r"\d{4}", number) and image not in seen, number)
        require(re.fullmatch(r"[a-z_]+", action) and action != "drop", action)
        media_file(media, image, True)
        seen.add(image)
        unit = scene["unit"]
        obj = scene["object"]
        require(obj in objects and objects[obj]["unit"] == unit, f"Wrong object group at {number}")
        if obj != current:
            require(obj not in consumed, f"Split object group {obj} at {number}")
            require(last_unit <= unit <= last_unit + 1, f"Out-of-order unit at {number}")
            consumed.add(obj)
            current, last_unit = obj, unit
        topic = content["units"][str(unit)].lower().replace(" ", "_")
        for level, notes in groups.items():
            ref = level[0] + number
            row = scene[level.lower()]
            zh, audio = "".join(row["phrases"]), row["audio"]
            require(ref not in notes and audio not in recordings, f"Repeated card or voice {ref}")
            require(all(other[0]["Chinese"].replace("，", "") != zh.replace("，", "")
                        for other in notes.values()), f"Repeated {zh}")
            media_file(media, audio, False)
            recordings.add(audio)
            fields = {
                "SentenceKey": f"mi::{ref}::minecraft:zh:core_{ref.lower()}",
                "Chinese": zh,
                "Pinyin": row["pinyin"],
                "Annotated": annotate(row["phrases"], row["pinyin"]),
                "English": escape(row["english"], quote=False)
                + f'<div class="mi-scene"><img src="{image}" alt=""></div>',
                "Audio": f"[sound:{audio}]",
                "Action": action,
            }
            require(row["english"].strip() and re.fullmatch(r"[a-z_]+", topic), ref)
            tags = ["minecraft", "lang::zh", f"action::{action}", f"unit::{unit:02d}_{topic}",
                    f"level::{level.lower()}", f"object::{obj}"]
            for verb in row.get("verbs", []):
                require(verb in zh and re.fullmatch(r"[\u4e00-\u9fff]+", verb), f"{ref} verb {verb}")
                tags.append(f"verb::{verb}")
            require(len(set(tags)) == len(tags), f"Duplicate tag on {ref}")
            notes[ref] = (fields, tags, image, audio)
    require(consumed == set(objects) and last_unit == len(content["units"]), "Unused object or theme")
    require(len(seen) == expected and len(recordings) == expected * len(LEVELS), "Wrong media count")
    return groups


@contextmanager
def scratch():
    # Anki changes the process working directory while the collection is open.
    cwd = Path.cwd()
    with tempfile.TemporaryDirectory(prefix="mi-anki-") as directory:
        try:
            col = Collection(str(Path(directory).resolve() / "scratch.anki2"))
            try:
                yield col
            finally:
                col.close()
        finally:
            os.chdir(cwd)


def export_all(media, groups, destination):
    with scratch() as col:
        model = col.models.copy(col.models.by_name("Basic"), add=False)
        model.update(name=MODEL, flds=[col.models.new_field(key) for key in FIELDS], sortf=1, css=CSS)
        model["tmpls"][0].update(name="Recognition", qfmt=FRONT, afmt=BACK, bqfmt="", bafmt="", did=None)
        model["id"] = MODEL_ID
        for field in model["flds"]:
            field["id"] = FIELD_IDS[field["name"]]
        model["tmpls"][0]["id"] = TEMPLATE_ID
        col.models.update(model, preserve_usn=True)
        model = col.models.get(MODEL_ID)
        for level, notes in groups.items():
            did = col.decks.id(title(level))
            deck = col.decks.get(did)
            deck["desc"] = (
                f"<strong>Mandarin Immersion</strong> · {level}<br>"
                "Listen, picture the action, then flip for pinyin, English and gameplay. "
                f"The {len(notes)} new cards are ordered by object and situation. "
                "For example, follow a chest from crafting to opening, closing and removal. "
                "In Browse, try <code>tag:object::chest</code> or <code>tag:verb::打开</code>. "
                "For the intended order, gather new cards by ascending position and study them in the order gathered. "
                "Anki schedules reviews individually."
                "<br><br>Chocolate Chinese Gaming · Mandarin audio generated locally with Qwen3-TTS, Serena. "
                "HSK levels are learning guides. Minecraft belongs to its respective owners. "
                "This independent project is not approved by or associated with Mojang or Microsoft."
            )
            col.decks.save(deck)
            for ref, (fields, tags, image, audio) in notes.items():
                for name in (image, audio):
                    require(col.media.write_data(name, (media / name).read_bytes()) == name, name)
                note = col.new_note(model)
                for key, value in fields.items():
                    note[key] = value
                note.guid = guid(ref)
                note.tags = tags
                col.add_note(note, did)
            count = col.export_anki_package(
                out_path=str(destination / filename(level)),
                options=ExportAnkiPackageOptions(with_scheduling=False, with_deck_configs=False,
                                                with_media=True, legacy=False),
                limit=DeckIdLimit(deck_id=did),
            )
            require(count == len(notes), f"Incomplete export for {level}")


def verify(media, groups, folder):
    # A learner might start with either level. Both import orders must reuse the
    # same note type and images, including on a second pass.
    orders = [(name,) for name in groups] + [tuple(groups), tuple(reversed(groups))]
    for levels in orders:
        expected = {key: (level, *data) for level in levels for key, data in groups[level].items()}
        with scratch() as col:
            for _ in range(2):
                for level in levels:
                    col.import_anki_package(ImportAnkiPackageRequest(
                        package_path=str(folder / filename(level)),
                        options=ImportAnkiPackageOptions(with_scheduling=False, with_deck_configs=False,
                                                         merge_notetypes=False),
                    ))
                require(col.note_count() == col.card_count() == len(expected), "Wrong card count on import")
                for level in levels:
                    check_order(col, level, groups[level])
            require(col.db.scalar("select count(*) from revlog") == 0, "Review log in deck")
            require(not col.db.scalar("select count(*) from cards where type!=0 or queue!=0 or reps!=0 or lapses!=0"),
                    "Scheduling data in deck")
            schemas = [m["id"] for m in col.models.all() if m["name"].startswith(MODEL)]
            require(schemas == [MODEL_ID], f"Unexpected or duplicated Core note type {schemas}")
            model = col.models.by_name(MODEL)
            require(model and model["type"] == 0 and model["css"].strip() == CSS.strip(), MODEL)
            require([f["name"] for f in model["flds"]] == list(FIELDS), "Changed note fields")
            require({f["name"]: f["id"] for f in model["flds"]} == FIELD_IDS, "Changed field IDs")
            template, = model["tmpls"]
            require(template["id"] == TEMPLATE_ID, "Changed card template ID")
            require((template["qfmt"], template["afmt"]) == (FRONT, BACK), "Changed card layout")
            names = set()
            for nid in col.find_notes(""):
                note = col.get_note(nid)
                ref = note["SentenceKey"].split("::")[1]
                level, fields, tags, image, audio = expected.pop(ref)
                card, = note.cards()
                require(note.guid == guid(ref) and dict(note.items()) == fields, ref)
                require(sorted(t.lower() for t in note.tags) == sorted(tags), ref)
                require(col.decks.name(card.did) == title(level) and card.ord == 0, ref)
                front = card.question().split("</style>")[-1]
                back = card.answer().split("</style>")[-1]
                require(fields["Chinese"] in front and "<rt>" not in front and "<img" not in front, ref)
                require(fields["Annotated"] in back and fields["English"] in back and back.count("<img") == 1, ref)
                for sounds in (card.question_av_tags(), card.answer_av_tags()):
                    require([s.filename for s in sounds] == [audio], f"Wrong recording for {ref}")
                for name in (image, audio):
                    require((media / name).read_bytes() == (Path(col.media.dir()) / name).read_bytes(), name)
                    names.add(name)
            report = col.media.check()
            require(not expected and not report.missing and not report.unused, "Unmatched notes or media")
            require({p.name for p in Path(col.media.dir()).iterdir() if p.is_file()} == names, "Unexpected files")
            print(f"Verified {', '.join(levels)} twice, {col.card_count()} cards and {len(names)} files")


def check_order(col, level, notes):
    """Inspect actual new-card positions in the imported deck, not just the input list."""
    rows = col.db.all(
        "select cards.due, notes.flds from cards join notes on notes.id=cards.nid "
        "where cards.did=? order by cards.due", col.decks.id(title(level), create=False)
    )
    positions = [due for due, _ in rows]
    require(len(positions) == len(set(positions)) == len(notes), f"Invalid {level} new positions")
    keys = [fields.split("\x1f", 1)[0] for _, fields in rows]
    require(keys == [data[0]["SentenceKey"] for data in notes.values()], f"Shuffled {level} package")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--media", type=Path, required=True, help="Local Preview/media directory")
    choice = parser.add_mutually_exclusive_group(required=True)
    choice.add_argument("--verify", type=Path, help="Check a directory containing both APKG files")
    choice.add_argument("--build", type=Path, help="Create a new output directory")
    args = parser.parse_args()
    media = args.media.resolve(strict=True)
    groups = catalog(media)
    if args.verify:
        verify(media, groups, args.verify.resolve(strict=True))
        return
    target = args.build.absolute()
    require(not target.exists() and not target.is_symlink(), "Choose a new directory for the two decks")
    with tempfile.TemporaryDirectory(prefix="mi-export-") as raw:
        directory = Path(raw).resolve()
        export_all(media, groups, directory)
        verify(media, groups, directory)
        target.mkdir(parents=True)
        for level in groups:
            shutil.copyfile(directory / filename(level), target / filename(level))


if __name__ == "__main__":
    main()
