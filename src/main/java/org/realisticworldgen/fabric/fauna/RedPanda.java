package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import org.realisticworldgen.fabric.mob.Cling;
import org.realisticworldgen.fabric.mob.Trees;
import org.realisticworldgen.fabric.wood.Hollows;

import java.util.EnumSet;

/** A solitary hill forest climber. It can turn the corner of a trunk to lie along a branch. */
public final class RedPanda extends PathfinderMob implements SmallFauna {
    public enum Activity {WALK, CLIMB, REST, DESCEND, EAT}
    private static final Activity[] ACTIVITIES=Activity.values();
    private static final EntityDataAccessor<Byte> ACTION=SynchedEntityData.defineId(RedPanda.class,EntityDataSerializers.BYTE);
    private final Cling cling=new Cling(this,.4);
    private boolean stocked;
    private boolean freshCoat=true;
    private int bites,nextTree;
    public float climb,climbO,down,downO,rest,restO,meal,mealO;

    public RedPanda(EntityType<? extends RedPanda> type,Level level) {
        super(type,level);
    }
    boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    // Old residents can have no attachment. Reloading one is never a fresh admission.
    @Override protected void readAdditionalSaveData(ValueInput input) {
        freshCoat=false;
        super.readAdditionalSaveData(input);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,12).add(Attributes.MOVEMENT_SPEED,.23)
                .add(Attributes.TEMPT_RANGE,8);
    }
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean value) {stocked=value;}
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this))super.checkDespawn();}
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(ACTION,(byte)0);
    }
    public Activity activity() {return ACTIVITIES[entityData.get(ACTION)];}
    private void act(Activity action) {entityData.set(ACTION,(byte)action.ordinal());}

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        WildCompanions.register(this,goalSelector);
        goalSelector.addGoal(1,new PanicGoal(this,1.5));
        goalSelector.addGoal(2,new Eat());
        // Never lure a climber off a branch. It must finish descending first.
        goalSelector.addGoal(3,new TemptGoal(this,1.05,stack->WildCompanions.likes(this,stack),false) {
            @Override public boolean canUse() {return activity()==Activity.WALK&&super.canUse();}
        });
        goalSelector.addGoal(3,new Climb());
        goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,.85,85));
        goalSelector.addGoal(5,new LookAtPlayerGoal(this,Player.class,6));
    }

    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if(WildCompanions.bonded(this)||!stack.is(Items.BAMBOO)||activity()!=Activity.WALK||!onGround()||isInWater()||hurtTime>0)
            return super.mobInteract(player,hand);
        if(level().isClientSide())return InteractionResult.SUCCESS;
        stack.consume(1,player);
        getNavigation().stop();
        bites=80;
        act(Activity.EAT);
        return InteractionResult.SUCCESS_SERVER;
    }

    private final class Eat extends Goal {
        Eat() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {return bites>0;}
        @Override public void start() {getNavigation().stop();}
        @Override public void stop() {bites=0;act(Activity.WALK);}
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            var state=activity();
            climbO=climb;downO=down;restO=rest;mealO=meal;
            climb=Mth.approach(climb,state==Activity.CLIMB||state==Activity.DESCEND?1:0,.15F);
            down=Mth.approach(down,state==Activity.DESCEND?1:0,.125F);
            rest=Mth.approach(rest,state==Activity.REST?1:0,.11F);
            meal=Mth.approach(meal,state==Activity.EAT?1:0,.12F);
            return;
        }
        // A running-only goal tick can miss the instant a keeper takes over.
        if(WildCompanions.bonded(this)) {
            if(cling.on()) cling.release();
            bites=0;
            if(activity()!=Activity.WALK) act(Activity.WALK);
            return;
        }
        if(cling.on()&&isAlive()&&!isNoAi()) {
            cling.hold();
            fallDistance=0;
            if(activity()==Activity.REST) {
                float yaw=cling.face().getClockWise().toYRot();
                setYRot(yaw);yBodyRot=yaw;
            }
            setYHeadRot(getYRot());
        }
        if(bites>0) {
            if(--bites==0) {heal(3);act(Activity.WALK);}
            else if(bites%18==0)playSound(SoundEvents.GENERIC_EAT.value(),.14F,1.24F);
        }
    }

    private final class Climb extends Goal {
        private BlockPos tree,approach;
        private Direction side;
        private int timeout,base,pause;
        private boolean finished,returning;
        Climb() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        private boolean ready(BlockPos pos) {
            return level().getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)!=null;
        }
        /** Same ring and height order as Trees.trunkNear, skipping columns that would wait for terrain. */
        private BlockPos nearbyTree() {
            var from=blockPosition();
            var cursor=new BlockPos.MutableBlockPos();
            for(int r=1;r<=6;r++) for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                int x=from.getX()+dx,z=from.getZ()+dz;
                var chunk=level().getChunkSource().getChunkNow(x>>4,z>>4);
                if(chunk==null) continue;
                for(int dy=1;dy>=-1;dy--) {
                    cursor.set(x,from.getY()+dy,z);
                    if(Trees.bark(chunk.getBlockState(cursor))) return cursor.immutable();
                }
            }
            return null;
        }
        @Override public boolean canUse() {
            if(tickCount<nextTree||!onGround()||bites>0||isLeashed()||isPassenger()||WildCompanions.bonded(RedPanda.this))return false;
            nextTree=tickCount+80+random.nextInt(80);
            tree=nearbyTree();
            if(tree==null)return false;
            approach=null;
            double distance=Double.MAX_VALUE;
            for(int dy=1;dy>=-1;dy--) {
                BlockPos trunk=new BlockPos(tree.getX(),getBlockY()+dy,tree.getZ());
                if(!Hollows.trunk(level().getBlockState(trunk))||!Hollows.trunk(level().getBlockState(trunk.above())))continue;
                for(var face:Direction.Plane.HORIZONTAL) {
                    BlockPos p=trunk.relative(face);
                    if(!ready(p)||!Hollows.room(level(),p)||!Hollows.room(level(),p.above())
                            ||!level().getBlockState(p.below()).isFaceSturdy(level(),p.below(),Direction.UP))continue;
                    double d=p.distToCenterSqr(position());
                    if(d<distance) {distance=d;approach=p;side=face;}
                }
            }
            return approach!=null;
        }
        @Override public boolean canContinueToUse() {
            return !finished&&timeout>0&&bites==0&&!isLeashed()&&!isPassenger()&&!WildCompanions.bonded(RedPanda.this)
                    &&tree.distToCenterSqr(position())<100&&(!cling.on()||blockPosition().closerThan(cling.trunk(),3))
                    &&ready(tree)&&ready(approach);
        }
        @Override public void start() {
            timeout=420;finished=returning=false;pause=0;
            base=approach.getY();
            getNavigation().moveTo(approach.getX()+.5,base,approach.getZ()+.5,1.1);
        }
        @Override public void stop() {
            releaseTree();
            nextTree=tickCount+200+random.nextInt(220);
        }
        private void releaseTree() {
            finished=true;
            getNavigation().stop();
            cling.release();
            if(bites==0)act(Activity.WALK);
        }
        private boolean branch(Direction face) {
            BlockPos top=cling.trunk().relative(face);
            BlockPos corner=top.relative(side);
            return ready(top)&&ready(corner)&&Trees.barkAt(level(),top.below())
                    &&Hollows.room(level(),corner)&&Hollows.room(level(),top);
        }
        private boolean exposed(Direction face) {
            return level().isRainingAt(cling.trunk().relative(face));
        }
        @Override public void tick() {
            // Running-only goal ticks skip the selector's continuation check. Release before aiStep holds the old tree.
            if(!canContinueToUse()) {releaseTree();return;}
            timeout--;
            if(!cling.on()) {
                if(approach.distToCenterSqr(position())>1.02||!onGround()||Math.abs(getY()-base)>.4) {
                    if(timeout<340)finished=true;
                    return;
                }
                if(!Hollows.trunk(level().getBlockState(approach.relative(side.getOpposite())))
                        ||!Hollows.room(level(),approach)) {finished=true;return;}
                getNavigation().stop();
                cling.attach(tree,side,base);
                act(Activity.CLIMB);
            }
            // Check the branch column before holds asks whether the space above it is clear.
            if(cling.face()!=side&&!branch(cling.face())) {releaseTree();return;}
            if(!cling.holds(level(),cling.y())) {releaseTree();return;}
            if(cling.turning())return;
            if(cling.face()!=side) {
                // Check on arrival and twice a second in case the canopy opens or a shower starts.
                boolean leave=--pause<=0||((activity()!=Activity.REST||pause%10==0)&&exposed(cling.face()));
                if(!leave) {act(Activity.REST);return;}
                // Keep the supported perch if the return face has become blocked.
                if(!cling.turnTo(level(),side)) {pause=10;act(Activity.REST);return;}
                returning=true;
                act(Activity.DESCEND);
                return;
            }
            if(returning) {
                act(Activity.DESCEND);
                if(cling.y()<=base+.001||!cling.climb(level(),-Math.min(.125,cling.y()-base)))finished=true;
                return;
            }
            double rise=cling.y()-base;
            if(rise>=2&&rise==Math.floor(rise)) {
                for(var face:new Direction[]{side.getClockWise(),side.getCounterClockWise()}) {
                    if(branch(face)&&!exposed(face)&&cling.turnTo(level(),face)) {pause=90+random.nextInt(80);return;}
                }
            }
            if(rise>=7||!cling.climb(level(),.125))returning=true;
        }
    }
}
