# Simon Says: how every command is judged

Simon's difficulty comes from the commands (compounds, memory, fakes, speed), never from detection
that fails a player who did what was asked. This page is the contract the evaluator
(`ChallengeEvaluator`) follows; `SimonFairDetectionTest`, `SimonFreezeTest`, `SimonEvaluatorTest`
and `SimonFuzzTest` hold it to it.

## The time window

```
typing starts ─ prefix ─ beat ─ command words appear ─ fully shown ─ buffer ─ timer ─ deadline
                                 (typedFrom)              (open)                 (+ response)
```

- **Real commands** count inputs from the moment the command's words start to appear (and be spoken):
  jumping as "JUMP" appears is jumping. The deadline is the response time after the buffer, plus the
  player's ping (`latency.max-compensation-ms`).
- **Decoys** are judged leniently: only from 2 ticks after the command is fully shown. Doing
  nothing never fails a decoy.
- **Stillness** is measured from the first moment on the ground after `still-grace-ticks` (12) plus
  the player's ping, counted from when the command is fully shown.
- Only the exact prefix `SIMON SAYS` followed by a space makes a command real
  (`SimonChallenge.isReal`). Fake prefixes by difficulty are listed at the end.

## Commands

| Command | PASS (real) | FAIL (real) | Tolerance / notes | Obeying a decoy |
|---|---|---|---|---|
| FREEZE / STAND STILL / STOP MOVING | No deliberate movement after the grace | Moving more than the allowance, or a jump in the window | Allowance = 0.35 blocks + the slide left from the speed you still had (vanilla friction: about 1.2 × speed). Head rotation never counts. A jump made before the command may land first. | Cannot be failed (doing nothing looks the same) |
| DO NOT MOVE UNTIL GREEN | Still (as above) until the green cue | Moving before the cue | Same allowance | Cannot be failed |
| MOVE | 1.5 blocks from where you were at any moment | Less than 1.5 blocks | Horizontal distance | Moving 1.5 blocks |
| MOVE FORWARD / BACKWARD / LEFT / RIGHT | 1.5 blocks that way at any moment | Not far enough that way | Judged against your facing when the words appeared **or** your facing now | Same |
| JUMP (TWICE, THREE TIMES) | That many jumps | Fewer | Server jump events | Any jump |
| SNEAK | A sneak press, or already sneaking at the end | Not sneaking | Simon never asks to sneak while players already sneak | A sneak press |
| SPRINT | Starting to sprint, or sprinting at the end | Not sprinting | Simon never asks to sprint while players already sprint | Starting to sprint |
| PUNCH / PUNCH THE AIR / RIGHT CLICK | The click | No click | Server swing / interact events | The click |
| SWITCH HOTBAR SLOT | Changing slot | Same slot | | Changing slot |
| SELECT SLOT n | Holding slot n at the end | Another slot | | Switching to slot n |
| LOOK UP / LOOK DOWN | Pitch beyond 45° up/down for 4 ticks, or at the end | Never held | Looking back to read the screen afterwards is fine | Doing it |
| LOOK LEFT / LOOK RIGHT | Turned 60° that way for 4 ticks, or at the end | Not turned | Against your facing when the words appeared | Doing it |
| TURN AROUND | Turned 135° for 4 ticks, or at the end | Not turned | | Doing it |
| FACE THE CENTER / AWAY | Facing within 45° for 4 ticks, or at the end | | Within 1.5 blocks of the centre counts as facing it | Doing it |
| LOOK AT SIMON / AWAY | View within 30° of Simon (or more than 90° away) for 4 ticks, or at the end | | | Doing it |
| STOP SNEAKING / STOP SPRINTING | Not sneaking / sprinting at the end | Still doing it | Only asked while players do it | Doing it |
| STAND ON colour / STAY OFF colour | On / off that colour at the end | | Standing where you need to be when time runs out | Moving onto / off it |
| MOVE TO THE CENTER / EDGE | Within the centre radius / beyond the edge fraction at the end | | `center-radius`, `edge-fraction` | Doing it |
| ENTER / LEAVE THE CIRCLE, INSIDE / OUTSIDE THE RING | Inside / 0.3 beyond the circle at the end | | | Doing it |
| ENTER / LEAVE THE MARKED ZONE | On / off the magenta square at the end | | Judged as the square that is drawn | Doing it |
| REMEMBER colour / slot | Nothing to do | Never | Sets Simon's memory | Cannot be failed |
| GO TO THE COLOR / SELECT THE SLOT I TOLD YOU TO REMEMBER | On the remembered colour / holding the remembered slot at the end | | | Doing it |
| A AND B | Both parts | Either missing | Parts never contradict (different body channels) | Doing either part |
| A THEN B | A, then B after it | Out of order or missing | | Doing either part |
| JUMP, SNEAK, JUMP | The three in that order | | | Doing any of them |
| SNEAK UNTIL THE BELL | Sneaking the whole time until the bell | Letting go before it | | A sneak press |
| MOVE ONLY WHILE THE SOUND PLAYS | Moved during the tone, still after it | | Same stillness allowance after the tone | Moving during the tone |
| MOVE THEN FREEZE | Moved, then still for the last second | | Same stillness allowance | Moving |

## How stillness is judged

A walking player needs about 0.5 s to read FREEZE and let go, and then slides about 0.26 blocks (0.34
when sprinting) while friction stops them. So the grace period is 12 ticks plus the player's ping, the
measurement starts once the player is on the ground, and the slide the player still had is allowed on
top of the 0.35-block tolerance. Walking on, creeping
or stepping off still fails (`SimonFreezeTest`).

Every judged stillness command writes one line to the console with `debug: true` (and in QA previews):

```
SIMON FREEZE PASS Steve "SIMON SAYS FREEZE" | moved 0.12, allowed 0.49 (tolerance 0.35 + slide of 0.118 b/t), jumps 0, grace 14 ticks, ping 85 ms, measured ticks 14-62
```

## Fake prefixes by difficulty

| Difficulty | Fake prefixes (besides commands with no prefix at all) |
|---|---|
| EASY | PLEASE, LIMON SAYS, XIMON SAYS, DO THIS, COMMAND: |
| NORMAL | PLEASE, LIMON SAYS, SIMON SAY, SIMON SAID, SIMON WANTS YOU TO, THE COMMAND IS, SAYS SIMON |
| HARD | SIMON SAY, SIMON SAID, S1MON SAYS, SIM0N SAYS, SIMON TELLS YOU TO, SIMON THINKS YOU SHOULD, CAPTAIN SIMON SAYS, MR SIMON SAYS |
| NIGHTMARE | S1MON SAYS, SIM0N SAYS, S1M0N SAYS, SIMON SAY, SIMON SAID, SAYS SIMON, CAPTAIN SIMON SAYS, MR SIMON SAYS, XIMON SAYS (with compounds, memory and faster commands) |
| FINAL | all of the above |

Real and fake prefixes look the same (dark red, bold). On EASY only, Simon's lights flicker a dim
purple for a fake as a beginner's aid; from NORMAL on the prefix has to be read. Only plain capitals
and digits are used: no look-alike Unicode letters.
