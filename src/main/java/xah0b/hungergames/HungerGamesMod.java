package xah0b.hungergames;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class HungerGamesMod implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("hungergames");

    @Override
    public void onInitialize() {
        Settings.load();

        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess, environment) -> HgCommands.register(dispatcher));

        ServerTickEvents.END_SERVER_TICK.register(Game::tick);

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            if (Game.running) Game.end();
        });

        // Запрет зажигать портал в ад и активировать портал в энд
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!Game.running) return InteractionResult.PASS;
            ItemStack st = player.getItemInHand(hand);
            BlockState bs = world.getBlockState(hit.getBlockPos());
            boolean netherTry = (st.is(Items.FLINT_AND_STEEL) || st.is(Items.FIRE_CHARGE)) && bs.is(Blocks.OBSIDIAN);
            boolean endTry = st.is(Items.ENDER_EYE) && bs.is(Blocks.END_PORTAL_FRAME);
            if (netherTry || endTry) {
                if (player instanceof ServerPlayer sp) {
                    sp.sendSystemMessage(Component.literal("Порталы во время игры запрещены")
                            .withStyle(ChatFormatting.RED), true);
                }
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (Game.running && entity instanceof ServerPlayer p) Game.onDeath(p);
        });

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (Game.running) Game.onRespawn(newPlayer);
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (Game.running) Game.onLeave(handler.getPlayer());
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (Game.running) Game.onJoin(handler.getPlayer());
        });
    }
}
