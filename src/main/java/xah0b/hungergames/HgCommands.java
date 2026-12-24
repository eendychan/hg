package xah0b.hungergames;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

final class HgCommands {
    private HgCommands() {}

    static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("hg")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))

                .then(Commands.literal("start").executes(ctx -> {
                    String err = Game.start(ctx.getSource().getServer());
                    if (err != null) {
                        ctx.getSource().sendFailure(Component.literal(err));
                        return 0;
                    }
                    return 1;
                }))

                .then(Commands.literal("stop").executes(ctx -> {
                    if (!Game.running) {
                        ctx.getSource().sendFailure(Component.literal("Игра сейчас не идёт."));
                        return 0;
                    }
                    Game.broadcast("Игра остановлена администратором.");
                    Game.end();
                    return 1;
                }))

                .then(Commands.literal("time")
                        .executes(ctx -> {
                            ctx.getSource().sendSuccess(
                                    () -> Component.literal("Время игры: " + Settings.minutes + " мин."), false);
                            return Settings.minutes;
                        })
                        .then(Commands.argument("minutes", IntegerArgumentType.integer(1, 600))
                                .executes(ctx -> {
                                    Settings.minutes = IntegerArgumentType.getInteger(ctx, "minutes");
                                    Settings.save();
                                    ctx.getSource().sendSuccess(
                                            () -> Component.literal("Время игры: " + Settings.minutes + " мин."), true);
                                    return 1;
                                })))

                .then(Commands.literal("spawn")
                        .then(Commands.literal("random").executes(ctx -> {
                            Settings.customSpawn = false;
                            Settings.save();
                            ctx.getSource().sendSuccess(
                                    () -> Component.literal("Спавн: случайная равнина."), true);
                            return 1;
                        }))
                        .then(Commands.argument("x", IntegerArgumentType.integer(-30000000, 30000000))
                                .then(Commands.argument("y", IntegerArgumentType.integer(-2048, 2048))
                                        .then(Commands.argument("z", IntegerArgumentType.integer(-30000000, 30000000))
                                                .executes(ctx -> {
                                                    Settings.spawnX = IntegerArgumentType.getInteger(ctx, "x");
                                                    Settings.spawnY = IntegerArgumentType.getInteger(ctx, "y");
                                                    Settings.spawnZ = IntegerArgumentType.getInteger(ctx, "z");
                                                    Settings.customSpawn = true;
                                                    Settings.save();
                                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                                            "Свой спавн: " + Settings.spawnX + " " + Settings.spawnY
                                                                    + " " + Settings.spawnZ), true);
                                                    return 1;
                                                })))))
        );
    }
}
