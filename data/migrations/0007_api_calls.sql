-- 바깥 API 호출 수(관리 화면용): 날짜(KST)·시각·API 이름별 횟수만
CREATE TABLE IF NOT EXISTS api_calls (day TEXT NOT NULL, hour INTEGER NOT NULL, api TEXT NOT NULL, n INTEGER NOT NULL, PRIMARY KEY (day, hour, api));
