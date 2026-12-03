package com.flipperino.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Loads and saves {@code config/flipperino.json}; never crashes startup on a bad file. */
public final class ConfigManager {
    public static final String FILE_NAME = "flipperino.json";
    private static final Logger LOGGER = LoggerFactory.getLogger("flipperino/config");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path path;
    private volatile FlipperinoConfig current;

    public ConfigManager(Path path) {
        this.path = path;
        this.current = loadOrCreate();
    }

    public static ConfigManager defaultConfig() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
        return new ConfigManager(path);
    }

    public FlipperinoConfig get() {
        return current;
    }

    public synchronized void replace(FlipperinoConfig next) {
        current = next.normalize();
        save();
    }

    public synchronized FlipperinoConfig reload() {
        current = loadOrCreate();
        return current;
    }

    public Path path() {
        return path;
    }

    public synchronized void save() {
        current.normalize();
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(path, GSON.toJson(current), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            LOGGER.warn("failed to save {}", path, exception);
        }
    }

    private FlipperinoConfig loadOrCreate() {
        if (!Files.exists(path)) {
            FlipperinoConfig defaults = FlipperinoConfig.defaults();
            current = defaults;
            save();
            return defaults;
        }

        try {
            String json = Files.readString(path, StandardCharsets.UTF_8);
            FlipperinoConfig loaded = GSON.fromJson(json, FlipperinoConfig.class);
            if (loaded == null) {
                LOGGER.warn("{} is empty; using defaults", path);
                return FlipperinoConfig.defaults();
            }
            return loaded.normalize();
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("failed to read {}; using defaults", path, exception);
            return FlipperinoConfig.defaults();
        }
    }
}
