# Project rules

Kotlin sources live under `app/src/main/kotlin/local/userapps/`. Code, comments, and commits stay in English.

## Ponytail

Every code change in this repo uses the ponytail skill (`~/.claude/skills/ponytail/SKILL.md`). Default level is full until the user says `stop ponytail` or `normal mode`. Smallest complete change, then one or two lines on what was skipped and what risk remains.

## Layout

Packages are dependency layers. A file may import its own layer or a lower one. Nothing imports `ui`.

```
core/       Prefs, BackupDir, TextSend    folder, port, copy and share
meta/       AppMeta, FixedFields, IconBmp, MetaStore
catalog/    AppsCsv, ApkHash, BackupCsv, BackupCommands
server/     HTTPS, certificate, day-cookie, service, Home
ui/         Screen, Main, Settings, Restore
```

`meta` is not inside `core`. It reads installed apps and draws icons, and both `catalog` and `server` use it.

## Files

One public type per file. The file name is the type name. Private helpers stay in the file of the type that uses them. A small type that exists only as the result of one function stays in that file.

Do not declare a function, class, or object inside another function. Put it on the type, or make it a private function in the same file.

A directory is for a feature that has more than one type. A single file does not get its own directory.

## UI

`ui` builds widgets, spacing, permission prompts, and system dialogs. A click calls one function and shows what that function returns. `ui` does not format CSV, encode icons, parse backups, or choose store links.

The foreground service opens the main screen by the class name `local.userapps.ui.MainActivity`. It does not import `ui`. Renaming that activity means updating the string in `ServerService`.
