//? if >=26.4 {
/*package _959.server_waypoint.common.server.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.RedirectModifier;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
//? if fabric {
import net.fabricmc.fabric.api.permission.v1.PermissionContext;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
//?}
import net.minecraft.commands.CommandBox;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.FloatArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionProviderCheck;

import java.util.function.Predicate;

// The shared Brigadier tree also serves Paper. Adapt only the mod's nodes before
// Minecraft creates separate command trees for parsing and suggestions.
final class WaypointCommandTree extends CommandBox.NodeConverter<CommandSourceStack, CommandSourceStack> {
    private static final Predicate<CommandSourceStack> DEFAULT = Commands.literal("wp").getRequirement();

    @Override
    protected ArgumentType<?> convert(ArgumentType<?> type) {
        if (type instanceof StringArgumentType string) {
            return switch (string.getType()) {
                case SINGLE_WORD -> StringArgument.word();
                case QUOTABLE_PHRASE -> StringArgument.string();
                case GREEDY_PHRASE -> StringArgument.greedyString();
            };
        }
        if (type instanceof IntegerArgumentType integer) {
            return IntegerArgument.integer(integer.getMinimum(), integer.getMaximum());
        }
        if (type instanceof FloatArgumentType number) {
            return FloatArgument.floatArg(number.getMinimum(), number.getMaximum());
        }
        if (type instanceof BoolArgumentType) {
            return BooleanArgument.bool();
        }
        return SerializableArgument.castOrThrow(type);
    }

    @Override
    protected Predicate<CommandSourceStack> convert(Predicate<CommandSourceStack> requirement) {
        if (requirement == DEFAULT || requirement instanceof PermissionProviderCheck<?>) {
            return requirement;
        }
        //? if fabric {
        // Fabric attaches the sender to its own parse and suggestion contexts.
        return PermissionPredicates.custom(context -> {
            CommandSourceStack source = context.get(PermissionContext.COMMAND_SOURCE_STACK);
            return source != null && requirement.test(source);
        }, false);
        //?} else {
        /^return new WaypointRequirement<>(requirement);
        ^///?}
    }

    @Override
    protected SuggestionProvider<CommandSourceStack> convert(SuggestionProvider<CommandSourceStack> suggestions) {
        return SuggestionProviders.serverOnly((server, context, builder) -> {
            if (!(context.getSource().entity() instanceof ServerPlayer player)) {
                return Suggestions.empty();
            }
            // Brigadier's copyFor preserves parsed arguments but fixes the generic source type.
            @SuppressWarnings("unchecked")
            var original = (CommandContext<CommandSourceStack>) (CommandContext<?>) context;
            return suggestions.getSuggestions(original.copyFor(player.createCommandSourceStack()), builder);
        });
    }

    @Override
    protected Command<CommandSourceStack> convert(Command<CommandSourceStack> command) {
        return command;
    }

    @Override
    protected RedirectModifier<CommandSourceStack> convert(RedirectModifier<CommandSourceStack> modifier) {
        return modifier;
    }
}
*///?}
