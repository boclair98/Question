# 면접질문서비스 폰트 설정

## 현재 화면 밀도 · 2026-12-12

브랜드는 22px/700과 좁은 화면의 18px 크기로 한 번만 표시한다. 홈 제목은 실행 MD의 28px/600과 24px/600, 본문·질문 미리보기는 16px/400, 보조·선택·페이지 이동은 주로 14px다. 숫자는 같은 Pretendard의 tabular-nums를 사용하며 재생 숫자와 타이머에 적용한다. 본문 행간 1.7과 버튼의 줄바꿈을 지켜 200%와 fallback에서도 조작을 읽을 수 있게 한다. 아래 크기와 Q 아이콘은 앞선 화면의 이력이다.


2026-12-09. 이 서비스의 타이포그래피 기준 문서다. 실제 브라우저 적용은 `src/main/design/typography.css`, 첫 화면의 `src/main/design/home.css`, `templates/app.html`이 담당하며, 폰트 변경 시 이 문서와 CSS를 함께 갱신한다. 문서만 저장하고 화면에 반영됐다고 보고하지 않는다.

## 이번 수정의 근거

실제 Windows Chromium의 `CSS.getPlatformFontsForNode`로 제목은 Malgun Gothic, 타이머는 Consolas와 GulimChe, Q 표식은 Georgia를 사용함을 확인했다. 특히 숫자0의 사선과 한글 단위의 다른 자면이 섞이고, 장치마다 본문 글꼴이 달라졌다. C안의 색·구도와 연습/저장 기능은 유지하면서 글꼴과 타입 역할을 통일한다.

