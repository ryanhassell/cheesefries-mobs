# Bluegill • Pale fin rims

[Species Profiles for Stocking, p. 26](https://extension.rwfm.tamu.edu/wp-content/uploads/sites/8/2013/10/Species-Profiles-for-Stocking.pdf#page=1) describes narrow yellow or white fin edges on some mature coppernose bluegill. [Louisiana Sea Grant, *Lagniappe*, p. 7](https://www.seagrantfish.lsu.edu/pdfs/lagniappe/2008/01-04-2008.pdf#page=7) identifies white fin edges as a feature of this Florida form of bluegill.

This ordinary drawing emphasizes the margins on the dorsal and caudal fins of the existing Bluegill (*Lepomis macrochirus*). It represents a feature documented within the species. The field entry makes no claim about a fish's ancestry, sex, age, or the frequency of this look in the wild. Its fixed edges are independent of stress, water color, courtship and nest defense. The original orange and gold breasts, dark gill flaps, olive bars and blue cheeks remain visible.

## Reference and paint

[American Sport Fish’s coppernose profile](https://americansportfish.com/fish-stocking-2/coppernose-bluegill/) and [Adam Young’s Panfish Nation guide](https://panfishnation.com/coppernose-bluegill/) provided the side profile and a close look at the pale dorsal ray tips. The photographs served as visual references only. No source photos or sampled pixels are distributed in this patch.

[Compare the four poses](preview.png) on the original r132 Java rig. A male hovers, a female swims in the opposite direction and the last two males fan and guard a nest. These are offline model renders. The upper row shows the standard skins and the lower row shows Pale fin rims.

The [hand-entered Pixel Studio layer](rims.art) matches two stamps in [brushes.tsv](../0.62.106/field-coats/brushes.tsv). The [sheet manifest](../0.62.106/field-coats/sheets.tsv) selects both native 32 × 20 skins. The two halves of each stamp face opposite directions on a single thin plane. Color order reverses across the shared edge.

| Fin | Painted atlas coordinates |
| --- | --- |
| Dorsal | y5, x18–22 and the reverse face at x23–27 |
| Tail lobes | x18 and x21 at y10, y11, y13 and y14 |
| Tail notch | x19 and x20 at y12, preserving the two outer cutouts |

The cream and ivory glints follow the fin tips. A deeper straw shade steps inward at the center of the tail. Dots preserve the native sheet. Each skin changes exactly 20 opaque pixels, with every other pixel and all alpha values unchanged.

Run the standard [paintCoats workflow](../0.62.106/field-coats/README.md) to rebuild `textures/coat/bluegill.field_a/male.png` and `textures/coat/bluegill.field_a/female.png`. [Independent review](verdict.md) passed round one. Its hash identifies the studio copy before Git line-ending normalization. The packaged layer reassembles to identical ink.
