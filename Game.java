package xah0b.hungergames;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public final class Game {
    private Game() {}

    // ---- настройки баланса (меняй здесь) ----
    /** Диаметр зоны = BASE + PER_PLAYER * min(игроков, MAX_PLAYERS). */
    static final int BORDER_BASE = 100;
    static final int BORDER_PER_PLAYER = 40;
    static final int BORDER_MAX_PLAYERS = 10;
    /** Размер зоны к моменту телепорта в центр = D * это значение (но не меньше 40). */
    static final double PHASE1_END_FRACTION = 0.30;
    /** За сколько секунд зона схлопывается после телепорта в центр. */
    static final long PHASE2_SECONDS = 150;
    /** Количество сундуков в зоне = площадь / это значение (в пределах 24..220). */
    static final double AREA_PER_CHEST = 1500.0;

    static boolean running;
    static MinecraftServer server;
    static ServerLevel level;
    static BlockPos center;
    static boolean custom;
    static final Random rng = new Random();

    static final Set<UUID> participants = new HashSet<>();
    static final Set<UUID> alive = new LinkedHashSet<>();
    static final Set<Long> occupied = new HashSet<>();

    static long tick, phase1Ticks, phase2Start;
    static final long PHASE2_TICKS = PHASE2_SECONDS * 20L;
    static int phase;
    static double d0, d1;
    static boolean finalShift;
    static double oldCx, oldCz, oldSize;

    static int zoneRemaining, extraTries;
    static boolean zoneFinished;
    static Set<Loot.Cat> seen = Loot.newSeen();

    // ================= старт / конец =================

    /** Возвращает null при успехе, иначе текст ошибки. */
    static String start(MinecraftServer srv) {
        if (running) return "Игра уже идёт. Остановить: /hg stop";
        List<ServerPlayer> players = new ArrayList<>(srv.getPlayerList().getPlayers());
        if (players.isEmpty()) return "На сервере нет игроков.";

        ServerLevel lvl = srv.overworld();
        custom = Settings.customSpawn;
        BlockPos c;
        if (custom) {
            c = new BlockPos(Settings.spawnX, Settings.spawnY, Settings.spawnZ);
        } else {
            c = Terrain.findPlains(lvl, rng);
            if (c == null) return "Не нашёл подходящую равнину. Попробуй ещё раз или задай спавн: /hg spawn X Y Z";
        }

        int n = players.size();
        occupied.clear();

        // стартовые сундуки: по одному на игрока, кучкой возле центра
        List<BlockPos> starter = new ArrayList<>();
        Loot.Ctx starterCtx = new Loot.Ctx(rng, lvl.registryAccess(), Loot.newSeen());
        int ring = Math.min(3 + (int) (n * 0.9), 14);
        for (int a = 0; a < 800 && starter.size() < n; a++) {
            int r = ring + a / 200;
            int x = c.getX() + rng.nextInt(r * 2 + 1) - r;
            int z = c.getZ() + rng.nextInt(r * 2 + 1) - r;
            BlockPos p = custom
                    ? Terrain.chestSpotScan(lvl, x, z, c.getY(), rng, true)
                    : Terrain.chestSpotSurface(lvl, x, z);
            if (p == null || nearChest(p)) continue;
            if (Math.abs(p.getY() - c.getY()) > 6) continue; // без обрывов
            ChestBlockEntity ch = Terrain.placeChest(lvl, p, rng);
            if (ch == null) continue;
            occupied.add(p.asLong());
            Loot.fillStarter(ch, starterCtx);
            starter.add(p);
        }
        if (starter.size() < n) {
            for (BlockPos p : starter) lvl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            occupied.clear();
            return "Не хватило места под стартовые сундуки. Попробуй ещё раз или выбери другой спавн.";
        }

        server = srv;
        level = lvl;
        center = c;
        Collections.shuffle(starter, rng);

        participants.clear();
        alive.clear();
        for (int i = 0; i < n; i++) {
            ServerPlayer p = players.get(i);
            prepare(p);
            tp(p, lvl, Terrain.standNear(lvl, starter.get(i), 2, rng));
            participants.add(p.getUUID());
            alive.add(p.getUUID());
        }

        // барьер
        d0 = BORDER_BASE + BORDER_PER_PLAYER * Math.min(n, BORDER_MAX_PLAYERS);
        d1 = Math.max(40, d0 * PHASE1_END_FRACTION);
        WorldBorder b = lvl.getWorldBorder();
        oldCx = b.getCenterX();
        oldCz = b.getCenterZ();
        oldSize = b.getSize();
        b.setCenter(c.getX() + 0.5, c.getZ() + 0.5);
        b.setSize(d0);

        // очередь сундуков в зоне (ставятся постепенно, чтобы сервер не вис)
        zoneRemaining = Math.max(24, Math.min(220, (int) (d0 * d0 / AREA_PER_CHEST)));
        zoneFinished = false;
        extraTries = 0;
        seen = Loot.newSeen();

        tick = 0;
        phase = 1;
        phase1Ticks = (long) Settings.minutes * 60L * 20L;
        finalShift = false;
        running = true;

        broadcast("ГОЛОДНЫЕ ИГРЫ НАЧАЛИСЬ! Игроков: " + n + ". Зона: " + (int) d0
                + " блоков. До сбора в центре: " + Settings.minutes + " мин.");
        return null;
    }

    static void end() {
        if (level != null) {
            WorldBorder b = level.getWorldBorder();
            b.setCenter(oldCx, oldCz);
            b.setSize(oldSize);
        }
        if (server != null) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.isSpectator()) p.setGameMode(GameType.SURVIVAL);
            }
        }
        running = false;
        phase = 0;
        participants.clear();
        alive.clear();
        occupied.clear();
    }

    private static void finishGame() {
        if (alive.size() == 1) {
            ServerPlayer w = server.getPlayerList().getPlayer(alive.iterator().next());
            String name = w != null ? w.getName().getString() : "???";
            broadcast("ПОБЕДИТЕЛЬ: " + name + "!");
        } else {
            broadcast("Все выбыли. Победителей нет.");
        }
        end();
    }

    // ================= события =================

    static void onDeath(ServerPlayer p) {
        if (alive.remove(p.getUUID())) {
            broadcast(p.getName().getString() + " выбыл. Осталось игроков: " + alive.size());
        }
    }

    static void onRespawn(ServerPlayer p) {
        if (participants.contains(p.getUUID()) && !alive.contains(p.getUUID())) {
            p.setGameMode(GameType.SPECTATOR);
            tp(p, level, center.above(8));
        }
    }

    static void onLeave(ServerPlayer p) {
        if (alive.remove(p.getUUID())) {
            broadcast(p.getName().getString() + " вышел с сервера и выбыл. Осталось: " + alive.size());
        }
    }

    static void onJoin(ServerPlayer p) {
        if (!alive.contains(p.getUUID())) {
            p.setGameMode(GameType.SPECTATOR);
            tp(p, level, center.above(8));
        }
    }

    // ================= тик =================

    static void tick(MinecraftServer srv) {
        if (!running) return;
        tick++;
        processChests();
        if (tick % 5 == 0) removePortals();
        if (tick % 20 == 0) everySecond();
    }

    private static void everySecond() {
        if (alive.isEmpty() || (participants.size() >= 2 && alive.size() <= 1)) {
            finishGame();
            return;
        }

        WorldBorder b = level.getWorldBorder();

        if (phase == 1) {
            if (tick >= phase1Ticks) {
                startPhase2();
            } else {
                b.setSize(d0 + (d1 - d0) * ((double) tick / (double) phase1Ticks));
                long left = (phase1Ticks - tick) / 20;
                if (left == 600 || left == 300 || left == 120 || left == 60 || left == 30 || left == 10) {
                    broadcast("До сбора в центре: " + mmss(left));
                }
            }
        }

        if (phase == 2) {
            double t = Math.min(1.0, (double) (tick - phase2Start) / (double) PHASE2_TICKS);
            b.setSize(Math.max(1.0, d1 + (1.0 - d1) * t));
            if (t >= 1.0 && !finalShift) {
                finalShift = true;
                // зона минимального размера уезжает в сторону, и всех, кто в центре, начинает пожирать
                b.setCenter(center.getX() + 0.5 + 30, center.getZ() + 0.5);
                broadcast("Зона схлопнулась и пожирает всех в центре!");
            }
        }

        actionBar(b);
    }

    private static void startPhase2() {
        phase = 2;
        phase2Start = tick;
        for (UUID id : new ArrayList<>(alive)) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) tp(p, level, Terrain.standNear(level, center, 6, rng));
        }
        broadcast("ВРЕМЯ ВЫШЛО! Все собраны в центре, зона сужается намного быстрее!");
    }

    private static void actionBar(WorldBorder b) {
        int size = (int) Math.round(b.getSize());
        String text;
        if (phase == 1) {
            long left = Math.max(0, (phase1Ticks - tick) / 20);
            text = "До центра: " + mmss(left) + "  |  Зона: " + size + " бл.  |  Живых: " + alive.size();
        } else {
            text = "ФИНАЛ  |  Зона: " + size + " бл.  |  Живых: " + alive.size();
        }
        Component msg = Component.literal(text).withStyle(ChatFormatting.AQUA);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (participants.contains(p.getUUID())) p.sendSystemMessage(msg, true);
        }
    }

    /** Сразу ломает любые порталы в радиусе рядом с игроками. */
    private static void removePortals() {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.level() != level) continue;
            BlockPos o = p.blockPosition();
            for (int dx = -7; dx <= 7; dx++) {
                for (int dy = -4; dy <= 6; dy++) {
                    for (int dz = -7; dz <= 7; dz++) {
                        BlockPos q = o.offset(dx, dy, dz);
                        BlockState s = level.getBlockState(q);
                        if (s.is(Blocks.NETHER_PORTAL) || s.is(Blocks.END_PORTAL)) {
                            level.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
                        }
                    }
                }
            }
        }
    }

    // ================= сундуки в зоне =================

    private static void processChests() {
        if (zoneFinished) return;
        long end = System.nanoTime() + 30_000_000L; // не больше ~30 мс на тик
        Loot.Ctx ctx = new Loot.Ctx(rng, level.registryAccess(), seen);
        while (System.nanoTime() < end) {
            if (zoneRemaining > 0) {
                zoneRemaining--;
                placeZoneChest(ctx, EnumSet.noneOf(Loot.Cat.class));
                continue;
            }
            // все обычные сундуки поставлены: докладываем недостающие обязательные предметы
            EnumSet<Loot.Cat> missing = EnumSet.allOf(Loot.Cat.class);
            missing.removeAll(seen);
            if (missing.isEmpty() || ++extraTries > 300) {
                zoneFinished = true;
                if (!missing.isEmpty()) {
                    HungerGamesMod.LOGGER.warn("Не удалось разложить обязательный лут: {}", missing);
                }
                broadcast("Все сундуки на карте разложены.");
                return;
            }
            placeZoneChest(ctx, EnumSet.of(missing.iterator().next()));
        }
    }

    private static boolean placeZoneChest(Loot.Ctx ctx, Set<Loot.Cat> forced) {
        double radius = d0 / 2.0 - 6;
        for (int a = 0; a < 8; a++) {
            double ang = rng.nextDouble() * Math.PI * 2;
            double r = Math.sqrt(rng.nextDouble()) * radius;
            int x = center.getX() + (int) Math.round(Math.cos(ang) * r);
            int z = center.getZ() + (int) Math.round(Math.sin(ang) * r);
            BlockPos p = custom
                    ? Terrain.chestSpotScan(level, x, z, center.getY(), rng, false)
                    : Terrain.chestSpotSurface(level, x, z);
            if (p == null || nearChest(p)) continue;
            ChestBlockEntity ch = Terrain.placeChest(level, p, rng);
            if (ch == null) continue;
            occupied.add(p.asLong());
            Loot.fillZone(ch, ctx, forced);
            return true;
        }
        return false;
    }

    private static boolean nearChest(BlockPos p) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (occupied.contains(new BlockPos(p.getX() + dx, p.getY(), p.getZ() + dz).asLong())) return true;
            }
        }
        return false;
    }

    // ================= помощники =================

    private static void prepare(ServerPlayer p) {
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        p.removeAllEffects();
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(20);
    }

    private static void tp(ServerPlayer p, ServerLevel lvl, BlockPos pos) {
        p.teleportTo(lvl, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.of(), p.getYRot(), p.getXRot(), true);
    }

    private static String mmss(long sec) {
        return String.format("%d:%02d", sec / 60, sec % 60);
    }

    static void broadcast(String text) {
        if (server == null) return;
        server.getPlayerList().broadcastSystemMessage(
                Component.literal(text).withStyle(ChatFormatting.GOLD), false);
    }
}
