# Animal robustness

## Leafcutter ants

Workers share a trail. Remove the leaf one tick before a worker finishes cutting
and let a second worker check the trail during the scan cooldown. That worker
clears the leaf. Minecraft can then run the cutter's `tickRunningGoals(false)`
before the next `canContinueToUse()` check.

On 26.3 this produced a `NullPointerException` in `Vec3.atCenterOf` from
`Leafcutter$Carry.tick` at the original line 189. The goal now checks the leaf
and standing space again at the cut. It leaves the ordinary selector cleanup in
charge of stopping the goal. Workers already carrying a leaf can finish.

The Fabric GameTest `leafcuttersLoseTheirSharedLeafBetweenGoalChecks` uses three
workers from one group. It checks that the interrupted worker returns to search
and the carrier makes the colony's only delivery.

## Hermit crab shell swaps

The crab measured a shell for 45 ticks and took another 30 ticks to change
shells. If a player collected the item during those last 30 ticks, the crab
still upgraded and laid down its old shell. If another crab reduced a bed
from two shells to one, the first crab could take the last shell and receive
the original size upgrade.

The crab now checks the original source at the end of the swap. A dropped
shell must still be a live shell item in reach in the same level. A shell bed
must still be loaded, in reach and deep enough. For a crab that modifies
blocks, the bed update must succeed before it changes shells. The existing
rule that stocked crabs leave beds unchanged still applies.

The tests `hermitCrabNeedsTheShellAtTheEndOfTheSwap` and
`hermitCrabLeavesADepletedShellBedAlone` cover disappearing items, depleted
beds and successful exchanges.

## Verification on Minecraft 26.3

The audit scanned main and client Java sources for lifecycle risks and traced
selected goal, passenger, block, and save paths. Runtime checks used a disposable
Fabric GameTest world with cached dependencies, JDK 25 and two active processors.
The three new tests are in the existing `WildlifeBreedingGameTests` class.
All three failed with the original animal classes from the cached 0.58.0 jar.
The isolated run with recompiled animals passed all three and the existing
`showersBringCollectibleWorms` test. Other suites were outside this run.

`javap` on the mapped 26.3 jar confirms `LevelChunkSection.getNoiseBiome` and
`fillBiomesFromNoise`. The rain test uses those methods both to set the test
biome and to restore the copied sections. The full test class compiles on 26.3.
