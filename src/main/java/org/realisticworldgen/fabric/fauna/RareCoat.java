package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import net.minecraft.world.entity.Entity;

/** The original UUID roll is part of the save contract for the first 30 rare forms.
 * Live callers use present(Entity) to include saved results and the Shiny Charm. */
public final class RareCoat {
    public static final int ODDS=1000;
    private RareCoat() {}

    static long roll(UUID uuid) {
        return (uuid.getLeastSignificantBits()&0x3fff_ffff_ffff_ffffL)%ODDS;
    }
    public static boolean present(UUID uuid) {
        return roll(uuid)==0;
    }

    public static boolean present(Entity animal) {
        return WildlifeMorphs.eligible(animal)&&ShinyCharm.coat(animal)==ShinyCharm.SHINY;
    }

    /** A lodge gives the body a fresh ID. Keep the stored coat without reusing a past resident's ID. */
    public static UUID forRelease(UUID fresh,boolean rare) {
        long roll=roll(fresh);
        if((roll==0)==rare) return fresh;
        // Change only the roll within this group of 1000, preserving the UUID version and variant.
        return new UUID(fresh.getMostSignificantBits(),fresh.getLeastSignificantBits()+(rare?-roll:1));
    }
}
