#!/usr/bin/env bash
# The C# client library (docs/backend/csharp-client.md): make, build and test it on the dev server, offline, with the .NET SDK
# in tools/dotnet and the two packages of .NET Standard in tools/nuget. Unity doesn't need any of this: it compiles the .cs
# files itself.
#   env/client.sh gen          make client/Tanio.Client/Api/Generated/*.cs from client/api/*.json
#   env/client.sh test         build and run every test that needs no server; compile client/unity against Unity stubs
#   env/client.sh live [URL]   the same, and the tests against the running dev servers (default http://127.0.0.1:8080, nginx)
#   env/client.sh pack         client/dist: Tanio.Client.dll (+ .pdb and .xml) and unity/*.cs, for Assets/Plugins/Tanio in Unity
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
export DOTNET_ROOT=$root/tools/dotnet NUGET_PACKAGES=$root/tools/nuget
export DOTNET_CLI_TELEMETRY_OPTOUT=1 DOTNET_NOLOGO=1 DOTNET_SKIP_FIRST_TIME_EXPERIENCE=1 DOTNET_CLI_HOME=$root/var/dotnet-home
dotnet=$DOTNET_ROOT/dotnet
[ -x "$dotnet" ] || { echo "no .NET SDK in tools/dotnet (docs/backend/csharp-client.md, section 2)" >&2; exit 1; }
cd "$root/client"

case "${1:-}" in
    gen)
        python3 tools/gen_api.py ;;
    test)
        python3 tools/gen_api.py --check
        "$dotnet" build Tanio.Unity.Check -c Release --nologo -v q
        "$dotnet" run --project Tanio.Client.Tests -c Release -- ;;
    live)
        python3 tools/gen_api.py --check
        "$dotnet" build Tanio.Unity.Check -c Release --nologo -v q
        "$dotnet" run --project Tanio.Client.Tests -c Release -- --live "${2:-http://127.0.0.1:8080}" ;;
    pack)
        python3 tools/gen_api.py --check
        "$dotnet" build Tanio.Unity.Check -c Release --nologo -v q
        "$dotnet" build Tanio.Client -c Release -o "$root/client/dist" --nologo -v q
        rm -f "$root/client/dist/Tanio.Client.deps.json" # for dotnet, not for Unity
        mkdir -p "$root/client/dist/unity"
        cp unity/*.cs "$root/client/dist/unity/"
        ls -l "$root/client/dist" "$root/client/dist/unity" ;;
    *)
        sed -n '2,10p' "$0" | sed 's/^# \{0,1\}//'
        exit 2 ;;
esac
