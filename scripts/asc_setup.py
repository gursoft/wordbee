#!/usr/bin/env python3
"""App Store Connect API ile:
1) com.gursoft.wordbee Bundle ID'sini yoksa kaydeder,
2) App Store Connect'te bu Bundle ID'ye bağlı uygulama kaydı olup olmadığını kontrol eder.
Ortam: ASC_KEY_ID, ASC_ISSUER_ID, ASC_KEY_PATH, BUNDLE_ID, APP_NAME
"""
import json, os, sys, time, urllib.request, urllib.error
import jwt  # PyJWT

KEY_ID = os.environ["ASC_KEY_ID"]
ISSUER = os.environ["ASC_ISSUER_ID"]
KEY = open(os.environ["ASC_KEY_PATH"]).read()
BUNDLE_ID = os.environ.get("BUNDLE_ID", "com.gursoft.wordbee")
APP_NAME = os.environ.get("APP_NAME", "WordBee")

def token():
    now = int(time.time())
    return jwt.encode({"iss": ISSUER, "iat": now, "exp": now + 1000, "aud": "appstoreconnect-v1"},
                      KEY, algorithm="ES256", headers={"kid": KEY_ID, "typ": "JWT"})

def call(method, path, body=None):
    req = urllib.request.Request("https://api.appstoreconnect.apple.com" + path, method=method,
                                 data=json.dumps(body).encode() if body else None)
    req.add_header("Authorization", "Bearer " + token())
    req.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(req) as r:
            return r.status, json.loads(r.read() or b"{}")
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read() or b"{}")

def register(identifier, name):
    st, res = call("GET", f"/v1/bundleIds?filter[identifier]={identifier}&limit=50")
    if st != 200:
        print("Bundle ID sorgusu başarısız:", st, json.dumps(res)[:800]); sys.exit(1)
    exact = [b for b in res.get("data", []) if b["attributes"]["identifier"] == identifier]
    if exact:
        print(f"Bundle ID zaten kayıtlı: {identifier} ({exact[0]['id']})"); return
    st, res = call("POST", "/v1/bundleIds", {"data": {"type": "bundleIds", "attributes": {
        "identifier": identifier, "name": name, "platform": "IOS"}}})
    if st not in (200, 201):
        print("Bundle ID kaydı başarısız:", st, json.dumps(res)[:800]); sys.exit(1)
    print(f"Bundle ID kaydedildi: {identifier} ({res['data']['id']})")

register(BUNDLE_ID, APP_NAME)
register(BUNDLE_ID + ".share", APP_NAME + " Share")

st, res = call("GET", f"/v1/apps?filter[bundleId]={BUNDLE_ID}")
apps = [a for a in res.get("data", []) if a["attributes"].get("bundleId") == BUNDLE_ID]
if apps:
    a = apps[0]
    print(f"App Store Connect uygulaması bulundu: {a['attributes']['name']} (Apple ID {a['id']})")
    with open(os.environ.get("GITHUB_OUTPUT", "/dev/null"), "a") as f:
        f.write("app_exists=true\n")
else:
    print("::warning::App Store Connect'te bu Bundle ID için uygulama kaydı yok. "
          "Yükleme için appstoreconnect.apple.com > Uygulamalar > + > Yeni Uygulama ile 'WordBee' kaydı oluşturun.")
    with open(os.environ.get("GITHUB_OUTPUT", "/dev/null"), "a") as f:
        f.write("app_exists=false\n")
