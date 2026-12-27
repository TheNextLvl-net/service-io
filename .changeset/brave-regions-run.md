---
"plugin": patch
"citizens": patch
"luckperms": patch
"diagnostics-plugin": patch
---

Fix problems found by testing on Folia and by converting real data

- Citizens works on Folia, except for hiding NPCs from players, which Citizens itself does not support there
- NPCs of Citizens have the right type before their chunk is loaded
- Permissions that other plugins only give a player while they are online are no longer among the player's own ones in LuckPerms, so `/service convert permissions` does not copy them
- `/service convert` lists the available names if one is unknown
