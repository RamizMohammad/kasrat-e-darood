# Ads, kept for the update after 3.2

Finished but not in the app: version 3.2 has no ads and no ads library. Not part of the build.

- `files/` new files, at the places they go back to
- `edits.patch` the lines in the other files

To put it back, from the project's root:

```bash
cp -R later/ads/files/. .
patch -p1 --dry-run < later/ads/edits.patch    # says so if a file has changed too much since
patch -p1 < later/ads/edits.patch
```

The server's part (`/ads/policy`, `/ads/reports`) is already there and says "no" (`ADS_ENABLED=false`).
What has to be done in AdMob and Play Console: "Ads" in the server's `RELEASE.md`.
Also then: "No adverts." out of `playstore/store-listing/full-description.txt`.
