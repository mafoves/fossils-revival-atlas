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
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class AtlasScreen extends Screen {
    private static final int PANEL_W = 510;
    private static final int PANEL_H = 340;
    private static final int ROW_H = 18;
    private static final String[] TABS = {"Существа", "Открытия", "Выращивание", "Рецепты"};

    private int page;
    private int scroll;
    private int left;
    private int top;
    private Identifier selectedCreature;
    private Identifier selectedRecipe;
    private Identifier previewId;
    private LivingEntity preview;
    private TextFieldWidget search;

    public AtlasScreen() {
        super(Text.literal("Fossil Atlas"));
    }

    @Override
    protected void init() {
        left = (width - Math.min(PANEL_W, width - 18)) / 2;
        top = (height - Math.min(PANEL_H, height - 18)) / 2;
        search = new TextFieldWidget(textRenderer, left + 13, top + 81, 146, 19, Text.literal("Поиск"));
        search.setMaxLength(48);
        search.setPlaceholder(Text.literal("Поиск..."));
        addDrawableChild(search);
        selectDefaults();
    }

    private int panelW() { return Math.min(PANEL_W, width - 18); }
    private int panelH() { return Math.min(PANEL_H, height - 18); }
    public boolean isSearchFocused() { return search != null && search.isFocused(); }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, 0xA9000000);
        int w = panelW(), h = panelH();
        ctx.fill(left - 2, top - 2, left + w + 2, top + h + 2, 0xD0000000);
        ctx.fill(left, top, left + w, top + h, 0xFF171A1F);
        ctx.fill(left + 1, top + 1, left + w - 1, top + 34, 0xFF242A32);
        ctx.fill(left, top, left + w, top + 3, 0xFFB88A4A);
        text(ctx, "FOSSIL ATLAS", left + 15, top + 12, 0xFFF0D7AE);
        text(ctx, "ПОЛЕВОЙ СПРАВОЧНИК", left + 150, top + 14, 0xFF9BA1AA);
        text(ctx, "J / ESC", left + w - 58, top + 13, 0xFFD0B184);

        for (int i = 0; i < TABS.length; i++) {
            int x = left + 12 + i * 117;
            boolean active = page == i;
            ctx.fill(x, top + 42, x + 112, top + 68, active ? 0xFF5A4630 : 0xFF292F37);
            ctx.fill(x, top + 66, x + 112, top + 68, active ? 0xFFD0A36A : 0xFF454C55);
            ctx.drawCenteredTextWithShadow(textRenderer, TABS[i], x + 56, top + 51,
                    active ? 0xFFFFE6BE : 0xFFBFC4CB);
        }

        if (page == 2) {
            search.setVisible(false);
            renderGrowth(ctx, w, h);
        } else {
            search.setVisible(true);
            renderList(ctx, mouseX, mouseY, h);
            if (page == 3) renderRecipe(ctx, w, h);
            else renderCreature(ctx, mouseX, mouseY, w, h);
        }

        int found = client == null ? 0 : AtlasDiscovery.getDiscovered(client).size();
        text(ctx, "Открыто: " + found + " / " + creatureIds().size(), left + 14, top + h - 18, 0xFF9EA4AD);
        super.render(ctx, mouseX, mouseY, delta);
    }

    private void renderList(DrawContext ctx, int mouseX, int mouseY, int panelH) {
        boolean recipePage = page == 3;
        ctx.fill(left + 12, top + 74, left + 164, top + panelH - 28, 0xFF222830);
        text(ctx, recipePage ? "РЕЦЕПТЫ FOSSIL" : page == 1 ? "МОЯ КОЛЛЕКЦИЯ" : "КАТАЛОГ ВИДОВ",
                left + 15, top + 69, 0xFFC9AD82);

        List<Identifier> entries = recipePage ? recipes() : species();
        String query = search.getText().toLowerCase(Locale.ROOT).trim();
        if (!query.isEmpty()) entries = entries.stream()
                .filter(id -> id.getPath().toLowerCase(Locale.ROOT).contains(query)
                        || name(id).toLowerCase(Locale.ROOT).contains(query)).toList();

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

    private void renderCreature(DrawContext ctx, int mouseX, int mouseY, int w, int h) {
        ctx.fill(left + 174, top + 74, left + w - 12, top + h - 28, 0xFF222830);
        if (selectedCreature == null) {
            text(ctx, "В реестре fossil не найдены существа.", left + 190, top + 96, 0xFFADB3BB);
            return;
        }
        EntityType<?> type = Registries.ENTITY_TYPE.get(selectedCreature);
        boolean discovered = AtlasDiscovery.isDiscovered(client, selectedCreature);
        text(ctx, name(selectedCreature), left + 188, top + 88, 0xFFF0D7AE);
        text(ctx, discovered ? "◆ ВИД ОТКРЫТ" : "◇ ЕЩЁ НЕ ИЗУЧЕН",
                left + 188, top + 107, discovered ? 0xFF9DC18E : 0xFFC7A56D);
        int textW = Math.max(110, w - 330);
        text(ctx, "ОПИСАНИЕ", left + 188, top + 135, 0xFFC9AD82);
        wrapped(ctx, description(selectedCreature), left + 188, top + 151, textW, 62, 0xFFD0D4DA);
        text(ctx, "ПОВЕДЕНИЕ", left + 188, top + 216, 0xFFC9AD82);
        wrapped(ctx, behaviour(selectedCreature), left + 188, top + 232, textW, 48, 0xFFD0D4DA);
        drawPreview(ctx, left + w - 83, top + h - 78, 64, mouseX, mouseY);
        text(ctx, "ID: " + selectedCreature, left + 188, top + h - 42, 0xFF858D98);
    }

    private void drawPreview(DrawContext ctx, int x, int y, int size, int mouseX, int mouseY) {
        if (client == null || client.world == null || selectedCreature == null) return;
        if (!selectedCreature.equals(previewId)) {
            previewId = selectedCreature;
            preview = null;
            EntityType<?> type = Registries.ENTITY_TYPE.get(selectedCreature);
            Entity entity = type == null ? null : type.create(client.world);
            if (entity instanceof LivingEntity living) preview = living;
        }
        if (preview != null) {
            try {
                InventoryScreen.drawEntity(ctx, x, y, size, mouseX - x, mouseY - y, preview);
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
        text(ctx, "РЕЗУЛЬТАТ", left + 190, top + 90, 0xFFC9AD82);
        ctx.drawItem(output, left + 190, top + 108);
        text(ctx, output.getCount() + " × " + output.getName().getString(), left + 218, top + 113, 0xFFE7E0D4);
        text(ctx, "ИНГРЕДИЕНТЫ", left + 190, top + 150, 0xFFC9AD82);
        int y = top + 170;
        for (Ingredient ingredient : recipe.getIngredients()) {
            ItemStack[] variants = ingredient.getMatchingStacks();
            String label = variants.length == 0 ? "Специальный ингредиент" : variants[0].getName().getString();
            text(ctx, "• " + trim(label, 32), left + 194, y, 0xFFD0D4DA);
            y += 16;
            if (y > top + h - 42) break;
        }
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
                .filter(recipe -> "fossil".equals(recipe.getId().getNamespace()))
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
        if (key.contains("tyranno")) return "Крупный двуногий хищник с массивной головой и мощными челюстями. Один из самых опасных наземных видов.";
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
        return "Доисторическое существо из Fossils and Archeology: Revival. Его модель и игровые особенности загружаются из оригинального мода.";
    }

    private String behaviour(Identifier id) {
        String key = id.getPath().toLowerCase(Locale.ROOT);
        if (key.contains("tyranno") || key.contains("raptor") || key.contains("spino")
                || key.contains("smilodon") || key.contains("mosasaur")) {
            return "Хищник. Не держи рядом потенциальную добычу; наблюдай за реакцией на других существ с безопасного расстояния.";
        }
        if (key.contains("triceratops") || key.contains("stego") || key.contains("brachio")
                || key.contains("ankyl") || key.contains("mammoth")) {
            return "Растительноядный вид. Обеспечь простор, подходящий корм и безопасное ограждение.";
        }
        if (key.contains("dodo")) return "Наземная нелетающая птица. Для наблюдения подойдёт спокойный открытый вольер.";
        if (key.contains("ptera") || key.contains("quetza")) return "Летающее животное. Оставь достаточно пространства для полёта и посадки.";
        return "Изучи реакцию животного на игрока и соседние виды в безопасной среде. Не делай выводов только по внешнему виду.";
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

        if (mouseY >= top + 42 && mouseY <= top + 68
                && mouseX >= left + 12 && mouseX <= left + w - 12) {
            page = Math.min(3, (int) ((mouseX - left - 12) / 117));
            scroll = 0;
            search.setText("");
            selectDefaults();
            return true;
        }

        if (page != 2 && mouseX >= left + 15 && mouseX <= left + 161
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
        String query = search.getText().toLowerCase(Locale.ROOT).trim();
        if (!query.isEmpty()) all.removeIf(id -> !id.getPath().toLowerCase(Locale.ROOT).contains(query)
                && !name(id).toLowerCase(Locale.ROOT).contains(query));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (page != 2 && mouseX >= left + 12 && mouseX <= left + 164
                && mouseY >= top + 100 && mouseY <= top + panelH() - 25) {
            scroll = Math.max(0, scroll + (verticalAmount > 0 ? -3 : 3));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean shouldPause() { return false; }
}
