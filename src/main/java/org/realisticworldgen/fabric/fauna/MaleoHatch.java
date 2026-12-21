package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.EggClock;

import java.util.function.Supplier;

/** The shared egg clock owns spawning and returns only a result. Keep the exact factory
 *  instance for this one-egg scrape until the clock confirms the hatch and clears the site. */
final class MaleoHatch {
    private static final ScopedValue<MaleoHatch> ACTIVE=ScopedValue.newInstance();
    private Maleo chick;
    private int created;

    static Maleo create(EntityType<Maleo> type,Level level) {
        var bird=new Maleo(type,level);
        if(ACTIVE.isBound()) {
            var attempt=ACTIVE.get();
            attempt.chick=bird;
            attempt.created++;
        }
        return bird;
    }

    static EggClock.Result tick(Level level,BlockPos pit,BlockState empty,Supplier<EggClock.Result> clock) {
        var attempt=new MaleoHatch();
        var result=ScopedValue.where(ACTIVE,attempt).call(clock::get);
        var bird=attempt.chick;
        if(bird!=null&&bird.level()==level&&matches(result,attempt.created,bird.getAge(),bird.tickCount,
                bird.position(),pit))bird.digOut(pit,empty);
        return result;
    }

    static boolean matches(EggClock.Result result,int created,int age,int ticks,Vec3 position,BlockPos pit) {
        return result==EggClock.Result.HATCHED&&created==1&&ticks==0&&age==EggClock.CHICK_AGE
                &&position.equals(Vec3.atBottomCenterOf(pit.above()));
    }
}
