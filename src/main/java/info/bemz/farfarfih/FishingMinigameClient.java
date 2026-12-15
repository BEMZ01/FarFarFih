package info.bemz.farfarfih;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

@EventBusSubscriber(modid = Farfarfih.MODID, value = Dist.CLIENT)
public final class FishingMinigameClient {
    private static final Set<UUID> ACTIVE_PLAYERS = ConcurrentHashMap.newKeySet();

    private FishingMinigameClient() {}

    public static void registerConfigScreenFactory(ModContainer modContainer) {
        Supplier<IConfigScreenFactory> configScreenFactory =
                () -> (container, parent) -> new FishingConfigScreen(parent);
        modContainer.registerExtensionPoint(IConfigScreenFactory.class, configScreenFactory);
    }

    public static void open(int difficultyTier, ItemStack previewStack) {
        FishingMinigameScreen.open(difficultyTier, previewStack);
    }

    public static void close() {
        FishingMinigameScreen.closeFromServer();
    }

    public static void setActive(UUID playerId, boolean active) {
        if (active) {
            ACTIVE_PLAYERS.add(playerId);
        } else {
            ACTIVE_PLAYERS.remove(playerId);
        }
    }

    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        if (!ACTIVE_PLAYERS.contains(player.getUUID())) {
            return;
        }

        PlayerModel<?> model = event.getRenderer().getModel();
        if (player.getMainArm() == HumanoidArm.RIGHT) {
            model.rightArmPose = HumanoidModel.ArmPose.THROW_SPEAR;
        } else {
            model.leftArmPose = HumanoidModel.ArmPose.THROW_SPEAR;
        }
    }

    @SubscribeEvent
    public static void onRenderGuiLayer(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(VanillaGuiLayers.CROSSHAIR)
                && Minecraft.getInstance().screen instanceof FishingMinigameScreen) {
            event.setCanceled(true);
        }
    }
}
