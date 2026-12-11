import {e,icon,selectField,typeLabel,levelLabel,dateLabel,empty,errorBlock,pagination,toast,responsiveDisclosure,mobileLayoutQuery} from '../ui.js';
import {questionMeta} from './questions.js';
import {selectedPractice} from '../selected-practice.js';
import {releasePlayers, savedPlayer} from '../recording.js';

export async function renderReviewQueue(ctx,url){
  const signal=ctx.signal,p=url.searchParams;
  const filters={job:p.get('job')||'all',type:p.get('type')||'all',difficulty:p.get('difficulty')||'all',q:p.get('q')||'',page:Math.max(0,Number(p.get('page'))||0),size:12};
  const labels=[filters.job!=='all'?ctx.jobName(filters.job):null,filters.type!=='all'?typeLabel(filters.type):null,filters.difficulty!=='all'?levelLabel(filters.difficulty):null].filter(Boolean);
  const selected=new Map();let page=null;
  ctx.root.innerHTML=`<div class="review-page"><div class="page-heading"><div><h1>복습 노트</h1></div></div><form data-review-filters><div class="bank-search"><label class="search-box">${icon('search')}<span class="sr-only">복습 질문 검색</span><input type="search" name="q" maxlength="120" placeholder="다시 답할 질문 검색" value="${e(filters.q)}"></label><button class="button secondary" type="submit">검색</button></div><div class="bank-filter-panel"><details data-review-filter-details><summary><span><strong>필터</strong><small>${e(labels.join(' · ')||'모든 직무 · 전체 유형 · 모든 난이도')}</small></span>${icon('down')}</summary><div><div class="bank-filter-fields">${selectField('job','연습 직무',[['all','모든 직무'],...ctx.catalog.jobs.map(j=>[j.id,j.name])],filters.job)}${selectField('type','질문 유형',[['all','전체 유형'],['technical','직무'],['personality','인성']],filters.type)}${selectField('difficulty','질문 난이도',[['all','모든 난이도'],['basic','기초'],['intermediate','실무'],['advanced','심화']],filters.difficulty)}</div><div class="row between flex-wrap"><button type="submit" class="button secondary small">필터 적용 ${icon('check')}</button><a class="text-button muted" href="/review" data-route>조건 초기화</a></div></div></details></div></form><div class="review-selection-bar" data-review-bar hidden><div class="review-selection-info"><strong data-selected-count role="status" aria-live="polite">0개 질문 선택</strong><p data-selected-role>현재 페이지에서 최대 10개 · 한 직무와 공통 질문</p></div><div class="row"><button type="button" class="text-button muted" data-clear-selection disabled>선택 해제</button><button type="button" class="button primary" data-start-selected disabled>선택한 질문 연습 ${icon('arrow')}</button></div></div><details class="review-policy"><summary>복습 목록 기준</summary><p>최근 완료한 연습의 유효 자가 점검을 기준으로 모아요. ‘어느 정도’나 ‘자신 있어요’로 새 연습을 완료하면 목록에서 빠져요. 임시 답변이나 점검하지 않은 시도는 이전 평가를 지우지 않아요.</p></details><p class="helper" data-selection-message role="status" aria-live="polite"></p><div data-review-content><div class="loading-block" role="status"><span class="spinner"></span><p>복습할 질문을 불러오고 있어요.</p></div></div></div>`;
  const form=ctx.root.querySelector('[data-review-filters]'),content=ctx.root.querySelector('[data-review-content]'),bar=ctx.root.querySelector('[data-review-bar]');
  const disposeDisclosure=responsiveDisclosure(form.querySelector('details'));
  const mobile=mobileLayoutQuery();
  const updatePinned=()=>{if(signal.aborted)return;document.documentElement.style.setProperty('--pinned-space',getComputedStyle(bar).position==='fixed'?`${Math.ceil(bar.getBoundingClientRect().height)}px`:'0px');};
  const observer=new ResizeObserver(updatePinned);observer.observe(bar);mobile.addEventListener('change',updatePinned);window.addEventListener('resize',updatePinned);updatePinned();
  ctx.setCleanup(()=>{releasePlayers(content);disposeDisclosure();observer.disconnect();mobile.removeEventListener('change',updatePinned);window.removeEventListener('resize',updatePinned);document.documentElement.style.setProperty('--pinned-space','0px');});
  const href=index=>'/review?'+new URLSearchParams({...filters,page:index});
  form.onsubmit=event=>{event.preventDefault();ctx.navigate('/review?'+new URLSearchParams(new FormData(form)));};
  const role=()=>[...selected.values()].map(q=>q.jobId).find(Boolean)||null;
  function updateSelection(){
    const focusWasInBar=bar.contains(document.activeElement);bar.hidden=!selected.size;
    bar.querySelector('[data-selected-count]').textContent=`${selected.size}개 질문 선택`;
    bar.querySelector('[data-selected-role]').textContent=selected.size?`${role()?ctx.jobName(role()):'공통 질문'} · 최대 10개 · 새 답변으로 시작`:'현재 페이지에서 최대 10개 · 한 직무와 공통 질문';
    bar.querySelector('[data-clear-selection]').disabled=!selected.size;bar.querySelector('[data-start-selected]').disabled=!selected.size;
    content.querySelectorAll('[data-review-select]').forEach(input=>input.checked=selected.has(input.value));
    updatePinned();
    if(bar.hidden&&focusWasInBar)content.querySelector('[data-review-select],[data-select-page]')?.focus({preventScroll:true});
    const all=content.querySelector('[data-select-page]');if(all){all.checked=selected.size>0&&selected.size===Math.min(10,eligible().length);all.indeterminate=selected.size>0&&!all.checked;}
  }
  function eligible(){
    const preferred=role()||page?.items.map(x=>x.question.jobId).find(Boolean);
    return (page?.items||[]).filter(x=>!x.question.jobId||!preferred||x.question.jobId===preferred);
  }
  function message(text){ctx.root.querySelector('[data-selection-message]').textContent=text;}
  content.addEventListener('change',event=>{
    const input=event.target;
    if(input.matches('[data-select-page]')){
      const candidates=eligible();selected.clear();if(input.checked)candidates.slice(0,10).forEach(item=>selected.set(item.question.id,item.question));
      message(selected.size?'현재 페이지에서 같은 직무와 공통 질문을 최대 10개 선택했어요.':'선택을 해제했어요.');updateSelection();return;
    }
    if(!input.matches('[data-review-select]'))return;
    const q=page?.items.find(item=>item.question.id===input.value)?.question;if(!q)return;
    if(!input.checked){selected.delete(q.id);message('');updateSelection();return;}
    if(selected.size>=10){message('한 번에 최대 10개를 고를 수 있어요. 다른 질문을 해제한 뒤 선택해주세요.');updateSelection();return;}
    if(role()&&q.jobId&&role()!==q.jobId){message('한 번에는 한 직무와 공통 질문을 함께 연습해요. 다른 직무를 고르려면 선택을 먼저 해제해주세요.');updateSelection();return;}
    selected.set(q.id,q);message('');updateSelection();
    if(mobile.matches)input.closest('.review-queue-row')?.scrollIntoView({block:'nearest',behavior:'instant'});
  });
  content.addEventListener('click',event=>{
    const button=event.target.closest('[data-retry-question]');if(!button)return;
    const item=page?.items.find(x=>x.question.id===button.dataset.retryQuestion);if(item)selectedPractice(ctx,[item.question],{jobId:item.question.jobId||item.job.id});
  });
  bar.querySelector('[data-clear-selection]').onclick=()=>{selected.clear();message('선택을 해제했어요.');updateSelection();};
  bar.querySelector('[data-start-selected]').onclick=()=>{if(selected.size)selectedPractice(ctx,[...selected.values()],{jobId:filters.job!=='all'?filters.job:null});};
  async function load(){
    try{
      const result=await ctx.api('/api/review-queue?'+new URLSearchParams(filters),{signal});signal.throwIfAborted();page=result;selected.clear();bar.hidden=!result.items.length;
      const filtered=filters.job!=='all'||filters.type!=='all'||filters.difficulty!=='all'||filters.q;
      releasePlayers(content);
      content.innerHTML=`<div class="question-list-head"><span>${result.totalElements.toLocaleString('ko-KR')}개 다시 답할 질문</span>${result.items.length?'<label class="check-field"><input type="checkbox" data-select-page>이 페이지에서 10개까지 선택</label>':''}</div>${result.items.length?`<div class="question-list">${result.items.map(item=>{const q=item.question;return `<article class="review-queue-row"><label class="review-select-control"><input type="checkbox" value="${e(q.id)}" data-review-select aria-label="${e(q.prompt)} 선택"></label><div class="review-queue-body">${questionMeta(ctx,q)}<h2>${e(q.prompt)}</h2><div class="review-context-note"><span class="chip draft">${icon('retry')}다시 연습</span><span>최근 완료 · ${e(dateLabel(item.lastPracticedAt))}</span></div><div class="review-row-actions"><details><summary>지난 답변과 점검 포인트</summary><div class="details-body"><p class="review-past-question">당시 질문 · ${e(item.previousQuestionPrompt)}</p>${item.recording?`<div class="review-voice" data-revisit-audio="${e(item.previousAnswerId)}"></div>`:'' }${item.lastAnswerText?`<div class="review-past-answer">${e(item.lastAnswerText)}</div>`:item.recording?'':'<p class="helper">남긴 메모가 없어요.</p>'}<h3>이번 답변에서 점검할 것</h3><ul class="helper">${q.answerGuide.map(point=>`<li>${e(point)}</li>`).join('')}</ul><a class="text-button muted" href="/history/${e(item.previousSessionId)}" data-route>당시 연습 기록 보기 ${icon('arrow')}</a></div></details><button class="button secondary small" type="button" data-retry-question="${e(q.id)}">이 질문만 연습 ${icon('arrow')}</button></div></div></article>`;}).join('')}</div>${pagination(result,href)}`:empty(filtered?'조건에 맞는 복습 질문이 없어요.':'아직 다시 답할 질문이 없어요.',filtered?'검색어나 직무·유형·난이도를 바꿔보세요.':'연습을 마칠 때 ‘다시 연습’으로 남긴 질문이 이곳에 모여요.',`<a class="button ${filtered?'secondary':'primary'}" href="${filtered?'/review':'/'}" data-route>${filtered?'필터 초기화':'새 연습 시작'} ${icon('arrow')}</a>`)}`;
      content.querySelectorAll('[data-revisit-audio]').forEach(slot=>{
        const item=result.items.find(row=>row.previousAnswerId===slot.dataset.revisitAudio);
        slot.append(savedPlayer(item.previousSessionId,item.previousAnswerId,item.recording));
        slot.closest('details').addEventListener('toggle',event=>{
          if(!event.currentTarget.open)slot.querySelector('audio').pause();
        });
      });
      updateSelection();updatePinned();
    }catch(error){if(signal.aborted||error.name==='AbortError')return;bar.hidden=true;updatePinned();content.innerHTML=errorBlock(error);content.querySelector('[data-action=retry]').onclick=load;}
  }
  await load();
}
