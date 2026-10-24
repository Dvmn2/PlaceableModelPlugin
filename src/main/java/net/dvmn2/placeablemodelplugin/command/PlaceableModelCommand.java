package net.dvmn2.placeablemodelplugin.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.dvmn2.placeablemodelplugin.Lang;
import net.dvmn2.placeablemodelplugin.Permissions;
import net.dvmn2.placeablemodelplugin.PlaceableModelPlugin;
import net.dvmn2.placeablemodelplugin.config.DefinitionRegistry;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.command.CommandSender;

import java.util.function.Supplier;

/**
 * Brigadier command {@code /placeablemodel} (alias {@code /pmodel}).
 * <pre>
 * /placeablemodel            show usage                     placeablemodel.reload
 * /placeablemodel reload     reload config.yml              placeablemodel.reload
 * </pre>
 */
public final class PlaceableModelCommand {

    public static final String LABEL = "placeablemodel";

    private final PlaceableModelPlugin plugin;
    private final Supplier<DefinitionRegistry> registry;

    public PlaceableModelCommand(PlaceableModelPlugin plugin, Supplier<DefinitionRegistry> registry) {
        this.plugin = plugin;
        this.registry = registry;
    }

    /** Builds the command tree. */
    public LiteralCommandNode<CommandSourceStack> build() {
        return Commands.literal(LABEL)
                .requires(source -> source.getSender().hasPermission(Permissions.RELOAD))
                .executes(context -> {
                    CommandSender sender = context.getSource().getSender();
                    sender.sendMessage(Lang.get(Lang.Key.USAGE, sender));
                    return Command.SINGLE_SUCCESS;
                })
                .then(Commands.literal("reload")
                        .requires(source -> source.getSender().hasPermission(Permissions.RELOAD))
                        .executes(context -> {
                            CommandSender sender = context.getSource().getSender();
                            plugin.reloadAll();
                            sender.sendMessage(Lang.get(Lang.Key.RELOADED, sender,
                                    Placeholder.unparsed("count", String.valueOf(registry.get().size()))));
                            return Command.SINGLE_SUCCESS;
                        }))
                .build();
    }
}
