import {api,refreshBootstrap,identity} from './api.js';
import {e,icon,loading,errorBlock,dialog,showGuide,toast,busy} from './ui.js';
import {renderHome} from './pages/home.js';
import {renderReviewQueue} from './pages/review-queue.js';
import {renderQuestions} from './pages/questions.js';
import {renderPractice} from './pages/practice.js';
import {renderHistory,renderReview} from './pages/history.js';
import {renderAuth,renderSettings,clearDraftStorage} from './pages/account.js';

const root=document.querySelector('#main');
let catalog=null, routeController=null, cleanup=null, leaveCheck=null, routeNumber=0;
let routeAddress=location.pathname+location.search+location.hash;
const context={api,root,get user(){return identity();},get catalog(){return catalog;},navigate,refreshAccount,
  get signal(){return routeController.signal;},setCleanup(fn){cleanup=fn;},setLeaveCheck(fn){leaveCheck=fn;},
  replaceAddress(url){history.replaceState({},'',url);routeAddress=url;},
  jobName:id=>catalog?.jobs.find(j=>j.id===id)?.name||'공통 질문'};

function header() {
  const user=identity(),account=document.querySelector('#account-nav');
  account.innerHTML=user?`<a class="user-link" href="/settings" data-route>${icon('user')}<span>${e(user.name)}님</span></a>`:`<a class="login-link" href="/login" data-route>로그인</a><a class="nav-signup" href="/signup" data-route>회원가입</a>`;
  const section=location.pathname==='/questions'?'questions':location.pathname==='/review'?'review':location.pathname.startsWith('/history')?'history':location.pathname==='/'||location.pathname.startsWith('/practice/')?'home':'';
  document.querySelectorAll('[data-nav]').forEach(a=>{if(a.dataset.nav===section)a.setAttribute('aria-current','page');else a.removeAttribute('aria-current');});
}
async function refreshAccount(){await refreshBootstrap();header();}
function navigate(url,{replace=false}={}) {
  const target=new URL(url,location.origin);
  if(target.origin!==location.origin || leaveCheck?.()===false)return;
  history[replace?'replaceState':'pushState']({},'',target.pathname+target.search+target.hash);route();
}
async function route() {
  const number=++routeNumber;
  cleanup?.();cleanup=null;leaveCheck=null;
  routeController?.abort();routeController=new AbortController();
  document.querySelectorAll('dialog[data-app-dialog]').forEach(d=>d.close());
  header();root.innerHTML=loading();window.scrollTo({top:0,behavior:'instant'});root.focus({preventScroll:true});
  const path=location.pathname,url=new URL(location.href);
  routeAddress=url.pathname+url.search+url.hash;
  root.dataset.page=path.split('/')[1]||'home';
  document.body.dataset.page=root.dataset.page;
  try {
    let title;
    if(path==='/'){title='면접 연습';await renderHome(context,url);}
    else if(path==='/questions'){title='질문 은행';await renderQuestions(context,url);}
    else if(path==='/review'){title='복습 노트';await renderReviewQueue(context,url);}
    else if(/^\/practice\/[^/]+$/.test(path)){title='답변 연습';await renderPractice(context,decodeURIComponent(path.split('/')[2]),url);}
    else if(path==='/history'){title='나의 기록';await renderHistory(context,url);}
    else if(/^\/history\/[^/]+$/.test(path)){title='연습 복습';await renderReview(context,decodeURIComponent(path.split('/')[2]),url);}
    else if(path==='/login'||path==='/signup'){title=path==='/login'?'로그인':'회원가입';await renderAuth(context,path.slice(1),url);}
    else if(path==='/settings'){title='계정 설정';await renderSettings(context,url);}
    else{title='페이지 없음';root.innerHTML='<div class="empty-state"><h1>페이지를 찾을 수 없어요.</h1><p>주소를 확인하거나 연습 준비 화면으로 돌아가주세요.</p><a class="button primary" href="/" data-route>연습 준비로</a></div>';}
    if(number!==routeNumber)return;
    document.title=`${title} · 면접질문서비스`;
  } catch(error) {
    if(error.name==='AbortError'||number!==routeNumber)return;
    root.innerHTML=errorBlock(error);root.querySelector('[data-action=retry]').onclick=route;
  }
}
async function start(){
  try {
    await refreshBootstrap();
    catalog=await api('/api/catalog');
    header();await route();
  }catch(error){root.innerHTML=errorBlock(error);root.querySelector('[data-action=retry]').onclick=start;}
}
document.addEventListener('click',event=>{
  const a=event.target.closest('a[data-route]');
  if(!a||event.button!==0||event.metaKey||event.ctrlKey||event.shiftKey||event.altKey||a.target==='_blank')return;
  event.preventDefault();navigate(a.href);
});
window.addEventListener('popstate',()=>{
  if(leaveCheck?.()===false){history.pushState({},'',routeAddress);return;}
  route();
});
document.querySelector('#guide-link').onclick=showGuide;
document.querySelector('#mobile-menu').onclick=()=>{
  const user=identity();
  const practiceLinks=document.body.dataset.page==='practice'?`<a href="/" data-route>연습 ${icon('arrow')}</a><a href="/questions" data-route>질문 은행 ${icon('book')}</a><a href="/review" data-route>복습 ${icon('retry')}</a><a href="/history" data-route>기록 ${icon('clock')}</a>`:'';
  const d=dialog('전체 메뉴',`<nav class="menu-list" aria-label="전체 메뉴">${practiceLinks}<button type="button" data-guide>연습 도움말 ${icon('help')}</button><hr class="menu-separator">${user?`<a href="/settings" data-route>계정 설정 ${icon('user')}</a><button type="button" data-logout>로그아웃 ${icon('arrow')}</button>`:`<a href="/login" data-route>로그인 ${icon('arrow')}</a><a href="/signup" data-route>회원가입 ${icon('arrow')}</a>`}</nav>`);
  d.querySelector('[data-guide]').onclick=showGuide;
  d.querySelector('[data-logout]')?.addEventListener('click',async event=>{
    if(leaveCheck?.()===false)return;
    const b=event.currentTarget;busy(b,true);
    try {
      await api('/api/auth/logout',{method:'POST',body:{}});
      clearDraftStorage();
      cleanup?.({discard:true});
      cleanup=null;leaveCheck=null;routeController?.abort();
      location.replace('/');
    }
    catch(error){busy(b,false);toast(error.message);}
  });
};
window.addEventListener('question:identity',header);
start();
