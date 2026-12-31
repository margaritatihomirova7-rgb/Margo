package com.isida;

import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.FishingRodItem;
import net.minecraft.item.ToolItem;
import net.minecraft.nbt.NbtElement;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.util.ItemScatterer;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.AbstractBannerBlock;
import net.minecraft.block.AbstractFurnaceBlock;
import net.minecraft.block.BedBlock;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CandleBlock;
import net.minecraft.block.CarpetBlock;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.CraftingTableBlock;
import net.minecraft.block.FlowerPotBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.TorchBlock;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.LongDoorInteractGoal;
import net.minecraft.entity.ai.goal.SitGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.pathing.PathNodeType;
import net.minecraft.entity.ai.pathing.MobNavigation;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.PhantomEntity;
import net.minecraft.entity.mob.WardenEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.CatEntity;
import net.minecraft.entity.passive.ChickenEntity;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.entity.passive.RabbitEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.FoodComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.StructureTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import net.minecraft.world.LightType;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.UUID;

/**
 * Исида: спутница игрока с внешностью игрока (кошачьи ушки, хвост, корона).
 * Голодает, получает урон, растёт в уровнях, разговаривает в чате.
 */
public class IsidaEntity extends TameableEntity {

    public static final int MAX_HUNGER = 100;
    public static final int MAX_LEVEL = 30;

    // ---------------------------------------------------------------- Эмоции
    public static final int NORMAL = 0, HAPPY = 1, ANGRY = 2, SAD = 3, SCARED = 4;
    private static final TrackedData<Integer> EMOTION =
        DataTracker.registerData(IsidaEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private long emotionUntil = 0L;

    private static final int FEAR_WARDEN = 1;
    private static final int FEAR_PHANTOM = 2;
    private static final int FEAR_THUNDER = 3;
    private static final int FEAR_DARK = 4;
    private static final int FEAR_VILLAGER = 5;

    // ---------------------------------------------------------------- Фразы

    /** Случайные фразы (раз в 10-15 минут). */
    private static final String[] IDLE_LINES = {
        "Я тебя так люблю! Когда покормишь? Когда завтрак в постель?",
        "Я не толстая, я просто величественная.",
        "Не думай, что я тебя люблю. Ты просто мой любимый слуга.",
        "Сегодня я разрешила себе быть прекрасной. Как обычно.",
        "Ты сегодня очень красивая!",
        "Я люблю тебя!",
        "Погладь меня!",
        "Моё хобби — наблюдать, как ты работаешь.",
        "Я не ленюсь. Я экономлю королевскую энергию.",
        "Мурчание? Это звук работающего величия.",
        "Мы с тобой такие особенные! С того дня как появились на свет. Я свободная, а ты моя рабыня.",
        "Я доверяю тебе своё пузико. Это огромная честь, между прочим.",
        "Ты мой человек. Так что не вздумай принадлежать кому-то ещё."
    };

    /** Мемные фразы. */
    private static final String[] MEME_LINES = {
        "Ой, всё!",
        "Я не ленивая, я в режиме экономии энергии.",
        "Мяу. Это не просьба, это констатация факта.",
        "Если что, я тут главная.",
        "Это не баг, это фича!",
        "Вижу цель — не вижу препятствий!",
        "Только не говори мне, что это был крипер...",
        "А давай ничего не будем делать? Мне нравится!",
        "Минуточку, я что-то забыла... а, нет, показалось.",
        "Ну, за работу, товарищи!",
        "Я не толстая, я пушистая.",
        "Однажды я стану самой сильной! Или хотя бы сытой."
    };

    private static final String SUN_LINE = "Солнце светит исключительно для меня.";
    private static final String MEDITATE_LINE = "Я не сплю. Я медитирую на королевском уровне.";
    private static final String HOUSE_LINE = "Если я переворошила весь дом, значит, всё стояло неправильно.";

    private static final String[] RAIN_LINES = {
        "Ужасная погода!",
        "Ужасная погода! Моя шёрстка!",
        "Ужасная погода! Кто вообще заказал дождь?"
    };

    private static final String[] FOOD_LINES = {
        "Я вижу обед!",
        "Я вижу обед! Давай поохотимся?",
        "Обед на горизонте!"
    };

    private static final String SHEEP_LINE = "Я вижу овцу. Она недостаточно уважительно на меня посмотрела.";
    private static final String RABBIT_LINE = "Почему тут зайцы?";
    private static final String WATER_LINE = "Ты мой потужноплав.";

    private static final String[] GREET_LINES = {
        "О, мой верный подданный явился.",
        "Ты пришёл ко мне без подарка? Смело. Очень смело.",
        "Я не ждала тебя! Просто проверяла, не сбежал ли мой слуга.",
        "Когда тебя долго нет, становится скучно. Вот и всё."
    };

    private static final String[] LEAVE_LINES = {
        "Эй! Куда собрался?! Я ещё не закончила тобой командовать!",
        "...Ты ведь вернёшься?",
        "Предатель! А кто будет приносить мне рыбу?!"
    };

    private static final String[] OWNER_HURT_LINES = {
        "Я бы помогла, но королевские лапки не для этого.",
        "Хмф. Даже защитить себя не можешь. Придётся присматривать за тобой."
    };

    private static final String OWNER_LOW_HP_LINE = "Не смей погибать! Кто будет меня кормить?!";

    private static final String[] OWNER_DEATH_LINES = {
        "Эй! Кто разрешил тебе умирать без моего согласия?!",
        "Ну я же говорила, боже, позор."
    };

    private static final String BED_LINE = "Это моя кровать. Но можешь спать рядом. На полу.";

    private static final String[] CAT_LINES = {
        "Про какого жирного кота ты там всё время думаешь?! У тебя ведь есть я!",
        "Не смей смотреть на других кошек. У тебя уже есть королева.",
        "Ну я же говорила, боже, позор."
    };

    private static final String FISH_LINE = "Хм. Рыба. Неплохо. Можешь остаться в живых.";
    private static final String NOT_ENOUGH_LINE = "Это всё? Я требовала пир, а не перекус!";
    private static final String ENOUGH_LINE = "Вкусно... Н-но я и не сомневалась, что ты умеешь выбирать!";
    private static final String SERVE_LINE = "Ты начинаешь понимать, как обслуживать королевскую особу.";
    private static final String[] THANKS_LINES = {
        "Шпасибо!",
        "М-м! Вкусненько! Шпасибо!",
        "Ты начинаешь понимать, как нужно заботиться о королеве."
    };

    private static final String[] INTRO_LINES = {
        "Я Исида. Королева. Запомни это.",
        "Меня зовут Исида. Можешь кланяться.",
        "Исида. Королева этого мира. А ты теперь мой любимый слуга... ну, или скоро им станешь."
    };

    private static final String[] STARE_LINES = {
        "Неприлично пялиться на королевских особ. Ну да, таким величием не налюбоваться.",
        "У меня что-то на лице? Или ты просто любуешься?",
        "Можешь смотреть, я разрешаю. Не каждый день видишь такую красоту.",
        "Что? Никогда не видел настоящую королеву?",
        "Ещё немного — и я начну брать плату за просмотр.",
        "Не смотри так долго, а то влюбишься. Хотя... это было бы неудивительно.",
        "Хмф! Если хочешь сделать комплимент, так и скажи.",
        "Я знаю, что прекрасна. Можешь перестать напоминать мне об этом своим взглядом."
    };

    private static final String STARE_MINUTE_LINE = "Ты уже минуту смотришь. Запоминаешь моё величие?";
        private static final int RANSOM_NEEDED = 30;
    
    private static final String OFFER_CHOP_LINE = "Ты рубишь дерево? Так уж и быть, помогу тебе, нищета.";
    private static final String OFFER_MINE_LINE = "Пещерные вопросы? Я в них неплоха. Могу снизойти и помочь тебе.";
    private static final String OFFER_FISH_LINE = "Рыбачишь? Наконец-то занятие, достойное королевы. Я с тобой!";
    private static final String OFFER_GENERIC_LINE = "Ты такая трудяга. Аж захотелось помочь, смотря на твои старания.";

    private static final String[] STOP_LINES = {
        "О? Ты закончил? Тогда и я закончила.",
        "Хмф, если ты больше не работаешь, то и мне незачем.",
        "Отдых? Наконец-то ты предложил что-то разумное.",
        "Ну всё, на сегодня королевский труд окончен.",
        "Я просто ждала, когда ты устанешь. Честно."
    };

    private static final String[] GIVE_LINES = {
        "Держи. Это твоя доля... Не благодари слишком громко.",
        "Вот, забирай. Мне не жалко. Просто у меня и так достаточно сокровищ.",
        "Половина тебе, половина мне. Королевская щедрость, между прочим.",
        "Я решила поделиться. Не каждый день тебе выпадает такая честь.",
        "На, заслужил. Сегодня ты был вполне сносным работником.",
        "Это тебе. Только не вздумай потратить всё на ерунду!",
        "Хмф, держи. Не хочу, чтобы ты думал, будто я жадная.",
        "Неплохая добыча, правда? Мы хорошо поработали. То есть я хорошо поработала.",
        "Забирай, пока я не передумала!"
    };
    
    private static final String[] BALL_LINES = {
        "Шарик! Красный! Мой! Не трогай, я играю!",
        "О-о-о, шарик! Королевская игрушка!",
        "Шарик... такой блестящий... Не смотри на меня, я просто проверяю его на прочность."
    };

    private static final String[] RANSOM_LINES = {
        "Хм. Это начало. Но мне всё ещё мало.",
        "Вкусно... но я всё ещё обижена.",
        "Ещё. Королева голодна и зла.",
        "Неплохо. Но ты меня так просто не задобришь."
    };
    
        private static final String[] ANGRY_SLAP_LINES = {
        "Получай!",
        "Это тебе за обиду!",
        "Будешь знать, как меня обижать!"
    };

    private static final String[] WORK_GRUMBLE_LINES = {
        "Работать? Мне? Королеве? Ладно, но ты мне должна.",
        "Хмф. Нашла себе рабыню. Ладно, иду.",
        "Я это запомню. И рыбу тоже."
    };
        private static final String[] HIT_LINES = {
        "Ай! Ты что, с ума сошла?! Я тебе это припомню.",
        "Руки при себе держи, подданная!",
        "Это было больно. И обидно. Особенно обидно."
    };

    private static final String[] WARM_LINES = {
        "Знаешь... с тобой не так уж и плохо.",
        "Ты моя самая любимая слуга. Только не зазнавайся.",
        "Если бы я могла выбирать, я бы всё равно выбрала тебя.",
        "Мне с тобой уютно. Но это секрет."
    };

    private static final String[] COLD_LINES = {
        "Я с тобой не разговариваю.",
        "Хмф. Делай что хочешь.",
        "Мне всё равно. Совсем. Ну, почти.",
        "Ты меня обидела. Помнишь? Я помню."
    };

    // Страхи (она присаживается и говорит, чего боится).
    private static final String[] THUNDER_LINES = {
        "Гром! Я не боюсь... просто присяду. На всякий случай.",
        "Молния! У меня усы встали дыбом!",
        "Кто там так громко ругается на небе?!"
    };

    private static final String[] DARK_LINES = {
        "Тут слишком темно! Кто выключил свет?!",
        "Я не боюсь темноты. Я просто её уважаю. Издалека.",
        "Поставь факел, пожалуйста... Я не прошу, я требую!"
    };

    private static final String[] PHANTOM_LINES = {
        "Фантом! Эта летучая гадость опять тут! Я не прячусь, я тактически присела.",
        "Небо кишит фантомами! Это всё из-за того, что ты не спишь!"
    };

    private static final String[] WARDEN_LINES = {
        "Т-тихо... Это Хранитель. Не дыши. Не двигайся. И вообще, давай уйдём!",
        "Он огромный и страшный! Королевы не убегают, они стратегически отступают!"
    };

    private static final String[] VILLAGER_LINES = {
        "Они на меня смотрят... Эти жители какие-то подозрительные!",
        "Хрмм, хрмм... Что они вообще хотят сказать?!",
        "Жители слишком много торгуют и слишком мало разговаривают. Мне не по себе."
    };

    // Радость от находок.
    private static final String[] VILLAGE_LINES = {
        "Деревня! Настоящие дома! Там, наверное, есть тёплая кровать... и рыба?!",
        "Смотри, деревня! Давай заглянем? Я не буду воровать. Почти.",
        "Люди! Много людей! Пойдём знакомиться... только ты первая."
    };

    private static final String[] SHIPWRECK_LINES = {
        "Корабль! Затонувший! Тут должен быть сундук... или рыбка!",
        "Ого, старый корабль! Давай обыщем, пока он не передумал тонуть."
    };

    private static final String[] PORTAL_LINES = {
        "Ого, старый портал! Здесь пахнет приключениями и сыростью!",
        "Что это за странные развалины? Хочу посмотреть поближе, только ты иди первая."
    };

    private static final String[] SCARED_LINES = {
        "М-монстр! Я не боюсь, я стратегически прячусь за тобой! Защищай королеву!",
        "Не смей отходить! Эта тварь слишком близко!",
        "Ааа! Убери его! Это приказ!",
        "Я не прячусь. Я тактически присела. За тобой."
    };

    private static final String[] WET_LINES = {
        "Фу! Вода! Моя шёрстка!",
        "Мокро! Кто разрешил воде ко мне прикасаться?!",
        "Ненавижу воду. Но ладно, ради тебя... терплю."
    };

    // ---------------------------------------------------------------- Состояние

    private int level = 1;
    private int xp = 0;
    private int hunger = 80;
    private long lastTalkTime = -1000L;
    private boolean waterComplained = false;

    private long nextChatter = -1L;
    private long nextWreck = -1L;
    private final ArrayList<String> recentLines = new ArrayList<>();
    private long lastSeenOwner = -1L;
    private float lastOwnerHealth = -1.0F;
    private boolean ownerWasAlive = true;
    private boolean ownerWasSleeping = false;
    private boolean leaveWarned = false;
    private long hurtReactionAfter = 0L;
    private long catReactionAfter = 0L;
    private long kneelDeadline = -1L;
    private long foodRequestTime = -1L;
    private int petCount = 0;
    private long lastPetTime = -1000L;
    private long lastWetTalk = -10000L;
    private long scaredLineAfter = 0L;
     /** Вещи Исиды (15 ячеек). Броня и предмет в руке хранятся как снаряжение. */
    private final SimpleInventory inventory = new SimpleInventory(15);

    private boolean crouching = false;
    private long fearUntil = -1L;
    private long fearLineAfter = 0L;
    private long villagerFearAfter = 0L;
    private long joyAfter = 0L;
    private BlockPos lastJoyPos = null;
    private BlockPos myBed = null;
    private int friendship = 50;
    private boolean left = false;
    private int ransom = 0;
    private BlockPos exilePos = null;
    private long nextPlay = 0L;
    private long ballLoveAfter = 0L;
    private boolean talkOverride = false;
    private int helpJob = 0;
    private int ownerWorkKind = 0;
    private long ownerLastWork = -100000L;
    private long helpOfferAfter = 0L;
    private boolean delivering = false;
    private long deliverUntil = 0L;
    private BlockPos homePos = null;
    private int lostTicks = 0;
    private int grudgeSlaps = 0;
    private long nextGrudgeSlap = 0L;
    private boolean introduced = false;
    private int stareTicks = 0;
    private long stareAfter = 0L;
    private boolean stareSpoke = false;
    private boolean stareMinuteSpoke = false;

    public IsidaEntity(EntityType<? extends IsidaEntity> type, World world) {
        super(type, world);
        this.setPersistent();
        this.setCustomNameVisible(true);
        this.setPathfindingPenalty(PathNodeType.WATER, -1.0F);
        if (this.getNavigation() instanceof MobNavigation nav) {
            nav.setCanPathThroughDoors(true);
        }
                // Снаряжение (броня и предмет в руке) гарантированно выпадает, если Исида погибнет.
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            this.setEquipmentDropChance(slot, 2.0F);
        }
        this.applyLevel();
    }

