package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/** VU-F2. THE TRADE RAT: a packrat leaves what it carries for something shinier.
 *
 *  Every {@link #SCAN_EVERY} ticks, and only while the animal is awake, it looks for ONE item entity within {@link #REACH}
 *  blocks whose stack the animal's {@code wanted} predicate accepts (the woodrat's is the item tag
 *  {@code realistic_worldgen:woodrat_trinkets}). It walks to it, and at the item it TRADES: if it already carries a trinket it
 *  drops that one right there (a real item, which it will not take back), takes one of the new, and carries it home. It never
 *  takes a second thing it does not need to: with nothing in its mouth it just takes the first one.
 *
 *  <h2>Cheap</h2>
 *  One countdown ({@link Cadence}); one box query a scan and none between; nothing at all while it sleeps. The choice of
 *  item ({@link #pick}), the exchange ({@link #swap}) and the countdown are pure so the tests drive the real code. A rat aims
 *  at the item plus a small offset of its own, so a whole den does not stand on one block.
 *
 *  A different animal's trade (a jay's, a magpie's) is the same goal with another predicate and another {@link Trader}. */
public final class TradeRatGoal extends Goal {
    /** Ticks between two scans; how far an item may be; how long it chases one; how long a dropped trinket is left alone. */
    public static final int SCAN_EVERY=40,GIVE_UP=240,HOME_GIVE_UP=400,DROP_DELAY=200;
    public static final double REACH=6;

    /** What the animal gives the goal. */
    public interface Trader {
        /** What it carries (empty for nothing). */
        ItemStack carried();
        void carry(ItemStack stack);
        /** Whether it is awake: the goal does nothing while it is not. */
        boolean awake();
        /** Its home spot, or null. */
        BlockPos home();
        /** A number of its own in 0..1 (the offset it aims at, how it differs from its kind). */
        float individual();
    }

    /** A countdown that comes due once every {@code every} ticks of the entity's own count, never on a modulo (see RoamGoal). */
    public static final class Cadence {
        private final int every;
        private int last=Integer.MIN_VALUE/2;
        public Cadence(int every) {this.every=every;}
        public boolean due(int tick) {
            if(tick-last<every) return false;
            last=tick;return true;
        }
    }
    /** One item on the ground as the pick sees it. */
    public record Candidate(Vec3 pos,ItemStack stack,boolean alive,boolean mine) {}
    /** The exchange: what falls from its mouth, what it takes, and what is left on the ground. */
    public record Swap(ItemStack drop,ItemStack take,ItemStack remainder) {}

    /** The index of the nearest accepted item within {@code reach} of {@code from}, or -1. Items it dropped itself ({@code mine}),
     *  dead ones and refused stacks are never picked. */
    public static int pick(Vec3 from,List<Candidate> items,double reach,Predicate<ItemStack> wanted) {
        int best=-1;double closest=reach*reach;
        for(int i=0;i<items.size();i++) {
            var c=items.get(i);
            if(!c.alive()||c.mine()||c.stack().isEmpty()||!wanted.test(c.stack())) continue;
            double d=c.pos().distanceToSqr(from);
            if(d<=closest) {closest=d;best=i;}
        }
        return best;
    }
    /** What a trade does to a carried stack and a stack on the ground: one of the ground's is taken, the carried one (if any) is
     *  dropped. */
    public static Swap swap(ItemStack carried,ItemStack onGround) {
        var take=onGround.copyWithCount(1);
        var rest=onGround.copy();rest.shrink(1);
        return new Swap(carried.isEmpty()?ItemStack.EMPTY:carried.copy(),take,rest);
    }
    /** The offset an individual stands from the item's middle: a ring of .5 to .9 blocks, an angle of its own. */
    public static Vec3 aim(Vec3 item,float individual) {
        double angle=individual*Math.PI*2,r=.5+.4*((individual*7)%1);
        return item.add(Math.cos(angle)*r,0,Math.sin(angle)*r);
    }

