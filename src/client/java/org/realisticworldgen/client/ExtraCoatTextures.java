package org.realisticworldgen.client;

import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.ExtraCoats;

import java.util.HashMap;
import java.util.Map;

/** Build the identifiers once, including any separate juvenile skin, from the collection's form keys. */
final class ExtraCoatTextures {
    private record Skins(Identifier adult, Identifier young) {}
    private final Map<String, Skins> textures = new HashMap<>();

    ExtraCoatTextures(String path, String youngSuffix) {
        for (String form : ExtraCoats.catalog().get(path)) {
            String suffix = form.equals("base") ? ".png" : "_" + form + ".png";
            String stem = "textures/entity/" + path;
            Identifier adult = Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, stem + suffix);
            Identifier young = youngSuffix.isEmpty() ? adult : adult.withPath(stem + youngSuffix + suffix);
            textures.put(form, new Skins(adult, young));
        }
    }

    Identifier get(String form, boolean baby) {
        Skins skins = textures.get(form);
        return baby ? skins.young() : skins.adult();
    }
}
