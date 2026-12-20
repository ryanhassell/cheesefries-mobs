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

## Heron catches

A heron could pull a fish out of a boat after the fish escaped its beak.
A call to fly to the nest could leave a fish attached to a bird that had
stopped hunting. The heron also swallowed fish named during the strike or
hold. All three cases failed against the original heron.

The bird now checks eligibility and the result of mounting the catch at
contact. It checks ownership and protection through the hold and turn.
Leaving the hunt releases only a passenger still riding this heron. The
tests cover the boat, flight, both name tag timings and a normal swallow.

The reload check uses Minecraft's `EntityType.loadEntitiesRecursive` for
the saved entity list. The loader returns both the standing bird and a live,
free fish with its original UUID. Checking only the bird's passengers
would miss that fish. No change to save data was needed.

## Hunts interrupted by name tags

A snow leopard still bit a rabbit named just before the twelfth hunt tick.
The shared stalking goal now rechecks the hunter's prey predicate and level
on continuation and again at the bite. The test also checks an ordinary bite.

A fox kept its target after a snowshoe hare was named, leaving vanilla melee
free to attack it. The hunt now checks eligibility between selector passes.
Stopping clears only the target this hunt chose. The test covers a name tag,
an interrupted chase and repeated cleanup after another target takes over.

## Kingfisher dives

A kingfisher discarded a sculpin named after takeoff. The bird now rechecks
the original prey at splashdown, including its current level, water depth,
passenger status and protection. The seeded test uses a small sculpin that
fits the bird's bill. It checks a successful catch, naming the fish, removing
the water and moving the fish into a boat. Every dive releases its claim.

## Sugar glider shoulder rides

On 26.3 `Entity.startRiding` rejects a player as a vehicle on the server.
The mapped bytecode checks `EntityType.canSerialize()` even on forced rides,
and players have `noSave()`. A glider tried to board again every tick while
its goal held movement, look and jump controls. It could also dismount a
glider from a boat when the shoulder goal stopped.

The goal now checks its original owner and willingness before boarding. A
rejected ride ends the attempt and uses the existing cooldown. Stopping can
only dismount the glider from that owner. Both tests failed before the fix.
Actual player shoulder rides remain unavailable under that vanilla restriction.

## Kingfishers and burrowing owls

Both birds set Minecraft's persistent `NoGravity` flag while inside a burrow.
The burrow stay itself ends at unload. The reload tests removed the nest and
found that the birds still floated after a save and load. Gravity now depends
on the current burrow stay, including a kingfisher's pause at the entrance.
This prevents new bad saves. An explicit `NoGravity` value in older data
has no record of who set it and is left alone.

The two birds also saved food in their bills but lost the activity that would
finish the meal. With no active nest to feed, the kingfisher now resumes the
return and beating sequence and the owl eats its catch. Both save the food
value with the catch. Previously saved meals use each bird's original default.

Two more tests changed the target during an activity. Replacing a bank nest
with a ground burrow left the kingfisher hidden. It now checks species and
orientation. An owl took a worm that had already started retreating during
its drop. It now checks eligibility again on impact. A worm still available
at impact is eaten as usual.

## Parent rides and boats

Adult opossums and gorillas dismounted an ordinary oak boat on their first
`rideTick()`. Their age check now applies only when riding another animal
of their own species. Growing up still ends a ride on the mother.

If a pup moved into a boat and its mother disappeared, stopping the old
parent goal ejected the pup from the boat. The goal also mistook any living
mount for a parent. It now recognizes a mounted parent by species and carrier
capability, and only dismounts the child from that same parent. The four
tests cover both adults, a replacement boat with duplicate cleanup, and a
young opossum riding an unrelated horse.

## A replacement burrow during laying

The kingfisher had claimed a bank nest and reached the laying phase. Replacing
the block with an empty owl burrow before the first egg left the original bird
with the same coordinates. The old goal then produced an upward-facing burrow
with one kingfisher egg. The bird had changed the species of the owl's nest.

The nesting goal now checks the species of the loaded burrow before acting
or joining a mate there. A mismatch releases the old claim without erasing
the new nest's ledger entry. The test covers a normal first egg, both empty
and occupied owl burrows, and another pair claiming the replacement.

