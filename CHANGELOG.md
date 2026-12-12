# Changelog

## 1.1.0

First public release.

- Eleven minigames: Hot Potato, Balley, Pulse Tiles, Hexfall, Beacon Blitz, Core Collapse, Meteor Panic, Simon Says,
  Void Gaze, Rift Run and Time Bomb.
- Player state is journaled to disk before a match and restored afterwards, also after disconnects and crashes.
- Arena sizes and capacities, with the arena chosen from the number of players who joined.
- Reward Studio with a ledger that delivers each earned reward at most once.
- Per-match isolation of particles, sounds, titles, boss bars, scoreboards and display entities.
- Vault, PlaceholderAPI and Skript integration, a Java API and Bukkit events.
- Permissions are `arcade.*`; the resource pack namespace is `arcade`.
