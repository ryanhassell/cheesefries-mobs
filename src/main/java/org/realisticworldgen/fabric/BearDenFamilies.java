package org.realisticworldgen.fabric;

/** Family state used when a cub is born beside a resting mother. */
public final class BearDenFamilies {
    private BearDenFamilies() {}

    public enum Sex {FEMALE,MALE,ANY}

    /** One bear of a family, as data. {@code mother} is an index into the plan (-1 for none), {@code condition} -1 keeps the entity's own. */
    public record Member(Sex sex,boolean expecting,float condition,boolean baby,int age,int mother,int x,int y,int z,
                         boolean asleep,boolean persistent,boolean ownDen) {}

    /** A newborn cub shares the mother's sheltered resting spot. */
    public static Member bornCub(int x,int y,int z,float phase) {
        return new Member(Sex.ANY,false,-1F,true,BrownBear.cubSpawnAge(phase),-1,x,y,z,true,true,true);
    }
}
