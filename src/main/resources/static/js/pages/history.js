import {e,icon,selectField,typeLabel,levelLabel,statusLabel,ratingLabel,dateLabel,duration,empty,errorBlock,pagination,confirmDialog,toast,busy} from '../ui.js';
import {selectedPractice} from '../selected-practice.js';
import {deleteRecording, releasePlayers, savedPlayer} from '../recording.js';

export function sessionRow(s,{deleteButton=false}={}){
  return `<article class="history-row"><a class="history-row-main" href="/history/${e(s.id)}" data-route><span class="chip ${s.status==='active'?'draft':s.status==='completed'?'lime':''}">${e(statusLabel(s.status))}</span><span class="helper">${e(dateLabel(s.createdAt))}</span><h2>${e(s.job.name)} <span class="muted">/ ${e(typeLabel(s.type))}</span></h2><p>${s.questionCount}문항 · 답변 ${s.answeredCount}개 · 건너뜀 ${s.skippedCount}개 · ${s.mode==='free'?'자유 연습':`읽기 ${s.readSeconds}초 / 답변 ${s.answerSeconds}초`}</p></a><div class="history-actions"><a class="button ${s.status==='active'?'primary':'secondary'} small" href="/${s.status==='active'?'practice':'history'}/${e(s.id)}" data-route>${s.status==='active'?'이어서 연습':'답변 복습'} ${icon('arrow')}</a>${deleteButton?`<button class="icon-button" type="button" data-delete-session="${e(s.id)}" aria-label="${e(s.job.name)} ${e(dateLabel(s.createdAt))} 연습 기록 삭제">${icon('trash')}</button>`:''}</div></article>`;
}
function metrics(d){return `<div class="metric-grid" aria-label="실제 연습 기록 요약"><div class="metric"><strong class="mono">${d.completedSessions.toLocaleString('ko-KR')}</strong><span>완료한 연습</span></div><div class="metric"><strong class="mono">${d.answeredQuestions.toLocaleString('ko-KR')}</strong><span>완료 연습의 답변</span></div><div class="metric"><strong>${e(duration(d.practiceSeconds))}</strong><span>기록된 연습 시간</span></div><div class="metric"><strong class="mono">${d.bookmarkedCount.toLocaleString('ko-KR')}</strong><span>북마크한 질문</span></div></div>`;}
function weekly(d){
  const max=Math.max(1,...d.weekly.map(w=>w.sessions));
  if(!d.weekly.length)return `<section class="recent-panel"><h2>최근 7일의 연습</h2><p class="helper" style="margin-top:12px">최근 7일에 완료한 연습이 없어요.</p></section>`;
  return `<section class="recent-panel"><div class="section-heading"><div><h2>최근 7일의 연습</h2><p class="helper">완료한 연습 기준 · 한국 시간</p></div>${icon('clock')}</div><div class="weekly">${d.weekly.map(w=>`<div class="day"><strong>${w.sessions}회</strong><div class="day-bar"><i style="--bar-height:${Math.max(2,Math.round(w.sessions/max*60))}px"></i></div><span>${e(w.date.slice(5).replace('-','/'))}</span><span>${w.answered}답변</span></div>`).join('')}</div></section>`;
}
export async function renderHistory(ctx,url){
  const signal=ctx.signal;
  const filters={status:url.searchParams.get('status')||'all',job:url.searchParams.get('job')||'all',page:Math.max(0,Number(url.searchParams.get('page'))||0),size:10};
  ctx.root.innerHTML=`<div class="page-heading"><div><h1>나의 연습 기록</h1></div><a class="button primary" href="/" data-route>새로 연습하기 ${icon('plus')}</a></div>${!ctx.user?`<div class="notice">비회원 기록은 이 브라우저에서 마지막 사용 후 7일간 보관돼요. <a href="/login?next=/history" data-route>로그인해서 보관</a></div>`:''}<form id="history-filters"><div class="filter-bar">${selectField('status','연습 상태',[['all','모든 기록'],['active','진행 중'],['completed','완료'],['abandoned','중단']],filters.status)}${selectField('job','연습 직무',[['all','모든 직무'],...ctx.catalog.jobs.map(j=>[j.id,j.name])],filters.job)}<button class="button secondary" type="submit">기록 보기</button></div></form><div data-history-content><div class="loading-block" role="status"><span class="spinner"></span><p>연습 기록을 불러오고 있어요.</p></div></div><details class="history-activity"><summary>활동 요약</summary><div class="details-body history-activity-content"><div data-dashboard></div><div data-weekly></div></div></details>`;
  const content=ctx.root.querySelector('[data-history-content]'),dashboardEl=ctx.root.querySelector('[data-dashboard]'),weeklyEl=ctx.root.querySelector('[data-weekly]');
  const href=page=>'/history?'+new URLSearchParams({...filters,page});
  ctx.root.querySelector('#history-filters').onsubmit=event=>{event.preventDefault();ctx.navigate('/history?'+new URLSearchParams(new FormData(event.currentTarget)));};
  async function loadHistory(){
    try{
      const page=await ctx.api('/api/history?'+new URLSearchParams(filters),{signal});signal.throwIfAborted();
      content.innerHTML=`<div class="question-list-head"><span>전체 ${page.totalElements}개의 연습</span><span>최근 연습 순</span></div>${page.items.length?page.items.map(s=>sessionRow(s,{deleteButton:true})).join('')+pagination(page,href):empty('연습 기록이 없어요.','답변을 남기면 여기에 표시돼요.',`<a class="button primary" href="/" data-route>첫 연습 시작하기 ${icon('arrow')}</a>`)}`;
      content.querySelectorAll('[data-delete-session]').forEach(button=>button.onclick=async()=>{
        const yes=await confirmDialog('이 연습 기록을 삭제할까요?','답변 메모와 자가 점검, 저장한 녹음이 함께 삭제돼요. 삭제한 기록은 되돌릴 수 없어요.');if(!yes||signal.aborted)return;
        busy(button,true);
        try{await ctx.api(`/api/history/${encodeURIComponent(button.dataset.deleteSession)}`,{method:'DELETE'});if(signal.aborted)return;toast('연습 기록을 삭제했어요.');ctx.navigate(href(filters.page),{replace:true});}catch(error){if(signal.aborted)return;toast(error.message);busy(button,false);}
      });
    }catch(error){if(error.name==='AbortError')return;content.innerHTML=errorBlock(error);content.querySelector('[data-action=retry]').onclick=loadHistory;}
  }
  async function loadDashboard(){
    try{const dashboard=await ctx.api('/api/dashboard',{signal});signal.throwIfAborted();dashboardEl.innerHTML=metrics(dashboard);weeklyEl.innerHTML=weekly(dashboard);}
    catch(error){if(error.name==='AbortError')return;dashboardEl.innerHTML=errorBlock(error,'retry-dashboard');dashboardEl.querySelector('button').onclick=loadDashboard;}
  }
  await Promise.all([loadHistory(),loadDashboard()]);
}

