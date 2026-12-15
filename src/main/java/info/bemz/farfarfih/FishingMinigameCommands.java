package info.bemz.farfarfih;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Locale;

public final class FishingMinigameCommands {
    private static final SimpleCommandExceptionType INVALID_RARITY =
            new SimpleCommandExceptionType(Component.literal("Rarity must be common, uncommon, rare, epic, or legendary."));

    private FishingMinigameCommands() {}

    public static void register(RegisterCommandsEvent event) {
        var itemArgument = Commands.argument("item", ItemArgument.item(event.getBuildContext()))
                .executes(context -> startWithItem(context.getSource(),
                        EntityArgument.getPlayer(context, "player"), parseRarity(context),
                        ItemArgument.getItem(context, "item"), 1, 0));
        itemArgument.then(Commands.argument("count", IntegerArgumentType.integer(1, 64))
                .executes(context -> startWithItem(context.getSource(),
                        EntityArgument.getPlayer(context, "player"), parseRarity(context),
                        ItemArgument.getItem(context, "item"),
                        IntegerArgumentType.getInteger(context, "count"), 0))
                .then(Commands.argument("experience", IntegerArgumentType.integer(0, 1000))
                        .executes(context -> startWithItem(context.getSource(),
                                EntityArgument.getPlayer(context, "player"), parseRarity(context),
                                ItemArgument.getItem(context, "item"),
                                IntegerArgumentType.getInteger(context, "count"),
                                IntegerArgumentType.getInteger(context, "experience")))));

        var rarityArgument = Commands.argument("rarity", StringArgumentType.word())
                .suggests((context, builder) -> {
                    for (Rarity rarity : Rarity.values()) {
                        builder.suggest(rarity.name().toLowerCase(Locale.ROOT));
                    }
                    return builder.buildFuture();
                })
                .executes(context -> start(context.getSource(),
                        EntityArgument.getPlayer(context, "player"), parseRarity(context), ItemStack.EMPTY, 0))
                .then(Commands.literal("xp")
                        .then(Commands.argument("experience", IntegerArgumentType.integer(0, 1000))
                                .executes(context -> start(context.getSource(),
                                        EntityArgument.getPlayer(context, "player"), parseRarity(context),
                                        ItemStack.EMPTY, IntegerArgumentType.getInteger(context, "experience")))))
                .then(itemArgument);
        event.getDispatcher().register(Commands.literal("farfarfih")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("start")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(rarityArgument))));
    }

    private static int startWithItem(
            net.minecraft.commands.CommandSourceStack source, ServerPlayer player, Rarity rarity,
            ItemInput itemInput, int count, int experience) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return start(source, player, rarity, itemInput.createItemStack(count, false), experience);
    }

    private static int start(
            net.minecraft.commands.CommandSourceStack source, ServerPlayer player, Rarity rarity,
            ItemStack reward, int experience) {
        if (!FishingMinigameServer.startForCommand(player, rarity.ordinal(), reward, experience)) {
            source.sendFailure(Component.literal(player.getGameProfile().getName()
                    + " already has an active fishing minigame."));
            return 0;
        }
        String rewardText = reward.isEmpty() ? "no item reward" : reward.getCount() + " " + reward.getHoverName().getString();
        source.sendSuccess(() -> Component.literal("Started a " + rarity.name().toLowerCase(Locale.ROOT)
                + " fishing minigame for " + player.getGameProfile().getName() + " (" + rewardText
                + ", " + experience + " XP)."), true);
        return 1;
    }

    private static Rarity parseRarity(com.mojang.brigadier.context.CommandContext<?> context)
            throws CommandSyntaxException {
        String value = context.getArgument("rarity", String.class);
        try {
            return Rarity.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw INVALID_RARITY.create();
        }
    }

    private enum Rarity {
        COMMON,
        UNCOMMON,
        RARE,
        EPIC,
        LEGENDARY
    }
}
