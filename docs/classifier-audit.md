# Mandarin measure words in Minecraft 26.4

The audit reviewed the existing classifier assignments by noun and registry type. Of 476 previously assigned entries, 64 changed and 412 stayed the same. Another 256 gained a classifier. The dictionary now uses 28 classifiers across 464 items, 199 blocks and 69 entity types. The other 2,428 entries use uncounted Chinese. The counts include block and inventory versions separately.

## Choosing the noun

| Context | Example | Reason |
| --- | --- | --- |
| Log in the inventory | 我有三块橡木原木。 | 块 treats the game object as a block. 根 is also natural for long logs in everyday Mandarin. |
| Breaking a log | 我在破坏橡木原木。 | The ongoing action needs no number. |
| Stick or carrot | 两根木棍、两根胡萝卜 | 根 describes a long, narrow object. |
| Plant or pot | 一棵橡树树苗、一盆橡树树苗 | The pot changes what is counted. |
| Animal or food | 一只鸡、一块生鸡肉 | The entity and item share an ID but have different nouns. |
| Shell or helmet | 一个海龟壳、一顶铁头盔 | The displayed noun guides the choice even though both can be worn. |
| Artwork or paper | 一幅画、一张纸 | The artwork and sheet take different measures. |
| Soup or melon | 一碗甜菜汤、一片西瓜 | The counted phrase for 西瓜片 already includes 片. |
| Planks and seeds | 两块橡木木板、两粒小麦种子 | The English equivalents use “two oak planks” and “two wheat seeds.” |

## When numbers appear

Ongoing breaking, eating and drinking omit the Mandarin count. Inventory lookup gives an exact count for 1–99 when a classifier is available. Other actions use a classifier for a single verified object. Two takes 两 before a classifier, while 22 uses 二十二. Pinyin uses dictionary tones. These are teaching choices for this mod. Other classifiers can be appropriate in other contexts.

## Maintaining the rules

Edit [classifier assignments](../src/main/resources/assets/comprehensible-input/language/classifier_rules.json) and [readings](../src/main/resources/assets/comprehensible-input/language/classifiers.json), then follow the [dictionary regeneration steps](../README.md#updating-the-dictionary). Registry-specific exceptions override exact IDs, which override suffix rules. An empty classifier explicitly suppresses counting. Potted saplings have a separate form in the generator. Check the Chinese, pinyin and English together, including singular and plural forms. When correcting previously saved wording, account for the original Anki key in Vocabulary.revisedCount. Existing Anki notes remain unchanged.
