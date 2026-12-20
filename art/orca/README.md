# Orca

The adult measures eight blocks from nose to flukes. The model uses six texels per block. Blockbench assumes sixteen and displays the unscaled art at 37.5% of its in-game size.

* `orca.art` holds the hand-painted face grids. The runtime atlas is `src/main/resources/assets/realistic_worldgen/textures/entity/orca.png`.
* `orca.model.json` defines the joints and atlas layout. Java reverses the Studio X and Y axes and applies a scale of 16/6 to the body. The fin planes use back-face culling so the pale lower surface stays separate from the dark upper one.
* `orca.clips.json` contains one 24-frame swim cycle. The animated `orca.bbmodel` includes the skin and loop. For the same poses in `OrcaModel`, set effort to one, individual to zero and stroke to 0, π/2, π and 3π/2. During play, SwimMotion controls the rate and the model adds steering, surfacing, lunges and bends for the pod's maneuvers.

The tall dorsal, eye patch and flank hook follow the [NOAA bull profile](https://commons.wikimedia.org/wiki/File:Orcinus_orca_NOAA_2.jpg). The darker highlights and tail taper draw on an [underwater photograph of a Pacific orca](https://www.salon.com/2020/12/06/pacific-killer-whales-are-dying-new-research-shows-why_partner/).
