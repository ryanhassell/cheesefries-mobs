package org.realisticworldgen.fabric.mob;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** MORE FAUNA G0 (MF-G0g, design/more-fauna/G0.md 0; the hagfish's D-H5, RUN4 G4). A CLOUD LEFT BEHIND WHEN AN ANIMAL IS STRUCK.
 *
 *  The hagfish bursts slime, the cuttlefish its ink, a later animal something else: one thing in each case. Something strikes
 *  the animal (a player or a mob); if it has not done it lately, it puts a cloud of particles where it was and does whatever
 *  else the animal does about it (a slimeball, a jet). So the piece is two small halves:
 *
 *  <ul>
 *  <li>a PURE core, ready after a cooldown: {@link #ready}, {@link #fire}, {@link #fireOn} (one burst per strike that has an
 *      attacker), and {@link #readyAt} / {@link #restore} so the animal can save the clock in its NBT;</li>
 *  <li>a thin entity layer: {@link #EVENT} (entity event byte 97, per entity class; the comb jelly's 98 and the pupfish's 99 are
 *      their own classes' bytes), which the animal's {@code handleEntityEvent} hands to {@link #onEvent}: on the client it makes
 *      the particles only when a player is within {@link #SEEN_WITHIN}; and {@link #burst} that makes them.</li>
 *  </ul>
 *  Nothing here changes a block or an item; the loot roll and the escape are the animal's own. */
public final class StrikeBurst {
    /** The entity event the server sends and the client turns into a cloud. */
    public static final byte EVENT=97;
    /** A cloud is drawn only for a player within this many blocks. */
    public static final double SEEN_WITHIN=32;

    private final int cooldown;
    private long readyAt=Long.MIN_VALUE;

    public StrikeBurst(int cooldown) {
        if(cooldown<0) throw new IllegalArgumentException("cooldown "+cooldown);
        this.cooldown=cooldown;
    }

    public int cooldown() {return cooldown;}
    /** Whether a burst may fire at game time {@code now}. */
    public boolean ready(long now) {return now>=readyAt;}
    /** Fires if ready and starts the cooldown; false (and nothing changed) when it is not ready. */
    public boolean fire(long now) {
        if(!ready(now)) return false;
        readyAt=now+cooldown;
        return true;
    }
    /** {@link #fire} for a strike: only a strike with an attacker (a player or a mob) counts, so fall damage, drowning and
     *  fire do not spend the cloud. */
    public boolean fireOn(long now,boolean hasAttacker) {return hasAttacker&&fire(now);}
    /** Ticks left until it is ready again (0 when ready). */
    public long left(long now) {return Math.max(0,readyAt-now);}
    /** The game time it is next ready at, for the animal's NBT. */
    public long readyAt() {return readyAt;}
    /** Restores the clock read from the animal's NBT. */
    public void restore(long readyAt) {this.readyAt=readyAt;}

    /** Pure: whether a player at {@code nearestPlayerDistance} blocks sees the cloud. */
    public static boolean seen(double nearestPlayerDistance) {return nearestPlayerDistance<=SEEN_WITHIN;}

    /** Server side: tells every client tracking the entity to draw the cloud. Call where the animal fired. */
    public static void broadcast(Entity entity) {
        if(entity.level() instanceof ServerLevel server) server.broadcastEntityEvent(entity,EVENT);
    }

    /** Client side, from the animal's {@code handleEntityEvent(byte)}: draws {@code count} particles at the entity when the event
     *  is {@link #EVENT} and a player is within {@link #SEEN_WITHIN}. True when the event was this one (handled or not), so the
     *  caller can skip {@code super}. */
    public static boolean onEvent(Entity entity,byte event,ParticleOptions particle,int count) {
        if(event!=EVENT) return false;
        var level=entity.level();
        if(!level.isClientSide()) return true;
        var near=level.getNearestPlayer(entity,SEEN_WITHIN);
        if(near!=null&&seen(near.distanceTo(entity))) burst(level,entity.position().add(0,entity.getBbHeight()*.5,0),particle,count);
        return true;
    }

    /** {@code count} particles in a small ball at {@code pos}: drawn directly on a client level, sent to the trackers from a
     *  server level. */
    public static void burst(Level level,Vec3 pos,ParticleOptions particle,int count) {
        if(count<=0) return;
        if(level instanceof ServerLevel server) {
            server.sendParticles(particle,pos.x,pos.y,pos.z,count,.2,.15,.2,.02);
            return;
        }
        var random=level.getRandom();
        for(int i=0;i<count;i++) {
            level.addParticle(particle,pos.x+(random.nextDouble()-.5)*.4,pos.y+(random.nextDouble()-.5)*.3,pos.z+(random.nextDouble()-.5)*.4,
                    (random.nextDouble()-.5)*.04,(random.nextDouble()-.5)*.03,(random.nextDouble()-.5)*.04);
        }
    }
}
