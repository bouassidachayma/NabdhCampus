package com.nabdh.server.incident;

import com.nabdh.common.model.ClassSession;
import com.nabdh.server.catalog.CampusCatalog;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Estimates which classes are hit by a problem in a room: today's classes not yet finished. */
public final class ImpactAnalyzer {

    private final CampusCatalog catalog;

    public ImpactAnalyzer(CampusCatalog catalog) {
        this.catalog = catalog;
    }

    public List<ClassSession> affectedSessions(String roomId, LocalDateTime now) {
        List<ClassSession> result = new ArrayList<>();
        for (ClassSession s : catalog.sessionsOn(roomId, now.getDayOfWeek())) {
            if (s.getEnd().isAfter(now.toLocalTime())) {
                result.add(s);
            }
        }
        Collections.sort(result, new Comparator<ClassSession>() {
            @Override
            public int compare(ClassSession a, ClassSession b) {
                return a.getStart().compareTo(b.getStart());
            }
        });
        return result;
    }
}
