package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.PupfishRules.Skin;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.season.FaunaClimate;

import java.util.ArrayList;
import java.util.EnumSet;

/** SMALL FAUNA 2.27 (SF2-33). THE DESERT PUPFISH: a two-inch fish of oasis pools and hot spring outflows that lives in small loose groups
 *  over the bed of shallow water. In the warm season half of them (the males) each take a small spot over the bed and turn bright blue
 *  while they hold it, darting at another male that comes within two blocks like a playing puppy; the females stay olive and barred. All
 *  of them pick at the bed now and then, and scatter from a heron's shadow. A bucket takes one (and keeps its sex).
 *
 *  <ul>
 *  <li><b>Near the bed.</b> It is pulled to {@link PupfishRules#HOVER} over the bed under it ({@link #hoverStep}) and roams between spots of
 *      water {@link PupfishRules#DEPTH_MIN} to {@link PupfishRules#DEPTH_MAX} deep ({@link RoamGoal}), each fish on its own bearing, so a
 *      group is loose, never a school. It is the vanilla fish with the swim goal swapped for that one.</li>
 *  <li><b>Territory.</b> {@link #male()} (50 %), in the warm season ({@link PupfishRules#breeding}: tWeek at least 18, or no winter),
 *      claims a 1.5-block spot within six blocks, never within three of another male's ({@link TerritoryGoal}); while it holds one its
 *      {@link #skin()} is BLUE ({@link PupfishRules#dress}). Anything else wears DULL.</li>
 *  <li><b>Dart.</b> A holder darts at another male within two blocks: 10 to 20 ticks, a shove and no harm, then a rest of 60 to 120.</li>
 *  <li><b>Pick.</b> Every 20 to 60 ticks, at the bed: a cosmetic nod ({@link #pick}); no block changes.</li>
 *  <li><b>Scatter.</b> A heron (its {@link Minds#PUPFISH} mind) sends it away along the bed for {@link PupfishRules#FLEE_FOR} ticks.</li>
 *  <li>Hot spring water is no trouble to it (the spring's own effect is not harmful to a fish). Eats nothing in the mod; the heron eats it;
 *      it drops only its bucket (no raw, no cooked).</li>
 *  </ul>
 *
 *  <h2>Bounded</h2>
 *  The spot look is {@link PupfishRules#SPOT_TRIES} column reads and one box query every {@link PupfishRules#SCAN_EVERY} ticks, only by a
 *  breeding male without a spot; the dart look is one box query every 10 ticks, only by a holder; the season is read every 200 ticks.
 *
 *  <h2>Render contract (2.27, 2.3)</h2>
 *  {@link #skin()}, {@link #male()}, {@link #dart(float)} (0..1), {@link #pick(float)} (0..1 through a nod) and the common
 *  {@link #individual()}, {@link #inWater()}, {@link #swim()}, {@link #flee()}, {@link #variant()}. */
public final class Pupfish extends AbstractFish implements Mind.Holder,SmallFauna {
    /** The entity event the server broadcasts for one pick at the bed. */
    public static final byte PICK_EVENT=99;

