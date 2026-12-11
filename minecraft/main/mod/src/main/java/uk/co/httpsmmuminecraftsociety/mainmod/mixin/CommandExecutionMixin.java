package uk.co.httpsmmuminecraftsociety.mainmod.mixin;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.CommandResultCallback;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import uk.co.httpsmmuminecraftsociety.mainmod.commands.CommandExecutionLogger;
import uk.co.httpsmmuminecraftsociety.mainmod.PlayerCommandWhitelist;

import java.util.ArrayDeque;
import java.util.Deque;

@Mixin(Commands.class)
public final class CommandExecutionMixin {
    private static final ThreadLocal<Deque<CommandResultCallback>> mainmod$commandOutcomes =
            ThreadLocal.withInitial(ArrayDeque::new);

    @ModifyVariable(method = "performCommand", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static CommandSourceStack mainmod$attachCommandOutcome(
            CommandSourceStack source,
            CommandSourceStack originalSource,
            net.minecraft.commands.ParseBox.Result parseResults,
            String command
    ) {
        CommandResultCallback outcome = CommandExecutionLogger.record(
                source,
                command
        );
        mainmod$commandOutcomes.get().push(outcome);
        return source.withCallback(outcome, CommandResultCallback::chain);
    }

    @Inject(method = "performCommand", at = @At("RETURN"))
    private static void mainmod$finishCommandOutcome(
            CommandSourceStack source,
            net.minecraft.commands.ParseBox.Result parseResults,
            String command,
            CallbackInfo callback
    ) {
        Deque<CommandResultCallback> outcomes = mainmod$commandOutcomes.get();
        CommandExecutionLogger.finish(outcomes.pop());
        if (outcomes.isEmpty()) mainmod$commandOutcomes.remove();
    }

    @Inject(method = "performPrefixedCommand", at = @At("HEAD"), cancellable = true)
    private void mainmod$rejectDisallowedPlayerCommand(CommandSourceStack source, String command, CallbackInfo callback) {
        if (!PlayerCommandWhitelist.mayExecute(source, command)) {
            source.sendFailure(net.minecraft.network.chat.Component.literal("That command is not available."));
            callback.cancel();
        }
    }
}
