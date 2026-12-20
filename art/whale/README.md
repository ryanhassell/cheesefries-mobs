# Great whale

This humpback keeps the former great whale’s dark mantle, warm barnacle clusters, scalloped pale belly and long white flippers. The proportions, low hooked dorsal and notched flukes follow the [NOAA Fisheries humpback profile and breach photograph](https://www.fisheries.noaa.gov/species/humpback-whale). The earlier rig is in `art/0.16.0/whale-rig.png`.

* The 56 hand-painted face grids in `whale.art` supply the 128 × 256 texture at `src/main/resources/assets/realistic_worldgen/textures/entity/whale.png`.
* `whale.model.json` defines the rig and atlas. At six texels per block the adult is approximately fourteen blocks long. Java reverses Studio X and Y and scales the root by 16/6. Blockbench displays the unscaled art at 37.5% of its game size.
* `whale.clips.json` and the animated `whale.bbmodel` include a 32-frame swim loop and a 28-frame banking study at 15 fps. The fins have two differently painted faces sharing one plane. Each wrist rotates about the full edge of the flipper.
* To reproduce the loop in `WhaleModel`, use CRUISE at full effort with zero individual offset, pitch and turn. One revolution of the stroke plays all 32 frames. In play the motion controller sets the rate and direction. Steering blends into the stroke using the observed turn, so a turn can change direction or end at any time. The bank study illustrates the maximum bend.
