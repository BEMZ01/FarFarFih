package info.bemz.farfarfih;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.ItemAbilities;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class FishingMinigameServer {
    private static final TagKey<net.minecraft.world.item.Item> FISHING_FISH_TAG =
            itemTag("fishing_fish");
    private static final TagKey<net.minecraft.world.item.Item> FISHING_TREASURE_TAG =
            itemTag("fishing_treasure");
    private static final TagKey<net.minecraft.world.item.Item> FISHING_JUNK_TAG =
            itemTag("fishing_junk");
    private static final long PENDING_CATCH_TTL_TICKS = 1_200;
    private static final long ACTIVE_MINIGAME_TIMEOUT_MILLIS = 30_000L;
    private static final Map<UUID, PendingCatch> PENDING_CATCHES = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> ACTIVE_MINIGAME_START_TIMES = new ConcurrentHashMap<>();
    private static final Map<UUID, DebugMenuOpen> DEBUG_MENU_OPEN_TIMES = new ConcurrentHashMap<>();
    private static final Map<UUID, FishingHook> ACTIVE_BOBBERS = new ConcurrentHashMap<>();

    private FishingMinigameServer() {}

    public static void onItemFished(ItemFishedEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        FishingHook hook = event.getHookEntity();
        Vec3 bobberPosition = hook.position();
        List<ItemStack> drops = event.getDrops().stream()
                .filter(stack -> !stack.isEmpty())
                .map(ItemStack::copy)
                .toList();
        ItemStack previewStack = drops.stream()
                .max((first, second) -> Integer.compare(difficultyFor(first).tier(), difficultyFor(second).tier()))
                .orElse(ItemStack.EMPTY);
        LootDifficulty lootDifficulty = difficultyFor(previewStack);

        if (startMinigame(player, drops, 0, lootDifficulty.tier(), bobberPosition,
                fishingRodInHands(player), hook)) {
            event.setCanceled(true);
        }
    }

    public static boolean startForCommand(ServerPlayer player, int difficultyTier, ItemStack reward, int experience) {
        List<ItemStack> drops = reward.isEmpty() ? List.of() : List.of(reward.copy());
        return startMinigame(player, drops, experience, difficultyTier, null, ItemStack.EMPTY, null);
    }

    private static boolean startMinigame(
            ServerPlayer player, List<ItemStack> drops, int experience, int difficultyTier, Vec3 bobberPosition,
            ItemStack fishingRod, FishingHook fishingHook) {
        UUID playerId = player.getUUID();
        if (ACTIVE_MINIGAME_START_TIMES.containsKey(playerId)) {
            return false;
        }

        ItemStack previewStack = drops.stream().filter(stack -> !stack.isEmpty())
                .findFirst().orElse(ItemStack.EMPTY);
        long startedAt = player.level().getGameTime();
        PENDING_CATCHES.put(playerId, new PendingCatch(
                drops.stream().map(ItemStack::copy).toList(), experience, startedAt,
                startedAt + PENDING_CATCH_TTL_TICKS, fishingRod.copy(), fishingHook));
        ACTIVE_MINIGAME_START_TIMES.put(playerId, System.currentTimeMillis());
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new FishingNetwork.PlayerPosePayload(playerId, true));
        PacketDistributor.sendToPlayer(player,
                new FishingNetwork.OpenFishingMinigamePayload(
                        Math.max(0, Math.min(4, difficultyTier)), previewStack.copy()));
        if (bobberPosition != null) {
            player.server.execute(() -> restoreBobber(player, bobberPosition));
        }
        return true;
    }

    public static void finish(net.minecraft.world.entity.player.Player player, boolean won) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }

        ACTIVE_MINIGAME_START_TIMES.remove(serverPlayer.getUUID());
        DEBUG_MENU_OPEN_TIMES.remove(serverPlayer.getUUID());
        FishingHook activeBobber = ACTIVE_BOBBERS.get(serverPlayer.getUUID());
        Vec3 bobberPosition = activeBobber != null && !activeBobber.isRemoved()
                ? activeBobber.position()
                : serverPlayer.position();
        clearBobber(serverPlayer);
        PendingCatch pending = PENDING_CATCHES.remove(serverPlayer.getUUID());
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(serverPlayer,
                new FishingNetwork.PlayerPosePayload(serverPlayer.getUUID(), false));
        if (pending == null || serverPlayer.level().getGameTime() > pending.expiresAt()) {
            return;
        }

        if (won && serverPlayer.level().getGameTime() - pending.startedAt() < Config.minimumWinTicks()) {
            spawnOutcomeParticles(serverPlayer, bobberPosition, false);
            playServerSound(serverPlayer, SoundEvents.LEASH_KNOT_BREAK, 1.0F);
            return;
        }

        if (won) {
            if (pending.fishingHook() != null) {
                CriteriaTriggers.FISHING_ROD_HOOKED.trigger(
                        serverPlayer, pending.fishingRod(), pending.fishingHook(), pending.drops());
            }
            for (ItemStack stack : pending.drops()) {
                ItemStack reward = stack.copy();
                if (!serverPlayer.getInventory().add(reward) && !reward.isEmpty()) {
                    ItemEntity droppedItem = serverPlayer.drop(reward, false);
                    if (droppedItem != null) {
                        droppedItem.setDefaultPickUpDelay();
                    }
                }
                if (pending.fishingHook() != null) {
                    if (stack.is(ItemTags.FISHES)) {
                        serverPlayer.awardStat(Stats.FISH_CAUGHT, 1);
                    }
                    serverPlayer.level().addFreshEntity(new ExperienceOrb(
                            serverPlayer.level(), serverPlayer.getX(), serverPlayer.getY() + 0.5,
                            serverPlayer.getZ() + 0.5, serverPlayer.getRandom().nextInt(6) + 1));
                }
            }
            if (pending.fishingHook() == null) {
                serverPlayer.giveExperiencePoints(pending.experience());
            }
            spawnOutcomeParticles(serverPlayer, bobberPosition, true);
        } else {
            spawnOutcomeParticles(serverPlayer, bobberPosition, false);
        }
    }

    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID playerId = event.getEntity().getUUID();
        PENDING_CATCHES.remove(playerId);
        ACTIVE_MINIGAME_START_TIMES.remove(playerId);
        DEBUG_MENU_OPEN_TIMES.remove(playerId);
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            clearBobber(serverPlayer);
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(serverPlayer,
                    new FishingNetwork.PlayerPosePayload(playerId, false));
        }
    }

    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity instanceof ServerPlayer player && ACTIVE_MINIGAME_START_TIMES.containsKey(player.getUUID())) {
            event.setCanceled(true);
        }
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        UUID playerId = player.getUUID();
        Long startedAt = ACTIVE_MINIGAME_START_TIMES.get(playerId);
        if (startedAt == null || DEBUG_MENU_OPEN_TIMES.containsKey(playerId)
                || System.currentTimeMillis() - startedAt <= ACTIVE_MINIGAME_TIMEOUT_MILLIS) {
            return;
        }

        if (ACTIVE_MINIGAME_START_TIMES.remove(playerId, startedAt)) {
            PENDING_CATCHES.remove(playerId);
            DEBUG_MENU_OPEN_TIMES.remove(playerId);
            FishingHook activeBobber = ACTIVE_BOBBERS.get(playerId);
            Vec3 bobberPosition = activeBobber != null && !activeBobber.isRemoved()
                    ? activeBobber.position()
                    : player.position();
            clearBobber(player);
            spawnOutcomeParticles(player, bobberPosition, false);
            PacketDistributor.sendToPlayer(player, new FishingNetwork.CancelPayload());
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                    new FishingNetwork.PlayerPosePayload(playerId, false));
            playServerSound(player, SoundEvents.LEASH_KNOT_BREAK, 1.0F);
        }
    }

    public static void setDebugMenuOpen(net.minecraft.world.entity.player.Player player, boolean open) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }

        UUID playerId = serverPlayer.getUUID();
        if (!ACTIVE_MINIGAME_START_TIMES.containsKey(playerId)) {
            return;
        }

        if (open) {
            DEBUG_MENU_OPEN_TIMES.putIfAbsent(playerId,
                    new DebugMenuOpen(System.currentTimeMillis(), serverPlayer.level().getGameTime()));
            return;
        }

        DebugMenuOpen openedAt = DEBUG_MENU_OPEN_TIMES.remove(playerId);
        if (openedAt != null) {
            long pausedDurationMillis = System.currentTimeMillis() - openedAt.openedAtMillis();
            ACTIVE_MINIGAME_START_TIMES.computeIfPresent(
                    playerId, (ignored, startedAt) -> startedAt + pausedDurationMillis);
            long pausedDurationTicks = serverPlayer.level().getGameTime() - openedAt.openedAtGameTime();
            PENDING_CATCHES.computeIfPresent(playerId, (ignored, pending) -> new PendingCatch(
                    pending.drops(), pending.experience(), pending.startedAt() + pausedDurationTicks,
                    pending.expiresAt() + pausedDurationTicks, pending.fishingRod(), pending.fishingHook()));
        }
    }

    private static ItemStack fishingRodInHands(ServerPlayer player) {
        ItemStack mainHand = player.getMainHandItem();
        if (mainHand.canPerformAction(ItemAbilities.FISHING_ROD_CAST)) {
            return mainHand.copy();
        }

        ItemStack offHand = player.getOffhandItem();
        if (offHand.canPerformAction(ItemAbilities.FISHING_ROD_CAST)) {
            return offHand.copy();
        }

        return Items.FISHING_ROD.getDefaultInstance();
    }

    private static void restoreBobber(ServerPlayer player, Vec3 position) {
        UUID playerId = player.getUUID();
        if (!ACTIVE_MINIGAME_START_TIMES.containsKey(playerId)
                || player.isRemoved()
                || player.fishing != null
                || !player.getMainHandItem().canPerformAction(ItemAbilities.FISHING_ROD_CAST)
                && !player.getOffhandItem().canPerformAction(ItemAbilities.FISHING_ROD_CAST)) {
            return;
        }

        FishingHook bobber = new FishingHook(player, player.level(), 0, 0);
        bobber.setPos(position);
        bobber.setDeltaMovement(Vec3.ZERO);
        if (player.level().addFreshEntity(bobber)) {
            ACTIVE_BOBBERS.put(playerId, bobber);
        } else {
            bobber.discard();
        }
    }

    private static void clearBobber(ServerPlayer player) {
        FishingHook bobber = ACTIVE_BOBBERS.remove(player.getUUID());
        if (bobber != null && !bobber.isRemoved()) {
            bobber.discard();
        }
    }

    private static void spawnOutcomeParticles(ServerPlayer player, Vec3 bobberPosition, boolean caught) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }

        Vec3 playerPosition = player.position().add(0, 0.9, 0);
        if (caught) {
            spawnSplash(level, playerPosition);
            spawnSplash(level, bobberPosition);
            return;
        }

        BlockParticleOption wood = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_PLANKS.defaultBlockState());
        ItemParticleOption fishingRod = new ItemParticleOption(ParticleTypes.ITEM, Items.FISHING_ROD.getDefaultInstance());
        spawnBreakParticles(level, playerPosition, wood, fishingRod);
        spawnBreakParticles(level, bobberPosition, wood, fishingRod);
    }

    private static void spawnSplash(ServerLevel level, Vec3 position) {
        level.sendParticles(ParticleTypes.SPLASH, position.x, position.y, position.z,
                18, 0.28, 0.12, 0.28, 0.08);
        level.sendParticles(ParticleTypes.BUBBLE, position.x, position.y, position.z,
                8, 0.18, 0.16, 0.18, 0.04);
    }

    private static void spawnBreakParticles(
            ServerLevel level, Vec3 position, BlockParticleOption wood, ItemParticleOption fishingRod) {
        level.sendParticles(wood, position.x, position.y, position.z, 14, 0.22, 0.22, 0.22, 0.12);
        level.sendParticles(fishingRod, position.x, position.y, position.z, 6, 0.16, 0.18, 0.16, 0.08);
    }

    private static void playServerSound(ServerPlayer player, net.minecraft.sounds.SoundEvent sound, float pitch) {
        if (Config.soundsEnabled()) {
            player.playNotifySound(sound, SoundSource.PLAYERS, Config.soundVolume(), pitch);
        }
    }

    private static LootDifficulty difficultyFor(ItemStack stack) {
        if (stack.isEmpty()) {
            return new LootDifficulty(LootCategory.FISH, FishingRarity.COMMON.ordinal());
        }

        LootCategory category = classifyLoot(stack);

        int categoryTier = switch (category) {
            case FISH, TREASURE, OTHER -> 0;
            case JUNK -> 1;
        };
        int tier = Math.max(rarityTier(stack), categoryTier);
        return new LootDifficulty(category, tier);
    }

    private static LootCategory classifyLoot(ItemStack stack) {
        if (stack.is(ItemTags.FISHES) || stack.is(FISHING_FISH_TAG)) {
            return LootCategory.FISH;
        }
        if (stack.is(FISHING_TREASURE_TAG)
                || stack.isEnchanted()
                || stack.getItem().getEnchantmentValue() > 0
                || stack.getRarity().ordinal() >= net.minecraft.world.item.Rarity.RARE.ordinal()) {
            return LootCategory.TREASURE;
        }
        if (stack.is(FISHING_JUNK_TAG)) {
            return LootCategory.JUNK;
        }
        return LootCategory.OTHER;
    }

    private static TagKey<net.minecraft.world.item.Item> itemTag(String name) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Farfarfih.MODID, name));
    }

    private static int rarityTier(ItemStack stack) {
        return switch (stack.getRarity().getSerializedName()) {
            case "uncommon" -> FishingRarity.UNCOMMON.ordinal();
            case "rare" -> FishingRarity.RARE.ordinal();
            case "epic" -> FishingRarity.EPIC.ordinal();
            case "legendary" -> FishingRarity.LEGENDARY.ordinal();
            default -> FishingRarity.COMMON.ordinal();
        };
    }

    private record PendingCatch(
            List<ItemStack> drops, int experience, long startedAt, long expiresAt,
            ItemStack fishingRod, FishingHook fishingHook) {}

    private record DebugMenuOpen(long openedAtMillis, long openedAtGameTime) {}

    private record LootDifficulty(LootCategory category, int tier) {}

    private enum LootCategory {
        FISH,
        TREASURE,
        JUNK,
        OTHER
    }

    private enum FishingRarity {
        COMMON,
        UNCOMMON,
        RARE,
        EPIC,
        LEGENDARY
    }
}
