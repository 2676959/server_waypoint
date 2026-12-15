//~ gui_graphics_26
package _959.server_waypoint.common.client.gui.widgets;

import _959.server_waypoint.common.client.gui.layout.LayoutFlow;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbstractDropdownMenuWidgetTest {
    @ParameterizedTest
    @MethodSource("expansionCases")
    void laysOutItemsInEveryExpansionDirection(
            LayoutFlow.Orientation orientation,
            LayoutFlow.Direction direction,
            int firstX,
            int firstY,
            int secondX,
            int secondY
    ) {
        TestDropdown dropdown = new TestDropdown(100, 100, 20, 20, orientation, direction, 3);
        TestMenuItem first = dropdown.addItem(10, 8, () -> {
        });
        TestMenuItem second = dropdown.addItem(12, 6, () -> {
        });

        assertPosition(first, firstX, firstY);
        assertPosition(second, secondX, secondY);
    }

    @ParameterizedTest
    @MethodSource("expansionCases")
    void selectedMiddleItemIsOmittedWithoutLeavingALayoutGap(
            LayoutFlow.Orientation orientation,
            LayoutFlow.Direction direction,
            int firstX,
            int firstY,
            int secondX,
            int secondY
    ) {
        TestDropdown dropdown = new TestDropdown(100, 100, 20, 20, orientation, direction, 3);
        TestMenuItem first = dropdown.addItem(10, 8, () -> {
        });
        dropdown.addItem(30, 30, () -> {
        });
        TestMenuItem remaining = dropdown.addItem(12, 6, () -> {
        });
        dropdown.selectedMenuItemIndex = 1;

        dropdown.setExpanded(true);

        assertEquals(2, dropdown.getPopupItemCount());
        assertPosition(first, firstX, firstY);
        assertPosition(remaining, secondX, secondY);
    }

    @ParameterizedTest
    @MethodSource("flowDirections")
    void expandedItemBoundsParticipateInHitTesting(
            LayoutFlow.Orientation orientation,
            LayoutFlow.Direction direction
    ) {
        TestDropdown dropdown = new TestDropdown(40, 50, 20, 20, orientation, direction, 2);
        TestMenuItem first = dropdown.addItem(10, 10, () -> {
        });
        TestMenuItem second = dropdown.addItem(10, 10, () -> {
        });

        assertFalse(dropdown.isMouseOver(centerX(first), centerY(first)));
        dropdown.setExpanded(true);
        assertTrue(dropdown.isMouseOver(centerX(first), centerY(first)));
        assertTrue(dropdown.isMouseOver(centerX(second), centerY(second)));
        assertFalse(dropdown.isMouseOver(-100, -100));

        dropdown.active = false;
        assertFalse(dropdown.isMouseOver(centerX(first), centerY(first)));
        dropdown.active = true;
        WidgetVisibility.setVisible(dropdown, false);
        assertFalse(dropdown.isMouseOver(centerX(first), centerY(first)));
    }

    @Test
    void onlyVisiblePopupRowsAndScrollbarBlockUnderlyingHover() {
        TestDropdown dropdown = new TestDropdown(10, 20, 40, 10,
                LayoutFlow.Orientation.VERTICAL, LayoutFlow.Direction.FORWARD, 0);
        for (int i = 0; i < 5; i++) {
            dropdown.addItem(40, 10, () -> {
            });
        }
        dropdown.setMaxPopupHeight(20);
        assertFalse(dropdown.isMouseOverPopup(15, 35));

        dropdown.setExpanded(true);
        assertFalse(dropdown.isMouseOverPopup(15, 25), "the trigger is ordinary content");
        assertTrue(dropdown.isMouseOverPopup(15, 30), "first visible row");
        assertTrue(dropdown.isMouseOverPopup(48, 49), "scrollbar inside the popup");
        assertFalse(dropdown.isMouseOverPopup(15, 50), "hidden rows do not cover content");
        assertFalse(dropdown.isMouseOverPopup(50, 35), "outside the right edge");

        dropdown.mouseScrolled(15, 35, 0, -2);
        assertTrue(dropdown.isMouseOverPopup(15, 35));
        assertFalse(dropdown.isMouseOverPopup(15, 50));

        dropdown.setExpansionDirection(LayoutFlow.Direction.REVERSE);
        assertTrue(dropdown.isMouseOverPopup(15, 0));
        assertTrue(dropdown.isMouseOverPopup(15, 19));
        assertFalse(dropdown.isMouseOverPopup(15, 20));
        dropdown.active = false;
        assertFalse(dropdown.isMouseOverPopup(15, 10));
        dropdown.active = true;
        WidgetVisibility.setVisible(dropdown, false);
        assertFalse(dropdown.isMouseOverPopup(15, 10));
    }

    @Test
    void triggerTogglesAndSelectingAnItemClosesTheMenu() {
        AtomicInteger selections = new AtomicInteger();
        TestDropdown dropdown = new TestDropdown(
                10,
                20,
                16,
                16,
                LayoutFlow.Orientation.HORIZONTAL,
                LayoutFlow.Direction.REVERSE,
                2
        );
        TestMenuItem item = dropdown.addItem(16, 16, selections::incrementAndGet);

        assertTrue(dropdown.mouseClicked(18, 28, InputConstants.MOUSE_BUTTON_LEFT));
        assertTrue(dropdown.isExpanded());
        assertEquals(-1, dropdown.getHighlightedItemIndex());
        assertFalse(item.isFocused());

        assertTrue(dropdown.mouseClicked(centerX(item), centerY(item), InputConstants.MOUSE_BUTTON_LEFT));
        assertEquals(1, selections.get());
        assertFalse(dropdown.isExpanded());
    }

    @Test
    void mouseOpeningDoesNotPreHighlightAnyRemainingItem() {
        AtomicInteger selections = new AtomicInteger();
        TestDropdown dropdown = new TestDropdown(
                10,
                20,
                16,
                16,
                LayoutFlow.Orientation.VERTICAL,
                LayoutFlow.Direction.FORWARD,
                2
        );
        TestMenuItem first = dropdown.addItem(16, 16, selections::incrementAndGet);
        TestMenuItem selected = dropdown.addItem(16, 16, selections::incrementAndGet);
        TestMenuItem last = dropdown.addItem(16, 16, selections::incrementAndGet);
        dropdown.selectedMenuItemIndex = 1;

        assertTrue(dropdown.mouseClicked(18, 28, InputConstants.MOUSE_BUTTON_LEFT));

        assertTrue(dropdown.isExpanded());
        assertEquals(-1, dropdown.getHighlightedItemIndex());
        assertFalse(first.isFocused());
        assertFalse(selected.isFocused());
        assertFalse(last.isFocused());
        assertFalse(dropdown.keyPressed(InputConstants.KEY_RETURN, 0, 0));
        assertEquals(0, selections.get());
        assertTrue(dropdown.isExpanded());
    }

    @Test
    void invalidClicksAndHiddenItemsDoNotSelect() {
        AtomicInteger selections = new AtomicInteger();
        TestDropdown dropdown = new TestDropdown(
                10,
                20,
                16,
                16,
                LayoutFlow.Orientation.VERTICAL,
                LayoutFlow.Direction.FORWARD,
                2
        );
        TestMenuItem item = dropdown.addItem(16, 16, selections::incrementAndGet);

        assertFalse(dropdown.mouseClicked(18, 28, InputConstants.MOUSE_BUTTON_RIGHT));
        assertFalse(dropdown.mouseClicked(centerX(item), centerY(item), InputConstants.MOUSE_BUTTON_LEFT));
        dropdown.setExpanded(true);
        WidgetVisibility.setVisible(item, false);
        assertFalse(dropdown.isMouseOver(centerX(item), centerY(item)));
        assertFalse(dropdown.mouseClicked(centerX(item), centerY(item), InputConstants.MOUSE_BUTTON_LEFT));
        assertEquals(0, selections.get());
    }

    @Test
    void movingAndOffsettingTheDropdownRelayoutsItems() {
        TestDropdown dropdown = new TestDropdown(
                10,
                20,
                16,
                16,
                LayoutFlow.Orientation.HORIZONTAL,
                LayoutFlow.Direction.FORWARD,
                2
        );
        TestMenuItem item = dropdown.addItem(12, 10, () -> {
        });

        dropdown.setPosition(40, 50);
        assertPosition(item, 58, 53);
        dropdown.setXOffset(5);
        dropdown.setYOffset(-3);
        assertEquals(45, dropdown.getX());
        assertEquals(47, dropdown.getY());
        assertPosition(item, 63, 50);
    }

    @Test
    void emptyDropdownCannotOpen() {
        TestDropdown dropdown = new TestDropdown(
                0,
                0,
                16,
                16,
                LayoutFlow.Orientation.VERTICAL,
                LayoutFlow.Direction.FORWARD,
                0
        );

        dropdown.setExpanded(true);

        assertFalse(dropdown.isExpanded());
        assertEquals(0, dropdown.expandedChangeCount);
    }

    @Test
    void clearingItemsClosesThePopupAndAllowsChoicesToBeRebuilt() {
        TestDropdown dropdown = new TestDropdown(
                0,
                0,
                16,
                16,
                LayoutFlow.Orientation.VERTICAL,
                LayoutFlow.Direction.FORWARD,
                0
        );
        dropdown.addItem(16, 16, () -> {
        });
        dropdown.setExpanded(true);

        dropdown.clearItems();

        assertFalse(dropdown.isExpanded());
        assertEquals(0, dropdown.getPopupItemCount());
        dropdown.addItem(16, 16, () -> {
        });
        assertEquals(1, dropdown.getPopupItemCount());
    }

    @Test
    void dropdownWithOnlyTheSelectedItemCannotOpen() {
        TestDropdown dropdown = new TestDropdown(
                0,
                0,
                16,
                16,
                LayoutFlow.Orientation.VERTICAL,
                LayoutFlow.Direction.FORWARD,
                0
        );
        dropdown.addItem(16, 16, () -> {
        });
        dropdown.selectedMenuItemIndex = 0;

        dropdown.setExpanded(true);

        assertEquals(0, dropdown.getPopupItemCount());
        assertFalse(dropdown.isExpanded());
        assertEquals(0, dropdown.expandedChangeCount);
    }

    @Test
    void closeMenuIfOutsideKeepsInsideClicksAndClosesForOutsideClicks() {
        TestDropdown dropdown = new TestDropdown(
                10,
                20,
                16,
                16,
                LayoutFlow.Orientation.HORIZONTAL,
                LayoutFlow.Direction.FORWARD,
                2
        );
        TestMenuItem item = dropdown.addItem(16, 16, () -> {
        });
        dropdown.setExpanded(true);

        assertFalse(dropdown.closeMenuIfOutside(18, 28));
        assertFalse(dropdown.closeMenuIfOutside(centerX(item), centerY(item)));
        assertTrue(dropdown.closeMenuIfOutside(-100, -100));
        assertFalse(dropdown.isExpanded());
        assertEquals(2, dropdown.expandedChangeCount);
    }

    @Test
    void keyboardActivationTogglesAndEscapeCloses() {
        TestDropdown dropdown = new TestDropdown(
                10,
                20,
                16,
                16,
                LayoutFlow.Orientation.VERTICAL,
                LayoutFlow.Direction.FORWARD,
                2
        );
        dropdown.addItem(16, 16, () -> {
        });

        assertTrue(dropdown.keyPressed(InputConstants.KEY_RETURN, 0, 0));
        assertTrue(dropdown.isExpanded());
        assertEquals(0, dropdown.getHighlightedItemIndex());
        assertTrue(dropdown.keyPressed(InputConstants.KEY_ESCAPE, 0, 0));
        assertFalse(dropdown.isExpanded());
        assertTrue(dropdown.keyPressed(InputConstants.KEY_RETURN, 0, 0));
        assertEquals(0, dropdown.getHighlightedItemIndex());
        assertTrue(dropdown.keyPressed(InputConstants.KEY_NUMPADENTER, 0, 0));
        assertFalse(dropdown.isExpanded());
        assertEquals(4, dropdown.expandedChangeCount);
    }

    @Test
    void losingFocusClosesTheMenu() {
        TestDropdown dropdown = new TestDropdown(
                10,
                20,
                16,
                16,
                LayoutFlow.Orientation.VERTICAL,
                LayoutFlow.Direction.FORWARD,
                2
        );
        dropdown.addItem(16, 16, () -> {
        });
        dropdown.setFocused(true);
        dropdown.setExpanded(true);

        dropdown.setFocused(false);

        assertFalse(dropdown.isExpanded());
    }

    @ParameterizedTest
    @MethodSource("flowDirections")
    void arrowNavigationFollowsTheVisualExpansionDirection(
            LayoutFlow.Orientation orientation,
            LayoutFlow.Direction direction
    ) {
        AtomicInteger selectedItem = new AtomicInteger(-1);
        TestDropdown dropdown = new TestDropdown(10, 20, 16, 16, orientation, direction, 2);
        dropdown.addItem(16, 16, () -> selectedItem.set(0));
        dropdown.addItem(16, 16, () -> selectedItem.set(1));
        assertTrue(dropdown.mouseClicked(18, 28, InputConstants.MOUSE_BUTTON_LEFT));

        int forwardKey = switch (orientation) {
            case HORIZONTAL -> direction == LayoutFlow.Direction.FORWARD
                    ? InputConstants.KEY_RIGHT
                    : InputConstants.KEY_LEFT;
            case VERTICAL -> InputConstants.KEY_DOWN;
        };
        int backwardKey = switch (orientation) {
            case HORIZONTAL -> forwardKey == InputConstants.KEY_RIGHT
                    ? InputConstants.KEY_LEFT
                    : InputConstants.KEY_RIGHT;
            case VERTICAL -> forwardKey == InputConstants.KEY_DOWN
                    ? InputConstants.KEY_UP
                    : InputConstants.KEY_DOWN;
        };
        assertEquals(-1, dropdown.getHighlightedItemIndex());
        assertTrue(dropdown.keyPressed(backwardKey, 0, 0));
        assertEquals(1, dropdown.getHighlightedItemIndex());
        assertTrue(dropdown.keyPressed(forwardKey, 0, 0));
        assertEquals(0, dropdown.getHighlightedItemIndex());
        assertTrue(dropdown.keyPressed(forwardKey, 0, 0));
        assertEquals(1, dropdown.getHighlightedItemIndex());
        assertTrue(dropdown.keyPressed(InputConstants.KEY_RETURN, 0, 0));
        assertEquals(1, selectedItem.get());
        assertFalse(dropdown.isExpanded());
    }

    @Test
    void popupItemCountExcludesSelectedAndHiddenItems() {
        TestDropdown dropdown = new TestDropdown(
                10,
                20,
                16,
                16,
                LayoutFlow.Orientation.HORIZONTAL,
                LayoutFlow.Direction.REVERSE,
                2
        );
        dropdown.addItem(16, 16, () -> {
        });
        dropdown.addItem(16, 16, () -> {
        });
        TestMenuItem hidden = dropdown.addItem(16, 16, () -> {
        });
        dropdown.selectedMenuItemIndex = 1;
        WidgetVisibility.setVisible(hidden, false);

        assertEquals(1, dropdown.getPopupItemCount());
    }

    @Test
    void keyboardOpeningHighlightsTheSubclassPreferredSelectableItem() {
        TestDropdown dropdown = new TestDropdown(
                10,
                20,
                16,
                16,
                LayoutFlow.Orientation.HORIZONTAL,
                LayoutFlow.Direction.REVERSE,
                2
        );
        dropdown.addItem(16, 16, () -> {
        });
        TestMenuItem preferred = dropdown.addItem(16, 16, () -> {
        });
        dropdown.addItem(16, 16, () -> {
        });
        dropdown.initialHighlightedItemIndex = 1;

        assertTrue(dropdown.keyPressed(InputConstants.KEY_RETURN, 0, 0));

        assertEquals(1, dropdown.getHighlightedItemIndex());
        assertTrue(preferred.isFocused());
    }

    @Test
    void keyboardOpeningSkipsAnInactivePreferredItem() {
        TestDropdown dropdown = new TestDropdown(
                10,
                20,
                16,
                16,
                LayoutFlow.Orientation.VERTICAL,
                LayoutFlow.Direction.FORWARD,
                2
        );
        dropdown.addItem(16, 16, () -> {
        });
        TestMenuItem inactive = dropdown.addItem(16, 16, () -> {
        });
        dropdown.addItem(16, 16, () -> {
        });
        inactive.active = false;
        dropdown.initialHighlightedItemIndex = 1;

        assertTrue(dropdown.keyPressed(InputConstants.KEY_RETURN, 0, 0));

        assertEquals(2, dropdown.getHighlightedItemIndex());
    }

    @ParameterizedTest
    @MethodSource("flowDirections")
    void keyboardFocusAndNavigationSkipTheSelectedItem(
            LayoutFlow.Orientation orientation,
            LayoutFlow.Direction direction
    ) {
        TestDropdown dropdown = new TestDropdown(10, 20, 16, 16, orientation, direction, 2);
        TestMenuItem first = dropdown.addItem(16, 16, () -> {
        });
        TestMenuItem selected = dropdown.addItem(16, 16, () -> {
        });
        TestMenuItem last = dropdown.addItem(16, 16, () -> {
        });
        dropdown.selectedMenuItemIndex = 1;

        assertTrue(dropdown.keyPressed(InputConstants.KEY_RETURN, 0, 0));

        assertEquals(0, dropdown.getHighlightedItemIndex());
        assertFalse(selected.isFocused());
        assertTrue(first.isFocused());

        int forwardKey = switch (orientation) {
            case HORIZONTAL -> direction == LayoutFlow.Direction.FORWARD
                    ? InputConstants.KEY_RIGHT
                    : InputConstants.KEY_LEFT;
            case VERTICAL -> InputConstants.KEY_DOWN;
        };
        assertTrue(dropdown.keyPressed(forwardKey, 0, 0));
        assertEquals(2, dropdown.getHighlightedItemIndex());
        assertTrue(last.isFocused());
        assertFalse(selected.isFocused());
    }

    @Test
    void selectedItemDoesNotParticipateInMouseInteraction() {
        AtomicInteger selectedActivations = new AtomicInteger();
        TestDropdown dropdown = new TestDropdown(
                10,
                20,
                16,
                16,
                LayoutFlow.Orientation.VERTICAL,
                LayoutFlow.Direction.FORWARD,
                2
        );
        dropdown.addItem(16, 16, () -> {
        });
        TestMenuItem selected = dropdown.addItem(16, 16, selectedActivations::incrementAndGet);
        dropdown.addItem(16, 16, () -> {
        });
        dropdown.selectedMenuItemIndex = 1;
        dropdown.setExpanded(true);
        selected.setPosition(200, 200);

        assertFalse(dropdown.isMouseOver(centerX(selected), centerY(selected)));
        assertFalse(dropdown.mouseClicked(centerX(selected), centerY(selected), InputConstants.MOUSE_BUTTON_LEFT));
        assertEquals(0, selectedActivations.get());
        assertTrue(dropdown.isExpanded());
    }

    @Test
    void resizingRelayoutsForwardItemsAndRecentersTheCrossAxis() {
        TestDropdown horizontal = new TestDropdown(
                10,
                20,
                16,
                16,
                LayoutFlow.Orientation.HORIZONTAL,
                LayoutFlow.Direction.FORWARD,
                2
        );
        TestMenuItem horizontalItem = horizontal.addItem(10, 8, () -> {
        });
        horizontal.setWidth(30);
        horizontal.setHeight(20);
        assertPosition(horizontalItem, 42, 26);

        TestDropdown vertical = new TestDropdown(
                10,
                20,
                16,
                16,
                LayoutFlow.Orientation.VERTICAL,
                LayoutFlow.Direction.FORWARD,
                2
        );
        TestMenuItem verticalItem = vertical.addItem(8, 10, () -> {
        });
        vertical.setWidth(20);
        vertical.setHeight(30);
        assertPosition(verticalItem, 16, 52);
    }

    @Test
    void wheelScrollsAHeightLimitedPopupToLaterChoices() {
        AtomicInteger selected = new AtomicInteger(-1);
        TestDropdown dropdown = new TestDropdown(10, 20, 40, 10,
                LayoutFlow.Orientation.VERTICAL, LayoutFlow.Direction.FORWARD, 0);
        for (int i = 0; i < 5; i++) {
            int value = i;
            dropdown.addItem(40, 10, () -> selected.set(value));
        }
        dropdown.setMaxPopupHeight(20);
        dropdown.setExpanded(true);

        assertEquals(2, dropdown.getPopupItemCount());
        assertTrue(dropdown.mouseScrolled(15, 35, 0, -1));
        assertTrue(dropdown.mouseClicked(15, 35, InputConstants.MOUSE_BUTTON_LEFT));
        assertEquals(1, selected.get());
    }

    @Test
    void keyboardNavigationKeepsLaterChoiceInsideTheLimitedPopup() {
        AtomicInteger selected = new AtomicInteger(-1);
        TestDropdown dropdown = new TestDropdown(10, 20, 40, 10,
                LayoutFlow.Orientation.VERTICAL, LayoutFlow.Direction.FORWARD, 0);
        for (int i = 0; i < 4; i++) {
            int value = i;
            dropdown.addItem(40, 10, () -> selected.set(value));
        }
        dropdown.setMaxPopupHeight(20);
        dropdown.setExpanded(true);

        assertTrue(dropdown.keyPressed(InputConstants.KEY_DOWN, 0, 0));
        assertTrue(dropdown.keyPressed(InputConstants.KEY_DOWN, 0, 0));
        assertTrue(dropdown.keyPressed(InputConstants.KEY_DOWN, 0, 0));
        assertEquals(2, dropdown.getHighlightedItemIndex());
        assertTrue(dropdown.mouseClicked(15, 45, InputConstants.MOUSE_BUTTON_LEFT));
        assertEquals(2, selected.get());
    }

    @Test
    void popupCanOpenTowardTheRoomierSideOfTheScreen() {
        TestDropdown dropdown = new TestDropdown(10, 60, 40, 10,
                LayoutFlow.Orientation.VERTICAL, LayoutFlow.Direction.FORWARD, 0);
        TestMenuItem item = dropdown.addItem(40, 10, () -> {
        });
        dropdown.setExpansionDirection(LayoutFlow.Direction.REVERSE);
        dropdown.setExpanded(true);

        assertPosition(item, 10, 50);
        assertTrue(dropdown.isMouseOver(15, 55));
    }

    @Test
    void upwardPopupKeepsChoicesInTopToBottomOrderWhileScrolling() {
        AtomicInteger selected = new AtomicInteger(-1);
        TestDropdown dropdown = new TestDropdown(10, 100, 40, 10,
                LayoutFlow.Orientation.VERTICAL, LayoutFlow.Direction.REVERSE, 0);
        TestMenuItem first = dropdown.addItem(40, 10, () -> selected.set(0));
        TestMenuItem second = dropdown.addItem(40, 10, () -> selected.set(1));
        TestMenuItem third = dropdown.addItem(40, 10, () -> selected.set(2));
        dropdown.setMaxPopupHeight(20);
        dropdown.setExpanded(true);

        assertPosition(first, 10, 80);
        assertPosition(second, 10, 90);
        assertTrue(dropdown.mouseScrolled(15, 85, 0, -1));
        assertPosition(second, 10, 80);
        assertPosition(third, 10, 90);
        assertTrue(dropdown.mouseClicked(15, 95, InputConstants.MOUSE_BUTTON_LEFT));
        assertEquals(2, selected.get());
    }

    @Test
    void draggingTheScrollbarReachesTheLastChoiceWithoutSelectingRowsUnderIt() {
        AtomicInteger selected = new AtomicInteger(-1);
        TestDropdown dropdown = new TestDropdown(10, 20, 40, 10,
                LayoutFlow.Orientation.VERTICAL, LayoutFlow.Direction.FORWARD, 0);
        for (int i = 0; i < 5; i++) {
            int value = i;
            dropdown.addItem(40, 10, () -> selected.set(value));
        }
        dropdown.setMaxPopupHeight(20);
        dropdown.setExpanded(true);

        assertTrue(dropdown.mouseClicked(48, 31, InputConstants.MOUSE_BUTTON_LEFT));
        assertTrue(dropdown.isExpanded());
        assertEquals(-1, selected.get());
        assertTrue(dropdown.mouseDragged(48, 49, InputConstants.MOUSE_BUTTON_LEFT, 0, 18));
        dropdown.mouseReleased(48, 49, InputConstants.MOUSE_BUTTON_LEFT);
        assertTrue(dropdown.mouseClicked(15, 45, InputConstants.MOUSE_BUTTON_LEFT));
        assertEquals(4, selected.get());
    }

    @Test
    void wheelScrollingClearsKeyboardFocusWhenItsChoiceLeavesThePopup() {
        TestDropdown dropdown = new TestDropdown(10, 20, 40, 10,
                LayoutFlow.Orientation.VERTICAL, LayoutFlow.Direction.FORWARD, 0);
        for (int i = 0; i < 5; i++) {
            dropdown.addItem(40, 10, () -> {
            });
        }
        dropdown.setMaxPopupHeight(20);
        dropdown.setExpanded(true);
        assertTrue(dropdown.keyPressed(InputConstants.KEY_DOWN, 0, 0));
        assertEquals(0, dropdown.getHighlightedItemIndex());

        assertTrue(dropdown.mouseScrolled(15, 35, 0, -2));

        assertEquals(-1, dropdown.getHighlightedItemIndex());
        assertFalse(dropdown.keyPressed(InputConstants.KEY_RETURN, 0, 0));
    }

    private static Stream<Arguments> expansionCases() {
        return Stream.of(
                Arguments.of(LayoutFlow.Orientation.HORIZONTAL, LayoutFlow.Direction.FORWARD, 123, 106, 136, 107),
                Arguments.of(LayoutFlow.Orientation.HORIZONTAL, LayoutFlow.Direction.REVERSE, 87, 106, 72, 107),
                Arguments.of(LayoutFlow.Orientation.VERTICAL, LayoutFlow.Direction.FORWARD, 105, 123, 104, 134),
                Arguments.of(LayoutFlow.Orientation.VERTICAL, LayoutFlow.Direction.REVERSE, 105, 80, 104, 91)
        );
    }

    private static Stream<Arguments> flowDirections() {
        return Stream.of(
                Arguments.of(LayoutFlow.Orientation.HORIZONTAL, LayoutFlow.Direction.FORWARD),
                Arguments.of(LayoutFlow.Orientation.HORIZONTAL, LayoutFlow.Direction.REVERSE),
                Arguments.of(LayoutFlow.Orientation.VERTICAL, LayoutFlow.Direction.FORWARD),
                Arguments.of(LayoutFlow.Orientation.VERTICAL, LayoutFlow.Direction.REVERSE)
        );
    }

    private static int centerX(TestMenuItem item) {
        return item.getX() + item.getWidth() / 2;
    }

    private static int centerY(TestMenuItem item) {
        return item.getY() + item.getHeight() / 2;
    }

    private static void assertPosition(TestMenuItem item, int x, int y) {
        assertEquals(x, item.getX());
        assertEquals(y, item.getY());
    }

    private static final class TestDropdown extends AbstractDropdownMenuWidget {
        private int expandedChangeCount;
        private int initialHighlightedItemIndex;
        private int selectedMenuItemIndex = -1;

        private TestDropdown(
                int x,
                int y,
                int width,
                int height,
                LayoutFlow.Orientation orientation,
                LayoutFlow.Direction direction,
                int spacing
        ) {
            super(x, y, width, height, Component.literal("Dropdown"), orientation, direction, spacing);
        }

        private TestMenuItem addItem(int width, int height, Runnable callback) {
            return this.addMenuItem(new TestMenuItem(width, height, callback));
        }

        private void clearItems() {
            this.clearMenuItems();
        }

        @Override
        protected void renderDropdownControl(
                GuiGraphicsExtractor context,
                int mouseX,
                int mouseY,
                float deltaTicks
        ) {
        }

        @Override
        protected void onExpandedChanged(boolean expanded) {
            this.expandedChangeCount++;
        }

        @Override
        protected int getInitialHighlightedItemIndex() {
            return this.initialHighlightedItemIndex;
        }

        @Override
        protected int getSelectedMenuItemIndex() {
            return this.selectedMenuItemIndex;
        }
    }

    private static final class TestMenuItem extends AbstractDropdownMenuWidget.AbstractMenuItem {
        private final Runnable callback;

        private TestMenuItem(int width, int height, Runnable callback) {
            super(width, height, Component.literal("Item"));
            this.callback = callback;
        }

        @Override
        protected void onSelected() {
            this.callback.run();
        }

        @Override
        protected void renderMenuItem(
                GuiGraphicsExtractor context,
                int mouseX,
                int mouseY,
                float deltaTicks
        ) {
        }
    }
}
