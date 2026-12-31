package ru.samosbor.emotes;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/** Pure radial math, hit-testing, pagination, and click-to-toggle wheel state machine. */
public final class WheelGeometry {
    public static final int MAX_PER_PAGE = 8;
    public static final int HIT_HUB = -1;
    public static final int HIT_NONE = -2;
    public static final double OUTER_SLACK_PX = 28.0;

    private WheelGeometry() {}

    /** Center angle (radians) for sector i (0 at top -PI/2, clockwise). */
    public static double sectorAngle(int index, int count) {
        if (count <= 0) return -Math.PI / 2.0;
        return -Math.PI / 2.0 + (2.0 * Math.PI * index) / count;
    }

    /** Half angular width (radians) of each sector. */
    public static double halfSectorStep(int count) {
        if (count <= 0) return Math.PI;
        return Math.PI / count;
    }

    /** Returns {x, y} center point of sector i at radius rIcon. */
    public static double[] sectorCenter(double cx, double cy, double rIcon, int index, int count) {
        double a = sectorAngle(index, count);
        return new double[]{cx + Math.cos(a) * rIcon, cy + Math.sin(a) * rIcon};
    }

    /** Horizontal chord width inside a circle of the given radius for a text band [yTop, yBottom]. */
    public static double circleChordWidth(double radius, double yTop, double yBottom) {
        if (radius <= 0.0) return 0.0;
        double maxAbsY = Math.max(Math.abs(yTop), Math.abs(yBottom));
        if (maxAbsY >= radius) return 0.0;
        return 2.0 * Math.sqrt(radius * radius - maxAbsY * maxAbsY);
    }

    /** Maximum pixel width for a sector label pill so it stays cleanly between radial dividers. */
    public static double sectorLabelMaxWidth(double radius, int count, double fallbackMax) {
        int safeCount = Math.max(3, count);
        double chord = 2.0 * radius * Math.sin(Math.PI / safeCount) - 10.0;
        return Math.min(fallbackMax, Math.max(36.0, chord));
    }

    /**
     * Hit-tests mouse coordinates relative to wheel center.
     * Returns HIT_HUB (-1), sector index [0..count-1], or HIT_NONE (-2).
     */
    public static int hitTest(double mx, double my, double cx, double cy, double rInner, double rOuter, int count) {
        double dx = mx - cx;
        double dy = my - cy;
        double dist = Math.hypot(dx, dy);
        if (dist <= rInner) return HIT_HUB;
        if (count <= 0 || dist > rOuter + OUTER_SLACK_PX) return HIT_NONE;
        double angle = Math.atan2(dy, dx);
        return sectorForAngle(angle, count);
    }

    public static int sectorForAngle(double angleRad, int count) {
        if (count <= 0) return HIT_NONE;
        double step = (2.0 * Math.PI) / count;
        double rel = angleRad + Math.PI / 2.0 + step / 2.0;
        rel = rel % (2.0 * Math.PI);
        if (rel < 0) rel += 2.0 * Math.PI;
        int idx = (int) Math.floor(rel / step);
        return Math.clamp(idx, 0, count - 1);
    }

    public static int pageCount(int totalItems) {
        if (totalItems <= 0) return 1;
        return (totalItems + MAX_PER_PAGE - 1) / MAX_PER_PAGE;
    }

    public static <T> List<T> pageSlice(List<T> items, int page) {
        if (items == null || items.isEmpty()) return List.of();
        int pages = pageCount(items.size());
        int safePage = Math.clamp(page, 0, pages - 1);
        int start = safePage * MAX_PER_PAGE;
        int end = Math.min(items.size(), start + MAX_PER_PAGE);
        return items.subList(start, end);
    }

    /** Pure click-to-toggle state machine with sub-wheel navigation stack. */
    public static final class WheelState {
        public enum Action {
            NONE,
            ENTER_SUBWHEEL,
            POP_SUBWHEEL,
            EXECUTE_AND_CLOSE,
            CLOSE
        }

        private final Deque<EmoteEntry> subStack = new ArrayDeque<>();
        private int page = 0;

        public boolean isSubWheel() {
            return !subStack.isEmpty();
        }

        public EmoteEntry currentParent() {
            return subStack.peek();
        }

        public int page() {
            return page;
        }

        public void setPage(int page, int totalItems) {
            int pages = pageCount(totalItems);
            this.page = Math.floorMod(page, pages);
        }

        public void shiftPage(int delta, int totalItems) {
            int pages = pageCount(totalItems);
            if (pages <= 1) {
                this.page = 0;
                return;
            }
            this.page = Math.floorMod(this.page + delta, pages);
        }

        public void enterSubWheel(EmoteEntry group) {
            subStack.push(group);
            page = 0;
        }

        public boolean popSubWheel() {
            if (subStack.isEmpty()) return false;
            subStack.pop();
            page = 0;
            return true;
        }

        public Action onPrimaryClick(EmoteEntry hoveredEntry, boolean hubHovered) {
            if (hubHovered) {
                return popSubWheel() ? Action.POP_SUBWHEEL : Action.CLOSE;
            }
            if (hoveredEntry == null) return Action.NONE;
            if (hoveredEntry.isGroup()) {
                enterSubWheel(hoveredEntry);
                return Action.ENTER_SUBWHEEL;
            }
            return hoveredEntry.hasCommand() ? Action.EXECUTE_AND_CLOSE : Action.NONE;
        }

        public Action onSecondaryClick() {
            return popSubWheel() ? Action.POP_SUBWHEEL : Action.CLOSE;
        }

        public Action onTriggerPressWhileOpen() {
            return Action.CLOSE;
        }
    }
}
