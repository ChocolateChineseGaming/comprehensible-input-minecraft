/* This view replays a simulated event timeline using existing stills. */
const listeningView={trace:0,run:null,ms:0,playing:false,tick:0,base:0,lastRow:-1,lastWord:-1,fromStart:false,reviewing:false};
const customTrace={
  id:"custom",zh:"自己排动作",en:"Build a sequence",
  hint:["切换动作时，旧字幕收起，已开始的句子仍留足估算时间。","When the action changes, the caption clears but the current speech slot remains reserved."],
  steps:[[0,"bite"]]
};
const availableTraces=[...model.listening.traces,customTrace];
const reasons={
  speak:["选中","Selected","按当前级别和语速预估。","Selected at this level and pace."],
  before:["动作前","Before","只看见当前状态，无法确定发生了什么变化。","This view shows a state but does not establish a change."],
  unconfirmed:["未确认","Unverified","没有核对到相应的变化或物品，保持安静。","The change or item was not confirmed. No prompt is shown."],
  repeat:["合并重复","Repeated","短时间内同一动作只提示一次。","A repeated cue gets one prompt."],
  level:["超出等级","Level","没有符合当前词汇和句式范围的说法。可以在场景页主动查词。","No wording fits this level. You can still look it up on the scene page."],
  extensions:["新词限制","New terms","新词过多，或对应类别已关闭。","Too many new words, or this word category is off."],
  long:["句子过长","Too long","当前级别没有足够短的完整句。","No complete sentence fits the length limit."],
  manual:["仅手动","On demand","手里拿着物品，还不能说明玩家正在使用它。","Holding an item alone does not establish an action."],
  unstable:["动作太短","Too brief","动作在确认前已经停止，略过进行句。","The action stopped during the brief confirmation window."],
  cancel:["中途松手","Interrupted","没有完成事件，不能说吃完了。","No finish event means no completion line."],
  busy:["上一句未完","Busy","上一句仍在预计时长内，略过本次触发，之后不补播。","The estimated speech slot is occupied. No new line is queued."],
  rest:["句间留白","Quiet gap","留一点时间消化上一句。跳过的动作不会排队。","Leave time to process the last sentence. Missed cues do not queue."],
  process:["只说结果","Outcomes","已选择只说结果。进行中不提示，等确实发生了结果再判断。","Only confirmed outcomes are eligible. No result is inferred from this action."],
  onDemand:["可查看","On demand","不自动显示。点“看整句”或点动作记录，按自己的节奏读。","No automatic cards. Select a cue or See sentence to read at your own pace."],
  waitResult:["等结果","Wait","进食时先留白。只有确认吃完，才考虑提示结果。","Stay quiet during the bite. Only a confirmed finish can prompt an outcome."],
  superseded:["动作已变","Changed","提示开始前动作又变了。可以在这里回看完整句子。","The action changed before the prompt could start. Review the full sentence here."],
  activity:["同一活动","Same activity","这段活动已经提示过。重复动作和相关拾取不会延长卡片时间。","This activity was already covered. Repeats and related pickups do not extend the card."],
  sameWords:["刚听过","Just heard","刚才听过这句话，换个动作就有机会听到新句子。","You just heard this sentence. A different action can prompt a new one."],
  reading:["留给阅读","Reading","上一张卡还在，先留给你读。这次动作可以手动看。","Finish reading the previous card. This action is available on request."],
  spacing:["留出间隔","Quiet gap","距离上一句太近，跳过这次提示。稍后不会补播。","Too soon after the last cue. This action will not queue for later."],
  minuteLimit:["达到上限","Limit","过去 60 秒的自动提示已达上限。可以主动查看。","The last 60 seconds have reached the automatic limit. Review this cue on request."]
};
const seconds=ms=>(ms/1000).toFixed(1);
const exactSeconds=ms=>Number((ms/1000).toFixed(3))+ui(" 秒"," s");
const traceNow=()=>availableTraces[listeningView.trace];
const whenText=reason=>reasons[reason][Number(englishUI)];
function eventText(line){
  if(line.reason==="before")return model.listening.observations[line.photo].beforeLabel[Number(englishUI)];
  if(line.reason==="cancel")return ui("中途松手","Let go");
  return ui(line.event.name,line.event.title);
}
const compactTiming=window.matchMedia("(max-width:440px), (orientation:landscape) and (max-height:650px)");
const tightTiming=window.matchMedia("(orientation:landscape) and (max-height:650px)");
for(const media of [compactTiming,tightTiming]){
  media.addEventListener("change",()=>{if($("listeningLab").open)setupPaceOptions()});
}
const sceneNames={
  busy:["连发","Quick"],cancel:["松手","Stop"],room:["间隔","Spaced"],materials:["材料","Items"],
  foods:["吃喝","Food"],changes:["开关拾取","Doors"],verbs:["动作","Verbs"],minute:["一分钟","1 min"],custom:["自排","Build"]
};
const shortTitles={
  apple:"Hold apple",bite:"Eat apple",eaten:"Finish apple",milk:"Drink milk",bread:"Eat bread",
  carrot:"Eat carrot",steak:"Eat steak",golden:"Gold apple",opened:"Open door",closed:"Shut door",
  "box-open":"Open chest",shears:"Hold shears",shorn:"Shear",fleeced:"Pick up wool",
  axe:"Hold axe",cut:"Chop wood",log:"Pick up wood"
};

