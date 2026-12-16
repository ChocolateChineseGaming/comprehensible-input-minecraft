# Serena

This source snapshot builds Mandarin Immersion 1.0.0-serena.7 for **Minecraft Java Edition 26.4**. To play, follow the [installation instructions](../../README.md#install) instead.

## Rebuild the mod

Install JDK 25 and Python 3.10 or later. The included Gradle wrapper downloads its dependencies on the first run. The build uses Fabric Loom 1.19.7.

1. Download `mandarin-immersion-1.0.0-serena.7.jar` from the [Serena.7 release](https://github.com/ChocolateChineseGaming/comprehensible-input-minecraft/releases/tag/v1.0.0-serena.7) and place it in the project root.
2. Run these commands from that directory. On Windows use `py -3` and `gradlew.bat`.

```sh
python3 tools/release/package.py restore --jar mandarin-immersion-1.0.0-serena.7.jar
./gradlew build
```

The Python command checks the JAR against [the pinned SHA-256](release.sha256), reads only the sound indexes and 6,794 synthetic recordings, and stages them with the vocabulary and [credits](NOTICE-serena.txt) from source. It replaces the generated directory `build/serena/resources`. Run it again after `clean` or changes to the staged vocabulary or credits. No model or external speech service is needed.

Gradle compiles the Java sources and runs the unit tests. The resulting mod is `build/libs/comprehensible-input-1.0.0-serena.7.jar`. The internal ID stays `comprehensible-input` for compatibility with existing Minecraft profiles. The release filename uses the new display name.

## Client tests

Use `./gradlew -PclientTests gametestClasses` to compile the graphical checks. Running `./gradlew -PclientTests runClientGameTest` requires a desktop and opens a separate Minecraft test client. Some scenarios exercise installed Mandarin speech on macOS. Use an isolated test directory for client tests.

The source includes the reviewed in-game text and vocabulary. The full HSK source data, local development profiles, generated speech library and player history are excluded. The mod JAR is required to restore the recordings.
