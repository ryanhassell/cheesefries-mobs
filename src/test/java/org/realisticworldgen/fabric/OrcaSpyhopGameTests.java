package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BlowGoal;

public class OrcaSpyhopGameTests {
    private static final class Pod implements AutoCloseable {
        final ServerLevel level;
        final BlockPos top;
        final Orca cow,calf;
        final boolean reverse;
        final int end;
        Pod(GameTestHelper helper,int height,boolean reverse) {
            this(helper,height,reverse,16);
        }
        Pod(GameTestHelper helper,int height,boolean reverse,int end) {
            this.end=end;
            this.reverse=reverse;
            level=helper.getLevel();
            var origin=helper.absolutePos(new BlockPos(3,height,3));
            top=swimLane(level,origin);
            // This pool extends beyond the tiny GameTest template. Initialize its whole
            // clearance volume, including the air checked by a rising orca.
            for(var p:BlockPos.betweenClosed(top.offset(-5,-7,-8),top.offset(6,3,end)))
                level.setBlock(p,(p.getY()<top.getY()?Blocks.WATER:Blocks.AIR).defaultBlockState(),18);
            cow=add(false,0,0);
            calf=add(true,Orca.FLANK,-1.4);
            helper.assertTrue(calf.teacher()==cow,"initial flank and teacher selected");
        }
        // A template can straddle the edge of the server's entity-ticking area.
        // Writing water there loads blocks, but crossing into an untracked chunk
        // hides the teacher from a calf even when both entities are ticked manually.
        // Center the swimming path inside two already ticking chunks.
        private static BlockPos swimLane(ServerLevel level,BlockPos origin) {
            var center=ChunkPos.containing(origin);
            var entities=level.getEntityManager();
            for(int r=0;r<=3;r++) for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                var start=new ChunkPos(center.x()+dx,center.z()+dz);
                if(entities.isTicking(start)&&entities.isTicking(new ChunkPos(start.x(),start.z()+1)))
                    return new BlockPos(start.getMinBlockX()+7,origin.getY(),start.getMinBlockZ()+5);
            }
            throw new AssertionError("no tracked orca swim lane near "+origin);
        }
        Orca add(boolean baby,double x,double z) {
            var animal=GreatWhales.ORCA.create(level,EntitySpawnReason.COMMAND);
            animal.getRandom().setSeed((long)top.getY()*31+(baby?1:0));
            animal.setSilent(true);
            animal.setBaby(baby);
            if(baby) {
                // Start on the animal's actual flank, even on a tick where it still steers toward the teacher.
                var uuid=animal.getUUID();
                animal.setUUID(new java.util.UUID(uuid.getMostSignificantBits(),(uuid.getLeastSignificantBits()&~1L)|(x>0?1:0)));
            }
            animal.setNoAi(true);
            animal.snapTo(Vec3.atBottomCenterOf(top).add(x,-animal.getBbHeight()-Orca.SURFACED,z));
            animal.tick();
            animal.setNoAi(false);
            animal.tickCount=Orca.DOWN+1+(animal.getId()&1);
            animal.setYRot(0);
            animal.setXRot(0);
            animal.yHeadRot=animal.yBodyRot=0;
            animal.setDeltaMovement(Vec3.ZERO);
            animal.getMoveControl().setWantedPosition(animal.getX(),animal.getY(),animal.getZ(),0);
            level.addFreshEntity(animal);
            return animal;
        }
        void step() {
            advance(reverse?calf:cow);
            advance(reverse?cow:calf);
        }
        void advance(Orca animal) {
            animal.tickCount++;
            animal.tick();
            if(animal.isAlive()&&level.getEntity(animal.getUUID())!=animal)
                throw new AssertionError("live orca left tracked swim lane at "+animal.position());
        }
        // Skip just the interval underwater between breaths. Run both real goals through sounding
        // before starting the next approach on their own clocks.
        void resurface(Orca animal,int wait) {
            for(int t=0;t<150&&animal.blowGoal().breath()!=BlowGoal.Breath.DOWN;t++) animal.blowGoal().tick();
            animal.tickCount+=wait;
            animal.snapTo(Vec3.atBottomCenterOf(top).add(animal==calf?Orca.FLANK:0,
                    -animal.getBbHeight()-Orca.SURFACED,animal==calf?-1.4:0));
            animal.setDeltaMovement(Vec3.ZERO);
            animal.setYRot(0);
            animal.yHeadRot=animal.yBodyRot=0;
            animal.getMoveControl().setWantedPosition(animal.getX(),animal.getY(),animal.getZ(),0);
        }
        void begin(GameTestHelper helper) {
            for(int i=0;i<60&&!calf.lookout().active();i++) step();
            helper.assertTrue(calf.lookout().active()&&cow.lookout().active(),"shared lesson at "+top+" teacher="+(calf.teacher()==cow)
                    +" blows="+cow.blows()+"/"+calf.blows()+" targets="+cow.getTarget()+"/"+calf.getTarget()+" "+cow.working()+"/"+cow.phase()
                    +" "+calf.working()+"/"+calf.phase()+" offsets "+cow.position().subtract(Vec3.atBottomCenterOf(top))+" "+calf.position().subtract(Vec3.atBottomCenterOf(top)));
        }
        void released(GameTestHelper helper) {
            helper.assertTrue(!cow.lookout().active()&&!calf.lookout().active(),"both released");
            helper.assertTrue(cow.raised()==0&&calf.raised()==0,"no stale signal");
        }
        @Override public void close() {
            cow.discard();
            calf.discard();
            for(var p:BlockPos.betweenClosed(top.offset(-5,-7,-8),top.offset(6,3,end)))
                level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        }
    }

    @GameTest
    public void calfCopiesItsOwnTeacherBetweenSecondBlowAndDive(GameTestHelper helper) {
        for(boolean reverse:new boolean[]{false,true}) try(var pod=new Pod(helper,48,reverse)) {
            var cow=pod.cow;
            var calf=pod.calf;
            helper.assertTrue(calf.getBbHeight()==.9F&&cow.getBbHeight()==1.9F&&calf.getAgeScale()==.5F,
                    "surface heights and calf scale used by the pose test");
            int adultPeak=-1,youngPeak=-1,adultBlowTicks=0,calfBlowTicks=0;
            double cruise=0,slowest=1;
            boolean together=false;
            for(int t=0;t<100;t++) {
                var a=cow.position();
                var b=calf.position();
                pod.step();
                helper.assertTrue(a.distanceTo(cow.position())<.28&&b.distanceTo(calf.position())<.28,"no teleport");
                if(cow.blowGoal().blowing()) adultBlowTicks++;
                if(calf.blowGoal().blowing()) calfBlowTicks++;
                if(cow.phase()>.3&&cow.phase()<.5) cruise=Math.max(cruise,cow.getDeltaMovement().horizontalDistance());
                if(cow.lookout().active()) {
                    helper.assertTrue(cow.blows()==2&&calf.blows()==2,"both second puffs already delivered");
                    helper.assertTrue(cow.working()==Orca.Work.BLOW&&calf.working()==Orca.Work.BLOW,"same breath state");
                    helper.assertTrue(!cow.getBoundingBox().intersects(calf.getBoundingBox()),"separated bodies");
                    helper.assertTrue(Math.abs(cow.getY()+cow.getBbHeight()+Orca.SURFACED-pod.top.getY())<.45,
                            "vertical breath height unchanged");
                    slowest=Math.min(slowest,cow.getDeltaMovement().horizontalDistance());
                }
                if(cow.raised()>.98&&adultPeak<0) adultPeak=t;
                if(calf.raised()<-.98&&youngPeak<0) youngPeak=t;
                if(cow.raised()>.25&&calf.raised()<-.25) together=true;
                if(cow.working()==Orca.Work.DIVE&&calf.working()==Orca.Work.DIVE) break;
            }
            helper.assertTrue(adultPeak>0&&youngPeak-adultPeak>=4&&youngPeak-adultPeak<=8&&together,
                    "teacher first "+adultPeak+" calf "+youngPeak);
            helper.assertTrue(cruise>.08&&slowest<.045,"ease forward motion "+cruise+" to "+slowest);
            helper.assertTrue(adultBlowTicks==Orca.UP+1&&calfBlowTicks==Orca.UP+1,"full timed breath "+adultBlowTicks+" "+calfBlowTicks);
            helper.assertTrue(cow.blows()==2&&calf.blows()==2&&cow.working()==Orca.Work.DIVE&&calf.working()==Orca.Work.DIVE,"normal dive");
            pod.released(helper);
        }
        helper.succeed();
    }

    @GameTest
    public void overheadIceOrShallowShelfLeavesBothBreathsAlone(GameTestHelper helper) {
        for(boolean ice:new boolean[]{true,false}) try(var pod=new Pod(helper,65,ice)) {
            int y=ice?0:-5;
            for(var p:BlockPos.betweenClosed(pod.top.offset(-2,y,0),pod.top.offset(2,y,10)))
                pod.level.setBlock(p,(ice?Blocks.ICE:Blocks.STONE).defaultBlockState(),18);
            for(int i=0;i<85;i++) {
                pod.step();
                pod.released(helper);
            }
            helper.assertTrue(pod.cow.blows()==2&&pod.calf.blows()==2,"normal puffs under blocked conditions");
        }
        helper.succeed();
    }

    @GameTest
    public void interruptedLessonsReleaseBothAnimals(GameTestHelper helper) {
        for(int i=0;i<6;i++) try(var pod=new Pod(helper,82,i%2==0)) {
            pod.begin(helper);
            for(int age=0;age<9;age++) pod.step();
            switch(i) {
                case 0->pod.cow.hurtServer(pod.level,pod.cow.damageSources().generic(),1F);
                case 1->pod.calf.setBaby(false);
                case 2->pod.calf.snapTo(pod.calf.position().add(0,0,-6));
                case 3->pod.level.setBlock(BlockPos.containing(pod.cow.getX(),pod.top.getY()+1,pod.cow.getZ()),Blocks.STONE.defaultBlockState(),18);
                case 4->pod.calf.discard();
                case 5->pod.cow.setTarget(pod.calf);
            }
            if(i!=4) pod.step();
            pod.released(helper);
            helper.assertTrue(pod.cow.blows()==2,"no extra blow on interruption");
        }
        helper.succeed();
    }

    @GameTest
    public void skipTheNextSurfacingThenTeachAgain(GameTestHelper helper) {
        for(boolean reverse:new boolean[]{false,true}) try(var pod=new Pod(helper,116,reverse)) {
            pod.begin(helper);
            for(int t=0;t<40;t++) pod.step();
            pod.released(helper);
            pod.resurface(pod.cow,Orca.DOWN);
            pod.resurface(pod.calf,Orca.DOWN);
            for(int t=0;t<86;t++) {
                pod.step();
                pod.released(helper);
            }
            helper.assertTrue(pod.cow.blows()==4&&pod.calf.blows()==4,"cooldown allows a second normal breath cycle");
            pod.resurface(pod.cow,OrcaSpyhop.REST);
            pod.resurface(pod.calf,OrcaSpyhop.REST);
            pod.begin(helper);
            helper.assertTrue(pod.cow.blows()==6&&pod.calf.blows()==6,"another lesson after rest");
        }
        helper.succeed();
    }

    @GameTest
    public void pairStartingBelowTheSurfaceCanAlsoLearn(GameTestHelper helper) {
        try(var pod=new Pod(helper,133,true,30)) {
            var adult=pod.cow;
            var young=pod.calf;
            adult.snapTo(adult.position().add(0,-2.0,0));
            young.snapTo(young.position().add(0,-2.4,0));
            for(var animal:new Orca[]{adult,young})
                animal.getMoveControl().setWantedPosition(animal.getX(),animal.getY(),animal.getZ(),0);
            for(int t=0;t<110&&!young.lookout().active();t++) pod.step();
            helper.assertTrue(young.lookout().active()&&adult.lookout().active(),"lift after rising "+adult.position()
                    +" "+young.position()+" ticks "+adult.phase()+" "+young.phase());
            for(int t=0;t<16;t++) pod.step();
            helper.assertTrue(young.raised()<-.9&&adult.raised()<.6,"both settle at the surface");
        }
        helper.succeed();
    }

    @GameTest
    public void aHighRidingAdultNeedsAnotherBlockOfHeadroom(GameTestHelper helper) {
        try(var pod=new Pod(helper,150,false)) {
            pod.begin(helper);
            for(int i=0;i<7;i++) pod.step();
            var adult=pod.cow;
            helper.assertTrue(adult.raised()>.7,"partway up");
            adult.snapTo(adult.position().add(0,.40,0));
            adult.lookout().tick();
            helper.assertTrue(adult.lookout().active(),"clear above the new height");
            pod.level.setBlock(BlockPos.containing(adult.getX(),pod.top.getY()+3,adult.getZ()+1),Blocks.STONE.defaultBlockState(),18);
            adult.lookout().tick();
            pod.released(helper);
        }
        helper.succeed();
    }

    @GameTest
    public void oneCalfAtATimeAndPausedPartnersLetGo(GameTestHelper helper) {
        try(var pod=new Pod(helper,99,false)) {
            var sibling=pod.add(true,-Orca.FLANK,-1.4);
            try {
                for(int i=0;i<57;i++) {
                    pod.step();
                    pod.advance(sibling);
                }
                helper.assertTrue(pod.calf.lookout().active()&&pod.cow.lookout().active(),"one pair");
                helper.assertTrue(sibling.teacher()==pod.cow&&sibling.blows()==2&&!sibling.lookout().active(),"waiting sibling");
                for(int i=0;i<4;i++) pod.advance(pod.cow);
                pod.released(helper);
                helper.assertFalse(sibling.lookout().active(),"third animal excluded");
            } finally {sibling.discard();}
        }
        helper.succeed();
    }
}
