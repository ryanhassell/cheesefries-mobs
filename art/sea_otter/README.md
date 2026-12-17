# Sea otter

The [Blockbench model](sea_otter.bbmodel) contains 16 boxes with a 128 by 64
skin. One unit is one sixteenth of a block. [The model source](sea_otter.model.json)
includes a turn and a swimming pose. The adult and pup share [the same face grids](sea_otter.art).
The pup uses a warmer palette and a shorter body.

[SeaOtterModel.java](../../src/client/java/org/realisticworldgen/client/SeaOtterModel.java)
adds the roll, strokes, feeding and grooming poses, the pup's riding position and
the shore gait. The Minecraft skins also contain the existing stone, food and
kelp artwork in the unused space below the body parts.

I studied the nose and paws in [this front view](https://commons.wikimedia.org/wiki/File:Enhydra_lutris_sea_otter_face_photo.jpg)
and the coat colors in [Michael L. Baird's mother and pup photograph](https://commons.wikimedia.org/wiki/File:A_newborn_baby_Sea_Otter,_Enhydra_lutris,_Morro_Bay.jpg).
The geometry and pixel art are original.
