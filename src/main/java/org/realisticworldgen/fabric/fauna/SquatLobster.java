package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Bucketable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.SpawnRates;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.SwimControl;
import org.realisticworldgen.planet.VolcanicCaves;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;

/** VU-F1. THE BLIND SQUAT LOBSTER (Munidopsis polymorpha, the jameito of Jameos del Agua): a colony animal of still, dark
 *  water, an albino a few centimetres long, that rests on the bed almost all of its life.
 *
 *  <h2>Four states</h2>
 *  <ul>
 *  <li><b>rest</b> -- it sits; the model breathes and works its claws a little. Nothing runs but a countdown.</li>
 *  <li><b>crawl</b> -- every 40 to 120 ticks, a crawl of one to three blocks to a spot of its own choosing
 *      ({@link SquatLobsterPool#pick}: its heading, kept a block clear of every other lobster's spot).</li>
 *  <li><b>freeze</b> -- a player or a mob moving within 3 blocks of the pool holds the WHOLE colony still, claws folded
 *      across the face, for two seconds. The pool asks the world once every 20 ticks for all its members
 *      ({@link SquatLobsterPool#check}); a lobster itself only compares two longs.</li>
 *  <li><b>scatter</b> -- an entity that ENTERS the water within 3 blocks flicks the lobsters near it away, a hop of one to
 *      two blocks off a snapped tail.</li>
 *  </ul>
 *
 *  Blind: it has no sight, no target and no goal that looks for anything. The only eyes in this class are the pool's.
 *  It never enters heat (path malus on lava and fire, nothing within 2 blocks of magma on a spawn or a crawl). Bucketable,
 *  no food; the cave olm eats it (see {@code CaveOlm}). */
public final class SquatLobster extends PathfinderMob implements Bucketable,SquatLobsterPool.Member {
    public static final float WIDTH=.35F,HEIGHT=.3F;
    public static final double MAX_HEALTH=2,MOVEMENT_SPEED=.09;
    /** The synced pose: sitting or crawling, the colony's freeze, or the flick. */
    public static final byte POSE_REST=0,POSE_FREEZE=1,POSE_SCATTER=2;
    /** A flick lasts this long (the model's scatter runs 0 to 1 over it). */
    public static final int SCATTER_TICKS=12;
    /** Ticks between two crawls, least and most (the goal counts calls, one per two ticks). */
    public static final int CRAWL_MIN=40,CRAWL_MAX=120;
    /** Blocks kept clear of magma and lava, on a spawn and on every crawl. */
    public static final int HEAT_REACH=2;
    public static final int DRY_MOST=600,DRY_HURT_EVERY=40;

    private static final EntityDataAccessor<Byte> POSE=SynchedEntityData.defineId(SquatLobster.class,EntityDataSerializers.BYTE);

    private static final EntityDataAccessor<Byte> VARIANT=SynchedEntityData.defineId(SquatLobster.class,EntityDataSerializers.BYTE);

    private SquatLobsterPool pool;
    private boolean fromBucket;
    private int scatterLeft,dry;
    /** Client only, the render contract: each eased, with its previous value. */
    public float freeze,freezeO,scatter,scatterO;

    @Override public boolean checkSpawnObstruction(net.minecraft.world.level.LevelReader level) {
        return org.realisticworldgen.fabric.mob.WaterSpawn.fits(this,level);
    }

