#!/usr/bin/env bash
# Builds libpsiphon.so (CluvexStudio/psiphon-tunnel-core ConsoleClient) for Android ABIs.
set -euo pipefail

revision=83aa73b9b982e7421e00117f5b0c5aceb5dda452
ndk="${ANDROID_NDK_HOME:?ANDROID_NDK_HOME must be set}"
host_tag="linux-x86_64"
toolchain="$ndk/toolchains/llvm/prebuilt/$host_tag/bin"

# The core never lets Psiphon use its in-proxy protocols (core/internal/psiphon/config.go); without them it is 5 MB smaller.
tags=PSIPHON_DISABLE_INPROXY

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

git init --quiet "$work/psiphon"
git -C "$work/psiphon" fetch --quiet --depth 1 https://github.com/CluvexStudio/psiphon-tunnel-core.git "$revision"
git -C "$work/psiphon" checkout --quiet FETCH_HEAD

# Go 1.27 added LocalCertificate [][]byte to crypto/tls.ConnectionState; psiphon-tls asserts exact struct match in init().
if go version | grep -Eq 'go1\.(2[7-9]|[3-9][0-9])'; then
    python3 - "$work/psiphon/vendor/github.com/Psiphon-Labs/psiphon-tls/common.go" <<'PY'
import sys
from pathlib import Path
p = Path(sys.argv[1])
text = p.read_text(encoding="utf-8")
if "LocalCertificate [][]byte" not in text:
    anchor = "\tHelloRetryRequest bool\n\n\t// ekm is a closure exposed via ExportKeyingMaterial.\n"
    assert text.count(anchor) == 1, "psiphon-tls ConnectionState anchor changed"
    p.write_text(text.replace(anchor, "\tHelloRetryRequest bool\n\n\tLocalCertificate [][]byte\n\n\t// ekm is a closure exposed via ExportKeyingMaterial.\n", 1), encoding="utf-8", newline="\n")
PY
fi
(cd "$work/psiphon" && CGO_ENABLED=0 go run -mod=vendor -tags "$tags" -ldflags -checklinkname=0 ./ConsoleClient -version)

build_abi() {
    local abi="$1" goarch="$2" goarm="$3" cc="$4"
    local out="deployment/psiphon/$abi"
    mkdir -p "$out"
    (
        cd "$work/psiphon"
        export GOOS=android GOARCH="$goarch" GOARM="$goarm" CGO_ENABLED=1 GOFLAGS=-mod=vendor CC="$cc"
        go build -buildmode=pie -trimpath -tags "$tags" -ldflags "-s -w -checklinkname=0" -o "$OLDPWD/$out/libpsiphon.so" ./ConsoleClient
    )
    if [ -f "$work/psiphon/LICENSE" ]; then
        cp "$work/psiphon/LICENSE" "$out/Psiphon-LICENSE"
    fi
    printf '%s\n' 'Original source: https://github.com/CluvexStudio/psiphon-tunnel-core' "Revision: $revision" > "$out/SOURCES.txt"
    (cd "$out" && sha256sum libpsiphon.so > SHA256SUMS)
    ls -lh "$out/libpsiphon.so"
}

build_abi arm64-v8a   arm64 "" "$toolchain/aarch64-linux-android21-clang"
build_abi armeabi-v7a arm   7  "$toolchain/armv7a-linux-androideabi21-clang"
build_abi x86_64      amd64 "" "$toolchain/x86_64-linux-android21-clang"