function customStep(at,value){
  if(value==="cancel")return [at,"bite","cancel"];
  return value.startsWith("before/")?[at,value.slice(7),"before"]:[at,value];
}
function setupSequence(){
  const active=traceNow()===customTrace;
  $("mixBar").hidden=!active;
  if(!active)return;
  const steps=customTrace.steps;
  const prior=steps.at(-1),eating=prior[1]==="bite" && !prior[2];
  const all=events.flatMap(e=>{
    const before=model.listening.observations[e.photo]?.beforeLabel;
    const action=new Option(ui(e.name,shortTitles[e.photo]||e.title),e.photo);
    return before?[new Option(before[Number(englishUI)],"before/"+e.photo),action]:[action];
  });
  const first=$("mixStart"),next=$("mixAction"),gap=$("mixDelay");
  const lastAction=next.value||"opened",lastGap=gap.value||"500";
  first.replaceChildren(...all.filter(o=>o.value!=="eaten").map(o=>o.cloneNode(true)));
  first.value=(steps[0][2]==="before"?"before/":"")+steps[0][1];
  first.disabled=steps.length>1;
  next.replaceChildren(...all.filter(o=>o.value!=="eaten"||eating));
  if(eating)next.add(new Option(ui("中途松手","Let go"),"cancel"));
  next.value=lastAction;
  if(!next.value)next.value="bite";
  gap.replaceChildren(...[100,250,500,1000,1500,2000,3000,4000,6000,8000,10000,12000,20000,45000].map(ms=>
    new Option(ms/1000+(compactTiming.matches?"s":ui(" 秒"," s")),ms)));
  gap.value=lastGap;
  $("mixUndo").disabled=$("mixClear").disabled=steps.length===1;
}
function updateSequence(){
  loadPace(customTrace.steps.length-1);
  listeningView.fromStart=true;
  playLabel();
}
$("mixStart").onchange=()=>{
  if(customTrace.steps.length!==1)return;
  customTrace.steps[0]=customStep(0,$("mixStart").value);
  updateSequence();
};
$("mixAdd").onclick=()=>{
  const last=customTrace.steps.at(-1);
  const at=last[0]+Number($("mixDelay").value),next=$("mixAction").value;
  if(["eaten","cancel"].includes(next) && (last[1]!=="bite"||last[2]))return;
  customTrace.steps.push(customStep(at,next));
  updateSequence();
};
$("mixUndo").onclick=()=>{
  if(customTrace.steps.length>1)customTrace.steps.pop();
  updateSequence();
};
$("mixClear").onclick=()=>{customTrace.steps.splice(1);updateSequence()};

