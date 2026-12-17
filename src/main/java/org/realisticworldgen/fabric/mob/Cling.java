package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.wood.Hollows;

/** R303, R306, R307. AN ANIMAL ON THE SIDE OF A TREE: where it is on the bark, and how it gets about on it.
 *
 *  A woodpecker clings to a trunk and hitches up it; a squirrel runs up it, runs down it head first, and goes round it to
 *  keep the trunk between itself and whatever is coming. Vanilla has one way of being on a wall -- the spider's, which is
 *  a ground walker that is allowed to keep walking when it bumps into something -- and it cannot do any of that: it does
 *  not know which side of the tree it is on, cannot face the bark, and cannot go ROUND. So this holds the three numbers
 *  that ARE an animal on a tree -- which trunk column, which face of it, and how high -- and puts the animal there every
 *  tick, pressed to the bark and facing it.
 *
 *  <h2>Going round</h2>
 *  {@link #turnTo} takes the animal to another face of the same trunk, and it goes ROUND THE CORNER rather than jumping:
 *  for a few ticks its position runs along the outside of the trunk from one face to the corner and on to the next, and
 *  it turns as it goes. A face on the far side is two corners away and is gone round in two. That arc, repeated as a
 *  player walks round the tree, is the spiral R306 asks a squirrel to make.
 *
 *  <h2>What it costs</h2>
 *  Holding is arithmetic. Moving asks two or three blocks whether there is still bark and still room, and only when the
 *  animal actually moves. Nothing here searches. */
public final class Cling {
    /** Ticks a corner takes. */
    public static final int CORNER=5;

    private final Mob mob;
    private final double half;
    private boolean on;
    private int x,z;
    private double y;
    private Direction face=Direction.NORTH,from=Direction.NORTH,via;
    private int turning;

    /** @param half the animal's half-width in blocks, which is how far off the bark its middle is held. */
    public Cling(Mob mob,double half) {this.mob=mob;this.half=half;}

    public boolean on() {return on;}
    public Direction face() {return face;}
    /** The height its feet are held at. */
    public double y() {return y;}
    /** The trunk block level with the animal's middle. */
    public BlockPos trunk() {return new BlockPos(x,Mth.floor(y+mob.getBbHeight()*.5),z);}
    /** Whether it is on the trunk column of this block. */
    public boolean onColumn(BlockPos pos) {return on&&pos.getX()==x&&pos.getZ()==z;}
    /** Whether it is part way round a corner. */
    public boolean turning() {return turning>0;}

    /** Put it on a face of a trunk block with its feet at a height. */
    public void attach(BlockPos trunk,Direction face,double feet) {
        on=true;x=trunk.getX();z=trunk.getZ();y=feet;this.face=face;from=face;via=null;turning=0;
    }
    public void release() {on=false;turning=0;via=null;}

    /** HOLD IT THERE this tick: pressed to the bark, still, and facing the trunk. Call once a tick while it is on. */
    public void hold() {
        if(!on) return;
        Vec3 at;
        float yaw;
        if(turning>0) {
            // Round the corner: out along the face it is leaving to the corner, and on along the face it is joining.
            float t=1-turning/(float)CORNER;
            var a=Hollows.onFace(new BlockPos(x,0,z),from,half,y);
            var b=Hollows.onFace(new BlockPos(x,0,z),face,half,y);
            double out=.5+half+.01;
            var corner=new Vec3(x+.5+(from.getStepX()+face.getStepX())*out,y,z+.5+(from.getStepZ()+face.getStepZ())*out);
            at=t<.5?a.lerp(corner,t*2):corner.lerp(b,t*2-1);
            yaw=Mth.rotLerp(t,from.getOpposite().toYRot(),face.getOpposite().toYRot());
            if(--turning==0&&via!=null) {var next=via;via=null;from=face;face=next;turning=CORNER;}
        } else {
            at=Hollows.onFace(new BlockPos(x,0,z),face,half,y);
            yaw=face.getOpposite().toYRot();
        }
        mob.setPos(at.x,at.y,at.z);
        mob.setDeltaMovement(Vec3.ZERO);
        mob.setYRot(yaw);mob.yBodyRot=yaw;
        mob.setOnGround(false);
        mob.resetFallDistance();
    }

    /** Whether it could be held at a height on its current face: bark level with its middle, and room for its body. */
    public boolean holds(LevelReader level,double feet) {return holds(level,face,feet);}
    public boolean holds(LevelReader level,Direction side,double feet) {
        var middle=new BlockPos(x,Mth.floor(feet+mob.getBbHeight()*.5),z);
        if(!Hollows.trunk(level.getBlockState(middle))) return false;
        int low=Mth.floor(feet),high=Mth.floor(feet+mob.getBbHeight()-.01);
        for(int k=low;k<=high;k++) if(!Hollows.room(level,new BlockPos(x,k,z).relative(side))) return false;
        return true;
    }
    /** Move it up (or down) the trunk, if the bark goes that far. Returns whether it moved. */
    public boolean climb(LevelReader level,double by) {
        if(turning>0) return false;
        if(!holds(level,y+by)) return false;
        y+=by;
        return true;
    }
    /** Take it round to another face of the same trunk at the same height, the long way round being two corners.
     *  Returns false if there is no room there. */
    public boolean turnTo(LevelReader level,Direction next) {
        if(!on||next==face||turning>0) return next==face;
        if(!holds(level,next,y)) return false;
        if(next==face.getOpposite()) {
            // Two corners: through whichever side face has room.
            var side=holds(level,face.getClockWise(),y)?face.getClockWise():holds(level,face.getCounterClockWise(),y)?face.getCounterClockWise():null;
            if(side==null) return false;
            from=face;face=side;via=next;turning=CORNER;
            return true;
        }
        from=face;face=next;turning=CORNER;
        return true;
    }
    /** The height its feet sit at when its middle is level with the middle of a block. */
    public double feetAt(BlockPos block) {return block.getY()+.5-mob.getBbHeight()*.5;}
}
