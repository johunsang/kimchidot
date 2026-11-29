-- 김치 공개 데이터. 모든 줄에 출처(src)와 수집 시각(at, unix 초)을 둔다.
CREATE TABLE IF NOT EXISTS fx (cur TEXT NOT NULL, krw REAL NOT NULL, src TEXT NOT NULL, at INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS fx_cur ON fx(cur, at DESC);

CREATE TABLE IF NOT EXISTS weather (city TEXT NOT NULL, temp REAL, feels REAL, humidity REAL, wind REAL, code INTEGER,
  tmax REAL, tmin REAL, rain_pct REAL, tomorrow TEXT, pm10 REAL, pm25 REAL, src TEXT NOT NULL, at INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS weather_city ON weather(city, at DESC);

CREATE TABLE IF NOT EXISTS quotes (symbol TEXT NOT NULL, name TEXT, kind TEXT, price REAL, prev REAL, pct REAL, cur TEXT,
  src TEXT NOT NULL, at INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS quotes_sym ON quotes(symbol, at DESC);

CREATE TABLE IF NOT EXISTS news (id TEXT PRIMARY KEY, topic TEXT, title TEXT NOT NULL, url TEXT, press TEXT, pub INTEGER,
  src TEXT NOT NULL, at INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS news_topic ON news(topic, pub DESC);

CREATE TABLE IF NOT EXISTS prices (item TEXT NOT NULL, title TEXT, price REAL, cur TEXT, seller TEXT, url TEXT,
  src TEXT NOT NULL, at INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS prices_item ON prices(item, at DESC);

CREATE TABLE IF NOT EXISTS flights (route TEXT NOT NULL, dep_date TEXT, price REAL, cur TEXT, airline TEXT, stops INTEGER,
  src TEXT NOT NULL, at INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS flights_route ON flights(route, at DESC);

-- 작업별 마지막 실행(주기 판단·상태 보기)
CREATE TABLE IF NOT EXISTS runs (job TEXT PRIMARY KEY, at INTEGER, ok INTEGER, rows INTEGER, note TEXT);
