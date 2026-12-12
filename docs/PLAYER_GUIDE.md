# Player guide

Arcade runs short minigame events on the server. Anyone can join, a match takes 2 to 5 minutes, and afterwards
you are back exactly where you were, with all your items.

## Joining

When an event opens, an invitation appears in chat. Then either:

- click **[ CLICK TO JOIN ]**, or
- type `/join`.

You will see a boss bar counting down. To change your mind, type `/minigame leave`.

You cannot join while falling, burning, in a vehicle or gliding. If you start doing one of those before the queue closes,
you stay behind.

## What happens next

1. **Arena.** When the queue closes, you are told which arena was chosen. It depends on how many players joined.
2. **Loading.** You wait until everyone has loaded in, for at most 10 seconds.
3. **Intro.** A short cutscene shows how the game works. To skip it, sneak twice. It is skipped when half the players want
   that.
4. **Countdown.** 5, 4, 3, 2, 1, with a reminder of what to do, then GO.
5. **The game.** See below.
6. **Results.** The winner, your place and your rewards. A few seconds later you go home.

## Your items are safe

Your inventory, position, health, hunger, experience, effects and game mode are saved to disk before anything changes.
Games use their own items, and you cannot drop or lose yours. If you disconnect or the server crashes, you are restored
the next time you join.

## The games

| Game | What to do |
|---|---|
| **Hot Potato** | Hit someone to pass the potato before the fuse runs out |
| **Balley** | A ball chases one player at a time, even through walls. Hit it back when it reaches you: it then chases whoever you aim at |
| **Pulse Tiles** | Stand on the colour that is called. Your rod pushes other players, every 30 seconds |
| **Hexfall** | Tiles crack and fall after you touch them. Keep moving and stay up |
| **Beacon Blitz** | Stand in the beacon to score. Sharing it splits the points |
| **Core Collapse** | Jump over the shockwave rings |
| **Meteor Panic** | Get out of the red circles before the meteor lands |
| **Simon Says** | Only obey commands that begin with exactly SIMON SAYS |
| **Void Gaze** | Hide behind cover when the Eye opens. Do not stay in one place too long |
| **Rift Run** | Read the prompt and stand in a safe rift when the time runs out |
| **Time Bomb** | Grab clock fragments to stay alive. Hit others to steal time |

[The game guide](GAMES.md) has the full rules.

## After you are out

You become a spectator and can watch the rest of the match. In chat there are buttons for the next player, the previous
player, a free camera and leaving. You can also use `/minigame spectate <next|prev|free>`.

`/minigame leave` takes you home at once. While the match is still undecided, leaving as a player who is still in counts as
giving up: no rewards, and your streak ends.

## Rewards and streaks

You get a reward for taking part, more for the top three, and extra for winning. Small matches pay less, and matches with
fewer than 3 players pay nothing. Finishing events in a row builds a streak with a bonus.

Items and experience arrive once you are back home. If your inventory is full, the reward waits for you: make room and
type `/minigame claim`.

## Settings

| Command | What it does |
|---|---|
| `/minigames` | The menu: current and next event, your stats, streak, tokens and settings |
| `/minigame stats` | Your statistics per game |
| `/minigame effects <low\|normal\|high>` | How much you see. `low` keeps every warning |
| `/minigame sounds [on\|off]` | Decorative sounds. Warnings always play |
| `/minigame invites [on\|off]` | Event invitations in chat |

## The resource pack

The server may offer a resource pack. Accept it for Simon's voice and custom sounds. If you decline, every game still works
with normal Minecraft sounds, and everything important also appears on screen.

If you never see the offer, check your server list entry: **Edit Server → Server Resource Packs → Enabled** or **Prompt**.

## Problems

- **"Your previous event is still being restored."** Wait a moment or rejoin. You will be restored first, and can then join events.
- **Stuck?** Type `/minigame leave`. If that does not help, ask staff.
- **Lag?** Try `/minigame effects low`.
