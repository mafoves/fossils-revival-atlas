package ru.klamzy.fossilatlas.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.util.Identifier;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public final class CreatureStats {
    private static final Map<String, JsonObject> CACHE = new HashMap<>();

    private CreatureStats() {}

    public static List<String> lines(Identifier creatureId) {
        JsonObject root = load(creatureId);
        if (root == null) {
            return List.of(
                    "Темперамент: неизвестно",
                    "Питание: неизвестно",
                    "Среда обитания: неизвестно",
                    "Активность: неизвестно",
                    "Опасность: неизвестно",
                    "Размер: неизвестно",
                    "Характеристики: данные не найдены"
            );
        }

        JsonObject ai = child(root, "ai");
        JsonObject attributes = child(root, "attributes");
        String response = value(ai, "response", "");
        String diet = value(root, "diet", "");
        String moving = value(ai, "moving", "");
        String activity = value(ai, "activity", "");
        String taming = value(ai, "taming", "");
        double damage = number(attributes, "damageMax", -1);
        double health = number(attributes, "healthMax", -1);
        double scale = number(root, "scaleMax", -1);

        List<String> result = new ArrayList<>();
        result.add("Темперамент: " + temperament(response));
        result.add("Питание: " + diet(diet));
        result.add("Среда: " + habitat(moving));
        result.add("Активность: " + activity(activity));
        result.add("Опасность: " + danger(response, damage));
        result.add("Размер: " + size(scale));
        if (health >= 0) result.add("Макс. здоровье: " + format(health));
        if (damage >= 0) result.add("Макс. урон: " + format(damage));

        List<String> traits = new ArrayList<>();
        if (bool(root, "breaksBlocks")) traits.add("ломает блоки");
        if (bool(root, "canBeRidden")) traits.add("можно оседлать");
        if (moving.equals("FLIGHT") || moving.equals("WALK_AND_GLIDE")) traits.add("умеет летать");
        if (moving.equals("AQUATIC") || moving.equals("SEMI_AQUATIC")) traits.add("умеет плавать");
        result.add("Особенности: " + (traits.isEmpty() ? "особых отметок нет" : String.join(", ", traits)));
        result.add("Приручение: " + taming(taming));
        return result;
    }

    private static JsonObject load(Identifier id) {
        if (id == null || !FossilAtlasClient.FOSSIL_NAMESPACE.equals(id.getNamespace())) return null;
        String key = id.getPath();
        if (CACHE.containsKey(key)) return CACHE.get(key);

        try {
            Optional<ModContainer> mod = FabricLoader.getInstance().getModContainer("fossil");
            if (mod.isEmpty()) return null;

            Optional<Path> file = mod.get().findPath("data/fossil/entity_info/" + key + ".json");
            if (file.isEmpty()) {
                CACHE.put(key, null);
                return null;
            }

            try (BufferedReader reader = Files.newBufferedReader(file.get(), StandardCharsets.UTF_8)) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                CACHE.put(key, json);
                return json;
            }
        } catch (IOException | RuntimeException exception) {
            CACHE.put(key, null);
            return null;
        }
    }

    private static JsonObject child(JsonObject object, String key) {
        return object != null && object.has(key) && object.get(key).isJsonObject()
                ? object.getAsJsonObject(key) : new JsonObject();
    }

    private static String value(JsonObject object, String key, String fallback) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) return fallback;
        try {
            return object.get(key).getAsString().toUpperCase(Locale.ROOT);
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    private static double number(JsonObject object, String key, double fallback) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) return fallback;
        try {
            return object.get(key).getAsDouble();
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    private static boolean bool(JsonObject object, String key) {
        return object != null && object.has(key) && !object.get(key).isJsonNull()
                && object.get(key).getAsBoolean();
    }

    private static String temperament(String value) {
        return switch (value) {
            case "AGGRESSIVE" -> "агрессивный";
            case "WATER_AGGRESSIVE" -> "агрессивный в воде";
            case "TERRITORIAL" -> "территориальный";
            case "SCARED" -> "пугливый";
            case "CALM" -> "спокойный";
            case "WATER_CALM" -> "спокойный в воде";
            default -> "неизвестно";
        };
    }

    private static String diet(String value) {
        return switch (value) {
            case "HERBIVORE" -> "травоядный";
            case "CARNIVORE" -> "хищник";
            case "CARNIVORE_EGG" -> "хищник, может есть яйца";
            case "PISCI_CARNIVORE" -> "рыбоядный хищник";
            case "PISCIVORE" -> "рыбоядный";
            case "OMNIVORE" -> "всеядный";
            case "INSECTIVORE" -> "насекомоядный";
            default -> "неизвестно";
        };
    }

    private static String habitat(String value) {
        return switch (value) {
            case "WALK" -> "наземная";
            case "FLIGHT" -> "летающая";
            case "AQUATIC" -> "водная";
            case "SEMI_AQUATIC" -> "полуводная";
            case "WALK_AND_GLIDE" -> "наземная, планирует";
            default -> "неизвестно";
        };
    }

    private static String activity(String value) {
        return switch (value) {
            case "DIURNAL" -> "дневная";
            case "NOCTURNAL" -> "ночная";
            case "BOTH" -> "дневная и ночная";
            case "NO_SLEEP" -> "не спит";
            default -> "неизвестно";
        };
    }

    private static String danger(String response, double damage) {
        if (response.equals("AGGRESSIVE") || response.equals("WATER_AGGRESSIVE")) {
            return damage >= 12 ? "высокая" : "средняя";
        }
        if (response.equals("TERRITORIAL")) return "средняя";
        if (response.equals("SCARED") || response.equals("CALM") || response.equals("WATER_CALM")) {
            return "низкая";
        }
        return "неизвестно";
    }

    private static String size(double scale) {
        if (scale < 0) return "неизвестен";
        if (scale < 0.8) return "маленький";
        if (scale < 1.6) return "средний";
        return "крупный";
    }

    private static String taming(String value) {
        return switch (value) {
            case "IMPRINTING" -> "выращивание с рождения";
            case "FEEDING" -> "кормление";
            case "GEM" -> "специальный самоцвет";
            case "AQUATIC_GEM" -> "водный самоцвет";
            case "NONE" -> "не приручается";
            default -> "неизвестно";
        };
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.0f", value);
    }
}
