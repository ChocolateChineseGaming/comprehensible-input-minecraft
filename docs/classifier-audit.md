# Mandarin measure words in Minecraft 26.4

The dictionary uses 35 classifiers across 506 items, 198 blocks and 69 entity types. The other 2,387 entries use uncounted Chinese. The counts include block and inventory versions separately.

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
| Planks | 两块橡木木板 | The English equivalent is “two oak planks.” |
| Flower heads | 一朵虞美人、铃兰 × 1 | A poppy shows a single bloom. Lily of the valley, blue orchid and azure bluet show several blooms per inventory item. The number in the details counts items. |
| Seeds | 西瓜种子 × 1、南瓜种子 × 4 | Each icon shows several seeds. Inventory details show the item count. The spoken sentence omits the number of individual seeds. |
| Sugar cane and raw iron | 甘蔗 × 1、粗铁 × 2 | Inventory units tell us little about the number of stalks or pieces. Adding a section to a standing cane gives a separate, observable action. |
| Iron, gold and copper nuggets | 我拿着铁粒。 | 粒 is already part of each name. The details retain the inventory count. |
| Book and quill | 我拿着书和笔。 | 和 is the everyday conjunction. The exact inventory label remains 书与笔 × 1. Ordinary books still take 本. |
| Powder snow bucket | 我拿着一桶细雪。 | The bucket measures its contents. The item lookup gives 细雪桶 and the block lookup gives 细雪. |
| Arrows and shields | 两支箭、两面盾牌 | The two nouns require different measure words. |
| Wheat and a hay bale | 小麦 × 2、两捆干草 | The stack count alone cannot establish how many stalks or bundles the wheat represents. |

## Checking the three views

Compare the icon with a single item in the main hand and the result of placing or using it. When the sprite extends beyond the edge of the screen, check the full icon as well. In a separate inventory check, split two items across two slots. The held stack and the inventory total answer different questions.

The 26.4 check covered 1,685 item IDs with the default resources. It excluded the empty air slot. Of these, 1,166 produced a block, 147 produced another result such as a vehicle, a released creature or poured water, and 372 had no direct placement to compare. For every item, the check also compared Beginner and Intermediate hotbar wording. Intermediate gameplay screenshots covered 388 of the items, including an example from every placeable block class.

| What the player sees | What the number tells us |
| --- | --- |
| Four melon seed items | The details show 西瓜种子 × 4. The number of individual seeds is unknown. |
| A plant with several blooms | Use 我摘了花。 for Beginner. The Intermediate line can name the plant, as in 我摘下了铃兰。 |
| A poppy followed by its dropped item | Picking and picking up are separate events. In Follow actions, a pickup during the picking line stays in History. |
| More pink petals or wildflowers in the same space | Four coverage states describe how much of the surface is covered. Use 些 without assigning a blossom count. |
| A door or a bed | Two block positions form one item. |
| Snow, candles or turtle eggs | One occupied position may contain multiple layers or objects. Check the actual state before describing the total. |

Review the action separately whenever the item and resulting block have different names. For example, planting melon seeds produces a melon stem. The hand, the planting action and the target lookup each have their own wording.

On the integrated server, check the actual placement stack before it is consumed and the resulting block after its state has been applied. This distinguishes cocoa beans, glow berries, torchflower seeds, pitcher pods, redstone dust and powder snow from their resulting blocks. The two field crops also need farmland. The hanging property distinguishes hanging a lantern from putting one down. Older events with no orientation use 装上.

## When numbers appear

Ongoing breaking, eating and drinking omit the Mandarin count. Inventory lookup gives an exact spoken count for 1–9,999 when a classifier is available. Other counts appear as digits in the details. Two takes 两 before a classifier, while 22 uses 二十二. Inventory lookup uses dictionary tones. In selected learner sentences the pinyin reflects tone changes in 一.

Crafting uses the output stack of the individual take. One stick gives “我做了一根木棍。” Four sticks give “我做了几根木棍。” This does not estimate the total from repeated Shift-click operations.

## Maintaining the rules

Edit [classifier assignments](../src/main/resources/assets/comprehensible-input/language/classifier_rules.json) and [readings](../src/main/resources/assets/comprehensible-input/language/classifiers.json), then follow the [dictionary regeneration steps](../README.md#updating-the-dictionary). Registry-specific exceptions override exact IDs, which override suffix rules. An empty classifier explicitly suppresses counting. Potted saplings have a separate form in the generator. Check the Chinese, pinyin and English together, including singular and plural forms. When correcting previously saved wording, account for the original Anki key in Vocabulary.revisedCount. Existing Anki notes remain unchanged.
