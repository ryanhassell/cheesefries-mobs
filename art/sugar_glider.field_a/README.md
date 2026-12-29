# Sugar glider · Black dorsal stripe

The **Black dorsal stripe** coat gives the woodland sugar glider a narrow dark line between its eyes. The line widens on the crown, crosses the neck and tapers at the rump. The folded membrane has a dark edge. A glide exposes the pale underside and the bushy tail ends in a charcoal brush. The original white glider remains the base form.

[Model comparison](preview.png) · [Hand-painted source](brush.art) · [Independent review](verdict.md)

## Field references

- [Queensland Government, Sugar glider possum](https://www.qld.gov.au/environment/plants-animals/animals/discovering-wildlife/possum/sugar-glider-possum) describes the grey body and the stripe that starts between the eyes.
- [Logan City Council, Gliding Mammals](https://www.logan.qld.gov.au/files/assets/public/v/1/community/documents/gliding_mammals___a_landholders_guide.pdf#page=6) distinguishes the coastal sugar glider (*Petaurus breviceps*) from Krefft’s and savanna gliders. Coastal eucalypt woodland and remnant rainforest fit the game’s warm, well-watered tree cover. The existing spawn rules and species identity stay intact.
- [San Diego Zoo Wildlife Alliance, Physical Characteristics](https://ielc.libguides.com/sdzg/factsheets/sugarglider/characteristics) describes a grey back, pale underside, dark midline and tail tips that can turn black or white. This painting uses a dark tip. The references do not establish how often this combination occurs at any one site.
- The [Queensland Department of Transport and Main Roads species account](https://www.tmr.qld.gov.au/~/media/Projects/E/Eton%20Range%20Peak%20Downs%20Highway/attachmentk.pdf#page=29) describes markings near the eyes and a dark border on the gliding membrane. See the entry for *Petaurus breviceps*.

The two journal choices preserve the existing white appearance and add a naturally striped one. The ordinary one-in-sixteen draw is a game setting. The coat has no seasonal, sex, age or tame-state restriction. The sources inform the design. All new artwork is original.

## Model and texture mapping

I painted 28 grids with eight colors directly on the original 128 × 64 layout. Each of the two complete skins changes 1,003 opaque pixels. Transparent cells in the brush retain the native artwork. The muzzle, feet, grips, pale underside, six blinking eyelid pixels and two square eyes stay intact.

| Body region | Model UV origins | Paint |
|---|---|---|
| Head, body and hindquarters | (26,0), (0,0), (50,0) | Narrow forehead line, cheek shading, wider stripe down the back |
| Tail links in order | (72,0), (88,0), (104,0), (0,12) | Broken grey tufts becoming charcoal near the tip |
| Ears and membranes | (106,12), (114,12), (16,12), (28,12) | Ear rims, darker wing margins and pale lower surfaces |
| Upper legs | (60,12), (68,12), (40,12), (50,12) | Shoulder and hip fur easing into the lighter lower legs |

The shared [brush rows](../0.62.106/field-coats/brushes.tsv) use the `sugar_glider` selector for exactly the two [sheet entries](../0.62.106/field-coats/sheets.tsv). Run the [field-coat bake](../0.62.106/field-coats/README.md) to reproduce the [awake](../../src/main/resources/assets/realistic_worldgen/textures/coat/sugar_glider.field_a/sugar_glider.png) and [eyes-shut](../../src/main/resources/assets/realistic_worldgen/textures/coat/sugar_glider.field_a/sugar_glider_sleep.png) skins. The model comparison uses the native mesh and animation code with offline projection. The eyes-shut frame uses the original and painted sleep textures.
