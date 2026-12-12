# Comprehensible Input

A client-side Fabric mod for Minecraft Java 26.4. The mod combines 42 core activity groups, 21 tool, equipment and combat groups, and 18 environment and player states with a dictionary of 3,160 vanilla registry entries. It speaks Mandarin and shows a three-line caption at the top center of the screen for three seconds by default.

| Wǒ | zài | yòng | fǔ | tou | kǎn | yuán | mù |
|:--:|:---:|:----:|:--:|:---:|:---:|:----:|:--:|
| 我 | 在 | 用 | 斧 | 头 | 砍 | 原 | 木。 |

I'm chopping a log with an axe.

Each gold pinyin syllable sits directly above its Chinese character. The English translation is centered underneath. All three lines fade together during the last second.

## Caption position

Open **Esc → Mandarin → Caption position** (普通话学习 → 字幕位置). Choose left, center or right along the top or bottom. The preview shows your most recent sentence, or a sample if your history is empty. Bottom positions leave space for the hotbar. Top captions temporarily shift left or shrink to avoid vanilla notifications.

Choose **Done** to apply the position across worlds and restarts. **Esc** or **Cancel** discards the preview. The setting is stored in `config/comprehensible-input/caption-position.txt`.

## Time, weather and player condition

Press **J** while playing to hear the current in-game time. Tap again within eight seconds to cycle through weather, health, food and time of day. A hint above the hotbar shows the next reading. Unavailable readings are skipped. The shortcut reads live values and keeps the game running.

Under **Options → Controls → Key Binds → Mandarin**, change J or assign a separate key to any of the five readings. Individual shortcuts start unbound. These keys work even with automatic announcements off.

**Esc → Mandarin → Environment** (普通话学习 → 环境与状态) still offers the five questions and the automatic narration switch. Values in this menu are sampled when it opens. Both methods show aligned pinyin and English, add the answer to recent sentences and support saving to Anki.

| Question | Example | Reading |
| --- | --- | --- |
| What time is it? | 现在是下午两点零五分。 | In-game Overworld time, to the minute. Tick 0 is 06:00. |
| What part of the day is it? | 现在是下午。 | Overworld clock period |
| What's the weather outside? | 这里正在下雪。 | Precipitation outside at the player's horizontal position |
| How is my health? | 我的生命值很低。 | Current health compared with maximum health, excluding absorption |
| How full is my food bar? | 我的饥饿值是满的。 | Food level out of 20, separate from saturation |

The display uses 24-hour time. Spoken Mandarin uses the time of day to distinguish morning from afternoon. The seven teaching periods start at 00:00 (凌晨), 05:00 (早上), 09:00 (上午), 12:00 (中午), 13:00 (下午), 18:00 (傍晚) and 19:00 (晚上). The offline edition includes all 24 full hours. Other minutes use local synthesis when available. The other four questions have bundled recordings.

Weather uses the biome and precipitation at the surface above a roof or cave, or at the player's altitude when higher. A dry reading means no rain or snow at that location. It makes no claim about sunshine. Clock and weather questions are disabled outside the Overworld. Health and food questions are disabled in Creative and Spectator. Low health means at most 30% of maximum. Low food means 1–6 points. Zero food has its own sentence.

**Announce changes** is on by default. It waits for two matching samples about a second apart and gives gameplay captions priority. Automatic reports cover period and weather changes, low or full bars and an empty food bar. They are at least ten seconds apart during play. Switching this off preserves manual questions and saves the choice across restarts.

## Learn an object

Aim at a block, creature or dropped item, or put an item in your main hand. Open **Esc → Mandarin → Objects**. Choose what your crosshair points at, what you are holding, or what you have in your inventory. The last option counts the selected item type across the inventory. Each selection opens an answer, plays available speech and adds the wording to recent sentences for replay or Anki. Looking around and scrolling the hotbar stay quiet.

| Situation | Example | English |
| --- | --- | --- |
| Targeting a cow | 我的准星对着一头牛。 | My crosshair is on a cow. |
| Counting logs | 我有三块橡木原木。 | I have 3 oak logs. |
| Counting apples | 我有三个苹果。 | I have 3 apples. |
| Picking up a diamond | 我捡到了一颗钻石。 | I picked up a diamond. |
| Finishing a golden apple | 我吃完了一个金苹果。 | I finished eating a golden apple. |

