// Run with node --test tools/test_listening.cjs. The unit tests use no local game or HSK install.
const {test}=require("node:test");
const assert=require("node:assert/strict");
const fs=require("node:fs");
const path=require("node:path");
const {createListening}=require("./listening.js");
const source=require("../docs/learning/listening.json");

// Small independent expectations for the policy, including the combined source band.
function line(words,levels,grammarMax=1,visual=null){
  const tokens=words.split(" ");
  const units=tokens.map((word,i)=>({word,level:levels[i]}));
  const order=["1","2","3","4","5","6","7-9"];
  const wordMax=order.findLast(n=>levels.includes(n));
  const pinyin=[...tokens.join("")].map(()=>"x").join(" ");
  return {words,units,wordMax,grammarMax,pinyin,visual};
}
const bite=line("我 在 吃 苹果",["1","1","1","1"]);
const applePhrase={...line("吃 苹果",["1","1"]),fact:"EAT_APPLE",useMs:1600};
const milkPhrase={...line("喝 奶",["1",null]),fact:"DRINK_MILK",useMs:1600};
const eating=line("我 正 吃 着 苹果 呢",["1","2","1","2","1","1"],2);
const finished=line("我 吃 完 苹果 了",["1","1","2","1","1"],2);
const result=line("我 把 苹果 吃 完 了",["1","3","1","2","1","1"],3);
const shortLog={...line("我 捡 到 了 木头",["1","5","1","1","5"],3,"木头"),
  action:"捡 到",actionLevel:5,baseGrammarMax:1,noun:"木头",introduceAt:1};
const longLog=line("我 捡 起 了 原木",["1","5","3","1",null],3);
const cut=line("我 在 用 斧头 砍 原木",["1","1","3",null,"6",null]);
const lines=[
  {photo:"apple",forms:[bite]},{photo:"bite",fact:"EAT_APPLE",forms:[eating,bite],cancel:"interrupt"},
  {photo:"eaten",fact:"FINISH_EATING",forms:[result,finished]}, {photo:"log",forms:[longLog]},
  {photo:"cut",forms:[cut]}, {photo:"milk",fact:"DRINK_MILK",forms:[line("我 在 喝 奶",["1","1","1",null])]}
];
const fixture={
  chapters:[{lines}],extensions:{"斧头":{category:"everyday"},"原木":{category:"game"},"奶":{category:"everyday"}},
  listening:{...source,observations:{},shortForms:{log:shortLog},foodPhrases:{bite:applePhrase,milk:milkPhrase},
    resultCues:{},practiceGroups:[]}
};
const model=createListening(fixture);
const settings=(level,extra={})=>({
  level,rate:null,known:new Set(),allow:{everyday:true,game:true,visual:true,action:true},...extra
});
const choose=(photo,level,extra)=>model.choose(lines.find(e=>e.photo===photo),settings(level,extra));
const run=(steps,level=3,extra)=>model.simulate({steps},settings(level,extra));

test("beginner pace and short choices stay distinct from manual practice",()=>{
  assert.equal(model.duration(bite,model.rateFor(settings(1))),2000);
  assert.equal(model.duration(bite,model.rateFor(settings(3))),2000);
  assert.equal(choose("bite",3).form,bite);
  assert.equal(choose("eaten",1).reason,"level");
  assert.equal(choose("eaten",3).form,finished);
  assert.equal(choose("eaten",4).form,result);
  assert.equal(model.rateFor(settings(4)),3.2);
  assert.equal(model.rateFor(settings(7)),3.8);
  assert.equal(model.rateFor(settings(7,{rate:0})),2.5);
  assert.equal(model.display(model.rank("7-9")),"7–9");
  assert.throws(()=>model.rank("8"));
  const advanced=line("我 有 唱片",["1","1","7-9"]);
  assert.equal(model.assess(advanced,settings(6)).reason,"level");
  assert.equal(model.assess(advanced,settings(7)).reason,null);
  assert.equal(model.choose({forms:[result]},settings(3)).reason,"long");
  assert.equal(model.choose({forms:[result]},settings(3),true).form,result);
});

test("one visible noun may accompany a reviewed action, without promoting arbitrary verbs",()=>{
  assert.equal(choose("log",3).form,shortLog);
  assert.equal(choose("log",1).earlyAction,true);
  assert.equal(choose("log",1).newWords,1);
  assert.equal(choose("log",3,{allow:{game:true,visual:false,action:true}}).reason,"extensions");
  assert.equal(choose("log",3,{allow:{game:true,visual:true,action:false}}).reason,"level");
  assert.equal(model.assess({...shortLog,baseGrammarMax:2},settings(1)).reason,"level");
  assert.equal(choose("log",5).form,longLog);
  assert.equal(choose("cut",6).reason,"extensions");
  assert.equal(choose("cut",6,{known:new Set(["斧头"])}).form,cut);
  assert.equal(choose("cut",3,{known:new Set(["斧头","原木"])}).reason,"level");
  assert.equal(choose("milk",1,{allow:{everyday:false}}).reason,"extensions");
  assert.equal(choose("milk",1,{allow:{everyday:false},known:new Set(["奶"])}).reason,null);
});

test("hold, premature cancellation and late cancellation never emit a completion",()=>{
  const early=run([[0,"apple"],[300,"bite"],[450,"bite","cancel"]]);
  assert.deepEqual(early.lines.map(r=>r.reason),["manual","unstable","cancel"]);
  assert.equal(early.spoken.length,0);
  const late=run([[0,"bite"],[980,"bite","cancel"],[1000,"milk"]]);
  assert.equal(late.spoken.length,1);
  assert.equal(late.spoken[0].visibleUntil,980);
  assert.equal(late.spoken[0].form,bite);
  assert.equal(late.lines.at(-1).reason,"busy");
  assert.throws(()=>run([[0,"bite"],[80,"bite","cancel"],[300,"eaten"]]),/completion/);
  assert.throws(()=>run([[0,"apple"],[20,"bite","cancel"]]),/interrupt/);
  assert.throws(()=>run([[0,"apple"],[0,"log"]]),/time/);
  assert.throws(()=>run([]),/start at zero/);
});

