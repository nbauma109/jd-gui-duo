/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.gui;

import org.assertj.swing.core.GenericTypeMatcher;
import org.assertj.swing.edt.GuiActionRunner;
import org.assertj.swing.fixture.DialogFixture;
import org.assertj.swing.fixture.JTreeFixture;
import org.assertj.swing.fixture.JMenuItemFixture;
import org.assertj.swing.fixture.JButtonFixture;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.awt.event.KeyEvent;
import java.awt.event.WindowEvent;
import java.util.List;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JMenuItem;
import javax.swing.JTree;

import static org.assertj.core.api.Assertions.assertThat;

/** A debugging session: a breakpoint in the decompiled source stops a real JVM, which is then stepped. */
class DebugSessionGuiTest extends DebugGuiTestBase {

    /** Opens Main, puts a breakpoint on the call in the loop, starts the debuggee and waits until it stops there. */
    private void stopAtTheBreakpoint() throws IOException {
        openFixtureJar();
        openType("Main");
        placeCaretOn("greeter.greet()");
        clickMenu("Debug", "Toggle Breakpoint");
        attach(startDebuggee());
        waitForLocation("demo.Main.main() line: 7");
    }

    @Test
    void breakpointStopsTheJvmAndShowsThreadsAndVariables() throws IOException {
        stopAtTheBreakpoint();

        assertThat(threadRows()).contains("Thread \"main\" (Suspended, at breakpoint)", "demo.Main.main() line: 7");
        assertThat(variableRows()).anyMatch(row -> row.startsWith("args")).anyMatch(row -> row.startsWith("greeter") && row.contains("Greeter"));
        assertThat(isMenuEnabled("Debug", "Resume")).isTrue();
        assertThat(isMenuEnabled("Debug", "Step Over")).isTrue();
        assertThat(isMenuEnabled("Debug", "Step Into")).isTrue();
        assertThat(isMenuEnabled("Debug", "Step Return")).isTrue();
    }

    @Test
    void stepOverMovesToTheNextLineAndBack() throws IOException {
        stopAtTheBreakpoint();

        clickMenu("Debug", "Step Over");
        waitForLocation("demo.Main.main() line: 8");
        clickMenu("Debug", "Step Over");
        waitForLocation("demo.Main.main() line: 7");

        assertThat(threadRows()).contains("demo.Main.main() line: 7");
    }

    @Test
    void debuggerKeepsUpdatingAfterDocking() throws IOException {
        stopAtTheBreakpoint();
        try {
            chooseDock("UIRemoteDebug.dock", "Dock Bottom");
            assertThat(variableRows()).anyMatch(row -> row.startsWith("greeter"));
            clickMenu("Debug", "Step Over");
            waitForLocation("demo.Main.main() line: 8");
            waitUntil("the variables are updated in the bottom-docked panel", () -> variableRows().stream().anyMatch(row -> row.startsWith("greeter")));
        } finally {
            chooseDock("UIRemoteDebug.dock", "Dock Right");
        }
    }

    @Test
    void bothFlapsKeepTheirPanelsHiddenUntilExplicitlyReopened() throws IOException {
        stopAtTheBreakpoint();
        try {
            panelButton("UIRemoteDebug.flap").click();
            waitUntil("the variables panel is hidden", () -> variableRows().isEmpty());
            clickMenu("Debug", "Step Over");
            waitForLocation("demo.Main.main() line: 8");
            assertThat(variableRows()).isEmpty();
            clickMenu("Debug", "Show Debug Panel");
            waitUntil("the variables panel is visible again", () -> variableRows().stream().anyMatch(row -> row.startsWith("greeter")));

            chooseDock("UIProjectExplorer.dock", "Dock Bottom");
            assertThat(threadRows()).contains("demo.Main.main() line: 8");
            panelButton("UIProjectExplorer.flap").click();
            waitUntil("the threads panel is hidden", () -> threadRows().isEmpty());
            clickMenu("Navigation", "Show Explorer Panel");
            waitUntil("the reopened thread tree shows the current frame",
                    () -> threadRows().contains("demo.Main.main() line: 8"));
        } finally {
            clickMenu("Debug", "Show Debug Panel");
            clickMenu("Navigation", "Show Explorer Panel");
            chooseDock("UIProjectExplorer.dock", "Dock Left");
        }
    }

