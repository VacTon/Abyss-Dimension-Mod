package io.github.vacton.abyss.registry;

import io.github.vacton.abyss.Abyss;
import io.github.vacton.abyss.menu.AbyssBookMenu;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;

public class ModMenus {

    public static final MenuType<AbyssBookMenu> ABYSS_BOOK = Registry.register(
            BuiltInRegistries.MENU,
            Identifier.fromNamespaceAndPath(Abyss.MOD_ID, "abyss_book"),
            new MenuType<>(AbyssBookMenu::new, FeatureFlags.VANILLA_SET));

    public static void initialize() {}
}
