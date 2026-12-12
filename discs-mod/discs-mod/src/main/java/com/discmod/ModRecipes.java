package com.discmod;

import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public final class ModRecipes {
    public static RecipeSerializer<UniqueDiscRecipe> UNIQUE_DISC;

    public static void init() {
        UNIQUE_DISC = Registry.register(Registries.RECIPE_SERIALIZER,
                new Identifier(DiscsMod.ID, "unique_disc"), new UniqueDiscRecipe.Serializer());
    }
}
