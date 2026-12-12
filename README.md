# nirvana-member-service

## 서비스 개요

- 목적: 회원 도메인 기능을 담당한다.
- 담당자 / 백업 리뷰어: 미정 — 팀 확인 후 기입
- 소유 데이터와 운영 책임: 세부 데이터 소유 범위와 운영 책임은 팀 확인 후 기입
- API 문서: [Swagger UI](http://localhost:8082/swagger-ui/index.html)
- 기본 포트 / 헬스체크: `8082` (임시) / `GET /actuator/health`

Auth 회원가입 요청에 필요한 일반 회원 프로필 등록을 제공합니다.
포트는 임시값이며 담당자·백업 리뷰어·세부 데이터 소유 범위는 미정입니다.
로컬 실행에는 JDK 21과 초기화된 MySQL 스키마 `nirvana_member`가 필요합니다.
헬스 체크: http://localhost:8082/actuator/health
Config Repo 연결 시 서비스 설정 파일 이름: `member-service.yml` (파일 생성·연동은 별도 작업)

## 서비스 레포 생성 후

[서비스 초기 설정 가이드](docs/INITIAL_SETUP.md)에 따라 다음 항목을 변경합니다.

- Gradle 프로젝트 이름
- Java 패키지
- 시작 클래스 이름
- 애플리케이션 이름
- 실행 포트
- README의 서비스 정보

애플리케이션 이름은 Config Repo의 서비스별 설정 파일 이름과 일치시킵니다.
예시값을 그대로 적용하지 말고 담당 서비스의 이름과 포트를 확인하세요.

## 로컬 실행

- 사전 요구사항은 JDK 21입니다.
- macOS와 Linux: `./gradlew bootRun`
- Windows PowerShell: `.\gradlew.bat bootRun`
- Windows Git Bash: `./gradlew bootRun`
- 기본 local 프로필은 Config Server 없이 시작하며 Swagger UI를 활성화합니다.
- 다른 프로필에서는 API 문서와 Swagger UI가 기본으로 비활성화됩니다.

### 공통 내부 인증 패키지 빌드 설정

- 로컬 Gradle 빌드에는 공통 필터 저장소에 접근할 수 있는 GitHub 사용자명과 read:packages 권한의 classic PAT를 NIRVANA_PACKAGES_USER와 NIRVANA_PACKAGES_TOKEN 환경변수로 설정합니다.
- GitHub Actions에는 같은 이름으로 저장소 변수와 Secret을 설정합니다. Dev·AWS 이미지 빌드는 BuildKit secret으로 Gradle에 전달합니다.
- Member 컨테이너를 실행할 때는 Gateway와 같은 INTERNAL_TOKEN_SECRET을 전달합니다.

### Config Server 사용

- `SPRING_PROFILES_ACTIVE=config-server`로 설정합니다.
- 로컬 Swagger UI도 함께 사용하려면 `local,config-server`로 설정합니다.
- `CONFIG_SERVER_URL` 기본값은 `http://localhost:8888`입니다.

## 내 프로필 조회 API

`GET /api/v1/profiles/me`는 Gateway가 전달한 `X-User-Id`의 회원 UUID로 활성 프로필을 조회합니다. 조회할 프로필이 없으면 `404 PROFILE_NOT_FOUND`를 반환합니다.

## 내 프로필 수정 API

`PUT /api/v1/profiles/me`는 본문의 `name`, `nickname`, 선택 항목 `countryCode`로 내 활성 프로필을 수정하고, 응답은 내 프로필 조회와 같은 형식입니다. 이름과 닉네임은 앞뒤 공백을 지우고 저장합니다.

- 이름은 국가별 규칙(AUTH-96)으로 검증합니다. 대한민국은 한글 음절만, 그 외 국가는 문자·결합 부호·내부 공백·기호(- ' ’ .)만 허용하고 한글은 금지합니다. 국가를 고르지 않으면 한글 금지만 빼고 같은 규칙입니다. 어기면 `400 VALIDATION_FAILED`입니다. Auth 가입 검증과 같은 규칙이며 공통 모듈이 생기면 옮깁니다.
- 다른 회원이 쓰는 닉네임이면 `409 NICKNAME_TAKEN`입니다. 동시에 같은 닉네임을 저장해 고유 제약에 걸려도 같은 오류입니다. 활성 프로필이 없으면 `404 PROFILE_NOT_FOUND`입니다.
- 닉네임이 바뀐 경우에만 같은 트랜잭션에서 `outboxEvents`에 `UserProfileUpdated`를 기록하고 `OutboxRelay`가 사용자 UUID 키로 발행합니다(MEM-39). 메시지는 공통 봉투([Kafka 이벤트 형식](#kafka-이벤트-형식))이고 `payload`는 `userUuid`, `nickname`, `sourceVersion`이며 이름 등 다른 개인정보는 넣지 않습니다. `sourceVersion`은 변경 시각(UTC epoch 마이크로초)으로, 받는 쪽은 저장된 값보다 낮으면 무시합니다.
- 토픽은 `MEMBER_PROFILE_UPDATED_TOPIC`으로 설정하며 기본값은 `nirvana.member.user-profile-updated`입니다.

Gateway를 거치는 회원·운영자 API는 공통 내부 인증 필터로 요청자 신원을 확인합니다. Gateway와 같은 `INTERNAL_TOKEN_SECRET`을 설정해야 하며 32자 미만이거나 비어 있으면 기동하지 않습니다. 신원 헤더가 없으면 로그인 필요 API에서 `401 AUTHENTICATION_REQUIRED`, 시크릿이 다르거나 신원 헤더가 잘못되면 `401 INVALID_INTERNAL_TOKEN`, 계정 유형에 권한이 없으면 `403 FORBIDDEN`입니다.

## DB 접속

MySQL 접속은 `DB_HOST`, `DB_PORT`, `DB_USERNAME`, `DB_PASSWORD`로 설정합니다. 기본 주소는 `127.0.0.1:13306`입니다.

DB 접속 시간대는 UTC로 고정합니다(팀 컨벤션 04·08). 접속 속성 `connectionTimeZone=UTC`, `forceConnectionTimeZoneToSession=true`로 세션 시간대를 UTC로 맞춰 `DEFAULT CURRENT_TIMESTAMP`도 UTC가 되게 하고, `preserveInstants=false`로 애플리케이션이 UTC로 넣은 `DATETIME`이 JVM 시간대(예: KST) 기준으로 다시 바뀌지 않게 합니다. 이 속성은 URL이 아니라 `application.yml`의 접속 속성으로 넣으므로 aws 프로필의 `DB_URL`(`member.env`)은 바꾸지 않아도 됩니다. `DB_URL`에 시간대 옵션을 따로 넣지 않습니다.

## 가입 프로필 생성 이벤트

Member는 Auth의 `ProfileCreationRequested` 이벤트를 받아 이름, 선택 국가 코드, 자동 생성한 기본 닉네임을 저장합니다. 일반 회원 프로필은 이 이벤트로만 만들어지며, 예전 내부 생성 API(`POST /internal/profiles/{userUuid}`)는 삭제했습니다. 동일 사용자 UUID의 프로필이 이미 있으면 기존 프로필을 유지합니다.

- Kafka 접속은 `KAFKA_BOOTSTRAP_SERVERS`로 지정합니다. 기본값은 `localhost:9092`입니다.
- 토픽은 `AUTH_PROFILE_CREATION_REQUESTED_TOPIC`(기본값 `nirvana.auth.profile-creation-requested`)입니다. Auth가 봉투·새 토픽으로 바꾸는 동안에는 옛 토픽 `AUTH_USER_TOPIC`(기본값 `nirvana.auth.user`)도 함께 구독하고, `payload` 객체가 없는 옛 평면 형식도 읽습니다. 옛 토픽 lag이 0이 되면 둘 다 지웁니다.
- 컨슈머 그룹은 `MEMBER_PROFILE_EVENT_GROUP_ID`로 설정합니다. 기본값은 `member-profile-creation`입니다.
- 레코드 키는 `payload.userUuid`와 같아야 합니다. 실패 처리는 [소비 실패 처리](#소비-실패-처리)를 따릅니다.
- 처리 기록(`processedEvents`), 프로필, 완료 이벤트(`outboxEvents`의 `ProfileCreated`)를 한 트랜잭션에서 저장합니다. 닉네임이 겹치면 전체를 롤백하고 최대 5회 다시 시도합니다.
- 같은 요청이 다시 오면 프로필은 그대로 두고, 대기 중인 `ProfileCreated`가 없을 때만 완료 이벤트를 새로 등록합니다.
- `OutboxRelay`가 대기 중인 이벤트를 사용자 UUID 키로 발행합니다. 메시지는 공통 봉투이고 `eventId`는 outbox 행과 같습니다(Auth 멱등 키). `payload`는 `userUuid`와 원래 요청의 `requestEventId`입니다. 완료 토픽은 `MEMBER_PROFILE_COMPLETED_TOPIC`으로 설정하며 기본값은 `nirvana.member.profile-created`입니다.
- 발행에 실패하면 2^n초(최대 300초) 간격으로 다시 시도하며 WARN 로그를 남깁니다. 10번째 실패에서 `FAILED`로 바꾸고 ERROR 로그를 남깁니다. Spring Kafka 기본 전송 실패 로그(`LoggingProducerListener`)는 쓰지 않습니다. 발행 주기는 `MEMBER_OUTBOX_PUBLISH_INTERVAL_MS`(기본 1000), 발행기 사용 여부는 `MEMBER_OUTBOX_PUBLISHING_ENABLED`(기본 true)입니다.

## 사찰 등록 이벤트

Member는 Temple의 `TempleUpserted` 이벤트를 받아 사찰 OWNER 소속(`templeMembers`)과 MANAGER·STAFF·TRAINEE 역할별 기본 권한(`templeRolePermissions`)을 만듭니다(MEM-23·24·34~36). 봉투 최상위의 `eventId`, `eventType`과 `payload`의 `templeUuid`, `ownerOperatorUuid`만 읽고 사찰명·`status`·`sourceVersion` 등 나머지 필드는 무시합니다. 같은 토픽의 다른 이벤트 종류(`TempleStatusChanged` 등)도 무시합니다. Member는 빠진 행만 만들고 사찰 상태를 복사하지 않으므로 `sourceVersion`으로 순서를 거르지 않습니다.

- 토픽은 `TEMPLE_EVENT_TOPIC`(기본값 `nirvana.temple.temple-upserted`), 컨슈머 그룹은 `MEMBER_TEMPLE_EVENT_GROUP_ID`(기본값 `member-temple-membership`)로 설정합니다. 토픽은 통합본 7번 이름이며 Temple 발행 코드와 같은 값입니다. 레코드 키는 `payload.templeUuid`와 같아야 합니다.
- 처리 기록(`processedEvents`), OWNER 소속, 역할별 권한을 한 트랜잭션에서 저장합니다. 같은 `eventId`는 무시합니다.
- 같은 사찰 이벤트가 다시 오면 이미 있는 행은 바꾸지 않고 빠진 행만 만듭니다. OWNER가 바꾼 권한 값은 그대로 둡니다.
- 기본 권한은 명세 'Member 기본 권한' 시트 값입니다. TRAINEE는 조회 권한만 받습니다.
- OWNER가 이미 다른 사찰 소속이거나 다른 역할이면, 또는 사찰에 다른 OWNER가 있으면 소속을 바꾸지 않고 ERROR 로그를 남깁니다. 역할별 권한은 그대로 준비합니다. OWNER 변경은 이번 범위가 아닙니다.
- 저장에 실패하면 전체를 롤백하고 [소비 실패 처리](#소비-실패-처리)대로 다시 처리합니다.

## Kafka 이벤트 형식

모든 이벤트는 공통 봉투 `{eventId, eventType, schemaVersion, occurredAt, producer, traceparent, payload}`로 주고받습니다(AUTH-102). 이벤트별 데이터는 `payload`에만 넣습니다.

- Member가 보내는 이벤트는 `schemaVersion` 1, `producer` `member-service`, `occurredAt`은 UTC ISO-8601(끝 `Z`), `traceparent`는 분산 추적 도입 전까지 `null`입니다. `outboxEvents.payload`에는 봉투 전체를 저장합니다.
- 받는 이벤트는 `schemaVersion`이 1이 아니거나 `payload`가 객체가 아니면 형식 오류입니다. `payload`의 모르는 필드는 무시합니다.

## 소비 실패 처리

- 형식 오류(JSON 아님, 필수 필드 누락, 레코드 키 불일치, 모르는 `schemaVersion`)는 재시도하지 않고 DLT로 보내며 WARN 로그를 남깁니다.
- 그 밖의 오류(DB 등)는 1초부터 2배씩, 최대 60초 간격으로 누적 10분 재시도한 뒤 DLT로 보내고 ERROR 로그를 남깁니다.
- DLT는 `nirvana.dlt.{컨슈머 그룹}`의 원본과 같은 파티션입니다(`nirvana.dlt.member-profile-creation`, `nirvana.dlt.member-temple-membership`). 브로커가 토픽을 자동으로 만들지 않으면 미리 만들어야 합니다. 원인을 고친 뒤 원본 토픽으로 다시 보내면 같은 `eventId`라 중복 처리되지 않습니다.
- 로그에는 payload 대신 토픽·파티션·오프셋만 남깁니다.

## 사찰 직원 관리 API

사찰 OWNER가 본인 사찰 직원을 추가·조회·역할 변경·소속 해제합니다(MEM-07~18). 운영자(`OPERATOR`) 계정이면서 그 사찰의 현재 OWNER여야 하며, 아니면 `403 FORBIDDEN`입니다. OWNER 본인은 직원 관리 대상이 아니므로 목록·상세·역할 변경·소속 해제에서 뺍니다.

- `GET /api/v1/temple-staff/{templeUuid}?page=0&size=20`: 최근 소속순 목록입니다. `page`는 0 이상(기본 0), `size`는 1~100(기본 20)이며 벗어나면 `400 VALIDATION_FAILED`입니다. 응답 `data`는 `items[{operatorUuid, templeUuid, role, createdAt}]`, `page`, `size`, `totalElements`입니다.
- `GET /api/v1/temple-staff/{templeUuid}/{operatorUuid}`: 직원 한 명의 `operatorUuid`, `templeUuid`, `role`, `createdAt`입니다. 그 사찰 직원이 아니면(다른 사찰 소속, OWNER 본인 포함) `404 STAFF_NOT_FOUND`입니다.
- `POST /api/v1/temple-staff/{templeUuid}`: 본문 `email`, `password`(초기 비밀번호), 선택 헤더 `Idempotency-Key`(100자 이하). Auth `POST /internal/operators/staff`로 운영자 계정을 만든 뒤 `TRAINEE` 소속을 등록하고 `201`과 `operatorUuid`, `templeUuid`, `role`을 돌려줍니다.
  - 같은 `Idempotency-Key`로 다시 보내면 처음 만든 직원을 그대로 돌려줍니다. Auth에는 사찰 UUID와 묶은 SHA-256 해시를 키로 보냅니다. 키를 안 보내면 재시도 중복 방지가 없습니다.
  - Auth 응답 `400 VALIDATION_FAILED`(비밀번호 정책, 필드 오류 `details` 포함), `409 EMAIL_ALREADY_USED`, `409 IDEMPOTENCY_CONFLICT`(같은 키에 다른 이메일)는 같은 코드로 전달하고, 그 밖의 Auth 실패는 `503 SERVICE_UNAVAILABLE`입니다.
  - 계정이 이미 다른 사찰에 소속돼 있으면 `409 STAFF_ALREADY_ASSIGNED`입니다(MEM-12). 소속 저장이 그 밖의 이유로 실패하면 방금 만든 Auth 계정을 지웁니다(MEM-17).
- `PATCH /api/v1/temple-staff/{templeUuid}/{operatorUuid}/role`: 본문 `{"role": "MANAGER"}`. `MANAGER`, `STAFF`, `TRAINEE`만 받고 `OWNER`·그 밖의 값은 `400 VALIDATION_FAILED`입니다. 응답은 `operatorUuid`, `templeUuid`, `role`입니다.
- `DELETE /api/v1/temple-staff/{templeUuid}/{operatorUuid}`: `204`. Auth `DELETE /internal/operators/staff/{operatorUuid}`로 계정을 지워 모든 세션을 끊은 뒤 소속을 지웁니다. Auth가 `404 OPERATOR_NOT_FOUND`면 이미 지운 것으로 보고 이어서 처리하고, 그 밖의 Auth 실패면 소속을 그대로 두고 `503 SERVICE_UNAVAILABLE`입니다. 다른 서비스 업무 기록의 운영자 UUID는 유지됩니다(MEM-18).
- `createdAt`은 `templeMembers.createdAt`(UTC)입니다.
- Auth 주소는 `MEMBER_AUTH_BASE_URL`로 지정하고, 비우면 Eureka에서 `auth-service`를 찾습니다. 서비스 간 호출이라 Auth 호출에는 `X-Internal-Token`을 붙이지 않습니다(결정 34).

## 역할별 권한 조회·수정 API

사찰 OWNER가 본인 사찰의 역할별 기능 권한을 조회하고 바꿉니다(MEM-25~27). 직원 조회와 같이 그 사찰의 현재 OWNER만 호출할 수 있습니다.

- `GET /api/v1/temple-staff/{templeUuid}/role-permissions`: `items[{role, permissions}]`를 MANAGER·STAFF·TRAINEE 순서로 돌려줍니다. `permissions`는 권한 컬럼 19개(`templeRead` … `noticeManage`)의 허용 여부입니다. 권한 행이 없는 역할(사찰 등록 이벤트 처리 전 등)은 목록에서 빠집니다.
- `PATCH /api/v1/temple-staff/{templeUuid}/role-permissions/{role}`: `role`은 `MANAGER` 또는 `STAFF`입니다. 본문 `{"permissions": {"programUpdate": true}}`처럼 보낸 항목만 바꾸고, 응답은 바뀐 뒤의 `role`과 `permissions` 전체입니다.
  - `400 VALIDATION_FAILED`: `TRAINEE`(조회 전용 고정)·`OWNER`·그 밖의 역할, 빈 `permissions`, 정의되지 않은 권한 이름, OWNER 전용 작업 이름(`staffCreate` 등), 값이 `null`
  - `404 ROLE_PERMISSION_NOT_FOUND`: 그 역할의 권한 행이 없음. 기본 권한을 임의로 만들지 않습니다(MEM-32).
- 수정할 때 행을 잠가 동시에 다른 항목을 바꿔도 한쪽 변경이 덮어쓰이지 않습니다.
- 권한 확인 API는 요청마다 DB 값을 읽으므로 바뀐 권한은 다음 요청부터 적용됩니다(MEM-30).

## 즐겨찾기 API

일반 회원(`USER`)이 사찰·프로그램을 즐겨찾기합니다(MEM-40~45). `targetType`은 `TEMPLE` 또는 `PROGRAM`입니다.

- `POST /api/v1/favorites`: 본문 `targetType`, `targetUuid`. 새로 추가하면 `201`, 이미 있으면 `200`이며 응답은 `targetType`, `targetUuid`, `createdAt`입니다. 같은 대상을 동시에 추가해도 고유 제약으로 한 행만 남습니다.
- `DELETE /api/v1/favorites/{targetType}/{targetUuid}`: `204`. 이미 없어도 `204`입니다.
- `GET /api/v1/favorites?targetType=TEMPLE&page=0&size=20`: 탭별 최근 추가순 목록입니다. `targetType`은 필수이고 `page`는 0 이상(기본 0), `size`는 1~100(기본 20)입니다. 응답 `data`는 `items[{targetType, targetUuid, createdAt}]`, `page`, `size`, `totalElements`입니다.
- `GET /api/v1/favorites/status?targetType=&targetUuids=`: 상세·목록 화면 하트 표시용 즐겨찾기 여부입니다(최대 50개).
- 대상 사찰·프로그램이 실제로 있는지는 아직 확인하지 않습니다. Member에 카탈로그 데이터가 없어 Kafka 이벤트 정리 뒤 추가합니다.
- 운영 종료·판매 종료된 대상도 목록에서 지우지 않습니다. 카드 내용과 상태 표시는 화면이 카탈로그 조회와 조합합니다.
- 탈퇴 익명화(`DELETE /internal/profiles/{userUuid}`) 때 회원의 즐겨찾기를 모두 지웁니다. 프로필이 없어 `404 PROFILE_NOT_FOUND`를 돌려줄 때도 즐겨찾기는 지웁니다.

## 운영자 권한 확인·소속 조회 내부 API

Temple과 Booking 등 다른 서비스가 운영자 요청을 인가할 때 호출합니다. 이 API와 탈퇴 익명화 API를 포함한 서비스 간 /internal/** 호출은 인증하지 않습니다(결정 34). 호출 서비스는 X-Internal-Token과 신원 헤더를 붙이지 않고, 헤더를 붙여 보내면 Gateway 요청과 같이 검증해 시크릿이 다르면 401 INVALID_INTERNAL_TOKEN입니다. Gateway는 /internal/**를 라우팅하지 않고, 운영 환경에서는 Member 포트를 내부로 제한합니다.

`POST /internal/operator-authorizations/check`는 본문 `operatorUuid`, `templeUuid`, `action`으로 현재 소속·역할·권한을 확인합니다. 응답 `data`는 `allowed`, `role`, `reason`이며, 거부도 `200`에 `allowed=false`로 돌려줍니다.

| 판단 | 결과 |
|---|---|
| 소속이 없음 | 거부 `NOT_MEMBER` (`role` 없음) |
| 다른 사찰 소속 | 거부 `OTHER_TEMPLE` (`role` 없음) |
| OWNER | 모든 작업 허용. 역할 권한 표를 보지 않습니다(MEM-31) |
| OWNER 전용 작업을 다른 역할이 요청 | 거부 `OWNER_ONLY` (MEM-22) |
| TRAINEE의 쓰기 작업 | 권한 표 값과 관계없이 거부 `PERMISSION_DENIED` (MEM-27) |
| 역할 권한 행이 없음 | 거부 `PERMISSION_NOT_CONFIGURED`. 기본 권한을 주지 않습니다(MEM-32) |
| 그 외 | `templeRolePermissions`의 같은 이름 컬럼 값. 거부면 `PERMISSION_DENIED` |

`action`은 권한 컬럼 19개(`templeRead`, `programRead`, `programCreate`, `programUpdate`, `programStatusUpdate`, `scheduleRead`, `scheduleCreate`, `scheduleUpdate`, `scheduleStatusUpdate`, `bookingRead`, `bookingCancel`, `bookingAttendance`, `paymentRead`, `refundRead`, `reviewRead`, `reviewManage`, `stampRead`, `stampUpdate`, `noticeManage`)와 OWNER 전용 7개(`templeUpdate`, `templeStatusUpdate`, `templeCapacityUpdate`, `staffCreate`, `staffDelete`, `staffRoleUpdate`, `rolePermissionUpdate`)입니다. 이 밖의 값은 `400 INVALID_REQUEST`입니다. 사찰 운영 상태는 상태를 가진 Temple이 확인합니다.

`GET /internal/operators/{operatorUuid}/membership`은 운영자의 현재 소속 `templeUuid`와 `role`을 돌려줍니다. 소속이 없으면 `404 MEMBERSHIP_NOT_FOUND`입니다.

## 메트릭 수집 (Prometheus)

- `GET /actuator/prometheus`를 서비스 포트로 노출합니다(actuator는 `health`, `prometheus`만 열림). Prometheus 수집 대상은 `<서버 주소>:<서비스 포트>`, `metrics_path: /actuator/prometheus`입니다.
- 이 경로는 내부 인증 필터를 거치지 않으므로, 서버 포트가 외부에 열려 있으면 보안 그룹으로 Prometheus 서버만 허용해야 합니다.

## 빌드·테스트

macOS, Linux, Windows Git Bash:

```bash
./gradlew build
```

Windows PowerShell:

```powershell
.\gradlew.bat build
```

JAR만 빌드하려면 bootJar를 사용합니다.
develop·main 대상 PR의 CI는 빌드, 테스트, REST Docs 생성을 실행합니다.

### API 문서

- local 프로필에서 Swagger UI는 `http://localhost:8082/swagger-ui/index.html`, OpenAPI JSON은 `http://localhost:8082/v3/api-docs`에서 확인할 수 있습니다.
- `./gradlew restDocs` 또는 Windows에서 `.\gradlew.bat restDocs`를 실행하면 테스트를 거쳐 `build/docs/member-api.md`를 생성합니다. 문서에는 내 프로필 수정(`PUT /api/v1/profiles/me`)의 성공·오류별 HTTP 요청·응답 예시가 포함됩니다. `.\gradlew.bat build`에도 같은 검증이 포함됩니다.

## 개발 규칙

개발과 기여 방법은 [CONTRIBUTING.md](CONTRIBUTING.md)를 참고하세요.
