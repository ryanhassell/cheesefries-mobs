# Blacktip reef shark · Deep dorsal cap

The lower edge of the first dorsal fin’s black patch dips into the pale band. On one side the patch reaches a little farther forward. Watch for the pale band turning back up toward the front of the fin.

[Ormond et al. 2020, figure 3a, panels i and ii](https://www.mdpi.com/2673-1924/1/4/19) show the two faces of a single *Carcharhinus melanopterus* in underwater footage. The shape of the dark boundary guided the drawing. [Mourier’s field comparisons](https://www.johannmourier.com/methods/photo-id) show individual variation and two adults ten years apart. [Lionnet et al. 2025, §§3.1–3.2 and discussion](https://rummerlab.com/papers/Lionnet%20et%20al.%2C%202025%20JFB.pdf#page=6) found differences in patch dimensions and between sides in young sharks. The evidence leaves stability through maturation open. The exact pixel steps are an artistic interpretation.

The two hand-drawn grids in `cap.art` fit the opposite faces of the existing dorsal plane at u30–34 and u35–39, v17–19. Of ten opaque pixels on each side, the original has three dark cells. This drawing has four and five. The silhouette and all pixels outside these faces stay intact.

The two stamps in `../0.62.106/field-coats/brushes.tsv` apply to both 64 × 32 adult skins. Rebuild `textures/coat/reef_shark.field_a/reef_shark.png` and `reef_shark_strike.png` with the field-coats bake. The strike lid stays at (25,6) and (32,6). The pup model has just three opaque cells per face, so the game waits for the adult model to show the new marking. The separate piebald skins still cover both ages.
