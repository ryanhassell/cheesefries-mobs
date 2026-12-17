package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;

import java.util.Objects;

/** Runs on the test world's grass platform. The player stays on dry land. */
public final class WarningProbe {
    private final ServerLevel level;
    private final ServerPlayer player;
    private final BlockPos center;
    private final float health;
    private final Crocodile parent,young;
    private Hippo hippo;
    private int guarded,yawn,charge;
    private boolean hit;

    public WarningProbe(ServerLevel level,ServerPlayer player,BlockPos center) {
        this.level=level;
        this.player=player;
        this.center=center;
        health=player.getHealth();
        parent=Objects.requireNonNull(CrocodileContent.CROCODILE.create(level,EntitySpawnReason.COMMAND));
        young=Objects.requireNonNull(CrocodileContent.CROCODILE.create(level,EntitySpawnReason.COMMAND));
        parent.setPos(center.getX()+.5,center.getY(),center.getZ()+.5);
        young.setPos(center.getX()+2,center.getY(),center.getZ()+.5);
        young.setAge(-24000);
        young.setNoAi(true);
        level.addFreshEntity(parent);
        level.addFreshEntity(young);
    }

    public boolean observe() {
        if(!hit&&player.getHealth()<health)throw new AssertionError("A warning hurt the player");
        if(hippo==null) {
            if(parent.tickCount>110)throw new AssertionError("Missing hatchling guard "+parent.work());
            if(parent.tellSync()!=0||parent.getTarget()!=null||parent.work()==Crocodile.Work.LUNGE)
                throw new AssertionError("Hatchling guard escalated");
            if(parent.work()==Crocodile.Work.STAND)guarded++;
            if(guarded<8)return false;
            young.discard();
            parent.discard();
            for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++) {
                level.setBlockAndUpdate(center.offset(dx,-2,dz),Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(center.offset(dx,-1,dz),Blocks.WATER.defaultBlockState());
            }
            hippo=Objects.requireNonNull(HippoContent.HIPPO.create(level,EntitySpawnReason.COMMAND));
            hippo.setPos(center.getX()+.5,center.getY()-.9,center.getZ()+.5);
            level.addFreshEntity(hippo);
            return false;
        }
        if(hippo.tickCount>210)throw new AssertionError("Hippo "+hippo.work()+" yawn="+yawn+" charge="+charge);
        if(hippo.work()==Hippo.Work.YAWN)yawn=Math.max(yawn,hippo.tellSync());
        if(hippo.work()==Hippo.Work.CHARGE_TELL)charge=Math.max(charge,hippo.tellSync());
        if(!hit) {
            if(charge>0||hippo.work()==Hippo.Work.CHARGE)throw new AssertionError("Unprovoked charge");
            if(yawn>=34&&hippo.tellSync()==0) {
                hit=hippo.hurtServer(level,level.damageSources().playerAttack(player),1);
                if(!hit)throw new AssertionError("Hippo hit rejected");
            }
            return false;
        }
        if(charge<16)return false;
        hippo.discard();
        for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++) {
            level.setBlockAndUpdate(center.offset(dx,-1,dz),Blocks.GRASS_BLOCK.defaultBlockState());
            level.setBlockAndUpdate(center.offset(dx,-2,dz),Blocks.AIR.defaultBlockState());
        }
        System.out.println("WILDLIFE_WARNINGS_OK guard="+guarded+" yawn="+yawn+" charge="+charge);
        return true;
    }
}
