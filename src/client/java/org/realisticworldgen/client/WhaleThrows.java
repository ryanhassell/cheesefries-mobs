package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BubbleColumnUpParticleOptions;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.realisticworldgen.fabric.AtmosphereContent;
import org.realisticworldgen.fabric.Whale;
import java.util.ArrayList;
import java.util.List;

/** R378, R319. What a great whale throws: its spout, its breach, and the fluke going under.
 *
 *  THE SPOUT IS THE ANIMAL. R319 asks for "a visible spout that can be seen from far off" and it is the whole of what a
 *  player on a boat knows about a whale they cannot see, so this effect does two things no other animal's does. It
 *  finds whales ITSELF, out to {@link AirThrows#WHALE_FAR} -- the shared list of nearby things stops at 36 blocks and a
 *  spout at 36 blocks is a spout the player is already standing next to -- and it draws past the game's own
 *  thirty-two-block cull through {@link Air#draw}, which is the only way anything in this lane may. The list is
 *  refreshed every {@link AirThrows#SEARCH_EVERY} ticks; the whales' own counts are read every tick.
 *
 *  NOTHING IS TIMED HERE. Each throw hangs off the animal's own state:
 *  <ul>
 *  <li>THE SPOUT goes up on the tick {@link Whale#blows()} changes, which the server counts on the tick of the breath.
 *      It is shaped as a humpback's is, one bushy column ({@link AirThrows#HUMPBACK}), leaning with the wind, and it
 *      stands at the WATER'S OWN SURFACE over the blowhole -- R399's first rule -- or not at all: a whale breathing
 *      under ice, or one whose rise timed out below the surface, throws nothing.</li>
 *  <li>The breach splash follows the model’s upward arc and return to the water.</li>
 *  <li>THE FLUKE: on the tick the work turns from blowing to sounding, the model puts the flukes up, and water pours off
 *      their trailing edge -- R378's "a whale's fluke drags a curtain of water as it sounds" -- for as long as the tail
 *      is actually above the water, which is measured, not assumed; and when it has gone under, the flat slick a tail
 *      leaves, a fluke print, spreads where it went.</li>
 *  <li>A slow roll leaves a small ring only where the lifted paddle cuts back into open water.</li>
 *  </ul> */
final class WhaleThrows extends AnimalThrows {
    /** Half the span of the flukes on an adult. */
    static final double FLUKE_SPAN=2.4;
    /** How deep an animal can be and still be breathing at the surface: its back within this of the water's top. */
    static final double AT_SURFACE=1.0,NEAR_SURFACE=2.5;

    private static final byte SPOUT=0,LEAVE=1,CRASH=2,PADDLE=5;
    private record Throw(byte kind,double x,double z,double fx,double fz,double surface,double high,double rate) {}
    static final byte NONE=-1,CURTAIN=3,PRINT=4;
    static final class Watch {
        byte blows,work;
        boolean out;
        int fluke=-1;
        Plume release;
        WhaleFinWake wake;

        byte drain(boolean wet,double clearance,float size) {
            if(fluke<0) return NONE;
            if(wet&&clearance>.3*size) {
                if(fluke>=AirThrows.FLUKE_TICKS) return NONE;
                fluke++;
                return CURTAIN;
            }
            // The first few sounding frames are still submerged. Wait for the
            // tail to emerge before deciding it has gone back below the surface.
            if(fluke==0) return NONE;
            fluke=-1;
            return wet?PRINT:NONE;
        }
    }

    // Freeze the origin when the air leaves the animal. The arc can then rise
    // behind a moving whale without following its turn or the eventual lunge.
    static final class Plume {
        final Vec3 origin,forward;
        final int started;
        float phase;

        Plume(Vec3 origin,Vec3 forward,int started) {
            this.origin=origin;
            this.forward=forward;
            this.started=started;
        }

        Vec3 column(double side,double rise) {
            double angle=1.12*side;
            double along=(.35+2.8*(1-Math.cos(angle)))*rise;
            double across=2.8*Math.sin(angle)*rise;
            return origin.add(forward.scale(along)).add(forward.z*across,0,-forward.x*across);
        }

