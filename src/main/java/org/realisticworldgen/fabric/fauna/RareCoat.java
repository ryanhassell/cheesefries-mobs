package org.realisticworldgen.fabric.fauna;

import java.util.UUID;

/** A visual roll for species with a documented rare form. The lower 62 UUID bits are random
 * on naturally created mobs. Both clients and server already know this stable identity.
 * A change of age, world reload or a new observer never rolls a second time. */
public final class RareCoat {
    public static final int ODDS=1000;
    private RareCoat() {}

    public static boolean present(UUID uuid) {
        long sample=uuid.getLeastSignificantBits()&0x3fff_ffff_ffff_ffffL;
        return sample%ODDS==0;
    }
}
