package org.realisticworldgen.fabric.fauna;

/** SMALL FAUNA 2.17 (SF2-23, SF2-55). The brine shrimp cloud's shape on its own, apart from the entity: {@link BrineShrimpSwarm} extends an
 *  {@code Entity}, and touching any non-constant member of it starts Minecraft's registries, which the model studio (and a plain unit test)
 *  does not have. The client model lays its members by this shape and the studio draws that model, so the shape lives where neither needs a
 *  game. */
public final class BrineShrimpShape {
    private BrineShrimpShape() {}
    /** Near the surface (the same band by day and by night, 2.17); the members sit on an ellipsoid of half the box (.8 x .3, the 2.1 size).
     *  {@code WIDTH}, {@code HEIGHT} and the depth limits are compile-time constants, so reading them here does not start
     *  {@link BrineShrimpSwarm}. */
    public static final SwarmEntity.Shape.Volume VOLUME=new SwarmEntity.Shape.Volume(BrineShrimpSwarm.WIDTH/2.0,BrineShrimpSwarm.HEIGHT/2.0,
            new SwarmEntity.Band(BrineShrimpSwarm.MIN_CENTRE_DEPTH,BrineShrimpSwarm.MAX_CENTRE_DEPTH),
            new SwarmEntity.Band(BrineShrimpSwarm.MIN_CENTRE_DEPTH,BrineShrimpSwarm.MAX_CENTRE_DEPTH));
}