test("repeated observations merge and rapid changes never leave a backlog",()=>{
  const sequence=run([[0,"bite"],[320,"bite"],[1550,"eaten"],[2960,"milk"],[4100,"log"]]);
  assert.deepEqual(sequence.lines.map(r=>r.reason),["speak","repeat","busy","rest","speak"]);
  assert.deepEqual(sequence.spoken.map(r=>r.start),[240,4100]);
  assert.equal(sequence.spoken[0].end,2240);
  assert.equal(sequence.spoken[0].restUntil,3640);
  assert.equal(sequence.spoken[0].visibleUntil,1550);
  const replay=run([[0,"bite"],[4000,"eaten"],[8000,"bite"],[9100,"apple"],[11000,"bite"]]);
  assert.equal(replay.lines[2].reason,"repeat");
  assert.equal(replay.lines[4].reason,"speak");
  assert.equal(run([[0,"log"],[10001,"log"]]).spoken.length,2);
  assert.equal(run([[0,"log"],[1500,"milk"],[3800,"bite"]]).spoken.length,2);
});

test("phrase practice keeps full sentences for review and leaves the saved time quiet",()=>{
  const steps=[[0,"bite"],[80,"bite"],[320,"bite"],[1580,"eaten"],[3000,"log"],[4100,"milk"]];
  const prefs={compact:true};
  const regular=run(steps), shorter=run(steps,3,prefs);
  const windows=r=>r.spoken.map(l=>[l.index,l.start,l.restUntil]);
  assert.deepEqual(windows(shorter),windows(regular));
  assert.equal(regular.overrunMs,660);
  assert.equal(shorter.overrunMs,0);
  assert.equal(shorter.phraseCount,2);
  assert.equal(shorter.spoken[0].savedMs,800);
  assert.equal(shorter.spoken[0].form,applePhrase);
  assert.equal(shorter.spoken[0].end,1440);
  assert.equal(shorter.spoken[0].restUntil,3640);
  assert.equal(shorter.lines[3].reason,"rest");
  assert.equal(shorter.lines[3].review,finished);
  assert.equal(shorter.lines[4].reason,"rest");
  assert.deepEqual(shorter.lines.slice(0,3).map(l=>l.review),[bite,bite,bite]);
  assert.equal(choose("milk",1,{...prefs,allow:{everyday:false}}).reason,"extensions");
  assert.equal(choose("milk",1,{...prefs,allow:{everyday:false},known:new Set(["奶"])}).form,milkPhrase);
  assert.equal(choose("log",3,prefs).form,shortLog);
  assert.equal(model.choose(lines[1],settings(3,prefs),true).form,bite);
  const results=run(steps,3,{...prefs,onlyResults:true});
  assert.equal(results.phraseCount,0);
  assert.equal(results.lines[0].review,undefined);
  assert.equal(results.spoken[0].form,finished);
});

test("a change at confirmation cancels, one millisecond later never changes the chosen cue",()=>{
  for(const level of [1,4,7]){
    const due=model.profile(level).settleMs;
    for(const compact of [false,true]){
      const start=[[0,"bite"],[50,"bite"]];
      const simulate=more=>run([...start,...more],level,{compact});
      for(const at of [due-1,due]){
        const quick=simulate([[at,"bite","cancel"]]);
        assert.deepEqual(quick.lines.map(l=>l.reason),["unstable","repeat","cancel"]);
        assert.ok(quick.lines.every(l=>!l.review));
      }
      const held=simulate([[due,"bite"]]);
      assert.equal(held.spoken[0].start,due);
      const later=simulate([[due+1,"bite","cancel"]]);
      assert.equal(later.spoken[0].visibleUntil,due+1);
      assert.equal(later.lines.at(-1).review,undefined);
      for(const key of ["start","end","form","restUntil","review"]){
        assert.equal(later.spoken[0][key],held.spoken[0][key]);
      }
    }
  }
});

const immersive={density:"immersive",gapMs:12000};
const follow={density:"immersive"};
test("learner follow responds to new words and only revisits a still-observed action",()=>{
  assert.equal(model.readingPolicy(settings(3,follow)).follow,true);
  assert.equal(model.readingPolicy(settings(4,follow)).follow,true);
  assert.equal(model.readingPolicy(settings(7,follow)).follow,false);
  assert.equal(model.readingPolicy(settings(3,immersive)).follow,false);
  const active=run([[0,"log"],[4400,"milk"],[5000,"milk"]],3,follow);
  assert.deepEqual(active.lines.map(r=>r.reason),["speak","speak","repeat"]);
  assert.deepEqual(active.spoken.map(r=>r.start),[0,4840]);
  assert.equal(active.spoken[0].cardUntil,4840);
  assert.equal(active.spoken[0].voiceInterrupted,false);
  for(const stop of [4640,4750,4840]){
    assert.equal(run([[0,"log"],[4400,"milk"],[stop,"apple"]],3,follow).spoken.length,1);
  }
  const fixed=run([[0,"log"],[4400,"milk"],[5000,"milk"]],3,{...follow,readingMs:5000});
  assert.deepEqual(fixed.lines.map(r=>r.reason),["speak","reading","speak"]);
  assert.deepEqual(fixed.spoken.map(r=>r.start),[0,5000]);
  const repeated=run([[0,"log"],[8000,"log"],[19999,"log"],[20000,"log"]],3,follow);
  assert.deepEqual(repeated.spoken.map(r=>r.start),[0,20000]);
  assert.equal(run([[0,"bite"],[400,"bite","cancel"]],3,follow).spoken.length,0);
});
test("a confirmed result can outlive its context without labelling the new action",()=>{
  const steps=[[0,"bite"],[1500,"eaten"],[2200,"apple"],[3000,"milk"]];
  const preview=run(steps,3,immersive);
  assert.deepEqual(preview.lines.map(l=>l.reason),["waitResult","speak","manual","reading"]);
  const [first]=preview.spoken;
  assert.deepEqual([first.start,first.end,first.contextUntil,first.clearUntil,first.cardUntil],
    [1500,3900,2200,6500,7000]);
  assert.equal(first.form,finished);
  assert.equal(preview.lines[0].review,bite);
  assert.equal(preview.lines[3].review.words,"我 在 喝 奶");
  assert.equal(preview.total,7000);
  const card=ms=>model.cardAt(preview,ms);
  assert.equal(card(1499),null);
  assert.equal(card(1500).syllable,0);
  assert.equal(card(2199).previous,false);
  assert.equal(card(2200).previous,true);
  assert.equal(card(3899).syllable,5);
  assert.equal(card(3900).syllable,-1);
  assert.equal(card(6499).opacity,1);
  assert.equal(card(6750).opacity,.5);
  assert.equal(card(7000),null);
  assert.equal(card(2200).row,first);
  assert.equal(model.cardAt(run(steps),2200),null);
  const slow=run(steps,4,{...immersive,rate:0}).spoken[0];
  assert.equal(slow.clearUntil-slow.end,2000);
  assert.equal(slow.clearUntil-slow.start,4800);
});

