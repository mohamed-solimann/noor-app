# Adhan recordings bundled in Noor

The six recordings in `app/src/main/res/raw/` are **his own files**: Mohamed sent them himself on
12 December 2026 (six mp3s), and they are copied into the app byte for byte, not edited and not
re-encoded. They carry no third-party licence because they are not third-party recordings. The
hashes below are what the build ships, so a swap can be checked against them.

| File in the app | Recording (length) | Where it came from | Size (bytes) | sha256 |
|---|---|---|---|---|
| `adhan_1.mp3` | Adhan 1 (3:47) | His own recording, sent 12 Dec 2026 | 4,582,477 | `1b6a196503a96555680fd30bb0a67aec95177d93f1654ef67862e250fa7cd909` |
| `adhan_2.mp3` | Adhan 2 (4:09) | His own recording, sent 12 Dec 2026 | 5,020,857 | `39ea168b3e86313acae5c068d40a8b9e38fa857721d9607a66a80605d08e72ad` |
| `adhan_3.mp3` | Adhan 3 (4:47) | His own recording, sent 12 Dec 2026 | 5,779,752 | `13fa1f7ac0a31f67f4a21ac826bfafecb10cc02d3cbdb6bebb05c1fa48e880f4` |
| `adhan_4.mp3` | Adhan 4 (4:46) | His own recording, sent 12 Dec 2026 | 5,754,723 | `860fee8b5f0776c0dde493e993e65dd6f1d92b043e12332bc153cf01a8b84a88` |
| `adhan_5.mp3` | Adhan 5 (3:53) | His own recording, sent 12 Dec 2026 | 4,693,406 | `3e8bbe5f7e715f61ec337c4e2b2431f931c9eab2d9bddb2dd60baccdf5bd167e` |
| `adhan_6.mp3` | Adhan 6 (5:02) | His own recording, sent 12 Dec 2026 | 6,058,776 | `a40557ad325bff383c36a44bcf2e93e70bb9e37e9d99afb5b14bb2c9c409188c` |

Notes:

- No third-party recording is bundled. If one ever is, it needs a licence that permits
  redistribution, named here with its source page, before it goes into the app.
- 3.0 shipped four Wikimedia Commons recordings (CC0 and CC BY-SA 4.0). They were replaced in 3.1 by
  his own recordings and removed from the app, so no attribution obligation carries into this build.

## The «صلِّ على محمد» clip

`app/src/main/res/raw/salat_mohamed.wav` is the line the «صلِّ على محمد» reminder says: 2.0 s, 24 kHz,
mono, one voice in Modern Standard Arabic, made for the app (a generated voice, not a recording of a
person) and bundled as it is. It belongs to the app, carries no third-party licence, and needs no
attribution. The tone and pace are the ones he picked: his second take, calmer and a little quicker
than the first.

| File in the app | What it says | Where it came from | Size (bytes) | sha256 |
|---|---|---|---|---|
| `salat_mohamed.wav` | «صلِّ على محمد» (2.0 s) | Made for the app, 13 Dec 2026 | 101,840 | `2eabfaa8c239445f94bb8308103bca0d9c727258be57ea28287d234073fec906` |

## Replacing a bundled recording

The six slots are fixed: `adhan_1.mp3` (أذان ١) through `adhan_6.mp3` (أذان ٦).
Replacing one is a copy over the same file name, so no resource id, saved choice or alarm changes.
`tools/swap_adhan.py` does the copy, re-encodes when the new file's format does not match the slot,
rewrites this file's row and renames the voice in `Adhan.kt`:

```
python3 tools/swap_adhan.py --voice 2 --file ~/new-adhan.mp3 \
    --name "أذان ٢ · كامل" --title "Adhan 2 (4:09)" \
    --author "<who it belongs to>" --licence "<licence, or 'his own recording'>" \
    --source "<the page that states the licence, or 'sent by him on <date>'>" \
    --credit "تسجيله الخاص"
```

It refuses to run without `--author`, `--licence` and `--source`, and it updates the size and hash
row above. If it has to re-encode a file it records that in the notes (relevant for CC BY-SA, which
asks for changes to be stated).

Sounds he adds himself from his phone are not bundled: they stay in his own storage, the app only
holds the permission Android gives it when he picks the file, and nothing is uploaded.
