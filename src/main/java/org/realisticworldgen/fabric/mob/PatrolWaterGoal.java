package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/** MORE FAUNA MF-G0d (design/more-fauna/G0.md card MF-G0d, RUN3.md 4). A SWIMMER TETHERED TO A HOME AREA: the reef manta's
 *  cruise over the coral and the reef shark's patrol, written once because two lanes build them at the same time.
 *
 *  <ul>
 *  <li>LEGS. Each leg goes to a cell of the home area picked through {@link LooseSpots#inArea} with the CALLER's claim kind and
 *      capacity (the animals pass {@code PATROL}, 2), so twelve swimmers do not share a leg's end. The point is a height band over
 *      the bed (or, in water {@link Patrol#finOutDepth} deep or less, the back held {@link #UNIT} under the surface: the fin
 *      out), jittered, and refused unless a {@link Patrol#ring} clearance ring of water is open at that height (the manta's
 *      3-block wings).</li>
 *  <li>STATIONS. One leg in {@link Patrol#stationOneIn} ends over a block the caller names (coral), claimed with its own kind
 *      and capacity ({@code STATION}, 1) and held {@link Patrol#holdMin}..{@link Patrol#holdMax} ticks.</li>
 *  <li>THE CURIOUS PASS. When a leg is picked, a swimming player in reach is looked for with one box query, at most once in
 *      {@link Patrol#curiousEvery} ticks; one time in {@link Patrol#curiousOneIn} the next leg(s) end on a ring
 *      {@link Patrol#ringMin}..{@link Patrol#ringMax} from the player, never under {@link Patrol#never}, and a rest follows.</li>
 *  <li>THE BOLT. Hurt, the next leg is {@link Patrol#boltMin}..{@link Patrol#boltMax} blocks straight away from the attacker at
 *      {@link Patrol#boltSpeed} times cruise; then the patrol resumes.</li>
 *  </ul>
 *
 *  <p>Everything that decides is pure over {@link Sea} and {@link World} ({@link Run}), so {@code PatrolWaterGoalTests} drives it
 *  on a fake sea; the goal below only wires a live mob to it and steers by {@code setWantedPosition} (open-water swimmers do not
 *  path-find). Cheap: one box query at most every 40 ticks, a ring of nine reads per candidate point at a pick. */
public final class PatrolWaterGoal extends Goal {
    /** One studio unit, a sixteenth of a block. */
    public static final double UNIT=1.0/16;
    /** Arrival, in blocks. */
    public static final double ARRIVED=1.2;
    /** The longest a bolt leg lasts, ticks. */
    public static final int BOLT_TICKS=160;

