package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.atmosphere.WeatherSample;

import java.lang.reflect.Method;

/** MB-115. Read the atmosphere only when a toad is due to call. Standalone Wildlife
 * has the shared sample type but no atmosphere engine, so rain works on its own. */
public final class PebbleToadMist {
    private PebbleToadMist() {}

    static boolean inFog(WeatherSample sample,double throatY) {
        return sample!=null&&sample.fogDensity>0&&sample.fogDensity<=1
                &&Float.isFinite(sample.fogTopY)&&throatY<sample.fogTopY;
    }

    public static boolean at(Level level,BlockPos pos) {
        if(WEATHER==null||!(level instanceof ServerLevel server))return false;
        var model=MobSpawns.planet(server);
        return model!=null&&inFog(WEATHER.sample(server,model,pos.getX()+.5,pos.getZ()+.5),pos.getY()+.125);
    }

    interface Reader {
        WeatherSample sample(ServerLevel level,PlanetModel model,double x,double z);
    }

    // The two methods are package-local to the planet runtime. Resolve them once by
    // name so the stripped Wildlife jar never needs to link its missing frame type.
    private static final Reader WEATHER=bind("org.realisticworldgen.fabric.AtmosphereWeatherAdapter");

    static Reader bind(String adapter) {
        try {
            Class<?> api=Class.forName(adapter,false,PebbleToadMist.class.getClassLoader());
            Method live=api.getDeclaredMethod("liveStorms",ServerLevel.class);
            Method near=api.getDeclaredMethod("nearGround",ServerLevel.class,PlanetModel.class,
                    live.getReturnType(),double.class,double.class);
            return (level,model,x,z)->{
                try {
                    // liveStorms rejects held, unhealthy and unavailable frames.
                    Object pair=live.invoke(null,level);
                    return pair==null?null:(WeatherSample)near.invoke(null,level,model,pair,x,z);
                } catch(ReflectiveOperationException e) {
                    return null;
                }
            };
        } catch(ClassNotFoundException|NoSuchMethodException|NoClassDefFoundError e) {
            return null;
        }
    }
}
