package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Watches the visitor's movement, so an approaching infant cannot trigger its own defence. */
final class BluffChargeGoal extends Goal {
    private final Gorilla male;
    private final Map<UUID,GorillaWarning> warnings=new HashMap<>();
    private final Map<UUID,Vec3> previous=new HashMap<>();
    private int next,phase,cooldown,contact;
    private Player visitor;
    private Gorilla infant;
    private boolean strike,finished;
    private Vec3 start,end,approach;

    BluffChargeGoal(Gorilla male) {
        this.male=male;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }
    static boolean eligible(Player p) {
        return p!=null&&p.isAlive()&&!p.isCreative()&&!p.isSpectator()&&p.level().getDifficulty()!=Difficulty.PEACEFUL;
    }
    private boolean valid() {
        return eligible(visitor)&&visitor.level()==male.level()&&male.silverback()&&male.distanceToSqr(visitor)<196;
    }
    private Gorilla infantNear(Player player) {
        for(var ape:male.level().getEntitiesOfClass(Gorilla.class,player.getBoundingBox().inflate(3))) {
            if(ape.isBaby()&&ape.isAlive()&&male.sameTroop(ape)&&player.distanceToSqr(ape)<9)return ape;
        }
        return null;
    }
    static boolean closing(Vec3 last,Vec3 now,Vec3 point) {
        return last!=null&&last.distanceTo(point)-now.distanceTo(point)>.10;
    }
    @Override public boolean canUse() {
        int now=male.tickCount;
        if(!male.silverback()||now<next||!(male.level() instanceof ServerLevel level))return false;
        next=now+4;
        warnings.values().removeIf(w->w.expired(now));
        previous.keySet().removeIf(id->{
            var p=level.getPlayerByUUID(id);
            return !eligible(p)||male.distanceToSqr(p)>144;
        });
        visitor=null;
        for(Player p:level.players()) {
            if(!eligible(p)||male.distanceToSqr(p)>144)continue;
            var last=previous.put(p.getUUID(),p.position());
            if(now<cooldown||!male.hasLineOfSight(p))continue;
            var baby=infantNear(p);
            boolean harmed=male.provokedBy(p);
            if(!harmed&&baby!=null&&baby.invited(p))continue;
            boolean near=baby!=null&&closing(last,p.position(),baby.position());
            boolean advancing=!p.isShiftKeyDown()&&male.distanceToSqr(p)<64
                    &&(near||closing(last,p.position(),male.position()));
            if(!advancing&&!harmed)continue;
            var record=warnings.computeIfAbsent(p.getUUID(),id->new GorillaWarning());
            var result=record.assess(now,true,harmed,advancing,near);
            if(result==GorillaWarning.Response.NONE)continue;
            visitor=p;
            infant=baby;
            strike=result==GorillaWarning.Response.STRIKE;
            if(strike)break;
        }
        return visitor!=null;
    }

    @Override public void start() {
        male.getNavigation().stop();
        male.act(Gorilla.Action.BEAT);
        start=male.position();
        approach=visitor.position();
        phase=contact=0;
        finished=false;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        return !finished&&valid()&&phase<58&&male.position().distanceToSqr(start)<100;
    }
    private boolean danger() {
        return male.provokedBy(visitor)||infant!=null&&infant.isAlive()&&!infant.invited(visitor)&&infant.distanceToSqr(visitor)<9
                &&!visitor.isShiftKeyDown()&&visitor.position().distanceTo(infant.position())<=approach.distanceTo(infant.position())+.1;
    }
    @Override public void tick() {
        if(!valid()) {finished=true;return;}
        male.getLookControl().setLookAt(visitor,40,25);
        if(contact>0) {finished=--contact==0;return;}
        if(++phase<=GorillaWarning.BEAT) {
            if(phase==6||phase==10||phase==14||phase==18)male.playSound(BigFaunaCall.GORILLA_CHEST_BEAT.event(),.62F,.9F+male.getRandom().nextFloat()*.17F);
            return;
        }
        if(strike&&!danger()) {finished=true;return;}
        if(!strike&&(visitor.isShiftKeyDown()||visitor.distanceToSqr(male)>81)) {finished=true;return;}
        if(phase==GorillaWarning.BEAT+1) {
            male.act(Gorilla.Action.CHARGE);
            if(!strike) {
                warnings.get(visitor.getUUID()).bluffed(male.tickCount);
                var away=male.position().subtract(visitor.position()).multiply(1,0,1).normalize();
                end=visitor.position().add(away.scale(2.25));
                if(male.distanceToSqr(visitor)<=5.1) {finished=true;return;}
                male.getNavigation().moveTo(end.x,end.y,end.z,1.55);
            }
        }
        if(!strike) {
            if(male.distanceToSqr(visitor)<=5.1||male.position().distanceToSqr(end)<.85||male.getNavigation().isDone()) {
                male.getNavigation().stop();
                finished=true;
            }
        } else if(male.distanceToSqr(visitor)<4&&male.hasLineOfSight(visitor)) {
            male.getNavigation().stop();
            male.act(Gorilla.Action.STRIKE);
            male.doHurtTarget((ServerLevel)male.level(),visitor);
            contact=9;
        } else if(phase%4==1)male.getNavigation().moveTo(visitor,1.45);
    }
    @Override public void stop() {
        cooldown=male.tickCount+(strike?GorillaWarning.COOLDOWN:50);
        male.getNavigation().stop();
        male.act(Gorilla.Action.WALK);
        visitor=null;
        infant=null;
    }
}
