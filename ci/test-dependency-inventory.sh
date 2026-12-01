#!/usr/bin/env bash
set -euo pipefail
init="$(cd "$(dirname "$0")" && pwd)/dependency-inventory.gradle"
fixture="$(mktemp -d)"
trap 'rm -rf "$fixture"' EXIT
mkdir -p "$fixture/app" "$fixture/repo/local/fixture/available/1.0"
printf "rootProject.name = 'inventory-test'\ninclude ':app'\n" > "$fixture/settings.gradle"
cat > "$fixture/repo/local/fixture/available/1.0/available-1.0.pom" <<'EOF'
<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion><groupId>local.fixture</groupId><artifactId>available</artifactId><version>1.0</version></project>
EOF
python3 - "$fixture/repo/local/fixture/available/1.0/available-1.0.jar" <<'PY'
import sys, zipfile
with zipfile.ZipFile(sys.argv[1], "w") as jar:
    jar.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\n")
PY
cat > "$fixture/app/build.gradle" <<'EOF'
repositories { maven { url = rootProject.file('repo').toURI() } }
configurations { releaseRuntimeClasspath }
dependencies { releaseRuntimeClasspath 'local.fixture:available:1.0' }
if (project.hasProperty('missingModule')) {
    dependencies { releaseRuntimeClasspath 'local.fixture:missing:1.0' }
}
EOF
gradle --offline --no-daemon -p "$fixture" -I "$init" :app:writeRuntimeInventory
python3 - "$fixture/security-reports/runtime-dependencies.json" <<'PY'
import json, sys
assert json.load(open(sys.argv[1])) == [{"name": "local.fixture:available", "version": "1.0"}]
PY
rm -f "$fixture/security-reports/runtime-dependencies.json"
if gradle --offline --no-daemon -p "$fixture" -I "$init" -PmissingModule :app:writeRuntimeInventory > "$fixture/missing.log" 2>&1; then
    cat "$fixture/missing.log"
    echo 'ERROR: unresolved dependency was silently omitted'
    exit 1
fi
grep -F 'Unresolved runtime dependencies' "$fixture/missing.log"
test ! -e "$fixture/security-reports/runtime-dependencies.json"
echo 'Inventory regression passed: resolved module included, missing module rejected'
