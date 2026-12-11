import {e,icon,selectField,formError,clearError,busy,toast,dialog} from '../ui.js';
import {clearPracticeLocal} from '../draft-storage.js';

function safeNext(value){return value&&value.startsWith('/')&&!value.startsWith('//')&&!value.includes('\\')?value:'/history';}
export async function renderAuth(ctx,kind,url){
  const signal=ctx.signal;
  if(ctx.user){ctx.navigate(safeNext(url.searchParams.get('next')),{replace:true});return;}
  const signup=kind==='signup',next=safeNext(url.searchParams.get('next'));
  ctx.root.innerHTML=`<div class="auth-layout"><form class="auth-form" id="auth-form"><h1>${signup?'회원가입':'로그인'}</h1><p class="helper">이 브라우저의 비회원 연습은 ${signup?'가입':'로그인'}하면 계정에 연결돼요.</p>${signup?'<label class="field"><span>이름</span><input name="name" required minlength="2" maxlength="40" autocomplete="name" placeholder="2~40자"></label>':''}<label class="field"><span>이메일</span><input type="email" name="email" required maxlength="254" autocomplete="username" inputmode="email" placeholder="name@example.com" spellcheck="false"></label><label class="field"><span>비밀번호</span><input type="password" name="password" required ${signup?'minlength="8"':''} maxlength="128" autocomplete="${signup?'new-password':'current-password'}" placeholder="${signup?'8자 이상':'비밀번호를 입력해주세요'}"></label>${signup?'<label class="field"><span>비밀번호 확인</span><input type="password" name="passwordConfirm" required minlength="8" maxlength="128" autocomplete="new-password" placeholder="한 번 더 입력해주세요"></label><p class="helper auth-privacy">이름·이메일과 저장한 연습을 보관해요. 계정 설정에서 내보내거나 삭제할 수 있어요.</p>':''}<button type="submit" class="button primary full large">${signup?'회원가입':'로그인'} ${icon('arrow')}</button><p class="helper">${signup?'이미 계정이 있나요?':'아직 계정이 없나요?'} <a href="/${signup?'login':'signup'}?next=${encodeURIComponent(next)}" data-route>${signup?'로그인':'회원가입'}</a></p><a class="text-button muted" href="/" data-route>비회원으로 연습 ${icon('arrow')}</a></form></div>`;
  const form=ctx.root.querySelector('form');
  form.onsubmit=async event=>{
    event.preventDefault();clearError(form);const f=new FormData(form);
    if(signup&&f.get('password')!==f.get('passwordConfirm')){formError(form,{message:'비밀번호 확인이 일치하지 않아요.',fields:{passwordConfirm:'비밀번호를 다시 확인해주세요.'}});return;}
    const button=form.querySelector('[type=submit]');busy(button,true,signup?'연습실을 만드는 중…':'로그인 중…');
    try{
      if(signup)await ctx.api('/api/auth/register',{method:'POST',body:{name:String(f.get('name')).trim(),email:String(f.get('email')).trim(),password:f.get('password')}});
      else await ctx.api('/api/auth/login',{method:'POST',form:true,body:{username:String(f.get('email')).trim(),password:f.get('password')}});
      await ctx.refreshAccount();form.reset();if(signal.aborted)return;toast(signup?'나의 연습실을 만들었어요.':'로그인했어요.');ctx.navigate(next,{replace:true});
    }catch(error){formError(form,error);busy(button,false);}
  };
}
export async function renderSettings(ctx){
  if(!ctx.user){ctx.navigate('/login?next=/settings',{replace:true});return;}
  const user=ctx.user;
  ctx.root.innerHTML=`<div class="page-heading"><div><h1>계정 설정</h1></div><button class="button secondary" type="button" data-logout>로그아웃 ${icon('arrow')}</button></div><div class="settings-layout"><nav class="settings-aside" aria-label="계정 설정 항목"><a href="#profile">프로필</a><a href="#password">비밀번호 변경</a><a href="#data">나의 데이터</a><a href="#delete-account">회원 탈퇴</a></nav><div><section class="settings-section" id="profile"><h2>프로필</h2><form data-profile><label class="field"><span>이름</span><input name="name" required minlength="2" maxlength="40" value="${e(user.name)}" autocomplete="name"></label><label class="field"><span>이메일 <small>로그인에 사용하는 이메일</small></span><input type="email" value="${e(user.email)}" readonly aria-readonly="true"></label>${selectField('preferredJob','기본 연습 직무',[['','선택하지 않음'],...ctx.catalog.jobs.map(j=>[j.id,j.name])],user.preferredJob||'')}<button class="button primary" type="submit">변경사항 저장 ${icon('check')}</button></form></section><section class="settings-section" id="password"><h2>비밀번호 변경</h2><form data-password><label class="field"><span>현재 비밀번호</span><input type="password" name="currentPassword" required maxlength="128" autocomplete="current-password"></label><label class="field"><span>새 비밀번호 <small>8~128자</small></span><input type="password" name="newPassword" required minlength="8" maxlength="128" autocomplete="new-password"></label><label class="field"><span>새 비밀번호 확인</span><input type="password" name="passwordConfirm" required minlength="8" maxlength="128" autocomplete="new-password"></label><button class="button secondary" type="submit">비밀번호 변경</button></form></section><section class="settings-section" id="data"><h2>데이터 내보내기</h2><p>프로필·나만의 질문·북마크·연습과 답변을 JSON 파일로 내려받을 수 있어요. 녹음 파일은 나의 기록에서 답변별로 내려받을 수 있어요.</p><button type="button" class="button secondary" data-export>${icon('download')}나의 데이터 내보내기</button><div data-export-status class="helper" role="status" style="margin-top:12px"></div><div class="notice" style="margin-top:20px">계정의 기록은 직접 삭제하거나 탈퇴하기 전까지 보관돼요. 비회원 기록은 마지막 사용 후 7일이 지나면 정리돼요. 내려받은 답변 파일에는 직접 적은 개인정보가 있을 수 있으니 보관 위치를 확인해주세요.</div></section><section class="settings-section" id="delete-account"><h2 class="danger-title">회원 탈퇴</h2><p>탈퇴하면 계정·나만의 질문·북마크·연습 기록과 녹음이 삭제돼요. 되돌릴 수 없으니 필요한 기록을 먼저 내보내주세요.</p><button class="button danger" type="button" data-delete-account>회원 탈퇴</button></section></div></div>`;
  const profile=ctx.root.querySelector('[data-profile]');
  profile.onsubmit=async event=>{
    event.preventDefault();clearError(profile);const f=new FormData(profile),b=profile.querySelector('[type=submit]');busy(b,true,'저장 중…');
    try{await ctx.api('/api/account',{method:'PUT',body:{name:String(f.get('name')).trim(),preferredJob:f.get('preferredJob')||null}});await ctx.refreshAccount();toast('프로필을 저장했어요.');}catch(error){formError(profile,error);}finally{busy(b,false);}
  };
  const password=ctx.root.querySelector('[data-password]');
  password.onsubmit=async event=>{
    event.preventDefault();clearError(password);const f=new FormData(password);
    if(f.get('newPassword')!==f.get('passwordConfirm')){formError(password,{message:'새 비밀번호와 확인이 일치하지 않아요.',fields:{passwordConfirm:'비밀번호를 확인해주세요.'}});return;}
    const b=password.querySelector('[type=submit]');busy(b,true,'변경 중…');
    try{await ctx.api('/api/account/password',{method:'POST',body:{currentPassword:f.get('currentPassword'),newPassword:f.get('newPassword')}});password.reset();toast('비밀번호를 변경했어요.');}catch(error){formError(password,error);}finally{busy(b,false);}
  };
  ctx.root.querySelector('[data-logout]').onclick=async event=>{
    const b=event.currentTarget;busy(b,true);
    try{await ctx.api('/api/auth/logout',{method:'POST',body:{}});clearDraftStorage();await ctx.refreshAccount();toast('로그아웃했어요.');ctx.navigate('/');}catch(error){toast(error.message);busy(b,false);}
  };
  ctx.root.querySelector('[data-export]').onclick=async event=>{
    const b=event.currentTarget,status=ctx.root.querySelector('[data-export-status]');busy(b,true,'내 기록을 준비하는 중…');status.textContent='';
    try{
      const result=await ctx.api('/api/account/export');
      const blob=new Blob([JSON.stringify(result,null,2)],{type:'application/json;charset=utf-8'}),href=URL.createObjectURL(blob),a=document.createElement('a');
      a.href=href;a.download=`question-records-${new Date().toISOString().slice(0,10)}.json`;document.body.append(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(href),10000);status.textContent='내보내기 파일을 준비했어요. 브라우저의 다운로드 목록을 확인해주세요.';
    }catch(error){status.textContent=error.message;status.className='error-inline';}finally{busy(b,false);}
  };
  ctx.root.querySelector('[data-delete-account]').onclick=()=>{
    const d=dialog('계정과 기록을 삭제할까요?',`<p>계정·나만의 질문·북마크·연습과 답변이 모두 삭제돼요. 삭제 후에는 복구할 수 없어요.</p><form style="margin-top:22px"><label class="field"><span>현재 비밀번호</span><input type="password" name="password" required maxlength="128" autocomplete="current-password"></label><label class="check-field"><input type="checkbox" required>삭제할 내용을 확인했어요.</label><div class="dialog-actions"><button class="button secondary" type="button" data-dialog-close>취소</button><button class="button danger" type="submit">계정과 기록 삭제</button></div></form>`);
    const form=d.querySelector('form');form.onsubmit=async event=>{
      event.preventDefault();clearError(form);const b=form.querySelector('[type=submit]');busy(b,true,'삭제 중…');
      try{await ctx.api('/api/account',{method:'DELETE',body:{password:new FormData(form).get('password')}});clearDraftStorage();await ctx.refreshAccount();d.close();toast('계정과 기록을 삭제했어요.');ctx.navigate('/');}catch(error){formError(form,error);busy(b,false);}
    };
  };
}
export function clearDraftStorage(){clearPracticeLocal();}