    private static final EntityDataAccessor<Byte> SKIN=SkinStates.define(Pupfish.class);
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(Pupfish.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DART=SynchedEntityData.defineId(Pupfish.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> FLEE=SynchedEntityData.defineId(Pupfish.class,EntityDataSerializers.BOOLEAN);

    /** Where the warm season comes from: the climate on a server, and whatever a test hands on a plain level. */
    @FunctionalInterface public interface Season {boolean breeding(Level level,BlockPos at);}
    public static final Season CLIMATE=(level,at)->level instanceof ServerLevel server
            &&PupfishRules.breeding(FaunaClimate.at(server,at).tWeek(),FaunaClimate.at(server,at).noWinter());
    /** Test hook: the season source (a plain level has no climate). */
    private Season season=CLIMATE;
    public void setSeason(Season season) {this.season=season;}

    private boolean stocked;
    private Mind mind;
    /** The held spot (x, z, the bed's top there), ticks of the hold left, ticks to the next look for one. */
    private PupfishRules.Spot spot;
    private int holdLeft,scanIn,dartLeft,dartRest,pickIn,fleeing,roamFor,seasonIn;
    private boolean breedingNow;
    private Pupfish dartAt;
    private double fleeX=1,fleeZ,roamX,roamY,roamZ;
    private boolean roaming;
    /** Client only: the eased contract (now, last tick). */
    public float dartAmt,dartAmtO,fleeAmt,fleeAmtO,swimAmt,swimAmtO;
    private int pickAge=-1;
    /** Client only: how far through the model's dart (coil, snap, chase, brake; 0 none) and through the scatter burst (the C-start) it is, now and last tick. */
    public float dartP,dartPO,scatterP,scatterPO;
    /** The dart holds in the chase while the server's dart flag is up, then runs out through the brake. */
    static final float DART_HOLD=.72F;
    /** Darts begun and picks made (a test counts them). */
    public int darts,picks;

    public Pupfish(EntityType<? extends Pupfish> type,Level level) {
        super(type,level);
        scanIn=random.nextInt(PupfishRules.SCAN_EVERY);
        pickIn=PupfishRules.pickTicks(random);
        seasonIn=random.nextInt(200);
        setMale(random.nextBoolean());
    }
    public static AttributeSupplier.Builder createAttributes() {
        return AbstractFish.createAttributes().add(Attributes.MAX_HEALTH,PupfishRules.MAX_HEALTH);
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.PUPFISH,random);return mind;}

    /** Built in the Mob constructor, before this class's fields exist: the goals ask the fish for what they need later. The vanilla swim goal
     *  goes (it wanders anywhere in the water); panic and the player avoidance stay (a hand sends it off). */
    @Override protected void registerGoals() {
        super.registerGoals();
        goalSelector.removeAllGoals(g->g instanceof RandomSwimmingGoal);
        goalSelector.addGoal(3,new TerritoryGoal());
        goalSelector.addGoal(5,new RoamGoal());
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        SkinStates.init(data,SKIN);
        data.define(MALE,false);
        data.define(DART,false);
        data.define(FLEE,false);
    }

    // ---------------------------------------------------------------- the render contract (2.27, 2.3)

    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public boolean inWater() {return isInWater();}
    public int variant() {return 0;}
    public Skin skin() {return SkinStates.get(entityData,SKIN,Skin.values());}
    public boolean male() {return entityData.get(MALE);}
    public void setMale(boolean male) {entityData.set(MALE,male);}
    public boolean darting() {return entityData.get(DART);}
    public boolean scattering() {return entityData.get(FLEE);}
    /** 0..1: the dart's lunge, eased on the client (the server's is the flag). */
    public float dart(float partial) {return level().isClientSide()?Mth.lerp(partial,dartAmtO,dartAmt):(darting()?1F:0F);}
    public float flee() {return level().isClientSide()?fleeAmt:(scattering()?1F:0F);}
    public float swim() {
        if(level().isClientSide()) return swimAmt;
        return Math.clamp((float)getDeltaMovement().horizontalDistance()*10F,0F,1F);
    }
    /** 0..1 through the model's dart (the coil, the snap, the chase, the brake), eased on the client; 0 when it is not darting. A phase that has just
     *  wrapped to 0 is not lerped back. */
    public float dartPhase(float partial) {return dartP<dartPO?dartP:Mth.lerp(partial,dartPO,dartP);}
    /** 0..1 through the scatter burst (the C-start, the snap and the coast), client; 0 when it is not scattering. */
    public float scatterPhase(float partial) {return scatterP<scatterPO?scatterP:Mth.lerp(partial,scatterPO,scatterP);}
    /** 0..1 how far through the nod's {@link PupfishRules#PICK_LEN} ticks it is (client), 0 when none. */
    public float pickProgress(float partial) {return pickAge<0?0F:Math.min(1F,(pickAge+partial)/PupfishRules.PICK_LEN);}
    /** 0..1 through a nod at the bed (client), 0 when none. */
    public float pick(float partial) {return pickAge<0?0F:Mth.sin((Math.min(pickAge+partial,PupfishRules.PICK_LEN))/PupfishRules.PICK_LEN*Mth.PI);}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {clientTick();return;}
        if(isInWater()) serverTick();
    }
    private void clientTick() {
        dartAmtO=dartAmt;fleeAmtO=fleeAmt;swimAmtO=swimAmt;dartPO=dartP;scatterPO=scatterP;
        if(darting()) dartP=Math.min(DART_HOLD,dartP+1F/12F);
        else if(dartP>0F) dartP=dartP+1F/6F>=1F?0F:dartP+1F/6F;
        scatterP=scattering()?Math.min(1F,scatterP+1F/PupfishRules.FLEE_FOR):0F;
        dartAmt=Math.clamp(dartAmt+(darting()?.35F:-.2F),0F,1F);
        fleeAmt=Math.clamp(fleeAmt+(scattering()?.4F:-.15F),0F,1F);
        swimAmt+=(Math.clamp((float)getDeltaMovement().horizontalDistance()*10F,0F,1F)-swimAmt)*.2F;
        if(pickAge>=0&&++pickAge>PupfishRules.PICK_LEN) pickAge=-1;
    }
    @Override public void handleEntityEvent(byte event) {
        if(event==PICK_EVENT) pickAge=0;
        else super.handleEntityEvent(event);
    }

