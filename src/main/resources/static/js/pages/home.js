import {e,icon,options,selectField,dialog,empty,formError,clearError,busy,duration,levelLabel,errorBlock} from '../ui.js';

export function jobPicker(ctx,current,onChoose){
  const {groups,jobs}=ctx.catalog;
  let chosen=jobs.find(j=>j.id===current)||null;
  const d=dialog('연습 직무',`<div class="job-browser-tools"><label class="search-box">${icon('search')}<span class="sr-only">직무 검색</span><input type="search" maxlength="120" placeholder="직무 이름이나 키워드 검색" data-job-search autocomplete="off"></label><label class="field"><span class="sr-only">직무 분야</span><select data-job-group>${options([['all','모든 분야'],...groups.map(g=>[g.id,g.name])],'all')}</select></label></div><p class="helper" data-job-count role="status" aria-live="polite"></p><fieldset><legend class="sr-only">연습할 직무 한 개 선택</legend><div class="job-results" data-job-results></div></fieldset><div class="job-picker-footer"><p class="helper" data-job-selected></p><button type="button" class="button primary" data-job-confirm>이 직무 선택 ${icon('check')}</button></div>`,{wide:true});
  const results=d.querySelector('[data-job-results]'),search=d.querySelector('[data-job-search]'),group=d.querySelector('[data-job-group]');
  function filter(){
    const q=search.value.trim().toLocaleLowerCase();
    const visible=jobs.filter(j=>(group.value==='all'||j.groupId===group.value)&&[j.name,j.description,...(j.tags||[])].join(' ').toLocaleLowerCase().includes(q));
    d.querySelector('[data-job-count]').textContent=`${visible.length} / ${jobs.length}개 직무`;
    results.innerHTML=visible.length?groups.map(g=>{
      const list=visible.filter(j=>j.groupId===g.id);if(!list.length)return '';
      return `<section class="job-group"><h3>${e(g.name)}</h3><div class="job-grid">${list.map(j=>`<label class="job-option"><input class="job-radio" type="radio" name="practiceJob" value="${e(j.id)}" ${j.id===chosen?.id?'checked':''}><span class="job-copy"><strong>${e(j.name)}</strong><small>${e(j.description)} · 기본 질문 ${j.questionCount}개</small></span><span class="selected-mark">${icon('check')}</span></label>`).join('')}</div></section>`;
    }).join(''):empty('맞는 직무가 없어요.','다른 검색어나 분야를 선택해주세요.');
  }
  search.oninput=filter;group.onchange=filter;
  function selection(){d.querySelector('[data-job-selected]').textContent=chosen?`${chosen.name} 선택`:'직무를 선택해 주세요.';d.querySelector('[data-job-confirm]').disabled=!chosen;}
  results.onchange=event=>{if(event.target.name!=='practiceJob')return;chosen=jobs.find(j=>j.id===event.target.value)||null;selection();};
  d.querySelector('[data-job-confirm]').onclick=()=>{if(chosen){onChoose(chosen);d.close();}};
  results.onkeydown=event=>{if(event.key==='Enter'&&event.target.name==='practiceJob'){event.preventDefault();d.querySelector('[data-job-confirm]').click();}};
  filter();selection();search.focus();return d;
}

