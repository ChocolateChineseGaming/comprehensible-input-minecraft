# Mandarin Immersion Core decks

The two decks use 377 matched scenes in 20 units and 109 object or situation groups. In [core.json](core.json) each scene has a permanent four-digit ID, unit, action, picture and one reading per level. Keep the ID when editing a scene. The script combines it with the level to generate the Anki GUID. Distinct IDs for the seven fields, note type and template let the same schema survive a rebuild.

The order of the scenes defines the new-card sequence. Keep all scenes for a group contiguous. A stable `object::` tag such as `object::water_bucket` names the group, while `verb::` tags index the action words actually spoken at each level. For example, a cow feeding card can say 给牛吃 at one level and 喂牛 at the other. The `action::` tag is shared. Weather and state descriptions can have no action verb.

The **phrases** list contains safe wrap points for narrow screens. Concatenate its strings to get the spoken text. Pinyin has one syllable per Han character. A comma in the sentence signals a pause and has no syllable. The front shows simplified Chinese and audio. The answer uses character-aligned pinyin, the English translation, the scene and the same audio. Each note produces one regular recognition card.

Use the [study guide](STUDY.md) to find new-card positions, focus words and Anki searches for all 109 groups.

The [AnkiWeb listings](ANKIWEB.md) include the title, English description and three examples for each level. Both titles match the installed decks, **Chinese in Minecraft · Beginner (HSK 1–3)** and **Chinese in Minecraft · Intermediate (HSK 4–6)**. The public listing is separate from the deck description shown in Anki.

## Check a release

Use the Python environment with the Anki backend (tested with Anki 25.09.4). The media lives in `Preview/media` in the local release folder, outside Git. Set `KIT` to that folder. From the repository root, run

```sh
python3 tools/anki/core_decks.py --media "$KIT/Preview/media" --verify "$KIT/Anki"
```

The check reimports each package separately and then together in both orders into temporary collections. It checks fresh new-card positions, IDs, fields, tags, face contents, audio on both sides, media bytes, unused files, scheduling and duplicate imports. The script never opens a personal Anki profile or connects to AnkiConnect.

## Build a separate copy

```sh
python3 tools/anki/core_decks.py --media "$KIT/Preview/media" --build out/core-rebuild
```

Use a new output directory. Content and GUIDs are stable across builds. Anki can give the generated archives different timestamps and checksums, so distribute the specific files you tested.

When changing a sentence, confirm the visible action, wording, pinyin and English together. Record the new audio at the appropriate speed. Media filenames include the first 20 lowercase hexadecimal characters of the file's SHA-256, with `mi_core_` for MP3 and `mi_scene_` for images. Use the same image across levels only if it supports both readings. A filmed card can mention an ingredient visible in the grid. A live sentence needs corresponding evidence in the game event.