    /** Every number of a patrol. The animals build one with {@link #of} and the withers. */
    public record Patrol(byte kind,int capacity,double radius,double legMin,double legMax,int legTicksMin,int legTicksMax,
                         int minDepth,double bandMin,double bandMax,double jitter,int ring,
                         byte stationKind,int stationCapacity,int stationOneIn,int stationReach,double stationAbove,int holdMin,int holdMax,
                         double curiousReach,int curiousEvery,int curiousOneIn,double ringMin,double ringMax,double never,int circlePoints,
                         int curiousRest,boolean swimmersOnly,int finOutDepth,double finOutUnder,
                         double boltMin,double boltMax,double boltSpeed,double cruise) {
        /** A patrol tethered to {@code radius} of home, claiming legs at {@code kind}/{@code capacity}; legs 6 to 20 blocks long,
         *  100 to 200 ticks, 1 to 3 over the bed, water at least 2 deep, no clearance ring, no stations, the curious pass off. */
        public static Patrol of(byte kind,int capacity,double radius) {
            return new Patrol(kind,capacity,radius,6,20,100,200,2,1,3,1.5,0,
                    (byte)0,1,0,12,2,200,400,
                    16,40,0,4,6,3,1,0,true,3,UNIT,
                    16,24,2.5,1);
        }
        /** The legs' length and the band over the bed. */
        public Patrol legs(double min,double max,double bandMin,double bandMax) {
            return new Patrol(kind,capacity,radius,min,max,legTicksMin,legTicksMax,minDepth,bandMin,bandMax,jitter,ring,
                    stationKind,stationCapacity,stationOneIn,stationReach,stationAbove,holdMin,holdMax,
                    curiousReach,curiousEvery,curiousOneIn,ringMin,ringMax,never,circlePoints,curiousRest,swimmersOnly,finOutDepth,finOutUnder,
                    boltMin,boltMax,boltSpeed,cruise);
        }
        /** A clearance ring of {@code half} cells each side (2 is 5 x 5), read at nine places. */
        public Patrol clearance(int half) {
            return new Patrol(kind,capacity,radius,legMin,legMax,legTicksMin,legTicksMax,minDepth,bandMin,bandMax,jitter,half,
                    stationKind,stationCapacity,stationOneIn,stationReach,stationAbove,holdMin,holdMax,
                    curiousReach,curiousEvery,curiousOneIn,ringMin,ringMax,never,circlePoints,curiousRest,swimmersOnly,finOutDepth,finOutUnder,
                    boltMin,boltMax,boltSpeed,cruise);
        }
        /** One leg in {@code oneIn} ends over a station block within {@code reach}, held {@link #holdMin}..{@link #holdMax}. */
        public Patrol stations(byte stationKind,int stationCapacity,int oneIn,int reach) {
            return new Patrol(kind,capacity,radius,legMin,legMax,legTicksMin,legTicksMax,minDepth,bandMin,bandMax,jitter,ring,
                    stationKind,stationCapacity,oneIn,reach,stationAbove,holdMin,holdMax,
                    curiousReach,curiousEvery,curiousOneIn,ringMin,ringMax,never,circlePoints,curiousRest,swimmersOnly,finOutDepth,finOutUnder,
                    boltMin,boltMax,boltSpeed,cruise);
        }
        /** The curious pass: look within {@code reach}, one time in {@code oneIn} take {@code points} claimed points on the ring,
         *  and rest {@code rest} ticks after. */
        public Patrol curious(double reach,int oneIn,int points,int rest) {
            return new Patrol(kind,capacity,radius,legMin,legMax,legTicksMin,legTicksMax,minDepth,bandMin,bandMax,jitter,ring,
                    stationKind,stationCapacity,stationOneIn,stationReach,stationAbove,holdMin,holdMax,
                    reach,curiousEvery,oneIn,ringMin,ringMax,never,points,rest,swimmersOnly,finOutDepth,finOutUnder,
                    boltMin,boltMax,boltSpeed,cruise);
        }
        /** The hold, in ticks, of one station. */
        public int hold(RandomSource random) {return holdMin+(holdMax>holdMin?random.nextInt(holdMax-holdMin+1):0);}
    }

    // ---------------------------------------------------------------- the water as the rules see it

    /** The water around a swimmer. Only {@link #water} is needed; the column reads default over it. */
    public interface Sea {
        /** A water cell. */
        boolean water(int x,int y,int z);
        /** The surface height of the column whose top water cell is {@code topCell} (the cell's y plus the fluid's height). */
        default double surface(int x,int topCell,int z) {return topCell+1;}
    }

    /** One column of water: the bed's top (the y of the first solid cell under it) and the surface height. */
    public record Column(int bed,int top,double surface) {
        public double depth() {return surface-(bed+1);}
    }

    /** The water column at x,z that holds a water cell between {@code y+up} and {@code y-down}, or null. */
    public static Column column(Sea sea,int x,int y,int z,int up,int down) {
        int top=Integer.MIN_VALUE;
        for(int dy=up;dy>=-down;dy--) if(sea.water(x,y+dy,z)) {top=y+dy;break;}
        if(top==Integer.MIN_VALUE) return null;
        while(top-y<32&&sea.water(x,top+1,z)) top++;
        int bed=top;
        while(top-bed<80&&sea.water(x,bed,z)) bed--;
        return new Column(bed,top,sea.surface(x,top,z));
    }

    /** The y a swimmer's feet are sent to over {@code col}: in water {@code finOutDepth} deep or less, the back (the box top) held
     *  {@code under} below the surface -- the fin out -- and deeper, a height inside the band over the bed, kept under the surface. */
    public static double heightIn(Patrol p,Column col,double bbHeight,double bandFraction) {
        if(col.depth()<=p.finOutDepth()) return col.surface()-p.finOutUnder()-bbHeight;
        double y=col.bed()+1+p.bandMin()+(p.bandMax()-p.bandMin())*bandFraction;
        return Math.min(y,col.surface()-bbHeight-.3);
    }

