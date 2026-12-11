# C안 구현 독립 검토

2026-12-09 · 내부 Codex 검토 에이전트의 코드·계약 검토다. 사람 전문가의 심사나 실제 사용자 검증을 뜻하지 않는다.

## 범위와 방법

- 작업 브랜치: `codex/question-practice-room`.
- 계약과 Java/JS/SQL/설정/기존 테스트를 직접 읽었다. 제품 소스는 수정하지 않았으며 이 검토 문서만 작성했다.
- 책임 에이전트와 백엔드 담당자가 통합 검증 중이므로 Gradle·서버·브라우저를 실행하지 않았다. 실제 HTTP·브라우저·운영 PostgreSQL 결과를 본 검토의 수행 결과로 합치지 않는다.
- 저장소에서 추출한 실제 JS 함수/모듈을 Node의 최소 환경에서 분리 실행했다. 이는 브라우저 E2E가 아니다.
- credential revision 보완 뒤 변경 Java/SQL/회귀 테스트를 다시 읽고 `build/test-results/test`의 XML 두 개도 직접 파싱했다. XML 결과 열람은 검토자가 Gradle 테스트를 실행했다는 뜻이 아니다.

## 읽은 지침과 계약

직접 열람한 공통 기준은 `~/.codex/AGENTS.md`, `skills/product-engineering/SKILL.md`, `references/product-feature-workflow.md`, `references/research/master-prompt.md`, `skills/project-ui-quality/SKILL.md`와 이전 독립 시안 검토의 `references/project-fit-workflow.md`다. 이번 범위는 코드·계약이며 새로운 시각 방향을 제안하거나 현재 운영 사이트 화면을 직접 관찰했다고 보고하지 않는다.

저장소에서는 `docs/api-contract.md`, `docs/product-plan.md`, `design.md`, `docs/ui-evidence.md`, README·배포 설정, `room` 패키지의 인증·계정·질문·연습·소유권·통계·정리·오류·DTO·엔티티·저장소, Flyway SQL, 전체 프런트 페이지 모듈·API/UI 모듈과 수정된 `draft-storage.js`, 기존 API/재시작 테스트를 확인했다. `docs/question-content-notes.md`의 범위와 전문 검수 미실시도 읽었다.

## 제품·데이터 계약에서 확인한 점

- 비회원 연습 → 동일 HTTP 세션의 계정 연결 → 소유자별 조회/저장 → 명시적 완료 → 기록 복습이라는 제품 흐름이 API와 연결돼 있다. 타이머 만료를 답변 제출이나 세션 완료로 취급하지 않는다.
- 개인 질문과 연습 기록의 서버 소유권 검사, 답변 저장/완료/중단/삭제의 같은 부모 잠금, 답변 버전 검사, 요청 ID와 본문 fingerprint, 질문 스냅샷과 삭제 cascade의 의도가 코드·스키마에 있다.
- 비밀번호는 PBKDF2 해시를 사용하고, HTTP 세션에는 계정 ID principal을 사용한다. CSRF 토큰·세션 ID 회전과 응답/내보내기 DTO가 분리돼 있다. 이 확인은 침투 테스트를 뜻하지 않는다.
- 질문·답변·자가 점검은 서비스 연습 자료와 본인 입력으로 표현한다. AI 점수·음성 녹음·공식 기출·합격 보장을 추가하지 않았다. 선별한 36개 직무·384문항이 각 직무 전체의 전문 범위를 검수했다는 의미는 아니다.

## 발견한 결함과 수정 확인

### 1. 게스트 활동 갱신이 계정 연결을 되돌릴 수 있는 경합

초기 `IdentityService.actor()`는 guest owner를 `findById()`로 읽고, 30분 이상 지난 `lastSeenAt`을 변경했다. 같은 owner의 `adoptGuest()`는 DB 잠금으로 `accountId`를 연결했지만, 잠금 없이 읽은 오래된 owner가 나중에 flush되면 `account_id=null`을 포함한 갱신으로 연결을 되돌릴 수 있었다. 엔티티에 `@Version`이나 `@DynamicUpdate`는 없었다.

