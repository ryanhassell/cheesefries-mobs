package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.Comparator;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;

/** Groups of three close a horseshoe behind a fish and dip their bills on one shared beat. */
public final class Pelican extends PathfinderMob {
    public static final int FREE=0,FORM=1,DRIVE=2,SCOOP=3,FLIGHT=4;
    private static final EntityDataAccessor<Integer> TASK=SynchedEntityData.defineId(Pelican.class,EntityDataSerializers.INT);
    public float spread,spreadO,dip,dipO,afloat,afloatO;
    private int ready,flight,alert;
    private Vec3 escape=Vec3.ZERO;
    private Hunt hunt;
    public Pelican(EntityType<? extends Pelican> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return ForestBird.birdAttributes(16,.15);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(TASK,FREE);
    }
    public int task() {return entityData.get(TASK);}
    @Override protected void registerGoals() {
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.84,82) {
            @Override public boolean canUse() {return onGround()&&!isInWater()&&task()==FREE&&super.canUse();}
        });
    }
    @Override public boolean checkSpawnObstruction(net.minecraft.world.level.LevelReader level) {
        return level.isUnobstructed(this);
    }
    @Override protected SoundEvent getAmbientSound() {return task()==FREE?BigFaunaCall.AMERICAN_WHITE_PELICAN_GRUMBLE.event():null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.AMERICAN_WHITE_PELICAN_CROAK.event();}
    @Override public int getAmbientSoundInterval() {return 518;}
    @Override protected float getSoundVolume() {return .23F;}
    private void face(Vec3 aim) {
        if(aim.horizontalDistanceSqr()<1E-5)return;
        setYRot((float)(Mth.atan2(aim.z,aim.x)*Mth.RAD_TO_DEG)-90);
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
    }
    private boolean available() {
        return isAlive()&&isInWater()&&!isLeashed()&&!isPassenger()&&!isNoAi()&&flight==0;
    }
    private void depart() {
        if(hunt!=null)hunt.end();
        navigation.stop();
        flight=64;
        alert=tickCount+167;
        entityData.set(TASK,FLIGHT);
        playSound(BigFaunaCall.AMERICAN_WHITE_PELICAN_CROAK.event(),.21F,1.03F);
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            spreadO=spread;
            dipO=dip;
            afloatO=afloat;
            spread=Mth.approach(spread,task()==FLIGHT||(!onGround()&&!isInWater()&&getDeltaMovement().y<-.27)?1:0,.14F);
            dip=Mth.approach(dip,task()==SCOOP?1:0,task()==SCOOP?.21F:.098F);
            afloat=Mth.approach(afloat,isInWater()?1:0,.14F);
            return;
        }
        if(isPassenger()||isLeashed()||isNoAi()) {
            if(hunt!=null)hunt.end();
            flight=0;
            entityData.set(TASK,FREE);
            return;
        }
        if(tickCount>=alert&&tickCount%6==0&&(onGround()||isInWater())) {
            var danger=getLastHurtByMob();
            if(danger==null||tickCount-getLastHurtByMobTimestamp()>30)
                danger=level().getNearestPlayer(this,4);
            if(danger!=null&&danger.isAlive()&&!(danger instanceof net.minecraft.world.entity.player.Player p
                    &&(p.isCreative()||p.isSpectator()||p.isShiftKeyDown()))
                    &&level().noCollision(this,getBoundingBox().expandTowards(0,1,0))) {
                escape=position().subtract(danger.position()).multiply(1,0,1).normalize();
                depart();
            }
        }
        if(flight>0) {
            if(horizontalCollision)escape=new Vec3(-escape.z,0,escape.x);
            face(escape);
            setDeltaMovement(escape.scale(.316).add(0,flight>50?.376:flight>33?.048:-.189,0));
            if(--flight==0||(flight<48&&(isInWater()||onGround()))) {
                flight=0;
                entityData.set(TASK,FREE);
            }
            return;
        }
        if(hunt!=null) {
            hunt.tick();
            return;
        }
        if(!isInWater())return;
        setDeltaMovement(0,buoyancy(),0);
        if(tickCount<ready)return;
        ready=tickCount+30;
        var fish=RiverHunt.nearest(this,6.5);
        if(fish==null||!PoolLife.water(level(),fish.blockPosition()))return;
        if(!level().getEntitiesOfClass(Pelican.class,fish.getBoundingBox().inflate(15,3,15),
                p->p.hunt!=null&&p.hunt.prey==fish).isEmpty())return;
        var others=level().getEntitiesOfClass(Pelican.class,getBoundingBox().inflate(9,2,9),
                p->p!=this&&p.hunt==null&&p.available()&&p.cooldownDone()&&hasLineOfSight(p));
        if(others.size()<2)return;
        others.sort(Comparator.comparingDouble(p->p.distanceToSqr(fish)));
        Vec3 toward=bay(fish.blockPosition());
        if(toward!=null)new Hunt(fish,toward,others.get(0),others.get(1));
    }
    private int restUntil;
    private boolean cooldownDone() {return tickCount>=restUntil;}
    private double buoyancy() {
        var p=blockPosition();
        if(PoolLife.water(level(),p.above()))return .11;
        return Math.clamp((p.getY()+.59-getY())*.29+.005,-.08,.08);
    }
    private Vec3 bay(BlockPos prey) {
        int best=5;
        Vec3 way=null;
        for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            int depth=0;
            for(int i=1;i<=3;i++) {
                var p=prey.relative(dir,i);
                if(!PoolLife.water(level(),p)||!level().getBlockState(p.above()).isAir()) {depth=6;break;}
                if(i==3)while(depth<5&&PoolLife.water(level(),p.below(depth)))depth++;
            }
            if(depth<best&&depth<=2) {
                best=depth;
                way=new Vec3(dir.getStepX(),0,dir.getStepZ());
            }
        }
        return way;
    }
    private final class Hunt {
        private final AbstractFish prey;
        private final Vec3 origin,way,across;
        private final Pelican[] birds;
        private long last=-1;
        private int elapsed,drive,scoop;
        Hunt(AbstractFish fish,Vec3 direction,Pelican left,Pelican right) {
            prey=fish;
            origin=fish.position();
            way=direction;
            across=new Vec3(-way.z,0,way.x);
            if(left.position().subtract(right.position()).dot(across)>0)birds=new Pelican[]{right,Pelican.this,left};
            else birds=new Pelican[]{left,Pelican.this,right};
            for(var bird:birds) {
                bird.hunt=this;
                bird.entityData.set(TASK,FORM);
            }
        }
        void end() {
            for(var bird:birds)if(bird.hunt==this) {
                bird.hunt=null;
                bird.entityData.set(TASK,FREE);
                bird.ready=bird.restUntil=bird.tickCount+(scoop>0?396:46);
            }
        }
        void tick() {
            long now=level().getGameTime();
            if(last==now)return;
            last=now;
            for(var bird:birds)if(!bird.available()||bird.level()!=level()||bird.hunt!=this) {end();return;}
            if(scoop>0) {
                for(var bird:birds)bird.setDeltaMovement(0,bird.buoyancy(),0);
                if(++scoop==7) {
                    playSound(BigFaunaCall.AMERICAN_WHITE_PELICAN_SPLASH.event(),.27F,1);
                    if(distanceToSqr(prey)<3.28)RiverHunt.bite(Pelican.this,prey);
                }
                if(scoop>16)end();
                return;
            }
            if(++elapsed>196||!RiverHunt.wild(Pelican.this,prey)||prey.distanceToSqr(origin)>21
                    ||!hasLineOfSight(prey)) {end();return;}
            boolean formed=true;
            double close=Math.min(1,drive/43.);
            var centre=origin.add(way.scale(close*2.35));
            for(int i=-1;i<=1;i++) {
                var bird=birds[i+1];
                var offset=across.scale(i*(1.86-.72*close)).subtract(way.scale(i==0?2.38-1.3*close:.68-.32*close));
                var delta=centre.add(offset).subtract(bird.position()).multiply(1,0,1);
                if(delta.lengthSqr()>.39)formed=false;
                bird.face(prey.position().subtract(bird.position()));
                bird.setDeltaMovement(PoolLife.cap(delta.scale(.26),.145).add(0,bird.buoyancy(),0));
            }
            if(drive>0||formed) {
                drive++;
                if(drive==1)for(var bird:birds)bird.entityData.set(TASK,DRIVE);
                var steer=centre.add(way.scale(.34)).subtract(prey.position()).multiply(1,0,1);
                prey.setDeltaMovement(PoolLife.cap(steer.scale(.39),.096).add(0,prey.getDeltaMovement().y,0));
                if(drive>=44&&formed&&prey.distanceToSqr(centre)<.83) {
                    scoop=1;
                    for(var bird:birds)bird.entityData.set(TASK,SCOOP);
                }
            }
        }
    }
}
