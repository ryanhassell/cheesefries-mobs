package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A hanging member may be several blocks above its flock's one hitbox. */
final class BatSight {
    private BatSight() {}
    private static final int LIMIT=10;

    // Only after the journal's ordinary entity pick missed. The same clipped ray stops at walls.
    static CaveColony find(ServerLevel level,ServerPlayer player,Vec3 eye,BlockHitResult stop) {
        if(!player.isScoping()||player.getCamera()!=player||stop.getType()!=HitResult.Type.BLOCK
                ||stop.getDirection()!=Direction.DOWN
                ||!level.getGameRules().get(GameRules.SPAWN_MOBS))return null;
        var cell=stop.getBlockPos().below();
        var end=stop.getLocation();
        if(end.y<=eye.y||eye.y>=cell.getY()+1)return null;
        for(var bats:level.getEntitiesOfClass(CaveColony.class,new AABB(cell).inflate(LIMIT))) {
            if(!bats.isAlive()||!bats.isPickable()||bats.isInvisible()||bats.isInvisibleTo(player)
                    ||!bats.restingBats()||eye.distanceToSqr(bats.position())>32*32)continue;
            int count=Math.min(120,bats.count());
            int first=firstMember(level,bats.blockPosition(),cell,count);
            if(first>=0&&aimed(cell,eye,end,bats.seed(),first,count))return bats;
        }
        return null;
    }

    // Resting BatModel, relative to the air cell floor. The .44 render origin is below
    // the head. Test just the head and visible torso, inset slightly inside the model.
    private static final AABB HEAD=new AABB(-.124,.723,-.062,.124,.909,.062);
    private static final AABB BODY=new AABB(-.093,.910,-.062,.093,.999,.062);

    static boolean aimed(BlockPos cell,Vec3 eye,Vec3 end,int seed,int first,int count) {
        for(int i=first;i<Math.min(first+4,count);i++) {
            int slot=i-first;
            var base=Vec3.atBottomCenterOf(cell).add(slot<2?-.247:.247,0,(slot&1)==0?-.247:.247);
            // Undo CaveColonyRenderer's heading. Both boxes are symmetric about X and Z.
            float angle=51*Mth.sin(i*2.39996F+(seed&127))*Mth.DEG_TO_RAD;
            var from=eye.subtract(base).yRot(angle);
            var to=end.subtract(base).yRot(angle);
            if(HEAD.clip(from,to).isPresent()||BODY.clip(from,to).isPresent())return true;
        }
        return false;
    }

    // A prefix of the renderer's radius-18 order. Never guess past a missing chunk.
    static int firstMember(LevelReader level,BlockPos home,BlockPos cell,int count) {
        int d=home.distManhattan(cell);
        if(d>LIMIT||count<=0||!level.hasChunksAt(home.offset(-d,0,-d),home.offset(d,0,d)))return -1;
        int first=0;
        for(var p:BlockPos.withinManhattan(home,d)) {
            if(!level.getBlockState(p).isAir())continue;
            var roof=p.above();
            if(!level.getBlockState(roof).isFaceSturdy(level,roof,Direction.DOWN))continue;
            if(p.equals(cell))return first;
            if((first+=4)>=count)return -1;
        }
        return -1;
    }
}
