import os,sys,json,urllib.request,re
env=open(os.path.expanduser("~/Documents/dev/_secrets/apps/bbarit/api/external-api-keys.env")).read()
KEY=re.search(r'^FAL_AI_KEY=["\']?([^"\'\n]+)',env,re.M).group(1)
def gen(name,prompt,style="vector_illustration",size="square_hd",colors=None,model="fal-ai/recraft/v3/text-to-image"):
    body={"prompt":prompt,"image_size":size,"style":style}
    if colors: body["colors"]=[{"r":int(c[1:3],16),"g":int(c[3:5],16),"b":int(c[5:7],16)} for c in colors]
    req=urllib.request.Request("https://fal.run/"+model,data=json.dumps(body).encode(),headers={"Authorization":"Key "+KEY,"Content-Type":"application/json"})
    r=json.load(urllib.request.urlopen(req,timeout=180))
    u=r["images"][0]["url"]; ct=r["images"][0].get("content_type","")
    ext="svg" if "svg" in ct or u.endswith(".svg") else "png" if "png" in ct else "webp"
    out=f"{sys.argv[1]}/{name}.{ext}"; urllib.request.urlretrieve(u,out); print(out,flush=True)
jobs=json.load(open(sys.argv[2]))
for j in jobs: 
    try: gen(**j)
    except Exception as e: print("fail",j["name"],e,flush=True)