## Bearded vulture flights

Clearing `Ossuary` from the saved data of a live vulture during its climb
caused a `NullPointerException` at the original `Vulture$Ossuary.tick` line
171. The next tick tried to call `above()` on the missing position. Replacing
the bone in its beak with two diamonds also made the bird drop both diamonds.

The flight now remembers its stone and the single unnamed bone it picked
up. It rechecks both before acting between selector passes. Losing the bone
or changing the stone cancels the flight without touching the new hand.

Two of the four focused checks failed before this change. All four passed
afterward, including the Fabric check and a control that exercises a real
player pickup before impact and successful bone breaking after reload.

## Wolf pack pursuits

Two wolves singled out an injured adult reindeer beside another adult.
On the last chase tick, a name tag, a leash, or moving the quarry beyond the
herd search box still allowed the wolf to set it as a vanilla melee target.
Taming the wolf or giving it a new target on that tick also failed to prevent
the handoff. A name tag just after handoff left the old target in place.

The chase now rechecks the same search box and wild prey rules on the chosen
animal, without a fresh herd scan. At handoff the wolf must still be free and
have no other target. The cooldown check only clears a disqualified target
that the hunt itself handed to melee. These six cases failed before the fix.
All 11 focused checks passed afterward, including an ordinary wild catch and
the vulture cases.

## Scavenger meals and item ownership

A scavenging wolf cleared matching meat already in its mouth or inserted by
someone else during chewing. A removed bite and a dead wolf still triggered
the feeding callback. A wolf tamed during the stoop could still take meat.
The goal now tracks the precise stack it placed, checks it against the
original piece and never clears a preexisting stack. It rechecks willingness
before pickup. Only a living eater with a valid mouthful finishes the meal.

The seven cases in `ScavengeChecks` use the meat index directly in a test
world. Five failed before the fix. The ordinary meal and pickup by a mock
player before the wolf reached the meat were controls. All 18 focused checks
including the vulture and pack cases passed.

## Raccoon and wolverine food

During the last chew a raccoon could erase replacement equipment, eat a
newly named apple, register a meal with empty hands, or consume a whole stack
as one portion. It also kept washing after the water was removed. The goal
now checks its original food and the shallow bank while washing. The raccoon
consumes one portion of eligible food. A drained bank interrupts washing,
and the save and load check restores one uneaten apple.

A wolverine saved with beef correctly resumed its meal. A replacement piece
of chicken or a new attack target on the last tick still let it finish that
meal. The goal now rechecks the original carried stack and interruption
conditions before eating. The original save and load case remains a control.
Seven of these nine cases failed before their respective fixes.

## Sable and lynx hunts

A sable selected a squirrel marked persistent and bit wild prey that had
just been named or leashed. Its prey filter now checks the shared wild
and kept animal rules at selection and attack. It also rechecks the hunt
before following prey up a tree. A wild squirrel is still eligible.

The lynx removed all nearby raw rabbit during its meal, including a stack
of eight dropped by a player before the bite or after the kill. It now
checks the immediate area of the prey before and after the killing blow
and consumes only one new, plain, unowned rabbit drop. The tests also
leave an identical earlier drop at the rabbit's feet. Both it and the
player's stack survive. Five of these six cases failed before the fixes.

## A sugar glider ordered to stay

The glider remembered both the player and the sitting pose. Its den goal
could still claim movement while the pet sat, including after the owner
died or the pet was saved and loaded. All three stay tests failed.

The vanilla sitting goal now takes priority over den trips and ordinary
movement, below swimming and owl avoidance. It only starts for a tamed pet
actually told to sit. Vanilla can otherwise sit a pet with an absent owner.
The release control checks that a pet can still go home after reload when
the owner is away. A visitor cannot cancel the order.

## Defending a lost nest

A kingfisher struck a fox after its burrow disappeared, another species
replaced the nest, its only egg went missing, or its last chick died. Two
calls to stop the defence also cleared a different target. Five of seven
checks failed. The bird now guards the original position, verifies the
loaded nest and species, and rechecks the egg or a live chick before
attacking. It remembers a nearby chick to avoid a new search every tick.
Cleanup only clears the goal's own target. With the same random seed, both
an intact clutch and a hatched chick still prompted a defensive strike.

