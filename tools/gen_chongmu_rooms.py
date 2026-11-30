import os,sys,json,urllib.request,re,concurrent.futures as cf
env=open(os.path.expanduser("~/Documents/dev/_secrets/apps/bbarit/api/external-api-keys.env")).read()
KEY=re.search(r'^FAL_AI_KEY=["\']?([^"\'\n]+)',env,re.M).group(1)
def call(model,body):
    req=urllib.request.Request("https://fal.run/"+model,data=json.dumps(body).encode(),headers={"Authorization":"Key "+KEY,"Content-Type":"application/json"})
    return json.load(urllib.request.urlopen(req,timeout=240))
BASE=("isometric 3D clay render, a single small cube-shaped room diorama cut open, exactly two back walls and one square floor, camera looking down from the front at 30 degrees, "
      "the left wall is dark charcoal gray, the right wall is warm coral red, the floor is dark charcoal gray with a thick rounded base slab, "
      "soft rounded matte clay furniture in coral red, charcoal and cream, warm soft studio lighting from the top left, a soft glow inside the room, gentle contact shadows, "
      "the whole room fully visible and centered with empty margin around it, no text, no letters, no numbers, no people, plain solid light gray background, high detail, cute minimal design. Inside the room: ")
ROOMS={
 "command":"a round command desk with a glowing red microphone, a big wall screen showing a simple red waveform, a swivel chair",
 "plan":"a big wall calendar, a round wall clock, a small desk with a checklist clipboard and an alarm clock, a chair",
 "link":"a server cabinet with small glowing lights, a desk with a laptop, cables plugged into a wall socket panel, a small friendly robot toy on the desk",
 "lounge":"two soft armchairs facing each other, a small round coffee table with two cups, a floor lamp, a speech bubble shaped cushion",
 "archive":"tall shelves with folders and boxes, a filing cabinet with one drawer open, a framed photo, a small brain shaped sculpture on a shelf",
 "shop":"a small shop counter with a cash register, shelves with small boxes and shopping bags, a shopping cart, a price tag hanging on the wall",
 "check":"a wall control panel with two round gauges and toggle switches, a shield emblem on the wall, a workbench with a toolbox, a desk bell",
}
def one(name,what):
    r=call("fal-ai/flux/dev",{"prompt":BASE+what,"image_size":"square_hd","num_inference_steps":28,"guidance_scale":3.5,"seed":77123})
    u=r["images"][0]["url"]
    b=call("fal-ai/birefnet",{"image_url":u})
    urllib.request.urlretrieve(b["image"]["url"],f"{name}.png"); return name
with cf.ThreadPoolExecutor(6) as ex:
    for f in cf.as_completed([ex.submit(one,k,v) for k,v in ROOMS.items()]):
        try: print("ok",f.result(),flush=True)
        except Exception as e: print("fail",str(e)[:200],flush=True)
