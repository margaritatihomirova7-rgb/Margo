package com.isida;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.enchantment.EnchantmentLevelEntry;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.WardenEntity;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.EnchantedBookItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ItemScatterer;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Система прокачки Исиды: очки за уровни дружбы и достижения, 14 навыков в трёх категориях.
 * Уровень дружбы = уровень Исиды (1-30).
 * Здесь же сохранение, пакеты и все эффекты навыков.
 */
public final class IsidaSkills {

    // ------------------------------------------------------------ навыки

    public static final int MINE_OPEN = 0;
    public static final int FISH_OPEN = 1;
    public static final int WOOD_SPEED = 2;
    public static final int MINE_SPEED = 3;
    public static final int STOCK = 4;
    public static final int PANTRY = 5;
    public static final int PROSPECTOR = 6;
    public static final int CAT_LUCK = 7;
    public static final int COMBAT_OPEN = 8;
    public static final int CLAWS = 9;
    public static final int SWIFT = 10;
    public static final int GIFTS = 11;
    public static final int HEARING = 12;
    public static final int NEARBY = 13;
    public static final int COUNT = 14;

    /** Сколько уровней у навыка. Стоимость каждого уровня 1 очко (всего 39). */
    public static final int[] MAX = {1, 1, 5, 5, 2, 4, 3, 3, 1, 5, 2, 3, 2, 2};
    /** 0 добыча, 1 защита, 2 компаньон. */
    public static final int[] CATEGORY = {0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 2, 2, 2};
    /** Какой навык должен быть куплен раньше (-1 = ничего). */
    public static final int[] REQUIRES = {-1, -1, -1, MINE_OPEN, -1, -1, MINE_OPEN, FISH_OPEN,
        -1, COMBAT_OPEN, COMBAT_OPEN, -1, -1, -1};
    public static final String[] REQUIRES_TEXT = {"", "", "", "Шахта не открыта", "", "", "Шахта не открыта",
        "Рыбалка не открыта", "", "Бой не открыт", "Бой не открыт", "", "", ""};

    public static final String[] CATEGORY_NAMES = {"Добыча", "Защита", "Компаньон"};

    public static final String[] NAMES = {
        "Открытие шахты", "Открытие рыбалки", "Ловкие лапки: дерево", "Ловкие лапки: шахта",
        "Запасливая королева", "Королевская кладовая", "Опытный добытчик", "Кошачья удача",
        "Боевой инстинкт", "Острые коготки", "Быстрые лапки",
        "Заботливые лапки", "Чуткий слух", "Всегда рядом"
    };

    public static final String[] DESCS = {
        "Исида начинает ходить с тобой в шахту и добывать руду по твоей команде.",
        "Исида начинает рыбачить по твоей команде. Удочку нужно положить в её ячейки.",
        "Исида быстрее рубит деревья.",
        "Исида быстрее добывает руду в шахте.",
        "Всё, что Исида добывает (дерево, руда, рыба), иногда достаётся ей вдвое больше.",
        "Исида открывает ячейки своего инвентаря. Всего их 15, вначале доступны 3.",
        "В шахте Исида сама чует спрятанные в камне залежи руды, достаёт их и отдаёт тебе.",
        "Увеличивает шанс, что Исида вытащит из воды редкую и особо редкую добычу.",
        "Исида перестаёт прятаться от обычных монстров и защищает тебя. Криперов и Хранителя всё равно боится.",
        "Исида сильнее бьёт врагов.",
        "Во время боя Исида бегает быстрее и ловчее уходит от опасности.",
        "Исида иногда приносит тебе подарки. Чем выше уровень, тем ценнее подарки.",
        "Исида слышит враждебных мобов рядом и предупреждает тебя, откуда они идут.",
        "Увеличивает расстояние, на котором Исида продолжает идти за тобой."
    };

    private static final int[] WOOD_DELAY = {16, 14, 12, 10, 8, 6};
    private static final int[] MINE_DELAY = {40, 34, 28, 22, 16, 10};
    private static final int[] STOCK_PERCENT = {0, 25, 50};
    private static final int[] PROSPECT_SECONDS = {0, 90, 60, 40};
    private static final int[] PROSPECT_CHANCE = {0, 40, 55, 70};
    private static final int[] PROSPECT_RADIUS = {0, 8, 10, 12};
    private static final int[] RARE_PERCENT = {3, 5, 7, 9};
    private static final double[] VERY_RARE_PERCENT = {0.5, 1.0, 1.5, 2.0};
    private static final int[] GIFT_MINUTES = {0, 12, 9, 6};
    private static final int[] HEAR_RADIUS = {0, 16, 28};
    private static final int[] FOLLOW_RANGE = {16, 24, 32};

