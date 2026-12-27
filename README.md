# Notes (Bilješke)

A simple notes app for Android 7.0 and newer. No internet access, no permissions, no ads, no accounts.

<img src="docs/list.png" width="23%"> <img src="docs/note.png" width="23%"> <img src="docs/drawing.png" width="23%"> <img src="docs/black.png" width="23%">

## Features

- Formatting: bold, italic, underline, strikethrough, highlight, three heading sizes, lists, quotes
- Checklists, and drawings that can be edited again later
- Folders you can order, pinning, and Recently deleted
- One search for titles and text, which ignores accents ("cuprija" finds "Ćuprija")
- Grid of square cards or a list, with a choice of columns and lines shown
- Sorting by date modified, date created or title
- 13 note themes, 6 app colors, light, dark and black mode, 5 font sizes
- Backup of everything to one zip file
- English and Bosnian

## Privacy

Notes are stored only on the phone. See [PRIVACY.md](PRIVACY.md).

## Building

Needs JDK 17 or newer and the Android SDK.

    ./gradlew assembleDebug              # app/build/outputs/apk/debug
    ./gradlew testDebugUnitTest          # tests on the computer
    ./gradlew connectedDebugAndroidTest  # tests on an emulator. They REMOVE the installed app and its notes!

To sign releases with your own key, create `keystore.properties` (ignored by git) with `storeFile`,
`storePassword`, `keyAlias` and `keyPassword`. Without it, releases are signed with the debug key.

## Code

| Package | What is inside |
|---|---|
| `core` | Note content, drawings, search, sorting, undo. No Android code. |
| `data` | SQLite database, drawing files, settings, backup |
| `editor` | Text field that edits formatted notes |
| `ui` | Screens, in Jetpack Compose |

## License

[GPL-3.0](LICENSE). Icons are [Material Icons](https://github.com/google/material-design-icons) by Google, Apache License 2.0.
