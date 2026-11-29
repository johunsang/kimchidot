-- 서비스 현황(관리 화면): 개수만
-- 기능별 호출·오류 수(날짜별)
CREATE TABLE IF NOT EXISTS metrics (day TEXT NOT NULL, k TEXT NOT NULL, n INTEGER NOT NULL, PRIMARY KEY (day, k));
-- 활성 기기: 기간마다 다른 비밀 소금으로 해시한 값만(기간끼리 이어 볼 수 없음, 60일 보관)
CREATE TABLE IF NOT EXISTS dev_seen (period TEXT NOT NULL, h TEXT NOT NULL, ver TEXT, PRIMARY KEY (period, h));
-- 마지막 e2e 요약(관리자가 올림)
CREATE TABLE IF NOT EXISTS e2e_runs (date TEXT NOT NULL, at INTEGER NOT NULL, pass INTEGER, fail INTEGER, other INTEGER, detail TEXT);
