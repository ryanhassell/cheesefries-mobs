package org.realisticworldgen.fabric;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import org.realisticworldgen.fabric.mob.MineralLicks;

/** R331, R302. The horn an ibex drops, and the one thing it is for.
 *
 *  R331 ends on three words -- "drops horn" -- and R302 says an animal that only walks about and drops something
 *  does not earn its place. The ibex earns its place on its behaviour twice over, so the horn does not have to carry
 *  the animal; but a drop that is a trophy and nothing else is still a wasted item, and there is an obvious thing
 *  for this one to be. THE ANIMAL WORKS SALT OFF ROCK WITH ITS TONGUE. A player holding its horn does the same with
 *  a scraper: right-click rock salt with it and salt comes off, and the horn wears down doing it.
 *
 *  That is deliberately small. It adds no system: the rock is R249's halite, which exists; the salt is
 *  {@link WorldgenContent#SALT}, which exists; the faces it works are exactly {@link MineralLicks#salty}, which is
 *  the same list the animal's own tongue reads, so a player scraping and an ibex licking are working the same
 *  definition of salty rock and cannot drift apart. And it does not break the block -- a lick is a scrape, not a
 *  quarry -- so a vein of halite is a renewable thing to keep coming back to rather than a one-time pickup, which
 *  is also what R287's licks will want to be when they arrive. */
public final class IbexHornItem extends Item {
    /** How much of the horn one scrape costs, and how many scrapes a horn is good for, which is its durability. A
     *  horn is keratin: it works salt and it wears out. */
    public static final int WEAR=1,USES=64;

    public IbexHornItem(Properties properties) {super(properties);}

    @Override public InteractionResult useOn(UseOnContext context) {
        var level=context.getLevel();
        var at=context.getClickedPos();
        var state=level.getBlockState(at);
        // A salt pile is already salt: scraping it would be a way of duplicating the thing rather than winning it,
        // so the horn works ROCK only. That is one test and it is the whole difference.
        if(!MineralLicks.salty(state)||state.is(WorldgenContent.SALT_PILE)) return InteractionResult.PASS;
        if(!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        var stack=context.getItemInHand();
        Block.popResource(server,at.relative(context.getClickedFace()),
                new ItemStack(WorldgenContent.SALT,1+server.getRandom().nextInt(2)));
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,state),
                at.getX()+.5,at.getY()+.9,at.getZ()+.5,9,.35,.2,.35,.01);
        server.playSound(null,at,SoundEvents.CALCITE.breakSound().orElseThrow().value(),SoundSource.PLAYERS,.7F,1.3F);
        var player=context.getPlayer();
        if(player!=null) stack.hurtAndBreak(WEAR,player,
                context.getHand()==net.minecraft.world.InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
        return InteractionResult.SUCCESS_SERVER;
    }
}