    /** Что даёт навык на данном уровне (для окна). */
    public static String effect(int skill, int rank) {
        switch (skill) {
            case MINE_OPEN:
                return rank > 0 ? "ходит с тобой в шахту" : "в шахту не ходит";
            case FISH_OPEN:
                return rank > 0 ? "умеет рыбачить" : "рыбачить не умеет";
            case WOOD_SPEED:
                return String.format(Locale.ROOT, "%.2f сек на бревно", WOOD_DELAY[rank] / 20.0);
            case MINE_SPEED:
                return String.format(Locale.ROOT, "%.1f сек на блок руды", MINE_DELAY[rank] / 20.0);
            case STOCK:
                return rank > 0 ? "+" + STOCK_PERCENT[rank] + "% шанс удвоить добычу" : "добыча без бонуса";
            case PANTRY:
                return pantrySlots(rank) + " из 15 ячеек открыто";
            case PROSPECTOR:
                return rank > 0
                    ? "ищет залежь раз в " + PROSPECT_SECONDS[rank] + " сек., шанс " + PROSPECT_CHANCE[rank] + "%, радиус " + PROSPECT_RADIUS[rank]
                    : "залежи не ищет";
            case CAT_LUCK:
                return "редкое " + RARE_PERCENT[rank] + "%, особо редкое " + VERY_RARE_PERCENT[rank] + "%";
            case COMBAT_OPEN:
                return rank > 0 ? "защищает тебя в бою" : "в бою прячется";
            case CLAWS:
                return "+" + rank + " к урону";
            case SWIFT:
                return "+" + (15 * rank) + "% к скорости в бою";
            case GIFTS:
                return rank > 0 ? "подарок раз в ~" + GIFT_MINUTES[rank] + " мин." : "подарков нет";
            case HEARING:
                return rank > 0 ? "слышит мобов за " + HEAR_RADIUS[rank] + " блоков" : "ничего не слышит";
            default:
                return "следует за тобой до " + FOLLOW_RANGE[rank] + " блоков";
        }
    }

    // ------------------------------------------------------------ очки за уровни

    /** Награда за достижение уровня дружбы (всего 19 очков). */
    public static int levelReward(int level) {
        if (level == 30) {
            return 4;
        }
        if (level == 20) {
            return 2;
        }
        if (level >= 2 && level <= 28 && level % 2 == 0) {
            return 1;
        }
        return 0;
    }

    // ------------------------------------------------------------ достижения

    public static final int C_JOBS = 0;
    public static final int C_MINED = 1;
    public static final int C_FISH = 2;
    public static final int C_KILLS = 3;
    public static final int C_GIFTS = 4;
    public static final int C_TIME = 5;      // секунды
    public static final int C_DEPOSITS = 6;
    public static final int C_DIST = 7;      // блоки
    public static final int C_WOOD = 8;
    public static final int COUNTERS = 9;
    public static final int ACH_COUNT = 12;

    public static final String[] ACH_NAMES = {
        "Первые шаги", "Королевский шахтёр", "Рыбный день", "Острые коготки", "Щедрый подданный",
        "Настоящая команда", "Сокровища королевы", "Верная спутница", "Лесная королева",
        "Рыбацкая легенда", "Королевские сокровища", "Гроза мобов"
    };
    public static final String[] ACH_DESCS = {
        "Впервые отправиться добывать ресурсы вместе с Исидой.",
        "Совместно добыть 64 блока ресурсов в шахте.",
        "Поймать 10 рыб вместе с Исидой.",
        "Исида победила 10 мобов.",
        "Подарить Исиде 20 предметов.",
        "Провести вместе 3 часа игрового времени.",
        "Найти 5 скрытых залежей в шахте.",
        "Пройти вместе 20000 блоков.",
        "Совместно добыть 256 блоков дерева.",
        "Поймать 50 рыб вместе с Исидой.",
        "Найти 15 скрытых залежей в шахте.",
        "Исида победила 50 мобов."
    };
    public static final int[] ACH_COUNTER = {C_JOBS, C_MINED, C_FISH, C_KILLS, C_GIFTS, C_TIME,
        C_DEPOSITS, C_DIST, C_WOOD, C_FISH, C_DEPOSITS, C_KILLS};
    public static final long[] ACH_TARGET = {1, 64, 10, 10, 20, 10800, 5, 20000, 256, 50, 15, 50};
    public static final int[] ACH_REWARD = {1, 1, 1, 2, 1, 1, 2, 3, 2, 2, 2, 2};

    /** Какой навык должен быть открыт, чтобы счётчик вообще шёл. */
    private static int gate(int counter) {
        switch (counter) {
            case C_MINED:
            case C_DEPOSITS:
                return MINE_OPEN;
            case C_FISH:
                return FISH_OPEN;
            case C_KILLS:
                return COMBAT_OPEN;
            default:
                return -1;
        }
    }


        // ------------------------------------------------------------ методы для IsidaJobs

    /** Сколько деревьев срубить за одно задание. */
    public static int maxTrees(IsidaEntity isida) {
        return 5;
    }

    /** Задержка рубки: зависит от «Ловкие лапки: дерево». */
    public static int chopDelay(IsidaEntity isida) {
        return woodDelay(isida);
    }

    /** Радиус добычи. */
    public static int mineRadius(IsidaEntity isida) {
        return 1;
    }

