# Capy desktop preview

A Compose Desktop front end for the parts of Capy that already run on the JVM:
account storage, SQLite, feed syncing, RSS parsing and article extraction.

This is a feasibility spike, not a port of the Android app. The Android UI
(`:app`) is built on `LocalContext`, Paging, Media3, WorkManager and
notifications, so it cannot be reused as-is; the data layer in `:capy` can, and
is used here without modification.

## What works

- Sign in to Feedbin or Miniflux with the real client code from `:capy`.
- Local accounts: add a feed URL and the article list is fetched and stored
  locally, no sync service involved.
- Article list and a reader that renders extracted article HTML.
- Per-account SQLite databases and preferences under `%APPDATA%\CapyReader`.

## What does not

- Translation is a placeholder (`DesktopTranslator`). The translation code
  currently lives in the `:app` module, which is Android-only; it needs to be
  extracted into a JVM module before the desktop build can translate.
- No feed management, search, gestures, sync scheduling, notifications or
  themes.
- Selection/notes/Obsidian export are Android-only for the same reason.

## Running it

```bash
./gradlew :desktop:run
```

To get content without a sync service, seed a local account from a feed URL
(any RSS/Atom URL, including a `file:` or `http://localhost` one):

```bash
./gradlew :desktop:seed -Pfeed=http://localhost:8765/feed.xml
```

The account is written to the same store the app reads on start-up, so the
window opens straight into the article list.

## Packaging

```bash
./gradlew :desktop:packageMsi
```

## Notes on the build

- Compose Desktop normally pulls `skiko-awt-runtime-all`, a ~40 MB bundle with
  natives for every OS. The module excludes it and uses the Windows natives in
  `libs/` (or the Maven artifact of the same name when the jar is absent).
- `gradle/gradle-daemon-jvm.properties` pins the daemon to JetBrains Runtime;
  with a plain JDK installed, move it aside or install JBR.
