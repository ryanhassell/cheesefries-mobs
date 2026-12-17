package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;

/** MF-G0c (design/more-fauna/G0.md 3; RUN1 4.2). A DIG FOR SHOW: the head goes down for N ticks and the floor block's break
 *  particles fly every {@value #EVERY} ticks, as the fennec's dig does ({@code Fennec.java:389}, copied, never refactored).
 *  NO BLOCK IS WRITTEN: the particles are a level event and nothing more, and they are made only while a player is near
 *  enough to see them. Used by the badger's dry snuffle-dig and the meerkat's dig bout.
 *
 *  <p>The {@link Stage} is deliberately all a dig may do to a level: ask whether a player is near, and throw particles.
 *  It has no way to write a block, and {@code CosmeticDigTests} holds it to that. */
public final class CosmeticDig {
    /** Ticks between particle bursts. */
    public static final int EVERY=7;
    /** How near a player must be for the particles to be made, blocks. */
    public static final double NEAR=32;
    /** Ticks the head takes to go down and to come up. */
    public static final int EASE=6;

    /** All a dig may do to a level. */
    public interface Stage {
        /** A player close enough to see the dig. */
        boolean playerNear();
        /** The floor block's break particles (and its sound), thrown back. */
        void breakParticles(BlockPos floor);
    }

    /** The live stage of a server level at {@code floor}. */
    public static Stage stage(ServerLevel level,BlockPos floor) {
        return new Stage() {
            @Override public boolean playerNear() {
                return level.getNearestPlayer(floor.getX()+.5,floor.getY()+.5,floor.getZ()+.5,NEAR,false)!=null;
            }
            @Override public void breakParticles(BlockPos at) {
                level.levelEvent(2001,at,Block.getId(level.getBlockState(at)));
            }
        };
    }

    private final int ticks;
    private int t=-1;

    public CosmeticDig(int ticks) {this.ticks=Math.max(1,ticks);}

    /** Starts (or restarts) the dig. */
    public void start() {t=0;}
    public boolean running() {return t>=0&&t<ticks;}
    /** The head's pose, 0 up to 1 down: eased in and out over {@value #EASE} ticks. */
    public float pose() {
        if(!running()) return 0F;
        return Math.min(1F,Math.min(t+1,ticks-t)/(float)EASE);
    }

    /** One tick of the dig; false when it is over. Throws particles at {@code floor} on ticks 0, 7, 14 ... only while a
     *  player is near; touches nothing else. */
    public boolean tick(Stage stage,BlockPos floor) {
        if(!running()) return false;
        if(t%EVERY==0&&stage.playerNear()) stage.breakParticles(floor);
        t++;
        return running();
    }
    public void stop() {t=-1;}
}