    /** Ожидание поклёвки: 10–20 секунд. */
    public static int fishWait(IsidaEntity isida) {
        return 200 + isida.getRandom().nextInt(201);
    }

    /** Бонусный улов: «Запасливая королева» + «Кошачья удача». Может быть пустым. */
    public static ItemStack extraFish(IsidaEntity isida) {
        return stockBonus(isida, rollFish(isida));
    }

    /** Бонусная руда от «Запасливой королевы». */
    public static void bonusOre(IsidaEntity isida, BlockState state, BlockPos pos) {
        if (!(isida.getWorld() instanceof ServerWorld world) || !isOre(state)) {
            return;
        }
        List<ItemStack> drops = Block.getDroppedStacks(state, world, pos, null, isida,
            new ItemStack(Items.DIAMOND_PICKAXE));
        for (ItemStack drop : drops) {
            ItemStack rest = addToPantry(isida, stockBonus(isida, drop));
            if (!rest.isEmpty()) {
                isida.dropStack(rest);
            }
        }
    }
    
    // ------------------------------------------------------------ пакеты

    /** Игрок -> сервер: «покажи навыки». */
    public static final Identifier REQUEST = new Identifier("isida", "skills_request");
    /** Игрок -> сервер: «купи уровень навыка». */
    public static final Identifier BUY = new Identifier("isida", "skills_buy");
    /** Сервер -> игрок: состояние (и открыть окно). */
    public static final Identifier STATE = new Identifier("isida", "skills_state");

    private static final UUID ATK_ID = UUID.fromString("5e2d7b1a-3b7c-4c55-9d0e-1a2b3c4d5e11");
    private static final UUID SWIFT_ID = UUID.fromString("5e2d7b1a-3b7c-4c55-9d0e-1a2b3c4d5e12");

    // Временные (не сохраняемые) данные: таймеры и «уже предупреждала».
    private static final Map<UUID, Long> NEXT_PROSPECT = new HashMap<>();
    private static final Map<UUID, Long> LAST_WARN = new HashMap<>();
    private static final Map<UUID, Set<UUID>> WARNED = new HashMap<>();
    private static final Map<UUID, Vec3d> LAST_POS = new HashMap<>();
    private static final Map<UUID, Double> DIST_ACC = new HashMap<>();

    private static final List<TagKey<Block>> ORE_TAGS = List.of(
        BlockTags.COAL_ORES, BlockTags.IRON_ORES, BlockTags.COPPER_ORES, BlockTags.GOLD_ORES,
        BlockTags.REDSTONE_ORES, BlockTags.LAPIS_ORES, BlockTags.DIAMOND_ORES, BlockTags.EMERALD_ORES);

    private IsidaSkills() {
    }

    // ------------------------------------------------------------ хранилище

    public static class Entry {
        public final int[] ranks = new int[COUNT];
        public int levelBits = 0;
        public int achBits = 0;
        public final long[] counters = new long[COUNTERS];
        public long lastGift = 0L;

        public int earned() {
            int sum = 0;
            for (int level = 2; level <= 30; level++) {
                if ((levelBits & (1 << level)) != 0) {
                    sum += levelReward(level);
                }
            }
            for (int i = 0; i < ACH_COUNT; i++) {
                if ((achBits & (1 << i)) != 0) {
                    sum += ACH_REWARD[i];
                }
            }
            return sum;
        }

        public int spent() {
            int sum = 0;
            for (int rank : ranks) {
                sum += rank;
            }
            return sum;
        }

        public int free() {
            return Math.max(0, earned() - spent());
        }
    }

    public static class Data extends PersistentState {
        private final Map<UUID, Entry> entries = new HashMap<>();

        public Entry of(UUID owner) {
            return entries.computeIfAbsent(owner, k -> new Entry());
        }

        @Override
        public NbtCompound writeNbt(NbtCompound nbt) {
            NbtCompound players = new NbtCompound();
            for (Map.Entry<UUID, Entry> e : entries.entrySet()) {
                Entry v = e.getValue();
                NbtCompound c = new NbtCompound();
                c.putIntArray("ranks", v.ranks);
                c.putInt("levelBits", v.levelBits);
                c.putInt("achBits", v.achBits);
                c.putLongArray("counters", v.counters);
                c.putLong("lastGift", v.lastGift);
                players.put(e.getKey().toString(), c);
            }
            nbt.put("players", players);
            return nbt;
        }

        public static Data fromNbt(NbtCompound nbt) {
            Data data = new Data();
            NbtCompound players = nbt.getCompound("players");
            for (String key : players.getKeys()) {
                NbtCompound c = players.getCompound(key);
                Entry v = new Entry();
                int[] ranks = c.getIntArray("ranks");
                for (int i = 0; i < COUNT && i < ranks.length; i++) {
                    v.ranks[i] = Math.max(0, Math.min(MAX[i], ranks[i]));
                }
                v.levelBits = c.getInt("levelBits");
                v.achBits = c.getInt("achBits");
                long[] counters = c.getLongArray("counters");
                for (int i = 0; i < COUNTERS && i < counters.length; i++) {
                    v.counters[i] = Math.max(0L, counters[i]);
                }
                v.lastGift = c.getLong("lastGift");
                data.entries.put(UUID.fromString(key), v);
            }
            return data;
        }
    }

