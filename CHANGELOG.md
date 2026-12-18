# Release notes

## Serena.10 · 1.0.0-serena.10 · 2026-12-18

- Separate confirmations in one tick keep their own item, count and tool in History. One click that crafts several batches still produces one combined result.
- Classic shows player state changes even if the previous learning mode was On demand. Manual replay and the repeat interval for damage still apply.
- History and Anki prefer the saved speed when a previously silent sentence gains a recording.
- Incomplete Anki destinations or pending cards leave the original file untouched and show a read error.
- Captions beside tall menus wrap Chinese with its pinyin and put the translation below.
- The default build contains no recordings. The Serena build reuses the 8,778 verified Serena.9 clips. Personal voice preparation now covers both learning levels.

## Serena.9 · 1.0.0-serena.9 · 2026-12-18

### Clearer actions and fewer repeated prompts

- Ordinary drops with **Q** or the inventory use **我把东西扔出去了。** Only the first drop in a continuous burst can speak. After three seconds without a drop, the next one can speak again. Throwing a snowball, throwing an egg and placing a block keep their own actions.
- Harvesting mature wheat and picking up a loose item have separate lines. Beginner uses **我收了小麦。** for harvesting and **我拿到了小麦。** for picking it up.
- Crafting counts use the total taken in one click. Taking four oak planks gives **我做了四块木板。** A shift-click taking eight gives **我做了几块木板。** A recipe preview alone stays quiet.
- Putting a flower in a pot, taking it out and planting it in the ground have distinct readings. Intermediate names a red flower only when the game identifies a poppy or a red tulip.
- Spear attacks distinguish the thrust from a confirmed hit. In Intermediate, hit a zombie with a spear in singleplayer to hear **我用矛刺中了僵尸。** Raising a shield and blocking damage also have separate lines.
- The narrator distinguishes empty and full buckets and identifies coal when you add it to a furnace. Revised lines also cover clothing, swimming, boarding a boat and riding a horse.

### Offline voice

Serena.9 includes **8,778 recordings of 7,475 distinct sentences**, up from 6,794 recordings in Serena.7. The count includes different speeds for the same text and earlier wording retained for replay. Both levels use the synthetic Serena voice from Qwen3-TTS 1.7B CustomVoice (BF16).

Open **K → Level → Play example** to hear the difference. On 853 sentences with identical wording, Beginner took about 19% longer than Intermediate (median ratio after trimming silence at both ends). Select **Compare** on a recent action in History to replay it at both levels.

Single-word lookups, manual questions about held items and counts, and some uncommon sentences rely on an installed Mandarin voice on macOS. Their captions and History still work without it.

### Optional Anki decks

[Chinese in Minecraft · Beginner (HSK 1–3)](https://ankiweb.net/shared/info/1471402178) and [Intermediate (HSK 4–6)](https://ankiweb.net/shared/info/482905527) cover the same 377 scenes. Each deck has 377 voiced sentence cards, 359 gameplay GIFs and 18 still images, arranged into [109 groups across 20 themes](tools/anki/STUDY.md). New decks can take 24 hours to appear on AnkiWeb.

Study them offline without Minecraft or AnkiConnect. To save your own in-game sentences, use [Anki Desktop and AnkiConnect](README.md#connect-once).

This revision adds 245 scenes per level and keeps the original 132 note identifiers per deck. The 490 additional readings include 322 from the game’s audio masters and 168 recorded for these decks. The cards can describe details visible only in the recorded example. Ordinary inventory drops have no dedicated cards.

### Upgrading

Use Minecraft Java Edition 26.4, Java 25, Fabric Loader 0.20.1 or later and Fabric API. Replace the old Mandarin Immersion or Comprehensible Input JAR. Keep one copy per profile. Your worlds, settings and History can stay in place. See the [installation guide](README.md#install).
