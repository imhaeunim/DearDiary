# DearDiary 서비스 아키텍처와 개발 기준

작성일: 2026-10-26 (Asia/Seoul)

상태: 개발을 시작하기 위한 구성안. 아직 애플리케이션 생성이나 실제 배포는 하지 않았다.

## 1. 목표와 확정한 방향

전화번호를 알고 있는 상대에게 서비스 내부의 텍스트 쪽지를 보내는 웹 서비스다. 혼자 개발하고 운영하며, 초기에는 무료 플랜 범위에서 공개 베타를 진행한다. 디자인보다 쪽지 송수신 기능을 먼저 완성한다.

대화에서 선택한 기본 기술은 React, Spring Boot, PostgreSQL이다. 배포 서비스는 각각 Cloudflare, Render, Supabase를 사용한다. Supabase는 이 구성에서 데이터베이스 역할만 맡는다. 로그인과 쪽지 처리는 Spring Boot가 담당한다.

## 2. 배포 아키텍처

```mermaid
flowchart TD
    B[사용자 브라우저] --> C[Cloudflare: React 정적 파일과 요청 프록시]
    C -->|API와 로그인 요청 전달| S[Render: Spring Boot 단일 API]
    S -->|JDBC / TLS| D[(Supabase: PostgreSQL)]
    B -->|로그인 화면으로 이동| K[카카오 인증]
    K -->|인가 코드: Cloudflare의 콜백 주소| C
    S -->|코드 교환과 사용자 정보 조회| K
```

| 구성 요소 | 개발 기술 | 배포 위치 | 역할 |
| --- | --- | --- | --- |
| 프론트엔드 | React + TypeScript + Vite | Cloudflare Workers Static Assets | 화면, 입력, API 요청, 로딩·오류 표시 |
| 요청 프록시 | 작은 TypeScript Worker | 같은 Cloudflare 배포 | API와 OAuth 요청을 Render에 전달 |
| 백엔드 | Java + Spring Boot | Render Free Web Service / Docker | 로그인, 권한, 전화번호, 쪽지, 차단, 신고 |
| 데이터베이스 | PostgreSQL | Supabase Free | 회원·쪽지·세션·운영 데이터 저장 |
| 소셜 로그인 | 카카오 OAuth | 카카오 | 카카오 계정 인증과 동의한 사용자 정보 제공 |

리전 기본안은 Render 싱가포르와 Supabase 싱가포르다. API와 DB를 가깝게 배치하기 위한 선택이다. 국내 데이터 저장이 별도 요구사항이 되면 Supabase 서울과 백엔드 리전을 다시 검토한다. 리전 선택만으로 개인정보 처리 요건이 충족되는 것은 아니다.

