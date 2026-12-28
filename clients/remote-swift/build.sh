#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
app="build/Glance Remote.app"
mkdir -p "$app/Contents/MacOS" "$app/Contents/Resources"
cp Info.plist "$app/Contents/"
cp -R Resources/*.lproj "$app/Contents/Resources/"
xcrun swift Icon.swift
iconutil -c icns build/Glance.iconset -o "$app/Contents/Resources/Glance.icns"
xcrun swiftc -swift-version 5 -target "$(uname -m)-apple-macosx14.0" -O -parse-as-library \
    Sources/*.swift -o "$app/Contents/MacOS/GlanceRemote"
codesign --force --sign - --options runtime "$app"
codesign --verify --strict "$app"
