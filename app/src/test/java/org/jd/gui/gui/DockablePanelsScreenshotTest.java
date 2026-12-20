package org.jd.gui.gui;

import org.assertj.swing.core.GenericTypeMatcher;
import org.assertj.swing.edt.GuiActionRunner;
import org.assertj.swing.fixture.JButtonFixture;
import org.assertj.swing.fixture.DialogFixture;
import org.assertj.swing.fixture.JMenuItemFixture;
import org.junit.jupiter.api.Test;

import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.event.WindowEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JMenuItem;

/** One-off documentation capture using the real app and live JDWP fixture. */
class DockablePanelsScreenshotTest extends DebugGuiTestBase {
    private static final String EXPLORER = "UIProjectExplorer";
    private static final String DEBUG = "UIRemoteDebug";
    private static final Path OUTPUT = Path.of("target", "dock-screenshots");

    @Test
    void captureDockablePanels() throws Exception {
        Files.createDirectories(OUTPUT);
        GuiActionRunner.execute(() -> window.target().setBounds(60, 65, 1380, 690));
        robot.waitForIdle();
        openFixtureJar();
        openType("Main");
        placeCaretOn("greeter.greet()");
        clickMenu("Debug", "Toggle Breakpoint");
        attach(startDebuggee());
        waitForLocation("demo.Main.main() line: 7");
        waitUntil("the live variables are visible", () -> variableRows().stream().anyMatch(row -> row.startsWith("greeter")));
        capture("docked", mainBounds());

        chooseDock(DEBUG, "Dock Bottom");
        waitUntil("bottom dock contains variables", () -> variableRows().stream().anyMatch(row -> row.startsWith("greeter")));
        capture("bottom-docked", mainBounds());

        chooseDock(DEBUG, "Dock Right");
        panelButton(EXPLORER + ".flap").click();
        panelButton(DEBUG + ".flap").click();
        waitUntil("panels collapsed", () -> threadRows().isEmpty() && variableRows().isEmpty());
        capture("collapsed", mainBounds());

        clickMenu("Navigation", "Show Explorer Panel");
        clickMenu("Debug", "Show Debug Panel");
        waitForLocation("demo.Main.main() line: 7");
        chooseDock(DEBUG, "Floating Window");
        DialogFixture debugger = dialog("Debug");
        try {
            // Arrange the dialog to the right of the editor, without covering the live source.
            GuiActionRunner.execute(() -> {
                window.target().setBounds(50, 90, 1140, 650);
                debugger.target().setBounds(1200, 90, 435, 650);
            });
            capture("floating", mainBounds().union(GuiActionRunner.execute(() -> { return debugger.target().getBounds(); })));
        } finally {
            GuiActionRunner.execute(() -> debugger.target().dispatchEvent(new WindowEvent(debugger.target(), WindowEvent.WINDOW_CLOSING)));
        }
    }

    private static Rectangle mainBounds() {
        return GuiActionRunner.execute(() -> { return window.target().getBounds(); });
    }

    private static void capture(String name, Rectangle bounds) throws Exception {
        robot.waitForIdle();
        // Let repaint and window-manager placement settle before taking a pixel-perfect screen capture.
        Thread.sleep(800);
        Robot captureRobot = new Robot();
        captureRobot.mouseMove(1850, 950);
        Thread.sleep(100);
        ImageIO.write(captureRobot.createScreenCapture(bounds), "png", OUTPUT.resolve(name + ".png").toFile());
    }

    private static JButtonFixture panelButton(String name) {
        return window.button(new GenericTypeMatcher<JButton>(JButton.class) {
            @Override
            protected boolean isMatching(JButton candidate) {
                return candidate.isShowing() && name.equals(candidate.getName());
            }
        });
    }

    private static void chooseDock(String prefix, String label) {
        panelButton(prefix + ".dock").click();
        JMenuItem item = robot.finder().find(new GenericTypeMatcher<JMenuItem>(JMenuItem.class) {
            @Override
            protected boolean isMatching(JMenuItem candidate) {
                return candidate.isShowing() && label.equals(candidate.getText());
            }
        });
        new JMenuItemFixture(robot, item).click();
        robot.waitForIdle();
    }
}
