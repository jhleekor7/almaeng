# Almaeng Backend API

Spring Boot 기반 개념지도 생성·조회 및 퀴즈 API입니다.

## 환경

- Java 17+
- MySQL 8.0.16+ (기본 프로필)
- Gradle Wrapper: `frontend/gradlew`

## 실행

저장소 루트에서:

```powershell
cd backend
..\frontend\gradlew.bat test
..\frontend\gradlew.bat bootRun
```

기본 프로필은 MySQL을 사용합니다. 접속 정보는 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` 환경 변수로 지정합니다. 테이블은 저장소 루트의 `db/schema.sql`을 적용합니다.

## 로컬 에뮬레이터 데모 (MySQL 없이 실행)

MySQL을 설정하지 않은 상태에서 Android ↔ Backend 연동을 확인하려면:

```powershell
cd backend
..\frontend\gradlew.bat bootRun --args="--spring.profiles.active=demo"
```

`demo` 프로필은 파일 기반 H2 데이터베이스와 Mock 개념 데이터를 사용합니다. AI 키와 MySQL 서버가 필요하지 않습니다. 데이터는 `backend/data/` 아래에 저장되며 Git에서 제외됩니다.

자세한 절차와 API 검증 명령은 [docs/LOCAL_DEMO.md](../docs/LOCAL_DEMO.md)를 참고합니다.

## API

- `GET /api/v1/health`
- `POST /api/v1/mindmaps` — 개념지도 생성 및 저장
- `GET /api/v1/mindmaps/{mapId}` — 저장된 개념지도 조회
- `GET /api/v1/nodes/{nodeId}/quizzes` — 노드별 퀴즈 조회
- `POST /api/v1/quizzes/{questionId}/attempts` — 답안 제출

개념지도 생성 요청 예시:

```json
{
  "sourceText": "광합성의 원리",
  "depth": 5
}
```

`depth`는 3, 5, 8 중 하나입니다. 기본 프로필에서 생성한 지도는 MySQL에 트랜잭션으로 저장하고, DB에서 발급된 ID를 반환합니다. Demo 프로필에서는 동일한 API 계약을 H2에 저장합니다.

## 테스트

`gradle test`는 H2 인메모리 DB를 사용해 Repository 및 Service 동작을 검증합니다. 로컬 demo 프로필은 별도의 파일 기반 H2 데이터베이스를 사용합니다.
