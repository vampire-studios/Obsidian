# Workshop Objectives

A small cooperative trial demonstrating delivery, holding an area, activating distinct structures,
and completing station recipes. It also exercises ritual previews, sided hoppers, redstone pauses
and source inspection, the objective tracker and station recipe books. No other example pack is required.

Copy this whole directory into `obsidian_addons/` and restart. Obtain the mixer with
`/give @s workshop_objectives:mixer`. These are authored definitions, not generated assets.

## Try the trial

1. Place a diamond block as the event marker. Put the mixer within 16 blocks of it.
2. Build two beacons nearby. Each is one emerald block with a row of three stone blocks immediately
   south of it, on the same horizontal layer. The emerald is aligned with the row's middle block.
   The whole arrangement can rotate; the two beacons must occupy different positions within 16 blocks
   of the marker.
3. Leave one stone out. Sneak-right-click that beacon's emerald block with an empty main hand to see
   the missing position marked, then fix it. Preview again to see that a stick is the activator.
4. Right-click the diamond block with an eye of ender to start. The eye is not consumed.
   The tracker shows four objectives and a distance marker for the delivery point and hold area.
5. Sneak-right-click the diamond with eight cobblestone in your main hand to deliver them. If holding
   more than eight, the remainder stays in your hand. Delivery also consumes the items in creative.
6. Stay within four blocks of the diamond for five seconds. Once complete, this objective stays done.
7. Right-click both beacons with a stick. Clicking the same one twice does not finish the objective.
8. Process three batches: three cobblestone in mixer input 1 and three sand in input 2 produce six
   gravel. Completion of the third batch finishes that objective; output collection is not required.
9. The boss bar disappears when all four objectives finish. Online participants receive one bread.
   Players with at least four contribution points also receive an emerald, and the top contributor
   receives one gold ingot. Each accepted cobblestone earns one point; each distinct beacon earns four.
   Holding the area and automated processing earn no individual points. A tied top score goes to the
   player who first joined the event; all three reward tiers can stack.

Open the mixer's recipe book to find its gravel recipe. With cobblestone and sand in your inventory,
click it to fill the ordered slots; shift-click fills as many batches as fit. With missing ingredients,
click it to see ghost inputs. The mixer uses the default vanilla-style screen. Try the other stations
in [Processing Stations](../ProcessingStations/README.md) to check that their books stay separate.

## Try automation and inspection

Feed input 1 with a hopper on the mixer's left and input 2 from its right, relative to its block facing.
Extract gravel below. The top, front and back are closed to hoppers. A powered lever adjacent to the
mixer pauses it; removing power resumes its existing progress. A comparator reports output fullness.
Use `/obsidian inspect` while looking at the mixer to see the facing, pack, source and recipe ID.
Use `/obsidian inspect held` with its block item in hand to open the same definition.

## Checks to perform in game

- Run `/obsidian validate`; confirm the new fields are accepted and references resolve.
- Preview with items in the offhand; confirm neither offerings nor inventory items are consumed.
- Deliver part of the eight cobblestone, save and leave, then reopen. Only the remaining amount is due.
- Activate one beacon, reopen the world, then click it again: a second distinct position is still needed.
- Pause the mixer mid-batch, wait, then resume. Progress should remain and the paused time should not
  count toward a completed batch. Test fueled stations separately for fuel preservation.
- Test two players delivering and activating, and confirm each delivery is credited only once.
- For a reward check, have one player deliver three cobblestone, then have another deliver the other
  five and activate both beacons. Finish the trial: both receive bread, only the second receives an
  emerald and gold. Extra delivery attempts and repeat clicks on one beacon must not change rewards.
- Repeat with the first player delivering all eight and the second activating both beacons: both
  earn eight points and an emerald; the first participant wins the tied top prize. Save partway
  through and reopen to check that points and the tie order survive without being awarded again.
- Check that both players see progress and one completion message per objective. Leave the radius,
  change dimension, and reconnect to confirm the HUD clears and refreshes. Use `/obsidian objectives`.
- Check recipe search, filtering, repeated clicks, shift-click, missing inputs and a full inventory.
  Confirm a failed fill changes nothing; test overlapping tags and inputs with counts above one too.
- Resize the window with the book open. Check slot clicks, ghost positions, furnace flame and progress.

Checked statically only. Loading, menus, interactions and persistence still require your game run.
See [Authoring tools](../../AuthoringTools.md), [Processing stations](../../formats/ProcessingStations.md)
and [World-event objectives](../../formats/WorldEvents.md#objectives-beyond-combat) for the contracts.
