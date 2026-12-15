# No Spam

A client-side Fabric mod that hides chat spam and server clutter, with its own settings for
each server: hide public chat on a huge server, filter nothing on a small one.

Minecraft 1.21.11, 26.1, 26.1.1, 26.1.2, 26.2, 26.3 and 26.4. Requires Fabric API.

## Settings

Open them with `/nospam`, the settings button in Mod Menu, or bind **Open No Spam settings** under Controls. On a server, turn
on **Own settings for this server** to give it settings of its own; every other server uses the
default settings.

| Setting | Default | What it does |
| --- | --- | --- |
| Hide public chat | off | Hides other players' chat |
| Keep @mentions | on | Keeps public chat that names you |
| Keep my messages | on | Never hides what you say |
| Keep direct messages | on | Never hides private and team messages |
| Hide repeating spam | on | Hides queue and countdown lines, the same line twice within a minute, and server lines that keep coming back (from the 3rd time) |
| Hide sidebar / boss bars / big titles / action bar | off | Hides that part of the HUD |
| Hide tutorial hints / recipe popups | on | "Craft wooden planks", "New recipes unlocked!" |
| Hide advancements | off | Advancement popups |
| Always hide messages containing | empty | Words or phrases, separated by `;` |

Repeating server lines are learned per server and remembered in `config/no-spam-learned.json`.
`/nospam hidden` lists the last 20 hidden messages and why each was hidden; `/nospam forget`
(or **Forget learned**) clears what was learned on the server you're on.

Settings are saved in `config/no-spam.json`.

## Building

`./gradlew build` builds a jar for every Minecraft version into `versions/<mc>/build/libs`
(JDK 25). `./smoketest.sh 26.3 1.21.11` starts the game headless and runs an in-game check.
Every merge to `main` publishes a release with all jars and `builds.json`.

## License

GPL-3.0-or-later
