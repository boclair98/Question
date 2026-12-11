import {e,icon,dialog,toast,busy,confirmDialog,empty,typeLabel,levelLabel,ratingLabel,formError} from '../ui.js';
import {createRecorder} from '../recording.js';
import {practiceStorageGeneration,readPracticeLocal as readLocal,putPracticeLocal,removePracticeLocal as removeLocal} from '../draft-storage.js';

const draftKey=(sessionId,answerId)=>`question.draft.${sessionId}.${answerId}`;
const clockKey=(sessionId,answerId)=>`question.clock.${sessionId}.${answerId}`;
const timeString=seconds=>{const s=Math.max(0,Math.ceil(seconds));return `${Math.floor(s/60)}:${String(s%60).padStart(2,'0')}`;};

export async function renderPractice(ctx,id,url){
  const signal=ctx.signal;
  const session=await ctx.api(`/api/practice-sessions/${encodeURIComponent(id)}`,{signal});signal.throwIfAborted();
  const storageGeneration=practiceStorageGeneration();
  if(session.status!=='active'){ctx.navigate(`/history/${encodeURIComponent(id)}`,{replace:true});return;}
  if(!session.items.length){ctx.root.innerHTML=empty('연습할 질문이 없어요.','준비 화면에서 다른 조건으로 다시 시작해주세요.',`<a class="button primary" href="/" data-route>연습 준비로 ${icon('arrow')}</a>`);return;}
  let current=Math.min(session.items.length-1,Math.max(0,url.searchParams.has('question')?Number(url.searchParams.get('question'))||0:session.items.findIndex(x=>x.status==='draft')));
  if(current<0)current=0;
  let disposed=false,interval=null,storageAvailable=true,questionView=0,voice=null;
  const total=session.readSeconds+session.answerSeconds;
  const records=session.items.map(answer=>{
    const restoredClock=readLocal(clockKey(id,answer.id));
    const spent=Math.max(answer.elapsedSeconds||0,restoredClock?.spent||0);
    return {server:answer,recording:session.recordings?.[answer.id],data:{answerText:answer.answerText||'',selfRating:answer.selfRating||'unrated',status:answer.status},revision:0,savedRevision:0,finishAction:0,saving:null,error:null,conflict:null,debounce:null,backup:readLocal(draftKey(id,answer.id)),
      clock:{spent,round:restoredClock?.round??Math.min(total,answer.elapsedSeconds||0),overtime:restoredClock?.overtime||session.mode==='free',running:false,last:0,started:spent>0||!!restoredClock?.started}};
  });
  const rec=()=>records[current];
  function clockStore(r){storageAvailable=putPracticeLocal(clockKey(id,r.server.id),{spent:r.clock.spent,round:r.clock.round,overtime:r.clock.overtime,started:r.clock.started},storageGeneration)&&storageAvailable;}
  function draftStore(r){storageAvailable=putPracticeLocal(draftKey(id,r.server.id),{...r.data,elapsedSeconds:Math.min(3600,Math.floor(r.clock.spent)),version:r.server.version,savedAt:new Date().toISOString()},storageGeneration)&&storageAvailable;}
  function readClock(r){
    if(!r.clock.running)return;
    const now=performance.now(),delta=Math.max(0,(now-r.clock.last)/1000);r.clock.last=now;
    r.clock.spent=Math.min(3600,r.clock.spent+delta);r.clock.round+=delta;
    if(session.mode==='timed'&&!r.clock.overtime&&r.clock.round>=total){r.clock.round=total;r.clock.running=false;markChanged(r);}
    if(r.clock.spent>=3600)r.clock.running=false;
    clockStore(r);
  }
  function pause(r,{saveNow=false}={}){
    readClock(r);const wasRunning=r.clock.running;r.clock.running=false;clockStore(r);
    if(wasRunning){markChanged(r,false);if(saveNow)save(r);}
    if(r===rec())drawClock();
  }
  function markChanged(r,auto=true){
    r.revision++;r.error=null;draftStore(r);drawSave(r);
    clearTimeout(r.debounce);
    if(auto&&!r.conflict)r.debounce=setTimeout(()=>save(r),850);
  }
  async function save(r){
    clearTimeout(r.debounce);
    if(r.conflict)return false;
    if(r.saving){await r.saving;if(r.revision>r.savedRevision&&!r.error&&!r.conflict)return save(r);return !r.error&&!r.conflict;}
    if(r.revision===r.savedRevision)return true;
    readClock(r);
    const revision=r.revision;
    const body={...r.data,elapsedSeconds:Math.min(3600,Math.floor(r.clock.spent)),version:r.server.version};
    r.error=null;
    r.saving=(async()=>{
      try{
        const updated=await ctx.api(`/api/practice-sessions/${encodeURIComponent(id)}/answers/${encodeURIComponent(r.server.id)}`,{method:'PUT',body});
        r.server=updated;r.savedRevision=revision;
        if(r.revision===revision)removeLocal(draftKey(id,r.server.id));else draftStore(r);
        r.error=null;
        return true;
      }catch(error){r.error=error;if(error.status===409&&error.current)r.conflict=error.current;draftStore(r);return false;}
      finally{r.saving=null;drawSave(r);drawMap();}
    })();
    drawSave(r);
    const success=await r.saving;
    if(success&&r.revision>r.savedRevision)return save(r);
    return success;
  }
  function drawSave(r){
    if(disposed||r!==rec())return;
    const el=ctx.root.querySelector('[data-save-state]');if(!el)return;
    el.className='save-state inline-status';
    if(r.conflict){el.classList.add('error');el.innerHTML='다른 곳에서 답변이 변경됐어요. 아래에서 저장할 내용을 선택해주세요.';drawConflict(r);return;}
    ctx.root.querySelector('[data-conflict]')?.replaceChildren();
    if(r.saving){el.innerHTML=`${icon('save')}메모 저장 중…`;return;}
    if(r.error){el.classList.add('error');el.innerHTML=`<span>${e(r.error.message)}</span><button type="button" data-retry-save>다시 저장</button>`;el.querySelector('button').onclick=()=>save(r);return;}
    if(r.revision>r.savedRevision){el.innerHTML=`<span>${storageAvailable?'이 탭에 초안 보관 · 아직 서버에 저장하지 않았어요':'아직 저장하지 않았어요. 이 화면을 유지해주세요.'}</span><button type="button" data-retry-save>지금 저장</button>`;el.querySelector('button').onclick=()=>save(r);return;}
    el.classList.add('saved');el.innerHTML=`${icon('check')}메모 저장됨`;
  }
  function drawConflict(r){
    const target=ctx.root.querySelector('[data-conflict]');if(!target||target.childElementCount)return;
    target.innerHTML=`<div class="conflict-box" role="alert"><strong>두 답변을 비교해주세요.</strong><p>입력 중인 답변을 보관했어요. 서버의 답변을 불러오거나, 현재 입력으로 덮어쓸 수 있어요.</p><details><summary>서버에 저장된 답변 보기</summary><pre>${e(r.conflict.answerText||'(텍스트 없이 답변 완료)')}</pre></details><div class="row"><button class="button secondary small" type="button" data-use-server>서버 답변 불러오기</button><button class="button primary small" type="button" data-keep-mine>현재 입력으로 저장</button></div></div>`;
    target.querySelector('[data-use-server]').onclick=()=>{
      r.server=r.conflict;r.data={answerText:r.server.answerText||'',selfRating:r.server.selfRating,status:r.server.status};r.conflict=null;r.error=null;r.revision++;r.savedRevision=r.revision;removeLocal(draftKey(id,r.server.id));r.backup=null;drawQuestion();toast('서버에 저장된 답변을 불러왔어요.');
    };
    target.querySelector('[data-keep-mine]').onclick=async event=>{
      r.server=r.conflict;r.conflict=null;r.error=null;r.revision++;target.replaceChildren();busy(event.currentTarget,true);await save(r);
    };
  }
  function drawMap(){
    if(disposed)return;const el=ctx.root.querySelector('[data-question-map]');if(!el)return;
    el.innerHTML=records.map((r,index)=>`<button type="button" data-index="${index}" data-status="${e(r.server.status)}" aria-label="${index+1}번 질문 ${r.server.status==='draft'?'작성 중':r.server.status==='answered'?'답변 완료':'건너뜀'}" aria-current="${index===current}"><span>${String(index+1).padStart(2,'0')}</span></button>`).join('');
    el.querySelectorAll('button').forEach(b=>b.onclick=()=>switchQuestion(Number(b.dataset.index)));
    const count=records.filter(r=>r.server.status!=='draft').length;
    ctx.root.querySelector('[data-progress-label]').textContent=`${count} / ${records.length}개 정리했어요`;
  }
  async function switchQuestion(index){
    if(index===current||index<0||index>=records.length)return;
    if(!allowLeave())return;
    const old=rec();pause(old);draftStoreIfDirty(old);save(old);
    current=index;ctx.replaceAddress(`/practice/${encodeURIComponent(id)}?question=${index}`);drawQuestion();drawMap();
    ctx.root.querySelector('[data-practice-title]').focus({preventScroll:true});
    const mobile=getComputedStyle(document.documentElement).getPropertyValue('--breakpoint-mobile').trim();
    if(matchMedia(`(max-width:${mobile})`).matches)ctx.root.querySelector('.practice-content').scrollIntoView({block:'start',behavior:'instant'});
  }
  function allowLeave(){
    if(!voice?.panel.pending())return true;
    document.querySelector('dialog[open][data-app-dialog]')?.close();
    return voice.panel.guard();
  }
  function draftStoreIfDirty(r){if(r.revision>r.savedRevision)draftStore(r);}
  function drawClock(){
    if(disposed)return;const r=rec(),c=r.clock;const timer=ctx.root.querySelector('[data-live-timer]');if(!timer)return;
    const expired=session.mode==='timed'&&!c.overtime&&c.round>=total;
    const reading=session.mode==='timed'&&!c.overtime&&c.round<session.readSeconds;
    const phase=!c.started?'시작 전':expired?'시간 종료':c.overtime?'자유 답변':reading?'질문 읽기':'답변하기';
    const seconds=!c.started&&session.mode==='timed'?total:c.overtime?c.spent:reading?session.readSeconds-c.round:Math.max(0,total-c.round);
    const phaseText=`${phase}${c.started&&!c.running&&!expired?' · 일시정지':''}`;
    if(timer.querySelector('[data-timer-phase]').textContent!==phaseText)timer.querySelector('[data-timer-phase]').textContent=phaseText;
    timer.querySelector('[data-timer-number]').innerHTML=`${timeString(seconds)}<span>${c.overtime?'경과':'남음'}</span>`;
    const btn=timer.querySelector('[data-toggle-timer]');
    btn.innerHTML=c.running?`${icon('pause')}일시정지`:expired?`${icon('play')}시간 없이 계속`:`${icon('play')}${c.started?'이어서 답하기':session.mode==='free'?'연습 시작':'타이머 시작'}`;
    const expiry=ctx.root.querySelector('[data-timer-expiry]');expiry.hidden=!expired;
    const ring=timer.querySelector('.c-ring-read');ring.style.strokeDasharray=`${Math.max(0,722*(1-Math.min(1,c.round/Math.max(1,total))))} 722`;
    timer.setAttribute('aria-label',`${phase}, ${timeString(seconds)} ${c.overtime?'경과':'남음'}`);
  }
  function drawQuestion(){
    questionView++;
    const r=rec(),q=r.server.question;
    const result=r.server.status==='answered'?'답변 완료':r.server.status==='skipped'?'건너뜀':'';
    ctx.root.querySelector('[data-practice-content]').innerHTML=`
      <header class="practice-prompt">
        <div class="question-meta"><span class="prompt-index mono">질문 ${current+1} / ${records.length}</span><span>${e(typeLabel(q.type))}</span><span class="chip">${e(levelLabel(q.difficulty))}</span>${result?`<span class="chip ${r.server.status==='answered'?'lime':''}">${result}</span>`:''}</div>
        <h1 class="practice-question" tabindex="-1" data-practice-title>${e(q.prompt)}</h1>
      </header>
      <div class="notice warning" data-timer-expiry hidden><strong>연습 시간이 끝났어요.</strong><p>계속 답할 수 있어요. 녹음 정지와 답변 완료는 직접 선택해 주세요.</p></div>
      <div data-restore></div>
      <div data-voice-slot></div>
      <details class="practice-guide"><summary>답변 가이드 ${icon('down')}</summary>
        <div class="details-body">
          <h3>질문의 의도</h3><p class="helper">${e(q.intent||'나의 경험과 판단을 구체적으로 설명해보세요.')}</p>
          <h3>답변 점검 포인트</h3>
          ${q.answerGuide?.length?`<ul class="helper">${q.answerGuide.map(x=>`<li>${e(x)}</li>`).join('')}</ul>`:'<p class="helper">질문에 직접 답했는지, 나의 행동과 이유가 드러나는지 돌아보세요.</p>'}
          ${q.followUps?.length?`<h3>후속 질문</h3><ul class="helper">${q.followUps.map(x=>`<li>${e(x)}</li>`).join('')}</ul>`:''}
        </div>
      </details>
      <div class="answer-area">
        <label class="field"><span>답변 메모 <small>선택</small></span>
          <textarea data-answer maxlength="10000" placeholder="잘한 점이나 다음에 바꿀 점">${e(r.data.answerText)}</textarea>
        </label>
        <div class="answer-footer"><div data-save-state class="save-state inline-status" aria-live="polite"></div><span class="mono" data-char-count>${r.data.answerText.length.toLocaleString('ko-KR')} / 10,000</span></div>
      </div>
      <fieldset class="self-rating"><legend>자가 점검</legend>
        <div class="rating-buttons">${[['unrated','아직 모르겠어요'],['again','다시 연습'],['okay','어느 정도'],['confident','자신 있어요']].map(([value,label])=>`<label><input type="radio" name="selfRating" value="${value}" ${r.data.selfRating===value?'checked':''}><span>${label}</span></label>`).join('')}</div>
      </fieldset>
      <div data-conflict></div>
      <div class="practice-actions pinned">
        <button class="button secondary" type="button" data-previous aria-label="이전 질문" ${current===0?'disabled':''}>${icon('back')}<span>이전 질문</span></button>
        <button class="button secondary" type="button" data-skip>건너뛰기</button>
        <button class="button primary practice-next" type="button" data-answer-done>${icon('check')}${current===records.length-1?'답변 완료 · 마무리':'답변 완료 · 다음 질문'}</button>
      </div>`;
    if (voice?.record !== r) {
      voice?.panel.dispose();
      voice={record:r,panel:createRecorder({
        api:ctx.api,signal,sessionId:id,answerId:r.server.id,initial:r.recording,
        onSaved:recording=>{r.recording=recording;}
      })};
    }
    ctx.root.querySelector('[data-voice-slot]').append(voice.panel.element);
    const text=ctx.root.querySelector('[data-answer]');
    text.oninput=()=>{r.data.answerText=text.value;ctx.root.querySelector('[data-char-count]').textContent=`${text.value.length.toLocaleString('ko-KR')} / 10,000`;markChanged(r);};
    ctx.root.querySelectorAll('[name=selfRating]').forEach(input=>input.onchange=()=>{r.data.selfRating=input.value;markChanged(r);});
    ctx.root.querySelector('[data-previous]').onclick=()=>switchQuestion(current-1);
    ctx.root.querySelector('[data-skip]').onclick=()=>finishAnswer('skipped');
    ctx.root.querySelector('[data-answer-done]').onclick=()=>finishAnswer('answered');
    if(r.backup&&[r.backup.answerText,r.backup.selfRating,r.backup.status].join('\u0001')!==[r.data.answerText,r.data.selfRating,r.data.status].join('\u0001')){
      const slot=ctx.root.querySelector('[data-restore]');slot.innerHTML=`<div class="notice restore-banner"><strong>이 탭에 저장하지 못한 초안이 있어요.</strong><p>서버에 저장된 답변과 비교한 뒤 이어서 작성할 수 있어요.</p><details style="margin-top:10px"><summary>보관된 초안 보기</summary><div class="details-body" style="white-space:pre-wrap">${e(r.backup.answerText||'(소리로 답변한 기록)')}</div></details><div class="row"><button class="button primary small" type="button" data-restore-draft>초안 불러오기</button><button class="button secondary small" type="button" data-dismiss-draft>서버 답변 유지</button></div></div>`;
      slot.querySelector('[data-restore-draft]').onclick=()=>{
        const draft=r.backup;r.data={answerText:draft.answerText||'',selfRating:draft.selfRating||'unrated',status:draft.status||'draft'};r.backup=null;markChanged(r,false);
        if(draft.version!==r.server.version){r.conflict=r.server;}
        drawQuestion();toast('초안을 불러왔어요. 내용을 확인하고 저장해주세요.');
      };
      slot.querySelector('[data-dismiss-draft]').onclick=()=>{r.backup=null;removeLocal(draftKey(id,r.server.id));slot.replaceChildren();};
    }
    drawClock();drawSave(r);
  }
  async function finishAnswer(status){
    if(!allowLeave())return;
    const index=current,r=rec(),view=questionView,action=++r.finishAction;
    pause(r);r.data.status=status;markChanged(r,false);
    const button=ctx.root.querySelector(status==='skipped'?'[data-skip]':'[data-answer-done]');busy(button,true,'답변 저장 중…');
    const success=await save(r);
    // Saves may finish after a manual jump, a return to this question, or a
    // newer completion choice. Persist the answer, but keep that newer view.
    if(button.isConnected)busy(button,false);
    if(disposed||current!==index||rec()!==r||questionView!==view||r.finishAction!==action)return;
    if(!success){toast('답변을 아직 저장하지 못했어요. 저장 상태를 확인해주세요.');return;}
    if(index<records.length-1){await switchQuestion(index+1);}
    else await showFinish();
  }
  async function flush(){for(const r of records){pause(r);if(!await save(r))return false;}return true;}
  async function showFinish(){
    if(!allowLeave())return;
    const view=++questionView;
    pause(rec(),{saveNow:true});
    const remaining=records.filter(r=>r.server.status==='draft');
    if(remaining.length){
      const d=dialog('아직 정리하지 않은 질문이 있어요.',`<p>질문 ${remaining.length}개를 답변 완료하거나 건너뛰면 연습을 마칠 수 있어요. 메모만 저장한 질문은 아직 작성 중이에요.</p><div class="dialog-actions"><button class="button secondary" data-dialog-close type="button">계속 살펴보기</button><button class="button primary" type="button" data-go-draft>남은 질문으로 ${icon('arrow')}</button></div>`);
      d.querySelector('[data-go-draft]').onclick=()=>{d.close();switchQuestion(records.indexOf(remaining[0]));};return;
    }
    const d=dialog('이번 연습을 마칠까요?',`
      <p>${e(session.job.name)} ${records.length}문항을 정리했어요. 나의 기록에서 답변 메모와 저장한 녹음을 다시 볼 수 있어요.</p>
      <form data-finish-form><div class="dialog-actions">
        <button class="button secondary" data-dialog-close type="button">더 살펴보기</button>
        <button class="button primary" type="submit">연습 마치고 복습하기 ${icon('arrow')}</button>
      </div></form>`);
    d.querySelector('form').onsubmit=async event=>{
      event.preventDefault();const f=event.currentTarget,b=f.querySelector('[type=submit]');busy(b,true,'기록을 정리하고 있어요…');
      const active=()=>!disposed&&questionView===view&&d.isConnected&&d.open;
      const saved=await flush();if(!active())return;
      if(!saved){formError(f,{message:'아직 저장하지 못한 답변이 있어요. 창을 닫고 저장 상태를 확인해주세요.'});busy(b,false);return;}
      try{
        await ctx.api(`/api/practice-sessions/${encodeURIComponent(id)}/complete`,{method:'POST',body:{}});
        if(!active())return;
        records.forEach(r=>{removeLocal(draftKey(id,r.server.id));removeLocal(clockKey(id,r.server.id));});d.close();ctx.navigate(`/history/${encodeURIComponent(id)}`);
      }catch(error){if(active()){formError(f,error);busy(b,false);}}
    };
  }
  ctx.root.innerHTML=`
    <div class="practice-top">
      <div class="practice-context"><a class="text-button muted" href="/history" data-route>${icon('back')}기록</a>
        <span class="helper">${e(session.job.name)}</span>
      </div>
      <div class="practice-session-actions">
        <button type="button" class="text-button muted" data-abandon aria-label="연습 중단">중단</button>
        <button type="button" class="button secondary small" data-finish aria-label="연습 마치기">마치기</button>
      </div>
    </div>
    ${session.questionCount<session.requestedCount?`<div class="notice warning practice-count-notice">조건에 맞는 질문 ${session.questionCount}개로 연습해요. 요청한 문항 수는 ${session.requestedCount}개예요.</div>`:''}
    <div class="practice-layout">
      <aside class="practice-sidebar" aria-label="연습 타이머와 질문 이동">
        <article class="c-timer" data-live-timer>
          <p class="timer-phase" data-timer-phase aria-live="polite">시작 전</p>
          <div class="c-clock">
            <svg class="c-ring" viewBox="0 0 280 280" aria-hidden="true"><circle class="c-ring-ticks" cx="140" cy="140" r="131"/><circle class="c-ring-track" cx="140" cy="140" r="115"/><circle class="c-ring-read" cx="140" cy="140" r="115"/></svg>
            <div class="c-clock-inner"><div class="c-time-number mono" data-timer-number>0:00<span>남음</span></div></div>
          </div>
          <div class="timer-buttons"><button class="button secondary" type="button" data-toggle-timer>${icon('play')}타이머 시작</button></div>
        </article>
        <div class="practice-progress">
          <nav class="question-map" data-question-map aria-label="질문 이동"></nav>
          <p class="helper" data-progress-label></p>
        </div>
      </aside>
      <section class="practice-content" data-practice-content aria-label="질문과 나의 답변"></section>
    </div>`;
  ctx.root.querySelector('[data-toggle-timer]').onclick=()=>{
    const r=rec(),c=r.clock;
    if(c.running){pause(r,{saveNow:true});return;}
    if(c.spent>=3600){toast('이 질문의 연습 시간은 최대 1시간까지 기록해요. 답변 메모는 계속 작성할 수 있어요.');return;}
    if(session.mode==='timed'&&c.round>=total)c.overtime=true;
    c.running=true;c.started=true;c.last=performance.now();clockStore(r);drawClock();
  };
  ctx.root.querySelector('[data-finish]').onclick=showFinish;
  ctx.root.querySelector('[data-abandon]').onclick=async()=>{
    if(!allowLeave())return;
    const view=++questionView;
    const active=()=>!disposed&&questionView===view;
    pause(rec(),{saveNow:true});
    const yes=await confirmDialog('이번 연습을 중단할까요?','저장한 답변을 남긴 채 중단 상태로 보관해요. 중단한 연습은 이어서 수정할 수 없어요. 나중에 이어갈 생각이라면 ‘취소’ 후 나의 기록으로 이동해주세요.','중단하고 기록 보기');
    if(!yes||!active())return;
    const saved=await flush();if(!active())return;
    if(!saved){toast('저장하지 못한 답변이 있어요. 저장 상태를 확인한 뒤 다시 중단해주세요.');return;}
    try{await ctx.api(`/api/practice-sessions/${encodeURIComponent(id)}/abandon`,{method:'POST',body:{}});if(active())ctx.navigate(`/history/${encodeURIComponent(id)}`);}catch(error){if(active())toast(error.message);}
  };
  drawQuestion();drawMap();
  interval=setInterval(()=>{const r=rec();if(r.clock.running){readClock(r);drawClock();}},250);
  const onPageHide=()=>{voice?.panel.suspend();records.forEach(r=>{pause(r);draftStoreIfDirty(r);});};
  const beforeUnload=event=>{onPageHide();if(voice?.panel.pending()||records.some(r=>r.revision>r.savedRevision)){event.preventDefault();event.returnValue='';}};
  window.addEventListener('pagehide',onPageHide);window.addEventListener('beforeunload',beforeUnload);
  ctx.setLeaveCheck(allowLeave);
  ctx.setCleanup(({discard=false}={})=>{
    if(!discard)onPageHide();
    records.forEach(r=>{clearTimeout(r.debounce);if(!discard&&!r.conflict&&r.revision>r.savedRevision)save(r);});
    voice?.panel.dispose();
    disposed=true;clearInterval(interval);window.removeEventListener('pagehide',onPageHide);window.removeEventListener('beforeunload',beforeUnload);
  });
}