        static boolean open(LevelReader level,Vec3 point,double surface) {
            if(!Double.isFinite(surface)||surface<point.y+3||surface>point.y+24) return false;
            int top=(int)Math.ceil(surface)-1;
            var p=new BlockPos.MutableBlockPos();
            if(!level.hasChunkAt(p.set(point.x,top,point.z))) return false;
            for(int y=(int)Math.floor(point.y);y<=top;y++)
                if(!level.getBlockState(p.setY(y)).is(Blocks.WATER)) return false;
            return level.getBlockState(p.setY(top+1)).isAir();
        }

        void emit(Air.State s,int count) {
            for(int i=0;i<count;i++) {
                double rise=Math.clamp((phase-.14*s.random.nextDouble())/.85,0,1);
                double side=2*(i+s.random.nextDouble())/count-1;
                var base=column(side,rise);
                var block=BlockPos.containing(base);
                if(!s.level.hasChunkAt(block)) continue;
                double surface=s.waterSurface(block.getX(),block.getZ());
                if(!open(s.level,base,surface)) continue;
                double y=base.y+(surface-.18-base.y)*rise;
                if(!Air.inSight(s,base.x,y,base.z)) continue;
                if(i==0&&rise>=1)
                    Air.draw(s,AtmosphereContent.RIPPLE,base.x,surface+.01,base.z,0,.65,0);
                else Air.draw(s,BubbleColumnUpParticleOptions.HALF_POP,base.x,y,base.z,0,.25,0);
            }
        }
    }

    // The baked head already includes the age scale. Apply the independent
    // entity scale exactly once before rotating into the whale's body frame.
    static Vec3 ventPosition(Vec3 feet,double fx,double fz,float scale,Vector3f vent) {
        return feet.add((fz*vent.x-fx*vent.z)*scale,(1.501-vent.y)*scale,(-fx*vent.x-fz*vent.z)*scale);
    }

    @FunctionalInterface interface Surface {double at(int x,int z);}
    record Blow(double surface,double from) {}
    static Blow exposed(LevelReader level,Surface water,Vec3 vent,double top) {
        var column=BlockPos.containing(vent);
        int x=column.getX(),z=column.getZ();
        if(!level.hasChunk(x>>4,z>>4)) return null;
        double surface=water.at(x,z);
        if(!Double.isFinite(surface)||top<surface-AT_SURFACE||vent.y<surface-AT_SURFACE) return null;
        // A waterlogged lid can report fluid at the top of the column.
        var cap=new BlockPos(x,(int)Math.ceil(surface)-1,z);
        if(!level.getBlockState(cap).is(Blocks.WATER)||!level.getBlockState(cap.above()).isAir()) return null;
        return new Blow(surface,Math.max(surface+.15,vent.y));
    }

    // One scratch rig for the spout, fluke curtain and first frame of a release.
    // Never read a renderer's mutable pose from the game tick.
    private WhaleModel sounding;
    private final WhaleRenderState motion=new WhaleRenderState();
    private final PoseStack stack=new PoseStack();
    private final Vector3f left=new Vector3f(),right=new Vector3f();

    private final List<Whale> whales=new ArrayList<>();
    private final Int2ObjectOpenHashMap<Watch> watched=new Int2ObjectOpenHashMap<>();
    private final List<Throw> throwing=new ArrayList<>();
    private final List<Plume> plumes=new ArrayList<>();
    private static final int BUBBLES=4;
    private int search;
    private double total;

    @Override public String name() {return "whale throws";}
    @Override public double cap() {return AirThrows.WHALE_CAP;}

    @Override void forget() {
        whales.clear();watched.clear();throwing.clear();plumes.clear();search=0;total=0;
    }

