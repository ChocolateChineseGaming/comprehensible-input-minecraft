# 玩 Minecraft 时，哪一句中文值得现在听

2026 年 12 月 14 日 · 中文初级 HSK 1–3 与中级 HSK 4–6 · 设置建议与试玩设计

**建议保留初级的自动跟随。第一轮只试一件事，让玩家继续操作时，也有机会听清句子最后的词。** 用“开门 → 关门”检验动词，用“开门 → 开箱子”检验宾语。若为了听完一句，玩家开始站在门口等旁白，体验就出了问题。

调研覆盖 11 个 Reddit 社区的 30 个主题帖及其中的相关回复，对照了 13 份研究资料、本地调度代码、离线动作预演和现有语音样本。调研后，初级自动跟随已采用句尾保护和一次提前重试。[当前游戏规则](immersion.md)不需要新增设置。下文保留调整前的数据，方便对照。

## 现在可以怎么设

按 **K** 或 **Esc → Mandarin**。下表给出一个试玩起点。保留玩家已经选好的设置，尤其是字幕辅助和读卡时长。

| 设置 | 初级 HSK 1–3 | 中级 HSK 4–6 |
| --- | --- | --- |
| Level | Beginner | Intermediate |
| Customize → Timing | Immersive，Next prompt 选 Follow actions，Reading time 选 Auto | Immersive，先保留 12 秒，Reading time 选 Auto |
| Pinyin 和 Translation | 初次接触中文时都开。能靠声音和画面理解后，先试关 Translation | 先尝试汉字和语音。识字慢就保留 Pinyin，需要释义时开 Translation |
| 卡片 | 顶部居中，一次一张。Auto 通常留 5 秒，遇到新主动动作可提前切换 | 顶部居中，Auto 通常至少给 4 秒。保留自选位置 |
| 语言 | 保留准确动词，优先短句和日常名称，如“我在砍木头” | 熟悉的名词搭配工具或结果，如“我在用斧头砍木头”“我把木头捡起来了” |
| 环境与复习 | 环境抢注意力时先关 World updates。按 J 仍能问时间、天气和身体状态 | 同样按需查询。想学物品原名时看 Show answer 或 Items & World |
| 经常漏听时 | 想立刻跟上就保留 Auto。愿意少听几个新动作、读完当前卡时，试固定 5 秒 | 先查 History → Quiet。若常错过不同活动，可试 8 秒，同一活动的限制仍在 |

**需要解释清楚的两个设置。** 初级的 Auto 和固定 5 秒看起来都给五秒，但只有 Auto 允许新动作提前换卡。切到固定读卡会同时改变听到哪些动作。当前两个等级共用字幕开关、模式和读卡时长，各自保存自动提示的间隔。切级前后不会自动套用表里的字幕建议。对应实现见[设置存储](../../src/main/java/com/plortinus/comprehensibleinput/LearningSettings.java)、[节奏选项](../../src/main/java/com/plortinus/comprehensibleinput/NarrationPace.java)与[卡片计时](../../src/client/java/com/plortinus/comprehensibleinput/client/ActionCaption.java)。

**用现有入口找回一句话。** 按 **Y** 重播当前卡，卡片消失后重播本次会话最近一条可重听的句子。想找先前被打断的那条，进入 **K → History → Interrupted → Replay**。若动作发生时没有自动提示，查 **Quiet**。可搜“打开”、`dakai` 或 `opened`。查看和重听都不改变学习状态。只有主动点 **Got it** 才会让这句中文以后同时跳过语音和字幕，**Resume** 可撤回。**Add to Anki** 由玩家主动选择。

## 从语言学习者的经历看，哪些地方最容易误判

### 看懂画面、听懂中文、读懂汉字是三个不同的结果