function setPaceMode(mode){
  s.onlyResults=mode==="results";
  s.compact=mode==="compact";
}
function setupPaceOptions(){
  $(s.onlyResults?"onlyResults":s.compact?"compact":"wholeSentences").checked=true;
  $("listenModes").setAttribute("aria-label",ui("提示方式","Prompt style"));
  const trace=$("listenTrace"), target=$("listenLevel"), speed=$("listenRate");
  const density=$("listenDensity"),gap=$("listenGap"),reading=$("listenReading");
  const config=model.listening.immersion;
  const small=compactTiming.matches,tight=tightTiming.matches;
  const narrow=(regular,short)=>tight?short:regular;
  density.setAttribute("aria-label",ui("自动提示频率","Automatic prompts"));
  density.replaceChildren(new Option(narrow(ui("练习模式","Practice"),ui("练习","Practice")),"practice"),
    new Option(narrow(ui("沉浸模式","Immersive"),ui("沉浸","Calm")),"immersive"),
    new Option(narrow(ui("仅按需","On demand"),ui("按需","Manual")),"manual"));
  density.value=s.density;
  gap.hidden=reading.hidden=s.density!=="immersive";
  if(!gap.hidden){
    gap.setAttribute("aria-label",ui("两次自动提示开始的最短间隔","Minimum time between automatic starts"));
    reading.setAttribute("aria-label",ui("卡片最短清晰显示时间","Minimum full card visibility"));
    const time=ms=>small?ms/1000+ui("秒","s"):exactSeconds(ms);
    gap.replaceChildren(...config.gapOptionsMs.map(ms=>new Option(narrow(ui("间隔 ","Gap "),ui("隔","Gap "))+time(ms),ms)));
    const canFollow=listening.profile(s.level).id!=="advanced";
    if(canFollow)gap.prepend(new Option(narrow(ui("跟随动作","Follow actions"),ui("跟随","Follow")),"auto"));
    gap.value=String(s.gapMs??(canFollow?"auto":config.gapMs));
    const auto=config.minimumMs[listening.profile(s.level).id];
    reading.replaceChildren(new Option(narrow(ui("卡片自动 ","Auto card "),ui("默认","Auto "))+time(auto),"auto"),
      ...config.readingOptionsMs.map(ms=>new Option(narrow(ui("卡片 ","Card "),ui("读","Read "))+time(ms),ms)));
    reading.value=String(s.readingMs??"auto");
  }
  trace.setAttribute("aria-label",ui("触发场景","Timing scenario"));
  target.setAttribute("aria-label",ui("HSK 学习目标","Target HSK band"));
  speed.setAttribute("aria-label",ui("预演语速","Estimated speaking rate"));
  $("seekListening").setAttribute("aria-label",ui("预演进度","Preview position"));
  trace.replaceChildren(...availableTraces.map((item,i)=>
    new Option(tight && sceneNames[item.id]?ui(...sceneNames[item.id]):ui(item.zh,item.en),i)));
  trace.value=String(listeningView.trace);
  setupSequence();
  target.replaceChildren(...listening.bands.map(band=>{
    const group=document.createElement("optgroup");
    group.label=ui(band.zh,band.en);
    for(const level of band.levels){
      const i=listening.rank(level);
      const suffix=small?"":" · "+group.label;
      group.append(new Option("HSK "+listening.display(i)+suffix,i));
    }
    return group;
  }));
  target.value=String(s.level);
  const automatic=listening.profile(s.level);
  const rateName=band=>band.rate+ui(small?"/秒":" 音节/秒","/s");
  speed.replaceChildren(new Option(narrow(ui("自动","Auto")+" · ",ui("自动","Auto "))+narrow(rateName(automatic),automatic.rate),"auto"),
    ...listening.bands.map((b,i)=>new Option(narrow(ui(b.pace,b.paceEnglish)+" · ","")+rateName(b),i)));
  speed.value=String(s.rate??"auto");
  pressed($("listenPy"),s.py);
  pressed($("listenEn"),s.en);
}

function playLabel(){
  const v=listeningView;
  put("runListening",v.playing?ui("暂停","Pause"):v.fromStart?ui("从头预演","Play all"):
    v.ms>=v.run.total?ui("再看一次","Replay"):v.ms>(v.run.lines[0].start??0)?ui("继续","Resume"):ui("预演","Play"));
}

