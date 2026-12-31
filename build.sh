#!/bin/bash
set -eu
cd "$(dirname "$0")"
sdk="${ANDROID_HOME:-}"
bt="${BT:-$sdk/build-tools/35.0.0}"
jar="${JAR:-$sdk/platforms/android-35/android.jar}"
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
mkdir "$out/assets"
echo '-keep class w.A { public <init>(); }
-repackageclasses ""
-renamesourcefileattribute V' > "$out/web.pro"
echo '-keep class com.webtoapk.Builder { public <init>(); }
-keepclassmembers,allowobfuscation,allowshrinking class com.webtoapk.Apk { static *** join(...); static *** field(...); static *** record(...); static *** le32(...); }
-repackageclasses ""
-renamesourcefileattribute V' > "$out/app.pro"
compiler=(javac --release 8)
if [ -n "${ECJ:-}" ]; then compiler=(java -jar "$ECJ" -8); fi
for src in web app; do
	dir="$out/$src"
	res="$dir-res"
	files=("$src"/*.java)
	png="$res/mipmap-nodpi"
	mkdir -p "$dir" "$png" "$res/values" "$res/values-nodpi" "$res/mipmap-anydpi-v26"
	cp bg.png "$png/c.png"
	if [ "$src" = web ]; then
		cp "$png/c.png" "$png/b.png"
	else
		cp theme.xml "$res/values/"
		cp globe.xml "$png/b.xml"
	fi
	cp launcher.xml "$res/mipmap-anydpi-v26/a.xml"
	echo '<resources><item type="mipmap" name="a">@mipmap/b</item></resources>' > "$res/values-nodpi/legacy.xml"
	"$bt/aapt2" compile --dir "$res" -o "$res.zip"
	"$bt/aapt2" link --no-compile-sdk-metadata -I "$jar" --manifest "$src/AndroidManifest.xml" "$res.zip" -o "$dir.zip"
	if [ "$src" = app ]; then
		unzip -q "$dir.zip" -d "$out/pack"
		python3 assets.py "$out"
		files+=("$out/Assets.java")
	fi
	"${compiler[@]}" -g:none -proc:none -cp "$jar" -d "$dir" "${files[@]}"
	java -cp "$bt/lib/d8.jar" com.android.tools.r8.R8 --thread-count 4 --min-api 24 --lib "$jar" --pg-conf "$dir.pro" --output "$dir" $(find "$dir" -name "*.class")
	if [ "$src" = web ]; then
		asset() { unzip -p "$dir.zip" "$1" > "$out/assets/$2"; }
		asset AndroidManifest.xml manifest.xml
		asset resources.arsc table.arsc
		asset res/mipmap-anydpi-v26/a.xml launcher.xml
		asset res/mipmap-nodpi-v4/c.png bg.png
		cp "$out/web/classes.dex" "$out/assets/web.dex"
		python3 dex.py "$out/assets/web.dex"
	else
		python3 dex.py "$out/app/classes.dex"
		(cd "$out/pack"; cp ../app/classes.dex .
		 zip -0Xq ../stored.zip AndroidManifest.xml assets/* classes.dex resources.arsc)
		"$bt/zipalign" 4 "$out/stored.zip" "$out/aligned.apk"
		if [ ! -e builder.p12 ]; then
			keytool -genkeypair -keystore builder.p12 -storepass android -alias builder -dname "CN=WebToAPK" -keyalg RSA -validity 10000
		fi
		signer="$bt/lib/apksigner.jar"
		if [ -n "${ECJ:-}" ]; then
			java -jar "$ECJ" -17 -proc:none -cp "$signer" -d "$out" Sign.java
		else
			javac --release 17 -cp "$signer" -d "$out" Sign.java
		fi
		java -cp "$out:$signer" Sign "$out/aligned.apk"
		"$bt/apksigner" verify --verbose WebToAPK.apk
	fi
done
