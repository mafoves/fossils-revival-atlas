package ru.klamzy.fossilatlas.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.List;

/** Compact, always-on quest tracker rendered as part of the ordinary game HUD. */
public final class AtlasQuestHud {
    private static final int PANEL_WIDTH = 190;
    private static final int PANEL_HEIGHT = 76;
    private static final int TOP = 8;
    private static final int CORNER_RADIUS = 5;

    private AtlasQuestHud() {}

    public static void render(MinecraftClient client, DrawContext context) {
        if (client == null || client.player == null || client.world == null) return;

        List<AtlasQuests.Task> tasks = AtlasQuests.getTasks(client);
        if (tasks.isEmpty()) return;

        int x = (context.getScaledWindowWidth() - PANEL_WIDTH) / 2;
        int y = TOP;

        fillRounded(context, x - 2, y - 2, PANEL_WIDTH + 4, PANEL_HEIGHT + 4,
                CORNER_RADIUS + 2, 0xA8000000);
        fillRounded(context, x, y, PANEL_WIDTH, PANEL_HEIGHT,
                CORNER_RADIUS, 0xD8171A1F);
        fillRoundedTop(context, x + 1, y + 1, PANEL_WIDTH - 2, 19,
                CORNER_RADIUS, 0xE8242A32);
        fillRoundedTop(context, x, y, PANEL_WIDTH, 5,
                CORNER_RADIUS, 0xFFD0A36A);

        drawText(context, client, "ПОЛЕВЫЕ ЗАДАНИЯ", x + 8, y + 6, 0xFFF0D7AE);
        int completed = AtlasQuests.completedCount(client);
        String progress = completed + "/" + tasks.size();
        int progressX = x + PANEL_WIDTH - client.textRenderer.getWidth(progress) - 8;
        drawText(context, client, progress, progressX, y + 6, 0xFFBFC4CB);

        int rowY = y + 22;
        for (AtlasQuests.Task task : tasks) {
            int color = task.completed() ? 0xFF9DC18E : 0xFFD0D4DA;
            String marker = task.completed() ? "✓" : "·";
            drawText(context, client, marker, x + 8, rowY,
                    task.completed() ? 0xFF9DC18E : 0xFFC9AD82);
            String label = task.title();
            int maxTextWidth = PANEL_WIDTH - 29;
            while (client.textRenderer.getWidth(label) > maxTextWidth && label.length() > 3) {
                label = label.substring(0, label.length() - 2) + "…";
            }
            drawText(context, client, label, x + 20, rowY, color);
            rowY += 12;
        }
    }

    private static void drawText(DrawContext context, MinecraftClient client,
                                 String value, int x, int y, int color) {
        context.drawText(client.textRenderer, Text.literal(value), x, y, color, true);
    }

    private static void fillRounded(DrawContext context, int x, int y, int width, int height,
                                    int radius, int color) {
        if (width <= 0 || height <= 0) return;
        int r = Math.max(0, Math.min(radius, Math.min(width / 2, height / 2)));
        for (int row = 0; row < height; row++) {
            int inset = 0;
            if (row < r) {
                double dy = r - row - 0.5D;
                inset = r - (int) Math.floor(Math.sqrt(r * r - dy * dy));
            } else if (row >= height - r) {
                double dy = row - (height - r) + 0.5D;
                inset = r - (int) Math.floor(Math.sqrt(r * r - dy * dy));
            }
            context.fill(x + inset, y + row, x + width - inset, y + row + 1, color);
        }
    }

    private static void fillRoundedTop(DrawContext context, int x, int y, int width, int height,
                                       int radius, int color) {
        if (width <= 0 || height <= 0) return;
        int r = Math.max(0, Math.min(radius, Math.min(width / 2, height)));
        for (int row = 0; row < height; row++) {
            int inset = 0;
            if (row < r) {
                double dy = r - row - 0.5D;
                inset = r - (int) Math.floor(Math.sqrt(r * r - dy * dy));
            }
            context.fill(x + inset, y + row, x + width - inset, y + row + 1, color);
        }
    }
}