const fragment=row=>row?.format==="phrase";
const lookupFor=row=>row.reason==="before"?model.listening.beforeTargets[row.frame]:null;
function fullNameFor(row){
  const form=row.review;
  if(!form)return null;
  const exact=listening.namesFor(row.photo,form).at(-1);
  return exact && text(exact)!==text(form)?exact:null;
}
function decisionLabel(row){
  if(row.voiceInterrupted)return ui("语音中断","Interrupted");
  if(row.interrupted)return ui("卡片已换","Replaced");
  if(row.format==="result")return ui("动作短句","Short result");
  if(row.reason==="speak" && model.listening.observations[row.photo]){
    return row.event.fact==="PICKUP"?ui("拾取","Pickup"):ui("已确认","Confirmed");
  }
  if(row.format==="phrase")return ui("动宾短语","Phrase");
  return whenText(row.reason);
}
function showLesson(row,reviewing){
  const el=$("listenLesson");
  el.hidden=true;
  const form=row.form;
  if(reviewing || !form)return;
  const words=form.units.filter(u=>u.level && listening.rank(u.level)>s.level)
    .map(u=>u.word+" HSK "+listening.display(listening.rank(u.level)));
  if(row.earlyAction && form.grammarMax>s.level){
    words.push(form.action.split(" ").at(-1)+ui(" 作结果补语"," as a result complement")+" HSK "+listening.display(form.grammarMax));
  }
  if(!words.length)return;
  el.textContent=ui("提前练习 · ","Early practice · ")+words.join(" · ");
  el.hidden=false;
}
function showFoodBudget(row,reviewing){
  const el=$("listenBudget");
  el.hidden=!row.useMs || reviewing;
  if(el.hidden)return;
  const left=row.useMs-(row.end-row.at);
  const label=ui("默认时长 ","Default use ")+exactSeconds(row.useMs)+
    ui(" · 确认 "," · Confirm ")+exactSeconds(row.start-row.at)+
    ui(" + 提示 "," + cue ")+exactSeconds(row.end-row.start);
  const result=left<0?ui("超出 ","over by "):ui("剩余 ","left ");
  el.classList.toggle("over",left<0);
  mark(el,clean(label)+" · <strong>"+clean(result+exactSeconds(Math.abs(left)))+"</strong>");
}
function describeDecision(row,reviewing){
  const selected=row.reason==="speak";
  const focus=lookupFor(row);
  const exact=reviewing==="name"?fullNameFor(row):null;
  const back=ui("回到进度","Back to timeline");
  $("listenReview").hidden=reviewing==="last" || (!row.review && !focus);
  $("listenExact").hidden=reviewing==="last" || !fullNameFor(row);
  pressed($("listenReview"),reviewing==="sentence");
  pressed($("listenExact"),reviewing==="name");
  put("listenReview",reviewing==="sentence"?back:focus?ui("看词","Show word"):ui("看整句","See sentence"));
  put("listenExact",reviewing==="name"?back:ui("看全名","Full name"));
  showFoodBudget(row,reviewing);
  showLesson(row,reviewing);
  const box=$("listenFocus");
  box.hidden=!(focus && reviewing);
  if(!box.hidden){
    const [left,top,width,height]=focus.box.map(n=>n+"%");
    Object.assign(box.style,{left,top,width,height});
  }
  $("listenBadge").classList.toggle("speak",selected || reviewing);
  put("listenBadge",reviewing?ui("整句回看","Review"):decisionLabel(row));
  if(reviewing && focus){
    put("listenBadge",ui("看图认词","Picture word"));
    put("listenDecision",focus.words+" · "+(focus.level?"HSK "+focus.level:categoryNames(focus.track)));
    put("listenExplanation",ui("黄框标出这个词指的物品。回到进度后，先看画面发生了什么变化。",
      "The yellow outline shows the object. Return to the timeline and watch for a change."));
    return;
  }
  if(reviewing){
    put("listenDecision",text(exact??row.review)+"。");
    if(reviewing==="last"){
      put("listenBadge",ui("回看上一句","Last card"));
      put("listenExplanation",ui("已暂停，显示上一句对应的画面。点“返回”回到原来的进度。",
        "Paused on the scene that prompted this card. Back returns to your position."));
      return;
    }
    if(exact){
      const names=listening.namesFor(row.photo).map(f=>f.noun);
      put("listenBadge",ui("物品全名","Full name"));
      put("listenExplanation",names.join(" → ")+ui("。绿色标出物品全名。"," · The full name is highlighted in green."));
      return;
    }
    const lead=row.form && text(row.form)!==text(row.review)?text(row.form)+" → "+text(row.review)+"。 ":"";
    put("listenExplanation",lead+ui("已暂停，可以慢慢看。继续时回到原来的进度。",
      "Paused for reading. Resume from the same point."));
    return;
  }
  let message=eventText(row);
  let explanation=reasons[row.reason][2+Number(englishUI)];
  if(row.reason==="before" && row.event.fact==="PICKUP"){
    explanation=ui("只看到地上的物品。还不能说已经捡到，也不能据此判断物品栏里有没有。","An item on the ground does not establish a pickup or prove what is in the inventory.");
  }
  if(selected){
    const size=listening.length(row.form),length=seconds(row.sampleMs??listening.duration(row.form,listeningView.run.rate));
    message=text(row.form)+(fragment(row)?"":"。")+" · "+size+ui(" 音节 · 约 "," syllables · ~")+length+ui(" 秒"," s");
    explanation=row.brief?row.form.note[Number(englishUI)]:traceNow().hint[Number(englishUI)];
    if(row.format==="result"){
      explanation=ui("只省去“我”，保留动作和结果。点“看整句”复习完整说法。",
        "Only 我 is omitted. See sentence shows the full action and its result.");
    }else if(row.format==="phrase"){
      const [verb,noun]=row.form.words.split(" ");
      explanation=ui("练习“"+verb+"”和“"+noun+"”的搭配。省下的 "+exactSeconds(row.savedMs)+" 留给你理解。",
        "Pair "+verb+" with "+noun+". The shorter phrase leaves "+exactSeconds(row.savedMs)+" more time to take it in.");
    }else if(row.useMs && s.compact){
      explanation=ui("按物品默认使用时长，可以保留整句。","The full sentence fits the default use time.");
    }
    const tail=row.end-row.visibleUntil;
    if(row.interrupted){
      explanation=row.voiceInterrupted?
        ui("预计说到 "+exactSeconds(row.end-row.start)+" 时切换。点“看整句”可以从头复习。","A new action cuts in after "+exactSeconds(row.end-row.start)+". Select See sentence to review the full line."):
        ui("这句话已说完，新动作提前换掉了卡片。点“看整句”回看。","The line finishes before a new action replaces the card. Select See sentence to review it.");
    }else if(listeningView.run.policy){
      explanation=ui("卡片清晰显示 "+exactSeconds(row.clearUntil-row.start)+"。错过时可以点“回看上一句”。",
        "The card stays clear for "+exactSeconds(row.clearUntil-row.start)+". Select Last card to review it.");
    }else if(traceNow().limitToUse && tail>0){
      explanation=s.compact?ui("保留动词和完整食物名，不加速。按默认时长收起字幕时，预计还需 "+exactSeconds(tail)+" 说完。",
        "Keep the verb and food name at this pace. About "+exactSeconds(tail)+" would remain when the caption clears."):
        ui("按物品默认时长收起字幕。切换到“短提示”再看一次。",
           "The caption ends at the default use time. Try the shorter food cues.");
    }else if(tail>0){
      const note=ui("画面切换时，预计还需 "+exactSeconds(tail)+" 说完。旧字幕收起，后续动作不排队。",
        "At the scene change, "+exactSeconds(tail)+" of speech would remain. The caption clears and new events do not queue.");
      explanation=row.brief || fragment(row)?explanation+" "+note:note;
    }
  }
  put("listenDecision",message);
  put("listenExplanation",explanation);
}

