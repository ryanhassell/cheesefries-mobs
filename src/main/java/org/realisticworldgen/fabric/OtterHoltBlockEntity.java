package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Lodging;

/** R365, from play: "the river otters should do the same beehive like behavior". THE HOLT KEEPS ITS OTTERS.
 *
 *  R365 already said the word: "they keep a holt under a bank or a root", and KEEP is what this makes true. Until now
 *  an otter that went home stood at the mouth of the hole and lay down outside it, which reads as an animal loitering
 *  by a wall; now it GOES IN, the way a bee goes into a hive and a beaver into its lodge, and the bank is empty while
 *  the family is asleep in it. The machinery is {@link Lodging}, shared with the beaver's lodge rather than written
 *  twice; what is here is only what makes a holt a HOLT.
 *
 *  <h2>A holt is not a lodge, in four ways</h2>
 *  <ul>
 *  <li>ITS DOOR IS ITS MOUTH. A lodge's way in is under the water somewhere round a mound; a holt is an opening in a
 *      bank with a face, and an otter comes out of that face -- into the water in front of it if there is water, onto
 *      the bank beside it if the river has dropped.</li>
 *  <li>ITS HOURS ARE THE OTHER WAY ROUND FROM A BEAVER'S. An otter fishes at dawn and dusk and lies up through the
 *      middle of the day ({@link RiverOtter}), with night shelter instead in local winter.</li>
 *  <li>IT HOLDS A FAMILY, NOT A COLONY: a bitch and her cubs, {@link #CAPACITY}.</li>
 *  <li>IT HAS NO STORE. An otter hoards nothing, so there is no honey to harvest here -- what the block shows is
 *      simply whether anybody is home ({@link OtterHoltBlock#HOME}), which is the thing a player walking a river wants
 *      to know.</li>
 *  </ul> */
public final class OtterHoltBlockEntity extends Lodging {
    /** A family: a bitch and her cubs, or a pair. */
    public static final int CAPACITY=4;
    /** Ticks an otter lies up at least once it is in. Short enough that a player who waits sees one come out. */
    public static final int LIE=600;
    /** How near a player keeps the family in: an otter is warier than a beaver and the bank is open ground. */
    public static final double WARY=4,SNEAK_WARY=2;

    public OtterHoltBlockEntity(BlockPos pos,BlockState state) {super(StreamLife.HOLT_ENTITY,pos,state);}

    @Override protected int capacity() {return CAPACITY;}
    @Override protected boolean accepts(Mob mob) {return mob instanceof RiverOtter;}

    @Override protected Stay arriving(Mob mob) {
        var otter=(RiverOtter)mob;
        otter.goneHome(getBlockPos());
        var pos=getBlockPos();
        if(level!=null) level.playSound(null,pos,SoundEvents.ROOTED_DIRT.breakSound().orElseThrow().value(),SoundSource.NEUTRAL,.35F,1.4F);
        return new Stay(save(otter,RealisticWorldgen.LOGGER),0,LIE,false);
    }

    /** RL-25. A wet crossing belongs to the admission itself, never the approach or a refused visit. */
    @Override public boolean take(Mob mob) {
        var body=mob.getBoundingBox();
        if(!super.take(mob)) return false;
        if(level instanceof ServerLevel server&&getBlockState().getBlock() instanceof OtterHoltBlock) {
            var surface=entrySurface(server,getBlockPos(),getBlockState().getValue(OtterHoltBlock.FACING),body);
            if(surface!=null) {
                server.sendParticles(ParticleTypes.BUBBLE,surface.x,surface.y-.20,surface.z,4,.07,.04,.07,.012);
                ripple(server,surface.x,surface.y,surface.z);
            }
        }
        return true;
    }

    /** HoltGoal also admits from dry banks. Only disturb open water under the animal at the actual mouth. */
    static Vec3 entrySurface(LevelReader level,BlockPos home,Direction facing,AABB body) {
        int y=net.minecraft.util.Mth.floor(body.minY);
        if(y>home.getY()||y<home.getY()-1) return null;
        var water=home.relative(facing).atY(y);
        var lip=new AABB(water).deflate(.10,0,.10);
        if(!body.intersects(lip)||!OtterReach.clear(level,Vec3.atCenterOf(water),0)) return null;
        double surface=y+(double)level.getFluidState(water).getOwnHeight();
        if(body.minY>=surface) return null;
        var contact=lip.intersect(body).getCenter();
        return new Vec3(contact.x,surface,contact.z);
    }

