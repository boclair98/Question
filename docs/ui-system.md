# Question UI 시스템 — 실제 빌드 원본

2026-12-10. 사용자가 선택한 C안의 차분한 면접 연습실을 전체 화면에 연결한다. 이 문서는 폰트·색·간격·배치·반응형·조작 상태·모션의 현재 기준이다. [fonts.md](../fonts.md)는 폰트 파일·라이선스·로딩/fallback의 원본, [design.md](../design.md)는 방향/관찰/검증 기록, [API 계약](api-contract.md)은 서버 의미의 원본이다.

## 문서와 실행 코드의 연결

아래 한 개의 `json` 구간을 Gradle `compileDesignSystem`이 읽어 `build/generated/design-resources/static/css/design-tokens.css`를 만든다. 같은 태스크는 `src/main/design/*.css` 전체의 breakpoint 표시를 이 JSON의 값으로 채워 `product-ui.css`를 비롯한 실행 CSS로 만든다. `processResources`·`bootJar`·`bootRun`에 자동 연결한다. 생성 CSS는 수동 편집하거나 CDN으로 대체하지 않는다. MD 저장만으로 이미 실행 중인 jar가 바뀌지는 않으며 빌드·서버 새 실행·브라우저 새로고침으로 반영한다.

입력 JSON/이름/값/breakpoint가 잘못되거나 template 표시가 남으면 빌드를 실패시킨다. Python·Node·유료 서비스·새 UI 프레임워크는 이 생성 과정의 필수 의존성이 아니다. 숫자는 이번 제품에서 정한 값이며 논문이나 특정 회사가 보장하는 보편 미감으로 표현하지 않는다.

## 실행 토큰

<!-- ui-tokens:start -->
```json
{
  "schemaVersion": 1,
  "tokens": {
    "bg": "#0e1013",
    "surface": "#171b20",
    "surface-deep": "#121519",
    "raised": "#20252b",
    "ink": "#f3f5f3",
    "muted": "#b7bec9",
    "accent": "#d5ef9a",
    "on-accent": "#1c2b16",
    "line": "#373e46",
    "line-soft": "#2a3037",
    "control-line": "#707886",
    "focus": "#e1ffae",
    "danger": "#ffb8ae",
    "warning": "#efd397",
    "success": "#c8e8a0",
    "selection-surface": "#222c1d",
    "selection-line": "#72885b",
    "danger-surface": "#35282a",
    "danger-line": "#8b5d55",
    "warning-surface": "#2b2a22",
    "warning-line": "#6c5c3b",
    "success-surface": "#26302a",
    "success-line": "#5f7453",
    "font-ui": "\"Pretendard Variable\", Pretendard, -apple-system, BlinkMacSystemFont, \"Apple SD Gothic Neo\", \"Noto Sans KR\", \"Malgun Gothic\", \"Segoe UI\", sans-serif",
    "font-body-size": "16px",
    "font-body-weight": "400",
    "font-body-leading": "1.7",
    "font-body-tracking": "-0.01em",
    "font-support-size": "14px",
    "font-support-leading": "1.65",
    "font-heading-weight": "600",
    "font-section-weight": "600",
    "font-action-weight": "600",
    "font-number-weight": "600",
    "type-display": "56px",
    "type-page": "36px",
    "type-section": "22px",
    "type-brand-small": "18px",
    "type-question": "24px",
    "type-body": "16px",
    "type-support": "14px",
    "type-meta": "12px",
    "home-heading-size": "28px",
    "space-1": "4px",
    "space-2": "8px",
    "space-3": "12px",
    "space-4": "16px",
    "space-5": "20px",
    "space-6": "24px",
    "space-7": "32px",
    "space-8": "40px",
    "space-9": "48px",
    "space-10": "64px",
    "radius": "12px",
    "radius-control": "8px",
    "radius-panel": "12px",
    "radius-large": "16px",
    "radius-pill": "999px",
    "content-max": "1200px",
    "page-gutter": "48px",
    "panel-padding": "20px",
    "control-height": "48px",
    "target-min": "44px",
    "motion-fast": "120ms",
    "motion-base": "160ms",
    "motion-panel": "180ms",
    "motion-wave": "1400ms",
    "ease-out": "cubic-bezier(.2,.7,.2,1)",
    "shadow-soft": "0 8px 24px #0000000d",
    "shadow-dialog": "0 24px 80px #00000070",
    "type-practice": "30px",
    "overlay": "#05070ab8",
    "shadow-sticky": "0 -10px 30px #0e101340",
    "pinned-space": "0px",
    "host-dock-space": "0px",
    "bar-height": "2px",
    "radius-tag": "6px"
  },
  "responsive": {
    "smallMax": 380,
    "mobileMax": 700,
    "navMax": 900,
    "compactMax": 1000,
    "setupWideMin": 1100,
    "wideMax": 1150
  },
  "tabletTokens": {
    "page-gutter": "28px"
  },
  "mobileTokens": {
    "page-gutter": "20px",
    "panel-padding": "16px",
    "type-page": "28px",
    "type-question": "20px",
    "home-heading-size": "24px",
    "type-practice": "24px"
  }
}
```
<!-- ui-tokens:end -->

