package com.discmod;

import net.fabricmc.api.ModInitializer;

public class DiscsMod implements ModInitializer {
    public static final String ID = "discs";

    @Override
    public void onInitialize() {
        ModItems.init();
        ModRecipes.init();
        ModEntities.init();
        Networking.initServer();
        DiscManager.init();
    }
}
