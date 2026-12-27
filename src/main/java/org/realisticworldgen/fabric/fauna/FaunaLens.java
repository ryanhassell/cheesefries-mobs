package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The same neutral and trace reflections as field samples. No link to a particular survey implementation. */
final class FaunaLens {
    private FaunaLens() {}
    private static final Identifier LENS=Identifier.parse("realistic_worldgen:hand_lens");
    private static final DustParticleOptions NEUTRAL=new DustParticleOptions(0xE6D7B3,.38F);
    private static final DustParticleOptions TRACE=new DustParticleOptions(0xE6D7B3,.44F);

    static boolean held(ItemStack stack) {
        return !stack.isEmpty()&&LENS.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    // A packet can name a different roof or rat. Trace loaded terrain from the player's current view first.
    private static BlockHitResult sight(ServerPlayer player,double reach) {
        if(player.connection==null||!Double.isFinite(reach)||reach<=0)return null;
        var eye=player.getEyePosition(1);
        var end=eye.add(player.getViewVector(1).scale(reach));
        var chunks=player.level().getChunkSource();
        for(int x=Mth.floor(Math.min(eye.x,end.x)-.001)>>4;x<=Mth.floor(Math.max(eye.x,end.x)+.001)>>4;x++)
            for(int z=Mth.floor(Math.min(eye.z,end.z)-.001)>>4;z<=Mth.floor(Math.max(eye.z,end.z)+.001)>>4;z++)
                if(chunks.getChunkNow(x,z)==null)return null;
        return player.pick(reach,1,false) instanceof BlockHitResult hit&&!hit.isInside()&&!hit.isWorldBorderHit()?hit:null;
    }

    private static EntityHitResult firstEntity(ServerPlayer player,Vec3 end) {
        var eye=player.getEyePosition(1);
        var ray=end.subtract(eye);
        return ProjectileUtil.getEntityHitResult(player,eye,end,player.getBoundingBox().expandTowards(ray).inflate(1),
                e->e.isPickable()&&!e.isSpectator(),ray.lengthSqr());
    }

    static BlockHitResult roof(ServerPlayer player,BlockPos pos) {
        var hit=sight(player,Math.min(6,player.blockInteractionRange()));
        return hit!=null&&hit.getType()==HitResult.Type.BLOCK&&hit.getDirection()==Direction.UP
                &&hit.getBlockPos().equals(pos)&&firstEntity(player,hit.getLocation())==null?hit:null;
    }

    static boolean trinket(ServerPlayer player,CaveWoodrat rat) {
        var limit=sight(player,Math.min(5,player.entityInteractionRange()));
        if(limit==null)return false;
        var hit=firstEntity(player,limit.getLocation());
        return hit!=null&&hit.getEntity()==rat&&player.hasLineOfSight(rat)&&point(player,hit.getLocation(),NEUTRAL);
    }

    static boolean mound(ServerPlayer player,BlockHitResult hit,boolean grains) {
        var at=hit.getLocation();
        if(!point(player,at,grains?TRACE:NEUTRAL))return false;
        if(grains) {
            // A second glint stays on the same thin roof, even near a corner.
            var pos=hit.getBlockPos();
            var target=new Vec3(Math.clamp(at.x-.072,pos.getX()+.005,pos.getX()+.995),
                    at.y-.025,Math.clamp(at.z+.034,pos.getZ()+.005,pos.getZ()+.995));
            var other=player.level().clip(new ClipContext(player.getEyePosition(),target,
                    ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
            if(other.getType()==HitResult.Type.BLOCK&&other.getDirection()==Direction.UP&&other.getBlockPos().equals(pos)
                    &&!other.isInside()&&!other.isWorldBorderHit()&&other.getLocation().distanceToSqr(at)<=.12*.12
                    &&firstEntity(player,other.getLocation())==null)
                point(player,other.getLocation(),TRACE);
        }
        return true;
    }

    private static boolean point(ServerPlayer player,Vec3 hit,DustParticleOptions dust) {
        var toward=player.getEyePosition().subtract(hit);
        double distance=toward.length();
        if(!Double.isFinite(distance)||distance<.1)return false;
        var at=hit.add(toward.scale(.035/distance));
        return player.level().sendParticles(player,dust,false,false,at.x,at.y,at.z,1,0,0,0,0);
    }
}
