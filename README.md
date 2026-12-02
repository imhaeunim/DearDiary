# DearDiary

공개 아이디를 아는 상대에게 서비스 안에서 텍스트 쪽지를 보내는 웹 서비스입니다.

현재 회원가입에는 전화번호가 필요하지 않습니다. 가입할 때 공개 아이디는 영문 또는 숫자로 시작하고 영문, 숫자, 점, 밑줄, 하이픈을 사용해 4~30자로 설정하며, 추천된 아이디를 수정해 사용할 수 있습니다. @는 사용할 수 없습니다. 기존 계정은 내 프로필에서 공개 아이디를 설정하거나 변경할 수 있습니다. 이전에 사용하던 숫자·기호가 포함된 공개 아이디와 링크는 계속 작동합니다. 전화번호 인증과 전화번호로 보내기는 추후 도입할 예정입니다.

현재 공개 아이디 기반 가입과 쪽지 전송에는 `PHONE_HMAC_KEY`, `PHONE_ENCRYPTION_KEY`가 필요하지 않습니다. 기존 전화번호 데이터는 보존하며, 관련 키는 전화번호 기능을 다시 도입할 때 필요합니다.

현재 단계는 공개 베타를 위한 실행 기반 구성입니다.

## 문서

- [서비스 아키텍처](docs/architecture.md): 기술 선택, 배포, 인증, 데이터와 운영 기준
- [프로젝트 구조](docs/project-structure.md): 저장소 디렉터리, 모듈 경계, 구현 및 테스트 규칙

## 예정 기술

- Frontend: React, TypeScript, Vite
- Backend: Java 21, Spring Boot, Spring Data JPA, PostgreSQL
- Gateway: Cloudflare Worker
- Hosting: Cloudflare, Render, Supabase

## 개발 요구사항

- Java 21
- Node.js 24.22.1 LTS
- Docker Desktop 또는 PostgreSQL 17

현재 PC의 Java·Node 버전이 다르면 `.nvmrc`와 백엔드 Gradle toolchain 설정을 기준으로 맞춥니다.

## 로컬 데이터베이스

프로젝트 최상위 `.env.example`을 최상위 `.env`로, `backend/.env.example`을 `backend/.env`로 각각 복사합니다. 최상위 파일은 Docker Compose용이고 백엔드 파일은 Spring용입니다. `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_PORT`에 맞게 백엔드의 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`를 설정합니다. 특히 비밀번호는 같아야 합니다. 기존 DB 볼륨이 있다면 기존 비밀번호를 사용해야 합니다. 실제 `.env` 파일은 Git에 포함되지 않습니다.

```bash
docker compose up -d postgres
```

새 개발 DB에는 현재 스키마를 한 번 적용합니다. 다음 명령은 비어 있는 DB에서 실행합니다.

```bash
docker compose exec -T postgres sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < backend/src/main/resources/db/schema.sql
```

PowerShell에서는 다음 명령을 사용합니다.

```powershell
Get-Content -Raw backend/src/main/resources/db/schema.sql | docker compose exec -T postgres sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"'
```

버전별 마이그레이션은 현재 사용하지 않습니다. 개발 중 스키마를 변경하면 `schema.sql`을 현재 구조에 맞게 수정하고 필요할 때 로컬 DB를 초기화한 뒤 다시 적용합니다. 기존 데이터는 자동으로 이전되지 않습니다. 운영 전에는 스키마 변경 이력과 기존 데이터 이전을 관리할 Flyway 등의 마이그레이션 체계를 다시 도입해야 합니다.

## 실행

데이터베이스를 먼저 시작한 뒤 백엔드와 프론트엔드를 각각 실행합니다.

```bash
docker compose up -d postgres
./backend/gradlew bootRun --args='--spring.profiles.active=local'
npm --prefix frontend install
npm --prefix frontend run dev
```

Windows에서는 백엔드 실행 시 `gradlew.bat`을 사용합니다. 프론트엔드는 `http://localhost:5173`, 백엔드 헬스 체크는 `http://localhost:8080/actuator/health`에서 확인합니다.