    @Override double survey(Air.State s) {
        throwing.clear();plumes.clear();total=0;
        if(s.level==null)return 0;
        if(--search<=0) {
            search=AirThrows.SEARCH_EVERY;
            whales.clear();
            double far=AirThrows.WHALE_FAR;
            whales.addAll(s.level.getEntitiesOfClass(Whale.class,new AABB(s.x-far,s.y-96,s.z-far,s.x+far,s.y+64,s.z+far)));
            if(whales.isEmpty()) watched.clear();
        }
        for(var whale:whales) {
            if(whale.isRemoved()) continue;
            var was=watched.get(whale.getId());
            var action=whale.working();
            byte blows=whale.blows(),work=(byte)action.ordinal();
            boolean out=(action==Whale.Work.BREACH||was!=null&&was.out)
                    &&WhaleModel.breachRise(action,whale.visualPhase(1),whale.release(1))>.5F;
            if(was==null) {
                // The first sighting is not a breath.
                was=new Watch();was.blows=blows;was.work=work;was.out=out;
                watched.put(whale.getId(),was);
                continue;
            }
            float size=whale.getScale()*whale.getAgeScale();
            double yaw=Math.toRadians(whale.yBodyRot),fx=-Math.sin(yaw),fz=Math.cos(yaw);
            double top=whale.getY()+whale.getBbHeight();
            boolean blowing=blows!=was.blows;
            if(out!=was.out) {
                double surface=s.waterSurface(whale.getBlockX(),whale.getBlockZ());
                if(surface>Air.DRY&&top>=surface-NEAR_SURFACE)
                    add(new Throw(out?LEAVE:CRASH,whale.getX(),whale.getZ(),fx,fz,surface,0,
                            out?AirThrows.BREACH_OUT:AirThrows.BREACH_IN));
            }
            if(work!=(byte)Whale.Work.SOUND.ordinal()) was.fluke=-1;
            else if(was.work==(byte)Whale.Work.BLOW.ordinal()) was.fluke=0;
            boolean net=work==(byte)Whale.Work.BUBBLES.ordinal()&&s.distanceSqr(whale.getX(),whale.getY(),whale.getZ())<56*56;
            if(!net) was.release=null;
            boolean start=net&&was.release==null&&whale.phase()<=.15F;
            boolean roll=action==Whale.Work.ROLL&&WhaleFinWake.tracking(action,
                    whale.isAlive()&&whale.isInWater()&&!whale.isNoAi(),whale.hurtTime,
                    s.distanceSqr(whale.getX(),whale.getY(),whale.getZ()));
            if(!roll)was.wake=null;
            else if(was.wake==null||!was.wake.owner.equals(whale.getUUID()))was.wake=new WhaleFinWake(whale.getUUID());
            boolean paddle=roll&&!was.wake.done();
            if(was.fluke>=0||start||blowing||paddle) {
                if(sounding==null) sounding=new WhaleModel(WhaleModel.createBodyLayer().bakeRoot());
                WhaleRenderer.copyMotion(whale,motion,1);
                motion.scale=whale.getScale();
                motion.ageScale=whale.getAgeScale();
                motion.boundingBoxHeight=whale.getBbHeight();
                sounding.setupAnim(motion);
            }
            if(paddle) {
                sounding.rollingTip(stack,right);
                var tip=ventPosition(whale.position(),fx,fz,motion.scale,right);
                var cut=was.wake.step(s.level,s::waterSurface,tip,size,whale.tickCount,motion.phase);
                if(cut!=null) add(new Throw(PADDLE,cut.x,cut.z,fx,fz,cut.y,size,4));
            }
            if(blowing||start) {
                sounding.vent(stack,left);
                var vent=ventPosition(whale.position(),fx,fz,motion.scale,left);
                if(blowing) {
                    var blow=exposed(s.level,s::waterSurface,vent,top);
                    if(blow!=null) add(new Throw(SPOUT,vent.x,vent.z,fx,fz,blow.surface(),blow.from(),
                            AirThrows.HUMPBACK.particles()));
                }
                if(start) was.release=new Plume(vent,new Vec3(fx,0,fz),whale.tickCount);
            }
            if(was.release!=null&&whale.tickCount-was.release.started<40) {
                was.release.phase=whale.phase();
                plumes.add(was.release);
                total+=BUBBLES;
            }
            if(was.fluke>=0) {
                sounding.flukeEdges(stack,left,right);
                double across=(left.x+right.x)*.5*motion.scale;
                double aft=(left.z+right.z)*.5*motion.scale;
                double tx=whale.getX()+fz*across-fx*aft,tz=whale.getZ()-fx*across-fz*aft;
                double surface=s.waterSurface((int)Math.floor(tx),(int)Math.floor(tz));
                double up=whale.getY()+(1.501-(left.y+right.y)*.5)*motion.scale-surface;
                byte drain=was.drain(surface>Air.DRY,up,size);
                if(drain==CURTAIN) {
                    // The sample points are three blocks apart on a level adult.
                    // Rotate the particle strip with the bent stock and shorten it on a bank.
                    double dx=(left.x-right.x)*motion.scale/3,dz=(left.z-right.z)*motion.scale/3;
                    add(new Throw(CURTAIN,tx,tz,fx*dx+fz*dz,fz*dx-fx*dz,surface,up,AirThrows.CURTAIN));
                } else if(drain==PRINT) add(new Throw(PRINT,tx,tz,fx,fz,surface,0,AirThrows.PRINT));
            }
            was.blows=blows;was.work=work;was.out=out;
        }
        if(watched.size()>48&&throwing.isEmpty()) watched.clear();
        return total;
    }
    private void add(Throw thrown) {throwing.add(thrown);total+=thrown.rate();}