    private static Data data(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager()
            .getOrCreate(Data::fromNbt, Data::new, "isida_skills");
    }

    private static Entry entry(IsidaEntity isida) {
        UUID owner = isida.getOwnerUuid();
        if (owner == null || isida.getWorld().isClient || isida.getWorld().getServer() == null) {
            return null;
        }
        return data(isida.getWorld().getServer()).of(owner);
    }

    private static void dirty(IsidaEntity isida) {
        data(isida.getWorld().getServer()).markDirty();
    }

    public static int rank(IsidaEntity isida, int skill) {
        Entry entry = entry(isida);
        return entry == null ? 0 : entry.ranks[skill];
    }

    // ------------------------------------------------------------ регистрация и пакеты

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(REQUEST, (server, player, handler, buf, sender) -> {
            int entityId = buf.readVarInt();
            server.execute(() -> {
                IsidaEntity isida = find(player, entityId);
                if (isida != null) {
                    sendState(player, isida);
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(BUY, (server, player, handler, buf, sender) -> {
            int entityId = buf.readVarInt();
            int skill = buf.readVarInt();
            server.execute(() -> {
                IsidaEntity isida = find(player, entityId);
                if (isida != null) {
                    buy(player, isida, skill);
                }
            });
        });

        // Совместная добыча: считаем блоки, которые ломает игрок, если Исида рядом.
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (world.isClient || !(player instanceof ServerPlayerEntity)) {
                return;
            }
            boolean wood = state.isIn(BlockTags.LOGS);
            boolean mined = isOre(state)
                || (state.isIn(BlockTags.PICKAXE_MINEABLE) && !world.isSkyVisible(pos) && pos.getY() < 64);
            if (!wood && !mined) {
                return;
            }
            List<IsidaEntity> near = world.getEntitiesByClass(IsidaEntity.class,
                new Box(pos).expand(24.0), e -> e.isOwner(player));
            if (near.isEmpty()) {
                return;
            }
            if (wood) {
                addCounter(near.get(0), C_WOOD, 1);
            } else {
                addCounter(near.get(0), C_MINED, 1);
            }
        });
    }

    private static IsidaEntity find(ServerPlayerEntity player, int entityId) {
        Entity entity = player.getServerWorld().getEntityById(entityId);
        if (!(entity instanceof IsidaEntity)) {
            return null;
        }
        IsidaEntity isida = (IsidaEntity) entity;
        if (!isida.isOwner(player) || player.squaredDistanceTo(isida) > 144.0) {
            return null;
        }
        return isida;
    }

    /** Покупка уровня навыка. Все проверки делает сервер. */
    private static void buy(ServerPlayerEntity player, IsidaEntity isida, int skill) {
        Entry entry = entry(isida);
        if (entry == null || skill < 0 || skill >= COUNT) {
            return;
        }
        claimLevels(isida, entry);
        boolean ok = entry.ranks[skill] < MAX[skill]
            && entry.free() > 0
            && (REQUIRES[skill] < 0 || entry.ranks[REQUIRES[skill]] > 0);
        if (ok) {
            entry.ranks[skill]++;
            dirty(isida);
            apply(isida);
            isida.sayRaw("Навык «" + NAMES[skill] + "»: " + entry.ranks[skill] + "/" + MAX[skill]
                + ". Королева становится ещё великолепнее!");
            isida.playSound(SoundEvents.ENTITY_PLAYER_LEVELUP, 0.6F, 1.4F);
        }
        sendState(player, isida);
    }

    private static void sendState(ServerPlayerEntity player, IsidaEntity isida) {
        Entry entry = entry(isida);
        if (entry == null) {
            return;
        }
        claimLevels(isida, entry);
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(isida.getId());
        buf.writeVarInt(isida.getIsidaLevel());
        buf.writeVarInt(entry.free());
        for (int i = 0; i < COUNT; i++) {
            buf.writeVarInt(entry.ranks[i]);
        }
        buf.writeVarInt(entry.achBits);
        for (int i = 0; i < COUNTERS; i++) {
            buf.writeVarLong(entry.counters[i]);
        }
        ServerPlayNetworking.send(player, STATE, buf);
    }

    // ------------------------------------------------------------ очки и достижения

    /** Выдаёт награды за все достигнутые уровни, каждую один раз. Возвращает, сколько очков выдано. */
    private static int claimLevels(IsidaEntity isida, Entry entry) {
        int granted = 0;
        int level = Math.min(30, isida.getIsidaLevel());
        for (int l = 2; l <= level; l++) {
            int bit = 1 << l;
            if ((entry.levelBits & bit) == 0) {
                entry.levelBits |= bit;
                granted += levelReward(l);
            }
        }
        if (granted > 0) {
            dirty(isida);
        }
        return granted;
    }

    private static void checkAchievements(IsidaEntity isida, Entry entry) {
        for (int i = 0; i < ACH_COUNT; i++) {
            int bit = 1 << i;
            if ((entry.achBits & bit) == 0 && entry.counters[ACH_COUNTER[i]] >= ACH_TARGET[i]) {
                entry.achBits |= bit;
                dirty(isida);
                isida.sayRaw("Достижение «" + ACH_NAMES[i] + "»! Очков навыков: +" + ACH_REWARD[i] + ".");
                isida.playSound(SoundEvents.ENTITY_PLAYER_LEVELUP, 0.8F, 1.0F);
            }
        }
    }

    public static void addCounter(IsidaEntity isida, int counter, long amount) {
        Entry entry = entry(isida);
        if (entry == null || amount <= 0) {
            return;
        }
        int gate = gate(counter);
        if (gate >= 0 && entry.ranks[gate] <= 0) {
            return;
        }
        entry.counters[counter] += amount;
        dirty(isida);
    }

    public static void onJobStart(IsidaEntity isida) {
        addCounter(isida, C_JOBS, 1);
    }

    public static void onWood(IsidaEntity isida) {
        addCounter(isida, C_WOOD, 1);
    }

    public static void onMined(IsidaEntity isida) {
        addCounter(isida, C_MINED, 1);
    }

    public static void onFish(IsidaEntity isida) {
        addCounter(isida, C_FISH, 1);
    }

    public static void onGift(IsidaEntity isida, int amount) {
        addCounter(isida, C_GIFTS, amount);
    }

    public static void onKill(IsidaEntity isida, LivingEntity victim) {
        if (victim instanceof Monster) {
            addCounter(isida, C_KILLS, 1);
        }
    }

    /** Сколько предметов у Исиды в ячейках и снаряжении (для подсчёта подарков). */
    public static int countItems(IsidaEntity isida) {
        int sum = 0;
        SimpleInventory inventory = isida.getIsidaInventory();
        for (int i = 0; i < inventory.size(); i++) {
            sum += inventory.getStack(i).getCount();
        }
        for (net.minecraft.entity.EquipmentSlot slot : net.minecraft.entity.EquipmentSlot.values()) {
            if (slot.getType() == net.minecraft.entity.EquipmentSlot.Type.ARMOR || slot == net.minecraft.entity.EquipmentSlot.MAINHAND) {
                sum += isida.getEquippedStack(slot).getCount();
            }
        }
        return sum;
    }

    /** Окно закрыто: всё, что игрок положил Исиде за время открытого окна, считается подарком. */
    public static void onMenuClosed(IsidaEntity isida, int before) {
        int delta = countItems(isida) - before;
        if (delta > 0) {
            onGift(isida, delta);
        }
    }

    // ------------------------------------------------------------ влияние навыков

    public static boolean combatUnlocked(IsidaEntity isida) {
        return rank(isida, COMBAT_OPEN) > 0;
    }

    /** Боится ли Исида этого монстра. Без «Боевого инстинкта» боится всех; с ним только криперов и Хранителя. */
    public static boolean fears(IsidaEntity isida, LivingEntity entity) {
        if (!(entity instanceof Monster)) {
            return false;
        }
        return !combatUnlocked(isida) || entity instanceof CreeperEntity || entity instanceof WardenEntity;
    }

    public static int pantrySlots(int rank) {
        return 3 + 3 * Math.max(0, Math.min(4, rank));
    }

    public static int pantrySlots(IsidaEntity isida) {
        return pantrySlots(rank(isida, PANTRY));
    }

    /** Кладёт предмет только в открытые ячейки. Возвращает то, что не поместилось. */
    public static ItemStack addToPantry(IsidaEntity isida, ItemStack stack) {
        SimpleInventory inventory = isida.getIsidaInventory();
        int open = Math.min(pantrySlots(isida), inventory.size());
        ItemStack rest = stack.copy();
        for (int i = 0; i < open && !rest.isEmpty(); i++) {
            ItemStack slot = inventory.getStack(i);
            if (!slot.isEmpty() && ItemStack.canCombine(slot, rest)) {
                int move = Math.min(rest.getCount(), slot.getMaxCount() - slot.getCount());
                if (move > 0) {
                    slot.increment(move);
                    rest.decrement(move);
                }
            }
        }
        for (int i = 0; i < open && !rest.isEmpty(); i++) {
            if (inventory.getStack(i).isEmpty()) {
                int put = Math.min(rest.getCount(), rest.getMaxCount());
                ItemStack part = rest.copy();
                part.setCount(put);
                inventory.setStack(i, part);
                rest.decrement(put);
            }
        }
        inventory.markDirty();
        return rest;
    }

    public static boolean canWork(IsidaEntity isida, int job) {
        if (job == IsidaJobs.MINE && rank(isida, MINE_OPEN) <= 0) {
            isida.sayRaw("В шахту я пока не хожу. Сначала открой мне навык «Открытие шахты».");
            return false;
        }
        if (job == IsidaJobs.FISH && rank(isida, FISH_OPEN) <= 0) {
            isida.sayRaw("Рыбачить я ещё не умею. Сначала открой мне навык «Открытие рыбалки».");
            return false;
        }
        return true;
    }

    public static int woodDelay(IsidaEntity isida) {
        return WOOD_DELAY[rank(isida, WOOD_SPEED)];
    }

    public static int mineDelay(IsidaEntity isida) {
        return MINE_DELAY[rank(isida, MINE_SPEED)];
    }

    /** «Запасливая королева»: с некоторым шансом возвращает копию добычи (удвоение). */
    public static ItemStack stockBonus(IsidaEntity isida, ItemStack drop) {
        int r = rank(isida, STOCK);
        if (r > 0 && !drop.isEmpty() && isida.getRandom().nextInt(100) < STOCK_PERCENT[r]) {
            return drop.copy();
        }
        return ItemStack.EMPTY;
    }

    /** Улов с учётом «Кошачьей удачи». */
    public static ItemStack rollFish(IsidaEntity isida) {
        int r = rank(isida, CAT_LUCK);
        double roll = isida.getRandom().nextDouble() * 100.0;
        if (roll < VERY_RARE_PERCENT[r]) {
            // Особо редкое: зачарованная книга.
            if (isida.getRandom().nextBoolean()) {
                return EnchantedBookItem.forEnchantment(new EnchantmentLevelEntry(Enchantments.MENDING, 1));
            }
            return EnchantedBookItem.forEnchantment(new EnchantmentLevelEntry(Enchantments.LUCK_OF_THE_SEA, 3));
        }
        if (roll < VERY_RARE_PERCENT[r] + RARE_PERCENT[r]) {
            // Редкое.
            switch (isida.getRandom().nextInt(4)) {
                case 0:
                    return new ItemStack(Items.NAME_TAG);
                case 1:
                    return new ItemStack(Items.SADDLE);
                case 2:
                    return new ItemStack(Items.NAUTILUS_SHELL);
                default:
                    return new ItemStack(Items.LILY_PAD, 2);
            }
        }
        int c = isida.getRandom().nextInt(100);
        if (c < 58) {
            return new ItemStack(Items.COD);
        } else if (c < 83) {
            return new ItemStack(Items.SALMON);
        } else if (c < 89) {
            return new ItemStack(Items.TROPICAL_FISH);
        } else if (c < 94) {
            return new ItemStack(Items.PUFFERFISH);
        } else if (c < 96) {
            return new ItemStack(Items.STICK);
        } else if (c < 98) {
            return new ItemStack(Items.STRING);
        }
        return new ItemStack(Items.BONE);
    }

    private static void setModifier(EntityAttributeInstance attribute, UUID id, String name, double value,
                                    EntityAttributeModifier.Operation operation) {
        EntityAttributeModifier old = attribute.getModifier(id);
        double had = old == null ? 0.0 : old.getValue();
        if (Math.abs(had - value) < 1.0E-9) {
            return;
        }
        attribute.removeModifier(id);
        if (value != 0.0) {
            attribute.addTemporaryModifier(new EntityAttributeModifier(id, name, value, operation));
        }
    }

    /** Урон, скорость в бою и дальность следования. */
    public static void apply(IsidaEntity isida) {
        Entry entry = entry(isida);
        if (entry == null) {
            return;
        }
        EntityAttributeInstance damage = isida.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE);
        if (damage != null) {
            setModifier(damage, ATK_ID, "Isida claws", entry.ranks[CLAWS], EntityAttributeModifier.Operation.ADDITION);
        }
        EntityAttributeInstance follow = isida.getAttributeInstance(EntityAttributes.GENERIC_FOLLOW_RANGE);
        if (follow != null) {
            follow.setBaseValue(FOLLOW_RANGE[entry.ranks[NEARBY]]);
        }
        EntityAttributeInstance speed = isida.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed != null) {
            double bonus = isida.getTarget() != null ? 0.15 * entry.ranks[SWIFT] : 0.0;
            setModifier(speed, SWIFT_ID, "Isida swift", bonus, EntityAttributeModifier.Operation.MULTIPLY_TOTAL);
        }
    }