백엔드는 프로젝트 최상위 또는 `backend` 폴더에서 실행할 때 `backend/.env`를 읽습니다. 프론트엔드에는 현재 필요한 환경변수가 없습니다. 운영 환경의 비밀값은 Render 등의 배포 서비스 환경 변수로 직접 설정하며, 프론트엔드 변수에는 비밀값을 넣지 않습니다. DB 볼륨 생성 후 `.env`의 비밀번호만 바꿔도 기존 DB 비밀번호는 바뀌지 않습니다. `.env`는 Git에서 제외되지만 작업 공간을 읽을 수 있는 도구에 대한 접근을 차단하지는 않습니다.

### 카카오 로그인 설정

1. [카카오 개발자 문서의 로그인 설정](https://developers.kakao.com/docs/ko/kakaologin/prerequisite)에 따라 앱에서 카카오 로그인을 활성화하고, **닉네임** 동의항목을 설정합니다.
2. 카카오 개발자 콘솔에 리다이렉트 URI를 등록합니다. 로컬 Vite 환경에서는 `http://localhost:5173/login/oauth2/code/kakao`, 운영에서는 `https://서비스도메인/login/oauth2/code/kakao`를 등록합니다. 실제 접속 도메인·포트와 일치해야 합니다.
3. `backend/.env` 또는 배포 환경에 `KAKAO_ENABLED=true`, 카카오 앱의 REST API 키를 `KAKAO_CLIENT_ID`로, 등록한 주소를 `KAKAO_REDIRECT_URI`로 설정합니다. 카카오에서 Client Secret을 활성화했다면 `KAKAO_CLIENT_SECRET`도 설정합니다. 비밀값은 저장소나 프론트엔드에 넣지 않습니다.
4. 백엔드를 다시 시작합니다. 설정이 꺼져 있으면 기존 아이디 로그인은 그대로 사용하며 카카오 버튼은 비활성화됩니다.

카카오 첫 로그인 시 별도 계정을 만들고 영문 공개 아이디를 자동으로 부여합니다. 공개 아이디와 닉네임은 로그인 후 내 프로필에서 변경할 수 있습니다. 기존 아이디 계정은 이메일이나 닉네임이 같더라도 자동으로 연결되지 않습니다. 카카오 인증 정보는 로그인 처리에만 사용하고 서비스 세션에 토큰을 보관하지 않습니다.

### 쪽지 이미지와 R2

이미지 첨부는 JPEG/PNG 원본 5 MiB 이하 한 장을 받고, 긴 변이 최대 1,600px이 되도록 크기를 조정해 재저장합니다. 이미지 첨부 쪽지는 한국 시간 기준 하루 5개까지이며 기존 전체 쪽지 제한에도 포함됩니다. 앨범 공개 시 본문과 이미지가 공개되고 발신자 이름은 선택 사항입니다.

새 DB는 `schema.sql`을 사용합니다. 기존 스키마로 생성한 DB에는 백업을 확인한 뒤 `backend/src/main/resources/db/add-image-album.sql`을 한 번 적용합니다. 같은 DB에 두 파일을 모두 적용하면 테이블이 이미 있어 실패합니다. 이 저장소는 현재 자동 마이그레이션을 실행하지 않습니다.

백엔드에서 `R2_ENDPOINT`, `R2_BUCKET`, `R2_PREFIX`, `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY`를 사용합니다. 운영 값은 Render Environment에 직접 입력합니다. 키는 Git, 프론트엔드, 채팅에 넣지 않습니다. R2 버킷은 비공개로 두고 버킷에 한정된 Object Read & Write 자격 증명을 사용합니다. 설정이 없으면 이미지 기능은 사용할 수 없지만 텍스트 쪽지는 사용할 수 있습니다.

이미지가 없는 전송은 기존 JSON API를 사용하고, 이미지가 있으면 쪽지 전송 경로에 `multipart/form-data`로 `image`, `body`, `anonymous`, `senderName`(선택), `recipientPublicId`를 보냅니다. 두 방식 모두 `Idempotency-Key`가 필요합니다. 전송·목록·상세 응답의 `imageUrl`은 이미지가 없으면 null입니다. 받은 쪽지의 `/api/messages/{id}/album`에 `showSenderName`을 PUT하면 공개되고 DELETE하면 공개가 해제됩니다. 공개 목록은 `/api/profiles/{publicId}/album`에서 확인합니다.

현재 구현의 요청 제한은 사용자당 이미지 전송 횟수이며 전체 조회·업로드량에 대한 비용 상한은 아닙니다. 자동 비용 차단이나 R2 알림은 별도입니다. 쪽지를 삭제해도 R2 파일이 즉시 삭제되지는 않으므로 보관량과 잔여 파일 정리 정책을 운영 전에 마련해야 합니다.

### Gateway 실행

gateway를 로컬에서 확인하려면 `gateway/.dev.vars.example`을 `gateway/.dev.vars`로 복사하고 비밀값을 바꾼 뒤 실행합니다.

```bash
npm --prefix gateway install
npm --prefix gateway run dev
```

## 서버 연결과 공유 앨범

사이트에 진입하면 같은 출처의 `GET /api/health`로 서버 준비 상태를 확인합니다. Cloudflare Worker는 이 요청을 백엔드의 `/actuator/health`로 전달하며 로컬 Vite도 같은 경로를 사용합니다. 요청마다 15초 제한을 두고 실패하면 약 5분 동안 재시도합니다. 계속 실패하면 다시 연결할 수 있습니다. 준비가 끝나면 `/api/me`로 로그인 상태를 확인하며, 로그인하지 않은 사용자의 401은 정상입니다. 이 방식은 유휴 서버의 기동 대기를 없애지는 않습니다.

공유 앨범 주소는 `/p/{publicId}`이며 로그인하지 않은 방문자도 열 수 있습니다. Cloudflare Worker의 정적 자산 설정은 SPA fallback을 사용해 공유 주소의 직접 접속과 새로고침을 프론트엔드 라우터로 연결합니다. `/api/*`와 OAuth 경로는 계속 Worker가 먼저 처리합니다.

배포할 때는 프론트엔드 빌드와 Worker 설정·코드를 함께 반영합니다. 배포 후 서버가 유휴 상태가 된 다음 사이트에 접속해 연결되는지, 시크릿 창에서 복사한 공유 앨범 주소를 직접 열고 새로고침할 수 있는지 확인합니다. 첫 요청 실패의 정확한 원인과 공유 링크 문제의 실환경 재현 여부는 아직 확인되지 않았습니다.

Worker의 `BACKEND_ORIGIN`은 Render 백엔드의 원점 주소로 설정합니다. `gateway/wrangler.jsonc`의 `keep_vars`는 Wrangler 배포 시 대시보드에 설정한 일반 변수를 유지합니다. 배포 후에도 올바른 값이 남아 있는지 확인하고 `PROXY_SECRET`은 비밀 설정으로 관리합니다.

## 검사

```bash
npm --prefix frontend run lint
npm --prefix frontend run build
npm --prefix gateway run typecheck
./backend/gradlew test bootJar
```

GitHub Actions도 같은 세 영역을 개별 job으로 검사합니다.

## 다음 단계

1. 핵심 제품 정책을 확정한다.
2. 백엔드와 로컬 PostgreSQL 기반을 생성한다.
3. 개발용 사용자로 쪽지 송수신 흐름을 먼저 구현한다.
4. 프론트엔드와 카카오 로그인을 연결한다.


앨범의 표시 순서는 `/api/messages/{id}/album/order`에 1부터 시작하는 `position`을 PUT하여 바꿉니다. 공개 앨범과 받은·보낸 쪽지 API는 `items`, `nextCursor`를 반환하며 다음 페이지는 `?cursor=`로 조회합니다. 기존 데이터베이스에는 백업 후 `backend/src/main/resources/db/add-album-order.sql`을 한 번 적용해야 합니다.

로그인 사용자의 `GET /api/me/settings`는 로그인 아이디, 닉네임, 공개 아이디, 쪽지 수신 여부를 반환합니다. `PUT /api/me/settings`는 `nickname`과 `acceptsMessages`를 함께 받아 수정하며, 공개 아이디는 기존 `PUT /api/me/public-id`에서 별도로 변경합니다.
