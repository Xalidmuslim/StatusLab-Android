import json
import pathlib
import time
import urllib.request

reports = pathlib.Path("security-reports")
packages = json.loads((reports / "runtime-dependencies.json").read_text())
if not packages:
    raise SystemExit("Empty dependency inventory")
findings = []
for i in range(0, len(packages), 100):
    batch = packages[i:i + 100]
    body = {"queries": [{"package": {"ecosystem": "Maven", "name": p["name"]},
                         "version": p["version"]} for p in batch]}
    req = urllib.request.Request("https://api.osv.dev/v1/querybatch",
                                 data=json.dumps(body).encode(),
                                 headers={"Content-Type": "application/json"})
    for attempt in range(3):
        try:
            with urllib.request.urlopen(req, timeout=60) as response:
                results = json.load(response)["results"]
            break
        except Exception:
            if attempt == 2:
                raise
            time.sleep(2 ** attempt)
    if len(results) != len(batch):
        raise SystemExit("OSV returned an incomplete batch")
    for p, r in zip(batch, results):
        if r.get("next_page_token"):
            raise SystemExit("OSV returned a paginated result; audit incomplete")
        for v in r.get("vulns", []):
            findings.append({**p, "id": v["id"]})
report = {"scanned": len(packages), "findings": findings,
          "scope": "resolved Maven runtime modules; advisory database coverage is limited"}
(reports / "osv.json").write_text(json.dumps(report, indent=2))
print(f"OSV: {len(packages)} modules, {len(findings)} advisory matches")
for finding in findings:
    print(finding)
if findings:
    raise SystemExit("Review reported dependency vulnerabilities before release")
