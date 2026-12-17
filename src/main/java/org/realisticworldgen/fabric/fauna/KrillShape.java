package org.realisticworldgen.fabric.fauna;

/** SMALL FAUNA 2.16 (SF2-22, SF2-55). The krill cloud's shape on its own, apart from the entity: {@link KrillSwarm} extends an
 *  {@code Entity}, and touching any non-constant member of it starts Minecraft's registries, which the model studio does not have.
 *  The client model lays its members by this shape and the studio draws that model, so the shape lives where neither needs a game. */
public final class KrillShape {
    private KrillShape() {}
    /** Day 8-20 blocks below the surface, night 0-4 (2.16); the members sit on an ellipsoid of half the box (2.0 x 1.0, the 2.1 size).
     *  {@code WIDTH} and {@code HEIGHT} are compile-time constants, so reading them here does not start {@link KrillSwarm}. */
    public static final SwarmEntity.Shape.Volume VOLUME=new SwarmEntity.Shape.Volume(KrillSwarm.WIDTH/2.0,KrillSwarm.HEIGHT/2.0,
            new SwarmEntity.Band(8,20),new SwarmEntity.Band(0,4));
}
