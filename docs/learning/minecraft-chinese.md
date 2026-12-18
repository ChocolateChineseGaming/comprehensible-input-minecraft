# 玩家怎样用 Minecraft 学中文

2026 年 12 月 14 日 · 中文初级 HSK 1–3 与中级 HSK 4–6 · Minecraft Java

**最值得做好的，是让玩家听清自己刚做了什么。** 能认出“苹果”，还要听得出“捡到了苹果”和“吃完苹果了”的区别。玩得忙时漏了一句，事后能从当时的动作找回来。这个体验可以用几分钟的生存游戏验证。

这次精读了 5 个 Reddit 社区的 18 个主题，选取 14 个公开 GitHub 反馈，核对 12 个 Minecraft 相关项目。另查了两项直接研究 Minecraft 中文学习的资料。以下标明哪些是亲历、愿望、产品说明和本机检查。没有安装竞品，也没有改动游戏设置。

## 先看四个判断

1. **最直接的对手是 Learn or Die。** 它会根据操作说中文，还能关掉测验和自动考试。它的新版也会丢弃排队的中间动作。最值得比较的是连续操作时，玩家能不能既听清上一句，又跟得上当前画面。[版本说明](https://github.com/Larenlearn/learn-or-die/releases/tag/v0.6.9)、[设置明细](https://github.com/Larenlearn/learn-or-die/blob/main/docs/settings.md)。
2. **初级从第一分钟就给短句。** 有人切换游戏语言后只认得水果和材料，有人直接提出需要“动作＋对象”。优先让玩家用同一个物品听懂多个常用动词。[中文界面体验](https://www.reddit.com/r/ChineseLanguage/comments/1dlemze/is_it_worth_it_to_play_games_in_chinese_if_i_can/)、[LinguaCraft 的中文例子](https://github.com/ke-u/LinguaCraft/issues/21)。
3. **先守住分级原句。** 本地选了 16 个动作。假设只有当前离线包、用 Yun 且无系统合成，初级 5 句有原句录音，8 句只有其他表述，3 句没找到音频。有声音时也可能从“木头”退回“橡木原木”。详见后面的逐句核对。
4. **把复习交给玩家。** [SayIt](https://github.com/SpicesFire/SayIt/blob/808008040d0d253f35bfe03a615e0a247bdc6b0f/src/main/java/com/spicesfire/sayitenglish/client/DictionaryScreen.java#L229-L265)已经能把词汇导出到 Anki。我们可以让玩家找回刚才被打断的原句，重听、对比初中级说法，再挑一句存到 Anki。保存与“听懂了”分开。[项目现有流程](../../README.md)。

## 亲手玩时，他们卡在哪里

六个主题都涉及 Minecraft 的中文界面或学习资源。有些主帖谈多款游戏，表中只取明确提到 Minecraft 的部分。点开原帖后，可用表中的英文片段定位回复。

| Reddit 主题 | 玩家说了什么 | 对这个项目的提示 |
| --- | --- | --- |
| [用中文玩，最喜欢哪款？](https://www.reddit.com/r/ChineseLanguage/comments/kypd8w/favorite_game_to_play_in_chinese/) · 2021 | 一人给 Minecraft 单设 Pleco 分类，举出马铃薯、钓鱼竿等。紧接着有人说只有汉字，既看不到拼音也听不到读音。 | 让物品名可以听，保留主动存卡。初学者的词义、读音、字形需求可以同时存在。帖内搜 `audiolize`。 |
| [几乎看不懂，值得玩吗？](https://www.reddit.com/r/ChineseLanguage/comments/1dlemze/is_it_worth_it_to_play_games_in_chinese_if_i_can/) · 2024 | 一位实际换成中文的玩家说，自己只认出水果和材料，感觉帮助不大。 | 以同一个苹果测“捡到”和“吃完”。仅能认出画面上的苹果，仍不能说明听懂动作。帖内搜 `fruits and material`。 |
| [Minecraft 1.16 拼音资源包](https://www.reddit.com/r/ChineseLanguage/comments/mkqpyk/minecraft_116_pinyin_resource_pack_link_to_google/) · 2021 | 有人专门找中文加拼音，有人说受够了不断打开 Pleco 查字。 | 拼音随字显示，尽量让玩家留在游戏中。这个老帖能说明需求，不能保证旧包适配今天的游戏。搜 `check Pleco`。 |
| [把汉字铺到方块上](https://www.reddit.com/r/ChineseLanguage/comments/1h4f2un/i_made_a_minecraft_resource_pack_that_adds_%E6%B1%89%E5%AD%97_to/) · 2024 | 有人希望放方块时能听到读音。另有人觉得高反差文字铺满场景很突兀，也有人提醒部分词很少在日常生活中使用。 | 顶部只出现一张卡，精确物名留在答案。搜 `sound files`、`jarring` 或 `daily life`。 |
| [通过玩游戏学中文](https://www.reddit.com/r/ChineseLanguage/comments/jrgpm9/learning_by_gaming_what_would_you_recommend/) · 2020 | 一名玩家换成中文后遇到许多新词，特意做了一组 Pleco 卡片。 | 保留手选原句。这个例子说明有人愿意复习，不能据此认定他们都使用 Anki。搜 `Pleco`。 |
| [挑一款可以用中文玩的游戏](https://www.reddit.com/r/ChineseLanguage/comments/1s00lze/looking_for_videogame_to_play_in_chinese/) · 2026 | 一名曾用 Minecraft 接触多种语言的玩家也开始用它学中文，重视熟悉词汇和随时换语言。 | 英文菜单和中文旁白分开，玩家无需先学会中文菜单。搜 `7th language`。 |

**专名也有吸引力。** 一位[陪孩子玩 Minecraft 的家长](https://www.mamababymandarin.com/turn-minecraft-obsession-into-chinese-learning/)说，孩子喜欢在中文课里聊合成和建造，连游戏生物的名字也学了。对我们来说，初级自动说“木头”，同时允许玩家点开 Show answer 查到“橡木原木”，就能保留这种兴趣。可以分别观察玩家平时愿意听什么、主动想查什么。这篇家庭博客含推广链接，未计入 Reddit 样本。

## 想找人一起玩的学习者

| Reddit 主题 | 实际体验或期待 | 对这个项目的提示 |
| --- | --- | --- |
| [HSK 2–3，想轻松玩游戏](https://www.reddit.com/r/language_exchange/comments/1w3omb5/offering_english_dutch_seeking_mandarin_chinese/) · 2026 | 发帖人想找愿意慢一点、说简单句的搭档，举了 Minecraft 和星露谷，喜欢边做事边聊天。 | 保留短而完整的动作句。语速和句长都要测，不能据此定死某个语速。 |
| [想在游戏里把声音和物品连起来](https://www.reddit.com/r/language_exchange/comments/13iqzwm/) · 2023 | 想象走到树边听见相应中文，需要食物时和同伴递苹果或牛排。属于招募愿望。 | 指向物品可主动查。看到树并不能推出正在砍树，丢出苹果也不等于给了某个人。 |
| [在中文学习服务器里生活](https://www.reddit.com/r/ChineseLanguage/comments/ggly70/minecraft_server_for_chinese_learners/) · 2020 | 玩家自述在服务器用中文谈烹饪和买卖，巩固熟词，也接触铲子、面包、砖块等词。 | 在单人世界也能围绕做东西、吃东西组织有用的句子。老帖不保证服务器今天仍在运营。 |
| [在 Minecraft 里练习中文](https://www.reddit.com/r/MinecraftBuddies/comments/1of6snk/) · 2025 | 学习者自述口语落后于书写和语法，希望和会中文的人玩原版或轻量模组。 | 旁白可以提供跟读材料。这里还有真人交流的需求，不能把听旁白等同于会对话。 |
| [用合作游戏练听力](https://www.reddit.com/r/ChineseLanguage/comments/go0zwd/) · 2020 | 一名回帖者试过 Minecraft，看中动词、名词与协作，希望能在轻松环境中夹用英语。 | 保留英文支援入口，理解后可单独关掉英语。 |
| [基岩版生存服语言交换](https://www.reddit.com/r/MinecraftBuddies/comments/1jheoxs/looking_for_people_to_play_and_language_exchange/) · 2025 | 中文母语者想练英语，回帖者也想一起练普通话和英语。 | 招募试玩时先写清 Java 版本和单人限制。基岩版需求不能算成 Fabric 模组的直接用户。 |

## 看中文实况时，哪些内容能跟上

| Reddit 主题 | 观看反馈 | 对这个项目的提示 |
| --- | --- | --- |
| [学习者讨论 Chocolate Chinese Gaming 的难度](https://www.reddit.com/r/ALGMandarin/comments/1u7sfsu/found_a_new_mandarin_ci_lets_play_creator/) · 2026 | 有人觉得 Minecraft 系列能大致跟上，有人觉得还偏难。几位提到熟悉游戏、画面与讲解一致很有帮助。 | 试玩时把 Minecraft 熟手和新手分开。该社区的 Level 与 HSK 是两套分级，不能互换。 |
| [从背词表转向游戏解说](https://www.reddit.com/r/ChineseLanguage/comments/1w45sar/ressources_i_found_for_learning_mandarin_on/) · 2026 | 发帖者听普通游戏主播时很挫败，推荐上述频道，特别看重动作、环境和制作相关表达。 | 先讲玩家能看见的变化，减少缺乏画面依据的长解释。 |
| [想找中文的 Minecraft 实况主](https://www.reddit.com/r/ChineseLanguage/comments/1wubdyx/chinese_gaming_youtubers/) · 2026 | 发帖者小时候跟 Minecraft 视频学了英语，想用相似方式练中文。回帖有人推荐该频道，也有人追问哪款游戏最容易。 | 让玩家试听一个完整动作，再选级别。保留现有 Play example。 |
| [Tanjie 的 Minecraft 系列](https://www.reddit.com/r/ChineseLanguage/comments/1xcwpz1/i_think_ive_found_my_favourite_way_to_practise/) · 2026 | 发帖者喜欢边玩边解释词义、吐字清楚。评论里有人嫌屏幕英文分走注意力，也有人希望字幕可以切换。 | 初级保留拼音和英语的独立开关。释义放在回看中。搜 `extensive listening`。 |
| [想看初级中文生存实况](https://www.reddit.com/r/dreaminglanguages/comments/1olsfp1/help_amber_from_blabla_chinese_understand_the/) · 2025 | 有观众专门请求初级中文 Minecraft 长视频，连创作者学着玩也愿意看。 | 第一晚的普通动作就有学习价值。愿意看长视频不等于愿意听每一次点击。 |
| [靠反复出现的表达练听力](https://www.reddit.com/r/ChineseLanguage/comments/12pusr3/my_listening_skills_are_trash_compared_to_my/) · 2023 | 回帖者举 Minecraft 和塞尔达的例子，认为看主播多次在相似情境说同一句，有机会听出来。 | 初级保留稳定句型，在不同的真实场景再出现。不要把主播随口说的想法变成玩家的内心独白。 |

本节前三帖都提到 Chocolate Chinese Gaming。学习者讨论的是频道的[游戏视频](https://www.youtube.com/watch?v=j9m5JoSin-c)，不能当作本模组的用户评价。作为参照，[LinguaFlow 的 Minecraft 入门视频](https://www.youtube.com/watch?v=TE06Zge7DyQ)简介里，创作者自己提到一紧张就说快了。观看者可以暂停，正在操作的玩家还要处理画面变化。

## 十二个 Minecraft 相关项目

### 捡到一块橡木原木时，玩家会遇到什么

| 项目 | 玩家看到或听到什么 | 玩家接下来做什么 |
| --- | --- | --- |
| [本项目](../../README.md) | 初级目标是“我捡到了木头”，中级是“我把木头捡起来了”。Show answer 保留精确名称。 | 继续玩。想重听、对比分级或存到 Anki 时再操作。目标句能否原样播出取决于语音条件，见本机核对。 |
| [SayIt](https://www.spicesfire.com/sayit/learn-chinese/) | 官网对 Oak Log 列出的词是“橡木原木”，四个汉字各配一个拼音音节。 | 遇到新物品时按所选方式说出、输入或选出名称。初级练习的重点是物名。 |
| [Mandarim Craft 说](https://github.com/TalaoBarbosa/Mandarin-mod) | 作者明确把“橡木原木”简化成“木头”。 | 用更短的词练普通话。具体触发时机仍需实机核对。 |
| [Learn or Die](https://www.curseforge.com/minecraft/mc-mods/learn-or-die-chinese) | 中文包用“我捡到木头，十二根”示范一组木头的拾取和计数。没有说明是哪种木头或单个时的原句。 | 可以只听旁白，也可以打开测验。示例把动作放在前面，数量放到后面。 |
| [LinguaCraft](https://github.com/ke-u/LinguaCraft) | 公开说明是拾取时提示名称，提示随掌握程度减少。没有核实这一项的中文措辞。 | 按提示说出或输入名称。学习词汇可在记录中回看。 |

**拿这段操作做一次盲听。** 同一个物品先捡起、再放下，事后只放声音，让玩家指出是哪一步。再单独问他想不想知道这是什么木头。这样能分开观察动词理解和专名兴趣。表中只有本项目调用了本机代码，其余均按厂商或作者的示例对照。

### 最值得对照的三款

**1 · Learn or Die 的中文包，直接对照动作旁白。** 它会描述挖掘、采集、放置、门、容器和天气等，配汉字、拼音、翻译与快慢两档离线中文。还能对准对象主动查，并在词典里重听已学内容、看语法。官方中文包页和发布说明列出 Java 1.21.1 与 26.3，Fabric、NeoForge。[中文包](https://www.curseforge.com/minecraft/mc-mods/learn-or-die-chinese)、[功能与词典](https://github.com/Larenlearn/learn-or-die)。

- **连续操作**。[0.6.9 发布说明](https://github.com/Larenlearn/learn-or-die/releases/tag/v0.6.9)明确记录了旧版追不上游戏的问题。现在先把当前句读完，之后只说最新动作。调研时我们的初级 Auto 在前一秒之后，对即将结束的语音最多再给半秒，长句可以让位。两者都舍弃中间的排队播报。后续的[初级调整](immersion.md)给短句留出了说完的时间。
- **重复和测验**。[官方默认值](https://github.com/Larenlearn/learn-or-die/blob/main/docs/settings.md)把持续同一动作和再次开始同一句分开。持续操作默认只在开始提示，再遇同一句默认隔 10 秒。移动默认关，拼音可临时查看。Quiz 和 Exam 各自可关，惩罚可选无。公平比较时要把这两项都关掉。
- **复习**。它把答对和学会联系起来，可以设定何时再出现。我们让玩家自行点 Got it，保留被打断和当时静默的动作。要比较的是玩家能否找到某次没听清的原话，官方词典说明不足以判断它在这项任务中的表现。

**2 · SayIt，对照开口、提示和 Anki。** 初级从物品名开始，中级加入地点、数量等，高级加入动作句。可用语音、打字或选择题，惩罚也可关闭。支持普通话、拼音、慢读和词典。[普通话教学页](https://www.spicesfire.com/sayit/learn-chinese/)、[分级与兼容表](https://github.com/SpicesFire/SayIt)、[1.3.10 发布页](https://github.com/SpicesFire/SayIt/releases/tag/v1.3.10)。仓库列出了 26.4，部分介绍页还停在 26.3。

- **中文怎么写**。[它的公开中文句库](https://github.com/SpicesFire/SayIt/blob/808008040d0d253f35bfe03a615e0a247bdc6b0f/language-data/zh_cn.json#L133-L154)里，游泳场景既有“我在游泳”，也有“水很冷”。前者是动作，后者是感受。作为开口练习可以扩展情境，自动代玩家说话时必须只讲能够核实的事实。这里核对的是可选文本，无法据此确定每次实际出现哪句。
- **复习怎么走**。[导出实现](https://github.com/SpicesFire/SayIt/blob/808008040d0d253f35bfe03a615e0a247bdc6b0f/src/main/java/com/spicesfire/sayitenglish/client/DictionaryScreen.java#L229-L265)把已学物品和生物写成带读音、母语释义及标签的制表符分隔文本，供 Anki 导入。[本项目](../../README.md)通过 AnkiConnect 按玩家选择保存一次动作的完整句子，语音可用时附音频。演示时可以用同一个苹果对比“记物名”和“记刚才那句话”。

**3 · LinguaCraft，对照重复频率和学习记录。** 玩家通过说或输入名字取得物品，提示随熟练度减少。简繁中文都有，语音朗读需对应扩展。可在 Discoveries 查找和听词。提示间隔内的新词也能先留在记录中。[功能说明](https://www.curseforge.com/minecraft/mc-mods/linguacraft)、[仓库文档](https://github.com/ke-u/LinguaCraft)。

- **最值得借鉴的区别**。它有控制整体提示间隔的机制，也有针对已答对物品的保护时间。玩家很容易把两者混在一起。[实际提问](https://github.com/ke-u/LinguaCraft/issues/16)、[维护者答复](https://github.com/ke-u/LinguaCraft/issues/16#issuecomment-6827259661)。我们可以把同句去重留在后台，玩家只需知道最近没出声的动作去哪里找。
- **最接近我们目标的反馈**。[一位用户用中文举例](https://github.com/ke-u/LinguaCraft/issues/21)，单看“安山岩”会不清楚是在教名词还是挖掘动作，希望学到动词搭配、动作阶段，以及自愿复习。[维护者当时说仍需评估](https://github.com/ke-u/LinguaCraft/issues/21#issuecomment-7125598582)。不能仅凭问题已关闭就说功能已经上线。

### 另外九个方案各解决一件事

| 项目及出处 | 怎么用 | 对我们的启发 |
| --- | --- | --- |
| [Mandarim Craft 说](https://github.com/TalaoBarbosa/Mandarin-mod) | 葡语使用者学普通话。项目自述选了 115 个短词，特别举出用“木头”代替“橡木原木”，并练声调与量词。 | 这一简化思路已有先例。重点检验短词是否仍能区分物品，例如生鸡肉和熟鸡肉。 |
| [Chinese Teacher · Pinyin Speaker](https://github.com/PelayoGarrido/chinese-teacher-minecraft-mod) | 瞄准、手持、悬停时给出汉字、拼音、西语，按键可听中文或西语。还覆盖背包和菜单。 | 物品查询要快。若玩家只是扫过场景，保持安静。 |
| [Gentle Immersion · Sprekka](https://www.curseforge.com/minecraft/mc-mods/gentle-immersion-sprekka) | 只逐步替换遇见过的名称，可临时看回母语，还能用两种语言搜物品。 | 即使练中文，也要保留熟悉的检索方式。别用换界面语言来强迫沉浸。 |
| [MineLingo](https://modrinth.com/mod/minelingo) | 拾取和制作触发选择题，有词典、题目队列及简繁中文。 | 在复习时按主题组织内容。游玩时不积压待完成任务。 |
| [LangMod](https://github.com/DylanTopic/MinecraftLanguageMod) | 首次拿到物品要说名字，普通话提示用颜色区分声调。有拼音纠读表。 | 语音、拼音、文字要一起核对。不要假定正确拼音必然带来正确语音。 |
| [LanguageCraft](https://www.curseforge.com/minecraft/mc-mods/languagecraft) | 拾取、合成和从箱子取物都能练名称，可以排队作答，也有不扣物品的学习模式。 | 取出、放入和打开箱子值得分别考虑。动作触发不必绑定奖励或惩罚。 |
| [HanziResourcePack](https://github.com/WinterAlexander/HanziResourcePack) | 把汉字放在方块纹理上，另有拼音版和移除原纹理的挑战版。 | 对认字有吸引力。普通游玩应保留场景本身，避免全世界铺字。 |
| [Chinese for Learners](https://github.com/LAntoine/chinese-for-learners-minecraft-language-pack) | 资源包提供汉字加拼音和纯拼音两种语言显示。 | 拼音是基础帮助。仅有拼音难以区分词义和完成状态。 |
| [AnkiCraft · the-loco-motives](https://github.com/the-loco-motives/anki-craft) | 通过 AnkiConnect 在 Minecraft 里复习已有卡组，支持图片、声音和撤销。 | 可以让玩家在游戏里遇到新句，稍后在 Anki 复习。先把这个方向做顺。 |

表内按学习任务挑选，含正式模组、公开仓库与资源包。仓库自述的功能不等于已实机验证。没有把下载次数、星标或热帖票数当成中文用户规模。部分产品支持许多语言，不能把总使用量归给中文。

## 十四条竞品反馈，哪些已经处理了

表内按主题合并了 14 个 GitHub 问题。中文例子单独标明。其余问题涉及通用的游戏交互或其他语言，适合作为测试情境。状态以公开讨论和文档为准。

| 谁遇到了什么 | 维护者回应或后续情况 | 我们可以复测什么 |
| --- | --- | --- |
| [Learn or Die 3](https://github.com/Larenlearn/learn-or-die/issues/3) · 挖蜘蛛网和拾取线交替出现，连续说话没空消化。 | [维护者随后调整了重复逻辑](https://github.com/Larenlearn/learn-or-die/issues/3#issuecomment-6678350872)。后续[版本](https://github.com/Larenlearn/learn-or-die/releases/tag/v0.6.9)又改变了多个动作连发时的处理。 | 连挖相同方块 20 秒，接着主动开箱子。记录重复次数、开箱延迟。 |
| [LinguaCraft 16](https://github.com/ke-u/LinguaCraft/issues/16) · 不想刚答完泥土又被问，却也想遇见新方块时能听到。 | [维护者解释](https://github.com/ke-u/LinguaCraft/issues/16#issuecomment-6827259661)当时已有按物品分别计时的选项。 | 把同句去重和新场景漏听分开测。遇见一个新对象，也不能让每次自动拾取都打断语音。 |
| [LinguaCraft 21](https://github.com/ke-u/LinguaCraft/issues/21) · 中文例子里，想分清物品、动作、正在做和做完。 | [回复](https://github.com/ke-u/LinguaCraft/issues/21#issuecomment-7125598582)承认跨语言句法需要分别处理，当时仍是建议。 | 合成火把和插上火把分开。不能因拿着物品就说做完。 |
| [LinguaCraft 7](https://github.com/ke-u/LinguaCraft/issues/7)、[20](https://github.com/ke-u/LinguaCraft/issues/20) · 普通话“圆石”尾字和“石镐”多音字的用户报告。 | [维护者确认过后一帖的两个问题](https://github.com/ke-u/LinguaCraft/issues/20#issuecomment-7125542184)。20 和 21 是同一个账号，不能算两个独立用户。 | 除文字外听最终音频，尤其留意多音字和末字。不能据早期报告断言现版仍有问题。 |
| [Learn or Die 22](https://github.com/Larenlearn/learn-or-die/issues/22) · 用户希望区别使用炉子、正在烹饪什么、做出火把。 | 查阅时是需求帖，未看到维护者确认。 | 检查成品取出事件。开炉子、放食材、取熟食不能相互推断。 |
| [Learn or Die 16](https://github.com/Larenlearn/learn-or-die/issues/16) · 选择题里仅凭一个词就容易猜对。 | [维护者也注意到这一点](https://github.com/Larenlearn/learn-or-die/issues/16#issuecomment-6908542481)。 | 试听时让答案只差一个动词或宾语，避免仅凭苹果图就能答对。 |
| [SayIt 9](https://github.com/SpicesFire/SayIt/issues/9) · 整合包作者希望有日常动作和逐级加深的语法。 | [作者解释](https://github.com/SpicesFire/SayIt/issues/9#issuecomment-6860156576)动作应有可观察变化，无法判断建筑何时完成。现有[普通话页](https://www.spicesfire.com/sayit/learn-chinese/)已经列出动作短句，不能推断提议的所有等级均已实现。 | 从“我做了木板”到“我把木板做好了”。不要推断是为了盖房子。 |
| [SayIt 6](https://github.com/SpicesFire/SayIt/issues/6) · 玩家本来要操作世界，突然出现的选项导致误点。[5](https://github.com/SpicesFire/SayIt/issues/5) · 包括中文在内，学习语言曾意外替换界面语言。 | 维护者分别报告已[调整答题交互](https://github.com/SpicesFire/SayIt/issues/6#issuecomment-6734962950)和[修复显示语言](https://github.com/SpicesFire/SayIt/issues/5#issuecomment-6684735626)。 | 正常点击不能变成学习操作。保留英文入口、中文卡片和手动复习。 |
| [SayIt 4](https://github.com/SpicesFire/SayIt/issues/4) · 首次之后还想再遇见词，希望知道哪里读错。 | [回复](https://github.com/SpicesFire/SayIt/issues/4#issuecomment-6652209398)提到读错部分提示及物品双语名。[后续说明](https://github.com/SpicesFire/SayIt)列有间隔复习。 | 区分“听过”“听懂”“想存卡”。一次播完不能替玩家判定掌握。 |
| [HanziResourcePack 2](https://github.com/WinterAlexander/HanziResourcePack/issues/2)、[3](https://github.com/WinterAlexander/HanziResourcePack/issues/3) · 用户想扩展到动物，以及在手机上用。 | [作者谈到动物纹理的限制](https://github.com/WinterAlexander/HanziResourcePack/issues/2#issuecomment-2518011019)。[一名用户反馈 iOS 可用](https://github.com/WinterAlexander/HanziResourcePack/issues/3#issuecomment-2518142316)。 | 现有指向生物查询值得展示。手机资源包与 Java 模组的兼容范围分开说明。 |
| [Learn or Die 23](https://github.com/Larenlearn/learn-or-die/issues/23) · 用户升级到 Java 26.4 后询问适配包。 | 该帖反映单人的版本经历。实际对照以[已发布构建列表](https://github.com/Larenlearn/learn-or-die/releases/tag/v0.6.9)为准。 | 明确本项目的 Java 26.4、Fabric 和语音条件，减少装错版本后的误判。 |

## 回到本地项目，逐句核对

### 先看语音能不能保留分级

> **初级语音第一轮复测**　下表保留改动前的结果。用同一组 16 个场景检查当时的个人离线包，Yun 和 Han 都能逐字匹配 16 条初级原句。每种声音有 652 条独立的慢速录音。按 Minecraft 实际解码结果，Yun 有 639 条、Han 有 641 条在 2.5 秒内说完。这里测的是录音覆盖和发声时长，不能据此推算玩家的听懂率。实际切换和重听规则见[初级沉浸模式](immersion.md)。后续选词和录音更新见[初级选句复核](beginner-phrasing.md)。

#### 优化前的对照

**初级有 5 句直接匹配，8 句会用其他措辞，3 句没有匹配录音。中级分别为 0、13、3 句。** 两档各有 13 个场景可能发声，分级原句的保留情况差异很大。例如木头拾取可以退回“我捡到了一块橡木原木”，初级特意去掉的专名又出现了。

这是按反馈挑选的一组对照样本。使用本地构建的 1.0.0 离线版，假设选用 Yun、没有可用的系统合成、没有额外缓存，逐个事件独立检查。**原句**指有完全匹配的中文录音。**备用**指分级原句缺音频，但该动作的常规说法都能找到录音。**未找到**指二者都没有。比较的是资产与选句路径。它没有统计频率限制、动作是否实际触发、音量和玩家听力。Mac 上的系统语音仍可生成分级原句。

| 观察到的动作 | 初级目标句 | 初级录音 | 中级目标句 | 中级录音 |
| --- | --- | --- | --- | --- |
| 打开橡木门 | 我打开了门。 | 未找到 | 我把木门打开了。 | 未找到 |
| 关上橡木门 | 我关上了门。 | 未找到 | 我把木门关上了。 | 未找到 |
| 打开箱子 | 我打开了箱子。 | 备用 | 我把箱子打开了。 | 备用 |
| 捡橡木原木 | 我捡到了木头。 | 备用 | 我把木头捡起来了。 | 备用 |
| 捡苹果 | 我捡到了苹果。 | 原句 | 我把苹果捡起来了。 | 备用 |
| 吃完苹果 | 我吃完苹果了。 | 备用 | 我把苹果吃完了。 | 备用 |
| 捡圆石 | 我捡到了石头。 | 原句 | 我把石头捡起来了。 | 备用 |
| 捡石镐 | 我捡到了镐子。 | 备用 | 我把石镐捡起来了。 | 备用 |
| 做出 4 块橡木木板 | 我做了木板。 | 备用 | 我把木板做好了。 | 备用 |
| 做出 4 支火把 | 我做了火把。 | 备用 | 我把火把做好了。 | 备用 |
| 插火把 | 我插上了火把。 | 备用 | 我把火把插上了。 | 备用 |
| 捡白色羊毛 | 我捡到了羊毛。 | 备用 | 我把羊毛捡起来了。 | 备用 |
| 正在破坏蜘蛛网 | 我在破坏蜘蛛网。 | 未找到 | 我正在破坏蜘蛛网。 | 未找到 |
| 捡线 | 我捡到了线。 | 原句 | 我把线捡起来了。 | 备用 |
| 捡生鸡肉 | 我捡到了生鸡肉。 | 原句 | 我把生鸡肉捡起来了。 | 备用 |
| 捡熟鸡肉 | 我捡到了熟鸡肉。 | 原句 | 我把熟鸡肉捡起来了。 | 备用 |

**复核方法。** 用项目的 [物品表](../../src/main/resources/assets/comprehensible-input/language/objects.json)和[分级模板](../../src/main/resources/assets/comprehensible-input/language/learner.json)，实际调用 [LearnerNarration](../../src/main/java/com/plortinus/comprehensibleinput/LearnerNarration.java) 生成两档目标句，遍历 Vocabulary 的原句变体。除表中明确标为 4 的合成外数量均取 1。检查离线 JAR 的 `offline.json`、`sentences.json`、`sounds.json` 和对应 OGG 文件，按[客户端选句](../../src/client/java/com/plortinus/comprehensibleinput/client/ComprehensibleInputClient.java)区分原句和备用句。该样本特意包含少见的反馈案例，不能外推为全库覆盖率。没有为这次调研生成新语音。

### 两个发音问题和三个实际操作

- **多音字与尾字。** 本地[读音表](../../src/main/resources/assets/comprehensible-input/language/pronunciation_overrides.json)给“镐”标了 gǎo，7 个带“镐”的物品词条都符合。圆石的方块和物品词条都是 yuán shí。抽听 Han、Yun 两种已有 WAV，各听“我拿着一把石镐”“我捡到了石镐”“我拿着一把木镐”“我捡到了一块圆石”。这 8 段未听出上述两个问题。这里只核对缓存，未逐条听完整语音库。
- **捡到新物品。** 用[本地调度器](../../src/main/java/com/plortinus/comprehensibleinput/NarrationScheduler.java)模拟初级默认跟随。第 0 秒给木头卡，第 2 秒仍在读卡时捡到苹果，苹果只进历史。第 6 秒卡已结束，重新捡到苹果可提示。第 12 秒捡白桦原木仍是相同中文，只进历史。第 20 秒再捡云杉原木时可提示。静默的重复没有把等待往后推。第一次苹果若仅出现一次，玩家得去 History → Quiet 找。
- **相反的动词。** 单独模拟打开木门后 13 秒再关门，假设已无卡片占用。中级默认仍归在同一次门操作中，关门进入历史。相同条件下初级会显示关门。初级默认在读卡时收到关门也允许切换。此前的[开关门客户端测试](../../src/gametest/java/com/plortinus/comprehensibleinput/client/InterruptionsGameTest.java)中，初级 Yun 从第一句起声到第二句起声相隔 28 刻，正常 20 刻每秒时约 1.4 秒。这里没有实测竞品的延迟。
- **容器与成品。** [动作审计](../action-audit.csv)与[触发条件](../../README.md)显示，开箱、从合成格取得成品已有相应事件。把东西存入箱子、从箱子取出、取出熔炉产物仍缺专门的播报。普通拾取不足以说明物品的来源。开关门、放置、开箱及合成结果等确认依赖单人世界的集成服务器，不能直接承诺远程服务器上的同等体验。

## 下一轮最值得测什么

### 先做一段三分钟的试玩

**优先判断玩家能否把声音和刚才的变化对上。** 沿用现有英文菜单，不增加玩家设置。首次试玩用单人存档，先确认有分级录音或本地合成。把会玩 Minecraft 和刚学操作的人分开观察。

| 时间 | 让玩家做什么 | 试玩后怎么核对 |
| --- | --- | --- |
| 第 1 分钟 | 捡到苹果，留出读卡时间，吃完苹果。换一个苹果，中途松手。 | 只听两条语音，能否分清捡到和吃完？取消进食时有没有错误播报“吃完”？ |
| 第 2 分钟 | 打开门，迅速关门。换一个独立片段，先开门，再开箱子。 | 同一个对象换动作，同一个动词换对象。玩家能否分别听出开和关、门和箱子？有没有刻意停下等解说？ |
| 第 3 分钟 | 连续采集，遇到新掉落物，接着合成并插上火把。 | 能否区分做和插？结束后找一条漏听的记录，能否在 10 秒内重听？记录找错了几个入口。 |

**把测试放在游玩之后。** 先让玩家自由回忆刚才想听却漏了哪句。再只播放原句音频做辨认，允许用母语回答或选对应动作片段，避免把识字难度算进听力。10 秒是测试观察点，尚无证据说明是最佳阈值。

### 用同一批中文比较两种切换

**听一听“我吃完金苹果了”遇上“我打开了门”。** 同一段 Yun 初级缓存中，前句发声约 1.90 秒。假设门已在第一秒内打开。方案一在末音后留出 0.05 秒，第 1.95 秒接上开门。方案二按本地测试第 1.00 秒切换，听起来近似“我吃完金……我打开了门”。第二种更快，但“金苹果”这一整个宾语没能听完。第 1.95 秒是本地模拟选取的交接点，竞品只公开了调度原则，实际延迟未知。

这说明只统计还能听到几句会漏掉关键问题。下一轮可专门测“金苹果”被截掉时，玩家是否愿意为听完它多等一小段。也要看下一句是否还对得上门的变化。

- 方案一参考 [Learn or Die 0.6.9](https://github.com/Larenlearn/learn-or-die/releases/tag/v0.6.9) 的公开规则，读完当前句再说最新动作。方案二使用调研时的旧规则，第一秒后，快说完时最多多等半秒，长句可以切换。用相同语音和事件时间做内部对照，不把它们做成两个菜单选项。
- 每人都听两种，先后顺序对调。相同语速、翻译、标记、音量和基础游戏条件。至少包括一个短句和一个长句。分别记录上一句末词辨认、下一句对应动作、玩家想听却漏掉的次数、刻意停下等语音的次数。只看“播完多少句”会偏向一直等待的方案。
- 这 3 分钟只能初步观察玩家当场听懂了什么、能否找回原句、愿不愿继续玩。若要评估学会了多少，隔天换物品再测一次，例如从“捡到了苹果”迁移到“捡到了面包”。不要把点 Got it、存 Anki 或游戏时长当成听懂的证据。

### 我建议的次序

1. **先守住初级最常用的一小组原句。** 开门、关门、开箱、拾取木头、做木板、合成和放置火把。先检查交付给玩家的版本能否照原句发声，再决定用已有合成、缓存或专门录音。本轮没有开启录音工作。
2. **再解决“刚才那句在哪”。** 先测玩家是否知道 Y 重听当前句、K → History → Interrupted 找被换掉的句子、Quiet 找没自动读的动作。若他们找不到，先改现有入口说明或顺序。不要为每一类动作加一个开关。
3. **最后补有明确证据的新动作。** 先测存入和取出，再测取熟食。中级可试“我把苹果放进箱子了”。必须观测到物品、来源、去向和玩家操作一致。只看到箱子打开时仍然只说打开。该例是设计建议。

## 证据边界与出处

- [Dong 的 Minecraft 把字句会议摘要](https://dl.digra.org/index.php/dl/article/download/1815/1815/1812)研究了 6 人分成 3 组合作完成任务。把字句出现在实际沟通和解决问题时，尤其是给指令和解释做法时。这为中级用具体结果练“把”提供了场景线索，不能证明自动旁白能提高听力。
- [Qin 与 Phuangthong 的 Minecraft 中文语法活动](https://so18.tci-thaijo.org/index.php/delethailand/article/view/2606)有 34 名配对参与者，采用单组前后问卷。参与者报告造句信心提高，部分动机指标变化有限。任务是基岩版答题地图，与生存旁白的学习条件不同。
- 检索覆盖 r/ChineseLanguage、r/language_exchange、r/MinecraftBuddies、r/ALGMandarin 和 r/dreaminglanguages。主要组合包括 Minecraft in Chinese、Minecraft Mandarin、pinyin resource pack、Chinese learners server、Mandarin CI gameplay、我的世界 学中文，以及具体产品和频道名。另核对 GitHub、CurseForge、Modrinth、官网与发布说明。词汇包、说词挑战和动作旁白分开看。
- 18 个主题按 Reddit 帖子 ID 去重，包含回复。部分旧帖根据搜索收录的正文和评论核对。14 个反馈按仓库和问题编号去重，维护者回复不另计。来源是公开发言和自选样本，人数、购买意愿、留存及功能优劣都不能由这些数量推算。同一人也可能出现在多个讨论中。
