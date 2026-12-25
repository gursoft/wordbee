#!/usr/bin/env python3
"""App Store Connect API ile WordBee mağaza sayfasını doldurur:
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

# ---- Uygulama ve sürüm ----
st, res = api("GET", f"/v1/apps?filter[bundleId]={BUNDLE_ID}")
app = next(a for a in res["data"] if a["attributes"]["bundleId"] == BUNDLE_ID)
APP_ID = app["id"]
print("App", APP_ID)

must("İçerik hakları", *api("PATCH", f"/v1/apps/{APP_ID}", {"data": {"type": "apps", "id": APP_ID,
     "attributes": {"contentRightsDeclaration": "DOES_NOT_USE_THIRD_PARTY_CONTENT"}}}))

st, res = api("GET", f"/v1/apps/{APP_ID}/appStoreVersions?filter[platform]=IOS&limit=10")
LIVE = any(v["attributes"]["appStoreState"] == "READY_FOR_SALE" for v in res.get("data", []))  # satıştaki uygulamanın güncellemesi
editable = [v for v in res.get("data", []) if v["attributes"]["appStoreState"] in
            ("PREPARE_FOR_SUBMISSION", "DEVELOPER_REJECTED", "REJECTED", "METADATA_REJECTED", "INVALID_BINARY")]
if editable:
    VER = editable[0]["id"]
else:
    st, res = api("POST", "/v1/appStoreVersions", {"data": {"type": "appStoreVersions",
        "attributes": {"platform": "IOS", "versionString": META["version"]},
        "relationships": {"app": {"data": {"type": "apps", "id": APP_ID}}}}})
    must("Sürüm oluştur", st, res); VER = res["data"]["id"]
print("Version", VER)

must("Sürüm bilgileri", *api("PATCH", f"/v1/appStoreVersions/{VER}", {"data": {"type": "appStoreVersions", "id": VER,
     "attributes": {"copyright": META["copyright"], "releaseType": "AFTER_APPROVAL", "versionString": META["version"]}}}))

# ---- App Info: kategori, ad, alt başlık, gizlilik ----
st, res = api("GET", f"/v1/apps/{APP_ID}/appInfos")
infos = res.get("data", [])
info = next((i for i in infos if i["attributes"].get("appStoreState") != "READY_FOR_SALE"), infos[0])
INFO = info["id"]
must("Kategori", *api("PATCH", f"/v1/appInfos/{INFO}", {"data": {"type": "appInfos", "id": INFO, "relationships": {
    "primaryCategory": {"data": {"type": "appCategories", "id": META["primaryCategory"]}},
    "secondaryCategory": {"data": {"type": "appCategories", "id": META["secondaryCategory"]}}}}}))

st, res = api("GET", f"/v1/appInfos/{INFO}/appInfoLocalizations")
info_locs = {l["attributes"]["locale"]: l["id"] for l in res.get("data", [])}
for loc, m in META["localizations"].items():
    attrs = {"name": m["name"], "subtitle": m["subtitle"], "privacyPolicyUrl": META["privacyPolicyUrl"]}
    if loc in info_locs:
        must(f"Uygulama bilgisi {loc}", *api("PATCH", f"/v1/appInfoLocalizations/{info_locs[loc]}",
             {"data": {"type": "appInfoLocalizations", "id": info_locs[loc], "attributes": attrs}}))
    else:
        must(f"Uygulama bilgisi {loc} (yeni)", *api("POST", "/v1/appInfoLocalizations", {"data": {"type": "appInfoLocalizations",
             "attributes": dict(attrs, locale=loc), "relationships": {"appInfo": {"data": {"type": "appInfos", "id": INFO}}}}}))

# ---- Yaş derecelendirmesi: tarayıcı yüzünden sınırsız web erişimi var, gerisi yok ----
st, res = api("GET", f"/v1/appInfos/{INFO}/ageRatingDeclaration")
if st == 200 and res.get("data"):
    AGE = res["data"]["id"]
    cur = res["data"]["attributes"]
    attrs = {}
    for k, v in cur.items():
        if isinstance(v, bool):
            attrs[k] = k == "unrestrictedWebAccess"
        elif isinstance(v, str) or v is None:
            if k in ("kidsAgeBand", "ageRatingOverride", "ageRatingOverrideV2", "koreaAgeRatingOverride", "developerAgeRatingInfoUrl", "gracRatingClassificationNumber"):
                continue
            attrs[k] = "NONE"
    for attempt in range(4):
        st, res = api("PATCH", f"/v1/ageRatingDeclarations/{AGE}",
                      {"data": {"type": "ageRatingDeclarations", "id": AGE, "attributes": attrs}})
        if st in (200, 201): break
        fixed = False
        for e in res.get("errors", []):
            ptr = e.get("source", {}).get("pointer", "")
            k = ptr.rsplit("/", 1)[-1]
            det = e.get("detail", "")
            if k in attrs and "BOOLEAN" in det: attrs[k] = False; fixed = True
            elif k in attrs and "STRING" in det: attrs[k] = "NONE"; fixed = True
            elif k in attrs: attrs.pop(k); fixed = True
        if not fixed: break
    must("Yaş derecelendirmesi", st, res)
    print("Sınırsız web erişimi:", (res.get("data") or {}).get("attributes", {}).get("unrestrictedWebAccess"))
    if os.environ.get("ONLY_AGE"):
        print(json.dumps(attrs, indent=1)); sys.exit(0)

# ---- Sürüm yerelleştirmeleri ve ekran görüntüleri ----
st, res = api("GET", f"/v1/appStoreVersions/{VER}/appStoreVersionLocalizations")
ver_locs = {l["attributes"]["locale"]: l["id"] for l in res.get("data", [])}
for loc, m in META["localizations"].items():
    attrs = {"description": m["description"], "keywords": m["keywords"], "promotionalText": m["promotionalText"],
             "supportUrl": META["supportUrl"], "marketingUrl": META["marketingUrl"]}
    if LIVE: attrs["whatsNew"] = m["whatsNew"]
    if loc in ver_locs:
        LID = ver_locs[loc]
        must(f"Açıklama {loc}", *api("PATCH", f"/v1/appStoreVersionLocalizations/{LID}",
             {"data": {"type": "appStoreVersionLocalizations", "id": LID, "attributes": attrs}}))
    else:
        st, res = api("POST", "/v1/appStoreVersionLocalizations", {"data": {"type": "appStoreVersionLocalizations",
             "attributes": dict(attrs, locale=loc), "relationships": {"appStoreVersion": {"data": {"type": "appStoreVersions", "id": VER}}}}})
        if not must(f"Açıklama {loc} (yeni)", st, res): continue
        LID = res["data"]["id"]

    shot_dir = os.path.join(ROOT, "appstore", "screenshots", loc)
    files = sorted(f for f in os.listdir(shot_dir) if f.endswith(".png")) if os.path.isdir(shot_dir) else []
    if not files:
        print("Ekran görüntüsü yok, atlandı:", loc); continue
    st, res = api("GET", f"/v1/appStoreVersionLocalizations/{LID}/appScreenshotSets")
    sset = next((s for s in res.get("data", []) if s["attributes"]["screenshotDisplayType"] == SHOT_TYPE), None)
    if sset:
        SID = sset["id"]
        st, res = api("GET", f"/v1/appScreenshotSets/{SID}/appScreenshots")
        for s in res.get("data", []):
            api("DELETE", f"/v1/appScreenshots/{s['id']}")
    else:
        st, res = api("POST", "/v1/appScreenshotSets", {"data": {"type": "appScreenshotSets",
             "attributes": {"screenshotDisplayType": SHOT_TYPE},
             "relationships": {"appStoreVersionLocalization": {"data": {"type": "appStoreVersionLocalizations", "id": LID}}}}})
        if not must(f"Görsel seti {loc}", st, res): continue
        SID = res["data"]["id"]
    for fn in files:
        path = os.path.join(shot_dir, fn)
        data = open(path, "rb").read()
        st, res = api("POST", "/v1/appScreenshots", {"data": {"type": "appScreenshots",
             "attributes": {"fileName": f"{loc}-{fn}", "fileSize": len(data)},
             "relationships": {"appScreenshotSet": {"data": {"type": "appScreenshotSets", "id": SID}}}}})
        if not must(f"Görsel ayır {loc}/{fn}", st, res): continue
        shot = res["data"]
        for op in shot["attributes"]["uploadOperations"]:
            chunk = data[op["offset"]: op["offset"] + op["length"]]
            r = urllib.request.Request(op["url"], data=chunk, method=op["method"])
            for h in op.get("requestHeaders", []): r.add_header(h["name"], h["value"])
            urllib.request.urlopen(r).read()
        must(f"Görsel yüklendi {loc}/{fn}", *api("PATCH", f"/v1/appScreenshots/{shot['id']}", {"data": {
             "type": "appScreenshots", "id": shot["id"],
             "attributes": {"uploaded": True, "sourceFileChecksum": hashlib.md5(data).hexdigest()}}}))

# ---- İnceleme iletişim bilgileri ----
rv = META["review"]
st, res = api("GET", f"/v1/appStoreVersions/{VER}/appStoreReviewDetail")
if st == 200 and res.get("data"):
    RID = res["data"]["id"]
    must("İnceleme bilgileri", *api("PATCH", f"/v1/appStoreReviewDetails/{RID}",
         {"data": {"type": "appStoreReviewDetails", "id": RID, "attributes": rv}}))
else:
    must("İnceleme bilgileri (yeni)", *api("POST", "/v1/appStoreReviewDetails", {"data": {"type": "appStoreReviewDetails",
         "attributes": rv, "relationships": {"appStoreVersion": {"data": {"type": "appStoreVersions", "id": VER}}}}}))

# ---- En son geçerli derleme ----
st, res = api("GET", f"/v1/builds?filter[app]={APP_ID}&filter[preReleaseVersion.version]={META['version']}&filter[processingState]=VALID&sort=-uploadedDate&limit=1")
if res.get("data"):
    B = res["data"][0]
    print("Derleme:", B["attributes"]["version"], B["attributes"].get("uploadedDate"))
    must("Derleme seçildi", *api("PATCH", f"/v1/appStoreVersions/{VER}/relationships/build",
         {"data": {"type": "builds", "id": B["id"]}}))
else:
    problems.append("Geçerli derleme bulunamadı")

# ---- Fiyat (metadata.json price_usd) ----
if LIVE or "price_usd" not in META:
    print("Fiyata dokunulmadı")
    print("\nSorunlar:" if problems else "\nTümü tamam", *problems, sep="\n- "); sys.exit(0)
st, res = api("GET", f"/v1/apps/{APP_ID}/appPricePoints?filter[territory]=USA&limit=200")
PRICE = float(META.get("price_usd", "0"))
free = None
while True:
    free = next((p for p in res.get("data", []) if abs(float(p["attributes"]["customerPrice"]) - PRICE) < 0.001), None)
    nxt = res.get("links", {}).get("next")
    if free or not nxt: break
    st, res = api("GET", nxt)
if free:
    must(f"Fiyat: {PRICE} USD", *api("POST", "/v1/appPriceSchedules", {
        "data": {"type": "appPriceSchedules", "relationships": {
            "app": {"data": {"type": "apps", "id": APP_ID}},
            "baseTerritory": {"data": {"type": "territories", "id": "USA"}},
            "manualPrices": {"data": [{"type": "appPrices", "id": "${p1}"}]}}},
        "included": [{"type": "appPrices", "id": "${p1}", "attributes": {"startDate": None},
                      "relationships": {"appPricePoint": {"data": {"type": "appPricePoints", "id": free["id"]}}}}]}))

print("\n=== Özet ===")
if problems:
    for p in problems: print("-", p)
else:
    print("Tümü tamam")
