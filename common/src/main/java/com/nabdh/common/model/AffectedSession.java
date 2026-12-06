package com.nabdh.common.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A class hit by an incident, with the best replacement rooms. */
public final class AffectedSession implements Serializable {
    private static final long serialVersionUID = 1L;

    private final ClassSession session;
    private final List<RoomSuggestion> suggestions;

    public AffectedSession(ClassSession session, List<RoomSuggestion> suggestions) {
        this.session = session;
        this.suggestions = Collections.unmodifiableList(new ArrayList<>(suggestions));
    }

    public ClassSession getSession() { return session; }
    public List<RoomSuggestion> getSuggestions() { return suggestions; }
}