    @Test
    void floatingExplorerKeepsTheStepOverKeyboardShortcut() throws IOException {
        stopAtTheBreakpoint();
        chooseDock("UIProjectExplorer.dock", "Floating Window");
        DialogFixture explorer = dialog("Project Explorer / Debug");
        try {
            JTreeFixture threadTree = explorer.tree(new GenericTypeMatcher<JTree>(JTree.class) {
                @Override
                protected boolean isMatching(JTree candidate) {
                    return candidate.isShowing() && candidate.getClass() == JTree.class;
                }
            });
            waitUntil("the detached thread tree shows the breakpoint", () -> rows(threadTree.target()).contains("demo.Main.main() line: 7"));
            assertSharedDebugActions(explorer);
            threadTree.focus();
            waitUntil("the detached thread tree has focus", () -> GuiActionRunner.execute(threadTree.target()::isFocusOwner));
            robot.pressAndReleaseKey(KeyEvent.VK_F6);
            waitUntil("the detached thread tree shows the next source line", () -> rows(threadTree.target()).contains("demo.Main.main() line: 8"));
        } finally {
            GuiActionRunner.execute(() -> explorer.target().dispatchEvent(new WindowEvent(explorer.target(), WindowEvent.WINDOW_CLOSING)));
        }
    }

    @Test
    void floatingDebuggerSharesAllDebugMenuActions() throws IOException {
        stopAtTheBreakpoint();
        chooseDock("UIRemoteDebug.dock", "Floating Window");
        DialogFixture debugger = dialog("Debug");
        try {
            assertSharedDebugActions(debugger);
        } finally {
            GuiActionRunner.execute(() -> debugger.target().dispatchEvent(new WindowEvent(debugger.target(), WindowEvent.WINDOW_CLOSING)));
        }
    }

    private static void assertSharedDebugActions(DialogFixture floating) {
        for (String action : List.of("Remote Debug...", "Resume", "Disconnect", "Step Into", "Step Over", "Step Return",
                "Drop to Frame", "Run to Line", "Toggle Breakpoint", "Inspect")) {
            GuiActionRunner.execute(() -> {
                // Scope the lookup to the actual menu bars, without stealing the floating window's focus.
                JMenuItem mainItem = menuItem(((JFrame) window.target()).getJMenuBar(), "Debug", action);
                JMenuItem floatingItem = menuItem(((JDialog) floating.target()).getJMenuBar(), "Debug", action);
                assertThat(floatingItem.getAction()).isSameAs(mainItem.getAction());
                assertThat(floatingItem.getAccelerator()).isEqualTo(mainItem.getAccelerator());
                assertThat(floatingItem.isEnabled()).isEqualTo(mainItem.isEnabled());
            });
        }
    }

    private static JButtonFixture panelButton(String name) {
        return window.button(new GenericTypeMatcher<JButton>(JButton.class) {
            @Override
            protected boolean isMatching(JButton candidate) {
                return candidate.isShowing() && name.equals(candidate.getName());
            }
        });
    }

    private static void chooseDock(String dockName, String label) {
        panelButton(dockName).click();
        JMenuItem item = robot.finder().find(new GenericTypeMatcher<JMenuItem>(JMenuItem.class) {
            @Override
            protected boolean isMatching(JMenuItem candidate) {
                return candidate.isShowing() && label.equals(candidate.getText());
            }
        });
        new JMenuItemFixture(robot, item).click();
        robot.waitForIdle();
    }

