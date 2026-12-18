// Word selection for a single confirmed subject. The lookup table always retains all names.
const plan=data.plan;
const grades=data.bands.flatMap(band=>band.levels.map(value=>({band,label:value.replace("-","–")})));
const layers=["beginner","intermediate","original"];
function layer(level){return level<=3?0:level<=6?1:2}
const study={level:3,known:new Set(),allowNew:true};
const picture={index:0,py:true,english:false,shown:false,exact:false,answer:null,queue:[]};
const examples=plan.scenes.flatMap((scene,group)=>scene.examples.map(item=>({...item,group})));
const initialHash=location.hash.slice(1);
const contrastIndex=new Map();
for(const group of plan.contrasts){
  for(const id of group.ids){
    if(!contrastIndex.has(id))contrastIndex.set(id,[]);
    contrastIndex.get(id).push(group);
  }
}
function within(word,level){
  const n=terms[word].level;
  return n && (n==="7-9"?7:Number(n))<=level;
}
function missing(word,level,known){
  return (plan.requires[word]||[]).filter(w=>!known.has(w) && !within(w,level));
}
function studyNames(row,level){
  const names=layers.slice(0,layer(level)+1).map(key=>row[key]);
  const optional=row.recognition;
  if(level>=7 && optional)names.splice(-1,0,optional);
  if(level>=7 && row.detail==="植株")names.pop();
  return names;
}
function recommend(row,settings=study){
  const {level,known,allowNew}=settings;
  if(row.parent)return {mode:"conditional"};
  if(row.use==="lookup")return {mode:"lookup"};
  for(const word of studyNames(row,level).reverse()){
    if(known.has(word))return {mode:"known",word};
    if(within(word,level))return {mode:"within",word};
    if(allowNew && plan.starts[word]<=level && missing(word,level,known).length===0)return {mode:"new",word};
  }
  return {mode:"wait"};
}
function modeName(mode){
  return {
    within:t("级内词","In range"),new:t("看图引入","In context"),known:t("已认识","Known"),
    wait:t("暂不引入","For later"),lookup:t("仅供查询","Lookup only"),conditional:t("须确认名称","Needs confirmation")
  }[mode];
}
function eligibleForStudy(row,filter){
  if(!filter.startsWith("study-"))return true;
  const {mode,word}=recommend(row);
  return filter==="study-use"?Boolean(word):filter==="study-new"?mode==="new":mode==="wait";
}
function preferred(row){return studyNames(row,study.level).at(-1)}
function nextLesson(row,decision){
  if(!decision.word){
    for(const word of studyNames(row,study.level)){
      if(plan.starts[word]<=study.level)return word;
    }
  }
  return preferred(row);
}
function decisionNote(row,decision){
  const target=nextLesson(row,decision);
  if(decision.mode==="lookup")return t("只查类型，不自动提示。","Type lookup only.");
  if(decision.mode==="conditional")return t("需要对应的名称键。","Requires the exact game name.");
  if(decision.word===target)return "";
  const earlier=missing(target,study.level,study.known);
  if(!study.allowNew)return t("只用级内词和已认识的词。","Using in-range or known words only.");
  if(earlier.length && plan.starts[target]<=study.level){
    return t("先学“"+earlier.join("”“")+"”，再学“"+target+"”。",
      "Learn "+earlier.join(", ")+" before "+target+".");
  }
  if(decision.word)return t("这一级先沿用简单称呼。","Keep the simpler label for now.");
  const start=grades.findIndex((_,i)=>studyNames(row,i+1).some(name=>
    within(name,i+1) || plan.starts[name]<=i+1))+1;
  return start?t("建议从 HSK "+grades[start-1].label+" 练习开始。","Suggested from HSK "+grades[start-1].label+"."):
    t("保留全名，遇到时主动查。","Look up the full name when needed.");
}
function refreshStudy(){
  $("target").value=$("photoLevel").value=String(study.level);
  if($("filter").value.startsWith("study-"))search(selected?.id);
  else {if(selected)renderAdvice(selected);renderList()}
}
function changeLevel(value){
  study.level=Number(value);
  refreshStudy();
  if($("gallery").open)buildQueue(picture.index);
}
function markKnown(word){
  if(study.known.has(word))study.known.delete(word);
  else study.known.add(word);
  refreshStudy();
}
function knownButton(word){
  const isKnown=study.known.has(word);
  const el=button(isKnown?t("已认识 ✓","Known ✓"):t("我认识","I know it"),()=>markKnown(word));
  el.setAttribute("aria-label",t(isKnown?"撤销已认识的词 ":"我认识 ",isKnown?"Unmark ":"I know ")+word);
  el.setAttribute("aria-pressed",String(isKnown));
  return el;
}
function renderMemory(){
  $("knownList").replaceChildren();
  for(const word of study.known){
    const b=button(word,()=>{
      markKnown(word);
      if(study.known.size)renderMemory();
      else $("memory").close();
    });
    b.append(icon("xGlyph"));
    $("knownList").append(b);
  }
}
function showEarlier(word){
  $("baseDetails").replaceChildren(characters(word),tag("span","",terms[word].english),band(word));
  const learn=button(t("我认识","I know it"),()=>{
    $("earlier").close();
    markKnown(word);
  });
  learn.className="primary";
  $("baseActions").replaceChildren(button(t("对照词表","Compare names"),()=>{
    $("earlier").close();
    reset(word);
    $("focus").scrollIntoView({block:"start"});
  }),learn);
  $("earlier").showModal();
}
function renderAdvice(row){
  const decision=recommend(row);
  const advice=$("advice"),actions=$("learnActions");
  advice.replaceChildren(tag("span","tag"+(decision.mode==="new"?" rare":""),modeName(decision.mode)));
  actions.replaceChildren();
  if(decision.word)advice.append(tag("strong","",decision.word));
  const note=decisionNote(row,decision);
  if(note)advice.append(tag("small","",note));
  if(decision.word)actions.append(knownButton(decision.word));
  else if(decision.mode==="wait"){
    const target=nextLesson(row,decision);
    const needs=missing(target,study.level,study.known);
    if(study.allowNew && needs.length && plan.starts[target]<=study.level){
      const base=needs[0];
      actions.append(button(t("先看","Learn ")+base,()=>showEarlier(base)));
    }else{
      const word=preferred(row);
      actions.append(button(t("我认识“"+word+"”","I know "+word),()=>markKnown(word)));
    }
  }
  if(study.known.size){
    const b=button(t("已学 ","Words ")+study.known.size,()=>{
      renderMemory();
      $("memory").showModal();
    });
    b.setAttribute("aria-label",t("管理已认识的词","Manage known words"));
    actions.append(b);
  }
}
function setupStudy(){
  for(const el of [$("target"),$("photoLevel")]){
    el.replaceChildren();
    grades.forEach(({band,label},i)=>{
      const suffix=el.id==="target"?" · "+t(band.zh,band.en):"";
      el.append(new Option("HSK "+label+suffix,String(i+1)));
    });
    el.value=String(study.level);
    el.setAttribute("aria-label",t("练习目标","Target HSK level"));
    el.onchange=()=>changeLevel(el.value);
  }
  $("allowNew").checked=study.allowNew;
  $("allowNew").onchange=()=>{
    study.allowNew=$("allowNew").checked;
    refreshStudy();
  };
  $("info").setAttribute("aria-label",t("分级说明","Guide"));
  document.querySelectorAll(".dismiss").forEach(el=>{
    el.setAttribute("aria-label",t("关闭","Close"));
    el.onclick=()=>el.closest("dialog").close();
  });
  $("practice").hidden=!Object.keys(frames).length;
  $("pictureGuide").hidden=$("practice").hidden;
  $("photoCount").textContent=String(examples.length);
  $("photoSet").replaceChildren(...plan.scenes.map((scene,i)=>new Option(t(scene.zh,scene.en),String(i))));
  $("photoSet").setAttribute("aria-label",t("场景","Scene"));
  $("backPhoto").setAttribute("aria-label",t("上一个目标","Previous object"));
  $("forwardPhoto").setAttribute("aria-label",t("下一个目标","Next object"));
}
function contrastWindow(row){
  const content=$("contrastContent");
  content.replaceChildren();
  for(const group of contrastIndex.get(row.id)){
    content.append(tag("p","explain",t(group.zh,group.en)));
    const matrix=tag("div","matrix"),title=tag("div","names");
    title.append(tag("span","",t("一起出现时","Together")),tag("span","",levelLabel("beginner")),tag("span","",levelLabel("intermediate")));
    matrix.append(title);
    for(const id of group.ids){
      const item=byID.get(id);
      const b=button("",()=>{
        $("contrast").close();
        reset(id);
        $("focus").focus({preventScroll:true});
        $("focus").scrollIntoView({block:"start"});
      });
      if(item.id===row.id)b.className="chosen";
      const full=tag("span","exactTitle",displayReference(item));
      full.append(tag("small","",exactEnglish(item)));
      b.append(full);
      for(const tier of tiers){
        const word=item[tier],col=tag("span","",word);
        col.append(tag("small","phonetic",terms[word].pinyin.join(" ")));
        b.append(col);
      }
      matrix.append(b);
    }
    content.append(matrix);
  }
  $("contrast").showModal();
  $("contrast").scrollTop=0;
}
function buildQueue(start){
  const all=examples.map((_,i)=>i);
  const available=all.filter(i=>recommend(byID.get(examples[i].id)).word);
  $("onlyLevel").disabled=!available.length;
  if(!available.length)$("onlyLevel").checked=false;
  picture.queue=$("onlyLevel").checked?available:all;
  for(const option of $("photoSet").options){
    option.disabled=!picture.queue.some(i=>examples[i].group===Number(option.value));
  }
  present(picture.queue.find(i=>i>=start)??picture.queue[0]);
}
function stepPicture(step){
  const queue=picture.queue;
  present(queue[(queue.indexOf(picture.index)+step+queue.length)%queue.length]);
}
function present(index){
  picture.index=index;
  const sample=examples[picture.index];
  const row=byID.get(sample.id);
  picture.shown=false;
  picture.exact=false;
  picture.answer=recommend(row);
  $("photoSet").value=String(sample.group);
  $("photoLevel").value=String(study.level);
  $("photoProgress").textContent=(picture.queue.indexOf(index)+1)+" / "+picture.queue.length;
  const src=frames[sample.frame];
  if($("photo").getAttribute("src")!==src)$("photo").src=src;
  $("photo").alt=t("本地测试画面，黄色方框指向目标。","Local game scene. The yellow outline marks the target.");
  const [x,y,w,h]=sample.box;
  $("photoProgress").classList.toggle("right",x<26 && y<24);
  Object.assign($("marker").style,{left:x+"%",top:y+"%",width:w+"%",height:h+"%"});
  renderPhoto();
}
function showGallery(){
  if($("practice").hidden)return;
  const start=selected?.id===defaultID && !$("query").value?0:examples.findIndex(ex=>ex.id===selected?.id);
  buildQueue(start>=0?start:0);
  $("gallery").showModal();
  $("gallery").scrollTop=0;
  $("showPhoto").focus({preventScroll:true});
}
function answerWord(){
  const row=byID.get(examples[picture.index].id);
  return picture.exact?row.original:picture.answer.word||preferred(row);
}
function renderPhoto(){
  const row=byID.get(examples[picture.index].id);
  const area=$("answer");
  const word=answerWord();
  const dec=picture.answer;
  area.replaceChildren();
  if(!picture.shown){
    area.append(tag("div","question",t("方框里是什么？","What’s in the frame?")),
      tag("small","",t("先看画面，再对照中文。","Look at the object, then check the word.")));
  }else{
    const chars=characters(word);
    if(!picture.py)chars.querySelectorAll(".character span").forEach(span=>span.hidden=true);
    area.append(chars);
    if(picture.english)area.append(tag("p","",picture.exact?exactEnglish(row):terms[word].english));
  }
  $("togglePy").setAttribute("aria-pressed",String(picture.py));
  $("toggleEn").setAttribute("aria-pressed",String(picture.english));
  $("photoExact").setAttribute("aria-pressed",String(picture.exact));
  const done=study.known.has(word);
  const mode=done?"known":recommend(row).mode;
  $("showPhoto").textContent=picture.shown?(done?t("已认识 ✓","Known ✓"):t("我认识","I know it")):
    (dec.word?t("查看中文","Show Chinese"):t("主动查词","Look up"));
  const choice=layers.slice(0,layer(study.level)+1).reverse().find(key=>row[key]===word);
  $("photoHint").textContent=!picture.shown?modeName(dec.mode):
    (picture.exact?displayReference(row):modeName(mode)+" · "+(choice?levelLabel(choice):t("辨认用词","Recognition")));
}
$("practice").onclick=showGallery;
$("onlyLevel").onchange=()=>buildQueue(picture.index);
$("photoSet").onchange=()=>present(picture.queue.find(i=>examples[i].group===Number($("photoSet").value)));
$("togglePy").onclick=()=>{picture.py=!picture.py;renderPhoto()};
$("toggleEn").onclick=()=>{picture.english=!picture.english;renderPhoto()};
$("photoExact").onclick=()=>{picture.exact=!picture.exact;picture.shown=true;renderPhoto()};
$("backPhoto").onclick=()=>stepPicture(-1);
$("forwardPhoto").onclick=()=>stepPicture(1);
$("showPhoto").onclick=()=>{
  if(picture.shown)markKnown(answerWord());
  picture.shown=true;
  renderPhoto();
};
$("photoLookup").onclick=()=>{
  const ex=examples[picture.index];
  $("gallery").close();
  reset(ex.id);
  $("focus").scrollIntoView({block:"start"});
};
$("gallery").addEventListener("keydown",event=>{
  if(event.target.tagName==="SELECT")return;
  if(["ArrowLeft","ArrowRight"].includes(event.key)){
    event.preventDefault();
    stepPicture(event.key==="ArrowLeft"?-1:1);
  }
});
