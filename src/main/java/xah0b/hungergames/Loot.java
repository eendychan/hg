package xah0b.hungergames;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;

/** Генерация лута. Все веса и шансы собраны здесь, их удобно крутить. */
final class Loot {
    private Loot() {}

    /** Категории, которые обязаны встретиться хотя бы в одном сундуке на карте. */
    enum Cat {
        WATER_BUCKET, LAVA_BUCKET, EMPTY_BUCKET, FLINT_AND_STEEL, ARMOR, SWORD, PICKAXE, AXE, SHOVEL,
        FOOD, ENCHANTED_BOOK, FISHING_ROD, BOW, ARROWS, GOLDEN_APPLE, ORE
    }

    static final class Ctx {
        final Random rng;
        final RegistryAccess access;
        final Set<Cat> seen;

        Ctx(Random rng, RegistryAccess access, Set<Cat> seen) {
            this.rng = rng;
            this.access = access;
            this.seen = seen;
        }

        ItemStack mark(Cat c, ItemStack s) {
            seen.add(c);
            return s;
        }
    }

    private record F(Item item, double w, int min, int max) {}
    private record Entry(double w, int tier, boolean junk, Function<Ctx, ItemStack> f) {}
    private record E(ResourceKey<Enchantment> key, int max, int group, double w) {}

    // ---------- таблицы ----------

    private static final List<F> FOODS = List.of(
            new F(Items.SWEET_BERRIES, 16, 2, 6),
            new F(Items.APPLE, 6, 1, 2), new F(Items.CARROT, 7, 1, 3), new F(Items.POTATO, 7, 1, 3),
            new F(Items.BEETROOT, 5, 1, 3), new F(Items.BAKED_POTATO, 3, 1, 2), new F(Items.BREAD, 4, 1, 2),
            new F(Items.BEEF, 5, 1, 2), new F(Items.PORKCHOP, 5, 1, 2), new F(Items.CHICKEN, 5, 1, 2),
            new F(Items.MUTTON, 4, 1, 2), new F(Items.COD, 4, 1, 2), new F(Items.SALMON, 3, 1, 2),
            new F(Items.COOKED_BEEF, 2, 1, 2), new F(Items.COOKED_PORKCHOP, 2, 1, 2),
            new F(Items.COOKED_CHICKEN, 2, 1, 2), new F(Items.COOKED_MUTTON, 1.5, 1, 2),
            new F(Items.COOKED_COD, 2, 1, 2), new F(Items.COOKED_SALMON, 1.5, 1, 2),
            new F(Items.GLOW_BERRIES, 3, 2, 4), new F(Items.MELON_SLICE, 3, 2, 4),
            new F(Items.COOKIE, 2, 1, 3), new F(Items.DRIED_KELP, 2, 2, 4));

    private static final List<F> JUNK = List.of(
            new F(Items.GLASS_BOTTLE, 8, 1, 3), new F(Items.VINE, 4, 1, 3), new F(Items.WHEAT_SEEDS, 6, 1, 5),
            new F(Items.BEETROOT_SEEDS, 3, 1, 4), new F(Items.PUMPKIN_SEEDS, 3, 1, 3),
            new F(Items.MELON_SEEDS, 3, 1, 3), new F(Items.STICK, 7, 1, 4), new F(Items.ROTTEN_FLESH, 5, 1, 3),
            new F(Items.BONE, 3, 1, 2), new F(Items.STRING, 4, 1, 3), new F(Items.FEATHER, 3, 1, 3),
            new F(Items.PAPER, 3, 1, 3), new F(Items.FLINT, 3, 1, 2), new F(Items.BOWL, 3, 1, 2),
            new F(Items.LILY_PAD, 3, 1, 2), new F(Items.DEAD_BUSH, 3, 1, 2), new F(Items.SPIDER_EYE, 2, 1, 2),
            new F(Items.SNOWBALL, 2, 2, 8), new F(Items.EGG, 2, 1, 4), new F(Items.DANDELION, 2, 1, 3),
            new F(Items.POPPY, 2, 1, 3), new F(Items.CLAY_BALL, 2, 2, 6), new F(Items.SUGAR_CANE, 2, 1, 3),
            new F(Items.KELP, 2, 1, 4), new F(Items.LEATHER, 2, 1, 2));

