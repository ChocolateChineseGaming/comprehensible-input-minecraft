<a id="mandarin-immersion"></a>

# Mandarin Immersion – Learn Chinese Through Minecraft

<img src="src/main/resources/assets/comprehensible-input/icon.png" align="right" width="88" height="88" alt="Mandarin Immersion, an orange speech bubble with the character 中">

By **Chocolate Chinese Gaming** · [Support on Patreon](https://patreon.com/ChocolateChineseGaming?utm_medium=unknown&utm_source=join_link&utm_campaign=creatorshare_creator&utm_content=copyLink) · [Watch on YouTube](https://www.youtube.com/@ChocolateChineseCI)

<a id="learn-chinese-with-minecraft--hsk-16"></a>

## Beginner (HSK 1–3) and Intermediate (HSK 4–6)

Hear your actions in Mandarin as you mine, craft and build. This client-side Fabric mod for Minecraft Java Edition includes offline audio and lets you turn pinyin and English translations on or off separately. Start with shorter, slower sentences or switch to Intermediate for more detail.

[Get the mod on CurseForge](https://www.curseforge.com/minecraft/mc-mods/mandarin-immersion) · [Install a local file](#install) · [Watch gameplay](https://www.youtube.com/watch?v=wviMpMVtxbE) · [Anki decks](#chinese-in-minecraft-on-ankiweb)

![Chopping wood with character-aligned pinyin and English captions in Minecraft](https://media.forgecdn.net/attachments/description/null/description_8844e5a8-ebb1-435d-8be7-09602ab229b7.png)

| Chop an oak log with an axe | Pick up the dropped log |
| :---: | :---: |
| Wǒ zài **kǎn** mù tou | Wǒ **ná dào** le mù tou |
| 我在**砍**木头。 | 我**拿到**了木头。 |
| I'm **chopping** wood. | I **got** some wood. |

**Comprehensible Input in action.** Chop from a few blocks away. Let the first caption fade, then walk over the log. You hear **木头** (*wood*) both times. Even if **拿到** is new to you, seeing the log land in your inventory helps you understand the sentence. If you pick it up sooner, find the second line in **K → History → Quiet**.

**Inspired by the Direct Method.** Try turning off English under **K → Customize → Translation**. When your hunger bar drops, select an apple in your hotbar and look for **苹果** (*píng guǒ*). Finish eating it to hear **我吃完苹果了。** The object and the action give you the meaning. Pinyin and English are available independently.

### Choose your HSK level

**Beginner (HSK 1–3)** uses shorter sentences and slower speech. **Intermediate (HSK 4–6)** adds detail. For the same swing of an axe, compare **我在砍木头。** with **我在用斧头砍木头。** (*I'm chopping wood with an axe.*)

- **Look up a word.** Aim at a block, creature or dropped item and tap **Tab**. See its name in Chinese, with optional pinyin and English. An installed Mandarin voice on macOS can read it aloud.
- **Catch a missed line.** Press **Y** to replay the latest line, or find earlier ones in [History](#history-and-anki).
- **Check a Beginner sentence.** [See HSK levels for grammar and words separately](#review-a-beginner-sentence). A simple pattern can introduce a word from a higher level.
- **Choose what to review.** Select **Got it** to silence a familiar line and hide its caption. Send a favorite sentence and its audio to [Anki](#connect-once) whenever you like.

**Minecraft Java Edition 26.4 · Fabric · Client-side**

The [Serena.9 build](#offline-mandarin-with-serena) includes 8,778 offline recordings. See the [release notes](CHANGELOG.md) and [two companion Anki decks](#chinese-in-minecraft-on-ankiweb). Try **K → Level → Play example** in a world. For 853 sentences with identical wording, Beginner took about **19% longer** than Intermediate (median of the paired durations), excluding silence at both ends. Anki is optional.

## What can I learn in survival?

Raise a shield in Beginner mode and listen for **我举着盾牌。** (“I’m holding up my shield.”) If it blocks damage in singleplayer, you can hear **我挡了一下。** (“I blocked with my shield.”)

- **Mining and crafting.** Mine coal or iron ore, craft a stone pickaxe and place oak planks.
- **Farming and animals.** Plant wheat seeds, feed a cow or cast a line and catch a fish.
- **Storage and smelting.** Move logs into and out of a chest, fuel a furnace and collect an iron ingot.
- **Water and travel.** Fill a bucket, pour out the water, swim, dive or paddle a boat.
- **Combat and equipment.** Put on armor, swing a sword at a zombie or land a hit with a spear.
- **Doors and devices.** Open and close a wooden door, press a button, pull a lever or ring a village bell.

**In singleplayer**, take the finished item from the crafting grid to trigger the crafting line. A recipe preview stays quiet. Listen for **我敲响了钟。** (“I rang the bell.”) when you ring a village bell yourself. A villager ringing it won’t trigger that line.

Tap **J** to check the time of day, weather, health and hunger.

**The built-in dictionary covers 1,686 items, 1,311 blocks and 163 entity types.** An oak log has an entry as a block and another as an item. Entries can share a Chinese name. Some actions need singleplayer, and some combinations have captions only.

## Install

Use **Minecraft Java Edition 26.4**, **Java 25**, **Fabric Loader 0.20.1 or later** and **Fabric API**. Install on the client only. For the examples on this page choose **Serena.9**.

| Where you want to play | Choose one option |
| --- | --- |
| [CurseForge App](#curseforge-app) | [Mandarin Immersion on CurseForge](https://www.curseforge.com/minecraft/mc-mods/mandarin-immersion) |
| Existing Fabric profile, including [Modrinth App](#modrinth-app) | [`mandarin-immersion-1.0.0-serena.9.jar`][jar] |
| [New Modrinth instance](#new-modrinth-instance) | Import `mandarin-immersion-1.0.0-serena.9.mrpack` from [GitHub Releases][releases] |

[jar]: https://www.curseforge.com/minecraft/mc-mods/mandarin-immersion/files/10408311
[releases]: https://github.com/ChocolateChineseGaming/comprehensible-input-minecraft/releases

Check the version in the filename. If GitHub still lists an earlier release, use the [Serena.9 JAR on CurseForge][jar] in an existing or new Fabric profile.

**Upgrading?** Close Minecraft and move the old Mandarin Immersion or Comprehensible Input JAR out of `mods` first. Both names use the same mod ID and settings. Keep only one copy per instance.

### CurseForge App

For a compatible Fabric profile, open **Add Content** and search for [Mandarin Immersion](https://www.curseforge.com/minecraft/mc-mods/mandarin-immersion). Install it once and check that Fabric API is present. If you have already downloaded the JAR, use these manual steps instead.

1. Close Minecraft. In CurseForge, open **Minecraft → My Modpacks**. Select a profile or click **Create**. Use **Minecraft 26.4** and **Fabric** as the mod loader (version **0.20.1** or later).
2. In that profile, choose **Add Content** (sometimes **Add More Content**) and install [Fabric API](https://www.curseforge.com/minecraft/mc-mods/fabric-api) for **26.4** if it's missing.
3. Click **⋯** next to **Play** and choose **Open Folder**. Copy [the Mandarin Immersion JAR][jar] into that profile’s `mods` folder, alongside Fabric API. Leave the JAR intact.
4. Return to the same profile and click **Play**.

> **Open Folder does nothing?** Find the [Minecraft Modding Folder](https://support.curseforge.com/support/solutions/articles/9000238895-how-to-move-your-minecraft-modding-folder) path under **Settings → Minecraft**. Paste it into Finder (**Shift + Command + G**) or the File Explorer address bar. Open `Instances/<profile folder>/mods`. If the folder name looks unfamiliar, check the `name` field in the profile’s `minecraftinstance.json` before copying the JAR.

### Modrinth App

#### Install a local JAR

1. Close Minecraft. In **Library**, open an instance with **Minecraft 26.4** and **Fabric Loader 0.20.1 or later**. To create one with those settings, choose **+ → Custom setup**.
2. Open **Content → Browse content** and install [Fabric API](https://modrinth.com/mod/fabric-api) for **26.4** if needed.
3. Return to **Content → Upload files** and select [the downloaded JAR][jar]. You can also drag the JAR onto the **Content** page.
4. Click **Play** on that instance.

> **Manual option for step 3.** Right-click the instance in **Library**, choose **Open folder** and copy the JAR into `mods`.

#### New Modrinth instance

Choose **+ → Upload a modpack** and select [the Mandarin Immersion .mrpack][releases]. The pack already contains Mandarin Immersion, so skip the separate JAR. Modrinth sets up Fabric Loader and downloads Fabric API. When installation finishes, click **Play**.

### Check the installation

Start a singleplayer world. Press **K** (or **Esc → Mandarin**) and choose **Level → Play example**. You should hear a Mandarin sentence and see its caption. No server mod is required. Some actions, including crafting at a workbench and ringing a bell, need confirmation from the integrated singleplayer server.

The optional `SHA256SUMS.txt` lists the checksums for both downloads. GitHub’s source archives are for developers.

## Learn as you play

Start playing with **Beginner**. Press **K** or choose **Esc → Mandarin** to open the same English menu, even when Minecraft runs in Chinese. Rebind shortcuts under **Options → Controls → Key Binds → Mandarin**.

| I want to… | From the Mandarin menu |
| --- | --- |
| Hear this word or sentence again | **Replay** |
| Stop automatic prompts for this word or sentence | **Got it**. **Resume** brings it back. |
| Hear a line that was cut short | **History → Interrupted → Replay** |
| Find an action that stayed silent | **History → Quiet** |
| Ask about an item, the weather or my health | **Items & World** |
| Switch difficulty or listen to examples | **Level** |
| Change captions, voice, timing, world updates or Anki | **Customize** |

**Level** offers **Beginner · HSK 1–3** and **Intermediate · HSK 4–6**. Choose **Compare** on an observed action or in its **History** entry to hear both levels. The comparison uses the object and tool observed at the time, even if you have moved on. It leaves the selected level, history, understood marks and Anki unchanged.

Before your first action, **Play example** and **Next example** let you sample eight scenes. They stay available under **Level**. Choose **Classic** there for the original vocabulary, speech speed, paraphrases and three-second timing.

Under **Customize**, toggle **Pinyin** and **Translation** independently. Both start on. The preview updates immediately and the in-game caption shrinks to fit the visible lines. Chinese always stays visible.

Choose one of six caption positions and adjust **Reading time** under **Customize**. With **Timing**, start in **Immersive**, try **Practice** for more frequent prompts, or choose **On demand** when you want to ask for a line yourself. Repeating an ordinary item drop with Q gets one prompt for the whole burst.

Use **K → Customize → Voice volume** to adjust the Mandarin narrator from 0% to 100%. Select **Test voice** to hear the result. At 0%, captions and History still work. Minecraft's **Master** and **Voice/Speech** settings also affect the sound.

**Tap Tab** while looking at a block, creature or dropped item to see its exact name. On macOS, an installed Mandarin voice can read the word. With no valid target, the English hint “Aim at a nearby block, mob, or dropped item.” appears even when the game runs in Chinese. A miss does not add a word to History. The card uses the same pinyin and English switches as the hotbar. Long presses leave the player list alone. Tab is a physical shortcut and works in the world, outside menus and chat. It also works in **On demand**. Use **Y** to replay the result when audio is available.

<details>
<summary>Compare Beginner and Intermediate sentences for more than 40 actions</summary>

| What the game detected | Beginner | Intermediate |
| --- | --- | --- |
| Switching to an iron pickaxe | 铁镐 | 铁镐 |
| Switching to an iron axe | 斧头 | 铁斧 |
| Moving a full water bucket into the offhand slot | 我拿着一桶水。 | 我提着一桶水。 |
| Filling an empty bucket with water | 我打了一桶水。 | 我用铁桶打了水。 |
| Pouring out the water | 我把水倒出来了。 | 我把桶里的水倒出来了。 |
| Swinging a sword at a zombie | 我在砍僵尸。 | 我用剑砍僵尸。 |
| Swinging a mace at a zombie | 我在砸僵尸。 | 我用重锤砸僵尸。 |
| Jabbing with a spear | 我刺了一下。 | 我用矛刺了一下。 |
| Landing a spear hit on a zombie | 我刺中了僵尸。 | 我用矛刺中了僵尸。 |
| Planting wildflowers on grass | 我种了些小花。 | 我种了些野花。 |
| Picking a dandelion | 我摘了一朵花。 | 我摘下了蒲公英。 |
| Picking up a dropped dandelion | 我捡到了一朵花。 | 我把蒲公英捡起来了。 |
| Putting a poppy in a pot | 我把花放进花盆里了。 | 我把一朵红花放进了花盆。 |
| Sitting down on a cushion | 我坐下了。 | 我坐到坐垫上了。 |
| Swimming underwater or deliberately diving down | 我在潜水。 | 我正在潜水。 |
| Ringing a village bell | 我敲响了钟。 | 我把钟敲响了。 |
| Pressing a button | 我按了一下按钮。 | 我按下了按钮。 |
| Pulling a lever | 我拉了拉杆。 | 我拉动了拉杆。 |
| Tuning a note block | 我调了音高。 | 我调整了音高。 |
| Attacking a cow with an empty hand | 我在打这头牛。 | 我攻击了这头牛。 |
| Chopping an oak log | 我在砍木头。 | 我在用斧头砍木头。 |
| Picking up an oak log | 我拿到了木头。 | 我捡到了木头。 |
| Picking up white wool | 我捡到了羊毛。 | 我把羊毛捡起来了。 |
| Opening an oak door by hand | 我打开了门。 | 我把木门打开了。 |
| Closing the same door | 我关上了门。 | 我把木门关上了。 |
| Taking four oak planks from the crafting grid | 我做了四块木板。 | 我把木板做好了。 |
| Planting wheat seeds | 我种了小麦。 | 我把小麦种下了。 |
| Harvesting mature wheat | 我收了小麦。 | 我收获了小麦。 |
| Picking up one wheat item | 我拿到了小麦。 | 我捡到了小麦。 |
| Taking wheat from the crafting result slot | 我取出了小麦。 | 我把小麦取出来了。 |
| Planting sugar cane on the ground | 我种了甘蔗。 | 我把甘蔗种下了。 |
| Adding one section to an existing cane | 我加了一节甘蔗。 | 我加了一节甘蔗。 |
| Hanging a lantern | 我挂上了灯笼。 | 我把灯笼挂上了。 |
| Setting a lantern on a block | 我放下了灯笼。 | 我把灯笼放下了。 |
| Planting torchflower seeds | 我种了火把花。 | 我把火把花种下了。 |
| Emptying a powder snow bucket onto a block | 我倒出了细雪。 | 我把细雪倒出来了。 |
| Removing a leather cap | 我脱了帽子。 | 我摘下了皮帽子。 |
| Picking up a book | 我拿到了一本书。 | 我捡到了一本书。 |
| Mining deepslate iron ore with a pickaxe | 我在挖铁矿。 | 我在用镐挖铁矿石。 |
| Mining coal ore with a pickaxe | 我在挖煤。 | 我在用镐挖煤。 |
| Breaking a crafting table | 我在拆工作台。 | 我正在拆工作台。 |
| Crafting a stone pickaxe from cobblestone and sticks | 我做了一把石镐。 | 我用石头做了一把镐。 |
| Making one sandstone block | 我做了一块砂岩。 | 我做了一块砂岩。 |
| Putting on gold leggings | 我穿上了护腿。 | 我把金护腿穿上了。 |
| Paddling a boat | 我在划船。 | 我正划着船呢。 |
| Wading through shallow water | 我在水里走。 | 我在水里走路。 |
| Putting oak logs into a chest | 我把木头放进去了。 | 我把木头放进去了。 |
| Taking oak logs out of a chest | 我拿出了木头。 | 我把木头拿出来了。 |
| Adding coal to a furnace | 我加了些煤。 | 我往炉子里加了煤。 |
| Taking the iron ingot from the furnace | 我取出了铁锭。 | 我把铁锭取出来了。 |
| Feeding a cow | 我喂了牛。 | 我给牛喂了食物。 |
| Catching a fish | 我钓到鱼了。 | 我钓到了一条鱼。 |
| Completing a trade | 交易成功了。 | 我完成了一笔交易。 |

These are learning targets. Some verbs and game terms are introduced through the scene before their formal HSK level. [Learner templates](src/main/resources/assets/comprehensible-input/language/learner.json) use the [reviewed names](docs/learning/object-levels.json). [Beginner wording](src/main/resources/assets/comprehensible-input/language/beginner.json) favors familiar spoken phrases that clearly match the action. Six syllables for Beginner and nine for Intermediate are guides. Keep 沙子 in 我在挖沙子, the natural short phrase 挖土, and distinguishing properties such as 有毒的. Explicit object queries and counts retain precise names. When a name is shortened, check **Show answer** or the Anki answer for the original term.

</details>

### Review a Beginner sentence

Press **K → History** and select a Beginner entry, including one in **Interrupted** or **Quiet**. Open **Grammar · HSK 1** (the number varies) to see a grammar point and the words in the original reading. In **我在挖沙子。**, **在** marks an action in progress at HSK 1. **挖** is HSK 6 and **沙子** is HSK 5. Each number refers to that part of the reading. The mod uses the New HSK (2025) syllabus and its own reviewed sentence annotations.

Single item names have a vocabulary label only. **Game vocabulary** and **Everyday word** identify terms outside the list. **Unlisted** indicates a pronunciation or use with no matching entry. **Not yet rated** covers readings without a reviewed match. The guide respects your pinyin and English preferences. Reading it keeps your marks and Anki queue intact.

## History and Anki

Open **K → History** or **Esc → Mandarin → History**. Search by Chinese, pinyin with or without tone marks, or English. Try **打开**, **dakai** or **opened**. Select a row to see when it happened, reveal character-aligned pinyin and English, compare both levels for a captured event, or save to Anki.

- **All** lists recorded occurrences, newest first. Gold timestamps indicate an early switch. Hover over the sentence for its date and status.
- **Interrupted** includes both **Voice interrupted** and **Card replaced early**. Press **Replay** on the row to hear the full original sentence from the beginning with its saved voice and speed, when available.
- **Quiet** shows recognized actions that received no automatic prompt, including repeats. Sentences already marked **Got it** are skipped entirely during automatic play.

Looking up or replaying an entry leaves its position and learning status unchanged. No confirmation or Anki connection is needed. The mod keeps up to **500 recent occurrences** across worlds and restarts in `config/comprehensible-input/action-log.jsonl`. A local writer appends changes and periodically compacts the file. The log stores timestamps, text, voice settings and observed action details. Audio stays in the speech cache. Earlier sessions from before this feature cannot be recovered. To clear this history, close the game and remove only that file.

<a id="study-the-core-decks"></a>

### Chinese in Minecraft on AnkiWeb

Choose one deck for your level. The two decks use the same scenes, so you can move up without having to learn a new set of objects. New decks can take 24 hours to appear on AnkiWeb.

Each deck has **377 regular cards** with Mandarin audio, 359 gameplay GIFs and 18 still images. The front shows simplified Chinese and plays the line. Flip it over for pinyin above each character, an English translation and the recorded scene.

- [Beginner · HSK 1–3](https://ankiweb.net/shared/info/1471402178) uses slower speech and shorter sentences, such as **我做了几根木棍。** (I made a few sticks.)
- [Intermediate · HSK 4–6](https://ankiweb.net/shared/info/482905527) adds details you can verify in the same scene, such as **我用两块木板做了四根木棍。** (I used two planks to make four sticks.)

New cards follow **109 groups across 20 themes**. For example, craft a chest, place it, open it, close it and take it apart. In **Browse**, try `tag:object::chest` for that group or `tag:verb::打开` to see what else you can open. A fresh import follows this sequence when you use **Ascending position** and **Order gathered** under [Display Order](https://docs.ankiweb.net/manual/deck-options#display-order). Reviews follow your own schedule.

You can study offline without Minecraft or AnkiConnect. A card can name materials or quantities visible in the clip even when the game cannot confirm them during live play. Repeated Q drops have no dedicated cards.

The [study guide](tools/anki/STUDY.md) lists all 109 groups and the tags for finding them. Try `tag:object::boat` and listen for **上船** (get in), **划船** (row) and **下船** (get out).

### Connect once

Use this optional connection to send individual sentences from the game to your own deck.

1. Open Anki Desktop with the profile you want. Install [AnkiConnect](https://ankiweb.net/shared/info/2055492159) if needed and restart Anki. This integration requires [API v1](https://github.com/FooSoft/anki-connect/blob/master/API_V1.md) on `127.0.0.1:8765`. For an add-on configured with a key, supply `ANKICONNECT_API_KEY` in the Minecraft launch environment. The mod never stores it in its configuration.
2. In **K → Customize → Anki settings**, select **Test connection**. This reads the profile and normal decks. Choose an existing deck with the arrows or select **Create Minecraft::Mandarin**.
3. Check the profile and deck, then choose **Finish setup**. This creates the requested deck if needed and creates or reuses the **Minecraft Mandarin v1** note type. An incompatible field layout blocks setup. Existing notes and templates are never edited.
4. Return to **History**, select a sentence, and press **Add to Anki**. Only this wording is saved. The Action field and tag identify the specific activity, for example `action::mine_iron`. The front has Chinese and audio. The answer has pinyin above each character, English, and audio. The first field is a stable sentence key for duplicate checks across decks in the chosen profile. A check mark means the note was confirmed during this session.

### Offline and privacy

After setup, saving with Anki closed leaves a request under **Customize → Pending saves**. This button only appears while requests are pending. Reopen Anki with the original profile, select the request and choose **Retry**. Review or discard individual requests before changing destinations. Discarding a request leaves any existing Anki note untouched. **Disable** suspends exports and keeps pending items. Testing a connection is always manual.

The mod saves settings and up to 100 pending sentences with audio in `config/comprehensible-input/anki.json`. Treat this local file as private. Completed requests are removed. System voices use WAV and bundled voices use Ogg. If a clip cannot be prepared, restore the voice and retry. The mod sends no game screenshots, chat or world details. Anki manages any subsequent sync and review scheduling.

## Offline Mandarin with Serena

The Serena build `1.0.0-serena.9` includes 8,778 recordings of 7,475 distinct sentences. We generated them offline with the Serena voice in Qwen3-TTS 1.7B (BF16). Each speed counts separately. Beginner is slower, and Intermediate aims for the pace of someone entering HSK 4. The total includes earlier wording kept for History and Anki.

Try a chest with a bow in it. Take the bow out to hear **我拿出了弓。** in Beginner or **我把弓拿出来了。** in Intermediate. Both recordings are built in.

In Intermediate, pick a lily of the valley to hear **我摘下了铃兰。** (*I picked a lily of the valley.*) The line for picking it up from the ground is **我把铃兰捡起来了。** (*I picked up the lily of the valley.*) If the actions happen in quick succession, check **History** to hear both.

The offline voice covers common actions and world updates. Single words on the hotbar and Tab, manual questions about held items and counts, and some less common combinations rely on local speech. Their caption cards and History work even without it.

Press **K**, open **Level**, choose **Beginner** or **Intermediate** and select **Play example** to hear Serena. Use **K → Customize → Voice volume** to adjust both recorded and synthesized speech. Install only one version of the mod per profile.

When the exact Chinese text has no recording, the mod can use an installed Mandarin voice on macOS. This voice may sound different. The first reading can take a moment and is cached locally for replay. A late reading cannot interrupt a newer caption. **K → History** can also replay an older silent entry. Without a supported system voice, missing recordings still have captions and history. No cloud speech service is used.

At Beginner and Intermediate the mod can prepare a missing pickup recording for the nearest dropped item within six blocks. Only one such job runs at a time. Walking past can cache a sound locally. The card, playback and History entry require an actual pickup. Muting narration or choosing **On demand** prevents new background pickup requests.

See [Serena build instructions](tools/release/README.md#serena) and [credits](tools/release/NOTICE-serena.txt).

## Build from source

See [how to restore the verified audio and run the tests](tools/release/README.md). The source archives do not include the recordings.

## Credits

The mod code is dedicated to the public domain under CC0 1.0. The adapted learning vocabulary uses CC BY-SA 4.0. See the [credits and sources](tools/release/NOTICE-serena.txt) for the New HSK (2025) vocabulary and synthetic Serena recordings.

Mandarin Immersion is an independent fan project. Mojang and Microsoft have not approved or endorsed it.
