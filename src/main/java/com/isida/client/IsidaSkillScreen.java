package com.isida.client;

import com.isida.IsidaSkills;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * Окно прокачки: три категории навыков и вкладка достижений.
 * Покупка проверяется на сервере, окно только показывает состояние.
 */
@Environment(EnvType.CLIENT)
public class IsidaSkillScreen extends Screen {

    private static final int GOLD = 0xFFD4A82E;
    private static final int GOLD_DARK = 0xFF5A3A12;
    private static final int BACKGROUND = 0xF01E1626;
    private static final int INSET = 0xFF140E1A;
    private static final int GREEN = 0xFF8CFF8C;
    private static final int GRAY = 0xFF8A8A8A;

    private static final int W = 320;
    private static final int H = 304;
    private static final int ROW_H = 20;
    private static final int ACH_ROW_H = 16;

    private static final String[] TAB_NAMES = {"Добыча", "Защита", "Компаньон", "Достижения"};

    private static int lastTab = 0;

    private final int entityId;
    private int level;
    private int free;
    private final int[] ranks = new int[IsidaSkills.COUNT];
    private int achBits;
    private final long[] counters = new long[IsidaSkills.COUNTERS];

    private int tab = lastTab;
    private int hovered = -1;
    private int left;
    private int top;
    private final List<Integer> shown = new ArrayList<>();

    public IsidaSkillScreen(int entityId) {
        super(Text.literal("Навыки Исиды"));
        this.entityId = entityId;
    }

    /** Связывает пакет с сервера с этим окном. Вызывается из IsidaMenuScreen.registerReceiver(). */
    public static void registerReceiver() {
        ClientPlayNetworking.registerGlobalReceiver(IsidaSkills.STATE, (client, handler, buf, sender) -> {
            int id = buf.readVarInt();
            int level = buf.readVarInt();
            int free = buf.readVarInt();
            int[] ranks = new int[IsidaSkills.COUNT];
            for (int i = 0; i < ranks.length; i++) {
                ranks[i] = buf.readVarInt();
            }
            int bits = buf.readVarInt();
            long[] counters = new long[IsidaSkills.COUNTERS];
            for (int i = 0; i < counters.length; i++) {
                counters[i] = buf.readVarLong();
            }
            client.execute(() -> {
                IsidaSkillScreen screen;
                boolean fresh = false;
                if (client.currentScreen instanceof IsidaSkillScreen
                    && ((IsidaSkillScreen) client.currentScreen).entityId == id) {
                    screen = (IsidaSkillScreen) client.currentScreen;
                } else {
                    screen = new IsidaSkillScreen(id);
                    fresh = true;
                }
                screen.level = level;
                screen.free = free;
                System.arraycopy(ranks, 0, screen.ranks, 0, ranks.length);
                screen.achBits = bits;
                System.arraycopy(counters, 0, screen.counters, 0, counters.length);
                if (fresh) {
                    client.setScreen(screen);
                } else {
                    screen.clearAndInit();
                }
            });
        });
    }

    // ------------------------------------------------------------ состояние навыков

    /** 0 доступен, 1 заблокирован, 2 прокачан полностью, 3 нет очков. */
    private int state(int skill) {
        if (this.ranks[skill] >= IsidaSkills.MAX[skill]) {
            return 2;
        }
        int req = IsidaSkills.REQUIRES[skill];
        if (req >= 0 && this.ranks[req] <= 0) {
            return 1;
        }
        return this.free > 0 ? 0 : 3;
    }

