# Practice Room API 계약 v1

Java 17 / Spring Boot 3.5.16 / Spring Security 6.5 / JPA. JSON 문자열은 camelCase, 시각은 ISO-8601 UTC, 날짜별 통계의 기준은 Asia/Seoul. 모든 mutation은 Spring Security의 세션 CSRF 토큰 필요. 프런트는 bootstrap의 headerName/token을 사용하며 로그인/로그아웃 후 bootstrap을 다시 조회한다. API 오류는 JSON `{code,message,fieldErrors?:{field:message},current?:object}`. 본문·비밀번호·토큰을 로그에 넣지 않는다.

## 공통 형태

`UserView={id:string,name,email,preferredJob:string|null}`

`Job={id:string,name,groupId,description,tags:string[],questionCount:number}`. 그룹 `{id,name}`. 직무 ID는 안정적인 영문 slug. 처음 다섯 ID developer/designer/marketing/sales/semiconductor는 각각 적합한 새 ID의 별칭으로 서버에서 수용할 수 있다.

`Question={id:string,jobId:string|null,type:'technical'|'personality',difficulty:'basic'|'intermediate'|'advanced',prompt,intent,answerGuide:string[],followUps:string[],tags:string[],source:'curated'|'personal',bookmarked:boolean,owned:boolean,version:number,createdAt}`. jobId null은 모든 직무에 공통. curated는 서비스가 작성한 연습용 질문, personal은 소유자만 접근. 공식 기출 아님.

`Page<T>={items:T[],page:number,size:number,totalElements:number,totalPages:number}`. page>=0, 1<=size<=50. 검색 q 최대120자, enum/직무 서버 검증.

`Answer={id:string,index:number,question:Question,answerText:string,selfRating:'unrated'|'again'|'okay'|'confident',elapsedSeconds:number,status:'draft'|'answered'|'skipped',version:number}`. 답변 텍스트 최대10000자. 소리로만 연습한 사람도 명시적으로 답변 완료 표시 가능. 자가 평가는 AI 점수가 아님.

`Session={id:string,job:{id,name},type:'mixed'|'technical'|'personality',difficulty:'all'|'basic'|'intermediate'|'advanced',mode:'timed'|'free',readSeconds:number,answerSeconds:number,requestedCount:number,questionCount:number,answeredCount:number,skippedCount:number,status:'active'|'completed'|'abandoned',createdAt,completedAt:string|null,items:Answer[],version:number,ownerKind:'guest'|'account'}`

`Session`은 `recordings`에 답변 ID별 `RecordingState={revision,clip:RecordingClip|null}`을 담는다. 한 번도 저장한 적 없는 답변은 키가 없으며 revision 0으로 시작한다. `RecordingClip={id,mediaType,durationMs,byteCount}`. `SessionSummary`는 items와 recordings를 제외한 목록용 응답이다. 질문 원문/가이드는 스냅샷으로 보존한다.

## 인증과 계정

- `GET /api/bootstrap` → `{user:UserView|null,csrf:{token,headerName,parameterName},guest:boolean,catalogVersion:string}`. 비회원 소유권 식별자는 서버 HTTP 세션의 무작위 key로만 유지한다. API 응답에 key를 넣지 않는다.
- `POST /api/auth/register` JSON `{name,email,password}` → 201 UserView. 이름2..40, 이메일 정규화/고유, 비밀번호8..128. 해시 저장, 신규 세션 인증, 비회원 연습을 새 계정으로 연결. 성별/전화/나이 수집 안 함.
- `POST /api/auth/login` **application/x-www-form-urlencoded** `{username:email,password,_csrf?}` (토큰 헤더 사용 가능) → 200 `{ok:true}`, 실패401 일반적인 자격 오류. 로그인 성공 시 이전 게스트 연습을 계정에 연결.
- `POST /api/auth/logout` → 200 `{ok:true}`. 프런트 bootstrap 재조회.
- `PUT /api/account` `{name,preferredJob}` → UserView. 본인만.
- `POST /api/account/password` `{currentPassword,newPassword}` → `{ok:true}`. 현재 비밀번호 검증.
- `GET /api/account/export` → 본인 사용자/질문/북마크/세션 JSON attachment. 해시·토큰·내부 소유권 key 제외.
- `DELETE /api/account` JSON `{password}` → `{ok:true}`. 본인의 질문·북마크·기록을 정리하고 세션 종료. 타인 데이터는 삭제 안 함.

## 직무·질문