2026-12-09에 [TDS Typography](https://tossmini-docs.toss.im/tds-mobile/foundation/typography/)의 PC 실제 화면과 제목/본문/토큰·더 큰 텍스트 설명을 다시 확인했다. 역할을 구분하고 확대 시 줄높이와 배치가 수용하도록 하는 원칙만 참고한다. Toss 전용 폰트·브랜드·숫자 표를 복제하지 않는다. 이번 문서의 수치는 이 제품의 선택이다.

## 폰트 파일과 로딩

- 기본: **Pretendard Variable v1.3.9**, normal, 가변 weight45–920. [공식 배포](https://github.com/orioncactus/pretendard/tree/v1.3.9)와 [공식 라이선스](https://github.com/orioncactus/pretendard/blob/v1.3.9/LICENSE)를 확인한다.
- 공식 variable dynamic subset의 unicode-range·글리프·이름을 보존하고 서비스의 `/fonts/pretendard/`에서 직접 제공한다. 페이지에 필요한 문자 구간만 다운로드한다. 사용자의 브라우저가 외부 폰트 CDN에 접속하지 않도록 한다.
- `font-display: swap`. 로딩이 늦거나 실패해도 텍스트와 조작을 제공한다. 기본 라틴/숫자 구간만 preload하며 한글 구간은 실제 내용에 따라 가져온다.
- SIL Open Font License1.1을 `static/fonts/pretendard/LICENSE.txt`에 동봉한다. 글꼴 자체를 수정하거나 기기에 시스템 폰트를 설치하지 않는다.
- fallback: `"Pretendard Variable", Pretendard, -apple-system, BlinkMacSystemFont, "Apple SD Gothic Neo", "Noto Sans KR", "Malgun Gothic", "Segoe UI", sans-serif`.
- 폼·메뉴·모달·숫자도 같은 계열을 사용한다. 임의의 serif/monospace 폰트로 역할을 나누지 않는다. 숫자는 `tabular-nums`, `"tnum" 1`, `"zero" 0`으로 정렬과 보통0 모양을 유지한다.

## 역할별 설정

| 역할 | 크기 | 굵기 | 행간 | 자간 |
| --- | --- | --- | --- | --- |
| 기본 본문·질문 가이드 | 16px | 400 | 1.7 | -0.01em |
| 첫 화면 제목 | PC48px / 모바일31px | 650 | 1.3 / 1.38 | -0.035em |
| 나머지 페이지 제목 | 기존 반응형28–40px 범위 | 650 | 1.35–1.4 | -0.025em |
| 섹션 제목 | 22px | 650 | 1.4 | -0.02em |
| 질문·소제목 | 기존18–28px 범위 | 600–650 | 1.5 | -0.02em |
| 보조 안내·저장 상태 | 14px | 400–500 | 1.65 | -0.005em |
| 입력·선택·일반 버튼 | 기존14–16px | 입력400/레이블500/행동600 | 1.5 | -0.01em |
| 홈 정지 타이머 | PC6em / 모바일2.625em | 500 | 1.05 | -0.065em |
| 연습 타이머·통계 | 기존 반응형 크기 유지 | 600 | 기존 타이머 구조 유지 | 타이머-0.045em/통계-0.01em |
| 워드마크·Q 표식 | 기존26px/23px | 750/700 | 기존 크기 유지 | -0.035em/0 |

영문 작은 장식 라벨은 기존 크기·넓은 자간을 유지한다. 필수 안내를 그 라벨의 크기로 내리지 않는다. 작은 화면의 입력 폰트는 기존16px를 유지한다. 굵기는 가변 폰트의 실제 weight를 사용하고 `font-synthesis:none`으로 인위적인 굵기/기울임을 막는다.

## 줄바꿈·접근성·검증

- 한글은 keep-all과 안전한 overflow-wrap, flex/grid의 min-width:0을 유지한다. 고정 높이·폰트 축소로 긴 질문이나 확대된 글자를 감추지 않는다.
- 360×800·390×844·768×1024·1440×900에서 홈 설정, 긴 질문·가이드, 입력·저장·빈 결과를 확인한다. 기존 다크 테마를 유지한다.
- `document.fonts.ready`와 실제 platform font를 확인한다. computed font-family만으로 다운로드·렌더링 성공이라고 판정하지 않는다.
- 200% 텍스트 확대, 필요한 글꼴 요청 실패 시 fallback, 키보드 포커스와 타이머 숫자/단위 간격을 확인한다.
- 글꼴 파일/라이선스·CSS·HTML이 jar에 포함되고 실제 HTTP로 제공되는지 확인한다. 폰트 변경에 백엔드·DB·API를 변경하거나 공개 배포를 진행하지 않는다.

## 실제 검증 결과 · 2026-12-09

- Windows Chromium·Java17/Spring Boot 실제 로컬 서비스에서 확인했다. 360×800·390×844·768×1024·1440×900의 홈을 직접 캡처했고 가로 넘침·한 글자씩 쌓이는 컨트롤·클리핑을 확인해 수정했다. 태블릿의 큰 다이얼은 작은 요약으로 바꾸고 메뉴 진입을 보완했다. PC 주 CTA는 y699–755px/높이56px였다. 진행 중 기록이 없는 모바일은 앞선 캡처에서 y738–794px였고, 진행 중 기록이 있는 경우에는 실제 이어하기를 먼저 제공한다.
- `CSS.getPlatformFontsForNode`로 홈 제목, 타이머 숫자/한글 단위, 직무명, 시작 버튼이 모두 사용자 정의 Pretendard Variable을 실제 사용함을 확인했다. font-family 문자열만 확인한 결과가 아니다. 타이머 숫자0의 사선과 Consolas/GulimChe 혼용을 제거했다.
- 임시 DevTools 스타일로 현재 DOM의 계산된 글자 크기를2배로 늘려 제목PC96px/모바일62px, 본문32px, 선택28px를 검사했다. 모바일의 좁은 선택 행에서 한 글자 개행을 재현하고 em 기반 flex-basis/wrap으로 고쳤다. 360/390px에서 유형·개수가 다시 한 글줄씩 읽히고 가로 넘침이 없었다. Q 원판도1.3em로 함께 커진다. 이 검사는 실제 OS 글자 설정·실물 기기·보조 기술 전체 적합성 인증이 아니다.
- 폰트 URL을 임시 차단하고 캐시를 끈 390px 검사에서 실제 Malgun Gothic fallback을 확인했다. 한국어 제목은 두 줄로 재배치되고 숫자·단위·버튼·긴 직무명이 잘리지 않았다. 검사 후 차단/캐시/폰트 확대/viewport/media/network 지연 설정을 모두 복원했다.
- 긴 질문·답변 가이드·입력과 ‘저장됨’을 실제 모바일에서 확인했고, 메모 저장 후 새로고침에도 입력이 복원됐다. 빈 직무 검색, 비회원의 북마크 출처 오류, 자유↔타이머, 닫힌 설정 제출, 키보드 Space/Enter/Escape·포커스 복귀와 지연 조회 후 포커스를 확인했다.
- 최종 bootJar 빌드 성공. 실행 jar의 static/template114개가 소스와 byte 단위로 일치하고 92개 woff2·원문 라이선스가 포함됐다. 변경 CSS/JS·대표 폰트·라이선스는 HTTP 내용도 대조했다. `/health`200UP, 최종 정상 브라우저 요청35개 중 실패0/400이상0이며 의도적인 폰트 차단 외 JS/경고 로그가 없었다.

캡처는 로컬 검증 폴더의 `beauty-delivered-{360,390,768,1440}.png`, `beauty-type-200-{mobile,desktop}-final.png`, `beauty-font-fallback-390.png`, `beauty-practice-saved-390.png`에 남겼다. 전체 페이지 캡처의 고정 요소 합성은 실제 viewport/DOM 위치와 구별해 확인했다. 공개 배포·실제 PostgreSQL/Docker·실물 기기·스크린리더는 미확인이다.


## 2026-12-10 전체 UI 원본 연결

역할별 실행값과 색/간격/반응형/모션은 docs/ui-system.md의 JSON에서 생성한다. CSS 소스는 src/main/design/typography.css, home.css, app.css, product-ui.css이며 compileDesignSystem이 같은 HTTP 경로의 실행 CSS를 만든다. 자체 호스팅 폰트 파일/공식 라이선스/동적 subset은 그대로다. 다른 페이지 제목은650으로 맞추고 질문 은행24px/모바일20px, 연습 질문28px/모바일23px를 역할별로 구분한다. 이번 확장 검증은 아래와 runtime-verification.md에 별도 기록한다.


전체 MD/CSS 적용 뒤에도 제목·질문·버튼의 실제 platform font가 custom Pretendard Variable임을 확인했다.360/390/768/1440px의 MD 토큰과 computed 값이 일치했다. 폰트 차단390px에서는 Malgun Gothic으로 읽히고 가로 넘침이 없었다. 홈PC/모바일·연습360px·복습360px의 글자200%, 키보드와 reduced-motion을 확인했다. 크기를 줄이는 대신 레이블과 컨트롤을 재배치했다. 검증용 글자 CSS/폰트 차단/viewport는 모두 해제했다. 모든 화면·브라우저·실물 기기의 적합성을 보장하지는 않는다.


## 2026-12-12 awesome-design-md 적용

Linear 원문의 display600/body400을 한글 Pretendard에 적용했다. 현재 제목600/홈56px·모바일32px, 본문16px/1.7이며 질문/연습·숫자·컨트롤의 역할은 보존한다. 원문 전용 Linear 서체나 Latin용 새 폰트를 설치하지 않는다. 현재 실행값은 ui-system.md의 JSON이며 이전 수치 절은 당시 기록이다. 새 실제 검증은 runtime-verification.md에 구분한다.

### 녹음 화면 개편에서 조정한 현재 크기

Pretendard Variable을 홈 제목60px/모바일36px, 연습 질문30px/모바일24px, 본문16px/1.7에 쓴다. 녹음·재생 시간은 tabular numerals로 정렬해 숫자가 바뀌어도 컨트롤이 흔들리지 않는다. 현재 값은 `docs/ui-system.md`의 JSON에서 읽는다.
