package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Spots;

/** PT-4. A passing adult tastes exposed rock or a dry single salt layer within reach during an idle pause.
 * No new goal, path, terrain edits or hunger effects. */
final class BisonSalt {
    static final int DURATION=76,COOLDOWN=2400;
    private static final Identifier HALITE=Identifier.fromNamespaceAndPath("realistic_worldgen","halite");
    private static final Identifier PILE=Identifier.fromNamespaceAndPath("realistic_worldgen","salt_pile");
    private final Block mineral,pile;
    private BlockPos face;
    private Spots.Claims claims;
    private int next,started;
    private boolean raised;

    BisonSalt() {this(BuiltInRegistries.BLOCK.getValue(HALITE),BuiltInRegistries.BLOCK.getValue(PILE));}
    BisonSalt(Block mineral) {this(mineral,null);}
    BisonSalt(Block mineral,Block pile) {
        this.mineral=mineral==Blocks.AIR?null:mineral;
        this.pile=pile==Blocks.AIR?null:pile;
    }

    private static boolean loaded(LevelReader level,BlockPos p) {
        return level instanceof ServerLevel server
                ?server.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)!=null
                :level.hasChunkAt(p);
    }

    // The lowest edge of the lowered muzzle spans .44 blocks at cow scale. Keep
    // the whole stroke on a single flat top, even for a bull or a diagonal stance.
    BlockPos contact(LevelReader level,Vec3 feet,float yaw,float scale) {
        if((mineral==null&&pile==null)||scale<.99F||scale>1.16F)return null;
        int y=Mth.floor(feet.y);
        if(feet.y-y>.01)return null;
        double x=feet.x-.96*scale*Mth.sin(yaw*Mth.DEG_TO_RAD);
        double z=feet.z+.96*scale*Mth.cos(yaw*Mth.DEG_TO_RAD);
        var rock=BlockPos.containing(x,y-1,z);
        if(Math.abs(x-rock.getX()-.5)>.5-.27*scale||Math.abs(z-rock.getZ()-.5)>.5-.27*scale
                ||!loaded(level,rock))return null;
        var state=level.getBlockState(rock);
        if(!state.getFluidState().isEmpty())return null;
        var face=rock;
        var salt=pile==null?null:level.getBlockState(rock.above());
        if(salt!=null&&salt.is(pile)) {
            // Only the first layer has no collision under the front hooves.
            if(!salt.hasProperty(SnowLayerBlock.LAYERS)||salt.getValue(SnowLayerBlock.LAYERS)!=1
                    ||!salt.getFluidState().isEmpty()||!state.isFaceSturdy(level,rock,Direction.UP)
                    ||state.is(Blocks.MAGMA_BLOCK)||state.is(Blocks.CACTUS))return null;
            face=rock.above();
        } else if(mineral==null||!state.is(mineral))return null;
        // Clearance for the head, horns and beard as the head swings down and back.
        for(var p:BlockPos.betweenClosed(BlockPos.containing(x-.85*scale,y,z-.85*scale),
                BlockPos.containing(x+.85*scale,y,z+.85*scale))) {
            if(!loaded(level,p)||(!p.equals(face)&&!level.getBlockState(p).isAir())
                    ||!level.getBlockState(p.above()).isAir())return null;
        }
        return face;
    }

    private boolean ready(Bison bison) {
        return bison.isAlive()&&!bison.isNoAi()&&!bison.isBaby()&&bison.calm()&&bison.hurtTime==0
                &&bison.doing()==MobBehaviour.Doing.IDLE&&!bison.isInLove()&&!bison.isPassenger()&&!bison.isVehicle()
                &&bison.onGround()&&!bison.isInWater()&&!bison.isInLava()&&!bison.isOnFire()
                &&bison.getNavigation().isDone()&&bison.getDeltaMovement().horizontalDistanceSqr()<=.0001
                &&bison.mind().need()==Mind.Need.NONE&&bison.mind().fear()<.2F;
    }

    Bison.Work update(Bison bison,Bison.Work normal) {
        int tick=bison.tickCount;
        if((mineral==null&&pile==null)||bison.level().isClientSide())return normal;
        if(face==null) {
            if(tick<next||tick<20||normal!=Bison.Work.IDLE)return normal;
            next=tick+80+(int)(bison.individual()*60);
            if(!ready(bison))return normal;
            var spot=contact(bison.level(),bison.position(),bison.yBodyRot,bison.getScale());
            if(spot==null)return normal;
            var book=Spots.Claims.of(bison.level());
            if(!book.claim(spot,LooseSpots.LICK,bison.getUUID(),1,bison.level().getGameTime()))return normal;
            face=spot;
            raised=spot.getY()==bison.getBlockY();
            claims=book;
            started=tick;
            next=tick+COOLDOWN;
        } else if(normal!=Bison.Work.IDLE||tick-started>=DURATION||!ready(bison)
                ||(tick-started)%5==0&&!retain(bison)) {
            stop(bison);
            return normal;
        }
        return raised?Bison.Work.LICK_PILE:Bison.Work.LICK;
    }

    private boolean retain(Bison bison) {
        return raised==(face.getY()==bison.getBlockY())
                &&face.equals(contact(bison.level(),bison.position(),bison.yBodyRot,bison.getScale()))
                &&claims.refresh(face,LooseSpots.LICK,bison.getUUID(),bison.level().getGameTime());
    }

    void stop(Bison bison) {
        if(face!=null)claims.release(face,LooseSpots.LICK,bison.getUUID());
        face=null;
        claims=null;
    }
}
