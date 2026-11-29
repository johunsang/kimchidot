-- 서명 재사용(리플레이) 막기: 한 번 쓴 논스는 10분 동안 기억
CREATE TABLE IF NOT EXISTS nonces (n TEXT PRIMARY KEY, at INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS nonces_at ON nonces(at);