    /** Nine reads of a ring of water {@code half} cells each side of x,z at the cell y (the corners, the edge middles and the
     *  centre of a 5 x 5 for {@code half} 2). True when every one is water; always true for {@code half} 0. */
    public static boolean ringClear(Sea sea,int x,int y,int z,int half) {
        if(half<=0) return true;
        for(int dx=-half;dx<=half;dx+=half) for(int dz=-half;dz<=half;dz+=half) if(!sea.water(x+dx,y,z+dz)) return false;
        return true;
    }

    /** The point of a leg ending in column x,z (near the home's height {@code y}): a deterministic height (the cell and the
     *  swimmer decide it, so the check and the arrival agree), jittered; null unless the water is deep enough and the ring is open. */
    public static Vec3 legPoint(Sea sea,Patrol p,UUID who,int x,int y,int z,double bbHeight,boolean jitter) {
        var col=column(sea,x,y,z,6,12);
        if(col==null||col.depth()<p.minDepth()) return null;
        var seeded=RandomSource.create(BlockPos.asLong(x,y,z)*31+who.getLeastSignificantBits());
        double fy=heightIn(p,col,bbHeight,seeded.nextDouble());
        int cy=(int)Math.floor(fy+bbHeight*.5);
        if(!ringClear(sea,x,cy,z,p.ring())) return null;
        double px=x+.5,pz=z+.5;
        if(jitter) {px+=(seeded.nextDouble()*2-1)*p.jitter();pz+=(seeded.nextDouble()*2-1)*p.jitter();}
        return new Vec3(px,fy,pz);
    }

    /** The bolt: {@code boltMin}..{@code boltMax} blocks straight away from the attacker at the swimmer's height, shortened by
     *  4 while the water ends short of it; null when even the shortest is open land. */
    public static Vec3 boltPoint(Sea sea,Patrol p,Vec3 from,Vec3 attacker,double bbHeight,UUID who,RandomSource random) {
        double ax=from.x-attacker.x,az=from.z-attacker.z;
        double len=Math.sqrt(ax*ax+az*az);
        if(len<1e-4) {double a=random.nextDouble()*Math.PI*2;ax=Math.cos(a);az=Math.sin(a);len=1;}
        ax/=len;az/=len;
        double dist=p.boltMin()+random.nextDouble()*(p.boltMax()-p.boltMin());
        for(int tries=0;tries<4;tries++,dist-=4) {
            if(dist<4) break;
            int x=(int)Math.floor(from.x+ax*dist),z=(int)Math.floor(from.z+az*dist);
            var col=column(sea,x,(int)Math.floor(from.y),z,6,12);
            if(col==null||col.depth()<p.minDepth()) continue;
            var fy=heightIn(p,col,bbHeight,.5);
            return new Vec3(from.x+ax*dist,fy,from.z+az*dist);
        }
        return null;
    }

    /** At most one yes in {@code every} ticks: the player box. */
    public static final class Gate {
        private final int every;private long next=Long.MIN_VALUE;
        public Gate(int every) {this.every=every;}
        /** True when a query may run now (and starts the wait). */
        public boolean due(long now) {
            if(now<next) return false;
            next=now+every;
            return true;
        }
    }

    /** The world around a patrolling swimmer. */
    public interface World {
        Sea sea();
        Spots.Claims claims();
        long now();
        Vec3 position();
        double height();
        /** The nearest player a curious pass would go to (a swimmer when {@link Patrol#swimmersOnly}), or null. This is the box query. */
        Vec3 swimmerNear(double reach);
        /** Optional two-leg pass. Other species retain their ordinary single-point approach. */
        default SwimmerArc.Observer observer() {return null;}
        /** The tick the swimmer was last hurt, or {@code Long.MIN_VALUE}. */
        long hurtAt();
        /** Where the attacker was. */
        Vec3 attacker();
        /** A block a station may hover over. */
        boolean stationBlock(BlockPos pos);
    }

    public enum Phase {IDLE,MOVE,HOLD,BOLT}
    /** What the goal should steer to this tick: a point and a speed modifier; {@code target} null means no leg was found. */
    public record Step(Phase phase,Vec3 target,double speed) {}

