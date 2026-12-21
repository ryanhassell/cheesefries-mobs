package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** SF-14. Inspect only the single fresh propagule released by this shot.
 * Wait for buoyancy without taking MOVE, then nose it once and lose interest. */
final class ArcherfishNudge extends Goal {
    private static final int INTEREST=220,APPROACH=65;
    private final Archerfish fish;
    private UUID drop;
    private long shot,last;
    private int ticks;

    ArcherfishNudge(Archerfish fish) {
        this.fish=fish;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    List<ItemEntity> drops(BlockPos p) {
        return fish.level().getEntitiesOfClass(ItemEntity.class,new AABB(p),
                e->e.getItem().is(Items.MANGROVE_PROPAGULE));
    }

    static boolean loose(Item item,int count,boolean owned) {
        return !owned&&count==1&&item==Items.MANGROVE_PROPAGULE;
    }

    private static boolean loose(ItemEntity entity) {
        var stack=entity.getItem();
        return loose(stack.getItem(),stack.getCount(),entity.getOwner()!=null);
    }

    void remember(BlockPos p,long now) {
        var items=drops(p);
        if(items.size()!=1)return;
        var item=items.getFirst();
        if(item.getAge()!=0||!loose(item))return;
        drop=item.getUUID();
        shot=now;
    }

    private ItemEntity target() {
        if(drop==null||!(fish.level() instanceof ServerLevel server))return null;
        long age=server.getGameTime()-shot;
        if(age>=0&&age<=INTEREST&&fish.isAlive()&&fish.isInWater()&&!fish.stocked()&&!fish.isPassenger()
                &&!fish.isNoAi()&&fish.hurtTime==0&&fish.flee()==0&&fish.getTarget()==null&&fish.getScale()==1
                &&fish.phase()==Archerfish.Phase.IDLE&&ArcherfishTargets.griefing(server)
                &&server.getEntity(drop) instanceof ItemEntity item&&item.isAlive()&&!item.isPassenger()
                &&loose(item)&&server.hasChunkAt(item.blockPosition()))return item;
        drop=null;
        return null;
    }

    @Override public boolean canUse() {
        var item=target();
        if(item==null||!item.isInWater()||item.getDeltaMovement().y<-.05
                ||Math.abs(item.getY()-fish.getY())>=.65)return false;
        if(!floating(fish.level(),item.position()))return false;
        if(plan(fish.level(),fish.position(),fish.getDeltaMovement(),fish.getYRot(),item.position())!=null)return true;
        stop();
        return false;
    }

    @Override public boolean canContinueToUse() {return drop!=null&&ticks<APPROACH;}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        ticks=0;
        last=fish.level().getGameTime()-1;
        fish.getNavigation().stop();
    }
    @Override public void stop() {drop=null;}

    @Override public void tick() {
        var item=target();
        long now=fish.level().getGameTime();
        if(item==null||!item.isInWater()||now-last!=1||fish.horizontalCollision) {stop();return;}
        last=now;
        ticks++;
        var step=plan(fish.level(),fish.position(),fish.getDeltaMovement(),fish.getYRot(),item.position());
        if(step==null) {stop();return;}
        fish.setYRot(step.yaw);
        fish.setYBodyRot(step.yaw);
        fish.getLookControl().setLookAt(item);
        fish.setDeltaMovement(step.velocity);
        if(step.push!=null) {
            item.setDeltaMovement(item.getDeltaMovement().add(step.push));
            item.needsSync=true;
            stop();
        }
    }

    static boolean floating(LevelReader level,Vec3 item) {
        // A rising drop crosses the top of each submerged block too.
        var p=BlockPos.containing(item);
        if(!level.hasChunkAt(p)||!level.getBlockState(p.above()).isAir())return false;
        var water=level.getBlockState(p);
        return water.is(Blocks.WATER)&&item.y>=p.getY()+water.getFluidState().getOwnHeight()-.24;
    }

    record Step(float yaw,Vec3 velocity,Vec3 push) {}

    static Step plan(LevelReader level,Vec3 pos,Vec3 velocity,float yaw,Vec3 item) {
        var delta=item.subtract(pos).multiply(1,0,1);
        double distance=delta.length();
        if(distance>4||velocity.lengthSqr()>.16*.16)return null;
        var cell=BlockPos.containing(item);
        if(!level.hasChunkAt(cell))return null;
        double surface=cell.getY()+level.getBlockState(cell).getFluidState().getOwnHeight();
        if(item.y<surface-.24||item.y>surface+.02||pos.y>surface||pos.y<surface-.85)return null;
        var dir=distance<.01?Vec3.directionFromRotation(0,yaw):delta.scale(1/distance);
        float want=(float)(Mth.atan2(dir.z,dir.x)*Mth.RAD_TO_DEG)-90;
        float turn=Mth.approachDegrees(yaw,want,26);
        double angle=Math.abs(Mth.wrapDegrees(turn-want));
        boolean touch=distance<=.4&&angle<18&&Math.abs(item.y-(pos.y+.22))<.22;
        // A short, straight approach only. Require open air above the
        // water and space beyond the snout before giving the item a tap.
        var end=touch?item.add(dir.scale(.8)):item;
        var low=BlockPos.containing(Math.min(pos.x,end.x)-.28,cell.getY(),Math.min(pos.z,end.z)-.28);
        var high=BlockPos.containing(Math.max(pos.x,end.x)+.28,cell.getY(),Math.max(pos.z,end.z)+.28);
        if(!level.hasChunksAt(low,high))return null;
        for(var p:BlockPos.betweenClosed(low,high)) {
            var state=level.getBlockState(p);
            if(!state.is(Blocks.WATER)||!state.getFluidState().isSource()||!level.getBlockState(p.above()).isAir())return null;
        }
        var aim=angle>35||distance<.3?pos:item.subtract(dir.scale(.28));
        var move=Hover.steer(pos,velocity,new Vec3(aim.x,surface-.32,aim.z),.08,.085);
        return new Step(turn,touch?move.scale(.2):move,touch?dir.scale(.04):null);
    }
}
