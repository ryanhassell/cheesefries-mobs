package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.Pangolin;
import org.realisticworldgen.fabric.TermiteScarBlock;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.fabric.mob.DigBurrowGoal;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.NaturalSite;
import org.realisticworldgen.fabric.mob.OpenMoundGoal;
import org.realisticworldgen.fabric.mob.SiteLedger;
import org.realisticworldgen.fabric.mob.TortoiseBurrow;
import org.realisticworldgen.fabric.mob.UseBurrowGoal;

/** A night feeder. A roofed three-cell tunnel can shelter lizards even after its digger moves on. */
public final class Aardvark extends PathfinderMob implements MobBehaviour.Busy,MobBehaviour.Keeps,ShinyCharm.FreshFieldHost {
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Aardvark.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> PHASE=SynchedEntityData.defineId(Aardvark.class,EntityDataSerializers.FLOAT);
    private static final MobBehaviour.Doing[] ACTIONS=MobBehaviour.Doing.values();
    private boolean freshCoat = true;
    private BlockPos burrow;
    private long lastDig=Long.MIN_VALUE,nextHunt;
    public float shovel,shovelO,rest,restO,feed,feedO;
    public Aardvark(EntityType<? extends Aardvark> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,16).add(Attributes.MOVEMENT_SPEED,.265);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)MobBehaviour.Doing.IDLE.ordinal());
        data.define(PHASE,0F);
    }
    @Override public void setDoing(MobBehaviour.Doing action) {entityData.set(WORK,(byte)action.ordinal());}
    @Override public MobBehaviour.Doing doing() {return ACTIONS[entityData.get(WORK)];}
    @Override public void setDoingPhase(float phase) {entityData.set(PHASE,phase);}
    public float workPhase() {return entityData.get(PHASE);}
    @Override public BlockPos kept() {return burrow;}
    @Override public void keep(BlockPos pos) {burrow=pos;}
    @Override protected float getSoundVolume() {return .31F;}
    @Override protected SoundEvent getAmbientSound() {
        return day()?null:BigFaunaCall.AARDVARK_SNIFF.event();
    }
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.AARDVARK_GRUNT.event();}
    private boolean day() {return Lion.daylight(level().getDefaultClockTime());}
    boolean ready() {
        return !day()&&level() instanceof ServerLevel server&&level().getGameTime()>=nextHunt
                &&NaturalSite.griefing(server);
    }
    void eatWorker(Termite worker) {
        worker.eatenBy(new Termite.LevelHome((ServerLevel)level()));
        heal(1);
        nextHunt=level().getGameTime()+TermiteWalk.NEST_REST;
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.48));
        goalSelector.addGoal(2,new OpenMoundGoal(this,this,1.04,this::ready,
                Pangolin.MOUND_WALL,Pangolin.MOUND_COMB,Pangolin.MOUND_SCAR,
                state->state.getValue(TermiteScarBlock.REPAIR),()->WorldgenContent.TERMITE_SCAR.defaultBlockState(),
                new OpenMoundGoal.Style(50,95,1,1,false,false),(pos,took)->{
                    heal(3);
                    nextHunt=level().getGameTime()+3200;
                },TermiteNests::tornBy));
        goalSelector.addGoal(3,new DigBurrowGoal(this,this,this,.93,
                ()->!day()&&burrow==null&&!UseBurrowGoal.tryAdopt(this,this,UseBurrowGoal.ADOPT_RANGE),
                DesertTortoiseContent::diggable,DigBurrowGoal.Shape.AARDVARK,site()));
        goalSelector.addGoal(4,new UseBurrowGoal(this,this,this,.96,
                (mob,inside)->day()?TortoiseBurrow.Reason.HEAT:null));
        goalSelector.addGoal(5,new AardvarkForage(this));
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.78,68));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            shovelO=shovel;
            feedO=feed;
            restO=rest;
            shovel=Mth.approach(shovel,doing()==MobBehaviour.Doing.DIG&&workPhase()>0?1:0,.13F);
            feed=Mth.approach(feed,doing()==MobBehaviour.Doing.RAID?1:0,.1F);
            rest=Mth.approach(rest,doing()==MobBehaviour.Doing.DEN?1:0,.05F);
        }
    }
    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if(burrow!=null) {
            output.putInt("DenX",burrow.getX());
            output.putInt("DenY",burrow.getY());
            output.putInt("DenZ",burrow.getZ());
        }
        output.putLong("LastDig",lastDig);
        output.putLong("NextHunt",nextHunt);
    }
    @Override public boolean claimFreshCoat() {
        boolean first = freshCoat;
        freshCoat = false;
        return first;
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        // A resident can predate the coat tag. Keep its original tail.
        freshCoat = false;
        super.readAdditionalSaveData(input);
        burrow=input.getInt("DenY").isPresent()?new BlockPos(input.getIntOr("DenX",0),
                input.getIntOr("DenY",0),input.getIntOr("DenZ",0)):null;
        lastDig=input.getLongOr("LastDig",Long.MIN_VALUE);
        nextHunt=input.getLongOr("NextHunt",0);
    }
    private DigBurrowGoal.Site site() {
        return new DigBurrowGoal.Site() {
        @Override public boolean begin(ServerLevel level,java.util.List<BlockPos> cells) {
            long now=level.getGameTime();
            if(lastDig!=Long.MIN_VALUE&&now-lastDig<TortoiseBurrow.DIG_EVERY) return false;
            var ledger=SiteLedger.of(level);
            var verdict=TortoiseBurrow.siteVerdict(NaturalSite.griefing(level),NaturalSite.loaded(level,cells.get(1)),
                    level::getBlockState,cells,ledger,now);
            if(!verdict.ok()) return false;
            TortoiseBurrow.count(ledger,cells.get(1),now);
            lastDig=now;
            return true;
        }
        @Override public void cut(ServerLevel level,BlockPos pos,net.minecraft.world.level.block.state.BlockState was) {
            TortoiseBurrow.book(SiteLedger.of(level),pos,was,level.getGameTime());
        }
        };
    }
}
