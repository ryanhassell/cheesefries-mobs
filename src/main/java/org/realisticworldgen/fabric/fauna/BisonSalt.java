package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Spots;

/** PT-4 / NO-18b. A passing adult tastes exposed rock or one dry salt layer.
 * A short step to a pile uses the stroll slot. No path, terrain edits or hunger effects. */
final class BisonSalt {
    static final int DURATION=76,COOLDOWN=2400;
    static final int RETRY=200,LIMIT=60;
    private static final Identifier HALITE=Identifier.fromNamespaceAndPath("realistic_worldgen","halite");
    private static final Identifier PILE=Identifier.fromNamespaceAndPath("realistic_worldgen","salt_pile");
    private final Block mineral,pile;
    private BlockPos face;
    private Spots.Claims claims;
    private int next,started,nextSearch;
    private SaigaRoute.Site site;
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

    private static boolean single(BlockState state) {
        return state.hasProperty(SnowLayerBlock.LAYERS)&&state.getValue(SnowLayerBlock.LAYERS)==1
                &&state.getFluidState().isEmpty();
    }

    private static boolean firm(LevelReader level,BlockPos p) {
        var floor=level.getBlockState(p);
        return floor.getFluidState().isEmpty()&&floor.isCollisionShapeFullBlock(level,p)
                &&!floor.is(Blocks.MAGMA_BLOCK)&&!floor.is(Blocks.CACTUS);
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
            if(!single(salt)||!state.isFaceSturdy(level,rock,Direction.UP)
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

    // Keep all hooves on dry, solid ground along the entire step, including a bull's wider shoulders.
    boolean clear(LevelReader level,Vec3 from,float scale,SaigaRoute.Site s) {
        var stand=s.stand();
        if(Math.abs(from.y-stand.y)>.01||from.distanceToSqr(stand)>1.25*1.25)return false;
        var front=Direction.getApproximateNearest(s.salt().getX()-s.feet().getX(),0,s.salt().getZ()-s.feet().getZ());
        if(!s.salt().equals(contact(level,stand,front.toYRot(),scale)))return false;
        double radius=Bison.WIDE*scale*.5+.05;
        var lo=BlockPos.containing(Math.min(from.x,stand.x)-radius,stand.y,Math.min(from.z,stand.z)-radius);
        var hi=BlockPos.containing(Math.max(from.x,stand.x)+radius,stand.y,Math.max(from.z,stand.z)+radius);
        for(var p:BlockPos.betweenClosed(lo,hi)) {
            if(!loaded(level,p)||!p.equals(s.salt())&&!level.getBlockState(p).isAir()
                    ||!level.getBlockState(p.above()).isAir()||!level.getBlockState(p.above(2)).isAir())return false;
            if(!firm(level,p.below()))return false;
        }
        return true;
    }

    private static SaigaRoute.Site stance(BlockPos p,Vec3 from,float scale) {
        var center=Vec3.atBottomCenterOf(p);
        var side=Direction.getApproximateNearest(from.x-center.x,0,from.z-center.z);
        return new SaigaRoute.Site(p,p.relative(side),center.relative(side,.96*scale),1);
    }

    SaigaRoute.Site reserve(LevelReader level,Vec3 from,float scale,Spots.Claims book,UUID id,RandomSource random,long now) {
        if(pile==null||scale<.99F||scale>1.16F)return null;
        // Only the 25 cells at hoof height. Never walk across a face or turn the herd into a line.
        var cells=Spots.scan(new Spots.LevelEnv(level),BlockPos.containing(from),2,0,random,
                p->loaded(level,p)&&level.getBlockState(p).is(pile)&&from.distanceToSqr(Vec3.atBottomCenterOf(p))>=.8*.8,
                Spots.K_DEFAULT,25);
        var chosen=Spots.pick(random,cells,p->-from.distanceTo(Vec3.atBottomCenterOf(p)),LooseSpots.NEAR_TEMP,p->{
            var s=stance(p,from,scale);
            return book.free(p,LooseSpots.LICK,id,1,now)&&book.free(s.feet(),SaigaRoute.STAND,id,1,now)
                    &&clear(level,from,scale,s);
        });
        if(chosen==null||!book.claim(chosen,LooseSpots.LICK,id,1,now))return null;
        var pick=stance(chosen,from,scale);
        if(book.claim(pick.feet(),SaigaRoute.STAND,id,1,now))return pick;
        book.release(chosen,LooseSpots.LICK,id);
        return null;
    }

    private boolean available(Bison bison) {
        return bison.isAlive()&&!bison.isNoAi()&&!bison.isBaby()&&bison.calm()&&bison.hurtTime==0
                &&bison.doing()==MobBehaviour.Doing.IDLE&&!bison.isInLove()&&!bison.isPassenger()&&!bison.isVehicle()
                &&bison.onGround()&&!bison.isInWater()&&!bison.isInLava()&&!bison.isOnFire()
                &&bison.getNavigation().isDone()&&bison.mind().fear()<.2F;
    }

    private boolean ready(Bison bison) {
        return available(bison)&&bison.getDeltaMovement().horizontalDistanceSqr()<=.0001
                &&(site!=null||bison.mind().need()==Mind.Need.NONE);
    }

    private boolean free(Bison bison) {
        // A lone adult wants company even with no herd to join. A real cohesion order
        // still takes MOVE before this stroll, as do defence and held salt.
        var need=bison.mind().need();
        return (need==Mind.Need.NONE||need==Mind.Need.COMPANY)
                &&!bison.isInPowderSnow&&bison.getLeashData()==null&&!bison.getLookControl().isLookingAtTarget()
                &&bison.mind().noticed(bison,Bison.FRIGHTENED,Bison::wolfAfraid)==null;
    }

    boolean tryStep(Bison bison) {
        int tick=bison.tickCount;
        if(pile==null||site!=null||face!=null||tick<nextSearch||tick<40+80*bison.individual()
                ||bison.level().isClientSide()||bison.work()!=Bison.Work.IDLE||bison.getMoveControl().hasWanted()
                ||bison.getDeltaMovement().horizontalDistanceSqr()>.0001||!available(bison)||!free(bison))return false;
        nextSearch=tick+RETRY+(int)(80*bison.individual());
        if(bison.mind().need()==Mind.Need.NONE&&contact(bison.level(),bison.position(),bison.yBodyRot,bison.getScale())!=null)
            return false;
        var book=Spots.Claims.of(bison.level());
        site=reserve(bison.level(),bison.position(),bison.getScale(),book,bison.getUUID(),bison.getRandom(),bison.level().getGameTime());
        if(site==null)return false;
        claims=book;
        started=tick;
        next=nextSearch;
        return true;
    }

    private boolean ourMove(Bison bison) {
        var move=bison.getMoveControl();
        var stand=site.stand();
        return move.getWantedX()==stand.x&&move.getWantedY()==stand.y&&move.getWantedZ()==stand.z;
    }

    boolean continuing(Bison bison) {
        return site!=null&&bison.tickCount-started<(face==null?LIMIT:DURATION)&&available(bison)&&free(bison)
                &&claims==Spots.Claims.of(bison.level())&&(!bison.getMoveControl().hasWanted()||ourMove(bison));
    }

    // Recheck the swept volume only while moving. During a dip keep both supports
    // and the layer live, with the usual five-tick muzzle and horn check in retain.
    private boolean supported(Bison bison) {
        var level=bison.level();
        if(face==null)return clear(level,bison.position(),bison.getScale(),site);
        if(!loaded(level,site.feet())||!loaded(level,face)
                ||!firm(level,site.feet().below())||!firm(level,face.below()))return false;
        var salt=level.getBlockState(face);
        return salt.is(pile)&&single(salt);
    }

    void step(Bison bison) {
        long now=bison.level().getGameTime();
        if(!continuing(bison)||!claims.refresh(site.salt(),LooseSpots.LICK,bison.getUUID(),now)
                ||!claims.refresh(site.feet(),SaigaRoute.STAND,bison.getUUID(),now)
                ||!supported(bison)) {
            stop(bison);
            return;
        }
        if(face!=null)return;
        var stand=site.stand();
        double speed=bison.getDeltaMovement().horizontalDistance(),gap=bison.position().distanceTo(stand);
        if(gap>.08) {
            // Approach at a walk. A speed proportional to gap alone stalls short of a muzzle's reach.
            if(speed<.028||gap>.35)bison.getMoveControl().setWantedPosition(stand.x,stand.y,stand.z,Math.min(.65,.28+gap));
            return;
        }
        var p=site.salt();
        float yaw=(float)Math.toDegrees(Math.atan2(bison.getX()-p.getX()-.5,p.getZ()+.5-bison.getZ()));
        bison.setYRot(Mth.approachDegrees(bison.getYRot(),yaw,12));
        bison.setYHeadRot(bison.getYRot());
        bison.setYBodyRot(bison.getYRot());
        if(speed<=.003&&Mth.degreesDifferenceAbs(yaw,bison.getYRot())<=2
                &&p.equals(contact(bison.level(),bison.position(),bison.yBodyRot,bison.getScale())))begin(bison,p);
    }

    private void begin(Bison bison,BlockPos spot) {
        face=spot;
        raised=spot.getY()==bison.getBlockY();
        started=bison.tickCount;
        nextSearch=next=started+COOLDOWN;
    }

    Bison.Work update(Bison bison,Bison.Work normal) {
        int tick=bison.tickCount;
        if((mineral==null&&pile==null)||bison.level().isClientSide())return normal;
        if(site!=null) {
            if(!continuing(bison)||normal!=Bison.Work.IDLE&&normal!=Bison.Work.WALK) {
                stop(bison);
                return normal;
            }
            if(face==null)return normal;
        }
        if(face==null) {
            if(tick<next||tick<20||normal!=Bison.Work.IDLE)return normal;
            next=tick+80+(int)(bison.individual()*60);
            if(!ready(bison))return normal;
            var spot=contact(bison.level(),bison.position(),bison.yBodyRot,bison.getScale());
            if(spot==null)return normal;
            var book=Spots.Claims.of(bison.level());
            if(!book.claim(spot,LooseSpots.LICK,bison.getUUID(),1,bison.level().getGameTime()))return normal;
            claims=book;
            begin(bison,spot);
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
        if(site!=null) {
            if(bison.getMoveControl().hasWanted()&&bison.getNavigation().isDone()&&ourMove(bison))
                bison.getMoveControl().setWait();
            site.release(claims,bison.getUUID());
            site=null;
        } else if(face!=null)claims.release(face,LooseSpots.LICK,bison.getUUID());
        face=null;
        claims=null;
    }
}
