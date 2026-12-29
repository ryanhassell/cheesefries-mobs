package org.realisticworldgen.fabric.fauna;

import java.util.Comparator;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.NaturalSite;
import org.realisticworldgen.fabric.mob.SiteLedger;
import org.realisticworldgen.planet.PlanetModel;

/** A cliff takeoff, a wing-propelled dive and a delivery to the same sheltered crevice. */
public final class Puffin extends ForestBird {
    private static final EntityDataAccessor<Integer> STAGE=SynchedEntityData.defineId(Puffin.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LOAD=SynchedEntityData.defineId(Puffin.class,EntityDataSerializers.INT);
    private static final NaturalSite.Quota NEST=new NaturalSite.Quota("puffin_nest",2,8);
    public static final int REST=0,OUT=1,DIVE=2,CLIMB=3,HOME=4,FEED=5;
    public float fly,flyO,plunge,plungeO,bow,bowO;
    private BlockPos nest;
    public Puffin(EntityType<? extends Puffin> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return birdAttributes(9,.224);}
    public static boolean coast(PlanetModel planet,int x,int z) {
        double height=planet.column(x,z).height()-planet.config.seaLevel();
        return height>=2&&height<=MobSpawns.CLIFF_MOST&&MobSpawns.seaNear(planet,x,z,.08,.48);
    }
    static boolean bank(LevelAccessor level,BlockPos at) {
        var planet=MobSpawns.planet(level);
        return planet!=null&&coast(planet,at.getX(),at.getZ())&&Scree.step(level,at)&&level.canSeeSky(at);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STAGE,REST);
        data.define(LOAD,0);
    }
    @Override protected void registerGoals() {
        super.registerGoals();
        goalSelector.removeAllGoals(g->g instanceof FloatGoal);
        goalSelector.addGoal(0,new FloatGoal(this) {
            @Override public boolean canUse() {return stage()==REST&&super.canUse();}
        });
    }
    @Override Goal displayGoal() {return new Trip();}
    @Override SoundEvent alarm() {return BigFaunaCall.ATLANTIC_PUFFIN_WHIRR.event();}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.ATLANTIC_PUFFIN_GROWL.event();}
    @Override protected float getSoundVolume() {return .17F;}
    public int stage() {return entityData.get(STAGE);}
    public int fish() {return entityData.get(LOAD);}
    public BlockPos nest() {return nest;}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            int phase=stage();
            flyO=fly;
            plungeO=plunge;
            bowO=bow;
            fly=Mth.approach(fly,phase>=OUT&&phase<=HOME?1:0,.16F);
            plunge=Mth.approach(plunge,phase==DIVE?1:0,.22F);
            bow=Mth.approach(bow,phase==FEED?1:0,.15F);
        }
    }
    private boolean sheltered(BlockPos at) {
        return level().hasChunkAt(at)&&level().getBlockState(at).isAir()
                &&level().getBlockState(at.above()).isSolid()&&level().getBlockState(at.below()).isSolid();
    }
    private BlockPos burrow(ServerLevel server,BlockPos ledge) {
        for(Direction d:Direction.Plane.HORIZONTAL) {
            var cell=ledge.relative(d);
            if(sheltered(cell))return cell;
        }
        if(!NaturalSite.griefing(server))return null;
        for(Direction d:Direction.Plane.HORIZONTAL) {
            var cell=ledge.relative(d);
            if(!server.hasChunkAt(cell)||!server.getBlockState(cell.above()).isSolid()
                    ||!server.getBlockState(cell.below()).isSolid())continue;
            var soil=server.getBlockState(cell);
            if(!(soil.is(Blocks.DIRT)||soil.is(Blocks.GRASS_BLOCK)))continue;
            var book=SiteLedger.of(server);
            if(book.reverts().size()>=SiteLedger.MAX_REVERTS||!NaturalSite.claim(server,cell,NEST).ok())return null;
            var air=Blocks.AIR.defaultBlockState();
            if(book.schedule(cell,air,soil,server.getGameTime()+SiteLedger.DAY_TICKS*8,NEST.kind())
                    &&server.setBlock(cell,air,3))return cell;
        }
        return null;
    }
    // A 0.79-tall bird cruising 1.3 above the ledge can catch its head on a two-block opening.
    static boolean descend(LevelAccessor level,BlockPos ledge,double distanceSq,boolean blocked) {
        if(distanceSq<.42)return true;
        if(!blocked||distanceSq>=1||!Scree.step(level,ledge))return false;
        var lip=ledge.above(2);
        return !level.getBlockState(lip).getCollisionShape(level,lip).isEmpty();
    }

    private final class Trip extends Goal {
        private AbstractFish prey;
        private BlockPos ledge;
        private int ready,time,age;
        private boolean done;
        Trip() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canUse() {
            if(tickCount<ready||!isAlive()||isLeashed()||isPassenger()||!onGround()||isInWater()
                    ||!(level() instanceof ServerLevel server))return false;
            ready=tickCount+82;
            prey=server.getEntitiesOfClass(AbstractFish.class,getBoundingBox().inflate(18,16,18),
                    f->RiverHunt.wild(Puffin.this,f)&&f.getY()<=getY()-2&&f.getY()>=getY()-15
                            &&level().getFluidState(f.blockPosition()).is(FluidTags.WATER))
                    .stream().min(Comparator.comparingDouble(f->distanceToSqr(f))).orElse(null);
            if(prey==null)return false;
            ledge=blockPosition();
            if(!Scree.step(server,ledge))return false;
            if(nest==null||!sheltered(nest)||!nest.closerThan(ledge,1.3))nest=burrow(server,ledge);
            return true;
        }
        @Override public void start() {
            time=0;
            done=false;
            navigation.stop();
            enter(OUT);
            playSound(alarm(),.18F,1);
        }
        private void enter(int phase) {age=0;entityData.set(STAGE,phase);}
        @Override public boolean canContinueToUse() {
            return ledge!=null&&!done&&isAlive()&&!isLeashed()&&!isPassenger()&&time<306
                    &&ledge.closerToCenterThan(position(),32)&&level().hasChunkAt(ledge);
        }
        @Override public void stop() {
            if(ledge==null)return;
            ledge=null;
            entityData.set(LOAD,0);
            enter(REST);
            ready=tickCount+353;
            prey=null;
        }
        private boolean atBurrow() {
            return nest!=null&&blockPosition().equals(ledge)&&sheltered(nest);
        }
        private void steer(Vec3 target,double speed,double vy) {
            var d=target.subtract(position()).multiply(1,0,1);
            if(d.horizontalDistanceSqr()>.01)face(d);
            var move=d.normalize().scale(Math.min(speed,d.length()));
            setDeltaMovement(move.x,vy,move.z);
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            time++;
            age++;
            var home=Vec3.atBottomCenterOf(ledge);
            // The original 18 by 16 by 18 search radii fit inside 32 blocks of the ledge.
            if(stage()<=DIVE&&(!RiverHunt.wild(Puffin.this,prey)||!ledge.closerToCenterThan(prey.position(),32))) {
                prey=null;
                enter(CLIMB);
            }
            switch(stage()) {
                case OUT -> {
                    var delta=prey.position().subtract(position());
                    if(delta.horizontalDistanceSqr()<.91)enter(DIVE);
                    else if(age>79)enter(CLIMB);
                    else steer(prey.position(),.422,Math.clamp((home.y+1.6-getY())*.32,-.11,.31));
                }
                case DIVE -> {
                    if(age==1)playSound(BigFaunaCall.ATLANTIC_PUFFIN_SPLASH.event(),.17F,1);
                    steer(prey.position(),.31,Math.clamp((prey.getY()-getY())*.56,-.54,.28));
                    if(isInWater()&&distanceToSqr(prey)<1.82&&hasLineOfSight(prey)) {
                        RiverHunt.bite(Puffin.this,prey);
                        if(!prey.isAlive())entityData.set(LOAD,fish()+1);
                        prey=fish()<3?RiverHunt.nearest(Puffin.this,3.8):null;
                        if(prey==null)enter(CLIMB);
                    }
                    if(age>60||onGround()&&!isInWater())enter(CLIMB);
                }
                case CLIMB -> {
                    if(getY()>home.y+1.25)enter(HOME);
                    else setDeltaMovement(0,.41,0);
                }
                case HOME -> {
                    double distance=home.subtract(position()).horizontalDistanceSqr();
                    steer(home,.396,descend(level(),ledge,distance,horizontalCollision)?-.21:Math.clamp((home.y+1.3-getY())*.25,-.2,.21));
                    if(distance<.24&&onGround()) {
                        setDeltaMovement(Vec3.ZERO);
                        if(fish()>0&&atBurrow())enter(FEED);
                        else done=true;
                    }
                }
                case FEED -> {
                    if(!atBurrow()) {done=true;return;}
                    face(Vec3.atCenterOf(nest).subtract(position()));
                    if(age>=21) {
                        entityData.set(LOAD,0);
                        done=true;
                    }
                }
            }
        }
    }
}
