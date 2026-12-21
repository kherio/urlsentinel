UrlSentinel
===========
Xposed/LSPosed (Vector) module that removes link masking and tracking from URLs.

It is a fork of [CrappaLinks](https://github.com/GermainZ/CrappaLinks) by GermainZ.

Features
--------
- **Tracker cleaning** (new): strips tracking parameters (`utm_*`, `fbclid`, `gclid`, `msclkid`,
  `igshid`, YouTube/Spotify `si`, Amazon `ref=`/`pf_rd_*`, Google search `ved`/`ei`, ...) from
  - links you open (`ACTION_VIEW`),
  - URLs inside text you share (`ACTION_SEND`, including the chooser),
  - a single URL copied to the clipboard.

  Each of the three can be switched off in the module settings. Parameters that are kept are not
  re-encoded or reordered.
- **Unmasking**: replaces redirect wrappers (Facebook, Google, YouTube attribution links, ...)
  with the real destination.
- **Unshortening** (optional): follows shortened links (bit.ly, t.co, ...) to the real URL.

Changes from upstream
---------------------
- Package renamed to `com.kherio.urlsentinel`.
- Host matching is now exact-or-subdomain (before, `evilgoogle.com` matched `google.com`).
- Unmasked links can no longer change the scheme (`javascript:`, `intent:`, `file:` are ignored).
- No more double URL-decoding of the unmasked target.
- Null-host crashes fixed; the exported resolver activity only accepts http(s) URLs.

Testing the cleaner
-------------------
`TrackerCleaner` has no Android dependencies:

    javac -d /tmp/out src/com/kherio/urlsentinel/TrackerCleaner.java check/TrackerCleanerCheck.java
    java -cp /tmp/out TrackerCleanerCheck

Building
--------
GitHub Actions builds a debug APK on every push (artifact `UrlSentinel-debug`). Locally:
`gradle assembleDebug` (AGP 8.5, Gradle 8.14, JDK 17).

Status
------
It compiles, but it has not been run on a device yet. It uses the legacy Xposed API, which Vector
still supports. The manifest declares `xposedsharedprefs` so the settings can be read on recent
Android; `targetSdk` stays at 23 because the settings use `MODE_WORLD_READABLE`.

Credits
-------
Original module by GermainZ (see NOTICE). Uses [jsoup](http://jsoup.org/).
