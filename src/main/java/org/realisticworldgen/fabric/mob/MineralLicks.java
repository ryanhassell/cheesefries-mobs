package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.WorldgenContent;

/** R287's HOOK, and nothing more than a hook -- read this before assuming the licks exist.
 *
 *  R287 asks for mineral licks as a LANDFORM: "bare, trampled patches of salty or mineral ground -- a cut bank of
 *  salty clay, a crust round a saline seep, an ash-rich patch of volcanic soil -- caused by the existing evaporite,
 *  spring and volcanic-soil fields", with paths converging on them and licked hollows in the bank. Nothing of that is
 *  built: there is no worldgen pass, no block, no biome claim and no census for it, and this class does not pretend
 *  otherwise. What it does is give R331's ibex -- which is finished, and whose whole reachability depends on coming
 *  DOWN to a lick -- one place to ask the question, so that when R287 is written the animals already looking for a
 *  lick find one without any of them being edited.
 *
 *  <h2>What R287 has to do when it arrives</h2>
 *  Implement {@link #placed} and delete the fallback. The signature is deliberately the smallest one that can serve
 *  a landform: a position and a reach, answering with the block a tongue is actually put on, because an animal needs
 *  a face to stand at rather than the middle of a patch. Everything else an animal needs -- how long it stays, what
 *  it does while it is there, whether the ground wears bare -- belongs to the animal and to R287's own block, not
 *  here.
 *
 *  <h2>What answers today</h2>
 *  The SALT THIS MOD ALREADY HAS, which is not a placeholder pretending to be a lick: it is the honest subset of
 *  R287 that exists. R249's halite is rock salt, and a cliff-country ibex working an exposed vein of it is the real
 *  behaviour on real ground. R213's pointed halite and halite clusters are the same rock. And a {@code salt_pile}
 *  is a block A PLAYER CAN PUT DOWN, which turns the hook into a live interaction long before R287: an ibex stands
 *  on ledges a player cannot follow, and laying salt at the foot of the crag is the one way to bring one down to
 *  where it is reachable. That is R331's own sentence -- "coming down to the mineral licks of R287 ... which is
 *  where it is reachable" -- made true today with a block that already exists, rather than waited for. */
public final class MineralLicks {
    private MineralLicks() {}

    /** Whether a block face is worth putting a tongue on. R287 will widen this to its own licked ground; today it is
     *  the salt rock and the salt this mod already has, and a player's own salt pile. */
    public static boolean salty(BlockState state) {
        return state.is(WorldgenContent.HALITE)
                ||state.is(WorldgenContent.POINTED_HALITE)
                ||state.is(WorldgenContent.HALITE_CLUSTER)
                ||state.is(WorldgenContent.SALT_PILE);
    }

    /** R287's own licks, when there are any. Returns null today, always, and is the ONE method R287 replaces.
     *
     *  It is separate from {@link #nearest} rather than folded into it so that the day R287 lands, the fallback can
     *  be deleted in one line and nothing that calls it has to be found first. */
    @SuppressWarnings("unused")
    private static BlockPos placed(LevelReader level,BlockPos from,int reach) {
        return null;
    }

    /** The nearest salty face an animal will work, or null. Searched as expanding shells out from the position, so
     *  the common case -- an animal already standing beside one -- costs a handful of block reads rather than a
     *  cube scan, and so the block that comes back is the NEAREST one and the animal does not walk past a lick to
     *  reach another.
     *
     *  @param down how far below the animal to look, which is the whole point for a cliff animal: an ibex is above
     *              its lick, never level with it. */
    public static BlockPos nearest(LevelReader level,BlockPos from,int reach,int down,int up) {
        var placed=placed(level,from,reach);
        if(placed!=null) return placed;
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=0;r<=reach;r++) {
            BlockPos best=null;double closest=Double.MAX_VALUE;
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(r>0&&Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                for(int dy=-down;dy<=up;dy++) {
                    cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                    if(!salty(level.getBlockState(cursor))) continue;
                    // A face has to be reachable to be licked: something with air over it, not a vein sealed in rock.
                    if(!level.getBlockState(cursor.above()).isAir()) continue;
                    double d=cursor.distSqr(from);
                    if(d<closest) {closest=d;best=cursor.immutable();}
                }
            }
            if(best!=null) return best;
        }
        return null;
    }

    /** BIRDS-NESTS 2.7 (BN-6). A salty face an animal will work, chosen LOOSELY: up to eight faces found by a ring scan from a
     *  random start (inside the vertical window), one by softmax over the distance, a face nobody else holds (capacity one).
     *  {@link #nearest} is the old first-nearest search: it sends every animal that thirsts for salt in the same tick to the same
     *  block. {@code isFace} is {@code salty and air over it}. Null when none is free. */
    public static BlockPos faceSpot(net.minecraft.world.level.LevelReader level,Spots.Claims claims,java.util.UUID who,BlockPos from,
                                    int reach,int down,int up,net.minecraft.util.RandomSource random,long now) {
        return faceSpot(new Spots.LevelEnv(level),c->isFace(level,c),claims,who,from,reach,down,up,random,now);
    }
    public static BlockPos faceSpot(Spots.Env env,java.util.function.Predicate<BlockPos> isFace,Spots.Claims claims,java.util.UUID who,
                                    BlockPos from,int reach,int down,int up,net.minecraft.util.RandomSource random,long now) {
        int lo=from.getY()-down,hi=from.getY()+up;
        return LooseSpots.nearby(env,claims,LooseSpots.LICK,LooseSpots.LICK_CAPACITY,who,from,reach,Math.max(down,up),random,
                c->c.getY()>=lo&&c.getY()<=hi&&isFace.test(c),now);
    }
    /** A salty face with air over it (reachable: not a vein sealed in rock). */
    public static boolean isFace(LevelReader level,BlockPos at) {
        return salty(level.getBlockState(at))&&level.getBlockState(at.above()).isAir();
    }
}
