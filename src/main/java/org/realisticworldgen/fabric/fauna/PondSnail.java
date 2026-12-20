package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;

/** SMALL FAUNA 2.7 (SF2-13). The pond snail: a {@link Snail} in water one to three blocks deep, gliding at
 *  {@link Crawler#POND_SNAIL} (.003) over the bed and one block up the water plants (bulrush, river algae, lily pads, seagrass,
 *  kelp). ONE in {@link #INVERTED_ONE_IN} glides upside down just under the surface film instead (the renderer flips it; its y is the
 *  water's surface minus {@link #BELOW_FILM}).
 *
 *  <p>THE SURFACE GLIDE. The crawler walks a cell with something solid under it; the inverted snail walks the same way over a
 *  VIRTUAL floor ({@link #invertedTerrain}): a cell has a floor when the water cell above it is the TOP of its column of water
 *  (nothing liquid above that). So an inverted snail can only ever be in a cell whose top is the surface, it follows the surface
 *  from column to column while the water stands at one level, and the crawler's own edge rule turns it back from a bank or a step
 *  in the surface. If the water goes, its support goes, and the crawler discards it. A snail is inverted or not for its whole
 *  life (decided once, when it is first put down, and only where {@link #surfaceCell} finds the surface within reach). */
public class PondSnail extends Snail {
    /** One snail in this many glides upside down under the surface. */
    public static final int INVERTED_ONE_IN=6;
    /** The most cells of water above the cell it is put in, from which it can reach the surface to invert. */
    public static final int MAX_DEPTH=3;
    /** The gap between the surface film and the top of the hanging snail, blocks. */
    public static final double BELOW_FILM=.05;
    /** What counts as a plant to climb one block (registry paths). */
    static final Set<String> PLANTS=Set.of("bulrush","river_algae","lily_pad","seagrass","tall_seagrass","kelp","kelp_plant");

    private double filmHeight=.89;     // the water surface above the top water cell's floor, blocks

    public PondSnail(EntityType<? extends PondSnail> type,Level level) {super(type,level);}

    // ---------------------------------------------------------------- the pure rules (a test calls them)

    /** The one-in-six draw. */
    public static boolean invertedDraw(RandomSource random) {return random.nextInt(INVERTED_ONE_IN)==0;}

    /** The y of the TOP water cell of the column above {@code (x,y,z)} (a water cell), or {@link Integer#MIN_VALUE} when this cell is
     *  not water, or when the surface is more than {@link #MAX_DEPTH} cells above it. Pure over the terrain. */
    public static int surfaceCell(Terrain t,int x,int y,int z) {
        if(!t.liquid(x,y,z)) return Integer.MIN_VALUE;
        int top=y;
        while(t.liquid(x,top+1,z)) {
            top++;
            if(top-y>MAX_DEPTH) return Integer.MIN_VALUE;
        }
        return top;
    }

    /** The terrain an inverted snail walks: the real blocks, plus a floor under every column's top water cell (the cell below the
     *  water cell that has no water above it). */
    public static Terrain invertedTerrain(Terrain real) {
        return new Terrain() {
            @Override public boolean solid(int x,int y,int z) {return real.solid(x,y,z)||(real.liquid(x,y+1,z)&&!real.liquid(x,y+2,z));}
            @Override public boolean liquid(int x,int y,int z) {return real.liquid(x,y,z);}
        };
    }

    /** The y of the hanging snail's base: the film minus {@link #BELOW_FILM} and its own height, never below the top cell's floor.
     *  {@code topCell} is the top water cell's y, {@code film} the surface's height above that cell's floor. */
    public static double invertedY(int topCell,double film,double snailHeight) {
        return topCell+Math.max(0,film-BELOW_FILM-snailHeight);
    }

    // ---------------------------------------------------------------- what it reads

    /** The surface height above the floor of the top water cell {@code (x,y,z)}. A seam. */
    protected double filmAt(int x,int y,int z) {
        BlockPos at=new BlockPos(x,y,z);
        var fluid=level().getFluidState(at);
        return fluid.isEmpty()?.89:fluid.getHeight(level(),at);
    }

    @Override public boolean garden() {return false;}
    @Override public String preyId() {return FoodWeb.POND_SNAIL;}
    @Override protected double crawlSpeed() {return Crawler.POND_SNAIL;}
    /** An inverted snail climbs nothing: it hangs from the film. */
    @Override protected int maxClimb() {return inverted()?0:Crawler.MAX_CLIMB;}

    /** The terrain the crawler reads: the real one, or for an inverted snail the real one with the film as its floor. */
    protected Terrain realTerrain() {return super.terrain();}
    @Override protected Terrain terrain() {
        Terrain real=realTerrain();
        return inverted()?invertedTerrain(real):real;
    }

    @Override protected boolean climbable(BlockState state) {return climbablePlant(state);}
    static boolean climbablePlant(BlockState state) {
        return PLANTS.contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
    }

    @Override protected void onPlaced() {
        if(!invertedDraw(rng())) return;
        int x=(int)Math.floor(getX()),y=(int)Math.floor(getY()),z=(int)Math.floor(getZ());
        int top=surfaceCell(realTerrain(),x,y,z);
        if(top==Integer.MIN_VALUE) return;
        setInverted(true);
        filmHeight=filmAt(x,top,z);
        setPos(getX(),invertedY(top,filmHeight,getBbHeight()),getZ());
    }

    @Override public void tick() {
        super.tick();
        // The crawler puts y on the floor of the cell it enters; the inverted snail hangs from the film.
        if(inverted()&&!isRemoved()&&level()!=null&&!level().isClientSide()&&baseY()!=Integer.MIN_VALUE) {
            double y=invertedY(baseY(),filmHeight,getBbHeight());
            if(Math.abs(getY()-y)>1e-6) setPos(getX(),y,getZ());
        }
    }
}
