#!/usr/bin/env bash
# Builds, signs and, with --publish, publishes a release of this fork without GitHub Actions.
# Before a release: raise VERSION_NAME (…-material.N) and rewrite RELEASE_NOTES.md; commit and push.
#
# Usage, in a clean clone: ANDROID_HOME=… SIGNING_DIR=<release.p12 and password> buildScript/local_release.sh [--publish]
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:?}" "${SIGNING_DIR:?}"
export ANDROID_HOME ANDROID_NDK_HOME="$ANDROID_HOME/ndk/28.2.13676358"
root=$PWD
work=$root/build/local-release
mkdir -p "$work"
prop() { sed -n "s/^$1=//p" nb4a.properties | tr -d '\r[:space:]'; }
version=$(prop VERSION_NAME)
number=${version##*-material.}
[[ "$version" == *-material.* && "$number" =~ ^[0-9]+$ ]] || { echo "VERSION_NAME must end in -material.N"; exit 1; }
if [ "${1:-}" = --publish ]; then
    [ -z "$(git status --porcelain --untracked-files=no)" ] || { echo "Commit the changes first"; exit 1; }
fi

# shortcut: the transports come from the official release they have not changed since; build them from source
# (.github/actions/android-build) once this check fails.
base=rawline-${version%-material.*}
git diff --quiet "$base" HEAD -- scripts carriers core-patches native native-transports.lock.json transport-sources.lock.json \
    ':!scripts/build_psiphon.sh' || { echo "The transports changed since $base"; exit 1; }
[ "$(git show "$base:nb4a.properties" | grep QWDTT)" = "$(grep QWDTT nb4a.properties)" ] || { echo "qWDTT changed since $base"; exit 1; }
official=$work/official
if [ ! -d "$official/lib" ]; then
    gh release download "$base" -R ttrroyy/RawlineMobile -p '*-universal.apk' -D "$work" --clobber
    unzip -qo "$work"/*-universal.apk 'lib/*' 'assets/*' -d "$official"
fi
for abi in arm64-v8a armeabi-v7a x86_64; do
    mkdir -p "deployment/carriers/$abi"
    cp "$official/lib/$abi"/*.so "deployment/carriers/$abi/"
    rm "deployment/carriers/$abi/librawline.so"
    # The one helper that comes with its symbol table: 7 MB on the device.
    "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded "deployment/carriers/$abi/libaivpn.so"
done
for dir in carrier-licenses routeprofiles rule-sets sb-dashboard; do
    mkdir -p "app/src/main/assets/$dir"
    cp -r "$official/assets/$dir/." "app/src/main/assets/$dir/"
done
# Android draws emoji with its own font; the 6 MB copy in the dashboard is dropped with its references.
dashboard=app/src/main/assets/sb-dashboard
rm "$dashboard"/assets/noto-color-emoji-*.woff2
sed -i -E 's/@font-face\{[^}]*noto-color-emoji[^}]*\}//g' "$dashboard"/assets/*.css
sed -i -E 's/\{[^{}]*noto-color-emoji[^{}]*\},?//g' "$dashboard/sw.js"
if grep -rl noto-color-emoji "$dashboard"; then echo "The dashboard still refers to the emoji font"; exit 1; fi

if [ ! -x "$work/go/bin/go" ]; then curl -fsSL https://go.dev/dl/go1.27.2.linux-amd64.tar.gz | tar xz -C "$work"; fi
export GOPATH=$work/gopath GOCACHE=$work/gocache GOFLAGS=-modcacherw PATH=$work/go/bin:$work/gopath/bin:$PATH

if [ ! -s deployment/psiphon/x86_64/SHA256SUMS ]; then bash scripts/build_psiphon.sh; fi
for abi in arm64-v8a armeabi-v7a x86_64; do
    cp "deployment/psiphon/$abi/libpsiphon.so" "deployment/carriers/$abi/"
    cp "deployment/psiphon/$abi/Psiphon-LICENSE" "app/src/main/assets/carrier-licenses/$abi/"
    cp "deployment/psiphon/$abi/SOURCES.txt" "app/src/main/assets/carrier-licenses/$abi/Psiphon-SOURCES.txt"
done

# As .github/actions/rawline-core.
export GOTOOLCHAIN=go1.27.2
if [ ! -s app/libs/RawlineCore.aar ]; then
    core=$work/Rawline
    rm -rf "$core"
    git init -q "$core"
    git -C "$core" fetch -q --depth 1 https://github.com/ttrroyy/Rawline "$(prop THRONE_AAR_REF)"
    git -C "$core" checkout -q --detach FETCH_HEAD
    for script in prepare_mobile_core patch_mobile_trusttunnel patch_mobile_socks patch_mobile_xray_socks patch_mobile_obfs patch_mobile_warp; do
        python3 "scripts/$script.py" "$core/core"
    done
    go install github.com/sagernet/gomobile/cmd/gomobile@v0.1.13
    go install github.com/sagernet/gomobile/cmd/gobind@v0.1.13
    sed -i -e 's/ThroneCore.aar/RawlineCore.aar/g' -e 's/-javapkg=io.throneproj/-javapkg=app.rawline.core/g' \
        -e 's/-libname=throne/-libname=rawline/g' "$core/script/build_android.sh"
    tags=$(sed -n 's/^TAGS="\(.*\)"$/\1/p' "$core/script/build_android.sh")
    mkdir -p app/src/main/assets/schema
    (cd "$core/core" && CGO_ENABLED=0 go run -trimpath -ldflags=-checklinkname=0 -tags "$tags,with_purego" ./cmd/schemagen \
        -o "$root/app/src/main/assets/schema/sing-box.json")
    (cd "$core" && DEST="$root/app/libs" bash script/build_android.sh)
fi

SIGNING_STORE_PASSWORD=$(cat "$SIGNING_DIR/password")
SIGNING_KEYSTORE_B64=$(base64 -w0 "$SIGNING_DIR/release.p12")
export SIGNING_STORE_PASSWORD SIGNING_KEYSTORE_B64 SIGNING_KEY_ALIAS=release
UPDATE_SIGNER_SHA256=$(keytool -exportcert -keystore "$SIGNING_DIR/release.p12" -storepass:env SIGNING_STORE_PASSWORD -alias release | sha256sum | cut -d' ' -f1)
export UPDATE_SIGNER_SHA256 RAWLINE_BUILD=$number
python3 buildScript/test_release_metadata.py
python3 scripts/check_settings_keys.py
./gradlew app:testOssDebugUnitTest
# Every core packs an APK at once; the 4 GB of gradle.properties do not hold four of them.
./gradlew -Dorg.gradle.jvmargs="-Xmx16g -Dfile.encoding=UTF-8" app:assembleOssRelease
# 7-Zip packs the libraries tighter than Gradle: about 6 MB off each APK. The new contents need a new signature.
tools=$ANDROID_HOME/build-tools/35.0.1
for apk in "$PWD"/app/build/outputs/apk/oss/release/*.apk; do
    libs=$work/libs
    rm -rf "$libs"
    unzip -qo "$apk" 'lib/*' -d "$libs"
    7z d -tzip -bso0 -bsp0 "$apk" 'lib/*'
    (cd "$libs" && 7z a -tzip -mx=9 -bso0 -bsp0 "$apk" lib)
    "$tools/zipalign" -f -p 4 "$apk" "$work/aligned.apk"
    "$tools/apksigner" sign --ks "$SIGNING_DIR/release.p12" --ks-key-alias release --ks-pass env:SIGNING_STORE_PASSWORD \
        --out "$apk" "$work/aligned.apk"
    rm -f "$apk.idsig"
done
rm -rf app/build/signing dist
python3 buildScript/check_release_ssh.py app/build/outputs/apk/oss/release
python3 buildScript/release_assets.py app/build/outputs/apk/oss/release dist stable

if [ "${1:-}" = --publish ]; then
    GH_REPO=munrad/RawlineMobile TAG=rawline-$version TARGET=$(git rev-parse HEAD) RELEASE_NAME="Rawline Material $version" \
        python3 buildScript/publish_release.py
fi
