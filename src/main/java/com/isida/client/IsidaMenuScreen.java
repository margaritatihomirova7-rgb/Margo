package com.isida.client;

import com.isida.IsidaNetworking;
import com.isida.IsidaScreenHandler;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * Окно Исиды по центру экрана: портрет, полоски состояния, кнопки команд,
 * слоты брони и руки, вещи Исиды и твой инвентарь.
 */
@Environment(EnvType.CLIENT)
public class IsidaMenuScreen extends HandledScreen<IsidaScreenHandler> {

    private static final int GOLD = 0xFFD4A82E;
    private static final int GOLD_DARK = 0xFF5A3A12;
    private static final int BACKGROUND = 0xF01E1626;
    private static final int INSET = 0xFF140E1A;

    private static final String[] GEAR_NAMES = {"Шлем", "Нагрудник", "Поножи", "Ботинки", "Предмет в руке"};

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

    private final List<Icon> icons = new ArrayList<>();

    public IsidaMenuScreen(IsidaScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
        this.backgroundWidth = 256;
        this.backgroundHeight = 238;
    }

    /** Вызывается из IsidaClient: связывает тип окна с этим экраном. */
    public static void registerReceiver() {
        HandledScreens.register(IsidaScreenHandler.TYPE, IsidaMenuScreen::new);
                IsidaSkillScreen.registerReceiver();
    }

    @Override
    protected void init() {
        super.init();
        this.icons.clear();

        int bx = this.x + 108;
        int by = this.y + 17;
        this.addAction(bx, by,
            this.handler.sitting ? "Встать" : "Сесть",
            this.handler.sitting ? "Исида встанет и пойдёт за тобой." : "Исида сядет и будет ждать на месте.",
            new ItemStack(Items.RED_BED), IsidaNetworking.ACTION_TOGGLE_SIT, true, true);
        this.addAction(bx + 24, by, "Погладить", "Мурр. Иногда за это даже дают опыт.",
            new ItemStack(Items.PINK_TULIP), IsidaNetworking.ACTION_PET, true, false);
        this.addAction(bx + 48, by, "Порыбачить", "Нужна удочка в ячейках. Исида ловит рыбу у берега.",
            new ItemStack(Items.FISHING_ROD), 2, true, true);
        this.addAction(bx + 72, by, "Рубить дерево", "Нужен топор в ячейках. Рубит ближайшие деревья.",
            new ItemStack(Items.IRON_AXE), 3, true, true);
        this.addAction(bx + 96, by, "Копать", "Нужна кирка в ячейках. Берёт руду, которую видно.",
            new ItemStack(Items.IRON_PICKAXE), 4, true, true);
                this.addDrawableChild(ButtonWidget.builder(Text.literal("Навыки"), b -> {
                PacketByteBuf skillBuf = PacketByteBufs.create();
                skillBuf.writeVarInt(this.handler.entityId);
                ClientPlayNetworking.send(com.isida.IsidaSkills.REQUEST, skillBuf);
            })
            .dimensions(this.x + this.backgroundWidth - 66, this.y + 3, 60, 13)
            .tooltip(Tooltip.of(Text.literal("Очки за уровни и способности Исиды")))
            .build());
    }

    private void addAction(int x, int y, String name, String tip, ItemStack icon,
                           int action, boolean enabled, boolean closeAfter) {
        ButtonWidget button = ButtonWidget.builder(Text.empty(), b -> {
                this.send(action);
                if (closeAfter) {
                    this.close();
                }
            })
            .dimensions(x, y, 20, 20)
            .tooltip(Tooltip.of(Text.literal(name + ": " + tip)))
            .build();
        button.active = enabled;
        this.addDrawableChild(button);
        this.icons.add(new Icon(icon, x + 2, y + 2));
    }