## 작업 화면 밀도 · 2026-12-12

홈의 별도 소개와 정지 다이얼을 없애고 질문당 시간을 세부 설정의 요약 한 곳에 표시한다. 선택 직무의 직무 질문은 PC에서 최대 7행, 좁은 화면에서는 최대 4행을 보여준다. 900px 이하는 시간·필터를 접은 상태로 시작한다. 실제 좁은 폭에서는 질문 목록이 연습 설정 다음으로 이동한다. 탐색과 콘텐츠는 같은 좌우 정렬선을 쓰고 고정 높이의 소개·푸터를 두지 않는다. 상단·그룹 간격은 space-2~space-6, 주요 패널 안쪽은 PC20px/모바일16px, 보통 컨트롤 44~48px다. 녹음의 권한·저장/교체·오류 문구, 기록의 보관 조건과 질문 필터가 판단에 필요한 자리에 남는다.

## 이전 녹음과 복습의 결정 · 2026-12-12

Linear 원문의 표면 단계와 명확한 제목·행동의 위계를 C안에 적용한다. 홈은 제목·시간 요약과 설정을 가까이 두고, 모바일은 제목과 설정을 먼저 보여준다. 질문 은행·복습 노트는 검색 및 필터를 한 면에 묶고 질문 목록의 폭을 확보한다. 연습실은 간결한 타이머 아래 질문·녹음·점검 가이드·메모·자가 점검 순이다. 기록은 녹음 수와 연습 타이머를 나누고 답변마다 플레이어를 보여준다.

녹음 중에는 상태 이름·시간·정지 버튼, 저장 전에는 미리 듣기와 저장, 저장 뒤에는 다시 듣기를 표시한다. 녹음과 오류는 danger 계열, 다시 듣기와 주 행동은 accent, 중립 조작은 control-line을 쓴다. 타이머 종료·녹음 정지·답변 완료의 상태는 각각 갱신한다. 재생 위치는 오디오 요소에서 읽고 방향키로 이동할 수 있다. 녹음 점의 모션은 motion-wave 토큰을 따르며 reduced-motion에서 정지한다.

`studio.css`는 `compileDesignSystem`이 생성하는 실행 파일 중 하나다. 현재 JSON은 작업 화면 밀도를 정한 최신 값이다. 녹음 개편 당시 홈 제목은60px(모바일36px)이었다. 아래 이전 시행의 구체 수치는 당시 기록이다.

## 역할과 배치

| 화면 | 먼저 읽을 것과 행동 | 구현 경계 |
| --- | --- | --- |
| 연습 준비 | 직무/유형/개수 → 시간·필터 → 시작 | 설정 요약의 시간과 선택 직무의 실제 질문을 표시한다. 좁은 화면은 먼저 설정과 시작 버튼을 보여준다. |
| 질문 은행 | 전체 질문의 본문 → 검색/필터 → 의도/가이드 → 이 질문 연습 | 가독성 있는 행과 조용한 구분선. 제목을 우측 보조 버튼 때문에 좁히지 않는다. 모바일은 검색을 유지하고 부가 필터를 현재 조건과 함께 접는다. |
| 복습 노트 | 최근 완료 평가가 ‘다시 연습’인 실제 질문 → 지난 답변 → 선택/한 질문 재연습 | 질문을 주인공으로 두며 수치/성과를 만들지 않는다. 한 직무+공통 질문, 최대10개. 상태·수량·이전 답변은 본인 서버 응답만 쓴다. |
| 답변 연습 | 현재 질문 → 음성 녹음/재생 → 메모/자가 점검 → 답변 완료 | 녹음 저장과 메모 저장의 상태를 각각 표시한다. 작은 화면의 타이머와 고정 행동은 질문과의 간격을 줄인다. |
| 기록·상세 | 진행 중 이어하기와 완료한 답변 듣기 → 해당 질문 재연습 | 실제 녹음이 있는 답변에 플레이어를 붙인다. 원본 삭제 질문의 스냅샷과 음성은 기록에서 볼 수 있다. |
| 계정·질문 편집 | 입력 → 검증/저장 → 결과/복구 | 과장된 홍보 영역 대신 실제 폼, 명확한 레이블과 오류/충돌을 제공한다. |

