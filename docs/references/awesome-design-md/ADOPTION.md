# awesome-design-md · Question 적용 계약

원본: [VoltAgent/awesome-design-md](https://github.com/VoltAgent/awesome-design-md), 선택 [Linear DESIGN.md](https://github.com/VoltAgent/awesome-design-md/blob/f263c872e7ca1d41581cfee762df0017ce9018cc/design-md/linear.app/DESIGN.md).

2026-12-12에 원문을 읽었다. commit f263c872e7ca1d41581cfee762df0017ce9018cc의 원본을 linear.DESIGN.md에 수정 없이 저장하고 같은 저장소의 MIT LICENSE, 파일 SHA-256을 SOURCE.json에 보관했다. 이 문서는 Linear 공식 디자인 시스템/허가나 최신 화면의 정확한 복제 명세가 아니라 제3자 분석이다.

## 기존 C안과 한 방향으로 적용

| 원문 규칙 | 이 서비스의 실행 결정 | 적용 경로 |
|---|---|---|
| near-black canvas→charcoal surface ladder | bg#0b0d10→deep#101318→surface#14171c→raised#1b1f26 | ui-system.md 전체 표면 토큰 |
| 작은 면적의 단일 강조색 | C안 연녹색#d5ef9a, 선택과 primary 중심 | 기존 accent/selection 의미 유지 |
| display600/body400 | 제목600, 본문400. 홈56px, 모바일32px; 한글 행간1.7 보존 | 폰트 토큰과 home.css |
| custom Linear font, 대체 Inter/Geist | 한글·Latin·숫자를 지원하는 자체 제공 Pretendard Variable/OFL 유지 | fonts.md 및 fonts 자산 |
| 8px controls/12px cards/16px product panels | 조작8/일반패널12/준비패널·dialog16, badge6 | 반경 토큰·컴포넌트 CSS |
| 얇은 구분선과 표면으로 깊이 표현 | decorative#272c34, control#646c7b를 구분하고 불필요한 그림자 축소 | 전체 목록·폼·준비 영역 |
| spacing4/8/12/16/24/32/48 | 기존 간격 체계를 재사용하며 홈 영역48px/패널24px | home.css + MD 토큰 |
| 모바일 탐색·한 열·터치영역 | 현재900/700/1000 콘텐츠 breakpoint와44~48px 조작을 보존 | CSS 생성 + 실제 검증 |

원문처럼 보라색/전용 서체/80px 히어로/96px 섹션 간격/마케팅 스크린샷/가격 카드/고객 로고를 모든 앱 화면에 강제하지 않는다. 상태색·오류·유효성 검사·reduced-motion은 원문 미확인/비어 있는 부분이라 기존 실제 서비스 계약과 접근성을 유지한다. 현재 Linear 운영 화면은 별도로 봤고 원문 토큰과 다르므로 같은 증거로 취급하지 않는다.

## 유지와 검증

루트 design.md의 이번 절→이 적용표→docs/ui-system.md의 실행 JSON→src/main/design→Gradle 생성 CSS→실제 브라우저를 연결한다. 제품에 맞춘 토큰은 실행 MD의 검증된 JSON을 통해 빌드한다. 새 스타일의 결과/캡처/대비/한계는 runtime-verification.md에 덧붙인다. 기존 질문·직무·권한·저장 데이터와 공개 배포 차단 조건은 보존한다.

의도된 타입 예외: Q 로고/브랜드750·700과 홈 타이머500, 직무 선택 창의13px 분야 분류500은 각 역할을 유지한다. 대화상자·빈 결과 제목은 공통600 토큰으로 맞췄다.


## 현재 작업 화면 · 2026-12-12

표면 차이와 행 경계를 홈의 설정·질문 목록과 기록에 적용한다. 제품명·작업 제목·실제 질문과 행동이 읽기 순서를 결정한다. 홈 제목28/24px, 본문16px, PC/모바일 패널20/16px, 조작44~48px는 제품 실행 MD에서 생성한다. 시간은 설정 요약으로 제공하고, 초록은 주 행동·선택/상태에 쓴다. 위 표의 이전 수치와 Q 표식은 당시 화면 기록이다.
