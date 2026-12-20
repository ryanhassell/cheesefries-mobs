package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static org.realisticworldgen.fabric.Orca.Work;

/** R215/R333. One paddle trails back as a cruising orca skims the edge of a kelp bed.
 * The normal work byte carries the side. No steering, block changes or saved target. */
final class OrcaKelpBrush {
    static final int CHECK=5,LENGTH=16,REST=300;
    private int next,until;

    Work tick(Orca orca) {
        if(orca.tickCount>=until&&orca.tickCount<next) return Work.CRUISE;
        var breath=orca.blowGoal();
        boolean clear=orca.isAlive()&&orca.isUnderWater()&&!orca.isNoAi()&&!orca.isPassenger()&&!orca.isVehicle()
                &&orca.hurtTime==0&&orca.getTarget()==null&&orca.getLastHurtByMob()==null
                &&Math.abs(orca.getXRot())<=12&&Math.abs(Mth.wrapDegrees(orca.yBodyRot-orca.yBodyRotO))<=3;
        boolean needsAir=breath==null||breath.canUse()||orca.getAirSupply()<orca.getMaxAirSupply();
        return step(orca.level(),orca.tickCount,orca.working(),clear,needsAir,orca.position(),
                orca.yBodyRot,orca.getDeltaMovement(),orca.getScale()*orca.getAgeScale());
    }

    static float ease(float current,Work work) {
        float side=work==Work.KELP_LEFT?1:work==Work.KELP_RIGHT?-1:0;
        return Mth.approach(current,side,work==Work.CRUISE?.125F:side==0?.25F:.18F);
    }

    Work step(LevelReader water,int now,Work work,boolean clear,boolean breathDue,
              Vec3 feet,float yaw,Vec3 velocity,float size) {
        boolean start=work==Work.CRUISE;
        if(start) {
            if(now<next) return Work.CRUISE;
            next=now+CHECK;
        } else if(now>=until||work!=Work.KELP_LEFT&&work!=Work.KELP_RIGHT) return Work.CRUISE;
        if(!clear||breathDue||size<.45F||size>1.1F) return Work.CRUISE;
        var f=Vec3.directionFromRotation(0,yaw);
        double ahead=velocity.dot(f);
        if(ahead<.045||ahead>.26||Math.abs(velocity.y)>.05
                ||Math.abs(velocity.x*f.z-velocity.z*f.x)>.045) return Work.CRUISE;

        // A single loaded rectangle encloses both paddles, even on a diagonal.
        double reach=1.8*size;
        if(!water.hasChunksAt(Mth.floor(feet.x-reach),Mth.floor(feet.z-reach),
                Mth.floor(feet.x+reach),Mth.floor(feet.z+reach))) return Work.CRUISE;
        boolean left=touches(water,feet,f,size,1,!start);
        boolean right=touches(water,feet,f,size,-1,!start);
        if(left==right) return Work.CRUISE;
        // Reject a frond beyond a solid bank or through an air pocket.
        double across=(left?.8:-.8)*size;
        var root=feet.add(f.scale(size)).add(f.z*across,.3*size,-f.x*across);
        var shoulder=water.getBlockState(BlockPos.containing(root));
        if(!shoulder.is(Blocks.WATER)&&!shoulder.is(Blocks.KELP)&&!shoulder.is(Blocks.KELP_PLANT)) return Work.CRUISE;
        Work side=left?Work.KELP_LEFT:Work.KELP_RIGHT;
        if(!start) return side==work?side:Work.CRUISE;
        until=now+LENGTH;
        next=now+REST;
        return side;
    }

    // Halfway down the outer paddle on the baked rig, in blocks. As the
    // shoulder sweeps back the contact follows the trailing edge.
    private static boolean touches(LevelReader water,Vec3 feet,Vec3 f,float size,int side,boolean trailing) {
        var tip=feet.add(f.z*side*1.35*size,-.1*size,-f.x*side*1.35*size);
        return kelp(water,tip.add(f.scale(.95*size)))||trailing&&kelp(water,tip.add(f.scale(.25*size)));
    }

    private static boolean kelp(LevelReader water,Vec3 point) {
        var state=water.getBlockState(BlockPos.containing(point));
        return state.is(Blocks.KELP)||state.is(Blocks.KELP_PLANT);
    }
}
