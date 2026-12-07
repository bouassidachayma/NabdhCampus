package com.nabdh.server.incident;

import com.nabdh.common.model.Category;
import com.nabdh.common.model.ClassSession;
import com.nabdh.common.model.Room;
import com.nabdh.common.model.RoomSuggestion;
import com.nabdh.server.catalog.CampusCatalog;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoomRecommenderTest {
    private final CampusCatalog catalog = CampusCatalog.demo();
    private final RoomRecommender recommender = new RoomRecommender(catalog);
    private final ClassSession session =
            new ClassSession("T", "Test", "B-LAB1", DayOfWeek.MONDAY, LocalTime.of(8, 30), LocalTime.of(10, 0), 24);

    private List<RoomSuggestion> suggest(Category category, Set<String> blocked) {
        Room faulty = catalog.room("B-LAB1").get();
        return recommender.suggest(session, faulty, category, blocked);
    }

    @Test
    void suggestionsRespectEquipmentCapacityAndAvailability() {
        List<RoomSuggestion> list = suggest(Category.PROJECTOR, Collections.<String>emptySet());
        assertTrue(list.size() <= RoomRecommender.MAX_SUGGESTIONS);
        for (RoomSuggestion s : list) {
            Room r = s.getRoom();
            assertFalse(r.getId().equals("B-LAB1"), "never the faulty room");
            assertTrue(r.hasEquipment(Category.PROJECTOR), "needs the failing equipment");
            assertTrue(r.getCapacity() >= session.getStudents(), "must be big enough");
            assertFalse(catalog.isBusy(r.getId(), session.getDay(), session.getStart(), session.getEnd()), "must be free");
        }
    }

    @Test
    void closestRoomsComeFirst() {
        List<RoomSuggestion> list = suggest(Category.PROJECTOR, Collections.<String>emptySet());
        for (int i = 1; i < list.size(); i++) {
            assertTrue(list.get(i - 1).getDistance() <= list.get(i).getDistance());
        }
    }

    @Test
    void blockedRoomsAreExcluded() {
        List<RoomSuggestion> all = suggest(Category.PROJECTOR, Collections.<String>emptySet());
        assertFalse(all.isEmpty(), "demo timetable leaves some free projector room on Monday 08:30");
        Set<String> blocked = new HashSet<>();
        for (RoomSuggestion s : all) {
            blocked.add(s.getRoom().getId());
        }
        for (RoomSuggestion s : suggest(Category.PROJECTOR, blocked)) {
            assertFalse(blocked.contains(s.getRoom().getId()));
        }
    }

    @Test
    void distanceCountsFloorsInTheSameBuildingAndPenalisesBuildingChanges() {
        Room b1 = catalog.room("B-LAB1").get();   // building B, floor 1
        Room b3 = catalog.room("B-LAB3").get();   // building B, floor 2
        Room c1 = catalog.room("C-LAB1").get();   // building C, floor 0
        assertEquals(0, RoomRecommender.distance(b1, b1));
        assertEquals(1, RoomRecommender.distance(b1, b3));
        assertTrue(RoomRecommender.distance(b1, c1) > RoomRecommender.distance(b1, b3));
    }
}
