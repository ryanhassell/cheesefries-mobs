package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BaskGoal;
import org.realisticworldgen.fabric.mob.MobSpawns;

import java.util.EnumSet;
import java.util.Locale;
import java.util.function.Predicate;

public final class LavaLizard extends Lizard {
    /** Four push-ups of 16 ticks. */
    public static final int PUSH_UPS=4,PUSH_TICKS=16,DISPLAY_TICKS=PUSH_UPS*PUSH_TICKS;
    /** Cover search every 40 to 79 ticks at night (a cheap gate before any block is read), and a cell is taken if another lava lizard is this close. */
    public static final int SHELTER_EVERY=40,SHELTER_SPREAD=40;
    public static final double TAKEN_WITHIN=1.2;

    public enum Look {
        BASALT("a"),ASH("b"),OBSIDIAN("c");
        public final String letter;
        Look(String letter) {this.letter=letter;}
        public int id() {return ordinal();}
        public static Look byId(int id) {return id>=0&&id<values().length?values()[id]:BASALT;}
        public static Look byName(String name) {
            for(var v:values()) if(v.name().equalsIgnoreCase(name)) return v;
            return BASALT;
        }
        /** The skin of this look and sex under {@code textures/}. */
        public String skinPath(boolean male) {return "entity/lava_lizard/lava_lizard_"+letter+(male?"_male":"_female")+".png";}
    }
    private static final EntityDataAccessor<Byte> LOOK=SynchedEntityData.defineId(LavaLizard.class,EntityDataSerializers.BYTE);

    public LavaLizard(EntityType<? extends LavaLizard> type,Level level) {
        super(type,level);
        // Lava is still lava: blocked. Magma, which damages ordinary mobs, is nothing to it.
        setPathfindingMalus(PathType.LAVA,-1F);
        setPathfindingMalus(PathType.DAMAGING,0F);
        setPathfindingMalus(PathType.DAMAGING_IN_NEIGHBOR,0F);
    }
    public static AttributeSupplier.Builder createAttributes() {return Lizard.createAttributes();}