    private static final List<F> BLOCKS = List.of(
            new F(Items.OAK_PLANKS, 6, 2, 8), new F(Items.SPRUCE_PLANKS, 3, 2, 8),
            new F(Items.BIRCH_PLANKS, 3, 2, 8), new F(Items.OAK_LOG, 3, 1, 3),
            new F(Items.COBBLESTONE, 6, 4, 16), new F(Items.DIRT, 4, 4, 12), new F(Items.SAND, 3, 4, 10),
            new F(Items.GRAVEL, 2, 4, 10), new F(Items.COBWEB, 1, 1, 2));

    private static final List<F> FUEL = List.of(
            new F(Items.COAL, 5, 1, 4), new F(Items.CHARCOAL, 3, 1, 3), new F(Items.TORCH, 4, 2, 6));

    /** Руда: медь, железо, золото, алмаз, незерит (в таком порядке по убыванию частоты). */
    private static final List<List<F>> ORE = List.of(
            List.of(new F(Items.RAW_COPPER, 5, 1, 4), new F(Items.COPPER_INGOT, 3, 1, 2),
                    new F(Items.COPPER_NUGGET, 4, 2, 6)),
            List.of(new F(Items.RAW_IRON, 4, 1, 2), new F(Items.IRON_INGOT, 2, 1, 2),
                    new F(Items.IRON_NUGGET, 4, 2, 6)),
            List.of(new F(Items.RAW_GOLD, 3, 1, 2), new F(Items.GOLD_INGOT, 2, 1, 1),
                    new F(Items.GOLD_NUGGET, 4, 2, 6)),
            List.of(new F(Items.DIAMOND, 1, 1, 1)),
            List.of(new F(Items.NETHERITE_SCRAP, 1, 1, 1)));
    private static final double[] ORE_W = {30, 12, 14, 3, 0.4};
    private static final double[] ORE_W_RICH = {12, 14, 14, 9, 1.2};

    // материалы: кожа, золото, кольчуга, медь, железо, алмаз, незерит
    private static final double[] ARMOR_W = {28, 26, 26, 11, 8, 2.5, 0.5};
    // материалы: дерево, камень, золото, медь, железо, алмаз, незерит
    private static final double[] TOOL_W = {24, 24, 22, 11, 8, 2.5, 0.5};
    private static final double[] SLOT_W = {1.0, 0.8, 0.9, 1.0};
    private static final double[] TYPE_W = {1.0, 1.0, 1.0, 0.8};

    private static final Item[][] ARMOR = {
            {Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS},
            {Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS},
            {Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS},
            {Items.COPPER_HELMET, Items.COPPER_CHESTPLATE, Items.COPPER_LEGGINGS, Items.COPPER_BOOTS},
            {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS},
            {Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS},
            {Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS}
    };

    // порядок: меч, кирка, топор, лопата
    private static final Item[][] TOOLS = {
            {Items.WOODEN_SWORD, Items.WOODEN_PICKAXE, Items.WOODEN_AXE, Items.WOODEN_SHOVEL},
            {Items.STONE_SWORD, Items.STONE_PICKAXE, Items.STONE_AXE, Items.STONE_SHOVEL},
            {Items.GOLDEN_SWORD, Items.GOLDEN_PICKAXE, Items.GOLDEN_AXE, Items.GOLDEN_SHOVEL},
            {Items.COPPER_SWORD, Items.COPPER_PICKAXE, Items.COPPER_AXE, Items.COPPER_SHOVEL},
            {Items.IRON_SWORD, Items.IRON_PICKAXE, Items.IRON_AXE, Items.IRON_SHOVEL},
            {Items.DIAMOND_SWORD, Items.DIAMOND_PICKAXE, Items.DIAMOND_AXE, Items.DIAMOND_SHOVEL},
            {Items.NETHERITE_SWORD, Items.NETHERITE_PICKAXE, Items.NETHERITE_AXE, Items.NETHERITE_SHOVEL}
    };
    private static final Cat[] TOOL_CAT = {Cat.SWORD, Cat.PICKAXE, Cat.AXE, Cat.SHOVEL};