    /** The server half of {@link #aiStep}. Public so a test drives it on the plain test level (no {@code ServerLevel}, so no
     *  {@code serverAiStep}). */
    public void serverTick() {
        if(--seasonIn<=0) {seasonIn=200;breedingNow=season.breeding(level(),blockPosition());}
        mind().tick(this);
        scatterStep();
        hoverStep();
        setSkin(PupfishRules.dress(male(),spot!=null,breedingNow));
        if(dartRest>0) dartRest--;
        if(--pickIn<=0) {
            pickIn=PupfishRules.pickTicks(random);
            double bed=PupfishRules.bed(level(),getX(),getY(),getZ());
            if(PupfishRules.mayPick(isInWater(),getY(),bed,darting(),fleeing>0)) {
                picks++;
                level().broadcastEntityEvent(this,PICK_EVENT);
            }
        }
    }
    /** Test hook: reads the season now. */
    public void readSeason() {breedingNow=season.breeding(level(),blockPosition());seasonIn=200;}
    public boolean breedingNow() {return breedingNow;}

    /** The scatter: a heron within the mind's flight distance sends it away along the bed for a short while. */
    private void scatterStep() {
        if(fleeing==0&&mind().fear()>=.8F&&mind().threatAt() instanceof Vec3 at) {
            double dx=getX()-at.x,dz=getZ()-at.z,d=Math.sqrt(dx*dx+dz*dz);
            if(d<mind().flightFrom(this,mind().threat())*1.2) {
                if(d<1e-3) {dx=fleeX;dz=fleeZ;d=1;}
                startFlee(dx/d,dz/d);
            }
        }
        if(fleeing>0) {
            fleeing--;
            double ease=Math.max(.3,fleeing/(double)PupfishRules.FLEE_FOR);
            var v=getDeltaMovement();
            setDeltaMovement(v.x+fleeX*PupfishRules.FLEE_SPEED*ease,v.y,v.z+fleeZ*PupfishRules.FLEE_SPEED*ease);
            float yaw=(float)(Mth.atan2(fleeZ,fleeX)*Mth.RAD_TO_DEG)-90;
            setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
            if(fleeing==0) entityData.set(FLEE,false);
        }
    }
    /** Starts a scatter along the unit vector (dx, dz): what the mind's fear does, and a test does without a mind. */
    public void startFlee(double dx,double dz) {
        fleeX=dx;fleeZ=dz;fleeing=PupfishRules.FLEE_FOR;
        dartLeft=0;dartAt=null;setDart(false);
        if(!scattering()) entityData.set(FLEE,true);
    }
    public int fleeingTicks() {return fleeing;}

    /** Keeps it over the bed: reads the bed under it every tick it moves (one column of up to {@link SculpinRules#BED_REACH} reads) and
     *  nudges its height. */
    public void hoverStep() {
        double dy=PupfishRules.pull(getY(),PupfishRules.bed(level(),getX(),getY(),getZ()));
        if(dy!=0) {var v=getDeltaMovement();setDeltaMovement(v.x,v.y+dy,v.z);}
    }

    private void setSkin(Skin skin) {SkinStates.set(entityData,SKIN,skin,Skin.values());}
    public void setDart(boolean value) {if(darting()!=value) entityData.set(DART,value);}
    public PupfishRules.Spot spot() {return spot;}
    public int holdLeft() {return holdLeft;}
    public boolean roaming() {return roaming;}

    // ---------------------------------------------------------------- the goals

