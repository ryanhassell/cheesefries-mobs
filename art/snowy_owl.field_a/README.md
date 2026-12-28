# Snowy Owl · Barred plumage

[Compare the original and barred skins](comparison.png) · [Typed texture](snowy_owl.art) · [Model](snowy_owl.model.json) · [Blockbench copy](snowy_owl.bbmodel) · [Independent review](verdict.md)

## Field marks

The [Irish Rare Birds Committee's account of Snowy Owl plumage](https://www.irbc.ie/notes/snowy/snowy.php) describes broad dark brown marks on the wing feathers, barring on the body and variation in the bands across the tail. [Project SNOWstorm](https://www.projectsnowstorm.org/contribute-photos/) explains how age and sex overlap in the markings and why the flight feathers and tail are useful to study. [Hinterland Who’s Who](https://www.hww.ca/wp-content/uploads/2024/11/snowy-owl-en.pdf) also describes darker markings in first-year birds of both sexes.

The field guide records the visible pattern without assigning sex or age from it. The game gives each new Snowy Owl one ordinary draw in sixteen and keeps that choice for life. This is a collection rule. Wild birds vary over time, and the sources do not establish a one-in-sixteen frequency.

## Artwork and provenance

The base design comes from [the project's original owl](../0.21.0/snowy_owl.art). Its 14-box rig and 64×64 UV layout match the snowy branch of `HuntingOwlModel`. The reference photograph was the existing project study at `Cheesefries/art/coast-forest/snowy_owl/sources/snowy.jpg` (SHA-256 `a0abe6ef314f90f1773611823a23fa2c670a96c4630f455bb509f7652e2e22b8`). It was used for visual reference only and is excluded from the distribution.

I retained the original palette, eyes, bill, white facial disc, feathered legs, feet and wingtip cutouts. I hand-typed new marks on the crown and nape, the breast, the flanks and rump, each upper and lower wing surface and the tail. The pale throat separates two short breast bars. The near and far wing have different groups of dark feathers. The two dark strokes across the tiny tail suggest the banding without representing a diagnostic count.

Pixel Studio assembled the full [game texture](../../src/main/resources/assets/realistic_worldgen/textures/coat/snowy_owl.field_a/snowy_owl.png). The existing renderer selects this artwork for `snowy_owl.field_a`, including on a shoulder or in the field guide. The original `snowy_owl.base` texture is unchanged. The comparison uses the same camera and model for both skins. The lower row is the approved second round.

* Original PNG SHA-256 `c3e2a05d420d44d818ee28052e4123c26ad562fc92e30f6a15edda8ba91c524d`
* Barred PNG SHA-256 `856a151f963cacd285773fb7eb5d9c32cab8c7cfda87d876f3520cb1e0f921d6`
* Reviewed typed artwork SHA-256 (CRLF) `3e00bcb7c02c7baa8ea422209f46f149afc41ac4bef9f71353b29e013f4e6c1e`
* Git-normalized artwork SHA-256 (LF) `400817775a37ed1bf7fcc7540bb11c98b3bdbe797dddd098d82c65b7320c77a2`