The [dictionary](src/main/resources/assets/comprehensible-input/language/objects.json) covers 1,311 blocks, 1,686 items and 163 entity types. Registry kind distinguishes a block from its inventory item. The dictionary uses base names. Water bottles and potions are identified and counted separately. Other component differences, custom names and modded IDs are outside its scope. Some entries such as air cannot be targeted. Numeric inventory answers require a known classifier and a count of 1–99. Other answers omit the number. Pinyin uses dictionary tones, including yī for 一.

The [templates](src/main/resources/assets/comprehensible-input/language/templates.json) also describe placing blocks, picking up items, dropping from the hotbar, taking a crafting result, opening chests, barrels and shulker boxes, and finishing food. Breaking, eating and drinking use the hand-written groups below first and fall back to templates for other known objects. When events overlap, only the latest pending event is shown after menus close. Repeating the same instant event within 1.5 seconds suppresses another caption.

The [classifier audit](docs/classifier-audit.md) explains why logs use 块, sticks use 根 and potted saplings use 盆. Ongoing breaking, eating and drinking omit the Mandarin count.

## Tools, equipment and combat

The [gear library](src/main/resources/assets/comprehensible-input/language/gear.json) pairs each observation with compatible vanilla IDs, Mandarin paraphrases, aligned pinyin and English. Tool-specific lines take priority over generic breaking lines when the block matches. Holding a tool or looking at a creature stays quiet.

| Observed in play | Example |
| --- | --- |
| Mining iron ore with a pickaxe | 我在用镐挖铁矿石。 |
| Digging sand with a shovel | 我在用锹挖沙子。 |
| Cutting oak leaves with shears | 我在用剪刀剪橡树树叶。 |
| Newly worn helmet or boots | 我戴着铁头盔。 / 我穿着铁靴子。 |
| Attack request against a living entity with an iron sword | 我用铁剑发起了攻击。 |
| Shield in active blocking state | 我正举着盾牌。 |
| Shield actually reduces damage | 我用盾牌挡住了伤害。 |
| Drawing a bow, then shooting | 我在拉弓。 / 我用弓射出了一支箭。 |

An attack never implies a hit or a kill. The mod also recognizes loading a crossbow, raising a trident, using a spyglass, blowing a goat horn and brushing. The initial armor snapshot and durability changes stay quiet. For attacks without a recognized melee item, the mod names the target when the creature is listed.

Confirmed shield blocks, shots, shearing sheep, tilling farmland, making paths and stripping bark require the integrated server in singleplayer. These lines stay silent on remote servers. A crossbow shot does not assume a particular projectile.

## Evidence required for narration

The [evidence rules](src/main/resources/assets/comprehensible-input/language/evidence.json) map the observed interaction, vanilla registry ID and any required tool to a hand-written group. Paraphrases must describe the same fact, including the same stage of the action. Never add goals, feelings, causes, timing or outcomes without evidence. If a detailed rule fails, use a supported general description or stay silent.

| Observation | Supported claim |
| --- | --- |
| Attack held, active breaking target and tool match the crosshair | Breaking the targeted block. Only a listed axe and log allow the axe sentence. A log alone says nothing about a tree. |
| Active use and matching item animation | Eating or drinking. A selected item alone only supports a manual lookup. |
| Food use finishes | Finished eating. Releasing use early gives no completion. |
| Pickup packet for the local player | Picking up the given item. Mining alone never implies a drop. |
| Integrated server accepts placement, creates a dropped item, takes a crafting result or opens the corresponding container menu | The completed action. These four captions are suppressed on remote servers because the integrated server hooks are unavailable. |
| Movement state and measured displacement | The observed movement only. The destination and purpose are unknown. |

## Gameplay sentences

The [sentence library](src/main/resources/assets/comprehensible-input/sentences.json) has 86 activity lines and 36 environment lines. Each new activity selects a random paraphrase from its own group and skips that group's previous wording. Continuous activity is described once. The activity groups describe ongoing actions. Separate events identify completions and pickups.