async function retryCurrentQuestions(ctx,answers,jobId,button){
  const signal=ctx.signal;busy(button,true,'질문 확인 중…');
  try{
    const current=await Promise.all(answers.map(a=>ctx.api(`/api/questions/${encodeURIComponent(a.question.id)}`,{signal})));
    signal.throwIfAborted();
    selectedPractice(ctx,current,{jobId});
  }catch(error){if(!signal.aborted&&error.name!=='AbortError')toast(`${error.message} 현재 질문과 기록을 다시 확인해주세요.`);}
  finally{if(button.isConnected)busy(button,false);}
}
function reviewAnswer(session,answer,index){
  const q=answer.question;
  const clip=session.recordings?.[answer.id]?.clip;
  const noMemo=answer.status==='skipped'?'건너뛴 질문이에요.':'남긴 메모가 없어요.';
  return `<article class="review-item">
    <div class="question-meta">
      <span class="mono">질문 ${index+1}</span><span>${e(typeLabel(q.type))}</span>
      <span class="chip">${e(statusLabel(answer.status))}</span>
      <span class="chip ${answer.selfRating==='again'?'draft':answer.selfRating==='confident'?'lime':''}">${e(ratingLabel(answer.selfRating))}</span>
    </div>
    <h2>${e(q.prompt)}</h2>
    ${clip?`<section class="review-voice" aria-label="저장한 녹음" data-review-audio="${e(answer.id)}">
      <div class="review-voice-header"><h3>${icon('mic')}저장한 녹음</h3><button class="text-button muted" type="button" data-remove-audio>녹음 삭제</button></div>
      <div data-review-player></div>
    </section>`:''}
    ${answer.answerText?`<div class="review-answer"><span>답변 메모</span><div>${e(answer.answerText)}</div></div>`:clip?'':`<p class="helper review-no-memo">${noMemo}</p>`}
    <details><summary>질문의 의도와 답변 점검 포인트</summary>
      <div class="details-body"><h3>질문의 의도</h3><p>${e(q.intent)}</p>
        <h3>답변 점검 포인트</h3><ul>${q.answerGuide.map(x=>`<li>${e(x)}</li>`).join('')}</ul>
        ${q.followUps.length?`<h3>후속 질문</h3><ul>${q.followUps.map(x=>`<li>${e(x)}</li>`).join('')}</ul>`:''}
      </div>
    </details>
    ${session.status==='active'?`<a class="text-button" href="/practice/${e(session.id)}?question=${index}" data-route>이 질문 이어서 답하기 ${icon('arrow')}</a>`:answer.questionAvailable?`<button class="text-button" type="button" data-retry-answer="${index}">이 질문 다시 연습 ${icon('arrow')}</button>`:'<p class="helper">현재 질문을 사용할 수 없어 이전 기록만 볼 수 있어요.</p>'}
  </article>`;
}

