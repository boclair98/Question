import {e, icon, confirmDialog} from './ui.js';

const MAX_MS = 120_000;
const MAX_BYTES = 2 * 1024 * 1024;
const FORMATS = ['audio/webm;codecs=opus', 'audio/mp4', 'audio/ogg;codecs=opus', 'audio/webm'];
const EXTENSIONS = {'audio/webm':'webm', 'audio/mp4':'m4a', 'audio/ogg':'ogg'};
const EMPTY = {revision:0, clip:null};

function time(ms) {
  const seconds = Math.max(0, Math.floor(ms / 1000));
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`;
}

function recordingPath(sessionId, answerId, clipId) {
  return `/api/practice-sessions/${encodeURIComponent(sessionId)}/answers/${encodeURIComponent(answerId)}/recording/${encodeURIComponent(clipId)}`;
}

export function releasePlayers(container) {
  container.querySelectorAll('audio').forEach(audio => {
    audio.pause();
    audio.removeAttribute('src');
    audio.load();
  });
}

function player(src, clip, label) {
  const root = document.createElement('div');
  root.className = 'audio-player';
  const filename = `question-answer.${EXTENSIONS[clip.mediaType]}`;
  root.innerHTML = `<div class="audio-controls">
    <button type="button" class="audio-play" aria-label="${e(label)} 재생">${icon('play')}<span>듣기</span></button>
    <input class="audio-seek" aria-label="${e(label)} 재생 위치" type="range" min="0" max="${clip.durationMs / 1000}" step=".01" value="0" disabled>
    <span class="audio-time mono" aria-hidden="true">0:00 / ${time(clip.durationMs)}</span>
  </div><p class="audio-error helper" role="status" hidden></p>
  <a class="text-button audio-download" href="${e(src)}" download="${filename}">${icon('download')}파일 받기</a>
  <audio preload="none" src="${e(src)}"></audio>`;
  const audio = root.querySelector('audio');
  const button = root.querySelector('.audio-play');
  const message = root.querySelector('.audio-error');
  const position = root.querySelector('input');
  const display = root.querySelector('.audio-time');
  function update() {
    const seconds = Number.isFinite(audio.duration) ? audio.duration : clip.durationMs / 1000;
    position.max = String(seconds);
    position.value = String(Math.min(seconds, audio.currentTime));
    position.disabled = !audio.seekable.length;
    position.setAttribute('aria-valuetext', `${time(audio.currentTime * 1000)} / ${time(seconds * 1000)}`);
    display.textContent = `${time(audio.currentTime * 1000)} / ${time(seconds * 1000)}`;
  }
  function showPlaying() {
    const action = audio.paused ? '재생' : '일시정지';
    button.setAttribute('aria-label', `${label} ${action}`);
    button.innerHTML = audio.paused ? `${icon('play')}<span>듣기</span>` : `${icon('pause')}<span>일시정지</span>`;
  }
  function failed() {
    if (!audio.hasAttribute('src')) return;
    message.textContent = '녹음을 재생하지 못했어요. 연결을 확인하고 다시 눌러 주세요.';
    message.hidden = false;
    showPlaying();
  }
  button.onclick = async () => {
    message.hidden = true;
    if (!audio.paused) { audio.pause(); return; }
    document.querySelectorAll('.audio-player audio').forEach(other => {
      if (other !== audio) other.pause();
    });
    if (audio.error) audio.load();
    try { await audio.play(); } catch (error) { if (error.name !== 'AbortError') failed(); }
  };
  position.oninput = () => { audio.currentTime = Number(position.value); };
  for (const event of ['loadedmetadata', 'progress', 'timeupdate', 'durationchange']) audio.addEventListener(event, update);
  for (const event of ['play', 'pause', 'ended']) audio.addEventListener(event, showPlaying);
  audio.addEventListener('error', failed);
  return root;
}

export function savedPlayer(sessionId, answerId, clip) {
  return player(recordingPath(sessionId, answerId, clip.id), clip, '저장한 녹음');
}

async function requestAudioChange(api, path, options, signal) {
  const controller = new AbortController();
  const abort = () => controller.abort();
  const deadline = setTimeout(abort, 25_000);
  signal.addEventListener('abort', abort, {once:true});
  if (signal.aborted) abort();
  try {
    return await api(path, {...options, signal:controller.signal});
  } finally {
    clearTimeout(deadline);
    signal.removeEventListener('abort', abort);
  }
}

export async function deleteRecording(api, signal, sessionId, answerId, clipId) {
  const confirm = await confirmDialog('이 녹음을 지울까요?', '음성 파일을 지워요. 답변 메모와 연습 기록은 남아요.', '녹음 삭제');
  if (!confirm || signal.aborted) return null;
  try {
    return await requestAudioChange(api, recordingPath(sessionId, answerId, clipId), {method:'DELETE'}, signal);
  } catch (failure) {
    if (failure.name === 'AbortError' && !signal.aborted) {
      throw new Error('삭제 결과를 확인하지 못했어요. 같은 녹음의 삭제를 다시 시도해 주세요.');
    }
    throw failure;
  }
}

function permissionError(error) {
  if (error.name === 'NotAllowedError' || error.name === 'SecurityError') {
    return '마이크 권한이 필요해요. 사이트 설정에서 허용한 뒤 다시 눌러 주세요.';
  }
  if (error.name === 'NotFoundError') return '연결된 마이크가 없어요. 마이크를 연결하고 다시 눌러 주세요.';
  if (error.name === 'NotReadableError') return '마이크에 연결하지 못했어요. 다른 앱에서 사용 중인지 확인해 주세요.';
  return '이 환경에서 녹음을 시작하지 못했어요. 마이크 연결을 확인하고 다시 눌러 주세요.';
}

export function createRecorder({api, signal, sessionId, answerId, initial, onSaved}) {
  const root = document.createElement('section');
  root.className = 'voice-studio';
  root.setAttribute('aria-label', '답변 녹음');
  const supported = window.isSecureContext && !!navigator.mediaDevices?.getUserMedia && typeof MediaRecorder !== 'undefined';
  let saved = initial || EMPTY;
  let stage = 'idle';
  let draft = null;
  let capture = null;
  let request = 0;
  let disposed = false;
  let error = '';
  let notice = '';
  let conflict = false;
  let uncertain = false;

  function action(label, image, key, emphasis = 'secondary', disabled = false) {
    return `<button type="button" class="button ${emphasis}" data-voice="${key}" ${disabled ? 'disabled' : ''}>${icon(image)}${label}</button>`;
  }

  function render(focus) {
    releasePlayers(root);
    const live = stage === 'recording' || stage === 'stopping';
    const working = stage === 'saving' || stage === 'deleting';
    const showSaved = saved.clip && !live && stage !== 'permission';
    let heading = '답변 녹음';
    let caption = '최대 2분 · 저장한 녹음만 기록에 보관';
    let controls = '';
    if (stage === 'permission') {
      caption = '브라우저에서 마이크 사용을 허용해 주세요.';
      controls = action('취소', 'close', 'cancel');
    } else if (live) {
      heading = stage === 'recording' ? '녹음 중' : '녹음 정리 중';
      caption = '';
      controls = action('녹음 멈추기', 'stop', 'stop', 'voice-stop', stage === 'stopping');
    } else if (draft) {
      heading = stage === 'saving' ? '녹음 저장 중' : '녹음 미리 듣기';
      caption = saved.clip ? '저장하면 이 답변의 기존 녹음을 교체해요.' : '저장하면 연습 기록에서 다시 들을 수 있어요.';
    } else if (saved.clip) {
      heading = '저장한 녹음';
      caption = '';
      if (supported) controls = action('다시 녹음', 'mic', 'start', 'secondary', working);
    } else if (supported) {
      controls = action('녹음 시작', 'mic', 'start', 'voice-start');
    } else {
      caption = '이 환경에서는 마이크를 사용할 수 없어요. HTTPS 또는 로컬 주소에서 녹음을 지원하는 브라우저로 열어 주세요.';
    }
    root.dataset.voiceState = stage;
    root.innerHTML = `<div class="voice-top">
      ${live?`<div class="voice-mark" aria-hidden="true">${icon('record')}</div>`:''}
      <div class="voice-copy"><h2>${heading}</h2>${caption?`<p>${caption}</p>`:''}</div>
      <div class="voice-action">${live ? `<span class="voice-clock mono" data-voice-clock aria-hidden="true">${time(performance.now() - capture.startedAt)}</span>` : ''}${controls}</div>
    </div>
    <p class="${notice && !error ? 'voice-feedback' : 'sr-only'}" role="status">${e(notice && !error ? notice : heading)}</p>
    ${error ? `<p class="voice-feedback" role="alert">${e(error)}</p>` : ''}
    ${draft ? `<div class="voice-preview"><div data-draft-player></div><div class="voice-save-actions">
      ${action(stage === 'saving' ? '저장 중…' : conflict ? '이 녹음으로 저장' : error ? '녹음 다시 저장' : '녹음 저장', 'save', 'save', 'primary', working)}
      ${action('미리 듣기 버리기', 'close', 'discard', 'secondary', working)}
    </div></div>` : ''}
    ${showSaved ? `<div class="voice-saved">${draft ? '<p class="helper">이전에 저장한 녹음</p>' : ''}<div data-saved-player></div>
      <button type="button" class="text-button voice-remove" data-voice="delete" ${working || live || draft || stage === 'permission' ? 'disabled' : ''}>녹음 삭제</button></div>` : ''}
    `;
    if (draft) root.querySelector('[data-draft-player]').append(player(draft.url, draft.clip, '새 녹음'));
    if (showSaved) root.querySelector('[data-saved-player]').append(savedPlayer(sessionId, answerId, saved.clip));
    if (focus) root.querySelector(focus)?.focus({preventScroll:true});
  }

  function stopTracks(stream) { stream.getTracks().forEach(track => track.stop()); }

  function stopCapture(message = '') {
    if (stage !== 'recording' || !capture) return;
    stage = 'stopping';
    capture.stoppedAt = performance.now();
    notice = message;
    clearInterval(capture.tick);
    if (capture.recorder.state !== 'inactive') capture.recorder.stop();
    stopTracks(capture.stream);
    render();
  }

  function finished(take) {
    clearInterval(take.tick);
    stopTracks(take.stream);
    if (disposed || take !== capture) return;
    const durationMs = Math.min(MAX_MS, Math.max(1, Math.round((take.stoppedAt || performance.now()) - take.startedAt)));
    const mediaType = (take.chunks[0]?.type || take.recorder.mimeType).split(';')[0];
    capture = null;
    stage = 'idle';
    if (!take.size || take.size > MAX_BYTES || !EXTENSIONS[mediaType] || take.failed) {
      error = take.size > MAX_BYTES ? '녹음 파일이 너무 커요. 조금 더 짧게 녹음해 주세요.' : '녹음 파일을 만들지 못했어요. 다시 녹음해 주세요.';
      render('[data-voice=start]');
      return;
    }
    const blob = new Blob(take.chunks, {type:mediaType});
    draft = {
      blob, url:URL.createObjectURL(blob), revision:take.revision,
      clip:{id:crypto.randomUUID(), mediaType, durationMs, byteCount:blob.size}
    };
    render('.voice-preview .audio-play');
  }

  async function start() {
    if (!supported || stage !== 'idle' || draft) return;
    const attempt = ++request;
    const revision = saved.revision;
    error = ''; notice = '';
    stage = 'permission';
    render('[data-voice=cancel]');
    let stream;
    try {
      stream = await navigator.mediaDevices.getUserMedia({audio:true, video:false});
      if (disposed || signal.aborted || request !== attempt || document.hidden) {
        stopTracks(stream);
        if (request === attempt && !disposed) cancelPermission();
        return;
      }
      const mimeType = FORMATS.find(type => MediaRecorder.isTypeSupported(type));
      const recorder = new MediaRecorder(stream, {audioBitsPerSecond:64000, ...(mimeType ? {mimeType} : {})});
      const take = {stream, recorder, revision, chunks:[], size:0, startedAt:performance.now()};
      capture = take;
      recorder.ondataavailable = event => {
        if (disposed || take !== capture || !event.data.size) return;
        take.size += event.data.size;
        if (take.size <= MAX_BYTES) take.chunks.push(event.data);
        else stopCapture();
      };
      recorder.onstop = () => finished(take);
      recorder.onerror = () => { take.failed = true; stopCapture(); };
      stream.getAudioTracks().forEach(track => track.addEventListener('ended', () => stopCapture('마이크 연결이 끊겨 녹음을 멈췄어요.'), {once:true}));
      recorder.start(400);
      stage = 'recording';
      render('[data-voice=stop]');
      take.tick = setInterval(() => {
        const elapsed = performance.now() - take.startedAt;
        if (elapsed >= MAX_MS) { stopCapture('2분에 도달해 녹음을 멈췄어요.'); return; }
        const clock = root.querySelector('[data-voice-clock]');
        if (clock) clock.textContent = time(elapsed);
      }, 200);
    } catch (failure) {
      if (stream) stopTracks(stream);
      if (disposed || request !== attempt) return;
      capture = null;
      stage = 'idle';
      error = permissionError(failure);
      render('[data-voice=start]');
    }
  }

  function cancelPermission() {
    request++;
    stage = 'idle';
    render('[data-voice=start]');
  }

  function clearDraft() {
    if (draft) URL.revokeObjectURL(draft.url);
    draft = null;
    conflict = false;
    uncertain = false;
  }

  async function save() {
    if (!draft || stage !== 'idle') return;
    const take = draft;
    const params = new URLSearchParams({revision:take.revision, durationMs:take.clip.durationMs});
    stage = 'saving';
    error = ''; notice = '';
    render();
    try {
      const committed = await requestAudioChange(api, recordingPath(sessionId, answerId, take.clip.id) + '?' + params,
        {method:'PUT', body:take.blob}, signal);
      if (disposed || signal.aborted) return;
      saved = committed;
      onSaved(saved);
      clearDraft();
      notice = '녹음이 저장됐어요.';
    } catch (failure) {
      if (disposed || signal.aborted) return;
      uncertain = failure.status === 0 || failure.status === 200 || failure.status >= 500 || failure.name === 'AbortError';
      error = uncertain ? '저장 결과를 확인하지 못했어요. 같은 녹음을 다시 저장해 확인할 수 있어요.' : failure.message;
      if (failure.code === 'RECORDING_CHANGED' && failure.current) {
        saved = failure.current;
        onSaved(saved);
        draft.revision = saved.revision;
        conflict = true;
      }
    }
    stage = 'idle';
    render(draft ? '[data-voice=save]' : '.voice-saved .audio-play');
  }

  async function remove() {
    if (!saved.clip || stage !== 'idle' || draft) return;
    const clipId = saved.clip.id;
    stage = 'deleting';
    try {
      const result = await deleteRecording(api, signal, sessionId, answerId, clipId);
      if (disposed || signal.aborted) return;
      if (result) {
        saved = result;
        onSaved(saved);
        notice = '녹음을 삭제했어요.';
        error = '';
      }
    } catch (failure) {
      if (disposed || signal.aborted) return;
      error = failure.message;
      if (failure.code === 'RECORDING_CHANGED' && failure.current) {
        saved = failure.current;
        onSaved(saved);
      }
    }
    stage = 'idle';
    render('[data-voice=start], .voice-saved .audio-play');
  }

  root.addEventListener('click', event => {
    const button = event.target.closest('[data-voice]');
    if (!button || button.disabled) return;
    switch (button.dataset.voice) {
      case 'start': void start(); break;
      case 'cancel': cancelPermission(); break;
      case 'stop': stopCapture(); break;
      case 'save': void save(); break;
      case 'discard':
        notice = uncertain ? '저장 결과는 기록에서 확인해 주세요.' : '저장 전 녹음을 버렸어요.';
        error = '';
        clearDraft();
        render('[data-voice=start]');
        break;
      case 'delete': void remove(); break;
    }
  });
  function pending() { return !!draft || stage !== 'idle'; }
  function guard() {
    if (!pending()) return true;
    if (stage === 'permission') cancelPermission();
    if (stage === 'recording') stopCapture();
    if (!pending()) return true;
    error = stage === 'saving' ? '녹음 저장이 끝나면 이동할 수 있어요.' : '녹음을 저장하거나 미리 듣기를 버린 뒤 이동해 주세요.';
    // Keep the draft and player mounted while explaining why the action is paused.
    let feedback = root.querySelector('.voice-feedback[role=alert]');
    if (!feedback) {
      feedback = document.createElement('p');
      feedback.className = 'voice-feedback';
      feedback.setAttribute('role', 'alert');
      root.querySelector('.voice-top').after(feedback);
    }
    feedback.textContent = error;
    root.scrollIntoView({block:'nearest', behavior:'instant'});
    root.querySelector('[data-voice=save], [data-voice=stop]')?.focus({preventScroll:true});
    return false;
  }
  function suspend() {
    if (stage === 'permission') cancelPermission();
    if (stage === 'recording') stopCapture('탭을 벗어나 녹음을 멈췄어요.');
    root.querySelectorAll('audio').forEach(audio => audio.pause());
  }
  function visibility() {
    if (document.hidden) suspend();
  }
  document.addEventListener('visibilitychange', visibility);
  render();
  return {element:root, pending, guard, suspend, dispose() {
    disposed = true;
    request++;
    document.removeEventListener('visibilitychange', visibility);
    if (capture) {
      clearInterval(capture.tick);
      if (capture.recorder.state !== 'inactive') capture.recorder.stop();
      stopTracks(capture.stream);
      capture = null;
    }
    releasePlayers(root);
    clearDraft();
  }};
}
