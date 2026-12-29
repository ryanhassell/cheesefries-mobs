package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.DynamicGameEventListener;
import net.minecraft.world.level.gameevent.EntityPositionSource;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.GameEventListener;
import net.minecraft.world.level.gameevent.PositionSource;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.tags.ItemTags;

/** A short auditory memory. Only the original performer shares a call, so echoes never feed back. */
public final class Lyrebird extends ForestBird implements ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    @Override protected void readAdditionalSaveData(ValueInput input) {
        // A resident with no saved field draw keeps its original tail.
        freshCoat=false;
        super.readAdditionalSaveData(input);
    }

    private static final EntityDataAccessor<Boolean> SHOW=SynchedEntityData.defineId(Lyrebird.class,EntityDataSerializers.BOOLEAN);
    private final DynamicGameEventListener<Notes> notes=new DynamicGameEventListener<>(new Notes());
    private Echo song;
    private SoundEvent lastEcho;
    private long answerAt,expires,quietUntil;
    public float fan,fanO;
    public static final int FORAGE_TICKS=32;
    private int forageTicks;
    public Lyrebird(EntityType<? extends Lyrebird> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return birdAttributes(10,.24);}
    static void listenForAxes() {
        PlayerBlockBreakEvents.AFTER.register((world,player,pos,state,blockEntity)->{
            if(world instanceof ServerLevel level&&!player.isSpectator()&&state.is(BlockTags.LOGS)
                    &&player.getMainHandItem().is(ItemTags.AXES))
                state.getSounds(level).breakSound().ifPresent(sound->heard(level,pos,sound.value()));
        });
    }
    static void heard(ServerLevel level,BlockPos pos,SoundEvent sound) {
        if(sound==null||!MoreFaunaContent.live("superb_lyrebird"))return;
        long now=level.getGameTime();
        for(var bird:level.getEntitiesOfClass(Lyrebird.class,new AABB(pos).inflate(18,10,18))) {
            if(bird.listening(now)&&bird.distanceToSqr(Vec3.atCenterOf(pos))<=324)
                bird.remember(new Echo(sound,1.055F,null),now);
        }
    }
    private boolean listening(long now) {
        return isAlive()&&!isSilent()&&!isNoAi()&&!showing()&&quietUntil<=now&&(song==null||now>expires);
    }
    private void remember(Echo echo,long now) {
        song=echo;
        answerAt=now+18+random.nextInt(21);
        expires=now+180;
    }
    // Keep just the first audible note. Retuning the block cannot rewrite a remembered call.
    record Echo(SoundEvent sound,float pitch,Vec3 source) {
        static Echo note(BlockState state,Vec3 source) {
            if(!state.is(Blocks.NOTE_BLOCK))return null;
            var instrument=state.getValue(NoteBlock.INSTRUMENT);
            if(!instrument.isTunable())return null;
            return new Echo(instrument.getSoundEvent().value(),NoteBlock.getPitchFromNote(state.getValue(NoteBlock.NOTE)),source);
        }
    }
    @Override public void updateDynamicGameEventListener(BiConsumer<DynamicGameEventListener<?>,ServerLevel> update) {
        if(level() instanceof ServerLevel server)update.accept(notes,server);
    }
    private final class Notes implements GameEventListener {
        private static final int RANGE=12;
        private final PositionSource source=new EntityPositionSource(Lyrebird.this,0);
        @Override public PositionSource getListenerSource() {return source;}
        @Override public int getListenerRadius() {return RANGE;}
        @Override public boolean handleGameEvent(ServerLevel server,Holder<GameEvent> event,GameEvent.Context context,Vec3 at) {
            if(!event.is(GameEvent.NOTE_BLOCK_PLAY)||!(context.sourceEntity() instanceof Player player)
                    ||player.isSpectator()||server!=level()||player.level()!=server||distanceToSqr(at)>RANGE*RANGE
                    ||hurtTime>0||!listening(server.getGameTime()))return false;
            var pos=BlockPos.containing(at);
            if(!server.hasChunkAt(pos))return false;
            var note=Echo.note(server.getBlockState(pos),at);
            if(note==null)return false;
            remember(note,server.getGameTime());
            return true;
        }
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(SHOW,false);
    }
    public boolean showing() {return entityData.get(SHOW);}
    public SoundEvent lastEcho() {return lastEcho;}
    @Override protected SoundEvent getAmbientSound() {return showing()?null:BigFaunaCall.SUPERB_LYREBIRD_SONG.event();}
    @Override SoundEvent alarm() {return BigFaunaCall.SUPERB_LYREBIRD_CLUCK.event();}
    @Override Goal displayGoal() {return new Concert();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            fanO=fan;
            fan=Mth.approach(fan,showing()?1:0,showing()?.049F:.058F);
            tickForage();
        }
    }

    /** Local idle gesture only. A display, alarm or step always wins. */
    public float forageAge(float partial) {return forageTicks==0?0:forageTicks-1+partial;}

    private void tickForage() {
        // Stagger opportunities across birds. Recheck the patch every four ticks during the gesture.
        if(forageTicks==0&&((tickCount+47*getId())&127)!=0)return;
        if(forageTicks>=FORAGE_TICKS||fan>0||spread>0||!onGround()||walkAnimation.speed()>.01F
                ||hurtTime>0||!isAlive()||isNoAi()||isPassenger()||isVehicle()||isInWater()||isOnFire()
                ||((forageTicks%4==0||forageTicks==22)&&!feedingGround()))forageTicks=0;
        else forageTicks++;
    }

    private boolean feedingGround() {
        if(!FaunaTwoRows.Gate.dayOrDusk(level().getDefaultClockTime())||Math.abs(getY()-getBlockY())>.02)return false;
        // The lowest corner of the bill reaches 4.64 model pixels forward.
        float yaw=yBodyRot*Mth.DEG_TO_RAD;
        double reach=.29*getScale();
        BlockPos tip=BlockPos.containing(getX()-Mth.sin(yaw)*reach,getY(),getZ()+Mth.cos(yaw)*reach);
        if(!level().hasChunkAt(tip))return false;
        var cover=level().getBlockState(tip);
        if(!cover.isAir()&&!cover.is(Blocks.LEAF_LITTER))return false;
        var soil=level().getBlockState(tip.below());
        return cover.is(Blocks.LEAF_LITTER)?soil.is(SmallFaunaContent.WORM_SOIL)
                :soil.is(Blocks.PODZOL)||soil.is(Blocks.ROOTED_DIRT)||soil.is(Blocks.MOSS_BLOCK);
    }

    private final class Concert extends Goal {
        int beat;
        Concert() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        private boolean interruptedNote() {
            return song!=null&&song.source()!=null&&(isSilent()||isNoAi()||hurtTime>0||!isAlive());
        }
        @Override public boolean canUse() {
            long now=level().getGameTime();
            if(interruptedNote()) {song=null;return false;}
            if(now>expires)song=null;
            if(!onGround()||isInWater()||isPassenger()||quietUntil>now)return false;
            if(song==null) {
                if(tickCount<400||random.nextInt(250)!=0)return false;
                song=new Echo(BigFaunaCall.SUPERB_LYREBIRD_SONG.event(),1.055F,null);
                answerAt=now;
                expires=now+80;
            }
            return answerAt<=now&&level().noCollision(Lyrebird.this,getBoundingBox().inflate(.46,0,.46).expandTowards(0,.83,0));
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return song!=null&&beat<67&&onGround()&&!isPassenger()&&!isInWater()&&!interruptedNote();
        }
        @Override public void start() {
            beat=0;
            navigation.stop();
            if(song.source()!=null)face(song.source().subtract(position()));
            entityData.set(SHOW,true);
            playSound(BigFaunaCall.SUPERB_LYREBIRD_RUSTLE.event(),.16F,1);
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            beat++;
            if(beat==25) {
                lastEcho=song.sound();
                playSound(lastEcho,.19F,song.pitch());
                quietUntil=level().getGameTime()+230;
            }
        }
        @Override public void stop() {song=null;entityData.set(SHOW,false);}
    }
}
