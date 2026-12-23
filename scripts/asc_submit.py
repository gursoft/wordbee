#!/usr/bin/env python3
"""Sürümü denetler; SUBMIT=yes ise App Store incelemesine gönderir. SUBMIT=release yayını başlatır."""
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
st, res = api("GET", f"/v1/apps/{APP_ID}/appStoreVersions?filter[platform]=IOS&limit=1&include=build")
V = res["data"][0]; VER = V["id"]
print("Sürüm", V["attributes"]["versionString"], V["attributes"]["appStoreState"], "yayın:", V["attributes"]["releaseType"])
print("Derleme", [i["attributes"]["version"] for i in res.get("included", []) if i["type"] == "builds"])
st, res = api("GET", f"/v1/appStoreVersions/{VER}/appStoreVersionLocalizations")
for l in res["data"]:
    _, s = api("GET", f"/v1/appStoreVersionLocalizations/{l['id']}/appScreenshotSets?include=appScreenshots")
    print("Görseller", l["attributes"]["locale"], [(i["attributes"]["fileName"], i["attributes"]["assetDeliveryState"]["state"], i["attributes"]["assetDeliveryState"].get("errors")) for i in s.get("included", [])])
st, res = api("GET", f"/v1/apps/{APP_ID}/appAvailabilityV2")
print("Bulunabilirlik", st, res.get("data", {}).get("attributes") if st == 200 else res.get("errors", [{}])[0].get("detail"))
if st == 200:
    st, res = api("GET", f"/v2/appAvailabilities/{res['data']['id']}/territoryAvailabilities?limit=200")
    t = res.get("data", []); print("Ülke sayısı", len(t), "açık:", sum(1 for x in t if x["attributes"].get("available")))
st, res = api("GET", f"/v1/apps/{APP_ID}/appPriceSchedule")
print("Fiyat planı", st)
st, res = api("GET", f"/v1/reviewSubmissions?filter[app]={APP_ID}&filter[platform]=IOS")
subs = res.get("data", [])
print("Gönderimler", [(s["attributes"]["state"], s["attributes"].get("submittedDate")) for s in subs])
if os.environ.get("SUBMIT") == "check":
    _, res = api("GET", "/v1/apps?limit=50")
    for x in res.get("data", []):
        c, r = api("GET", f"/v1/apps/{x['id']}/appAvailabilityV2")
        if c != 200: print("-", x["attributes"]["name"], "ülke seçilmemiş"); continue
        _, t = api("GET", f"/v2/appAvailabilities/{r['data']['id']}/territoryAvailabilities?limit=200&include=territory")
        off = [i["relationships"]["territory"]["data"]["id"] for i in t.get("data", []) if not i["attributes"].get("available")]
        print("-", x["attributes"]["name"], "ülke:", len(t.get("data", [])), "kapalı:", off, r["data"]["attributes"])
if os.environ.get("SUBMIT") == "countries":
    _, res = api("GET", "/v1/territories?limit=200")
    ids = [t["id"] for t in res["data"]]
    must(f"Satış ülkeleri: {len(ids)}", *api("POST", "/v2/appAvailabilities", {"data": {"type": "appAvailabilities",
        "attributes": {"availableInNewTerritories": True},
        "relationships": {"app": {"data": {"type": "apps", "id": APP_ID}},
            "territoryAvailabilities": {"data": [{"type": "territoryAvailabilities", "id": "${%s}" % i} for i in ids]}}},
        "included": [{"type": "territoryAvailabilities", "id": "${%s}" % i, "attributes": {"available": i != "CHN"},
            "relationships": {"territory": {"data": {"type": "territories", "id": i}}}} for i in ids]}))
if os.environ.get("SUBMIT") == "release":
    # Onaylanmış sürümü yayımlar; henüz incelemedeyse onaydan sonra kendiliğinden yayımlanmasını sağlar
    if V["attributes"]["appStoreState"] == "PENDING_DEVELOPER_RELEASE":
        ok = must("Yayımlandı", *api("POST", "/v1/appStoreVersionReleaseRequests", {"data": {"type": "appStoreVersionReleaseRequests",
            "relationships": {"appStoreVersion": {"data": {"type": "appStoreVersions", "id": VER}}}}}))
    else:
        ok = must("Onaydan sonra otomatik yayın", *api("PATCH", f"/v1/appStoreVersions/{VER}", {"data": {"type": "appStoreVersions",
            "id": VER, "attributes": {"releaseType": "AFTER_APPROVAL"}}}))
    st, res = api("GET", f"/v1/appStoreVersions/{VER}")
    print("Şimdi:", res["data"]["attributes"]["appStoreState"], res["data"]["attributes"]["releaseType"])
    sys.exit(0 if ok else 1)
if os.environ.get("SUBMIT") != "yes": sys.exit(0)

if any(s["attributes"]["state"] in ("WAITING_FOR_REVIEW", "IN_REVIEW") for s in subs):
    print("Zaten incelemede"); sys.exit(0)
sub = next((s for s in subs if s["attributes"]["state"] == "READY_FOR_REVIEW"), None)
if not sub:
    st, res = api("POST", "/v1/reviewSubmissions", {"data": {"type": "reviewSubmissions", "attributes": {"platform": "IOS"},
        "relationships": {"app": {"data": {"type": "apps", "id": APP_ID}}}}})
    if not must("Gönderim oluştur", st, res): sys.exit(1)
    sub = res["data"]
SUB = sub["id"]
st, res = api("GET", f"/v1/reviewSubmissions/{SUB}/items")
if not res.get("data"):
    if not must("Sürüm eklendi", *api("POST", "/v1/reviewSubmissionItems", {"data": {"type": "reviewSubmissionItems", "relationships": {
        "reviewSubmission": {"data": {"type": "reviewSubmissions", "id": SUB}},
        "appStoreVersion": {"data": {"type": "appStoreVersions", "id": VER}}}}})): sys.exit(1)
if not must("İncelemeye gönderildi", *api("PATCH", f"/v1/reviewSubmissions/{SUB}", {"data": {"type": "reviewSubmissions", "id": SUB,
        "attributes": {"submitted": True}}})): sys.exit(1)
time.sleep(5)
st, res = api("GET", f"/v1/reviewSubmissions/{SUB}")
print("Durum:", res["data"]["attributes"])
