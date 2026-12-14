"""Stage image generator (GitHub Actions). Reads docs/gen/job.json, writes results to out/.
job: {"t2i":[{"name","prompt","aspect","models":[...]}], "edit":[{"name","src","prompt","model"}], "probe": bool}
src = a name produced earlier in this job, or a path under docs/gen/in/."""
import json, os, sys, time, urllib.request, urllib.error
KEY = os.environ["MUAPI_KEY"]; BASE = "https://api.muapi.ai/api/v1"
os.makedirs("out", exist_ok=True)
log = open("out/log.txt", "a")
def L(*a):
    s = " ".join(str(x) for x in a); print(s); log.write(s + "\n"); log.flush()
UA = {"user-agent": "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/130 Mobile Safari/537.36",
      "accept": "image/*", "referer": "https://muapi.ai/"}
def req(url, data=None, headers=None, method=None):
    r = urllib.request.Request(url, data=data, headers=headers or {}, method=method)
    try:
        with urllib.request.urlopen(r, timeout=120) as f: return f.status, f.read()
    except urllib.error.HTTPError as e: return e.code, e.read()
def post_json(path, body):
    return req(f"{BASE}/{path}", json.dumps(body).encode(), {"x-api-key": KEY, "content-type": "application/json"}, "POST")
def upload(path):
    b = open(path, "rb").read(); bd = "----gen" + str(time.time()).replace(".", "")
    body = (f"--{bd}\r\nContent-Disposition: form-data; name=\"file\"; filename=\"p.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n").encode() + b + f"\r\n--{bd}--\r\n".encode()
    s, r = req(f"{BASE}/upload_file", body, {"x-api-key": KEY, "content-type": f"multipart/form-data; boundary={bd}"}, "POST")
    if s != 200: raise RuntimeError(f"upload {s} {r[:200]}")
    return json.loads(r)["url"]
SIZES = {"21:9": (2016, 864), "16:9": (1536, 864), "3:2": (1440, 960)}
def run(model, body, name):
    s, r = post_json(model, body)
    if s != 200: L("submit", model, s, r[:300]); return False
    rid = json.loads(r).get("request_id")
    for _ in range(90):
        time.sleep(3)
        s, r = req(f"{BASE}/predictions/{rid}/result", headers={"x-api-key": KEY})
        j = json.loads(r) if s == 200 else {}
        st = str(j.get("status", "")).lower()
        if st == "completed":
            o = j["outputs"][0]; url = o if isinstance(o, str) else o["url"]
            s, img = req(url, headers=UA)
            if s != 200: s, img = req(url, headers={**UA, "x-api-key": KEY})
            open(f"out/{name}.jpg", "wb").write(img); L("ok", name, model, len(img)); return True
        if st in ("failed", "error"): L("failed", name, model, str(j.get("error"))[:300]); return False
    L("timeout", name, model); return False
job = json.load(open("docs/gen/job.json"))
for t in job.get("t2i", []):
    w, h = SIZES.get(t.get("aspect", "21:9"), (2016, 864))
    for m in t.get("models", ["seedream-5.0-flash"]):
        body = {"prompt": t["prompt"], "aspect_ratio": t.get("aspect", "21:9"), "width": w, "height": h, "num_images": 1}
        if run(m, body, t["name"]): break
for e in job.get("edit", []):
    src = f"out/{e['src']}.jpg" if os.path.exists(f"out/{e['src']}.jpg") else f"docs/gen/in/{e['src']}"
    url = upload(src)
    from struct import unpack
    w, h = SIZES.get(e.get("aspect", "21:9"), (2016, 864))
    body = {"prompt": e["prompt"], "image_url": url, "images_list": [url], "aspect_ratio": e.get("aspect", "21:9"), "width": w, "height": h}
    run(e.get("model", "seedream-5.0-flash-edit"), body, e["name"])
