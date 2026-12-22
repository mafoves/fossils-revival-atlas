package ru.klamzy.fossilatlas.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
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
     * Captures the current rendered frame and writes it directly to the gallery.
     * The image file is complete before this method returns, so the gallery can
     * display it immediately instead of waiting for the vanilla screenshot queue.
     */
    public static boolean capture(MinecraftClient client) {
        if (client == null || client.getFramebuffer() == null) return false;

        NativeImage image = null;
        try {
            image = ScreenshotRecorder.takeScreenshot(client.getFramebuffer());

            Path directory = photoDirectory();
            Files.createDirectories(directory);

            String filename = PREFIX + System.currentTimeMillis() + "-"
                    + Long.toUnsignedString(System.nanoTime()) + ".png";
            Path file = directory.resolve(filename);
            image.writeTo(file.toFile());

            return Files.isRegularFile(file) && Files.size(file) > 0;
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

        // Read both the new gallery directory and the old screenshots directory
        // so photos taken with the previous version remain visible.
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

    public static String label(Path path) {
        String name = path.getFileName().toString();
        return name.startsWith(PREFIX) ? name.substring(PREFIX.length()).replace(".png", "") : name;
    }

    public record PhotoTexture(Identifier id, int width, int height) {}
}
