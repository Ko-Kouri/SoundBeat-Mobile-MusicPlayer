#!/usr/bin/env bash
# Generates the native Android project, injects the MusicLibrary plugin,
# permissions and launcher icon, then syncs the web assets.
set -euo pipefail
cd "$(dirname "$0")"

npm install --no-audit --no-fund

# glisse UI bundle -> www/glisse-bridge.js + .css (a prebuilt copy is committed; if the build fails we keep it)
node glisse-bridge/build.mjs || echo "WARN: glisse bundle build failed, using the committed www/glisse-bridge.*"
[ -d android ] || npx cap add android

PKG_DIR=android/app/src/main/java/com/soundbeat/player
mkdir -p "$PKG_DIR"
cp android-overlay/java/*.java "$PKG_DIR/"
mkdir -p android/app/src/main/res && cp -r android-overlay/res/. android/app/src/main/res/

# --- permissions ---------------------------------------------------------
MANIFEST=android/app/src/main/AndroidManifest.xml
python3 - "$MANIFEST" <<'PY'
import sys, re
p = sys.argv[1]
s = open(p, encoding="utf-8").read()
perms = [
 '<uses-permission android:name="android.permission.READ_MEDIA_AUDIO" />',
 '<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" android:maxSdkVersion="32" />',
 '<uses-permission android:name="android.permission.WAKE_LOCK" />',
 '<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />',
 '<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />',
 '<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />',
 '<uses-permission android:name="android.permission.VIBRATE" />',
]
for line in perms:
    key = re.search(r'android:name="([^"]+)"', line).group(1)
    if key not in s:
        s = s.replace("<application", line + "\n    <application", 1)
svc = '<service android:name=".PlaybackService" android:exported="false" android:foregroundServiceType="mediaPlayback" />'
if "PlaybackService" not in s:
    s = s.replace("</application>", "    " + svc + "\n    </application>", 1)
for n, r in (("S","sb_widget_s"),("M","sb_widget_m"),("L","sb_widget_l")):
    if ".SBWidget$"+n not in s:
        s = s.replace("</application>", '    <receiver android:name=".SBWidget$%s" android:exported="false"><intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE" /></intent-filter><meta-data android:name="android.appwidget.provider" android:resource="@xml/%s" /></receiver>\n    </application>' % (n, r), 1)
if "MediaActionReceiver" not in s:
    s = s.replace("</application>", '    <receiver android:name=".MediaActionReceiver" android:exported="false"><intent-filter><action android:name="com.soundbeat.player.MEDIA_ACTION" /></intent-filter></receiver>\n    </application>', 1)
if "WidgetActionActivity" not in s:
    s = s.replace("</application>", '    <activity android:name=".WidgetActionActivity" android:exported="false" android:theme="@android:style/Theme.Translucent.NoTitleBar" android:excludeFromRecents="true" android:noHistory="true" android:taskAffinity="" />\n    </application>', 1)
s = s.replace('android:allowBackup="false"', 'android:allowBackup="true"')
open(p, "w", encoding="utf-8").write(s)
PY

# --- launcher icon (PNG, replaces the default adaptive icon) --------------
# Install Pillow in its own step (a fresh python process afterwards sees it).
# Ubuntu 24.04 runners need --break-system-packages.
python3 -c "import PIL" 2>/dev/null \
  || python3 -m pip install --break-system-packages pillow \
  || python3 -m pip install --user pillow \
  || python3 -m pip install pillow
python3 -c "import PIL; print('Pillow', PIL.__version__)"
python3 - <<'PY'
import os, shutil
from PIL import Image
res = "android/app/src/main/res"
src = Image.open("www/assets/icon.png").convert("RGBA")
sizes = {"mdpi":48,"hdpi":72,"xhdpi":96,"xxhdpi":144,"xxxhdpi":192}
for d, px in sizes.items():
    folder = os.path.join(res, "mipmap-" + d)
    os.makedirs(folder, exist_ok=True)
    im = src.resize((px, px), Image.LANCZOS)
    for n in ("ic_launcher.png", "ic_launcher_round.png", "ic_launcher_foreground.png"):
        im.save(os.path.join(folder, n))
# full-bleed adaptive icon: background = the logo's own edge colour, logo inset so it is never cropped
px = src.getpixel((6, 6))[:3]
os.makedirs(os.path.join(res, "values"), exist_ok=True)
open(os.path.join(res, "values", "sb_icon_bg.xml"), "w").write('<?xml version="1.0" encoding="utf-8"?><resources><color name="sb_icon_bg">#%02x%02x%02x</color></resources>' % px)
ad = '<?xml version="1.0" encoding="utf-8"?><adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android"><background android:drawable="@color/sb_icon_bg"/><foreground><inset android:drawable="@mipmap/ic_launcher_foreground" android:inset="16%"/></foreground></adaptive-icon>'
os.makedirs(os.path.join(res, "mipmap-anydpi-v26"), exist_ok=True)
for n in ("ic_launcher.xml", "ic_launcher_round.xml"):
    open(os.path.join(res, "mipmap-anydpi-v26", n), "w").write(ad)
PY

# --- release signing + version (needed for Myket / Google Play / any store) ---------
python3 - <<'PY'
import os, re
p = "android/app/build.gradle"
s = open(p, encoding="utf-8").read()
if "sbSigning" not in s:
    s = re.sub(r"versionCode\s+\d+", 'versionCode((System.getenv("SB_VERSION_CODE") ?: "1").toInteger())', s, 1)
    s = re.sub(r'versionName\s+"[^"]*"', 'versionName (System.getenv("SB_VERSION_NAME") ?: "4.6")', s, 1)
    signing = """
    // sbSigning: release key comes from environment variables (never stored in the repo)
    signingConfigs {
        release {
            if (System.getenv("SB_KEYSTORE")) {
                storeFile file(System.getenv("SB_KEYSTORE"))
                storePassword System.getenv("SB_STORE_PASS")
                keyAlias System.getenv("SB_KEY_ALIAS")
                keyPassword System.getenv("SB_KEY_PASS")
            }
        }
    }
"""
    # put signingConfig inside buildTypes { release { ... } } (not inside signingConfigs)
    m = re.search(r"buildTypes\s*\{\s*release\s*\{", s)
    line = '\n            if (System.getenv("SB_KEYSTORE")) { signingConfig signingConfigs.release }'
    s = s[:m.end()] + line + s[m.end():]
    s = s.replace("    buildTypes {", signing + "    buildTypes {", 1)
    open(p, "w", encoding="utf-8").write(s)
PY

npx cap sync android
echo "Android project ready in ./android"
