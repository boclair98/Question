import {e,icon,options,selectField,typeLabel,levelLabel,empty,errorBlock,dialog,toast,busy,formError,clearError,confirmDialog,pagination,responsiveDisclosure} from '../ui.js';
import {selectedPractice} from '../selected-practice.js';

export function questionMeta(ctx,q){return `<div class="question-meta"><span>${e(q.jobId?ctx.jobName(q.jobId):'모든 직무 공통')}</span><span aria-hidden="true">·</span><span>${e(typeLabel(q.type))}</span><span class="chip">${e(levelLabel(q.difficulty))}</span>${q.source==='personal'?'<span class="chip lime">나만의 질문</span>':''}</div>`;}
function bookmarkMarkup(q){return `<button type="button" class="icon-button bookmark-button" data-bookmark="${e(q.id)}" aria-label="${q.bookmarked?'북마크 해제':'북마크에 저장'}" aria-pressed="${q.bookmarked}">${icon('bookmark')}</button>`;}
export async function toggleBookmark(ctx,q,button){
  if(!ctx.user){dialog('나만의 북마크를 모아봐요.',`<p>계정에 로그인하면 다시 연습하고 싶은 질문을 저장할 수 있어요.</p><div class="dialog-actions"><a class="button primary" href="/login?next=${encodeURIComponent(location.pathname+location.search)}" data-route>로그인하기 ${icon('arrow')}</a><button class="button secondary" data-dialog-close type="button">계속 둘러보기</button></div>`);return;}
  button.disabled=true;
  try{
    const result=await ctx.api(`/api/bookmarks/${encodeURIComponent(q.id)}`,{method:q.bookmarked?'DELETE':'POST'});
    q.bookmarked=result.bookmarked;
    button.setAttribute('aria-pressed',String(q.bookmarked));button.setAttribute('aria-label',q.bookmarked?'북마크 해제':'북마크에 저장');
    toast(q.bookmarked?'북마크에 저장했어요.':'북마크를 해제했어요.');
  }catch(error){toast(error.message);}finally{button.disabled=false;}
}
export async function questionDialog(ctx,id,{onChanged}={}){
  const signal=ctx.signal;
  const d=dialog('질문 살펴보기','<div class="loading-block" role="status"><span class="spinner"></span><p>질문을 불러오고 있어요.</p></div>',{wide:true});
  let q;
  async function load(){
    try{
      q=await ctx.api(`/api/questions/${encodeURIComponent(id)}`,{signal});if(!d.isConnected||signal.aborted)return;
      d.querySelector('.dialog-body').innerHTML=`<article class="question-detail">${questionMeta(ctx,q)}<h3 class="question-prompt">${e(q.prompt)}</h3><section><h3>이 질문의 의도</h3><p>${e(q.intent||'나의 판단과 경험을 구체적으로 설명하는 연습이에요.')}</p></section><section><h3>답변 점검 포인트</h3>${q.answerGuide?.length?`<ul>${q.answerGuide.map(x=>`<li>${e(x)}</li>`).join('')}</ul>`:'<p>아직 작성된 점검 포인트가 없어요.</p>'}</section><section><h3>이어서 생각해볼 질문</h3>${q.followUps?.length?`<ol>${q.followUps.map(x=>`<li>${e(x)}</li>`).join('')}</ol>`:'<p>본인의 선택 이유와 다른 대안을 한 번 더 생각해보세요.</p>'}</section>${q.tags?.length?`<div class="filter-active">${q.tags.map(t=>`<span class="chip">${e(t)}</span>`).join('')}</div>`:''}<p class="helper" style="margin-top:18px">${q.source==='curated'?'서비스가 작성한 연습용 질문이에요. 공식 기출이나 실제 기업의 출제를 뜻하지 않아요.':'본인에게만 보이는 질문이에요. 삭제해도 기존 연습 기록의 질문은 남아요.'}</p><div class="dialog-actions">${bookmarkMarkup(q)}${q.owned?`<button class="button secondary" type="button" data-edit>${icon('edit')}수정</button><button class="button danger" type="button" data-delete>${icon('trash')}삭제</button>`:''}<button class="button primary" type="button" data-practice-question>이 질문 연습하기 ${icon('arrow')}</button></div></article>`;
      d.querySelector('[data-bookmark]').onclick=event=>toggleBookmark(ctx,q,event.currentTarget);
      d.querySelector('[data-practice-question]').onclick=()=>selectedPractice(ctx,[q],{jobId:new URLSearchParams(location.search).get('job')});
      d.querySelector('[data-edit]')?.addEventListener('click',()=>{d.close();questionForm(ctx,q,onChanged);});
      d.querySelector('[data-delete]')?.addEventListener('click',async()=>{
        const yes=await confirmDialog('이 질문을 삭제할까요?','나만의 질문 은행에서 삭제해요. 이전 연습 기록에 보관된 질문과 답변은 남아요.');
        if(signal.aborted)return;
        if(!yes){questionDialog(ctx,id,{onChanged});return;}
        try{await ctx.api(`/api/questions/${encodeURIComponent(q.id)}?version=${q.version}`,{method:'DELETE'});if(signal.aborted)return;toast('질문을 삭제했어요.');onChanged?.(null);}
        catch(error){if(signal.aborted)return;toast(error.message);questionDialog(ctx,id,{onChanged});}
      });
    }catch(error){if(error.name==='AbortError')return;if(!d.isConnected)return;d.querySelector('.dialog-body').innerHTML=errorBlock(error);d.querySelector('[data-action=retry]').onclick=load;}
  }
  await load();return d;
}
export function questionForm(ctx,question=null,onSaved){
  if(!ctx.user){ctx.navigate('/login?next='+encodeURIComponent('/questions?add=1'));return;}
  const signal=ctx.signal;
  const q=question||{jobId:'',type:'technical',difficulty:'basic',prompt:'',intent:'',answerGuide:[],followUps:[],tags:[]};
  let version=q.version;
  const d=dialog(question?'나만의 질문 수정':'나만의 질문 추가',`<p class="helper" style="margin-bottom:20px">나만 볼 수 있는 질문이에요.</p><form id="question-form"><div class="field-grid">${selectField('jobId','연습 직무',[['','모든 직무 공통'],...ctx.catalog.jobs.map(j=>[j.id,j.name])],q.jobId||'')}${selectField('type','질문 유형',[['technical','직무'],['personality','인성']],q.type)}</div>${selectField('difficulty','질문 난이도',[['basic','기초'],['intermediate','실무'],['advanced','심화']],q.difficulty)}<label class="field"><span>질문 <small>필수 · 10~2,000자</small></span><textarea name="prompt" required minlength="10" maxlength="2000" rows="3" placeholder="내가 준비하고 싶은 질문을 적어주세요.">${e(q.prompt)}</textarea></label><label class="field"><span>질문의 의도 <small>선택</small></span><textarea name="intent" maxlength="2000" rows="2" placeholder="이 질문에서 설명하고 싶은 경험이나 판단은 무엇인가요?">${e(q.intent)}</textarea></label><label class="field"><span>답변 점검 포인트 <small>한 줄에 하나씩 · 최대 10개</small></span><textarea name="answerGuide" maxlength="10009" rows="3" placeholder="상황과 문제를 구체적으로 설명했는가?&#10;나의 선택과 그 이유가 드러나는가?">${e(q.answerGuide.join('\n'))}</textarea></label><label class="field"><span>후속 질문 <small>한 줄에 하나씩 · 최대 10개</small></span><textarea name="followUps" maxlength="10009" rows="2" placeholder="다른 대안은 무엇이었나요?">${e(q.followUps.join('\n'))}</textarea></label><label class="field"><span>태그 <small>쉼표로 구분</small></span><input name="tags" maxlength="300" value="${e(q.tags.join(', '))}" placeholder="예: 프로젝트, 협업, 문제 해결"></label><div data-question-conflict></div><div class="dialog-actions"><button class="button secondary" type="button" data-dialog-close>취소</button><button class="button primary" type="submit">${icon('save')}질문 저장하기</button></div></form>`,{wide:true});
  const form=d.querySelector('form');
  form.onsubmit=async event=>{
    event.preventDefault();clearError(form);const f=new FormData(form);
    const lines=name=>String(f.get(name)).split('\n').map(x=>x.trim()).filter(Boolean);
    const answerGuide=lines('answerGuide'),followUps=lines('followUps');
    if([answerGuide,followUps].some(list=>list.length>10||list.some(s=>s.length>1000))){formError(form,{message:'점검 포인트와 후속 질문은 각각 10개까지, 한 항목은 1,000자까지 입력해주세요.'});return;}
    const tags=String(f.get('tags')).split(',').map(x=>x.trim()).filter(Boolean);
    if(tags.length>10||tags.some(t=>t.length>40)){formError(form,{message:'태그는 10개까지, 한 태그는 40자까지 입력해주세요.'});return;}
    const body={jobId:f.get('jobId')||null,type:f.get('type'),difficulty:f.get('difficulty'),prompt:String(f.get('prompt')).trim(),intent:String(f.get('intent')).trim(),answerGuide,followUps,tags,...(question?{version}: {})};
    const b=form.querySelector('[type=submit]');busy(b,true,'저장 중…');
    try{
      const saved=await ctx.api(question?`/api/questions/${encodeURIComponent(q.id)}`:'/api/questions',{method:question?'PUT':'POST',body});
      const stillOpen=d.isConnected;d.close();toast('나만의 질문을 저장했어요.');if(stillOpen&&!signal.aborted)onSaved?.(saved);
    }catch(error){
      if(signal.aborted||!d.isConnected||!d.open)return;
      formError(form,error);busy(b,false);
      if(error.status===409&&question){
        const target=form.querySelector('[data-question-conflict]');target.innerHTML='<div class="notice warning"><strong>다른 곳에서 질문이 바뀌었어요.</strong><p>입력한 내용은 보존했어요. 최신 질문을 확인한 뒤 저장할 수 있어요.</p><button type="button" class="button secondary" data-check-latest>최신 질문 확인</button><div data-latest></div></div>';
        target.querySelector('[data-check-latest]').onclick=async ev=>{
          const btn=ev.currentTarget;busy(btn,true);
          try{
            const latest=await ctx.api(`/api/questions/${encodeURIComponent(q.id)}`);version=latest.version;
            target.querySelector('[data-latest]').innerHTML=`<p style="margin-top:15px"><strong>현재 서버의 질문</strong><br>${e(latest.prompt)}</p><p>현재 입력을 저장하면 이 버전을 덮어써요. 내용을 비교한 뒤 다시 ‘질문 저장하기’를 눌러주세요.</p>`;btn.remove();
          }catch(err){toast(err.message);busy(btn,false);}
        };
      }
    }
  };
}

