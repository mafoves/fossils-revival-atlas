package ru.klamzy.fossilatlas.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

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

public final class PhotoGallery {
    private static final String PREFIX = "fossil-atlas-photo-";
    private static final int MAX_CACHED_TEXTURES = 8;
    private static final Map<Path, PhotoTexture> CACHE = new LinkedHashMap<>(16, 0.75f, true);

    private PhotoGallery() {}

    public static List<Path> getPhotos(MinecraftClient client) {
        if (client == null) return List.of();
        Path directory = client.runDirectory.toPath().resolve("screenshots");
        if (!Files.isDirectory(directory)) return List.of();

        try (Stream<Path> paths = Files.list(directory)) {
            return paths.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().startsWith(PREFIX))
                    .filter(path -> path.getFileName().toString().toLowerCase().endsWith(".png"))
                    .sorted(Comparator.comparingLong(PhotoGallery::lastModified).reversed())
                    .toList();
        } catch (IOException exception) {
            return List.of();
        }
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