### 반응형과 큰 글자

- max content1200px, 기본 좌우 거터48px,900px 이하28px,700px 이하20px. 값은 위 JSON에서 생성된다.
- 900px 이하면 홈의 질문을 설정 밑으로, 네 가지 주 탐색을 헤더 아래로 배치한다. 진행 중 연습에서는 주요 탐색을 메뉴에 보관한다. 700px 이하면 목록/폼을 내용의 읽기 순서로 재배치한다.
- flex/grid 자식 min-width:0, 한글 keep-all+긴 문자열 anywhere. 타입/컨트롤의 em 기반 최소 폭과 wrap으로200% 글자를 수용한다. 필수 텍스트를 줄이거나 감추는 방식으로 넘침을 해결하지 않는다.
- 질문 은행 부가 필터는 모바일에서 기본 접힘이며 현재 조건을 요약하고 명시적으로 펼칠 수 있다. 입력/검색/초기화/뒤로가기의 URL 상태를 유지한다.
- 복습 선택 행동의 고정 모바일 바는 실제 높이만큼 하단 공간과 scroll-margin을 확보한다. 코더스 위젯이 있으면 64px를 더 확보하고 연습·복습 하단 조작과 토스트를 올린다. 확대·키보드·회전 후에도 가리지 않는지 확인한다.

### 색·타입·간격

- 배경/표면/raised는 탐색과 작업 영역의 관계를 나눈다. `line-soft`는 장식 구분선이며 조작 가능성을 뜻하지 않는다. 컨트롤은 `control-line`을 사용한다. 본문·보조·주 행동·포커스·오류/주의/성공을 의미 역할로 구별한다.
- 연녹색은 C안의 식별성과 주 행동을 위해 유지한다. 외부 검토의 더 낮은 채도 제안은 실제 관찰 없이 브랜드를 바꿀 근거로 채택하지 않는다. 선택 표면은 낮은 면적으로 쓰고 check/문구/aria 상태를 함께 둔다.
- 제목/본문/보조/숫자/컨트롤은 같은 Pretendard 계열로 묶는다. 큰 숫자만으로 정보 중요도를 대체하지 않으며 작은 메타에는 필수 지시를 넣지 않는다.
- 그룹 안8–16px, 관련 그룹20–24px, 영역 사이32–48px를 기본으로 하고 컴포넌트의 콘텐츠가 요구하는 예외는 기록한다. 탭·라디오·체크·아이콘 버튼의 클릭 영역은 보통44px 이상이다.
- 주요 대비 조합은 본문/bg, muted/bg, on-accent/accent, control-line/surface로 계산하고 정상/오류/선택/포커스를 실제 화면으로 확인한다. 일부 대비 검사만으로 접근성 전체 적합성을 선언하지 않는다.

## 모션과 조작 상태

| 역할 | 시간·방법 | 보존할 동작 |
| --- | --- | --- |
| 버튼·선택 상태 | fast120ms, base160ms, 필요한 color/border/background/transform만 | 즉시 조작 가능, 중복 요청은 실제 busy 상태, 터치에 hover 강제하지 않음 |
| 대화상자 등장 | panel180ms ease-out, opacity와4px 이동 | showModal 즉시 포커스, Escape/닫기/포커스 복귀, 종료 콜백에 저장을 의존하지 않음 |
| 가이드·지난 답변 열기 | panel180ms의 가벼운 내용 등장, 명시적 details | 닫기/열기가 저장·취소를 뜻하지 않음, 키보드 유지, 텍스트는 기본부터 존재 |
| 토스트·저장 상태 | 조용한 등장/색 변화, aria-live 유지 | ‘저장 중’과 서버 ‘저장됨’을 구분, 실패/409는 복구 행동 |
| 타이머 | 실제 값과 상태만 갱신 | 장식적 자동 카운트다운/펄스·패럴랙스/배경 루프 없음, 만료가 제출 아님 |
| reduced-motion | 전환/등장 애니메이션 제거 | 숨겨진 초기 상태를 남기지 않음, 내용·선택·포커스·저장·완료는 그대로 가능 |