export async function renderQuestions(ctx,url){
  const signal=ctx.signal;
  const p=url.searchParams;
  const filters={job:p.get('job')||'all',type:p.get('type')||'all',difficulty:p.get('difficulty')||'all',q:p.get('q')||'',bookmarked:p.get('bookmarked')==='true',mine:p.get('mine')==='true',page:Math.max(0,Number(p.get('page'))||0),size:12};
  const activeLabels=[filters.job!=='all'?ctx.jobName(filters.job):null,filters.type!=='all'?typeLabel(filters.type):null,filters.difficulty!=='all'?levelLabel(filters.difficulty):null,filters.bookmarked?'내 북마크':null,filters.mine?'나만의 질문':null].filter(Boolean);
  ctx.root.innerHTML=`<div class="page-heading"><div><h1>질문 은행</h1></div><button class="button secondary" type="button" data-add-question>${icon('plus')}나만의 질문</button></div><form id="question-filters"><div class="bank-search"><label class="search-box">${icon('search')}<span class="sr-only">질문 검색</span><input type="search" name="q" maxlength="120" placeholder="질문이나 키워드 검색" value="${e(filters.q)}"></label><button type="submit" class="button primary">검색</button></div><div class="bank-filter-panel"><details data-bank-filters><summary><span><strong>필터</strong><small>${e(activeLabels.join(' · ')||'모든 직무 · 전체 유형 · 모든 난이도')}</small></span>${icon('down')}</summary><div><div class="bank-filter-fields">${selectField('job','직무',[['all','모든 직무'],...ctx.catalog.jobs.map(j=>[j.id,j.name])],filters.job)}${selectField('type','유형',[['all','전체 유형'],['technical','직무'],['personality','인성']],filters.type)}${selectField('difficulty','난이도',[['all','모든 난이도'],['basic','기초'],['intermediate','실무'],['advanced','심화']],filters.difficulty)}</div><div class="bank-filter-footer"><div class="filter-checks"><label class="check-field"><input type="checkbox" name="bookmarked" ${filters.bookmarked?'checked':''}>내 북마크</label><label class="check-field"><input type="checkbox" name="mine" ${filters.mine?'checked':''}>나만의 질문</label><a class="text-button muted" href="/questions" data-route>조건 초기화</a></div><button class="button secondary small" type="submit">필터 적용 ${icon('check')}</button></div></div></details></div></form><div data-question-content><div class="loading-block" role="status"><span class="spinner"></span><p>질문을 불러오고 있어요.</p></div></div>`;
  const form=ctx.root.querySelector('#question-filters'),content=ctx.root.querySelector('[data-question-content]');
  function href(page,extra={}){const s=new URLSearchParams();for(const[k,v]of Object.entries({...filters,page,...extra}))if(v!==false&&v!==''&&v!=='all')s.set(k,String(v));return '/questions?'+s.toString();}
  ctx.setCleanup(responsiveDisclosure(form.querySelector('[data-bank-filters]')));
  const onChanged=saved=>ctx.navigate(href(filters.page,{question:saved?.id||''}),{replace:true});
  ctx.root.querySelector('[data-add-question]').onclick=()=>questionForm(ctx,null,onChanged);
  form.onsubmit=event=>{
    event.preventDefault();const f=new FormData(form);const params=new URLSearchParams();
    for(const name of ['q','job','type','difficulty'])if(f.get(name)&&f.get(name)!=='all')params.set(name,String(f.get(name)));
    for(const name of ['bookmarked','mine'])if(f.get(name))params.set(name,'true');
    ctx.navigate('/questions?'+params.toString());
  };
  let page;
  async function load(){
    if(!ctx.user&&(filters.bookmarked||filters.mine)){
      content.innerHTML=empty('나만의 질문은 계정에 모아봐요.','로그인하면 북마크와 직접 만든 질문을 볼 수 있어요.',`<div class="row flex-wrap"><a class="button primary" href="/login?next=${encodeURIComponent(location.pathname+location.search)}" data-route>로그인하기 ${icon('arrow')}</a><a class="button secondary" href="/questions" data-route>모든 질문 보기</a></div>`);return;
    }
    try{
      const params=new URLSearchParams(Object.entries(filters).map(([k,v])=>[k,String(v)]));
      page=await ctx.api('/api/questions?'+params,{signal});signal.throwIfAborted();
      content.innerHTML=`<div class="question-list-head"><span>${page.totalElements.toLocaleString('ko-KR')}개의 질문 ${filters.job!=='all'?'· 공통 질문 포함':''}</span></div>${page.items.length?`<div class="question-list">${page.items.map(q=>`<article class="question-row"><a href="${e(href(filters.page,{question:q.id}))}" data-route class="question-open">${questionMeta(ctx,q)}<h2>${e(q.prompt)}</h2></a>${bookmarkMarkup(q)}</article>`).join('')}</div>${pagination(page,index=>href(index))}`:empty('조건에 맞는 질문이 없어요.','검색어를 줄이거나 다른 직무·유형·난이도로 찾아보세요.',`<a class="button secondary" href="/questions" data-route>모든 질문 보기 ${icon('arrow')}</a>`)}`;
      content.querySelectorAll('[data-bookmark]').forEach(b=>b.onclick=()=>toggleBookmark(ctx,page.items.find(q=>q.id===b.dataset.bookmark),b));
    }catch(error){if(error.name==='AbortError')return;content.innerHTML=errorBlock(error);content.querySelector('[data-action=retry]').onclick=load;}
  }
  await load();
  signal.throwIfAborted();
  if(p.get('question'))await questionDialog(ctx,p.get('question'),{onChanged});
  else if(p.get('add')==='1'||p.get('new')==='1')questionForm(ctx,null,onChanged);
}
