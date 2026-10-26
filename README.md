# DearDiary

전화번호를 알고 있는 상대에게 서비스 안에서 텍스트 쪽지를 보내는 웹 서비스입니다.

현재 단계는 공개 베타를 위한 설계이며, 애플리케이션 코드는 아직 생성하지 않았습니다.

## 문서

- [서비스 아키텍처](docs/architecture.md): 기술 선택, 배포, 인증, 데이터와 운영 기준
- [프로젝트 구조](docs/project-structure.md): 저장소 디렉터리, 모듈 경계, 구현 및 테스트 규칙

## 예정 기술

- Frontend: React, TypeScript, Vite
- Backend: Java 21, Spring Boot, PostgreSQL, Flyway
- Gateway: Cloudflare Worker
- Hosting: Cloudflare, Render, Supabase

## 다음 단계

1. 핵심 제품 정책을 확정한다.
2. 백엔드와 로컬 PostgreSQL 기반을 생성한다.
3. 개발용 사용자로 쪽지 송수신 흐름을 먼저 구현한다.
4. 프론트엔드와 카카오 로그인을 연결한다.