    // ------------------------------------------------------------ каждый тик

    /** Вызывается из IsidaEntity.tick(). */
    public static void tick(IsidaEntity isida) {
        if (isida.getWorld().isClient || !(isida.getWorld() instanceof ServerWorld)) {
            return;
        }
        Entry entry = entry(isida);
        if (entry == null) {
            return;
        }
        ServerWorld world = (ServerWorld) isida.getWorld();
        int t = isida.age;
        LivingEntity owner = isida.getOwner();

        // Урон, дальность следования: редко. Скорость в бою: чаще.
        if (t % 100 == 7) {
            apply(isida);
        } else if (t % 10 == 5 && entry.ranks[SWIFT] > 0) {
            apply(isida);
        }

        if (t % 20 == 3) {
            int granted = claimLevels(isida, entry);
            if (granted > 0) {
                isida.sayRaw("Мой уровень дружбы вырос! Очков навыков: +" + granted
                    + ". Открой моё меню и нажми «Навыки».");
            }
            if (owner != null && owner.getWorld() == world) {
                trackTogether(isida, entry, owner);
            }
            checkAchievements(isida, entry);
        }

        if (owner == null || owner.getWorld() != world) {
            return;
        }
        long now = world.getTime();

        if (t % 40 == 11) {
            hearing(isida, entry, owner, now);
        }
        if (t % 100 == 31) {
            gifts(isida, entry, owner, now);
        }
        if (t % 20 == 13) {
            prospect(isida, entry, owner, world, now);
        }
    }