    // зачарования для обычной экипировки (только слабые уровни)
    private static final List<ResourceKey<Enchantment>> ARMOR_E = List.of(
            Enchantments.PROTECTION, Enchantments.UNBREAKING, Enchantments.FIRE_PROTECTION,
            Enchantments.PROJECTILE_PROTECTION, Enchantments.BLAST_PROTECTION, Enchantments.THORNS);
    private static final List<ResourceKey<Enchantment>> SWORD_E = List.of(
            Enchantments.SHARPNESS, Enchantments.SMITE, Enchantments.FIRE_ASPECT,
            Enchantments.KNOCKBACK, Enchantments.UNBREAKING);
    private static final List<ResourceKey<Enchantment>> TOOL_E = List.of(
            Enchantments.EFFICIENCY, Enchantments.UNBREAKING);

    // зачарования для книг: ключ, макс. уровень, группа несовместимости (0 = нет), вес
    private static final List<E> BOOK_E = List.of(
            new E(Enchantments.PROTECTION, 4, 1, 4), new E(Enchantments.FIRE_PROTECTION, 4, 1, 3),
            new E(Enchantments.BLAST_PROTECTION, 4, 1, 3), new E(Enchantments.PROJECTILE_PROTECTION, 4, 1, 3),
            new E(Enchantments.FEATHER_FALLING, 4, 0, 4), new E(Enchantments.RESPIRATION, 3, 0, 2),
            new E(Enchantments.THORNS, 3, 0, 2), new E(Enchantments.DEPTH_STRIDER, 3, 0, 2),
            new E(Enchantments.SHARPNESS, 5, 2, 4), new E(Enchantments.SMITE, 5, 2, 3),
            new E(Enchantments.BANE_OF_ARTHROPODS, 5, 2, 3), new E(Enchantments.KNOCKBACK, 2, 0, 3),
            new E(Enchantments.FIRE_ASPECT, 2, 0, 3), new E(Enchantments.LOOTING, 3, 0, 2),
            new E(Enchantments.EFFICIENCY, 5, 0, 4), new E(Enchantments.UNBREAKING, 3, 0, 5),
            new E(Enchantments.FORTUNE, 3, 3, 2), new E(Enchantments.SILK_TOUCH, 1, 3, 1),
            new E(Enchantments.POWER, 5, 0, 3), new E(Enchantments.PUNCH, 2, 0, 2),
            new E(Enchantments.FLAME, 1, 0, 1.5), new E(Enchantments.INFINITY, 1, 0, 0.7),
            new E(Enchantments.LUCK_OF_THE_SEA, 3, 0, 1), new E(Enchantments.LURE, 3, 0, 1));

