package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.planet.PlacerTraps;
import org.realisticworldgen.planet.RiverMargins;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** PF-W1B. THE DIPPER'S FORAGE RULE AND ITS CACHE, pure (design prospecting-fauna/dipper.md). The dipper works the RIFFLE itself: a column is
 *  forage when its pool-riffle factor is under {@link RiverMargins#RIFFLE} or gravel lies between a rapid's boulders ({@code rapidGravel}
 *  above 0), on a reach that is not slack ({@link #SLACK_MOST}) with grain ({@link #GRAIN_LEAST}), all four fields of
 *  {@link PlacerTraps.Site}. The rule is a pure function of those four numbers.
 *
 *  It NEVER reads {@code riffleTail}, {@code bar}, {@code lee}, {@code plunge}, {@code runout}, {@code braid}, gold, the placer reading,
 *  the competence of the gold rule or the deposits: the bird means "riffle here" and nothing more, whether the riffle carries gold or none
 *  ({@code DipperRuleTests} reads this source for those names). The player learns that the bird works the shoal, and the heavy grains
 *  settle just below it, where the riffle drops into its pool: the bird is never keyed on that spot.
 *
 *  The pair's forage columns are found ONCE, at spawn ({@link #find}: the spawn column and at most {@link #MAX_READS} column reads on two
 *  rings), and held; the walk ({@link #claim}) reads no model. The numbers marked [p] on the design page are unmeasured proposals. */
public final class DipperForage {
    private DipperForage() {}

    /** [p] A reach at most this slack (0 steep, 1 lowland) and a bed with at least this much grain: a fast clear stony stream. */
    public static final double SLACK_MOST=.5,GRAIN_LEAST=.5;
    /** [p] One pair holds a territory of this many blocks along the water; the columns are looked for within it. */
    public static final int TERRITORY=40;
    /** The most column reads one pair's forage search makes, at spawn only. */
    public static final int MAX_READS=12;
    /** Rings of the search: the radii (blocks) and the bearings on each (60 degrees apart, the whole set turned by the bird's own offset). */
    public static final int[] RINGS={6,14};
    public static final int BEARINGS=6;
    /** The claim kind of a spot on the bed (capacity 1: two dippers never take one block). */
    public static final byte CLAIM=(byte)96;
    /** Ticks of one submerged walk. */
    public static final int WALK_LEAST=40,WALK_MOST=80;
    /** A spot on the bed is a cell within this many blocks of a forage column. */
    public static final int SPOT_SPREAD=1;

    /** THE RULE: forage on this site. Null (no channel governs the column) is not forage. */
    public static boolean forage(PlacerTraps.Site site) {
        if(site==null) return false;
        boolean riffle=site.poolRiffle()<RiverMargins.RIFFLE||site.rapidGravel()>0;
        return riffle&&site.slack()<=SLACK_MOST&&site.grain()>=GRAIN_LEAST;
    }

    /** PF-CENSUS: the three clauses of {@link #forage} each on its own (riffle or gravel between boulders, a reach not slack, grain), false for a null site.
     *  Their conjunction is the rule ({@code PfHabitatClausesTests}). */
    static boolean[] clauses(PlacerTraps.Site site) {
        if(site==null) return new boolean[]{false,false,false};
        return new boolean[]{site.poolRiffle()<RiverMargins.RIFFLE||site.rapidGravel()>0,site.slack()<=SLACK_MOST,site.grain()>=GRAIN_LEAST};
    }

    /** Whether the column at x,z is forage (one model read). */
    @FunctionalInterface public interface Reader {boolean forage(int x,int z);}

    /** The held columns of one pair, and how many reads finding them took. */
    public record Columns(List<BlockPos> columns,int reads) {
        public boolean isEmpty() {return columns.isEmpty();}
    }

    /** Finds the forage columns round a spawn point: the spawn column itself, then two rings round it, at most {@link #MAX_READS} column
     *  reads in all ({@link #RINGS} of {@link #BEARINGS} bearings, the last ring cut short by the limit). The result holds only columns the
     *  reader said are forage. */
    public static Columns find(Reader reader,BlockPos spawn,RandomSource random) {
        var out=new ArrayList<BlockPos>();
        int reads=1;
        if(reader.forage(spawn.getX(),spawn.getZ())) out.add(spawn.immutable());
        double turn=random.nextDouble()*Math.PI/3;
        for(int ring=0;ring<RINGS.length&&reads<MAX_READS;ring++) {
            for(int b=0;b<BEARINGS&&reads<MAX_READS;b++) {
                double angle=turn+b*Math.PI/3+ring*Math.PI/6;
                int x=spawn.getX()+(int)Math.round(Math.cos(angle)*RINGS[ring]),z=spawn.getZ()+(int)Math.round(Math.sin(angle)*RINGS[ring]);
                reads++;
                if(reader.forage(x,z)) out.add(new BlockPos(x,spawn.getY(),z));
            }
        }
        return new Columns(List.copyOf(out),reads);
    }

    /** The spots a walk may take: the cells within {@link #SPOT_SPREAD} of every held column. */
    public static List<BlockPos> spots(List<BlockPos> columns) {
        var out=new ArrayList<BlockPos>();
        for(var c:columns) for(int dx=-SPOT_SPREAD;dx<=SPOT_SPREAD;dx++) for(int dz=-SPOT_SPREAD;dz<=SPOT_SPREAD;dz++) out.add(c.offset(dx,0,dz));
        return out;
    }

    /** A spot of the held columns for {@code who}: a soft pick (near the bird is liked, a cell somebody else holds is skipped) and CLAIMED
     *  with capacity 1, so twelve birds on one riffle never share a block. Null when every spot is taken. No model is read. */
    public static BlockPos claim(Spots.Claims claims,UUID who,List<BlockPos> columns,BlockPos near,RandomSource random,long now) {
        var spots=spots(columns);
        var got=Spots.pick(random,spots,c->random.nextDouble()-Math.sqrt(c.distSqr(near))/40.0,1.0,c->claims.free(c,CLAIM,who,1,now));
        if(got==null||!claims.claim(got,CLAIM,who,1,now)) return null;
        return got;
    }

    /** Ticks of one submerged walk, 40 to 80. */
    public static int walkTicks(RandomSource random) {return WALK_LEAST+random.nextInt(WALK_MOST-WALK_LEAST+1);}
}
