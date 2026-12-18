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
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;

/** A temporary twig avenue at the courting male's feet. No item is created or consumed. */
public final class Bowerbird extends ForestBird {
    private static final EntityDataAccessor<Optional<BlockPos>> SITE=SynchedEntityData.defineId(Bowerbird.class,EntityDataSerializers.OPTIONAL_BLOCK_POS);
    private static final EntityDataAccessor<Integer> TWIGS=SynchedEntityData.defineId(Bowerbird.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STONE=SynchedEntityData.defineId(Bowerbird.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACTION=SynchedEntityData.defineId(Bowerbird.class,EntityDataSerializers.INT);
    private static final int REST=0,PLACE=1,COURT=2;
    private int survey;
    public float bend,bendO,dance,danceO;
    public Bowerbird(EntityType<? extends Bowerbird> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return birdAttributes(7,.25);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(SITE,Optional.empty());
        data.define(TWIGS,0);
        data.define(STONE,0);
        data.define(ACTION,REST);
    }
    public boolean male() {return (getUUID().getLeastSignificantBits()&1)==0;}
    public BlockPos site() {return entityData.get(SITE).orElse(null);}
    public int twigs() {return entityData.get(TWIGS);}
    public int stone() {return entityData.get(STONE);}
    public boolean courting() {return entityData.get(ACTION)==COURT;}
    @Override protected SoundEvent getAmbientSound() {return courting()?null:BigFaunaCall.SATIN_BOWERBIRD_BURR.event();}
    @Override SoundEvent alarm() {return BigFaunaCall.SATIN_BOWERBIRD_CHATTER.event();}
    @Override Goal displayGoal() {return new Avenue();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            bendO=bend;danceO=dance;
            bend=Mth.approach(bend,entityData.get(ACTION)==PLACE?1:0,.21F);
            dance=Mth.approach(dance,courting()?1:0,.14F);
        } else if(site()!=null&&tickCount%20==0&&(!clear(site())||distanceToSqr(Vec3.atBottomCenterOf(site()))>256)) {
            entityData.set(SITE,Optional.empty());
            entityData.set(TWIGS,0);
            entityData.set(STONE,0);
        }
    }
    private boolean clear(BlockPos at) {
        return level().hasChunkAt(at)&&level().getBlockState(at).isAir()
                &&level().getBlockState(at.below()).is(BlockTags.SUBSTRATE_OVERWORLD);
    }
    private boolean occupied(BlockPos at) {
        return !level().getEntitiesOfClass(Bowerbird.class,new AABB(at).inflate(17,6,17),
                b->b!=this&&b.site()!=null&&b.site().distSqr(at)<256).isEmpty();
    }
    /** A coloured pebble hints at a surface exposure the bird could see in a loaded column. */
    private void scout(BlockPos base) {
        if(stone()!=0||tickCount%5!=0)return;
        var level=(ServerLevel)level();
        for(int i=0;i<5;i++) {
            int sample=survey++%9417;
            int dx,dz;
            if(sample<8) {
                // Check the immediate ring, then spread observations across the wider forest.
                dx=Math.round(Mth.cos(sample*Mth.PI/4));
                dz=Math.round(Mth.sin(sample*Mth.PI/4));
            } else {
                int k=(sample-8)*487%9409;
                dx=k%97-48;
                dz=k/97-48;
            }
            if(dx*dx+dz*dz>48*48)continue;
            var column=base.offset(dx,0,dz);
            if(!level.hasChunkAt(column))continue;
            var top=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,column).below();
            if(base.distSqr(top)>2304||!level.getBlockState(top.above()).isAir())continue;
            var name=BuiltInRegistries.BLOCK.getKey(level.getBlockState(top).getBlock()).getPath();
            int colour=name.contains("garnet")?1:name.contains("malachite")||name.endsWith("copper_ore")?2:
                    name.endsWith("lapis_ore")?3:0;
            if(colour!=0) {entityData.set(STONE,colour);return;}
        }
    }
    private boolean blue(ItemEntity item) {
        var stack=item.getItem();
        return item.isAlive()&&item.onGround()&&item.getAge()>20&&item.getAge()<5700
                &&(stack.is(Items.CORNFLOWER)||stack.is(Items.DYE.pick(net.minecraft.world.item.DyeColor.BLUE))||stack.is(Items.BLUE_ORCHID)
                    ||stack.is(Items.DYE.pick(net.minecraft.world.item.DyeColor.LIGHT_BLUE)));
    }
    private final class Avenue extends Goal {
        int checkAt,beat,slot;
        BlockPos home;
        ItemEntity token;
        Vec3 mark;
        Avenue() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            if(!onGround()||isPassenger()||isLeashed()||tickCount<checkAt)return false;
            checkAt=tickCount+40;
            if(male()) {
                home=site();
                if(home==null) {
                    var cell=blockPosition();
                    if(!clear(cell)||!clear(cell.north())||occupied(cell))return false;
                    home=cell;
                }
                return clear(home)&&clear(home.north());
            }
            for(var host:level().getEntitiesOfClass(Bowerbird.class,getBoundingBox().inflate(12,3,12),
                    b->b.male()&&b.twigs()==12&&b.site()!=null&&!b.flyingAway())) {
                home=host.site();
                return true;
            }
            return false;
        }
        @Override public void start() {
            beat=0;
            if(male())entityData.set(SITE,Optional.of(home));
            navigation.stop();
        }
        @Override public boolean canContinueToUse() {
            return !isPassenger()&&!isLeashed()&&!isInWater()&&clear(home)&&clear(home.north())&&beat<440&&(!male()||site()!=null);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void stop() {
            token=null;
            navigation.stop();
            entityData.set(ACTION,REST);
            checkAt=tickCount+(male()?45:230);
        }
        @Override public void tick() {
            beat++;
            var centre=Vec3.atBottomCenterOf(home);
            var front=centre.add(0,0,-.87);
            if(!male()) {
                if(distanceToSqr(centre)>.72) {
                    if(beat%12==1)navigation.moveTo(centre.x,centre.y,centre.z,1.03);
                } else {
                    navigation.stop();
                    face(new Vec3(0,0,-1));
                }
                return;
            }
            scout(home);
            if(distanceToSqr(front)>.17) {
                if(distanceToSqr(front)<1.6)
                    getMoveControl().setWantedPosition(front.x,front.y,front.z,.66);
                else if(beat%14==1)navigation.moveTo(front.x,front.y,front.z,1.02);
                return;
            }
            navigation.stop();
            face(centre.subtract(position()));
            if(twigs()<12) {
                entityData.set(ACTION,beat%12<6?PLACE:REST);
                if(beat%12==5) {
                    entityData.set(TWIGS,twigs()+1);
                    playSound(BigFaunaCall.SATIN_BOWERBIRD_CLICK.event(),.13F,1.06F);
                }
                return;
            }
            var visitors=level().getEntitiesOfClass(Bowerbird.class,new AABB(home).inflate(4,2,4),b->!b.male()&&b.isAlive());
            boolean seen=!visitors.isEmpty();
            boolean move=((ServerLevel)level()).getGameRules().get(GameRules.MOB_GRIEFING);
            if(move&&beat%56==0) {
                token=null;
                for(var item:level().getEntitiesOfClass(ItemEntity.class,new AABB(home).inflate(1.5,.5,1.5),Bowerbird.this::blue)) {
                    if(!hasLineOfSight(item)||item.distanceToSqr(front)>2.25)continue;
                    token=item;
                    mark=front.add(++slot%2==0?.33:-.33,0,.22);
                    break;
                }
            }
            if(move&&token!=null&&blue(token)&&token.distanceToSqr(front)<=2.25&&hasLineOfSight(token)
                    &&beat%56<20) {
                Vec3 to=mark.subtract(token.position()).multiply(1,0,1);
                if(to.lengthSqr()>.018) {
                    face(token.position().subtract(position()));
                    entityData.set(ACTION,PLACE);
                    token.setDeltaMovement(to.normalize().scale(Math.min(.11,to.length())));
                    token.needsSync=true;
                    return;
                }
                token=null;
            }
            if(seen&&beat%85<58) {
                if(!courting()) {
                    var call=BigFaunaCall.SATIN_BOWERBIRD_BURR.event();
                    playSound(call,.24F,.98F);
                    if(!isSilent())Lyrebird.heard((ServerLevel)level(),blockPosition(),call);
                }
                entityData.set(ACTION,COURT);
            } else entityData.set(ACTION,REST);
        }
    }
}
