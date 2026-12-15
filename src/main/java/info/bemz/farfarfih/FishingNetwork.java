package info.bemz.farfarfih;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.UUIDUtil;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.minecraft.world.item.ItemStack;

public final class FishingNetwork {
    private FishingNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(OpenFishingMinigamePayload.TYPE, OpenFishingMinigamePayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (FMLEnvironment.dist == Dist.CLIENT) {
                        FishingMinigameScreen.open(payload.difficultyTier(), payload.previewStack());
                    }
                }));
        registrar.playToClient(CancelPayload.TYPE, CancelPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (FMLEnvironment.dist == Dist.CLIENT) {
                        FishingMinigameScreen.closeFromServer();
                    }
                }));
        registrar.playToClient(PlayerPosePayload.TYPE, PlayerPosePayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (FMLEnvironment.dist == Dist.CLIENT) {
                        FishingMinigameClient.setActive(payload.playerId(), payload.active());
                    }
                }));
        registrar.playToServer(FinishPayload.TYPE, FinishPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> FishingMinigameServer.finish(context.player(), payload.won())));
        registrar.playToServer(DebugMenuPayload.TYPE, DebugMenuPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> FishingMinigameServer.setDebugMenuOpen(context.player(), payload.open())));
    }

    public record OpenFishingMinigamePayload(int difficultyTier, ItemStack previewStack) implements CustomPacketPayload {
        public static final Type<OpenFishingMinigamePayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(Farfarfih.MODID, "fishing_minigame_start"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenFishingMinigamePayload> STREAM_CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.VAR_INT, OpenFishingMinigamePayload::difficultyTier,
                        ItemStack.OPTIONAL_STREAM_CODEC, OpenFishingMinigamePayload::previewStack,
                        OpenFishingMinigamePayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record FinishPayload(boolean won) implements CustomPacketPayload {
        public static final Type<FinishPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(Farfarfih.MODID, "fishing_minigame_finish"));
        public static final StreamCodec<RegistryFriendlyByteBuf, FinishPayload> STREAM_CODEC =
                StreamCodec.composite(ByteBufCodecs.BOOL, FinishPayload::won, FinishPayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record DebugMenuPayload(boolean open) implements CustomPacketPayload {
        public static final Type<DebugMenuPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(Farfarfih.MODID, "fishing_debug_menu"));
        public static final StreamCodec<RegistryFriendlyByteBuf, DebugMenuPayload> STREAM_CODEC =
                StreamCodec.composite(ByteBufCodecs.BOOL, DebugMenuPayload::open, DebugMenuPayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record CancelPayload() implements CustomPacketPayload {
        public static final Type<CancelPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(Farfarfih.MODID, "fishing_minigame_cancel"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CancelPayload> STREAM_CODEC =
                StreamCodec.unit(new CancelPayload());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record PlayerPosePayload(java.util.UUID playerId, boolean active) implements CustomPacketPayload {
        public static final Type<PlayerPosePayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(Farfarfih.MODID, "fishing_minigame_pose"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PlayerPosePayload> STREAM_CODEC =
                StreamCodec.composite(
                        UUIDUtil.STREAM_CODEC, PlayerPosePayload::playerId,
                        ByteBufCodecs.BOOL, PlayerPosePayload::active,
                        PlayerPosePayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
