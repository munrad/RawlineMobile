#!/usr/bin/env bash
# Builds libpsiphon.so (CluvexStudio/psiphon-tunnel-core ConsoleClient) for Android ABIs.
set -euo pipefail

revision=83aa73b9b982e7421e00117f5b0c5aceb5dda452
ndk="${ANDROID_NDK_HOME:?ANDROID_NDK_HOME must be set}"
host_tag="linux-x86_64"
toolchain="$ndk/toolchains/llvm/prebuilt/$host_tag/bin"

# Psiphon's TLS mirrors crypto/tls structs: built with Go 1.27 it panics at start.
export GOTOOLCHAIN=go1.26.12
# The core never lets Psiphon use its in-proxy protocols (core/internal/psiphon/config.go); without them it is 5 MB smaller.
tags=PSIPHON_DISABLE_INPROXY

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

git init --quiet "$work/psiphon"
git -C "$work/psiphon" fetch --quiet --depth 1 https://github.com/CluvexStudio/psiphon-tunnel-core.git "$revision"
git -C "$work/psiphon" checkout --quiet FETCH_HEAD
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