근거: [Render 리전](https://render.com/docs/regions), [Supabase 리전](https://supabase.com/docs/guides/platform/regions).

### 같은 출처로 API와 로그인을 연결

사용자가 접속하는 주소는 Cloudflare가 제공하는 하나의 무료 HTTPS 주소로 통일한다. 실제 주소는 배포 프로젝트를 생성한 뒤 정한다.

| 공개 경로 | 처리 위치 |
| --- | --- |
| `/`, React 화면, JS, CSS | Cloudflare 정적 파일 |
| `/api/*` | Cloudflare 프록시 → Spring Boot |
| `/oauth2/*` | Cloudflare 프록시 → Spring Security 로그인 시작 |
| `/login/oauth2/*` | Cloudflare 프록시 → Spring Security OAuth 콜백 |

무료 Cloudflare 주소와 Render 주소를 브라우저에서 직접 연결하면 cross-site 쿠키 제한에 영향을 받을 수 있다. 같은 출처 프록시를 사용해 브라우저에는 화면과 API가 같은 주소로 보이게 한다. Cloudflare에는 비즈니스 로직을 두지 않는다.

Worker는 위 경로만 먼저 처리하도록 설정하고 나머지는 정적 파일 또는 SPA 화면으로 전달한다. OAuth 콜백이 React의 `index.html`로 처리되지 않게 한다. `_redirects`만으로 외부 Render 주소를 프록시하는 방식은 사용하지 않는다.

프록시 구현 시에는 고정된 Render upstream, 수동 리다이렉트 전달, 여러 `Set-Cookie` 보존, 인증·쪽지 응답의 캐시 금지를 적용한다. 외부에서 들어온 forwarded 헤더는 덮어쓰고, Spring에는 검증된 공개 호스트와 HTTPS 정보만 전달한다. 공유 비밀 헤더로 프록시 경유를 확인하되 Render 헬스 체크는 별도로 허용한다.

근거: [Cloudflare 정적 파일과 Worker 라우팅](https://developers.cloudflare.com/workers/static-assets/routing/worker-script/), [Pages 외부 프록시 제한](https://developers.cloudflare.com/pages/configuration/redirects/), [브라우저의 서드파티 쿠키](https://developer.mozilla.org/en-US/docs/Web/Privacy/Guides/Third-party_cookies).

## 3. 개발 기술

아래는 구현 기본값이다. 실제 프로젝트 생성 시 안정 버전의 정확한 패치를 선택하고 Gradle Wrapper와 npm lockfile로 고정한다.

| 영역 | 기본 기술 | 사용 목적 |
| --- | --- | --- |
| 프론트 언어 | TypeScript | 화면과 API 데이터의 타입 관리 |
| 화면·빌드 | React + Vite | 정적 웹앱 개발과 빌드 |
| 화면 경로 | React Router | 로그인·받은 쪽지함·보낸 쪽지함 이동 |
| 서버 데이터 상태 | TanStack Query | API 조회, 로딩·실패, 목록 갱신 |
| 스타일 | 기본 CSS | 기능을 검증할 최소 화면 |
| 백엔드 언어 | Java 21 LTS | 서버 로직 |
| 서버 프레임워크 | Spring Boot 4.1.x | 단일 REST API 애플리케이션 |
| 빌드 | Gradle Wrapper | 빌드와 테스트 재현 |
| HTTP API | Spring MVC + Bean Validation | JSON 요청·응답, 입력 검증 |
| 인증·권한 | Spring Security + OAuth2 Client | 카카오 로그인, 회원·운영자 권한 |
| 로그인 유지 | Spring Session JDBC | PostgreSQL에 세션 저장 |
| 데이터 접근 | Spring Data JPA + PostgreSQL JDBC + HikariCP | 트랜잭션과 DB 연결 |
| DB 변경 관리 | 개발용 스키마 스냅샷 | 현재 구조를 수동 생성; 운영 전 버전 관리형 마이그레이션 재도입 필요 |
| 서버 테스트 | JUnit + Spring Test + Testcontainers PostgreSQL | 권한·트랜잭션·실제 DB 동작 검증 |
| 브라우저 검증 | Playwright | 로그인과 쪽지 흐름 검증 |
| 배포 패키지 | Docker | Spring 애플리케이션 실행 환경 고정 |
| 형상 관리·CI | Git + GitHub + GitHub Actions | 변경 이력과 테스트·빌드 확인 |

React Router와 TanStack Query는 화면 구현 단계에 추가한다. DB는 Supabase 프로젝트의 실제 PostgreSQL 메이저 버전을 확인한 뒤 로컬·테스트 환경도 맞춘다. 초기에는 별도의 Redis, 메시지 큐, WebSocket 서버를 두지 않는다.

Java 21은 현재 Spring Boot 4.1의 지원 범위에 포함된다. [Spring Boot 요구사항](https://docs.spring.io/spring-boot/system-requirements.html). React·TypeScript는 Vite의 공식 템플릿을 기준으로 시작한다. [Vite 가이드](https://vite.dev/guide/).

## 4. 인증과 DB 연결

### 로그인

1. React에서 같은 주소의 `/oauth2/authorization/kakao`로 이동한다.
2. Spring Security가 카카오 인증 화면으로 보낸다.
3. 카카오는 공개 Cloudflare 주소의 `/login/oauth2/code/kakao`로 인가 코드를 보낸다.
4. 프록시가 콜백을 Spring Boot로 전달한다.
5. Spring이 코드를 교환하고 카카오 사용자 식별자로 내부 계정을 찾거나 생성한다.
6. 세션을 DB에 저장하고 React 화면으로 돌아온다.

세션 쿠키는 `HttpOnly`, `Secure`, `SameSite=Lax`, `Path=/`, host-only를 기본값으로 한다. Spring 세션을 DB에 저장해 Render 재시작 시 메모리 세션 소실을 피한다. 세션 만료나 계정 정지·탈퇴 시에는 인증을 종료한다. 브라우저 localStorage에 로그인 토큰을 저장하는 방식은 도입하지 않는다.

쿠키 인증이므로 CSRF 보호를 유지한다. React는 `/api/csrf`에서 토큰을 받아 변경 요청의 헤더에 보내며, 로그인·로그아웃 후에는 다시 가져온다. API 인증 실패는 JSON 오류로 전달하고, 로그인 화면 이동은 React가 처리한다.

근거: [Spring Session JDBC](https://docs.spring.io/spring-session/reference/guides/boot-jdbc.html), [Spring Security CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html).

### 데이터베이스

Spring Boot에서 Supabase PostgreSQL로 JDBC 연결한다. IPv4 환경에서는 무료 shared session pooler의 `5432` 포트를 기본안으로 사용하고, 연결 주소·사용자명은 Supabase Connect 화면에서 복사한다. TLS를 사용하고 애플리케이션 연결 풀은 작은 값부터 측정한다.

브라우저는 Supabase DB에 직접 접근하지 않는다. 애플리케이션 테이블은 Data API 비노출 스키마에 두는 방향으로 구성하며, 런타임 DB 계정과 마이그레이션 계정의 권한을 분리한다. 이 구성에서는 Supabase Auth와 Edge Functions를 사용하지 않는다.

근거: [Supabase의 Spring Boot 연결 가이드](https://supabase.com/docs/guides/getting-started/quickstarts/spring-boot), [연결 방식과 IPv4 지원](https://supabase.com/docs/guides/database/connecting-to-postgres).

## 5. 백엔드 코드 구조와 데이터

기능별 패키지를 갖는 모놀리스로 개발한다. 배포하는 Spring 애플리케이션은 하나다.

```text
auth/          카카오 계정 연결, 세션, 로그인·로그아웃
account/       회원, 닉네임, 수신 설정, 탈퇴
phone/         전화번호 연결, 정규화, 암호화, 검색
message/       쪽지 작성, 받은함·보낸함, 읽음
block/         차단과 전송 제한
report/        신고 접수와 운영자 처리
common/        보안 설정, 예외 응답, 시간 등
```

기능 안에서는 controller, application/service, domain, repository를 필요에 따라 구분한다. API 요청·응답 DTO와 JPA 엔티티를 분리한다.

| 주요 데이터 | 목적 |
| --- | --- |
| `users` | 내부 사용자 ID, 닉네임, 상태, 수신 설정 |
| `oauth_accounts` | 제공자 + 제공자 사용자 ID와 내부 사용자 연결 |
| `phone_bindings` | 현재 전화번호 연결, 검색용 HMAC, 암호화 값, 확인 출처·시각 |
| `messages` | 발신자·수신자 ID, 본문, 생성·읽음·삭제 상태 |
| `blocks` | 차단한 사용자와 차단된 사용자 |
| `reports` | 신고 대상, 사유, 처리 상태 |
| Spring Session 테이블 | 세션, 만료 시각과 속성 |

조회 목록은 페이지네이션하고 수신자/발신자 + 생성 순서에 맞는 인덱스를 둔다. 전송은 서버에서 계정 상태, 수신 설정, 차단, 전송 한도를 확인하고 하나의 트랜잭션으로 처리한다. 동시에 요청해도 한도를 넘지 않도록 DB 잠금 또는 원자적 카운터를 사용한다. 전송 재시도 시 중복 쪽지가 생기지 않도록 발신자별 요청 키를 둔다.

전화번호는 정규화 후 서버 비밀키 기반 HMAC으로 검색한다. 원문이 필요한 경우 AES-GCM으로 별도 암호화하고 두 용도의 키를 분리한다. 번호나 쪽지 본문을 애플리케이션 로그에 기록하지 않는다.

수신자는 전송 시점의 내부 `user_id`로 고정한다. 전화번호가 변경·재할당되거나 다른 소셜 계정의 번호가 같아도 과거 쪽지함을 넘기거나 계정을 자동 합치지 않는다.

## 6. MVP 기능과 미정 사항

### MVP 제안

- 카카오 로그인, 닉네임, 전화번호 연결과 수신 설정.
- 가입하고 수신에 동의한 사용자에게 텍스트 쪽지 전송.
- 받은 쪽지함·보낸 쪽지함·읽음 처리.
- 차단·신고·전송 횟수 제한.
- 계정 탈퇴와 운영자 신고 처리 화면.
- 전송은 API 내부에서 번호를 매칭하고 공개 가입자 검색은 제공하지 않는 방향.

네이버 로그인, 파일 첨부, 실시간 채팅, SMS 초대, 푸시 알림은 후속 기능으로 둔다. 앱 안에서 쪽지를 전달하는 MVP이며, 상대방에게 SMS나 카카오톡 알림이 자동 전송되는 구성은 아니다.

### 아직 확정하지 않은 제품 정책

- 수신자에게 발신자를 공개할지 익명으로 표시할지.
- 쪽지 글자 수, 하루 전송 한도와 보관 기간.
- 번호 변경·충돌·소유권 재확인 절차.
- 카카오에서 번호를 받지 못하는 사용자의 이용 범위.

카카오 로그인 도입만으로 전화번호를 항상 받을 수 있다고 가정하지 않는다. 추가 동의항목 권한을 먼저 검증한다. 사용자가 입력한 번호를 확인 없이 인증된 수신 주소로 등록하지 않는다. 번호를 확보할 수 없으면 비용 없는 링크 초대 등의 대안을 별도 제품 결정으로 검토한다.

근거: [카카오 개인정보 동의항목 설정](https://developers.kakao.com/docs/ko/kakaologin/prerequisite), [전화번호가 없는 계정에 대한 FAQ](https://developers.kakao.com/docs/ko/kakaologin/faq).

## 7. 개발 환경과 배포 흐름

저장소는 하나로 관리하고, 향후 코드를 만들 때 아래 구조를 사용한다. 현재 생성된 것은 이 문서뿐이다.

```text
deardiary/
├─ frontend/                React + Vite
├─ backend/                 Spring Boot, Dockerfile, JPA
├─ gateway/                 Cloudflare 요청 프록시와 배포 설정
├─ docs/
│  └─ architecture.md
├─ .github/workflows/       테스트·빌드 자동화
└─ compose.yaml             로컬 PostgreSQL
```

로컬에서는 Vite가 API·OAuth 경로를 Spring으로 프록시해 배포 환경과 같은 주소 구조를 사용한다. 개발용 로그인은 로컬 프로필에서만 제공하고 공개 배포에서는 활성화되지 않게 한다. 테스트용 DB와 운영 DB를 분리한다.

배포 전 CI에서 서버 테스트와 빌드, 프론트 타입 검사와 빌드를 실행한다. 통과한 코드로 React 빌드 파일과 gateway를 Cloudflare에, Spring Docker 이미지를 Render에 배포한다. 초기에는 수동으로 배포를 시작하고 흐름이 검증되면 CI 성공 후 배포하도록 연결한다. 운영 배포 전에 버전 관리형 마이그레이션과 기존 데이터 이전 절차를 마련해야 한다.

DB 비밀번호, 카카오 client secret, 암호화/HMAC 키는 Render의 비밀 설정에 둔다. gateway의 upstream 주소와 프록시 공유 비밀은 Cloudflare에 둔다. 비밀값을 Git이나 React의 `VITE_*` 환경 변수에 넣지 않는다.

공개 전에는 서드파티 쿠키 차단 상태에서 로그인·전송·로그아웃, Render 재시작 후 세션 유지, 다른 회원의 쪽지 접근 차단, 차단 후 전송 거절, 동시 요청의 전송 한도, 중복 전송 방지를 확인한다.

## 8. 무료 운영 범위와 한계

| 서비스 | 초기 선택 | 주요 한계 |
| --- | --- | --- |
| Cloudflare | Workers Free + Static Assets | 정적 파일 요청은 무료·무제한, Worker는 하루 10만 요청 및 요청당 CPU 10ms |
| Render | Free Web Service 1개 | 15분 유휴 후 정지, 재기동 약 1분, 월 750시간 |
| Supabase | Free PostgreSQL 1개 | DB 500MB, 1주 비활성 시 일시 정지, 무료 자동 백업 없음 |
| 도메인 | Cloudflare 제공 무료 주소 | 사용자 지정 도메인은 필요할 때 별도 구매 |
| SMS | 초기 미사용 | 번호 인증·문자 알림을 추가하면 비용을 다시 산정 |

이는 각 무료 한도 안에서 비용 없이 베타를 진행하는 구성이다. 무료 정책 변경이나 한도 초과에도 무중단 운영을 보장하는 구성은 아니다. Render는 결제 수단을 등록한 경우 대역폭·빌드 사용량에 추가 비용이 발생할 수 있으므로 무료 플랜만 선택하고 결제 설정을 확인한다. 결제 수단이 없는 경우 해당 한도 초과 시 서비스를 제한한다.

Render의 로컬 파일은 영구 저장소로 사용하지 않는다. 쪽지와 세션은 PostgreSQL에 저장한다. 무료 DB에 자동 백업이 없으므로 공개 전에 별도 백업과 복구를 검증하고, 백업 파일도 개인정보와 같은 수준으로 보관·삭제한다.

프론트 화면은 즉시 열리지만 API가 깨어날 때까지 대기할 수 있다. 안내 화면을 제공하고 전송 요청을 무조건 자동 재시도하지 않는다. 외부 주기 호출로 휴면을 우회하는 운영 방식은 채택하지 않는다.

근거: [Cloudflare Workers 요금](https://developers.cloudflare.com/workers/platform/pricing/), [Render 무료 정책](https://render.com/docs/free), [Supabase 요금](https://supabase.com/pricing).

## 9. 첫 개발 순서

1. 카카오 전화번호 동의항목 권한과 제공 가능성을 확인한다.
2. Spring Boot 프로젝트, 로컬 PostgreSQL, 공통 오류 응답을 만든다.
3. 로컬 테스트 사용자 두 명으로 쪽지 전송·조회·읽음·차단을 구현한다.
4. 전화번호 연결·수신 설정·전송 제한·신고를 구현하고 권한 테스트를 추가한다.
5. 카카오 OAuth, JDBC 세션, 최소 React 화면과 gateway를 연결한다.
6. 무료 환경에 테스트 배포하고 콜드스타트·로그인·세션·DB 연결을 확인한다.
7. 백업·복구와 운영자 신고 처리를 확인한 뒤 초대형 베타를 연다.

전환 기준은 회원 수 자체보다 응답 시간, 메모리 사용, DB 용량, 운영에 필요한 가용성이다. 무료 환경이 실제 사용을 방해할 때 예산을 다시 정하고 유료 Render 또는 Cloud Run 등을 검토한다. Spring을 Docker로 패키징하고 DB 설정을 외부화해 배포처 변경을 준비한다.
