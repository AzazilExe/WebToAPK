# WebToAPK

WebToAPK turns an HTTPS website into an installable Android app. Enter a name and a URL, then choose an icon. WebToAPK builds and signs the APK on your device.

The generated app opens the live website in Android WebView. Changes to the website appear without rebuilding the APK. You still need an internet connection to load online content.

## Create an APK

1. Enter the app **Name** as you want it to appear on your home screen.
2. Enter the website **URL**. For example, `example.com/news` becomes `https://example.com/news`.
3. Tap **Choose Icon** to select an image from your device, or **Website Icon** to use the site's icon. Either option starts the build once the image is ready.
4. On Android 10 or later, open **Downloads** to find the APK. On earlier versions, choose where to save it when prompted.

WebToAPK creates an adaptive launcher icon. **Website Icon** looks for `rel="icon"` and `rel="shortcut icon"` links, prioritizes the largest declared size, and tries `/favicon.ico` if needed. If the site blocks the request, use **Choose Icon**.

## Using the generated app

- Pull down at the top of a page to refresh. Pinch to zoom.
- Press **Back** to exit fullscreen, return to the previous page, or close the app when there is no page history.
- Fullscreen video switches to landscape when its width exceeds 1.1 times its height. Square and near-square videos stay in portrait. For embedded players that hide the video dimensions, the app uses the frame dimensions and defaults to landscape if those are unavailable.
- JavaScript and DOM storage are enabled. WebView keeps cookies and local data according to the site's storage settings.
- The status and navigation bars are black during normal browsing.

## Navigation limits

The app restricts top-level navigation to HTTPS pages on the original host and port. Embedded content can load from other hosts. A sign-in or payment flow that redirects to a different host may be blocked, even if it uses a subdomain of the same site.

WebToAPK derives the Android package name from the hostname. Two URLs such as `example.com/news` and `example.com/shop` share a package name, so Android treats them as the same app.

## Upgrading from 1.79

Version 1.80 uses the Android package name `com.webtoapk`. Android installs it alongside the previous builder. The new builder has its own signing key. Keep the previous builder installed if you need to update apps it signed without losing their local data.
