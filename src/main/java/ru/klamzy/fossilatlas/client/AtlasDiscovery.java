package ru.klamzy.fossilatlas.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

/** Per-player local catalogue of fossil creatures seen in the world. */
public final class AtlasDiscovery {
    private static final Logger LOGGER = LoggerFactory.getLogger("Fossil Atlas");
    private static final Set<String> DISCOVERED = new TreeSet<>();
    private static String loadedPlayer = "";

    private AtlasDiscovery() {}

    public static void scanNearby(MinecraftClient client) {
        if (client == null || client.player == null || client.world == null) return;
        ensureLoaded(client);
        Box searchArea = client.player.getBoundingBox().expand(12.0);
        for (Entity entity : client.world.getOtherEntities(client.player, searchArea)) {
            if (!(entity instanceof LivingEntity)) continue;
            Identifier id = Registries.ENTITY_TYPE.getId(entity.getType());
            if (id != null && FossilAtlasClient.FOSSIL_NAMESPACE.equals(id.getNamespace())) {
                discover(client, id);
            }
        }
    }

    public static void discover(MinecraftClient client, Identifier id) {
        if (client == null || client.player == null || id == null
                || !FossilAtlasClient.FOSSIL_NAMESPACE.equals(id.getNamespace())) return;
        ensureLoaded(client);
        if (DISCOVERED.add(id.toString())) save(client);
    }

    public static boolean isDiscovered(MinecraftClient client, Identifier id) {
        ensureLoaded(client);
        return id != null && DISCOVERED.contains(id.toString());
    }

    public static Set<String> getDiscovered(MinecraftClient client) {
        ensureLoaded(client);
        return Collections.unmodifiableSet(DISCOVERED);
    }

    private static void ensureLoaded(MinecraftClient client) {
        if (client == null || client.player == null) return;
        String uuid = client.player.getUuidAsString();
        if (uuid.equals(loadedPlayer)) return;
        loadedPlayer = uuid;
        DISCOVERED.clear();
        Path file = getFile(uuid);
        if (!Files.exists(file)) return;
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String value = line.trim();
                if (value.startsWith(FossilAtlasClient.FOSSIL_NAMESPACE + ":")) DISCOVERED.add(value);
            }
        } catch (IOException exception) {
            LOGGER.warn("Не удалось загрузить коллекцию Fossil Atlas", exception);
        }
    }

    private static void save(MinecraftClient client) {
        Path file = getFile(client.player.getUuidAsString());
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, DISCOVERED, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            LOGGER.warn("Не удалось сохранить коллекцию Fossil Atlas", exception);
        }
    }

    private static Path getFile(String uuid) {
        return FabricLoader.getInstance().getConfigDir()
                .resolve("fossil-atlas")
                .resolve("discoveries-" + uuid + ".txt");
    }
}
