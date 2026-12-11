// Same-origin session API. Tokens and credentials are never persisted or logged.
let bootstrap = null;
export class ApiError extends Error {
  constructor(status, body) {
    super(body?.message || (status === 0 ? '연결이 끊겼어요. 입력은 그대로 두고 다시 시도해주세요.' : '요청을 처리하지 못했어요. 다시 시도해주세요.'));
    this.status = status;
    this.code = body?.code;
    this.fields = body?.fieldErrors || {};
    this.current = body?.current;
  }
}
export async function api(path, { method = 'GET', body, signal, form = false, csrfRetry = true } = {}) {
  const headers = { Accept: 'application/json' };
  const audio = body instanceof Blob;
  if (method !== 'GET' && method !== 'HEAD' && bootstrap?.csrf) headers[bootstrap.csrf.headerName] = bootstrap.csrf.token;
  if (body !== undefined) headers['Content-Type'] = audio ? body.type : form ? 'application/x-www-form-urlencoded;charset=UTF-8' : 'application/json';
  let response;
  try {
    response = await fetch(path, { method, headers, credentials: 'same-origin', signal,
      body: body === undefined || audio ? body : form ? new URLSearchParams(body).toString() : JSON.stringify(body) });
  } catch (error) {
    if (error.name === 'AbortError') throw error;
    throw new ApiError(0);
  }
  const contentType = response.headers.get('content-type') || '';
  let result;
  if (contentType.includes('json')) {
    try { result = await response.json(); } catch (error) { if(error.name==='AbortError')throw error; throw new ApiError(response.status, {message:'서버 응답을 읽지 못했어요. 저장 상태를 확인한 뒤 다시 시도해주세요.'}); }
  }
  if (!response.ok) {
    // A rejected CSRF request has not reached the controller. Refresh once and
    // retry that exact request; do not retry unknown network mutation results.
    if(response.status===403&&result?.code==='CSRF_INVALID'&&csrfRetry&&path!=='/api/bootstrap'){
      await refreshBootstrap();
      return api(path,{method,body,signal,form,csrfRetry:false});
    }
    throw new ApiError(response.status, result);
  }
  if (response.status !== 204 && result === undefined) throw new ApiError(response.status, {message:'서버 연결을 확인하지 못했어요. 페이지를 새로 열고 다시 시도해주세요.'});
  return result;
}
export async function refreshBootstrap() { bootstrap = await api('/api/bootstrap'); if(typeof window!=='undefined')window.dispatchEvent(new Event('question:identity')); return bootstrap; }
export function identity() { return bootstrap?.user || null; }
export function csrfHeaders() { return bootstrap?.csrf ? {[bootstrap.csrf.headerName]:bootstrap.csrf.token} : {}; }