로딩/빈 결과/오류/성공/저장/미확정/충돌은 색만으로 전달하지 않는다. 큰 모션을 추가해 ‘예쁨’을 대체하지 않는다. 연속 클릭·중단·닫기·네트워크 지연과 실제 콘텐츠로 판단한다.

## 외부 검토와 채택 경계

2026-12-10에 Linear 공식2024 UI 개편 글의 게시 앱 이미지를 실제로 다시 열어 탐색/목록/상세의 정렬·밀도·명도 경계를 관찰했다. TDS Button 현재 문서의 실제 예시·주/보조/로딩/비활성/접근성 설명도 확인했다. 로그인 후 앱 전체·실물 모바일 검증이 아니다. 원문의 로고·코드·전용 서체는 가져오지 않는다.

Stitch의 새 PC/모바일 복습 시안과 Gemini 웹의 공개 브리프 기반 독립 검토를 비교한다. Gemini는 화면을 보지 않은 텍스트 검토임을 명시했다. 정지 타이머 프리뷰의 명시, 모바일 행간/스크롤, 최신 평가·계정 전환·삭제 질문의 실패 검증을 채택한다. generated HTML의 밝은 검색칸·데모 데이터·미구현 링크는 실제 제품에 복사하지 않는다. 최종 미감은 실제 코드/콘텐츠/뷰포트 캡처로 판단한다.

## 검증과 변경 규칙

`compileDesignSystem` → 관련 서버 테스트/bootJar → 실제 localhost UI.360×800·390×844·768×1024·1440×900에서 홈/목록/연습/복습/기록/폼을 변경 범위에 맞게 확인한다. 실제 폰트와 차단 fallback,200% 글자·키보드·focus·터치·reduced-motion·정상/오류/빈 결과/저장·API 권한/최신 평가/멱등성은 별도 증거로 남긴다.

고정 요소의 `pinned-space`와 실제 기록 막대의 `bar-height`는 MD의0px/2px 기본값에서 DOM/서버 데이터에 따라 동적으로 갱신한다. 내부 타이머 크기는 실제 표시의 비율을 위한 컴포넌트 값이다. 나머지 공유 참조 이름과 타입 역할 값은 생성 시 검증한다.

검증 결과는 [runtime-verification.md](runtime-verification.md)와 [ui-evidence.md](ui-evidence.md)에 기록한다.

### 실제 화면 검토 뒤 마감

복습 선택 막대는 질문을 선택한 동안에만 표시하고 빈 목록/오류/선택0개에는 숨겨 비활성 조작이 내용을 가리지 않게 한다. 복습 평가 규칙은 44px 요약을 가진 접이식 설명으로 제공하고 지난 답변·질문·재연습을 먼저 보인다. 모바일 비회원 안내와 검색 사이24px, PC 질문 필터의 적용 버튼은 체크/초기화와 같은 행에 둔다. 메뉴에서 페이지로 이동하면 이전 메뉴 버튼으로 늦게 포커스를 돌리지 않고 새 본문 포커스를 유지한다.

선택이 생기면 모바일 고정 막대 높이를 실제 측정해 하단 공간을 확보한다. 체크한 질문은 막대 위로 보이도록 이동하고, 선택 해제로 막대를 숨길 때는 질문 체크박스로 포커스를 복귀한다.


## 2026-12-12 · awesome-design-md 원문 적용

[원본과 적용표](references/awesome-design-md/ADOPTION.md)를 읽고 기존 C안을 한 방향으로 다듬었다. 위 JSON은 near-black/charcoal surface ladder·제목600/본문400·8/12/16 반경·선의 강약을 적용한 현재 실행값이다. 강조색/상태/한글 폰트·16px 본문/44~48px 타깃과 기존 콘텐츠 breakpoint는 제품의 계약을 보존한다. 원문의 Linear 공식 전용 서체나 마케팅 컴포넌트는 가져오지 않았다. 이전 절의 색/크기 값과 다르면 위 실행 JSON이 현재 값이며 이전 기록은 당시 검증 이력이다.
