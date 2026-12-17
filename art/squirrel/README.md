# Woodland squirrel

Open [squirrel.bbmodel](squirrel.bbmodel) in Blockbench to inspect the rest pose.
The 13 boxes use a 128 by 32 skin. The kit shares the layout and has a lighter
coat. The game scales it around the feet, enlarges its head slightly and shortens
the brush. The idle pose keeps all four paws down.

The model and texture sources are [squirrel.model.json](squirrel.model.json) and
[squirrel.art](squirrel.art). The Java rig in [SquirrelModel](../../src/client/java/org/realisticworldgen/client/SquirrelModel.java)
uses 32 skin units per block. The renderer attaches the World Generator acorn or
spruce cone to the moving muzzle.

I used [Staring squirrel by hedera.baltica](https://commons.wikimedia.org/wiki/File:Staring_squirrel_(28707579810).jpg)
as a reference for the face and coat. The geometry and pixel art are original.
