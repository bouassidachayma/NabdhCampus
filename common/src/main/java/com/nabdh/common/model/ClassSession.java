package com.nabdh.common.model;

import java.io.Serializable;
import java.time.DayOfWeek;
import java.time.LocalTime;

/** One weekly class of the timetable (immutable). */
public final class ClassSession implements Serializable {
    private static final long serialVersionUID = 1L;

    private final String id;
    private final String course;
    private final String roomId;
    private final DayOfWeek day;
    private final LocalTime start;
    private final LocalTime end;
    private final int students;

    public ClassSession(String id, String course, String roomId, DayOfWeek day,
                        LocalTime start, LocalTime end, int students) {
        this.id = id;
        this.course = course;
        this.roomId = roomId;
        this.day = day;
        this.start = start;
        this.end = end;
        this.students = students;
    }

    public String getId() { return id; }
    public String getCourse() { return course; }
    public String getRoomId() { return roomId; }
    public DayOfWeek getDay() { return day; }
    public LocalTime getStart() { return start; }
    public LocalTime getEnd() { return end; }
    public int getStudents() { return students; }

    /** True if this class overlaps the given slot on the given day. */
    public boolean overlaps(DayOfWeek otherDay, LocalTime otherStart, LocalTime otherEnd) {
        return day == otherDay && start.isBefore(otherEnd) && otherStart.isBefore(end);
    }

    @Override
    public String toString() {
        return course + " [" + roomId + ", " + day + " " + start + "-" + end + ", " + students + " étudiants]";
    }
}
