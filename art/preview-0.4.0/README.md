# Mobs 0.4.0 preview 2

This preview updates 14 adult skins, the proportions of nine adult models
and flipper timing for both adult penguins. The snow leopard keeps its
rosettes and large paws with a shorter muzzle and smaller ears.

## Coverage

The client registry yielded 126 entries. Three projectiles, the detached
lizard tail and the burrow entrance are excluded. Of the remaining 121,
117 use models and four use sprite strips. The two volcanic undead are
included. Only mobs in this mod count toward the total.

[The motion table](motion.csv) lists the renderer, featured movement,
duration of the example, and other studio states with visible movement.
The studio sampled 967 named model states. Some names denote the same
action from different views. We rendered the selected example for each
model with a fixed camera and 16 equally spaced poses. A transform
signature measures changes from the first pose, excluding static parts.
For each position, angle, scale and visibility channel we round deltas to
four decimal places, keep the channel type, sort the changing tracks and
hash the resulting list. Each selected example has a signature distinct
from those of all other species in the sample.

Earthworm, ice worm, mole crab and starfish use their original sprite
sequences. These have different images and no model transforms.
The two worms use the same frame cadence. Related species may share
idle poses or locomotion. These studio checks do not verify AI triggers,
lighting, particles or sound.

## Testing

Preview 2 includes the anglerfish, sturgeon and snow leopard fixes from
0.3.2. The Gradle build passed 43 tests. A four-mod Fabric client test
created and reopened a planet with all 121 entries tracked during the run.
The anglerfish completed two scans, both penguin species displayed and
returned to rest, and the provoked adult snow leopard hissed and swiped
once. The previous ten adult and young comparisons still apply. All 373
entity textures and 601 client classes matched the first preview byte for
byte. Studio poses do not guarantee that every AI action fires in a world.