## Hyena clans sharing a kill

Four hungry hyenas started chewing at the same time. After 31 ticks the
test used `tickRunningGoals(false)` for the last bite. All four gained health
from three portions. A leash on the last tick also failed to stop a meal,
and a saved and reloaded hyena immediately ate a second meal. Three of
four checks failed. The single uninterrupted meal was the control.

Each hyena now checks its eligibility and the remaining portions before
acting. Only the existing 12,000-tick cooldown is saved as `FedUntil`.
The shared scraps stay temporary, and saves without the field load with
no cooldown.

## Visitors leaving during a warning or a follow

An adult giraffe kicked after the attacker was removed or changed levels
on the last warning tick. It also cleared a newer attacker when the original
goal stopped. It now checks the original attacker on the kick tick, and
cleanup releases only that attacker. A nearby survival player still receives
the usual response.

A sable followed the wrong player after another friend fed it or the
original visitor changed levels. It looked at a removed visitor on the
intervening tick. Reload retained trust but lost both the active follow
period and the short feeding interval. A sable now checks the current
trusted visitor before looking or walking. It saves the latest feeding
time and the remaining follow period as an absolute expiry. Loading a
missing or unreadable player ID leaves the animal free to choose again.

The dimension checks switch a mock server player's level while keeping
coordinates fixed, then restore it. They exercise the state after transfer,
without generating a portal. The giraffe checks observe the kick state.
Eight cases failed before the changes. All 11 checks passed afterward,
including the two ordinary interactions and Fabric's built-in check.

## Meerkat homes and shared burrows

Reapplying data without a warren or its owner kept the former founder.
A member also continued using a living founder that had moved to another
site, and the old entrance marker outlived the move. Loading now replaces
the home and owner together. Only a member still responsible for that
warren can own its entrances. A moved founder's old marker expires on its
periodic check. The feeding cooldown now survives reload as well.

A meerkat entered a sealed hole and stayed hidden after the ground was
removed or the warren moved. The shared burrowing goal now filters out
unloaded, blocked, flooded and undiggable mouths before claiming one.
It checks the chosen mouth and current home while occupied. Losing either
releases the claim and resets the hidden state. The fixture sets arrival
at the chosen entrance, then runs the ordinary sinking and hiding ticks.

Eight of the eleven new checks failed on the original classes. All 22
checks passed with the visitor cases included. Controls exercised an
intact shelter, a saved warren and a member taking over after a death.

## Crane invitations and kingfisher mates

The first crane invited a partner. The partner accepted in `canUse()`,
then the first crane stopped before the second called `start()`. This
sequence reproduced a `NullPointerException` assigning `partner` at the
original `Crane$Dance.start` line 81. This is a controlled interruption
between goal calls. The test does not establish how often it occurs in
ordinary play.

The dance now checks the invitation and the partner again before pairing.
A removed crane cannot start a dance, and a late offer cannot split an
existing pair. A valid invitation still starts the shared display.

A kingfisher with four eggs stayed in the laying phase after its mate
left. Another let a dead mate relieve it, and an unrelated fox's UUID
was accepted for laying. Nest sharing and relief now require a live mate
of the same species. A complete clutch can be incubated by one parent.
An empty nest still needs a mate for the first egg.

Six of the nine new cases failed before the changes. The combined
isolated run passed all 31 checks, including Fabric's built-in check.

## Interrupted ground feeding

On 26.3 vanilla mob pickup checks `MOB_GRIEFING`. A wolf could still
collect beef when the rule changed during its stoop. It also took a
replacement chicken on the very tick the beef disappeared. Shared
ground pickup now rechecks the rule, pickup delay, name and nearby
thrower. A replacement item requires a fresh stoop. A wolf may finish
its current mouthful after a rule change. A wolverine leaves a newly
named meal in its hand.

Bearded vultures apply the same protections to bones both at pickup
and on impact. A bone claimed by a nearby player during the fall used
to turn into bone meal and heal the bird.

