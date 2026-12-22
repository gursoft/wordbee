#!/usr/bin/env python3
"""(asc_price) App Store Connect API ile WordBee mağaza sayfasını doldurur:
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

TARGET = os.environ.get("PRICE_USD", str(META.get("price_usd", "0")))
st, res = api("GET", f"/v1/apps?filter[bundleId]={BUNDLE_ID}")
APP_ID = next(a for a in res["data"] if a["attributes"]["bundleId"] == BUNDLE_ID)["id"]
url = f"/v1/apps/{APP_ID}/appPricePoints?filter[territory]=USA&limit=200"
point = None
while url and not point:
    st, res = api("GET", url)
    point = next((p for p in res.get("data", []) if abs(float(p["attributes"]["customerPrice"]) - float(TARGET)) < 0.001), None)
    url = res.get("links", {}).get("next")
if not point:
    print("::error::Fiyat noktası bulunamadı:", TARGET); sys.exit(1)
ok = must(f"Fiyat: {TARGET} USD", *api("POST", "/v1/appPriceSchedules", {
    "data": {"type": "appPriceSchedules", "relationships": {
        "app": {"data": {"type": "apps", "id": APP_ID}},
        "baseTerritory": {"data": {"type": "territories", "id": "USA"}},
        "manualPrices": {"data": [{"type": "appPrices", "id": "${p1}"}]}}},
    "included": [{"type": "appPrices", "id": "${p1}", "attributes": {"startDate": None},
                  "relationships": {"appPricePoint": {"data": {"type": "appPricePoints", "id": point["id"]}}}}]}))
st, res = api("GET", f"/v1/appPriceSchedules/{APP_ID}/manualPrices?include=appPricePoint&limit=5")
print(json.dumps(res.get("included", []), indent=1)[:1500])
sys.exit(0 if ok else 1)