    /**
     * Таблица предметов для сундуков.
     * tier 0 - обычное, tier 1 - полезное, tier 2 - редкое.
     */
    private static final List<Entry> ENTRIES = List.of(
            // tier 0
            new Entry(15, 0, true, Loot::food),
            new Entry(24, 0, true, Loot::junk),
            new Entry(9, 0, true, Loot::blocks),
            new Entry(3, 0, true, Loot::fuel),
            new Entry(4, 0, false, Loot::arrows),
            new Entry(7, 0, false, c -> ore(c, false)),
            // tier 1
            new Entry(10, 1, false, Loot::armorPiece),
            new Entry(10, 1, false, c -> toolPiece(c)),
            new Entry(2.2, 1, false, Loot::bow),
            new Entry(2.2, 1, false, Loot::rod),
            new Entry(2.2, 1, false, Loot::bucketEmpty),
            new Entry(1.7, 1, false, Loot::bucketWater),
            new Entry(1.3, 1, false, Loot::bucketLava),
            new Entry(2.2, 1, false, Loot::flint),
            new Entry(3, 1, false, c -> ore(c, false)),
            // tier 2 (редкое)
            new Entry(3, 2, false, Loot::book),
            new Entry(2.4, 2, false, Loot::gapple),
            new Entry(0.22, 2, false, Loot::enchantedGapple),
            new Entry(2.2, 2, false, Loot::enchGear),
            new Entry(2, 2, false, c -> ore(c, true)));

    // ---------- утилиты ----------

    private static int weighted(Random r, double[] w) {
        double sum = 0;
        for (double d : w) sum += d;
        double x = r.nextDouble() * sum;
        for (int i = 0; i < w.length; i++) {
            x -= w[i];
            if (x < 0) return i;
        }
        return w.length - 1;
    }

    private static ItemStack roll(Random r, List<F> list) {
        double[] w = new double[list.size()];
        for (int i = 0; i < w.length; i++) w[i] = list.get(i).w();
        F f = list.get(weighted(r, w));
        return new ItemStack(f.item(), f.min() + r.nextInt(f.max() - f.min() + 1));
    }

    /** С шансом 50% предмет чуть сломан (теряет 5-40% прочности). */
    private static ItemStack wear(ItemStack s, Random r) {
        int max = s.getMaxDamage();
        if (max > 0 && r.nextBoolean()) {
            int d = (int) (max * (0.05 + r.nextDouble() * 0.35));
            s.setDamageValue(Math.max(1, Math.min(d, max - 1)));
        }
        return s;
    }

    private static Holder<Enchantment> holder(Ctx c, ResourceKey<Enchantment> key) {
        HolderLookup.RegistryLookup<Enchantment> lookup = c.access.lookupOrThrow(Registries.ENCHANTMENT);
        return lookup.getOrThrow(key);
    }

    private static int rollLevel(Random r, int max) {
        double[] w = {50, 28, 13, 6, 3};
        for (int i = 0; i < 12; i++) {
            int lvl = weighted(r, w) + 1;
            if (lvl <= max) return lvl;
        }
        return 1;
    }

    // ---------- предметы ----------

    static ItemStack food(Ctx c) { return c.mark(Cat.FOOD, roll(c.rng, FOODS)); }
    static ItemStack junk(Ctx c) { return roll(c.rng, JUNK); }
    static ItemStack blocks(Ctx c) { return roll(c.rng, BLOCKS); }
    static ItemStack fuel(Ctx c) { return roll(c.rng, FUEL); }

    static ItemStack arrows(Ctx c) {
        int n = 1 + (int) (Math.pow(c.rng.nextDouble(), 3.0) * 20); // чаще всего мало, максимум 20
        return c.mark(Cat.ARROWS, new ItemStack(Items.ARROW, Math.min(20, n)));
    }

    static ItemStack ore(Ctx c, boolean rich) {
        int m = weighted(c.rng, rich ? ORE_W_RICH : ORE_W);
        return c.mark(Cat.ORE, roll(c.rng, ORE.get(m)));
    }

    static ItemStack armorPiece(Ctx c) {
        int slot = weighted(c.rng, SLOT_W);
        int mat = weighted(c.rng, ARMOR_W);
        return c.mark(Cat.ARMOR, wear(new ItemStack(ARMOR[mat][slot]), c.rng));
    }

    static ItemStack toolPiece(Ctx c, int type) {
        int mat = weighted(c.rng, TOOL_W);
        return c.mark(TOOL_CAT[type], wear(new ItemStack(TOOLS[mat][type]), c.rng));
    }

