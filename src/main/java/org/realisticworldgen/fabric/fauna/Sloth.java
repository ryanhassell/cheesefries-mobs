package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Transfer the weight only after the long arm has found another handhold. */
public final class Sloth extends CanopyMob {
    private static final EntityDataAccessor<Boolean> LEAD=SynchedEntityData.defineId(Sloth.class,EntityDataSerializers.BOOLEAN);
    private static final double SETTLE_SPEED=.035;
    private static final int BROWSE_START=26,BROWSE_END=10,BROWSE_COOLDOWN=320;
    private BlockPos anchor,goal,last;
    private int wait,step;
    private BlockState browse;
    private int nextBrowse;
    public Sloth(EntityType<? extends Sloth> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return canopyAttributes(11,.11);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LEAD,false);
    }
    public boolean rightHand() {return entityData.get(LEAD);}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.THREE_TOED_SLOTH_WHISTLE.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.THREE_TOED_SLOTH_SQUEAK.event();}
    @Override void releaseTree() {anchor=goal=last=null;browse=null;step=wait=0;}
    private Vec3 under(BlockPos air) {return Vec3.atBottomCenterOf(air).add(0,.09,0);}
    // Use the existing pause under a handhold. Leave a beat to settle before the next crossing.
    private int hangPose(ServerLevel level,Vec3 rest) {
        if(browse==null&&(wait!=BROWSE_START||tickCount<nextBrowse))return HANG;
        if(hurtTime>0||distanceToSqr(rest)>SETTLE_SPEED*SETTLE_SPEED) {
            browse=null;
            return HANG;
        }
        var leaf=level.getBlockState(anchor.above());
        if(browse==null) {
            if(!(leaf.is(Blocks.OAK_LEAVES)||leaf.is(Blocks.JUNGLE_LEAVES))||!leaf.getFluidState().isEmpty())return HANG;
            browse=leaf;
            nextBrowse=tickCount+BROWSE_COOLDOWN;
        } else if(leaf!=browse) {
            browse=null;
            return HANG;
        }
        if(wait==BROWSE_END) {
            browse=null;
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,leaf),
                    getX(),getY()+.78,getZ(),3,.09,.03,.09,.01);
        }
        return REACH;
    }
    private BlockPos next(BlockPos here) {
        BlockPos first=null,back=null;
        int seen=0;
        for(var d:Direction.Plane.HORIZONTAL) {
            var air=here.relative(d);
            if(!ceiling(level(),air)||!corridor(position(),under(air)))continue;
            if(air.equals(last))back=air;
            else if(random.nextInt(++seen)==0)first=air;
        }
        return first==null?back:first;
    }
    @Override void moveThroughTrees(ServerLevel level) {
        if(anchor!=null&&(!ceiling(level,anchor)||distanceToSqr(under(anchor))>1.46))releaseTree();
        if(anchor==null) {
            var air=blockPosition();
            if(!ceiling(level,air)) {
                var wall=trunk(air);
                if(wall!=null&&room(air.above())&&wood(level,air.above().relative(wall))) {
                    face(Vec3.atCenterOf(air.relative(wall)).subtract(position()));
                    pose(CLING,new Vec3(0,.046,0));
                } else {
                    pose(FREE,Vec3.ZERO);
                    if(onGround()&&tickCount%60==1) {
                        for(var p:BlockPos.withinManhattan(air,6)) {
                            if(p.getY()!=air.getY()||!room(p)||trunk(p)==null)continue;
                            if(navigation.moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,.92))break;
                        }
                    }
                }
                return;
            }
            anchor=air;
            wait=22+random.nextInt(26);
        }
        if(goal==null) {
            var rest=under(anchor);
            if(!approach(rest,SETTLE_SPEED,hangPose(level,rest))||--wait>0)return;
            goal=next(anchor);
            if(goal==null) {wait=80;return;}
            entityData.set(LEAD,!rightHand());
            step=0;
        }
        if(!ceiling(level,goal)) {
            if(distanceToSqr(under(anchor))>.49)releaseTree();
            else {goal=null;wait=40;}
            return;
        }
        step++;
        Vec3 to=under(goal);
        face(to.subtract(position()));
        if(step<=19) {
            pose(REACH,Vec3.ZERO);
            if(step==18)playSound(BigFaunaCall.THREE_TOED_SLOTH_GRIP.event(),.17F,1);
        } else if(approach(to,.021,step<40?REACH:HANG)) {
            last=anchor;anchor=goal;goal=null;
            wait=18+random.nextInt(47);
        }
    }
}
