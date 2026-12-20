package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.function.Predicate;

/** R433. A PREDATOR'S HUNT: pick the weak, stalk it, rush it, and give up a chase that is lost.
 *
 *  Only when the predator is HUNGRY -- its {@link Mind} has weighed hunger heaviest -- which is the whole difference
 *  between a predator and a thing that attacks whatever passes:
 *  <ol>
 *  <li>CHOOSE: of what it hunts in reach, the weakest ({@link Senses#weakness}: a calf, a hurt animal) that is also
 *      near, and not one already running.</li>
 *  <li>STALK: toward it slowly while it has not noticed -- the prey's own mind says whether it has -- so a player sees a
 *      bear walk in low and quiet and the herd go on grazing until it is close.</li>
 *  <li>RUSH: when it is near enough, or the prey has seen it and bolted: flat out, and strike when it reaches it.</li>
 *  <li>GIVE UP: a rush longer than a few seconds, or one in which it has been losing ground for two, is a lost chase:
 *      it stops, blows, and does not hunt again for a while. A predator that runs a quarry down every time is a turret.</li>
 *  </ol>
 *  A kill is a meal, eaten where it fell. Cheap: the choice is a box query every two seconds while it looks. */
public final class StalkGoal extends Goal {
    public enum Stage {STALK,RUSH,EAT}
    private final PathfinderMob mob;private final Mind mind;private final Predicate<LivingEntity> prey;
    private final double reach,stalk,rush;
    private LivingEntity quarry;private Stage stage;
    private int look,ran,rushing,losing,eating;
    private long retryAt;
    private double lastGap;
    private Vec3 fell;

    public StalkGoal(PathfinderMob mob,Mind mind,Predicate<LivingEntity> prey,double reach,double stalk,double rush) {
        this.mob=mob;this.mind=mind;this.prey=prey;this.reach=reach;this.stalk=stalk;this.rush=rush;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    public Stage stage() {return stage;}
    public LivingEntity quarry() {return quarry;}

    private boolean ready() {
        return mob.isAlive()&&!mob.isBaby()&&!(mob instanceof MobBehaviour.Alarmable a&&a.alarmed());
    }
    @Override public boolean canUse() {
        if(!ready()||mob.level().getGameTime()<retryAt)return false;
        if(!mind.wants(Mind.Need.HUNGER)) return false;
        if(--look>0) return false;
        look=40;
        quarry=pick(mob,reach,prey);
        return quarry!=null;
    }

    /** Shared target selection. Only a pride's caller asks for prey. */
    public static LivingEntity pick(PathfinderMob mob,double reach,Predicate<LivingEntity> prey) {
        LivingEntity best=null;double bestScore=0;
        for(var e:mob.level().getEntitiesOfClass(LivingEntity.class,mob.getBoundingBox().inflate(reach),e->e!=mob&&e.isAlive()&&prey.test(e))) {
            double d=e.distanceTo(mob);
            double score=Senses.weakness(e)*2+(1-d/reach)+(Mind.of(e) instanceof Mind m&&m.fear()>.8F?-.6:0);
            if(score>bestScore) {bestScore=score;best=e;}
        }
        return best;
    }
    private boolean validQuarry() {
        return quarry!=null&&quarry.isAlive()&&quarry.level()==mob.level()&&prey.test(quarry);
    }
    @Override public boolean canContinueToUse() {
        if(stage==null||!ready())return false;
        if(stage==Stage.EAT) return eating<200&&mind.fear()<.6F;
        return validQuarry()&&ran<900&&quarry.distanceTo(mob)<reach*1.6;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {stage=Stage.STALK;ran=0;rushing=0;losing=0;eating=0;lastGap=quarry.distanceTo(mob);}
    @Override public void stop() {
        if(stage==null)return;
        mob.getNavigation().stop();
        if(mob instanceof MobBehaviour.Busy b) b.setDoing(MobBehaviour.Doing.IDLE);
        // A kill eaten is a hunt done; anything else was lost, and it will not try again for a minute.
        if(stage==Stage.EAT&&eating>=200&&mob.isAlive()) mind.ate(mob.blockPosition());
        else {
            retryAt=mob.level().getGameTime()+(stage==Stage.EAT?200:1200);
            look=0;
        }
        quarry=null;stage=null;fell=null;
    }
    @Override public void tick() {
        if(!canContinueToUse())return;
        ran++;
        if(stage==Stage.EAT) {
            eating++;
            mob.getNavigation().stop();
            if(fell!=null) mob.getLookControl().setLookAt(fell.x,fell.y,fell.z);
            if(mob instanceof MobBehaviour.Busy b) b.setDoing(MobBehaviour.Doing.SCAVENGE);
            return;
        }
        double gap=quarry.distanceTo(mob);
        mob.getLookControl().setLookAt(quarry,30,30);
        boolean seen=Mind.of(quarry) instanceof Mind m&&m.fear()>=.8F;
        if(stage==Stage.STALK&&(gap<8||seen)) stage=Stage.RUSH;
        if(stage==Stage.STALK) {
            if(ran%10==0) mob.getNavigation().moveTo(quarry,stalk);
            return;
        }
        rushing++;
        if(ran%5==0) mob.getNavigation().moveTo(quarry,rush);
        if(gap<=mob.getBbWidth()*.6+quarry.getBbWidth()*.6+1.2&&ran%12==0&&mob.level() instanceof net.minecraft.server.level.ServerLevel level) {
            // The target may have been named, leashed or tamed since the selector checked it.
            if(!validQuarry()) return;
            var victim=quarry;
            mob.doHurtTarget(level,victim);
            // A damage callback can stop this goal, clear the quarry or remove either animal.
            if(stage!=Stage.RUSH||quarry!=victim||!ready())return;
            if(!victim.isAlive()) {
                var damage=victim.getLastDamageSource();
                if(victim.isDeadOrDying()&&victim.level()==mob.level()&&damage!=null&&damage.getEntity()==mob) {
                    stage=Stage.EAT;fell=victim.position();eating=0;
                }
                return;
            }
        }
        // LOSING GROUND: the gap has grown over the last two seconds.
        if(ran%10==0) {
            if(gap>lastGap+.2) losing+=10; else losing=Math.max(0,losing-5);
            lastGap=gap;
        }
        if(rushing>160||losing>=40) quarry=null;
    }
}
