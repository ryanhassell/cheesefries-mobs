package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** A downhill run between trees. Reaching another launch point costs a climb. */
public final class Colugo extends CanopyMob {
    private BlockPos destination,hold;
    private Direction side;
    private int delay=36,index,travel,latched;
    private static final int BROWSE_START=32,BROWSE_END=13;
    private BlockState leaves;
    private int nextBrowse;
    public Colugo(EntityType<? extends Colugo> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return canopyAttributes(8,.22);}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.MALAYAN_COLUGO_CHIRP.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.MALAYAN_COLUGO_SQUEAL.event();}
    @Override void releaseTree() {hold=destination=null;leaves=null;travel=index=latched=0;delay=35;}
    private Vec3 grip(BlockPos air,Direction wall) {
        return Vec3.atBottomCenterOf(air).add(wall.getStepX()*.22,0,wall.getStepZ()*.22);
    }
    // Sample once in the existing pre-glide pause. Stay upright on the bark throughout.
    private int trunkPose(ServerLevel level,Vec3 grip) {
        if(leaves==null&&(delay!=BROWSE_START||tickCount<nextBrowse))return CLING;
        if(!level.isDarkOutside()||onGround()||hurtTime>0||isOnFire()||distanceToSqr(grip)>.058*.058||!room(hold)) {
            leaves=null;
            return CLING;
        }
        var leaf=level.getBlockState(hold.above());
        if(leaves==null) {
            if(!(leaf.is(Blocks.JUNGLE_LEAVES)||leaf.is(Blocks.OAK_LEAVES))||!leaf.getFluidState().isEmpty())return CLING;
            leaves=leaf;
            nextBrowse=tickCount+320;
        } else if(leaf!=leaves) {
            leaves=null;
            return CLING;
        }
        if(delay==BROWSE_END) {
            leaves=null;
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,leaf),
                    getX(),getY()+.96,getZ(),2,.05,.02,.05,.01);
        }
        return BROWSE;
    }
    private void search() {
        // Visit every column in a 37-square neighbourhood once, in a dispersed order.
        for(int i=0;i<18;i++) {
            int sample=(index++*487)%1369;
            int dx=sample%37-18,dz=sample/37-18;
            int square=dx*dx+dz*dz;
            if(square<36||square>324)continue;
            int drop=Math.max(2,(int)Math.sqrt(square)/4);
            var log=blockPosition().offset(dx,-drop,dz);
            if(!wood(level(),log)||!wood(level(),log.above()))continue;
            var normal=Direction.getApproximateNearest(dx,0,dz);
            var air=log.relative(normal.getOpposite());
            if(!room(air)||!room(air.above())||!corridor(position(),grip(air,normal)))continue;
            destination=air;
            side=normal;
            travel=0;
            hold=null;
            playSound(BigFaunaCall.MALAYAN_COLUGO_GLIDE.event(),.22F,1);
            return;
        }
        if(index>=1369) {index=0;delay=75;}
    }
    @Override void moveThroughTrees(ServerLevel level) {
        if(destination!=null) {
            if(++travel>125||!room(destination)||!wood(level,destination.relative(side))||horizontalCollision) {
                releaseTree();
                pose(FREE,Vec3.ZERO);
                return;
            }
            var target=grip(destination,side);
            double sq=distanceToSqr(target);
            if(approach(target,sq<1?.12:.29,sq<1.6?LAND:FLY)) {
                hold=destination;
                destination=null;
                latched=0;
                delay=75;
                index=0;
            }
            return;
        }
        var cell=blockPosition();
        var wall=trunk(cell);
        if(wall!=null) {
            if(hold==null||!wood(level,hold.relative(side))||distanceToSqr(grip(hold,side))>1.5) {
                hold=cell;
                leaves=null;
                side=wall;
                latched=0;
            }
            var target=grip(hold,side);
            boolean arrived=approach(target,.058,trunkPose(level,target));
            face(new Vec3(side.getStepX(),0,side.getStepZ()));
            if(!arrived)return;
            if(++latched>42&&room(hold.above())&&wood(level,hold.above().relative(side))) {
                hold=hold.above();
                return;
            }
        } else if(ceiling(level,cell)) {
            leaves=null;
            hold=null;
            pose(HANG,Vec3.ZERO);
        } else {
            leaves=null;
            hold=null;
            pose(FREE,Vec3.ZERO);
            if(onGround()&&tickCount%45==1)walkToTrunk(cell,7,1);
            return;
        }
        if(--delay<=0)search();
    }
}