    /** Время и расстояние, проведённые вместе. */
    private static void trackTogether(IsidaEntity isida, Entry entry, LivingEntity owner) {
        UUID id = isida.getUuid();
        Vec3d here = owner.getPos();
        Vec3d last = LAST_POS.put(id, here);
        if (isida.squaredDistanceTo(owner) > 32.0 * 32.0) {
            return;
        }
        entry.counters[C_TIME] += 1;
        if (last != null && isida.squaredDistanceTo(owner) <= 16.0 * 16.0) {
            double dx = here.x - last.x;
            double dz = here.z - last.z;
            double step = Math.sqrt(dx * dx + dz * dz);
            if (step < 30.0) {
                double acc = DIST_ACC.getOrDefault(id, 0.0) + step;
                long whole = (long) acc;
                if (whole > 0) {
                    entry.counters[C_DIST] += whole;
                    acc -= whole;
                }
                DIST_ACC.put(id, acc);
            }
        }
        dirty(isida);
    }

    // ------------------------------------------------------------ Чуткий слух

    private static void hearing(IsidaEntity isida, Entry entry, LivingEntity owner, long now) {
        int r = entry.ranks[HEARING];
        if (r <= 0) {
            return;
        }
        double radius = HEAR_RADIUS[r];
        List<HostileEntity> mobs = isida.getWorld().getEntitiesByClass(HostileEntity.class,
            isida.getBoundingBox().expand(radius), m -> m.isAlive());
        Set<UUID> warned = WARNED.computeIfAbsent(isida.getUuid(), k -> new HashSet<>());
        Set<UUID> present = new HashSet<>();
        HostileEntity nearest = null;
        double best = Double.MAX_VALUE;
        for (HostileEntity m : mobs) {
            present.add(m.getUuid());
            if (warned.contains(m.getUuid())) {
                continue;
            }
            double d = isida.squaredDistanceTo(m);
            if (d < best) {
                best = d;
                nearest = m;
            }
        }
        warned.retainAll(present);
        long last = LAST_WARN.getOrDefault(isida.getUuid(), -1000L);
        if (nearest == null || now - last < 200L) {
            return;
        }
        warned.add(nearest.getUuid());
        LAST_WARN.put(isida.getUuid(), now);

        double dx = nearest.getX() - owner.getX();
        double dz = nearest.getZ() - owner.getZ();
        double yaw = Math.toRadians(owner.getYaw());
        double front = dx * -Math.sin(yaw) + dz * Math.cos(yaw);
        double right = dx * -Math.cos(yaw) + dz * -Math.sin(yaw);
        String where;
        if (Math.abs(front) >= Math.abs(right)) {
            where = front > 0 ? "впереди" : "позади тебя";
        } else {
            where = right > 0 ? "справа" : "слева";
        }
        String name = nearest.getType().getName().getString();
        int blocks = (int) Math.round(Math.sqrt(isida.squaredDistanceTo(nearest)));
        if (nearest instanceof CreeperEntity) {
            isida.sayRaw("Шипение! " + name + " " + where + ", в " + blocks + " блоках. Не подпускай его ко мне!");
        } else {
            isida.sayRaw("Тсс! Слышу: " + name + " " + where + ", примерно в " + blocks
                + " блоках. Не то чтобы я за тебя волнуюсь!");
        }
    }

