package ru.klamzy.fossilatlas.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.Ingredient;
import net.minecraft.recipe.Recipe;
import net.minecraft.recipe.ShapedRecipe;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.joml.Quaternionf;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class AtlasScreen extends Screen {
    private static final int PANEL_W = 650;
    private static final int PANEL_H = 390;
    private static final int QUEST_W = 352;
    private static final int QUEST_H = 166;
    private static final int QUEST_TOP = 8;
    private static final int ROW_H = 18;
    private static final String[] TABS = {"Существа", "Открытия", "Выращивание", "Рецепты", "Фотографии"};

    private int page;
    private int scroll;
    private int left;
    private int top;
    private Identifier selectedCreature;
    private Identifier selectedRecipe;
    private Identifier previewId;
    private LivingEntity preview;
    private TextFieldWidget search;
    private Path selectedPhoto;
    private boolean draggingPreview;
    private float previewYaw;
    private float previewPitch;

    public AtlasScreen() {
        super(Text.literal("Fossil Atlas"));
    }

    @Override
    protected void init() {
        left = (width - Math.min(PANEL_W, width - 18)) / 2;
        int contentTop = QUEST_TOP + QUEST_H + 8;
        int availableHeight = Math.max(180, height - contentTop - 8);
        int actualPanelHeight = Math.min(PANEL_H, availableHeight);
        top = contentTop + (availableHeight - actualPanelHeight) / 2;
        search = new TextFieldWidget(textRenderer, left + 13, top + 81, 146, 19, Text.literal("Поиск"));
        search.setMaxLength(48);
        search.setPlaceholder(Text.literal("Поиск..."));
        addDrawableChild(search);
        selectDefaults();
    }

    private int panelW() { return Math.min(PANEL_W, width - 18); }
    private int panelH() {
        int contentTop = QUEST_TOP + QUEST_H + 8;
        return Math.min(PANEL_H, Math.max(180, height - contentTop - 8));
    }
    private int tabWidth() { return Math.max(72, (panelW() - 24 - (TABS.length - 1) * 5) / TABS.length); }
    private int tabX(int index) { return left + 12 + index * (tabWidth() + 5); }
    public boolean isSearchFocused() { return search != null && search.isFocused(); }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, 0xA9000000);
        int w = panelW(), h = panelH();
        fillRoundedRect(ctx, left - 2, top - 2, w + 4, h + 4, 7, 0xD0000000);
        fillRoundedRect(ctx, left, top, w, h, 5, 0xFF171A1F);
        fillRoundedTopRect(ctx, left + 1, top + 1, w - 2, 34, 5, 0xFF242A32);
        fillRoundedTopRect(ctx, left, top, w, 7, 5, 0xFFB88A4A);
        text(ctx, "FOSSIL ATLAS", left + 15, top + 12, 0xFFF0D7AE);
        text(ctx, "ПОЛЕВОЙ СПРАВОЧНИК", left + 150, top + 14, 0xFF9BA1AA);
        text(ctx, "J / ESC", left + w - 58, top + 13, 0xFFD0B184);

        for (int i = 0; i < TABS.length; i++) {
            int x = tabX(i);
            boolean active = page == i;
            ctx.fill(x, top + 42, x + tabWidth(), top + 68, active ? 0xFF5A4630 : 0xFF292F37);
            ctx.fill(x, top + 66, x + tabWidth(), top + 68, active ? 0xFFD0A36A : 0xFF454C55);
            ctx.drawCenteredTextWithShadow(textRenderer, TABS[i], x + tabWidth() / 2, top + 51,
                    active ? 0xFFFFE6BE : 0xFFBFC4CB);
        }

        search.setVisible(page != 2 && page != 4);
        if (page == 2) {
            renderGrowth(ctx, w, h);
        } else if (page == 4) {
            renderGallery(ctx, w, h);
        } else {
            renderList(ctx, mouseX, mouseY, h);
            if (page == 3) renderRecipe(ctx, w, h);
            else renderCreature(ctx, w, h);
        }

        int found = client == null ? 0 : AtlasDiscovery.getDiscovered(client).size();
        text(ctx, "Открыто: " + found + " / " + creatureIds().size(), left + 14, top + h - 18, 0xFF9EA4AD);
        if (page == 4) {
            text(ctx, "Удерживай ПКМ для зума · C — снимок на расстоянии до 20 блоков",
                    left + 210, top + h - 18, 0xFF9EA4AD);
        }
        renderQuestPanel(ctx);
        super.render(ctx, mouseX, mouseY, delta);
    }

    private void renderQuestPanel(DrawContext ctx) {
        int x = (width - QUEST_W) / 2;
        int y = QUEST_TOP;
        fillRoundedRect(ctx, x - 2, y - 2, QUEST_W + 4, QUEST_H + 4, 7, 0xD0000000);
        fillRoundedRect(ctx, x, y, QUEST_W, QUEST_H, 5, 0xFF171A1F);
        fillRoundedTopRect(ctx, x + 1, y + 1, QUEST_W - 2, 31, 5, 0xFF242A32);
        fillRoundedTopRect(ctx, x, y, QUEST_W, 7, 5, 0xFFB88A4A);
        text(ctx, "ПОЛЕВЫЕ ЗАДАНИЯ", x + 12, y + 10, 0xFFF0D7AE);

        List<AtlasQuests.Task> tasks = AtlasQuests.getTasks(client);
        int completed = AtlasQuests.completedCount(client);
        text(ctx, "Выполнено: " + completed + " / " + tasks.size(),
                x + QUEST_W - 105, y + 10, 0xFFBFC4CB);

        int rowY = y + 43;
        for (AtlasQuests.Task task : tasks) {
            int color = task.completed() ? 0xFF9DC18E : 0xFFD0D4DA;
            String marker = task.completed() ? "✓" : "□";
            text(ctx, marker, x + 14, rowY, task.completed() ? 0xFF9DC18E : 0xFFC9AD82);
            text(ctx, task.title(), x + 31, rowY, color);
            rowY += 27;
        }
    }

    private void fillRoundedRect(DrawContext ctx, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0) return;
        int r = Math.max(0, Math.min(radius, Math.min(w / 2, h / 2)));
        for (int row = 0; row < h; row++) {
            int inset = 0;
            if (r > 0 && row < r) {
                double dy = r - row - 0.5D;
                inset = r - (int) Math.floor(Math.sqrt(r * r - dy * dy));
            } else if (r > 0 && row >= h - r) {
                double dy = row - (h - r) + 0.5D;
                inset = r - (int) Math.floor(Math.sqrt(r * r - dy * dy));
            }
            ctx.fill(x + inset, y + row, x + w - inset, y + row + 1, color);
        }
    }

    private void fillRoundedTopRect(DrawContext ctx, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0) return;
        int r = Math.max(0, Math.min(radius, Math.min(w / 2, h)));
        for (int row = 0; row < h; row++) {
            int inset = 0;
            if (r > 0 && row < r) {
                double dy = r - row - 0.5D;
                inset = r - (int) Math.floor(Math.sqrt(r * r - dy * dy));
            }
            ctx.fill(x + inset, y + row, x + w - inset, y + row + 1, color);
        }
    }

    private void renderList(DrawContext ctx, int mouseX, int mouseY, int panelH) {
        boolean recipePage = page == 3;
        ctx.fill(left + 12, top + 74, left + 164, top + panelH - 28, 0xFF222830);
        text(ctx, recipePage ? "РЕЦЕПТЫ FOSSIL" : page == 1 ? "МОЯ КОЛЛЕКЦИЯ" : "КАТАЛОГ ВИДОВ",
                left + 15, top + 69, 0xFFC9AD82);

        List<Identifier> entries = recipePage ? recipes() : species();
        filter(entries);
        int startY = top + 105;
        int available = Math.max(1, (panelH - 142) / ROW_H);
        int maxScroll = Math.max(0, entries.size() - available);
        scroll = Math.min(scroll, maxScroll);
        if (entries.isEmpty()) {
            text(ctx, "Ничего не найдено", left + 21, startY + 5, 0xFFADB3BB);
            return;
        }
        for (int row = 0; row < available && row + scroll < entries.size(); row++) {
            Identifier id = entries.get(row + scroll);
            int y = startY + row * ROW_H;
            boolean active = recipePage ? id.equals(selectedRecipe) : id.equals(selectedCreature);
            boolean hovered = mouseX >= left + 15 && mouseX <= left + 161 && mouseY >= y && mouseY < y + ROW_H;
            if (active || hovered) ctx.fill(left + 15, y, left + 161, y + ROW_H - 1,
                    active ? 0xFF59452F : 0xFF333B45);
            String label = recipePage ? readable(id.getPath()) : name(id);
            if (!recipePage) label = (AtlasDiscovery.isDiscovered(client, id) ? "◆ " : "◇ ") + label;
            text(ctx, trim(label, 22), left + 20, y + 5, active ? 0xFFFFE4B7 : 0xFFD0D4D9);
        }
    }

    private void renderCreature(DrawContext ctx, int w, int h) {
        ctx.fill(left + 174, top + 74, left + w - 12, top + h - 28, 0xFF222830);
        if (selectedCreature == null) {
            text(ctx, "В реестре fossil не найдены существа.", left + 190, top + 96, 0xFFADB3BB);
            return;
        }
        boolean discovered = AtlasDiscovery.isDiscovered(client, selectedCreature);
        text(ctx, name(selectedCreature), left + 188, top + 88, 0xFFF0D7AE);
        text(ctx, discovered ? "◆ ВИД ОТКРЫТ" : "◇ ЕЩЁ НЕ ИЗУЧЕН",
                left + 188, top + 107, discovered ? 0xFF9DC18E : 0xFFC7A56D);
        text(ctx, "ХАРАКТЕРИСТИКИ", left + 188, top + 129, 0xFFC9AD82);

        int textW = Math.max(170, w - 322);
        int y = top + 146;
        for (String line : CreatureStats.lines(selectedCreature)) {
            wrapped(ctx, line, left + 188, y, textW, 14, 0xFFD0D4DA);
            y += 14;
            if (y > top + h - 100) break;
        }
        text(ctx, "О ВИДЕ", left + 188, top + h - 91, 0xFFC9AD82);
        wrapped(ctx, description(selectedCreature), left + 188, top + h - 75, textW, 38, 0xFFD0D4DA);
        drawPreview(ctx, left + w - 91, top + h - 77, 70);
        text(ctx, "Зажми ЛКМ и двигай мышь, чтобы вращать модель",
                left + w - 220, top + h - 39, 0xFF858D98);
    }

    private void drawPreview(DrawContext ctx, int x, int y, int size) {
        if (client == null || client.world == null || selectedCreature == null) return;
        if (!selectedCreature.equals(previewId)) {
            previewId = selectedCreature;
            preview = null;
            previewYaw = 0;
            previewPitch = 0;
            EntityType<?> type = Registries.ENTITY_TYPE.get(selectedCreature);
            Entity entity = type == null ? null : type.create(client.world);
            if (entity instanceof LivingEntity living) preview = living;
        }
        if (preview != null) {
            try {
                // Keep animated modded renderers in step with the live client world.
                if (client.player != null) {
                    preview.age = client.player.age;
                }
                preview.setInvisible(false);

                Quaternionf rotation = new Quaternionf()
                        .rotateZ((float) Math.PI)
                        .rotateY(previewYaw)
                        .rotateX(previewPitch);
                float entityHeight = Math.max(1.0F, preview.getHeight());
                int adaptiveScale = Math.round(Math.max(18.0F,
                        Math.min(38.0F, 52.0F / entityHeight)));
                InventoryScreen.drawEntity(ctx, x, y, adaptiveScale, rotation, null, preview);
            } catch (RuntimeException exception) {
                text(ctx, "Модель недоступна", x - 42, y - size - 4, 0xFF9EA4AD);
            }
        } else {
            text(ctx, "Модель недоступна", x - 42, y - 25, 0xFF9EA4AD);
        }
    }

    private void renderRecipe(DrawContext ctx, int w, int h) {
        ctx.fill(left + 174, top + 74, left + w - 12, top + h - 28, 0xFF222830);
        if (client == null || client.world == null || selectedRecipe == null) {
            text(ctx, "Открой мир, чтобы увидеть рецепты Fossils.", left + 190, top + 100, 0xFFADB3BB);
            return;
        }
        Recipe<?> recipe = client.world.getRecipeManager().get(selectedRecipe).orElse(null);
        if (recipe == null) return;
        ItemStack output = recipe.getOutput(client.world.getRegistryManager());

        text(ctx, "ИНГРЕДИЕНТЫ", left + 190, top + 91, 0xFFC9AD82);
        int gridX = left + 370;
        int gridY = top + 111;
        int slotSize = 24;
        int recipeWidth = 3;
        int recipeHeight = 3;
        if (recipe instanceof ShapedRecipe shaped) {
            recipeWidth = Math.max(1, Math.min(3, shaped.getWidth()));
            recipeHeight = Math.max(1, Math.min(3, shaped.getHeight()));
        }
        int offsetX = (3 - recipeWidth) / 2;
        int offsetY = (3 - recipeHeight) / 2;
        List<Ingredient> ingredients = recipe.getIngredients();

        for (int slot = 0; slot < 9; slot++) {
            int col = slot % 3;
            int row = slot / 3;
            int slotX = gridX + col * slotSize;
            int slotY = gridY + row * slotSize;
            drawRecipeSlot(ctx, slotX, slotY, ItemStack.EMPTY);
        }

        for (int index = 0; index < ingredients.size() && index < recipeWidth * recipeHeight; index++) {
            Ingredient ingredient = ingredients.get(index);
            ItemStack[] variants = ingredient.getMatchingStacks();
            if (variants.length == 0) continue;
            int col = offsetX + index % recipeWidth;
            int row = offsetY + index / recipeWidth;
            int slotX = gridX + col * slotSize;
            int slotY = gridY + row * slotSize;
            drawRecipeSlot(ctx, slotX, slotY, variants[0]);
        }

        int resultY = gridY + slotSize * 3 + 15;
        ctx.drawCenteredTextWithShadow(textRenderer, "↓", gridX + slotSize * 3 / 2, resultY - 5, 0xFFC9AD82);
        ctx.drawCenteredTextWithShadow(textRenderer, "РЕЗУЛЬТАТ", gridX + slotSize * 3 / 2, resultY + 8, 0xFFC9AD82);
        drawRecipeSlot(ctx, gridX + slotSize + 12, resultY + 23, output);
        text(ctx, output.getCount() + " × " + output.getName().getString(),
                gridX + slotSize * 2 + 20, resultY + 28, 0xFFE7E0D4);
    }

    private void drawRecipeSlot(DrawContext ctx, int x, int y, ItemStack stack) {
        ctx.fill(x, y, x + 22, y + 22, 0xFF111419);
        ctx.fill(x + 1, y + 1, x + 21, y + 21, 0xFF3A414A);
        if (!stack.isEmpty()) ctx.drawItem(stack, x + 3, y + 3);
    }
    }

    private void renderGallery(DrawContext ctx, int w, int h) {
        ctx.fill(left + 12, top + 74, left + 164, top + h - 28, 0xFF222830);
        ctx.fill(left + 174, top + 74, left + w - 12, top + h - 28, 0xFF222830);
        text(ctx, "МОИ ФОТОГРАФИИ", left + 15, top + 69, 0xFFC9AD82);

        List<Path> photos = PhotoGallery.getPhotos(client);
        int startY = top + 105;
        int available = Math.max(1, (h - 142) / ROW_H);
        int maxScroll = Math.max(0, photos.size() - available);
        scroll = Math.min(scroll, maxScroll);
        if (selectedPhoto == null || !photos.contains(selectedPhoto)) {
            selectedPhoto = photos.isEmpty() ? null : photos.get(0);
        }

        if (photos.isEmpty()) {
            text(ctx, "Снимков пока нет", left + 21, startY + 5, 0xFFADB3BB);
            text(ctx, "Возьми фотоаппарат и обычную бумагу,", left + 198, top + 124, 0xFFD0D4DA);
            text(ctx, "Удерживай ПКМ для зума, нажми C для снимка.", left + 198, top + 140, 0xFFD0D4DA);
            text(ctx, "Снимки сохраняются в галерею автоматически.", left + 198, top + 170, 0xFF9EA4AD);
            return;
        }

        for (int row = 0; row < available && row + scroll < photos.size(); row++) {
            Path path = photos.get(row + scroll);
            int y = startY + row * ROW_H;
            boolean active = path.equals(selectedPhoto);
            boolean hovered = mouseXInListPlaceholder() && false;
            if (active || hovered) {
                ctx.fill(left + 15, y, left + 161, y + ROW_H - 1,
                        active ? 0xFF59452F : 0xFF333B45);
            }
            text(ctx, trim(PhotoGallery.label(path), 21), left + 20, y + 5,
                    active ? 0xFFFFE4B7 : 0xFFD0D4D9);
        }

        if (selectedPhoto != null) {
            PhotoGallery.PhotoTexture photo = PhotoGallery.textureFor(client, selectedPhoto);
            if (photo != null) {
                int maxWidth = w - 214;
                int maxHeight = Math.max(54, h - 230);
                float scale = Math.min(maxWidth / (float) photo.width(), maxHeight / (float) photo.height());
                int drawWidth = Math.max(1, Math.round(photo.width() * scale));
                int drawHeight = Math.max(1, Math.round(photo.height() * scale));
                int drawX = left + 188 + (maxWidth - drawWidth) / 2;
                int drawY = top + 88 + (maxHeight - drawHeight) / 2;
                ctx.drawTexture(photo.id(), drawX, drawY, drawWidth, drawHeight,
                        0, 0, photo.width(), photo.height(), photo.width(), photo.height());
                ctx.drawBorder(drawX - 2, drawY - 2, drawWidth + 4, drawHeight + 4, 0xFFD0A36A);

                int titleY = top + 91 + maxHeight + 5;
                text(ctx, PhotoGallery.label(selectedPhoto), left + 190, titleY, 0xFFF0D7AE);
                Identifier photographedSpecies = PhotoGallery.speciesId(selectedPhoto);
                if (photographedSpecies != null) {
                    int headerY = titleY + 16;
                    text(ctx, "СТАТИСТИКА ВИДА", left + 190, headerY, 0xFFC9AD82);
                    List<String> stats = CreatureStats.lines(photographedSpecies);
                    int statsY = headerY + 15;
                    int columnGap = 218;
                    for (int i = 0; i < stats.size() && i < 10; i++) {
                        int column = i / 5;
                        int row = i % 5;
                        text(ctx, trim(stats.get(i), 34), left + 190 + column * columnGap,
                                statsY + row * 12, 0xFFD0D4DA);
                    }
                } else {
                    text(ctx, "Вид этого снимка не определён.", left + 190, titleY + 18, 0xFF9EA4AD);
                }
            } else {
                text(ctx, "Не удалось открыть изображение.", left + 198, top + 124, 0xFFCF9A8D);
            }
        }
    }

    private boolean mouseXInListPlaceholder() {
        return false;
    }

    private void renderGrowth(DrawContext ctx, int w, int h) {
        ctx.fill(left + 12, top + 78, left + w - 12, top + h - 28, 0xFF222830);
        text(ctx, "ОТ ОСТАНКОВ ДО ЖИВОГО СУЩЕСТВА", left + 28, top + 94, 0xFFF0D7AE);
        String[] steps = {
                "01  Найди окаменелости и древние материалы.",
                "02  Используй анализатор и получи ДНК.",
                "03  Подготовь эмбрион в генетическом оборудовании.",
                "04  Создай яйцо и помести его в инкубатор.",
                "05  После вылупления корми животное и обеспечь ему место."
        };
        int y = top + 126;
        for (String step : steps) {
            text(ctx, step, left + 30, y, 0xFFD0D4DA);
            y += 27;
        }
        wrapped(ctx, "Это краткая схема. Точные условия и ингредиенты зависят от вида и рецептов оригинального мода.",
                left + 30, y + 5, w - 70, 38, 0xFF9EA4AD);
    }

    private List<Identifier> creatureIds() {
        return Registries.ENTITY_TYPE.getIds().stream()
                .filter(id -> "fossil".equals(id.getNamespace()))
                .sorted(Comparator.comparing(this::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private List<Identifier> species() {
        if (page != 1) return new ArrayList<>(creatureIds());
        Set<String> found = client == null ? Set.of() : AtlasDiscovery.getDiscovered(client);
        return creatureIds().stream().filter(id -> found.contains(id.toString())).toList();
    }

    private List<Identifier> recipes() {
        if (client == null || client.world == null) return List.of();
        return client.world.getRecipeManager().values().stream()
                .filter(recipe -> "fossil".equals(recipe.getId().getNamespace())
                        || "fossil_atlas".equals(recipe.getId().getNamespace()))
                .map(Recipe::getId).sorted().toList();
    }

    private void selectDefaults() {
        List<Identifier> all = creatureIds();
        if (selectedCreature == null && !all.isEmpty()) selectedCreature = all.get(0);
        List<Identifier> allRecipes = recipes();
        if (selectedRecipe == null && !allRecipes.isEmpty()) selectedRecipe = allRecipes.get(0);
    }

    private String name(Identifier id) {
        String key = "entity.fossil." + id.getPath();
        String translated = Text.translatable(key).getString();
        return translated.equals(key) ? readable(id.getPath()) : translated;
    }

    private String readable(String value) {
        StringBuilder out = new StringBuilder();
        for (String part : value.replace('-', '_').split("_")) {
            if (part.isBlank()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return out.toString();
    }

    private String description(Identifier id) {
        String key = id.getPath().toLowerCase(Locale.ROOT);
        if (key.contains("tyranno")) return "Крупный двуногий хищник с массивной головой и мощными челюстями.";
        if (key.contains("triceratops")) return "Крупный травоядный динозавр с костяным воротником и тремя рогами на голове.";
        if (key.contains("raptor")) return "Подвижный небольшой хищник. Следи за дистанцией и не оставляй рядом мелкую добычу.";
        if (key.contains("stego")) return "Травоядный динозавр с пластинами на спине и шипами на хвосте.";
        if (key.contains("brachio")) return "Гигантский длинношеий травоядный динозавр. Ему требуется много пространства и растительная пища.";
        if (key.contains("spino")) return "Крупный хищник, связанный с водной средой. Будь осторожен возле рек и озёр.";
        if (key.contains("ankyl")) return "Бронированный травоядный динозавр с тяжёлой хвостовой булавой.";
        if (key.contains("galli")) return "Быстроногий динозавр с длинными задними конечностями. Предпочитает быстро перемещаться.";
        if (key.contains("ptera") || key.contains("quetza")) return "Летающее доисторическое животное. Учитывай высоту полёта и свободное пространство.";
        if (key.contains("mammoth")) return "Крупное древнее хоботное млекопитающее с длинной шерстью и бивнями.";
        if (key.contains("smilodon")) return "Саблезубый хищник с мощным телосложением и длинными верхними клыками.";
        return "Доисторическое существо из Fossils and Archeology: Revival. Игровые особенности загружаются из оригинального мода.";
    }

    private void text(DrawContext ctx, String value, int x, int y, int color) {
        ctx.drawText(textRenderer, Text.literal(value), x, y, color, false);
    }

    private void wrapped(DrawContext ctx, String value, int x, int y, int maxWidth, int maxHeight, int color) {
        StringBuilder line = new StringBuilder();
        int lineY = y;
        for (String word : value.split("\\s+")) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (textRenderer.getWidth(candidate) > maxWidth && !line.isEmpty()) {
                text(ctx, line.toString(), x, lineY, color);
                line.setLength(0);
                lineY += 12;
                if (lineY > y + maxHeight - 10) return;
            }
            if (!line.isEmpty()) line.append(' ');
            line.append(word);
        }
        if (!line.isEmpty() && lineY <= y + maxHeight - 10) text(ctx, line.toString(), x, lineY, color);
    }

    private String trim(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max - 1) + "…";
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != 0) return false;
        int w = panelW(), h = panelH();

        for (int i = 0; i < TABS.length; i++) {
            int x = tabX(i);
            if (mouseY >= top + 42 && mouseY <= top + 68
                    && mouseX >= x && mouseX <= x + tabWidth()) {
                page = i;
                scroll = 0;
                draggingPreview = false;
                if (search != null) {
                    search.setText("");
                    search.setFocused(false);
                }
                selectDefaults();
                return true;
            }
        }

        if (page == 4 && mouseX >= left + 15 && mouseX <= left + 161
                && mouseY >= top + 105 && mouseY <= top + h - 28) {
            int row = (int) ((mouseY - (top + 105)) / ROW_H) + scroll;
            List<Path> photos = PhotoGallery.getPhotos(client);
            if (row >= 0 && row < photos.size()) selectedPhoto = photos.get(row);
            return true;
        }

        if ((page == 0 || page == 1) && mouseX >= left + w - 134 && mouseX <= left + w - 18
                && mouseY >= top + 118 && mouseY <= top + h - 30) {
            draggingPreview = true;
            return true;
        }

        if (page != 2 && page != 4 && mouseX >= left + 15 && mouseX <= left + 161
                && mouseY >= top + 105 && mouseY <= top + h - 28) {
            int row = (int) ((mouseY - (top + 105)) / ROW_H) + scroll;
            if (page == 3) {
                List<Identifier> all = new ArrayList<>(recipes());
                filter(all);
                if (row >= 0 && row < all.size()) selectedRecipe = all.get(row);
            } else {
                List<Identifier> all = new ArrayList<>(species());
                filter(all);
                if (row >= 0 && row < all.size()) {
                    selectedCreature = all.get(row);
                    previewId = null;
                    preview = null;
                }
            }
            return true;
        }
        return false;
    }

    private void filter(List<Identifier> all) {
        String query = search == null ? "" : search.getText().toLowerCase(Locale.ROOT).trim();
        if (!query.isEmpty()) all.removeIf(id -> !id.getPath().toLowerCase(Locale.ROOT).contains(query)
                && !name(id).toLowerCase(Locale.ROOT).contains(query));
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (draggingPreview && button == 0) {
            previewYaw += (float) deltaX * 0.018F;
            previewPitch = Math.max(-1.1F, Math.min(1.1F, previewPitch + (float) deltaY * 0.012F));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) draggingPreview = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (page != 2 && mouseX >= left + 12 && mouseX <= left + 164
                && mouseY >= top + 100 && mouseY <= top + panelH() - 25) {
            scroll = Math.max(0, scroll + (amount > 0 ? -3 : 3));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, amount);
    }

    @Override
    public boolean shouldPause() { return false; }
}
