# DearDiary 데이터 모델

작성일: 2026-11-03 (Asia/Seoul)

이 문서는 공개 베타의 초기 PostgreSQL 구조와 그 설계 의도를 설명한다. 실제 스키마의 기준은
`backend/src/main/resources/db/migration`의 Flyway migration이다.

## 관계 개요

```mermaid
erDiagram
    USERS ||--o{ OAUTH_ACCOUNTS : authenticates_with
    USERS ||--o{ PHONE_BINDINGS : owns_history
    USERS ||--o{ MESSAGES : sends
    USERS ||--o{ MESSAGES : receives
    USERS ||--o{ BLOCKS : blocks
    USERS ||--o{ BLOCKS : is_blocked
    USERS ||--o{ REPORTS : submits
    USERS ||--o{ REPORTS : handles
    MESSAGES ||--o{ REPORTS : is_reported
    USERS ||--o{ DAILY_SEND_COUNTERS : consumes
```

애플리케이션 데이터, Spring Session 테이블과 Flyway 이력은 모두 `app` 스키마에 둔다.
운영 환경에서는 이 스키마가 Supabase Data API에 노출되지 않도록 설정한다.

## 테이블

| 테이블 | 역할 | 핵심 규칙 |
| --- | --- | --- |
| `app.users` | 내부 회원과 운영자 | 상태는 활성·정지·탈퇴, 수신 여부는 별도 플래그 |
| `app.oauth_accounts` | 카카오 등 로그인 계정 | 제공자 식별자는 전역 유일, 회원당 제공자 하나 |
| `app.phone_bindings` | 검증된 번호 연결 이력 | 활성 번호와 활성 사용자 연결은 각각 하나 |
| `app.messages` | 전송된 쪽지 | 본문 1,000자, 자기 자신 전송 금지, 발신자별 멱등 키 |
| `app.blocks` | 방향성 있는 차단 관계 | 같은 관계는 하나, 자기 자신 차단 금지 |
| `app.reports` | 쪽지 신고와 운영 처리 | 회원당 같은 쪽지를 한 번만 신고 |
| `app.daily_send_counters` | 일일 전송 제한의 원자적 카운터 | 회원·날짜당 한 행 |
| `spring_session*` | 서버 로그인 세션 | 만료 조회 및 사용자별 세션 폐기 지원 |

## 주요 결정

- 모든 도메인 ID는 애플리케이션에서 생성하는 UUID다. DB 왕복 전에도 식별할 수 있고 외부 API에
  순차 ID를 노출하지 않는다.
- 전화번호는 E.164로 정규화한 뒤 검색용 HMAC과 복호화 가능한 AEAD 암호문을 분리해 저장한다.
  활성 연결만 부분 unique index로 제한하므로 번호 변경 이력은 보존할 수 있다.
- 수신자는 전송 순간의 `recipient_id`로 고정된다. 전화번호가 바뀌어도 과거 쪽지가 다른 계정으로
  이동하지 않는다.
- 발신 닉네임은 전송 당시 값을 `sender_display_name`에 스냅샷으로 남긴다. 초기 공개 정책은
  닉네임 공개이며, 익명 정책을 추가해도 과거 표시를 일관되게 유지할 수 있다.
- 쪽지는 수정하지 않는다. 발신자와 수신자의 삭제 시각을 분리해 각 쪽지함에서만 숨기고,
  신고·분쟁 처리와 보관 정책을 위해 원문은 즉시 물리 삭제하지 않는다.
- 일일 한도 증가는 `INSERT ... ON CONFLICT ... DO UPDATE`와 조건부 갱신으로 원자 처리한다.
  성공한 카운터 증가와 쪽지 생성은 같은 트랜잭션에 둔다. 카운터 행은 30일 후 정리할 수 있다.
- `created_at`과 `updated_at`은 DB 기본값을 제공하지만 갱신 시각 변경은 애플리케이션 책임이다.
  숨은 trigger를 두지 않아 상태 전이를 코드와 테스트에서 명확히 드러낸다.

## 조회와 인덱스

받은함과 보낸함은 `(user_id, created_at DESC, id DESC)` 순서의 keyset pagination을 사용한다.
삭제된 항목은 부분 index에서 제외한다. 안 읽은 쪽지, 활성 전화번호, 신고 운영 큐도 실제 조회 조건에
맞춘 index가 있다. `OFFSET` pagination은 목록이 커질수록 느려지고 동시 삽입 시 중복·누락이 생길 수
있어 사용하지 않는다.

## 보관과 삭제

탈퇴 회원은 `users.status = 'DELETED'`로 바꾸고 세션을 폐기하며 활성 전화번호 연결을 해제한다.
프로필 개인정보의 익명화 시점과 신고가 없는 쪽지의 물리 삭제 기간은 운영·법률 정책 확정 후 별도
migration 및 배치 작업으로 추가한다. 현재 구조는 삭제 요청을 즉시 화면에 반영하면서도 양쪽 회원의
삭제 의사를 독립적으로 기록한다.

## 애플리케이션 설정

JPA 엔티티는 `app`을 기본 스키마로 사용한다. 운영에서는 migration 계정과 runtime 계정을 분리하고,
runtime 계정에는 `app` 스키마의 필요한 DML 권한만 준다. 전화번호 HMAC 키와 암호화 키는 서로 다른
비밀값으로 관리하며 로그나 React 환경 변수에 넣지 않는다.

