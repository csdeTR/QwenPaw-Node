package io.qwenpaw.node.ui.terminal;

import org.connectbot.terminal.TerminalEmulator;
import org.connectbot.terminal.TerminalLine;
import org.connectbot.terminal.TerminalSnapshot;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import kotlinx.coroutines.flow.StateFlow;

/**
 * Reads termlib's internal snapshot from Java so Kotlin metadata restrictions do not apply.
 * The returned data only contains our own pure reflow model.
 */
public final class TerminalReflowReader {
    private TerminalReflowReader() {}

    public static final class SnapshotData {
        public final List<ReflowVisualLine> lines;
        public final int cursorLine;
        public final int cursorCol;
        public final boolean alternateScreen;

        SnapshotData(
                List<ReflowVisualLine> lines,
                int cursorLine,
                int cursorCol,
                boolean alternateScreen
        ) {
            this.lines = lines;
            this.cursorLine = cursorLine;
            this.cursorCol = cursorCol;
            this.alternateScreen = alternateScreen;
        }
    }

    private static final Method TO_ARGB = findColorMethod("toArgb");
    private static final Method IS_SPECIFIED = findColorMethod("isSpecified");

    @SuppressWarnings("unchecked")
    public static SnapshotData capture(TerminalEmulator emulator) {
        try {
            Method getter = emulator.getClass().getMethod("getSnapshot$lib");
            Object source = getter.invoke(emulator);
            if (!(source instanceof StateFlow)) return null;
            TerminalSnapshot snapshot = ((StateFlow<TerminalSnapshot>) source).getValue();
            List<TerminalLine> all = new ArrayList<>();
            all.addAll(snapshot.getScrollback());
            all.addAll(snapshot.getLines());
            List<ReflowVisualLine> visual = new ArrayList<>(all.size());
            for (TerminalLine line : all) {
                List<ReflowCell> cells = new ArrayList<>();
                for (TerminalLine.Cell cell : line.getCells()) {
                    int width = cell.getWidth();
                    if (width <= 0) continue;
                    StringBuilder combining = new StringBuilder();
                    for (Character ch : cell.getCombiningChars()) combining.append(ch);
                    ReflowStyle style = new ReflowStyle(
                            colorArgb(cell, "getFgColor-0d7_KjU"),
                            colorArgb(cell, "getBgColor-0d7_KjU"),
                            cell.getBold(),
                            cell.getItalic(),
                            cell.getUnderline(),
                            cell.getBlink(),
                            cell.getReverse(),
                            cell.getStrike()
                    );
                    cells.add(new ReflowCell(cell.getChar(), combining.toString(), width, style));
                }
                visual.add(new ReflowVisualLine(
                        cells,
                        line.getSoftWrapped() || fillsRow(line, snapshot.getCols())
                ));
            }
            SnapshotData result = new SnapshotData(
                    visual,
                    snapshot.getScrollback().size() + snapshot.getCursorRow(),
                    snapshot.getCursorCol(),
                    snapshot.getAlternateScreen()
            );
            return result;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** libvterm 对部分自动换行的 continuation 标记不稳定；满宽非空行按软换行处理。 */
    private static boolean fillsRow(TerminalLine line, int cols) {
        if (cols <= 0) return false;
        int column = 0;
        int lastNonBlankEnd = 0;
        for (TerminalLine.Cell cell : line.getCells()) {
            int width = cell.getWidth();
            if (width <= 0) continue;
            column += width;
            char ch = cell.getChar();
            if (ch != ' ' && ch != '\u0000') lastNonBlankEnd = column;
        }
        return lastNonBlankEnd >= cols;
    }

    private static Integer colorArgb(TerminalLine.Cell cell, String getterName) {
        try {
            long packed = (Long) TerminalLine.Cell.class.getMethod(getterName).invoke(cell);
            if (IS_SPECIFIED != null) {
                Object specified = IS_SPECIFIED.invoke(null, packed);
                if (Boolean.FALSE.equals(specified)) return null;
            } else if (packed == 16L) {
                return null;
            }
            if (TO_ARGB == null) return null;
            return (Integer) TO_ARGB.invoke(null, packed);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Method findColorMethod(String prefix) {
        try {
            Class<?> clazz = Class.forName("androidx.compose.ui.graphics.ColorKt");
            for (Method method : clazz.getMethods()) {
                if (method.getName().startsWith(prefix) &&
                        method.getParameterCount() == 1 &&
                        method.getParameterTypes()[0] == long.class) {
                    return method;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