    public static DefaultAttributeContainer.Builder createIsidaAttributes() {
        return MobEntity.createMobAttributes()
            .add(EntityAttributes.GENERIC_MAX_HEALTH, 10.0)
            .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.30)
            .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 1.0)
            .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 64.0);
    }

    @Override
    protected void initDataTracker() {
        super.initDataTracker();
        this.dataTracker.startTracking(EMOTION, NORMAL);
    }

    public int getEmotion() {
        return this.dataTracker.get(EMOTION);
    }

    /** Показать эмоцию на время (20 тиков = 1 секунда). */
    public void showEmotion(int emotion, int ticks) {
        if (this.getWorld().isClient) {
            return;
        }
        this.dataTracker.set(EMOTION, emotion);
        this.emotionUntil = this.getWorld().getTime() + ticks;
    }

    private void updateEmotion(long now) {
        if (now < this.emotionUntil) {
            return;
        }
        int emotion = NORMAL;
        if (this.left || this.grudgeSlaps > 0 || this.friendship <= 20) {
            emotion = ANGRY;
        } else if (now < this.fearUntil) {
            emotion = SCARED;
        } else if (this.hunger <= 30) {
            emotion = SAD;
        } else if (this.friendship >= 70) {
            emotion = HAPPY;
        }
        this.dataTracker.set(EMOTION, emotion);
    }

    public int getIsidaLevel() {
        return this.level;
    }

    public int getIsidaXp() {
        return this.xp;
    }

    public int getIsidaHunger() {
        return this.hunger;
    }
    
    public int getIsidaXpNeeded() {
        return xpNeeded(this.level);
    }

    public SimpleInventory getIsidaInventory() {
        return this.inventory;
    }

    // ---------------------------------------------------------------- AI

    @Override
    protected void initGoals() {
        this.goalSelector.add(1, new SwimGoal(this));
        // Монстров боится: убегает и прячется за хозяйкой. Сама не дерётся.
        this.goalSelector.add(1, new FearOfMonstersGoal(this, 1.4));
        this.goalSelector.add(1, new IsidaCombat.AttackGoal(this));
        this.targetSelector.add(1, new IsidaCombat.TargetGoal(this));
        this.goalSelector.add(2, new SitGoal(this));
        this.goalSelector.add(1, new AngryAtOwnerGoal(this));
        this.goalSelector.add(2, new SleepInBedGoal(this));
        this.goalSelector.add(2, new IsidaJobs.JobGoal(this));
        // Идёт за хозяйкой пешком, без телепорта.
        this.goalSelector.add(3, new CarefulFollowGoal(this, 1.1));
        this.goalSelector.add(2, new PillarUpGoal(this));
        this.goalSelector.add(0, new EscapeUpGoal(this));
        this.goalSelector.add(2, new BridgeGoal(this));
        this.goalSelector.add(1, new LeaveGoal(this));
        this.goalSelector.add(2, new GoHomeGoal(this));
        this.goalSelector.add(4, new PlayWithBallGoal(this));
        this.goalSelector.add(4, new LongDoorInteractGoal(this, true));
        // Случайных прогулок и случайных поворотов головы нет:
        // смотрит только на игроков, жителей, животных и монстров.
        this.goalSelector.add(5, new LookAtEntityGoal(this, PlayerEntity.class, 10.0F));
        this.goalSelector.add(6, new LookAtEntityGoal(this, VillagerEntity.class, 10.0F));
        this.goalSelector.add(6, new LookAtEntityGoal(this, AnimalEntity.class, 10.0F));
        this.goalSelector.add(7, new LookAtEntityGoal(this, HostileEntity.class, 10.0F));
    }

    /**
     * Идёт за хозяином. Воды боится (обходит), но если хозяин дальше 20 блоков
     * или она уже в воде, плывёт за ним напрямик.
     */
    static class CarefulFollowGoal extends Goal {
        private final IsidaEntity isida;
        private final double speed;
        private LivingEntity owner;
        private int recalc;

        CarefulFollowGoal(IsidaEntity isida, double speed) {
            this.isida = isida;
            this.speed = speed;
            this.setControls(EnumSet.of(Goal.Control.MOVE, Goal.Control.LOOK));
        }

        @Override
        public boolean canStart() {
            LivingEntity o = this.isida.getOwner();
            if (o == null || o.isSpectator() || this.isida.isSitting() || this.isida.left
                || (this.isida.lostTicks >= 600 && this.isida.homePos != null)) {
                return false;
            }
            if (o.getWorld() != this.isida.getWorld()) {
                return false;
            }
            if (this.isida.squaredDistanceTo(o) < 25.0) {
                return false;
            }
            this.owner = o;
            return true;
        }

        @Override
        public boolean shouldContinue() {
        if (this.owner == null || !this.owner.isAlive() || this.isida.isSitting() || this.isida.left) {
                return false;
            }
            if (this.owner.getWorld() != this.isida.getWorld()) {
                return false;
            }
            return this.isida.squaredDistanceTo(this.owner) > 6.25;
        }

        @Override
        public void start() {
            this.recalc = 0;
        }

        @Override
        public void stop() {
            this.owner = null;
            this.isida.getNavigation().stop();
            this.isida.setPathfindingPenalty(PathNodeType.WATER, -1.0F);
        }

        @Override
        public void tick() {
            this.isida.getLookControl().lookAt(this.owner, 10.0F, this.isida.getMaxLookPitchChange());
            if (--this.recalc > 0) {
                return;
            }
            this.recalc = this.getTickCount(10);

            double distSq = this.isida.squaredDistanceTo(this.owner);
            boolean ownerFar = distSq > 400.0;
            boolean allowWater = ownerFar || this.isida.isTouchingWater();

            if (ownerFar && !this.isida.waterComplained) {
                this.isida.waterComplained = true;
                this.isida.sayRaw("Ты куда поплыл?! Ладно, плыву за тобой!");
            } else if (!ownerFar) {
                this.isida.waterComplained = false;
            }

            this.isida.setPathfindingPenalty(PathNodeType.WATER, allowWater ? 0.0F : -1.0F);
            
            this.isida.getNavigation().startMovingTo(this.owner, this.speed);
        }
    }

    /**
     * Боится монстров: убегает и встаёт за спину хозяйки
     * (с противоположной от монстра стороны).
     */
    static class FearOfMonstersGoal extends Goal {
        private static final double SCARE_RANGE = 12.0;
        private static final double MAX_OWNER_DISTANCE_SQ = 30.0 * 30.0;

        private final IsidaEntity isida;
        private final double speed;
        private LivingEntity owner;
        private LivingEntity threat;
        private int searchDelay = 0;
        private int recalc = 0;
        private int calmTicks = 0;

        FearOfMonstersGoal(IsidaEntity isida, double speed) {
            this.isida = isida;
            this.speed = speed;
            this.setControls(EnumSet.of(Goal.Control.MOVE));
        }

        private LivingEntity findThreat() {
            Box box = this.isida.getBoundingBox().expand(SCARE_RANGE);
            java.util.List<LivingEntity> found = this.isida.getWorld().getEntitiesByClass(
                LivingEntity.class, box, e -> IsidaSkills.fears(this.isida, e) && e.isAlive() && !e.isSpectator());
            LivingEntity best = null;
            double bestDistance = Double.MAX_VALUE;
            for (LivingEntity e : found) {
                double d = this.isida.squaredDistanceTo(e);
                if (d < bestDistance) {
                    bestDistance = d;
                    best = e;
                }
            }
            return best;
        }

        @Override
        public boolean canStart() {
            if (--this.searchDelay > 0) {
                return false;
            }
            this.searchDelay = 5;

            LivingEntity o = this.isida.getOwner();
            if (o == null || !o.isAlive() || o.isSpectator() || o.getWorld() != this.isida.getWorld()) {
                return false;
            }
            if (this.isida.squaredDistanceTo(o) > MAX_OWNER_DISTANCE_SQ) {
                return false;
            }
            LivingEntity t = this.findThreat();
            if (t == null) {
                return false;
            }
            this.owner = o;
            this.threat = t;
            return true;
        }

        @Override
        public boolean shouldContinue() {
            return this.owner != null
                && this.owner.isAlive()
                && this.owner.getWorld() == this.isida.getWorld()
                && this.isida.squaredDistanceTo(this.owner) <= MAX_OWNER_DISTANCE_SQ
                && this.calmTicks < 40;
        }

        @Override
        public void start() {
            this.recalc = 0;
            this.calmTicks = 0;
            long now = this.isida.getWorld().getTime();
            if (now >= this.isida.scaredLineAfter) {
                this.isida.scaredLineAfter = now + 400L;
                this.isida.sayRaw(SCARED_LINES[this.isida.getRandom().nextInt(SCARED_LINES.length)]);
            }
        }

        @Override
        public void stop() {
            this.owner = null;
            this.threat = null;
            this.isida.getNavigation().stop();
        }

        @Override
        public void tick() {
            if (--this.recalc <= 0) {
                this.recalc = 5;
                LivingEntity t = this.findThreat();
                if (t != null) {
                    this.threat = t;
                    this.calmTicks = 0;
                } else {
                    this.calmTicks += 5;
                }
            }
            if (this.threat == null || this.owner == null) {
                return;
            }

            this.isida.getLookControl().lookAt(this.threat, 30.0F, 30.0F);

            // Точка укрытия: за спиной хозяйки, на линии «монстр -> хозяйка» и дальше.
            Vec3d ownerPos = this.owner.getPos();
            Vec3d threatPos = this.threat.getPos();
            double dx = ownerPos.x - threatPos.x;
            double dz = ownerPos.z - threatPos.z;
            double length = Math.sqrt(dx * dx + dz * dz);
            if (length < 0.001) {
                dx = 1.0;
                dz = 0.0;
                length = 1.0;
            }
            double coverX = ownerPos.x + dx / length * 1.6;
            double coverZ = ownerPos.z + dz / length * 1.6;

            double toCoverX = coverX - this.isida.getX();
            double toCoverZ = coverZ - this.isida.getZ();
            if (toCoverX * toCoverX + toCoverZ * toCoverZ < 1.0) {
                this.isida.getNavigation().stop();
            } else if (this.recalc == 5 || this.isida.getNavigation().isIdle()) {
                this.isida.getNavigation().startMovingTo(coverX, ownerPos.y, coverZ, this.speed);
            }
        }
    }

    @Override
    public PassiveEntity createChild(ServerWorld world, PassiveEntity entity) {
        return null;
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return false;
    }

    /** Нужен в версии 1.20.1, чтобы класс компилировался. */
    @Override
    public net.minecraft.world.EntityView method_48926() {
        return this.getWorld();
    }

        // ---------------------------------------------------------------- Сон в кровати

    /** Ищет кровать для Исиды (запоминает одну и спит только на ней). */
    private BlockPos findBed() {
        if (this.left) {
            return null;
        }
        World world = this.getWorld();
        if (this.myBed != null) {
            BlockState st = world.getBlockState(this.myBed);
            if (st.getBlock() instanceof BedBlock && st.get(BedBlock.PART) == BedPart.HEAD) {
                boolean free = !st.get(BedBlock.OCCUPIED) || this.isSleeping();
                if (free && this.squaredDistanceTo(Vec3d.ofCenter(this.myBed)) < 576.0) {
                    return this.myBed;
                }
                return null;
            }
            this.myBed = null;
        }

        BlockPos center = this.getBlockPos();
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.iterate(center.add(-16, -4, -16), center.add(16, 4, 16))) {
            BlockState st = world.getBlockState(p);
            if (st.getBlock() instanceof BedBlock
                && st.get(BedBlock.PART) == BedPart.HEAD
                && !st.get(BedBlock.OCCUPIED)) {
                double d = this.squaredDistanceTo(Vec3d.ofCenter(p));
                if (d < bestDist) {
                    bestDist = d;
                    best = p.toImmutable();
                }
            }
        }
        this.myBed = best;
        return best;
    }

    static class SleepInBedGoal extends Goal {
        private final IsidaEntity isida;
        private int recalc;

        SleepInBedGoal(IsidaEntity isida) {
            this.isida = isida;
            this.setControls(EnumSet.of(Goal.Control.MOVE, Goal.Control.JUMP, Goal.Control.LOOK));
        }

        @Override
        public boolean canStart() {
            if (this.isida.isSitting() || this.isida.getTarget() != null) {
                return false;
            }
            if (!this.isida.getWorld().isNight()) {
                return false;
            }
            LivingEntity owner = this.isida.getOwner();
            if (owner == null || this.isida.squaredDistanceTo(owner) > 576.0) {
                return false;
            }
            return this.isida.findBed() != null;
        }

        @Override
        public boolean shouldContinue() {
            if (this.isida.isSitting() || this.isida.getTarget() != null) {
                return false;
            }
            if (!this.isida.getWorld().isNight() || this.isida.myBed == null) {
                return false;
            }
            LivingEntity owner = this.isida.getOwner();
            return owner != null && this.isida.squaredDistanceTo(owner) <= 1024.0;
        }

        @Override
        public void start() {
            this.recalc = 0;
        }

        @Override
        public void stop() {
            if (this.isida.isSleeping()) {
                this.isida.wakeUp();
                this.isida.sayRaw("Доброе утро. Рыба готова?");
            }
            this.isida.getNavigation().stop();
        }

        @Override
        public void tick() {
            BlockPos bed = this.isida.myBed;
            if (bed == null) {
                return;
            }
            if (this.isida.isSleeping()) {
                this.isida.getNavigation().stop();
                return;
            }
            if (--this.recalc > 0) {
                return;
            }
            this.recalc = this.getTickCount(10);

            double distSq = this.isida.squaredDistanceTo(bed.getX() + 0.5, bed.getY() + 0.5, bed.getZ() + 0.5);
            if (distSq <= 2.5) {
                this.isida.sleep(bed);
                this.isida.sayRaw("Спокойной ночи... Только не шуми.");
            } else {
                this.isida.getNavigation().startMovingTo(bed.getX() + 0.5, bed.getY(), bed.getZ() + 0.5, 1.0);
            }
        }
    }

        // ---------------------------------------------------------------- Дружба

    public void addFriendship(int delta) {
        if (this.left) {
            return;
        }
        int old = this.friendship;
        this.friendship = Math.max(0, Math.min(100, this.friendship + delta));
        if (this.friendship <= 0) {
            this.leaveForever();
            return;
        }
        if (this.friendship <= 20 && old > 20) {
            this.sayRaw("Знаешь что? Я на тебя обиделась.");
            this.makeAngryAtOwner(1);
        } else if (this.friendship >= 70 && old < 70) {
            this.sayRaw("Кажется, ты мне нравишься. Совсем чуть-чуть. Не зазнавайся.");
        }
    }

    private String friendshipTitle() {
        if (this.friendship <= 10) {
            return "обижена";
        } else if (this.friendship <= 30) {
            return "холодна";
        } else if (this.friendship < 70) {
            return "нормально";
        } else if (this.friendship < 90) {
            return "дружим";
        }
        return "обожает";
    }

        // ---------------------------------------------------------------- Обида на хозяйку

    /** Исида обиделась: подойдёт и шлёпнет несколько раз. */
    public void makeAngryAtOwner(int slaps) {
        if (this.left) {
            return;
        }
        this.grudgeSlaps = Math.max(this.grudgeSlaps, slaps);
        if (this.isSitting()) {
            this.setSitting(false);
        }
        this.setTarget(null);
    }

    /** Вызывать, когда Исиду отправили добывать (дерево, руда, рыба). */
    public void onSentToWork() {
        this.addFriendship(-2);
                if (this.random.nextInt(2) == 0) {
            this.sayRaw(WORK_GRUMBLE_LINES[this.random.nextInt(WORK_GRUMBLE_LINES.length)]);
        }
    }

    /** Вызывать, когда игрок забрал добычу раньше времени. */
    public void onLootTakenEarly() {
        this.addFriendship(-20);
        this.sayRaw("Я ещё не закончила! Ты у меня добычу вырвала?! Это низко!");
        this.makeAngryAtOwner(3);
    }

    private void angrySlap(ServerPlayerEntity player, long now) {
        this.swingHand(Hand.MAIN_HAND);
        this.hurtReactionAfter = now + 400L;
        player.damage(this.getDamageSources().mobAttack(this), 2.0F);
        if (this.grudgeSlaps <= 0) {
            this.sayRaw("Вот теперь мы квиты. Почти.");
        } else {
            this.sayRaw(ANGRY_SLAP_LINES[this.random.nextInt(ANGRY_SLAP_LINES.length)]);
        }
    }

    static class AngryAtOwnerGoal extends Goal {
        private final IsidaEntity isida;
        private LivingEntity owner;
        private int recalc;

        AngryAtOwnerGoal(IsidaEntity isida) {
            this.isida = isida;
            this.setControls(EnumSet.of(Goal.Control.MOVE, Goal.Control.LOOK));
        }

        @Override
        public boolean canStart() {
            if (this.isida.grudgeSlaps <= 0) {
                return false;
            }
            LivingEntity o = this.isida.getOwner();
            if (o == null || !o.isAlive() || o.isSpectator()) {
                return false;
            }
            if (this.isida.squaredDistanceTo(o) > 1600.0) {
                return false;
            }
            this.owner = o;
            return true;
        }

        @Override
        public boolean shouldContinue() {
            return this.isida.grudgeSlaps > 0 && this.owner != null && this.owner.isAlive()
                && this.isida.squaredDistanceTo(this.owner) <= 1600.0;
        }

        @Override
        public void start() {
            this.recalc = 0;
        }

        @Override
        public void stop() {
            this.owner = null;
            this.isida.getNavigation().stop();
        }

        @Override
        public void tick() {
            this.isida.getLookControl().lookAt(this.owner, 30.0F, 30.0F);
            double distSq = this.isida.squaredDistanceTo(this.owner);
            if (distSq <= 4.0) {
                this.isida.getNavigation().stop();
                long now = this.isida.getWorld().getTime();
                if (now >= this.isida.nextGrudgeSlap && this.owner instanceof ServerPlayerEntity player) {
                    this.isida.nextGrudgeSlap = now + 30L;
                    this.isida.grudgeSlaps--;
                    this.isida.angrySlap(player, now);
                }
            } else if (--this.recalc <= 0) {
                this.recalc = this.getTickCount(10);
                this.isida.getNavigation().startMovingTo(this.owner, 1.3);
            }
        }
    }

        // ---------------------------------------------------------------- Уход и возвращение

    public boolean hasLeft() {
        return this.left;
    }

    private void sayLeft(String line) {
        this.talkOverride = true;
        this.sayRaw(line);
        this.talkOverride = false;
    }

    private void leaveForever() {
        this.left = true;
        this.ransom = 0;
        this.grudgeSlaps = 0;
        IsidaJobs.stop(this);
        this.setSitting(false);
        this.setTarget(null);
        this.sayLeft("Всё. С меня хватит. Я ухожу. Не ищи меня... хотя если принесёшь много мяса, может, и вернусь.");

        Vec3d away = new Vec3d(this.random.nextDouble() - 0.5, 0.0, this.random.nextDouble() - 0.5);
        LivingEntity owner = this.getOwner();
        if (owner != null) {
            away = this.getPos().subtract(owner.getPos());
        }
        away = new Vec3d(away.x, 0.0, away.z).normalize();
        BlockPos target = this.getBlockPos().add((int) (away.x * 40), 0, (int) (away.z * 40));
        this.exilePos = this.getWorld().getTopPosition(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, target);
    }

    private int ransomPoints(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        if (stack.isFood()) {
            FoodComponent food = stack.getItem().getFoodComponent();
            if (food != null && (food.isMeat() || stack.isIn(ItemTags.FISHES))) {
                return Math.max(1, food.getHunger() / 2);
            }
        }
        if (stack.isOf(Items.GOLD_INGOT)) {
            return 5;
        }
        if (stack.isOf(Items.DIAMOND)) {
            return 10;
        }
        return 0;
    }

    private void handleRansom(PlayerEntity player, ItemStack stack, Hand hand) {
        if (hand != Hand.MAIN_HAND) {
            return;
        }
        int points = this.ransomPoints(stack);
        if (points <= 0) {
            this.sayLeft("Я с тобой не разговариваю. Принеси мяса. Много мяса.");
            return;
        }
        if (!player.getAbilities().creativeMode) {
            stack.decrement(1);
        }
        this.ransom += points;
        this.playSound(SoundEvents.ENTITY_GENERIC_EAT, 1.0F, 1.0F);
        IsidaSkills.onGift(this, 1);
        if (this.ransom >= RANSOM_NEEDED) {
            this.returnFromExile();
        } else {
            this.sayLeft(RANSOM_LINES[this.random.nextInt(RANSOM_LINES.length)]
                + " (" + this.ransom + "/" + RANSOM_NEEDED + ")");
        }
    }

    private void returnFromExile() {
        this.left = false;
        this.ransom = 0;
        this.exilePos = null;
        this.friendship = 30;
        this.sayLeft("...Ладно. Ты меня задобрила. Но я всё ещё помню, что ты натворила.");
        this.jump();
        if (this.getWorld() instanceof ServerWorld serverWorld) {
            serverWorld.spawnParticles(ParticleTypes.HEART,
                this.getX(), this.getBodyY(0.8), this.getZ(), 8, 0.4, 0.5, 0.4, 0.02);
        }
    }

    /** Уходит на место изгнания и стоит там, пока её не вернут. */
    static class LeaveGoal extends Goal {
        private final IsidaEntity isida;
        private int recalc;

        LeaveGoal(IsidaEntity isida) {
            this.isida = isida;
            this.setControls(EnumSet.of(Goal.Control.MOVE, Goal.Control.LOOK));
        }

        private boolean awayFromSpot() {
            BlockPos p = this.isida.exilePos;
            return p != null && this.isida.squaredDistanceTo(Vec3d.ofCenter(p)) > 9.0;
        }

        @Override
        public boolean canStart() {
            return this.isida.left && this.awayFromSpot();
        }

        @Override
        public boolean shouldContinue() {
            return this.isida.left && this.awayFromSpot();
        }

        @Override
        public void tick() {
            if (--this.recalc > 0) {
                return;
            }
            this.recalc = 20;
            BlockPos p = this.isida.exilePos;
            this.isida.getNavigation().startMovingTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 1.3);
        }
    }

    // ---------------------------------------------------------------- Игра с шариком

    /** Увидела брошенный красный шарик: бежит играть, подбивает его, в конце пинает к хозяйке. */
    static class PlayWithBallGoal extends Goal {
        private final IsidaEntity isida;
        private ItemEntity ball;
        private int playTicks;
        private int hitTimer;
        private int recalc;

        PlayWithBallGoal(IsidaEntity isida) {
            this.isida = isida;
            this.setControls(EnumSet.of(Goal.Control.MOVE, Goal.Control.LOOK));
        }

        @Override
        public boolean canStart() {
            IsidaEntity i = this.isida;
            if (i.left || i.isSitting() || i.isSleeping() || i.getTarget() != null || i.grudgeSlaps > 0
                || IsidaJobs.current(i) != 0) {
                return false;
            }
            if (i.getWorld().getTime() < i.nextPlay) {
                return false;
            }
            Box area = i.getBoundingBox().expand(12.0);
            ItemEntity best = null;
            double bestDist = Double.MAX_VALUE;
            for (ItemEntity item : i.getWorld().getEntitiesByClass(ItemEntity.class, area,
                e -> e.getStack().isOf(IsidaItems.BALL))) {
                double d = i.squaredDistanceTo(item);
                if (d < bestDist) {
                    bestDist = d;
                    best = item;
                }
            }
            if (best == null) {
                return false;
            }
            this.ball = best;
            return true;
        }

        @Override
        public boolean shouldContinue() {
            return this.ball != null && !this.ball.isRemoved() && this.playTicks < 500
                && !this.isida.left && this.isida.getTarget() == null && !this.isida.isSitting();
        }

        @Override
        public void start() {
            this.playTicks = 0;
            this.hitTimer = 0;
            this.recalc = 0;
            this.ball.setNeverDespawn();
            this.isida.sayRaw(BALL_LINES[this.isida.random.nextInt(BALL_LINES.length)]);
        }

        @Override
        public void stop() {
            this.isida.getNavigation().stop();
            this.isida.nextPlay = this.isida.getWorld().getTime() + 400L;
            this.ball = null;
        }

        @Override
        public void tick() {
            this.playTicks++;
            this.isida.getLookControl().lookAt(this.ball, 30.0F, 30.0F);
            if (this.isida.squaredDistanceTo(this.ball) > 2.5) {
                if (--this.recalc <= 0) {
                    this.recalc = 8;
                    this.isida.getNavigation().startMovingTo(this.ball, 1.2);
                }
                return;
            }
            this.isida.getNavigation().stop();
            if (--this.hitTimer > 0) {
                return;
            }
            this.hitTimer = 14;
            this.isida.swingHand(Hand.MAIN_HAND);
            this.isida.playSound(SoundEvents.ENTITY_ITEM_PICKUP, 0.6F, 1.6F);

            Vec3d push;
            LivingEntity owner = this.isida.getOwner();
            if (this.playTicks > 400 && owner != null) {
                push = owner.getPos().subtract(this.ball.getPos()).normalize().multiply(0.45).add(0.0, 0.25, 0.0);
                this.isida.sayRaw("Лови, подданная! ...Ладно, играй сама.");
                this.playTicks = 500;
            } else {
                double angle = this.isida.getRandom().nextDouble() * Math.PI * 2.0;
                push = new Vec3d(Math.cos(angle) * 0.35, 0.3, Math.sin(angle) * 0.35);
            }
            this.ball.setVelocity(push);
            this.ball.velocityModified = true;
        }
    }

        // ---------------------------------------------------------------- Дом

    /** Запоминает дом: крыша, кровать и хотя бы две вещи из: печка, верстак, сундук. */
    private void rememberHome() {
        World world = this.getWorld();
        BlockPos center = this.getBlockPos();
        if (world.isSkyVisible(center)) {
            return;
        }
        boolean bed = false;
        boolean furnace = false;
        boolean table = false;
        boolean chest = false;
        for (BlockPos p : BlockPos.iterate(center.add(-8, -2, -8), center.add(8, 3, 8))) {
            BlockState state = world.getBlockState(p);
            if (state.getBlock() instanceof BedBlock) {
                bed = true;
            } else if (state.getBlock() instanceof AbstractFurnaceBlock) {
                furnace = true;
            } else if (state.getBlock() instanceof CraftingTableBlock) {
                table = true;
            } else if (state.getBlock() instanceof ChestBlock) {
                chest = true;
            }
        }
        int extras = (furnace ? 1 : 0) + (table ? 1 : 0) + (chest ? 1 : 0);
        if (bed && extras >= 2) {
            this.homePos = center.toImmutable();
        }
    }

    /** Если потерялась, идёт домой и ждёт хозяйку там. */
    static class GoHomeGoal extends Goal {
        private final IsidaEntity isida;
        private int recalc;

        GoHomeGoal(IsidaEntity isida) {
            this.isida = isida;
            this.setControls(EnumSet.of(Goal.Control.MOVE, Goal.Control.LOOK));
        }

        private boolean farFromHome() {
            BlockPos h = this.isida.homePos;
            return h != null && this.isida.squaredDistanceTo(Vec3d.ofCenter(h)) > 16.0;
        }

        @Override
        public boolean canStart() {
            IsidaEntity i = this.isida;
            return !i.left && !i.isSitting() && !i.isSleeping() && i.getTarget() == null
                && IsidaJobs.current(i) == 0 && i.lostTicks >= 600 && this.farFromHome();
        }

        @Override
        public boolean shouldContinue() {
            IsidaEntity i = this.isida;
            return !i.left && !i.isSitting() && i.lostTicks >= 600 && this.farFromHome();
        }

        @Override
        public void start() {
            this.recalc = 0;
            this.isida.sayRaw("Я потерялась... Пойду домой, там хотя бы кровать есть.");
        }

        @Override
        public void stop() {
            this.isida.getNavigation().stop();
            if (this.isida.homePos != null && !this.farFromHome() && this.isida.lostTicks >= 600) {
                this.isida.sayRaw("Дома. Подожду тебя здесь. Не задерживайся!");
            }
        }

        @Override
        public void tick() {
            if (--this.recalc > 0) {
                return;
            }
            this.recalc = 40;
            BlockPos h = this.isida.homePos;
            this.isida.getNavigation().startMovingTo(h.getX() + 0.5, h.getY(), h.getZ() + 0.5, 1.2);
        }
    }


        // ---------------------------------------------------------------- Помощь хозяйке

    /** Хозяйка рубит дерево, копает руду или рыбачит (вызывается из IsidaHelp). */
    public void noteOwnerWork(int job) {
        this.ownerWorkKind = job;
        this.ownerLastWork = this.getWorld().getTime();
    }

    private int lootCount() {
        net.minecraft.inventory.SimpleInventory inv = this.getIsidaInventory();
        int total = 0;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (IsidaJobs.isLoot(stack)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private void helpTick(long now) {
        if (this.left || this.isSleeping()) {
            return;
        }
        LivingEntity owner = this.getOwner();
        if (!(owner instanceof ServerPlayerEntity player)) {
            return;
        }
        if (player.fishHook != null) {
            this.noteOwnerWork(IsidaJobs.FISH);
        }
        boolean ownerWorking = now - this.ownerLastWork < 600L;
        int active = IsidaJobs.current(this);

        if (this.delivering) {
            this.deliverTick(player, now);
            return;
        }

        if (this.helpJob != 0) {
            if (active != this.helpJob) {
                // Задание закончилось само (нет целей, полные карманы).
                this.helpJob = 0;
                this.startDelivery(now, null);
            } else if (!ownerWorking) {
                IsidaJobs.stop(this);
                this.getNavigation().stop();
                this.helpJob = 0;
                this.startDelivery(now, STOP_LINES[this.random.nextInt(STOP_LINES.length)]);
            }
            return;
        }

        if (!ownerWorking || active != 0 || now < this.helpOfferAfter || this.friendship <= 20
            || this.isSitting() || this.getTarget() != null || this.grudgeSlaps > 0
            || this.squaredDistanceTo(player) > 1024.0) {
            return;
        }
        this.helpOfferAfter = now + 2400L;
        int job = this.ownerWorkKind;
        if (IsidaJobs.startQuietly(this, job)) {
            this.helpJob = job;
            String line;
            if (this.random.nextInt(3) == 0) {
                line = OFFER_GENERIC_LINE;
            } else if (job == IsidaJobs.CHOP) {
                line = OFFER_CHOP_LINE;
            } else if (job == IsidaJobs.MINE) {
                line = OFFER_MINE_LINE;
            } else {
                line = OFFER_FISH_LINE;
            }
            this.sayRaw(line);
        } else {
            this.sayRaw("Я бы помогла, но у меня нет нужного инструмента. Положи его в мои ячейки или кликни им по мне.");
        }
    }

    private void startDelivery(long now, String stopLine) {
        if (stopLine != null) {
            this.sayRaw(stopLine);
        }
        if (this.lootCount() > 0) {
            this.delivering = true;
            this.deliverUntil = now + 3000L;
        }
    }

    private void deliverTick(ServerPlayerEntity player, long now) {
        if (now > this.deliverUntil || this.lootCount() <= 0 || !player.isAlive()) {
            this.delivering = false;
            return;
        }
        if (this.squaredDistanceTo(player) <= 5.0) {
            this.getNavigation().stop();
            this.giveLootTo(player);
            this.delivering = false;
            return;
        }
        this.getNavigation().startMovingTo(player, 1.2);
    }

    private void giveLootTo(ServerPlayerEntity player) {
        net.minecraft.inventory.SimpleInventory inv = this.getIsidaInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (!IsidaJobs.isLoot(stack)) {
                continue;
            }
            inv.setStack(i, ItemStack.EMPTY);
            ItemEntity item = this.dropStack(stack);
            if (item != null) {
                Vec3d push = player.getPos().subtract(item.getPos()).normalize().multiply(0.2).add(0.0, 0.15, 0.0);
                item.setVelocity(push);
                item.velocityModified = true;
            }
        }
        this.swingHand(Hand.MAIN_HAND);
        this.addFriendship(2);
        this.sayRaw(GIVE_LINES[this.random.nextInt(GIVE_LINES.length)]);
    }

        // ---------------------------------------------------------------- Живость

    private int idleTaps = 0;
    private long idleToggleAt = 0L;
    private long nextIdleCrouch = -1L;
    private long flowerAfter = 0L;
    private boolean mimicking = false;
    private boolean ownerWasJumping = false;

    private static final String[] SNIFF_GENERIC = {
        "Цветочек! Красиво. Почти как я.",
        "О, цветы! Понюхаю... Ап-чхи! Королевам можно чихать.",
        "Смотри, цветочек! Я не буду его рвать. Пока."
    };

    private String flowerLine(BlockState state) {
        if (state.isOf(Blocks.POPPY)) {
            return "Мак! Красный, как мои мысли о рыбе.";
        }
        if (state.isOf(Blocks.DANDELION)) {
            return "Одуванчик! Дуть или не дуть? Вот в чём вопрос.";
        }
        if (state.isOf(Blocks.BLUE_ORCHID)) {
            return "Голубая орхидея! Редкая. Как и я.";
        }
        if (state.isOf(Blocks.ALLIUM)) {
            return "Аллиум! Шарик на палочке. Совсем как мой шарик.";
        }
        if (state.isOf(Blocks.AZURE_BLUET)) {
            return "Какие маленькие белые цветочки. Милота.";
        }
        if (state.isOf(Blocks.OXEYE_DAISY)) {
            return "Ромашка! Любит, не любит... Конечно, любит.";
        }
        if (state.isOf(Blocks.CORNFLOWER)) {
            return "Василёк! Синий, как небо. Небо я не боюсь.";
        }
        if (state.isOf(Blocks.LILY_OF_THE_VALLEY)) {
            return "Ландыш! Пахнет весной. И немного ядом, кажется.";
        }
        if (state.isOf(Blocks.SUNFLOWER)) {
            return "Подсолнух! Он тоже всегда смотрит на солнце. Мы родственные души.";
        }
        if (state.isOf(Blocks.LILAC)) {
            return "Сирень! Мур... вот это аромат.";
        }
        if (state.isOf(Blocks.ROSE_BUSH)) {
            return "Розы! Подходят королеве. Только колючки убери.";
        }
        if (state.isOf(Blocks.PEONY)) {
            return "Пион! Пышный. Почти как мой хвост.";
        }
        if (state.isOf(Blocks.WITHER_ROSE)) {
            return "Иссохшая роза... Мрачно. Но мне нравится. Не трогай её!";
        }
        if (state.isOf(Blocks.RED_TULIP) || state.isOf(Blocks.ORANGE_TULIP)
            || state.isOf(Blocks.WHITE_TULIP) || state.isOf(Blocks.PINK_TULIP)) {
            return "Тюльпан! Весна, мур.";
        }
        return SNIFF_GENERIC[this.random.nextInt(SNIFF_GENERIC.length)];
    }

    /** Присед на месте, повтор за хозяйкой, подпрыжки, реакция на цветы и костёр. */
    private void aliveTick(long now) {
        if (this.left || this.isSitting() || this.isSleeping() || this.getTarget() != null
            || IsidaJobs.current(this) != 0 || this.grudgeSlaps > 0 || this.kneelDeadline >= 0L
            || now < this.fearUntil) {
            return;
        }
        LivingEntity owner = this.getOwner();
        if (!(owner instanceof ServerPlayerEntity player)) {
            return;
        }
        if (!player.isAlive()) {
            return;
        }
        double distSq = this.squaredDistanceTo(player);

        // Быстрые приседания (idleTaps штук).
        if (this.idleTaps > 0) {
            if (now >= this.idleToggleAt) {
                if (this.crouching) {
                    this.stopCrouch();
                    this.idleTaps--;
                } else {
                    this.startCrouch();
                }
                this.idleToggleAt = now + 5L;
            }
            return;
        }

        // Повторяет за хозяйкой: присела ты, присела и она.
        boolean ownerSneaking = player.isSneaking() && distSq < 36.0;
        if (ownerSneaking && !this.crouching) {
            this.mimicking = true;
            this.startCrouch();
        } else if (!ownerSneaking && this.mimicking) {
            this.mimicking = false;
            this.stopCrouch();
        }

        // Подпрыгивает, когда хозяйка прыгает рядом.
        boolean airborne = !player.isOnGround() && !player.isTouchingWater() && player.fallDistance == 0.0F;
        if (airborne && !this.ownerWasJumping && distSq < 36.0 && this.isOnGround()
            && this.random.nextInt(3) == 0) {
            this.jump();
        }
        this.ownerWasJumping = airborne;

        if (this.mimicking) {
            return;
        }

        // Редкие приседания, когда стоит спокойно.
        if (this.nextIdleCrouch < 0L) {
            this.nextIdleCrouch = now + 200L + this.random.nextInt(600);
        } else if (now >= this.nextIdleCrouch && this.getNavigation().isIdle() && !this.crouching) {
            this.idleTaps = 1 + this.random.nextInt(3);
            this.idleToggleAt = now;
            this.nextIdleCrouch = now + 300L + this.random.nextInt(900);
        }

        // Цветы и костёр поблизости.
        if (this.age % 60 == 0 && distSq < 256.0) {
            this.scanScenery(now);
        }
    }

    private void scanScenery(long now) {
        if (now < this.flowerAfter) {
            return;
        }
        World world = this.getWorld();
        BlockPos center = this.getBlockPos();
        BlockPos flower = null;
        BlockState flowerState = null;
        double bestDist = Double.MAX_VALUE;
        boolean campfire = false;
        for (BlockPos p : BlockPos.iterate(center.add(-6, -2, -6), center.add(6, 2, 6))) {
            BlockState state = world.getBlockState(p);
            if (state.isIn(BlockTags.FLOWERS)) {
                double d = p.getSquaredDistance(center);
                if (d < bestDist) {
                    bestDist = d;
                    flower = p.toImmutable();
                    flowerState = state;
                }
            } else if (state.isIn(BlockTags.CAMPFIRES)) {
                campfire = true;
            }
        }

        String line = null;
        if (flower != null) {
            this.getLookControl().lookAt(Vec3d.ofCenter(flower));
            line = this.flowerLine(flowerState);
        } else if (campfire) {
            line = "Костёр! Мур... Тепло. Давай посидим рядом?";
        }
        if (line == null) {
            return;
        }
        this.flowerAfter = now + 6000L;
        this.sayRaw(line);
        this.idleTaps = 2;
        this.idleToggleAt = now;
    }

        // ---------------------------------------------------------------- Ставит блоки под себя

    private long pillarSayAfter = 0L;

    private static boolean isPlaceable(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof net.minecraft.item.BlockItem)) {
            return false;
        }
        return stack.isOf(Items.COBBLESTONE) || stack.isOf(Items.DIRT) || stack.isOf(Items.STONE)
            || stack.isOf(Items.COBBLED_DEEPSLATE) || stack.isOf(Items.NETHERRACK)
            || stack.isIn(ItemTags.PLANKS) || stack.isIn(ItemTags.LOGS);
    }

    private boolean hasPlaceableBlock() {
        net.minecraft.inventory.SimpleInventory inv = this.getIsidaInventory();
        for (int i = 0; i < inv.size(); i++) {
            if (isPlaceable(inv.getStack(i))) {
                return true;
            }
        }
        return false;
    }

    private boolean placeBlockAt(BlockPos pos) {
        net.minecraft.inventory.SimpleInventory inv = this.getIsidaInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (!isPlaceable(stack)) {
                continue;
            }
            net.minecraft.block.Block block = ((net.minecraft.item.BlockItem) stack.getItem()).getBlock();
            this.getWorld().setBlockState(pos, block.getDefaultState());
            stack.decrement(1);
            if (stack.isEmpty()) {
                inv.setStack(i, ItemStack.EMPTY);
            }
            inv.markDirty();
            this.playSound(SoundEvents.BLOCK_STONE_PLACE, 1.0F, 1.0F);
            this.swingHand(Hand.MAIN_HAND);
            return true;
        }
        return false;
    }

    /** Хозяйка высоко, пройти нельзя: прыгает и ставит блок под себя, пока не поднимется. */
    static class PillarUpGoal extends Goal {
        private final IsidaEntity isida;
        private int groundY;
        private int cooldown;
        private int totalTicks;

        PillarUpGoal(IsidaEntity isida) {
            this.isida = isida;
            this.setControls(EnumSet.of(Goal.Control.MOVE, Goal.Control.JUMP, Goal.Control.LOOK));
        }

        @Override
        public boolean canStart() {
            IsidaEntity i = this.isida;
            if (i.left || i.isSitting() || i.isSleeping() || i.getTarget() != null
                || IsidaJobs.current(i) != 0 || !i.isOnGround() || i.age % 20 != 0) {
                return false;
            }
            LivingEntity o = i.getOwner();
            if (o == null || o.getWorld() != i.getWorld()) {
                return false;
            }
            double dy = o.getY() - i.getY();
            double dx = o.getX() - i.getX();
            double dz = o.getZ() - i.getZ();
            if (dy < 2.5 || dx * dx + dz * dz > 36.0) {
                return false;
            }
            var path = i.getNavigation().findPathTo(o, 1);
            if (path != null && path.reachesTarget()) {
                return false;
            }
            long now = i.getWorld().getTime();
            if (!i.hasPlaceableBlock()) {
                if (now >= i.pillarSayAfter) {
                    i.pillarSayAfter = now + 2400L;
                    i.sayRaw("Я бы к тебе поднялась, но у меня нет блоков. Положи булыжник или доски в мои ячейки.");
                }
                return false;
            }
            if (now >= i.pillarSayAfter) {
                i.pillarSayAfter = now + 1200L;
                i.sayRaw("Подожди! Сейчас построю себе лестницу. Королевы не лазают, они возвышаются.");
            }
            return true;
        }

        @Override
        public boolean shouldContinue() {
            LivingEntity o = this.isida.getOwner();
            return this.totalTicks < 600 && o != null && !this.isida.left
                && o.getY() - this.isida.getY() >= 1.5 && this.isida.hasPlaceableBlock();
        }

        @Override
        public void start() {
            this.totalTicks = 0;
            this.cooldown = 0;
            this.groundY = this.isida.getBlockPos().getY();
        }

        @Override
        public void stop() {
            this.isida.getNavigation().stop();
        }

        @Override
        public void tick() {
            IsidaEntity i = this.isida;
            this.totalTicks++;
            LivingEntity o = i.getOwner();
            if (o == null) {
                return;
            }
            i.getLookControl().lookAt(o, 30.0F, 30.0F);

            double dx = o.getX() - i.getX();
            double dz = o.getZ() - i.getZ();
            if (dx * dx + dz * dz > 2.25) {
                i.getMoveControl().moveTo(o.getX(), i.getY(), o.getZ(), 0.8);
            }

            if (i.isOnGround()) {
                this.groundY = i.getBlockPos().getY();
                if (--this.cooldown <= 0) {
                    i.jump();
                    this.cooldown = 6;
                }
            } else if (i.getBlockPos().getY() > this.groundY && i.getVelocity().y < 0.2) {
                BlockPos below = i.getBlockPos().down();
                BlockState state = i.getWorld().getBlockState(below);
                if (state.isAir() || state.isReplaceable()) {
                    i.placeBlockAt(below);
                }
            }
        }
    }

        // ---------------------------------------------------------------- Спасение вверх и мосты

    private long escapeAfter = 0L;
    private long bridgeSayAfter = 0L;

    private int mobsNear(double radius) {
        Box area = this.getBoundingBox().expand(radius);
        return this.getWorld().getEntitiesByClass(HostileEntity.class, area,
            e -> !(e instanceof CreeperEntity)).size();
    }

    /** Много монстров или она ранена: строит столбик на 3 блока, ждёт наверху, потом спускается и забирает блоки. */
    static class EscapeUpGoal extends Goal {
        private final IsidaEntity isida;
        private final java.util.ArrayList<BlockPos> placed = new java.util.ArrayList<>();
        private int phase;
        private int ticks;
        private int cooldown;
        private int baseY;
        private int groundY;
        private int calmTicks;

        EscapeUpGoal(IsidaEntity isida) {
            this.isida = isida;
            this.setControls(EnumSet.of(Goal.Control.MOVE, Goal.Control.JUMP, Goal.Control.LOOK));
        }

        @Override
        public boolean canStart() {
            IsidaEntity i = this.isida;
            if (i.left || i.isSitting() || i.isSleeping() || !i.isOnGround() || i.age % 10 != 0) {
                return false;
            }
            if (i.getWorld().getTime() < i.escapeAfter || !i.hasPlaceableBlock()) {
                return false;
            }
            int near = i.mobsNear(6.0);
            boolean weak = i.getHealth() < i.getMaxHealth() * 0.5F;
            return near >= 3 || (near >= 1 && weak);
        }

        @Override
        public boolean shouldContinue() {
            return this.phase != 0 && this.ticks < 1500 && !this.isida.left;
        }

        @Override
        public void start() {
            this.phase = 1;
            this.ticks = 0;
            this.cooldown = 0;
            this.calmTicks = 0;
            this.placed.clear();
            this.baseY = this.isida.getBlockPos().getY();
            this.groundY = this.baseY;
            this.isida.getNavigation().stop();
            this.isida.sayRaw("Ааа, монстры! Нет уж, я наверх!");
        }

        @Override
        public void stop() {
            IsidaEntity i = this.isida;
            World world = i.getWorld();
            // Забирает свои блоки обратно, сверху вниз.
            for (int k = this.placed.size() - 1; k >= 0; k--) {
                BlockPos p = this.placed.get(k);
                BlockState state = world.getBlockState(p);
                ItemStack back = new ItemStack(state.getBlock().asItem());
                if (isPlaceable(back)) {
                    world.breakBlock(p, false);
                    i.getIsidaInventory().addStack(back);
                }
            }
            this.placed.clear();
            this.phase = 0;
            i.escapeAfter = i.getWorld().getTime() + 600L;
            i.getNavigation().stop();
        }

        @Override
        public void tick() {
            IsidaEntity i = this.isida;
            this.ticks++;

            if (this.phase == 1) {
                if (this.placed.size() >= 3) {
                    this.phase = 2;
                    this.calmTicks = 0;
                    i.sayRaw("Ха! Теперь достаньте меня, если сможете!");
                    return;
                }
                if (!i.hasPlaceableBlock()) {
                    this.ticks = 9999;
                    return;
                }
                if (i.isOnGround()) {
                    this.groundY = i.getBlockPos().getY();
                    if (--this.cooldown <= 0) {
                        i.jump();
                        this.cooldown = 6;
                    }
                } else if (i.getBlockPos().getY() > this.groundY && i.getVelocity().y < 0.2) {
                    BlockPos below = i.getBlockPos().down();
                    BlockState state = i.getWorld().getBlockState(below);
                    if ((state.isAir() || state.isReplaceable()) && i.placeBlockAt(below)) {
                        this.placed.add(below);
                    }
                }
                return;
            }

            if (this.phase == 2) {
                i.getNavigation().stop();
                if (this.ticks % 20 == 0) {
                    this.calmTicks = i.mobsNear(8.0) == 0 ? this.calmTicks + 20 : 0;
                }
                if (this.calmTicks >= 120 || this.ticks > 1200) {
                    this.phase = 3;
                    this.ticks = 1200;
                }
                return;
            }

            // Фаза 3: спускается к хозяйке.
            if (i.isOnGround() && i.getBlockPos().getY() <= this.baseY) {
                this.phase = 0;
                return;
            }
            if (this.ticks % 20 == 0) {
                LivingEntity o = i.getOwner();
                if (o != null) {
                    i.getNavigation().startMovingTo(o, 1.0);
                } else {
                    i.getNavigation().startMovingTo(i.getX() + 3.0, this.baseY, i.getZ(), 1.0);
                }
            }
        }
    }

    /** Хозяйка за ямой, обрывом или водой на том же уровне: строит мост из блоков. */
    static class BridgeGoal extends Goal {
        private final IsidaEntity isida;
        private int ticks;
        private int cooldown;
        private int built;
        private boolean done;

        BridgeGoal(IsidaEntity isida) {
            this.isida = isida;
            this.setControls(EnumSet.of(Goal.Control.MOVE, Goal.Control.LOOK));
        }

        private static net.minecraft.util.math.Direction dirTo(IsidaEntity i, LivingEntity o) {
            double dx = o.getX() - i.getX();
            double dz = o.getZ() - i.getZ();
            if (Math.abs(dx) > Math.abs(dz)) {
                return dx > 0 ? net.minecraft.util.math.Direction.EAST : net.minecraft.util.math.Direction.WEST;
            }
            return dz > 0 ? net.minecraft.util.math.Direction.SOUTH : net.minecraft.util.math.Direction.NORTH;
        }

        @Override
        public boolean canStart() {
            IsidaEntity i = this.isida;
            if (i.left || i.isSitting() || i.isSleeping() || i.getTarget() != null
                || IsidaJobs.current(i) != 0 || !i.isOnGround() || i.age % 20 != 10) {
                return false;
            }
            LivingEntity o = i.getOwner();
            if (o == null || o.getWorld() != i.getWorld()) {
                return false;
            }
            double dx = o.getX() - i.getX();
            double dz = o.getZ() - i.getZ();
            double distSq = dx * dx + dz * dz;
            if (distSq < 25.0 || distSq > 576.0 || Math.abs(o.getY() - i.getY()) > 2.5) {
                return false;
            }
            var path = i.getNavigation().findPathTo(o, 1);
            if (path != null && path.reachesTarget()) {
                return false;
            }
            BlockPos ahead = i.getBlockPos().down().offset(dirTo(i, o));
            BlockState state = i.getWorld().getBlockState(ahead);
            if (!(state.isAir() || state.isReplaceable())) {
                return false;
            }
            long now = i.getWorld().getTime();
            if (!i.hasPlaceableBlock()) {
                if (now >= i.bridgeSayAfter) {
                    i.bridgeSayAfter = now + 2400L;
                    i.sayRaw("Я бы построила мост, но блоков нет. Положи булыжник или доски в мои ячейки.");
                }
                return false;
            }
            if (now >= i.bridgeSayAfter) {
                i.bridgeSayAfter = now + 1200L;
                i.sayRaw("Мост так мост! Королевы не мочат лапки.");
            }
            return true;
        }

        @Override
        public boolean shouldContinue() {
            return !this.done && this.ticks < 900 && this.built < 40 && !this.isida.left;
        }

        @Override
        public void start() {
            this.ticks = 0;
            this.cooldown = 0;
            this.built = 0;
            this.done = false;
        }

        @Override
        public void stop() {
            this.isida.getNavigation().stop();
        }

        @Override
        public void tick() {
            IsidaEntity i = this.isida;
            this.ticks++;
            LivingEntity o = i.getOwner();
            if (o == null) {
                this.done = true;
                return;
            }
            i.getLookControl().lookAt(o, 30.0F, 30.0F);
            if (--this.cooldown > 0) {
                return;
            }
            this.cooldown = 6;

            if (this.ticks % 18 == 0) {
                var path = i.getNavigation().findPathTo(o, 1);
                if (path != null && path.reachesTarget()) {
                    this.done = true;
                    return;
                }
            }
            double dx = o.getX() - i.getX();
            double dz = o.getZ() - i.getZ();
            if (dx * dx + dz * dz < 4.0) {
                this.done = true;
                return;
            }

            BlockPos ahead = i.getBlockPos().down().offset(dirTo(i, o));
            BlockState state = i.getWorld().getBlockState(ahead);
            if (state.isAir() || state.isReplaceable()) {
                if (i.placeBlockAt(ahead)) {
                    this.built++;
                } else {
                    this.done = true;
                    i.sayRaw("Блоки кончились... Дальше без меня.");
                    return;
                }
            }
            i.getMoveControl().moveTo(ahead.getX() + 0.5, ahead.getY() + 1.0, ahead.getZ() + 0.5, 1.0);
        }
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
        long now = this.getWorld().getTime();

        if (t % 10 == 0) {
            this.updateEmotion(now);
        }

        // Пока ей страшно, она держится присевшей.
        if (this.crouching) {
            this.setSneaking(true);
            this.setPose(EntityPose.CROUCHING);
        }

                // Потерялась ли: хозяйка далеко или в другом мире.
        if (t % 20 == 10) {
            LivingEntity lostOwner = this.getOwner();
            if (lostOwner != null && (lostOwner.getWorld() != this.getWorld()
                || this.squaredDistanceTo(lostOwner) > 2304.0)) {
                this.lostTicks += 20;
            } else {
                this.lostTicks = 0;
            }
        }
        if (t % 400 == 200 && !this.left) {
            this.rememberHome();
        }
        
        // Криперы её боятся и убегают.
        if (t % 20 == 0) {
            this.aggroNearbyMobs();
        }

        // Мокрая: жалуется (не чаще раза в 30 секунд).
        if (t % 20 == 10 && this.isTouchingWater() && now - this.lastWetTalk > 600L) {
            this.lastWetTalk = now;
            this.sayRaw(WET_LINES[this.random.nextInt(WET_LINES.length)]);
        }

        // Помощь хозяйке: сама идёт рубить/копать/рыбачить и приносит добычу.
        if (t % 20 == 5) {
            this.helpTick(now);
        }

        if (t % 2 == 0) {
            this.aliveTick(now);
        }

        // Следит за хозяйкой: встреча, урон, смерть, коты, сон.
        if (t % 4 == 0) {
            this.watchOwner(now);
        }
        IsidaSkills.tick(this);
        // Страхи: гроза, темнота, фантомы, Хранитель, редко жители.
        if (t % 40 == 20) {
            this.checkFear(now);
        }

        // Радость от деревень и построек.
        if (t % 100 == 70) {
            this.checkDiscovery(now);
        }

        // Случайные фразы раз в 10-15 минут.
        if (t % 100 == 50) {
            this.ambientChatter(now);
        }

        // «Навести порядок» дома примерно раз в час.
        if (t % 200 == 100) {
            this.houseWreck(now);
        }

               // Голод: -1 примерно каждые 20 секунд.
        if (t % 400 == 0 && this.hunger > 0) {
            this.hunger--;
            if (this.hunger == 30) {
                this.sayRaw("Ты моя любимая хозяйка! Где рыба?");
                this.foodRequestTime = now;
            } else if (this.hunger == 10) {
                this.sayRaw("Принеси мне рыбу. И желательно на золотом подносе.");
            } else if (this.hunger == 0) {
                this.say(IsidaTalk.Topic.STARVING, true);
                this.addFriendship(-3);
            }
        }

        // Просила еду, но её не покормили.
        if (this.foodRequestTime >= 0L && now - this.foodRequestTime > 2400L) {
            this.foodRequestTime = -1L;
            this.sayRaw("Мяу? Это был приказ, а не просьба!");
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
    }

    private void aggroNearbyMobs() {
        Box area = this.getBoundingBox().expand(16.0);
        for (HostileEntity mob : this.getWorld().getEntitiesByClass(HostileEntity.class, area, e -> true)) {
            if (mob instanceof CreeperEntity creeper) {
                this.scareCreeper(creeper);
            }
        }
    }

    private void scareCreeper(CreeperEntity creeper) {
        if (creeper.getTarget() == this) {
            creeper.setTarget(null);
        }
        if (this.squaredDistanceTo(creeper) > 64.0) {
            return;
        }
        Vec3d away = creeper.getPos().subtract(this.getPos()).normalize().multiply(8.0);
        creeper.getNavigation().startMovingTo(
            creeper.getX() + away.x, creeper.getY(), creeper.getZ() + away.z, 1.3);
    }

    // ---------------------------------------------------------------- Страхи

    private void startCrouch() {
        this.crouching = true;
        this.setSneaking(true);
        this.setPose(EntityPose.CROUCHING);
    }

    private void stopCrouch() {
        if (!this.crouching) {
            return;
        }
        this.crouching = false;
        this.setSneaking(false);
        this.setPose(EntityPose.STANDING);
    }

    private int detectFear(World world) {
        BlockPos pos = this.getBlockPos();
        Box area = this.getBoundingBox().expand(16.0);
        if (!world.getEntitiesByClass(WardenEntity.class, area, e -> true).isEmpty()) {
            return FEAR_WARDEN;
        }
        if (!world.getEntitiesByClass(PhantomEntity.class, area, e -> true).isEmpty()) {
            return FEAR_PHANTOM;
        }
        if (world.isThundering() && world.isSkyVisible(pos)) {
            return FEAR_THUNDER;
        }
        if (world.getLightLevel(LightType.BLOCK, pos) <= 1 && world.getLightLevel(LightType.SKY, pos) <= 1) {
            return FEAR_DARK;
        }
        return 0;
    }

    /** Жителей она пугается редко: шанс небольшой, и не чаще раза в 10 минут. */
    private boolean scaredByVillager() {
        Box area = this.getBoundingBox().expand(6.0);
        for (VillagerEntity villager : this.getWorld().getEntitiesByClass(VillagerEntity.class, area, e -> true)) {
            if (this.canSee(villager) && this.random.nextInt(40) == 0) {
                return true;
            }
        }
        return false;
    }

    private void checkFear(long now) {
        if (this.isSleeping()) {
            this.stopCrouch();
            return;
        }
        if (this.isSitting()) {
            this.stopCrouch();
            return;
        }
        World world = this.getWorld();
        int fear = this.detectFear(world);
        boolean villagerFear = false;
        if (fear == 0 && now >= this.villagerFearAfter && this.scaredByVillager()) {
            fear = FEAR_VILLAGER;
            villagerFear = true;
            this.villagerFearAfter = now + 12000L;
        }

        if (fear != 0) {
            this.fearUntil = now + 100L;
            this.startCrouch();
            if (villagerFear || now >= this.fearLineAfter) {
                if (!villagerFear) {
                    this.fearLineAfter = now + 3600L;
                }
                String[] lines;
                if (fear == FEAR_WARDEN) {
                    lines = WARDEN_LINES;
                } else if (fear == FEAR_PHANTOM) {
                    lines = PHANTOM_LINES;
                } else if (fear == FEAR_THUNDER) {
                    lines = THUNDER_LINES;
                } else if (fear == FEAR_DARK) {
                    lines = DARK_LINES;
                } else {
                    lines = VILLAGER_LINES;
                }
                this.sayRaw(lines[this.random.nextInt(lines.length)]);
            }
        } else if (now >= this.fearUntil && this.idleTaps == 0 && !this.mimicking) {
            this.stopCrouch();
        }
    }

    // ---------------------------------------------------------------- Радость от находок

    private void checkDiscovery(long now) {
        if (now < this.joyAfter) {
            return;
        }
        LivingEntity owner = this.getOwner();
        if (!(owner instanceof ServerPlayerEntity player)) {
            return;
        }
        if (!player.isAlive() || this.squaredDistanceTo(player) > 576.0) {
            return;
        }
        if (!(this.getWorld() instanceof ServerWorld serverWorld)) {
            return;
        }
        BlockPos pos = this.getBlockPos();
        if (this.lastJoyPos != null && this.lastJoyPos.getSquaredDistance(pos) < 9216.0) {
            return;
        }

        String[] lines = null;
        var accessor = serverWorld.getStructureAccessor();
        if (accessor.getStructureContaining(pos, StructureTags.VILLAGE).hasChildren()) {
            lines = VILLAGE_LINES;
        } else if (accessor.getStructureContaining(pos, StructureTags.SHIPWRECK).hasChildren()) {
            lines = SHIPWRECK_LINES;
        } else if (accessor.getStructureContaining(pos, StructureTags.RUINED_PORTAL).hasChildren()) {
            lines = PORTAL_LINES;
        } else {
            Box area = this.getBoundingBox().expand(20.0);
            if (serverWorld.getEntitiesByClass(VillagerEntity.class, area, e -> true).size() >= 3) {
                lines = VILLAGE_LINES;
            }
        }
        if (lines == null) {
            return;
        }

        this.joyAfter = now + 6000L;
        this.lastJoyPos = pos;
        this.stopCrouch();
        this.sayRaw(lines[this.random.nextInt(lines.length)]);
        this.jump();
        this.playSound(SoundEvents.ENTITY_CAT_PURR, 1.0F, 1.0F);
        serverWorld.spawnParticles(ParticleTypes.HAPPY_VILLAGER,
            this.getX(), this.getBodyY(0.8), this.getZ(), 12, 0.4, 0.6, 0.4, 0.05);
    }

    // ---------------------------------------------------------------- «Навести порядок» дома

    private long wreckDelay() {
        return 60000L + this.random.nextInt(24001);
    }

    private static boolean isHomeBlock(BlockState state) {
        return state.getBlock() instanceof BedBlock
            || state.getBlock() instanceof ChestBlock
            || state.getBlock() instanceof CraftingTableBlock
            || state.getBlock() instanceof FlowerPotBlock
            || state.getBlock() instanceof CarpetBlock
            || state.getBlock() instanceof AbstractBannerBlock
            || state.getBlock() instanceof CandleBlock
            || state.getBlock() instanceof LanternBlock
            || state.isOf(Blocks.BOOKSHELF);
    }

    /** Что она может «переставить»: мелкая мебель и декор. Кровати и сундуки не трогает. */
    private static boolean isWreckable(BlockState state) {
        return state.getBlock() instanceof CraftingTableBlock
            || state.getBlock() instanceof FlowerPotBlock
            || state.getBlock() instanceof CarpetBlock
            || state.getBlock() instanceof AbstractBannerBlock
            || state.getBlock() instanceof CandleBlock
            || state.getBlock() instanceof LanternBlock
            || state.getBlock() instanceof TorchBlock
            || state.isOf(Blocks.BOOKSHELF);
    }

    private void houseWreck(long now) {
        if (this.nextWreck < 0L) {
            this.nextWreck = now + this.wreckDelay();
            return;
        }
        if (now < this.nextWreck || this.isSitting()) {
            return;
        }
        World world = this.getWorld();
        if (!world.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)) {
            this.nextWreck = now + this.wreckDelay();
            return;
        }
        // Только дома: над головой крыша.
        if (world.isSkyVisible(this.getBlockPos())) {
            this.nextWreck = now + 3600L;
            return;
        }

        BlockPos center = this.getBlockPos();
        boolean home = false;
        ArrayList<BlockPos> targets = new ArrayList<>();
        for (BlockPos p : BlockPos.iterate(center.add(-6, -2, -6), center.add(6, 3, 6))) {
            BlockState state = world.getBlockState(p);
            if (isHomeBlock(state)) {
                home = true;
            }
            if (isWreckable(state)) {
                targets.add(p.toImmutable());
            }
        }
        // Нет мебели рядом (например, пещера): значит, не дома.
        if (!home || targets.isEmpty()) {
            this.nextWreck = now + 3600L;
            return;
        }

        this.sayRaw(HOUSE_LINE);
        this.swingHand(Hand.MAIN_HAND);
        this.playSound(SoundEvents.ENTITY_CAT_HISS, 1.0F, 1.0F);
        int count = 1 + this.random.nextInt(3);
        for (int i = 0; i < count && !targets.isEmpty(); i++) {
            BlockPos pos = targets.remove(this.random.nextInt(targets.size()));
            world.breakBlock(pos, true, this);
        }
        this.nextWreck = now + this.wreckDelay();
    }

    // ---------------------------------------------------------------- Слежка за хозяйкой

    private void watchOwner(long now) {
        LivingEntity owner = this.getOwner();
        if (!(owner instanceof ServerPlayerEntity player)) {
            return;
        }

        // Смерть хозяйки.
        boolean alive = player.isAlive();
        if (this.ownerWasAlive && !alive) {
            this.sayRaw(OWNER_DEATH_LINES[this.random.nextInt(OWNER_DEATH_LINES.length)]);
        }
        this.ownerWasAlive = alive;
        if (!alive) {
            this.lastOwnerHealth = -1.0F;
            this.kneelDeadline = -1L;
            return;
        }

        // Встреча после разлуки (или заход в игру).
        boolean sameWorld = player.getWorld() == this.getWorld();
        double distSq = this.squaredDistanceTo(player);
        if (distSq < 256.0) {
            if (!this.introduced) {
                this.introduced = true;
                this.sayRaw(INTRO_LINES[this.random.nextInt(INTRO_LINES.length)]);
            } else if (this.lastSeenOwner < 0L || now - this.lastSeenOwner > 6000L) {
                this.sayRaw(GREET_LINES[this.random.nextInt(GREET_LINES.length)]);
            }
            this.lastSeenOwner = now;
        }

        // Хозяйка ушла далеко (или в другое измерение): возмущается один раз. Всегда.
        if (distSq > 196.0) {
            if (!this.leaveWarned) {
                this.leaveWarned = true;
                this.addFriendship(-1);
                this.sayRaw(LEAVE_LINES[this.random.nextInt(LEAVE_LINES.length)]);
            }
        } else if (distSq <= 100.0) {
            this.leaveWarned = false;
        }

        // Хозяйка получила урон.
        float health = player.getHealth();
        if (this.lastOwnerHealth >= 0.0F && health < this.lastOwnerHealth - 0.01F
            && now >= this.hurtReactionAfter) {
            this.hurtReactionAfter = now + 400L;
            if (health <= 6.0F) {
                this.sayRaw(OWNER_LOW_HP_LINE);
            } else {
                this.sayRaw(OWNER_HURT_LINES[this.random.nextInt(OWNER_HURT_LINES.length)]);
            }
        }
        this.lastOwnerHealth = health;

        // Хозяйка легла спать.
        boolean sleeping = player.isSleeping();
        if (sleeping && !this.ownerWasSleeping) {
            this.sayRaw(BED_LINE);
        }
        this.ownerWasSleeping = sleeping;

        // «Встань на колени перед королевой!»
        if (this.kneelDeadline >= 0L) {
            if (player.isSneaking()) {
                this.kneelDeadline = -1L;
                this.sayRaw(SERVE_LINE);
            } else if (now > this.kneelDeadline) {
                this.kneelDeadline = -1L;
                this.slap(player, now);
            }
        }

        // Ревность к другим кошкам.
        if (this.age % 12 == 0) {
            this.checkCatLook(player, now);
            this.checkStare(player, now);
        }
    }

    private void checkCatLook(ServerPlayerEntity player, long now) {
        if (now < this.catReactionAfter) {
            return;
        }
        Vec3d look = player.getRotationVec(1.0F);
        Vec3d eye = player.getEyePos();
        Box area = player.getBoundingBox().expand(12.0);
        for (CatEntity cat : this.getWorld().getEntitiesByClass(CatEntity.class, area, e -> true)) {
            Vec3d to = cat.getEyePos().subtract(eye).normalize();
            if (look.dotProduct(to) > 0.985 && player.canSee(cat)) {
                this.catReactionAfter = now + 600L;
                int pick = this.random.nextInt(CAT_LINES.length);
                this.sayRaw(CAT_LINES[pick]);
                if (pick == 1) {
                    this.slap(player, now);
                }
                return;
            }
        }
    }

        /** Если игрок долго смотрит на Исиду, она это комментирует. */
    private void checkStare(ServerPlayerEntity player, long now) {
        Vec3d look = player.getRotationVec(1.0F);
        Vec3d to = this.getEyePos().subtract(player.getEyePos());
        double dist = to.length();
        boolean staring = dist < 6.0 && look.dotProduct(to.normalize()) > 0.985 && player.canSee(this);

        if (!staring) {
            this.stareTicks = Math.max(0, this.stareTicks - 24);
            if (this.stareTicks == 0) {
                this.stareSpoke = false;
                this.stareMinuteSpoke = false;
            }
            return;
        }

        this.stareTicks += 12;
        if (this.stareTicks >= 1200 && !this.stareMinuteSpoke) {
            this.stareMinuteSpoke = true;
            this.sayRaw(STARE_MINUTE_LINE);
        } else if (this.stareTicks >= 160 && !this.stareSpoke && now >= this.stareAfter) {
            this.stareSpoke = true;
            this.stareAfter = now + 1200L;
            this.sayRaw(STARE_LINES[this.random.nextInt(STARE_LINES.length)]);
        }
    }
    
    /** Лёгкий шлепок (полсердечка). Если у хозяйки мало здоровья, не бьёт. */
    private void slap(ServerPlayerEntity player, long now) {
        if (this.left) {
            return;
        }
        this.swingHand(Hand.MAIN_HAND);
        this.hurtReactionAfter = now + 400L;
        if (player.getHealth() > 0.0F) {
            player.damage(this.getDamageSources().mobAttack(this), 1.0F);
        }
    }

    // ---------------------------------------------------------------- Случайные фразы

    private long chatterDelay() {
        return 12000L + this.random.nextInt(6001);
    }

    private void ambientChatter(long now) {
        if (this.nextChatter < 0L) {
            this.nextChatter = now + this.chatterDelay();
            return;
        }
        if (now < this.nextChatter || now - this.lastTalkTime < 160L) {
            return;
        }
        LivingEntity owner = this.getOwner();
        if (!(owner instanceof ServerPlayerEntity player)) {
            return;
        }
        if (!player.isAlive()) {
            return;
        }

        if (this.kneelDeadline < 0L && this.random.nextInt(8) == 0) {
            this.kneelDeadline = now + 200L;
            this.sayRaw("Встань на колени перед королевой!!");
        } else {
            String line = null;
            if (this.random.nextInt(10) < 7) {
                line = this.contextLine(player);
            }
            if (line == null) {
                line = this.randomLine();
            }
            this.sayRaw(line);
        }
        this.nextChatter = now + this.chatterDelay();
    }

    private String contextLine(ServerPlayerEntity player) {
        World world = this.getWorld();
        ArrayList<String> options = new ArrayList<>();
        if (world.isRaining() && world.isSkyVisible(this.getBlockPos())) {
            options.add(RAIN_LINES[this.random.nextInt(RAIN_LINES.length)]);
        }
        String animal = this.animalLine();
        if (animal != null) {
            options.add(animal);
        }
        if (player.isTouchingWater()) {
            options.add(WATER_LINE);
        }
        if (options.isEmpty()) {
            return null;
        }
        return options.get(this.random.nextInt(options.size()));
    }

    /** Случайная фраза из большой кучи; последние 12 сказанных не повторяются. */
    private String randomLine() {
        World world = this.getWorld();
        ArrayList<String> pool = new ArrayList<>();
        Collections.addAll(pool, IDLE_LINES);
        Collections.addAll(pool, MEME_LINES);
        for (int i = 0; i < 3; i++) {
            String old = IsidaTalk.pick(IsidaTalk.Topic.IDLE, this.random);
            if (old != null && !pool.contains(old)) {
                pool.add(old);
            }
        }
        if (world.isDay() && world.isSkyVisible(this.getBlockPos())) {
            pool.add(SUN_LINE);
        }
        if (this.isSitting()) {
            pool.add(MEDITATE_LINE);
        }

        ArrayList<String> fresh = new ArrayList<>(pool);
        if (this.friendship >= 70) {
            Collections.addAll(pool, WARM_LINES);
        }
        if (this.friendship <= 30) {
            Collections.addAll(pool, COLD_LINES);
        }
        fresh.removeAll(this.recentLines);
        if (fresh.isEmpty()) {
            fresh = pool;
            this.recentLines.clear();
        }
        String line = fresh.get(this.random.nextInt(fresh.size()));
        this.recentLines.add(line);
        while (this.recentLines.size() > 12) {
            this.recentLines.remove(0);
        }
        return line;
    }

    private String animalLine() {
        Box area = this.getBoundingBox().expand(12.0);
        String result = null;
        for (AnimalEntity animal : this.getWorld().getEntitiesByClass(AnimalEntity.class, area,
            a -> a instanceof CowEntity || a instanceof PigEntity || a instanceof SheepEntity
                || a instanceof ChickenEntity || a instanceof RabbitEntity)) {
            if (!this.canSee(animal)) {
                continue;
            }
            if (animal instanceof SheepEntity) {
                return SHEEP_LINE;
            }
            if (animal instanceof RabbitEntity) {
                return RABBIT_LINE;
            }
            result = FOOD_LINES[this.random.nextInt(FOOD_LINES.length)];
        }
        return result;
    }

    // ---------------------------------------------------------------- Урон и смерть

    @Override
    public boolean damage(DamageSource source, float amount) {
        boolean result = super.damage(source, amount);
                if (result && source.getAttacker() != null && source.getAttacker() == this.getOwner()) {
            this.addFriendship(-8);
            this.showEmotion(ANGRY, 100);
            this.sayRaw(HIT_LINES[this.random.nextInt(HIT_LINES.length)]);
            this.makeAngryAtOwner(2);
        }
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
                if (this.getWorld().isClient || this.getServer() == null) {
            return;
        }
                ItemScatterer.spawn(this.getWorld(), this.getBlockPos(), this.inventory);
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
        if (this.left && this.isOwner(player)) {
            if (!client) {
                this.handleRansom(player, stack, hand);
            }
            return ActionResult.success(client);
        }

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
                boolean fish = stack.isIn(ItemTags.FISHES);
                int gain = food.getHunger() * 4;
                int gainXp = 2;
                if (fish) {
                    gain += 10;
                    gainXp += 3;
                }
                this.hunger = Math.min(MAX_HUNGER, this.hunger + gain);
                this.foodRequestTime = -1L;
                this.heal(food.getHunger() / 2.0F);
                if (!player.getAbilities().creativeMode) {
                    stack.decrement(1);
                }
                this.playSound(SoundEvents.ENTITY_GENERIC_EAT, 1.0F, 1.0F);
                ((ServerWorld) this.getWorld()).spawnParticles(ParticleTypes.HEART,
                    this.getX(), this.getBodyY(0.8), this.getZ(), 4, 0.3, 0.3, 0.3, 0.02);

                String line;
                if (fish) {
                    line = FISH_LINE;
                } else if (this.random.nextInt(2) == 0) {
                    line = THANKS_LINES[this.random.nextInt(THANKS_LINES.length)];
                } else if (this.hunger < 60) {
                    line = NOT_ENOUGH_LINE;
                } else if (this.random.nextInt(4) == 0) {
                    line = SERVE_LINE;
                } else {
                    line = ENOUGH_LINE;
                }
                this.sayRaw(line);
                this.addFriendship(fish ? 3 : 1);
                this.showEmotion(HAPPY, 80);
                this.addXp(gainXp);
            }
            return ActionResult.success(client);
        }

        // Пустая рука: меню по центру экрана, а с Shift сесть/встать.
        if (stack.isEmpty() && hand == Hand.MAIN_HAND) {
            if (!client) {
                if (player.isSneaking()) {
                    this.setSitting(!this.isSitting());
                    this.jumping = false;
                    this.navigation.stop();
                    this.setTarget(null);
                    this.say(this.isSitting() ? IsidaTalk.Topic.SIT : IsidaTalk.Topic.STAND, true);
                } else if (player instanceof ServerPlayerEntity serverPlayer) {
                    this.openMenu(serverPlayer);
                }
            }
            return ActionResult.success(client);
        }
        
        // Броня или инструмент в руке: Исида надевает / берёт в руку.
        if (!stack.isEmpty() && hand == Hand.MAIN_HAND && this.isGear(stack)) {
            if (!client) {
                this.equipFromPlayer(player, stack);
            }
            return ActionResult.success(client);
        }
        
        // Книга в руке: показать уровень и статус.
        if (stack.isOf(Items.BOOK) && hand == Hand.MAIN_HAND) {
            if (!client) {
                this.sayRaw("Чего тебе? Не видишь, что королева занята ничегонеделанием?");
                this.sendStatus(player);
            }
            return ActionResult.success(client);
        }

        // Любой другой предмет: Исида комментирует (предмет остаётся у игрока).
        if (!stack.isEmpty() && hand == Hand.MAIN_HAND) {
            if (!client) {
                this.reactToItem(stack);
            }
            return ActionResult.success(client);
        }

        return ActionResult.PASS;
    }

        /** Открывает окно Исиды: слоты, инвентарь и кнопки (рисуются на стороне игрока). */
    private void openMenu(ServerPlayerEntity player) {
        final IsidaEntity self = this;
        player.openHandledScreen(new ExtendedScreenHandlerFactory() {
            @Override
            public void writeScreenOpeningData(ServerPlayerEntity opener, PacketByteBuf buf) {
                buf.writeVarInt(self.getId());
                buf.writeVarInt(self.level);
                buf.writeVarInt(self.xp);
                buf.writeVarInt(xpNeeded(self.level));
                buf.writeVarInt(self.hunger);
                buf.writeBoolean(self.isSitting());
                buf.writeVarInt(IsidaSkills.pantrySlots(self));
            }

            @Override
            public Text getDisplayName() {
                return Text.literal("Исида");
            }

            @Override
            public ScreenHandler createMenu(int syncId, PlayerInventory inventory, PlayerEntity opener) {
                return new IsidaScreenHandler(syncId, inventory, self);
            }
        });
    }

    private boolean isGear(ItemStack stack) {
        return stack.getItem() instanceof ArmorItem
            || stack.getItem() instanceof ToolItem
            || stack.getItem() instanceof FishingRodItem;
    }

    /** Исида надевает броню на нужное место или берёт инструмент в руку; старое возвращается игроку. */
    private void equipFromPlayer(PlayerEntity player, ItemStack stack) {
        EquipmentSlot slot = IsidaScreenHandler.slotFor(stack);
        ItemStack old = this.getEquippedStack(slot).copy();
        ItemStack one = stack.copy();
        one.setCount(1);
        IsidaSkills.onGift(this, 1);
        this.equipStack(slot, one);
        this.setEquipmentDropChance(slot, 2.0F);
        if (!player.getAbilities().creativeMode) {
            stack.decrement(1);
        }
        if (!old.isEmpty()) {
            player.getInventory().offerOrDrop(old);
        }
        if (slot == EquipmentSlot.MAINHAND) {
            this.sayRaw("Инструмент? Ладно, подержу. Но работать я не обязана.");
        } else {
            this.sayRaw("Броня? Королеве к лицу. Можешь не восхищаться вслух.");
        }
    }

    private void petMe() {
            if (this.friendship <= 10) {
            this.sayRaw("Руки убери. Я с тобой не разговариваю.");
            return;
        }
        this.addFriendship(1);
        long now = this.getWorld().getTime();
        boolean firstAfterPause = now - this.lastPetTime > 200L;
        this.petCount++;
        this.lastPetTime = now;

        this.playSound(SoundEvents.ENTITY_CAT_PURR, 1.0F, 1.0F);
        if (this.getWorld() instanceof ServerWorld serverWorld) {
            serverWorld.spawnParticles(ParticleTypes.HEART,
                this.getX(), this.getBodyY(0.8), this.getZ(), 2, 0.3, 0.3, 0.3, 0.02);
        }

        if (this.petCount % 15 == 0) {
            this.sayRaw("У тебя руки холодные. Погрей их о моё пузико.");
        } else if (firstAfterPause) {
            this.sayRaw("Погладить? ...Ну, можешь попробовать.");
        } else if (this.petCount % 3 == 0) {
            this.sayRaw("Ещё раз! Я не сказала, что хватит!");
        }
    }

    private void reactToItem(ItemStack stack) {
        if (stack.isOf(IsidaItems.BALL)) {
            this.sayRaw("Мой шарик! Дай поиграть! ...Брось его на пол.");
            this.jump();
            long now = this.getWorld().getTime();
            if (now >= this.ballLoveAfter) {
                this.ballLoveAfter = now + 1200L;
                this.addFriendship(2);
            }
            return;
        }
        String line;
        if (stack.isOf(Items.DIAMOND) || stack.isOf(Items.EMERALD)) {
            line = "Ого, блестяшка! Это мне? Нет? Ну ладно, полюбуюсь издалека.";
        } else if (stack.isOf(Items.GOLD_INGOT)) {
            line = "Золото! Корона у меня уже есть, но запасная не помешает.";
        } else if (stack.isIn(ItemTags.FLOWERS)) {
            line = "Цветочки! Ты такой милый. Есть я их не буду, но приятно.";
        } else if (stack.isIn(ItemTags.SWORDS)) {
            line = "Острая штука! Я не люблю острое. Только если по врагам.";
        } else if (stack.isOf(Items.STICK)) {
            line = "Палка! Классика. Можно и по зомби, и кошку подразнить.";
        } else if (stack.isOf(Items.WATER_BUCKET)) {
            line = "Ооо! Водичка! Щас поплаваем ";
        } else if (stack.isOf(Items.FISHING_ROD)) {
            line = "Удочка! Тут я полностью за. Рыбка, иди к маме!";
        } else if (stack.isOf(Items.BONE)) {
            line = "Кость? Я, вообще-то, кошка. Это к собакам.";
        } else {
            line = "Хм, " + stack.getName().getString() + "... Не знаю, что с этим делать, но выглядит интересно.";
        }
        this.sayRaw(line);
    }

    private void sendStatus(PlayerEntity player) {
        if (player instanceof ServerPlayerEntity serverPlayer) {
            String text = String.format("Исида: уровень %d (опыт %d/%d), здоровье %.0f/%.0f, сытость %d/%d",
                this.level, this.xp, xpNeeded(this.level), this.getHealth(), this.getMaxHealth(),
                this.hunger, MAX_HUNGER);
            serverPlayer.sendMessage(Text.literal(text).formatted(Formatting.GOLD), false);
            serverPlayer.sendMessage(Text.literal("Дружба: " + this.friendshipTitle() + " (" + this.friendship + "/100)")
                .formatted(Formatting.GOLD), false);
        }
    }

    // ---------------------------------------------------------------- Уровни

    private static int xpNeeded(int level) {
       return 6 + level * 3;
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
        this.setAttribute(EntityAttributes.GENERIC_MAX_HEALTH, 10.0 + 30.0 * (this.level - 1) / (MAX_LEVEL - 1));
        this.setAttribute(EntityAttributes.GENERIC_ATTACK_DAMAGE, 1.0 + 0.5 * (this.level - 1));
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
        if (this.left) {
            return;
        }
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

    /** Сказать свою фразу напрямую, без списка IsidaTalk. */
    public void sayRaw(String line) {
        if (this.left && !this.talkOverride) {
            return;
        }
        if (this.getWorld().isClient) {
            return;
        }
        LivingEntity owner = this.getOwner();
        if (!(owner instanceof ServerPlayerEntity player)) {
            return;
        }
        if (this.friendship <= 20 && this.random.nextInt(3) == 0) {
            line = "Хмф. " + line;
        }
        this.lastTalkTime = this.getWorld().getTime();
        player.sendMessage(
            Text.literal("<Исида> ").formatted(Formatting.GOLD, Formatting.BOLD)
                .append(Text.literal(line).formatted(Formatting.YELLOW)),
            false);
    }
 @Override
 public boolean onKilledOther(ServerWorld world, LivingEntity other) {
     boolean result = super.onKilledOther(world, other);
     IsidaSkills.onKill(this, other);
     return result;
 }

    // ---------------------------------------------------------------- Сохранение

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("IsidaLevel", this.level);
        nbt.putInt("IsidaXp", this.xp);
        nbt.putInt("IsidaHunger", this.hunger);
        nbt.putBoolean("IsidaLeft", this.left);
        if (this.homePos != null) {
            nbt.putLong("IsidaHome", this.homePos.asLong());
        }
        nbt.putInt("IsidaRansom", this.ransom);
        if (this.exilePos != null) {
            nbt.putLong("IsidaExile", this.exilePos.asLong());
        }
        nbt.putInt("IsidaFriend", this.friendship);
        if (this.myBed != null) {
            nbt.putLong("IsidaBed", this.myBed.asLong());
        }
        nbt.putBoolean("IsidaIntro", this.introduced);
        nbt.put("IsidaItems", this.inventory.toNbtList());
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("IsidaLevel")) {
            this.level = Math.max(1, nbt.getInt("IsidaLevel"));
        }
        this.xp = nbt.getInt("IsidaXp");
        this.left = nbt.getBoolean("IsidaLeft");
        if (nbt.contains("IsidaHome")) {
            this.homePos = BlockPos.fromLong(nbt.getLong("IsidaHome"));
        }
        this.ransom = nbt.getInt("IsidaRansom");
        if (nbt.contains("IsidaExile")) {
            this.exilePos = BlockPos.fromLong(nbt.getLong("IsidaExile"));
        }
        if (nbt.contains("IsidaFriend")) {
            this.friendship = nbt.getInt("IsidaFriend");
        }
        if (nbt.contains("IsidaBed")) {
            this.myBed = BlockPos.fromLong(nbt.getLong("IsidaBed"));
        }
        this.introduced = nbt.getBoolean("IsidaIntro");
        if (nbt.contains("IsidaHunger")) {
            this.hunger = nbt.getInt("IsidaHunger");
        }
                if (nbt.contains("IsidaItems", NbtElement.LIST_TYPE)) {
            this.inventory.readNbtList(nbt.getList("IsidaItems", NbtElement.COMPOUND_TYPE));
        }
        this.applyLevel();
    }
}