    private static final Spots.Env ANY=new Spots.Env() {
        @Override public double topY(BlockPos pos) {return pos.getY();}
        @Override public boolean openAt(double x,double y,double z) {return true;}
    };

    /** An optional habitat rule for ordinary patrol and curious pass destinations. Bolts always use open water. */
    @FunctionalInterface public interface LegSites {
        /** A stable destination at the column centre or null if the habitat no longer fits. */
        Vec3 point(BlockPos cell,double height);
    }

    private static Vec3 point(LegSites sites,Sea sea,Patrol p,UUID who,BlockPos cell,double height,boolean jitter) {
        return sites!=null?sites.point(cell,height):legPoint(sea,p,who,cell.getX(),cell.getY(),cell.getZ(),height,jitter);
    }

    /** The patrol of one swimmer: the whole machine, pure over {@link World}. */
    public static final class Run {
        private final Patrol p;private final UUID who;private final BlockPos home;private final RandomSource random;
        private final Gate gate;
        private final LegSites sites;
        private long retryAt=Long.MIN_VALUE,nextCheck;
        private Phase phase=Phase.IDLE;
        private Vec3 target;
        private BlockPos legCell,stationCell;
        private byte legKind;
        private long legEnd,holdUntil,restUntil,hurtHandled=Long.MIN_VALUE;
        private boolean stationLeg;
        private SwimmerArc arc;
        /** The second leg banks around the swimmer. Approach the first point level. */
        public boolean circling() {return arc!=null&&circle.isEmpty()&&phase==Phase.MOVE;}
        private final ArrayList<Vec3> circle=new ArrayList<>();
        private final ArrayList<BlockPos> circleCells=new ArrayList<>();
        /** Counted for the tests: legs picked, player queries made. */
        public int legs,queries;

        public Run(Patrol p,UUID who,BlockPos home,RandomSource random) {
            this(p,who,home,random,null);
        }
        public Run(Patrol p,UUID who,BlockPos home,RandomSource random,LegSites sites) {
            this.sites=sites;
            this.p=p;this.who=who;this.home=home;this.random=random;this.gate=new Gate(p.curiousEvery());
        }
        public Phase phase() {return phase;}
        public Vec3 target() {return target;}
        /** The claimed cell of the current leg, or null. */
        public BlockPos legCell() {return legCell;}

        /** One tick. */
        public Step tick(World w) {
            long now=w.now();
            long hurt=w.hurtAt();
            if(hurt!=Long.MIN_VALUE&&hurt>hurtHandled&&now-hurt<=40&&w.attacker()!=null) {
                hurtHandled=hurt;
                var away=boltPoint(w.sea(),p,w.position(),w.attacker(),w.height(),who,random);
                if(away==null&&arc!=null) return cancelArc(w);
                if(away!=null) {
                    release(w);
                    circle.clear();
                    phase=Phase.BOLT;target=away;legEnd=now+BOLT_TICKS;stationLeg=false;
                    return new Step(phase,target,p.cruise()*p.boltSpeed());
                }
            }
            if(arc!=null) {
                boolean reached=arrived(w);
                var aim=reached&&!circle.isEmpty()?circle.getFirst():target;
                if(now>=legEnd&&!reached||!arc.safe(w.position(),aim,p.never())) return cancelArc(w);
            }
            if(sites!=null&&phase==Phase.MOVE&&!stationLeg&&now>=nextCheck) {
                nextCheck=now+10;
                var cell=BlockPos.containing(target.x,home.getY(),target.z);
                if(!target.equals(sites.point(cell,w.height()))) {
                    release(w);
                    circle.clear();
                    target=null;
                    phase=Phase.IDLE;
                }
            }
            switch(phase) {
                case MOVE,BOLT->{
                    if(arrived(w)||now>=legEnd) {
                        boolean toStation=stationLeg&&arrived(w);
                        if(!circle.isEmpty()) {nextCirclePoint(w);return new Step(phase,target,p.cruise());}
                        if(toStation) {
                            phase=Phase.HOLD;holdUntil=now+p.hold(random);
                            if(stationCell!=null) w.claims().refresh(stationCell,p.stationKind(),who,now);
                            return new Step(phase,target,p.cruise());
                        }
                        release(w);phase=Phase.IDLE;
                        break;
                    }
                    refresh(w);
                    return new Step(phase,target,phase==Phase.BOLT?p.cruise()*p.boltSpeed():p.cruise());
                }
                case HOLD->{
                    if(now<holdUntil) {
                        if(stationCell!=null) w.claims().refresh(stationCell,p.stationKind(),who,now);
                        return new Step(phase,target,p.cruise()*.5);
                    }
                    release(w);phase=Phase.IDLE;
                }
                default->{}
            }
            if(sites!=null&&now<retryAt)return new Step(Phase.IDLE,null,0);
            beginLeg(w);
            if(sites!=null) {
                if(phase==Phase.IDLE)retryAt=now+20;
                else nextCheck=now+10;
            }
            return phase==Phase.IDLE?new Step(Phase.IDLE,null,0):new Step(phase,target,p.cruise());
        }

