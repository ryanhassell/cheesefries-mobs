package org.realisticworldgen.fabric.fauna;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** SMALL FAUNA 2.18 (SF-3). The tail a lizard drops when it is grabbed: a wriggling 6-frame picture on the ground for 80
 *  ticks that holds the predator's eye while the lizard runs. It is a {@link FlatSprite}, so it never moves and is never
 *  saved; the burrowing owl takes it ({@link #takeableBy}, the eats tag); it is simply gone when its 80 ticks are up (no leaving
 *  frames).
 *
 *  At most {@link #MOST_NEAR} live within {@link #NEAR_RADIUS} blocks of where a new one would go; the lizard (SF-18)
 *  asks {@link #drop} and a refusal is just a lizard that keeps its tail. */
public final class LizardTail extends FlatSprite {
    public static final int LIFE=80;
    public static final int MOST_NEAR=SmallFaunaBudget.LIZARD_TAILS;
    public static final double NEAR_RADIUS=32;

    public LizardTail(EntityType<? extends LizardTail> type,Level level) {
        super(type,level);
        life=LIFE;
    }

    @Override protected int leaveTicks() {return 0;}

    /** The hunters in {@code #realistic_worldgen:eats/lizard_tail} take it (SF2-2: data; the burrowing owl, SF2-18). */
    @Override public boolean takeableBy(PathfinderMob hunter) {return super.takeableBy(hunter)&&FaunaTags.eats(FoodWeb.LIZARD_TAIL,hunter);}
    /** Who eats a dropped tail: the burrowing owl (SF2-18; nobody from BN-3, when the magpie and the raven went, until it). Pure, so a test can ask about a class. */
    public static boolean eatenBy(Class<?> hunter) {return BurrowingOwl.class.isAssignableFrom(hunter);}
    @Override public float worth() {return .08F;}

    /** Puts a tail down at the point; null (and nothing made) when too many are near already. */
    public static LizardTail drop(ServerLevel level,double x,double y,double z) {
        var box=new AABB(x,y,z,x,y,z).inflate(NEAR_RADIUS);
        if(level.getEntities(FlatSpriteContent.LIZARD_TAIL,box,LizardTail::isAlive).size()>=MOST_NEAR) return null;
        var tail=FlatSpriteContent.LIZARD_TAIL.create(level,EntitySpawnReason.TRIGGERED);
        if(tail==null) return null;
        tail.setPos(x,y,z);
        level.addFreshEntity(tail);
        return tail;
    }
}
