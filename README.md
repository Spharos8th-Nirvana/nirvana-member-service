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

### Config Server 사용

- `SPRING_PROFILES_ACTIVE=config-server`로 설정합니다.
- 로컬 Swagger UI도 함께 사용하려면 `local,config-server`로 설정합니다.
- `CONFIG_SERVER_URL` 기본값은 `http://localhost:8888`입니다.

## 내 프로필 조회 API

`GET /api/v1/profiles/me`는 Gateway가 서명한 `X-Internal-Token`의 회원 UUID로 활성 프로필을 조회합니다. Gateway의 `X-User-Id`와 `X-Account-Type`도 서명된 값과 일치해야 합니다. 조회할 프로필이 없으면 `404 PROFILE_NOT_FOUND`를 반환합니다.

Member에 Gateway RSA 공개키(PEM 또는 Base64 인코딩한 X.509 공개키)와 키 식별자를 `member.access.gateway-public-key`와 `member.access.gateway-key-id`로 설정합니다. 환경변수는 각각 `MEMBER_GATEWAY_PUBLIC_KEY`, `MEMBER_GATEWAY_KEY_ID`입니다.

## Community용 닉네임 조회 API

`GET /internal/profiles/{userUuid}/nickname`은 Community가 Member에 직접 호출합니다. 요청의 `X-Internal-Token`은 Community가 RS256으로 서명하며, 발급자는 `community-service`, 대상은 `member-service`입니다. 성공 응답의 `data`에는 `userUuid`와 `nickname`이 들어갑니다. 활성 프로필이 없으면 `404 PROFILE_NOT_FOUND`를 반환합니다.

Member에 Community RSA 공개키(PEM 또는 Base64 인코딩한 X.509 공개키)와 키 식별자를 `MEMBER_COMMUNITY_PUBLIC_KEY`, `MEMBER_COMMUNITY_KEY_ID`로 설정합니다.

## 일반 회원 프로필 생성 API

내부 HTTP API `POST /internal/profiles/{userUuid}`는 `X-Member-Service-Token` 헤더를 받습니다. 토큰은 Member의 `MEMBER_ACCESS_AUTH_SECRET`과 일치해야 합니다. 본문에는 `name`, `nickname`, 선택 항목 `countryCode`를 JSON으로 보냅니다. 생성에 성공하면 같은 UUID의 프로필과 함께 `201 Created`를 반환합니다.

MySQL 접속은 `DB_HOST`, `DB_PORT`, `DB_USERNAME`, `DB_PASSWORD`로 설정합니다. 기본 주소는 `127.0.0.1:13306`입니다.

## 가입 프로필 생성 이벤트

Member는 Auth의 `ProfileCreationRequested` 이벤트를 받아 이름, 선택 국가 코드, 자동 생성한 기본 닉네임을 저장합니다. 동일 사용자 UUID의 프로필이 이미 있으면 기존 프로필을 유지합니다.

- Kafka 접속은 `KAFKA_BOOTSTRAP_SERVERS`로 지정합니다. 기본값은 `localhost:9092`입니다.
- 토픽은 Auth와 같은 `AUTH_USER_TOPIC`을 사용합니다. 기본값은 `nirvana.auth.user`입니다.
- 컨슈머 그룹은 `MEMBER_PROFILE_EVENT_GROUP_ID`로 설정합니다. 기본값은 `member-profile-creation`입니다.
- 저장에 실패하면 해당 레코드를 재시도합니다. 잘못된 이벤트 형식은 토픽·파티션·오프셋을 로그에 남기고 건너뜁니다.
- DB 커밋 후 사용자 UUID를 키로 `ProfileCreated`를 발행합니다. 본문에는 `eventType`, `userUuid`, 원래 요청의 `requestEventId`가 들어갑니다. 완료 토픽은 `MEMBER_PROFILE_COMPLETED_TOPIC`으로 설정하며 기본값은 `nirvana.member.profile-created`입니다. 완료 발행에 실패하면 요청 이벤트를 다시 처리합니다.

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
- `./gradlew restDocs` 또는 Windows에서 `.\gradlew.bat restDocs`를 실행하면 테스트를 거쳐 `build/docs/member-api.md`를 생성합니다. 문서에는 프로필 등록과 오류별 HTTP 요청·응답 예시가 포함됩니다. `.\gradlew.bat build`에도 같은 검증이 포함됩니다.

## 개발 규칙

개발과 기여 방법은 [CONTRIBUTING.md](CONTRIBUTING.md)를 참고하세요.