- `GET /api/catalog` → `{groups:{id,name}[],jobs:Job[],totals:{jobs:number,questions:number}}`. 실제 DB 내용의 수를 사용.
- `GET /api/questions?job=<slug|all>&type=<all|technical|personality>&difficulty=<all|basic|intermediate|advanced>&q=&bookmarked=false&mine=false&page=0&size=12` → Page<Question>. 직무 선택 시 공통+그 직무, 공개+로그인 본인 질문만. bookmarked/mine은 인증 필요.
- `GET /api/questions/{id}` → Question. 비공개/타인 질문은404.
- `POST /api/questions` → 201 Question. JSON `{jobId,type,difficulty,prompt,intent,answerGuide:[],followUps:[],tags:[]}`. 인증 필요, personal로 저장. prompt10..2000, intent<=2000, guide/followup 배열 각각최대10개/항목1000자.
- `PUT /api/questions/{id}` → Question. 위 본문+version. 본인 질문만, optimistic conflict409.
- `DELETE /api/questions/{id}?version=N` → `{ok:true}`. 본인 질문만. 기록 스냅샷 유지.
- `POST /api/bookmarks/{questionId}` → `{bookmarked:true}`, `DELETE` → `{bookmarked:false}`. 본인만, 중복 요청 멱등성+DB 고유 제약.

## 연습

- `POST /api/practice-sessions` JSON `{jobId,type,difficulty,questionCount,readSeconds,answerSeconds,mode,source:'all'|'bookmarks'|'mine',requestId:string(UUID)}` → 201 Session. 비회원도 all 연습 가능. questionCount 3/5/10, readSeconds0/10/20, answerSeconds30/60/90/120. 조건의 실제 질문이 적으면 requestedCount와 실제questionCount를 구별, 0이면422 EMPTY_POOL. source bookmarks/mine은 인증 필요. 같은 소유자/requestId 재요청은 기존 세션 반환하며 다른 본문 충돌은409. 한 세션에 중복 질문 금지.
- `GET /api/practice-sessions/{id}` → Session. 소유자만; 다른 소유자404. 게스트 세션은 같은 HTTP 세션만 접근, 로그인하면 계정으로 연결.
- `PUT /api/practice-sessions/{id}/answers/{answerId}` JSON `{answerText,selfRating,elapsedSeconds,status,version}` → Answer. elapsedSeconds0..3600. 버전 충돌409 `{code:'VERSION_CONFLICT',message,current:Answer}`. 완료/중단된 세션 수정409. 같은 부모 세션을 잠가 저장/완료 경합을 처리.
- `POST /api/practice-sessions/{id}/complete` JSON `{}` → Session. 모든 항목 answered/skipped일 때만 완료. draft 있으면422 INCOMPLETE. 완료 재요청은 같은 결과(멱등). 타이머 만료와 서버 완료를 혼동하지 않음.
- `POST /api/practice-sessions/{id}/abandon` JSON `{}` → Session. 답변을 남긴 채 중단 표시. 프런트는 단순 다른 화면 이동 시 abandon하지 않고 이어하기를 보존한다.

## 기록·통계

### 음성

공통 경로 `/api/practice-sessions/{sessionId}/answers/{answerId}/recording/{clipId}`. 세션·답변 소유자가 접근한다. 타인 또는 다른 세션의 답변 ID는 404다.

- PUT 쿼리 `revision`과 `durationMs`, 본문은 audio/webm·audio/mp4·audio/ogg 바이트다. 2 MiB 이하와 형식 헤더, 클라이언트가 기록한 1~120,000ms를 검사한다. durationMs는 녹음 UI의 시간이며 서버가 오디오를 디코딩해 잰 값은 아니다. 성공은 200 RecordingState다. 새 녹음/교체는 active 세션에서만 허용한다. 같은 clipId·같은 메타데이터·바이트 재시도는 저장된 결과를 반환한다. 이후 교체·삭제로 버전이 달라지면 409 RECORDING_CHANGED의 current를 반환한다.
- GET은 `Cache-Control: no-store`와 원래 형식의 음성 데이터를 반환한다. 재생 위치 탐색에는 HTTP Range를 사용할 수 있다. 삭제·교체된 clipId는 404다.
- DELETE는 clipId에 해당하는 음성을 지우고 현재 RecordingState를 반환한다. 버전만 남겨 늦은 저장을 거절한다. 완료/중단된 기록에서도 음성을 지울 수 있다. 답변 내용과 완료 통계는 별도다.
- 저장·완료·기록 삭제는 같은 부모 세션을 잠근다. 새 파일은 대상 답변 한 개를 교체한다. 소유자 잠금 아래 보관 공간 증가를 합산 64 MiB로 제한한다. 게스트 연결로 합계가 상한을 넘으면 기존 녹음을 보존하고 공간이 줄기 전까지 용량이 늘어나는 저장을 거절한다.
- 복습 목록은 지난 답변에 저장한 clip 메타데이터를 함께 제공한다. 음성 본문은 재생 주소에서 요청한다. 기록·계정·만료 게스트 삭제는 FK로 음성까지 정리한다. JSON 내보내기는 해당 녹음의 메타데이터를 제공한다.

