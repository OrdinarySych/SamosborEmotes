package ru.samosbor.emotes;

import java.util.ArrayList;
import java.util.List;

/** Immutable model for a radial wheel entry or sub-wheel group. */
public final class EmoteEntry {
    public String id;
    public String label;
    public String command;
    public String animation;
    public boolean duo;
    public List<EmoteEntry> children;

    public EmoteEntry() {
        this.id = "";
        this.label = "";
        this.command = "";
        this.animation = "idle";
        this.duo = false;
        this.children = new ArrayList<>();
    }

    public EmoteEntry(String id, String label, String command, String animation, boolean duo, List<EmoteEntry> children) {
        this.id = id == null ? "" : id.trim();
        this.label = label == null ? "" : label.trim();
        this.command = normalizeCommand(command);
        this.animation = (animation == null || animation.isBlank()) ? "idle" : animation.trim();
        this.duo = duo;
        this.children = children == null ? new ArrayList<>() : new ArrayList<>(children);
    }

    public EmoteEntry(String id, String label, String command, String animation, List<EmoteEntry> children) {
        this(id, label, command, animation, false, children);
    }

    public static EmoteEntry leaf(String id, String label, String command, String animation) {
        return new EmoteEntry(id, label, command, animation, false, List.of());
    }

    public static EmoteEntry duoLeaf(String id, String label, String command, String animation) {
        return new EmoteEntry(id, label, command, animation, true, List.of());
    }

    public static EmoteEntry group(String id, String label, String baseCommand, String animation, List<EmoteEntry> children) {
        return new EmoteEntry(id, label, baseCommand, animation, false, children);
    }

    public static String normalizeCommand(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        while (s.startsWith("/")) {
            s = s.substring(1).trim();
        }
        return s.replaceAll("\\s+", " ");
    }

    public static String rootCommand(String command) {
        String norm = normalizeCommand(command);
        if (norm.isEmpty()) return "";
        int space = norm.indexOf(' ');
        return space < 0 ? norm : norm.substring(0, space);
    }

    public boolean isGroup() {
        return children != null && !children.isEmpty();
    }

    public boolean hasCommand() {
        return command != null && !command.isBlank();
    }

    public String slashCommand() {
        return hasCommand() ? "/" + normalizeCommand(command) : "";
    }

    public EmoteEntry copy() {
        List<EmoteEntry> copiedChildren = new ArrayList<>();
        if (children != null) {
            for (EmoteEntry child : children) {
                if (child != null) copiedChildren.add(child.copy());
            }
        }
        return new EmoteEntry(id, label, command, animation, duo, copiedChildren);
    }
}
