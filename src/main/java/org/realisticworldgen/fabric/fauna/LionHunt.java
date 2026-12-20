package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.*;

import java.util.EnumSet;
import java.util.UUID;
import java.util.function.Predicate;

/** One caller picks prey. The rest read her target and the shared rush signal.
 * Membership only lasts until this hunt or meal ends. */
final class LionHunt extends Goal {
    static final byte CALLER=115,FLANK=116,MEAL=117;
    static final int SATED=48000;
    private final Lion cat;
    private static final class Hunt {
        final Lion caller;
        final LivingEntity prey;
        final BlockPos key;
        final long began;
        long rush=-1;
        boolean over;
        Hunt(Lion caller,LivingEntity prey,BlockPos key,long now) {
            this.caller=caller;this.prey=prey;this.key=key;began=now;
        }
    }
    private Hunt hunt;
    private BlockPos flank,food,seat;
    private long checkAfter,mealAt,chewAt,leapUntil,biteAfter;
    private boolean maleFirst;
    private Lion.Work pose;

    LionHunt(Lion cat) {this.cat=cat;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
    boolean busy() {return hunt!=null||food!=null&&now()<mealAt+440;}
    BlockPos guarding() {return food!=null&&now()<mealAt+440?food:null;}
    Lion.Work pose() {return pose;}
    private long now() {return cat.level().getGameTime();}
    private Spots.Claims claims() {return Spots.Claims.of(cat.level());}
    static boolean sated(long now,long last) {return last>=0&&now-last<SATED;}
    static boolean eligible(boolean male,boolean cub,boolean day,boolean hungry) {
        return !male&&!cub&&!day&&hungry;
    }
    static boolean prey(LivingEntity animal) {
        if(!animal.isAlive()||!WildPrey.ok(animal)) return false;
        String id=FoodWeb.id(animal);
        return FoodWeb.eats(FoodWeb.LION,id)&&FoodWeb.fits(FoodWeb.LION,id,animal.isBaby()?.5:animal.getScale());
    }
    private boolean willing() {
        return !cat.alarmed()&&eligible(cat.male(),cat.isBaby(),cat.day(),cat.hungry());
    }

    @Override public boolean canUse() {
        if(food!=null) {
            if(now()<mealAt+440) return true;
            clearMeal();
        }
        if(hunt!=null) {
            if(valid()) return true;
            withdraw();
        }
        if(now()<checkAfter||!willing()) return false;
        checkAfter=now()+40;
        var pride=cat.others(24);
        // No follower queries prey. The oldest loaded eligible lioness has first call.
        for(var other:pride) if(other.hunt.busy()||other.getId()<cat.getId()&&other.hunt.willing()) return false;
        BlockPos key=cat.blockPosition();
        if(!claims().claim(key,CALLER,cat.getUUID(),1,now())) return false;
        var target=StalkGoal.pick(cat,32,LionHunt::prey);
        if(target==null) {claims().release(key,CALLER,cat.getUUID());return false;}
        hunt=new Hunt(cat,target,key,now());
        for(var member:pride) if(!member.male()&&!member.isBaby()&&!member.alarmed()&&!member.hunt.busy()
                &&!sated(now(),member.lastMeal())) member.hunt.hunt=hunt;
        return true;
    }

    private boolean participating(Hunt party) {
        return party!=null&&hunt==party&&!party.over&&cat.isAlive()&&!cat.alarmed()&&!cat.isBaby()&&!cat.male()
                &&party.caller.isAlive()&&!party.caller.alarmed()&&party.caller.level()==cat.level()
                &&party.caller.hunt.hunt==party;
    }
    private boolean valid() {
        return participating(hunt)&&hunt.prey.level()==cat.level()&&prey(hunt.prey)&&cat.distanceToSqr(hunt.prey)<52*52
                &&now()-hunt.began<900&&(hunt.rush<0||now()-hunt.rush<160);
    }

    @Override public boolean canContinueToUse() {
        if(food!=null) return now()<mealAt+440&&(chewAt<0||now()-chewAt<200);
        return hunt!=null&&valid();
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {cat.getNavigation().stop();}
    @Override public void stop() {
        cat.getNavigation().stop();
        if(hunt!=null) withdraw();
        clearMeal();
        pose=null;
        checkAfter=now()+1200;
    }
    private void withdraw() {
        if(hunt.caller==cat) {
            hunt.over=true;
            claims().release(hunt.key,CALLER,cat.getUUID());
        }
        if(flank!=null) claims().release(flank,FLANK,cat.getUUID());
        flank=null;hunt=null;
    }
    private void clearMeal() {
        if(seat!=null) claims().release(seat,MEAL,cat.getUUID());
        seat=food=null;
    }

    @Override public void tick() {
        if(food!=null) {eat();return;}
        if(hunt==null||!valid()) return;
        var prey=hunt.prey;
        boolean caller=hunt.caller==cat;
        long now=now();
        if(caller&&now%40==0) claims().refresh(hunt.key,CALLER,cat.getUUID(),now);
        cat.getLookControl().setLookAt(prey,30,30);
        double gap=cat.distanceTo(prey);
        if(hunt.rush<0&&(hunt.caller.distanceTo(prey)<8||prey.getDeltaMovement().horizontalDistance()>.21
                ||Mind.of(prey) instanceof Mind m&&m.fear()>=.8F)) hunt.rush=now;
        if(hunt.rush<0) {
            if(caller) {
                pose=Lion.Work.STALK;
                if((now-hunt.began)%8==0)cat.getNavigation().moveTo(prey,.77);
            } else approachFlank(prey);
            return;
        }
        if(flank!=null) {claims().release(flank,FLANK,cat.getUUID());flank=null;}
        if(now%4==0)cat.getNavigation().moveTo(prey,1.52);
        if(gap<4.5&&now>=biteAfter&&cat.getSensing().hasLineOfSight(prey)) {
            leapUntil=now+20;biteAfter=now+32;
            if(cat.onGround())cat.getJumpControl().jump();
        }
        pose=now<leapUntil?Lion.Work.POUNCE:Lion.Work.RUN;
        if(now<leapUntil&&leapUntil-now<=12&&gap<2.4&&cat.getSensing().hasLineOfSight(prey)
                &&cat.level() instanceof ServerLevel level&&prey(prey)) {
            leapUntil=now;
            var party=hunt;
            // Damage can withdraw this lion or end the whole hunt before the hit returns.
            if(!cat.doHurtTarget(level,prey)||!participating(party)||!prey.isDeadOrDying()||prey.level()!=cat.level())return;
            var damage=prey.getLastDamageSource();
            if(damage!=null&&damage.getEntity()==cat) {
                share(party,prey.blockPosition());
                Hyena.lionKill(level,prey.blockPosition());
            }
        }
    }

    static BlockPos flankCell(Spots.Env env,Spots.Claims claims,UUID who,BlockPos centre,double bearing,
                              RandomSource rng,Predicate<BlockPos> valid,long now) {
        int x=(int)Math.round(10*Math.cos(bearing)),z=(int)Math.round(10*Math.sin(bearing));
        return LooseSpots.nearby(env,claims,FLANK,1,who,centre.offset(x,0,z),3,3,rng,p->{
            double r=Math.hypot(p.getX()-centre.getX(),p.getZ()-centre.getZ());
            return r>=8&&r<=12&&claims.free(p,FLANK,who,1,now)&&valid.test(p);
        },now);
    }
    private boolean standable(BlockPos p) {
        return cat.level() instanceof ServerLevel level&&level.hasChunkAt(p)&&MigrateRouteGoal.standable(level,p);
    }
    private void approachFlank(LivingEntity prey) {
        double angle=Math.atan2(hunt.caller.getZ()-prey.getZ(),hunt.caller.getX()-prey.getX());
        if(flank!=null) {
            double d=prey.distanceToSqr(Vec3.atCenterOf(flank));
            if(d>14*14||d<6*6) {claims().release(flank,FLANK,cat.getUUID());flank=null;}
        }
        if(flank==null&&now()>=checkAfter) {
            checkAfter=now()+20;
            double side=(cat.getId()%2==0?1:-1)*(1.2+cat.getRandom().nextDouble());
            flank=flankCell(new Spots.LevelEnv(cat.level()),claims(),cat.getUUID(),prey.blockPosition(),angle+side,
                    cat.getRandom(),this::standable,now());
        }
        if(flank==null||cat.distanceToSqr(Vec3.atCenterOf(flank))<2.25) {
            cat.getNavigation().stop();pose=Lion.Work.CROUCH;
        } else {
            pose=Lion.Work.STALK;
            if(now()%10==0)Spots.Mover.of(cat).pathTo(flank,1.05);
        }
        if(flank!=null&&now()%40==0)claims().refresh(flank,FLANK,cat.getUUID(),now());
    }

    private void share(Hunt party,BlockPos fall) {
        party.over=true;
        var members=cat.others(48);
        boolean male=members.stream().anyMatch(l->l.male()&&l.distanceToSqr(Vec3.atCenterOf(fall))<=256);
        for(var lion:members) if(lion.hunt.hunt==party||lion.distanceToSqr(Vec3.atCenterOf(fall))<=256)
            lion.hunt.meal(fall,male);
        meal(fall,male);
    }

    private void meal(BlockPos fall,boolean malePresent) {
        if(hunt!=null)withdraw();
        clearMeal();
        maleFirst=malePresent;
        food=fall;mealAt=now();chewAt=-1;pose=null;
        if(cat.distanceToSqr(Vec3.atCenterOf(fall))<=256)cat.fed(fall);
    }
    static BlockPos seat(Spots.Claims claims,UUID who,BlockPos centre,RandomSource rng,Predicate<BlockPos> valid,long now) {
        BlockPos found=LooseSpots.inArea(claims,MEAL,1,who,centre,3,rng,
                p->!centre.equals(p)&&claims.free(p,MEAL,who,1,now)&&valid.test(p),now);
        if(found!=null)return found;
        // A sparse random sample can miss all level ground. Try the eight
        // immediate neighbours before deferring the next search.
        int start=rng.nextInt(8);
        for(int i=0;i<8;i++) {
            int n=(start+i)%8;
            if(n>=4)n++;
            var p=centre.offset(n%3-1,0,n/3-1);
            if(valid.test(p)&&claims.claim(p,MEAL,who,1,now))return p;
        }
        return null;
    }
    private void eat() {
        long now=now();
        if(seat==null) {
            if((now-mealAt)%10!=0)return;
            seat=seat(claims(),cat.getUUID(),food,cat.getRandom(),this::standable,now);
            if(seat==null)return;
        }
        if(now%40==0)claims().refresh(seat,MEAL,cat.getUUID(),now);
        if(cat.distanceToSqr(Vec3.atCenterOf(seat))>2.25) {
            if(now%10==0)Spots.Mover.of(cat).pathTo(seat,1.1);
            pose=Lion.Work.WALK;
            return;
        }
        cat.getNavigation().stop();
        cat.getLookControl().setLookAt(food.getX()+.5,food.getY(),food.getZ()+.5);
        if(maleFirst&&!cat.male()&&now-mealAt<60) {pose=Lion.Work.CROUCH;return;}
        if(chewAt<0) {cat.fed(food);chewAt=now;}
        pose=Lion.Work.FEED;
    }
}
