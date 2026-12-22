package com.isida.client;

import com.isida.IsidaEntity;
import com.isida.IsidaNetworking;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * Окно меню Исиды по центру экрана: портрет, полоски состояния и кнопки команд.
 */
@Environment(EnvType.CLIENT)
public class IsidaMenuScreen extends Screen {

    private static final int W = 250;
    private static final int H = 178;

    private static final int GOLD = 0xFFD4A82E;
    private static final int GOLD_DARK = 0xFF5A3A12;
    private static final int BACKGROUND = 0xF01E1626;
    private static final int INSET = 0xFF140E1A;

    private static class Icon {
        final ItemStack stack;
        final int x;
        final int y;

        Icon(ItemStack stack, int x, int y) {
            this.stack = stack;
            this.x = x;
            this.y = y;
        }
    }

    private final IsidaEntity isida;
    private final int level;
    private final int xp;
    private final int xpNeeded;
    private final int hunger;
    private final boolean sitting;

    private final List<Icon> icons = new ArrayList<>();
    private int left;
    private int top;

    public IsidaMenuScreen(IsidaEntity isida, int level, int xp, int xpNeeded, int hunger, boolean sitting) {
        super(Text.literal("Исида"));
        this.isida = isida;
        this.level = level;
        this.xp = xp;
        this.xpNeeded = xpNeeded;
        this.hunger = hunger;
        this.sitting = sitting;
    }

    /** Вызывается из IsidaClient: ждём от сервера сигнал «открой меню». */
    public static void registerReceiver() {
        ClientPlayNetworking.registerGlobalReceiver(IsidaNetworking.OPEN_MENU,
            (client, handler, buf, responseSender) -> {
                int entityId = buf.readVarInt();
                int level = buf.readVarInt();
                int xp = buf.readVarInt();
                int xpNeeded = buf.readVarInt();
                int hunger = buf.readVarInt();
                boolean sitting = buf.readBoolean();
                client.execute(() -> {
                    if (client.world == null) {
                        return;
                    }
                    Entity entity = client.world.getEntityById(entityId);
                    if (entity instanceof IsidaEntity) {
                        client.setScreen(new IsidaMenuScreen(
                            (IsidaEntity) entity, level, xp, xpNeeded, hunger, sitting));
                    }
                });
            });
    }

    @Override
    protected void init() {
        this.icons.clear();
        this.left = (this.width - W) / 2;
        this.top = (this.height - H) / 2;

        int x = this.left + 118;
        int w = 122;
        int y = this.top + 26;
        int step = 24;

        addAction(x, y, w, sitting ? "Встать" : "Сесть",
            sitting ? "Исида встанет и пойдёт за тобой." : "Исида сядет и будет ждать на месте.",
            new ItemStack(Items.RED_BED), IsidaNetworking.ACTION_TOGGLE_SIT, true, true);
        addAction(x, y + step, w, "Погладить", "Мурр. Иногда за это даже дают опыт.",
            new ItemStack(Items.PINK_TULIP), IsidaNetworking.ACTION_PET, true, false);
        addAction(x, y + step * 2, w, "Порыбачить", "Скоро: Исида ещё учится.",
            new ItemStack(Items.FISHING_ROD), 2, false, true);
        addAction(x, y + step * 3, w, "Рубить дерево", "Скоро: Исида ещё учится.",
            new ItemStack(Items.IRON_AXE), 3, false, true);
        addAction(x, y + step * 4, w, "Копать", "Скоро: Исида ещё учится.",
            new ItemStack(Items.IRON_PICKAXE), 4, false, true);

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Закрыть"), button -> this.close())
            .dimensions(x, this.top + 152, w, 20).build());
    }

    private void addAction(int x, int y, int w, String label, String tip, ItemStack icon,
                           int action, boolean enabled, boolean closeAfter) {
        ButtonWidget button = ButtonWidget.builder(Text.literal(label), b -> {
                send(action);
                if (closeAfter) {
                    this.close();
                }
            })
            .dimensions(x, y, w, 20)
            .tooltip(Tooltip.of(Text.literal(tip)))
            .build();
        button.active = enabled;
        this.addDrawableChild(button);
        this.icons.add(new Icon(icon, x + 4, y + 2));
    }

    private void send(int action) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(this.isida.getId());
        buf.writeVarInt(action);
        ClientPlayNetworking.send(IsidaNetworking.ACTION, buf);
    }

    @Override
    public boolean shouldPause() {
        // Важно: в одиночной игре пауза остановила бы сервер, и команды не дошли бы.
        return false;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context);

        // Рамка и фон окна.
        context.fill(left - 2, top - 2, left + W + 2, top + H + 2, GOLD);
        context.fill(left - 1, top - 1, left + W + 1, top + H + 1, GOLD_DARK);
        context.fill(left, top, left + W, top + H, BACKGROUND);

        context.drawCenteredTextWithShadow(this.textRenderer,
            Text.literal("Королева Исида [" + level + "]"), left + W / 2, top + 8, GOLD);

        // Рамка для портрета.
        context.fill(left + 9, top + 23, left + 105, top + 121, GOLD_DARK);
        context.fill(left + 10, top + 24, left + 104, top + 120, INSET);

        super.render(context, mouseX, mouseY, delta);

        for (Icon icon : this.icons) {
            context.drawItem(icon.stack, icon.x, icon.y);
        }

        // 3D-портрет: Исида смотрит за курсором.
        int px = left + 57;
        int py = top + 112;
        InventoryScreen.drawEntity(context, px, py, 42,
            (float) px - mouseX, (float) (py - 50) - mouseY, this.isida);

        // Полоски состояния.
        float health = this.isida.getHealth();
        float maxHealth = this.isida.getMaxHealth();
        drawBar(context, left + 10, top + 126, 94, 12, health / maxHealth, 0xFFC03030,
            "Здоровье " + Math.round(health) + "/" + Math.round(maxHealth));
        drawBar(context, left + 10, top + 141, 94, 12, hunger / (float) IsidaEntity.MAX_HUNGER, 0xFFD98A24,
            "Сытость " + hunger + "/" + IsidaEntity.MAX_HUNGER);
        if (level >= IsidaEntity.MAX_LEVEL) {
            drawBar(context, left + 10, top + 156, 94, 12, 1.0F, 0xFF4FA64F, "Макс. уровень");
        } else {
            drawBar(context, left + 10, top + 156, 94, 12, xp / (float) xpNeeded, 0xFF4FA64F,
                "Опыт " + xp + "/" + xpNeeded);
        }
    }

    private void drawBar(DrawContext context, int x, int y, int w, int h, float fraction, int color, String text) {
        context.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF000000);
        context.fill(x, y, x + w, y + h, 0xFF3A3040);
        int filled = (int) (w * Math.max(0.0F, Math.min(1.0F, fraction)));
        context.fill(x, y, x + filled, y + h, color);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(text), x + w / 2, y + 2, 0xFFFFFF);
    }
}
