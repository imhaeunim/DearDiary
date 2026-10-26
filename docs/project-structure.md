# DearDiary 프로젝트 구조

작성일: 2026-10-27 (Asia/Seoul)

상태: 첫 구현을 위한 저장소 및 코드 구조 기준

관련 문서: [서비스 아키텍처](architecture.md)

## 1. 구조 설계 원칙

- 한 저장소에서 프론트엔드, 백엔드, gateway와 문서를 관리한다.
- 백엔드는 하나의 Spring Boot 애플리케이션으로 배포하는 기능 중심 모놀리스다.
- 기능 간 호출은 HTTP가 아니라 애플리케이션 내부의 명시적인 서비스 경계를 사용한다.
- API DTO, 도메인 규칙, JPA 엔티티를 한 객체에 섞지 않는다.
- 처음부터 모든 추상화를 만들지 않고 실제 두 번째 구현이 생길 때 공통화를 검토한다.
- 개인정보와 인증 정보가 로그, Git, 브라우저 저장소에 남지 않게 한다.

## 2. 저장소 구조

```text
deardiary/
├─ frontend/
│  ├─ src/
│  │  ├─ app/                    앱 초기화, 라우터, 전역 provider
│  │  ├─ features/               account, auth, inbox, outbox, compose 등
│  │  ├─ shared/                 API client, 공통 UI, 타입, 유틸리티
│  │  ├─ main.tsx
│  │  └─ styles.css
│  ├─ e2e/                       Playwright 사용자 흐름
│  ├─ index.html
│  ├─ package.json
│  └─ vite.config.ts
├─ backend/
│  ├─ src/main/java/.../deardiary/
│  │  ├─ auth/
│  │  ├─ account/
│  │  ├─ phone/
│  │  ├─ message/
│  │  ├─ block/
│  │  ├─ report/
│  │  └─ common/
│  ├─ src/main/resources/
│  │  ├─ db/migration/           변경하지 않는 Flyway migration
│  │  ├─ application.yml         공통 안전 기본값
│  │  └─ application-local.yml   로컬 전용 설정, 비밀값 제외
│  ├─ src/test/                  단위·통합 테스트
│  ├─ build.gradle.kts
│  ├─ settings.gradle.kts
│  └─ Dockerfile
├─ gateway/
│  ├─ src/index.ts               허용 경로 프록시
│  ├─ test/
│  ├─ package.json
│  └─ wrangler.jsonc
├─ docs/
│  ├─ architecture.md
│  ├─ project-structure.md
│  ├─ api.md                     API 구현과 함께 작성
│  ├─ data-model.md              첫 migration과 함께 작성
│  └─ decisions/                 중요한 선택의 짧은 ADR
├─ .github/workflows/
│  └─ ci.yml
├─ .env.example                  이름과 설명만, 실제 비밀값 금지
├─ .gitignore
├─ compose.yaml                  로컬 PostgreSQL
└─ README.md
```

`frontend`, `backend`, `gateway`는 각각 독립적으로 빌드할 수 있게 한다. 루트에는 세 프로젝트를 실행하거나 검사하는 데 필요한 최소 명령만 둔다.

## 3. 백엔드 기능 경계

각 기능은 필요한 계층만 가진다. 빈 계층이나 인터페이스를 형식적으로 만들지 않는다.

```text
message/
├─ api/                  HTTP controller, 요청·응답 DTO
├─ application/          유스케이스와 트랜잭션 경계
├─ domain/               엔티티와 핵심 규칙
└─ infrastructure/       JPA repository와 외부 구현
```

### 기능별 책임

| 기능 | 소유 책임 | 다른 기능에 공개하는 경계 |
| --- | --- | --- |
| `auth` | 카카오 계정 연결, 로그인 성공·실패, 현재 인증 | 현재 사용자 식별 |
| `account` | 회원 상태, 닉네임, 수신 설정, 탈퇴 | 활성 여부와 수신 가능 여부 |
| `phone` | 번호 정규화, HMAC 검색, 암호화 저장, 소유 확인 | 번호로 현재 수신자 조회 |
| `message` | 전송, 받은함·보낸함, 읽음, 멱등성 | 쪽지 유스케이스 |
| `block` | 사용자 간 차단 관계 | 전송 허용 여부 |
| `report` | 신고 접수, 운영 상태 변경 | 신고 유스케이스 |
| `common` | 보안 설정, 오류 형식, 시각, ID 등 기술 공통부 | 기능에 종속되지 않은 기반 |

기능의 테이블과 repository를 다른 기능이 직접 조작하지 않는다. 예를 들어 `message`는 `block` 테이블을 조회하지 않고 `block`이 제공하는 전송 허용 확인 경계를 호출한다.

### 패키지 의존 방향

```text
api -> application -> domain
                    -> infrastructure
```

- controller에는 권한 확인의 진입점과 요청 변환만 둔다.
- application 서비스가 트랜잭션과 여러 기능의 협력을 조정한다.
- 도메인은 HTTP, 세션, JPA repository 구현을 알지 않는다.
- infrastructure는 DB와 OAuth 같은 외부 시스템 세부사항을 담당한다.

## 4. 프론트엔드 기능 구조

페이지 종류보다 사용자 기능을 중심으로 묶는다.

```text
src/features/
├─ auth/                 로그인 시작, 현재 사용자, 로그아웃
├─ account/              프로필, 수신 설정, 탈퇴
├─ compose/              번호 입력, 작성, 전송 결과
├─ inbox/                받은 목록, 상세, 읽음 처리
├─ outbox/               보낸 목록과 상세
├─ safety/               차단과 신고
└─ admin/                운영자 신고 처리
```

