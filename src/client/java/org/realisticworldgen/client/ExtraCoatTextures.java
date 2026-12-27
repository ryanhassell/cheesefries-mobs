package org.realisticworldgen.client;

import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** Age selects the source sheet. The shared skin renderer applies the chosen coat once. */
final class ExtraCoatTextures {
    private final Identifier adult;
    private final Identifier young;

    ExtraCoatTextures(String path, String youngSuffix) {
        String stem = "textures/entity/" + path;
        adult = Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, stem + ".png");
        young = youngSuffix.isEmpty() ? adult : adult.withPath(stem + youngSuffix + ".png");
    }

    Identifier get(String form, boolean baby) {
        return baby ? young : adult;
    }
}