    // ------------------------------------------------------------ Заботливые лапки

    private static void gifts(IsidaEntity isida, Entry entry, LivingEntity owner, long now) {
        int r = entry.ranks[GIFTS];
        if (r <= 0 || isida.isSitting() || isida.squaredDistanceTo(owner) > 12.0 * 12.0) {
            return;
        }
        if (entry.lastGift <= 0L || entry.lastGift > now) {
            entry.lastGift = now;
            dirty(isida);
            return;
        }
        if (now - entry.lastGift < GIFT_MINUTES[r] * 1200L) {
            return;
        }
        entry.lastGift = now;
        dirty(isida);

        int roll = isida.getRandom().nextInt(100);
        int tier;
        if (r == 1) {
            tier = 1;
        } else if (r == 2) {
            tier = roll < 70 ? 2 : 1;
        } else {
            tier = roll < 25 ? 3 : (roll < 70 ? 2 : 1);
        }
        ItemStack gift = pickGift(isida, tier);
        isida.dropStack(gift);
        switch (tier) {
            case 1:
                isida.sayRaw("Вот, нашла для тебя. Это пустяк, не обольщайся.");
                break;
            case 2:
                isida.sayRaw("Держи. Королева щедра, пользуйся.");
                break;
            default:
                isida.sayRaw("Это редкая вещь! Я отдаю её тебе. Береги!");
                break;
        }
    }

