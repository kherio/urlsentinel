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

Status
------
The Android module itself has not been built or tested on a device yet. It uses the legacy Xposed
API; the manifest declares `xposedsharedprefs` so the settings can be read on recent Android.

Credits
-------
Original module by GermainZ (see NOTICE). Uses [jsoup](http://jsoup.org/).