function revealCurrentAction(){
  const list=$("listenRows"),item=list.children[listeningView.lastRow];
  if(!item || !list.clientHeight)return;
  const top=item.getBoundingClientRect().top-list.getBoundingClientRect().top;
  if(top<0 || top+item.offsetHeight>list.clientHeight){
    list.scrollTop+=top-Math.floor(list.clientHeight*.35);
  }
}
new ResizeObserver(revealCurrentAction).observe($("listenRows"));

function paintPace(ms,review=false){
  const v=listeningView,run=v.run;
  v.ms=Math.max(0,Math.min(run.total,Math.round(ms)));
  const at=v.ms;
  const last=run.spoken.findLast(l=>l.start<=at);
  const recall=review==="last" && last;
  const row=recall || run.lines.findLast(l=>l.at<=at);
  const card=listening.cardAt(run,at),speaking=card?.row;
  const focus=lookupFor(row);
  const reviewing=recall?"last":review==="name" && fullNameFor(row)?"name":
    review && (row.review || focus)?"sentence":false;
  $("listenRecall").disabled=!last;
  $("seekListening").value=String(at);
  put("listenTime",seconds(at)+" / "+seconds(run.total)+" s");
  $("seekListening").setAttribute("aria-valuetext",seconds(at)+ui(" 秒"," seconds"));
  if(v.lastRow!==row.index || reviewing!==v.reviewing){
    v.reviewing=reviewing;
    v.lastRow=row.index;
    put("listenRecall",recall?ui("返回","Back"):ui("回看上一句","Last card"));
    pressed($("listenRecall"),Boolean(recall));
    const img=$("listenScene");
    if(img.dataset.name!==row.frame){img.src=frames[row.frame];img.dataset.name=row.frame}
    img.alt=["cancel","before"].includes(row.reason)?eventText(row):row.event.cue[Number(englishUI)];
    const list=$("listenRows"),item=list.children[row.index];
    for(const child of list.children)child.setAttribute("aria-current",String(child===item));
    describeDecision(row,reviewing);
    revealCurrentAction();
  }
  const caption=$("listenCaption");
  caption.style.opacity=String(reviewing?1:card?.opacity??1);
  const key=reviewing?reviewing+row.index:(speaking?.index??-1);
  if(v.lastWord!==key){
    v.lastWord=key;
    const exact=reviewing==="name" && fullNameFor(row);
    const form=recall?row.form:reviewing?(focus || exact || row.review):speaking?.form;
    const short=recall?fragment(row):reviewing?Boolean(focus):fragment(speaking);
    caption.hidden=!form;
    caption.classList.toggle("key",short);
    caption.classList.toggle("lookup",Boolean(reviewing && focus));
    mark($("listenContent"),form?label(form,s.py,s.en,short):"");
    if(exact || (reviewing==="sentence" && (fragment(row) || row.format==="result") && text(form).endsWith(text(row.form)))){
      const part=exact?exact.noun:text(row.form);
      const start=text(form).indexOf(part);
      caption.querySelectorAll(".glyph").forEach((el,i)=>el.classList.toggle("linked",i>=start && i<start+part.length));
    }
  }
  if(speaking && !reviewing){
    caption.querySelectorAll(".glyph").forEach((el,i)=>el.classList.toggle("current",i===card.syllable));
  }
  if(at>=run.total)pausePace();
  playLabel();
}