test("waiting for an outcome never manufactures it after an interrupted bite",()=>{
  for(const stop of [100,240,1000,2200]){
    const preview=run([[0,"bite"],[stop,"bite","cancel"]],3,immersive);
    assert.equal(preview.spoken.length,0);
    assert.equal(preview.lines.at(-1).review,undefined);
    assert.equal(preview.lines[0].review,stop>240?bite:undefined);
  }
  assert.equal(run([[0,"bite"]],3,immersive).spoken.length,0);
  assert.equal(run([[0,"bite"],[1200,"eaten"]],1,immersive).spoken.length,0);
  assert.throws(()=>run([[0,"bite"],[400,"bite","cancel"],[401,"eaten"]],3,immersive),/completion/);
});

test("suppressed cues do not refresh a card or play when its protection expires",()=>{
  const custom={...immersive,gapMs:8000,readingMs:10000};
  const runAt=ms=>run([[0,"log"],[1000,"log"],[ms,"milk"]],3,custom);
  const fading=runAt(10499);
  assert.deepEqual(fading.lines.map(l=>l.reason),["speak","activity","reading"]);
  assert.equal(fading.spoken.length,1);
  assert.equal(fading.lines[1].review,shortLog);
  assert.equal(fading.spoken[0].clearUntil,10000);
  assert.equal(model.cardAt(fading,10500),null);
  assert.equal(runAt(10500).spoken[1].start,10740);
  const repeat=ms=>run([[0,"log"],[40000,"log"],[ms,"log"]],3,immersive);
  assert.equal(repeat(84999).spoken.length,1);
  assert.deepEqual(repeat(85000).spoken.map(c=>c.start),[0,85000]);
  assert.throws(()=>run([[0,"log"]],3,{...immersive,readingMs:200}),/immersion/);
  assert.throws(()=>run([[0,"log"]],3,{...immersive,gapMs:0}),/immersion/);
});

test("manual review ignores automatic filters but keeps language and observation checks",()=>{
  const opts={density:"manual",onlyResults:true,compact:true};
  const preview=run([[0,"bite"],[320,"bite"],[1200,"eaten"],[1600,"milk"]],3,opts);
  assert.deepEqual(preview.spoken,[]);
  assert.equal(model.cardAt(preview,1200),null);
  assert.deepEqual(preview.lines.map(r=>r.review?.words),[bite.words,bite.words,finished.words,"我 在 喝 奶"]);
  assert.equal(run([[0,"bite"],[10,"bite","cancel"]],3,opts).lines[0].review,undefined);
  assert.equal(run([[0,"bite"],[500,"eaten"]],1,opts).lines[1].review,undefined);
});

test("early repeats confirm a new activity without reviving one that expired",()=>{
  const steps=[[0,"milk"],[2000,"apple"],[50000,"milk"],[50100,"milk"],[50180,"milk"]];
  const again=run(steps,3,immersive);
  assert.deepEqual(again.spoken.map(l=>l.start),[240,50240]);
  assert.equal(again.spoken[1].cardUntil,55740);
  const after=t=>run([...steps,[54000,"apple"],[t,"milk"]],3,immersive);
  assert.equal(after(95179).lines.at(-1).reason,"activity");
  assert.equal(after(95180).lines.at(-1).reason,"speak");
  const interrupted=run([...steps,[50200,"apple"],[51000,"milk"]],3,immersive);
  assert.equal(interrupted.lines[2].reason,"unstable");
  assert.deepEqual(interrupted.spoken.map(l=>l.start),[240,51240]);
});

// The full sweep uses the bundle produced from the supplied HSK directory.
const bundle=path.join(__dirname,"../out/hsk-review/samples.json");
const needsBundle={skip:!fs.existsSync(bundle) && "Run tools/hsk_review.py with the local HSK directory"};
test("the two immersion comparisons preserve the original facts and full verbs",needsBundle,()=>{
  const data=JSON.parse(fs.readFileSync(bundle,"utf8"));
  const player=createListening(data);
  assert.deepEqual(data.listening.immersion,source.immersion);
  const play=(id,level=3,opts=immersive)=>player.simulate(
    data.listening.traces.find(t=>t.id===id),settings(level,opts));
  const minute=play("minute");
  assert.equal(minute.total,60000);
  assert.equal(minute.lines.length,26);
  assert.equal(play("minute",3,{}).spoken.length,9);
  assert.deepEqual(minute.spoken.map(l=>[l.start,l.form.words]),[
    [2800,"我 吃 完 苹果 了"],[15200,"我 打开 了 箱子"],[28240,"我 在 砍 木头"],[42000,"我 剪 下 了 羊毛"]
  ]);
  assert.deepEqual(play("minute",3,follow).spoken.map(l=>[l.start,l.form.words]),[
    [2800,"我 吃 完 苹果 了"],[7100,"我 打开 了 门"],[9800,"我 关 上 了 门"],[15200,"我 打开 了 箱子"],
    [28240,"我 在 砍 木头"],[38400,"我 捡 到 了 木头"],[42000,"我 剪 下 了 羊毛"],[52500,"我 捡 到 了 羊毛"],[55940,"我 在 喝 奶"]
  ]);
  assert.deepEqual(play("minute",6,follow).spoken.map(l=>l.photo),play("minute",3,follow).spoken.map(l=>l.photo));
  assert.deepEqual(play("changes",3,follow).spoken.map(l=>l.start),[2000,6000,10000,18000]);
  assert.deepEqual(play("minute",6).spoken.map(l=>l.form.words),[
    "我 把 苹果 吃 完 了","我 把 箱子 打开 了","我 在 用 斧头 砍 木头","我 用 剪刀 剪 了 羊毛"
  ]);
  assert.equal(minute.lines.at(-2).reason,"minuteLimit");
  assert.equal(minute.lines.at(-2).review.words,"我 在 喝 奶");
  assert.deepEqual(play("minute",3,{...immersive,gapMs:20000}).spoken.map(l=>l.start),[2800,28240,50400]);
  const change=play("changes");
  assert.deepEqual(change.spoken.map(l=>l.start),[2000,14000]);
  assert.deepEqual(play("changes",3,{}).spoken.map(l=>l.start),[2000,6000,10000,14000,18000]);
  assert.equal(player.cardAt(change,4000).previous,true);
  assert.equal(player.cardAt(change,4000).row.form.words,"我 打开 了 门");
  assert.equal(change.lines[3].review.words,"我 关 上 了 门");
  assert.equal(player.cardAt(change,7500),null);
  const manual=play("changes",3,{density:"manual"});
  assert.equal(manual.spoken.length,0);
  assert.deepEqual(manual.lines.filter(l=>l.review).map(l=>l.at),[2000,6000,10000,14000,18000]);
  const pickup=data.chapters.flatMap(c=>c.lines).find(l=>l.photo==="fleeced");
  pickup.observed.count=0;
  for(const density of ["immersive","manual"]){
    const invalid=play("changes",3,{density}).lines[7];
    assert.equal(invalid.reason,"unconfirmed");
    assert.equal(invalid.review,undefined);
  }
});