    /** Whether another male holds a spot that would crowd {@code candidate}. */
    public boolean spokenFor(PupfishRules.Spot candidate) {
        for(var other:level().getEntitiesOfClass(Pupfish.class,getBoundingBox().inflate(PupfishRules.SPOT_REACH+PupfishRules.SPOT_SPACING+1),
                p->p!=this&&p.isAlive()&&p.spot!=null))
            if(PupfishRules.crowds(candidate.x(),candidate.z(),other.spot.x(),other.spot.z())) return true;
        return false;
    }
    /** The look for a spot: {@link PupfishRules#SPOT_TRIES} random columns within reach, each a bed in water of its depth with the whole patch over such water, one pick. */
    public PupfishRules.Spot scanForSpot() {
        var list=new ArrayList<PupfishRules.Spot>();
        for(int i=0;i<PupfishRules.SPOT_TRIES;i++) {
            double a=random.nextDouble()*Math.PI*2,r=Math.sqrt(random.nextDouble())*PupfishRules.SPOT_REACH;
            double x=getX()+Math.cos(a)*r,z=getZ()+Math.sin(a)*r;
            double bed=PupfishRules.bed(level(),x,getY(),z);
            if(Double.isNaN(bed)||!PupfishRules.depthOk(PupfishRules.waterDepth(level(),x,bed,z))) continue;
            // the whole 1.5-block patch is over water of its depth: the four points of its rim as well
            boolean patch=true;
            for(int k=0;k<4&&patch;k++) {
                double rx=x+(k<2?(k==0?1:-1):0)*PupfishRules.SPOT_RADIUS,rz=z+(k>=2?(k==2?1:-1):0)*PupfishRules.SPOT_RADIUS;
                double rb=PupfishRules.bed(level(),rx,getY(),rz);
                patch=!Double.isNaN(rb)&&PupfishRules.depthOk(PupfishRules.waterDepth(level(),rx,rb,rz));
            }
            if(patch) list.add(new PupfishRules.Spot(x,z,bed));
        }
        return PupfishRules.pickSpot(list,this::spokenFor,getX(),getZ(),random);
    }

    private boolean calm() {return fleeing==0&&isInWater();}

