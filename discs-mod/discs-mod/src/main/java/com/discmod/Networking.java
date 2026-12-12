package com.discmod;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public final class Networking {
    public static final Identifier TOGGLE = new Identifier(DiscsMod.ID, "toggle_ban");
    public static final String OFF_TAG = "god_disc_ban_off";

    public static boolean banningEnabled(ServerPlayerEntity p) {
        return !p.getCommandTags().contains(OFF_TAG);
    }

    public static void initServer() {
        ServerPlayNetworking.registerGlobalReceiver(TOGGLE, (server, player, handler, buf, sender) ->
            server.execute(() -> {
                if (banningEnabled(player)) player.addCommandTag(OFF_TAG);
                else player.removeScoreboardTag(OFF_TAG);
                player.sendMessage(Text.literal("God Disc banning: "
                        + (banningEnabled(player) ? "ON" : "OFF")), true);
            }));
    }
}