Eight checks failed before these changes. All 12 passed after the fix,
including Fabric's built-in check. The isolated runner calls each
public scenario in `InterruptedWildlifeChecks` through a temporary
GameTest class. Each rule change is restored in a finally block.

## Parent links, leads and passenger transfers

An opossum could lose a lead attached during the approach. The mapped
26.3 `Mob.startRiding` drops the leash after a successful mount. The
ride goal now rechecks the lead, parent identity, level and range before
boarding. A self-link or a link to another species used to prevent
adoption. A temporarily busy parent still keeps its family link.

Transferring a young opossum or gorilla to another eligible adult and
saving the passenger tree restored the old parent UUID. The carrier now
records its ID on the young animal when boarding succeeds, including
when loading passengers. Other vehicles cannot change this ID.

Six cases failed in the initial 23-check run. Two more cases cover the
start of the approach with a lead or a distant parent. All 25 checks
passed, including passenger-tree reloads and Fabric's built-in check.

## Jacana chicks sheltering under a wing

The first server tick after a passenger-tree reload ejected both
chicks because the release time was missing. Saving now preserves
the remaining shelter time, capped at 104 ticks. Saves without this
field keep the previous immediate release. A chick that grows up
leaves independently. Attaching a lead to the adult before pickup
stops the gathering tick.

Three of five new tests failed before the change. The isolated
30-check run passed, including a save 40 ticks into shelter and
checks immediately after loading and on both sides of the timeout.
The fixture uses a survival player in the test level because the 26.3
in-level server mock always reports creative mode.

## Bowerbird flowers and lynx kills

A bowerbird continued to push its selected cornflower after a nearby
player claimed it, the flower was named, pickup was disabled or mob
griefing was switched off. The bird now rechecks both the display and
the item before moving it. A lynx still hunts when mob griefing is off
but leaves the rabbit drop on the ground.

Five of seven new tests failed before these changes. All 37 checks
passed after the changes. Two controls verify ordinary movement of a
loose flower and normal consumption of a freshly killed rabbit. The
cached mod predates a dependency of the current lynx class, so the
isolated compile included the current stock dependencies unchanged.

## Orphans finding an eligible adult

A gorilla infant with a saved silverback ID waited for an adult that
could never carry it. A joey could follow itself or a male on reload,
or reject a nearby pouch during an alarm after its mother vanished.
The ride goal now distinguishes adults capable of carrying young from
carriers temporarily unavailable. The joey checks its saved mother
before accepting another adult. A kitten ignores links to juveniles,
including itself, and clears its cached mother when reading changed data.

Six of eight new checks failed before these changes. All 45 checks
passed afterwards. The joey cases include an actual alarm from a hit,
an absent mother and a busy mother whose pouch is already occupied.

## Grazing on a changed patch

A kangaroo rerolled its one-in-fourteen chance to start on every
continuation check, interrupting a 60-tick bite. `GrazeGoal.startWhen`
now handles the initial roll. An alarm still interrupts a meal.

Grazers received food after a grass block was replaced with dirt,
covered by stone or left five blocks below them. They also received
food if they boarded a boat, lost the claim or stopped being hungry on
the final tick. The goal checks the patch with the same rules as the
initial search, verifies the claim and resets the bite when out of
reach. Ordinary grazing leaves the blocks intact even with mob griefing
disabled.

Six of the first seven grazing cases failed before the fix. A separate
claim-transfer check failed before the claim refresh was checked at
the bite. The combined isolated run passed 83 checks, comprising
52 from `InterruptedWildlifeChecks`, 30 from `SocialHabitatChecks` and
Fabric's built-in check. Across the interrupted feeding, family and
grazing runs, 35 distinct scenarios failed before their fixes. The
shared test registration and production server were untouched.

## Fox chase endings

Seven of the first ten isolated checks failed. A fox lost the cooldown
for a kill when vanilla cleared its target before the next running tick.
Conversely, a wounded hare that was discarded or died from a fall could
count as a meal. Losing a target, a name tag, or becoming unable to hunt
also bypassed the intended break.

