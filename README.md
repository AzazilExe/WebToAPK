# WebToAPK 1.78

Choose Icon memakai gambar lokal. Website Icon memakai rel=icon atau shortcut icon dengan sizes terbesar, lalu /favicon.ico. Rasio iframe lintas domain memakai atribut width dan height. Jika tidak tersedia, orientasi fullscreen memakai landscape. Cookie mengikuti sinkronisasi WebView.

Build via GitHub Actions atau bash build.sh dengan JDK 17, ANDROID_HOME (SDK 35, Build Tools 35.0.0), Python 3, ImageMagick, zip dan unzip. jsoup diunduh otomatis. Untuk offline, atur JSOUP_JAR. Simpan builder.p12 untuk pembaruan. APK hasil memakai Android Keystore.

URL HTTPS dan seluruh logika WebView ada di classes.dex. AndroidManifest.xml mendaftarkan aplikasi, izin dan metadata kompatibilitas GMS. resources.arsc hanya untuk ikon.

Ikon APK hasil memakai res/a.xml (adaptif), res/b.png (depan dan ikon lama) dan res/c.png (belakang). compact.py dijalankan saat membangun builder. Manifest memakai string UTF-8. Aktivitas web kini w.A. Buat ulang APK situs untuk menerapkan perubahan.

DEX memakai placeholder HTTPS sepanjang 11 byte untuk menyelaraskan data kelas. compact.py membuang metadata kompilasi R8 terakhir sebelum template disimpan.
