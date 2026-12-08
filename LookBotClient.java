package dev.lookbot;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;
import java.util.regex.Pattern;

public class LookBotClient implements ClientModInitializer {
    private static final String DEFAULT_NAME = "LookBot";
    private static final Pattern VALID_NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final int BOT_ENTITY_ID = -424242;

    private static LookBotPlayer bot;

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
            dispatcher.register(ClientCommands.literal("spawn")
                    .executes(ctx -> spawn(ctx.getSource(), DEFAULT_NAME))
                    .then(ClientCommands.argument("username", StringArgumentType.word())
                            .executes(ctx -> spawn(ctx.getSource(), StringArgumentType.getString(ctx, "username")))));
            dispatcher.register(ClientCommands.literal("despawn")
                    .executes(ctx -> despawn(ctx.getSource())));
        });

        // Keep the bot pinned in place and staring at the player.
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            LookBotPlayer b = bot;
            if (b == null) return;
            if (mc.level == null || mc.player == null || b.level() != mc.level || b.isRemoved()) {
                bot = null;
                return;
            }
            b.holdPosition();
            b.lookAt(mc.player.getEyePosition());
        });

        // Right-click with a shield: bot takes it, equips it in the offhand and raises it.
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!(entity instanceof LookBotPlayer b) || b != bot) return InteractionResult.PASS;

            ItemStack held = player.getItemInHand(hand);
            if (!held.is(Items.SHIELD)) {
                // Let the offhand try if it is the one holding the shield.
                if (hand == InteractionHand.MAIN_HAND && player.getOffhandItem().is(Items.SHIELD)) {
                    return InteractionResult.PASS;
                }
                return InteractionResult.CONSUME;
            }
            if (b.hasShield()) {
                player.displayClientMessage(Component.literal(b.botName() + " already has a shield."), true);
                return InteractionResult.CONSUME;
            }
            takeShield(player, hand, b);
            return InteractionResult.SUCCESS;
        });

        // The bot does not exist on the server, so don't send attacks for it.
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                entity instanceof LookBotPlayer ? InteractionResult.FAIL : InteractionResult.PASS);
    }

    private static void takeShield(Player player, InteractionHand hand, LookBotPlayer b) {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) return;
        UUID id = player.getUUID();
        // Remove the shield from the real inventory on the integrated server (it syncs back to the client).
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(id);
            if (sp == null) return;
            ItemStack stack = sp.getItemInHand(hand);
            if (!stack.is(Items.SHIELD)) return;
            ItemStack taken = stack.copyWithCount(1);
            stack.shrink(1);
            mc.execute(() -> {
                if (bot == b && !b.hasShield()) {
                    b.equipShield(taken);
                }
            });
        });
    }

    private static int spawn(FabricClientCommandSource source, String name) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSingleplayerServer() == null) {
            source.sendError(Component.literal("LookBot only works in singleplayer."));
            return 0;
        }
        if (!VALID_NAME.matcher(name).matches()) {
            source.sendError(Component.literal("Username must be 1-16 letters, numbers or underscores."));
            return 0;
        }
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) return 0;

        removeBot(level);

        Vec3 look = mc.player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z).normalize();
        double x = mc.player.getX() + flat.x * 2.5;
        double z = mc.player.getZ() + flat.z * 2.5;
        double y = Math.floor(mc.player.getY());
        for (int i = 0; i < 8; i++) {
            BlockPos below = BlockPos.containing(x, y - 1, z);
            if (!level.getBlockState(below).getCollisionShape(level, below).isEmpty()) break;
            y -= 1;
        }
        BlockPos feet = BlockPos.containing(x, y, z);
        if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()) {
            x = mc.player.getX();
            y = mc.player.getY();
            z = mc.player.getZ();
        }

        UUID uuid = UUIDUtil.createOfflinePlayerUUID(name);
        LookBotPlayer b = new LookBotPlayer(level, new GameProfile(uuid, name), name, x, y, z);
        b.setId(BOT_ENTITY_ID);
        b.lookAt(mc.player.getEyePosition());
        b.snapOldRotations();
        level.addEntity(b);
        bot = b;

        source.sendFeedback(Component.literal("Spawned " + name + "."));
        return 1;
    }

    private static int despawn(FabricClientCommandSource source) {
        Minecraft mc = Minecraft.getInstance();
        if (bot == null || mc.level == null) {
            source.sendError(Component.literal("There is no bot to despawn."));
            return 0;
        }
        removeBot(mc.level);
        source.sendFeedback(Component.literal("Despawned the bot."));
        return 1;
    }

    private static void removeBot(ClientLevel level) {
        if (bot != null) {
            level.removeEntity(bot.getId(), Entity.RemovalReason.DISCARDED);
            bot = null;
        }
    }
}