- **熟悉游戏既能帮忙，也能让文字被跳过。** 在[用目标语言玩 Minecraft 的讨论](https://www.reddit.com/r/languagelearning/comments/172tiq3/has_anyone_else_played_minecraft_in_their_target/)里，发帖人能靠快捷栏把图片和词连起来。另有玩家说自己完全靠图标，也有人学中文时猜出了意思还得退出去查读音。有人觉得煤和木炭之类的词在日常生活中用处有限。[中文初学者的游戏经历](https://www.reddit.com/r/ChineseLanguage/comments/1dlemze/is_it_worth_it_to_play_games_in_chinese_if_i_can/)里也有人提到，内容超过自己太多时，很难从中学到词。建议把声音贴到刚做过的动作上，把完整物品名留给主动查询。
- **语境可以提供线索，是否学会需要另看。** [r/asklinguistics 对零基础输入的讨论](https://www.reddit.com/r/asklinguistics/comments/11eqit4/how_to_start_when_learning_a_new_language/)举了短句配合图片、指示和手势的例子。[r/linguistics 关于可理解性输入的争论](https://www.reddit.com/r/linguistics/comments/13lpcqs/how_much_actual_support_is_there_for_krashens/)提醒，同一句话对不同人难度差异很大。[学习者自己也会问是否只靠语境猜对了](https://www.reddit.com/r/languagelearning/comments/1ji4t04/am_i_truly_understanding_my_target_language_or/)。因此 HSK 分档用于选择起点。试玩后换个画面，只给声音，看能否辨认“打开”和“关上”。游戏过程中不出题。
- **用熟悉的句型带出变化。** [r/linguistics 里的玩家](https://www.reddit.com/r/linguistics/comments/cn9krc/five_unusual_evidencebased_ways_to_get_better_at/)提到，听懂大意后容易跳过生词，但熟悉的表达用起来越来越自然。[一位从中文影视起步的学习者](https://www.reddit.com/r/asklinguistics/comments/e9d4yd/how_do_people_actually_learn_languages_through/)也靠重复出现的情境抓住常用短语。第一回听“我打开了门”，下次再开门时保持说法稳定，遇到箱子再听“我打开了箱子”。这些是期待自然出现的机会，无需设定必播三次。
- **辅助文字有不同用途。** 有人[一见拼音就只看拼音](https://www.reddit.com/r/ChineseLanguage/comments/vy4x2g/transitioning_from_reading_pinyin_to_characters/)。在[中文学习者的双语字幕讨论](https://www.reddit.com/r/ChineseLanguage/comments/17s2no4/optimal_strategy_watching_chinese_tv_content_with/)里，有人一见英语就跳过中文，也有人还离不开英语。还有人[在正常语速、放慢与重听之间取舍](https://www.reddit.com/r/ChineseLanguage/comments/1lv3f8u/podcast_listening_speed/)。同一个人也会[根据当天精力调整自己用多少字幕](https://www.reddit.com/r/asklinguistics/comments/hyjfmv/second_language_acquisition_how_to_acquire_a/)。先让新手获得可理解的声音和意义，再分别试关一项。不要按等级强推，也别把“没有重听”解释为“已经听懂”。
- **中级也重视日常用语和声音。** 在[HSK 4–5 选游戏的讨论](https://www.reddit.com/r/ChineseLanguage/comments/1y72zoq/learning_via_videogames_hsk4/)里，玩家会区分只有文字、带配音以及领域词过多的内容。[另一组玩家谈到《女神异闻录 5》和《星露谷物语》](https://www.reddit.com/r/languagelearning/comments/1rvukkb/video_games_to_learn_languages_whats_genuinely/)，分别喜欢语音与文字同步、日常场景自然重复。建议让“木头”留到中级，逐步增加“用”“把”“起来”等能迁移的表达。只有确实观察到工具、对象、结果时才加入它们。

### 几款语言游戏留下的具体教训

| 当时的体验 | 对本项目的启发 |
| --- | --- |
| **Lingo Legend**。一名[学普通话的玩家](https://www.reddit.com/r/LingoLegend/comments/1nsiriu/)靠字形猜答案，错过读音后很难找回原卡。另一名[能听懂但识字有限的玩家](https://www.reddit.com/r/LingoLegend/comments/1mhobm7/suggestion_for_languages_with_characters_chinese/)希望字上有拼音或点一下就能听。 | 字音对齐。重听从句首播放，保留原对象和原话。拼音独立于英语，避免用识字能力代替听力分级。 |
| **Lingo Legend**。[一位同时评测两款游戏的玩家](https://www.reddit.com/r/languagelearning/comments/1rjvvr0/reviewing_two_actually_fun_mobile_language/)喜欢探索与卡组，觉得中文阅读有进步，听说进步很少。该帖另有推荐奖励请求，学习成效只作个人自述。 | 分开记录玩得开心、认得汉字和听得懂。不能用游戏时长、收集数量或认卡正确率替代听力。 |
| **Shashingo**。[一位体验者](https://www.reddit.com/r/LearnJapanese/comments/1dyz3x2/i_played_shashingo_so_you_dont_have_to/)很快觉得小镇已经逛完，却对真实场景里的海报文字感兴趣。回帖也指出还有物品没找到。 | 物品词库再大，也会遇到新鲜感消失。围绕同一个物品让玩家听到敲、砍、捡到。用新情境重新遇见同一个词。 |
| **Wagotabi**。[一位初学者](https://www.reddit.com/r/wagotabi/comments/1mx67yi/i_think_some_changes_should_be_made_to_the/)肯定入门体验，又抱怨查词要退出练习并从头开始。 | 查词、重听、返回原记录要短。保留搜索词和滚动位置，避免强迫玩家重做一次游戏动作。 |
| **Noun Town**。[有玩家](https://www.reddit.com/r/LearnJapanese/comments/18pvovn/)喜欢指向物品和听说操作，但一开始不知道怎样玩，希望有人带着做完一个场景。 | 首次帮助只演示一个动作和一次重听，例如开门后提示一次 `Y · Replay`。使用真实绑定的键名。教学可跳过。 |
| **Learn Japanese to Survive!**。[体验者](https://www.reddit.com/r/LearnJapanese/comments/m14wln/review_of_learn_japanese_to_survive_hiragana/)喜欢小块词汇与语法练习，也提到重复战斗、重复音乐，以及教学和战斗字体不一致。 | 保持游戏、历史和复习里的字形、拼音位置、原句一致。避免每完成一步就插入答题环节。 |

### 从普通玩家看，什么会打断游玩

| 游戏里的摩擦 | 对应选择 |
| --- | --- |
| [《银河护卫队》的对白触发讨论](https://www.reddit.com/r/truegaming/comments/yg57vy/guardians_of_the_galaxy_2021_is_a_great_example/)中，有人为了听完喜欢的对白，只好站着不动。[《女神异闻录 5》的玩家](https://www.reddit.com/r/truegaming/comments/yeah90/the_cutscene_log_in_persona_5_is_amazing/)称赞能翻看普通剧情对话并逐句重播。 | 允许新的主动动作接手。只留最新的一个候选，旧话进入历史。重听有优先权，玩家无需等在原地。 |
| [r/truegaming 关于持续说话的讨论](https://www.reddit.com/r/truegaming/comments/11962yc/nonstop_dialogue_in_games/)里，既有人喜欢同行感，也有人嫌所有小事都有评论。[《地平线》的玩家](https://www.reddit.com/r/horizon/comments/tln1j0/how_do_i_get_aloy_to_talk_less/)不喜欢反复提示储物和过早透露解谜方法。 | 给探索留空白。自动旁白只描述确认过的事，避免猜目标、替玩家计划下一步。捡到木头不能推出“为了盖房子”。 |
| [《星球大战 亡命之徒》玩家](https://www.reddit.com/r/StarWarsOutlaws/comments/1tw0dsb/subtitles_and_gameplay/)有人常开字幕，有人忙于操作读不了。[Minecraft 汉字材质包的讨论](https://www.reddit.com/r/ChineseLanguage/comments/1h4f2un/i_made_a_minecraft_resource_pack_that_adds_%E6%B1%89%E5%AD%97_to/)里，高反差文字铺满环境也被认为破坏画面。 | 保留一张顶部卡片和位置自定义。高负荷时优先缩短自动句、减少无关提示，保留玩家开着的字幕。 |
| 有人靠[Minecraft 原生方向字幕](https://www.reddit.com/r/Minecraft/comments/fangn2/how_do_minecraft_subtitles_help_players/)定位声音。[也有人静音游玩，或依赖游戏声判断周边情况](https://www.reddit.com/r/Minecraft/comments/1iuje6w/do_you_play_with_you_sound_off/)。 | 避开准星、快捷栏和原生字幕。旁白使用独立音量，保留环境声。音频未播放时仍要能读卡、查历史。 |
| 一名玩家[从逐句对照、制卡逐渐转向挑重点](https://www.reddit.com/r/LearnJapanese/comments/1rg5mlo/to_those_around_n2_please_share_step_by_step_how/)。另一名[在沉浸阅读和繁琐制卡之间犯难](https://www.reddit.com/r/LearnJapanese/comments/1korlx7/is_there_any_point_continuing_to_sentence_mine_if/)。 | 动作日志可以成为临时收藏。玩家玩完再挑想记的句子。留存 500 次记录并不表示有 500 张待复习卡片。 |

## 哪些想法有研究支持

先看与初、中级中文最贴近的三项。**听得出音、会拼音和屏幕显示拼音**是三个不同的问题。

1. [Mu 等跟踪了 120 名中文二语学习者](https://onlinelibrary.wiley.com/doi/abs/10.1111/ijal.12741)，两次测试相隔 5 个月。初、中级组的听音写拼音能力都与当期听力理解有关。研究测的是学习者的拼音技能，没有随机分配玩家是否显示拼音。
2. [Lee 与 Kalyuga 比较屏幕上的全拼音、部分拼音和无拼音](https://www.sciencedirect.com/science/article/pii/S0747563210001251)。在该研究的香港学生中，先备知识较多的一组在部分拼音条件下表现较好，基础较少的一组未发现三种呈现方式的显著差异。中级未来可测试只辅助生词，但要先知道玩家具体不认识哪些字。现有 Got it 只针对整句，不宜据此自动隐藏单字拼音。
3. [Su 等对 131 名低水平日本籍中文学习者的实验](https://www.tandfonline.com/doi/full/10.1080/09588221.2026.2693994)发现，关键词字幕组在语音形式识别和视频理解上显著优于整段字幕组和无字幕组。学习者事先知道有测试，还能预览题目。这与边玩边听差别很大。可以先测试忙碌时短句能否帮助抓住动词，保留历史里的整句。不能把这项结果直接换成游戏字幕字数或强行删掉宾语。

下面的证据补充了游戏交互、注意分配和重复的取舍。

| 研究所观察到的现象 | 在这里可以试什么 |
| --- | --- |
| [《Mining for Words》](https://www.sciencedirect.com/science/article/abs/pii/S1875952124001691)报告，在研究所用的少儿英语任务里，接触 Minecraft 游戏词汇的组表现较好。[Lee 对 59 名英语学习者的游戏研究](https://www.cambridge.org/core/services/aop-cambridge-core/content/view/429D5D5AF1E567164C49C70CE3DB05DC/S0958344022000209a.pdf/factors-affecting-incidental-l2-vocabulary-acquisition-and-retention-in-a-game-enhanced-learning-environment.pdf)中，研究者按词对故事的重要性评分。在词汇层面的几个变量中，这项与学习结果有显著关系。 | Minecraft 有研究价值，但两项研究都没测过本模组。优先让玩家听到能解释刚才变化的那个词，如“开”和“关”。单纯让字更亮不能等同于词对游戏更重要。 |
| [Wang 与 Pellicer-Sánchez 的眼动研究](https://discovery.ucl.ac.uk/id/eprint/10144681/)让 112 名中高级英语学习者看纪录片。相较只看目标语字幕，双语字幕有利于词义辨认，词形辨认则较弱。双语组在母语译词上停留更久。[另一项冒险游戏研究](https://scholar.lib.ntnu.edu.tw/en/publications/a-study-on-the-effect-of-adding-l1-glosses-in-the-subtitle-of-an--2/)发现，附母语关键词释义的组在即时和两周后词汇测验表现更好。 | 翻译可以帮人跟上，不能据此认定每次都该显示整行英语。分别测当下理解、稍后纯听和认字。英语也并非所有玩家的母语。 |
| [中文双语沉浸小学的眼动研究](https://www.degruyterbrill.com/document/doi/10.1515/caslar-2026-3003/html)观察到，即使是熟字，学生也更多看拼音。[包含大学初学者的相关学位研究](https://scholarsarchive.byu.edu/etd/9461/)中，大学组对陌生和新汉字的注视多于拼音。两份资料可能涉及重叠样本。 | 拼音是可选择的读音帮助。眼睛看哪里无法直接说明听力或长期记忆。保留独立开关和答案中的对齐拼音。 |
| [一项区分发音速度和停顿时长的英语听力实验](https://www.jstage.jst.go.jp/article/arele/27/0/27_97/_article/-char/ja)发现，延长停顿有助于部分较低水平的学习者，拉慢发音本身未必有益。 | 先保证句子短、读得自然、句尾有机会完成。把“每句说多快”和“多久提示一次”分开测试。英语的具体停顿值不能直接套给中文。 |
| [Uchihara 等对 26 项相关研究的元分析](https://eric.ed.gov/?id=EJ1224114)汇总 1,918 名学习者，接触次数和偶然词汇学习的平均相关为 0.34。 | 让熟词在不同的实际动作中再出现。相关关系推不出最优重复次数，更推不出 20 或 45 秒的冷却值。 |
| [一项 46 人的小游戏实验](https://www.jstage.jst.go.jp/article/digraj/4/2/4_47/_article/-char/en)中，操作者回忆的词少于观看者。[另一项 32 人、五周的研究](https://callej.org/index.php/journal/article/view/42)中，操作者感觉更费力，但两组词汇回忆没有显著差异。 | 分开测忙碌和安静片段。不能从“操作有负荷”直接推导出战斗时必须静音，也别根据观看预演的感受直接确定游戏频率。 |

**证据边界。** 这是带问题检索的定性整理。主要检索英文社区中关于 `comprehensible input`、`Minecraft target language`、`pinyin`、`subtitles`、`dialogue cut off`、`replay`、`sentence mining` 与具体游戏名的讨论。优先选可读到上下文、有具体场景的原帖和回复，同时保留反例。同一帖的多条评论合计一次。素材包帖采用读者反馈。个别帖子涉及推广，相关利益关系已提示。论坛自选样本不能估算玩家占比，历史体验也不能代表游戏当前版本。研究资料包括期刊文章、学位论文及研究摘要，多数研究的是英语、阅读或词汇，无法直接验证本项目的中文听力效果或最佳毫秒数。

## 回到项目里验证

**更新说明。** 下表保留调整前的基线。调研后，初级已采用下文方案 B 和一次提前重试。[当前版本](immersion.md)的快速开关门预演在默认语速下采用实测时长，初级 Auto 从 2 / 1 变为 2 / 2。固定读卡 5 秒时的进食判断也已与游戏对齐，密集操作从 3 / 3 变为 2 / 2。中级未改。

### 一分钟听到很多，和某个瞬间漏听，可以同时发生

重跑了[离线预演](../../tools/listening.js)里的四条[既有动作序列](listening.json)。表中每格依次为 **触发句数 / 按模型预计可播完的句数**。沿用整句、默认词汇、无已懂标记，初级用 HSK 3，中级用 HSK 6。模型按每秒 2.5 或 3.2 个音节估时，不读取录音，也没有玩家在场。

| 同一段动作 | 初级跟随 Auto | 初级跟随 固定读卡 5 秒 | 初级固定间隔 12 秒 | 中级默认 |
| --- | ---: | ---: | ---: | ---: |
| `minute` 一分钟探索 | 9 / 9 | 8 / 8 | 4 / 4 | 4 / 4 |
| `changes` 开关和拾取 | 4 / 4 | 3 / 3 | 2 / 2 | 2 / 2 |
| `interrupt` 快速开关门 | 2 / 1 | 1 / 1 | 1 / 1 | 1 / 1 |
| `busy` 密集操作 | 5 / 3 | 3 / 3 需校正 | 1 / 1 | 1 / 1 |

- **听到什么。** 密集操作下 Auto 的“我吃完苹果了”和“我打开了门”预计中途切换，余下关门、开箱子、喝奶可播完。固定 12 秒只提示吃完苹果。普通一分钟里 Auto 虽有四张卡片提前替换，按模型语音都能说完。只看 Interrupted 的总数，会高估漏听。
- **一次有用的反例。** 只把内存中预演的 `switchGuardMs` 从 1000 改成 1400，密集操作仍触发 5 句，预计播完数却从 3 降到 2。因为开门被关门赶超，后来又有新的开门进入调度。长保护会改变哪些动作获得机会。该模型只适合检查动作顺序，不能代替听音。
- **预演与游戏的差异。** 固定读卡 5 秒时，网页把最后的“我在吃胡萝卜”算进去了。把已确认的同组事件按接近的游戏刻直接传给 [Java 调度器](../../src/main/java/com/plortinus/comprehensibleinput/NarrationScheduler.java)，在无额外音频延迟、按 100 刻读卡的假设下，只有吃完苹果和第二次开门两条为 `SHOW`，胡萝卜过程为 `HISTORY`。Java 的跟随模式对进食过程统一等待结果，网页只在部分条件下这样处理。该项应按 2 条可显示理解，实际播放还取决于音频与游戏状态。后续先校齐测试口径。
- **中级还有一道限制。** 每次从空状态开始，先开门，再于第 260、899 或 900 刻关门，当前卡均已结束。按每秒 20 刻计算，初级三次都能显示关门。中级在 13 秒和 44.95 秒只进历史，到 45 秒才可显示。固定间隔按活动归组，同组观察还会延长限制，所以把 12 秒调成 8 秒也解决不了这个例子。

这些是调度器检查和预演，不能据此估算真实玩家错过的比例。预演与 Java 对门的中级措辞也有差别。游戏可按实际对象说“木门”。

### 为什么值得单独测最后一个词

检查了本地已有的 Yun 初级语音样本。取之前初级验证的 10 条短句，加上开门、关门、砍木头共 13 条。按 22,050 Hz 单声道，每 220 个采样点取一窗，计算均方能量，找出相对本句峰值高于 −35 dB 的最后一窗。改用 −25 或 −45 dB 复核。这里只估计明显声音的结束时间，不把能量阈值当成音素边界或听懂的证据。

| 已有语音样本 | 文件长度 | 明显声音结束约在 | 试听中的下一句开始于 |
| --- | ---: | ---: | --- |
| 我打开了门。 | 1.80 秒 | 1.34 秒 | A 为 1.00 秒，B 为 1.40 秒 |
| 我在敲木头。 | 1.92 秒 | 1.43 秒 | A 为 1.00 秒，B 为 1.50 秒 |
| 我捡到了苹果。 | 2.03 秒 | 1.60 秒 | 只测时长，未做切换试听 |
| 我蹲着。 | 1.28 秒 | 0.84 秒 | 只测时长，未做切换试听 |

**13 条里有 12 条在第 1 秒之后仍有明显声音**，三个阈值下这一计数一致。这里假定恰好在最早允许的时点切换。正常游玩并不会每句都被打断，移动和自动拾取也不能主动抢走当前卡。另一边，直接等整个文件结束又可能多等近半秒尾部静音。

**调整后复测。** 将同一组录音送入游戏的语音检测和切换逻辑，假设第 20 刻就有另一条主动操作可以接手。按检测到的发声结束位置计算，仍会截断 1 条，较长的“我捡到了苹果”。其余 12 条都能在第 30 刻前或当刻说完。这个结果仅适用于这组录音和这个切换时点。实际客户端快速开关门时，两句语音的开始时间相隔 28 刻，连续换目标没有再次增加等待。

配套本地试听用相同的缓存片段拼接。开关门的 A 复用了已有客户端测试中两次开始发声相隔 20 刻的时序。敲木头和砍木头是构造的动作切换。B 只为这两段语音分别多留 0.4 和 0.5 秒。没有新录音，也没有模拟首次准备语音的等待。它们只回答“句尾是否更清楚”。要判断下一句是否来得太晚，需要进游戏试玩。

## 建议按这个次序试

### 第一轮只动初级自动切换

**A 使用调整前的规则。** 初级 Follow actions 与 Auto 下，卡片及实际发声的开头各有约 1 秒保护。新的主动操作可以接手。持续动作要再次核实。其余规则见[游戏客户端](../../src/client/java/com/plortinus/comprehensibleinput/client/ComprehensibleInputClient.java)和[现有说明](immersion.md)。

**B 只对快说完的语音少打断一次。** 保持 A 的判断。到原本应该切换的时刻，若能确定当前音频的尾音快结束了，试着让它说完，额外等待限制在 0.5 秒内。上限从第一次应切换的时刻开始算，不能随每个新事件重置。音频时长未知、尚未发声、已经进入尾部静音，或离说完还远，就沿用 A。只替换已经确定的最新动作，期间目标变化或松手则重新核实。主动重听保持优先，旧句不排队补读。

这个候选保留了玩家希望“让新动作打断”的选择。0.5 秒只是本轮对照值。若玩家已经做完第三个动作才听见第二个，应缩短或放弃等待。首次语音加载慢另行记录，避免把准备延迟误当成句尾保护的效果。

**先不增加设置。** 直接在英文 Timing 里说明现有取舍。给 Auto 的候选文案为 *New actions can replace this line.* 给固定时长的候选文案为 *Keep this line visible. Some actions will only appear in History.* 在原来的 History 里保留 Interrupted 和 Quiet。若经常找不到被切断的语音，先在现有条目旁显示 *Voice cut short* 或 *Card changed early*，无需再加一个分类。

### 第二轮分别验证，避免把几个变化混在一起

1. **同一句没听到，能否在下一次真实动作再听一次。** 当前跟随模式从显示时开始计算相同中文的等待期。一次测试中，首次开门已显示，再于 5、10 和 19.95 秒请求相同中文，都没有新的自动提示，到 20 秒才恢复。可以仅对首次音频没开始或明显中断的句子，试一次提前恢复资格。必须重新观测到相同动作、当前有空、没有 Got it 标记。不能拿旧记录在别的场景补播，不能连续重试。
2. **中级把方向相反的动词分开。** 先只对“开门”和“关门”拆分活动限制，保留 12 秒间隔和滚动一分钟最多 4 条。用门在 13 秒后关上检验。再观察关门是否挤掉玩家更在意的新动作。若有收益，再单独测“砍”和“捡到”的区分。
3. **字幕辅助逐项比较。** 对已能听出常见动作的玩家，先只改 Translation，Pinyin 不动。另一次再单独比较 Pinyin。每次都能在 Show answer 查看完整答案。初级第一轮用同一句稳定说法。中级才测试少量语义等价的变体，严格保持对象、动作阶段和结果一致。

## 一次小范围试玩怎么做

先找 HSK 1–3 玩家，区分刚入门和能听懂常见动作的人，同时记录 Minecraft 熟练度。第一轮先让每人按自然速度玩两个等长片段，建议各 6 分钟。有人先 A 后 B，另一些先 B 后 A，场景顺序也轮换。保持同一声音、字幕、读速、音量和学习标记，使用已缓存的语音。做前后对照时，A 用调整前的版本，B 用更新后的初级自动跟随。两段均避免在 10–20 秒内重复被打断的动作，单独测提前重试，以免混淆。

| 片段 | 让玩家做什么 | 观察什么 |
| --- | --- | --- |
| 探索与采集 | 自由走动、采集、合成，重复一次同类操作 | 是否因为重复而想静音。收集和制作有没有被误说成“我有” |
| 快速切换 | 自然地过门、开关门、开箱子，再连续做几种不同的事 | 玩家是否为了听完而停手，句尾能否听清，下一句会不会指向已经过去的动作 |
| 忙碌画面 | 在需要看准星和注意周围的场景继续游戏 | 旁白是否挡住原生提示、盖住游戏声音，是否必须移开视线才能跟上 |
| 自主找回 | 结束时让玩家挑一条刚才没听完的句子，试着找到并从头重听 | 能否不靠提示找对那次记录，花了多久，是否误点 Got it。没有漏听时可用预设案例，单独记录 |

**每段结束后再询问。** “刚才最想听到哪一个动作？” “有没有哪次为了听中文特意停下来？” “有没有一句希望它别再说了？” 先让玩家自己说，再对照记录。不要根据松开按键推断停手原因，也不要在游戏中弹窗确认。

| 核心指标 | 记录口径 |
| --- | --- |
| 想听到的动作是否被满足 | 分母是玩家事后点名、能与记录对应的动作。区分自动听全、只听到开头、只有卡片、没有提示、后来重听。完全没有记录的动作另报漏检 |
| 被打断的程度 | 单列实际开始发声后被切断、只有卡片提前替换、语音还未开始。需要测试时序或人工听辨。历史中的文字状态无法单独证明听清 |
| 继续玩是否顺畅 | 每个等长片段中，玩家自己确认的等旁白次数、觉得过时的句子、希望静音的时刻。按人比较 A 与 B |
| 响应与找回 | 从确认动作到发声的延迟，记录典型值和最慢案例，区分缓存冷热。找回时记录是否选对原句、耗时和求助次数 |
| 是否真的听得懂 | 片段结束和次日自愿做很短的纯听辨认。换一个画面，分别固定名词换动词、固定动词换名词。随机摆放选项，允许回答“不确定”。记录听力和有字幕理解的差别 |

例如，听“我关上了门”后，在开门和关门两段无字动作里选择。听“我打开了箱子”后，在开门与开箱子之间选择。避免沿用刚才游戏里唯一的那扇门作为线索。只在一次试玩里答对，仍不能说明长期习得。

**采纳条件。** 先看同一玩家在 B 下能否更常听清自己点名的那句话，再看等旁白、明显滞后和想静音是否增加。若只有播放完成数改善，或收益只来自某个特殊音色，继续保留 A。若批评集中在“明明做了却完全没有记录”，优先查事件识别。小范围试玩用于发现问题，保留每人的结果，不从几个人的平均数推出通用默认值。

### 复核材料

- 对照[游戏设置说明](../../README.md)、[初级和中级语速设置](../../src/main/java/com/plortinus/comprehensibleinput/LearningLevel.java)、[调度测试](../../src/test/java/com/plortinus/comprehensibleinput/NarrationSchedulerTest.java)与[切换和重听测试](../../src/gametest/java/com/plortinus/comprehensibleinput/client/InterruptionsGameTest.java)。
- 按[预演生成步骤](README.md)准备 `out/hsk-review/samples.json`。从项目根目录运行 `node --test tools/test_listening.cjs`。下列命令用当前代码重算四列，另试统一延长开头保护，只改内存里的样例参数。

```sh
node - <<'JS'
const {createListening} = require('./tools/listening.js')
const data = require('./out/hsk-review/samples.json')
for (const id of ['minute', 'changes', 'interrupt', 'busy']) {
  const trace = data.listening.traces.find(t => t.id === id)
  for (const [level, gapMs, readingMs, guard] of [
    [3, null, null, 1000], [3, null, 5000, 1000], [3, 12000, null, 1000],
    [6, null, null, 1000], [3, null, null, 1400]
  ]) {
    data.listening.immersion.switchGuardMs = guard
    const {spoken} = createListening(data).simulate(trace, {
      level, gapMs, readingMs, rate: null, known: new Set(), density: 'immersive',
      allow: {everyday: true, game: true, visual: true, action: true}
    })
    const full = spoken.filter(row => !row.voiceInterrupted).length
    const early = spoken.filter(row => row.interrupted && !row.voiceInterrupted).length
    console.log(id, level, gapMs, readingMs, guard, spoken.length, full, early)
  }
}
JS
```

输出列依次为场景、等级、固定间隔、固定读卡时长、首句保护时长、触发数、预计播完数和仅提前换卡数。时间单位为毫秒。本地阅读版 `out/reddit-settings/guide.html` 已嵌入四段试听。单独试听页位于 `build/learning-verification/reddit-settings/compare.html`。两份本地文件都留在 Git 忽略的目录中。本文不依赖音频即可阅读。
