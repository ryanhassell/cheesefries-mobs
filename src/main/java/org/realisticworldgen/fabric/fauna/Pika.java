package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.NaturalSite;
import org.realisticworldgen.fabric.mob.SiteLedger;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.planet.season.SeasonCalendar;

/** A pika clips a sprig, then carries it back to a rock. Its little haystack dries there. */
public final class Pika extends PathfinderMob implements ShinyCharm.LocalHost {
    private boolean restoredLocalCoat;
    @Override public boolean restoredLocalCoat() {return restoredLocalCoat;}
    @Override protected void readAdditionalSaveData(ValueInput input) {
        restoredLocalCoat=true;
        super.readAdditionalSaveData(input);
    }

    static final NaturalSite.Quota CACHE=new NaturalSite.Quota("pika_hay",2,12);
    static final long CACHE_LIFE=SiteLedger.DAY_TICKS*3;
    private static final EntityDataAccessor<Boolean> CUT=SynchedEntityData.defineId(Pika.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<BlockState> SPRIG=SynchedEntityData.defineId(Pika.class,EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<Boolean> SORTING=SynchedEntityData.defineId(Pika.class,EntityDataSerializers.BOOLEAN);
    public float nibble,nibbleO,sort,sortO;
    private FlowerOffer offer;
    public Pika(EntityType<? extends Pika> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,5).add(Attributes.MOVEMENT_SPEED,.264)
                .add(Attributes.STEP_HEIGHT,1).add(Attributes.TEMPT_RANGE,8);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(CUT,false);
        data.define(SPRIG,Blocks.AIR.defaultBlockState());
        data.define(SORTING,false);
    }
    public boolean clipping() {return entityData.get(CUT);}
    void sortHay(boolean sorting) {entityData.set(SORTING,sorting);}
    public BlockState sprig() {return entityData.get(SPRIG);}
    public boolean black() {return RareCoat.present(this);}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        WildCompanions.register(this,goalSelector);
        goalSelector.addGoal(1,new PanicGoal(this,1.42));
        goalSelector.addGoal(2,new Harvest());
        // Let a pika finish gathering its own sprig before accepting an invitation.
        goalSelector.addGoal(3,new TemptGoal(this,1.0,stack->WildCompanions.likes(this,stack),false));
        goalSelector.addGoal(3,new PikaHayGoal(this,()->level() instanceof ServerLevel server?SiteLedger.of(server):null));
        offer=new FlowerOffer();
        // Let a standing companion pause to sniff its owner's outstretched flower.
        goalSelector.addGoal(-2,offer);
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.85,75));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override protected float getSoundVolume() {return .13F;}
    @Override public int getAmbientSoundInterval() {return 273;}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.AMERICAN_PIKA_EEP.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return getAmbientSound();}
    @Override public boolean isPickable() {return !CompanionShoulder.riding(this)&&super.isPickable();}
    @Override public boolean canBeLeashed() {return !CompanionShoulder.riding(this)&&super.canBeLeashed();}
    @Override public boolean canUsePortal(boolean passengers) {
        return !CompanionShoulder.riding(this)&&super.canUsePortal(passengers);
    }
    @Override public boolean isPushable() {return !CompanionShoulder.riding(this)&&super.isPushable();}

    @Override public void aiStep() {
        if(CompanionShoulder.tick(this))return;
        super.aiStep();
        if(level().isClientSide())easeFeeding();
    }
    void easeFeeding() {
        nibbleO=nibble;
        nibble=Mth.approach(nibble,clipping()?1:0,.24F);
        sortO=sort;
        boolean checking=entityData.get(SORTING)&&isAlive()&&!isNoAi()&&hurtTime==0
                &&onGround()&&!isInWater()&&!isPassenger()&&!clipping()&&sprig().isAir();
        sort=Mth.approach(sort,checking?1:0,checking?.125F:.2F);
    }
    private static boolean sample(Player player,InteractionHand hand) {
        var held=player.getItemInHand(hand);
        return held.is(Items.POPPY)||held.is(Items.CORNFLOWER);
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        if(!player.isShiftKeyDown()||!sample(player,hand))return super.mobInteract(player,hand);
        if(!level().isClientSide()&&offer!=null)offer.invite(player,hand);
        // The gesture never places the flower, even if the pika is busy.
        return InteractionResult.SUCCESS;
    }

    /** A quiet visitor holds out a flower. The pika checks that hand without leaving its footing. */
    final class FlowerOffer extends Goal {
        private UUID visitor;
        private InteractionHand hand;
        private Item flower;
        private Vec3 offeredAt;
        private int expires,next,age;

        FlowerOffer() {setFlags(EnumSet.of(Flag.LOOK,Flag.MOVE));}
        private boolean calm() {
            return isAlive()&&!isNoAi()&&hurtTime==0&&onGround()&&!isOnFire()&&!isInWater()&&!isInLava()
                    &&!isInPowderSnow&&!mayBeLeashed()&&!isPassenger()&&!isVehicle()&&getTarget()==null
                    &&!clipping()&&sprig().isAir()&&!entityData.get(SORTING)
                    &&!WildCompanions.eating(Pika.this)&&!WildCompanions.staying(Pika.this)
                    &&!WildlifeCourtship.seeking(Pika.this,level().getGameTime());
        }
        private boolean showing(Player p,InteractionHand which) {
            return p.level()==level()&&p.isAlive()&&!p.isSpectator()&&!p.isInvisible()
                    &&(!WildCompanions.bonded(Pika.this)||p.getUUID().equals(WildCompanions.ownerId(Pika.this)))
                    &&p.onGround()&&p.isShiftKeyDown()&&!p.isPassenger()&&!p.isUsingItem()
                    &&p.getDeltaMovement().horizontalDistanceSqr()<=.0004&&distanceToSqr(p)<=9
                    &&Math.abs(p.getY()-getY())<.6&&sample(p,which)&&hasLineOfSight(p);
        }
        void invite(Player p,InteractionHand which) {
            if(tickCount<next||tickCount<expires||!calm()||!showing(p,which))return;
            visitor=p.getUUID();
            hand=which;
            flower=p.getItemInHand(hand).getItem();
            offeredAt=p.position();
            expires=tickCount+6;
        }
        private Player viewer() {
            if(visitor==null||tickCount>=expires||!calm())return null;
            if(!(level().getEntity(visitor) instanceof Player p)||!showing(p,hand))return null;
            return p.getItemInHand(hand).is(flower)&&p.distanceToSqr(offeredAt)<.04?p:null;
        }
        @Override public boolean canUse() {return viewer()!=null;}
        @Override public void start() {
            navigation.stop();
            age=0;
            expires=tickCount+36;
            next=expires+120;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {return viewer()!=null;}
        @Override public void stop() {visitor=null;expires=0;}
        @Override public void tick() {
            var player=viewer();
            if(player==null) {stop();return;}
            // Mirror the offered hand for left-handed visitors. Two short nose dips use ordinary head tracking.
            double side=(player.getMainArm()==HumanoidArm.RIGHT)==(hand==InteractionHand.MAIN_HAND)?-.26:.26;
            double yaw=Math.toRadians(player.getYRot());
            double x=player.getX()+side*Math.cos(yaw),z=player.getZ()+side*Math.sin(yaw);
            float turn=(float)Math.toDegrees(Math.atan2(getX()-x,z-getZ()));
            setYRot(Mth.approachDegrees(getYRot(),turn,18));
            yBodyRot=getYRot();
            age++;
            boolean dip=age>=13&&age<=16||age>=23&&age<=26;
            getLookControl().setLookAt(x,player.getY()+(dip?.36:.92),z,30,12);
        }
    }

    private boolean flowers(BlockPos p) {
        var plant=level().getBlockState(p);
        return plant.is(BlockTags.SMALL_FLOWERS)||plant.is(Blocks.WILDFLOWERS)||plant.is(Blocks.SHORT_GRASS);
    }
    private boolean cache(BlockPos p) {
        if(!level().getBlockState(p).isAir()||!Scree.step(level(),p))return false;
        for(Direction d:Direction.Plane.HORIZONTAL) {
            var q=p.relative(d);
            if(!level().hasChunkAt(q))continue;
            var rock=level().getBlockState(q);
            if(rock.is(BlockTags.BASE_STONE_OVERWORLD)||rock.is(Blocks.GRAVEL)
                    ||rock.is(Blocks.ANDESITE)||rock.is(Blocks.GRANITE))return true;
        }
        return false;
    }
    private final class Harvest extends Goal {
        private BlockPos home,plant;
        private int ready,deadline,cut;
        private boolean returning,done;
        Harvest() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        private boolean freeToHarvest() {
            return isAlive()&&hurtTime<=0&&!isPassenger()&&!isLeashed()&&!isInWater()
                    &&!WildCompanions.bonded(Pika.this)&&!WildCompanions.eating(Pika.this);
        }
        @Override public boolean canUse() {
            if(tickCount<ready||!onGround()||!freeToHarvest())return false;
            ready=tickCount+93;
            if(Seasons.season(level(),blockPosition())==SeasonCalendar.Season.WINTER)return false;
            home=plant=null;
            int best=0;
            for(var p:BlockPos.withinManhattan(blockPosition(),7)) {
                if(Math.abs(p.getY()-getBlockY())>2||!level().hasChunkAt(p))continue;
                if(home==null&&cache(p))home=p.immutable();
                if(best<2&&flowers(p)) {
                    int score=level().getBlockState(p).is(Blocks.SHORT_GRASS)?1:2;
                    if(score>best) {plant=p.immutable();best=score;}
                }
                if(home!=null&&best==2)break;
            }
            return home!=null&&plant!=null;
        }
        @Override public void start() {
            returning=done=false;
            cut=0;
            deadline=tickCount+238;
            navigation.stop();
        }
        @Override public boolean canContinueToUse() {
            return !done&&tickCount<deadline&&freeToHarvest()
                    &&level().hasChunkAt(home)&&cache(home)&&(returning||level().hasChunkAt(plant)&&flowers(plant));
        }
        @Override public void stop() {
            if(deadline==0)return;
            deadline=0;
            home=plant=null;
            navigation.stop();
            entityData.set(CUT,false);
            entityData.set(SPRIG,Blocks.AIR.defaultBlockState());
            ready=tickCount+(done?Seasons.season(level(),blockPosition())==SeasonCalendar.Season.AUTUMN?394:805:103);
        }
        @Override public void tick() {
            // The lightweight goal tick can run once more before the selector calls stop().
            if(done||deadline==0)return;
            if(!canContinueToUse()) {stop();return;}
            var target=Vec3.atBottomCenterOf(returning?home:plant);
            var delta=target.subtract(position());
            getLookControl().setLookAt(target.x,target.y+.11,target.z);
            if(delta.lengthSqr()>.48) {
                cut=0;
                entityData.set(CUT,false);
                if(navigation.isDone()||tickCount%14==0)navigation.moveTo(target.x,target.y,target.z,returning?1.18:.92);
                if(delta.lengthSqr()<3)getMoveControl().setWantedPosition(target.x,target.y,target.z,.79);
                return;
            }
            navigation.stop();
            entityData.set(CUT,true);
            if(++cut<13)return;
            if(!returning) {
                // Only a sprig is cut. The rooted plant stays put and the sprig is never a dropped item.
                entityData.set(SPRIG,level().getBlockState(plant));
                entityData.set(CUT,false);
                playSound(BigFaunaCall.AMERICAN_PIKA_CLIP.event(),.16F,1);
                cut=0;
                returning=true;
                return;
            }
            if(level() instanceof ServerLevel server&&cache(home)&&NaturalSite.griefing(server)) {
                var pile=Blocks.LEAF_LITTER.defaultBlockState().setValue(BlockStateProperties.SEGMENT_AMOUNT,4);
                var book=SiteLedger.of(server);
                if(pile.canSurvive(server,home)&&book.reverts().size()<SiteLedger.MAX_REVERTS
                        &&NaturalSite.claim(server,home,CACHE).ok()
                        &&book.schedule(home,pile,server.getBlockState(home),server.getGameTime()+CACHE_LIFE,CACHE.kind()))
                    server.setBlock(home,pile,3);
            }
            playSound(BigFaunaCall.AMERICAN_PIKA_RUSTLE.event(),.16F,1);
            entityData.set(SPRIG,Blocks.AIR.defaultBlockState());
            entityData.set(CUT,false);
            heal(1);
            done=true;
        }
    }
}
