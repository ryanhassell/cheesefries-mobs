package org.realisticworldgen.fabric.fauna;

import java.lang.ref.WeakReference;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.ClawMarksBlock;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.fabric.mob.*;
import org.realisticworldgen.planet.PlanetModel;

/** A lone tiger closes unseen. Watching it through leaves counts too. */
public final class Tiger extends Animal implements MobBehaviour.Busy,MobBehaviour.Keeps {
    public enum Motion {
        IDLE(166),WALK(26),STALK(40),FREEZE(80),CROUCH_TELL(20),POUNCE(12,true),GALLOP(12),
        SWIM(30),EAT(40),MARK_TREE(40),REST(90),SLEEP(120),SWIPE(12,true);
        public final String key;
        public final int period;
        public final boolean once;
        Motion(int period) {this(period,false);}
        Motion(int period,boolean once) {
            this.key=name().toLowerCase(java.util.Locale.ROOT);
            this.period=period;
            this.once=once;
        }
    }
    private static final EntityDataAccessor<Integer> ACT=SynchedEntityData.defineId(Tiger.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> COLD=SynchedEntityData.defineId(Tiger.class,EntityDataSerializers.BOOLEAN);
    // A restored tiger can legitimately lack a saved coat. Never redraw it on insertion.
    private boolean freshCoat=true;
    boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }
    private int since;
    private long fullUntil,leaveUntil;
    private Player attacker;
    private BlockPos tree;
    private MobBehaviour.Doing work=MobBehaviour.Doing.IDLE;
    private static final WeakHashMap<Player,WeakReference<Tiger>> CLAIMS=new WeakHashMap<>();
    private LivingEntity quarry;
    public Tiger(EntityType<? extends Tiger> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return createAnimalAttributes().add(Attributes.MAX_HEALTH,36).add(Attributes.MOVEMENT_SPEED,.31)
                .add(Attributes.ATTACK_DAMAGE,6).add(Attributes.ATTACK_KNOCKBACK,.6)
                .add(Attributes.STEP_HEIGHT,1).add(Attributes.FOLLOW_RANGE,32);
    }
    public static boolean habitat(PlanetModel p,int x,int z) {
        return MobSpawns.jungleColumn(p,x,z)||LynxContent.lynxWoodColumn(p,x,z);
    }
    static boolean ground(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        return planet!=null&&habitat(planet,pos.getX(),pos.getZ())&&ForestBird.ground(level,pos);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(ACT,0);
        data.define(COLD,false);
    }
    public boolean taiga() {return entityData.get(COLD);}
    public int started() {return since;}
    public Motion motion() {return Motion.values()[entityData.get(ACT)];}
    private void show(Motion action) {entityData.set(ACT,action.ordinal());}
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if(key==ACT)since=tickCount;
    }
    @Override public float getAgeScale() {return isBaby()?.4F:1;}
    @Override public boolean isFood(ItemStack stack) {return false;}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=TigerContent.TYPE.create(level,EntitySpawnReason.BREEDING);
        if(child!=null) {
            LandStock.inherit(this,other,child);
            child.entityData.set(COLD,taiga());
        }
        return child;
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor world,DifficultyInstance difficulty,
            EntitySpawnReason reason,SpawnGroupData data) {
        var out=super.finalizeSpawn(world,difficulty,reason,data);
        var p=MobSpawns.planet(world);
        entityData.set(COLD,p!=null?LynxContent.lynxWoodColumn(p,getBlockX(),getBlockZ())
                :world.getBiome(blockPosition()).is(net.minecraft.tags.BiomeTags.IS_TAIGA));
        if(reason==EntitySpawnReason.NATURAL&&out instanceof AgeableMobGroupData group)setBaby(group.getGroupSize()>1);
        return out;
    }
    @Override public void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putLong("FedUntil",fullUntil);
        out.putLong("LeaveUntil",leaveUntil);
        out.putBoolean("Taiga",taiga());
        if(tree!=null)out.putLong("ScratchingTree",tree.asLong());
    }
    @Override public void readAdditionalSaveData(ValueInput in) {
        freshCoat=false;
        super.readAdditionalSaveData(in);
        fullUntil=in.getLongOr("FedUntil",0);
        leaveUntil=in.getLongOr("LeaveUntil",0);
        entityData.set(COLD,in.getBooleanOr("Taiga",false));
        long pos=in.getLongOr("ScratchingTree",Long.MIN_VALUE);
        tree=pos==Long.MIN_VALUE?null:BlockPos.of(pos);
    }
    @Override public BlockPos kept() {return tree;}
    @Override public void keep(BlockPos pos) {tree=pos;}
    @Override public void setDoing(MobBehaviour.Doing doing) {
        work=doing;
        if(doing==MobBehaviour.Doing.IDLE)show(Motion.IDLE);
    }
    @Override public MobBehaviour.Doing doing() {return work;}
    @Override public void setDoingPhase(float phase) {
        if(work==MobBehaviour.Doing.MARK)show(Motion.MARK_TREE);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new Hunt());
        goalSelector.addGoal(2,new FollowParentGoal(this,1.15));
        goalSelector.addGoal(3,new MarkTreeGoal(this,this,this,.85,()->!isBaby()&&!isLeashed(),
                (trunk,side)->ClawMarksBlock.deepen(level().getBlockState(trunk.relative(side)),
                        WorldgenContent.CLAW_MARKS.defaultBlockState(),side))
                .onRake(i->playSound(BigFaunaCall.TIGER_CLAW.event(),.15F,1)));
        goalSelector.addGoal(4,new DayBed());
        goalSelector.addGoal(5,new WaterAvoidingRandomStrollGoal(this,.77,130));
        goalSelector.addGoal(6,new RandomLookAroundGoal(this));
    }
    @Override protected float getSoundVolume() {return isBaby()?.12F:.2F;}
    @Override public int getAmbientSoundInterval() {return 764;}
    @Override protected SoundEvent getAmbientSound() {
        if(motion()!=Motion.IDLE)return null;
        if(isBaby())return BigFaunaCall.TIGER_CUB_MEW.event();
        return huntingTime()&&random.nextInt(4)==0?BigFaunaCall.TIGER_ROAR.event():null;
    }
    private boolean huntingTime() {
        if(level().isClientSide())return false;
        long t=Math.floorMod(level().getDefaultClockTime(),24000);
        return t>=11500&&t<23000;
    }
    private final class DayBed extends Goal {
        private TigerDayBed bed;
        private int retry,verify;
        DayBed() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean calm() {
            return isAlive()&&!isNoAi()&&onGround()&&!isInWater()&&!isInLava()&&!isOnFire()&&hurtTime==0
                    &&!isLeashed()&&!isPassenger()&&!isVehicle()&&!huntingTime()
                    &&level().getNearestPlayer(Tiger.this,5)==null;
        }
        private boolean clear(BlockPos p) {
            if(!level().isLoaded(p))return false;
            var below=p.below();
            var floor=level().getBlockState(below);
            var feet=level().getBlockState(p);
            // Grass blocks are separate from the dirt tag on 26.4.1.
            return (floor.is(BlockTags.DIRT)||floor.is(Blocks.GRASS_BLOCK)||floor.is(Blocks.SNOW_BLOCK)||floor.is(Blocks.STONE)
                    ||floor.is(Blocks.SAND)||floor.is(Blocks.GRAVEL))
                    &&floor.isFaceSturdy(level(),below,Direction.UP)&&floor.getFluidState().isEmpty()
                    &&(feet.isAir()||feet.is(Blocks.SHORT_GRASS)||feet.is(Blocks.FERN))
                    &&level().isEmptyBlock(p.above());
        }
        private boolean shade(BlockPos p) {
            for(int y=2;y<=7;y++) {
                var roof=level().getBlockState(p.above(y));
                if(roof.isAir())continue;
                if(!roof.is(BlockTags.LEAVES)||!roof.getFluidState().isEmpty())return false;
                // The folded body and tail extend beyond the tiger's single standing cell.
                for(var near:BlockPos.betweenClosed(p.offset(-1,0,-1),p.offset(1,0,1)))
                    if(!clear(near))return false;
                return true;
            }
            return false;
        }
        @Override public boolean canUse() {
            if(tickCount<retry||random.nextInt(160)!=0||!calm())return false;
            retry=tickCount+80;
            bed=TigerDayBed.choose(blockPosition(),isBaby(),this::clear,this::shade,
                    Spots.Claims.of(level()),getUUID(),random,level().getGameTime(),tickCount);
            return bed!=null;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            navigation.stop();
            verify=tickCount;
        }
        @Override public boolean canContinueToUse() {return bed!=null&&calm();}
        @Override public void tick() {
            if(bed==null)return;
            boolean here=blockPosition().equals(bed.cell);
            boolean safe=calm();
            if(safe&&(!here||tickCount>=verify)) {
                safe=bed.clearFrom(blockPosition(),this::clear,this::shade)
                        &&Spots.Claims.of(level()).refresh(bed.cell,LooseSpots.BED,getUUID(),level().getGameTime());
                verify=tickCount+(here?10:1);
            }
            switch(bed.advance(tickCount,safe,here)) {
                case APPROACH -> {
                    // A straight, rechecked strip only. Never path around an obstruction or over a drop.
                    double x=bed.cell.getX()+.5,z=bed.cell.getZ()+.5;
                    float yaw=(float)(Mth.atan2(getX()-x,z-getZ())*Mth.RAD_TO_DEG);
                    setYRot(Mth.approachDegrees(getYRot(),yaw,25));
                    if(Math.abs(Mth.wrapDegrees(yaw-getYRot()))<10)
                        getMoveControl().setWantedPosition(x,bed.cell.getY(),z,.63);
                }
                case REST -> show(Motion.REST);
                case SLEEP -> show(Motion.SLEEP);
                case END -> stop();
            }
        }
        @Override public void stop() {
            if(bed==null)return;
            Spots.Claims.of(level()).release(bed.cell,LooseSpots.BED,getUUID());
            bed=null;
            retry=tickCount+100;
            navigation.stop();
            show(Motion.IDLE);
        }
    }

    static boolean watched(double dot,double lengthSquared) {
        return dot>=0&&4*dot*dot>=lengthSquared;
    }
    private boolean looking(Player player) {
        var offset=getEyePosition().subtract(player.getEyePosition());
        return watched(player.getLookAngle().dot(offset),offset.lengthSqr());
    }
    private boolean eligible(Player player) {
        return player.isAlive()&&player.level()==level()&&!player.isCreative()&&!player.isSpectator()
                &&!isAlliedTo(player)&&!player.isPassenger()&&!player.isSleeping()&&!player.isInWater()
                &&level().getDifficulty()!=Difficulty.PEACEFUL;
    }
    private boolean alone(Player player) {
        if(!eligible(player)||!level().canSeeSky(player.blockPosition()))return false;
        for(var other:level().players()) {
            if(other!=player&&other.isAlive()&&!other.isSpectator()&&other.distanceToSqr(player)<256)return false;
        }
        return true;
    }
    private boolean free(Player player) {
        var ref=CLAIMS.get(player);
        var owner=ref==null?null:ref.get();
        return owner==null||owner==this||!owner.isAlive()||owner.quarry!=player||owner.level()!=level();
    }
    private boolean wild(LivingEntity entity) {
        if(!entity.isAlive()||entity.level()!=level()||entity.isUnderWater()||!WildPrey.ok(entity)
                ||entity instanceof Mob mob&&mob.isPersistenceRequired())return false;
        var id=FoodWeb.id(entity);
        return id.equals(FoodWeb.RED_DEER)||id.equals(FoodWeb.WILD_BOAR)||id.equals(FoodWeb.TAPIR)
                ||id.equals(FoodWeb.MOOSE)&&entity.isBaby();
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        boolean hit=super.hurtServer(level,source,amount);
        if(hit&&!isBaby()&&source.getEntity() instanceof Player p&&eligible(p)&&free(p)
                &&distanceToSqr(p)<=64&&motion()!=Motion.GALLOP)attacker=p;
        return hit;
    }
    private final class Hunt extends Goal {
        int next,watchedTicks,age,step;
        boolean defence,done,struck;
        Hunt() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        private boolean ready() {
            return !isBaby()&&!isLeashed()&&!isPassenger()&&!isVehicle()&&!isInWater()
                    &&level().getDifficulty()!=Difficulty.PEACEFUL;
        }
        @Override public boolean canUse() {
            if(!ready())return false;
            if(attacker!=null) {
                if(eligible(attacker)&&free(attacker)&&distanceToSqr(attacker)<81) {
                    quarry=attacker;
                    attacker=null;
                    defence=true;
                    return true;
                }
                attacker=null;
            }
            if(tickCount<next||!huntingTime()||level().getGameTime()<fullUntil)return false;
            next=tickCount+40;
            defence=false;
            if(level().getGameTime()>=leaveUntil) {
                for(var p:level().players())if(distanceToSqr(p)<576&&alone(p)&&free(p)) {
                    quarry=p;
                    return true;
                }
            }
            // Tapirs are amphibious pathfinders. The wild-prey filter selects the eligible species.
            quarry=level().getEntitiesOfClass(Mob.class,getBoundingBox().inflate(20,5,20),Tiger.this::wild)
                    .stream().min(Comparator.comparingDouble(Tiger.this::distanceToSqr)).orElse(null);
            return quarry!=null;
        }
        @Override public void start() {
            done=false;
            age=step=watchedTicks=0;
            navigation.stop();
            if(quarry instanceof Player p) {
                CLAIMS.put(p,new WeakReference<>(Tiger.this));
                if(!defence)playSound(BigFaunaCall.TIGER_CHUFF.event(),.28F,.98F);
            }
            show(Motion.STALK);
            if(defence)tell();
        }
        @Override public boolean canContinueToUse() {
            if(done||!ready()||age>640||quarry==null)return false;
            if(motion()==Motion.EAT||motion()==Motion.GALLOP)return true;
            if(distanceToSqr(quarry)>1024)return false;
            if(quarry instanceof Player p)return defence?eligible(p):huntingTime()&&alone(p);
            return wild(quarry);
        }
        private void tell() {
            navigation.stop();
            step=0;
            show(Motion.CROUCH_TELL);
            playSound(BigFaunaCall.TIGER_GROWL.event(),.26F,.95F);
        }
        private void flee() {
            navigation.stop();
            step=0;
            show(Motion.GALLOP);
            if(quarry instanceof Player)leaveUntil=level().getGameTime()+24000;
            var to=position().add(position().subtract(quarry.position()).horizontal().normalize().scale(24));
            navigation.moveTo(to.x,getY(),to.z,1.35);
        }

        private void hit() {
            if(distanceToSqr(quarry)>5.76||!hasLineOfSight(quarry))return;
            if(quarry instanceof Player p&&(!eligible(p)||!defence&&!alone(p)))return;
            var damage=getAttribute(Attributes.ATTACK_DAMAGE);
            double value=damage.getBaseValue();
            try {
                if(defence)damage.setBaseValue(5);
                if(doHurtTarget((ServerLevel)level(),quarry)&&!quarry.isAlive()&&!(quarry instanceof Player)) {
                    fullUntil=level().getGameTime()+48000;
                    show(Motion.EAT);
                    step=0;
                }
            } finally {
                if(defence)damage.setBaseValue(value);
            }
        }
        @Override public void tick() {
            if(!canContinueToUse())return;
            age++;
            step++;
            if(motion()==Motion.GALLOP) {done=step>125||step>10&&navigation.isDone();return;}
            if(motion()==Motion.EAT) {done=step>120;return;}
            if(attacker!=null) {
                if(attacker!=quarry) {done=true;return;}
                attacker=null;
                if(!defence) {defence=true;tell();}
            }
            if(getHealth()<getMaxHealth()/3) {flee();return;}
            getLookControl().setLookAt(quarry,35,28);
            if(motion()==Motion.POUNCE||motion()==Motion.SWIPE) {
                // A pounce can start anywhere inside five blocks. Only strike on contact.
                if(!struck&&step>=(defence?5:2)&&distanceToSqr(quarry)<=5.76&&hasLineOfSight(quarry)) {
                    struck=true;
                    hit();
                }
                if(step>=12)flee();
                return;
            }
            if(!defence&&quarry instanceof Player p&&looking(p)) {
                navigation.stop();
                show(Motion.FREEZE);
                if(distanceToSqr(p)<=256&&++watchedTicks>=60)flee();
                return;
            }
            if(motion()==Motion.CROUCH_TELL) {
                if(step<20)return;
                step=0;
                struck=false;
                if(defence)show(Motion.SWIPE);
                else {
                    show(Motion.POUNCE);
                    var away=quarry.position().subtract(position()).horizontal();
                    setDeltaMovement(away.normalize().scale(Math.min(.77,away.length()*.19)).add(0,.29,0));
                }
                return;
            }
            if(distanceToSqr(quarry)<=25)tell();
            else {
                show(Motion.STALK);
                if(age%10==1||navigation.isDone())navigation.moveTo(quarry,.84);
            }
        }
        @Override public void stop() {
            if(quarry instanceof Player p&&free(p))CLAIMS.remove(p);
            quarry=null;
            show(Motion.IDLE);
            navigation.stop();
            next=tickCount+180;
        }
    }
}
