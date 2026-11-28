# Offline game packs - how it works

## Rule (decided)
- A game NOT downloaded still plays online (needs internet) exactly as before.
- After the user played a game 3 times in total (games.json root: "autoDownloadAfter", default 3),
  its pack downloads in the background on any internet (Wi-Fi or mobile data), only if Settings > Auto download is ON.
- Installed packs update themselves when games.json has a higher pack "version".
- Total size limit 500 MB (root "packCapMb"). When full, the least recently played pack is removed.
- A pack bigger than 150 MB (root "maxPackMb") is skipped. Less than (2 x size + 50 MB) free space: skipped.
- No internet + game not downloaded: toast "Turn on internet to play this game ...".
- The 5 games inside the APK are unchanged (no pack).

## games.json (new fields only; old fields stay)
{
  "autoDownloadAfter": 3, "packCapMb": 500, "maxPackMb": 150,
  "items": [
    { "id": "ludo-king", "title": "Ludo King", "url": "https://.../index.html",
      "pack": { "url": "https://.../ludo-king-v3.zip", "version": 3, "size": 12345678, "sha256": "<64 hex>" } }
  ]
}
sha256:  sha256sum ludo-king-v3.zip      size: bytes of the zip (ls -l)

## Zip content
manifest.json at the top level: {"id":"ludo-king","title":"Ludo King","version":3,"entry":"index.html"}
"id" MUST equal the games.json id. Plus index.html, js, css, images, audio, fonts, icon.webp, banner.webp.
Forbidden inside: .dex .so .jar .apk (pack is rejected). All paths must be relative (no ../).
The game must not load anything from the internet (the page runs with the network blocked).
Games share one origin: start every localStorage key with the game id (e.g. "ludo-king:level").

## Hosting
Put the zips on GitHub Releases or Cloudflare R2/Pages (https, supports Range). Not on raw.githubusercontent.com.
