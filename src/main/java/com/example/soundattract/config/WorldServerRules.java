package com.example.soundattract.config;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.io.WritingMode;
import com.example.soundattract.SoundAttractMod;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class WorldServerRules {
    static final String FILE_NAME = "soundattract/server-rules.toml";
    private static final LevelResource SERVER_CONFIG = new LevelResource("serverconfig");

    private WorldServerRules() {
    }

    /** Must run before the loader reads the server configs of the world. */
    public static void prepare(MinecraftServer server) {
        if (!isMinecraftsOwn(server.getClass())) return;
        Path target = server.getWorldPath(SERVER_CONFIG).resolve(FILE_NAME);
        try {
            if (createIfMissing(target, List.of(
                    FMLPaths.CONFIGDIR.get().resolve(FILE_NAME),
                    FMLPaths.GAMEDIR.get().resolve(FMLConfig.defaultConfigPath()).resolve(FILE_NAME)))) {
                DebugLogLimiter.info(DebugLoggingConfig.Feature.CONFIG_RELOAD, "Created the server rules of this world: {}", target);
            }
        } catch (IOException | RuntimeException e) {
            SoundAttractMod.LOGGER.error("Could not create {}; using the shared server rules", target, e);
        }
    }

    /** Excludes replay servers, which delete their world while running. */
    static boolean isMinecraftsOwn(Class<?> server) {
        return server.getName().startsWith("net.minecraft.");
    }

    static boolean createIfMissing(Path target, List<Path> templates) throws IOException {
        if (Files.exists(target)) {
            return false;
        }
        Files.createDirectories(target.getParent());
        for (Path template : templates) {
            if (Files.isRegularFile(template)) {
                Files.copy(template, target);
                return true;
            }
        }
        try (CommentedFileConfig config = CommentedFileConfig.builder(target)
                .sync().preserveInsertionOrder().writingMode(WritingMode.REPLACE).build()) {
            SoundAttractConfig.SERVER_SPEC.correct(config);
            config.save();
        }
        return true;
    }
}
