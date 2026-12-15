#!/usr/bin/env bash
# Make the package for a Windows PC without internet: var/windows/tanio-windows-pack.zip
# It contains the Maven libraries, Lombok and the committed code. Guide: docs/backend/windows-eclipse.md
#   windows-pack.sh          everything (about 200 MB), needed once and after every new library
#   windows-pack.sh code     only the code: var/windows/tanio-code.bundle, for later updates
set -euo pipefail
. "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/env.sh"
OUT="$TANIO_HOME/var/windows"; mkdir -p "$OUT"
[ -z "$(git -C "$TANIO_HOME" status --porcelain)" ] || echo "NOTE: there are changes that aren't committed. They are not in the package."
git -C "$TANIO_HOME" bundle create -q "$OUT/tanio-code.bundle" main
echo "$OUT/tanio-code.bundle ($(git -C "$TANIO_HOME" log -1 --format='%h %s' main))"
[ "${1:-}" = code ] && exit 0
python3 -I - "$TANIO_M2_REPO" "$TANIO_HOME/env/maven/settings.xml" "$OUT" <<'PY'
import os, sys, zipfile
repo, settings, out = sys.argv[1:4]
readme = "\r\n".join([
    "Package for developing tanio on Windows without internet",
    "",
    "1. Copy the folder .m2 into your user folder, so that this exists:",
    "     C:\\Users\\<you>\\.m2\\settings.xml",
    "     C:\\Users\\<you>\\.m2\\repository",
    "   If you already have a settings.xml there, make a copy of it first.",
    "2. Close Eclipse. Double-click lombok.jar, choose your Eclipse folder, then Install / Update.",
    "3. Get the code:  git clone -b main tanio-code.bundle C:\\work\\tanio-simulation",
    "4. Go on with C:\\work\\tanio-simulation\\docs\\backend\\windows-eclipse.md",
    ""])
files = 0
with zipfile.ZipFile(os.path.join(out, "tanio-windows-pack.zip"), "w", zipfile.ZIP_DEFLATED) as z:
    z.writestr("README.txt", readme)
    z.write(settings, ".m2/settings.xml")
    z.write(os.path.join(repo, "org/projectlombok/lombok/1.18.30/lombok-1.18.30.jar"), "lombok.jar")
    z.write(os.path.join(out, "tanio-code.bundle"), "tanio-code.bundle")
    for folder, _, names in os.walk(repo):
        inside = os.path.relpath(folder, repo)
        if inside == "io/tanio" or inside.startswith("io/tanio/"):
            continue  # our own builds
        for name in sorted(names):
            if name.endswith(".lastUpdated"):
                continue  # notes about failed downloads
            z.write(os.path.join(folder, name), ".m2/repository/" + os.path.normpath(os.path.join(inside, name)))
            files += 1
print(os.path.join(out, "tanio-windows-pack.zip"), round(os.path.getsize(os.path.join(out, "tanio-windows-pack.zip")) / 1e6), "MB,", files, "library files")
PY