function pausePace(){
  const v=listeningView;
  v.playing=false;
  cancelAnimationFrame(v.tick);
  if(v.run)playLabel();
}
function playFrame(now){
  const v=listeningView;
  if(!v.playing)return;
  paintPace(now-v.base);
  if(v.playing)v.tick=requestAnimationFrame(playFrame);
}
function togglePace(){
  const v=listeningView;
  if(v.playing){pausePace();return}
  if(v.reviewing)paintPace(v.ms);
  if(v.ms>=v.run.total||v.fromStart){v.fromStart=false;paintPace(0)}
  v.playing=true;
  v.base=performance.now()-v.ms;
  playLabel();
  v.tick=requestAnimationFrame(playFrame);
}

function summarizePace(run){
  const {lines,spoken,changed,phraseCount,overrunMs,band,policy,onDemand}=run;
  const sentences=spoken.length-phraseCount,full=spoken.length-changed;
  const useLimit=traceNow().limitToUse;
  const count=(n,zh,en)=>n+ui(" "+zh," "+en+(n===1?"":"s"));
  const views=lines.filter(l=>l.action==="before").length;
  const parts=views?[count(views,"次观察","view")]:[];
  parts.push(count(lines.length-views,"次触发","cue"));
  if(sentences || !spoken.length)parts.push(count(sentences,"句","sentence"));
  if(phraseCount)parts.push(count(phraseCount,"个短语","phrase"));
  put("listenCount",parts.join(" · "));
  put("listenListTitle",useLimit?ui("吃喝对照","Food cues"):ui("动作记录","Actions"));
  $("listenRows").classList.toggle("foods",Boolean(useLimit));
  $("listenRecall").hidden=!policy;
  $("listenWatch").hidden=onDemand;
  $("listenModes").hidden=onDemand;
  $("listenSound").parentElement.hidden=onDemand;
  $("listenTail").className=policy?"readKey":"tailKey";
  $("listenRest").className=policy?"fadeKey":"restKey";
  put("listenSound",policy?ui("预计发声","Est. speech"):ui("字幕显示","Caption visible"));
  put("listenRest",policy?ui("淡出","Fade"):ui("提示后留白","Quiet gap"));
  if(onDemand){
    put("listenFit",ui("不自动弹卡","No automatic cards"));
    put("listenOverrun",ui("点动作记录查看","Select a cue to read"));
    put("listenRule",ui("点动作记录暂停查看，继续预演时收起卡片。",
      "Select a cue to pause and read. Resume to hide the card."));
    return;
  }
  if(policy){
    const practice=listening.simulate(traceNow(),{...s,density:"practice"}).spoken.length;
    put("listenFit",ui("自动提示 "+spoken.length+" 次 · 练习 "+practice+" 次",
      spoken.length+" automatic · "+practice+" in practice"));
    put("listenOverrun",policy.adaptive?ui("提前切换 "+spoken.filter(r=>r.interrupted).length+" 次",spoken.filter(r=>r.interrupted).length+" early switches"):
      ui("卡片至少 "+exactSeconds(policy.minimumMs),"Cards ≥ "+exactSeconds(policy.minimumMs)));
    put("listenTail",ui("留给阅读","Reading"));
    if(policy.adaptive){
      put("listenRule",ui("跟随动作 · 保留开头 "+exactSeconds(policy.switchGuardMs)+" · 让 2.5 秒内的短句说完",
        "Follow actions · First "+exactSeconds(policy.switchGuardMs)+" protected · Finish lines up to 2.5 s"));
    }else if(policy.follow){
      put("listenRule",ui("跟随动作 · 同一句至少间隔 "+exactSeconds(policy.followRepeatMs)+" · 说完再留 "+exactSeconds(policy.afterSpeechMs),
        "Follow actions · "+exactSeconds(policy.followRepeatMs)+" between identical lines · Read for ≥ "+exactSeconds(policy.afterSpeechMs)+" after speech"));
    }else put("listenRule",ui("每 60 秒最多 "+policy.maxPerMinute+" 次 · 同一活动间隔 "+exactSeconds(policy.repeatMs)+
      " · 说完至少再留 "+exactSeconds(policy.afterSpeechMs),
      "Max "+policy.maxPerMinute+" per 60 s · "+exactSeconds(policy.repeatMs)+" between repeats · Read for ≥ "+
        exactSeconds(policy.afterSpeechMs)+" after speech"));
    return;
  }
  const unit=phraseCount?" 条":" 句";
  put("listenFit",spoken.length?
    ui(full+unit+"完整显示 · "+changed+unit+"提前收起",full+" fully shown · "+changed+" cleared early"):
    ui("这组动作保持安静","No lines for these actions"));
  const overrun=useLimit?ui("总计超出默认时长 ","Total over default "):ui("切换后累计剩余 ","Total after changes ");
  put("listenOverrun",spoken.length?overrun+exactSeconds(overrunMs):"");
  put("listenTail",useLimit?ui("超出默认使用时长","Past default use time"):ui("换画面后的剩余估时","After a scene change"));
  put("listenRule",ui(band.zh+" · 最多 "+band.maxSyllables+" 个音节 · 至少留白 "+seconds(band.restMs)+" 秒 · "+band.repeatMs/1000+" 秒内去重",
    band.en+" · "+run.rate+" syllables/s · "+band.maxSyllables+" max · "+seconds(band.restMs)+" s minimum gap · "+band.repeatMs/1000+" s repeat limit"));
}

