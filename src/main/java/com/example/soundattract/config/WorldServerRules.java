package com.example.soundattract.config;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.example.soundattract.SoundAttractMod;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.fml.config.ConfigFileTypeHandler;
import net.minecraftforge.fml.config.ModConfig;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Function;

/** Per-world server config. Forge Config API Port uses the shared config folder by default. */
public final class WorldServerRules extends ModConfig {
    static final String FILE_NAME = "soundattract/server-rules.toml";
    private static final LevelResource SERVER_CONFIG = new LevelResource("serverconfig");
    private static volatile Path worldDirectory;

    private final ConfigFileTypeHandler handler = new WorldFileHandler();

    private WorldServerRules() {
        super(Type.SERVER, SoundAttractConfig.SERVER_SPEC, SoundAttractMod.MOD_ID, FILE_NAME);
    }

    static void register() {
        new WorldServerRules();
    }

    /** Must run before the server configs of the world are read. */
    public static void prepare(MinecraftServer server) {
        worldDirectory = null;
        if (!isMinecraftsOwn(server.getClass())) return;
        Path directory = server.getWorldPath(SERVER_CONFIG);
        Path target = directory.resolve(FILE_NAME);
        try {
            if (copyIfMissing(FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME), target)) {
                DebugLogLimiter.info(DebugLoggingConfig.Feature.CONFIG_RELOAD, "Copied the shared server rules to this world: {}", target);
            }
            worldDirectory = directory;
        } catch (IOException e) {
            worldDirectory = null;
            SoundAttractMod.LOGGER.error("Could not create {}; using the shared server rules", target, e);
        }
    }

    /** Excludes replay servers, which delete their world while running. */
    static boolean isMinecraftsOwn(Class<?> server) {
        return server.getName().startsWith("net.minecraft.");
    }

    static boolean copyIfMissing(Path template, Path target) throws IOException {
        Files.createDirectories(target.getParent());
        if (Files.exists(target) || !Files.isRegularFile(template)) {
            return false;
        }
        Files.copy(template, target);
        return true;
    }

    @Override
    public ConfigFileTypeHandler getHandler() {
        return handler;
    }

    private static final class WorldFileHandler extends ConfigFileTypeHandler {
        @Override
        public Function<ModConfig, CommentedFileConfig> reader(Path sharedDirectory) {
            return super.reader(directory(sharedDirectory));
        }

        @Override
        public void unload(Path sharedDirectory, ModConfig config) {
            super.unload(directory(sharedDirectory), config);
        }

        private static Path directory(Path sharedDirectory) {
            Path directory = worldDirectory;
            return directory != null ? directory : sharedDirectory;
        }
    }
}
