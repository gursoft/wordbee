#!/usr/bin/env python3
"""(asc_builds) Son derlemelerin işlenme / TestFlight durumunu gösterir; eksik şifreleme beyanını tamamlar
ve derlemeyi dahili test grubuna ekler. (Aşağıdaki açıklama ortak başlıktır.)
açıklamalar (en-US, tr), anahtar kelimeler, alt başlık, gizlilik adresi, kategori,
ekran görüntüleri (6.7"/6.9" iPhone), inceleme iletişim bilgileri, telif, en son geçerli derleme,
ücretsiz fiyat ve yaş derecelendirmesi (hepsi "yok").
Ortam: ASC_KEY_ID, ASC_ISSUER_ID, ASC_KEY_PATH, BUNDLE_ID
"""
import hashlib, json, os, sys, time, urllib.error, urllib.request
import jwt

KEY_ID, ISSUER = os.environ["ASC_KEY_ID"], os.environ["ASC_ISSUER_ID"]
KEY = open(os.environ["ASC_KEY_PATH"]).read()
BUNDLE_ID = os.environ.get("BUNDLE_ID", "com.gursoft.wordbee")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
META = json.load(open(os.path.join(ROOT, "appstore", "metadata.json"), encoding="utf-8"))
SHOT_TYPE = "APP_IPHONE_67"
problems = []

def token():
    now = int(time.time())
    return jwt.encode({"iss": ISSUER, "iat": now, "exp": now + 1100, "aud": "appstoreconnect-v1"},
                      KEY, algorithm="ES256", headers={"kid": KEY_ID, "typ": "JWT"})

def api(method, path, body=None, ok=(200, 201, 204)):
    url = path if path.startswith("http") else "https://api.appstoreconnect.apple.com" + path
    req = urllib.request.Request(url, method=method, data=json.dumps(body).encode() if body is not None else None)
    req.add_header("Authorization", "Bearer " + token())
    req.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(req) as r:
            raw = r.read()
            return r.status, (json.loads(raw) if raw else {})
    except urllib.error.HTTPError as e:
        raw = e.read()
        try: data = json.loads(raw)
        except Exception: data = {"raw": raw.decode(errors="replace")}
        return e.code, data

def must(label, st, res, ok=(200, 201, 204)):
    if st not in ok:
        msg = f"{label}: HTTP {st} {json.dumps(res, ensure_ascii=False)[:900]}"
        print("::warning::" + msg); problems.append(msg)
        return False
    print(f"✓ {label}")
    return True

st, res = api("GET", f"/v1/apps?filter[bundleId]={BUNDLE_ID}")
APP_ID = next(a for a in res["data"] if a["attributes"]["bundleId"] == BUNDLE_ID)["id"]
st, res = api("GET", f"/v1/builds?filter[app]={APP_ID}&sort=-uploadedDate&limit=6&include=buildBetaDetail,preReleaseVersion")
inc = {(i["type"], i["id"]): i for i in res.get("included", [])}
builds = res.get("data", [])
for b in builds:
    a = b["attributes"]
    bd = inc.get(("buildBetaDetails", (b["relationships"].get("buildBetaDetail", {}).get("data") or {}).get("id")), {}).get("attributes", {})
    pv = inc.get(("preReleaseVersions", (b["relationships"].get("preReleaseVersion", {}).get("data") or {}).get("id")), {}).get("attributes", {})
    print(f"build {a['version']} (sürüm {pv.get('version')}): işlenme={a['processingState']} şifreleme={a.get('usesNonExemptEncryption')} "
          f"dahili={bd.get('internalBuildState')} harici={bd.get('externalBuildState')} yüklendi={a['uploadedDate']} süresi_doldu={a.get('expired')}")
st, res = api("GET", f"/v1/apps/{APP_ID}/betaGroups")
groups = [g for g in res.get("data", []) if g["attributes"].get("isInternalGroup")]
for b in builds[:2]:
    a = b["attributes"]
    if a["processingState"] != "VALID":
        continue
    if a.get("usesNonExemptEncryption") is None:
        must(f"build {a['version']} şifreleme beyanı (yok)", *api("PATCH", f"/v1/builds/{b['id']}",
             {"data": {"type": "builds", "id": b["id"], "attributes": {"usesNonExemptEncryption": False}}}))
    for g in groups:
        if g["attributes"].get("hasAccessToAllBuilds"):
            continue
        st2, r2 = api("POST", f"/v1/betaGroups/{g['id']}/relationships/builds", {"data": [{"type": "builds", "id": b["id"]}]}, ok=(200, 201, 204, 409))
        print(f"  {g['attributes']['name']} grubuna ekleme: HTTP {st2}")
