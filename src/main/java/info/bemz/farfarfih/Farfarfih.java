package info.bemz.farfarfih;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

import java.util.function.Supplier;
import net.neoforged.neoforge.common.NeoForge;

@Mod(Farfarfih.MODID)
public class Farfarfih {
    public static final String MODID = "farfarfih";

    public Farfarfih(IEventBus modEventBus, ModContainer modContainer) {
        modEventBus.addListener(FishingNetwork::register);

        NeoForge.EVENT_BUS.addListener(FishingMinigameServer::onItemFished);
        NeoForge.EVENT_BUS.addListener(FishingMinigameServer::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(FishingMinigameServer::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(FishingMinigameServer::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(FishingMinigameCommands::register);

        modContainer.registerConfig(ModConfig.Type.SERVER, Config.SPEC);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            Supplier<IConfigScreenFactory> configScreenFactory =
                    () -> (container, parent) -> new FishingConfigScreen(parent);
            modContainer.registerExtensionPoint(IConfigScreenFactory.class, configScreenFactory);
        }
    }
}
