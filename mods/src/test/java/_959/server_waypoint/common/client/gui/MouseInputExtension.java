//? if >=26.4 {
/*package _959.server_waypoint.common.client.gui;

import java.lang.reflect.Field;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

// AbstractWidget checks the last input device even when only hit testing.
public final class MouseInputExtension implements BeforeEachCallback, AfterEachCallback {
    private Field instance;
    private Object previous;

    @Override
    public void beforeEach(ExtensionContext context) throws ReflectiveOperationException {
        instance = field(Minecraft.class, "instance");
        previous = instance.get(null);
        Class<?> unsafe = Class.forName("sun.misc.Unsafe");
        Object client = unsafe.getMethod("allocateInstance", Class.class)
                .invoke(field(unsafe, "theUnsafe").get(null), Minecraft.class);
        field(Minecraft.class, "lastInputType").set(client, InputType.MOUSE);
        instance.set(null, client);
    }

    @Override
    public void afterEach(ExtensionContext context) throws IllegalAccessException {
        instance.set(null, previous);
    }

    public static void pointer(GuiGraphicsExtractor graphics, int x, int y) throws ReflectiveOperationException {
        field(GuiGraphicsExtractor.class, "mouseX").setInt(graphics, x);
        field(GuiGraphicsExtractor.class, "mouseY").setInt(graphics, y);
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
*///?}
