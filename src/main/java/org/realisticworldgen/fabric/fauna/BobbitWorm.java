package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;

/** Leave the burrow intact and strike upwards only at unprotected fish within reach. */
public final class BobbitWorm extends ReefAnimal {
    private AbstractFish quarry;
    private int ready;
    private final BobbitFeelers feelers=new BobbitFeelers();
    private int rippleStart=-1,rippleSide;
    public BobbitWorm(EntityType<? extends BobbitWorm> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return fishAttributes(10);}
    @Override protected SoundEvent getAmbientSound() {return action()==0?null:BigFaunaCall.BOBBIT_WORM_SCRAPE.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.BOBBIT_WORM_TWITCH.event();}
    @Override public boolean isPushable() {return false;}
    static boolean water(LevelAccessor level,BlockPos pos) {
        return GardenEelContent.onSand(level,pos)&&level.getEntitiesOfClass(BobbitWorm.class,
                new net.minecraft.world.phys.AABB(pos)).isEmpty();
    }
    public boolean buried() {return GardenEel.burrow(level(),blockPosition());}
    private boolean overhead(AbstractFish fish) {
        return RiverHunt.wild(this,fish)&&fish.getY()>=getY()&&fish.getY()<getY()+1.19
                &&fish.position().subtract(position()).horizontalDistanceSqr()<BobbitFeelers.BITE_RADIUS_SQR&&hasLineOfSight(fish);
    }
    private boolean calm() {
        return action()==0&&isAlive()&&hurtTime==0&&!isNoAi()&&!isPassenger()&&!isVehicle()
                &&getTarget()==null&&getScale()==1&&isInWater();
    }

    @Override public void aiStep() {
        super.aiStep();
        // The ordinary swim tick can be skipped on lost support or leaving water.
        if(level() instanceof ServerLevel server&&feelers.active()) {
            byte event=feelers.update(server,server.getGameTime(),position(),calm()&&server.hasChunkAt(blockPosition())&&buried());
            if(event!=0)server.broadcastEntityEvent(this,event);
        }
    }

    @Override public void handleEntityEvent(byte event) {
        if(event==BobbitFeelers.RIGHT||event==BobbitFeelers.LEFT) {
            rippleStart=tickCount;
            rippleSide=event==BobbitFeelers.RIGHT?1:-1;
        } else if(event==BobbitFeelers.STOP)rippleStart=-1;
        else super.handleEntityEvent(event);
    }

    public int rippleSide() {return rippleSide;}
    public float rippleAge(float partial) {
        if(rippleStart<0||tickCount-rippleStart>=BobbitFeelers.DURATION||!calm())return -1;
        return tickCount-rippleStart+partial;
    }

    @Override boolean encounter(ServerLevel level) {
        if(!buried()) {
            frame(0);
            quarry=null;
            return false;
        }
        setDeltaMovement(Vec3.ZERO);
        if(action()==0) {
            if(tickCount<ready||tickCount%3!=0)return true;
            // Share the existing box and cadence. Check every possible bite
            // before responding to a passing fish, even if it came first.
            var prey=level.getEntitiesOfClass(AbstractFish.class,getBoundingBox().inflate(.75,1.3,.75),f->RiverHunt.wild(this,f));
            quarry=null;
            for(var fish:prey)if(overhead(fish)) {quarry=fish;break;}
            if(quarry==null) {
                if(prey.isEmpty())return true;
                long now=level.getGameTime();
                if(!feelers.ready(now)||!calm())return true;
                for(int i=0;i<Math.min(3,prey.size());i++) {
                    var fish=prey.get(i);
                    byte event=feelers.pass(level,now,position(),yBodyRot,fish.position(),fish.getDeltaMovement());
                    if(event!=0) {level.broadcastEntityEvent(this,event);break;}
                }
                return true;
            }
            face(quarry.position());
            playSound(BigFaunaCall.BOBBIT_WORM_SNAP.event(),.17F,.96F);
        }
        frame(action()+1);
        if(action()==4&&overhead(quarry))RiverHunt.bite(this,quarry);
        if(action()>=23) {
            frame(0);
            quarry=null;
            ready=tickCount+130;
        }
        return true;
    }
}