    public SquatLobster(EntityType<? extends SquatLobster> type,Level level) {
        super(type,level);
        // It WALKS the bed under water, as the crayfish does; heat is a wall.
        setPathfindingMalus(PathType.WATER,0);
        setPathfindingMalus(PathType.WATER_BORDER,0);
        setPathfindingMalus(PathType.LAVA,-1);
        setPathfindingMalus(PathType.FIRE,-1);
        setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR,-1);
        setPathfindingMalus(PathType.DAMAGING,-1);
        getNavigation().setCanFloat(false);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED);
    }
    @Override public boolean canBreatheUnderwater() {return true;}
    @Override public boolean isPushedByFluid() {return false;}
    /** A spawn of the colony: four to ten (the biome entry's count) at most. */
    @Override public int getMaxSpawnClusterSize() {return 10;}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(POSE,POSE_REST);
        data.define(VARIANT,(byte)SquatLobsterVariant.IVORY.id());
    }
    /** The colour: chooses the skin and the bucket, nothing else. */
    public SquatLobsterVariant variant() {return SquatLobsterVariant.byId(entityData.get(VARIANT));}
    public void setVariant(SquatLobsterVariant variant) {entityData.set(VARIANT,(byte)variant.id());}
    /** Rolled once, uniformly, from the spawn random (a spawn egg, a command and the biome all pass here); a bucket carries
     *  its own and is left alone. There is no breeding. */
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData group) {
        if(reason!=EntitySpawnReason.BUCKET) setVariant(SquatLobsterVariant.pick(random));
        return super.finalizeSpawn(level,difficulty,reason,group);
    }
    public byte pose() {return entityData.get(POSE);}
    private void pose(byte pose) {if(pose!=pose()) entityData.set(POSE,pose);}

    @Override protected void registerGoals() {
        goalSelector.addGoal(2,new CrawlGoal(this));
    }

    // ---------------------------------------------------------------- the pool's side of the member contract

    @Override public double px() {return getX();}
    @Override public double py() {return getY();}
    @Override public double pz() {return getZ();}
    @Override public boolean alive() {return isAlive();}
    /** The flick: a hop of one to two blocks away from (x, z), off a snapped tail. */
    @Override public void scatterFrom(double x,double z) {
        if(level().isClientSide()||!isAlive()||scatterLeft>0) return;
        double dx=getX()-x,dz=getZ()-z,d=Math.hypot(dx,dz);
        // On top of it: any way at all, its own.
        if(d<1.0E-3) {double a=individual()*Math.PI*2;dx=Math.cos(a);dz=Math.sin(a);d=1;}
        double push=.2+random.nextDouble()*.2;
        getNavigation().stop();
        setDeltaMovement(dx/d*push,.3,dz/d*push);
        scatterLeft=SCATTER_TICKS;
        pose(POSE_SCATTER);
        if(pool!=null) pool.release(this);
        playSound(SquatLobsterContent.FLICK,.25F,1.4F+random.nextFloat()*.4F);
    }
    /** A number of its own, 0 to 1, from its UUID: its heading and its pace. */
    public double individual() {return (getUUID().getMostSignificantBits()>>>40)/(double)(1<<24);}

    // ---------------------------------------------------------------- the world as a pool sees it (ONE call per pool per check)

    /** What the pool's check finds: anything but a lobster or a fish MOVING within {@link SquatLobsterPool#NEAR} of any
     *  member freezes the colony; anything that has just ENTERED the water within reach of a member is where it scatters from. */
    static SquatLobsterPool.Stir sense(ServerLevel level,SquatLobsterPool pool,List<SquatLobsterPool.Member> members) {
        if(members.isEmpty()) return SquatLobsterPool.Stir.NONE;
        double x0=Double.MAX_VALUE,y0=Double.MAX_VALUE,z0=Double.MAX_VALUE,x1=-Double.MAX_VALUE,y1=-Double.MAX_VALUE,z1=-Double.MAX_VALUE;
        for(var m:members) {
            x0=Math.min(x0,m.px());x1=Math.max(x1,m.px());y0=Math.min(y0,m.py());y1=Math.max(y1,m.py());
            z0=Math.min(z0,m.pz());z1=Math.max(z1,m.pz());
        }
        double reach=Math.max(SquatLobsterPool.NEAR,SquatLobsterPool.SCATTER_REACH);
        var box=new AABB(x0-reach,y0-reach,z0-reach,x1+reach,y1+reach+1,z1+reach);
        var near=level.getEntitiesOfClass(LivingEntity.class,box,e->disturbs(e));
        boolean freeze=false;
        var entered=new ArrayList<double[]>();
        var nowWet=new HashSet<Integer>();
        for(var e:near) {
            double d2=Double.MAX_VALUE;
            for(var m:members) {
                double dx=m.px()-e.getX(),dy=m.py()-e.getY(),dz=m.pz()-e.getZ();
                d2=Math.min(d2,dx*dx+dy*dy*.25+dz*dz);
            }
            boolean wet=e.isInWater();
            if(wet) {
                nowWet.add(e.getId());
                if(!pool.wet().contains(e.getId())&&d2<=SquatLobsterPool.SCATTER_REACH*SquatLobsterPool.SCATTER_REACH)
                    entered.add(new double[]{e.getX(),e.getZ()});
            }
            if(d2<=SquatLobsterPool.NEAR*SquatLobsterPool.NEAR&&e.getKnownMovement().horizontalDistanceSqr()>1.0E-4) freeze=true;
        }
        pool.wet().clear();pool.wet().addAll(nowWet);
        return freeze||!entered.isEmpty()?new SquatLobsterPool.Stir(freeze,entered):SquatLobsterPool.Stir.NONE;
    }
    /** What a colony feels: not another lobster, not a fish (they swim past all day), not a spectator. */
    static boolean disturbs(LivingEntity e) {
        return !(e instanceof SquatLobster)&&!(e instanceof AbstractFish)&&e.isAlive()&&!e.isSpectator();
    }

    // ---------------------------------------------------------------- the walk along the bed

    /** The walk: the crayfish's, a crawl on the bed in water with the isopod's push and weight. A flick glides further. */
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        moveRelative((float)SwimControl.FLOOR_GRIP,input);
        move(MoverType.SELF,getDeltaMovement());
        var v=getDeltaMovement();
        double up=horizontalCollision?.12:v.y*.8-SwimControl.FLOOR_WEIGHT;
        double drag=scatterLeft>0?.80:SwimControl.FLOOR_DRAG;
        setDeltaMovement(v.x*drag,up,v.z*drag);
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!(level() instanceof ServerLevel server)) return;
        // THE GATE: one join, then two long compares a tick. The pool's one check is run by whichever member gets there first.
        if(pool==null) pool=SquatLobsterPool.join(server,this);
        long time=server.getGameTime();
        final var mine=pool;
        pool.check(time,members->sense(server,mine,members));
        if(scatterLeft>0) {
            if(--scatterLeft==0) pose(pool.frozen(time)?POSE_FREEZE:POSE_REST);
        } else if(pool.frozen(time)) {
            pose(POSE_FREEZE);
            if(!getNavigation().isDone()) getNavigation().stop();
            setDeltaMovement(getDeltaMovement().multiply(.2,1,.2));
        } else pose(POSE_REST);
        // Two minutes out of water and it dries (a bucket poured on a floor).
        if(isInWater()) dry=0;
        else if(++dry>DRY_MOST&&dry%DRY_HURT_EVERY==0) hurtServer(server,damageSources().dryOut(),1F);
    }
    /** The client eases the render contract so nothing the model draws snaps. */
    private void ease() {
        freezeO=freeze;scatterO=scatter;
        byte pose=pose();
        freeze+=Math.clamp((pose==POSE_FREEZE?1F:0F)-freeze,-.12F,.12F);
        scatter=pose==POSE_SCATTER?Math.min(1F,scatter+1F/SCATTER_TICKS):0F;
    }
    @Override public void onRemoval(Entity.RemovalReason reason) {
        if(pool!=null&&level() instanceof ServerLevel server) SquatLobsterPool.leave(server,pool,this);
        pool=null;
        super.onRemoval(reason);
    }

    /** Where it crawls to next, or null when the floor is too crowded or hot: a spot of its own ({@link SquatLobsterPool#pick})
     *  on a bed block of water, reserved so the next lobster picks elsewhere. */
    Vec3 chooseCrawl() {
        if(pool==null||!(level() instanceof ServerLevel server)) return null;
        var spot=SquatLobsterPool.pick(new java.util.Random(random.nextLong()),getX(),getZ(),individual(),pool.spots(this));
        if(spot==null) return null;
        var at=bed(server,Mth.floor(spot[0]),Mth.floor(spot[1]),blockPosition().getY());
        if(at==null||nearHeat(server,at)) return null;
        pool.reserve(this,spot[0],spot[1]);
        return new Vec3(spot[0],at.getY(),spot[1]);
    }
    /** The water block lying on a floor in column (x, z), from one above {@code fromY} to three below. */
    static BlockPos bed(LevelAccessor level,int x,int z,int fromY) {
        var pos=new BlockPos.MutableBlockPos();
        for(int y=fromY+1;y>=fromY-3;y--) {
            pos.set(x,y,z);
            if(!level.getFluidState(pos).is(FluidTags.WATER)) continue;
            var below=level.getBlockState(pos.below());
            if(!below.getFluidState().isEmpty()||below.isAir()||below.is(Blocks.MAGMA_BLOCK)) continue;
            return pos.immutable();
        }
        return null;
    }
    /** Magma or lava within {@link #HEAT_REACH}. */
    static boolean nearHeat(LevelAccessor level,BlockPos at) {
        var pos=new BlockPos.MutableBlockPos();
        return SquatLobsterPool.nearHeat((x,y,z)->hot(level.getBlockState(pos.set(x,y,z))),at.getX(),at.getY(),at.getZ(),HEAT_REACH);
    }
    public static boolean hot(BlockState state) {var fluid=state.getFluidState().getType();
        return state.is(Blocks.MAGMA_BLOCK)||fluid==Fluids.LAVA;}

    // ---------------------------------------------------------------- where it lives

    /** Still water at a bed, in a lava tube or a volcanic cave body, nothing hot within 2, room in the pool. An egg, a
     *  bucket or a command puts it in any water. A Volcanic Depths hall takes it in its WARM pools (VU-F4). */
    public static boolean checkSpawnRules(EntityType<SquatLobster> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.BUCKET||reason==EntitySpawnReason.COMMAND) return true;
        if(!spawnPool(level,pos)) return false;
        // VU-F4: a Volcanic Depths hall takes it in its WARM pools only (the model's zone, not the biome: a pool's water is not always
        // in the hall's biome quart); elsewhere the lava tubes' and the volcanic caves' still water, as before
        var planet=MobSpawns.planet(level);
        var depths=planet==null?null:MobSpawns.volcanicDepthsZone(planet,pos.getX(),pos.getY(),pos.getZ());
        if(depths!=null)return MobSpawns.DepthsAnimal.SQUAT_LOBSTER.allows(depths);
        if(inVolcanicCave(level,pos))return true;
        // A named sulfur resident can live outside a lava network. This is an additional
        // natural site only. The full source, bed, colony and heat tests already ran.
        return planet!=null&&reason==EntitySpawnReason.NATURAL&&!SpawnRates.custom()&&sulfurBed(level,pos);
    }

    static boolean sulfurBed(LevelAccessor level,BlockPos pos) {
        if(!level.getBiome(pos).is(Biomes.SULFUR_CAVES)||level.canSeeSky(pos)
                ||level.getBrightness(LightLayer.SKY,pos)!=0||level.getBrightness(LightLayer.BLOCK,pos)>7)return false;
        if(!level.getBlockState(pos).is(Blocks.WATER)||!level.getBlockState(pos.below()).is(Blocks.SULFUR))return false;
        // A blind colony needs room to crawl beside the resting place. stillWater
        // already rejects moving water at this position or its four neighbors.
        int neighbors=0;
        for(var side:Direction.Plane.HORIZONTAL)
            if(level.getBlockState(pos.relative(side)).is(Blocks.WATER)&&++neighbors>=2)return true;
        return false;
    }
    /** A vanilla cave replaces the volcanic geology only. Keep the same pool and colony requirements. */
    static boolean spawnPool(LevelAccessor level,BlockPos pos) {
        int x=pos.getX(),z=pos.getZ();
        if(!level.hasChunksAt(x-HEAT_REACH,z-HEAT_REACH,x+HEAT_REACH,z+HEAT_REACH)||!stillWater(level,pos)) return false;
        Object key=level instanceof ServerLevelAccessor s?s.getLevel():level;
        return SquatLobsterPool.crowd(key,x+.5,z+.5)<SquatLobsterPool.MAX_MEMBERS&&!nearHeat(level,pos);
    }
    /** A still source block with a floor under it and no moving water beside it. */
    static boolean stillWater(LevelAccessor level,BlockPos pos) {
        var fluid=level.getFluidState(pos);
        if(!fluid.is(FluidTags.WATER)||!fluid.isSource()) return false;
        var below=level.getBlockState(pos.below());
        if(!below.getFluidState().isEmpty()||below.isAir()) return false;
        for(var d:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var beside=level.getFluidState(pos.relative(d));
            if(beside.is(FluidTags.WATER)&&!beside.isSource()) return false;
        }
        return true;
    }
    /** The lava tubes biome, or a body of the volcanic caves (the model's own claim; the cheap chunk gate first). */
    static boolean inVolcanicCave(LevelAccessor level,BlockPos pos) {
        if(level.getBiome(pos).is(net.minecraft.resources.ResourceKey.create(Registries.BIOME,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"lava_tubes")))) return true;
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        int x=pos.getX(),y=pos.getY(),z=pos.getZ();
        if(!VolcanicCaves.mayTouch(planet,x&~15,z&~15)) return false;
        var caves=VolcanicCaves.of(planet);
        return caves.claims(VolcanicCaves.Type.INFLATION,x,y,z)||caves.claims(VolcanicCaves.Type.COLLAPSE_PIT,x,y,z)
                ||planet.lavaTubes().claims(x,y,z);
    }

    // ---------------------------------------------------------------- the crawl: one goal, one countdown

    /** Sits; every 40 to 120 ticks it crawls to a spot of its own. The countdown is in calls (the selector asks every
     *  other tick), so no modulo of the entity id decides who ever moves. */
    private static final class CrawlGoal extends Goal {
        private final SquatLobster mob;
        private int wait;
        private int ticks;
        CrawlGoal(SquatLobster mob) {
            this.mob=mob;
            setFlags(EnumSet.of(Flag.MOVE));
            wait=1+mob.getRandom().nextInt(CRAWL_MAX/2);
        }
        @Override public boolean canUse() {
            if(--wait>0) return false;
            wait=(CRAWL_MIN+mob.getRandom().nextInt(CRAWL_MAX-CRAWL_MIN+1))/2;
            if(mob.level().isClientSide()||!mob.isInWater()||mob.scatterLeft>0) return false;
            if(mob.pool==null||mob.pool.frozen(mob.level().getGameTime())) return false;
            var to=mob.chooseCrawl();
            if(to==null) return false;
            mob.crawlTo=to;
            return true;
        }
        @Override public boolean canContinueToUse() {
            return mob.crawlTo!=null&&!mob.getNavigation().isDone()&&mob.scatterLeft==0&&++ticks<100
                    &&mob.pool!=null&&!mob.pool.frozen(mob.level().getGameTime());
        }
        @Override public void start() {
            ticks=0;
            mob.getNavigation().moveTo(mob.crawlTo.x,mob.crawlTo.y,mob.crawlTo.z,1.0);
        }
        @Override public void stop() {
            mob.crawlTo=null;
            if(mob.pool!=null) mob.pool.release(mob);
            mob.getNavigation().stop();
        }
        @Override public boolean requiresUpdateEveryTick() {return false;}
    }
    private Vec3 crawlTo;

    // ---------------------------------------------------------------- the bucket

    @Override public boolean fromBucket() {return fromBucket;}
    @Override public void setFromBucket(boolean value) {fromBucket=value;}
    /** One that was bucketed is the player's and stays. */
    @Override public boolean requiresCustomPersistence() {return fromBucket||super.requiresCustomPersistence();}
    /** A water bucket picks it up. */
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        return Bucketable.bucketMobPickup(player,hand,this).orElse(super.mobInteract(player,hand));
    }
    @Override public void saveToBucketTag(ItemStack stack) {
        Bucketable.saveDefaultDataToBucketTag(this,stack);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA,stack,tag->{tag.putBoolean("SquatLobster",true);writeVariant(tag,variant());});
    }
    @Override public void loadFromBucketTag(CompoundTag tag) {
        Bucketable.loadDefaultDataFromBucketTag(this,tag);
        setVariant(readVariant(tag));
    }
    /** The bucket's one extra field, by NAME like the save. */
    static void writeVariant(CompoundTag tag,SquatLobsterVariant variant) {tag.putString("Variant",variant.name());}
    static SquatLobsterVariant readVariant(CompoundTag tag) {return SquatLobsterVariant.byName(tag.getStringOr("Variant",SquatLobsterVariant.IVORY.name()));}
    /** One bucket item per variant (each shows its own sprite); the entity data in the stack carries the variant too. */
    @Override public ItemStack getBucketItemStack() {return new ItemStack(SquatLobsterContent.bucket(variant()));}
    @Override public SoundEvent getPickupSound() {return SoundEvents.BUCKET_FILL_FISH;}

    // ---------------------------------------------------------------- voices: three quiet ones, vanilla's files

    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return SquatLobsterContent.HURT;}
    @Override protected SoundEvent getDeathSound() {return SquatLobsterContent.DEATH;}
    @Override protected float getSoundVolume() {return .3F;}
    @Override public float getVoicePitch() {return super.getVoicePitch()*1.7F;}
    @Override protected void playStepSound(BlockPos pos,BlockState state) {}

    // ---------------------------------------------------------------- saving

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("FromBucket",fromBucket);
        output.putString("Variant",variant().name());
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        fromBucket=input.getBooleanOr("FromBucket",false);
        setVariant(SquatLobsterVariant.byName(input.getStringOr("Variant",SquatLobsterVariant.IVORY.name())));
    }
}
