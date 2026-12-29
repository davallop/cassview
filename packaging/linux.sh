#!/usr/bin/env bash
set -euo pipefail
version=$(python3 -c 'import xml.etree.ElementTree as ET; print(ET.parse("pom.xml").findtext("{*}version"))')
[[ $version =~ ^[0-9]+\.[0-9]+\.[0-9]+$ && $(uname -m) == x86_64 ]]
base=target/v$version
dist=$base/dist
mkdir -p "$dist"
java packaging/Notices.java "$base/app"
args=(--name CassView --input "$base/app" --main-jar cassview.jar --app-version "$version"
      --vendor 'Daniel Valdés López' --icon src/main/resources/cassview.png
      --add-modules java.se,jdk.unsupported,jdk.crypto.ec,jdk.naming.dns,jdk.security.auth,jdk.management,jdk.localedata)
jpackage --type app-image "${args[@]}" --dest "$base/linux"
image=$base/linux/CassView
java packaging/Notices.java "$image/lib/app" --verify
test -s "$image/lib/runtime/legal/java.base/LICENSE"
native=(--name CassView --vendor 'Daniel Valdés López' --app-image "$image" --app-version "$version"
        --dest "$dist" --linux-shortcut --linux-package-name cassview --icon src/main/resources/cassview.png)
jpackage --type deb "${native[@]}" --linux-package-deps 'libxtst6, libxi6, libxrender1, libxext6, libfontconfig1, fonts-dejavu-core, xdg-utils'
# xdg-desktop-menu expects these system directories even on a minimal OS.
# Ship them in the package so dpkg creates them before jpackage's postinst.
deb="$dist/cassview_${version}_amd64.deb"
stage=$(mktemp -d)
trap 'rm -rf -- "$stage"' EXIT
dpkg-deb --raw-extract "$deb" "$stage"
install -d -m 0755 "$stage/usr/share/desktop-directories" "$stage/usr/share/applications" "$stage/usr/share/icons/hicolor"
chmod 0755 "$stage"
dpkg-deb --root-owner-group -Zgzip -z3 --build "$stage" "$deb"
jpackage --type rpm "${native[@]}" --linux-package-deps 'libXtst, libXi, libXrender, libXext, fontconfig'
runtime=${APPIMAGE_RUNTIME:-$base/runtime-x86_64}
if [[ ! -f $runtime ]]; then
    curl -fsSL --retry 2 https://github.com/AppImage/type2-runtime/releases/download/continuous/runtime-x86_64 -o "$runtime"
fi
echo "617aa77314d57c8b8e4fae9c3f0b35af7b30d5529cb69e98f64f92510ed98a46  $runtime" | sha256sum -c -
install -Dm0644 packaging/appimage/LICENSE "$image/lib/app/third-party/appimage/LICENSE"
echo "aa154fc9070614bbe7921f89db11efd1dba7a1f3a41685958110e2230f9c0ca1  $image/lib/app/third-party/appimage/LICENSE" | sha256sum -c -
cp src/main/resources/cassview.png "$image/cassview.png"
cp "$image/cassview.png" "$image/.DirIcon"
cat > "$image/cassview.desktop" <<'DESKTOP'
[Desktop Entry]
Type=Application
Name=CassView
Exec=CassView
Icon=cassview
Categories=Development;Database;
DESKTOP
printf '%s\n' '#!/bin/sh' 'exec "$(dirname "$0")/bin/CassView" "$@"' > "$image/AppRun"
chmod +x "$image/AppRun"
out=$dist/CassView-$version-x86_64.AppImage

mksquashfs "$image" "$out" -offset "$(stat -c%s "$runtime")" -noappend -all-root -no-xattrs -processors 2 -no-progress
# mksquashfs -noappend can zero the region before the filesystem offset.
dd if="$runtime" of="$out" conv=notrunc status=none
cmp -n "$(stat -c%s "$runtime")" "$runtime" "$out"
chmod +x "$out"
(cd "$dist" && sha256sum ./*.deb ./*.rpm ./*.AppImage > SHA256SUMS-linux)
