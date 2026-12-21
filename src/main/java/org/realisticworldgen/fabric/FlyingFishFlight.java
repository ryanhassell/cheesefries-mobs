package org.realisticworldgen.fabric;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static org.realisticworldgen.fabric.FlyingFish.*;

/** R348. The tail drives the fish up through water with folded wings.
 * The glide and its distance budget start only when the fish clears it. */
final class FlyingFishFlight {
    static final int DEPTH=6;
    static final double GLIDE_UP=.15;
    private final Vec3 heading;
    private final double reach;
    private final Predicate<Vec3> clearOfBoats;
    private boolean lead;
    private int rising,ticks,kicks;
    private double distance;
    private boolean flying;

    FlyingFishFlight(double x,double z,double reach,boolean lead,Predicate<Vec3> clearOfBoats) {
        heading=new Vec3(x,0,z).normalize();
        this.reach=reach;
        this.lead=lead;
        this.clearOfBoats=clearOfBoats;
    }

    boolean airborne() {return flying;}
    boolean leadsSchool() {return lead;}
    // Two neighbours can see the same boat during the run-up. The first
    // one out wakes the school and the other finishes its own rise quietly.
    void joinSchool() {if(!flying) lead=false;}
    double flown() {return distance;}

    // Motion for this tick and the velocity left for the next one differ on
    // contact. Finish the downward stroke before the tail kicks the fish up.
    record Step(Vec3 motion,Vec3 velocity,Vec3 splash) {
        Step(Vec3 motion) {this(motion,motion,null);}
    }

    Step next(LevelReader sea,Vec3 at,Vec3 velocity,boolean wet,float scale) {
        return next(sea,at,velocity,wet,scale,null);
    }

    Step next(LevelReader sea,Vec3 at,Vec3 velocity,boolean wet,float scale,Vec3 deck) {
        if(!flying) {
            if(++rising>Math.ceil(DEPTH/UP)+4||heading.lengthSqr()<.99) return null;
            var ahead=at.add(heading.scale(wet?SPEED*.5:0));
            if(!loaded(sea,at,ahead,scale)) return null;
            double top=surface(sea,ahead,DEPTH);
            if(!Double.isFinite(top)||top-at.y>DEPTH||at.y>top+SCULL_HEIGHT) return null;
            if(wet) {
                double climb=Math.min(UP,top+SCULL_GAP*scale-at.y);
                // The fluid state may still describe the previous move.
                if(climb<=0) return new Step(Vec3.ZERO);
                return new Step(heading.scale(SPEED*.5).add(0,climb,0));
            }
            // The fluid check uses a slightly contracted entity box.
            if(at.y<top-.002) return null;
            flying=true;
            velocity=heading.scale(SPEED).add(0,deck==null?GLIDE_UP:FlyingFishLantern.lift(at,deck),0);
        } else if(wet) return null;

        var flat=velocity.multiply(KEEP,0,KEEP);
        double speed=flat.length();
        if(speed<.01||speed>SPEED*2) return null;
        double fall=velocity.y-SINK;
        // Allow a few ticks to come down before the far end of the glide.
        boolean spent=++ticks>FLIGHT_MAX||distance+speed>=reach||distance+speed*4>=REACH_MAX;
        if(!loaded(sea,at,at.add(flat.scale(SCULL_SPEED)),scale)) return null;
        if(!spent&&kicks<SCULLS&&fall<0) {
            var tip=contact(sea,at,flat,fall,scale);
            if(tip!=null&&clearOfBoats.test(tip)) {
                kicks++;
                var push=flat.scale(SCULL_SPEED);
                distance+=push.length();
                return new Step(push.add(0,tip.y+SCULL_GAP*scale-at.y,0),push.add(0,SCULL_LIFT,0),tip);
            }
        }
        distance+=speed;
        return new Step(flat.add(0,spent?fall-SINK*3:fall,0));
    }

    private static Vec3 contact(LevelReader sea,Vec3 at,Vec3 flat,double fall,float scale) {
        var end=at.add(flat.scale(SCULL_SPEED));
        var tail=end.subtract(flat.normalize().scale(SCULL_AFT*scale));
        double water=surface(sea,tail,0);
        double gap=at.y-water;
        if(!Double.isFinite(water)||gap<SCULL_GAP*scale-1e-6||gap>SCULL_HEIGHT*scale
                ||gap+fall>SCULL_GAP*scale) return null;
        // The tail dipping off a ledge cannot push the body across dry land.
        if(surface(sea,end,0)!=water) return null;
        return new Vec3(tail.x,water,tail.z);
    }

    private static boolean loaded(LevelReader sea,Vec3 from,Vec3 to,float scale) {
        double r=.18*scale;
        int maxX=Mth.floor(Math.max(from.x,to.x)+r)>>4,maxZ=Mth.floor(Math.max(from.z,to.z)+r)>>4;
        for(int x=Mth.floor(Math.min(from.x,to.x)-r)>>4;x<=maxX;x++)
            for(int z=Mth.floor(Math.min(from.z,to.z)-r)>>4;z<=maxZ;z++)
                if(!sea.hasChunk(x,z)) return false;
        return true;
    }

    // Short, loaded column only. The surface is the fluid's own top face.
    // Ice, a waterlogged block or a low ceiling cannot launch a school.
    static double surface(LevelReader sea,Vec3 at,int up) {
        var p=new BlockPos.MutableBlockPos().set(at.x,at.y,at.z);
        if(!sea.hasChunk(p.getX()>>4,p.getZ()>>4)) return Double.NaN;
        int last=p.getY()+up;
        if(sea.getBlockState(p).isAir()) p.move(0,-1,0);
        while(p.getY()<=last) {
            var state=sea.getBlockState(p);
            if(!state.is(Blocks.WATER)) return Double.NaN;
            var above=sea.getBlockState(p.above());
            if(!above.is(Blocks.WATER)) {
                if(!above.isAir()||!sea.getBlockState(p.above(2)).isAir()) return Double.NaN;
                return p.getY()+(double)state.getFluidState().getOwnHeight();
            }
            p.move(0,1,0);
        }
        return Double.NaN;
    }
}
