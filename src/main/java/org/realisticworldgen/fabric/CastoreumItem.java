package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.AABB;

/** R301, R302. CASTOREUM: the scent a beaver marks its own bank with, and the one thing in this mod that lets a player
 *  tell an animal where to work.
 *
 *  R302 asks every animal for a USE, "something a player wants from it or from what it leaves behind, worth the
 *  trouble of finding it". A beaver's real worth is the pond and the meadow it makes -- fresh deep water put wherever
 *  the colony chose, and afterwards the richest flat ground in the wood. The trouble with that as a use is the word
 *  CHOSE: it is the animal's decision and not the player's, and a thing that happens somewhere you did not want it is
 *  scenery rather than a use.
 *
 *  Castoreum is the answer, and it is the animal's own answer: a beaver marks the edge of its territory with scent
 *  mounds, and another beaver reads one as "this stretch is taken". So a player who rubs castoreum on a bank is
 *  telling every beaver that hears it that THIS is the stream -- {@link #HEARD} blocks of it -- and the colony gives
 *  up whatever site it had and looks for a channel from there.
 *
 *  It does not place a dam and it cannot: the beavers still have to find a channel narrow and shallow enough to hold,
 *  which is the bound R301 puts on the whole system and which a player may not buy their way past. What the player
 *  buys is WHERE THE COLONY LOOKS, and if there is nowhere near the mark that a dam would hold, nothing happens. That
 *  is the honest version of the power and it is the one that keeps the animal an animal.
 *
 *  A player gets it the way a trapper who never trapped would: from the lodge. The colony marks its lodge with it, and
 *  when the lodge's vent is full, shears cut the scent-soaked sticks back ({@link BeaverLodgeVentBlock}). */
public final class CastoreumItem extends Item {
    /** How far the mark carries, in blocks. A colony's whole working range, so a player marking the head of a valley
     *  reaches the beavers already living at the foot of it. */
    public static final double HEARD=32;

    public CastoreumItem(Properties properties) {super(properties);}

    @Override public InteractionResult useOn(UseOnContext context) {
        var level=context.getLevel();
        var at=context.getClickedPos();
        if(level.isClientSide()) return InteractionResult.SUCCESS;
        int told=0;
        for(var beaver:level.getEntitiesOfClass(Beaver.class,new AABB(at).inflate(HEARD))) {
            beaver.markedAt(at);
            told++;
        }
        level.playSound(null,at,SoundEvents.SNIFFER_SNIFFING,SoundSource.PLAYERS,.9F,1.3F);
        if(told==0) return InteractionResult.CONSUME;
        var player=context.getPlayer();
        if(player==null||!player.hasInfiniteMaterials()) context.getItemInHand().shrink(1);
        return InteractionResult.SUCCESS;
    }
    /** Where a mark was put, for anything that wants to know a player has spoken for a stretch of water. */
    public static BlockPos markOf(UseOnContext context) {return context.getClickedPos();}
}
