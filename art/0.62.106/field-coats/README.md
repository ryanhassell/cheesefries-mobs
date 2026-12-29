# Wildlife field coats

Edit these drawings in native skin pixels. Running `./gradlew paintCoats` with JDK 25 rebuilds the complete set under `build/field-coats/assets/realistic_worldgen/textures/coat/`. For a local five-mod build, pass `-PlocalMods=/path/to/matching/jars`. The task does not change the distributed PNGs. Review the resulting sheets, then copy only approved assets to the matching paths under `src/main/resources/assets/realistic_worldgen/`. Run `./gradlew test --tests '*JournalCoatTests'` to check the packaged paths, coverage, cutouts and dimensions.

The game uses a finished PNG for each local animal skin. Original Minecraft forms load the unchanged native artwork. Only a separately rolled field pattern on a compatible animal can use a new transparent layer. Equipment, body layers and base patterns remain available to the renderer. See `sheets.tsv` for the full list of local skins and Minecraft overlays, including young, resting and seasonal appearances. The base bodies live under `textures/entity/`.

## Registration

Check the wildlife tables under `src/main/resources/data/realistic_worldgen/` before drawing.

* `wildlife_morphs.tsv` lists ordinary and rare slots. A dash in the rare column disables that roll.
* `wildlife_appearances.tsv` names each new field or lore design, its compatible host, markings and source. Use the exact Minecraft form ID when a design depends on a specific coat. Keep fictional lore separate.
* `wildlife_studies.tsv` gives field notes for existing named forms.
* `wildlife_records.tsv` gives the in-game account for each documented real-world shiny in the appearance ledger.
* `wildlife_markings.tsv` supplies masks for the rare pattern painter.
* `wildlife_local_marks.tsv` pairs ordinary form IDs with their habitat clues in the field guide.

Keep original Minecraft identifiers and sheets intact. Give additional field forms their own keys. When retiring a slot or changing its meaning, check `WildlifeMigration` and regenerate the current advancements with `tools/build_wildlife_advancements.py`. Retain the previous advancement records for existing worlds.

## Drawing a coat

* Use the species key for a shiny and `species.form` for an ordinary drawing. Keep the form IDs stable in existing saves.
* `sheets.tsv` lists species, form, source texture ID, native width, native height and selection mode. In `selected` mode only explicit selectors can paint that sheet.
* `brushes.tsv` uses four tab-separated fields. They give the design, top-left position, RGB colors and pixel grid. Positions look like `moose.png:10,28`. A comma between selectors requires both to match the texture path. Prefix a selector with `!` to exclude it. A position of just `10,28` applies to every unfiltered sheet for the design.
* Each row ends with the grid. Separate scanlines with `/`, leave a pixel untouched with `.`, or index the row's comma-separated hex colors with digits 1 through 9. The origin is the top left. Preserve the source alpha, eyes and linework.
* The common coat masks in `zones.tsv` and rare markings in `src/main/resources/data/realistic_worldgen/wildlife_markings.tsv` both use the RarePattern format. Ink numbers 0, 1 and 2 select the body, accent and trim ramps. Ink 3 protects an area such as the moose's antlers. Explicit brush strokes are stamped last.

Inspect `build/field-coats/tables/report.tsv` for the output ID, grid count and painted area of each sheet. Resolve any overflow, missing ink, unused grids or overlapping marks in `review.tsv`. The painter and source tables stay outside the game jar.
