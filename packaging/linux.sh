#!/usr/bin/env bash
set -euo pipefail
version=$(sed -n 's|^  <version>\(.*\)</version>|\1|p' pom.xml)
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
native=(--name CassView --vendor 'Daniel Valdés López' --app-image "$image" --app-version "$version"
        --dest "$dist" --linux-shortcut --linux-package-name cassview --icon src/main/resources/cassview.png)
jpackage --type deb "${native[@]}" --linux-package-deps 'libxtst6, libxi6, libxrender1, libxext6, libfontconfig1, fonts-dejavu-core'
jpackage --type rpm "${native[@]}" --linux-package-deps 'libXtst, libXi, libXrender, libXext, fontconfig'
runtime=${APPIMAGE_RUNTIME:-$base/runtime-x86_64}
if [[ ! -f $runtime ]]; then
    curl -fsSL --retry 2 https://github.com/AppImage/type2-runtime/releases/download/continuous/runtime-x86_64 -o "$runtime"
fi
echo "617aa77314d57c8b8e4fae9c3f0b35af7b30d5529cb69e98f64f92510ed98a46  $runtime" | sha256sum -c -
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