test("quick switches preserve the original for review and only say the last confirmed action",needsBundle,()=>{
  const data=JSON.parse(fs.readFileSync(bundle,"utf8"));
  const player=createListening(data), trace=data.listening.traces.find(t=>t.id==="interrupt");
  const play=extra=>player.simulate(trace,settings(3,{...follow,...extra}));
  const r=play();
  assert.deepEqual(r.lines.map(l=>l.reason),["before","speak","superseded","sameWords","speak"]);
  assert.deepEqual(r.spoken.map(l=>l.start),[1500,3100]);
  assert.equal(r.spoken[0].end,2850);
  assert.equal(r.spoken[0].voiceInterrupted,false);
  assert.equal(r.spoken[0].interrupted,true);
  assert.equal(r.spoken[0].review.words,"我 打开 了 门");
  assert.equal(r.lines[2].review.words,"我 关 上 了 门");
  assert.equal(player.cardAt(r,2849).syllable,4);
  assert.equal(player.cardAt(r,2850).syllable,-1);
  assert.equal(player.cardAt(r,3099).row,r.spoken[0]);
  assert.equal(player.cardAt(r,3100).row,r.spoken[1]);
  assert.equal(player.cardAt(r,3100).syllable,0);
  assert.equal(play({rate:1}).spoken[0].sampleMs,undefined);
  const intermediate=player.simulate({...trace,sampleSpeechMs:{"我把门打开了":1350}},settings(6,follow));
  assert.equal(intermediate.spoken[0].sampleMs,undefined);
  assert.equal(play({readingMs:5000}).spoken.length,1);
  assert.equal(play({readingMs:5000}).spoken[0].end,2850);
  const pickup=player.simulate({steps:[[0,"opened"],[1200,"log"]]},settings(3,follow));
  assert.deepEqual(pickup.lines.map(l=>l.reason),["speak","reading"]);
});

test("short beginner speech finishes once even when the next action keeps changing",needsBundle,()=>{
  const data=JSON.parse(fs.readFileSync(bundle,"utf8"));
  const player=createListening(data),prefs=settings(3,follow);
  const sample=(ms,steps)=>player.simulate({steps,sampleSpeechMs:{"我打开了门":ms}},prefs);
  const rapid=[[0,"opened"],[200,"closed"],[1100,"box-open"]];
  for(const [duration,due] of [[700,1000],[900,1150],[1350,1600],[1500,1750],[1550,1800],
      [1900,2150],[2200,2450],[2500,2500],[2550,1000]]){
    const r=sample(duration,rapid.slice(0,2));
    assert.deepEqual(r.spoken.map(l=>l.start),[0,due]);
    assert.equal(r.spoken[0].voiceInterrupted,duration>due);
  }
  const r=sample(1900,rapid);
  assert.deepEqual(r.spoken.map(l=>[l.start,l.photo]),[[0,"opened"],[2150,"box-open"]]);
  assert.equal(r.lines[1].reason,"superseded");
  const late=sample(2650,[[0,"opened"],[2150,"closed"],[2550,"box-open"]]);
  assert.deepEqual(late.spoken.map(l=>[l.start,l.photo]),[[0,"opened"],[2650,"box-open"]]);
  const changed=player.simulate({steps:[[0,"opened"],[200,"closed"],[1100,"bread"]],
    sampleSpeechMs:{"我打开了门":1900}},settings(3,{...follow,onlyResults:true}));
  assert.deepEqual(changed.lines.map(l=>l.reason),["speak","superseded","process"]);
  assert.deepEqual(changed.spoken.map(l=>l.photo),["opened"]);
  const release=sample(1450,[[0,"opened"],[500,"cut"],[1200,"apple"]]);
  assert.deepEqual(release.spoken.map(l=>l.photo),["opened"]);
  assert.equal(release.spoken[0].interrupted,undefined);
  const starting=sample(1400,[[0,"opened"],[500,"closed"],[1600,"milk"]]);
  assert.equal(starting.lines[1].reason,"superseded");
  assert.deepEqual(starting.spoken.map(l=>l.photo),["opened","milk"]);
});

test("only a fresh action can retry a voice cut short and only once",needsBundle,()=>{
  const player=createListening(JSON.parse(fs.readFileSync(bundle,"utf8")));
  const steps=[[0,"opened"],[300,"closed"],[9999,"opened"],[10000,"opened"],
    [10200,"box-open"],[20000,"opened"],[30000,"opened"]];
  const simulate=sampleSpeechMs=>player.simulate({steps,sampleSpeechMs},settings(3,follow));
  const long=simulate({"我打开了门":2800});
  assert.deepEqual(long.spoken.map(l=>l.start),[0,1000,10000,11000,30000]);
  assert.equal(long.lines[3].retry,true);
  assert.equal(long.lines[5].reason,"sameWords");
  const short=simulate({"我打开了门":1900});
  assert.equal(short.lines[3].reason,"sameWords");
  assert.equal(short.lines[0].voiceInterrupted,false);
  const busy=player.simulate({steps:[[0,"opened"],[200,"closed"],[9000,"box-open"],[10000,"opened"]]},settings(3,follow));
  assert.equal(busy.lines.at(-1).reason,"sameWords");
});

test("a rolling minute cannot be reset by changing topics or crossing a clock minute",needsBundle,()=>{
  const player=createListening(JSON.parse(fs.readFileSync(bundle,"utf8")));
  const start=[ [0,"apple"],[30000,"opened"],[42000,"box-open"],[54000,"log"],[66000,"shorn"] ];
  const at=t=>player.simulate({steps:[...start,[t,"closed"]]},settings(3,immersive));
  for(const t of [78000,89999]){
    const preview=at(t);
    assert.equal(preview.lines.at(-1).reason,"minuteLimit");
    assert.equal(preview.spoken.length,4);
  }
  assert.deepEqual(at(90000).spoken.map(l=>l.start),[30000,42000,54000,66000,90000]);
  const zero=[0,"opened"];
  const gap=t=>player.simulate({steps:[zero,[t,"box-open"]]},settings(3,immersive));
  assert.equal(gap(11999).lines[1].reason,"spacing");
  assert.equal(gap(12000).lines[1].reason,"speak");
  const wood=player.simulate({steps:[[0,"cut"],[500,"cut"],[13000,"log"],[58000,"log"]]},
    settings(3,immersive));
  assert.deepEqual(wood.lines.map(l=>l.reason),["speak","repeat","activity","speak"]);
  assert.equal(wood.lines[2].review.words,"我 捡 到 了 木头");
});

