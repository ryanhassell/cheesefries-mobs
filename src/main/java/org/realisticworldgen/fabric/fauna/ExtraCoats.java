package org.realisticworldgen.fabric.fauna;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Shared by the collection and renderers. Age, spawn timing and client state never reroll a coat. */
public final class ExtraCoats {
    private static final List<String> FORMS = List.of("base", "warm", "pale", "shiny");
    private static final Map<String, List<String>> CATALOG;

    static {
        var species = new LinkedHashMap<String, List<String>>();
        for (String path : List.of("squirrel", "sea_otter", "capybara")) species.put(path, FORMS);
        CATALOG = Collections.unmodifiableMap(species);
    }

    private ExtraCoats() {}

    public static Map<String, List<String>> catalog() {
        return CATALOG;
    }

    public static String variant(String entityPath, net.minecraft.world.entity.Entity animal) {
        return CATALOG.containsKey(entityPath) ? FORMS.get(ShinyCharm.coat(animal)) : "base";
    }

    public static String variant(String entityPath, UUID uuid) {
        if (!CATALOG.containsKey(entityPath)) return "base";
        return FORMS.get(ordinaryOrRare(uuid));
    }

    static byte ordinaryOrRare(UUID uuid) {
        if (RareCoat.present(uuid)) return ShinyCharm.SHINY;
        return ordinary(uuid);
    }

    static byte ordinary(UUID uuid) {
        // Use the whole identity for the common 70/15/15 split, independent of the rare roll's low bits.
        int roll = Integer.remainderUnsigned(uuid.hashCode(), 100);
        return (byte)(roll < 70 ? 0 : roll < 85 ? 1 : 2);
    }
}
