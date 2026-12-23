/*
 * © 2008, 2019 Emmanuel Dupuy
 * © 2022-2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.util;

import org.apache.bcel.classfile.Method;
import org.apache.bcel.classfile.Utility;
import org.jd.core.v1.service.converter.classfiletojavasyntax.model.cfg.ControlFlowGraph;
import org.jd.gui.view.component.cfg.CfgPanel;

import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;

import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.WindowConstants;

/**
 * Shows a control flow graph in a window of movable boxes.
 */
public final class CFGViewer {

    private static final int SCROLL_UNIT = 16;

    private CFGViewer() {
    }

    public static void showGraph(ControlFlowGraph cfg, String className) {
        JFrame frame = new JFrame(title(cfg, className));
        frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        JScrollPane scrollPane = new JScrollPane(new CfgPanel(cfg));
        scrollPane.getHorizontalScrollBar().setUnitIncrement(SCROLL_UNIT);
        scrollPane.getVerticalScrollBar().setUnitIncrement(SCROLL_UNIT);
        frame.add(scrollPane);
        frame.pack();
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        Dimension size = frame.getSize();
        // room for the boxes to be moved apart, within the screen
        frame.setSize(Math.max(screen.width / 2, Math.min(size.width, screen.width * 4 / 5)),
                Math.max(screen.height / 2, Math.min(size.height, screen.height * 4 / 5)));
        frame.setLocationByPlatform(true);
        frame.setVisible(true);
    }

    static String title(ControlFlowGraph cfg, String className) {
        Method method = cfg.getMethod();
        return "Control Flow Graph - " + Utility.pathToPackage(className) + '.' + method.getName();
    }
}