    private static void ripple(ServerLevel level,double x,double waterY,double z) {
        level.sendParticles(ParticleTypes.SPLASH,x,waterY+.07,z,3,.08,.015,.08,.02);
    }

    /** RL-25. A quiet observer can wait closer. Test each player before picking the nearest so a
     *  crouched observer cannot mask someone walking up behind them. */
    static boolean disturbs(double distanceSqr,boolean sneaking) {
        double range=sneaking?SNEAK_WARY:WARY;
        return distanceSqr<range*range;
    }

    static boolean outHours(float at) {return outHours(OtterRhythm.at(at,false));}
    static boolean outHours(OtterRhythm rhythm) {return rhythm!=OtterRhythm.REST;}

    @Override protected boolean open(ServerLevel level,BlockPos pos) {
        if(!outHours(OtterRhythm.at(level,pos))) return false;
        double x=pos.getX()+.5,y=pos.getY(),z=pos.getZ()+.5;
        return level.getNearestPlayer(x,y,z,WARY,p->p.isAlive()&&!p.isSpectator()
                &&disturbs(p.distanceToSqr(x,y,z),p.isShiftKeyDown()))==null;
    }

    @Override protected void cameOut(ServerLevel level,BlockPos pos,Entity entity,Stay stay,boolean emergency) {
        if(entity instanceof RiverOtter otter) otter.cameOut(pos);
        level.playSound(null,entity.blockPosition(),SoundEvents.PLAYER_SPLASH,SoundSource.NEUTRAL,.3F,1.5F);
    }

    /** One stroke on a normal departure. Leave dry exits, emergencies and crowded mouths to normal AI. */
    @Override protected void exited(ServerLevel level,BlockPos door,Entity entity,Stay stay,boolean emergency) {
        if(emergency||!(entity instanceof RiverOtter otter)||otter.isNoAi()||!otter.isAlive()) return;
        var state=getBlockState();
        if(!(state.getBlock() instanceof OtterHoltBlock)) return;
        var facing=state.getValue(OtterHoltBlock.FACING);
        var body=otter.getBoundingBox();
        var push=stroke(level,getBlockPos(),door,facing,body);
        if(push==null) return;
        var lane=body.expandTowards(facing.getStepX(),.35,facing.getStepZ());
        if(!level.getEntities(otter,lane,EntitySelector.NO_SPECTATORS).isEmpty()) return;
        otter.setYRot(facing.toYRot());
        otter.setYBodyRot(otter.getYRot());
        otter.setYHeadRot(otter.getYRot());
        otter.setDeltaMovement(push);
        level.sendParticles(ParticleTypes.BUBBLE,otter.getX(),otter.getY()+.22,otter.getZ(),6,.12,.08,.12,.015);
        ripple(level,otter.getX(),door.getY()+(double)level.getFluidState(door).getOwnHeight(),otter.getZ());
    }

    /** At .9 swim drag this impulse coasts at most one block horizontally. Check both ends of
     *  that lane and the air above before adding any motion. A high bank may have a lower door. */
    static Vec3 stroke(LevelReader level,BlockPos home,BlockPos door,Direction facing,AABB body) {
        int dx=door.getX()-home.getX(),dz=door.getZ()-home.getZ();
        int out=dx*facing.getStepX()+dz*facing.getStepZ();
        if(out<1||out>3||dx!=out*facing.getStepX()||dz!=out*facing.getStepZ()
                ||door.getY()>home.getY()||door.getY()<home.getY()-4
                ||body.getXsize()>=1||body.getZsize()>=1) return null;
        double radius=Math.max(body.getXsize(),body.getZsize())*.5;
        for(int step=0;step<=1;step++) {
            var at=door.relative(facing,step);
            if(!OtterReach.clear(level,Vec3.atCenterOf(at),radius)
                    ||level.getFluidState(at).getOwnHeight()<body.maxY-at.getY()) return null;
        }
        return new Vec3(.10*facing.getStepX(),.035,.10*facing.getStepZ());
    }

