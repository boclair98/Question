export const e = value => String(value ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const paths = {
  arrow:'M5 12h14m-6-6 6 6-6 6', back:'M19 12H5m6-6-6 6 6 6', close:'m6 6 12 12M18 6 6 18', check:'m5 12 4 4L19 6',
  search:'M21 21l-5-5M17 10a7 7 0 1 1-14 0 7 7 0 0 1 14 0', bookmark:'M6 3h12v18l-6-4-6 4Z', plus:'M12 5v14M5 12h14',
  clock:'M12 8v5l3 2M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0', play:'m9 5 11 7-11 7Z', pause:'M9 5v14M15 5v14',
  stop:'M6 6h12v12H6z', record:'M18 12a6 6 0 1 1-12 0 6 6 0 0 1 12 0Z',
  book:'M3 4c5-1 6 0 9 2 3-2 4-3 9-2v15c-5-1-6 0-9 2-3-2-4-3-9-2ZM12 6v15', edit:'m15 3 6 6L9 21H3v-6Zm-3 3 6 6',
  trash:'M3 6h18M9 6V3h6v3M5 6l1 15h12l1-15M10 10v7M14 10v7', chevron:'m9 5 7 7-7 7', down:'m5 9 7 7 7-7',
  grid:'M3 3h7v7H3Zm11 0h7v7h-7ZM3 14h7v7H3Zm11 0h7v7h-7Z', user:'M20 21v-2a7 7 0 0 0-14 0v2M18 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0',
  help:'M9 9a3 3 0 0 1 6 0c0 2-3 2-3 5M12 18v.1M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0', save:'M5 3h12l4 4v14H3V3ZM7 3v6h10V3M7 21v-8h10v8', download:'M12 3v12m-5-5 5 5 5-5M4 17v4h16v-4',
  mic:'M9 5a3 3 0 0 1 6 0v6a3 3 0 0 1-6 0ZM5 10v1a7 7 0 0 0 14 0v-1M12 18v4m-4 0h8', retry:'M20 7v5h-5M4 17v-5h5M6 6a8 8 0 0 1 14 6M4 12a8 8 0 0 0 14 6'
};
export const icon = (name, cls='') => `<svg class="icon ${e(cls)}" width="21" height="21" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.65" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="${paths[name] || paths.arrow}"/></svg>`;
export const typeLabel = v => ({technical:'직무',personality:'인성',mixed:'직무 + 인성',all:'전체 유형'}[v] || v);
export const levelLabel = v => ({basic:'기초',intermediate:'실무',advanced:'심화',all:'모든 난이도'}[v] || v);
export const statusLabel = v => ({active:'진행 중',completed:'완료',abandoned:'중단',draft:'작성 중',answered:'답변 완료',skipped:'건너뜀'}[v] || v);
export const ratingLabel = v => ({unrated:'선택 안 함',again:'다시 연습',okay:'어느 정도',confident:'자신 있어요'}[v] || v);
export const dateLabel = v => v ? new Intl.DateTimeFormat('ko-KR',{month:'long',day:'numeric',hour:'2-digit',minute:'2-digit',timeZone:'Asia/Seoul'}).format(new Date(v)) : '아직 없어요';
export const duration = seconds => seconds >= 3600 ? `${Math.floor(seconds/3600)}시간 ${Math.floor(seconds%3600/60)}분` : seconds >= 60 ? `${Math.floor(seconds/60)}분 ${Math.floor(seconds%60)}초` : `${Math.floor(seconds || 0)}초`;
export const options = (items, selected) => items.map(([value,label]) => `<option value="${e(value)}" ${String(value)===String(selected)?'selected':''}>${e(label)}</option>`).join('');
export const selectField = (name,label,items,selected,extra='') => `<label class="field"><span>${e(label)}</span><select name="${e(name)}" ${extra}>${options(items,selected)}</select></label>`;
export const loading = (message='불러오고 있어요.') => `<div class="loading-block" role="status"><span class="spinner"></span><p>${e(message)}</p></div>`;
export const empty = (title,detail,action='') => `<div class="empty-state">${icon('book')}<h2>${e(title)}</h2><p>${e(detail)}</p>${action}</div>`;
export const errorBlock = (error, retry='retry') => `<div class="error-state" role="alert"><strong>불러오지 못했어요.</strong><p>${e(error.message)}</p><button class="button secondary" type="button" data-action="${e(retry)}">${icon('retry')}다시 시도</button></div>`;
export function formError(form,error) {
  let el=form.querySelector('[data-form-error]');
  if (!el) {el=document.createElement('div');el.dataset.formError='';el.className='form-error';el.setAttribute('role','alert');form.prepend(el);}
  el.textContent=error.message;
  form.querySelectorAll('[aria-invalid]').forEach(x=>x.removeAttribute('aria-invalid'));
  for(const [name,message] of Object.entries(error.fields || {})) {
    const input=form.elements.namedItem(name);
    if (input?.setAttribute) {input.setAttribute('aria-invalid','true');input.title=message;}
  }
  el.tabIndex=-1;el.focus({preventScroll:true});el.scrollIntoView({block:'nearest'});
}
export function clearError(form) {form.querySelector('[data-form-error]')?.remove();}
export function busy(button,value,label='처리 중…') {
  if (!button) return;
  if (value) {button.dataset.label=button.innerHTML;button.disabled=true;button.setAttribute('aria-busy','true');button.textContent=label;}
  else {button.disabled=false;button.removeAttribute('aria-busy');if(button.dataset.label) button.innerHTML=button.dataset.label;}
}
let toastTimeout;
export function toast(message) {const el=document.querySelector('#toast');el.textContent=message;el.hidden=false;clearTimeout(toastTimeout);toastTimeout=setTimeout(()=>el.hidden=true,4500);}
let dialogNumber=0;
export function dialog(title,body,{wide=false,onClose}={}) {
  document.querySelectorAll('dialog[data-app-dialog]').forEach(d=>d.close());
  const trigger=document.activeElement,origin=location.pathname+location.search;
  const d=document.createElement('dialog');const id=`dialog-${++dialogNumber}`;
  d.dataset.appDialog='';d.className=`dialog ${wide?'dialog-wide':''}`;d.setAttribute('aria-labelledby',id);
  d.innerHTML=`<div class="dialog-heading"><h2 id="${id}" tabindex="-1">${e(title)}</h2><button class="icon-button" type="button" data-dialog-close aria-label="닫기">${icon('close')}</button></div><div class="dialog-body">${body}</div>`;
  document.body.append(d);
  d.addEventListener('click',event=>{if(event.target.closest('[data-dialog-close]'))d.close();if(event.target===d){const r=d.getBoundingClientRect();if(event.clientX<r.left||event.clientX>r.right||event.clientY<r.top||event.clientY>r.bottom)d.close();}});
  d.addEventListener('close',()=>{onClose?.();d.remove();if(location.pathname+location.search===origin&&!document.querySelector('dialog[open]')){const target=trigger?.isConnected?trigger:document.querySelector('#main');target?.focus({preventScroll:true});}},{once:true});
  d.showModal();d.querySelector('h2').focus({preventScroll:true});return d;
}
export async function confirmDialog(title,message,confirmLabel='삭제하기') {
  return new Promise(resolve=>{
    let decided=false;
    const d=dialog(title,`<p>${e(message)}</p><div class="dialog-actions"><button class="button secondary" data-dialog-close type="button">취소</button><button class="button danger" type="button" data-confirm>${e(confirmLabel)}</button></div>`,{onClose:()=>{if(!decided)resolve(false);}});
    d.querySelector('[data-confirm]').onclick=()=>{decided=true;d.close();resolve(true);};
  });
}
export function showGuide() {
  dialog('연습 도움말',`<ol class="guide-steps"><li><strong>준비할 직무와 조건을 골라요.</strong><p>직무·인성 질문을 섞거나 한 유형에 집중할 수 있어요. 로그인 없이도 시작할 수 있어요.</p></li><li><strong>질문을 읽고 소리 내어 답해요.</strong><p>타이머는 시간 감각을 돕는 도구예요. 타이머가 끝나면 시간 없이 이어서 답할 수 있어요. ‘녹음 시작’을 누르면 마이크 사용을 요청해요.</p></li><li><strong>들어보고 답변을 남겨요.</strong><p>녹음을 멈추면 먼저 들을 수 있어요. ‘녹음 저장’으로 기록에 보관한 뒤, 답변을 마쳤으면 ‘답변 완료’를 눌러 주세요.</p></li><li><strong>기록에서 이어가거나 복습해요.</strong><p>비회원 기록은 현재 브라우저 세션에서만 접근할 수 있어요. 같은 세션에서 가입·로그인하면 계정에 연결돼요. 개인 질문·북마크는 계정이 필요해요.</p></li></ol><p class="notice">질문은 서비스가 작성한 연습 자료예요. 공식 기출·실제 기업 출제·합격 예측 자료가 아니에요. 민감한 개인정보나 회사의 비공개 정보는 답변에 적지 마세요.</p><button class="button primary full" data-dialog-close type="button">닫기</button>`);
}
export function pagination(page,href) {if(page.totalPages<=1)return '';return `<nav class="pagination" aria-label="페이지 이동"><a class="button secondary ${page.page<=0?'disabled':''}" ${page.page<=0?'aria-disabled="true" tabindex="-1"':`href="${e(href(page.page-1))}" data-route`}>${icon('back')}이전</a><span>${page.page+1} / ${page.totalPages}</span><a class="button secondary ${page.page+1>=page.totalPages?'disabled':''}" ${page.page+1>=page.totalPages?'aria-disabled="true" tabindex="-1"':`href="${e(href(page.page+1))}" data-route`}>다음${icon('arrow')}</a></nav>`;}


// The same Markdown breakpoint controls CSS layout and disclosure behavior.
export function mobileLayoutQuery(){
  const width=getComputedStyle(document.documentElement).getPropertyValue('--breakpoint-mobile').trim();
  return matchMedia(`(max-width: ${width||'700px'})`);
}
export function responsiveDisclosure(details){
  const media=mobileLayoutQuery();
  const apply=()=>{
    const focused=document.activeElement;
    details.open=!media.matches;
    if(media.matches&&details.contains(focused)&&focused!==details.querySelector('summary'))details.querySelector('summary').focus({preventScroll:true});
    else if(!media.matches&&focused===details.querySelector('summary'))details.querySelector('select,input')?.focus({preventScroll:true});
  };
  apply();media.addEventListener('change',apply);
  return ()=>media.removeEventListener('change',apply);
}
