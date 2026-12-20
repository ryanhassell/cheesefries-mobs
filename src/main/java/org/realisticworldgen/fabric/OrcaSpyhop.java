package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A calf copies its own teacher's lookout between the second puff and the roll into a dive.
 * Both animals stay on their original BlowGoal clocks. Neither half is saved. */
final class OrcaSpyhop {
    static final int FIRST=46,LAST=54,LENGTH=25,DELAY=6,REST=1200;
    private final Orca self;
    private OrcaSpyhop partner;
    private int began,again;

    OrcaSpyhop(Orca self) {this.self=self;}
    boolean active() {return partner!=null;}
    private int clock() {return Math.round(self.blowGoal().progress()*Orca.UP);}
    private int elapsed() {return clock()-began;}

    private static float ease(float x) {
        float f=Math.clamp(x,0,1);
        return f*f*(3-2*f);
    }
    static float lift(int tick,int signedStart,boolean calf) {
        if(signedStart==0) return 0;
        int age=tick-Math.abs(signedStart)-(calf?DELAY:0);
        return Math.signum(signedStart)*ease(age/9F)*ease((19-age)/8F);
    }
    float brake() {
        if(!active()||self.working()!=Orca.Work.BLOW) return 0;
        int age=elapsed();
        return ease(age/5F)*ease((LENGTH-age)/5F);
    }

    private boolean calm() {
        return self.blowGoal().blowing()&&self.working()==Orca.Work.BLOW
                &&self.isAlive()&&!self.isNoAi()&&!self.isPassenger()&&!self.isVehicle()
                &&self.isInWater()&&self.getAirSupply()>=self.getMaxAirSupply()
                &&self.getScale()>=.9F&&self.getScale()<=1.1F
                &&self.hurtTime==0&&self.getLastHurtByMob()==null&&self.getTarget()==null;
    }
    private Vec3 heading() {return Vec3.directionFromRotation(0,self.yBodyRot);}
    private double side(Orca other) {
        var h=heading();
        return other.position().subtract(self.position()).dot(new Vec3(h.z,0,-h.x));
    }

    private boolean aligned(OrcaSpyhop other) {
        var a=self;
        var b=other.self;
        if(a.level()!=b.level()||a.isBaby()==b.isBaby()||a.distanceToSqr(b)>36) return false;
        if((a.isBaby()?a.teacher()!=b:b.teacher()!=a)||heading().dot(other.heading())<.86) return false;
        return Math.abs(side(b))>=2&&Math.abs(other.side(a))>=2;
    }

    // A rise can time out under ice. Check the real surface, room above the head
    // and the water swept by the tail, including the calf's actual scale.
    private boolean open() {
        var level=self.level();
        double size=self.getScale()*self.getAgeScale();
        double surface=self.getY()+self.getBbHeight()+Orca.SURFACED;
        int top=Mth.floor(surface+.5);
        double offset=surface-top;
        if(Math.abs(offset)>.42) return false;
        var forward=heading();
        var here=self.position();
        var sweep=new AABB(here.subtract(forward.scale(3.15*size)),here.add(forward.scale(2.5*size)))
                .inflate(2.15*size,0,2.15*size);
        var low=BlockPos.containing(sweep.minX,top-Math.ceil(5.75*size-offset),sweep.minZ);
        var high=BlockPos.containing(sweep.maxX,top+Math.ceil(3*size+offset)-1,sweep.maxZ);
        if(!level.hasChunksAt(low,high)) return false;
        for(var p:BlockPos.betweenClosed(low,high)) {
            var state=level.getBlockState(p);
            if(p.getY()>=top) {
                if(!state.isAir()) return false;
            } else if(!state.is(Blocks.WATER)||!state.getFluidState().isSource()) return false;
        }
        return true;
    }

    private boolean ready() {
        return !active()&&self.tickCount>=again&&calm()&&clock()>=FIRST&&clock()<=LAST;
    }
    void tick() {
        if(active()) {
            if(!calm()||!partner.calm()||!aligned(partner)||elapsed()>=LENGTH||elapsed()<0
                    ||Math.abs(elapsed()-partner.elapsed())>2||!open()) finish();
            return;
        }
        if(!self.isBaby()||!ready()||!(self.teacher() instanceof Orca cow)) return;
        var adult=cow.lookout();
        if(!adult.ready()||!aligned(adult)||!open()||!adult.open()) return;
        start(adult);
        adult.start(this);
    }
    private void start(OrcaSpyhop other) {
        partner=other;
        began=clock();
        again=self.tickCount+REST;
        self.lookoutStart(side(other.self)>0?began:-began);
    }
    void finish() {
        if(!active()) return;
        var other=partner;
        partner=null;
        self.lookoutStart(0);
        if(other.partner==this) {
            other.partner=null;
            other.self.lookoutStart(0);
        }
    }
}
