package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.entity.PathfinderMob;
import org.realisticworldgen.fabric.mob.LungeGoal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** SMALL FAUNA 2 (SF2-40, design 2.16): a krill PATCH as what a whale lunges at. A patch is a swarm with at least
 *  {@link #PATCH_MIN} swarms (itself and its neighbours) within {@link SwarmEntity#PATCH_RADIUS} blocks; two swarms are not a patch
 *  and a whale leaves them. A lunge takes one or two WHOLE swarms of it ({@link #most}), the ones nearest its mouth.
 *
 *  <p>The snapshot is taken ONCE when a whale decides to go (one box query, in {@link #find}, at most every
 *  {@code MobBehaviour.SEARCH_EVERY} ticks and only when no baitball was worth a lunge); after that the quarry only reads its
 *  own few swarms (six at the most), so nothing here costs a tick. */
public final class KrillQuarry implements LungeGoal.Quarry {
    /** The fewest swarms in a patch a whale lunges at. */
    public static final int PATCH_MIN=3;
    /** The most swarms a lunge takes, and the fewest. */
    public static final int TAKE_MIN=1,TAKE_MAX=2;
    /** The extra radius over the farthest swarm from the middle, so the whole patch is inside the mouth's reach. */
    public static final double MARGIN=1.0;

    private final List<KrillSwarm> swarms;

    private KrillQuarry(List<KrillSwarm> swarms) {this.swarms=swarms;}

    /** Pure: how many swarms in {@code centres} (x, y, z each) lie within {@code radius} of the one at {@code index}, itself counted. */
    public static int neighbours(double[][] centres,int index,double radius) {
        int n=0;double r2=radius*radius;
        for(double[] c:centres) {
            double dx=c[0]-centres[index][0],dy=c[1]-centres[index][1],dz=c[2]-centres[index][2];
            if(dx*dx+dy*dy+dz*dz<=r2) n++;
        }
        return n;
    }
    /** Pure: whether a swarm with this many swarms round it (itself counted) is part of a patch a whale lunges at. */
    public static boolean isPatch(int swarmsWithin) {return swarmsWithin>=PATCH_MIN;}
    /** Pure: how many whole swarms one lunge takes, {@link #TAKE_MIN} to {@link #TAKE_MAX} ({@code roll} in [0,1)), never more than there are. */
    public static int lungeTake(int swarms,float roll) {
        int most=TAKE_MIN+(int)(Math.min(Math.max(roll,0F),.999999F)*(TAKE_MAX-TAKE_MIN+1));
        return Math.max(0,Math.min(most,swarms));
    }

    /** The patch a whale hears: the nearest swarm that has {@link #PATCH_MIN} swarms within 8 of it (itself counted), with those
     *  neighbours, among the krill the whale may take. Null when there is none (two swarms are not a patch). */
    public static KrillQuarry find(PathfinderMob whale,double reach) {
        var level=whale.level();
        var all=level.getEntitiesOfClass(KrillSwarm.class,whale.getBoundingBox().inflate(reach),
                k->k.isAlive()&&k.count()>0&&k.isInWater()&&k.takeableBy(whale));
        if(all.size()<PATCH_MIN) return null;
        var sorted=new ArrayList<>(all);
        sorted.sort(Comparator.comparingDouble(k->k.distanceToSqr(whale)));
        var centres=new double[sorted.size()][];
        for(int i=0;i<centres.length;i++) centres[i]=new double[]{sorted.get(i).getX(),sorted.get(i).getY(),sorted.get(i).getZ()};
        for(int i=0;i<sorted.size();i++) {
            if(!isPatch(neighbours(centres,i,SwarmEntity.PATCH_RADIUS))) continue;
            var members=new ArrayList<KrillSwarm>();
            double r2=SwarmEntity.PATCH_RADIUS*SwarmEntity.PATCH_RADIUS;
            for(int j=0;j<sorted.size();j++) {
                double dx=centres[j][0]-centres[i][0],dy=centres[j][1]-centres[i][1],dz=centres[j][2]-centres[i][2];
                if(dx*dx+dy*dy+dz*dz<=r2) members.add(sorted.get(j));
            }
            return new KrillQuarry(members);
        }
        return null;
    }

    private List<KrillSwarm> alive() {return swarms.stream().filter(k->k.isAlive()&&k.count()>0).toList();}

    @Override public double x() {return mean(0);}
    @Override public double y() {return mean(1);}
    @Override public double z() {return mean(2);}
    private double mean(int axis) {
        double sum=0;int n=0;
        for(var k:swarms) {
            if(!k.isAlive()||k.count()<=0) continue;
            sum+=axis==0?k.getX():axis==1?k.getY():k.getZ();n++;
        }
        if(n==0) for(var k:swarms) {sum+=axis==0?k.getX():axis==1?k.getY():k.getZ();n++;}
        return n==0?0:sum/n;
    }
    @Override public double radius() {
        double mx=x(),my=y(),mz=z(),far=0;
        for(var k:swarms) far=Math.max(far,Math.sqrt(k.distanceToSqr(mx,my,mz)));
        return Math.max(1.5,far+MARGIN);
    }
    @Override public boolean over() {return size()==0;}
    @Override public int size() {return alive().size();}
    @Override public int least() {return 1;}
    @Override public int most(PathfinderMob by) {return lungeTake(size(),by.getRandom().nextFloat());}
    @Override public void hunted(PathfinderMob by) {}
    /** Takes up to {@code most} whole swarms, the nearest to the point within {@code reach}, each through its own {@code taken} so the
     *  food web's say stands. */
    @Override public int take(PathfinderMob by,double x,double y,double z,double reach,int most) {
        var near=new ArrayList<>(alive());
        near.removeIf(k->k.distanceToSqr(x,y,z)>reach*reach||!k.takeableBy(by));
        near.sort(Comparator.comparingDouble(k->k.distanceToSqr(x,y,z)));
        int taken=0;
        for(var k:near) {
            if(taken>=most) break;
            k.takenAll(by);
            org.realisticworldgen.fabric.fauna.FoodWeb.ate(by,k);
            taken++;
        }
        return taken;
    }
}
