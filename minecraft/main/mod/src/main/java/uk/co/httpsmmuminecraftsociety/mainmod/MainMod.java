package uk.co.httpsmmuminecraftsociety.mainmod;

import net.fabricmc.api.ModInitializer;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.ItemEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents;
import net.fabricmc.fabric.api.item.v1.EnchantmentEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uk.co.httpsmmuminecraftsociety.mainmod.dataget.DataLoader;
import uk.co.httpsmmuminecraftsociety.mainmod.advancements.MasteryAdvancements;
import uk.co.httpsmmuminecraftsociety.mainmod.dailies.DailyEvents;
import uk.co.httpsmmuminecraftsociety.mainmod.dailies.DailyTaskManager;
import uk.co.httpsmmuminecraftsociety.mainmod.dailies.DailyTaskRegistry;
import uk.co.httpsmmuminecraftsociety.mainmod.beacon.DynamicBeaconRange;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.DecoBlocksManager;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.ParticleEmission;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.FakeItems;
import uk.co.httpsmmuminecraftsociety.mainmod.fishing.AnimalCrossingFishShadowDisplay;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.LegacyFakeItemMigration;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.CharmsManager;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.consumable.PotionOfDisplacementCharm;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.consumable.PotionOfInsomniaCharm;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.glider.GliderFlight;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.CosmeticsManager;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.FakeItemsCommand;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.held.RedstoneRemoteCharm;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.equippable.PickaxeHeaterCharm;
import uk.co.httpsmmuminecraftsociety.mainmod.enchantment.SoulboundEnchantment;
import uk.co.httpsmmuminecraftsociety.mainmod.enchantment.GearEnchantmentSanitizer;
import uk.co.httpsmmuminecraftsociety.mainmod.enchantment.vanilla.EnchantmentSettingsManager;
import uk.co.httpsmmuminecraftsociety.mainmod.grpc.GrpcBridge;
import uk.co.httpsmmuminecraftsociety.mainmod.grpc.AdventRewardFiles;
import uk.co.httpsmmuminecraftsociety.mainmod.grpc.GameplayGrpcService;
import uk.co.httpsmmuminecraftsociety.mainmod.grpc.PlayerStatsSync;
import uk.co.httpsmmuminecraftsociety.mainmod.hopper.HopperFilter;
import uk.co.httpsmmuminecraftsociety.mainmod.inventoryview.InventoryViewCommands;
import uk.co.httpsmmuminecraftsociety.mainmod.instancedloot.InstancedLootMenus;
import uk.co.httpsmmuminecraftsociety.mainmod.claims.ClaimsManager;
import uk.co.httpsmmuminecraftsociety.mainmod.modifiers.CharmEnchanting;
import uk.co.httpsmmuminecraftsociety.mainmod.modifiers.FoodModifier;
import uk.co.httpsmmuminecraftsociety.mainmod.modifiers.LootTableModifiers;
import uk.co.httpsmmuminecraftsociety.mainmod.modifiers.anvilRework.AnvilLogic;
import uk.co.httpsmmuminecraftsociety.mainmod.money.MoneyCommand;
import uk.co.httpsmmuminecraftsociety.mainmod.magic.MagicFoodEffects;
import uk.co.httpsmmuminecraftsociety.mainmod.magic.MarshmallowRoasting;
import uk.co.httpsmmuminecraftsociety.mainmod.fishing.FishingCatches;
import uk.co.httpsmmuminecraftsociety.mainmod.metrics.MetricsServer;
import uk.co.httpsmmuminecraftsociety.mainmod.miniblocks.MiniBlockCatalog;
import uk.co.httpsmmuminecraftsociety.mainmod.miniblocks.MiniBlockCommand;
import uk.co.httpsmmuminecraftsociety.mainmod.maps.SmallMaps;
import uk.co.httpsmmuminecraftsociety.mainmod.sled.Sleds;
import uk.co.httpsmmuminecraftsociety.mainmod.snowball.SnowballMachineGun;
import uk.co.httpsmmuminecraftsociety.mainmod.size.SizeDiscs;
import uk.co.httpsmmuminecraftsociety.mainmod.recipe.MainModRecipes;
import uk.co.httpsmmuminecraftsociety.mainmod.playerpotions.PlayerDisguises;
import uk.co.httpsmmuminecraftsociety.mainmod.playerpotions.SkinColors;
import uk.co.httpsmmuminecraftsociety.mainmod.worldgen.BottomEndStoneFeature;
import uk.co.httpsmmuminecraftsociety.mainmod.thunder.ThunderRitual;
import uk.co.httpsmmuminecraftsociety.mainmod.toggles.FeatureToggles;
import uk.co.httpsmmuminecraftsociety.mainmod.performance.PerformanceSettings;
import uk.co.httpsmmuminecraftsociety.mainmod.utils.TeleportPotionUtils;
import uk.co.httpsmmuminecraftsociety.mainmod.discord.DiscordBridge;
import uk.co.httpsmmuminecraftsociety.mainmod.bigboss.BigBossManager;

