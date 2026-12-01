package io.github.vacton.abyss.registry;

import io.github.vacton.abyss.Abyss;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Keys of our dimensions. The dimension itself is defined by data/abyss/dimension/the_abyss.json. */
public class ModDimensions {

    public static final ResourceKey<Level> THE_ABYSS = ResourceKey.create(Registries.DIMENSION,
            Identifier.fromNamespaceAndPath(Abyss.MOD_ID, "the_abyss"));

    private ModDimensions() {}
}
