package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.lang.ref.WeakReference;
import java.util.EnumSet;
import java.util.Map;
import java.util.WeakHashMap;

/** A short warning at the cub or kill. One defender per visitor, never a chase. */
final class LionDefence extends Goal {
    private static final Map<Player,WeakReference<LionDefence>> WATCH=new WeakHashMap<>();
    private static final Map<Player,Long> SAFE_UNTIL=new WeakHashMap<>();
    private final Lion cat;
    private Player visitor,attacker;
    private long hitAt,nextLook;
    private Lion cub;
    private BlockPos fall;
    private boolean hit;
    private int ticks,returning;
    private Lion.Work pose;
    private Vec3 home;

    LionDefence(Lion cat) {this.cat=cat;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
    Lion.Work pose() {return pose;}
    static boolean fair(boolean peaceful,boolean creative,boolean spectator,boolean baby) {
        return !peaceful&&!creative&&!spectator&&!baby;
    }
    static boolean warned(boolean struck,int ticks,double distance) {
        if(struck) return ticks>=12;
        return distance<=6&&(ticks>=60||ticks>=20&&distance<3);
    }
    private long time() {return cat.level().getGameTime();}
    private boolean eligible(Player p) {
        return p!=null&&p.isAlive()&&p.level()==cat.level()&&fair(cat.level().getDifficulty()==Difficulty.PEACEFUL,p.isCreative(),p.isSpectator(),cat.isBaby());
    }
    void hit(Player p) {
        if(!eligible(p))return;
        if(visitor==p&&returning==0) {
            hit=true;ticks=0;pose=Lion.Work.GROWL_TELL;
            cat.getNavigation().stop();
        } else {attacker=p;hitAt=time();}
        for(var other:cat.others(16))other.warn();
    }
    private static LionDefence watcher(Player p) {
        var ref=WATCH.get(p);
        return ref==null?null:ref.get();
    }
    private boolean reserve(Player p) {
        if(time()<SAFE_UNTIL.getOrDefault(p,0L))return false;
        var previous=watcher(p);
        if(previous!=null&&previous!=this&&previous.cat.isAlive()&&previous.cat.level()==p.level()
                &&previous.visitor==p&&time()-previous.activeAt<5) return false;
        WATCH.put(p,new WeakReference<>(this));
        visitor=p;activeAt=time();
        return true;
    }
    private long activeAt;

    @Override public boolean canUse() {
        if(cat.isBaby()||cat.level().isClientSide())return false;
        if(attacker!=null) {
            var p=attacker;attacker=null;
            if(time()-hitAt<40&&eligible(p)&&cat.distanceToSqr(p)<=64&&reserve(p)) {
                hit=true;return true;
            }
        }
        if(time()<nextLook||cat.level().getDifficulty()==Difficulty.PEACEFUL)return false;
        nextLook=time()+10;
        for(Player p:cat.level().players()) {
            if(!eligible(p)||cat.distanceToSqr(p)>144)continue;
            var others=cat.others(20);
            cub=others.stream().filter(l->l.isBaby()&&l.distanceToSqr(p)<=36).findFirst().orElse(null);
            fall=cat.hunt.guarding();
            if(cub==null&&(fall==null||p.distanceToSqr(Vec3.atCenterOf(fall))>36))continue;
            if(cat.sleeping()&&cat.day()) {cat.getLookControl().setLookAt(p,30,30);continue;}
            if(others.stream().anyMatch(l->!l.isBaby()&&l.distanceToSqr(p)<cat.distanceToSqr(p)))continue;
            if(reserve(p)) {hit=false;return true;}
        }
        return false;
    }
    private double distance() {
        if(hit)return cat.distanceTo(visitor);
        if(cub!=null)return cub.isAlive()&&cub.level()==cat.level()?cub.distanceTo(visitor):Double.POSITIVE_INFINITY;
        return visitor.position().distanceTo(Vec3.atCenterOf(fall));
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        return eligible(visitor)&&watcher(visitor)==this&&(returning>0||distance()<=8&&cat.distanceToSqr(visitor)<16*16&&ticks<400);
    }
    @Override public void start() {
        home=cat.position();cat.getNavigation().stop();
        pose=Lion.Work.GROWL_TELL;ticks=0;returning=0;
    }
    @Override public void tick() {
        activeAt=time();
        if(returning>0) {
            if(--returning==0) ticks=400;
            if(returning==26) {
                cat.getNavigation().moveTo(home.x,home.y,home.z,1.1);
                pose=null;
            }
            return;
        }
        cat.getLookControl().setLookAt(visitor,40,40);
        double gap=distance();
        if(!hit&&gap>6) {
            cat.getNavigation().stop();
            ticks=0;pose=Lion.Work.GROWL_TELL;
            return;
        }
        ticks++;
        if(!warned(hit,ticks,gap))return;
        if(!hit&&cat.distanceToSqr(visitor)>6.25) {
            if(ticks%5==0)cat.getNavigation().moveTo(visitor,1.35);
            pose=Lion.Work.POUNCE;
            return;
        }
        cat.getNavigation().stop();
        pose=hit?Lion.Work.SWIPE:Lion.Work.POUNCE;
        if(!hit&&cat.onGround())cat.getJumpControl().jump();
        if(eligible(visitor)&&cat.distanceToSqr(visitor)<=6.25&&cat.getSensing().hasLineOfSight(visitor)
                &&cat.level() instanceof ServerLevel level)cat.doHurtTarget(level,visitor);
        SAFE_UNTIL.put(visitor,time()+200);
        returning=38;
    }
    @Override public void stop() {
        if(visitor!=null&&watcher(visitor)==this)WATCH.remove(visitor);
        cat.getNavigation().stop();
        cub=null;fall=null;visitor=null;pose=null;
    }
}
