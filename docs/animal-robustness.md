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

## Verification on Minecraft 26.3

The audit scanned main and client Java sources for lifecycle risks and traced
selected goal, passenger, block, and save paths. Runtime checks used a disposable
Fabric GameTest world with cached dependencies, JDK 25 and two active processors.
The new test runs in the existing `WildlifeBreedingGameTests` class.

`javap` on the mapped 26.3 jar confirms `LevelChunkSection.getNoiseBiome` and
`fillBiomesFromNoise`. The rain test uses those methods both to set the test
biome and to restore the copied sections. The full test class compiles on 26.3.
