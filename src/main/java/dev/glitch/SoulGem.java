package dev.glitch;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Deque;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public final class SoulGem implements ModInitializer {
    private static final Identifier ITEM_ID = Identifier.fromNamespaceAndPath("glitch", "soul_gem");
    public static final Item ITEM = Registry.register(BuiltInRegistries.ITEM, ITEM_ID,
        new Item(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM, ITEM_ID))
            .stacksTo(1)
            .fireResistant()));

    private static final List<String> POWERS = List.of("time", "space", "illusion", "shield");
    private static final Map<UUID, Long> NEXT_USE_AT = new ConcurrentHashMap<>();
    private static final long COOLDOWN_MS = 90_000L;
    private static final Map<UUID, Deque<Long>> RECENT_USES = new ConcurrentHashMap<>();
    private static long blackSkyUntil;
    private static long nextBlackSkyAt;
    private static int appearanceTick;

    private static final Set<ResourceKey<LootTable>> CHEST_TABLES = Set.of(
        chest("abandoned_mineshaft"),
        chest("ancient_city"),
        chest("bastion_treasure"),
        chest("buried_treasure"),
        chest("desert_pyramid"),
        chest("end_city_treasure"),
        chest("igloo_chest"),
        chest("jungle_temple"),
        chest("nether_bridge"),
        chest("pillager_outpost"),
        chest("ruined_portal"),
        chest("shipwreck_treasure"),
        chest("simple_dungeon"),
        chest("stronghold_library"),
        chest("woodland_mansion")
    );

    private static ResourceKey<LootTable> chest(String name) {
        return ResourceKey.create(Registries.LOOT_TABLE,
            Identifier.fromNamespaceAndPath("minecraft", "chests/" + name));
    }

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.serverboundPlay().register(SoulGemPayloads.Use.TYPE, SoulGemPayloads.Use.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SoulGemPayloads.Power.TYPE, SoulGemPayloads.Power.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SoulGemPayloads.BlackSky.TYPE, SoulGemPayloads.BlackSky.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SoulGemPayloads.Use.TYPE, (payload, context) ->
            context.server().execute(() -> useFromInventory(context.player())));
        // Soul Gems cannot remain as dropped entities; restore one to each owner if lost.
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof ItemEntity itemEntity && itemEntity.getItem().is(ITEM)) {
                itemEntity.discard();
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            applyPowerAppearance(handler.player);
            String savedPower = GlitchStory.getPower(handler.player);
            if (savedPower != null) {
                ServerPlayNetworking.send(handler.player, new SoulGemPayloads.Power(savedPower));
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++appearanceTick % 20 != 0) return;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                ensureSoulGem(player);
                applyPowerAppearance(player);
            }
        });
        LootTableEvents.MODIFY.register((key, tableBuilder, source, registries) -> {
            if (!source.isBuiltin() || !CHEST_TABLES.contains(key)) return;
            LootPool.Builder pool = LootPool.lootPool()
                .add(LootItem.lootTableItem(ITEM))
                .when(LootItemRandomChanceCondition.randomChance(0.04F));
            tableBuilder.withPool(pool);
        });

        UseItemCallback.EVENT.register((player, level, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (!stack.is(ITEM)) return InteractionResult.PASS;
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;

            String power = GlitchStory.getPower(serverPlayer);
            if (power == null) {
                String discovered = POWERS.get(ThreadLocalRandom.current().nextInt(POWERS.size()));
                if (GlitchStory.assignPower(serverPlayer, discovered)) {
                    serverPlayer.sendSystemMessage(Component.literal(
                        "§8[САМОЦВЕТ] §dСамоцвет пробудился. Ваша сила: §f" + powerName(discovered) + "§d. Она принадлежит только вам."));
                    ServerPlayNetworking.send(serverPlayer, new SoulGemPayloads.Power(discovered));
                    applyPowerAppearance(serverPlayer);
                    ServerLevel serverLevel = (ServerLevel) level;
                    serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL,
                        serverPlayer.getX(), serverPlayer.getY() + 1.0D, serverPlayer.getZ(),
                        55, 0.65D, 0.9D, 0.65D, 0.08D);
                    serverLevel.sendParticles(ParticleTypes.END_ROD,
                        serverPlayer.getX(), serverPlayer.getY() + 1.0D, serverPlayer.getZ(),
                        18, 0.45D, 0.7D, 0.45D, 0.035D);
                    serverLevel.playSound(null, serverPlayer.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                        SoundSource.PLAYERS, 1.0F, 0.55F);
                }
                return InteractionResult.SUCCESS;
            }

            long now = System.currentTimeMillis();
            long readyAt = NEXT_USE_AT.getOrDefault(serverPlayer.getUUID(), 0L);
            if (now < readyAt) {
                long seconds = Math.max(1L, (readyAt - now + 999L) / 1000L);
                serverPlayer.sendSystemMessage(Component.literal(
                    "§8[СИСТЕМА] §7Сила ещё восстанавливается: " + seconds + " сек."));
                return InteractionResult.SUCCESS;
            }

            activate(serverPlayer, (ServerLevel) level, power);
            NEXT_USE_AT.put(serverPlayer.getUUID(), now + COOLDOWN_MS);
            recordPowerUse(serverPlayer);
            return InteractionResult.SUCCESS;
        });
    }


    private static void ensureSoulGem(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).is(ITEM)) return;
        }
        if (player.getOffhandItem().is(ITEM)) return;
        player.getInventory().add(new ItemStack(ITEM));
    }

    private static void applyPowerAppearance(ServerPlayer player) {
        String power = GlitchStory.getPower(player);
        if (power == null) return;
        CustomModelData appearance = new CustomModelData(List.of(), List.of(), List.of(power), List.of());
        Component displayName = Component.literal("Самоцвет: " + powerName(power));
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(ITEM)) {
                if (!appearance.equals(stack.get(DataComponents.CUSTOM_MODEL_DATA))) {
                    stack.set(DataComponents.CUSTOM_MODEL_DATA, appearance);
                }
                if (!displayName.equals(stack.get(DataComponents.CUSTOM_NAME))) {
                    stack.set(DataComponents.CUSTOM_NAME, displayName);
                }
            }
        }
        ItemStack offhand = player.getOffhandItem();
        if (offhand.is(ITEM)) {
            if (!appearance.equals(offhand.get(DataComponents.CUSTOM_MODEL_DATA))) {
                offhand.set(DataComponents.CUSTOM_MODEL_DATA, appearance);
            }
            if (!displayName.equals(offhand.get(DataComponents.CUSTOM_NAME))) {
                offhand.set(DataComponents.CUSTOM_NAME, displayName);
            }
        }
    }

    private static void useFromInventory(ServerPlayer player) {
        boolean hasGem = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).is(ITEM)) { hasGem = true; break; }
        }
        hasGem = hasGem || player.getOffhandItem().is(ITEM);
        if (!hasGem) return;
        String power = GlitchStory.getPower(player);
        if (power == null) return;
        long now = System.currentTimeMillis();
        long readyAt = NEXT_USE_AT.getOrDefault(player.getUUID(), 0L);
        if (now < readyAt) {
            long seconds = Math.max(1L, (readyAt - now + 999L) / 1000L);
            player.sendSystemMessage(Component.literal("§8[СИСТЕМА] §7Сила ещё восстанавливается: " + seconds + " сек."));
            return;
        }
        activate(player, (ServerLevel) player.level(), power);
        NEXT_USE_AT.put(player.getUUID(), now + COOLDOWN_MS);
        recordPowerUse(player);
    }

    private static void recordPowerUse(ServerPlayer player) {
        long now = System.currentTimeMillis();
        Deque<Long> uses = RECENT_USES.computeIfAbsent(player.getUUID(), id -> new java.util.concurrent.ConcurrentLinkedDeque<>());
        uses.addLast(now);
        while (!uses.isEmpty() && now - uses.peekFirst() > 300_000L) uses.pollFirst();
        if (uses.size() >= 3 && now >= nextBlackSkyAt) {
            nextBlackSkyAt = now + 480_000L;
            blackSkyUntil = now + 25_000L;
            MinecraftServer server = ((ServerLevel) player.level()).getServer();
            if (server != null) for (ServerPlayer online : server.getPlayerList().getPlayers()) {
                ServerPlayNetworking.send(online, new SoulGemPayloads.BlackSky(25));
            }
            player.level().playSound(null, player, SoundEvents.RAID_HORN,
                SoundSource.MASTER, 2.0F, 0.65F);
        }
    }

    private static String powerName(String power) {
        return switch (power) {
            case "time" -> "Хранитель времени";
            case "space" -> "Искажённая";
            case "illusion" -> "Отражение";
            case "shield" -> "Последний щит";
            default -> "Неизвестная";
        };
    }

    private static void activate(ServerPlayer player, ServerLevel level, String power) {
        switch (power) {
            case "time" -> {
                List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(9.0D), entity -> entity != player && entity.isAlive());
                for (LivingEntity target : targets) {
                    target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 90, 5, true, false, true));
                    level.sendParticles(ParticleTypes.REVERSE_PORTAL,
                        target.getX(), target.getY() + 0.8D, target.getZ(), 8, 0.35D, 0.5D, 0.35D, 0.02D);
                }
                player.sendSystemMessage(Component.literal("§8[СИСТЕМА] §dВремя вокруг вас замедлилось."));
            }
            case "space" -> {
                boolean moved = false;
                double yaw = Math.toRadians(player.getYRot());
                double dx = -Math.sin(yaw);
                double dz = Math.cos(yaw);
                for (int distance = 7; distance >= 2; distance--) {
                    double tx = player.getX() + dx * distance;
                    double tz = player.getZ() + dz * distance;
                    AABB destination = player.getBoundingBox().move(dx * distance, 0.0D, dz * distance);
                    if (!level.noCollision(player, destination)) continue;
                    player.teleportTo(level, tx, player.getY(), tz, Set.of(),
                        player.getYRot(), player.getXRot(), false);
                    moved = true;
                    break;
                }
                if (moved) {
                    level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0D,
                        player.getZ(), 42, 0.45D, 0.7D, 0.45D, 0.12D);
                    player.sendSystemMessage(Component.literal("§8[СИСТЕМА] §dПространство уступило вам дорогу."));
                } else {
                    player.sendSystemMessage(Component.literal("§8[СИСТЕМА] §7Разлом не нашёл безопасного выхода."));
                }
            }
            case "illusion" -> {
                player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 100, 0, true, false, true));
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 100, 1, true, false, true));
                level.sendParticles(ParticleTypes.REVERSE_PORTAL,
                    player.getX(), player.getY() + 1.0D, player.getZ(), 48,
                    0.6D, 0.9D, 0.6D, 0.09D);
                player.sendSystemMessage(Component.literal("§8[СИСТЕМА] §dВаш образ растворился в помехах."));
            }
            case "shield" -> {
                player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 120, 2, true, false, true));
                player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 120, 1, true, false, true));
                level.sendParticles(ParticleTypes.END_ROD,
                    player.getX(), player.getY() + 1.0D, player.getZ(), 36,
                    0.7D, 1.0D, 0.7D, 0.025D);
                player.sendSystemMessage(Component.literal("§8[СИСТЕМА] §dПоследний щит принял удар на себя."));
            }
            default -> player.sendSystemMessage(Component.literal("§8[СИСТЕМА] §7Связь с силой нарушена."));
        }

        level.playSound(null, BlockPos.containing(player.getX(), player.getY(), player.getZ()),
            SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85F, 0.7F);
    }
}
