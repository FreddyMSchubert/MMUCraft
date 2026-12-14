package uk.co.httpsmmuminecraftsociety.mainmod;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.permission.v1.PermissionContext;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionProviderCheck;
import uk.co.httpsmmuminecraftsociety.mainmod.mixin.CommandNodeAccessor;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

public final class PlayerCommandWhitelist {
    private static final Set<String> ALLOWED_COMMANDS = Set.of("announcements", "tell", "tip", "trigger", "website");

    private PlayerCommandWhitelist() {}

    public static void init() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> apply(dispatcher));
    }

    private static void apply(CommandDispatcher<CommandSourceStack> dispatcher) {
        makeTellIndependent(dispatcher);

        for (CommandNode<CommandSourceStack> command : dispatcher.getRoot().getChildren()) {
            if (ALLOWED_COMMANDS.contains(command.getName())) continue;

            Predicate<CommandSourceStack> originalRequirement = command.getRequirement();
            ((CommandNodeAccessor<CommandSourceStack>) command).mainmod$setRequirement(
                    PermissionPredicates.custom(context -> {
                        CommandSourceStack source = context.get(PermissionContext.COMMAND_SOURCE_STACK);
                        if (source != null) return originalRequirement.test(source) && isOperator(source);

                        PermissionLevel level = context.permissionLevel();
                        return level.isEqualOrHigherThan(PermissionLevel.MODERATORS)
                                && (!(originalRequirement instanceof PermissionProviderCheck<?> check)
                                || check.test().check(LevelBasedPermissionSet.forLevel(level)));
                    }, false)
            );
        }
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
