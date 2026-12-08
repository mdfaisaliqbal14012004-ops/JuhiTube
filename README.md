# JuhiTube — Social Media Video & Photo Downloader (Android)

[![Build APK](../../actions/workflows/build-apk.yml/badge.svg)](../../actions/workflows/build-apk.yml)

**Get the APK:** open the **Actions** tab → latest *Build APK* run → download **JuhiTube-debug-apk** under *Artifacts*.

---

# Instagram Video Downkit (Android starter)

A no-API-key Android Studio starter written in Java + XML. It accepts Instagram links shared from other apps, supports paste, validates supported Instagram post/Reel URLs, and tries to find a publicly exposed video URL in the page's Open Graph metadata. If a direct URL is available, Android DownloadManager saves it to the public Downloads folder.

## Important limitations

- This is not an official Instagram downloader and does not use Instagram's private APIs.
- Instagram frequently requires authentication, rate-limits requests, or omits direct media URLs from public HTML. In those cases the app reports that it cannot retrieve the media.
- It cannot download private-account content, bypass login/access controls, or guarantee support for every Reel, photo, or carousel.
- The current starter resolves public video metadata only; it does not yet implement photo/carousel extraction or a local download-history screen.
- Only save media you own or have permission to download. Respect creators' rights and Instagram's terms.

## Open in Android Studio

1. Open Android Studio and choose **Open**.
2. Select this `InstagramVideoDownkit` folder.
3. Allow Gradle sync to finish (Android Gradle Plugin 8.6.1; JDK 17).
4. Connect an Android phone with USB debugging enabled, or start an emulator.
5. Press **Run**. Share an Instagram link to **Instagram Video Downkit**, or paste a link into the app.

## Tests

Run `./gradlew test` after adding the Gradle wrapper, or run the `InstagramLinkTest` class from Android Studio. The included unit tests cover accepted/rejected link formats.

## No keys or accounts

No API key, Firebase project, Instagram password, or sign-in is required.

## UI theme update

The app now uses a blue-accented, clean interface with both Light and Dark themes. Tap the sun/moon control in the top-right corner to switch themes; the choice is saved locally on the device. The interface is built with native Android Java and XML resources and does not add API keys, Firebase, or paid SDK dependencies.

The UI includes the home downloader card, paste/fetch actions, media-type quick-access tiles, a downloads information panel, and a bottom navigation visual. The Downloads and Settings destinations are currently presentation-only; their functional screens are not implemented yet.

## Media preview and photo/carousel metadata update

The preview flow now reads public Open Graph metadata exposed in the post HTML. It displays the post title, a thumbnail when an `og:image` URL is exposed, whether a video URL is available, and the number of unique public image URLs found. The user can download the primary available item or all exposed items (video plus unique images) into the Android Downloads folder. This can support some photo posts and carousels when Instagram exposes multiple `og:image` tags.

This remains best-effort metadata parsing, not a guaranteed Instagram media extraction method. Instagram often serves login pages, blocks automated requests, or exposes only a cover image rather than all carousel items. No private endpoints, login cookies, API keys, or access-control bypasses are used. A preview card is metadata/thumbnail-based; it is not a full interactive carousel viewer.

### Metadata parser checks

The parser was checked for video URL extraction, title HTML-entity decoding, multiple image URL collection, duplicate removal, and rejection of non-HTTP(S) media URLs. Android XML resources were also parsed successfully. A full APK build has not been verified in this environment because an Android SDK/Gradle build toolchain is not available here.


## Download engine (fast in-app downloader)
- Downloads no longer go through Android's system DownloadManager. That service queued jobs, was throttled on some phones (Xiaomi, Realme, Vivo…) and, on any network hiccup, silently paused a download for 30 s, 1 min, 2 min… before retrying — which is why progress used to appear and then the file arrived only much later.
- `ChunkedDownloader` starts the transfer immediately, uses up to 4 parallel byte-range connections when the server supports them, resumes a dropped connection from the last byte after a short delay, and fails fast with a clear message for expired links (HTTP 403/404/410).
- `DownloadService` (foreground service, `dataSync` type) keeps downloads running if the user leaves the app and shows one progress notification plus a "saved" notification that opens the file.
- Files are saved to the public **Downloads** folder (MediaStore on Android 10+, the Downloads directory + media scan on Android 6–9).
- `DownloadJobStore` keeps job state in memory (persisted on state changes), so the home status line and the Downloads tab update every 0.7 s without querying a system service on the main thread. Failures and completion are always shown — the status text can no longer freeze on an old percentage.
- Downloads recorded by older app versions (DownloadManager ids) still appear in history.

## Faster link checking
- The four Instagram lookups (browser page, link-preview page, embed page, JSON endpoint) now run in parallel with shorter timeouts; the first result containing a video wins. Before, they ran one after another and a photo post always waited for all four.

## Downloads tab performance
- Thumbnails that fail to load (expired Instagram links) are remembered and not requested again on every refresh; thumbnail loading uses its own small thread pool.
- The list is only rebuilt when something visible changed.

## Settings screen
- The Settings tab now opens a working settings screen.
- Appearance can be switched between light and dark themes; the selection is saved locally and applied after recreation.
- Clear download history asks for confirmation and removes only Downkit's tracking records. It does not delete files in the public Downloads folder or cancel Android DownloadManager transfers.
- The About section identifies the app as an independent project and explains its public-media-only limitation.