    @Override public void emit(Air.State s,double share) {
        if(share<=0||total<=0) return;
        for(var plume:plumes) plume.emit(s,Math.min(BUBBLES,Air.count(s,share*BUBBLES/total)));
        var random=s.random;
        for(var thrown:throwing) {
            int count=Air.count(s,share*thrown.rate()/total);
            switch(thrown.kind()) {
                case SPOUT->spout(s,thrown,count,AirThrows.HUMPBACK);
                case LEAVE->{
                    // The head end bursting up through the surface: water thrown up and outward, and the first white.
                    for(int i=0;i<count;i++) {
                        double along=2+random.nextDouble()*3.5,across=(random.nextDouble()-.5)*2.4;
                        double x=thrown.x()+thrown.fx()*along-thrown.fz()*across,z=thrown.z()+thrown.fz()*along+thrown.fx()*across;
                        double surface=s.waterSurface((int)Math.floor(x),(int)Math.floor(z));
                        if(surface<=Air.DRY||!Air.inSight(s,x,surface,z)) continue;
                        if(i%4==0) Air.draw(s,AtmosphereContent.BLOW,x,surface+.2,z,
                                (random.nextDouble()-.5)*.06,.05+random.nextDouble()*.07,(random.nextDouble()-.5)*.06);
                        else if(i%7==1) Air.draw(s,AtmosphereContent.RIPPLE,x,surface+.01,z,0,.9,0);
                        else Air.draw(s,ParticleTypes.SPLASH,x,surface,z,
                                -thrown.fz()*across*.08,.35+random.nextDouble()*.25,thrown.fx()*across*.08);
                    }
                }
                case CRASH->{
                    // Thirty tonnes coming down on its back: white the whole length of the animal, foam, and rings.
                    for(int i=0;i<count;i++) {
                        double along=(random.nextDouble()-.5)*11,across=(random.nextDouble()-.5)*3.6;
                        double x=thrown.x()+thrown.fx()*along-thrown.fz()*across,z=thrown.z()+thrown.fz()*along+thrown.fx()*across;
                        double surface=s.waterSurface((int)Math.floor(x),(int)Math.floor(z));
                        if(surface<=Air.DRY||!Air.inSight(s,x,surface,z)) continue;
                        double outX=-thrown.fz()*Math.signum(across),outZ=thrown.fx()*Math.signum(across);
                        switch(i%10) {
                            case 0,4,7->Air.draw(s,AtmosphereContent.BLOW,x,surface+.2,z,
                                    outX*.03,.06+random.nextDouble()*.05,outZ*.03);
                            case 1,5->Air.draw(s,AtmosphereContent.SEA_FOAM,x,surface+.05,z,
                                    outX*(.06+random.nextDouble()*.06),.02+random.nextDouble()*.04,outZ*(.06+random.nextDouble()*.06));
                            case 9->Air.draw(s,AtmosphereContent.RIPPLE,x,surface+.01,z,0,1,0);
                            default->Air.draw(s,ParticleTypes.SPLASH,x,surface,z,
                                    outX*(.10+random.nextDouble()*.14),.40+random.nextDouble()*.30,outZ*(.10+random.nextDouble()*.14));
                        }
                    }
                }
                case PADDLE->{
                    double x=thrown.x(),y=thrown.surface(),z=thrown.z();
                    if(count<1||!Air.inSight(s,x,y,z))break;
                    Air.draw(s,AtmosphereContent.RIPPLE,x,y+.01,z,0,.85*thrown.high(),0);
                    for(int i=1;i<Math.min(4,count);i++)
                        Air.draw(s,ParticleTypes.SPLASH,x,y+.02,z,
                                (random.nextDouble()-.5)*.08,.04+.06*random.nextDouble(),(random.nextDouble()-.5)*.08);
                }
                case CURTAIN->{
                    // Water pouring off the trailing edge of the flukes, the width of both lobes, falling back.
                    for(int i=0;i<count;i++) {
                        double across=(random.nextDouble()-.5)*2*FLUKE_SPAN;
                        double x=thrown.x()-thrown.fz()*across,z=thrown.z()+thrown.fx()*across;
                        double y=thrown.surface()+thrown.high()*(.45+random.nextDouble()*.55);
                        if(!s.wet((int)Math.floor(x),(int)Math.floor(z))||!Air.inSight(s,x,y,z)) continue;
                        if(random.nextInt(3)==0) Air.draw(s,AtmosphereContent.RAIN_STREAK,x,y,z,0,-.11,0);
                        else Air.draw(s,ParticleTypes.SPLASH,x,y,z,-thrown.fx()*.04,-.02,-thrown.fz()*.04);
                    }
                }
                default->{
                    // The fluke print: the slick a tail leaves where it went under, and a little foam on it.
                    for(int i=0;i<count;i++) {
                        if(!Air.inSight(s,thrown.x(),thrown.surface(),thrown.z())) break;
                        if(i==0) Air.draw(s,AtmosphereContent.RIPPLE,thrown.x(),thrown.surface()+.01,thrown.z(),0,1,0);
                        else Air.draw(s,AtmosphereContent.SEA_FOAM,thrown.x()+(random.nextDouble()-.5)*2,thrown.surface()+.04,
                                thrown.z()+(random.nextDouble()-.5)*2,0,.015,0);
                    }
                }
            }
        }
    }

