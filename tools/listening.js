/* Scheduling is a pure function of observed events and preferences.
   All times are simulated milliseconds. Nothing plays audio or writes to the game. */
function createListening(model){
  const {bands,timing,shortForms,foodPhrases={},resultCues={},resultCueMs,observations={}}=model.listening;
  const levels=bands.flatMap(b=>b.levels);
  const events=new Map(model.chapters.flatMap(c=>c.lines).map(e=>[e.photo,e]));
  const kind=new Map(Object.entries(timing).flatMap(([k,ids])=>ids.map(id=>[id,k])));
  const immersion=model.listening.immersion;
  const activity=new Map(Object.entries(immersion?.activities??{}).flatMap(([k,ids])=>ids.map(id=>[id,k])));
  const rank=value=>{
    const index=levels.indexOf(String(value));
    if(index<0)throw new Error("Unrecognized HSK band "+value);
    return index+1;
  };
  const display=n=>levels[n-1].replace("-","–");
  const bandIndex=level=>bands.findIndex(b=>b.levels.includes(levels[level-1]));
  const profile=level=>bands[bandIndex(level)];
  const rateFor=settings=>bands[settings.rate??bandIndex(settings.level)].rate;
  const length=form=>form.pinyin.split(" ").length;
  const duration=(form,rate)=>Math.ceil(1000*length(form)/rate);
  const formLevel=form=>Math.max(form.wordMax?rank(form.wordMax):0,form.grammarMax);
  const lessonFor=photo=>observations[photo]??shortForms[photo];
  function namesFor(photo,selected){
    const lesson=lessonFor(photo);
    if(!lesson?.exact)return [];
    const frame=selected?.sourceWords??selected?.words;
    const alternatives=lesson.comparisons?.[frame];
    if(alternatives)return alternatives;
    const forms=[lesson,lesson.specific,lesson.recognition,lesson.exact].filter(Boolean);
    return forms.filter((f,i)=>forms.findIndex(g=>g.noun===f.noun)===i);
  }

  function assess(form,settings){
    const {level,known,allow}=settings;
    const unfamiliar=new Set();
    if(form.manualOnly || (form.recognitionOnly && level<form.introduceAt))return {reason:"manual"};
    // Only the reviewed action and its own result complement may come early.
    // The rest of the grammar, including 把, keeps its original threshold.
    const earlyAction=Boolean(allow.action && form.actionLevel>level);
    if((earlyAction?form.baseGrammarMax:form.grammarMax)>level)return {reason:"level"};
    if(form.introduceAt>level && !known.has(form.noun))return {reason:"level"};
    if(form.prior && !known.has(form.noun)){
      for(const [prior,min] of Object.entries(form.prior)){
        if(!known.has(prior) && (!min || min>level))return {reason:"level"};
      }
    }
    for(const unit of form.units){
      const word=unit.word;
      if(unit.level){
        if(rank(unit.level)<=level)continue;
        if(earlyAction && form.action.split(" ").includes(word))continue;
        // A single previously reviewed, visible noun may be introduced early.
        if(word!==form.visual)return {reason:"level"};
        if(!known.has(word) && !allow.visual)return {reason:"extensions"};
        if(!known.has(word))unfamiliar.add(word);
      }else if(!known.has(word)){
        const category=unit.category??model.extensions[word]?.category;
        if(!category || !allow[category])return {reason:"extensions"};
        unfamiliar.add(word);
      }
    }
    if(unfamiliar.size>1)return {reason:"extensions"};
    return {reason:null,newWords:unfamiliar.size,earlyAction};
  }

  function confirmed(event,observation){
    const seen=event.observed;
    if(!seen || observation.object!==event.subject || event.fact!==observation.fact)return false;
    if(event.fact==="PICKUP"){
      return observation.requires==="pickup" && seen.pickedUpByPlayer===event.subject &&
        seen.inInventory===event.subject && Number.isInteger(seen.count) && seen.count>0;
    }
    return seen.playerInteracted===true &&
      ((observation.requires==="open" && seen.wasOpen===false && seen.open===true) ||
       (observation.requires==="close" && seen.wasOpen===true && seen.open===false));
  }

  function order(a,b,level){
    const burden=a.newWords-b.newWords;
    if(burden)return burden;
    const x=a.form,y=b.form;
    if(bandIndex(level)===0){
      return x.grammarMax-y.grammarMax || length(x)-length(y) || formLevel(x)-formLevel(y);
    }
    return formLevel(y)-formLevel(x) || y.grammarMax-x.grammarMax || length(x)-length(y);
  }

  // The study page can show any in-range sentence on demand. Live-style cues
  // have a separate length limit and may use a less detailed observation.
  function choose(event,settings,practice=false){
    const limit=profile(settings.level).maxSyllables;
    const observation=observations[event.photo];
    if((event.fact==="PICKUP" || observation) && (!observation || !confirmed(event,observation))){
      return {reason:"unconfirmed"};
    }
    const candidates=event.forms.map(form=>({form,brief:false}));
    const lesson=lessonFor(event.photo);
    if(!practice && lesson){
      const base={brief:true,observation:Boolean(observation)};
      if(lesson.recognition && bandIndex(settings.level)===2)candidates.push({...base,form:lesson.recognition});
      if(lesson.specific && bandIndex(settings.level)>0)candidates.push({...base,form:lesson.specific});
      candidates.push({...base,form:lesson});
    }
    const reviewed=candidates.map(c=>({...c,...assess(c.form,settings)}));
    const fits=reviewed.filter(c=>!c.reason);
    if(!fits.length)return {reason:reviewed.some(c=>c.reason==="extensions")?"extensions":"level"};
    const short=fits.filter(c=>length(c.form)<=limit);
    const pool=short.length?short:practice?fits:[];
    if(!pool.length)return {reason:"long"};
    // At intermediate level an approved pattern can build on a familiar noun.
    // It must pass the same grammar, vocabulary and timing checks as every line.
    const pattern=bandIndex(settings.level)===1 && pool.find(c=>c.form.words===lesson?.intermediate);
    const simple=(pattern && pool.find(c=>c.form===lesson)) || pool.find(c=>c.brief);
    const preferName=simple && (simple.form===lesson.recognition ||
      (observation && (event.fact==="PICKUP" || simple.form===lesson.specific)));
    const choice=pattern || (preferName && simple) || pool.filter(c=>!c.brief)
      .sort((a,b)=>order(a,b,settings.level))[0] || simple;
    if(practice || !settings.compact || settings.onlyResults)return choice;
    // The target duration is a design choice, not a prediction of the next
    // action. The shorter line must come from the same eligible full sentence.
    const cue=resultCues[event.photo];
    const brief=(bandIndex(settings.level)<2 && pool.find(c=>c.form===lesson)) || simple;
    if(cue && brief && brief.form===lesson && kind.get(event.photo)==="result" &&
        cue.fact===event.fact && cue.object===event.subject && lesson.words==="我 "+cue.words &&
        duration(lesson,rateFor(settings))>resultCueMs && duration(cue,rateFor(settings))<=resultCueMs &&
        !assess(cue,settings).reason){
      return {...brief,form:cue,format:"result",whole:choice.form,standard:choice.form};
    }
    if(brief && length(brief.form)<length(choice.form)){
      return {...brief,format:"sentence",whole:choice.form,standard:choice.form};
    }
    // A compact cue can only replace an eligible sentence. The default item
    // duration is a planning limit, never evidence of a successful finish.
    const phrase=foodPhrases[event.photo];
    if(kind.get(event.photo)!=="ongoing" || !phrase)return choice;
    const available=phrase.useMs-profile(settings.level).settleMs;
    const fitsTime=form=>duration(form,rateFor(settings))<=available;
    if(fitsTime(choice.form))return choice;
    const whole=event.forms.find(f=>f.words==="我 在 "+phrase.words);
    if(!whole || phrase.fact!==event.fact)throw new Error("Unpaired phrase "+event.photo);
    if(assess(whole,settings).reason)return {reason:"level"};
    // A standalone label loses the action. Report a small overrun instead of
    // deleting the verb or substituting a different food to meet the estimate.
    const form=fitsTime(whole)?whole:phrase;
    const review=assess(form,settings);
    return review.reason?review:{...review,form,format:form===phrase?"phrase":"sentence",whole,standard:choice.form};
  }

  // Start the still and the timeline with the same graded sentence. A still
  // also supports longer, explicitly chosen forms and never starts on a fragment.
  function studyChoice(event,settings){
    if(lessonFor(event.photo)){
      const choice=choose(event,{...settings,compact:false,onlyResults:false});
      if(choice.form || choice.reason==="unconfirmed")return choice;
    }
    return choose(event,settings,true);
  }

  // Match only authored examples. Switching scenes never creates a new fact
  // or transfers the eligibility of one sentence to another.
  function practiceLinks(event,form,settings){
    const choices={};
    const safe=e=>{
      const observed=observations[e.photo];
      if(observed)return confirmed(e,observed);
      const food=foodPhrases[e.photo];
      if(food)return e.fact===food.fact && food.object===(e.subject??"item/"+e.item);
      return e.fact==="HOLD" && e.kind==="manual";
    };
    const forms=e=>[...e.forms,observations[e.photo]].filter(Boolean);
    if(!safe(event) || !forms(event).includes(form) || assess(form,settings).reason)return choices;
    for(const {change,patterns,slots} of model.listening.practiceGroups??[]){
      const ids=Object.keys(slots),start=ids.indexOf(event.photo);
      if(start<0)continue;
      const frame=patterns.find(p=>p.replace("□",slots[event.photo])===form.words);
      if(!frame)continue;
      for(let n=1;n<ids.length;n++){
        const key=ids[(start+n)%ids.length],other=events.get(key);
        if(!other || !safe(other))continue;
        if(change==="action" && event.subject!==other.subject)continue;
        const words=frame.replace("□",slots[key]);
        const match=forms(other).find(f=>f.words===words && !assess(f,settings).reason);
        if(match){
          choices[change]={event:other,form:match};
          break;
        }
      }
    }
    return choices;
  }

  function readingPolicy(settings){
    if(settings.density!=="immersive")return null;
    const gapMs=settings.gapMs??immersion.gapMs;
    const minimumMs=settings.readingMs??immersion.minimumMs[profile(settings.level).id];
    if(!immersion.gapOptionsMs.includes(gapMs) ||
       (settings.readingMs!=null && !immersion.readingOptionsMs.includes(minimumMs))){
      throw new Error("Unrecognized immersion settings");
    }
    const follow=profile(settings.level).id!=="advanced" && settings.gapMs==null;
    return {...immersion,gapMs,minimumMs,follow,adaptive:follow && settings.readingMs==null};
  }

  // Keep the timing of the words, the lifetime of the card and the time
  // the action is still current separate. No state is mutated when seeking.
  function cardAt(run,ms){
    const row=run.spoken.findLast(line=>line.start<=ms);
    if(!row || ms>=row.cardUntil)return null;
    return {
      row,previous:ms>=row.contextUntil,
      syllable:ms<row.end?Math.floor((ms-row.start)*(row.sampleMs?length(row.form)/row.sampleMs:run.rate/1000)):-1,
      opacity:ms<row.clearUntil?1:(row.cardUntil-ms)/(row.cardUntil-row.clearUntil)
    };
  }

  function simulate(trace,settings){
    const band=profile(settings.level), rate=rateFor(settings);
    const policy=readingPolicy(settings),onDemand=settings.density==="manual";
    const lastActivity=new Map();
    const recent=new Map(),lines=[],spoken=[];
    if(trace.steps[0]?.[0]!==0)throw new Error("A sequence must start at zero");
    let free=0,restUntil=0,previous=null,pending=null,processStart=null,handoff=null;
    // At most one confirmed action can take over. When an observation coincides
    // with its deadline, process the observation first so a release wins.
    function advance(before){
      if(handoff && handoff.due<before){
        // Same budget as NarrationScheduler.finishAt. Measure a short sentence
        // from speech onset, and protect the final word of a longer reading.
        const last=spoken.at(-1);
        const deadline=Math.max(last.start+2500,handoff.due+500);
        if(last.end<=deadline)last.finishAt??=Math.min(last.end+250,deadline);
        handoff.due=Math.max(handoff.due,last.finishAt??0);
        if(handoff.due>=before)return;
        const {row,due,candidate,topic,earlier}=handoff;
        handoff=null;
        speak(row,due,candidate,topic);
        if(earlier)row.contextUntil=due;
      }
    }
    // Only the current action may wait for confirmation. No future event or
    // duration of the current shot is available when choosing the wording.
    function confirm(row,start){
      advance(start);
      // The learner can take as long as needed for an on-demand sentence.
      // Still require the same verified event and vocabulary permissions.
      const candidate=onDemand?studyChoice(row.event,{...settings,onlyResults:false,compact:false}):choose(row.event,settings);
      if(!candidate.reason)row.review=candidate.whole??candidate.form;
      if(onDemand){row.reason=candidate.reason??"onDemand";return}
      const topic=policy?.follow?candidate.form?.words.replaceAll(" ",""):activity.get(row.photo);
      if(policy){
        const direct=row.event.fact!=="PICKUP";
        if(direct && handoff && candidate.reason!=="unconfirmed")handoff=null;
        if(candidate.reason){row.reason=candidate.reason;return}
        if(policy.waitForResult[row.photo] || (policy.follow && row.event.fact?.startsWith("EAT_"))){
          row.reason="waitResult";return;
        }
        const last=spoken.at(-1);
        const seen=lastActivity.get(topic);
        if(policy.follow){
          if(seen && start-seen.start<policy.followRepeatMs){
            if(!policy.adaptive || !direct || !seen.voiceInterrupted || seen.retry ||
               start-seen.start<band.repeatMs || start<last.clearUntil){row.reason="sameWords";return}
            row.retry=true;
          }
          if(last && start<last.clearUntil){
            if(!policy.adaptive || !direct){row.reason="reading";return}
            const held=row.action==="ongoing";
            const due=Math.max(last.start+policy.switchGuardMs,start+(held?policy.holdCheckMs:0));
            row.reason="superseded";
            handoff={row,due,candidate,topic,held};
            return;
          }
        }else if(seen && row.at-(seen.lastAt??seen.at)<policy.repeatMs){
          lastActivity.set(topic,row);
          row.reason="activity";return;
        }
        if(!policy.follow){
          if(last && row.at<last.cardUntil){row.reason="reading";return}
          if(last && start-last.start<policy.gapMs){row.reason="spacing";return}
          const oldest=spoken.at(-policy.maxPerMinute);
          if(oldest && start-oldest.start<60000){row.reason="minuteLimit";return}
        }
      }
      if(!policy?.adaptive && row.at<free){row.reason="busy";return}
      if(!policy?.adaptive && row.at<restUntil){row.reason="rest";return}
      if(candidate.reason){row.reason=candidate.reason;return}
      speak(row,start,candidate,topic);
    }
    function speak(row,start,candidate,topic){
      // The reference take is specific to the exact wording and beginner speed.
      // Changing reading time must not change the duration of the voice itself.
      if(policy?.follow && band.id==="beginner" && rate===band.rate && trace.sampleSpeechMs?.[topic])
        row.sampleMs=trace.sampleSpeechMs[topic];
      const end=start+(row.sampleMs??duration(candidate.form,rate));
      free=end;
      // Spend the saved time on comprehension. A shorter prompt must not
      // make the next interruption arrive sooner than in sentence mode.
      const savedMs=candidate.standard?duration(candidate.standard,rate)-(end-start):0;
      const useMs=foodPhrases[row.photo]?.useMs;
      restUntil=end+savedMs+band.restMs;
      const contextEnd=trace.limitToUse && useMs?row.at+useMs:Infinity;
      const visibleUntil=policy?end:Math.min(end,contextEnd);
      const clearUntil=policy?Math.max(start+policy.minimumMs,end+policy.afterSpeechMs):visibleUntil;
      const cardUntil=clearUntil+(policy?.fadeMs??0);
      const contextUntil=Math.min(contextEnd,cardUntil);
      Object.assign(row,candidate,{reason:"speak",start,end,visibleUntil,restUntil,savedMs,useMs,
        clearUntil,cardUntil,contextUntil});
      const fading=spoken.at(-1);
      if(policy?.follow && fading && start<fading.cardUntil){
        if(start<fading.clearUntil){
          fading.interrupted=true;
          fading.voiceInterrupted=start<fading.end;
          fading.end=fading.visibleUntil=Math.min(start,fading.end);
          fading.clearUntil=start;
          fading.restUntil=Math.min(start,fading.restUntil);
        }
        fading.cardUntil=start;
        fading.contextUntil=Math.min(fading.contextUntil,start);
      }
      spoken.push(row);
      recent.set(row.photo,start);
      if(policy)lastActivity.set(topic,row);
    }
    for(const [index,[at,photo,phase]] of trace.steps.entries()){
      const event=events.get(photo);
      if(!event || !kind.has(photo))throw new Error("Unknown cue "+photo);
      if(!Number.isInteger(at) || (index && at<=lines.at(-1).at))throw new Error("Invalid cue time");
      if(phase==="before"){
        if(!event.before || !observations[photo])throw new Error("Unverified starting view");
      }else if(phase && (phase!=="cancel" || !event.cancel || previous!==photo)){
        throw new Error("No matching action to interrupt");
      }
      if(event.fact==="FINISH_EATING" && previous!=="bite"){
        throw new Error("No matching apple bite before completion");
      }
      const row={index,at,photo,event,frame:phase?event[phase]:photo,action:phase||kind.get(photo)};
      lines.push(row);
      const same=previous===photo && !phase;
      previous=phase?null:photo;
      if(pending){
        const due=pending.at+band.settleMs;
        if(at>due || (same && at===due)){
          confirm(pending,due);
          pending=null;
        }else if(!same){
          pending.reason="unstable";
          pending=null;
        }
      }
      advance(at);
      if(handoff && !same){
        // A new task has already started even if it is still settling. Never
        // introduce an old result over the opening frame of the new action.
        if(handoff.held || row.action==="ongoing")handoff=null;
        else handoff.earlier=true;
      }
      // The action can end before the learner finishes reading the card.
      const last=spoken.at(-1);
      if(last && !same && at<last.contextUntil){
        last.contextUntil=at;
        if(!policy)last.visibleUntil=last.clearUntil=last.cardUntil=at;
      }
      if(phase){row.reason=phase;continue}
      if(row.action==="manual"){
        if(onDemand && event.fact==="HOLD")confirm(row,at);
        else row.reason="manual";
        continue;
      }
      if(!onDemand && settings.onlyResults && row.action==="ongoing"){
        // A new direct action supersedes a pending result even when this
        // preview will not narrate its process. Never start a stale result.
        handoff=null;
        row.reason="process";continue;
      }
      // Recheck only when the trace actually observes the ongoing action again after reading.
      if(policy?.follow && same && row.action==="ongoing" && processStart.reason==="reading"
          && at>=spoken.at(-1).clearUntil){
        processStart=row;
        confirm(row,at);
        continue;
      }
      if((same && row.action==="ongoing") || (!policy && at-(recent.get(photo)??-Infinity)<band.repeatMs)){
        // A second observation can arrive before confirmation. Extend only
        // this process, without reviving an earlier activity of the same kind.
        if(policy)processStart.lastAt=at;
        row.reason="repeat";continue;
      }
      if(row.action==="ongoing")pending=processStart=row;
      else confirm(row,at);
    }
    // The preview holds the final still. The last cue has no observed next change.
    if(pending)confirm(pending,pending.at+band.settleMs);
    advance(Infinity);
    // Let the learner pause on any observation of the same confirmed action.
    // A cancelled or unconfirmed attempt never supplies a review sentence.
    for(let i=1;i<lines.length;i++){
      const row=lines[i],prior=lines[i-1];
      if(row.reason==="repeat" && row.action==="ongoing" && prior.photo===row.photo && prior.review){
        row.review=prior.review;
      }
    }
    const total=Math.max(lines.at(-1).at+3000,restUntil,spoken.at(-1)?.cardUntil??0);
    const changed=spoken.filter(line=>line.visibleUntil<line.end).length;
    const overrunMs=spoken.reduce((sum,line)=>sum+line.end-line.visibleUntil,0);
    const phraseCount=spoken.filter(line=>line.format==="phrase").length;
    return {band,rate,lines,spoken,total,changed,overrunMs,phraseCount,policy,onDemand};
  }
  return {bands,levels,rank,display,bandIndex,profile,rateFor,length,duration,
          formLevel,assess,choose,lessonFor,namesFor,studyChoice,practiceLinks,readingPolicy,cardAt,simulate};
}

if(typeof module!=="undefined")module.exports={createListening};