    private void send(int action) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(this.handler.entityId);
        buf.writeVarInt(action);
        ClientPlayNetworking.send(IsidaNetworking.ACTION, buf);
    }

    @Override
    public boolean shouldPause() {
        // В одиночной игре пауза остановила бы сервер, и команды не дошли бы.
        return false;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context);
        super.render(context, mouseX, mouseY, delta);
        for (Icon icon : this.icons) {
            context.drawItem(icon.stack, icon.x, icon.y);
        }
        this.drawMouseoverTooltip(context, mouseX, mouseY);
    }

    @Override
    protected void drawBackground(DrawContext context, float delta, int mouseX, int mouseY) {
        int left = this.x;
        int top = this.y;
        int w = this.backgroundWidth;
        int h = this.backgroundHeight;

        // Рамка и фон окна.
        context.fill(left - 2, top - 2, left + w + 2, top + h + 2, GOLD);
        context.fill(left - 1, top - 1, left + w + 1, top + h + 1, GOLD_DARK);
        context.fill(left, top, left + w, top + h, BACKGROUND);

        context.drawCenteredTextWithShadow(this.textRenderer,
            Text.literal("Королева Исида [" + this.handler.level + "]"), left + w / 2, top + 6, GOLD);

        // Рамка для портрета и сам портрет: Исида смотрит за курсором.
        context.fill(left + 29, top + 17, left + 101, top + 109, GOLD_DARK);
        context.fill(left + 30, top + 18, left + 100, top + 108, INSET);
        Entity entity = this.client != null && this.client.world != null
            ? this.client.world.getEntityById(this.handler.entityId) : null;
        float health = 0.0F;
        float maxHealth = 1.0F;
        if (entity instanceof LivingEntity) {
            LivingEntity living = (LivingEntity) entity;
            health = living.getHealth();
            maxHealth = living.getMaxHealth();
            int px = left + 65;
            int py = top + 102;
            InventoryScreen.drawEntity(context, px, py, 38,
                (float) px - mouseX, (float) (py - 50) - mouseY, living);
        }

        // Полоски состояния.
        int bx = left + 108;
        this.drawBar(context, bx, top + 46, 136, 10, health / maxHealth, 0xFFC03030,
            "Здоровье " + Math.round(health) + "/" + Math.round(maxHealth));
        this.drawBar(context, bx, top + 58, 136, 10, this.handler.hunger / 100.0F, 0xFFD98A24,
            "Сытость " + this.handler.hunger + "/100");
        if (this.handler.level >= 30) {
            this.drawBar(context, bx, top + 70, 136, 10, 1.0F, 0xFF4FA64F, "Макс. уровень");
        } else {
            this.drawBar(context, bx, top + 70, 136, 10,
                this.handler.xp / (float) this.handler.xpNeeded, 0xFF4FA64F,
                "Опыт " + this.handler.xp + "/" + this.handler.xpNeeded);
        }

        // Подложки под слоты.
        for (Slot slot : this.handler.slots) {
            int sx = left + slot.x - 1;
            int sy = top + slot.y - 1;
            context.fill(sx, sy, sx + 18, sy + 18, GOLD_DARK);
            context.fill(sx + 1, sy + 1, sx + 17, sy + 17, INSET);
            if (this.handler.isLockedSlot(slot)) {
                context.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xE0000000);
                context.drawCenteredTextWithShadow(this.textRenderer, Text.literal("x"), sx + 9, sy + 5, 0xFFAA3030);
            }
        }

        context.drawTextWithShadow(this.textRenderer, "Твой инвентарь", left + 47, top + 146, 0xFFAAAAAA);
    }

    private void drawBar(DrawContext context, int x, int y, int w, int h, float fraction, int color, String text) {
        context.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF000000);
        context.fill(x, y, x + w, y + h, 0xFF3A3040);
        int filled = (int) (w * Math.max(0.0F, Math.min(1.0F, fraction)));
        context.fill(x, y, x + filled, y + h, color);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(text), x + w / 2, y + 1, 0xFFFFFF);
    }

    @Override
    protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
        // Стандартные подписи не нужны: всё нарисовано в drawBackground.
    }

    @Override
    protected void drawMouseoverTooltip(DrawContext context, int x, int y) {
        // Над пустым слотом снаряжения показываем, что туда класть.
        if (this.focusedSlot != null && !this.focusedSlot.hasStack()
            && this.focusedSlot.id >= 0 && this.focusedSlot.id < GEAR_NAMES.length
            && this.handler.getCursorStack().isEmpty()) {
            context.drawTooltip(this.textRenderer, Text.literal(GEAR_NAMES[this.focusedSlot.id]), x, y);
            return;
        }
        super.drawMouseoverTooltip(context, x, y);
    }
}
