package com.isida;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.LeavesBlock;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.AxeItem;
import net.minecraft.item.FishingRodItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.PickaxeItem;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Задания Исиды: рыбалка, рубка деревьев, добыча руды.
 * Здесь же цель ИИ (JobGoal), которая эти задания выполняет.
 */
public final class IsidaJobs {

    public static final int FISH = 2;
    public static final int CHOP = 3;
    public static final int MINE = 4;

    /** Какое задание сейчас выполняет какая Исида (по её UUID). */
    private static final Map<UUID, Integer> ACTIVE = new HashMap<>();

    private static final List<TagKey<Block>> ORE_TAGS = List.of(
        BlockTags.COAL_ORES, BlockTags.IRON_ORES, BlockTags.COPPER_ORES, BlockTags.GOLD_ORES,
        BlockTags.REDSTONE_ORES, BlockTags.LAPIS_ORES, BlockTags.DIAMOND_ORES, BlockTags.EMERALD_ORES);

    private IsidaJobs() {
    }

    public static int current(IsidaEntity isida) {
        Integer job = ACTIVE.get(isida.getUuid());
        return job == null ? 0 : job;
    }

    public static void stop(IsidaEntity isida) {
        ACTIVE.remove(isida.getUuid());
    }

    private static boolean isTool(int job, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        switch (job) {
            case FISH:
                return stack.getItem() instanceof FishingRodItem;
            case CHOP:
                return stack.getItem() instanceof AxeItem;
            case MINE:
                return stack.getItem() instanceof PickaxeItem;
            default:
                return false;
        }
    }