import java.util.List;

public class MainMod implements ModInitializer {
	public static final String MOD_ID = "mainmod";
	public static final String RESOURCE_PACK_ID = "mmu_pack";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static final ResourceKey<PlacedFeature> ALIEN_DEBRIS = ResourceKey.create(
            Registries.PLACED_FEATURE,
            Identifier.fromNamespaceAndPath(MOD_ID, "alien_debris")
    );

    private static volatile HolderLookup.Provider registries;

	@Override
	public void onInitialize() {
		LOGGER.info("Hello MMU!");
		Registry.register(BuiltInRegistries.FEATURE_TYPE,
				Identifier.fromNamespaceAndPath(MOD_ID, "bottom_end_stone"),
				BottomEndStoneFeature.CODEC);
        BiomeModifications.addFeature(
                BiomeSelectors.foundInTheEnd(),
                GenerationStep.Decoration.UNDERGROUND_ORES,
                ALIEN_DEBRIS
        );

        DataLoader.init();
        LOGGER.info("Loaded {} mini block definitions", MiniBlockCatalog.definitions().size());

        FakeItemsCommand.init();
        AdventRewardFiles.init();
        MagicFoodEffects.init();
        MiniBlockCommand.init();
        FeatureToggles.listen(FeatureToggles.WELCOMING, enabled -> {
            MinecraftServer server = GrpcBridge.minecraftServer();
            if (server != null) server.getPlayerList().getPlayers().forEach(player -> {
                if (player.containerMenu instanceof StonecutterMenu || player.containerMenu instanceof MerchantMenu) {
                    player.closeContainer();
                }
            });
        });
        InventoryViewCommands.init();
        MoneyCommand.init();
        WebsiteCommand.init();
        PlayerStatsSync.init();
        uk.co.httpsmmuminecraftsociety.mainmod.ducks.DuckManager.init();
        KnowledgeTips.init();
        Announcements.init();
        MetricsServer.init();
        DiscordBridge.init();
        ClaimsManager.init();
        SizeDiscs.init();
        BigBossManager.init();
        DailyEvents.register();
        MainModRecipes.register();
        GliderFlight.init();
        ThunderRitual.init();

        ServerLifecycleEvents.SERVER_STARTED.register(this::registerGamerules);
        ServerLifecycleEvents.SERVER_STARTED.register(PlayerCommandWhitelist::apply);
        ServerTickEvents.END_LEVEL_TICK.register(CharmsManager::onPlayerTick);
        ServerTickEvents.END_LEVEL_TICK.register(PotionOfDisplacementCharm::tickPools);
        ServerTickEvents.END_LEVEL_TICK.register(ParticleEmission::tick);
        ServerTickEvents.END_LEVEL_TICK.register(Sleds::tick);
        ServerTickEvents.END_SERVER_TICK.register(SnowballMachineGun::tick);
        ServerChunkEvents.CHUNK_UNLOAD.register(RedstoneRemoteCharm::onChunkUnload);
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> LegacyFakeItemMigration.migrateEntity(entity));
        ServerEntityEvents.ENTITY_LOAD.register(AnimalCrossingFishShadowDisplay::discardSavedShadow);
        ServerEntityEvents.ENTITY_LOAD.register(Sleds::onEntityLoad);
        ServerEntityEvents.ENTITY_UNLOAD.register(Sleds::onEntityUnload);
        ServerEntityEvents.ENTITY_LOAD.register(PotionOfInsomniaCharm::onEntityLoad);
        ServerEntityEvents.ENTITY_UNLOAD.register(PotionOfInsomniaCharm::onEntityUnload);
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof net.minecraft.server.level.ServerPlayer player) GearEnchantmentSanitizer.sanitizePlayer(player);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			GameplayGrpcService.notifyPresentsOnJoin(handler.player);
            BigBossManager.joined(handler.player);
            GearEnchantmentSanitizer.sanitizePlayer(handler.player);
            if (FeatureToggles.isEnabled(FeatureToggles.CIRCUS)) {
                SkinColors.prefetch(handler.player.getGameProfile());
            }
            PlayerDisguises.joined(handler.player);
            LegacyFakeItemMigration.migratePlayer(handler.player);
            CharmsManager.refreshInventory(handler.player);
            MasteryAdvancements.onJoin(handler.player);
            FishingCatches.refreshCaughtFish(handler.player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            BigBossManager.left(handler.player);
            if (handler.player.fishing != null) handler.player.fishing.discard();
            MarshmallowRoasting.disconnected(handler.player);
            PlayerDisguises.disconnected(handler.player);
            PotionOfDisplacementCharm.onPlayerDisconnect(handler.player);
        });
        ServerEntityEvents.ENTITY_LOAD.register(PlayerDisguises::loaded);
        ServerPlayerEvents.AFTER_RESPAWN.register(PlayerDisguises::respawned);
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> GearEnchantmentSanitizer.sanitizePlayer(newPlayer));
        ServerLivingEntityEvents.AFTER_DEATH.register(PlayerDisguises::died);
        ServerLivingEntityEvents.AFTER_DEATH.register(MasteryAdvancements::onDeath);
        ItemEvents.USE.register(CharmsManager::onItemUse);
        ItemEvents.USE.register(MasteryAdvancements::onItemUse);
        ItemEvents.USE.register(Sleds::onUse);
        ItemEvents.USE_ON.register(CharmsManager::onItemUseOn);
        ItemEvents.USE_ON.register(DecoBlocksManager::onUseItemOn);
        ItemEvents.USE_ON.register(AnvilLogic::onUseItemOn);
        ItemEvents.USE_ON.register(Sleds::onUseOn);
        UseEntityCallback.EVENT.register(CharmsManager::onUseEntity);
        UseEntityCallback.EVENT.register(PlayerDisguises::use);
        UseEntityCallback.EVENT.register(Sleds::onUseEntity);
        UseBlockCallback.EVENT.register(DynamicBeaconRange::onUseBlock);
        UseBlockCallback.EVENT.register(DecoBlocksManager::onUseBlock);
        UseBlockCallback.EVENT.register(CosmeticsManager::onUseBlock);
        UseBlockCallback.EVENT.register(CharmsManager::onUseBlock);
        UseBlockCallback.EVENT.register(HopperFilter::onUseBlock);
        AttackBlockCallback.EVENT.register(CharmsManager::onAttackBlock);
        AttackEntityCallback.EVENT.register(CharmsManager::onAttackEntity);
        AttackEntityCallback.EVENT.register(PlayerDisguises::attack);
        AttackEntityCallback.EVENT.register(MasteryAdvancements::onAttackEntity);
        ServerPlayerEvents.COPY_FROM.register(SoulboundEnchantment::onCopyFrom);
        LootTableEvents.MODIFY_DROPS.register(LootTableModifiers::onModifyDrops);
        DefaultItemComponentEvents.MODIFY.register(FoodModifier::onDefaultItemComponentsModify);
        DefaultItemComponentEvents.MODIFY.register(context -> context.modify(Items.STICK, (builder, registries, item) -> {
            ResourceKey<TrimMaterial> rainbow = ResourceKey.create(
                    Registries.TRIM_MATERIAL, Identifier.fromNamespaceAndPath(MOD_ID, "rainbow"));
            builder.set(DataComponents.PROVIDES_TRIM_MATERIAL,
                    registries.lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(rainbow));
        }));
        DefaultItemComponentEvents.MODIFY.register(context -> context.modify(
                List.of(Items.MAP, Items.FILLED_MAP),
                (builder, item) -> builder.set(DataComponents.LORE, SmallMaps.defaultLore())
        ));
        ServerLivingEntityEvents.AFTER_DAMAGE.register(TeleportPotionUtils::onLivingEntityDamage);
        EnchantmentEvents.ALLOW_ENCHANTING.register(CharmEnchanting::onAllowEnchanting);
        PlayerBlockBreakEvents.AFTER.register(CharmsManager::onAfterBlockBreak);
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (!(level instanceof ServerLevel serverLevel) || !(state.getBlock() instanceof BedBlock)) return;
            BlockPos head = state.getValue(BedBlock.PART) == BedPart.HEAD
                    ? pos : pos.relative(state.getValue(BedBlock.FACING));
            for (var onlinePlayer : serverLevel.getServer().getPlayerList().getPlayers()) {
                var respawn = onlinePlayer.getRespawnConfig();
                if (respawn != null && !respawn.forced()
                        && respawn.respawnData().dimension().equals(level.dimension())
                        && respawn.respawnData().pos().equals(head)) {
                    onlinePlayer.setRespawnPosition(null, false);
                }
            }
        });
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            if (!(blockEntity instanceof RandomizableContainerBlockEntity container)
                    || !InstancedLootMenus.isLootCandidate(container) || player.isShiftKeyDown()) return true;
            player.sendSystemMessage(Component.literal("Hold Shift to break this loot container.").withStyle(ChatFormatting.RED));
            return false;
        });

        ServerLifecycleEvents.SERVER_STARTING.register(server -> ClaimsManager.reset());
        ServerLifecycleEvents.SERVER_STARTING.register(server -> PotionOfInsomniaCharm.clearBossFights());
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            registries = server.overworld().registryAccess();
            DailyTaskRegistry.load(registries);
            EnchantmentSettingsManager.validateLoottables(server.reloadableRegistries().lookup());
            PickaxeHeaterCharm.rebuildSmeltedDropMap(server);
            FakeItems.validate();
        });
        ServerLifecycleEvents.SERVER_STARTED.register(GrpcBridge::start);
        ServerLifecycleEvents.SERVER_STARTED.register(MetricsServer::start);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            Sleds.clear();
            PlayerDisguises.stopping();
            RedstoneRemoteCharm.clear();
            PotionOfDisplacementCharm.clearSearches();
            MetricsServer.stop();
            GrpcBridge.stop();
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            BigBossManager.tick(server);
            PlayerDisguises.tick(server);
            LegacyFakeItemMigration.tick(server);
            MetricsServer.update(server);
            GrpcBridge.onServerTick();
            PlayerStatsSync.onServerTick(server);
            ClaimsManager.tickBossBars(server);
            PotionOfInsomniaCharm.tickBossFights(server);
            DailyTaskManager.tick(server);
            server.getPlayerList().getPlayers().forEach(MasteryAdvancements::tick);
        });

        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> {
            if (success) {
                registries = server.overworld().registryAccess();
                DailyTaskRegistry.load(registries);
                EnchantmentSettingsManager.validateLoottables(server.reloadableRegistries().lookup());
                PickaxeHeaterCharm.rebuildSmeltedDropMap(server);
            }
        });
    }

    private void registerGamerules(MinecraftServer server)
    {
        for (ServerLevel level : server.getAllLevels()) {
            level.getGameRules().set(GameRules.MAX_MINECART_SPEED, PerformanceSettings.DEFAULT_MINECART_SPEED_BPS, server);
            // level.getGameRules().set(GameRules.REDUCED_DEBUG_INFO, true, server);
            level.getGameRules().set(GameRules.SPAWN_PHANTOMS, false, server);
            level.getGameRules().set(GameRules.MAX_ENTITY_CRAMMING, 0, server);
        }
    }

    public static HolderLookup.Provider getRegistries() {
        HolderLookup.Provider value = registries;
        if (value == null) {
            throw new IllegalStateException(
                    "Runtime registries are not available yet. Tried to create a registry-backed fake item before the server was ready."
            );
        }
        return value;
    }
}
