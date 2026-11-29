-- 에어코리아 시도 평균(공식 측정소)·외교부 여행경보
CREATE TABLE IF NOT EXISTS air (sido TEXT NOT NULL, pm10 INTEGER, pm25 INTEGER, stations INTEGER, data_time TEXT, src TEXT NOT NULL, at INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS air_sido ON air(sido, at DESC);
CREATE TABLE IF NOT EXISTS travel_alarm (country TEXT, country_en TEXT, iso TEXT, level INTEGER, region TEXT, remark TEXT, src TEXT NOT NULL, at INTEGER NOT NULL);
-- 출처에서 중개 플랫폼 이름 빼기(사용자에게 보이는 값)
UPDATE fx SET src = 'ExchangeRate-API' WHERE src = 'rapidapi:exchangerate-api';
UPDATE prices SET src = 'Google 쇼핑' WHERE src = 'rapidapi:real-time-product-search';
UPDATE flights SET src = 'Booking.com' WHERE src = 'rapidapi:booking-com15';
UPDATE news SET src = press WHERE src = 'rapidapi:cryptocurrency-news2';
UPDATE sports_events SET src = 'The Odds API' WHERE src = 'the-odds-api';
