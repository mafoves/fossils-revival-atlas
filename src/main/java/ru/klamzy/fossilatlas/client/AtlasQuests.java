package ru.klamzy.fossilatlas.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import ru.klamzy.fossilatlas.FossilAtlasItems;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** Persistent introductory objectives displayed above the Fossil Atlas window. */
public final class AtlasQuests {
    private static final String CAMERA = "camera";
    private static final String FOSSIL = "fossil";
    private static final String DNA = "dna";
    private static final String PHOTO = "photo";
    private static final List<String> IDS = List.of(CAMERA, FOSSIL, DNA, PHOTO);
    private static final Set<String> COMPLETED = new LinkedHashSet<>();
    private static String loadedPlayer = "";

    private AtlasQuests() {}

    public static void scan(MinecraftClient client) {
        if (client == null || client.player == null) return;
        ensureLoaded(client);
        boolean changed = false;
        if (hasItem(client, stack -> stack.isOf(FossilAtlasItems.CAMERA))) {
            changed |= COMPLETED.add(CAMERA);
        }
        if (hasItem(client, AtlasQuests::isFossilMaterial)) {
            changed |= COMPLETED.add(FOSSIL);
        }
        if (hasItem(client, AtlasQuests::isDnaItem)) {
            changed |= COMPLETED.add(DNA);
        }
        if (changed) save(client);
    }

    public static void onPhotoTaken(MinecraftClient client) {
        if (client == null || client.player == null) return;
        ensureLoaded(client);
        if (COMPLETED.add(PHOTO)) save(client);
    }

    public static List<Task> getTasks(MinecraftClient client) {
        ensureLoaded(client);
        return List.of(
                new Task(CAMERA, "Создай фотоаппарат", COMPLETED.contains(CAMERA)),
                new Task(FOSSIL, "Найди окаменелость", COMPLETED.contains(FOSSIL)),
                new Task(DNA, "Извлеки образец ДНК", COMPLETED.contains(DNA)),
                new Task(PHOTO, "Сфотографируй динозавра", COMPLETED.contains(PHOTO))
        );
    }

    public static int completedCount(MinecraftClient client) {
        ensureLoaded(client);
        return COMPLETED.size();
    }

    private static boolean hasItem(MinecraftClient client, Predicate<ItemStack> test) {
        for (int slot = 0; slot < client.player.getInventory().size(); slot++) {
            if (test.test(client.player.getInventory().getStack(slot))) return true;
        }
        return false;
    }

    private static boolean isFossilMaterial(ItemStack stack) {
        if (stack.isEmpty()) return false;
        Identifier id = Registries.ITEM.getId(stack.getItem());
        if (id == null || !"fossil".equals(id.getNamespace())) return false;
        String path = id.getPath();
        return path.contains("fossil") || path.contains("amber") || path.contains("bone")
                || path.contains("skull") || path.contains("petrified");
    }

    private static boolean isDnaItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        Identifier id = Registries.ITEM.getId(stack.getItem());
        return id != null && "fossil".equals(id.getNamespace())
                && id.getPath().contains("dna") && !id.getPath().contains("empty");
    }

    private static void ensureLoaded(MinecraftClient client) {
        if (client == null || client.player == null) return;
        String uuid = client.player.getUuidAsString();
        if (uuid.equals(loadedPlayer)) return;
        loadedPlayer = uuid;
        COMPLETED.clear();
        Path file = file(uuid);
        if (!Files.isRegularFile(file)) return;
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String value = line.trim();
                if (IDS.contains(value)) COMPLETED.add(value);
            }
        } catch (IOException exception) {
            // Keep the quest panel usable even if its progress file cannot be read.
        }
    }

    private static void save(MinecraftClient client) {
        Path file = file(client.player.getUuidAsString());
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, COMPLETED, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            // Progress remains available for the current session.
        }
    }

    private static Path file(String uuid) {
        return FabricLoader.getInstance().getConfigDir()
                .resolve("fossil-atlas")
                .resolve("quests-" + uuid + ".txt");
    }

    public record Task(String id, String title, boolean completed) {}
}
