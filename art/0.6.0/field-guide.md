# Cheesefries’ Mobs 0.6.0 field guide

[Download the guide](https://github.com/ryanhassell/cheesefries-mobs/releases/download/v0.6.0/Cheesefries-field-guide-0.6.0.zip). Extract the whole ZIP and open `index.html` in a browser. Keep the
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
- [The movement table](motion.csv) lists one featured movement per mob. Each of the 117
  model examples has a distinct sequence of changes to its parts. The
  four sprite animals use their own frame sequences.
- [The full clip list](clips.csv) lists 1,450 playable clips across 211 views. These include
  variations on shared movements. Each clip contains at least two distinct
  frames. Select Play sheet to see the featured movements together.

The studio renders sample the released models at 16 points in each motion
and scale each portrait to fit. Alternate coats and young animals can
show the full range of a shared model. The game decides which actions
they actually use. Carried items, world movement, lighting, particles and
sound can differ in the game.

## Verification

The browser test opened all seven collections, loaded the movement data
for all 211 views and decoded a sample from each of the 1,450 clips.
It also checked action search, scrubbing and switching between movements
for the snow leopard, adult brown bear and cub. The 121 featured examples
have different rendered sequences. Matching poses can still occur within
two sequences.

The SHA-256 of the 0.6.0 guide ZIP is
`108108373c2ebbbf8d65de13bd69b00699ee1aca770b279b883b5dbbf4b625ed`.
