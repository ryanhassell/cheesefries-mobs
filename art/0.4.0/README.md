# Mobs 0.4.0

This release updates 14 adult skins, the proportions of nine adult models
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

The Mobs build passed 46 tests. A Fabric client tracked all 121 entries,
observed both penguin species call and settle, and saw a provoked snow
leopard hiss and swipe. A shallow pool test also tracked ducks, herons
and flamingos as they visited feeding areas. The client saved and reopened
the planet. The 373 entity textures and 601 client classes match the
review build byte for byte.

## Using the guide

Download and extract [the field guide](https://github.com/ryanhassell/cheesefries-mobs/releases/download/v0.4.0/Cheesefries-field-guide-0.4.0.zip).
Open `index.html` locally to browse the animations. The two PNG sheets
show all 121 entries and 90 extra views, including 36 young animals.