test("all immersive cues leave one readable card and one optional review",needsBundle,()=>{
  const data=JSON.parse(fs.readFileSync(bundle,"utf8"));
  const player=createListening(data),cfg=data.listening.immersion;
  for(const trace of data.listening.traces){
    for(let level=1;level<=player.levels.length;level++){
      const manual=player.simulate(trace,settings(level,{density:"manual"}));
      assert.equal(manual.spoken.length,0);
      for(const row of manual.lines){
        if(row.review)assert.equal(player.assess(row.review,settings(level)).reason,null);
        if(row.reason==="before" || row.reason==="cancel" || row.reason==="unstable")assert.ok(!row.review);
      }
      for(const gapMs of [null,...cfg.gapOptionsMs]){
        for(const readingMs of [null,...cfg.readingOptionsMs]){
          for(const mode of [{},{onlyResults:true},{compact:true}]){
            const prefs=settings(level,{...immersive,gapMs,readingMs,...mode});
            const r=player.simulate(trace,prefs);
            assert.equal(r.changed,0);
            assert.equal(r.overrunMs,0);
            assert.equal(player.cardAt(r,r.total),null);
            for(const [i,c] of r.spoken.entries()){
              assert.equal(player.assess(c.form,prefs).reason,null);
              assert.equal(player.assess(c.review,prefs).reason,null);
              if(mode.onlyResults)assert.equal(c.action,"result");
              const next=r.spoken[i+1]?.start??Infinity;
              const fullEnd=c.start+(c.sampleMs??player.duration(c.form,r.rate));
              const normal=Math.max(c.start+(readingMs??cfg.minimumMs[r.band.id]),fullEnd+cfg.afterSpeechMs);
              assert.equal(c.clearUntil,r.policy.adaptive?Math.min(next,normal):normal);
              assert.equal(c.end,Math.min(fullEnd,c.clearUntil));
              assert.equal(Boolean(c.interrupted),next<normal);
              assert.equal(Boolean(c.voiceInterrupted),next<fullEnd);
              if(c.interrupted)assert.ok(next-c.start>=cfg.switchGuardMs);
              assert.equal(c.cardUntil,Math.min(c.clearUntil+cfg.fadeMs,r.spoken[i+1]?.start??Infinity));
              assert.ok(c.start<c.contextUntil && c.contextUntil<=c.cardUntil);
              assert.ok(r.total>=c.cardUntil);
              if(i){
                assert.ok(c.start>=r.spoken[i-1].cardUntil);
                if(!r.policy.follow)assert.ok(c.start-r.spoken[i-1].start>=r.policy.gapMs);
              }
              if(r.policy.follow){
                const prior=r.spoken.slice(0,i).findLast(old=>old.form.words===c.form.words);
                if(c.retry)assert.ok(r.policy.adaptive && prior.voiceInterrupted && !prior.retry &&
                                    c.start-prior.start>=r.band.repeatMs && c.event.fact!=="PICKUP");
                else if(prior)assert.ok(c.start-prior.start>=cfg.followRepeatMs);
              }else if(i>=cfg.maxPerMinute)assert.ok(c.start-r.spoken[i-cfg.maxPerMinute].start>=60000);
              assert.equal(player.cardAt(r,c.start).row,c);
              if(c.end<c.cardUntil)assert.equal(player.cardAt(r,c.end).syllable,-1);
              assert.equal(player.cardAt(r,c.cardUntil-1).row,c);
            }
          }
        }
      }
    }
  }
});

