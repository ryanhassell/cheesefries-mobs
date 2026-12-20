package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.tags.ItemTags;

/** A short auditory memory. Only the original performer shares a call, so echoes never feed back. */
public final class Lyrebird extends ForestBird {
    private static final EntityDataAccessor<Boolean> SHOW=SynchedEntityData.defineId(Lyrebird.class,EntityDataSerializers.BOOLEAN);
    private SoundEvent song,lastEcho;
    private long answerAt,expires,quietUntil;
    public float fan,fanO;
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
            if(!bird.isAlive()||bird.isSilent()||bird.isNoAi()||bird.showing()||bird.quietUntil>now
                    ||bird.song!=null||bird.distanceToSqr(Vec3.atCenterOf(pos))>324)continue;
            bird.song=sound;
            bird.answerAt=now+18+bird.random.nextInt(21);
            bird.expires=now+180;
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
        }
    }
    private final class Concert extends Goal {
        int beat;
        Concert() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {
            long now=level().getGameTime();
            if(now>expires)song=null;
            if(!onGround()||isInWater()||isPassenger()||quietUntil>now)return false;
            if(song==null) {
                if(tickCount<400||random.nextInt(250)!=0)return false;
                song=BigFaunaCall.SUPERB_LYREBIRD_SONG.event();
                answerAt=now;
                expires=now+80;
            }
            return answerAt<=now&&level().noCollision(Lyrebird.this,getBoundingBox().inflate(.46,0,.46).expandTowards(0,.83,0));
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {return beat<67&&onGround()&&!isPassenger()&&!isInWater();}
        @Override public void start() {
            beat=0;
            navigation.stop();
            entityData.set(SHOW,true);
            playSound(BigFaunaCall.SUPERB_LYREBIRD_RUSTLE.event(),.16F,1);
        }
        @Override public void tick() {
            beat++;
            if(beat==25) {
                lastEcho=song;
                playSound(song,.19F,1.055F);
                quietUntil=level().getGameTime()+230;
            }
        }
        @Override public void stop() {song=null;entityData.set(SHOW,false);}
    }
}