- `GET /api/history?page=0&size=10&status=<all|active|completed|abandoned>&job=<all|slug>` → Page<SessionSummary>. 게스트도 현재 세션의 기록 접근. 계정은 본인 영구 기록만.
- `DELETE /api/history/{id}` → `{ok:true}`. 소유자만; 자식 답변 함께 삭제. 타인404.
- `GET /api/dashboard` → `{completedSessions:number,answeredQuestions:number,practiceSeconds:number,bookmarkedCount:number,lastPracticedAt:string|null,recentSessions:SessionSummary[],weekly:{date:'YYYY-MM-DD',sessions:number,answered:number,seconds:number}[],byJob:{jobId,name,completed,answered}[],activeSession:SessionSummary|null}`. 실제 완료 상태/자가 입력/경과 시간에서 계산. 신규사용자는 모두0/빈 목록. 비회원 현재 세션 범위. practiceSeconds는 사용자 연습 타이머의 기록이며 발화 시간을 측정했다고 주장하지 않음.

## 화면 경로·책임

GET `/`, `/questions`, `/practice/{id}`, `/history`, `/history/{id}`, `/login`, `/signup`, `/settings`는 공통 Thymeleaf `app.html`을 제공하고 프런트가 현재 경로를 렌더한다. 네비게이션은 실제 URL/뒤로가기와 연결한다. 기존 /add-question 등은 새 질문 등록 흐름으로 이동한다. `/health`는 제한된 상태만 반환한다.

프런트: API/CSRF/라우팅/페이지별 상태, C안 시각 언어, 타이머와 질문/자가 점검, 사용자 입력 보존, 순차 답변 저장/실패 재시도/409현재버전복구, 일시정지/이어하기, 계정/질문 모달과 키보드, 모바일 고정 행동 가림 방지. 서버와 연결되지 않은 성공 화면을 만들지 않는다.

백엔드: 안정적 DTO/검증, 소유권·CSRF·해시·세션회전, guest→account 연결, 질문 페이지/상세·개인질문/북마크, 조건맞는 랜덤 선택과 세션 스냅샷, 낙관적 버전/트랜잭션, 기록/실제통계, 내보내기/삭제, DB 스키마·테스트. 의미가 불명확하거나 구현 비용이 큰 변경은 계약을 조용히 바꾸지 말고 책임자와 조율한다.

## 2026-12-10 확장 — 복습 큐와 선택 재연습

이 절은 위 v1의 생성 source/문항 수 및 응답 필드를 확장한다. 기존 요청에서 questionIds를 생략하면 기존 동작과 requestId fingerprint를 유지한다.

### 복습 대상과 목록

- `GET /api/review-queue?job=all&type=all&difficulty=all&q=&page=0&size=12` → 기존 `Page<T>` 형태.
- `ReviewQueueItem={question:Question,lastAnswerText:string,previousQuestionPrompt:string,selfRating:'again',lastPracticedAt:string,previousSessionId:string,previousAnswerId:string,job:Job}`.
- 먼저 현재 소유자의 **completed 세션 + answered 답변 + selfRating!=unrated** 중 questionId별 최신 하나를 고른다. 순서는 completedAt DESC, sessionId DESC이며, 그 평가가 again인 경우만 대상이다. 최신 okay/confident는 과거 again을 해제한다. unrated/skipped/active/abandoned는 이전 유효 평가를 지우지 않는다. 날짜는 평가 저장 시각이 아닌 최근 완료 시각이다.
- 현재 접근 가능하고 삭제되지 않은 질문만 표시한다. question에는 현재 원본/가이드가 들어간다. previousQuestionPrompt는 이전 답변의 question_snapshot에 저장된 당시 prompt이며 lastAnswerText도 이전 답변 그대로다.
- job은 그 이전 완료 세션의 직무를 현재 `Job` DTO로 표현한다. 공통 질문의 과거 맥락이며, 현재 질문의 적용 직무는 question.jobId다. 공통(question.jobId=null)은 선택한 연습 직무에서 다시 답할 수 있다.
- job/type/difficulty/q는 현재 질문에 적용한다. job 필터는 기존 질문 목록처럼 해당 직무+공통을 포함하고 q는 현재 prompt/intent 검색이다. 목록 순서는 최근 완료 시각 DESC, 이전 sessionId DESC, questionId ASC다. 최신 평가·접근 가능 조건을 적용한 고유 질문으로 count와 페이지를 계산한다. page/size/q/enum 범위는 기존 목록과 같다.
- 게스트는 현재 HTTP 세션의 기록과 curated 질문만, 회원은 계정으로 연결된 모든 owner의 기록과 현재 접근 가능한 curated/본인 personal 질문을 사용한다. 최신 평가 비교의 양쪽 모두 같은 소유권 범위다. 기록을 삭제하면 남은 기록에서 복습 상태를 다시 계산한다.