        private Step cancelArc(World w) {
            release(w);
            phase=Phase.IDLE;
            target=null;
            return new Step(phase,null,0);
        }
        private boolean arrived(World w) {return target!=null&&w.position().distanceTo(target)<=ARRIVED;}

        private void refresh(World w) {
            long now=w.now();
            if(legCell!=null) w.claims().refresh(legCell,legKind,who,now);
            for(var c:circleCells) w.claims().refresh(c,p.kind(),who,now);
        }
        /** Gives every claim back. */
        public void release(World w) {
            if(legCell!=null) w.claims().release(legCell,legKind,who);
            if(stationCell!=null) w.claims().release(stationCell,p.stationKind(),who);
            for(var c:circleCells) w.claims().release(c,p.kind(),who);
            legCell=null;stationCell=null;circleCells.clear();
            if(arc!=null) restUntil=w.now()+p.curiousRest();
            circle.clear();arc=null;
        }

        private void beginLeg(World w) {
            long now=w.now();
            legs++;
            stationLeg=false;
            if(p.curiousOneIn()>0&&now>=restUntil&&gate.due(now)) {
                queries++;
                var observer=w.observer();
                if(observer!=null) {
                    var pass=observer.observe(p.curiousReach());
                    if(pass!=null&&random.nextInt(p.curiousOneIn())==0
                            &&pass.plan(w,p,who,home,random,circleCells,circle)) {
                        arc=pass;
                        nextCirclePoint(w);
                        // At the edge of the 12-block range, turning from behind can
                        // take 45 ticks at 4 degrees/tick, plus the old glide's drag.
                        legEnd+=SwimmerArc.APPROACH_ALLOWANCE;
                        return;
                    }
                } else {
                    var swimmer=w.swimmerNear(p.curiousReach());
                    if(swimmer!=null&&random.nextInt(p.curiousOneIn())==0&&beginCircle(w,swimmer)) return;
                }
            }
            if(p.stationKind()!=0&&p.stationOneIn()>0&&random.nextInt(p.stationOneIn())==0&&beginStation(w)) return;
            var cell=legCell(w);
            if(cell==null) {phase=Phase.IDLE;return;}
            legCell=cell;legKind=p.kind();
            target=point(sites,w.sea(),p,who,cell,w.height(),true);
            if(target==null) {release(w);phase=Phase.IDLE;return;}
            phase=Phase.MOVE;
            legEnd=now+p.legTicksMin()+random.nextInt(Math.max(1,p.legTicksMax()-p.legTicksMin()+1));
        }

        /** A claimed cell of the home area at the home's height, a leg long from here, with water and an open ring. */
        private BlockPos legCell(World w) {
            var here=w.position();
            // What LooseSpots.inArea does (an Area.choose with the claim), at dy 0: inArea samples three layers, which would key
            // a claim by layer and let a column hold three times its capacity.
            var area=new Spots.Area(Vec3.atCenterOf(home),p.radius());
            for(int attempt=0;attempt<2;attempt++) {
                // A narrow flat can have no full-length leg. Use the existing second sample for a shorter turn.
                double min=sites!=null&&attempt==1?Math.min(p.legMin(),2*ARRIVED):p.legMin();
                var got=area.choose(w.claims(),p.kind(),p.capacity(),who,random,0,c->{
                    double d=Math.hypot(c.getX()+.5-here.x,c.getZ()+.5-here.z);
                    return d>=min&&d<=p.legMax()&&point(sites,w.sea(),p,who,c,w.height(),false)!=null;
                },w.now());
                if(got!=null) return got;
            }
            return null;
        }

