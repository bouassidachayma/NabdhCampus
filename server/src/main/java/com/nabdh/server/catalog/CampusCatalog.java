package com.nabdh.server.catalog;

import com.nabdh.common.model.Category;
import com.nabdh.common.model.ClassSession;
import com.nabdh.common.model.Room;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Static knowledge of the campus: rooms and the weekly timetable (read-only after creation). */
public final class CampusCatalog {

    private static final String[] COURSES = {
        "Développement d'applications réparties", "Big Data et Hadoop", "SOA et services Web",
        "Virtualisation et Cloud", "Métaheuristiques", "Machine Learning",
        "Bases de données avancées", "Génie logiciel", "Réseaux avancés", "Systèmes d'exploitation"
    };

    private static final LocalTime[][] SLOTS = {
        {LocalTime.of(8, 30), LocalTime.of(10, 0)},
        {LocalTime.of(10, 10), LocalTime.of(11, 40)},
        {LocalTime.of(13, 30), LocalTime.of(15, 0)},
        {LocalTime.of(15, 10), LocalTime.of(16, 40)}
    };

    private final Map<String, Room> rooms = new LinkedHashMap<>();
    private final List<ClassSession> sessions = new ArrayList<>();

    private CampusCatalog() { }

    /** Demo campus: 3 buildings, 10 rooms, and a deterministic Monday-Friday timetable. */
    public static CampusCatalog demo() {
        CampusCatalog c = new CampusCatalog();
        c.addRoom("A-101", "A", 1, 40, Category.PROJECTOR, Category.AIR_CONDITIONING);
        c.addRoom("A-102", "A", 1, 40, Category.PROJECTOR);
        c.addRoom("A-201", "A", 2, 60, Category.PROJECTOR, Category.AIR_CONDITIONING);
        c.addRoom("A-AMPHI", "A", 0, 200, Category.PROJECTOR, Category.AIR_CONDITIONING);
        c.addRoom("B-LAB1", "B", 1, 30, Category.COMPUTER, Category.NETWORK, Category.PROJECTOR, Category.AIR_CONDITIONING);
        c.addRoom("B-LAB2", "B", 1, 30, Category.COMPUTER, Category.NETWORK, Category.PROJECTOR);
        c.addRoom("B-LAB3", "B", 2, 30, Category.COMPUTER, Category.NETWORK, Category.AIR_CONDITIONING);
        c.addRoom("C-LAB1", "C", 0, 28, Category.COMPUTER, Category.NETWORK, Category.PROJECTOR, Category.AIR_CONDITIONING);
        c.addRoom("C-LAB2", "C", 0, 28, Category.COMPUTER, Category.NETWORK, Category.PROJECTOR);
        c.addRoom("C-201", "C", 2, 45, Category.PROJECTOR);
        c.generateTimetable();
        return c;
    }

    private void addRoom(String id, String building, int floor, int capacity, Category... equipment) {
        EnumSet<Category> set = EnumSet.noneOf(Category.class);
        Collections.addAll(set, equipment);
        rooms.put(id, new Room(id, building, floor, capacity, set));
    }

    /** Roughly one room out of three is free in each slot, so replacement rooms exist. */
    private void generateTimetable() {
        List<Room> list = new ArrayList<>(rooms.values());
        int n = 0;
        for (int d = DayOfWeek.MONDAY.getValue(); d <= DayOfWeek.FRIDAY.getValue(); d++) {
            for (int s = 0; s < SLOTS.length; s++) {
                for (int r = 0; r < list.size(); r++) {
                    if ((d + s + 2 * r) % 3 == 0) {
                        continue;
                    }
                    Room room = list.get(r);
                    String course = COURSES[(d * 5 + s * 3 + r) % COURSES.length];
                    int students = (int) Math.round(room.getCapacity() * 0.8);
                    sessions.add(new ClassSession("S" + (++n), course, room.getId(),
                            DayOfWeek.of(d), SLOTS[s][0], SLOTS[s][1], students));
                }
            }
        }
    }

    public List<Room> rooms() {
        return Collections.unmodifiableList(new ArrayList<>(rooms.values()));
    }

    public Optional<Room> room(String id) {
        return Optional.ofNullable(id == null ? null : rooms.get(id));
    }

    public List<ClassSession> sessionsOn(String roomId, DayOfWeek day) {
        List<ClassSession> out = new ArrayList<>();
        for (ClassSession s : sessions) {
            if (s.getRoomId().equals(roomId) && s.getDay() == day) {
                out.add(s);
            }
        }
        return out;
    }

    /** True if some class already uses the room during the given slot. */
    public boolean isBusy(String roomId, DayOfWeek day, LocalTime start, LocalTime end) {
        for (ClassSession s : sessionsOn(roomId, day)) {
            if (s.overlaps(day, start, end)) {
                return true;
            }
        }
        return false;
    }
}
