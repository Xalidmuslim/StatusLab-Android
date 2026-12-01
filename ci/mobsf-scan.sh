#!/usr/bin/env bash
set -euo pipefail
apk="$1"
mkdir -p security-reports
image=opensecurity/mobile-security-framework-mobsf:v4.6.9
export MOBSF_API_KEY="$(openssl rand -hex 32)"
echo "::add-mask::$MOBSF_API_KEY"
docker pull "$image"
docker image inspect "$image" --format '{{json .RepoDigests}}' > security-reports/mobsf-image.json
docker run -d --rm --name statuslab-mobsf -p 127.0.0.1:8000:8000 -e MOBSF_API_KEY -e MOBSF_VT_UPLOAD=0 -e MOBSF_DOMAIN_MALWARE_SCAN=0 "$image" >/dev/null
trap 'docker rm -f statuslab-mobsf >/dev/null 2>&1 || true' EXIT
base=http://127.0.0.1:8000/api/v1
header="X-Mobsf-Api-Key: $MOBSF_API_KEY"
ready=false
for attempt in $(seq 1 60); do
  if curl -fsS --max-time 5 -H "$header" "$base/scans" >/dev/null 2>&1; then ready=true; break; fi
  sleep 5
done
test "$ready" = true
curl -fsS --max-time 120 -H "$header" -F "file=@$apk" "$base/upload" > security-reports/mobsf-upload.json
hash="$(jq -er '.hash' security-reports/mobsf-upload.json)"
curl -fsS --max-time 900 -H "$header" --data-urlencode "hash=$hash" "$base/scan" > security-reports/mobsf-scan.json
jq -e 'has("error")|not' security-reports/mobsf-scan.json >/dev/null
curl -fsS --max-time 120 -H "$header" --data-urlencode "hash=$hash" "$base/report_json" > security-reports/mobsf-report.json
jq -e 'type=="object" and (has("error")|not) and (has("manifest_analysis") or has("code_analysis"))' security-reports/mobsf-report.json >/dev/null
echo "MobSF static report generated. Review findings; a successful scan is not a security certification."
