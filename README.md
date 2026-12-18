# optout-batch

Spring Batch 6 로 만든 일일 배치 두 개입니다.

1. **optOutCollectJob**: 외부 원천(통신사)의 080 수신거부 번호를 매일 수집해 사업군별 수신거부 테이블에 쌓습니다.
2. **memberDeidentifyJob**: 마지막 활동 후 보유기간(기본 365일)이 지난 회원의 개인정보를 비식별화합니다.

> 실무에서는 PHP(Laravel) Queue 기반으로 080 수신거부 일일 수집 배치와 개인정보 비식별화 배치를 운영·고도화했습니다.
> 그때 겪은 문제(불량 데이터 몇 건에 전체 실패, 재적재 시 중복, 처리 날짜 오류, 되돌릴 수 없는 작업의 사전 점검)를 Spring Batch 로 다시 풀어 본 개인 프로젝트입니다.
> 회사 코드와 데이터는 포함하지 않았고, 원천과 회원 데이터는 모두 가상으로 생성합니다.

**기술**: Java 21, Spring Boot 4.2, Spring Batch 6 (JDBC JobRepository), JdbcTemplate, MySQL 8.4, H2, Docker, GitHub Actions

## 다룬 문제와 처리

| 문제 | 처리 |
|---|---|
| **처리 날짜** | 서버 시간대가 UTC 여도 "어제"는 한국 시간 기준이어야 합니다. `Clock` 을 설정 시간대(Asia/Seoul)로 두고, 자동 실행은 그 기준의 어제를 처리합니다. 오늘 이후 날짜는 원천이 확정되지 않아 거부합니다. |
| **불량 데이터 몇 건이 전체를 막음** | 번호 형식 오류·미등록 사업군만 skip 대상으로 두고, 한도(기본 50건)를 넘으면 원천 자체가 이상하다고 보고 실패시킵니다. DB 장애 같은 다른 오류는 건너뛰지 않습니다. |
| **같은 번호의 여러 형식** | `+82 10 …`, `010-…` 를 모두 `010…` 로 정규화합니다. 형식이 다른 같은 번호가 따로 쌓이면 수신거부 대상에게 광고 문자가 나갑니다. |
| **재적재 시 중복** | (번호, 사업군) 유일 키 upsert 라 같은 날짜를 몇 번 다시 돌려도 행이 늘지 않습니다. 요청 시각은 더 늦은 값을 남겨, 오래된 날짜를 나중에 재적재해도 값이 과거로 돌아가지 않습니다. 실행마다 `runId` 를 넣어 완료된 날짜도 다시 실행할 수 있습니다. |
| **원천 일시 오류** | 타임아웃·5xx 는 간격을 늘려 가며 3회까지 다시 요청하고, 넘으면 작업을 실패시킵니다. 이미 커밋된 페이지는 남고, 원천이 복구된 뒤 같은 날짜를 다시 돌리면 upsert 로 나머지가 채워집니다. |
| **재시작** | 리더가 읽은 위치(페이지, 순번)를 ExecutionContext 에 저장해, 같은 실행을 재시작하면 마지막 커밋 지점부터 읽습니다. (`OptOutSourceReader`) |
| **로그의 개인정보** | 건너뛴 번호는 `010****5678` 처럼 가려서 남깁니다. |
| **결과 확인** | 성공·실패와 관계없이 읽음/적재/건너뜀 건수와 실제 실패 원인(프레임워크가 감싼 예외가 아닌 원인 예외)을 알립니다. 알림이 실패해도 배치 상태는 바뀌지 않습니다. (`JobReportListener`) |
| **되돌릴 수 없는 비식별화** | `dryRun=true` 로 대상 건수만 세고, 확인한 뒤 실제 처리로 바꿉니다. 자동 실행도 기본은 dryRun 입니다. |
| **처리 중 조건에서 빠지는 행** | 처리한 회원은 `deidentified_at IS NULL` 조건에서 빠집니다. OFFSET 페이징이면 다음 페이지가 당겨져 대상을 건너뛰므로, 정렬 키 기준으로 다음 페이지를 읽는 `JdbcPagingItemReader` 를 씁니다. 테스트는 chunk 7건으로 여러 페이지에 걸쳐 누락이 없는지 확인합니다. |

## API

| 메서드 | 경로 | 설명 |
|---|---|---|
| POST | `/admin/jobs/opt-out?date=2026-12-01` | 수신거부 수집 (date 생략 시 KST 어제) |
| POST | `/admin/jobs/deidentify?baseDate=2026-12-16&dryRun=true` | 비식별화 (기본 dryRun) |

자동 실행: 수신거부 매일 06:30, 비식별화 매일 04:00 (KST, `app.scheduling.enabled=true` 인 인스턴스에서만)

## 실행

준비물: Docker (JDK 를 설치하지 않아도 됩니다)

```bash
docker compose up -d --build        # MySQL + 앱 (http://localhost:8083)
bash scripts/smoke-test.sh          # 주요 시나리오 확인

curl -X POST "localhost:8083/admin/jobs/opt-out?date=2026-12-01"
curl -X POST "localhost:8083/admin/jobs/deidentify?baseDate=2026-12-16&dryRun=true"

./gradlew build                     # JDK 21 이 있을 때
./scripts/gradle-docker.ps1 build   # JDK 없이 Docker 안에서 (Windows PowerShell)
```

## CI

`.github/workflows/ci.yml`: **test** (컴파일 + 테스트) → **smoke** (docker compose 로 MySQL 과 함께 기동 후 `scripts/smoke-test.sh`) → **image** (main 브랜치만 GHCR 에 이미지 push). Dependabot 이 의존성·Actions·베이스 이미지 업데이트를 매주 PR 로 올립니다.

## 확인한 결과 (2026-12-16, 로컬)

- 테스트 13개 통과
  - `OptOutJobTest`: KST 어제 계산, 불량 데이터 skip(250건 중 8건)·중복 병합(237행), 번호 정규화, 재실행 멱등, 일시 오류 재시도, 재시도 초과 실패 후 재적재, 미래 날짜 거부
  - `DeidentifyJobTest`: dryRun 무변경, 여러 페이지 누락 없음, 재실행 0건
  - `PhoneNumbersTest`: 정규화·마스킹
- smoke 테스트 통과 (MySQL 8.4)
  - 원천 250건 중 불량 8건 건너뜀, 같은 날 중복 5건 병합 → 237행. 같은 날짜를 다시 수집해도 237행 그대로 (MySQL `ON DUPLICATE KEY UPDATE`)
  - 비식별화 dryRun 은 데이터 변경 0건, 실제 처리 후 재실행 대상 0건

## 남은 과제

- 원천은 가상 구현(`FakeOptOutSource`)입니다. 실제 연동은 `OptOutSource` 구현만 추가하면 됩니다.
- 결과 알림은 로그로만 남깁니다. 메신저·메일 연동은 `ReportNotifier` 구현을 추가하면 됩니다.
- 서버 여러 대에서 스케줄러가 동시에 돌지 않도록 지금은 설정으로 한 대만 켭니다. ShedLock 같은 분산 락으로 바꾸는 것을 검토 중입니다.
- MySQL 8.0.20 부터 `VALUES()` 함수가 deprecated 라, 행 별칭(`AS new`) 문법으로 바꿔야 합니다 (H2 호환 확인 필요).
