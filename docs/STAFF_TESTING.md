# Staff testing

How staff check an arena or a game before players see it. These commands are safe on a live server except `/minigame qa`,
which is meant for staging and development servers.

## Which tool for what

| You want to | Use |
|---|---|
| Try an arena alone | `/minigame setup test <arena>` |
| See which arena a player count would get | `/minigame arena preview <game> <players>` |
| Check an arena is complete | `/minigame arena validate <arena>` |
| Watch one game's whole flow without rewards | `/minigame qa full <game>` |
| Compare an intro or effect | `/minigame qa cinematic <game>` |
| Play alone with hit-boxes drawn | `/minigame qa game <game>` |
| Check a sound | `/minigame qa sound <id> custom` |
| Hear Simon's lines | `/minigame qa simon voice all` |
| Prove which build is running | `/minigame version` |

## Testing an arena

1. `/minigame arena validate <arena>`: all green, and read any warnings.
2. `/minigame setup test <arena>`: a private match after a 3 second queue. No invitation, rewards or stats.
   Alone, the match does not end on "last player standing": it runs until you `/minigame leave`, staff run `/minigame stop`,
   or the time cap.
3. Check you spawn where you should, the intro's camera stays clear of walls, the game's regions work, falling off behaves
   as the game says, and you come home with your items.
4. For a test with others: `/minigame start <game> <arena>`. This pays rewards if at least 3 players take part.

## Testing the automatic choice

```text
/minigame arena list hexfall
/minigame arena preview hexfall 2
/minigame arena preview hexfall 7
/minigame arena preview hexfall 15
```

Then start a real event, and check the arena name in chat and in the console:

```text
Event HF-2B8D: 10 players, wanted MEDIUM, chose hexfall_mid (MEDIUM, EXACT)
```

## QA previews

`/minigame qa` opens a menu for all of this. Previews pay nothing, record nothing, and nobody else can join them.
Eliminations are only shown. The cleanup is checked afterwards.

| Command | Use it for |
|---|---|
| `/minigame qa cinematic all` | Steps through all 11 intros with next, replay and stop |
| `/minigame qa effects <game>` | One seed on LOW, NORMAL and HIGH |
| `/minigame qa full <game>` | Loading to victory, as a player sees it |
| `/minigame qa simon <mode>` | Simon scripts |
| `/minigame qa report <text>` | Saves your note, with game, time and position, to `qa-reports.txt` |

## A playtest with real players

Use the [human playtest checklist](HUMAN_PLAYTEST.md). It covers what automated tests cannot see or hear.

## Automated tests

For developers:

```bash
./gradlew build
```

This runs the whole unit and integration suite. It is not a visual test; for that, see [Visual QA](VISUAL_QA.md) and
[Testing](TESTING.md).
