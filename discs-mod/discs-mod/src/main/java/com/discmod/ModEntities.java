package com.discmod;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public final class ModEntities {
    public static EntityType<DiscProjectile> DISC;

    public static void init() {
        DISC = Registry.register(Registries.ENTITY_TYPE, new Identifier(DiscsMod.ID, "disc_projectile"),
                FabricEntityTypeBuilder.<DiscProjectile>create(SpawnGroup.MISC, DiscProjectile::new)
                        .dimensions(EntityDimensions.fixed(0.25f, 0.25f))
                       .trackRangeBlocks(64).trackedUpdateRate(1).forceTrackedVelocityUpdates(true).build());
    }
}
