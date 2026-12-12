# Saving Minecraft sentences to Anki

**Design proposal · December 12, 2026**  
[Try the interactive preview](anki-preview.html) · [Current sentence library](../src/main/resources/assets/comprehensible-input/sentences.json)

A player hears 我正用斧头砍原木。 while chopping, understands the action, and wants to remember 原木. They finish chopping, press Esc, select the sentence, and save it once. Later, Anki plays the same wording and shows the pronunciation and meaning on reveal.

## What counts as one learning item?

**One selected wording creates one note and one recognition card.** The action groups related expressions. The sentence ID distinguishes them. All four variants describe the same verified action. An English prompt like “I'm chopping a log with an axe” would allow several correct Mandarin answers, so the first release asks learners to understand Mandarin.

| Encounter | Result |
| --- | --- |
| First save of 我正用斧头砍原木。 | Create one note with key `minecraft:zh:axe_log_2` |
| Hear it ten more times | Move the recent entry to the top. No Anki write |
| Save it again in another world or voice | Show Already in Anki. Keep the original media and review history |
| Save 我在用斧头砍原木。 | Create a separate note with the same action tag |
| Save another variant after changing the deck | Add the new variant to the new deck. Leave existing cards where they are |

## Player experience

### First use

1. Replace the existing **Mandarin voice** button with **Mandarin / 普通话学习**. Inside, show **Recent sentences / 最近例句**, **Voice / 语音**, and **Anki settings / Anki 设置**. Keep the voice picker available even when Anki is disabled. Preserve the existing pause behavior.
2. Keep the connection off until the player chooses **Connect to Anki**. Explain that Anki Desktop must be running with [AnkiConnect](https://ankiweb.net/shared/info/2055492159), add-on code `2055492159`. Show the required restart and **Test connection**. Follow the [maintainer's setup guide](https://github.com/FooSoft/anki-connect#install-and-run).
3. Show the active profile and a list of normal decks. Offer **Create Minecraft::Mandarin** or an existing deck. Preview the dedicated **Minecraft Mandarin v1** note type. Only **Finish setup** may create the selected deck and note type. Refuse a conflicting field layout and explain how to choose a different name. Never modify a user's existing template.
4. Save the profile, deck ID and name, note type ID, and preferences locally. No account password, automatic profile switching, or AnkiWeb sign-in. Test connection is read-only and sends no sentence data.

### During play

- Keep the 20 most recent distinct displayed sentence IDs for this world session in memory. Move repeats to the top. Include caption-only events if audio was busy. Capture the selected voice at the time of the event. Clear unsaved history on disconnect. The three-second caption is never a deadline.
- **Esc → Mandarin → Recent sentences** opens with the latest item selected. Each row shows Chinese and its save state. The detail pane offers **Play**, **Show answer**, the destination deck, and **Add to Anki / 添加到 Anki**. Do not select a new random variant while saving. On narrow screens use a list followed by a detail screen, with Back restoring the selection.
- Give immediate feedback inside the menu. **Saving…** disables duplicate clicks. **Added** or **Already in Anki** shows a checkmark. **Pending** persists across restarts. No pop-up interrupts gameplay. No new default hotkey.
- In the preview, the connection button simulates availability. Listening first hides Chinese on the question for comparison. The preview resets on reload. These controls do not connect to Anki or store notes.

## Card design

**Default question** shows large 我正用斧头砍原木。 and plays the Mandarin clip if autoplay is enabled. Keep a replay control. Hide pinyin, the English gloss, tags, and the action name. **Answer** repeats the characters with gold pinyin centered above each one, the translation “I'm chopping a log with an axe.” underneath, and a replay control. Use a dark text color for pinyin in light mode. Avoid fixed widths. Test wrapping on phone screens.

| Ordered field | Example or rule |
| --- | --- |
| SentenceKey | `minecraft:zh:axe_log_2` • first field, hidden from the card face |
| Chinese | 我正用斧头砍原木。 |
| Pinyin | Wǒ zhèng yòng fǔ tou kǎn yuán mù |
| Annotated | Escaped HTML, one ruby pair per character. Leave punctuation outside the pair |
| English | I'm chopping a log with an axe. |
| Audio | `[sound:ci_<content-hash>.mp3]` using the filename returned by Anki |
| Action | `chopping` |

Tags are `minecraft`, `lang::zh`, and `action::chopping`. No world names, chat, usernames, coordinates, server addresses or screenshots. Treat sentence IDs as permanent across library revisions. Never reuse an ID for new vocabulary. Fixes to translations or pinyin must not create another note or overwrite user edits.

Example fields for the [Anki templates](https://docs.ankiweb.net/manual/templates/fields) follow. Generate Annotated from the same Chinese and pinyin used by the HUD, e.g. `<ruby>原<rt>yuán</rt></ruby><ruby>木<rt>mù</rt></ruby>`. Only the renderer supplies markup. Escape all library text.

~~~html
<!-- Question -->
<div lang="zh-Hans" class="sentence">{{Chinese}}</div>
{{Audio}}
~~~

~~~html
<!-- Answer -->
<div lang="zh-Hans" class="sentence">{{Annotated}}</div>
<div class="meaning">{{English}}</div>
{{Audio}}
~~~

Listening first is a possible alternate question template using audio alone. It needs a valid audio file and a replay control. If introduced, explain that changing a shared template affects existing cards. Do not generate both directions automatically.

## Connection and data flow

Use the [AnkiConnect v1 method reference](https://github.com/FooSoft/anki-connect/blob/master/API_V1.md). Target JSON-RPC over local HTTP at `http://127.0.0.1:8765/api/v1`. Detect support with `api.describe`. If this API or a required capability is missing, show a compatibility message. Older version 6 installations would need a separate adapter. **The installed add-on version has not been checked.**

1. On a manual save, freeze the selected text, ID, action, pinyin, gloss, voice, and bound destination. Atomically persist this item before acknowledging it. Use one background worker with a bounded queue and post status updates back to the Minecraft client thread. Gameplay never waits for a request or an encoder.
2. Check `profiles.getActive` and `collection.get`. Match the configured profile and confirm the deck and schema. Pin the collection session on supported calls, verify the profile again after acquiring it, and stop on a session change. Never reuse a previous session token after reconnecting.
3. Search the dedicated note type across the active collection for the exact SentenceKey with `notes.search`. Verify returned fields. A match completes the item without edits. Multiple matches require manual inspection. Use `notes.validate` and reject duplicates again on `notes.create`. Keep one in-flight job per profile and key.
4. Reuse the captured voice plus sentence from the mod's clip cache or regenerate locally. System speech supplies 22,050 Hz mono PCM. Bundled speech uses Ogg files, so load the actual Ogg resource rather than the cache's empty byte marker. Prefer MP3 for [cross-device playback](https://docs.ankiweb.net/media.html). Verify a redistributable local encoder and voice redistribution permissions before release. If audio is unavailable, offer an explicit text-only save or keep pending. Never silently substitute a different voice.
5. Store media with `media.store` and put its returned filename in Audio. Reuse the content hash on retry, checking any existing file before reuse. Store the returned filename in the job. Call `notes.create` once. Record success only after a confirmed result or matching read-back. Media storage and note creation are separate operations. Never delete existing Anki media during recovery.
6. Delete the completed local job and temporary audio. Anki owns scheduling, reviews, edits and sync. The mod does not trigger syncing. Cards and audio may sync later through the user's own Anki settings.

### Recovery and privacy

| Condition | Player experience and recovery |
| --- | --- |
| Anki closed after setup | Save for later. Show count and Retry pending when connected. No repeated background polling |
| Timeout after sending | Keep pending. On retry, look up the key before sending again, including if the game restarted |
| Different profile, missing deck or changed template | Block writes and show expected destination. Require restoring it or explicitly rebinding pending items |
| Missing add-on or rejected credentials | Show setup instructions. Keep secrets out of logs and plain configuration. If secure key storage is unavailable, accept a session-only key |
| Disk full or queue at 100 distinct entries | Explain that the item was not saved. Never silently drop another pending item |
| Player cancels a pending item | Remove only the local request. Never remove an Anki note. Reconcile uncertain outcomes before presenting a success state |

Use a mod-specific directory under Fabric's config directory with atomic file replacement. Store only explicitly requested pending exports. Keep the connection loopback-only, reject redirects, and omit sentence content and credentials from logs. A disabled integration performs no requests. Use short timeouts and manual retries. A player can review and discard pending items before retrying.

## Delivery and verification

1. **Local capture and preview.** Build the recent list and card renderer. Test that changing voices or triggering another caption cannot change a selected item. Check ruby alignment, punctuation, and the four current paraphrases.
2. **Desktop integration.** Test against a fake endpoint first, then an isolated Anki profile. Verify setup, duplicate prevention across decks, saved playback after Minecraft exits, and compatibility with the actual installed add-on. Confirm no writes occur during connection tests.
3. **Failure tests.** Close Anki, save twice, restart Minecraft, reconnect and retry. Expect exactly one note. Repeat after a simulated lost response and profile switch. Check missing audio and a full queue. Verify the existing voice picker and gameplay with integration disabled.

Defer automatic mining, screenshot capture, word extraction, bidirectional sync and in-game reviews. Evaluate listening-first cards after trying the preview.
