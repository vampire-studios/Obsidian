# Watchtower Defense

A larger combat pack with three manually started encounters, staged waves, a protected villager,
a named final enemy, contribution rewards, a quartermaster, and trophy displays. All mobs are
vanilla entities with pack-defined encounter settings.

## Set up a test arena

Copy this folder into `obsidian_addons/`, restart, and open **Watchtower Defense**.
Use an open, reasonably flat area in a test world on Easy, Normal, or Hard. Allow at least 16
blocks of clear ground around the marker for wave placement. No arena or tower is generated.

Obtain the setup items by running these commands individually:

```mcfunction
/give @s watchtower_example:signal_baton
/give @s watchtower_example:scout_marker
/give @s watchtower_example:siege_marker
/give @s watchtower_example:captain_marker
/give @s watchtower_example:quartermaster
/give @s watchtower_example:trophy_plinth
```

Equip yourself for combat, place a marker, and right-click it with the Signal Baton. The baton is
reusable. Start with the Scout Muster Marker and use Survival to test combat and enemy targeting.
Markers are full blocks with different vanilla models; their names identify which encounter starts.

Only one copy of each encounter may run per dimension. Different encounters can overlap, so start
one at a time when following this tutorial. Clicking again during an active encounter or cooldown
does not start another copy and consumes nothing.

## Encounters

| Marker | Stages | Limit | Cooldown after ending | Participation reward |
| --- | --- | --- | --- | --- |
| Scout | 10-second preparation; 2 husks; 3 staggered husks | 3 minutes | 10 seconds | 2 Service Tokens |
| Siege | 15-second preparation; lookout + 3 husks; 4 husks + 2 pillagers; 1 vindicator + 3 husks | 6 minutes | 30 seconds | 4 Service Tokens |
| Captain | 15-second preparation; 4 husks; 3 staggered pillagers; 2 vindicators; Captain Ironhand | 6 minutes | 30 seconds | 6 Service Tokens |

Times assume 20 ticks per second. These are starting values for testing, not measured difficulty ratings.

**Scout Drill** teaches preparation, wave completion, and staggered spawning. Defeat at least two
of its event enemies during a successful run for one additional Service Token.

**Hold the Line** adds a 60-health villager lookout. Protect both the lookout and the Siege Muster
Marker: losing either fails the encounter. The lookout appears in the first combat stage and
remains the objective for later stages. The reinforcement wave grows by 25% per additional nearby
player. Defeat at least three event enemies during a successful run for a Veteran Badge; the top
contributor also receives two extra Service Tokens.

**Captain's Challenge** ends with Captain Ironhand, an 80-health vindicator carrying an iron axe
with base attack damage set to 8. Its final bar tracks remaining wave health. Breaking the marker
fails this encounter. Three event kills qualify for a Veteran Badge; the top contributor receives
a Captain's Seal.

## Supplies and trophies

The Quartermaster uses one input slot and no fuel:

| Input | Output |
| --- | --- |
| 4 Service Tokens | 1 Supply Bundle |
| 1 Supply Bundle | 8 bread |

Complete two Scout Drills to earn at least four tokens, then process them and the resulting bundle.
The Supply Bundle is an intermediate item; holding or using it does not unpack it.
Display a Veteran Badge or Captain's Seal on the Trophy Plinth; an empty-handed click retrieves it.

Rewards stack: qualifying contributors also receive participation rewards. Contribution means
credited kills of event-spawned enemies. Support players still receive the participation reward.
A participant who is offline at completion cannot receive these actions.

## Ending an encounter

Clearing the final wave completes it and pays rewards. Running out of time, losing the Siege
lookout, or breaking a protected marker fails it. Leaving until no players remain in range cancels
it. Radius is 24 blocks for Scout and 32 for the other encounters. Remaining event-spawned mobs are
configured to be removed when the encounter ends.

These examples explicitly use `persist: false`: an unfinished encounter does not resume after a
server restart. They do not force weather, trap players in the arena, or start automatically.

## Files to customize

- [Scout Drill](./content/watchtower_example/world/event/scout_drill.json): shortest wave example.
- [Hold the Line](./content/watchtower_example/world/event/hold_the_line.json): guard and failure rules.
- [Captain's Challenge](./content/watchtower_example/world/event/captains_challenge.json): named enemy,
  health bar, and tiered rewards.
- [Scout activation](./content/watchtower_example/world/pattern/start_scout_drill.json): reusable
  activator and single-block pattern.
- [Quartermaster](./content/watchtower_example/block/quartermaster.json): reward conversion recipes.

## In-game checks

Check all three starts and their cooldowns, wave transitions, leaving the radius, timeouts, guard
death, marker destruction, rewards, and quartermaster exchanges. Test with two players to inspect
scaling and contribution tiers. Static checks cover the files and references; mob placement,
difficulty, cleanup, and multiplayer behavior remain unverified.

The structures, equipment unlocks, and station crafting recipes are intentionally left for the pack
author. The markers and quartermaster are obtained through the creative tab or commands.