Hibernate의 기본 갱신 열과 동적 갱신의 차이는 [Hibernate 6.6 공식 설명](https://docs.hibernate.org/orm/6.6/introduction/html_single/)의 selective column lists 절과 [DynamicUpdate 문서](https://docs.hibernate.org/orm/6.6/javadocs/org/hibernate/annotations/DynamicUpdate.html)로 재확인했다. 외부에는 일반 문서 URL만 조회했고 저장소·사용자 데이터를 전송하지 않았다.

**수정 확인:** `IdentityService.actor()`의 기존 guest owner 조회가 `owners.lockById()`로 바뀌어 채택/활동 갱신이 같은 DB 행에서 직렬화된다. `guestActivityCannotUndoConcurrentAccountAdoption` 회귀 테스트가 추가된 소스도 확인했다. 해당 테스트의 실제 실행은 이 검토자가 수행하지 않았다.

**검증 조건:** guest 활동 트랜잭션을 조회 뒤 지연시키고 다른 트랜잭션의 계정 연결을 병행한다. 활동 갱신 뒤 계정 연결이 유지되며 계정에서 기존 기록을 조회할 수 있어야 한다.

### 2. 늦은 답변 저장 응답이 사용자가 선택한 질문을 바꾸는 경합

초기 `practice.js`의 `finishAnswer()`는 저장을 기다린 뒤 전역 `current+1`로 이동했다. 1번 완료 요청을 보낸 뒤 응답 전에 3번으로 이동하면 늦은 응답이 4번으로 이동시키거나 마무리 창을 열 수 있었다.

**수정 확인:** 시작 시점의 `index`, `questionView`, `finishAction`을 캡처하고, 저장 후 같은 뷰/질문/행동일 때만 자동 전환한다. 완료/중단 모달의 늦은 동작에도 뷰 확인이 추가된 소스를 확인했다.

**실행 근거:** 디스크의 실제 `finishAnswer()` 함수를 Node에서 추출해 `save()`를 지연시키고 `current=0`에서 사용자의 `current=2` 이동을 모의했다. 결과는 `current=2` 유지, 추가 이동 없음, 마무리 창 없음으로 PASS였다. 실제 네트워크/브라우저 조작은 별도다.

### 3. 로그아웃 후 cleanup이 삭제한 로컬 초안을 다시 만드는 결함

초기 모바일 로그아웃은 `clearDraftStorage()` 다음에 `navigate('/')`를 호출했다. 그 뒤 연습실 cleanup이 clock/저장하지 못한 초안을 sessionStorage에 다시 써서 정리가 무효가 될 수 있었다.

**수정 확인:** `draft-storage.js`에 쓰기 세대 번호를 도입했다. 연습실이 캡처한 세대를 clock/초안 저장에 전달하고, 로그아웃·탈퇴 성공 뒤 세대를 먼저 무효화해 이전 cleanup·요청의 쓰기를 거절한다. refresh/navigation 전에 정리하는 호출 순서도 확인했다.

**실행 근거:** 실제 `draft-storage.js`를 Node의 탭 저장소 대역에서 실행했다. clear 후 이전 세대 쓰기=false, 남은 개인 초안 키=0, 새 세대 쓰기=true로 PASS였다. 다른 브라우저/탭의 화면 정리나 실제 로그아웃 E2E를 검증한 것은 아니다.

## 4. 비밀번호 변경과 진행 중 로그인 경합의 보완 판정

초기 검토 시점의 `AccountController.password()`는 비밀번호를 변경한 뒤 `findByPrincipalName()`으로 이미 저장된 다른 HTTP 세션만 삭제했다. `AuthController.login()`은 비밀번호 인증 후 별도로 `adoptGuest()`와 `establish()`를 실행했다. 이전 비밀번호 인증을 이미 통과한 요청이 세션을 아직 저장하지 않았다면, 비밀번호 변경과 세션 삭제 조회가 끝난 뒤 그 요청이 새 세션을 저장할 수 있었다. 당시 `RoomPrincipal`과 `IdentityService.actor()`에는 비밀번호 변경 세대를 비교하는 코드가 없었다.

**초기 판정:** 코드에서 확인한 경합 가능성으로 책임 에이전트에 전달했고 credential revision 보완을 요구했다. 이 검토자가 초기 결함을 실제 병렬 로그인으로 실행한 것은 아니다.

**직접 재검토한 보완:**

- `V2__credential_revision.sql`은 기존 계정에도 기본값 0의 `credential_revision`을 추가하고 음수를 막는 제약을 둔다. 일반 프로필의 JPA `@Version`과 인증 철회 세대를 분리했다.
- `SecurityConfig`의 사용자 로드는 계정의 현재 revision을 `RoomPrincipal`에 담는다. credential을 지울 때 revision은 유지하고 비밀번호 해시만 제거한다.
- `AccountService.password()`는 계정 owner 행 잠금 아래 비밀번호와 credential revision을 함께 변경한다. `AccountController.password()`는 변경한 브라우저의 principal만 새 revision으로 교체·저장한 뒤 다른 저장된 HTTP 세션을 철회한다.
- `IdentityService.adoptGuest()`는 같은 계정 owner 행 잠금을 잡고 현재 DB revision을 재확인한다. 비밀번호 검증 뒤 계정 연결 전에 revision이 바뀌면 로그인 요청을 거절한다.
- 연결 검사를 통과한 뒤 HTTP 세션 저장 전에 비밀번호가 바뀌는 나머지 틈도 `IdentityService.actor()`가 막는다. 보호된 API 진입 때 DB와 principal revision을 비교해 다르면 HTTP 세션을 무효화하고 context를 비운 뒤 `401 SESSION_EXPIRED`를 반환한다.

**직접 읽은 회귀 테스트와 XML:** `passwordRevisionRejectsOldAuthenticationPersistedAfterPasswordChange()`는 이전 비밀번호로 인증한 객체를 보관한 다음 비밀번호 변경과 기존 세션 철회를 끝낸다. 그 후 이전 인증을 JDBC Session에 실제 저장하고 해당 쿠키로 내보내기에 접근해 `401 SESSION_EXPIRED`, 이후 비회원 bootstrap, 변경을 수행한 브라우저의 내보내기 200을 확인한다. 처음 요청의 병렬 타이밍 전체를 재현하는 대신, 세션 철회 조회가 놓치는 가장 불리한 저장 순서를 결정적으로 구성한 테스트다.

XML의 `PracticeRoomApiTests` 9건과 `RestartPersistenceTests` 1건, 실패/오류/건너뜀 모두 0을 직접 확인했다. guest 활동/계정 연결 회귀와 credential revision 회귀 testcase에도 failure/error 항목이 없었다. XML 시각은 각각 `2026-12-09T13:23:08.426Z`, `2026-12-09T13:23:22.537Z`다. 테스트를 실행하고 `bootJar` 성공을 보고한 주체는 백엔드 담당이며, 이 검토자는 실행을 반복하지 않았다.

**현재 판정:** 지적한 늦은 이전 자격 로그인으로 보호된 API에 계속 접근하는 경로는 코드와 해당 회귀 결과에서 보완됐다. 재검토한 변경에서 추가 중대 결함은 발견하지 못했다. 이미 서버의 권한 검사를 끝내고 처리 중인 요청까지 비밀번호 변경으로 롤백·취소한다는 보장은 이 구현이나 위 테스트에서 제공하지 않는다.

## 검증 근거의 구분

| 근거 | 이 검토자의 직접 확인 | 다른 담당자의 보고 또는 미확인 |
| --- | --- | --- |
| Java/JS/SQL/계약 | 코드·스키마·회귀 테스트 직접 열람, 위 네 결함의 보완 확인 | 전체 코드에 결함이 없다는 보장은 아님 |
| 분리 함수 실행 | 실제 JS 추출 함수의 지연 저장 이동 가드, 실제 저장 세대 모듈의 오래된 쓰기 거부를 Node에서 실행해 PASS | 실제 브라우저 DOM·요청·DB의 전체 여정과 구분 |
| Gradle/API·재시작 테스트 | XML 9+1건 및 실패/오류 0 직접 파싱 | 실행·`bootJar` PASS는 백엔드 담당 보고이며 직접 재실행하지 않음 |
| 실제 HTTP·UI | 이 검토자는 서버·브라우저를 실행하지 않음 | 책임 에이전트가 로컬 HTTP smoke와 offline 복구, 두 탭 409 선택 복구, 1500ms 저장 중 1→3 이동 시 3 유지/추가 dialog 0, 30초 만료 후 초안 유지, 2답변·1건너뜀 완료/복습을 PASS로 보고함 |
| 운영 환경 | 공개 작업 차단 조건을 읽고 유지 | 실제 PostgreSQL, Coders, 공개 운영 URL은 미확인 |

## 가장 강한 남은 반론

현재 근거는 로컬 H2·애플리케이션 코드와 제한된 여정의 검증이다. 실제 PostgreSQL의 마이그레이션·행 잠금·JDBC Session, 배포 프록시를 거친 Secure 쿠키·재시작과 데이터 보존이 같은 조건에서 통과했다는 근거는 아직 없다. 이 차이를 XML 10건이나 로컬 브라우저 PASS로 없앨 수 없다. 운영 연결이 허용되면 새 DB/V1→V2 적용, 계정 연결·답변 저장/완료 경합, credential revision 철회·재시작을 실제 PostgreSQL에서 다시 확인해야 한다. 현재는 과거 자격 증명 조치 확인이 선행돼야 한다.

## 운영·검증의 남은 경계

- 실제 HTTP API smoke·브라우저 검증은 책임 에이전트의 별도 증거다. 위에 전달받은 PASS 범위를 명시했으며, 이 검토자가 직접 조작하거나 모든 viewport·접근성을 전수 확인한 것으로 확대하지 않는다. 실제 캡처·실행 기록의 최종 판정은 책임 에이전트가 확인한다.
- H2 PostgreSQL 모드의 테스트와 운영 PostgreSQL의 Flyway/잠금/재시작 검증은 같은 증거가 아니다. 이 검토자는 실제 PostgreSQL을 실행하지 않았다.
- 비밀번호 변경 뒤 인증 철회 회귀와 계정 삭제 등 로컬 API 테스트는 운영 연결과 구분한다. 운영 전에는 실제 세션 지속·철회, 계정 삭제 뒤 접근 거부, 응답 지연/유실 뒤 재시도·최종 DB 상태를 승인된 실제 환경에서 확인해야 한다.
- 과거 Git 기록의 사용 중일 수 있는 DB 비밀번호 변경·폐기 확인 전 커밋 공개/푸시/fork/배포는 차단돼 있다. 이 검토에서 값을 열람·복사·출력하지 않았고 공개 작업도 수행하지 않았다. 현재 코드의 환경 변수 전환만으로 과거 노출을 해결했다고 판정하지 않는다.
- 테스트 소스 존재·분리 함수 PASS·담당자의 테스트 보고·실제 운영 검증을 구분한다. 본 문서만으로 최종 출시 승인을 선언하지 않는다.


## 2026-12-09 폰트·홈 시각 재수정의 독립 검토

책임 에이전트와 별도의 내부 검토 에이전트가 최신 공통 지침·product-engineering·project-ui-quality, design.md/fonts.md, home.js/home.css/app.html과 API/라우팅 계약을 직접 읽었다. 이번 검토 담당은 브라우저·Gradle 실행·코드 수정·외부 전송을 하지 않았고 실제 화면의 독립 관찰을 가장하지 않는다. 시각 평가는 책임 에이전트의 실제 캡처로 별도 수행한다.

검토에서 같은 form의 details·유형/개수 radio, 자유 모드의 시간값 보존은 계약을 유지함을 확인했다. 늦은 생성 응답이 새 pending requestId를 지울 가능성은 캡처한 ID와 현재 저장 ID가 같을 때만 삭제하도록 수정했다. dashboard 취소가 ApiError로 포장되는 경우도 catch의 signal.aborted로 차단했다. 부가 dashboard 조회를 기다리던 렌더 반환은 void 조회로 바꿔 뒤늦게 폼의 키보드 포커스를 main으로 이동시키지 않게 했다. 직무 버튼의 접근 가능한 이름은 현재 직무를 포함하고 선택 변경 시 갱신한다.

직접 UI 검증에서 세부 설정 닫은 채 POST한 직무/유형/개수/난이도/시간값이 API 요청에 그대로 전달됐고 실제 연습/메모 저장/새로고침 복원에 연결됐다. 자유→타이머 전환, Escape 닫기/포커스 복귀, 직무 변경 이름/질문 은행 링크, 빈 직무 검색, 비회원의 북마크 출처 오류를 확인했다. 실제 스크린리더·실물 기기·운영 환경 검증으로 확대하지 않는다.


## MD 시스템·복습 확장의 독립 반론과 해결

이번 내부 검토 담당은 공통·프로젝트 AGENTS와 product-engineering/UI 기준, 최신 MD·API·Java/JS/CSS를 직접 읽었다. 소스/계약 검토이며 Gradle/브라우저 실행·화면 관찰·외부 전송을 하지 않았다. 책임 에이전트가 전달받은 반론을 아래처럼 구현과 실제 결과로 확인했다.

| 독립 반론 | 반영과 확인 |
|---|---|
| 계정에3개 owner가 연결되면 같은 requestId의 최근2행만 봐서는 다른 fingerprint를 놓친다 | 전체 actor owner의 충돌 fingerprint exists 검사와 같은 요청의 createdAt/id 역순 조회로 수정. 새 회귀1건과 전체17건 통과. |
| MD가 있어도 필수 토큰/타입 오류·실제 CSS breakpoint가 따로 움직이면 원본이 아니다 | 참조 누락·타입 값·6개 breakpoint 검사, 전체4CSS template 생성. 누락/잘못된 폰트 거절과650/651 전체 출력·기본 복원,4viewport computed 불일치0. |
| 기록의 snapshot type/job을 재사용하면 질문 수정 뒤422가 반복된다 | 재연습 전에 현재 질문을 GET. 실제 개인 질문을technical/backend→personality/common으로 바꾼 뒤 POST201과 최신 질문/빈 답변을 확인. |
| Storage 쓰기 실패에서 pending nonce가 사라지면 응답 유실 재시도가 중복 생성한다 | 모달 closure에 pending 보존. 실제 Storage.setItem 예외+201응답 차단→같은 requestId 두 POST→정상1개 생성/기록 확인. 창을 닫은 뒤 저장소 불가 상태의 영구 복구로 확대하지 않는다. |
| 질문 삭제 확인/기록 삭제 후 늦은 응답이 다른 경로를 덮어쓴다 | 캡처한 signal의 abort를 성공/오류/확인 뒤 검사. 기록 상세 버튼은 event.currentTarget을 await 전에 캡처. 독립 담당이 수정 소스를 재확인했고 버튼 캡처는 책임자가 추가 보완. 실제 지연 DELETE UI 시험은 별도로 하지 않았다. |
| 전체 선택에서 선택을 먼저 지우면 기존 선택 직무를 잃는다 | eligible 후보를 clear 전 계산. 독립 재검토로 소스를 확인했고 실제 한 질문 선택/전체 체크/해제/고정 막대·키보드는 책임자가 확인. 다중 직무10개 UI 전수 시험으로 확대하지 않는다. |

또한 책임자의 실제 화면 확인에서 빈 목록/선택0개에 남던 고정 행동과 긴 복습 설명을 줄였고, 메뉴 닫기의 지연 focus 복귀를 같은 경로·다른 모달이 없을 때로 제한했다. 브라우저에서 페이지 main 포커스, Tab/Shift+Tab/Escape 복귀를 직접 확인했다.

Stitch는 새로운PC/모바일 시안, Gemini는 공개 브리프만 본 텍스트 반론을 제공했다. 이는 내부 검토와도 별도의 증거이며 전문가/사람의 승인 또는 실사용자 선호로 합산하지 않는다. 전체17개 서버 테스트·실제 로컬 HTTP/브라우저·실행 jar 자산·MD fixture 검증은 책임 에이전트가 실행한 결과다. 실제 PostgreSQL/Docker/Coders/실물 기기·스크린리더는 미확인이며 공개 제한은 계속된다.


## 2026-12-12 awesome-design-md 연결의 독립 코드 검토

기존 내부 검토 에이전트가 공통·프로젝트 지침/UI 스킬, 최신 design.md, Linear 원문/ADOPTION/LICENSE/SOURCE.json, UI 실행 MD, home/product-ui/typography/app CSS와 app.html/빌드 연결을 직접 읽었다. 원본3파일의 bytes/SHA가 manifest와 일치함을 로컬에서 확인했다. 원격 재확인·수정·빌드·서버·브라우저·외부 전송은 하지 않았다.

최강 반론은 문서·토큰의 일치만으로 화면의 완성도를 판정할 수 없다는 점이다. 소스 검토에서는 기존 CSS의 특이성 때문에 대화상자 제목과 빈 상태 제목이500으로 남는 결함을 찾아600 토큰으로 명시했다. 앞선 home padding/radius는 후행 adapter가 의도대로 덮으며 옛 c-setup은 현재 JS/템플릿에서 사용하지 않는 것을 확인했다. 보조 분류 라벨500·브랜드750/홈 숫자500은 역할 예외로 기록했다. hover/타이머 선·고정 영역 그림자의 남은 청회색 값도 실행 토큰으로 맞췄다.

검토자는 수정 소스를 재확인하고 추가 결함을 찾지 못했다고 보고했다. 실제 브라우저의 폰트/레이아웃/대비·조작/정상·오류 검증은 책임 에이전트의 별도 작업이며 이 독립 코드 검토를 독립 시각 심사나 사람의 승인으로 표시하지 않는다.

## 2026-12-12 녹음 기능 검토

이전 검토 담당이 공통·프로젝트 AGENTS, product-engineering 기준, 연습·소유권·게스트 만료 코드, V4/API와 플레이어·라우터 연결을 읽었다. 기기마다 저장되는 브라우저 녹음과 기존 DB에 붙이는 방식을 비교했다. 질문별 답변 ID, 부모 세션 잠금, 오디오의 별도 버전, 저장 중 이동 제어, 삭제 뒤 파일과 빈 버전의 구분을 수용 기준으로 삼았다.

구현 검토에서 로그아웃 성공 뒤 남을 수 있는 이전 녹음 DOM, 종료가 지연되는 삭제 요청, 타 탭에서 교체된 녹음에 대한 기록 화면의 복구를 지적했다. 성공한 로그아웃은 대기 중인 녹음과 플레이어를 정리한 뒤 홈을 새로 연다. 삭제와 저장에 25초 제한 및 취소를 적용하고, 기록의 삭제가 다른 탭 교체와 충돌하면 최신 기록을 다시 조회한다. 검토자는 소스만 확인했고 브라우저·DB·운영 검증은 책임자가 별도로 기록한다.
