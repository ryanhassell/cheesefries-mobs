package org.realisticworldgen.fabric;

import net.minecraft.server.level.ServerLevel;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.atmosphere.WeatherSample;

import static org.junit.jupiter.api.Assertions.*;

class PebbleToadMistTests {
    @Test void aCallNeedsFogAtTheThroatRatherThanCloudAboveTheSummit() {
        var air=new WeatherSample();
        air.fogTopY=172;
        air.inCloud=1;
        assertFalse(PebbleToadMist.inFog(null,171.125));
        assertFalse(PebbleToadMist.inFog(air,171.125));
        air.fogDensity=.6F;
        assertTrue(PebbleToadMist.inFog(air,171.125));
        assertFalse(PebbleToadMist.inFog(air,172));
        assertFalse(PebbleToadMist.inFog(air,172.125));
        for(float invalid:new float[]{-1,Float.NaN,Float.POSITIVE_INFINITY,1.01F}) {
            air.fogDensity=invalid;
            assertFalse(PebbleToadMist.inFog(air,171.125));
        }
        air.fogDensity=1;
        air.fogTopY=Float.POSITIVE_INFINITY;
        assertFalse(PebbleToadMist.inFog(air,171.125));
    }

    static final class Weather {
        static WeatherSample live;
        static int reads;
        static WeatherSample liveStorms(ServerLevel level) {return live;}
        static WeatherSample nearGround(ServerLevel level,PlanetModel model,WeatherSample frame,double x,double z) {
            reads++;
            assertEquals(-2.5,x);
            assertEquals(15.5,z);
            return frame;
        }
    }

    @Test void unavailableFramesSkipSamplingAndOneLiveFrameIsEnough() {
        var reader=PebbleToadMist.bind(Weather.class.getName());
        assertNotNull(reader);
        Weather.live=null;
        Weather.reads=0;
        assertNull(reader.sample(null,null,-2.5,15.5));
        assertEquals(0,Weather.reads);
        Weather.live=new WeatherSample();
        assertSame(Weather.live,reader.sample(null,null,-2.5,15.5));
        assertEquals(1,Weather.reads);
    }

    @Test void standaloneNeedsNoWeatherAdapterAndTheInstalledOneMustBind() {
        assertNull(PebbleToadMist.bind("missing.weather.Adapter"));
        assertNull(PebbleToadMist.bind(String.class.getName()));
        String api="org.realisticworldgen.fabric.AtmosphereWeatherAdapter";
        var loader=getClass().getClassLoader();
        if(loader.getResource(api.replace('.','/')+".class")==null)assertNull(PebbleToadMist.bind(api));
        else assertNotNull(PebbleToadMist.bind(api));
    }
}
