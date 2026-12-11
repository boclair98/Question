# Question 프로젝트 지침

공통 사용자 지침과 현재 요청을 우선한다. 기존 C안, Java17/Spring Boot/Gradle/JPA/Flyway, vanilla JS/CSS, API/인증/저장 계약·사용자 기록을 보존한다.

## 실제 기준 원본

- [design.md](design.md): 제품 방향과 실제 관찰·결정·검증. awesome-design-md 적용은 최신 절과 [원문 적용표](docs/references/awesome-design-md/ADOPTION.md)를 읽는다. 원본 Linear 문서·라이선스·commit/hash는 같은 폴더에 보존한다.
- [fonts.md](fonts.md): Pretendard 파일·역할·라이선스·fallback.
- [docs/ui-system.md](docs/ui-system.md): 색·폰트·간격·반응형·모션의 빌드 토큰 원본. 수정 전 실제 읽는다. compileDesignSystem이 JSON 구간과 src/main/design/*.css 전체를 실행 CSS로 생성한다. 생성 결과를 수동 편집하지 않는다.
- [docs/product-plan.md](docs/product-plan.md), [docs/api-contract.md](docs/api-contract.md): 기능과 서버 상태/권한/완료 의미.

디자인 요청/재수정마다 공통·프로젝트 지침과 UI 스킬/관련 실제 운영 화면을 다시 읽고 본 범위를 기록한다. Stitch/Gemini는 공개·비식별 브리프만 전달하는 검토 보조다. 사람 참여/독립 화면 관찰을 가장하지 않는다. 화면·소스·MD만 만들고 기능 완료라고 하지 않는다.

## 구현/검증

MD 토큰→Gradle 생성 CSS→실제 화면을 함께 검증한다. 폰트/색/간격/모션을 임의의 새 값으로 우회하지 않는다. 같은 여정의 loading/empty/error/saved/conflict/complete와 복구를 지킨다. 버튼은 실제 처리/API로 연결하고 표시는 사실에 맞춘다.

새 UI는360/390/768/1440px·200% 글자·fallback·키보드/포커스·reduced-motion을 변경 범위에 맞게 직접 확인한다. 관련 Java 테스트와 bootJar, 실제 브라우저→API→저장/재조회까지 확인하고 미확인을 구분한다. Gradle과 공유 H2 서버는 책임 에이전트 한 명만 실행해 겹치지 않게 한다.

2026-12-12에 이전 로컬 DB 비밀번호의 폐기와 이전 값의 인증 실패를 확인했다. 공개 전 다시 활성 비밀을 검사하고 발견 시 해당 값의 폐기를 확인할 때까지 공개 작업을 보류한다. 값은 읽어 출력하거나 문서/로그/외부 AI에 보내지 않는다. 기록 재작성/force push는 별도 권한 없이 하지 않는다. 현재 작업은 attached codex/question-practice-room worktree이며 원래 main 작업 폴더와 원래 Codex Design3안은 보존한다.
