//? if >=26.4 && !fabric {
/*package _959.server_waypoint.common.server.command;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.arguments.ValidationWrapper;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.PermissionSetSupplier;
import net.minecraft.util.context.ContextKeySet;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.storage.loot.Validatable;

import java.util.function.Predicate;
import java.util.function.Supplier;

// These predicates depend on the actual sender (private waypoints, permission
// providers and console-only commands). A vanilla permission level is insufficient.
public record WaypointRequirement<S extends PermissionSetSupplier>(
        Predicate<CommandSourceStack> requirement
) implements Predicate<S> {
    @Override
    public boolean test(S sender) {
        return testSender(sender);
    }

    public boolean testSender(PermissionSetSupplier sender) {
        if (sender instanceof CommandSourceStack source) {
            return requirement.test(source);
        }
        if (sender instanceof WithSource context) {
            return requirement.test(context.source().get());
        }
        if (sender instanceof SuggestionContext context && context.entity() instanceof ServerPlayer player) {
            return requirement.test(player.createCommandSourceStack());
        }
        return false;
    }

    public record WithSource(ParseContext delegate, Supplier<CommandSourceStack> source) implements ParseContext {
        @Override
        public boolean allowsSelectors() {
            return delegate.allowsSelectors();
        }

        @Override
        public PermissionSet permissions() {
            return delegate.permissions();
        }

        @Override
        public HolderGetter.Provider holderGetters() {
            return delegate.holderGetters();
        }

        @Override
        public FeatureFlagSet enabledFeatures() {
            return delegate.enabledFeatures();
        }

        @Override
        public <T extends Validatable> ValidationWrapper<T> getOrCreateValidationWrapper(
                Holder<T> element, ContextKeySet keys
        ) throws CommandSyntaxException {
            return delegate.getOrCreateValidationWrapper(element, keys);
        }
    }
}
*///?}