Both stop paths now finish a chase once and leave a replacement target
alone. A fatal hit by the fox gives the usual 6,000 to 12,000 tick
meal cooldown. Other endings give the existing 1,200 tick break.
All ten checks passed, including Fabric's built-in check. These and
the following cases use a separate temporary wrapper for the public
methods of `HuntInterruptionChecks`.

## Stalking predators interrupted during damage

A rabbit test double stopped a snow leopard's goal during the real
damage call. The original `StalkGoal.tick` dereferenced the cleared
`quarry` at line 101 and threw a NullPointerException. The goal now
checks that the same hunt and prey survived the callback before
reading the result. Discarding prey or a fatal hit from another source
no longer advances the kill clock. Alarmed and removed hunters cannot
strike between selector checks.

The failed hunt delay was counted in selector polls. Asking 1,300 times
in one game tick bypassed the one-minute break. It now uses game time,
and repeated stops leave the clock alone. Six of the seven new cases
failed before the fix. All 17 isolated checks passed afterwards.

## Lion pounces and sharing a kill

In a second damage-callback reproduction, a lion ended its hunt during
the pounce and then tried to mark the cleared party as finished. This
threw a NullPointerException on the ninth game tick. Two more cases
showed that an alarm did not cancel the strike and that removing prey
could feed the pride.

The lion checks that it still belongs to the same active hunt with a
live, calm caller and that its hit killed the prey before sharing.
All 21 checks passed, including normal kill sharing. The four new cases
use an animal test double with the ostrich type to exercise the damage
callback without installing a global listener. They restore the
test clock in the same tick as the initial prey selection.

## Interrupted badger and meerkat digs

Badgers received food from a replaced floor, a distant dig or a patch
reclaimed by another animal. A threat display on the last tick also
failed to stop the meal. Meerkats continued digging across the same
three site changes and through an alarm. Both species now recheck
the dig site, claim and animal between selector passes.

Eight of ten new cases failed before the changes. All 31 checks
passed afterwards. The controls complete real dry digs on dirt and
verify that the cosmetic digging leaves the ground intact. Cleanup
retains a rival's claim. The isolated compile includes the unmodified
sound definitions needed by the current badger class.

## Hornbill fruit trips

Removing the branch on the last picking tick still produced fruit.
Losing the nesting log, attaching a lead or injuring the bird on the
last passing tick still recorded a delivery. The hornbill now checks
the active trip before moving or changing stages. A fruit already
picked can still be delivered after its original branch disappears.

Four of the six new scenarios failed before the fix. All 37 checks
passed in the isolated hunting and foraging run.

## Emergency manatee surfacing

The isolated 26.3 server passed the seven existing manatee GameTests and
Fabric's built-in test. I left the production code and assertions unchanged.
The exact 26.4.1 incident has no confirmed cause on 26.3.

- With seed 37, the 55% reserve setup passed 2,048 manual trials at four
  positions including the reported grid origin (-8122341, 4, -2087157)
  plus the meadow offset (3, 121, 3). A second sweep of 1,152 dives from
  seven blocks of water included other seeds and initial AI tick phases.
  All reached the breathing pose at 9,000 air within 165 steps.
- Another 1,120 trials varied the initial tick, rest timer and distance
  to a bank while forcing the minimum 50-tick breath. All passed. Pools
  must be separated so a dive cannot target grass behind another bank.
- In a separate world, all 24 server-ticked animals passed, including
  12 with random swimming enabled. Support any suspended sand floor with
  sandstone for this check. Otherwise gravity drops the sand and drains
  water into lower pools. The original manual test finishes inside one
  world tick, before sand can fall.
- At 54% reserve, 3 of 1,536 trials missed the simultaneous full-air and
  breathing-pose check. A reproducible case used seed 106, initial tick
  count 9 and an odd entity ID. The manatee had 8,959 air in `BREATHE`
  on step 113 and 9,000 in `IDLE` on step 114, above water both times.
  The goal selector can end a completed breath during the refill tick.
  This is a sampling issue in those trials. A final pose alone cannot
  tell a missed breath from a completed one. For a recurrence at 55%,
  record the first breathing tick, last breathing air, first full-air
  tick and eye immersion alongside the existing end-state diagnostics.

## Lynx ambushes

