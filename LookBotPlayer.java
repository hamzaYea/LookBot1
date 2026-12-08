package dev.lookbot;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Client-only fake player that never moves and always faces the real player. */
public final class LookBotPlayer extends RemotePlayer {
    private final String botName;
    private final double ax, ay, az;

    public LookBotPlayer(ClientLevel level, GameProfile profile, String botName, double x, double y, double z) {
        super(level, profile);
        this.botName = botName;
        this.ax = x;
        this.ay = y;
        this.az = z;
        this.setPos(x, y, z);
    }

    public String botName() {
        return botName;
    }

    public boolean hasShield() {
        return this.getItemBySlot(EquipmentSlot.OFFHAND).is(Items.SHIELD);
    }

    public void equipShield(ItemStack shield) {
        this.setItemSlot(EquipmentSlot.OFFHAND, shield);
    }

    /** Pin the bot in place (undo any pushing). */
    public void holdPosition() {
        this.setPos(ax, ay, az);
        this.setDeltaMovement(Vec3.ZERO);
    }

    /** Turn head and body so the bot looks straight at the target point. */
    public void lookAt(Vec3 target) {
        Vec3 eyes = this.getEyePosition();
        double dx = target.x - eyes.x;
        double dy = target.y - eyes.y;
        double dz = target.z - eyes.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        this.setYRot(yaw);
        this.setXRot(pitch);
        this.setYHeadRot(yaw);
        this.setYBodyRot(yaw);
    }

    /** Avoid a one-frame spin right after spawning. */
    public void snapOldRotations() {
        this.yBodyRotO = this.yBodyRot;
        this.yHeadRotO = this.yHeadRot;
    }

    // The bot only exists on the client, so the "using item" flag the server would
    // normally sync never gets set. Report it ourselves so the shield is raised.
    @Override
    public boolean isUsingItem() {
        return hasShield();
    }

    @Override
    public InteractionHand getUsedItemHand() {
        return InteractionHand.OFF_HAND;
    }

    @Override
    public ItemStack getUseItem() {
        return this.getItemBySlot(EquipmentSlot.OFFHAND);
    }
}
