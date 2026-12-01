package dev.magicmod.magic.core.resolve;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Per-player magical context (spec 6.3). One instance per player — never shared.
 * <ul>
 *   <li>{@code controlled}: everything currently held by this caster's magic</li>
 *   <li>{@code focus}: the most recently relevant target set — what "it" / "them" mean</li>
 *   <li>{@code named}: future — named objects; {@code places}: future — remembered locations</li>
 * </ul>
 */
public final class WorkingMemory {
    private final LinkedHashMap<String, TargetHandle> controlled = new LinkedHashMap<>();
    private final List<TargetHandle> focus = new ArrayList<>();
    private final Map<String, List<TargetHandle>> named = new LinkedHashMap<>();
    private final Map<String, Position> places = new LinkedHashMap<>();

    public WorkingMemory copy() {
        WorkingMemory m = new WorkingMemory();
        m.controlled.putAll(controlled);
        m.focus.addAll(focus);
        named.forEach((k, v) -> m.named.put(k, new ArrayList<>(v)));
        m.places.putAll(places);
        return m;
    }

    public void replaceWith(WorkingMemory other) {
        controlled.clear();
        controlled.putAll(other.controlled);
        focus.clear();
        focus.addAll(other.focus);
        named.clear();
        named.putAll(other.named);
        places.clear();
        places.putAll(other.places);
    }

    public Collection<TargetHandle> controlled() {
        return List.copyOf(controlled.values());
    }

    public boolean isControlled(String id) {
        return controlled.containsKey(id);
    }

    public void control(Collection<TargetHandle> targets) {
        for (TargetHandle t : targets) controlled.put(t.id(), t);
    }

    public void uncontrol(Collection<TargetHandle> targets) {
        for (TargetHandle t : targets) controlled.remove(t.id());
    }

    public List<TargetHandle> focus() {
        return List.copyOf(focus);
    }

    public void setFocus(Collection<TargetHandle> targets) {
        focus.clear();
        focus.addAll(targets);
    }

    /**
     * A reference changed identity: a block was detached into a magical object, or pending creation materialised.
     * Updates control and focus in place so "it"/"them" keep pointing at the same physical thing.
     */
    public void remap(String oldId, TargetHandle replacement) {
        if (controlled.containsKey(oldId)) {
            LinkedHashMap<String, TargetHandle> copy = new LinkedHashMap<>();
            for (var e : controlled.entrySet()) {
                if (e.getKey().equals(oldId)) copy.put(replacement.id(), replacement);
                else copy.put(e.getKey(), e.getValue());
            }
            controlled.clear();
            controlled.putAll(copy);
        }
        for (int i = 0; i < focus.size(); i++) if (focus.get(i).id().equals(oldId)) focus.set(i, replacement);
    }

    /** Forget an object entirely (it was bound, crumbled, or settled back into the world). */
    public void forget(String id) {
        controlled.remove(id);
        focus.removeIf(h -> h.id().equals(id));
    }

    public void uncontrol(String id) {
        controlled.remove(id);
    }

    /** "Forget." — clears references but does not release magic (spec 4.3). */
    public void clearReferences() {
        focus.clear();
        named.clear();
        places.clear();
    }

    /** "Release all." / death / logout. */
    public void releaseAll() {
        controlled.clear();
        focus.clear();
    }
}
