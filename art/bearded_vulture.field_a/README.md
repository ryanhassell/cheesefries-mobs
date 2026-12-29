# Bearded Vulture • Broken collar

The Bearded Vulture (*Gypaetus barbatus*) can show an uneven dark collar high on the breast. The [Enciclopedia Virtual de los Vertebrados Españoles](https://www.vertebradosibericos.org/aves/identificacion/gypbarid.html) describes a variable break in the band in European and western Asian birds. [Oiseaux.net](https://www.oiseaux.net/en/oiseaux/bearded.vulture.html) notes differences in how clearly the mark shows. The game represents the more distinct end of that variation as one ordinary field pattern. It makes no claim of a distinct genetic morph, real-world frequency, age class or seasonal change.

The orange tint of the breast has a separate cause. [Studies of ochre bathing](https://pmc.ncbi.nlm.nih.gov/articles/PMC6525594/) link it to iron oxide on the feathers. The character can still pick up and lose this stain. The same collar appears on both skins.

## Visual references

Francesco Veronesi’s [side view](https://commons.wikimedia.org/wiki/File:Bearded_Vulture_-_Catalan_Pyrenees_-_Spain_(25098398432).jpg) and [front view with a bone](https://commons.wikimedia.org/wiki/File:Bearded_Vulture_swallowing_a_big_bone_-_Catalan_Pyrenees_-_Spain.jpg) from the Catalan Pyrenees ([CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0/)) show how dark shafts near the shoulder run into lighter feathers toward the middle of the breast. Both photographs are in the project's woodland240 reference library under `bearded_vulture/sources` as `profile.jpg` and `bone.jpg`. The patch contains only original art and no photographic pixels.

## Painting and review

[Compare four views](preview.png) using the r131 Java model offline. The top row shows the original bird and the lower row shows the field pattern. The shoulder view checks the turn around the edge of the breast. The flight view shows the central break below the beard.

[collar.art](collar.art) stores the sparse hand-entered Pixel Studio drawing. The three selected stamps in [brushes.tsv](../0.62.106/field-coats/brushes.tsv) use five original feather tones. The two rows in [sheets.tsv](../0.62.106/field-coats/sheets.tsv) select both existing 128 × 64 source sheets. One 8 × 3 grid sits on the front face at (14,17). Two 3 × 3 grids at (11,16) and (22,16) turn onto the shoulders. The shorter inner tip and staggered notch make the two halves uneven. The two middle columns show the native breast color. Dots preserve the underlying skin.

Rebuild using the standard [paintCoats workflow](../0.62.106/field-coats/README.md). Expected files are `textures/coat/bearded_vulture.field_a/bearded_vulture.png` and `textures/coat/bearded_vulture.field_a/bearded_vulture_ochre.png`. The brush table changes the same 17 opaque pixels in each and keeps all alpha values. The original body, face, neck, beard, wings, tail and animation remain intact outside the collar.

The [second review](verdict.md) checks both completed skins. The first review identified mirrored feather tips. The second version shortens one of them and shifts the shoulder notch. The review hash refers to the studio file before Git line-ending normalization.
