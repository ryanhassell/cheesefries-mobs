# Channel catfish · Scattered ink spots

The fish in `art/0.19.0` and `CatfishModel` is a channel catfish, *Ictalurus punctatus*. The [Missouri Department of Conservation](https://mdc.mo.gov/discover-nature/field-guide/channel-catfish) describes individuals with few to many rounded dark marks on the back and sides. Compare [L. M. Page’s close pair of flank spots](https://www.floridamuseum.ufl.edu/wp-content/uploads/sites/59/2017/07/channelcat.jpg) with [Noel M. Burkhead’s finer speckles](https://www.floridamuseum.ufl.edu/wp-content/uploads/sites/59/2017/07/Ictalurus_punctatus2.jpg) in the [Florida Museum account](https://www.floridamuseum.ufl.edu/fish/catfish/ictaluridae/channel-catfish/).

The smallest and largest fish can lack spots. [South Carolina DNR](https://www.dnr.sc.gov/fish/species/channelcatfish.html) also reports fading on larger adults. The game uses the normal spawn scale range of 0.8 to 1.2 for this ordinary appearance. Scale is only a game rule. Neither exact age nor persistence of these dots throughout life can be inferred from it.

The six hand-placed grids in `spots.art` add four marks to the upper surface and six to each flank. All 16 marks fit opaque cells on the two trunk sections. The original shading remains between dots. The lower sides, head, whiskers, fins and forked tail stay intact. One pixel is the smallest mark this sheet can show. The placement is an interpretation of the photographs.

The six stamps at the end of `../0.62.106/field-coats/brushes.tsv` use palette positions 1–4 in the same order as `spots.art`. Run the field-coats bake to reproduce `textures/coat/catfish.field_a/catfish.png` from the original 32 × 64 skin. The piebald has its own existing sheet.
