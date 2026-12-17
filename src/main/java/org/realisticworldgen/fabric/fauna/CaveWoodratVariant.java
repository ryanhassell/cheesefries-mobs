package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.RandomSource;

import java.util.Locale;

public enum CaveWoodratVariant {
    /** Look A: grey-buff back, white belly and feet, a dark-tipped tail. */
    BUFF_GREY,
    /** Look B: the basalt morph, dusky slate back with a rust wash on the flanks, a white bib, a black-tipped tail. */
    BASALT,
    /** Look C: cinnamon, a warm rufous back with a dark dorsal line, a ringed tail with a pale fringe. */
    CINNAMON;

    /** The skin file stem of a variant, which is its lower-case name. */
    public String file() {return name().toLowerCase(Locale.ROOT);}
    /** The synced byte. */
    public byte id() {return (byte)ordinal();}
    /** Out of range is the first variant. */
    public static CaveWoodratVariant byId(int id) {return id>=0&&id<values().length?values()[id]:BUFF_GREY;}
    public static CaveWoodratVariant byName(String name) {
        for(var v:values()) if(v.name().equals(name)) return v;
        return BUFF_GREY;
    }
    /** One variant, every one equally likely. */
    public static CaveWoodratVariant pick(RandomSource random) {return values()[random.nextInt(values().length)];}
}