    /** One blow, of either kind: the puffs {@link AirThrows#puff} places, from the blowhole, and a few drops falling
     *  back round its foot. Thinned by the budget as puffs, never as height: a squeezed blow is a thinner column of the
     *  same shape, not a shorter one. Shared with {@link OrcaThrows}. */
    static void spout(Air.State s,double bx,double from,double bz,int count,AirThrows.Blow blow) {
        var random=s.random;
        if(!Air.inSight(s,bx,from+blow.height()*.5,bz)) return;
        int drops=(int)Math.round(count*blow.drops()/(double)blow.particles());
        for(int i=0;i<count;i++) {
            if(i<drops) {
                Air.draw(s,ParticleTypes.SPLASH,bx+(random.nextDouble()-.5)*.5,from,bz+(random.nextDouble()-.5)*.5,
                        (random.nextDouble()-.5)*.20,.22+random.nextDouble()*.20,(random.nextDouble()-.5)*.20);
                continue;
            }
            var puff=AirThrows.puff(blow,random.nextDouble(),random.nextDouble(),random.nextDouble(),s.windX,s.windZ);
            Air.draw(s,AtmosphereContent.BLOW,bx+(random.nextDouble()-.5)*blow.base(),from,bz+(random.nextDouble()-.5)*blow.base(),
                    puff[0],puff[1],puff[2]);
        }
    }
    private static void spout(Air.State s,Throw thrown,int count,AirThrows.Blow blow) {
        spout(s,thrown.x(),thrown.high(),thrown.z(),count,blow);
    }
}