        private boolean beginStation(World w) {
            long now=w.now();
            var here=BlockPos.containing(w.position());
            var cell=LooseSpots.nearby(ANY,w.claims(),p.stationKind(),p.stationCapacity(),who,here,p.stationReach(),3,random,
                    c->w.stationBlock(c)&&Math.hypot(c.getX()+.5-home.getX()-.5,c.getZ()+.5-home.getZ()-.5)<=p.radius(),now);
            if(cell==null) return false;
            stationCell=cell;
            target=new Vec3(cell.getX()+.5,cell.getY()+1+p.stationAbove(),cell.getZ()+.5);
            stationLeg=true;phase=Phase.MOVE;
            legEnd=now+p.legTicksMax()+100;
            return true;
        }

        /** {@link Patrol#circlePoints} claimed points on a ring {@link Patrol#ringMin}..{@link Patrol#ringMax} from the swimmer at
         *  {@code player}, never nearer than {@link Patrol#never}, each over open water. */
        private boolean beginCircle(World w,Vec3 player) {
            long now=w.now();
            // A swimmer outside a nursery cannot draw a pup beyond its home radius.
            LegSites pass=sites==null?null:(cell,height)->{
                double d=Math.hypot(cell.getX()+.5-player.x,cell.getZ()+.5-player.z);
                if(d<p.ringMin()||d>p.ringMax()
                        ||Math.hypot(cell.getX()-home.getX(),cell.getZ()-home.getZ())>p.radius())return null;
                return sites.point(cell,height);
            };
            var points=ringPoints(w.sea(),p,who,player,w.height(),home.getY(),random,w.claims(),now,circleCells,pass);
            if(points.isEmpty()) return false;
            circle.clear();circle.addAll(points);
            restUntil=now+p.curiousRest();
            legEnd=now+p.legTicksMax()*Math.max(1,points.size());
            nextCirclePoint(w);
            phase=Phase.MOVE;
            return true;
        }
        private void nextCirclePoint(World w) {
            target=circle.remove(0);
            phase=Phase.MOVE;
            legEnd=w.now()+p.legTicksMax();
        }
    }

    /** The points of a curious pass: {@link Patrol#circlePoints} cells on a ring 4 to 6 from the player (a radius drawn per
     *  point, clamped to {@link Patrol#never}), spread round the player from a random bearing, each claimed through
     *  {@link LooseSpots#pickClaimed}. Claimed cells are added to {@code cells}. */
    public static List<Vec3> ringPoints(Sea sea,Patrol p,UUID who,Vec3 player,double bbHeight,int y,RandomSource random,
                                        Spots.Claims claims,long now,List<BlockPos> cells) {
        return ringPoints(sea,p,who,player,bbHeight,y,random,claims,now,cells,null);
    }
    private static List<Vec3> ringPoints(Sea sea,Patrol p,UUID who,Vec3 player,double bbHeight,int y,RandomSource random,
                                         Spots.Claims claims,long now,List<BlockPos> cells,LegSites sites) {
        var out=new ArrayList<Vec3>();
        double base=random.nextDouble()*Math.PI*2;
        int n=Math.max(1,p.circlePoints());
        for(int i=0;i<n;i++) {
            var candidates=new ArrayList<BlockPos>();
            for(int k=0;k<8;k++) {
                double a=base+i*(Math.PI*2/(n+1))+k*Math.PI/4+(random.nextDouble()-.5)*.4;
                double r=Math.max(p.never(),p.ringMin()+random.nextDouble()*(p.ringMax()-p.ringMin()));
                var cell=new BlockPos((int)Math.floor(player.x+Math.cos(a)*r),y,(int)Math.floor(player.z+Math.sin(a)*r));
                if(point(sites,sea,p,who,cell,bbHeight,false)!=null) candidates.add(cell);
            }
            var got=LooseSpots.pickClaimed(random,candidates,claims,p.kind(),p.capacity(),who,c->0,1,now);
            if(got==null) continue;
            var pt=point(sites,sea,p,who,got,bbHeight,true);
            if(pt==null) {claims.release(got,p.kind(),who);continue;}
            cells.add(got);out.add(pt);
        }
        return out;
    }

    // ---------------------------------------------------------------- the goal

