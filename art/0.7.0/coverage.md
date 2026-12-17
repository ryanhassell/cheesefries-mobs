# Cheesefries’ Mobs 0.7.0 field guide

[Download the field guide](https://github.com/ryanhassell/cheesefries-mobs/releases/download/v0.7.0/Cheesefries-field-guide-0.7.0.zip). Extract the whole ZIP and open `index.html` in a browser. Keep the
`motions` folder beside it. No network connection is required.

Select a mob to play its featured movement. Use the menu to switch actions
or pause and drag the slider. The arrow keys step through entries outside
the movement menu and slider. Search for an action such as "stalk" or
"swipe" to open directly on it. Choose Everything to include young animals
and other forms. The snow leopard is 105. The adult brown bear is 015
and the cub is V06.

## Coverage

- `all-mobs.png` shows all 121 mobs registered by this mod, including the two
  volcanic undead. Three projectiles, the detached lizard tail and the
  burrow entrance are excluded.
- `variants.png` shows 90 extra views, including 36 young animals.
- `motion.csv` lists one featured movement per mob. Each of the 117
  model examples has a distinct sequence of changes to its parts. The
  four sprite animals use their own frame sequences.
- `clips.csv` lists 1,450 playable clips across 211 views. These include
  variations on shared movements. Each clip contains at least two distinct
  frames. Select Play sheet to see the featured movements together.

The studio renders sample the released models at 16 points in each motion
and scale each portrait to fit. Alternate coats and young animals can
show the full range of a shared model. The game decides which actions
they actually use. Carried items, world movement, lighting, particles and
sound can differ in the game.

## Sable den

![A curled sable between a spruce stump and its hollow trunk](sable-den.png)

The six-block spruce trunk generated on Small, seed 847, with Core, World Generator and Mobs. The open end is at 6621, 126, 6446. A second fresh world generated the same trunk. In this client test we reduced the snow at its entrance to two layers and placed an adult sable nearby. The animal chose the den itself. A seven-layer drift blocked it in the previous test.

![The hollow before the visit](spruce.png)

The change in generation requires a new planet. The [clip table](clips.csv) records the new sleeping pose. All other sable examples still match the previous guide.