    @Test
    void stepIntoEntersTheCalleeAndStepReturnLeavesIt() throws IOException {
        stopAtTheBreakpoint();

        clickMenu("Debug", "Step Into");
        waitUntil("the callee is entered", () -> threadRows().stream().anyMatch(row -> row.startsWith("demo.Greeter.greet()")));
        assertThat(threadRows()).anyMatch(row -> row.startsWith("demo.Main.main()"));

        clickMenu("Debug", "Step Return");
        waitUntil("the caller is shown again", () -> threadRows().stream().noneMatch(row -> row.startsWith("demo.Greeter.greet()"))
                && threadRows().stream().anyMatch(row -> row.startsWith("demo.Main.main() line:")));
        assertThat(threadRows()).noneMatch(row -> row.startsWith("demo.Greeter.greet()"));
    }

    @Test
    void resumeRunsUntilTheBreakpointIsHitAgain() throws IOException {
        stopAtTheBreakpoint();

        clickMenu("Debug", "Resume");

        // the loop reaches the breakpoint again within milliseconds
        waitForLocation("demo.Main.main() line: 7");
        assertThat(threadRows()).contains("Thread \"main\" (Suspended, at breakpoint)");
    }

    @Test
    void skippingAllBreakpointsLetsTheJvmRun() throws IOException {
        stopAtTheBreakpoint();
        selectDebugTab("Breakpoints");
        breakpointButton("Skip All Breakpoints").click();

        clickMenu("Debug", "Resume");

        selectDebugTab("Variables");
        waitUntil("the thread runs freely", () -> threadRows().contains("Thread \"main\" (Running)"));
        assertThat(isMenuEnabled("Debug", "Step Over")).isFalse();
        selectDebugTab("Breakpoints");
        breakpointButton("Skip All Breakpoints").click();
    }

    @Test
    void breakpointsTabListsTheLineBreakpointAndTheExceptionBreakpoint() throws IOException {
        stopAtTheBreakpoint();
        selectDebugTab("Breakpoints");

        breakpointButton("Add Java Exception Breakpoint...").click();
        confirm("Add Java Exception Breakpoint"); // nothing typed: refused
        dismissWarning("Enter a fully qualified class name.");
        typeText(dialog("Add Java Exception Breakpoint").textBox(), "java.lang.IllegalStateException");
        dialog("Add Java Exception Breakpoint").checkBox(checkBoxNamed("Caught")).uncheck();
        dialog("Add Java Exception Breakpoint").checkBox(checkBoxNamed("Uncaught")).uncheck();
        confirm("Add Java Exception Breakpoint"); // neither caught nor uncaught: refused
        dismissWarning("Select Caught, Uncaught or both.");
        dialog("Add Java Exception Breakpoint").checkBox(checkBoxNamed("Caught")).check();
        confirm("Add Java Exception Breakpoint");

        waitUntil("both breakpoints are listed", () -> breakpointRows().size() == 2);
        assertThat(breakpointRows()).anyMatch(row -> row.contains("IllegalStateException")).anyMatch(row -> row.contains("Main"));
    }

    @Test
    void watchExpressionsAreEvaluatedAtTheStop() throws IOException {
        stopAtTheBreakpoint();
        selectDebugTab("Expressions");

        addWatch("greeter.greet()");
        addWatch("1 +");

        waitUntil("the expressions are evaluated", () -> variableRows().size() >= 2);
        assertThat(variableRows()).anyMatch(row -> row.contains("greeter.greet()") && row.contains("Hello, debugger!"))
                .anyMatch(row -> row.startsWith("1 +"));
        breakpointButton("Remove all watch expressions").click();
        waitUntil("the expressions are removed", () -> variableRows().stream().noneMatch(row -> row.contains("greeter.greet()")));
        assertThat(variableRows()).containsExactly("Add new expression");
    }

    @Test
    void disconnectingEndsTheSession() throws IOException {
        stopAtTheBreakpoint();

        clickMenu("Debug", "Disconnect");

        waitUntil("the debugger is disconnected", () -> !isMenuEnabled("Debug", "Disconnect"));
        assertThat(isMenuEnabled("Debug", "Step Over")).isFalse();
        assertThat(isMenuEnabled("Debug", "Resume")).isFalse();
    }
}