    private final PathfinderMob mob;
    private final Trader trader;
    private final Predicate<ItemStack> wanted;
    private final double speed;
    private final Cadence cadence=new Cadence(SCAN_EVERY);
    private ItemEntity target;
    private UUID dropped;
    private ItemStack lastDrop=ItemStack.EMPTY;
    private boolean homeward;
    private int timer;

    public TradeRatGoal(PathfinderMob mob,Trader trader,Predicate<ItemStack> wanted,double speed) {
        this.mob=mob;this.trader=trader;this.wanted=wanted;this.speed=speed;
        setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    /** Test seam: what the last trade dropped (empty if nothing yet, or nothing was carried). */
    public ItemStack lastDrop() {return lastDrop;}

    private boolean mayPickUp() {
        return mob.level() instanceof ServerLevel level&&level.getGameRules().get(GameRules.MOB_GRIEFING);
    }
    private boolean available(ItemEntity item) {
        // A player can return to their drop between the scan and the exchange.
        return item.level()==mob.level()&&Meat.mayScavenge(item);
    }
    @Override public boolean canUse() {
        if(!mob.isAlive()||!trader.awake()||!cadence.due(mob.tickCount)||!mayPickUp()) return false;
        var items=mob.level().getEntitiesOfClass(ItemEntity.class,mob.getBoundingBox().inflate(REACH),this::available);
        var seen=items.stream().map(e->new Candidate(e.position(),e.getItem(),e.isAlive(),e.getUUID().equals(dropped))).toList();
        int at=pick(mob.position(),seen,REACH,wanted);
        if(at<0) return false;
        target=items.get(at);
        homeward=false;
        return true;
    }
    @Override public boolean canContinueToUse() {
        if(!mob.isAlive()||!trader.awake()) return false;
        if(homeward) return timer<HOME_GIVE_UP&&trader.home()!=null&&mob.position().distanceTo(Vec3.atBottomCenterOf(trader.home()))>2.2;
        return target!=null&&timer<GIVE_UP&&available(target)&&wanted.test(target.getItem());
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {timer=0;go();}
    @Override public void stop() {target=null;homeward=false;mob.getNavigation().stop();}
    @Override public void tick() {
        // The selector can skip its continuation check on the actual pickup tick.
        if(!canContinueToUse()) return;
        timer++;
        if(homeward) {
            if(mob.getNavigation().isDone()) goHome();
            return;
        }
        var at=target.position();
        mob.getLookControl().setLookAt(at.x,at.y,at.z);
        double dx=mob.getX()-at.x,dz=mob.getZ()-at.z;
        if(dx*dx+dz*dz<1.3*1.3&&Math.abs(mob.getY()-at.y)<1.6) {trade();return;}
        if(timer%20==0||mob.getNavigation().isDone()) go();
    }
    private void go() {
        var at=aim(target.position(),trader.individual());
        mob.getNavigation().moveTo(at.x,target.getY(),at.z,speed);
    }
    private void goHome() {
        var home=trader.home();
        if(home!=null) mob.getNavigation().moveTo(home.getX()+.5,home.getY(),home.getZ()+.5,speed);
    }
    /** The exchange itself: the carried one falls, one of the new is taken, and the way home begins. */
    private void trade() {
        var level=mob.level();
        var swap=swap(trader.carried(),target.getItem());
        if(!swap.drop().isEmpty()) {
            var drop=new ItemEntity(level,mob.getX(),mob.getY()+.2,mob.getZ(),swap.drop());
            drop.setPickUpDelay(DROP_DELAY);
            drop.setDeltaMovement((mob.getRandom().nextDouble()-.5)*.1,.15,(mob.getRandom().nextDouble()-.5)*.1);
            if(!level.addFreshEntity(drop)) return;
            dropped=drop.getUUID();
            lastDrop=swap.drop();
        }
        if(swap.remainder().isEmpty()) target.discard(); else target.setItem(swap.remainder());
        trader.carry(swap.take());
        level.playSound(null,mob.blockPosition(),SoundEvents.ITEM_PICKUP,SoundSource.NEUTRAL,.25F,1.5F+mob.getRandom().nextFloat()*.2F);
        target=null;homeward=true;timer=0;
        goHome();
    }
}