    // ---------------------------------------------------------------- the colour variant

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LOOK,(byte)Look.BASALT.id());
    }
    public int lookId() {return entityData.get(LOOK);}
    public Look look() {return Look.byId(lookId());}
    public void setLook(Look look) {entityData.set(LOOK,(byte)look.id());}
    /** The spawn pick: every look equally likely, from the given random. Pure. */
    public static Look pickLook(RandomSource random) {return Look.values()[random.nextInt(Look.values().length)];}
    /** Every spawn (stock, egg, command) rolls its colour from the spawn random; the sex stays the UUID's bit. */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                  SpawnGroupData group) {
        var data=super.finalizeSpawn(level,difficulty,reason,group);
        setLook(pickLook(random));
        return data;
    }
    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putString("LavaLook",look().name().toLowerCase(Locale.ROOT));
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setLook(Look.byName(input.getStringOr("LavaLook","basalt")));
    }

    // ---------------------------------------------------------------- what the base class asks of it

    @Override protected Predicate<BlockState> baskingRock() {return LavaLizardSpawns::hotRock;}
    @Override protected boolean displaysWith(Lizard other) {return other instanceof LavaLizard;}
    @Override protected int displayLength() {return DISPLAY_TICKS;}
    /** The render phase 0..1 across the four push-ups (never 0 while it runs: 0 means "off" to the renderer). */
    @Override protected float displayPhase(int t) {
        if(t<0||t>=DISPLAY_TICKS) return 0F;
        return Math.clamp((t+1)/(float)DISPLAY_TICKS,.01F,1F);
    }
    /** Male or female: a bit of the UUID. */
    public boolean male() {return (getUUID().getLeastSignificantBits()&1L)==0L;}

    @Override protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(3,new ShelterGoal());
    }

    // Safety.Surface aims for air directly overhead. Give a surfacing lizard one lateral stroke
    // across the rim of a one-cell thermal spring, without changing its vertical motion or air.
    @Override public void tickOwn() {
        super.tickOwn();
        var feet=blockPosition();
        if(yo>=feet.getY()||yo<feet.getY()-1||getAirSupply()>=getMaxAirSupply()
                ||!(level() instanceof ServerLevel server)||!isAlive()||!isEffectiveAi()
                ||isPassenger()||isVehicle()||getLeashData()!=null||hurtTime>0||sprint()>0) return;
        var motion=getDeltaMovement();
        if(motion.y<=0||motion.horizontalDistanceSqr()>.01||!feet.below().equals(BlockPos.containing(xo,yo,zo))) return;
        var bank=LavaLizardSpawns.springBank(server,feet.below());
        if(bank!=null) setDeltaMovement(bankStroke(position(),motion,bank));
    }

    /** Aim at the bank centre even on an off-centre ascent. At most .19 blocks/tick
     *  from anywhere in the adjacent cell, coasting under normal air drag. */
    static Vec3 bankStroke(Vec3 from,Vec3 motion,BlockPos bank) {
        return new Vec3((bank.getX()+.5-from.x)*.12,motion.y,(bank.getZ()+.5-from.z)*.12);
    }

    // ---------------------------------------------------------------- heat

    /** The damage a lava lizard shrugs off: anything of fire (lava, burning, the hot floor of a magma block). */
    public static boolean heatproof(DamageSource source) {
        return source.is(DamageTypeTags.IS_FIRE)||source.is(DamageTypes.HOT_FLOOR)||source.is(DamageTypes.LAVA)||source.is(DamageTypes.IN_FIRE);
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        if(heatproof(source)) return false;
        return super.hurtServer(level,source,damage);
    }

    // ---------------------------------------------------------------- the night shelter

    /** The cover a lizard goes to: the candidates (cells {@link LizardMoves#isCover} accepts within reach) scored by distance PLUS a jitter
     *  of 0 to 3 blocks that is its own (a hash of {@code salt} and the cell), and never a cell {@code taken} already. Null when there is
     *  none. Pure. */
    public static BlockPos chooseCover(BaskGoal.Env env,Predicate<BlockState> rock,BlockPos from,long salt,Predicate<BlockPos> taken) {
        BlockPos best=null;double bestScore=Double.MAX_VALUE;
        var cursor=new BlockPos.MutableBlockPos();
        int reach=LizardMoves.COVER_REACH,up=LizardMoves.COVER_UP;
        for(int dx=-reach;dx<=reach;dx++) for(int dz=-reach;dz<=reach;dz++) for(int dy=-up;dy<=up;dy++) {
            cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
            double score=Math.sqrt(dx*dx+dz*dz+dy*dy*4.0)+3.0*jitter(salt,cursor);
            if(score>=bestScore) continue;
            if(!LizardMoves.isCover(env,rock,cursor)) continue;
            if(taken.test(cursor)) continue;
            bestScore=score;best=cursor.immutable();
        }
        return best;
    }
    /** 0..1, a fixed function of the lizard and the cell. */
    static double jitter(long salt,BlockPos pos) {
        long h=salt^(pos.asLong()*0x9E3779B97F4A7C15L);
        h^=h>>>33;h*=0xff51afd7ed558ccdL;h^=h>>>33;h*=0xc4ceb9fe1a85ec53L;h^=h>>>33;
        return (h>>>11)*(1.0/(1L<<53));
    }

    /** At night: goes to cover on hot rock (chosen with its own jitter, off any cell another lava lizard stands on) and stays. */
    private final class ShelterGoal extends Goal {
        private int nextLook,trip;
        ShelterGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        private boolean night() {return !LizardMoves.day(level().getDefaultClockTime());}
        @Override public boolean canUse() {
            if(isPassenger()||isInWater()||threat()!=null||tickCount<nextLook||!night()) return false;
            nextLook=tickCount+SHELTER_EVERY+random.nextInt(SHELTER_SPREAD);
            return true;
        }
        @Override public boolean canContinueToUse() {return night()&&threat()==null&&trip<120;}
        @Override public void start() {
            trip=0;
            long salt=getUUID().getMostSignificantBits()^getUUID().getLeastSignificantBits();
            var cover=chooseCover(new BaskGoal.LiveEnv(level()),LavaLizardSpawns::hotRock,blockPosition(),salt,this::taken);
            if(cover!=null&&!cover.equals(blockPosition())) getNavigation().moveTo(cover.getX()+.5,cover.getY(),cover.getZ()+.5,1.0);
        }
        /** Another lava lizard already at that cell. One small box query, only when a cover is being chosen. */
        private boolean taken(BlockPos cell) {
            var box=new AABB(cell).inflate(TAKEN_WITHIN-.5,1,TAKEN_WITHIN-.5);
            return !level().getEntitiesOfClass(LavaLizard.class,box,o->o!=LavaLizard.this&&o.isAlive()).isEmpty();
        }
        @Override public void tick() {
            trip++;
            if(getNavigation().isDone()) getNavigation().stop();
        }
        @Override public void stop() {getNavigation().stop();}
    }

    // ---------------------------------------------------------------- where it lives, and its voice

    /** The stock puts it on hot rock; a spawn egg and a command put it anywhere. */
    public static boolean checkLavaSpawnRules(EntityType<LavaLizard> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND||reason==EntitySpawnReason.BUCKET) return true;
        // VU-F4: inside a Volcanic Depths hall only its WARM floor (heat-proof, so a magma block is rock to bask on, but never the lake's HOT edge)
        var floor=level.getBlockState(pos.below());
        boolean warm=LavaLizardSpawns.hotRock(floor)
                ||reason==EntitySpawnReason.NATURAL&&level instanceof ServerLevel server&&LavaLizardSpawns.ventLedge(server,pos,floor);
        return warm&&MobSpawns.depthsAllows(level,pos,MobSpawns.DepthsAnimal.LAVA_LIZARD);
    }
    @Override protected SoundEvent stepVoice() {return org.realisticworldgen.fabric.AtmosphereContent.voice("lava_lizard","step");}
}