test("all reviewed traces respect the language, duration and spacing limits",{
  skip:!fs.existsSync(bundle) && "Run tools/hsk_review.py with the local HSK directory for the data sweep"
},()=>{
  const data=JSON.parse(fs.readFileSync(bundle,"utf8"));
  const policy=createListening(data);
  assert.deepEqual(data.listening.bands,source.bands);
  assert.deepEqual(data.listening.traces,source.traces);
  for(const trace of data.listening.traces){
    for(let level=1;level<=policy.levels.length;level++){
      for(const rate of [null,0,1,2]){
        for(let mask=0;mask<16;mask++){
          const allow={everyday:Boolean(mask&1),game:Boolean(mask&2),visual:Boolean(mask&4),action:Boolean(mask&8)};
          let baseline;
          for(const mode of [{},{compact:true},{onlyResults:true}]){
            const prefs=settings(level,{rate,allow,...mode});
            const result=policy.simulate(trace,prefs);
            baseline??=result;
            if(mode.compact){
              const slots=r=>r.spoken.map(l=>[l.index,l.start,l.restUntil]);
              assert.deepEqual(slots(result),slots(baseline));
              assert.equal(result.total,baseline.total);
              assert.ok(result.overrunMs<=baseline.overrunMs);
              assert.ok(result.changed<=baseline.changed);
            }
            let ready=0;
            assert.equal(result.lines.length,trace.steps.length);
            for(const row of result.lines){
              if(row.review)assert.equal(policy.assess(row.review,prefs).reason,null);
              if(["before","unconfirmed","cancel","manual","unstable","process","level","extensions"].includes(row.reason)){
                assert.equal(row.review,undefined);
              }
            }
            for(const cue of result.spoken){
              assert.equal(policy.assess(cue.form,prefs).reason,null);
              assert.ok(cue.at>=ready);
              assert.ok(cue.start>=cue.at && cue.start<cue.visibleUntil && cue.visibleUntil<=cue.end);
              assert.equal(cue.end-cue.start,policy.duration(cue.form,result.rate));
              assert.ok(policy.length(cue.form)<=result.band.maxSyllables);
              assert.ok(cue.newWords<=1);
              assert.ok(cue.action!=="manual");
              if(mode.onlyResults)assert.equal(cue.action,"result");
              if(cue.earlyAction)assert.ok(allow.action && cue.form.actionLevel>level);
              if(mode.compact && cue.useMs && cue.end-cue.at>cue.useMs){
                assert.equal(result.rate,2.5);
                assert.ok(["吃 胡萝卜","吃 金苹果"].includes(cue.form.words));
                assert.equal(cue.end-cue.at-cue.useMs,result.band.settleMs);
              }
              if(cue.format){
                assert.ok(mode.compact);
                assert.equal(baseline.lines[cue.index].form,cue.standard);
                assert.equal(cue.savedMs,policy.duration(cue.standard,result.rate)-(cue.end-cue.start));
                assert.equal(cue.restUntil,cue.end+cue.savedMs+result.band.restMs);
                if(cue.useMs){
                  assert.equal(cue.action,"ongoing");
                  assert.ok(cue.event.forms.includes(cue.review));
                  assert.equal(policy.choose(cue.event,prefs,true).form,cue.standard);
                }else{
                  if(cue.format==="result"){
                    const full=policy.lessonFor(cue.photo);
                    assert.equal(cue.action,"result");
                    assert.equal("我 "+cue.form.words,full.words);
                    assert.equal(cue.form.pinyin.toLowerCase(),full.pinyin.slice(3).toLowerCase());
                    assert.deepEqual(cue.form.units,full.units.slice(1));
                    assert.deepEqual(cue.form.grammar,full.grammar);
                    assert.equal(cue.form.action,full.action);
                    assert.ok(policy.duration(full,result.rate)>data.listening.resultCueMs);
                    assert.ok(cue.end-cue.start<=data.listening.resultCueMs);
                  }else assert.equal(cue.format,"sentence");
                  assert.equal(cue.review,cue.standard);
                  assert.ok(cue.form.note && cue.brief);
                  assert.equal(cue.form.fact,cue.event.fact);
                  assert.equal(cue.form.object,cue.event.subject);
                  assert.ok(!cue.event.forms.includes(cue.form));
                  if(cue.observation)assert.equal(cue.action,"result");
                }
              }
              ready=cue.restUntil;
            }
            assert.ok(result.total>=ready);
          }
        }
      }
    }
  }
  const quick=policy.simulate(source.traces[0],settings(1));
  assert.equal(quick.lines.length,14);
  assert.equal(quick.spoken.length,4);
  assert.equal(quick.changed,3);
  assert.equal(quick.overrunMs,1410);
  const compact=policy.simulate(source.traces[0],settings(1,{compact:true}));
  assert.deepEqual(compact.spoken.map(l=>l.form.words),["吃 苹果","吃 面包","喝 奶","吃 胡萝卜"]);
  assert.equal(compact.overrunMs,0);
  assert.equal(compact.spoken.reduce((n,r)=>n+r.savedMs,0),3200);
  const results=policy.simulate(source.traces[0],settings(1,{onlyResults:true}));
  assert.deepEqual(results.spoken.map(l=>l.form.words),["我 吃 完 苹果 了","我 打开 了 门"]);
  assert.ok(results.spoken[0].brief);
  const cancelled=policy.simulate(source.traces[1],settings(1,{onlyResults:true}));
  assert.equal(cancelled.spoken.length,0);
  const interrupted=policy.simulate(source.traces[1],settings(1,{compact:true}));
  assert.equal(interrupted.overrunMs,480);
  assert.equal(interrupted.changed,1);
});

test("a pickup requires direct evidence and retains the player's verb at every level",{
  skip:!fs.existsSync(bundle) && "Run tools/hsk_review.py for reviewed scene data"
},()=>{
  const data=JSON.parse(fs.readFileSync(bundle,"utf8"));
  const policy=createListening(data), trace=source.traces.find(t=>t.id==="changes");
  const sequence=(level,extra={})=>policy.simulate(trace,settings(level,{compact:true,...extra}));
  const captions=r=>r.spoken.map(l=>l.form.words);
  const doors=["我 打开 了 门","我 关 上 了 门"];
  const wool="捡 到 了 羊毛", wood="捡 到 了 木头";
  assert.deepEqual(captions(sequence(1)),[...doors,wood]);
  assert.deepEqual(captions(sequence(1,{allow:{visual:false,everyday:true,action:true}})),[]);
  assert.deepEqual(captions(sequence(1,{known:new Set(["羊毛"])})),[...doors,wool,wood]);
  assert.deepEqual(captions(sequence(2)),[...doors,"打开 了 箱子",wood]);
  assert.deepEqual(captions(sequence(3,{allow:{...settings(3).allow,action:false}})),[...doors,"打开 了 箱子"]);
  const short=sequence(3), normal=sequence(3,{compact:false});
  assert.deepEqual(captions(short),[...doors,"打开 了 箱子",wool,wood]);
  assert.deepEqual(captions(normal),[...doors,"我 打开 了 箱子","我 "+wool,"我 "+wood]);
  assert.deepEqual(short.spoken.map(c=>c.review.words),captions(normal));
  assert.deepEqual(normal.spoken.map(c=>c.index),[1,3,5,7,9]);
  assert.equal(normal.changed,2);
  assert.equal(normal.overrunMs,800);
  assert.equal(short.changed,0);
  assert.equal(short.overrunMs,0);
  for(const row of short.lines.filter(r=>r.index%2===0)){
    assert.equal(row.reason,"before");
    assert.equal(row.action,"before");
    assert.equal(row.frame,row.event.before);
    assert.equal(row.review,undefined);
    const target=data.listening.beforeTargets[row.frame];
    assert.equal(target.object,row.event.subject);
    assert.equal(target.words.length,target.pinyin.split(" ").length);
    const [left,top,width,height]=target.box;
    assert.ok(left>=0 && width>0 && left+width<=100);
    assert.ok(top>=0 && height>0 && top+height<=100);
  }
  assert.throws(()=>policy.simulate({steps:[[0,"bite","before"]]},settings(3)),/starting view/);
  assert.deepEqual(captions(sequence(5)),[...doors,"我 打开 了 箱子","我 "+wool,"我 "+wood]);
  assert.deepEqual(captions(sequence(4,{known:new Set(["羊毛","木头"])})).slice(-2),
    ["我 "+wool,"我 "+wood]);
  assert.equal(captions(sequence(4,{known:new Set(["羊毛"]),compact:false})).at(-2),"我 捡 到 了 白色 羊毛");
  assert.equal(captions(sequence(5,{allow:{...settings(5).allow,game:false}})).at(-1),"我 "+wood);
  for(const [id,noun] of [["log","橡木原木"],["fleeced","白色羊毛"]]){
    const form=data.listening.observations[id];
    assert.equal(form.exact.words.replaceAll(" ",""),"我捡到了"+noun);
    assert.equal(form.exact.noun,noun);
    for(const f of policy.namesFor(id)){
      assert.match(f.pinyin,/^Wǒ jiǎn dào le /);
      assert.match(f.english,/^I picked up /);
      assert.equal(f.words.replaceAll(" ","").length,f.pinyin.split(" ").length);
    }
  }
  for(const [id,bad] of [
    ["log",{count:0}],["log",{count:-1}],["log",{count:0.5}],["log",{inInventory:"item/minecraft:apple"}],
    ["log",{pickedUpByPlayer:null}],["fleeced",{pickedUpByPlayer:"item/minecraft:oak_log"}],
    ["fleeced",{count:0}],["opened",{wasOpen:true}],["closed",{open:true}],
    ["box-open",{playerInteracted:false}]
  ]){
    const changed=structuredClone(data);
    const event=changed.chapters.flatMap(ch=>ch.lines).find(e=>e.photo===id);
    Object.assign(event.observed,bad);
    for(const mode of [{},{onlyResults:true},{compact:true}]){
      const attempt=createListening(changed).simulate({steps:[[0,id]]},settings(6,mode));
      assert.equal(attempt.spoken.length,0);
      assert.equal(attempt.lines[0].reason,"unconfirmed");
      assert.equal(attempt.lines[0].review,undefined);
    }
  }
});

