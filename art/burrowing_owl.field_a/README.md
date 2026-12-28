# White spotting on the Burrowing Owl

![Standard and white-spotted adults with folded and spread wings, and unchanged chicks](preview.png)

The [Cornell Lab of Ornithology](https://www.allaboutbirds.org/guide/burrowing_owl/id) describes whiter spots in Florida and the Caribbean than in western populations of *Athene cunicularia*. The [US Fish and Wildlife Service](https://www.fws.gov/species/burrowing-owl-athene-cunicularia) describes the mottled brown and white back and reduced markings on juveniles. The game treats this variation as an ordinary adult field mark. The 1 in 16 draw is a gameplay choice. It makes no claim about real frequencies, ancestry, sex or geography.

## Artwork

[The typed 64 × 64 sheet](adult.art) retains the adult half of [the original flat atlas](../0.18.0/owlets.art). That half reproduced the r129 adult texture pixel for pixel before painting. Existing project renders of the standing adult and bird in flight guided the work. Two new inks distinguish bright feather tips from the shaded edges of the spots.

Hand-painted changes cover 48 opaque pixels on the upper and lower back, both outer wings, and the top, leading and trailing edges of each folded wing. Brown gaps separate the marks at the elbows. The two outer wing spots follow different feather directions. The eyes, brows, crown, bill, breast, underside, dark tips, legs and alpha are original. The standard adult and chick files remain untouched.

Pixel Studio passed on the second independent [review](verdict.md). Small UV faces trigger contrast, isolated pixel and single-row warnings. The comparison above uses the r129 model and its animation poses in an offline renderer so the assembled folds and flight feathers can be checked. It includes the same chick twice to show the age boundary.

Git uses LF and omits a final blank line from the review input. Every palette entry and typed row is the same. Both versions assemble to the same PNG.

Rebuild with Pixel Studio using `python <pixel-studio>/scripts/assemble.py adult.art --out <output-directory>` and compare the result to [the packaged texture](../../src/main/resources/assets/realistic_worldgen/textures/coat/burrowing_owl.field_a/adult.png).

| File | SHA-256 |
| --- | --- |
| Pixel Studio review input | `08576b0b8d6ace19833c1d33fcc78d518ec0cb7e1417df0f37e81e48a3f95bc5` |
| adult.art in Git | `967b8df6b497c3064b2c9a1b27cbab179965ea48c9f6bdad9a31f743d93a40d7` |
| adult.png | `ef2d8dd2e000d2a548b289232f933f8ac7e0a23c27e7509f8f45db5b62e3acce` |
