package org.realisticworldgen.fabric;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import org.realisticworldgen.fabric.mob.Meat;
import org.realisticworldgen.fabric.mob.NaturalSite;

/** A short walk to a fresh, visible offering. The real stack stays on the ground until the bite. */
final class BearTreatGoal extends Goal {
    private static final int FRESH=100, PATH_RANGE=6;
    private final BrownBear bear;
    private ItemEntity drop;
    private int nextScan,remaining;
    private boolean walking,chewing;

    BearTreatGoal(BrownBear bear) {
        this.bear=bear;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    // Zero keeps the ordinary hand-fed / raided comb pose. Never copy arbitrary item data to watchers.
    static byte kind(ItemStack stack) {
        if(stack.isEmpty()||!stack.getComponentsPatch().isEmpty())return 0;
        if(stack.is(Items.HONEYCOMB))return 1;
        if(stack.is(Items.SWEET_BERRIES))return 2;
        if(stack.is(Items.GLOW_BERRIES))return 3;
        if(stack.is(Items.SALMON))return 4;
        if(stack.is(Items.COOKED_SALMON))return 5;
        return 0;
    }

    static ItemStack display(byte kind) {
        return (switch(kind) {
            case 2 -> Items.SWEET_BERRIES;
            case 3 -> Items.GLOW_BERRIES;
            case 4 -> Items.SALMON;
            case 5 -> Items.COOKED_SALMON;
            default -> Items.HONEYCOMB;
        }).getDefaultInstance();
    }

    // A nearby player's offered fish isn't a kill to defend, including the remainder during chewing.
    static boolean offered(ItemEntity item) {
        return item.isAlive()&&item.getAge()>=0&&item.getAge()<FRESH+BrownBear.COMB_TICKS
                &&item.level() instanceof ServerLevel level&&kind(item.getItem())!=0&&NaturalSite.griefing(level)
                &&item.getOwner() instanceof Player player&&player.level()==level&&player.isAlive()
                &&!player.isSpectator()&&player.distanceToSqr(item)<=Meat.OWNER_KEEP*Meat.OWNER_KEEP;
    }

    private boolean close(ItemEntity item) {
        double reach=bear.isBaby()?1.1:1.5;
        return bear.distanceToSqr(item)<=reach*reach;
    }

    private boolean reachable(ItemEntity item) {
        if(item.level()!=bear.level()||item.getAge()>=FRESH||bear.distanceToSqr(item)>16
                ||Math.abs(item.getY()-bear.getY())>1||bear.isOrderedToSit()&&!close(item)
                ||item.isInLiquid()||item.isOnFire()||!offered(item)
                ||bear.isTame()&&bear.getOwner()!=item.getOwner())return false;
        var a=bear.blockPosition();
        var b=item.blockPosition();
        return bear.level().hasChunksAt(BlockPos.min(a,b),BlockPos.max(a,b))&&bear.hasLineOfSight(item);
    }

    @Override public boolean canUse() {
        if(bear.tickCount<nextScan||!(bear.level() instanceof ServerLevel level))return false;
        nextScan=bear.tickCount+10;
        if(!bear.readyForTreat()||bear.eatingTreat()||!NaturalSite.griefing(level))return false;
        drop=null;
        for(var item:level.getEntitiesOfClass(ItemEntity.class,bear.getBoundingBox().inflate(4,1,4),this::reachable))
            if(drop==null||bear.distanceToSqr(item)<bear.distanceToSqr(drop))drop=item;
        return drop!=null;
    }

    @Override public void start() {
        remaining=70;
        bear.getNavigation().stop();
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public boolean canContinueToUse() {
        return chewing?bear.eatingTreat():remaining>0&&drop!=null&&bear.readyForTreat()&&reachable(drop);
    }

    @Override public void tick() {
        if(chewing||remaining--<=0||drop==null)return;
        // Reduced AI ticks can skip selector checks. Revalidate the exact entity before spending anything.
        if(!bear.readyForTreat()||!reachable(drop)) {remaining=0;return;}
        bear.getLookControl().setLookAt(drop,30,25);
        if(!drop.onGround())return;
        var nav=bear.getNavigation();
        if(!close(drop)) {
            if(walking) {if(nav.isDone())remaining=0;return;}
            // Navigation pads the requested radius by eight. Never path into missing terrain.
            var here=bear.blockPosition();
            int pad=PATH_RANGE+8;
            if(!bear.level().hasChunksAt(here.offset(-pad,0,-pad),here.offset(pad,0,pad))
                    ||!nav.moveTo(nav.createPath(drop.blockPosition(),0,PATH_RANGE),1)) {remaining=0;return;}
            walking=true;
            return;
        }
        nav.stop();
        if(drop.hasPickUpDelay()||!bear.onGround())return;
        // The eyes can see over a low wall that the paws cannot reach through.
        if(bear.level().clip(new ClipContext(bear.position().add(0,.25,0),drop.getEyePosition(),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,bear)).getType()!=HitResult.Type.MISS)return;
        var stack=drop.getItem();
        if(stack.getCount()==1)drop.discard();
        else drop.setItem(stack.copyWithCount(stack.getCount()-1));
        chewing=true;
        drop=null;
        nextScan=bear.tickCount+FRESH;
        bear.eatTreat(stack);
    }

    @Override public void stop() {
        if(walking)bear.getNavigation().stop();
        if(chewing)bear.endTreat();
        drop=null;
        walking=chewing=false;
    }
}