test("the scene and timeline teach the same verified action with a graded noun",{
  skip:!fs.existsSync(bundle) && "Run tools/hsk_review.py for reviewed scene data"
},()=>{
  const data=JSON.parse(fs.readFileSync(bundle,"utf8"));
  const policy=createListening(data), trace=source.traces.find(t=>t.id==="verbs");
  const scenes=data.chapters.flatMap(ch=>ch.lines);
  const get=photo=>scenes.find(e=>e.photo===photo);
  const actual=policy.simulate(trace,settings(3)).spoken;
  assert.deepEqual(actual.map(r=>r.form.words),["我 剪 下 了 羊毛","我 捡 到 了 羊毛","我 在 砍 木头","我 捡 到 了 木头"]);
  assert.deepEqual(actual.slice(0,2).map(r=>r.form.pinyin),["Wǒ jiǎn xià le yáng máo","Wǒ jiǎn dào le yáng máo"]);
  assert.ok(actual.every(r=>r.end===r.visibleUntil));
  const fast=policy.simulate(source.traces.find(t=>t.id==="materials"),settings(3));
  assert.equal(fast.lines[2].photo,"fleeced");
  assert.equal(fast.lines[2].reason,"rest");
  assert.equal(fast.spoken[0].restUntil-fast.lines[2].at,150);
  assert.deepEqual(fast.spoken.map(r=>r.photo),["shorn","cut","log"]);
  for(const row of actual){
    assert.equal(policy.studyChoice(row.event,settings(3,{compact:true})).form,row.form);
    assert.equal(row.earlyAction,true);
    assert.equal(policy.studyChoice(row.event,settings(3,{allow:{...settings(3).allow,action:false}})).reason,"level");
  }
  assert.equal(policy.studyChoice(get("eaten"),settings(1)).form.words,"我 吃 完 苹果 了");
  assert.equal(policy.studyChoice(get("cut"),settings(1)).form.actionLevel,6);
  assert.equal(policy.studyChoice(get("log"),settings(1)).form.actionLevel,5);
  assert.equal(policy.studyChoice(get("log"),settings(4)).form.noun,"木头");
  assert.equal(policy.studyChoice(get("log"),settings(4,{known:new Set(["木头"])})).form.noun,"木头");
  assert.equal(policy.studyChoice(get("log"),settings(5)).form.words,"我 把 木头 捡 起来 了");
  assert.equal(policy.studyChoice(get("cut"),settings(6)).form.words,"我 在 用 斧头 砍 木头");
  const {pickedUpByPlayer,...inventory}=get("log").observed;
  assert.equal(policy.studyChoice({...get("log"),observed:inventory},settings(7)).reason,"unconfirmed");
  assert.equal(policy.studyChoice({...get("log"),photo:"unknown"},settings(7)).reason,"unconfirmed");
});

test("familiar wood supports transferable patterns without requiring a technical noun",{
  skip:!fs.existsSync(bundle) && "Run tools/hsk_review.py for reviewed scene data"
},()=>{
  const data=JSON.parse(fs.readFileSync(bundle,"utf8"));
  const policy=createListening(data), trace={steps:[[0,"cut"],[4500,"log"]]};
  for(let level=1;level<=6;level++){
    for(const known of [new Set(),new Set(["木头"]),new Set(["木头","原木","橡木原木","斧头"])]){
      for(const game of [false,true]){
        const prefs=settings(level,{known,allow:{...settings(level).allow,game}});
        const full=policy.simulate(trace,prefs), brief=policy.simulate(trace,{...prefs,compact:true});
        assert.deepEqual(full.spoken.map(l=>l.form.words),[
          level>=6?"我 在 用 斧头 砍 木头":"我 在 砍 木头",
          level>=5?"我 把 木头 捡 起来 了":"我 捡 到 了 木头"
        ]);
        assert.deepEqual(brief.spoken.map(l=>l.form.words),["我 在 砍 木头",level<=3?"捡 到 了 木头":"我 捡 到 了 木头"]);
        for(const row of full.spoken){
          assert.equal(policy.studyChoice(row.event,prefs).form,row.form);
          assert.ok(!row.form.words.includes("原木"));
          assert.ok(!row.form.english.includes("log"));
        }
      }
    }
  }
  const noExtras=settings(6,{allow:{...settings(6).allow,everyday:false}});
  assert.equal(policy.simulate(trace,noExtras).spoken[0].form.words,"我 在 砍 木头");
  for(const compact of [false,true]){
    assert.deepEqual(policy.simulate(trace,settings(7,{compact})).spoken.map(l=>l.form.words),
      ["我 在 砍 原木","我 捡 到 了 原木"]);
  }
  for(const name of ["log","cut"]){
    const form=policy.lessonFor(name).recognition;
    assert.equal(policy.assess(form,settings(6,{known:new Set(["原木"])})).reason,"manual");
    assert.equal(policy.assess(form,settings(7)).reason,null);
  }
});