    private final Mob mob;private final Patrol patrol;private final Predicate<BlockPos> stationBlock;
    private Run run;private BlockPos home;
    private final LegSites sites;
    private Step lastOrder;
    private long arcRest;

    /** {@code stationBlock} may be null for an animal without stations. */
    public PatrolWaterGoal(Mob mob,Patrol patrol,Predicate<BlockPos> stationBlock) {
        this(mob,patrol,stationBlock,null);
    }
    public PatrolWaterGoal(Mob mob,Patrol patrol,Predicate<BlockPos> stationBlock,LegSites sites) {
        this.sites=sites;
        this.mob=mob;this.patrol=patrol;this.stationBlock=stationBlock==null?b->false:stationBlock;
        setFlags(EnumSet.of(Flag.MOVE));
    }
    public Patrol patrol() {return patrol;}
    public Run run() {return run;}

    @Override public boolean canUse() {return mob.isInWater()&&!mob.isPassenger();}
    @Override public boolean canContinueToUse() {return mob.isInWater()&&!mob.isPassenger();}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        if(home==null) home=mob.blockPosition();
        if(run==null) {
            run=new Run(patrol,mob.getUUID(),home,mob.getRandom(),sites);
            if(mob instanceof SwimmerArc.Observer) run.restUntil=arcRest;
        }
    }
    @Override public void stop() {
        if(run!=null) {
            run.release(new LiveWorld(mob,patrol,stationBlock));
            if(mob instanceof SwimmerArc.Observer) arcRest=run.restUntil;
        }
        run=null;
        clearOrder();
        mob.getNavigation().stop();
    }
    @Override public void tick() {
        var step=run.tick(new LiveWorld(mob,patrol,stationBlock));
        if(step.target()==null) {clearOrder();return;}
        if(sites!=null||mob instanceof SwimmerArc.Observer)lastOrder=step;
        mob.getMoveControl().setWantedPosition(step.target().x,step.target().y,step.target().z,step.speed());
    }

    private void clearOrder() {
        if(lastOrder==null)return;
        var move=mob.getMoveControl();
        var dest=lastOrder.target();
        if(move.hasWanted()&&move.getSpeedModifier()==lastOrder.speed()&&move.getWantedX()==dest.x
                &&move.getWantedY()==dest.y&&move.getWantedZ()==dest.z)
            move.setWantedPosition(mob.getX(),mob.getY(),mob.getZ(),0);
        lastOrder=null;
    }

    /** The live sea: water cells of the level, the surface with the fluid's height, never reading an unloaded chunk. */
    public record LevelSea(Level level) implements Sea {
        @Override public boolean water(int x,int y,int z) {
            var pos=new BlockPos(x,y,z);
            return level.hasChunkAt(pos)&&level.getFluidState(pos).is(FluidTags.WATER);
        }
        @Override public double surface(int x,int topCell,int z) {
            var pos=new BlockPos(x,topCell,z);
            return topCell+level.getFluidState(pos).getHeight(level,pos);
        }
    }

    private record LiveWorld(Mob mob,Patrol p,Predicate<BlockPos> blocks) implements World {
        @Override public Sea sea() {return new LevelSea(mob.level());}
        @Override public Spots.Claims claims() {return Spots.Claims.of(mob.level());}
        @Override public long now() {return mob.level().getGameTime();}
        @Override public Vec3 position() {return mob.position();}
        @Override public double height() {return mob.getBbHeight();}
        @Override public SwimmerArc.Observer observer() {
            return mob instanceof SwimmerArc.Observer o?o:null;
        }
        @Override public Vec3 swimmerNear(double reach) {
            var player=mob.level().getNearestPlayer(mob,reach);
            if(player==null||p.swimmersOnly()&&!player.isInWater()) return null;
            return player.position();
        }
        @Override public long hurtAt() {
            var attacker=mob.getLastHurtByMob();
            return attacker==null?Long.MIN_VALUE:mob.level().getGameTime()-(mob.tickCount-mob.getLastHurtByMobTimestamp());
        }
        @Override public Vec3 attacker() {
            var attacker=mob.getLastHurtByMob();
            return attacker==null?null:attacker.position();
        }
        @Override public boolean stationBlock(BlockPos pos) {return blocks.test(pos);}
    }
}
