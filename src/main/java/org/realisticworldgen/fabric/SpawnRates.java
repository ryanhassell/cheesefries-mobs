package org.realisticworldgen.fabric;

import com.mojang.logging.LogUtils;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Properties;

/** Read once at startup. Existing worlds and animals need no conversion when the switch changes. */
public final class SpawnRates {
    private SpawnRates() {}
    public static final String FILE="cheesefries-mobs.properties";
    private static final String DEFAULTS="""
            # Cheesefries' Mobs - restart the server or game after editing this file.
            # false uses Minecraft's natural spawning schedule, category caps and placement rules.
            # true enables extra wildlife groups, local stocking and baitballs on planet worlds.
            # Existing animals, breeding, spawn eggs and commands are left alone.
            customSpawnRates=false
            """;
    private static volatile boolean custom;
    private static boolean loaded;

    public static synchronized void load() {
        if(loaded)return;
        custom=read(FabricLoader.getInstance().getConfigDir().resolve(FILE));
        loaded=true;
        LogUtils.getLogger().info("Cheesefries' Mobs customSpawnRates={}",custom);
    }
    public static boolean custom() {return custom;}

    static boolean read(Path path) {
        try {
            if(Files.notExists(path)) {
                Files.createDirectories(path.toAbsolutePath().getParent());
                Files.writeString(path,DEFAULTS,StandardOpenOption.CREATE_NEW);
                return false;
            }
            var settings=new Properties();
            try(var reader=Files.newBufferedReader(path)) {settings.load(reader);}
            String flag=settings.getProperty("customSpawnRates","").trim();
            if("true".equalsIgnoreCase(flag))return true;
            if("false".equalsIgnoreCase(flag))return false;
            LogUtils.getLogger().warn("Missing or invalid customSpawnRates in {}, using vanilla spawning",path);
        } catch(IOException|IllegalArgumentException|SecurityException e) {
            LogUtils.getLogger().warn("Cannot read {}, using vanilla spawning",path,e);
        }
        return false;
    }
}