| Action | Objects or conditions | Example |
| --- | --- | --- |
| Chopping | Listed logs with a listed axe | 我在用斧头砍原木。 |
| Mining | Stone, cobblestone, deepslate, obsidian, coal, iron, gold, copper, diamond, redstone, emerald, lapis and nether quartz ores | 我在开采铁矿。 |
| Digging | Dirt, sand, gravel, clay and snow | 我在挖沙子。 |
| Eating | Apples, ordinary golden apples, bread, carrots, potatoes, baked potatoes, steak, cooked chicken, melon slices, sweet berries, cooked cod or salmon, cookies | 我正在吃金苹果。 |
| Drinking | Water bottles, milk buckets, honey bottles and drinkable potions with effects | 我在喝牛奶。 |
| Movement | Ground sprint, swimming in water, climbing up a ladder | 我在游泳。 |
| Riding | Moving horses, camels, boats and minecarts | 我在坐矿车。 |

Breaking and item use require two consecutive ticks. The same action can trigger again after 15 idle ticks. Using an item takes priority over breaking a block, which takes priority over movement. Movement requires sustained motion (5 ticks climbing, 8 riding, 10 swimming or 20 sprinting). It waits for the previous caption to finish and needs four seconds away from that activity to trigger again.

To add another paraphrase, keep the same speaker, action, object and ongoing aspect. Each entry needs a globally unique, permanent ID, Chinese ending in 。, one pinyin syllable per character excluding punctuation, and an English translation. The first chopping entry doubles as the voice preview. New kinds of actions need a matching [action](src/main/java/com/plortinus/comprehensibleinput/Action.java) and [detector](src/client/java/com/plortinus/comprehensibleinput/client/ActionDetector.java).

After editing, rebuild and restart. For bundled playback, register matching Ogg files in `sounds.json` using the ID with suffixes `_binbin`, `_tingting`, and no suffix for Yun. Regenerate those files when the Chinese wording changes.

## Recent sentences and Anki

After any supported action, open **Esc → Mandarin (普通话学习)**. Select a sentence to replay the voice you heard or reveal character-aligned pinyin and English. History keeps the last 20 distinct sentences until you disconnect. Repeats move to the top. Replay works with Anki off.

### Connect once

