# DearDiary

전화번호를 알고 있는 상대에게 서비스 안에서 텍스트 쪽지를 보내는 웹 서비스입니다.

현재 단계는 공개 베타를 위한 실행 기반 구성입니다.

## 문서

- [서비스 아키텍처](docs/architecture.md): 기술 선택, 배포, 인증, 데이터와 운영 기준
- [프로젝트 구조](docs/project-structure.md): 저장소 디렉터리, 모듈 경계, 구현 및 테스트 규칙

## 예정 기술

- Frontend: React, TypeScript, Vite
- Backend: Java 21, Spring Boot, PostgreSQL, Flyway
- Gateway: Cloudflare Worker
- Hosting: Cloudflare, Render, Supabase

## 개발 요구사항

- Java 21
- Node.js 24.22.1 LTS
- Docker Desktop 또는 PostgreSQL 17

현재 PC의 Java·Node 버전이 다르면 `.nvmrc`와 백엔드 Gradle toolchain 설정을 기준으로 맞춥니다.

## 로컬 데이터베이스

`.env.example`을 프로젝트 최상위의 `.env`로 복사하고 `POSTGRES_PASSWORD`와 `DB_PASSWORD`를 같은 로컬 비밀번호로 설정합니다. 기존 DB 볼륨이 있다면 기존 비밀번호를 사용해야 합니다. `.env`는 Git에 포함되지 않습니다.

```bash
docker compose up -d postgres
```

## 실행

데이터베이스를 먼저 시작한 뒤 백엔드와 프론트엔드를 각각 실행합니다.

```bash
docker compose up -d postgres
./backend/gradlew bootRun --args='--spring.profiles.active=local'
npm --prefix frontend install
npm --prefix frontend run dev
```

Windows에서는 백엔드 실행 시 `gradlew.bat`을 사용합니다. 프론트엔드는 `http://localhost:5173`, 백엔드 헬스 체크는 `http://localhost:8080/actuator/health`에서 확인합니다.

백엔드는 프로젝트 최상위 또는 `backend` 폴더에서 실행할 때 최상위 `.env`를 읽습니다. 운영 환경의 비밀값은 배포 서비스의 환경 변수로 설정합니다. DB 볼륨 생성 후 `.env`의 비밀번호만 바꿔도 기존 DB 비밀번호는 바뀌지 않습니다.

gateway를 로컬에서 확인하려면 `gateway/.dev.vars.example`을 `gateway/.dev.vars`로 복사하고 비밀값을 바꾼 뒤 실행합니다.

```bash
npm --prefix gateway install
npm --prefix gateway run dev
```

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