    private static ItemStack pickGift(IsidaEntity isida, int tier) {
        ItemStack[] common = {
            new ItemStack(Items.STICK, 4), new ItemStack(Items.APPLE), new ItemStack(Items.BREAD),
            new ItemStack(Items.COD), new ItemStack(Items.WHEAT_SEEDS, 4), new ItemStack(Items.COAL, 3),
            new ItemStack(Items.DANDELION), new ItemStack(Items.BONE_MEAL, 2)
        };
        ItemStack[] useful = {
            new ItemStack(Items.COOKED_COD, 2), new ItemStack(Items.IRON_NUGGET, 5), new ItemStack(Items.ARROW, 8),
            new ItemStack(Items.TORCH, 8), new ItemStack(Items.RAW_COPPER, 3), new ItemStack(Items.LAPIS_LAZULI, 4),
            new ItemStack(Items.REDSTONE, 4), new ItemStack(Items.COOKED_SALMON)
        };
        ItemStack[] valuable = {
            new ItemStack(Items.DIAMOND), new ItemStack(Items.EMERALD, 2), new ItemStack(Items.GOLDEN_APPLE),
            new ItemStack(Items.IRON_INGOT, 3), new ItemStack(Items.GOLD_INGOT, 2), new ItemStack(Items.ENDER_PEARL),
            new ItemStack(Items.NAME_TAG)
        };
        ItemStack[] table = tier == 3 ? valuable : (tier == 2 ? useful : common);
        return table[isida.getRandom().nextInt(table.length)].copy();
    }

    // ------------------------------------------------------------ Опытный добытчик

    public static boolean isOre(BlockState state) {
        for (TagKey<Block> tag : ORE_TAGS) {
            if (state.isIn(tag)) {
                return true;
            }
        }
        return false;
    }

    private static boolean underground(IsidaEntity isida) {
        World world = isida.getWorld();
        return world.getRegistryKey() == World.OVERWORLD
            && !world.isSkyVisible(isida.getBlockPos()) && isida.getY() < 62;
    }

    /**
     * В шахте Исида ищет руду, полностью спрятанную в камне. Найденную залежь она достаёт
     * и отдаёт игроку. Блок убирается из мира, поэтому одну залежь нельзя найти дважды.
     */
    private static void prospect(IsidaEntity isida, Entry entry, LivingEntity owner, ServerWorld world, long now) {
        int r = entry.ranks[PROSPECTOR];
        if (r <= 0 || entry.ranks[MINE_OPEN] <= 0 || isida.isSitting()
            || !underground(isida) || isida.squaredDistanceTo(owner) > 16.0 * 16.0) {
            return;
        }
        long next = NEXT_PROSPECT.getOrDefault(isida.getUuid(), 0L);
        if (now < next) {
            return;
        }
        NEXT_PROSPECT.put(isida.getUuid(), now + PROSPECT_SECONDS[r] * 20L);
        if (isida.getRandom().nextInt(100) >= PROSPECT_CHANCE[r]) {
            return;
        }

        int radius = PROSPECT_RADIUS[r];
        BlockPos origin = isida.getBlockPos();
        BlockPos chosen = null;
        int seen = 0;
        for (BlockPos p : BlockPos.iterate(origin.add(-radius, -6, -radius), origin.add(radius, 6, radius))) {
            if (!isOre(world.getBlockState(p))) {
                continue;
            }
            boolean hidden = true;
            for (Direction direction : Direction.values()) {
                BlockState neighbor = world.getBlockState(p.offset(direction));
                if (neighbor.isAir() || !neighbor.getFluidState().isEmpty()) {
                    hidden = false;
                    break;
                }
            }
            if (!hidden) {
                continue;
            }
            seen++;
            if (isida.getRandom().nextInt(seen) == 0) {
                chosen = p.toImmutable();
            }
        }
        if (chosen == null) {
            return;
        }

        BlockState state = world.getBlockState(chosen);
        String name = state.getBlock().getName().getString();
        List<ItemStack> drops = Block.getDroppedStacks(state, world, chosen, null, isida, new ItemStack(Items.DIAMOND_PICKAXE));
        world.breakBlock(chosen, false, isida);
        world.spawnParticles(ParticleTypes.HAPPY_VILLAGER,
            chosen.getX() + 0.5, chosen.getY() + 0.5, chosen.getZ() + 0.5, 12, 0.4, 0.4, 0.4, 0.05);
        for (ItemStack drop : drops) {
            ItemScatterer.spawn(world, owner.getX(), owner.getY() + 0.5, owner.getZ(), drop);
        }
        entry.counters[C_DEPOSITS] += 1;
        dirty(isida);
        isida.sayRaw("Чую залежь! " + name + " на " + chosen.getX() + " " + chosen.getY() + " " + chosen.getZ()
            + ". Я её уже достала, добыча у твоих ног. Можешь не благодарить.");
    }
}