1. Open Anki Desktop with the profile you want. Install [AnkiConnect](https://ankiweb.net/shared/info/2055492159) if needed and restart Anki. This integration requires [API v1](https://github.com/FooSoft/anki-connect/blob/master/API_V1.md) on `127.0.0.1:8765`. For an add-on configured with a key, supply `ANKICONNECT_API_KEY` in the Minecraft launch environment. The mod never stores it in its configuration.
2. In **Esc → Mandarin → Anki settings**, select **Test connection**. This reads the profile and normal decks. Choose an existing deck with the arrows or select **Create Minecraft::Mandarin**.
3. Check the profile and deck, then choose **Finish setup**. This creates the requested deck if needed and creates or reuses the **Minecraft Mandarin v1** note type. An incompatible field layout blocks setup. Existing notes and templates are never edited.
4. Go back, select a sentence, and press **Add to Anki**. Only this wording is saved. The Action field and tag identify the specific activity, for example `action::mine_iron`. The front has Chinese and audio. The answer has pinyin above each character, English, and audio. The first field is a stable sentence key for duplicate checks across decks in the chosen profile. A check mark means the note was confirmed during this session.

### Offline and privacy

After setup, saving with Anki closed leaves a request under **Pending**. Reopen Anki with the original profile, select the request and choose **Retry**. Review or discard individual requests before changing destinations. Discarding a request leaves any existing Anki note untouched. **Disable** suspends exports and keeps pending items. Testing a connection is always manual.

The mod saves settings and up to 100 pending sentences with audio in `config/comprehensible-input/anki.json`. Treat this local file as private. Completed requests are removed. System voices use WAV and bundled voices use Ogg. If a clip cannot be prepared, restore the voice and retry. The mod sends no game screenshots, chat or world details. Anki manages any subsequent sync and review scheduling.

## Choose a voice

In a world, press **Esc** and choose **Mandarin → Voice** (普通话学习 → 语音). Use the arrows to browse, **Preview** to listen, and click a voice name to select it across worlds and restarts. The check mark shows the active voice. Press **Esc** or **Done** to return to recent sentences. Singleplayer stays paused while you choose a voice.

The standard build includes 122 core sentences each for Yun (Premium), Binbin (Enhanced) and Tingting. On macOS, the picker also discovers Mandarin voices available to `/usr/bin/say`. After installing a voice in System Settings, choose **Refresh voices**. Yun is the default when available. Adjust **Voice/Speech** in Minecraft's sound settings.

### Offline speech

For a personal installation, place **only one** build in the mods folder. The `-offline.jar` includes 1,964 complete sentences each for Han (Premium) and Yun (Premium). These cover the core library, tools, armor, combat, common Survival actions, selected objects, crafting, small inventory counts and every full hour. Choose Han or Yun in the picker. **Offline ready** means the selected pack is complete.

On macOS, choose **Prepare offline** to fill missing recordings for an installed voice. You can return to play while it works. Reopen the picker to see the count or pause. Switching voices pauses preparation. After restarting, choose **Prepare offline** again to continue from saved files. Local WAV files persist under `config/comprehensible-input/speech/`, about 160 MiB per full voice. The development client uses `run/config/comprehensible-input/speech/`.

Captions appear immediately. When a recording is missing, the mod can play the same Mandarin sentence in an available fallback voice while it prepares your preferred voice for next time. Other sentences, such as a new inventory count or an exact minute, may take longer on first use. A newer reading takes priority and late audio for an old caption is discarded. Replay a missed sentence from **Esc → Mandarin**. Without a recording or a supported system voice, captions, history and text-only Anki export still work.

To rebuild the personal offline edition on a Mac with both Premium voices and FFmpeg installed, run the following from the project root. Only the [gear readings](src/main/resources/assets/comprehensible-input/language/gear.json), curated [Survival selection](src/main/resources/assets/comprehensible-input/language/survival.json) and core library enter the pack.

```sh
./gradlew build voiceManifest -PprepareVoices
python3 tools/package_offline.py
./gradlew -PclientTests -PofflineTest runClientGameTest
```

## Try it in Survival

Install Fabric Loader 0.20.1 or later and Fabric API for 26.4. Put the [built mod](build/libs/comprehensible-input-1.0.0.jar) in the client’s mods folder.

1. Look at an oak log. Looking alone should produce no caption.
2. Hold attack with an empty hand. Expect a general sentence about breaking an oak log. Switch to a wooden axe and start again to hear a sentence about chopping a log with an axe.
3. Keep chopping through several logs. The voice should play only once and the caption should fade without refreshing, even across brief gaps between blocks.
4. Stop for at least 15 client ticks (about 0.75 seconds), then chop again. The caption should appear again.
5. Break stone for a mining sentence. Break planks for a generated sentence.
6. Hold a golden apple, then start eating. Check for separate eating and finished captions. Try drinking milk next.

Chopping works on listed logs whether placed or naturally generated. Stripped logs use the general breaking template. Instant breaks can be too short to trigger detection.

## Development

Set `JAVA_HOME` to JDK 25. Run `./gradlew build` to test and package the mod, or `./gradlew runClient` to launch a development client.

Run `./gradlew -PclientTests runClientGameTest` with a display to test the pause menu, voice picker, recent sentences, replay and answer preview in a separate singleplayer world. A dedicated equipment test checks helmet and boot changes, an idle shield, active guarding, confirmed damage reduction, an attack, stripping a log, drawing and releasing a bow, tilling and shearing sheep. The main gameplay test compares bare-handed and axe interactions with a placed log, mines iron ore, eats a golden apple, drinks milk and checks the resulting history. It compares the dictionary against the live registries and exercises object lookup, inventory counts, breaking, dropping, placement, opening, pickup and crafting. It checks all five environment questions through both the menu and the in-game shortcut, a change to rain and low health. Review the menu and caption screenshots in `build/run/clientGameTest/screenshots/`.

### Updating the dictionary

The JSON is checked in. Normal builds need no Python or network translation service. To update after changing Minecraft versions, run the client game test first. It writes `build/run/clientGameTest/objects-registry.json` before checking coverage. With `pypinyin==0.55.0` installed, run `python3 tools/generate_vocabulary.py`. The generator reads the English and Simplified Chinese files from the default local Fabric Loom cache. Review the changes, adjust [pronunciation overrides](src/main/resources/assets/comprehensible-input/language/pronunciation_overrides.json) or classifier rules as needed, and regenerate. Update the registry count in VocabularyTest when the version changes. Run `./gradlew build -PclientTests runClientGameTest` to verify.

## License

Code is CC0-1.0. The macOS voice recordings are excluded from this dedication.
