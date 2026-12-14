package com.neonclient.ui.hud;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Unified registry of all draggable {@link HudElement} widgets.
 */
public class HudRegistry {
    private final Map<String, HudElement> elements = new LinkedHashMap<>();

    public <T extends HudElement> T register(T element) {
        Objects.requireNonNull(element, "element");
        String id = Objects.requireNonNull(element.getId(), "element.getId()");
        if (id.isBlank()) {
            throw new IllegalArgumentException("HudElement id must not be blank");
        }
        if (elements.containsKey(id)) {
            throw new IllegalArgumentException("Duplicate HudElement id: " + id);
        }
        elements.put(id, element);
        return element;
    }

    public HudElement get(String id) {
        return elements.get(id);
    }

    public List<HudElement> getElements() {
        return Collections.unmodifiableList(new ArrayList<>(elements.values()));
    }

    public int size() {
        return elements.size();
    }
}