    static ItemStack toolPiece(Ctx c) { return toolPiece(c, weighted(c.rng, TYPE_W)); }

    static ItemStack bow(Ctx c) { return c.mark(Cat.BOW, wear(new ItemStack(Items.BOW), c.rng)); }
    static ItemStack rod(Ctx c) { return c.mark(Cat.FISHING_ROD, wear(new ItemStack(Items.FISHING_ROD), c.rng)); }
    static ItemStack flint(Ctx c) {
        return c.mark(Cat.FLINT_AND_STEEL, wear(new ItemStack(Items.FLINT_AND_STEEL), c.rng));
    }
    static ItemStack bucketEmpty(Ctx c) { return c.mark(Cat.EMPTY_BUCKET, new ItemStack(Items.BUCKET)); }
    static ItemStack bucketWater(Ctx c) { return c.mark(Cat.WATER_BUCKET, new ItemStack(Items.WATER_BUCKET)); }
    static ItemStack bucketLava(Ctx c) { return c.mark(Cat.LAVA_BUCKET, new ItemStack(Items.LAVA_BUCKET)); }
    static ItemStack gapple(Ctx c) { return c.mark(Cat.GOLDEN_APPLE, new ItemStack(Items.GOLDEN_APPLE)); }
    static ItemStack enchantedGapple(Ctx c) {
        return c.mark(Cat.GOLDEN_APPLE, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
    }

    /** Книга: 1-3 зачара; если у зачара уровень 3-5, то он единственный на книге. */
    static ItemStack book(Ctx c) {
        ItemStack b = new ItemStack(Items.ENCHANTED_BOOK);
        double k = c.rng.nextDouble();
        int wanted = k < 0.65 ? 1 : (k < 0.92 ? 2 : 3);

        double[] w = new double[BOOK_E.size()];
        for (int i = 0; i < w.length; i++) w[i] = BOOK_E.get(i).w();

        Set<Integer> groups = new HashSet<>();
        Set<Integer> used = new HashSet<>();
        int added = 0;
        for (int attempt = 0; attempt < 30 && added < wanted; attempt++) {
            int idx = weighted(c.rng, w);
            E e = BOOK_E.get(idx);
            if (used.contains(idx)) continue;
            if (e.group() != 0 && groups.contains(e.group())) continue;

            int lvl = rollLevel(c.rng, e.max());
            if (lvl >= 3 && added > 0) lvl = Math.min(2, e.max()); // сильный зачар только в одиночку
            b.enchant(holder(c, e.key()), lvl);
            used.add(idx);
            if (e.group() != 0) groups.add(e.group());
            added++;
            if (lvl >= 3) break;
        }
        return c.mark(Cat.ENCHANTED_BOOK, b);
    }

    /** Экипировка с одним слабым зачарованием. */
    static ItemStack enchGear(Ctx c) {
        double k = c.rng.nextDouble();
        ItemStack s;
        List<ResourceKey<Enchantment>> pool;
        if (k < 0.35) {
            s = armorPiece(c);
            pool = ARMOR_E;
        } else if (k < 0.60) {
            s = toolPiece(c, 0);
            pool = SWORD_E;
        } else {
            s = toolPiece(c, 1 + c.rng.nextInt(3));
            pool = TOOL_E;
        }
        s.enchant(holder(c, pool.get(c.rng.nextInt(pool.size()))), c.rng.nextInt(3) == 0 ? 2 : 1);
        return s;
    }

    /** Предмет заданной обязательной категории. */
    static ItemStack force(Ctx c, Cat cat) {
        return switch (cat) {
            case WATER_BUCKET -> bucketWater(c);
            case LAVA_BUCKET -> bucketLava(c);
            case EMPTY_BUCKET -> bucketEmpty(c);
            case FLINT_AND_STEEL -> flint(c);
            case ARMOR -> armorPiece(c);
            case SWORD -> toolPiece(c, 0);
            case PICKAXE -> toolPiece(c, 1);
            case AXE -> toolPiece(c, 2);
            case SHOVEL -> toolPiece(c, 3);
            case FOOD -> food(c);
            case ENCHANTED_BOOK -> book(c);
            case FISHING_ROD -> rod(c);
            case BOW -> bow(c);
            case ARROWS -> arrows(c);
            case GOLDEN_APPLE -> gapple(c);
            case ORE -> ore(c, false);
        };
    }

    // ---------- наполнение сундуков ----------

    private static ItemStack pick(Ctx c, int minTier, int maxTier, boolean junkOnly) {
        List<Entry> pool = new ArrayList<>();
        for (Entry e : ENTRIES) {
            if (e.tier() >= minTier && e.tier() <= maxTier && (!junkOnly || e.junk())) pool.add(e);
        }
        double[] w = new double[pool.size()];
        for (int i = 0; i < w.length; i++) w[i] = pool.get(i).w();
        return pool.get(weighted(c.rng, w)).f().apply(c);
    }

    private static void put(ChestBlockEntity chest, List<ItemStack> items, Random r) {
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < 27; i++) slots.add(i);
        Collections.shuffle(slots, r);
        int i = 0;
        for (ItemStack s : items) {
            if (i >= slots.size()) break;
            chest.setItem(slots.get(i++), s);
        }
    }

