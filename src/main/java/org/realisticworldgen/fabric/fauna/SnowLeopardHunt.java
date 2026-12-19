package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.StalkGoal;
import org.realisticworldgen.fabric.mob.WildPrey;

import java.util.EnumSet;
import java.util.Set;

/** BIG FAUNA BF-B3 (1.4). THE SNOW LEOPARD'S HUNT: the shared {@link StalkGoal} (R433: hungry only, the weakest, stalk, rush, give up)
 *  on the ibex, the goat, the rabbit and young yaks, and only WILD ones ({@link WildPrey}); with the two rules the design adds:
 *  <ul>
 *  <li>HUNGRY ONLY: {@link StalkGoal#canUse} asks the animal's own {@code Mind} for a hunger that outweighs every other need, and
 *      this goal adds {@link #SATED_FOR}: after a kill it does not hunt for two days, whatever the mind says ({@link #mayHunt}).</li>
 *  <li>A KILL IS ITS MEAL: the stalk's EAT stage ({@code Mind.ate}) marks the kill; the meat the prey drops is the leopard's, eaten
 *      by the {@code ScavengeGoal}.</li>
 *  </ul>
 *  It never targets a player (a player is not a kind of {@link #PREY_KINDS} and {@link WildPrey#ok} refuses one). Pure rules at the
 *  top, so the tests hold them without a world. */
public final class SnowLeopardHunt extends Goal {
    /** Two days of 24000 ticks: how long a leopard that has killed leaves the hunt alone. */
    public static final long SATED_FOR=48000L;
    /** How far it looks for prey, and its stalk and rush speeds. */
    public static final int REACH=24;
    public static final double STALK_SPEED=.55,RUSH_SPEED=1.6;
    /** What it hunts: the ibex of the crags, the goat of the meadows, the rabbit. */
    public static final Set<String> PREY_KINDS=Set.of("realistic_worldgen:ibex","minecraft:goat","minecraft:rabbit");

    // ---------------------------------------------------------------- the pure rules

    /** Whether a kill at {@code lastKill} (game time, or -1 for none) still sates it at {@code now}. */
    public static boolean sated(long now,long lastKill) {return lastKill>=0&&now-lastKill<SATED_FOR;}
    /** Whether it may begin a hunt: grown, hungry in its own mind, and not sated by a kill of the last two days. */
    public static boolean mayHunt(boolean hungry,boolean cub,long now,long lastKill) {return hungry&&!cub&&!sated(now,lastKill);}
    /** Whether an animal of this kind with these traits is its prey: the kind is on the list and the animal is wild. */
    public static boolean fair(String kind,WildPrey.Traits traits) {return PREY_KINDS.contains(kind)&&WildPrey.ok(traits);}
    /** The same for a real entity. */
    public static boolean fair(LivingEntity e) {
        if(e instanceof Yak yak)return yak.isBaby()&&yak.getBbWidth()<=1&&WildPrey.ok(yak);
        return e!=null&&fair(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString(),WildPrey.traits(e));
    }

    // ---------------------------------------------------------------- the goal

    private final SnowLeopard cat;
    private final StalkGoal stalk;
    private boolean killed;

    public SnowLeopardHunt(SnowLeopard cat) {
        this.cat=cat;
        this.stalk=new StalkGoal(cat,cat.mind(),SnowLeopardHunt::fair,REACH,STALK_SPEED,RUSH_SPEED);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    public StalkGoal stalk() {return stalk;}
    /** The stalk's stage while the hunt runs, else null. */
    public StalkGoal.Stage stage() {return stalk.stage();}
    public LivingEntity quarry() {return stalk.quarry();}

    @Override public boolean canUse() {
        if(cat.level().isClientSide()||cat.alarmed()) return false;
        if(!mayHunt(true,cat.isBaby(),cat.level().getGameTime(),cat.lastKill())) return false;
        return stalk.canUse();
    }
    @Override public boolean canContinueToUse() {return stalk.canContinueToUse();}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {killed=false;stalk.start();cat.setDoing(MobBehaviour.Doing.CHASE);}
    @Override public void stop() {
        stalk.stop();
        cat.setDoing(MobBehaviour.Doing.IDLE);
    }
    @Override public void tick() {
        if(stalk.stage()==null) return;
        stalk.tick();
        // The kill: the stalk has gone to its EAT stage, the leopard is sated from now.
        if(!killed&&stalk.stage()==StalkGoal.Stage.EAT) {
            killed=true;
            cat.killed(cat.level().getGameTime());
        }
    }
}