The lynx used to spend the 2,400-tick rest by counting selector calls.
It also kept lying in a fern after removal of the fern, loss of ground
or claim, displacement, or a change to a kitten. It now waits for the
game-time deadline and checks the spot on arrival and every 20 ticks
during approach and waiting. Moving away ends concealment. Leaving
cover releases the lynx's own claim once, including when a chase begins.

Seven of eight new cases failed before the patch. The intact fern control
passed throughout. All 45 checks passed in the isolated hunting run,
including Fabric's built-in check.

## Dipper riverbed interruptions

A late goal tick after `stop()` dereferenced a cleared spot at
`Dipper.BedWalkGoal.tick`. The old dive could also move a bird after
it boarded a boat, keep walking after injury, a change to a chick or a
lost claim, and fly toward a drained bed. Picking the same spot twice
released the newly renewed claim.

The walk now closes once, releases only its own reservation and cancels
only a flight still headed to its landing. The bird retains any newer
escape flight. The tests use one stream cell with all eight neighboring
spots reserved, forcing repeat selection without relying on chance.
Nine cases failed before the change, including the null pointer. The
normal dive and return control passed. All 55 checks passed afterward
in the isolated 26.3 hunting run with Fabric's built-in check.

## Pika harvests and gerenuk bites

On a reduced AI tick, a pika clipped a block of stone that had replaced
its flower. It could heal and finish the trip after losing its cache,
being led or injured, or having the goal stopped. It now checks the
rooted plant until clipping and the cache until delivery. A sprig already
in its mouth survives removal of the plant.

A gerenuk could heal on bite 42 after its leaves, trunk or supporting
floor vanished, the reach was blocked, it was hurt or the goal stopped.
It now rechecks the stance and browsing site before feeding. Both goals
clear their destinations and ignore late ticks after stopping.

The old classes failed 11 of the 13 new cases. Both successful feeding
controls passed. The combined 26.3 run passed 67 hunting and foraging
checks and Fabric's built-in check.

## Hummingbird visits

A bird kept sipping after a flower was removed, another bird took its
claim, it was moved five blocks, or it boarded a boat. It also hummed
on arrival at an empty cell. A visit now requires a flower throughout
the approach and hover. The bird must stay within one block of its
hover point and hold the claim through the last sip, before a brood
can receive food. Repeated cleanup leaves a newer activity alone.

Five new cases failed before the change and the uninterrupted control
passed. All 74 checks passed afterward, including Fabric's built-in
test. The combined run used a temporary wrapper for the 73 methods of
`HuntInterruptionChecks` without changing the shared test entrypoints.

## Verification on Minecraft 26.3

The audit scanned main and client Java sources for lifecycle risks and traced
selected goal, passenger, block, and save paths. Runtime checks used a disposable
Fabric GameTest world with cached dependencies, JDK 25 and two active processors.
Tests use the registered `WildlifeBreedingGameTests` class. `AnimalCarryChecks`,
`PredatorChecks` and `ScavengeChecks` supply fixtures and need no additional registration.
For the first seven commits, the comparison run with the cached 0.58.0 animal
classes failed 22 of 25 checks. Another 20 failures were reproduced across
the subsequent vulture, wolf, scavenger, raccoon and wolverine runs. Five
more failed in the sable and lynx checks and three in the glider stay checks.

The 61-check run included the existing `showersBringCollectibleWorms`
test and Fabric's built-in check. The next isolated run omitted the rain
test and added the seven nest defence checks. All 67 passed, including the
five regressions. All 71 passed with the four hyena checks added. Other
suites were outside these runs.

The later `SocialHabitatChecks` cases run separately. A temporary test
class calls each public static method with its own `GameTestHelper`.
The final run used a fresh extraction of the cached 0.58.0 jar with the
tested 26.3 sources compiled over it. These cases do not change the
shared test entrypoints. The 26.3 test helper for an in-level mock
player, `makeMockServerPlayerInLevel()`, is deprecated for removal.

`javap` on the mapped 26.3 jar confirms `LevelChunkSection.getNoiseBiome` and
`fillBiomesFromNoise`. The rain test uses those methods both to set the test
biome and to restore the copied sections. The full test class compiles on 26.3.