export async function renderReview(ctx,id){
  const signal=ctx.signal;
  const s=await ctx.api(`/api/practice-sessions/${encodeURIComponent(id)}`,{signal});signal.throwIfAborted();
  const retryItems=s.items.filter(a=>a.questionAvailable&&a.status==='answered'&&a.selfRating==='again');
  const totalSeconds=s.items.reduce((sum,a)=>sum+(a.elapsedSeconds||0),0);
  let audioCount=s.items.filter(answer=>s.recordings?.[answer.id]?.clip).length;
  ctx.root.innerHTML=`
    <div class="page-heading review-title">
      <div><a class="text-button muted" href="/history" data-route>${icon('back')}나의 기록</a>
        <h1>${e(s.job.name)} 연습 기록</h1>
        <p>${e(dateLabel(s.createdAt))} · ${e(typeLabel(s.type))} · ${e(levelLabel(s.difficulty))}</p>
      </div>
      <span class="chip ${s.status==='active'?'draft':'lime'}">${e(statusLabel(s.status))}</span>
    </div>
    <div class="review-heading review-overview">
      <div class="review-stats">
        <p><strong class="mono">${s.answeredCount} / ${s.questionCount}</strong>답변한 질문</p>
        <p><strong class="mono" data-audio-count>${audioCount}</strong>저장한 녹음</p>
        <p><strong>${e(duration(totalSeconds))}</strong>연습 타이머</p>
      </div>
      ${s.status==='active'?`<a class="button primary" href="/practice/${e(s.id)}" data-route>이어서 연습하기 ${icon('arrow')}</a>`:`<a class="button secondary" href="/?job=${e(s.job.id)}" data-route>이 직무 다시 연습 ${icon('arrow')}</a>`}
    </div>
    ${s.status==='completed'&&retryItems.length?`<button class="button secondary history-review-link" type="button" data-retry-marked>${icon('retry')}다시 연습 표시 ${retryItems.length}개 질문 연습</button>`:''}
    <div data-review-list>${s.items.map((answer,index)=>reviewAnswer(s,answer,index)).join('')}</div>
    <div class="row between flex-wrap review-footer">
      <a class="button secondary" href="/history" data-route>${icon('back')}기록 목록</a>
      <button class="button danger" type="button" data-delete-review>${icon('trash')}이 기록 삭제</button>
    </div>`;
  ctx.root.querySelectorAll('[data-review-audio]').forEach(slot=>{
    const answerId=slot.dataset.reviewAudio;
    const clip=s.recordings[answerId].clip;
    const button=slot.querySelector('[data-remove-audio]');
    slot.querySelector('[data-review-player]').append(savedPlayer(s.id,answerId,clip));
    button.onclick=async()=>{
      busy(button,true);
      try {
        const result=await deleteRecording(ctx.api,signal,s.id,answerId,clip.id);
        if(!result||signal.aborted)return;
        releasePlayers(slot);
        slot.innerHTML='<p class="helper" role="status" tabindex="-1">녹음을 삭제했어요.</p>';
        slot.firstElementChild.focus({preventScroll:true});
        ctx.root.querySelector('[data-audio-count]').textContent=String(--audioCount);
      } catch(error) {
        if(signal.aborted)return;
        toast(error.message);
        if(error.code==='RECORDING_CHANGED')ctx.navigate(`/history/${encodeURIComponent(s.id)}`,{replace:true});
      } finally {
        if(button.isConnected)busy(button,false);
      }
    };
  });
  ctx.setCleanup(()=>releasePlayers(ctx.root));
  ctx.root.querySelector('[data-retry-marked]')?.addEventListener('click',event=>retryCurrentQuestions(ctx,retryItems,s.job.id,event.currentTarget));
  ctx.root.querySelectorAll('[data-retry-answer]').forEach(button=>button.onclick=()=>retryCurrentQuestions(ctx,[s.items[Number(button.dataset.retryAnswer)]],s.job.id,button));
  ctx.root.querySelector('[data-delete-review]').onclick=async event=>{
    const b=event.currentTarget;
    const yes=await confirmDialog('이 연습 기록을 삭제할까요?','답변 메모와 자가 점검, 저장한 녹음이 함께 삭제돼요. 삭제한 기록은 복구할 수 없어요.');if(!yes||signal.aborted)return;
    busy(b,true);
    try{await ctx.api(`/api/history/${encodeURIComponent(id)}`,{method:'DELETE'});if(signal.aborted)return;toast('연습 기록을 삭제했어요.');ctx.navigate('/history');}catch(error){if(signal.aborted)return;toast(error.message);busy(b,false);}
  };
}
