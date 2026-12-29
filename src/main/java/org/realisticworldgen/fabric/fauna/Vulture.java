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
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Meat;

/** Lammergeier. An ossuary is a real, open flight path over a flat stone. */
public final class Vulture extends ForestBird implements ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;

    @Override public boolean claimFreshCoat() {
        boolean fresh = freshCoat;
        freshCoat = false;
        return fresh;
    }

    private static final EntityDataAccessor<Integer> STAGE=SynchedEntityData.defineId(Vulture.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> RUST=SynchedEntityData.defineId(Vulture.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> BATHING=SynchedEntityData.defineId(Vulture.class,EntityDataSerializers.BOOLEAN);
    public static final int REST=0,LIFT=1,SOAR=2,OPEN=3,RETURN=4,PECK=5;
    public float lift,liftO,release,releaseO,bath,bathO,peck,peckO;
    private BlockPos slab,bathSite;
    private boolean landed;
    private int sampleAt;
    public Vulture(EntityType<? extends Vulture> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return birdAttributes(18,.238);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STAGE,REST);
        data.define(RUST,false);
        data.define(BATHING,false);
    }
    @Override protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(3,new VultureBath(this));
    }
    boolean bathing() {return entityData.get(BATHING);}
    void bathing(boolean active) {entityData.set(BATHING,active);}
    @Override Goal displayGoal() {return new Ossuary();}
    @Override SoundEvent alarm() {return BigFaunaCall.BEARDED_VULTURE_RASP.event();}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.BEARDED_VULTURE_WHISTLE.event();}
    @Override protected float getSoundVolume() {return .16F;}
    public boolean stained() {return entityData.get(RUST);}
    public int action() {return entityData.get(STAGE);}
    public BlockPos stone() {return slab;}
    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        if(slab!=null)out.putLong("Ossuary",slab.asLong());
    }
    @Override protected void readAdditionalSaveData(ValueInput in) {
        // A resident from before the collar was added can have no saved field slot.
        freshCoat = false;
        super.readAdditionalSaveData(in);
        long pos=in.getLongOr("Ossuary",Long.MIN_VALUE);
        slab=pos==Long.MIN_VALUE?null:BlockPos.of(pos);
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            liftO=lift;
            releaseO=release;
            lift=Mth.approach(lift,action()!=REST&&action()!=PECK?1:0,.16F);
            peckO=peck;
            peck=Mth.approach(peck,action()==PECK&&lift==0&&onGround()&&!isInWater()&&!isNoAi()?1:0,.12F);
            release=Mth.approach(release,action()==OPEN?1:0,.21F);
            bathO=bath;
            bath=Mth.approach(bath,bathing()?1:0,.125F);
        } else updateStain();
    }
    void updateStain() {
        if(onGround()&&(!landed||tickCount>=sampleAt)) {
            bathSite=bath()?blockPosition():null;
            entityData.set(RUST,bathSite!=null);
            sampleAt=tickCount+60;
        }
        if(bathSite!=null&&bathSite.distSqr(blockPosition())>3600) {
            entityData.set(RUST,false);
            bathSite=null;
        }
        landed=onGround();
    }
    // A patch of wet exposed iron is sufficient. Red volcanic stone alone is never an iron clue.
    private boolean bath() {
        for(var p:BlockPos.withinManhattan(blockPosition(),3)) {
            if(!level().hasChunkAt(p))continue;
            var rock=level().getBlockState(p);
            if(!VultureBath.iron(rock))continue;
            for(Direction d:Direction.values()) {
                var q=p.relative(d);
                if(!level().hasChunkAt(q))continue;
                var wet=level().getBlockState(q);
                if((wet.is(Blocks.WATER)||wet.getFluidState().is(FluidTags.WATER))&&level().getBlockState(q.above()).isAir())return true;
            }
        }
        return false;
    }
    private boolean stoneSurface(BlockPos p) {
        var rock=level().getBlockState(p);
        if(!rock.is(BlockTags.BASE_STONE_OVERWORLD)&&!rock.is(Blocks.GRANITE)&&!rock.is(Blocks.ANDESITE)
                &&!rock.is(Blocks.DIORITE)&&!rock.is(Blocks.SMOOTH_STONE))return false;
        return Scree.step(level(),p.above());
    }
    private boolean runway(BlockPos p) {
        if(!level().hasChunkAt(p)||p.distSqr(blockPosition())>400||!stoneSurface(p))return false;
        for(int i=3;i<=15;i++)if(!Scree.clear(level(),p.above(i)))return false;
        return true;
    }
    private boolean available(ItemEntity item) {
        return Meat.mayScavenge(item)&&item.level()==level()&&item.onGround()&&item.getItem().is(Items.BONE);
    }
    private static boolean singleBone(ItemStack stack) {
        return stack.is(Items.BONE)&&stack.getCount()==1&&!stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
    }
    static boolean withinBeak(Vec3 feet,Vec3 meal,BlockPos stone) {
        double top=stone.getY()+1;
        return feet.y>=top&&feet.y<top+.06&&meal.y>=top&&meal.y<top+.06&&feet.distanceToSqr(meal)<=.30*.30
                &&Mth.floor(feet.x)==stone.getX()&&Mth.floor(feet.z)==stone.getZ()
                &&Mth.floor(meal.x)==stone.getX()&&Mth.floor(meal.z)==stone.getZ();
    }

    private final class Ossuary extends Goal {
        private int ready,time,opened;
        private ItemEntity bone,dropped,meal;
        private ItemStack fragments;
        private BlockPos stone;
        private ItemStack carried=ItemStack.EMPTY;
        private boolean done;
        Ossuary() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canUse() {
            if(tickCount<ready||!onGround()||isInWater()||isLeashed()||isPassenger())return false;
            ready=tickCount+52;
            if(getMainHandItem().isEmpty()) {
                bone=level().getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(11,5,11),Vulture.this::available)
                        .stream().min(Comparator.comparingDouble(b->distanceToSqr(b))).orElse(null);
                if(bone==null)return false;
            } else if(!singleBone(getMainHandItem()))return false;
            if(slab!=null&&runway(slab))return true;
            for(var p:BlockPos.withinManhattan(blockPosition().below(),8)) {
                if(Math.abs(p.getY()-getBlockY())>4||!runway(p))continue;
                slab=p.immutable();
                return true;
            }
            return false;
        }
        @Override public void start() {
            navigation.stop();
            done=false;
            stone=slab;
            carried=getMainHandItem();
            dropped=meal=null;
            fragments=null;
            time=0;
        }
        // Peck only at our own fresh break. The three bone meal stay available to players.
        private boolean canPeck() {
            return meal!=null&&meal.isAlive()&&meal.level()==level()&&meal.onGround()&&meal.getItem()==fragments
                    &&fragments.getCount()==3&&fragments.is(Items.BONE_MEAL)&&onGround()&&!isOnFire()
                    &&hurtTime==0&&!isVehicle()&&!flyingAway()&&!isNoAi()&&getMainHandItem().isEmpty()
                    &&withinBeak(position(),meal.position(),stone)&&Meat.mayScavenge(meal);
        }
        @Override public boolean canContinueToUse() {
            // The saved stone can start 20 blocks away, with a detour to a bone in the 11 x 5 x 11 search.
            if(done||time>=268||!isAlive()||isPassenger()||isLeashed()||isInWater()
                    ||stone==null||!stone.equals(slab)||stone.distSqr(blockPosition())>40*40||!level().hasChunkAt(stone))return false;
            if(action()==PECK)return time<40&&canPeck();
            if(action()==OPEN||action()==RETURN)return true;
            if(carried.isEmpty())return action()==REST&&getMainHandItem().isEmpty();
            return carried==getMainHandItem()&&singleBone(carried);
        }
        @Override public void stop() {
            navigation.stop();
            ready=tickCount+175;
            entityData.set(STAGE,REST);
            stone=null;
            carried=ItemStack.EMPTY;
            bone=dropped=meal=null;
            fragments=null;
        }
        @Override public void tick() {
            // Entity data and equipment may change between selector passes, including during the climb.
            if(!canContinueToUse()||action()==PECK&&time%4==0&&!stoneSurface(stone)) {
                done=true;
                if(action()==PECK)entityData.set(STAGE,REST);
                return;
            }
            time++;
            if(action()==PECK)return;
            if(action()==REST) {
                if(getMainHandItem().isEmpty()) {
                    if(!available(bone)||!getBoundingBox().inflate(11,5,11).intersects(bone.getBoundingBox())
                            ||!level().hasChunkAt(bone.blockPosition())) {done=true;return;}
                    if(distanceToSqr(bone)>1.39) {
                        if(time%14==1||navigation.isDone())navigation.moveTo(bone,1.13);
                        return;
                    }
                    var source=bone.getItem();
                    setItemSlot(EquipmentSlot.MAINHAND,source.copyWithCount(1));
                    carried=getMainHandItem();
                    setDropChance(EquipmentSlot.MAINHAND,1);
                    if(source.getCount()==1)bone.discard();
                    else bone.setItem(source.copyWithCount(source.getCount()-1));
                }
                if(!level().noCollision(Vulture.this,getBoundingBox().expandTowards(0,2,0))) {done=true;return;}
                navigation.stop();
                entityData.set(STAGE,LIFT);
                time=0;
            }
            var target=Vec3.atBottomCenterOf(stone.above());
            var to=target.subtract(position()).multiply(1,0,1);
            double height=getY()-target.y;
            if(action()==LIFT&&height>=10)entityData.set(STAGE,SOAR);
            if(action()==SOAR&&to.lengthSqr()<.024&&height>9) {
                if(!runway(stone)||!(level() instanceof ServerLevel server)) {done=true;return;}
                dropped=spawnAtLocation(server,carried.copy());
                if(dropped==null) {done=true;return;}
                setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
                carried=ItemStack.EMPTY;
                dropped.setDeltaMovement(Vec3.ZERO);
                dropped.setPickUpDelay(10);
                opened=time;
                entityData.set(STAGE,OPEN);
            }
            if(action()==OPEN&&time-opened>=10)entityData.set(STAGE,RETURN);
            if(dropped!=null&&dropped.isAlive()&&dropped.onGround()) {
                if(available(dropped)&&dropped.blockPosition().below().equals(stone)
                        &&runway(stone)&&singleBone(dropped.getItem())) {
                    dropped.setItem(new ItemStack(Items.BONE_MEAL,3));
                    meal=dropped;
                    fragments=meal.getItem();
                    dropped.playSound(BigFaunaCall.BEARDED_VULTURE_CRACK.event(),.27F,1);
                    heal(3);
                }
                dropped=null;
            }
            if(action()==RETURN&&onGround()) {
                if(!canPeck()||!stoneSurface(stone)) {done=true;return;}
                if(distanceToSqr(meal)>.0025)face(meal.position().subtract(position()).multiply(1,0,1));
                entityData.set(STAGE,PECK);
                time=0;
                return;
            }
            if(verticalCollision&&time>6&&action()==LIFT) {done=true;return;}
            Vec3 move=to.normalize().scale(Math.min(to.length(),action()==LIFT?.135:.32));
            if(action()==RETURN&&height>3)move=new Vec3(Math.cos(time*.14)*.24,0,Math.sin(time*.14)*.24);
            if(move.lengthSqr()>.001)face(move);
            double speed=action()==LIFT?.364:action()==RETURN?-.215:Math.clamp((10.5-height)*.16,-.12,.12);
            setDeltaMovement(move.x,speed,move.z);
        }
    }
}