// Picking an action is an explicit request. It can reveal a skipped line
// without turning that line into an automatic cue or changing Last card.
function visitCue(row){
  const v=listeningView;
  pausePace();
  v.fromStart=false;
  const read=v.run.onDemand || row.interrupted || (v.run.policy && !row.form && row.review);
  paintPace(read?row.at:row.start??row.at,read?"sentence":false);
}

function loadPace(index=0,position=null){
  pausePace();
  setupPaceOptions();
  const v=listeningView,run=listening.simulate(traceNow(),s);
  v.fromStart=false;
  v.run=run;
  v.lastRow=-1;
  v.lastWord=-2;
  $("seekListening").max=String(run.total);
  summarizePace(run);
  const ticks=[];
  for(const line of run.spoken){
    const segments=run.policy?
      [["sound",line.start,line.end],["read",line.end,line.clearUntil],["fade",line.clearUntil,line.cardUntil]]:
      [["sound",line.start,line.visibleUntil],["tail",line.visibleUntil,line.end],["silence",line.end,line.restUntil]];
    for(const [cls,start,end] of segments){
      if(end<=start)continue;
      const block=document.createElement("span");
      block.className=cls;
      block.style.left=100*start/run.total+"%";
      block.style.width=100*(end-start)/run.total+"%";
      ticks.push(block);
    }
  }
  $("listenTrack").replaceChildren(...ticks);
  $("listenRows").replaceChildren(...run.lines.map(row=>{
    let detail=clean(eventText(row));
    if(traceNow().limitToUse && row.form){
      detail='<b lang="zh-CN">'+clean(text(row.form))+(fragment(row)?"":"。")+'</b>'+
        '<em>'+clean(exactSeconds(row.end-row.start))+'</em>';
    }
    const item=make("<time>"+(row.at/1000).toFixed(2)+"</time><span>"+detail+"</span><small>"+
      clean(decisionLabel(row))+"</small>",null,()=>visitCue(row));
    if(row.reason==="speak")item.classList.add("speak");
    return item;
  }));
  const current=run.lines[index]||run.lines[0];
  paintPace(position??current.start??current.at);
}
function openListening(){
  setWatch(false);
  if(!$("listeningLab").open)$("listeningLab").showModal();
  $("listeningLab").scrollTop=0;
  loadPace();
  $("runListening").focus({preventScroll:true});
}
function setWatch(active){
  const lab=$("listeningLab"),button=$("listenWatch");
  lab.classList.toggle("watch",active);
  lab.scrollTop=0;
  pressed(button,active);
  button.title=active?ui("显示面板","Show panel"):ui("只看画面","Hide panel");
  button.querySelector("span").textContent=button.title;
  button.setAttribute("aria-label",button.title);
  button.querySelector("use").setAttribute("href",active?"#collapse":"#expand");
  if(!active)revealCurrentAction();
}
$("listenWatch").onclick=()=>setWatch(!$("listeningLab").classList.contains("watch"));
$("listeningLab").addEventListener("cancel",ev=>{
  if($("listeningLab").classList.contains("watch")){ev.preventDefault();setWatch(false)}
});
$("openListening").onclick=openListening;
$("openImmersion").onclick=()=>{
  s.density="immersive";
  setPaceMode("sentences");
  listeningView.trace=availableTraces.findIndex(trace=>trace.id==="minute");
  openListening();
};
$("runListening").onclick=togglePace;
for(const [id,mode] of [["listenReview","sentence"],["listenExact","name"],["listenRecall","last"]]){
  $(id).onclick=()=>{
    pausePace();
    paintPace(listeningView.ms,listeningView.reviewing===mode?false:mode);
  };
}
$("resetListening").onclick=()=>{pausePace();listeningView.fromStart=false;paintPace(0)};
$("seekListening").oninput=()=>{pausePace();listeningView.fromStart=false;paintPace(Number($("seekListening").value))};
$("listenTrace").onchange=()=>{
  listeningView.trace=Number($("listenTrace").value);
  loadPace();
};
for(const [id,key] of [["listenDensity","density"],["listenGap","gapMs"],["listenReading","readingMs"]]){
  $(id).onchange=()=>{
    const value=$(id).value;
    s[key]=key==="density"?value:value==="auto"?null:Number(value);
    loadPace(0,listeningView.ms);
  };
}
$("listenModes").onchange=ev=>{
  setPaceMode(ev.target.value);
  loadPace(listeningView.lastRow);
};
$("listenLevel").onchange=()=>{
  chooseLevel(Number($("listenLevel").value));
  loadPace(listeningView.lastRow);
};
$("listenRate").onchange=()=>{
  const value=$("listenRate").value;
  s.rate=value==="auto"?null:Number(value);
  render();loadPace(listeningView.lastRow);
};
for(const [id,pref] of [["listenPy","py"],["listenEn","en"]]){
  $(id).onclick=()=>{
    s[pref]=!s[pref];pressed($(id),s[pref]);
    listeningView.lastWord=-2;paintPace(listeningView.ms,listeningView.reviewing);
    render();
  };
}
$("listeningLab").addEventListener("close",()=>{
  if($("listeningLab").open)return;
  pausePace();
  if(location.hash.startsWith("#pace/"))history.replaceState(null,"","#"+current().photo+"/"+listening.levels[s.level-1]);
});
document.addEventListener("visibilitychange",()=>{if(document.hidden)pausePace()});
$("listeningLab").addEventListener("keydown",ev=>{
  if(["SELECT","INPUT"].includes(ev.target.tagName)||ev.altKey||ev.ctrlKey||ev.metaKey)return;
  if(!["ArrowLeft","ArrowRight"].includes(ev.key))return;
  ev.preventDefault();
  const v=listeningView;
  const row=v.run.lines[v.lastRow+(ev.key==="ArrowLeft"?-1:1)];
  if(row)visitCue(row);
  else pausePace();
});