### 기존 생성 API 확장

- `POST /api/practice-sessions`의 source는 `all|bookmarks|mine|review|selected`이며 선택적으로 `questionIds:string[]`를 받는다. mutation의 CSRF 요구는 그대로다.
- source=review는 복습 큐와 같은 대상에서 기존 직무/유형/난이도·혼합 선택 규칙으로 무작위 추출한다. questionCount는 기존3/5/10이고 부족하면 실제 개수를 구별하며, 0개면422 EMPTY_POOL이다. 게스트도 본인 복습을 사용할 수 있다. bookmarks/mine만 기존처럼 회원 전용이다.
- source=selected는 중복 없는 questionIds1~10개, 각 ID1~80자, questionCount===questionIds.length가 필수다. 요청 ID 순서를 보존한다. 다른 source는 questionIds가 빈 배열이어도400으로 거절한다. selected는1~10문항이고 나머지 source의3/5/10은 유지한다.
- 선택 ID는 현재 접근 가능하면 큐의 최신 상태나 과거 평가 존재 여부와 관계없이 사용할 수 있다. 질문 은행/기록/복습 큐의 단일·선택 연습에서 공통으로 사용한다. 새 답변은 빈 메모/unrated/draft/0초로 시작하고 과거 기록은 바꾸지 않는다.
- selected의 모든 질문은 선택 job+공통, type(mixed는 모든 유형), difficulty(all은 모든 난이도)와 맞아야 한다. 여러 직무의 전용 질문을 한 세션에 섞지 않는다. 공통 질문도 해당 세션의 선택 job으로 기록한다.
- 삭제/미존재/타인 private가 하나라도 있으면 새 요청 전체를404 NOT_FOUND로 거절하고 어느 ID인지 공개하지 않는다. 접근 가능한 질문의 설정 불일치는422 QUESTION_FILTER_MISMATCH다. 중복·빈 목록·길이·개수 불일치는400 VALIDATION_ERROR/fieldErrors다.
- selected fingerprint에는 순서 있는 questionIds를 포함한다. 같은 소유자/requestId의 다른 설정/ID/순서는409 REQUEST_ID_CONFLICT다. 유효성의 모양과 fingerprint를 확인한 뒤 **기존 requestId 조회를 현재 질문/복습 풀 조회보다 먼저** 수행한다. 생성 후 질문 삭제나 큐 변경이 있어도 같은 요청은 저장된 세션을 돌려준다. 기존 nonselected8필드 fingerprint는 변경하지 않는다.
- 계정 연결로 같은 requestId의 여러 owner 기록이 합쳐진 경우 현재 actor/requestId의 전체 범위에서 다른 fingerprint가 하나라도 있으면409다. 모두 같은 fingerprint이면 createdAt DESC, id DESC의 첫 세션을 반환한다. 다른 actor의 동일 requestId는 이 검사에 포함하지 않는다. owner/requestId DB 고유 제약은 유지한다.

### 추가 응답 필드와 데이터 보존

- `GET /api/dashboard`에 `reviewQuestionCount:number` 추가. 현재 접근 가능한 고유 복습 질문 수이며 목록과 같은 규칙이다.
- 모든 Session.items/Answer 응답에 `questionAvailable:boolean` 추가. 현재 질문이 존재하고 현재 actor가 접근 가능한지 DB에서 일괄 확인한다. false여도 과거 질문/답변 스냅샷은 읽고 기존 연습을 마무리할 수 있지만 그 삭제 원본을 새 selected 연습으로 재생성하지 않는다. snapshot question.owned는 현재 존재 여부를 뜻하지 않는다.
- `/review`도 공통 app.html 경로다.
- V1/V2는 수정하지 않는다. V3 Java Flyway migration은 H2/PostgreSQL에서 생성된 기존 requested_count CHECK 이름을 조회해1~10 CHECK로 교체하고 복습 조회 인덱스를 추가한다. 기존 기록·답변·스냅샷을 복사/삭제/초기화하지 않는다. 구현 후 H2 회귀와 기존 DB 업그레이드, 가능한 PostgreSQL 검증을 구분해서 수행한다.
