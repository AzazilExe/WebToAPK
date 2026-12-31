#!/bin/bash
set -eu
cd "$(dirname "$0")"
sdk="${ANDROID_HOME:-}"
bt="${BT:-$sdk/build-tools/35.0.0}"
jar="${JAR:-$sdk/platforms/android-35/android.jar}"
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
mkdir "$out/assets"
dependency() {
	if [ -n "$1" ]; then
		cp "$1" "$out/$2"
	else
		python3 -c 'import urllib.request,sys; urllib.request.urlretrieve(sys.argv[1],sys.argv[2])' "$3" "$out/$2"
	fi
	echo "$4  $out/$2" | sha256sum -c -
}
dependency "${JSOUP_JAR:-}" jsoup.jar https://repo.maven.apache.org/maven2/org/jsoup/jsoup/1.18.3/jsoup-1.18.3.jar 5be1ccd3228ae5fd6eed1bd6d827bac2bc65b91c20e9957d16ea65f739f15302
echo '-keep class w.A { public <init>(); }
-repackageclasses ""
-renamesourcefileattribute V' > "$out/web.pro"
echo '-keep class com.webtoapk.Builder { public <init>(); }
-keepclassmembers enum org.jsoup.** { public static **[] values(); public static ** valueOf(java.lang.String); }
-dontwarn org.jspecify.annotations.**
-dontwarn javax.annotation.**' > "$out/app.pro"
compiler=(javac --release 8)
if [ -n "${ECJ:-}" ]; then compiler=(java -jar "$ECJ" -8); fi
for src in web app; do
	dir="$out/$src"
	res="$dir-res"
	files=("$src"/*.java)
	png="$res/mipmap-nodpi"
	mkdir -p "$dir" "$png" "$res/values" "$res/values-nodpi" "$res/mipmap-anydpi-v26"
	convert -size 1x1 xc:"#1a1b20" -depth 8 -strip "$png/c.png"
	if [ "$src" = web ]; then
		inset=16
		libs=()
		assets=()
		cp "$png/c.png" "$png/b.png"
	else
		inset=6
		cp theme.xml "$res/values/"
		libs=("$out/jsoup.jar")
		assets=(-A "$out/assets")
		convert -size 768x768 xc:none -fill none -stroke '#B8C6EE' -strokewidth 40 \
		  -draw "translate 384,384 circle 0,0 240,0 path 'M0,-240 C-160,-128 -160,128 0,240 C160,128 160,-128 0,-240 M-224,-80H224 M-224,80H224'" \
		  -resize 192x192 -depth 8 -strip "$png/b.png"
	fi
	sed "s/INSET/$inset/" launcher.xml > "$res/mipmap-anydpi-v26/a.xml"
	echo '<resources><item type="mipmap" name="a">@mipmap/b</item></resources>' > "$res/values-nodpi/legacy.xml"
	"$bt/aapt2" compile --dir "$res" -o "$res.zip"
	"$bt/aapt2" link --no-compile-sdk-metadata -I "$jar" --manifest "$src/AndroidManifest.xml" "$res.zip" "${assets[@]}" -o "$dir.zip"
	"${compiler[@]}" -g:none -proc:none -cp "$jar:${libs[0]:-$jar}" -d "$dir" "${files[@]}"
	java -cp "$bt/lib/d8.jar" com.android.tools.r8.R8 --thread-count 4 --min-api 24 --lib "$jar" --pg-conf "$dir.pro" --output "$dir" $(find "$dir" -name "*.class") "${libs[@]}"
	if [ "$src" = web ]; then
		wc -c "$dir/classes.dex"
		asset() { unzip -p "$dir.zip" "$1" > "$out/assets/$2"; }
		asset AndroidManifest.xml icon.bin
		asset resources.arsc table.bin
		asset res/mipmap-anydpi-v26/a.xml launcher.bin
		asset res/mipmap-nodpi-v4/c.png bg.png
		cp "$out/web/classes.dex" "$out/assets/web.bin"
		python3 compact.py "$out/assets/table.bin"
	else
		(cd "$out"; unzip -q app.zip -d pack; cp app/classes.dex pack/
		 cd pack; zip -0XqrD ../stored.zip .)
		"$bt/zipalign" 4 "$out/stored.zip" "$out/aligned.apk"
		if [ ! -e builder.p12 ]; then
			keytool -genkeypair -keystore builder.p12 -storepass android -alias builder -dname "CN=WebToAPK" -keyalg RSA -validity 10000
		fi
		"$bt/apksigner" sign --v1-signing-enabled false --ks builder.p12 --ks-pass pass:android --out WebToAPK.apk "$out/aligned.apk"
		"$bt/apksigner" verify --verbose WebToAPK.apk
	fi
done
