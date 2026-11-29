-- 근처 외국인 센터(공개 기관 목록)
CREATE TABLE IF NOT EXISTS foreign_centers (type TEXT, name TEXT, addr TEXT, tel TEXT, lat REAL, lon REAL, hours TEXT, langs TEXT, url TEXT, area TEXT, src TEXT NOT NULL, at INTEGER NOT NULL);
