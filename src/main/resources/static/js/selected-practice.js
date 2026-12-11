import {e,icon,selectField,dialog,formError,clearError,busy,toast} from './ui.js';
import {practiceStorageGeneration,readPracticeLocal,putPracticeLocal,removePracticeLocal} from './draft-storage.js';

const pendingKey='question.pendingSelected';
const allowedNumber=(value,allowed,fallback)=>allowed.includes(Number(value))?Number(value):fallback;

// One contract for question-bank, review-queue and history retries.
export function selectedPractice(ctx,questions,{jobId=null}={}){
  const signal=ctx.signal, generation=practiceStorageGeneration();
  const selected=[...new Map(questions.map(q=>[q.id,q])).values()];
  if(!selected.length||selected.length>10){toast('한 번에 1~10개의 질문을 골라주세요.');return;}
  const roles=[...new Set(selected.map(q=>q.jobId).filter(Boolean))];
  if(roles.length>1){toast('한 번에는 한 직무의 질문과 공통 질문을 함께 연습할 수 있어요.');return;}
  let saved=readPracticeLocal('question.setup')||{};
  const chosenJob=roles[0]||jobId||ctx.user?.preferredJob||saved.jobId||ctx.catalog.jobs[0]?.id;
  const job=ctx.catalog.jobs.find(j=>j.id===chosenJob)||ctx.catalog.jobs[0];
  if(!job){toast('직무 정보를 확인하지 못했어요. 페이지를 다시 열어주세요.');return;}
  const config={mode:saved.mode==='free'?'free':'timed',readSeconds:allowedNumber(saved.readSeconds,[0,10,20],10),answerSeconds:allowedNumber(saved.answerSeconds,[30,60,90,120],30)};
  const type=[...new Set(selected.map(q=>q.type))];
  const d=dialog(`${selected.length}개 질문에 집중해봐요.`,`<p class="helper">선택한 질문 그대로 새 연습을 만들어요. 이전 답변과 자가 점검은 기존 기록에 남아요. 수정된 질문은 현재 내용을 사용해요.</p><ol class="selected-practice-list">${selected.map((q,i)=>`<li><span class="mono">${String(i+1).padStart(2,'0')}</span><strong>${e(q.prompt)}</strong></li>`).join('')}</ol><form class="selected-practice-form">${roles.length?`<p class="helper">연습 직무 <strong>${e(job.name)}</strong></p>`:selectField('jobId','기록할 연습 직무',ctx.catalog.jobs.map(j=>[j.id,j.name]),job.id)}<div class="field-grid">${selectField('mode','연습 방식',[['timed','타이머 연습'],['free','시간 제한 없이']],config.mode)}${selectField('readSeconds','질문 읽기',[[0,'바로 답변'],[10,'10초'],[20,'20초']],config.readSeconds)}${selectField('answerSeconds','답변하기',[[30,'30초'],[60,'1분'],[90,'1분 30초'],[120,'2분']],config.answerSeconds)}</div><p class="helper" data-selected-time></p><p class="helper" data-selected-pending role="status" aria-live="polite" hidden></p><div class="dialog-actions"><button class="button secondary" type="button" data-dialog-close>닫기</button><button class="button primary" type="submit">${selected.length}개 질문 연습 시작 ${icon('arrow')}</button></div></form>`,{wide:true});
  const form=d.querySelector('form');
  function timing(){
    const free=form.elements.mode.value==='free';
    form.elements.readSeconds.disabled=free;form.elements.answerSeconds.disabled=free;
    form.querySelector('[data-selected-time]').textContent=free?'시간 제한 없이 나의 속도로 답변해요.':`질문 읽기 ${form.elements.readSeconds.value}초 · 답변 ${form.elements.answerSeconds.value}초. 시간 만료가 제출을 뜻하지 않아요.`;
  }
  form.onchange=()=>{clearError(form);timing();};timing();
  let pending=readPracticeLocal(pendingKey);
  form.onsubmit=async event=>{
    event.preventDefault();clearError(form);
    const body={jobId:roles.length?job.id:form.elements.jobId.value,type:type.length===1?type[0]:'mixed',difficulty:'all',questionCount:selected.length,readSeconds:Number(form.elements.readSeconds.value),answerSeconds:Number(form.elements.answerSeconds.value),mode:form.elements.mode.value,source:'selected',questionIds:selected.map(q=>q.id)};
    const serialized=JSON.stringify(body);
    if(!pending||pending.serialized!==serialized)pending={serialized,id:crypto.randomUUID()};
    const requestId=pending.id;
    if(generation!==practiceStorageGeneration()||signal.aborted)return;
    putPracticeLocal(pendingKey,pending,generation);
    const button=form.querySelector('[type=submit]');busy(button,true,'연습을 준비하고 있어요…');
    const status=form.querySelector('[data-selected-pending]');status.hidden=false;status.textContent='창을 닫으면 나의 기록에서 준비된 연습을 확인해주세요.';
    try{
      const session=await ctx.api('/api/practice-sessions',{method:'POST',body:{...body,requestId}});
      if(generation===practiceStorageGeneration()&&readPracticeLocal(pendingKey)?.id===requestId)removePracticeLocal(pendingKey);
      if(signal.aborted||generation!==practiceStorageGeneration()||!d.isConnected||!d.open)return;
      d.close();ctx.navigate(`/practice/${encodeURIComponent(session.id)}`);
    }catch(error){
      if(signal.aborted||generation!==practiceStorageGeneration()||!d.isConnected||!d.open)return;
      formError(form,error);busy(button,false);status.hidden=error.status!==0&&error.status!==200;if(!status.hidden)status.textContent='연습이 이미 준비됐을 수도 있어요. 다시 누르면 같은 요청의 결과를 확인해요.';
    }
  };
  return d;
}
