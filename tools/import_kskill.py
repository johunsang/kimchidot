#!/usr/bin/env python3
"""k-skill(MIT, github.com/NomaDamas/k-skill) 스킬 설명을 김치닷 앱 assets/kskill 로 가져온다.
사용: python3 tools/import_kskill.py <k-skill 저장소 폴더>"""
import json, os, re, shutil, sys
src = sys.argv[1]; dst = os.path.join(os.path.dirname(__file__), "..", "app/src/main/assets/kskill")
shutil.rmtree(dst, ignore_errors=True); os.makedirs(dst)
ko, cat_ko, cur = {}, {}, ""
for line in open(os.path.join(src, "k-skills-list.md"), encoding="utf-8"):
    if line.startswith("## "): cur = line[3:].strip()
    m = re.match(r"- \*\*([a-z0-9-]+)\*\* — (.+)", line.strip())
    if m: ko[m.group(1)] = m.group(2).strip(); cat_ko[m.group(1)] = cur
# 넣지 않는 것: 설치용 2개 + 한 가게·한 회사만을 위한 것(2026-11-14 사용자 지시 "그런 것들은 찾아서 지워 줘")
SKIP = {"k-skill-setup", "k-skill-cleaner", "hola-poke-yeoksam",  # 올라포케 역삼점 한 가게
        "heyyumi",  # 헤이유미 한 회사의 예약 서비스(전용 프로그램·구글 로그인 필요)
        "boim-business-search",  # 보임(boim.io) 한 회사의 검색
        "bccard-eatpl-search",  # BC카드 한 회사의 맛집 추천(전용 연결 필요)
        "hankookilbo-news",  # 한국일보 한 신문사
        "daishin-report-search",  # 대신증권 한 증권사 리포트
        "korean-jangbu-for",  # 답마다 만든 곳을 알리게 하는 한 업체 도구
        "popbill",  # 팝빌 한 회사의 유료 서비스
        "toss-investment",  # 토스증권 한 증권사 계좌
        # 아래는 PC용(컴퓨터 프로그램·맥·개발자·기업회원 전용)이라 폰에서 못 쓴다(2026-11-14 사용자 지시 "모바일에 맞는 것만, PC용은 다 삭제")
        "kakaotalk-mac",  # 맥 전용(맥 카카오톡 보관함)
        "korean-privacy-terms",  # 개발자용(Next.js 프로젝트에 약관 설치)
        "hwp",  # 컴퓨터 프로그램으로 HWP 파일 다루기
        "rhwp-edit",  # 컴퓨터 프로그램으로 HWP 편집
        "rhwp-advanced",  # 컴퓨터 프로그램으로 HWP 분석
        "bunjang-search",  # 터미널 프로그램·터미널 로그인 필요
        "naver-ad-performance",  # 광고주 컴퓨터용(스크립트+광고 API 키)
        "jobkorea-talent-search",  # 기업회원 PC 브라우저 작업
        "saramin-talent-search",  # 기업회원 PC 브라우저 작업
        "naming-house",  # 컴퓨터에 프로그램을 깔아야만 동작
        "saju-fortune",  # 컴퓨터에 프로그램을 깔아야만 동작
        "store-longevity-radar",  # 컴퓨터 스크립트로 공개 파일 처리
        "localdata-business-status",  # 컴퓨터 스크립트로 공개 파일 처리
        "iros-registry-automation",  # PC 보안 프로그램·공동인증서 필요
        "korean-character-count",  # 컴퓨터 스크립트 실행
        "korean-cinema-search",  # 컴퓨터 프로그램 실행(상영 시간은 앱에 따로 있음)
}
idx = []
for name in sorted(os.listdir(src)):
    ins = os.path.join(src, name, "instruction.md")
    if not os.path.isfile(ins) or name in SKIP: continue
    # 남의 중계 서버 대신 우리 서버(kimchi/kskill-api → kskill.gimchi.app)를 쓴다(2026-11-14 사용자 지시)
    open(os.path.join(dst, name + ".md"), "w", encoding="utf-8").write(open(ins, encoding="utf-8").read().replace("k-skill-proxy.nomadamas.org", "kskill.gimchi.app"))
    meta = json.load(open(os.path.join(src, name, "skill.json"), encoding="utf-8"))
    idx.append({"name": name, "cat": cat_ko.get(name, "기타"), "ko": ko.get(name, ""), "desc": meta.get("description", "")[:300]})
json.dump(idx, open(os.path.join(dst, "index.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=0)
lic = open(os.path.join(src, "LICENSE"), encoding="utf-8").read()
open(os.path.join(dst, "LICENSE.txt"), "w", encoding="utf-8").write("k-skill — https://github.com/NomaDamas/k-skill\n\n" + lic)
print(len(idx), "skills")