    /** Стартовый сундук: еда, слабая вещь, деревянный меч и мусор. */
    static void fillStarter(ChestBlockEntity chest, Ctx c) {
        List<ItemStack> items = new ArrayList<>();
        int foods = 2 + c.rng.nextInt(2);
        for (int i = 0; i < foods; i++) items.add(food(c));

        Item[] weak = {Items.LEATHER_BOOTS, Items.LEATHER_HELMET, Items.GOLDEN_HELMET, Items.GOLDEN_BOOTS};
        items.add(wear(new ItemStack(weak[c.rng.nextInt(weak.length)]), c.rng));
        items.add(wear(new ItemStack(Items.WOODEN_SWORD), c.rng));

        int junks = 2 + c.rng.nextInt(3);
        for (int i = 0; i < junks; i++) items.add(junk(c));
        put(chest, items, c.rng);
    }

    /** Сундук внутри зоны. forced - категории, которых ещё нет нигде на карте. */
    static void fillZone(ChestBlockEntity chest, Ctx c, Set<Cat> forced) {
        List<ItemStack> items = new ArrayList<>();
        for (Cat f : forced) items.add(force(c, f));

        double k = c.rng.nextDouble();
        if (k < 0.28) {
            // мусорный сундук
            int n = 2 + c.rng.nextInt(3);
            for (int i = 0; i < n; i++) items.add(pick(c, 0, 0, true));
            if (c.rng.nextBoolean()) items.add(food(c));
        } else if (k < 0.60) {
            // бедный сундук
            int n = 2 + c.rng.nextInt(3);
            for (int i = 0; i < n; i++) items.add(pick(c, 0, 0, false));
        } else if (k < 0.88) {
            // нормальный сундук
            int n = 3 + c.rng.nextInt(3);
            for (int i = 0; i < n; i++) items.add(pick(c, 0, 1, false));
        } else {
            // богатый сундук: немного обычного + 1-2 редких предмета
            int n = 3 + c.rng.nextInt(3);
            for (int i = 0; i < n; i++) items.add(pick(c, 0, 1, false));
            int rare = c.rng.nextInt(3) == 0 ? 2 : 1;
            for (int i = 0; i < rare; i++) items.add(pick(c, 2, 2, false));
        }
        put(chest, items, c.rng);
    }

    static Set<Cat> newSeen() {
        return EnumSet.noneOf(Cat.class);
    }
}
