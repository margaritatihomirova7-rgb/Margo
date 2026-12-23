package com.isida;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.AttackWithOwnerGoal;
import net.minecraft.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SitGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.TrackOwnerAttackerGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.FoodComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

import java.util.UUID;

/**
 * Исида: спутница игрока с внешностью игрока (кошачьи ушки, хвост, корона).
 * Голодает, получает урон, растёт в уровнях, разговаривает в чате.
 */
public class IsidaEntity extends TameableEntity {
    public int getIsidaLevel() { return this.level; }
    public int getIsidaXp() { return this.xp; }
    public int getIsidaHunger() { return this.hunger; }
    
    public static final int MAX_HUNGER = 100;
    public static final int MAX_LEVEL = 20;

    private int level = 1;
    private int xp = 0;
    private int hunger = 80;
    private long lastTalkTime = -1000L;

    public IsidaEntity(EntityType<? extends IsidaEntity> type, World world) {
        super(type, world);
        this.setPersistent();
        this.setCustomNameVisible(true);
        this.applyLevel();
    }

    public static DefaultAttributeContainer.Builder createIsidaAttributes() {
        return MobEntity.createMobAttributes()
            .add(EntityAttributes.GENERIC_MAX_HEALTH, 20.0)
            .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.30)
            .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 3.0)
            .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0);
    }

    // ---------------------------------------------------------------- AI

    @Override
    protected void initGoals() {
        this.goalSelector.add(1, new SwimGoal(this));
        this.goalSelector.add(2, new SitGoal(this));
        this.goalSelector.add(3, new MeleeAttackGoal(this, 1.2, true));
        this.goalSelector.add(4, new FollowOwnerGoal(this, 1.1, 8.0F, 2.5F, false));
        this.goalSelector.add(5, new WanderAroundFarGoal(this, 0.8));
        this.goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 8.0F));
        this.goalSelector.add(7, new LookAroundGoal(this));

        this.targetSelector.add(1, new TrackOwnerAttackerGoal(this));
        this.targetSelector.add(2, new AttackWithOwnerGoal(this));
        this.targetSelector.add(3, new RevengeGoal(this));
        this.targetSelector.add(4, new ActiveTargetGoal<>(this, HostileEntity.class, 10, true, false,
            target -> !(target instanceof CreeperEntity)));
    }

    @Override
    public boolean canAttackWithOwner(LivingEntity target, LivingEntity owner) {
        if (target instanceof CreeperEntity || target instanceof IsidaEntity) {
            return false;
        }
        if (target instanceof TameableEntity pet) {
            return !pet.isTamed() || pet.getOwner() != owner;
        }
        return true;
    }

    @Override
    public PassiveEntity createChild(ServerWorld world, PassiveEntity entity) {
        return null;
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return false;
    }

    // ---------------------------------------------------------------- Звуки (немного мяу)

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.ENTITY_CAT_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_CAT_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_CAT_DEATH;
    }

    // ---------------------------------------------------------------- Жизнь

    @Override
    public void tick() {
        super.tick();
        if (this.getWorld().isClient) {
            return;
        }

        int t = this.age;
        if (t % 200 == 0 && this.discardIfDuplicate()) {
            return;
        }
        if (t <= 0) {
            return;
        }

        // Голод: -1 примерно каждые 20 секунд.
        if (t % 400 == 0 && this.hunger > 0) {
            this.hunger--;
            if (this.hunger == 30 || this.hunger == 10) {
                this.say(IsidaTalk.Topic.HUNGRY, true);
            } else if (this.hunger == 0) {
                this.say(IsidaTalk.Topic.STARVING, true);
            }
        }

        // Совсем голодная — теряет здоровье.
        if (this.hunger == 0 && t % 200 == 0) {
            this.damage(this.getDamageSources().starve(), 1.0F);
        }

        // Сытая — потихоньку лечится.
        if (this.hunger >= 60 && t % 200 == 0 && this.getHealth() < this.getMaxHealth()) {
            this.heal(1.0F);
        }

        // Опыт за время рядом с хозяйкой.
        if (t % 600 == 0 && this.hunger >= 20) {
            LivingEntity owner = this.getOwner();
            if (owner != null && this.squaredDistanceTo(owner) < 256.0) {
                this.addXp(1);
            }
        }

        // Иногда что-нибудь скажет.
        if (t % 6000 == 3000) {
            this.say(IsidaTalk.Topic.IDLE, false);
        }
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        boolean result = super.damage(source, amount);
        if (result && !this.getWorld().isClient && this.isAlive() && !source.isOf(DamageTypes.STARVE)) {
            if (this.getHealth() < this.getMaxHealth() * 0.3F) {
                this.say(IsidaTalk.Topic.LOW_HP, false);
            } else {
                this.say(IsidaTalk.Topic.HURT, false);
            }
        }
        return result;
    }

    @Override
    public void onDeath(DamageSource damageSource) {
        super.onDeath(damageSource);
        if (this.getWorld().isClient || this.getServer() == null) {
            return;
        }
        UUID ownerId = this.getOwnerUuid();
        if (ownerId == null) {
            return;
        }
        IsidaSaveData data = IsidaSaveData.of(this.getServer());
        IsidaSaveData.Record record = data.get(ownerId);
        if (record != null) {
            record.dead = true;
            record.level = this.level;
            record.xp = this.xp;
            data.markDirty();
        }
        this.say(IsidaTalk.Topic.DEATH, true);
    }

    // ---------------------------------------------------------------- Взаимодействие

    @Override
    public ActionResult interactMob(PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        boolean client = this.getWorld().isClient;

        if (!this.isOwner(player)) {
            return ActionResult.PASS;
        }

        // Кормление.
        if (stack.isFood()) {
            if (this.hunger >= MAX_HUNGER - 4) {
                if (!client) {
                    this.say(IsidaTalk.Topic.FULL, true);
                }
                return ActionResult.success(client);
            }
            if (!client) {
                FoodComponent food = stack.getItem().getFoodComponent();
                int gain = food.getHunger() * 4;
                int gainXp = 2;
                if (stack.isIn(ItemTags.FISHES)) {
                    gain += 10;
                    gainXp += 3;
                }
                this.hunger = Math.min(MAX_HUNGER, this.hunger + gain);
                this.heal(food.getHunger() / 2.0F);
                if (!player.getAbilities().creativeMode) {
                    stack.decrement(1);
                }
                this.playSound(SoundEvents.ENTITY_GENERIC_EAT, 1.0F, 1.0F);
                ((ServerWorld) this.getWorld()).spawnParticles(ParticleTypes.HEART,
                    this.getX(), this.getBodyY(0.8), this.getZ(), 4, 0.3, 0.3, 0.3, 0.02);
                this.say(IsidaTalk.Topic.FED, true);
                this.addXp(gainXp);
            }
            return ActionResult.success(client);
        }

        // Пустая рука: сесть/встать, а с Shift — статус.
        if (stack.isEmpty() && hand == Hand.MAIN_HAND) {
            if (!client) {
                if (player.isSneaking()) {
                    this.sendStatus(player);
                } else {
                    this.setSitting(!this.isSitting());
                    this.jumping = false;
                    this.navigation.stop();
                    this.setTarget(null);
                    this.say(this.isSitting() ? IsidaTalk.Topic.SIT : IsidaTalk.Topic.STAND, true);
                }
            }
            return ActionResult.success(client);
        }

        return ActionResult.PASS;
    }

    private void sendStatus(PlayerEntity player) {
        if (player instanceof ServerPlayerEntity serverPlayer) {
            String text = String.format("Исида: уровень %d (опыт %d/%d), здоровье %.0f/%.0f, сытость %d/%d",
                this.level, this.xp, xpNeeded(this.level), this.getHealth(), this.getMaxHealth(),
                this.hunger, MAX_HUNGER);
            serverPlayer.sendMessage(Text.literal(text).formatted(Formatting.GOLD), false);
        }
    }

    // ---------------------------------------------------------------- Уровни

    private static int xpNeeded(int level) {
        return 8 + level * 4;
    }

    public void addXp(int amount) {
        if (this.level >= MAX_LEVEL) {
            return;
        }
        this.xp += amount;
        boolean leveledUp = false;
        while (this.level < MAX_LEVEL && this.xp >= xpNeeded(this.level)) {
            this.xp -= xpNeeded(this.level);
            this.level++;
            leveledUp = true;
        }
        if (leveledUp) {
            this.applyLevel();
            this.setHealth(this.getMaxHealth());
            if (this.getWorld() instanceof ServerWorld serverWorld) {
                serverWorld.spawnParticles(ParticleTypes.HAPPY_VILLAGER,
                    this.getX(), this.getBodyY(0.8), this.getZ(), 12, 0.4, 0.6, 0.4, 0.05);
            }
            this.say(IsidaTalk.Topic.LEVEL_UP, true, this.level);
        }
        this.saveProgress();
    }

    public void restoreProgress(int newLevel, int newXp) {
        this.level = Math.max(1, Math.min(MAX_LEVEL, newLevel));
        this.xp = Math.max(0, newXp);
        this.applyLevel();
        this.setHealth(this.getMaxHealth());
    }

    private void applyLevel() {
        this.setAttribute(EntityAttributes.GENERIC_MAX_HEALTH, 20.0 + 2.0 * (this.level - 1));
        this.setAttribute(EntityAttributes.GENERIC_ATTACK_DAMAGE, 3.0 + 0.5 * (this.level - 1));
        this.setAttribute(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.30 + 0.004 * (this.level - 1));
        this.setCustomName(Text.literal("Исида [" + this.level + "]"));
    }

    private void setAttribute(EntityAttribute attribute, double value) {
        EntityAttributeInstance instance = this.getAttributeInstance(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    private void saveProgress() {
        if (this.getWorld().isClient || this.getServer() == null) {
            return;
        }
        UUID ownerId = this.getOwnerUuid();
        if (ownerId == null) {
            return;
        }
        IsidaSaveData data = IsidaSaveData.of(this.getServer());
        IsidaSaveData.Record record = data.get(ownerId);
        if (record != null) {
            record.level = this.level;
            record.xp = this.xp;
            data.markDirty();
        }
    }

    private boolean discardIfDuplicate() {
        UUID ownerId = this.getOwnerUuid();
        if (ownerId == null || this.getServer() == null) {
            return false;
        }
        IsidaSaveData.Record record = IsidaSaveData.of(this.getServer()).get(ownerId);
        if (record != null && record.isidaId != null && !record.isidaId.equals(this.getUuid())) {
            this.discard();
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- Речь

    public void say(IsidaTalk.Topic topic, boolean force, Object... args) {
        if (this.getWorld().isClient) {
            return;
        }
        long now = this.getWorld().getTime();
        if (!force && now - this.lastTalkTime < 160L) {
            return;
        }
        LivingEntity owner = this.getOwner();
        if (!(owner instanceof ServerPlayerEntity player)) {
            return;
        }
        this.lastTalkTime = now;
        String line = IsidaTalk.pick(topic, this.random);
        if (args.length > 0) {
            line = String.format(line, args);
        }
        player.sendMessage(
            Text.literal("<Исида> ").formatted(Formatting.GOLD, Formatting.BOLD)
                .append(Text.literal(line).formatted(Formatting.YELLOW)),
            false);
    }

    // ---------------------------------------------------------------- Сохранение

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("IsidaLevel", this.level);
        nbt.putInt("IsidaXp", this.xp);
        nbt.putInt("IsidaHunger", this.hunger);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("IsidaLevel")) {
            this.level = Math.max(1, nbt.getInt("IsidaLevel"));
        }
        this.xp = nbt.getInt("IsidaXp");
        if (nbt.contains("IsidaHunger")) {
            this.hunger = nbt.getInt("IsidaHunger");
        }
        this.applyLevel();
    }

        @Override
    public net.minecraft.world.EntityView method_48926() {
        return this.getWorld();
    }
}
