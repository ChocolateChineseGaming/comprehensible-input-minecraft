# Mandarin narration audit for Minecraft 26.4

The review covered all 86 hand-written lines in 42 groups and 24 generated templates. The 21 revised hand-written lines have new sentence IDs and recordings. Older Anki notes retain their original wording. Dictionary coverage tests verify structure and alignment. They cannot establish that every generated combination sounds natural.

## Hand-written groups

| Observation | Decision | Lines revised |
| --- | --- | ---: |
| Active breaking of a log with a listed axe | Name the log and axe. A log may be part of a building. With an empty hand or a different tool, use the general breaking template. | 4 |
| Stone | Replace quarrying with neutral ongoing mining. | 1 |
| Coal, diamond, redstone, emerald, lapis and quartz ore | Identify ore explicitly. Neither a resource drop nor a successful break follows from mining progress. | 12 |
| Other mining and digging | Retain ongoing wording. Route distinct blocks such as podzol, grass blocks and red sand through the exact block lookup. | 0 |
| Cooked chicken | Use 熟鸡肉. The item cannot establish how it was cooked. | 2 |
| Milk | Keep 牛奶 equally explicit in both variants. | 1 |
| Other food and drinks | Check active use and animation. Identify enchanted golden apples separately through the fallback. Separate water from potions. | 0 |
| Ladder | Require upward movement and state the direction in both variants. | 1 |
| Swimming, running and riding | Retain movement checks. Exclude rafts from boat-specific narration. | 0 |

## Generated templates

| Group | Evidence and limits |
| --- | --- |
| Crosshair, hand, inventory | Describe the targeted object, main-hand stack or inventory count at lookup time. The crosshair cannot establish the player's attention. Omit unsupported numbers. |
| Breaking, eating, drinking | Require a matching active target or use animation. Verify the tool and block against Minecraft's current destroy target. |
| Finish eating | Require the completion callback. Both variants express completion without claiming recency. |
| Pickup | Check packet recipient, item and amount. No inference from block destruction. |
| Place, craft, drop, open | Require local integrated server evidence for the same player. Check the placed state, crafting result, dropped entity or newly opened matching menu. Avoid recency claims when captions wait for a menu to close. |

When adding variants, review the Chinese, pinyin, English and actual event together. A more specific version needs a separate evidence rule when it adds an instrument, quantity, result, cause or prior occurrence. Intention and emotional state are outside this model.
