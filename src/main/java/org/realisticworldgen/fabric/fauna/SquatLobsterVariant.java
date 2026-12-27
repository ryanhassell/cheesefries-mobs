package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.RandomSource;

public enum SquatLobsterVariant {
    IVORY("ivory"),PEARL("pearl"),BANDED("banded");

    /** The file stem of the skin ({@code textures/entity/squat_lobster/<key>.png}) and of the bucket's sprite and item id. */
    public final String key;
    SquatLobsterVariant(String key) {this.key=key;}

    public int id() {return ordinal();}
    public String skinPath() {return "textures/entity/squat_lobster/"+key+".png";}
    public String bucketItemId() {return "bucket_of_squat_lobsters_"+key;}
    public String bucketSpritePath() {return "textures/item/"+bucketItemId()+".png";}

    /** Old buckets and saves can still carry PEARL and BANDED. New colonies are ivory. */
    public static SquatLobsterVariant pick(RandomSource random) {return IVORY;}
    /** The variant saved under this name; anything unknown or missing is IVORY. */
    public static SquatLobsterVariant byName(String name) {
        for(var v:values()) if(v.name().equals(name)) return v;
        return IVORY;
    }
    /** The variant of a synced byte (out of range is IVORY). */
    public static SquatLobsterVariant byId(int id) {return id>=0&&id<values().length?values()[id]:IVORY;}
}
