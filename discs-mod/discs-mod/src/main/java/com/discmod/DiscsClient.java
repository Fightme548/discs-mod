package com.discmod;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.entity.FlyingItemEntityRenderer;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class DiscsClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(ModEntities.DISC, FlyingItemEntityRenderer::new);

        KeyBinding toggle = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.discs.toggle_ban", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, "category.discs"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggle.wasPressed()) {
                if (client.player != null)
                    ClientPlayNetworking.send(Networking.TOGGLE, PacketByteBufs.create());
            }
        });
    }
}
