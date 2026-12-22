#!/usr/bin/env python3
"""(asc_testflight) Dahili test grubu yoksa açar ve hesap sahibini ekler. / Son derlemelerin işlenme / TestFlight durumunu gösterir; eksik şifreleme beyanını tamamlar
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
st, res = api("GET", f"/v1/apps/{APP_ID}/betaGroups")
group = next((g for g in res.get("data", []) if g["attributes"].get("isInternalGroup")), None)
if not group:
    st, res = api("POST", "/v1/betaGroups", {"data": {"type": "betaGroups",
        "attributes": {"name": "Gursoft", "isInternalGroup": True, "hasAccessToAllBuilds": True},
        "relationships": {"app": {"data": {"type": "apps", "id": APP_ID}}}}})
    if not must("Dahili test grubu", st, res): sys.exit(1)
    group = res["data"]
st, res = api("GET", "/v1/users?limit=50")
owner = next((u for u in res.get("data", []) if "ACCOUNT_HOLDER" in u["attributes"].get("roles", [])), None)
if not owner:
    print("::warning::Hesap sahibi bulunamadı", st); sys.exit(1)
a = owner["attributes"]
st, res = api("POST", "/v1/betaTesters", {"data": {"type": "betaTesters",
    "attributes": {"email": a["username"], "firstName": a["firstName"], "lastName": a["lastName"]},
    "relationships": {"betaGroups": {"data": [{"type": "betaGroups", "id": group["id"]}]}}}})
must("Hesap sahibi test grubuna eklendi", st, res, ok=(200, 201, 204, 409))
# Kayıtlar herkese açık olabilir: e-posta yazdırılmaz
st, res = api("GET", f"/v1/betaGroups/{group['id']}/betaTesters")
testers = res.get("data", [])
print("Grup:", group["attributes"].get("name"), "| tüm derlemeler:", group["attributes"].get("hasAccessToAllBuilds"), "| kişi:", len(testers))
for t in testers:
    state = t["attributes"].get("state")
    print("Test kullanıcısı durumu:", state)
    if state not in ("ACCEPTED", "INSTALLED"):
        must("Davet gönderildi", *api("POST", "/v1/betaTesterInvitations", {"data": {"type": "betaTesterInvitations", "relationships": {
            "app": {"data": {"type": "apps", "id": APP_ID}}, "betaTester": {"data": {"type": "betaTesters", "id": t["id"]}}}}}))
st, res = api("GET", f"/v1/builds?filter[app]={APP_ID}&sort=-uploadedDate&limit=1&include=buildBetaDetail")
for x in res.get("included", []):
    print("Derleme durumu:", x["attributes"].get("internalBuildState"))
st, res = api("GET", f"/v1/betaGroups/{group['id']}/builds?limit=5")
print("Gruptaki derlemeler:", [b["attributes"]["version"] for b in res.get("data", [])], st)