    /** Берёт нужный инструмент в руку: если в руке другое, меняет с тем, что лежит в её ячейках. */
    private static boolean ensureTool(IsidaEntity isida, int job) {
        if (isTool(job, isida.getMainHandStack())) {
            return true;
        }
        SimpleInventory inventory = isida.getIsidaInventory();
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (isTool(job, stack)) {
                ItemStack tool = stack.copy();
                inventory.setStack(i, isida.getMainHandStack().copy());
                isida.equipStack(EquipmentSlot.MAINHAND, tool);
                return true;
            }
        }
        return false;
    }

    /** Это добыча, а не инструмент? */
    public static boolean isLoot(ItemStack stack) {
        return !stack.isEmpty() && !isTool(FISH, stack) && !isTool(CHOP, stack) && !isTool(MINE, stack);
    }

    /** Запускает задание без реплик (помощь по собственной инициативе). */
    public static boolean startQuietly(IsidaEntity isida, int job) {
        if (current(isida) != 0 || !ensureTool(isida, job)) {
            return false;
        }
        isida.setSitting(false);
        isida.getNavigation().stop();
        ACTIVE.put(isida.getUuid(), job);
        return true;
    }
    
    /** Нажатие кнопки задания: запустить или (если уже идёт) остановить. */
    public static void toggle(ServerPlayerEntity player, IsidaEntity isida, int job) {
        if (isida.hasLeft()) {
            return;
        }
        if (current(isida) == job) {
            stop(isida);
            isida.getNavigation().stop();
            isida.sayRaw("Ну всё, всё, перестаю. Королева устала.");
            return;
        }
        if (!ensureTool(isida, job)) {
            switch (job) {
                case FISH:
                    isida.sayRaw("Без удочки я рыбачить не буду! Положи её в мои ячейки или кликни ею по мне.");
                    break;
                case CHOP:
                    isida.sayRaw("Мне нужен топор! Положи его в мои ячейки или кликни им по мне.");
                    break;
                default:
                    isida.sayRaw("Мне нужна кирка. Положи её в мои ячейки или кликни ею по мне.");
                    break;
            }
            return;
        }
        isida.setSitting(false);
        isida.getNavigation().stop();
        ACTIVE.put(isida.getUuid(), job);
        isida.onSentToWork();
        switch (job) {
            case FISH:
                isida.sayRaw("Рыбалка! Вот это достойное занятие для королевы.");
                break;
            case CHOP:
                isida.sayRaw("Рубить деревья? Фи, это работа для слуг... Ладно, королева сделает исключение.");
                break;
            default:
                isida.sayRaw("Копать? В грязь?! ...Ладно. Но руду я заберу себе. Ненадолго.");
                break;
        }
    }

    /** Цель ИИ: выполняет текущее задание. Уступает страху (приоритет ниже). */
    public static class JobGoal extends Goal {
        private final IsidaEntity isida;
        private final Set<BlockPos> bad = new HashSet<>();
        private List<BlockPos> tree = new ArrayList<>();

        private int job = 0;
        private int phase = 0;      // 0 поиск, 1 дорога, 2 работа
        private int timer = 0;
        private int phaseTicks = 0;
        private int moveTicks = 0;
        private BlockPos target;
        private BlockPos standPos;
        private int logsDone = 0;
        private int treesDone = 0;
        private int oresDone = 0;
        private int fishDone = 0;
        private boolean full = false;
        private int lastLoot = 0;

        public JobGoal(IsidaEntity isida) {
            this.isida = isida;
            this.setControls(EnumSet.of(Goal.Control.MOVE, Goal.Control.LOOK));
        }

        @Override
        public boolean canStart() {
            return current(this.isida) != 0 && !this.isida.isSitting();
        }

        @Override
        public boolean shouldContinue() {
            return current(this.isida) != 0 && !this.isida.isSitting();
        }

        @Override
        public void start() {
            this.lastLoot = this.countLoot();
            int wanted = current(this.isida);
            if (wanted != this.job) {
                this.resetFor(wanted);
            } else {
                this.phase = 0;
                this.tree.clear();
            }
        }

        @Override
        public void stop() {
            this.isida.getNavigation().stop();
        }

        private void resetFor(int newJob) {
            this.job = newJob;
            this.phase = 0;
            this.timer = 0;
            this.phaseTicks = 0;
            this.moveTicks = 0;
            this.target = null;
            this.standPos = null;
            this.tree.clear();
            this.bad.clear();
            this.logsDone = 0;
            this.treesDone = 0;
            this.oresDone = 0;
            this.fishDone = 0;
            this.full = false;
        }

        
                    /** Сколько предметов добычи (без инструментов) лежит в ячейках Исиды. */
        private int countLoot() {
            SimpleInventory inventory = this.isida.getIsidaInventory();
            int total = 0;
            for (int i = 0; i < inventory.size(); i++) {
                ItemStack stack = inventory.getStack(i);
                if (stack.isEmpty() || isTool(FISH, stack) || isTool(CHOP, stack) || isTool(MINE, stack)) {
                    continue;
                }
                total += stack.getCount();
            }
            return total;
        }
        private void finish(String message) {
            IsidaJobs.stop(this.isida);
            this.isida.getNavigation().stop();
            if (message != null) {
                this.isida.sayRaw(message);
            }
        }

        @Override
        public void tick() {
            int wanted = current(this.isida);
            if (wanted == 0) {
                return;
            }
            if (wanted != this.job) {
                this.resetFor(wanted);
            }

                        // Игрок забрал добычу, пока она ещё работает.
            if (this.isida.age % 10 == 0) {
                int loot = this.countLoot();
                if (loot < this.lastLoot) {
                    this.lastLoot = loot;
                    IsidaJobs.stop(this.isida);
                    this.isida.getNavigation().stop();
                    this.isida.onLootTakenEarly();
                    return;
                }
                this.lastLoot = loot;
            }

            LivingEntity owner = this.isida.getOwner();
            if (owner == null || owner.getWorld() != this.isida.getWorld()
                || this.isida.squaredDistanceTo(owner) > 1600.0) {
                this.finish("Ты ушла слишком далеко, бросаю работу.");
                return;
            }
            if (!ensureTool(this.isida, this.job)) {
                this.finish("Мой инструмент сломался или пропал. Принеси новый!");
                return;
            }
            if (this.full) {
                this.finish("Мои карманы полны! Забери добычу, подданная.");
                return;
            }

            switch (this.job) {
                case CHOP:
                    this.tickChop();
                    break;
                case MINE:
                    this.tickMine();
                    break;
                case FISH:
                    this.tickFish();
                    break;
                default:
                    this.finish(null);
                    break;
            }
        }

        // ------------------------------------------------------------ общее

        /** Идёт к точке. Возвращает true, когда дошла (в пределах reachSq). */
        private boolean moveNear(BlockPos pos, double reachSq) {
            Vec3d center = Vec3d.ofCenter(pos);
            if (this.isida.squaredDistanceTo(center) <= reachSq) {
                this.isida.getNavigation().stop();
                return true;
            }
            this.moveTicks++;
            if (this.moveTicks % 10 == 1 || this.isida.getNavigation().isIdle()) {
                this.isida.getNavigation().startMovingTo(center.x, center.y, center.z, 1.0);
            }
            return false;
        }

        private boolean give(ItemStack stack) {
            ItemStack left = this.isida.getIsidaInventory().addStack(stack);
            this.lastLoot = this.countLoot();
            if (!left.isEmpty()) {
                this.isida.dropStack(left);
                return false;
            }
            return true;
        }

        /** Ломает блок, забирает добычу себе в ячейки и тратит прочность инструмента. */
        private void breakAndCollect(BlockPos pos, BlockState state) {
            ServerWorld world = (ServerWorld) this.isida.getWorld();
            ItemStack tool = this.isida.getMainHandStack();
            List<ItemStack> drops = Block.getDroppedStacks(state, world, pos, world.getBlockEntity(pos), this.isida, tool);
            world.breakBlock(pos, false, this.isida);
            for (ItemStack drop : drops) {
                if (!this.give(drop)) {
                    this.full = true;
                }
            }
            if (tool.damage(1, this.isida.getRandom(), null)) {
                this.isida.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                this.isida.playSound(SoundEvents.ENTITY_ITEM_BREAK, 1.0F, 1.0F);
            }
        }

        // ------------------------------------------------------------ рубка деревьев

        private void tickChop() {
            World world = this.isida.getWorld();
            if (this.phase == 0) {
                List<BlockPos> found = this.findTree();
                if (found == null) {
                    this.finish(this.logsDone > 0
                        ? "Деревьев поблизости больше нет. Нарубила брёвен: " + this.logsDone + ". Можешь не благодарить."
                        : "Не вижу тут деревьев. Королева не будет искать их по всему миру.");
                    return;
                }
                this.tree = found;
                this.phase = 1;
                this.phaseTicks = 0;
            }

            if (this.phase == 1) {
                BlockPos base = this.tree.get(0);
                if (this.moveNear(base, 9.0)) {
                    this.phase = 2;
                    this.timer = 0;
                } else if (++this.phaseTicks > 400) {
                    this.bad.add(base);
                    this.tree.clear();
                    this.phase = 0;
                }
                return;
            }

            // Рубка: по одному бревну, снизу вверх.
            if (this.tree.isEmpty()) {
                this.treesDone++;
                this.isida.addXp(1);
                if (this.treesDone >= IsidaSkills.maxTrees(this.isida)) {
                    this.finish("Хватит с меня деревьев. Нарубила брёвен: " + this.logsDone + ".");
                    return;
                }
                this.phase = 0;
                return;
            }
            if (--this.timer > 0) {
                return;
            }
            this.timer = IsidaSkills.chopDelay(this.isida);
            BlockPos pos = this.tree.remove(0);
            BlockState state = world.getBlockState(pos);
            if (!state.isIn(BlockTags.LOGS)) {
                return;
            }
            this.isida.getLookControl().lookAt(Vec3d.ofCenter(pos));
            this.isida.swingHand(Hand.MAIN_HAND);
            this.breakAndCollect(pos, state);
            this.logsDone++;
        }

        /** Ищет ближайшее настоящее дерево: бревно на земле с листвой вокруг (не дом из брёвен). */
        private List<BlockPos> findTree() {
            World world = this.isida.getWorld();
            BlockPos origin = this.isida.getBlockPos();
            List<BlockPos> bases = new ArrayList<>();
            for (BlockPos p : BlockPos.iterate(origin.add(-24, -6, -24), origin.add(24, 10, 24))) {
                if (this.bad.contains(p)) {
                    continue;
                }
                if (world.getBlockState(p).isIn(BlockTags.LOGS)
                    && world.getBlockState(p.down()).isIn(BlockTags.DIRT)) {
                    bases.add(p.toImmutable());
                }
            }
            bases.sort(Comparator.comparingDouble(p -> p.getSquaredDistance(origin)));
            for (BlockPos base : bases) {
                List<BlockPos> blocks = this.collectTree(base);
                if (blocks != null) {
                    return blocks;
                }
                this.bad.add(base);
            }
            return null;
        }

        private List<BlockPos> collectTree(BlockPos start) {
            World world = this.isida.getWorld();
            Set<BlockPos> seen = new HashSet<>();
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            queue.add(start);
            seen.add(start);
            int leaves = 0;
            while (!queue.isEmpty() && seen.size() <= 120) {
                BlockPos current = queue.poll();
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (dx == 0 && dy == 0 && dz == 0) {
                                continue;
                            }
                            BlockPos next = current.add(dx, dy, dz);
                            if (!seen.contains(next) && world.getBlockState(next).isIn(BlockTags.LOGS)) {
                                seen.add(next);
                                queue.add(next);
                            }
                        }
                    }
                }
                for (Direction direction : Direction.values()) {
                    BlockState neighbor = world.getBlockState(current.offset(direction));
                    if (neighbor.isIn(BlockTags.LEAVES) && neighbor.contains(LeavesBlock.PERSISTENT)
                        && !neighbor.get(LeavesBlock.PERSISTENT)) {
                        leaves++;
                    }
                }
            }
            if (seen.size() > 120 || leaves < 3) {
                return null;
            }
            List<BlockPos> result = new ArrayList<>(seen);
            result.sort(Comparator.comparingInt(BlockPos::getY));
            return result;
        }

        // ------------------------------------------------------------ добыча руды

        private boolean isOre(BlockState state) {
            for (TagKey<Block> tag : ORE_TAGS) {
                if (state.isIn(tag)) {
                    return true;
                }
            }
            return false;
        }

        private void tickMine() {
            World world = this.isida.getWorld();
            if (this.phase == 0) {
                BlockPos ore = this.findOre();
                if (ore == null) {
                    this.finish(this.oresDone > 0
                        ? "Больше руды не вижу. Добыла штук: " + this.oresDone + "."
                        : "Не вижу тут открытой руды. Веди меня в пещеру, а я посмотрю.");
                    return;
                }
                this.target = ore;
                this.phase = 1;
                this.phaseTicks = 0;
            }

            if (this.phase == 1) {
                if (!this.isOre(world.getBlockState(this.target))) {
                    this.phase = 0;
                    return;
                }
                if (this.moveNear(this.target, 9.0)) {
                    this.phase = 2;
                   this.timer = IsidaSkills.mineDelay(this.isida);
                } else if (++this.phaseTicks > 400) {
                    this.bad.add(this.target);
                    this.phase = 0;
                }
                return;
            }

            // Копаем: пара взмахов и блок готов.
            this.isida.getLookControl().lookAt(Vec3d.ofCenter(this.target));
            if (--this.timer > 0) {
                if (this.timer % 8 == 0) {
                    this.isida.swingHand(Hand.MAIN_HAND);
                }
                return;
            }
            BlockState state = world.getBlockState(this.target);
            if (this.isOre(state)) {
               IsidaSkills.bonusOre(this.isida, state, this.target);
                this.oresDone++;
                this.isida.addXp(1);
            }
            this.phase = 0;
        }

        /** Ближайшая руда, у которой есть открытая сторона, без лавы и воды рядом, подходящая для кирки. */
        private BlockPos findOre() {
            World world = this.isida.getWorld();
            BlockPos origin = this.isida.getBlockPos();
            ItemStack tool = this.isida.getMainHandStack();
            BlockPos best = null;
            double bestDistance = Double.MAX_VALUE;
                   int mr = IsidaSkills.mineRadius(this.isida);
        for (BlockPos p : BlockPos.iterate(origin.add(-mr, -8, -mr), origin.add(mr, 8, mr))) {
                BlockState state = world.getBlockState(p);
                if (!this.isOre(state) || this.bad.contains(p)) {
                    continue;
                }
                if (state.isToolRequired() && !tool.isSuitableFor(state)) {
                    continue;
                }
                boolean exposed = false;
                boolean liquid = false;
                for (Direction direction : Direction.values()) {
                    BlockPos neighbor = p.offset(direction);
                    BlockState neighborState = world.getBlockState(neighbor);
                    if (neighborState.isAir()) {
                        exposed = true;
                    }
                    if (!neighborState.getFluidState().isEmpty()) {
                        liquid = true;
                    }
                }
                if (!exposed || liquid) {
                    continue;
                }
                double distance = p.getSquaredDistance(origin);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = p.toImmutable();
                }
            }
            return best;
        }

        // ------------------------------------------------------------ рыбалка

        private void tickFish() {
            World world = this.isida.getWorld();
            if (this.phase == 0) {
                if (!this.findShore()) {
                    this.finish(this.fishDone > 0
                        ? "Хватит. Поймала рыбы: " + this.fishDone + "."
                        : "Не вижу воды поблизости. Королева не пойдёт на край света ради рыбы.");
                    return;
                }
                this.phase = 1;
                this.phaseTicks = 0;
            }

            if (this.phase == 1) {
                if (this.moveNear(this.standPos, 2.25)) {
                    this.phase = 2;
                   this.timer = IsidaSkills.fishWait(this.isida);
                } else if (++this.phaseTicks > 400) {
                    this.bad.add(this.standPos);
                    this.phase = 0;
                }
                return;
            }

            // Ждёт поклёвку.
            this.isida.getLookControl().lookAt(Vec3d.ofCenter(this.target));
            if (this.timer % 40 == 0) {
                this.isida.swingHand(Hand.MAIN_HAND);
            }
            if (--this.timer > 0) {
                return;
            }

            ItemStack fish = this.rollCatch();
            if (!this.give(fish)) {
                this.full = true;
            }
            this.fishDone++;
                        ItemStack extra = IsidaSkills.extraFish(this.isida);
            if (!extra.isEmpty()) {
                this.give(extra);
            }
            if (this.fishDone % 2 == 0) {
                this.isida.addXp(1);
            }
            ServerWorld serverWorld = (ServerWorld) world;
            serverWorld.spawnParticles(ParticleTypes.SPLASH,
                this.target.getX() + 0.5, this.target.getY() + 1.0, this.target.getZ() + 0.5, 8, 0.3, 0.1, 0.3, 0.05);
            this.isida.playSound(SoundEvents.ENTITY_FISHING_BOBBER_SPLASH, 0.8F, 1.0F);
            this.isida.swingHand(Hand.MAIN_HAND);
            if (this.fishDone == 1) {
                this.isida.sayRaw("Клюёт! Я же говорила, что королевам везёт.");
            }

            ItemStack tool = this.isida.getMainHandStack();
            if (tool.damage(1, this.isida.getRandom(), null)) {
                this.isida.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                this.isida.playSound(SoundEvents.ENTITY_ITEM_BREAK, 1.0F, 1.0F);
            }

            if (this.fishDone >= 15) {
                this.finish("Всё, наловила. Рыбы: " + this.fishDone + ". Корми королеву!");
                return;
            }
            this.timer = IsidaSkills.fishWait(this.isida);
        }

        private ItemStack rollCatch() {
            int r = this.isida.getRandom().nextInt(100);
            if (r < 55) {
                return new ItemStack(Items.COD);
            } else if (r < 80) {
                return new ItemStack(Items.SALMON);
            } else if (r < 86) {
                return new ItemStack(Items.TROPICAL_FISH);
            } else if (r < 91) {
                return new ItemStack(Items.PUFFERFISH);
            } else if (r < 94) {
                return new ItemStack(Items.STICK);
            } else if (r < 97) {
                return new ItemStack(Items.STRING);
            } else if (r < 99) {
                return new ItemStack(Items.BONE);
            }
            return new ItemStack(Items.NAME_TAG);
        }

        /** Ищет берег: твёрдую землю рядом с глубокой водой. Запоминает, где встать и куда смотреть. */
        private boolean findShore() {
            World world = this.isida.getWorld();
            BlockPos origin = this.isida.getBlockPos();
            BlockPos bestStand = null;
            BlockPos bestWater = null;
            double bestDistance = Double.MAX_VALUE;
            for (BlockPos p : BlockPos.iterate(origin.add(-16, -5, -16), origin.add(16, 5, 16))) {
                if (!world.getFluidState(p).isIn(FluidTags.WATER) || !world.getFluidState(p).isStill()) {
                    continue;
                }
                if (!world.getFluidState(p.down()).isIn(FluidTags.WATER)) {
                    continue;
                }
                for (Direction direction : Direction.Type.HORIZONTAL) {
                    BlockPos stand = p.offset(direction);
                    BlockPos ground = stand.down();
                    if (this.bad.contains(stand)) {
                        continue;
                    }
                    if (world.getBlockState(stand).getCollisionShape(world, stand).isEmpty()
                        && world.getFluidState(stand).isEmpty()
                        && world.getBlockState(stand.up()).getCollisionShape(world, stand.up()).isEmpty()
                        && world.getBlockState(ground).isSolidBlock(world, ground)) {
                        double distance = stand.getSquaredDistance(origin);
                        if (distance < bestDistance) {
                            bestDistance = distance;
                            bestStand = stand.toImmutable();
                            bestWater = p.toImmutable();
                        }
                    }
                }
            }
            if (bestStand == null) {
                return false;
            }
            this.standPos = bestStand;
            this.target = bestWater;
            return true;
        }
    }
}
