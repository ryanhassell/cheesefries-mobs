package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.Direction;
import org.realisticworldgen.fabric.fauna.BirdFlock;

/** SMALL FAUNA 2 (SF2-4). What the flock model needs of one flock this frame: the entity's contract and how it moves. Nothing per bird. */
public final class FlockRenderState extends LivingEntityRenderState {
    public BirdFlock.Mode mode=BirdFlock.Mode.FEED;
    public int count=12,seed,patchSide=BirdFlock.PATCH_MIN;
    /** The flock's unit heading, blocks a tick, and its turn (radians a tick, signed). */
    public float fx,fz=1F,speed,turn;
    /** Current height blend for puddling butterflies, independent of the return timer. */
    public float butterflyFlight;
    int butterflyEdges;
    /** Rock dove commute only. The orbit uses world time so late observers agree. */
    public float doveSpread,doveChange,doveOrbit;
    /** Snow buntings only. Horizontal displacement since the last visible ground roll. */
    float rollAge,rollX,rollZ,rollDistance,rollFacing;
    public Direction face=Direction.UP;
    /** SF2-54: the plumage byte of a species that has two (the snow bunting: 0 winter, 1 breeding); the swiftlet ignores it. */
    public int plumage;
    public java.util.List<org.realisticworldgen.fabric.fauna.MacawSites.Landing> perches=java.util.List.of();
    public net.minecraft.core.BlockPos origin=net.minecraft.core.BlockPos.ZERO;
}
