-- 스포츠 경기(일정·결과·실시간 점수)와 순위
CREATE TABLE IF NOT EXISTS sports_events (id TEXT PRIMARY KEY, league TEXT NOT NULL, start_at INTEGER, home TEXT, away TEXT,
  hs INTEGER, as_ INTEGER, state TEXT, detail TEXT, venue TEXT, src TEXT NOT NULL, at INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS sports_ev_league ON sports_events(league, start_at);
CREATE TABLE IF NOT EXISTS sports_table (league TEXT NOT NULL, rank INTEGER, team TEXT, played INTEGER, w INTEGER, d INTEGER, l INTEGER,
  pts INTEGER, gd TEXT, src TEXT NOT NULL, at INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS sports_table_league ON sports_table(league, at DESC);
-- 공휴일
CREATE TABLE IF NOT EXISTS holidays (date TEXT PRIMARY KEY, name TEXT, src TEXT NOT NULL, at INTEGER NOT NULL);
-- 사람들이 찾은 종목(사용자와 연결하지 않음): 2주 안에 찾은 것만 함께 수집
CREATE TABLE IF NOT EXISTS tracked (symbol TEXT PRIMARY KEY, name TEXT, kind TEXT, last_q INTEGER);
