# Pacific walrus · paired upper tusks

These two independently painted, 64 × 128 Pixel Studio sheets are for the paired-tusk appearance only. The cow and calf share `walrus.art`. The warmer adult bull uses `walrus_bull.art`. There is no swap of the ordinary texture.

[Fay, 1982, figure 94, left](https://www.arlis.org/docs/vol1/FWS/1982/7876972.pdf#page=142) documents a Pacific walrus with paired extra upper canines. The teeth identify this form. The two coats are artistic interpretations of the ordinary browns, jaw shadows and bristle wear. The figure supplies anatomical evidence only.

The editable models retain the 13 UV owners of `art/0.15.0/walrus`, with 10 model pixels per block. The skin covers 78 faces. Front and rear left teeth share the panel starting at (22,99), and both right teeth share (30,99). The game model positions and scales the two extra teeth. The two-tooth Blockbench files describe the skin layout and omit the repeated instances.

With the Pixel Studio scripts on hand, assemble both sources into an empty scratch folder. The outputs belong in `assets/realistic_worldgen/textures/coat/walrus`.

```text
python -B <pixel-studio>/scripts/assemble.py walrus.art --out <scratch>
python -B <pixel-studio>/scripts/assemble.py walrus_bull.art --out <scratch>
```
