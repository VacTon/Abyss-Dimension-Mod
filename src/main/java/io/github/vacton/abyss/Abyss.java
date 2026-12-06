package io.github.vacton.abyss;

import io.github.vacton.abyss.entity.AbyssZombie;
import io.github.vacton.abyss.network.ModNetworking;
import io.github.vacton.abyss.registry.ModBlocks;
import io.github.vacton.abyss.registry.ModEntities;
import io.github.vacton.abyss.registry.ModFluids;
import io.github.vacton.abyss.registry.ModItems;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import io.github.vacton.abyss.command.AbyssCommands;
import io.github.vacton.abyss.controller.EssenceService;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import io.github.vacton.abyss.controller.AbyssEntryController;
import io.github.vacton.abyss.registry.ModMenus;

public class Abyss implements ModInitializer {

    public static final String MOD_ID = "abyss";
    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        ModFluids.initialize();
        ModBlocks.initialize();

        ModItems.initialize();
        ModMenus.initialize();
        ModNetworking.initialize();
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(entries -> {
                    entries.accept(ModItems.ABYSS_LIQUID_BUCKET);
                    entries.accept(ModItems.OPUS_TENEBRARUM);
                });

        ModEntities.initialize();
        FabricDefaultAttributeRegistry.register(ModEntities.ABYSS_ZOMBIE, AbyssZombie.createAbyssAttributes());
        SpawnPlacements.register(ModEntities.ABYSS_ZOMBIE, SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Monster::checkAnyLightMonsterSpawnRules);


        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.BUILDING_BLOCKS)
                .register(entries -> entries.accept(ModBlocks.ABYSS_BLOCK));

        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.NATURAL_BLOCKS)
                .register(entries -> entries.accept(ModBlocks.SCHISTOSTEGA));

        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS)
                .register(entries -> {
                    entries.accept(ModItems.DARKNESS_ESSENCE);
                    entries.accept(ModItems.SCHISTOSTEGA_LENS);
                });

        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT)
                .register(entries -> entries.accept(ModItems.SCHISTOSTEGA_GOGGLES));

        ServerEntityEvents.EQUIPMENT_CHANGE.register((entity, slot, previous, next) -> {
            if (slot == EquipmentSlot.HEAD
                    && previous.is(ModItems.SCHISTOSTEGA_GOGGLES)
                    && !next.is(ModItems.SCHISTOSTEGA_GOGGLES)) {
                entity.removeEffect(MobEffects.NIGHT_VISION);
            }
        });

        // 0-1 Darkness Essence in End City chests.
        LootTableEvents.MODIFY.register((key, tableBuilder, source, registries) -> {
            if (source.isBuiltin() && BuiltInLootTables.END_CITY_TREASURE.equals(key)) {
                tableBuilder.withPool(LootPool.lootPool()
                        .setRolls(ConstantValue.exactly(1.0f))
                        .add(LootItem.lootTableItem(ModItems.DARKNESS_ESSENCE)
                                .apply(SetItemCountFunction.setCount(UniformGenerator.between(0.0f, 1.0f)))));
            }
        });

        // Database: open when the world starts, close when it stops.
        ServerLifecycleEvents.SERVER_STARTED.register(EssenceService::start);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> EssenceService.stop());

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            EssenceService service = EssenceService.get();
            if (service != null) service.onPlayerJoin(handler.getPlayer());
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            EssenceService service = EssenceService.get();
            if (service != null) service.onPlayerLeave(handler.getPlayer());
        });

    // Test-only commands, delete with AbyssCommands later.
        CommandRegistrationCallback.EVENT.register(AbyssCommands::register);

        AbyssEntryController.register();
    }
}