export async function renderHome(ctx,url) {
  const signal=ctx.signal, jobs=ctx.catalog.jobs;
  if(!jobs.length){ctx.root.innerHTML=empty('아직 연습 직무가 없어요.','직무와 질문이 준비되면 이곳에서 시작할 수 있어요.');return;}
  let saved={};try{saved=JSON.parse(sessionStorage.getItem('question.setup')||'{}');}catch{}
  let selected=jobs.find(j=>j.id===url.searchParams.get('job'))||jobs.find(j=>j.id===saved.jobId)||jobs.find(j=>j.id===ctx.user?.preferredJob)||jobs[0];
  const setup={type:'mixed',difficulty:'all',questionCount:5,readSeconds:10,answerSeconds:30,mode:'timed',source:'all',...saved,jobId:selected.id};
  if(!ctx.user&&['bookmarks','mine'].includes(setup.source))setup.source='all';
  ctx.root.innerHTML=`<div class="practice-home">
    <div class="home-workspace">
      <section class="home-setup" aria-labelledby="home-setup-title">
        <h1 id="home-setup-title">면접 연습</h1>
        <div data-home-continue></div>
        <form id="setup-form" class="home-setup-form">
          <button type="button" class="home-selected-job" data-choose-job aria-label="연습 직무 변경, 현재 ${e(selected.name)}">
            <span class="job-copy"><small>연습 직무</small><strong data-selected-name>${e(selected.name)}</strong></span>
            <span class="home-change">변경 ${icon('down')}</span>
          </button>
          <div class="home-core-fields">
            <fieldset><legend>질문 유형</legend><div class="segmented home-type">${[['mixed','직무·인성'],['technical','직무'],['personality','인성']].map(([v,l])=>`<label><input type="radio" name="type" value="${v}" ${setup.type===v?'checked':''}><span>${l}</span></label>`).join('')}</div></fieldset>
            <fieldset><legend>질문 개수</legend><div class="segmented home-count">${[3,5,10].map(n=>`<label><input type="radio" name="questionCount" value="${n}" ${Number(setup.questionCount)===n?'checked':''}><span>${n}개</span></label>`).join('')}</div></fieldset>
          </div>
          <details class="home-advanced"><summary><span class="home-detail-title">시간·필터</span><span class="home-detail-value" data-detail-summary></span>${icon('down')}</summary>
            <div class="home-advanced-body">
              <div class="home-setting-grid">${selectField('difficulty','난이도',[['all','모든 난이도'],['basic','기초'],['intermediate','실무'],['advanced','심화']],setup.difficulty)}${selectField('source','질문 출처',[['all','전체 질문'],['review','다시 연습할 질문'],['bookmarks','내 북마크'],['mine','나만의 질문']],setup.source)}${selectField('mode','연습 방식',[['timed','타이머 연습'],['free','시간 제한 없이']],setup.mode)}${selectField('readSeconds','질문 읽기',[[0,'바로 답변'],[10,'10초'],[20,'20초']],setup.readSeconds)}${selectField('answerSeconds','답변하기',[[30,'30초'],[60,'1분'],[90,'1분 30초'],[120,'2분']],setup.answerSeconds)}</div>
            </div>
          </details>
          <button type="submit" class="button primary full home-submit">연습 시작 ${icon('arrow')}</button>
        </form>
      </section>
      <section class="home-bank" aria-labelledby="home-bank-title">
        <header class="home-bank-header"><h2 id="home-bank-title">질문 은행</h2><a class="text-button muted" href="/questions?job=${e(selected.id)}" data-route data-bank-link>전체 보기 ${icon('arrow')}</a></header>
        <div data-home-questions></div>
      </section>
    </div>
  </div>`;
  const form=ctx.root.querySelector('#setup-form'), advanced=form.querySelector('details');
  const wide=getComputedStyle(document.documentElement).getPropertyValue('--breakpoint-nav').trim();
  advanced.open=matchMedia(`(width > ${wide})`).matches;
  function readSetup(){const f=new FormData(form);return {jobId:selected.id,type:f.get('type'),difficulty:f.get('difficulty'),questionCount:Number(f.get('questionCount')),readSeconds:Number(form.elements.readSeconds.value),answerSeconds:Number(form.elements.answerSeconds.value),mode:f.get('mode'),source:f.get('source')};}
  function update(){
    const data=readSetup();
    form.elements.readSeconds.disabled=data.mode==='free';form.elements.answerSeconds.disabled=data.mode==='free';
    const level={all:'모든 난이도',basic:'기초',intermediate:'실무',advanced:'심화'}[data.difficulty];
    const source={all:'전체 질문',review:'다시 연습할 질문',bookmarks:'내 북마크',mine:'나만의 질문'}[data.source];
    const time=data.mode==='free'?'시간 제한 없음':`${data.readSeconds?`읽기 ${duration(data.readSeconds)}`:'바로 답변'} · 답변 ${duration(data.answerSeconds)}`;
    form.querySelector('[data-detail-summary]').textContent=[time,data.difficulty!=='all'&&level,data.source!=='all'&&source].filter(Boolean).join(' · ');
    try{sessionStorage.setItem('question.setup',JSON.stringify(data));}catch{}
  }
  const jobButton=form.querySelector('[data-choose-job]');
  const bankLink=ctx.root.querySelector('[data-bank-link]');
  const questions=ctx.root.querySelector('[data-home-questions]');
  let browseRequest=0;
  async function loadQuestions(){
    const request=++browseRequest;
    const query=new URLSearchParams({job:selected.id,type:'technical',size:'7'});
    questions.innerHTML='<p class="home-bank-state" role="status">질문 불러오는 중…</p>';
    try{
      const page=await ctx.api('/api/questions?'+query,{signal});
      if(signal.aborted||request!==browseRequest)return;
      questions.innerHTML=page.items.length?`<ul class="home-question-list">${page.items.map(q=>`
        <li><a href="/questions?${e(new URLSearchParams({job:selected.id,question:q.id}))}" data-route>
          <span><span class="home-question-meta">${e(q.jobId?levelLabel(q.difficulty):'공통 · '+levelLabel(q.difficulty))}</span><strong>${e(q.prompt)}</strong></span>${icon('chevron')}
        </a></li>`).join('')}</ul>`:'<p class="home-bank-state">이 직무의 질문이 아직 없어요.</p>';
    }catch(error){
      if(signal.aborted||request!==browseRequest)return;
      questions.innerHTML=errorBlock(error);
      questions.querySelector('[data-action=retry]').onclick=loadQuestions;
    }
  }
  jobButton.onclick=()=>jobPicker(ctx,selected.id,job=>{
    if(selected.id===job.id)return;
    selected=job;
    jobButton.setAttribute('aria-label',`연습 직무 변경, 현재 ${job.name}`);
    jobButton.querySelector('[data-selected-name]').textContent=job.name;
    bankLink.href=`/questions?job=${encodeURIComponent(job.id)}`;
    update();
    void loadQuestions();
  });
  advanced.addEventListener('keydown',event=>{if(event.key==='Escape'&&advanced.open){event.preventDefault();advanced.open=false;advanced.querySelector('summary').focus();}});
  form.onchange=()=>{clearError(form);update();};update();
  let pending=null;try{pending=JSON.parse(sessionStorage.getItem('question.pendingCreate')||'null');}catch{}
  form.onsubmit=async event=>{
    event.preventDefault();const body=readSetup();
    if(['bookmarks','mine'].includes(body.source)&&!ctx.user){formError(form,{message:'내 북마크·나만의 질문으로 연습하려면 먼저 로그인해주세요.'});return;}
    const serialized=JSON.stringify(body);
    if(!pending||pending.serialized!==serialized)pending={serialized,id:crypto.randomUUID()};
    const requestId=pending.id;
    try{sessionStorage.setItem('question.pendingCreate',JSON.stringify(pending));}catch{}
    clearError(form);
    const button=form.querySelector('[type=submit]');busy(button,true,'질문을 준비하고 있어요…');
    try {
      const session=await ctx.api('/api/practice-sessions',{method:'POST',body:{...body,requestId}});
      // A response from a previous render must not erase a newer creation attempt.
      try{if(JSON.parse(sessionStorage.getItem('question.pendingCreate')||'null')?.id===requestId)sessionStorage.removeItem('question.pendingCreate');}catch{}
      if(signal.aborted)return;
      ctx.navigate(`/practice/${encodeURIComponent(session.id)}`);
    }catch(error){if(signal.aborted)return;formError(form,error);busy(button,false);}
  };
  const continueSlot=ctx.root.querySelector('[data-home-continue]');
  async function loadContinue(){
    try{
      const dashboard=await ctx.api('/api/dashboard',{signal});
      signal.throwIfAborted();
      const s=dashboard.activeSession;
      continueSlot.innerHTML=s?`<a class="home-resume" href="/practice/${e(s.id)}" data-route>
        <span><strong>이어서 연습</strong><small>${e(s.job.name)} · ${s.answeredCount}/${s.questionCount}개 답변</small></span>${icon('arrow')}
      </a>`:'';
    }catch(error){
      if(signal.aborted||error.name==='AbortError')return;
      continueSlot.innerHTML=`<button class="text-button muted" type="button">진행 중인 연습 다시 확인 ${icon('retry')}</button>`;
      continueSlot.querySelector('button').onclick=loadContinue;
    }
  }
  void loadContinue();
  void loadQuestions();
}
