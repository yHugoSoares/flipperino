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

/** Loads and saves {@code config/flipperino-filters.json}; never crashes startup on a bad file. */
public final class FilterManager {
    public static final String FILE_NAME = "flipperino-filters.json";
    private static final Logger LOGGER = LoggerFactory.getLogger("flipperino/filters");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path path;
    private final FlipFilters seed;
    private volatile FlipFilters current;

    public FilterManager(Path path) {
        this(path, FlipFilters.defaults());
    }

    public FilterManager(Path path, FlipFilters seed) {
        this.path = path;
        this.seed = seed.copy().normalize();
        this.current = loadOrCreate();
    }

    public static FilterManager defaultConfig() {
        return new FilterManager(FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME));
    }

    public static FilterManager defaultConfig(FlipperinoConfig config) {
        FlipFilters seed = FlipFilters.defaults();
        seed.minProfit = Math.max(0L, config.minProfit);
        seed.minProfitPercent = Math.max(0.0, config.minMargin * 100.0);
        seed.maxCost = Math.max(0L, config.maxPrice);
        seed.whitelist = new java.util.ArrayList<>(config.whitelist);
        seed.blacklist = new java.util.ArrayList<>(config.blacklist);
        return new FilterManager(
                FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME), seed);
    }

    public FlipFilters get() {
        return current;
    }

    public Path path() {
        return path;
    }

    public synchronized FlipFilters reload() {
        current = loadOrCreate();
        return current;
    }

    public synchronized void replace(FlipFilters next) {
        current = next.normalize();
        save();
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

    private FlipFilters loadOrCreate() {
        if (!Files.exists(path)) {
            FlipFilters defaults = seed.copy();
            current = defaults;
            save();
            return defaults;
        }

        try {
            String json = Files.readString(path, StandardCharsets.UTF_8);
            FlipFilters loaded = GSON.fromJson(json, FlipFilters.class);
            if (loaded == null) {
                LOGGER.warn("{} is empty; using filter defaults", path);
                return FlipFilters.defaults();
            }
            return loaded.normalize();
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("failed to read {}; using filter defaults", path, exception);
            return FlipFilters.defaults();
        }
    }
}
