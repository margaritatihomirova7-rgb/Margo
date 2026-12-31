package com.isida;

import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.Identifier;

/**
 * Окно Исиды: слоты брони и руки, 15 ячеек для вещей и инвентарь игрока.
 * Номера слотов: 0-4 снаряжение, 5-19 вещи Исиды, 20-46 инвентарь игрока, 47-55 панель быстрого доступа.
 */
public class IsidaScreenHandler extends ScreenHandler {

    public static ScreenHandlerType<IsidaScreenHandler> TYPE;

    public static final int GEAR_SIZE = 5;
    public static final int STORAGE_SIZE = 15;

    private static final int GEAR_END = GEAR_SIZE;
    private static final int STORAGE_END = GEAR_END + STORAGE_SIZE;
    private static final int PLAYER_END = STORAGE_END + 36;

    private static final EquipmentSlot[] GEAR_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND
    };

    /** Данные для рисования окна (на сервере берутся у Исиды, на клиенте приходят в пакете). */
    public final int entityId;
    public final int level;
    public final int xp;
    public final int xpNeeded;
    public final int hunger;
    public final boolean sitting;
     public final int unlocked;
     private int giftBase = 0;

    private final IsidaEntity isida;

    public static void register() {
        TYPE = Registry.register(Registries.SCREEN_HANDLER, new Identifier("isida", "isida_menu"),
            new ExtendedScreenHandlerType<>(IsidaScreenHandler::new));
    }

    /** Серверная сторона: настоящие вещи и снаряжение Исиды. */
    public IsidaScreenHandler(int syncId, PlayerInventory playerInventory, IsidaEntity isida) {
        super(TYPE, syncId);
        this.isida = isida;
        this.entityId = isida.getId();
        this.level = isida.getIsidaLevel();
        this.xp = isida.getIsidaXp();
        this.xpNeeded = isida.getIsidaXpNeeded();
        this.hunger = isida.getIsidaHunger();
        this.sitting = isida.isSitting();
        this.unlocked = IsidaSkills.pantrySlots(isida);
        this.giftBase = IsidaSkills.countItems(isida);
        this.addAllSlots(playerInventory, new GearInventory(isida), isida.getIsidaInventory());
    }

    /** Клиентская сторона: пустые вещи, сервер сам пришлёт их содержимое. */
    public IsidaScreenHandler(int syncId, PlayerInventory playerInventory, PacketByteBuf buf) {
        super(TYPE, syncId);
        this.isida = null;
        this.entityId = buf.readVarInt();
        this.level = buf.readVarInt();
        this.xp = buf.readVarInt();
        this.xpNeeded = buf.readVarInt();
        this.hunger = buf.readVarInt();
        this.sitting = buf.readBoolean();
        this.unlocked = buf.readVarInt();
        this.addAllSlots(playerInventory, new SimpleInventory(GEAR_SIZE), new SimpleInventory(STORAGE_SIZE));
    }

    private void addAllSlots(PlayerInventory playerInventory, Inventory gear, Inventory storage) {
        // Снаряжение: шлем, нагрудник, поножи, ботинки, предмет в руке.
        for (int i = 0; i < GEAR_SIZE; i++) {
            this.addSlot(new GearSlot(gear, i, 8, 18 + i * 18, GEAR_SLOTS[i]));
        }
        // Вещи Исиды: 3 ряда по 5.
        for (int i = 0; i < STORAGE_SIZE; i++) {
            this.addSlot(new PantrySlot(storage, i, 108 + (i % 5) * 18, 88 + (i / 5) * 18));
        }
        // Инвентарь игрока.
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 47 + col * 18, 156 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 47 + col * 18, 214));
        }
    }

     /** Ячейка кладовой: закрыта, пока не куплен нужный уровень навыка. */
 private class PantrySlot extends Slot {
     private final int pantryIndex;

     PantrySlot(Inventory inventory, int index, int x, int y) {
         super(inventory, index, x, y);
         this.pantryIndex = index;
     }

     @Override
     public boolean canInsert(ItemStack stack) {
         return this.pantryIndex < IsidaScreenHandler.this.unlocked;
     }
 }

 public boolean isLockedSlot(Slot slot) {
     return slot.id >= GEAR_END && slot.id < STORAGE_END && slot.getIndex() >= this.unlocked;
 }

 @Override
 public void onClosed(PlayerEntity player) {
     super.onClosed(player);
     if (this.isida != null && !player.getWorld().isClient) {
         IsidaSkills.onMenuClosed(this.isida, this.giftBase);
     }
 }
    /** В какой слот надевается предмет: броня идёт на своё место, остальное в руку. */
    public static EquipmentSlot slotFor(ItemStack stack) {
        if (stack.getItem() instanceof ArmorItem) {
            return ((ArmorItem) stack.getItem()).getSlotType();
        }
        return EquipmentSlot.MAINHAND;
    }

    private static int gearIndex(EquipmentSlot slot) {
        switch (slot) {
            case HEAD:
                return 0;
            case CHEST:
                return 1;
            case LEGS:
                return 2;
            case FEET:
                return 3;
            default:
                return 4;
        }
    }

    @Override
    public ItemStack quickMove(PlayerEntity player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasStack()) {
            return ItemStack.EMPTY;
        }
        ItemStack original = slot.getStack();
        ItemStack result = original.copy();

        if (index < STORAGE_END) {
            // Из Исиды в инвентарь игрока.
            if (!this.insertItem(original, STORAGE_END, PLAYER_END, true)) {
                return ItemStack.EMPTY;
            }
        } else {
            // Из инвентаря игрока: броня сразу надевается, остальное идёт в ячейки.
            boolean moved = false;
            EquipmentSlot type = slotFor(original);
            if (type != EquipmentSlot.MAINHAND) {
                int target = gearIndex(type);
                if (!this.slots.get(target).hasStack()) {
                    moved = this.insertItem(original, target, target + 1, false);
                }
            }
            if (!moved && !this.insertItem(original, GEAR_END, STORAGE_END, false)) {
                return ItemStack.EMPTY;
            }
        }

        if (original.isEmpty()) {
            slot.setStack(ItemStack.EMPTY);
        } else {
            slot.markDirty();
        }
        return result;
    }

    @Override
    public boolean canUse(PlayerEntity player) {
        if (this.isida == null) {
            return true;
        }
        return this.isida.isAlive() && this.isida.squaredDistanceTo(player) < 64.0;
    }

    /** Слот снаряжения: только по одному предмету, броня только на своё место. */
    private static class GearSlot extends Slot {
        private final EquipmentSlot type;

        GearSlot(Inventory inventory, int index, int x, int y, EquipmentSlot type) {
            super(inventory, index, x, y);
            this.type = type;
        }

        @Override
        public boolean canInsert(ItemStack stack) {
            if (this.type == EquipmentSlot.MAINHAND) {
                return true;
            }
            return slotFor(stack) == this.type;
        }

        @Override
        public int getMaxItemCount() {
            return 1;
        }
    }

    /** «Инвентарь», который на самом деле показывает снаряжение Исиды (броню и предмет в руке). */
    private static class GearInventory implements Inventory {
        private final IsidaEntity isida;

        GearInventory(IsidaEntity isida) {
            this.isida = isida;
        }

        @Override
        public int size() {
            return GEAR_SIZE;
        }

        @Override
        public boolean isEmpty() {
            for (int i = 0; i < GEAR_SIZE; i++) {
                if (!this.getStack(i).isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public ItemStack getStack(int slot) {
            return this.isida.getEquippedStack(GEAR_SLOTS[slot]);
        }

        @Override
        public ItemStack removeStack(int slot, int amount) {
            ItemStack stack = this.getStack(slot);
            if (stack.isEmpty()) {
                return ItemStack.EMPTY;
            }
            ItemStack result = stack.split(amount);
            if (stack.isEmpty()) {
                this.isida.equipStack(GEAR_SLOTS[slot], ItemStack.EMPTY);
            }
            return result;
        }

        @Override
        public ItemStack removeStack(int slot) {
            ItemStack stack = this.getStack(slot);
            this.isida.equipStack(GEAR_SLOTS[slot], ItemStack.EMPTY);
            return stack;
        }

        @Override
        public void setStack(int slot, ItemStack stack) {
            this.isida.equipStack(GEAR_SLOTS[slot], stack);
        }

        @Override
        public void markDirty() {
        }

        @Override
        public boolean canPlayerUse(PlayerEntity player) {
            return true;
        }

        @Override
        public void clear() {
            for (int i = 0; i < GEAR_SIZE; i++) {
                this.isida.equipStack(GEAR_SLOTS[i], ItemStack.EMPTY);
            }
        }
    }
}
