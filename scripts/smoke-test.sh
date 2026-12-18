#!/usr/bin/env bash
# docker compose 로 띄운 배치 서비스를 실제 MySQL 위에서 실행해 본다. CI 의 smoke 단계에서 쓴다.
#   docker compose up -d --build && bash scripts/smoke-test.sh
set -euo pipefail

BASE=http://localhost:8083
fail() { echo "FAIL: $*" >&2; exit 1; }
count() { docker compose exec -T mysql mysql -N -uapp -papp optout -e "$1" 2>/dev/null; }

for _ in $(seq 1 90); do
  curl -fsS "$BASE/actuator/health" 2>/dev/null | grep -q '"UP"' && break
  sleep 2
done
curl -fsS "$BASE/actuator/health" | grep -q '"UP"' || fail "서비스가 기동되지 않았습니다"

echo "== 수신거부 수집: 불량 8건 건너뛰고 237행 적재"
curl -fsS -X POST "$BASE/admin/jobs/opt-out?date=2026-12-01" | grep -q '"skipCount":8' || fail "1차 수집 결과 이상"
first=$(count 'SELECT COUNT(*) FROM opt_out')
[ "$first" = "237" ] || fail "적재 행 수 $first"

echo "== 같은 날짜를 다시 수집해도 행 수가 같다 (MySQL upsert)"
curl -fsS -X POST "$BASE/admin/jobs/opt-out?date=2026-12-01" | grep -q '"status":"COMPLETED"' || fail "2차 수집 실패"
second=$(count 'SELECT COUNT(*) FROM opt_out')
[ "$first" = "$second" ] || fail "재수집 후 행 수가 바뀜 ($first -> $second)"

echo "== 비식별화 dryRun: 대상만 세고 데이터는 그대로"
curl -fsS -X POST "$BASE/admin/jobs/deidentify?baseDate=2026-12-16&dryRun=true" | grep -q '"status":"COMPLETED"' || fail "dryRun 실패"
changed=$(count 'SELECT COUNT(*) FROM member_account WHERE deidentified_at IS NOT NULL')
[ "$changed" = "0" ] || fail "dryRun 인데 $changed 건이 바뀜"

echo "== 비식별화 실제 처리 후 다시 실행하면 0건"
curl -fsS -X POST "$BASE/admin/jobs/deidentify?baseDate=2026-12-16&dryRun=false" | grep -q '"status":"COMPLETED"' || fail "비식별화 실패"
curl -fsS -X POST "$BASE/admin/jobs/deidentify?baseDate=2026-12-16&dryRun=false" | grep -q '"readCount":0' || fail "재실행 대상이 남아 있음"

echo "smoke 테스트 통과"