    /** A breeding male's spot, its patrol and its darts. */
    private final class TerritoryGoal extends Goal {
        private int patrolIn;
        TerritoryGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(!male()||!breedingNow||!calm()) return false;
            if(--scanIn>0) return false;
            scanIn=PupfishRules.SCAN_EVERY;
            var found=scanForSpot();
            if(found==null) return false;
            spot=found;
            return true;
        }
        @Override public boolean canContinueToUse() {
            boolean go=spot!=null&&male()&&breedingNow&&calm()&&holdLeft>0;
            return go;
        }
        @Override public void start() {holdLeft=PupfishRules.holdTicks(random);patrolIn=0;dartLeft=0;dartRest=0;}
        @Override public void tick() {
            holdLeft--;
            if(dartLeft>0) {dart();return;}
            // another male within the range: the dart (one look every 10 ticks)
            if(tickCount%10==0&&dartRest<=0) {
                var rival=nearestRival();
                if(rival!=null&&PupfishRules.mayDart(male(),spot!=null,breedingNow,rival.male(),distanceTo(rival),dartRest)) {
                    dartAt=rival;dartLeft=PupfishRules.dartTicks(random);darts++;setDart(true);
                    return;
                }
            }
            double toSpot=Math.hypot(spot.x()-getX(),spot.z()-getZ());
            if(toSpot>PupfishRules.SPOT_RADIUS*1.3) {
                getMoveControl().setWantedPosition(spot.x(),spot.bed()+PupfishRules.HOVER,spot.z(),1.0);
                return;
            }
            if(--patrolIn<=0) {
                patrolIn=20+random.nextInt(40);
                var p=PupfishRules.patrolPoint(spot.x(),spot.z(),random);
                getMoveControl().setWantedPosition(p[0],spot.bed()+PupfishRules.HOVER,p[1],.5);
            }
        }
        private void dart() {
            if(dartAt==null||!dartAt.isAlive()) {dartLeft=0;}
            else {
                getMoveControl().setWantedPosition(dartAt.getX(),Math.max(spot.bed()+PupfishRules.HOVER,getY()-.02),dartAt.getZ(),2.2);
                if(distanceToSqr(dartAt)<.5*.5) shove(dartAt);
                dartLeft--;
            }
            if(dartLeft<=0) {dartLeft=0;dartAt=null;dartRest=PupfishRules.dartRest(random);setDart(false);}
        }
        private void shove(Pupfish other) {
            double dx=other.getX()-getX(),dz=other.getZ()-getZ(),d=Math.max(1e-3,Math.sqrt(dx*dx+dz*dz));
            other.setDeltaMovement(other.getDeltaMovement().add(dx/d*PupfishRules.SHOVE,0,dz/d*PupfishRules.SHOVE));
        }
        @Override public void stop() {
            spot=null;dartLeft=0;dartAt=null;setDart(false);holdLeft=0;
            scanIn=PupfishRules.SCAN_EVERY+random.nextInt(PupfishRules.SCAN_EVERY);
        }
    }
    /** The nearest other male within the dart's range, or null. One box query. */
    public Pupfish nearestRival() {
        Pupfish best=null;double bd=Double.MAX_VALUE;
        for(var p:level().getEntitiesOfClass(Pupfish.class,getBoundingBox().inflate(PupfishRules.DART_RANGE),p->p!=this&&p.isAlive()&&p.male())) {
            double d=distanceToSqr(p);
            if(d<bd) {bd=d;best=p;}
        }
        return best;
    }
    /** Ticks of a dart left (a test reads it). */
    public int dartLeft() {return dartLeft;}
    public int dartRest() {return dartRest;}

    /** A free swim over the bed: a point within {@link PupfishRules#ROAM_REACH} in water it likes, each fish on its own bearing. */
    private final class RoamGoal extends Goal {
        RoamGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(!calm()||spot!=null||random.nextInt(30)!=0) return false;
            var t=pickRoam(random);
            if(t==null) return false;
            roamX=t.x;roamY=t.y;roamZ=t.z;
            return true;
        }
        @Override public boolean canContinueToUse() {
            return roaming&&calm()&&spot==null&&roamFor<PupfishRules.ROAM_GIVE_UP&&distanceToSqr(roamX,roamY,roamZ)>.1;
        }
        @Override public void start() {roaming=true;roamFor=0;}
        @Override public void tick() {
            roamFor++;
            getMoveControl().setWantedPosition(roamX,roamY,roamZ,1.0);
        }
        @Override public void stop() {roaming=false;}
    }
    /** A point over the bed within reach, in water {@link PupfishRules#wants}; null when none in a few tries. */
    public Vec3 pickRoam(RandomSource random) {
        double bedHere=PupfishRules.bed(level(),getX(),getY(),getZ());
        double depthHere=Double.isNaN(bedHere)?0:PupfishRules.waterDepth(level(),getX(),bedHere,getZ());
        for(int i=0;i<6;i++) {
            double a=random.nextDouble()*Math.PI*2,r=1+random.nextDouble()*(PupfishRules.ROAM_REACH-1);
            double x=getX()+Math.cos(a)*r,z=getZ()+Math.sin(a)*r;
            double bed=PupfishRules.bed(level(),x,getY(),z);
            if(Double.isNaN(bed)||!PupfishRules.wants(depthHere,PupfishRules.waterDepth(level(),x,bed,z))) continue;
            return new Vec3(x,bed+PupfishRules.HOVER,z);
        }
        return null;
    }

    // ---------------------------------------------------------------- where it comes from

    /** Rolls its sex; a bucket carries its own. */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                   SpawnGroupData group) {
        if(reason!=EntitySpawnReason.BUCKET) setMale(random.nextBoolean());
        return super.finalizeSpawn(level,difficulty,reason,group);
    }
    /** The stock places it; an egg, a command and a bucket may put it in any water. */
    public static boolean checkSpawnRules(EntityType<Pupfish> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }
    @Override public int getMaxSpawnClusterSize() {return 6;}

    // ---------------------------------------------------------------- stocked, saved, bucketed

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** MISC removes beyond 128 blocks; a stocked body keeps WATER_AMBIENT's 64 (ABUNDANCE 2.5). */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    /** A stocked pupfish is never written to a chunk unless a bucket or a name tag asked it to stay. */
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}

    @Override public ItemStack getBucketItemStack() {return new ItemStack(PupfishContent.BUCKET_OF_PUPFISH);}
    @Override public void saveToBucketTag(ItemStack stack) {
        super.saveToBucketTag(stack);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA,stack,tag->tag.putBoolean("Male",male()));
    }
    @Override public void loadFromBucketTag(CompoundTag tag) {
        super.loadFromBucketTag(tag);
        setMale(tag.getBooleanOr("Male",false));
    }
    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Male",male());
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setMale(input.getBooleanOr("Male",false));
    }

    // ---------------------------------------------------------------- the voices (2.0.6): silent but for vanilla's flop and splash

    @Override protected SoundEvent getFlopSound() {return WildlifeSounds.PUPFISH_FLOP;}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.PUPFISH_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.PUPFISH_DEATH;}
}
