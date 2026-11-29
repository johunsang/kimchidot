-- 출처는 실제 제공처 이름으로(사용자에게 보임)
UPDATE weather SET src = 'Open-Meteo' WHERE src = 'open-meteo';
UPDATE quotes SET src = 'Yahoo Finance' WHERE src = 'yahoo-finance';
UPDATE quotes SET src = '업비트' WHERE src = 'upbit';
UPDATE news SET src = '연합뉴스' WHERE src = 'yonhap-rss';
UPDATE news SET src = 'Google 뉴스' WHERE src = 'google-news-rss';
UPDATE holidays SET src = 'Nager.Date' WHERE src = 'nager.date';
UPDATE sports_events SET src = 'ESPN' WHERE src = 'espn';
UPDATE sports_events SET src = 'TheSportsDB' WHERE src = 'thesportsdb';
UPDATE sports_table SET src = 'ESPN' WHERE src = 'espn';
UPDATE sports_table SET src = 'TheSportsDB(상위 5팀만)' WHERE src = 'thesportsdb(상위 5팀만)';
