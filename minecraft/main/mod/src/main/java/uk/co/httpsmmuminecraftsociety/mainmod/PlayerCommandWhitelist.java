package uk.co.httpsmmuminecraftsociety.mainmod;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionProviderCheck;
import uk.co.httpsmmuminecraftsociety.mainmod.mixin.CommandNodeAccessor;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

public final class PlayerCommandWhitelist {
    private static final Set<String> ALLOWED_COMMANDS = Set.of("announcements", "tell", "tip", "website");

    private PlayerCommandWhitelist() {}

    public static void init() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> apply(dispatcher));
    }

    private static void apply(CommandDispatcher<CommandSourceStack> dispatcher) {
        makeTellIndependent(dispatcher);

        for (CommandNode<CommandSourceStack> command : dispatcher.getRoot().getChildren()) {
            Predicate<CommandSourceStack> requirement = command.getRequirement();
            if (!ALLOWED_COMMANDS.contains(command.getName())
                    && requirement == PermissionProviderCheck.ALWAYS_PASS) {
                ((CommandNodeAccessor<CommandSourceStack>) command).mainmod$setRequirement(
                        Commands.hasPermission(CommandPermissionLevels.LEVEL_MODERATORS));
            }
        }
    }

    public static boolean mayExecute(CommandSourceStack source, String command) {
        if (isOperator(source)) return true;
        String stripped = command.strip().replaceFirst("^/+", "");
        String root = stripped.split("\\s+", 2)[0];
        return ALLOWED_COMMANDS.contains(root);
    }

    private static boolean isOperator(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        return player == null || source.getServer().getPlayerList().isOp(player.nameAndId());
    }

    private static void makeTellIndependent(CommandDispatcher<CommandSourceStack> dispatcher) {
        CommandNode<CommandSourceStack> tell = dispatcher.getRoot().getChild("tell");
        CommandNode<CommandSourceStack> msg = dispatcher.getRoot().getChild("msg");
        if (tell == null || msg == null || tell.getRedirect() != msg) return;

        for (CommandNode<CommandSourceStack> child : List.copyOf(msg.getChildren())) tell.addChild(child);
        ((CommandNodeAccessor<CommandSourceStack>) tell).mainmod$setRedirect(null);
    }
}
