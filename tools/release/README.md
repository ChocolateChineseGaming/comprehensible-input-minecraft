# Building the public beta

The public tag is a client-only source snapshot. It contains the runtime dictionary and graded sentences. Audio is available from the release. You can build on Windows, Linux or macOS with Java 25 and Python 3.10 or later. A first Gradle build requires internet access.

## Reuse the published narrator

Download the [beta mod](https://github.com/ChocolateChineseGaming/comprehensible-input-minecraft/releases/download/v1.0.0-beta.1/comprehensible-input-1.0.0-beta.1.jar) to the project root. Run these commands from that directory. Use `gradlew.bat` on Windows.

```sh
python3 tools/release/package.py restore --jar comprehensible-input-1.0.0-beta.1.jar
./gradlew build -Pportable=true -Pversion=1.0.0-beta.1
python3 tools/release/package.py bundle
```

The restore step checks the release SHA-256, copies only the offline sound files and indices, and rebuilds the runtime dictionary from source. It never uses player data or the system speech cache. Run `./gradlew -Pportable=true -PclientTests runClientGameTest` on a machine with a display to exercise the mod in a separate test directory.

## Regenerate spoken content

The recording tool is for maintainers with Apple silicon and Metal. It is not required to play or to rebuild with the released narrator. Use a separate environment with Python 3.12, FFmpeg on the path, `mlx-audio==0.6.11`, `misaki[zh]==0.9.4`, `pypinyin==0.55.0`, NumPy and SoundFile.

Create a local `build/model/` directory and place these files directly inside. Checksums are pinned in [narrate.py](narrate.py).

- [model.safetensors](https://huggingface.co/xun/Kokoro-82M-v1.1-zh-mlx/resolve/26c8c366c30b79517bc79257b31538b2bac46e28/model.safetensors) and [config.json](https://huggingface.co/xun/Kokoro-82M-v1.1-zh-mlx/resolve/26c8c366c30b79517bc79257b31538b2bac46e28/config.json)
- [zm_010.bin](https://huggingface.co/onnx-community/Kokoro-82M-v1.1-zh-ONNX/resolve/6cc0f0d2ebe369a68b0df87c2b65c1af8c0ac3e3/voices/zm_010.bin)

```sh
python3 tools/release/package.py dictionary
./gradlew releaseReadings -Pportable=true
python3 tools/release/narrate.py build/model
python3 tools/release/package.py prepare
./gradlew build -Pportable=true -Pversion=1.0.0-beta.1
python3 tools/release/package.py bundle
```

The generator takes the pinyin used in the captions. It applies third-tone sandhi and adjusts tempo after synthesis. Listen to the short item names, particularly single characters, after regenerating them. Synthesis is stochastic and rebuilding from the model may produce different bytes.

The shareable files are the JAR, MRPACK and SHA256SUMS.txt under `out/releases/1.0.0-beta.1/`. The two installers contain the same JAR. The modpack references the public Fabric API download with SHA-1 and SHA-512 digests. Source archives do not install the mod.

See [credits](NOTICE.txt) for the code, learning vocabulary and synthetic voice.
