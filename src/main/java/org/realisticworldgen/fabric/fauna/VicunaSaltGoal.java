package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.function.Supplier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Spots;

/** PT-4. Take a free place at exposed salt while the family is settled. The salt is never harvested. */
final class VicunaSaltGoal extends Goal {
    static final int LIMIT=120,DURATION=76,RETRY=320,COOLDOWN=2400;
    private final Vicuna animal;
    private final Supplier<SaigaRoute.Sites> ground;
    private SaigaRoute.Sites sites;
    private SaigaRoute.Site site;
    private Spots.Claims claims;
    private Spots.Approach walk;
    private int elapsed,licking;
    private long nextSearch;
    private boolean shorn;

    VicunaSaltGoal(Vicuna animal,Supplier<SaigaRoute.Sites> ground) {
        this.animal=animal;
        this.ground=ground;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    // The forefeet extend farther forward than a saiga's. Keep the same two claims and center the stance.
    static SaigaRoute.Site center(SaigaRoute.Site chosen) {
        return new SaigaRoute.Site(chosen.salt(),chosen.feet(),Vec3.atBottomCenterOf(chosen.feet()),chosen.layers());
    }
    static boolean planted(Vec3 at,Vec3 stand) {
        return Math.abs(at.y-stand.y)<.005&&Spots.arrived(at,stand,.08);
    }
    // The tail reaches just beyond the back edge of the standing cell.
    static boolean roomBehind(SaigaRoute.Sites sites,SaigaRoute.Site site) {
        var feet=site.feet();
        var rear=feet.offset(feet.getX()-site.salt().getX(),0,feet.getZ()-site.salt().getZ());
        return sites.level().hasChunkAt(rear)&&sites.level().getBlockState(rear).isAir();
    }
    private boolean ready() {
        return animal.isAlive()&&!animal.isNoAi()&&!animal.isBaby()&&animal.getScale()==1&&animal.freeForSalt()
                &&!animal.isLeashed()&&!animal.isPassenger()&&!animal.isVehicle()&&!animal.isInLove()
                &&!animal.isInWater()&&!animal.isInLava()&&!animal.isOnFire()&&animal.hurtTime==0
                &&animal.getTarget()==null&&animal.mind().need()==Mind.Need.NONE
                &&animal.mind().fear()<.2F&&animal.mind().awake(animal)>.5;
    }
    @Override public boolean canUse() {
        long now=animal.level().getGameTime();
        if(animal.level().isClientSide()||now<nextSearch||animal.tickCount<40+animal.individual()*80
                ||!animal.onGround()||!animal.getNavigation().isDone()||!ready())return false;
        nextSearch=now+RETRY+animal.getRandom().nextInt(100);
        var terrain=ground.get();
        if(terrain.halite()==null&&terrain.pile()==null)return false;
        var reservations=Spots.Claims.of(animal.level());
        var chosen=terrain.reserve(animal.position(),reservations,animal.getUUID(),animal.getRandom(),now);
        if(chosen==null)return false;
        if(!roomBehind(terrain,chosen)) {
            chosen.release(reservations,animal.getUUID());
            return false;
        }
        sites=terrain;
        claims=reservations;
        site=center(chosen);
        return true;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        shorn=animal.shorn();
        elapsed=licking=0;
        walk=Spots.approach(animal,site.stand(),.48);
    }
    @Override public boolean canContinueToUse() {
        return site!=null&&animal.level()==sites.level()&&shorn==animal.shorn()&&ready()
                &&(licking>0?licking<DURATION:elapsed<LIMIT)
                &&walk.state()!=Spots.State.GAVE_UP&&(walk.state()!=Spots.State.ARRIVED||animal.getNavigation().isDone())
                &&sites.valid(site)&&roomBehind(sites,site);
    }
    @Override public void tick() {
        long now=animal.level().getGameTime();
        if(!canContinueToUse()||elapsed++%10==0&&(!claims.refresh(site.salt(),LooseSpots.LICK,animal.getUUID(),now)
                ||!claims.refresh(site.feet(),SaigaRoute.STAND,animal.getUUID(),now))) {stop();return;}
        if(walk.tick()!=Spots.State.ARRIVED)return;
        var stand=site.stand();
        if(!animal.onGround()||animal.position().distanceToSqr(stand)>.16) {stop();return;}
        // Let ground drag finish the last step. Continually steering inside a quarter block overshoots.
        double speed=animal.getDeltaMovement().horizontalDistance();
        if(!planted(animal.position(),stand)||licking==0&&!Spots.arrived(animal,stand,.07)) {
            if(licking>0)stop();
            else if(speed<.03)animal.getMoveControl().setWantedPosition(stand.x,stand.y,stand.z,.16);
            return;
        }
        var surface=Vec3.atBottomCenterOf(site.salt()).add(0,site.layers()==0?1:site.layers()*.125,0);
        animal.getLookControl().setLookAt(surface.x,surface.y,surface.z);
        float yaw=(float)Math.toDegrees(Math.atan2(animal.getX()-surface.x,surface.z-animal.getZ()));
        animal.setYRot(Mth.approachDegrees(animal.getYRot(),yaw,14));
        animal.setYBodyRot(animal.getYRot());
        if(Math.abs(Mth.wrapDegrees(yaw-animal.getYRot()))>2||speed>.003) {
            if(licking>0)stop();
            return;
        }
        if(licking++==0) {
            animal.salt(site.layers());
            nextSearch=now+COOLDOWN;
        }
    }
    @Override public void stop() {
        if(site==null)return;
        site.release(claims,animal.getUUID());
        if(walk!=null&&walk.state()==Spots.State.MOVING)animal.getNavigation().stop();
        animal.salt(-1);
        site=null;
        claims=null;
        sites=null;
        walk=null;
    }
}