    @Override
    protected void init() {
        this.left = (this.width - W) / 2;
        this.top = (this.height - H) / 2;

        // Вкладки.
        for (int i = 0; i < TAB_NAMES.length; i++) {
            final int index = i;
            ButtonWidget button = ButtonWidget.builder(Text.literal(TAB_NAMES[i]), b -> {
                    this.tab = index;
                    lastTab = index;
                    this.clearAndInit();
                })
                .dimensions(this.left + 6 + i * 78, this.top + 36, 74, 16).build();
            button.active = this.tab != i;
            this.addDrawableChild(button);
        }

        // Список навыков выбранной категории и кнопки покупки.
        this.shown.clear();
        if (this.tab < 3) {
            for (int i = 0; i < IsidaSkills.COUNT; i++) {
                if (IsidaSkills.CATEGORY[i] == this.tab) {
                    this.shown.add(i);
                }
            }
            for (int row = 0; row < this.shown.size(); row++) {
                final int skill = this.shown.get(row);
                int state = this.state(skill);
                String label;
                switch (state) {
                    case 0:
                        label = "Купить (1)";
                        break;
                    case 1:
                        label = "Закрыто";
                        break;
                    case 2:
                        label = "Макс.";
                        break;
                    default:
                        label = "Нет очков";
                        break;
                }
                ButtonWidget buy = ButtonWidget.builder(Text.literal(label), b -> this.send(skill))
                    .dimensions(this.left + W - 10 - 66, this.top + 58 + row * ROW_H + 1, 66, ROW_H - 2).build();
                buy.active = state == 0;
                this.addDrawableChild(buy);
            }
        }

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Закрыть"), b -> this.close())
            .dimensions(this.left + W / 2 - 50, this.top + H - 22, 100, 16).build());
    }

    private void send(int skill) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(this.entityId);
        buf.writeVarInt(skill);
        ClientPlayNetworking.send(IsidaSkills.BUY, buf);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private static ItemStack icon(int skill) {
        switch (skill) {
            case IsidaSkills.MINE_OPEN:
                return new ItemStack(Items.IRON_PICKAXE);
            case IsidaSkills.FISH_OPEN:
                return new ItemStack(Items.FISHING_ROD);
            case IsidaSkills.WOOD_SPEED:
                return new ItemStack(Items.IRON_AXE);
            case IsidaSkills.MINE_SPEED:
                return new ItemStack(Items.GOLDEN_PICKAXE);
            case IsidaSkills.STOCK:
                return new ItemStack(Items.BARREL);
            case IsidaSkills.PANTRY:
                return new ItemStack(Items.CHEST);
            case IsidaSkills.PROSPECTOR:
                return new ItemStack(Items.DIAMOND_ORE);
            case IsidaSkills.CAT_LUCK:
                return new ItemStack(Items.COD);
            case IsidaSkills.COMBAT_OPEN:
                return new ItemStack(Items.IRON_SWORD);
            case IsidaSkills.CLAWS:
                return new ItemStack(Items.BONE);
            case IsidaSkills.SWIFT:
                return new ItemStack(Items.FEATHER);
            case IsidaSkills.GIFTS:
                return new ItemStack(Items.PINK_TULIP);
            case IsidaSkills.HEARING:
                return new ItemStack(Items.NOTE_BLOCK);
            default:
                return new ItemStack(Items.LEAD);
        }
    }

    private String progressText(int ach) {
        long value = Math.min(this.counters[IsidaSkills.ACH_COUNTER[ach]], IsidaSkills.ACH_TARGET[ach]);
        long target = IsidaSkills.ACH_TARGET[ach];
        if (IsidaSkills.ACH_COUNTER[ach] == IsidaSkills.C_TIME) {
            return (value / 3600) + " ч " + ((value % 3600) / 60) + " мин / " + (target / 3600) + " ч";
        }
        if (IsidaSkills.ACH_COUNTER[ach] == IsidaSkills.C_DIST) {
            return value + " / " + target + " блоков";
        }
        return value + " / " + target;
    }

    private boolean achDone(int ach) {
        return (this.achBits & (1 << ach)) != 0;
    }

    // ------------------------------------------------------------ рисование

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context);

        context.fill(this.left - 2, this.top - 2, this.left + W + 2, this.top + H + 2, GOLD);
        context.fill(this.left - 1, this.top - 1, this.left + W + 1, this.top + H + 1, GOLD_DARK);
        context.fill(this.left, this.top, this.left + W, this.top + H, BACKGROUND);

        context.drawCenteredTextWithShadow(this.textRenderer,
            Text.literal("Прокачка королевы Исиды"), this.left + W / 2, this.top + 8, GOLD);
        context.drawCenteredTextWithShadow(this.textRenderer,
            Text.literal("Уровень дружбы: " + this.level + " / 30     Очки навыков: " + this.free),
            this.left + W / 2, this.top + 22, this.free > 0 ? GREEN : 0xFFAAAAAA);

        this.hovered = -1;
        if (this.tab < 3) {
            this.renderSkills(context, mouseX, mouseY);
        } else {
            this.renderAchievements(context, mouseX, mouseY);
        }

        super.render(context, mouseX, mouseY, delta);
    }

    private void renderSkills(DrawContext context, int mouseX, int mouseY) {
        for (int row = 0; row < this.shown.size(); row++) {
            int skill = this.shown.get(row);
            int y = this.top + 58 + row * ROW_H;
            if (mouseX >= this.left + 10 && mouseX < this.left + W - 10 && mouseY >= y && mouseY < y + ROW_H) {
                this.hovered = skill;
            }
            if (this.hovered == skill) {
                context.fill(this.left + 10, y, this.left + W - 10, y + ROW_H - 1, 0x40D4A82E);
            }
            int state = this.state(skill);
            int color = state == 2 ? GREEN : (state == 1 ? GRAY : 0xFFFFFFFF);
            context.drawItem(icon(skill), this.left + 12, y + 2);
            context.drawTextWithShadow(this.textRenderer, IsidaSkills.NAMES[skill], this.left + 32, y + 6, color);
            int max = IsidaSkills.MAX[skill];
            for (int p = 0; p < max; p++) {
                int px = this.left + 168 + p * 9;
                context.fill(px - 1, y + 5, px + 7, y + 13, 0xFF000000);
                context.fill(px, y + 6, px + 6, y + 12, p < this.ranks[skill] ? GOLD : 0xFF3A2A44);
            }
        }

        // Панель описания.
        int py = this.top + 58 + 8 * ROW_H + 4;
        context.fill(this.left + 10, py, this.left + W - 10, py + 66, GOLD_DARK);
        context.fill(this.left + 11, py + 1, this.left + W - 11, py + 65, INSET);
        int s = this.hovered;
        if (s < 0) {
            context.drawTextWrapped(this.textRenderer,
                Text.literal("Наведи курсор на навык, чтобы увидеть, что он делает. Очки дают за уровни дружбы и достижения."),
                this.left + 16, py + 8, W - 32, 0xFFAAAAAA);
            return;
        }
        int rank = this.ranks[s];
        int max = IsidaSkills.MAX[s];
        context.drawTextWithShadow(this.textRenderer,
            IsidaSkills.NAMES[s] + "   уровень " + rank + " / " + max, this.left + 16, py + 4, GOLD);
        context.drawTextWrapped(this.textRenderer, Text.literal(IsidaSkills.DESCS[s]),
            this.left + 16, py + 15, W - 32, 0xFFCCCCCC);
        context.drawTextWithShadow(this.textRenderer,
            "Сейчас: " + IsidaSkills.effect(s, rank), this.left + 16, py + 38, 0xFFFFFFFF);
        int state = this.state(s);
        String line;
        int lineColor = GREEN;
        if (state == 2) {
            line = "Максимальный уровень достигнут";
        } else if (state == 1) {
            line = IsidaSkills.REQUIRES_TEXT[s];
            lineColor = 0xFFFF7070;
        } else {
            line = (max == 1 ? "Открыть — 1 очко" : "Следующий уровень — 1 очко") + ": " + IsidaSkills.effect(s, rank + 1);
        }
        context.drawTextWithShadow(this.textRenderer, line, this.left + 16, py + 51, lineColor);
    }

    private void renderAchievements(DrawContext context, int mouseX, int mouseY) {
        for (int i = 0; i < IsidaSkills.ACH_COUNT; i++) {
            int y = this.top + 58 + i * ACH_ROW_H;
            if (mouseX >= this.left + 10 && mouseX < this.left + W - 10 && mouseY >= y && mouseY < y + ACH_ROW_H) {
                this.hovered = i;
            }
            if (this.hovered == i) {
                context.fill(this.left + 10, y, this.left + W - 10, y + ACH_ROW_H - 1, 0x40D4A82E);
            }
            boolean done = this.achDone(i);
            context.drawTextWithShadow(this.textRenderer, IsidaSkills.ACH_NAMES[i], this.left + 14, y + 4,
                done ? GREEN : 0xFFFFFFFF);
            long value = Math.min(this.counters[IsidaSkills.ACH_COUNTER[i]], IsidaSkills.ACH_TARGET[i]);
            float fraction = value / (float) IsidaSkills.ACH_TARGET[i];
            int bx = this.left + 150;
            int bw = 110;
            context.fill(bx - 1, y + 4, bx + bw + 1, y + 12, 0xFF000000);
            context.fill(bx, y + 5, bx + bw, y + 11, 0xFF3A3040);
            context.fill(bx, y + 5, bx + (int) (bw * fraction), y + 11, done ? 0xFF4FA64F : GOLD);
            context.drawTextWithShadow(this.textRenderer, "+" + IsidaSkills.ACH_REWARD[i], this.left + 268, y + 4, GOLD);
            if (done) {
                context.drawTextWithShadow(this.textRenderer, "Готово", this.left + 284, y + 4, GREEN);
            }
        }

        int py = this.top + 58 + IsidaSkills.ACH_COUNT * ACH_ROW_H + 6;
        context.fill(this.left + 10, py, this.left + W - 10, py + 44, GOLD_DARK);
        context.fill(this.left + 11, py + 1, this.left + W - 11, py + 43, INSET);
        int a = this.hovered;
        if (a < 0) {
            context.drawTextWrapped(this.textRenderer,
                Text.literal("Достижения дают очки навыков. Наведи курсор, чтобы увидеть условие."),
                this.left + 16, py + 8, W - 32, 0xFFAAAAAA);
            return;
        }
        context.drawTextWithShadow(this.textRenderer, IsidaSkills.ACH_NAMES[a]
            + (this.achDone(a) ? "  (получено)" : ""), this.left + 16, py + 4, GOLD);
        context.drawTextWrapped(this.textRenderer, Text.literal(IsidaSkills.ACH_DESCS[a]),
            this.left + 16, py + 15, W - 32, 0xFFCCCCCC);
        context.drawTextWithShadow(this.textRenderer,
            "Прогресс: " + this.progressText(a) + "     Награда: +" + IsidaSkills.ACH_REWARD[a] + " оч.",
            this.left + 16, py + 31, 0xFFFFFFFF);
    }
}
