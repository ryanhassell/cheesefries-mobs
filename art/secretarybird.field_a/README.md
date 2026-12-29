# Secretarybird · Pale-edged wrist feathers

In the [paired views](preview.png), look at the lower front of each folded wing. A few dark feathers end in a straw-grey fringe. The shorter patch on the outer wing comes into view as the bird opens its wings. The marks follow the two moving parts at each wrist.

## Field evidence

The game’s `SecretarybirdContent` places the bird on grassland, including hot savanna. Its crest, bare orange face and long legs identify the secretarybird (*Sagittarius serpentarius*).

[Johann Reinhold Forster’s account, PDF pp. 32–33](https://ca1-tls.edcdn.com/documents/3-description-of-36-animals-english.pdf#page=33) describes some individuals with a few black feathers near the alula, edged in yellow-grey. The entry uses the historical name *Falco serpentarius*. The note at the end identifies the modern species. The [Linnean Society](https://www.linnean.org/research-collections/linnaean-collections/the-johann-reinhold-forster-manuscripts) gives the manuscript’s provenance.

Forster records this variation within the male description. It does not establish a difference between sexes, persistence over successive moults or a population frequency. The game has a single unsexed model. One in sixteen new birds gets this ordinary marking for life as a gameplay choice.

[Research on the alula](https://enstrophy.mae.ufl.edu/publications/MyPapers/2020_Tom_ScientificReports_Alula.pdf#page=1) locates it at the leading edge near the wrist. [SANBI](https://www.sanbi.org/animal-of-the-week/secretarybird/) describes the juvenile shoulder tips and underwing coloration. Those areas stay unchanged. All marks were drawn from scratch.

## Native UVs

The [pixel-studio drawing](wrist.art) uses four independently drawn brushes on the original 64 × 64 atlas. Increasing V points toward the wing’s leading edge. The distal end of the right arm lies at high U, and the left arm runs in the opposite direction. The hand pieces tuck behind the arms at rest. The arm markings alone keep the tips visible in the opening journal pose.

| Upper face | Brush origin | Size | Changed texels |
| --- | --- | --- | ---: |
| `arm_r` | 38, 21 | 4 × 7 | 23 |
| `arm_l` | 10, 33 | 4 × 7 | 22 |
| `hand_r` | 35, 42 | 4 × 4 | 12 |
| `hand_l` | 12, 51 | 4 × 4 | 9 |

The [second review](verdict.md) passed after the left wing’s second tip moved and its outer fringe shortened. The original atlas, model, motion, and every alpha value remain unchanged. These views are offline projections of the game model.

The four [brush rows](../0.62.106/field-coats/brushes.tsv) and the new [sheet row](../0.62.106/field-coats/sheets.tsv) feed [paintCoats](../0.62.106/field-coats/README.md). The rebuilt `textures/coat/secretarybird.field_a/secretarybird.png` matches the approved sparse brush over the native texture pixel for pixel.