    /** A holt with cubs in it is heard before it is seen: the thin whistle through the bank. */
    @Override protected void murmur(ServerLevel level,BlockPos pos) {
        if(level.getRandom().nextInt(1100)!=0) return;
        level.playSound(null,pos,SoundEvents.FOX_SNIFF,SoundSource.NEUTRAL,.3F,1.6F+level.getRandom().nextFloat()*.3F);
    }

    /** The bank says whether the family is at home: fresh bedding and eyes in the dark of the mouth. */
    @Override protected void occupancy(boolean in) {
        if(level==null) return;
        var pos=getBlockPos();
        var state=level.getBlockState(pos);
        if(!(state.getBlock() instanceof OtterHoltBlock)) return;
        if(state.getValue(OtterHoltBlock.HOME)!=in) level.setBlock(pos,state.setValue(OtterHoltBlock.HOME,in),3);
    }

    /** A returning resident can still find the entrance during the daytime closure. */
    @Override public BlockPos door(Level level) {return findDoor(level,getBlockPos(),false);}

    @Override public BlockPos door(Level level,BlockPos at,boolean emergency) {
        // Lodging caches a look for 20 ticks. Somebody may have stood up since the last one.
        if(!emergency&&level instanceof ServerLevel server&&!open(server,at)) return null;
        var door=findDoor(level,at,emergency);
        if(door!=null&&!emergency&&!level.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class,
                new AABB(door),EntitySelector.NO_SPECTATORS).isEmpty()) return null;
        return door;
    }

    /** WHERE AN OTTER COMES OUT: out of the mouth, which is the one face of a holt that is not bank. The water in
     *  front of it first -- an otter leaves a holt by slipping into the river -- then the bank beside it, a block up or
     *  down, for a holt whose river has dropped; and in an emergency the block over the mouth, because the alternative
     *  is an otter left inside a bank that is being taken apart. */
    private static BlockPos findDoor(Level level,BlockPos at,boolean emergency) {
        var state=level.getBlockState(at);
        var mouth=state.getBlock() instanceof OtterHoltBlock?state.getValue(OtterHoltBlock.FACING):Direction.NORTH;
        var cursor=new BlockPos.MutableBlockPos();
        // The river in front of the mouth, which is where an otter leaves a holt: a holt sits above the waterline, so
        // the water is looked for DOWN as well as out -- the generated holts stand up to four blocks over their river.
        for(int out=1;out<=3;out++) for(int dy=0;dy>=-4;dy--) {
            cursor.set(at.getX()+mouth.getStepX()*out,at.getY()+dy,at.getZ()+mouth.getStepZ()*out);
            if(!emergency&&!level.hasChunkAt(cursor)) continue;
            if(level.getFluidState(cursor).is(FluidTags.WATER)&&level.getBlockState(cursor).getCollisionShape(level,cursor).isEmpty())
                return cursor.immutable();
        }
        // Failing that, the bank in front of the mouth. This is the one that matters and the first version left it out:
        // a holt in a dry bank found no water and then asked the ring, whose eight columns are mostly the bank itself,
        // so the family could not come out at all.
        for(int out=1;out<=2;out++) for(int dy:new int[]{0,-1,1,-2}) {
            cursor.set(at.getX()+mouth.getStepX()*out,at.getY()+dy,at.getZ()+mouth.getStepZ()*out);
            if((emergency||level.hasChunkAt(cursor))&&standable(level,cursor)) return cursor.immutable();
        }
        int start=level.getRandom().nextInt(RING.length);
        for(int dy=1;dy>=-2;dy--) for(int k=0;k<RING.length;k++) {
            int[] d=RING[(start+k)%RING.length];
            cursor.set(at.getX()+d[0],at.getY()+dy,at.getZ()+d[1]);
            if((emergency||level.hasChunkAt(cursor))&&standable(level,cursor)) return cursor.immutable();
        }
        if(emergency) {
            var above=at.above();
            if(level.getBlockState(above).getCollisionShape(level,above).isEmpty()) return above;
        }
        return null;
    }
    /** The eight columns round the holt: a bank is narrow, so an otter never surfaces far from its own door. */
    private static final int[][] RING=ring(1);
}