공통 API client는 다음 책임만 가진다.

- 같은 출처의 `/api`만 호출한다.
- 쿠키 인증을 사용하고 CSRF 토큰을 변경 요청에 포함한다.
- 공통 오류 응답을 화면에서 다룰 수 있는 타입으로 변환한다.
- 쪽지 전송은 자동 재시도하지 않는다.

TanStack Query의 query key와 API 함수는 해당 feature 안에 둔다. 서버 응답 타입을 화면 상태 타입과 무조건 공유하지 않는다.

## 5. 첫 API 묶음

상세 계약은 구현 시 `docs/api.md`에 기록한다. 초기 경로는 다음 범위로 제한한다.

| 영역 | 경로 예시 | 목적 |
| --- | --- | --- |
| 인증 | `GET /api/me`, `POST /api/logout`, `GET /api/csrf` | 세션과 CSRF 상태 |
| 계정 | `PATCH /api/me`, `DELETE /api/me` | 프로필과 탈퇴 |
| 전화번호 | `PUT /api/me/phone`, `DELETE /api/me/phone` | 번호 연결과 해제 |
| 쪽지 | `POST /api/messages`, `GET /api/messages/inbox` | 전송과 받은함 |
| 쪽지 | `GET /api/messages/outbox`, `GET /api/messages/{id}` | 보낸함과 상세 |
| 읽음 | `PUT /api/messages/{id}/read` | 멱등적인 읽음 처리 |
| 차단 | `POST /api/blocks`, `DELETE /api/blocks/{userId}` | 차단과 해제 |
| 신고 | `POST /api/reports` | 쪽지 신고 |
| 운영 | `GET /api/admin/reports`, `PATCH /api/admin/reports/{id}` | 신고 처리 |

오류 응답은 최소 `code`, `message`, `fieldErrors`, `traceId`를 가진다. `message`는 사용자에게 그대로 노출할 문구로 가정하지 않는다.

## 6. 환경과 비밀값

| 환경 | 용도 | 데이터 |
| --- | --- | --- |
| `local` | 개발자 PC | Docker PostgreSQL, 개발용 로그인 |
| `test` | 자동 테스트 | Testcontainers PostgreSQL |
| `production` | 공개 베타 | Render + Supabase + 카카오 OAuth |

설정값은 환경 변수로 주입하되, 애플리케이션 시작 시 필수값 누락을 검증한다. 저장소의 `.env.example`에는 변수 이름과 설명만 둔다. DB 비밀번호, OAuth secret, 전화번호 HMAC 키, 암호화 키, gateway 공유 비밀은 커밋하지 않는다.

개발용 로그인은 `local` 프로필과 명시적인 설정이 모두 있을 때만 활성화한다. production에서는 해당 빈을 생성하지 않는 테스트를 둔다.

## 7. 테스트 구조

- 도메인 단위 테스트: 전송 가능 여부, 상태 전이, 글자 수 같은 순수 규칙
- 백엔드 통합 테스트: PostgreSQL을 사용한 권한, 인덱스, 잠금, 멱등성, migration
- MVC 보안 테스트: 미인증, 타 사용자 데이터 접근, CSRF 누락, 운영자 권한
- 프론트 컴포넌트 테스트: 로딩, 빈 목록, 오류, 입력 검증
- Playwright: 로그인 → 전송 → 수신 → 읽음 → 차단의 핵심 흐름
- gateway 테스트: 허용 경로, 헤더 덮어쓰기, 쿠키와 리다이렉트 보존, 캐시 금지

CI의 최소 통과 조건은 백엔드 테스트·빌드, 프론트 타입 검사·테스트·빌드, gateway 테스트·빌드다.

## 8. 구현 단위

### 1단계: 실행 기반

- `.gitignore`, `.editorconfig`, 로컬 PostgreSQL compose 구성
- Spring Boot 프로젝트와 `/actuator/health`
- Flyway 초기 migration과 Testcontainers
- 공통 오류 응답과 CI

### 2단계: 인증 없이 핵심 도메인 검증

- 개발용 사용자 두 명 생성
- 받은함·보낸함·상세·읽음
- 번호 HMAC 매칭, 수신 설정, 차단
- 전송 한도와 idempotency key

### 3단계: 최소 화면

- React 앱 shell과 라우팅
- 작성, 받은함, 보낸함, 계정 화면
- 로딩·빈 상태·오류 처리

### 4단계: 실제 인증과 안전 기능

- 카카오 OAuth와 JDBC 세션
- CSRF, 로그아웃, 탈퇴
- 신고와 최소 운영자 화면

### 5단계: 배포 검증

- Cloudflare gateway와 정적 자산
- Render Docker 배포와 Supabase 연결
- 세션, 콜드스타트, 백업·복구, 보안 시나리오 검증

각 단계는 실행 가능한 상태로 끝내며, 다음 단계의 빈 디렉터리를 미리 대량 생성하지 않는다.

## 9. 구현 전 확정할 제품 정책

다음 항목은 DB 제약과 API에 영향을 주므로 2단계 시작 전 기본값을 정한다.

1. 발신자 표시: 실명/닉네임 공개, 익명, 수신자 선택 가능 중 하나
2. 쪽지 본문 최대 길이와 수정 가능 여부
3. 사용자별 일일 전송 한도와 동일 수신자 한도
4. 발신자·수신자 삭제가 양쪽 화면에 미치는 영향과 보관 기간
5. 전화번호 소유권 확인 방법과 재확인 주기
6. 카카오에서 번호를 제공받지 못한 사용자의 이용 범위

결정은 `docs/decisions/`에 남기고 migration과 API 구현 전에 반영한다.
