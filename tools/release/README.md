# Building Mandarin Immersion

## Default build

Use JDK 25 and the Gradle wrapper (Fabric Loom 1.19.7). The first build downloads dependencies. On Windows use `gradlew.bat` and `py -3`. Python 3.10 or later is sufficient for the packaging commands below.

```sh
./gradlew build
python3 tools/release/package.py verify-default
./gradlew -PclientTests gametestClasses
```

The default JAR and sources archive have no recordings. The game can use an installed Mandarin voice on macOS and still displays captions without one. Keep local recordings and their sound map out of Git. Only [the personal development build](../../README.md#system-voices-in-the-personal-development-build) includes those files. Choose a single build mode at a time.

Leave Gradle's configuration cache disabled for this Loom version. With it enabled, the Fabric client manifest can list classes from a previous build or omit them on a fresh checkout. If verification flags the manifest, repeat the same Gradle command with `--no-configuration-cache --rerun-tasks` and verify again. This preserves staged voice resources.

## Serena

### Rebuild with the published recordings

Release **1.0.0-serena.10** uses the recordings from [Serena.9 on GitHub](https://github.com/ChocolateChineseGaming/comprehensible-input-minecraft/releases/tag/v1.0.0-serena.9) or [the same file on CurseForge](https://www.curseforge.com/minecraft/mc-mods/mandarin-immersion/files/10408311). Download the official JAR and run these commands from the project root.

```sh
python3 tools/release/package.py restore --serena --jar mandarin-immersion-1.0.0-serena.9.jar
./gradlew -Pserena=true build
python3 tools/release/package.py bundle --serena
```

Restore checks [the pinned SHA-256](release.sha256), stages only the three voice indexes, the sound map and 8,778 Ogg files, and adds the current runtime vocabulary and credits. Run it again after `clean` or any changes to the staged vocabulary or credits. You do not need a model, personal recordings or a speech service.

The version in [gradle.properties](../../gradle.properties) determines the JAR metadata and output directory. The packager verifies the metadata, credits, dictionary, audio files, sound events and indexes before creating the JAR, MRPACK and `SHA256SUMS.txt` under `out/releases/1.0.0-serena.10/`. CI tests the audio-free checkout first, then restores the pinned release with a CurseForge fallback. Only those three verified files are uploaded.

With a display, run `./gradlew -Pserena=true -PclientTests runClientGameTest` to launch Minecraft in a separate test directory. Some scenarios exercise installed Mandarin speech on macOS. Without a display use `./gradlew -Pserena=true -PclientTests build gametestClasses -x runClientGameTest`.

### Regenerate the audio from the model

When producing a new voice library, the original beta JAR supplies the stable sound IDs used by existing History and Anki entries. The Serena producer generates each recording independently.

Use Java 25. For synthesis on Apple silicon use Metal and a Python 3.12 environment with `mlx-audio==0.6.11`, `numpy`, `scipy`, `soundfile==0.14.0`, `pypinyin==0.55.0` and `sherpa-onnx==2.0.4`. Put FFmpeg on the path for pitch-preserving tempo corrections. The game itself needs none of these Python or audio tools.

1. Set `QWEN` to a local copy of [Qwen3-TTS CustomVoice 1.7B, BF16 MLX](https://huggingface.co/mlx-community/Qwen3-TTS-12Hz-1.7B-CustomVoice-bf16/tree/52f4770fd9726457eae3d3b6aa92047a25a10776). Preserve the speech_tokenizer subdirectory. The producer checks the [pinned files](serena-model.json).
2. Set `ASR` to a directory containing `model.int8.onnx` and `tokens.txt` from [SenseVoice](https://huggingface.co/csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17/tree/2365baeacb507f821a0c8120fcee3d484dba7a07).
3. Set `BETA` to the path of the original 1.0.0-beta.1 JAR. The build checks its SHA-256 against [beta.sha256](beta.sha256). Keep the original in a separate folder.

### Updating the narration

Check the action, object and quantity before changing a shared sentence. The [core expressions](../../src/main/resources/assets/comprehensible-input/language/core-phrases.json) apply to live events that have enough evidence. For example, a click can confirm four planks even if the wood used for them is unknown. A filmed card can mention an ingredient visible in its own recording. Keep that extra detail out of live narration unless the event proves it.

[CorePhrasesTest](../../src/test/java/com/plortinus/comprehensibleinput/CorePhrasesTest.java) sends each reviewed rule through the history renderer and checks the level, pinyin, HSK annotation and recording entry. When changing a reading, give the new wording its own stable key. The replay inventory in the test resources retains earlier sounds for existing History entries. Do not select older phrasings for new events.

After changing a learner sentence, confirm the translation and pinyin in the mod, the matching cards and the public examples. Use a disposable singleplayer world for [drop gestures](../../src/gametest/java/com/plortinus/comprehensibleinput/client/DropGameTest.java), [craft totals](../../src/gametest/java/com/plortinus/comprehensibleinput/client/CraftCountGameTest.java) and [semantic comparisons](../../src/gametest/java/com/plortinus/comprehensibleinput/client/SemanticGameTest.java). The deck media and narration masters stay outside the source tree.

### Preparing recordings

Run from the project root. Exporting readings uses the game's own item, event and pinyin data. Only the historical replay inventory can have empty pinyin.

```sh
python3 tools/release/package.py dictionary --serena
./gradlew releaseReadings -Pserena=true
python3 tools/release/serena.py --model "$QWEN"
python3 tools/release/review_serena.py "$ASR"
```

The producer saves each take separately and resumes after interruption. For a first build with a previously reviewed Serena audition ZIP, pass `--audition path/to/Serena-30-clips.zip` to the producer. Import matches the exact text and pinyin and skips the alternative wording experiment. The default is one reading at a time. Use `--batch-size 6` for batches when memory permits. The batch members, sequence number, random seed, spoken text and prompt are saved alongside the audio.

Check `build/serena/quality.json` for unexpected transcripts, long pauses, timing and pitch outliers. Recognition cannot validate tones. Listen to flagged names and compare readings of the same words at both levels. To record another take of flagged lines, run the following, increasing the take number on subsequent passes.

```sh
python3 tools/release/serena.py --model "$QWEN" --take 1 --only build/serena/retry.json
python3 tools/release/review_serena.py "$ASR"
```

The review tool chooses one take per text and speed in `build/serena/choices.json`. To pin a listening decision, map the reading key to the chosen WAV's SHA-256 in `build/serena/approved.json` and rerun review. List any rejected WAV hashes in a JSON array in `build/serena/rejected.json`. The packager blocks rejected takes. For a small pitch-preserving tempo adjustment, add a numeric `tempo` to the choice after the last review pass. Review regenerates the choices file.

The review pass slows fast Intermediate sentences toward 4.55 Chinese characters per second, measured between the first and last audible samples. This is a project listening target for learners entering HSK 4. The adjustment keeps Beginner slower for shared sentences, preserves pitch and leaves single item names alone. The archive records the target on processed masters to prevent repeated slowdown. Back up the current masters and review decisions before replacing them.

```sh
python3 -m unittest discover -s tools/release -p 'test_serena.py'
python3 tools/release/package.py prepare --serena --jar "$BETA"
./gradlew build -Pserena=true
./gradlew -Pserena=true -PclientTests runClientGameTest
python3 tools/release/serena.py --archive
python3 tools/release/verify_serena.py --development --jar "$BETA"
```

The development check reads the JAR in `build/libs/` and leaves installations alone. To play from the prepared development tree use `./gradlew runClient -Pserena=true`. A subsequent build reuses the selected lossless recordings in `out/serena-library/` when the model, text, pinyin and speed match. The cache and all model files stay outside both installers.

For a release, run `python3 tools/release/package.py bundle --serena` followed by `python3 tools/release/verify_serena.py --jar "$BETA"`. The `mandarin-immersion-<version>.jar`, `.mrpack` and checksums go to `out/releases/<version>/`. The pack includes the same JAR. The Gradle archive and Fabric ID still use `comprehensible-input` for compatibility. The [English project listing](DESCRIPTION.md) includes a short summary and a longer description for players.

The final verification decodes every packaged Ogg, compares its waveform and duration with the matching WAV and checks the prior sound IDs. For text shared by both levels, it checks that the Beginner recording lasts longer from the first audible sound to the last. It also compares the number of audible 10 ms windows using the game's volume threshold, so a pause alone cannot make a reading count as slower. See `out/serena-library/Verification.json` for the results.

Open `out/serena-library/Listen.html` beside its `masters` folder for offline search, playback and level comparison. Mark readings for another take and export the list. The `--only` option also accepts this text file. Use a new take number for each revision. Archived masters stay selected until you pin the replacement WAV's SHA-256 in `approved.json`, run review again and rebuild. Keep your previous archive if you need to return to individual older takes.

## Archived public beta

The public tag is a client-only source snapshot. It contains the runtime dictionary and graded sentences. Audio is available from the release. You can build on Windows, Linux or macOS with Java 25 and Python 3.10 or later. A first Gradle build requires internet access.

### Reuse the published narrator

Download the [beta mod](https://github.com/ChocolateChineseGaming/comprehensible-input-minecraft/releases/download/v1.0.0-beta.1/comprehensible-input-1.0.0-beta.1.jar) to the project root. Run these commands from that directory. Use `gradlew.bat` on Windows.

```sh
python3 tools/release/package.py restore --jar comprehensible-input-1.0.0-beta.1.jar
./gradlew build -Pportable=true
python3 tools/release/package.py bundle
```

The restore step checks the release SHA-256, copies only the offline sound files and indices, and rebuilds the runtime dictionary from source. It never uses player data or the system speech cache. Run `./gradlew -Pportable=true -PclientTests runClientGameTest` on a machine with a display to exercise the mod in a separate test directory.

### Regenerate the archived Kokoro narration

The recording tool is for maintainers with Apple silicon and Metal. It is not required to play or to rebuild with the released narrator. Use a separate environment with Python 3.12, FFmpeg on the path, `mlx-audio==0.6.11`, `misaki[zh]==0.9.4`, `pypinyin==0.55.0`, NumPy and SoundFile.

Create a local `build/model/` directory and place these files directly inside. Checksums are pinned in [narrate.py](narrate.py).

- [model.safetensors](https://huggingface.co/xun/Kokoro-82M-v1.1-zh-mlx/resolve/26c8c366c30b79517bc79257b31538b2bac46e28/model.safetensors) and [config.json](https://huggingface.co/xun/Kokoro-82M-v1.1-zh-mlx/resolve/26c8c366c30b79517bc79257b31538b2bac46e28/config.json)
- [zm_010.bin](https://huggingface.co/onnx-community/Kokoro-82M-v1.1-zh-ONNX/resolve/6cc0f0d2ebe369a68b0df87c2b65c1af8c0ac3e3/voices/zm_010.bin)

```sh
python3 tools/release/package.py dictionary
./gradlew releaseReadings -Pportable=true
python3 tools/release/narrate.py build/model
python3 tools/release/package.py prepare
./gradlew build -Pportable=true
python3 tools/release/package.py bundle
```

The generator takes the pinyin used in the captions. It applies third-tone sandhi and adjusts tempo after synthesis. Listen to the short item names, particularly single characters, after regenerating them. Synthesis is stochastic and rebuilding from the model may produce different bytes.

The shareable files are the JAR, MRPACK and SHA256SUMS.txt under `out/releases/1.0.0-beta.1/`. The two installers contain the same JAR. The modpack references the public Fabric API download with SHA-1 and SHA-512 digests. Source archives do not install the mod.

See [credits](NOTICE.txt) for the code, learning vocabulary and synthetic voice.
