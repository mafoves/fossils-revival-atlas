package ru.klamzy.fossilatlas.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.entity.Entity;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Saves and displays actual in-game photos taken with the Fossil Atlas camera. */
public final class PhotoGallery {
    private static final Logger LOGGER = LoggerFactory.getLogger("Fossil Atlas");
    private static final String PREFIX = "fossil-atlas-photo-";
    private static final int MAX_CACHED_TEXTURES = 8;
    private static final Map<Path, PhotoTexture> CACHE = new LinkedHashMap<>(16, 0.75f, true);

    private PhotoGallery() {}

    /**
     * Captures the current rendered frame and writes both the PNG and the
     * photographed creature's registry ID into the local gallery.
     */
    public static boolean capture(MinecraftClient client, Entity subject) {
        if (client == null || client.getFramebuffer() == null || subject == null) return false;

        Identifier typeId = Registries.ENTITY_TYPE.getId(subject.getType());
        if (typeId == null || !"fossil".equals(typeId.getNamespace())) return false;

        NativeImage image = null;
        try {
            image = ScreenshotRecorder.takeScreenshot(client.getFramebuffer());

            Path directory = photoDirectory();
            Files.createDirectories(directory);

            String filename = PREFIX + System.currentTimeMillis() + "-"
                    + Long.toUnsignedString(System.nanoTime()) + ".png";
            Path file = directory.resolve(filename);
            image.writeTo(file.toFile());

            if (!Files.isRegularFile(file) || Files.size(file) == 0) return false;

            try {
                Files.writeString(speciesFile(file), typeId.toString(), StandardCharsets.UTF_8);
            } catch (IOException metadataError) {
                LOGGER.warn("Снимок сохранён, но не удалось записать его вид: {}", file, metadataError);
            }
            return true;
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Не удалось сохранить фотографию Fossil Atlas", exception);
            return false;
        } finally {
            if (image != null) {
                image.close();
            }
        }
    }

    public static List<Path> getPhotos(MinecraftClient client) {
        if (client == null) return List.of();

        // Read both the current gallery and the previous screenshots directory
        // so older photos remain visible after upgrading the mod.
        List<Path> photos = new ArrayList<>();
        List<Path> directories = List.of(
                photoDirectory(),
                client.runDirectory.toPath().resolve("screenshots")
        );

        for (Path directory : directories) {
            if (!Files.isDirectory(directory)) continue;
            try (Stream<Path> paths = Files.list(directory)) {
                paths.filter(Files::isRegularFile)
                        .filter(path -> path.getFileName().toString().startsWith(PREFIX))
                        .filter(path -> path.getFileName().toString().toLowerCase().endsWith(".png"))
                        .forEach(photos::add);
            } catch (IOException | SecurityException exception) {
                LOGGER.warn("Не удалось прочитать фотографии из {}", directory, exception);
            }
        }

        return photos.stream()
                .sorted(Comparator.comparingLong(PhotoGallery::lastModified).reversed())
                .toList();
    }

    private static Path photoDirectory() {
        return FabricLoader.getInstance().getConfigDir()
                .resolve("fossil-atlas")
                .resolve("photos");
    }

    private static Path speciesFile(Path photo) {
        String filename = photo.getFileName().toString();
        String base = filename.toLowerCase().endsWith(".png")
                ? filename.substring(0, filename.length() - 4) : filename;
        return photo.resolveSibling(base + ".species");
    }

    public static String label(Path photo) {
        Identifier species = speciesId(photo);
        if (species != null) return speciesName(species);
        String name = photo.getFileName().toString();
        return name.startsWith(PREFIX) ? name.substring(PREFIX.length()).replace(".png", "") : name;
    }

    /** Returns the exact entity registry ID saved beside a photograph. */
    public static Identifier speciesId(Path photo) {
        if (photo == null) return null;
        try {
            Path metadata = speciesFile(photo);
            if (!Files.isRegularFile(metadata)) return null;
            Identifier id = Identifier.tryParse(Files.readString(metadata, StandardCharsets.UTF_8).trim());
            return id != null && "fossil".equals(id.getNamespace()) ? id : null;
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Не удалось прочитать определение вида фотографии {}", photo, exception);
            return null;
        }
    }

    public static String speciesName(Entity entity) {
        if (entity == null) return "Неизвестный вид";
        Identifier id = Registries.ENTITY_TYPE.getId(entity.getType());
        return id == null ? "Неизвестный вид" : speciesName(id);
    }

    private static String speciesName(Identifier id) {
        String key = "entity.fossil." + id.getPath();
        String translated = Text.translatable(key).getString();
        if (!translated.equals(key)) return translated;

        StringBuilder readable = new StringBuilder();
        for (String part : id.getPath().replace('-', '_').split("_")) {
            if (part.isBlank()) continue;
            if (!readable.isEmpty()) readable.append(' ');
            readable.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return readable.toString();
    }

    public static PhotoTexture textureFor(MinecraftClient client, Path file) {
        if (client == null || file == null) return null;
        Path key = file.toAbsolutePath().normalize();
        PhotoTexture cached = CACHE.get(key);
        if (cached != null) return cached;

        try (InputStream input = Files.newInputStream(key)) {
            NativeImage image = NativeImage.read(input);
            int width = image.getWidth();
            int height = image.getHeight();
            NativeImageBackedTexture texture = new NativeImageBackedTexture(image);
            Identifier id = client.getTextureManager().registerDynamicTexture(
                    "fossil_atlas_photo", texture);
            PhotoTexture loaded = new PhotoTexture(id, width, height);
            CACHE.put(key, loaded);
            trimCache(client);
            return loaded;
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Не удалось загрузить фотографию {}", key, exception);
            return null;
        }
    }

    private static void trimCache(MinecraftClient client) {
        while (CACHE.size() > MAX_CACHED_TEXTURES) {
            Map.Entry<Path, PhotoTexture> oldest = CACHE.entrySet().iterator().next();
            client.getTextureManager().destroyTexture(oldest.getValue().id());
            CACHE.remove(oldest.getKey());
        }
    }

    private static long lastModified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException exception) {
            return 0L;
        }
    }

    public record PhotoTexture(Identifier id, int width, int height) {}
}
