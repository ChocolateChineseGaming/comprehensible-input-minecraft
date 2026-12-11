# Comprehensible Input

A client-side Fabric mod for Minecraft Java 26.4. The mod speaks and displays **我在砍树。** (I'm chopping a tree.) above the hotbar during sustained chopping.

## Choose a voice

Press **V** in a world. Use the arrows to browse, **Preview** to listen, and click a voice name to select it across worlds and restarts. The check mark shows the active voice. Gameplay continues while the picker is open. Rebind the shortcut in Controls under Miscellaneous.

On macOS the list comes from the Mandarin voices available to `/usr/bin/say`. Install additional voices in macOS System Settings, then choose **Refresh voices** or reopen the picker. Premium and Enhanced voices appear first. Yun (Premium) is preferred on a fresh install. If system discovery returns no voices or the platform is unsupported, the picker offers three bundled recordings.

The first preview can take a few seconds. The mod generates the line locally in the background, keeps the audio in memory, and uses Minecraft’s Voice/Speech volume control. Chopping still displays a caption if speech is busy or the recording isn't ready. Missed lines never queue up.

## Try it in Survival

Install Fabric Loader 0.20.1 or later and Fabric API for 26.4. Put the [built mod](build/libs/comprehensible-input-1.0.0.jar) in the client’s mods folder.

1. Look at an oak log. Looking alone should produce no caption.
2. Hold attack with an empty hand. The voice and caption should start together once, on the second consecutive tick of breaking the log.
3. Keep chopping through several logs. The voice should play only once and the caption should fade without refreshing, even across brief gaps between blocks.
4. Stop for at least 15 client ticks (about 0.75 seconds), then chop again. The caption should appear again.
5. Break stone or planks. Neither should trigger speech or a caption.

Recognition uses the vanilla `minecraft:overworld_natural_logs` tag. Placed logs of those types also count. Stripped logs and instant breaks such as Creative mode are outside this first milestone. Replay and history are still planned.

## Development

Set `JAVA_HOME` to JDK 25. Run `./gradlew build` to test and package the mod, or `./gradlew runClient` to launch a development client.

## License

Code is CC0-1.0. The macOS voice recordings are excluded from this dedication.