test("the same pickup pattern can be practised on two independently confirmed objects",{
  skip:!fs.existsSync(bundle) && "Run tools/hsk_review.py for reviewed scene data"
},()=>{
  const data=JSON.parse(fs.readFileSync(bundle,"utf8"));
  const policy=createListening(data), trace={steps:[[0,"fleeced"],[4500,"log"]]};
  for(const level of [3,4,5,6]){
    const prefs=settings(level);
    const [wool,wood]=policy.simulate(trace,prefs).spoken;
    assert.deepEqual([wool.form.words,wood.form.words],["羊毛","木头"].map(noun=>
      level>=5?"我 把 "+noun+" 捡 起来 了":"我 捡 到 了 "+noun));
    for(const [a,b] of [[wood,wool],[wool,wood]]){
      const pair=policy.practiceLinks(a.event,a.form,prefs).object;
      assert.equal(pair.event,b.event);
      assert.equal(pair.form,b.form);
      assert.equal(policy.studyChoice(b.event,prefs).form,b.form);
      assert.equal(policy.practiceLinks(a.event,policy.lessonFor(a.photo).exact,prefs).object,undefined);
      if(level>=5)assert.equal(policy.length(b.form),8);
    }
  }
  const [wool,wood]=policy.simulate(trace,settings(6)).spoken;
  for(const level of [5,6]){
    const prefs=settings(level,{known:new Set(["羊毛","白色羊毛"])});
    const short=policy.simulate(trace,{...prefs,compact:true}).spoken;
    assert.deepEqual(short.map(l=>l.form.words),["我 捡 到 了 羊毛","我 捡 到 了 木头"]);
    assert.deepEqual(short.map(l=>l.review.words),[wool.form.words,wood.form.words]);
  }
  const noExtras=settings(6,{allow:{...settings(6).allow,everyday:false}});
  assert.equal(policy.practiceLinks(wood.event,wood.form,noExtras).object,undefined);
  assert.equal(policy.practiceLinks(wood.event,wood.form,settings(4)).object,undefined);
  wool.event.observed.count=0;
  assert.equal(policy.practiceLinks(wood.event,wood.form,settings(6)).object,undefined);
  assert.equal(policy.practiceLinks(wool.event,wool.form,settings(6)).object,undefined);
});

test("changing a name leaves the chosen verb, syntax, aspect and other syllables intact",{
  skip:!fs.existsSync(bundle) && "Run tools/hsk_review.py for reviewed scene data"
},()=>{
  const data=JSON.parse(fs.readFileSync(bundle,"utf8"));
  const policy=createListening(data);
  const names={
    opened:["门","木门","云杉木门"],closed:["门","木门","云杉木门"],
    fleeced:["羊毛","白色羊毛"],cut:["木头","原木","橡木原木"],log:["木头","原木","橡木原木"]
  };
  for(const e of data.chapters.flatMap(ch=>ch.lines)){
    const expected=names[e.photo]??[];
    assert.deepEqual(policy.namesFor(e.photo).map(f=>f.noun),expected);
    if(!expected.length)continue;
    for(const form of [policy.lessonFor(e.photo),...e.forms]){
      const options=policy.namesFor(e.photo,form);
      assert.deepEqual(options.map(f=>f.noun),expected);
      const old=expected.find(n=>form.words.split(" ").includes(n));
      const plain=form.words.replaceAll(" ","");
      const index=plain.indexOf(old);
      assert.ok(index>=0);
      for(const f of options){
        const syllables=form.pinyin.split(" ");
        syllables.splice(index,old.length,...data.listening.visualTerms[f.noun].pinyin.split(" "));
        assert.deepEqual(f.pinyin.split(" "),syllables);
        assert.equal(f.words.replaceAll(" ",""),plain.replace(old,f.noun));
        assert.deepEqual(f.grammar,form.grammar);
        assert.ok(f.english.includes(data.listening.visualTerms[f.noun].english));
        assert.equal(f.english.includes("with an axe"),form.english.includes("with an axe"));
        assert.deepEqual(policy.namesFor(e.photo,f).map(g=>g.words),options.map(g=>g.words));
        if(f.manualOnly)assert.equal(policy.assess(f,settings(7)).reason,"manual");
      }
    }
  }
});

test("the food exercise preserves precise objects and chooses full sentences when possible",{
  skip:!fs.existsSync(bundle) && "Run tools/hsk_review.py for reviewed scene data"
},()=>{
  const data=JSON.parse(fs.readFileSync(bundle,"utf8"));
  const policy=createListening(data), trace=source.traces.find(t=>t.id==="foods");
  const food=(level,extra={})=>policy.simulate(trace,settings(level,{compact:true,...extra}));
  const baseline=food(1,{compact:false});
  assert.equal(baseline.spoken.length,6);
  assert.equal(baseline.changed,6);
  assert.equal(baseline.overrunMs,4240);
  const beginner=food(1);
  assert.deepEqual(beginner.spoken.map(row=>row.form.words),
    ["吃 苹果","吃 面包","吃 胡萝卜","吃 牛排","吃 金苹果","喝 奶"]);
  assert.deepEqual(beginner.spoken.map(row=>row.review.words),
    ["我 在 吃 苹果","我 在 吃 面包","我 在 吃 胡萝卜","我 在 吃 牛排","我 在 吃 金苹果","我 在 喝 奶"]);
  assert.deepEqual(beginner.spoken.map(row=>row.useMs-(row.end-row.at)),[160,160,-240,160,-240,560]);
  assert.equal(beginner.changed,2);
  assert.equal(beginner.overrunMs,480);
  assert.deepEqual(food(4).spoken.map(row=>row.form.words),
    ["吃 苹果","吃 面包","吃 胡萝卜","吃 牛排","吃 金苹果","我 在 喝 奶"]);
  assert.equal(food(7).spoken[0].form.words,"我 在 吃 苹果");
  assert.equal(food(1,{rate:1}).spoken[4].form.words,"吃 金苹果");
  assert.equal(food(6,{rate:0}).spoken[4].form.words,"吃 金苹果");
  const core=food(1,{allow:{everyday:false,game:false}});
  assert.deepEqual(core.spoken.map(r=>r.photo),["bite","bread"]);
  assert.equal(food(3,{onlyResults:true}).spoken.length,0);
  for(const row of beginner.spoken){
    const phrase=data.listening.foodPhrases[row.photo];
    assert.equal(phrase.grammar[0],"1.30");
    assert.equal(phrase.grammarMax,1);
    assert.equal(phrase.ticks,32);
    assert.equal(phrase.useMs,1600);
    assert.equal(row.form.pinyin.split(" ").length,[...row.form.words.replaceAll(" ","")].length);
    assert.equal(phrase.pinyin,row.review.pinyin.slice("Wǒ zài ".length));
    assert.equal("I’m "+phrase.english+".",row.review.english);
  }
});
