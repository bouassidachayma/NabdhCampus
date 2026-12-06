package com.nabdh.server.incident;

import com.nabdh.common.model.Category;
import com.nabdh.common.model.ClassSession;
import com.nabdh.common.model.Room;
import com.nabdh.common.model.RoomSuggestion;
import com.nabdh.server.catalog.CampusCatalog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Proposes replacement rooms for an affected class. A candidate must be free during the slot,
 * large enough, own the failing equipment, and not be hit by another active incident.
 * Candidates are ranked by walking distance, then by the smallest spare capacity.
 */
public final class RoomRecommender {

    static final int MAX_SUGGESTIONS = 3;
    private static final int BUILDING_CHANGE_PENALTY = 10;

    private final CampusCatalog catalog;

    public RoomRecommender(CampusCatalog catalog) {
        this.catalog = catalog;
    }

    public List<RoomSuggestion> suggest(ClassSession session, Room faulty, Category category,
                                        Set<String> blockedRoomIds) {
        List<RoomSuggestion> candidates = new ArrayList<>();
        for (Room room : catalog.rooms()) {
            if (room.getId().equals(faulty.getId()) || blockedRoomIds.contains(room.getId())) {
                continue;
            }
            if (category.requiresEquipment() && !room.hasEquipment(category)) {
                continue;
            }
            if (room.getCapacity() < session.getStudents()) {
                continue;
            }
            if (catalog.isBusy(room.getId(), session.getDay(), session.getStart(), session.getEnd())) {
                continue;
            }
            int distance = distance(faulty, room);
            candidates.add(new RoomSuggestion(room, distance, describe(room, session, category, distance, faulty)));
        }
        Collections.sort(candidates, new Comparator<RoomSuggestion>() {
            @Override
            public int compare(RoomSuggestion a, RoomSuggestion b) {
                if (a.getDistance() != b.getDistance()) {
                    return Integer.compare(a.getDistance(), b.getDistance());
                }
                return Integer.compare(a.getRoom().getCapacity(), b.getRoom().getCapacity());
            }
        });
        return candidates.size() > MAX_SUGGESTIONS ? new ArrayList<>(candidates.subList(0, MAX_SUGGESTIONS)) : candidates;
    }

    static int distance(Room from, Room to) {
        if (from.getBuilding().equals(to.getBuilding())) {
            return Math.abs(from.getFloor() - to.getFloor());
        }
        return BUILDING_CHANGE_PENALTY + from.getFloor() + to.getFloor();
    }

    private static String describe(Room room, ClassSession session, Category category, int distance, Room faulty) {
        StringBuilder sb = new StringBuilder();
        if (!room.getBuilding().equals(faulty.getBuilding())) {
            sb.append("Autre bâtiment (").append(room.getBuilding()).append(")");
        } else if (distance == 0) {
            sb.append("Même bâtiment, même étage");
        } else {
            sb.append("Même bâtiment, ").append(distance).append(distance == 1 ? " étage" : " étages").append(" d'écart");
        }
        if (category.requiresEquipment()) {
            sb.append(" · ").append(category.getLabel()).append(" disponible");
        }
        sb.append(" · ").append(room.getCapacity()).append(" places pour ")
          .append(session.getStudents()).append(" étudiants");
        return sb.toString();
    }
}
