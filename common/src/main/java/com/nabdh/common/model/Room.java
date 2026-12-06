package com.nabdh.common.model;

import java.io.Serializable;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/** A room of the campus (immutable). */
public final class Room implements Serializable {
    private static final long serialVersionUID = 1L;

    private final String id;
    private final String building;
    private final int floor;
    private final int capacity;
    private final Set<Category> equipment;

    public Room(String id, String building, int floor, int capacity, Set<Category> equipment) {
        this.id = id;
        this.building = building;
        this.floor = floor;
        this.capacity = capacity;
        this.equipment = Collections.unmodifiableSet(
                equipment.isEmpty() ? EnumSet.noneOf(Category.class) : EnumSet.copyOf(equipment));
    }

    public String getId() { return id; }
    public String getBuilding() { return building; }
    public int getFloor() { return floor; }
    public int getCapacity() { return capacity; }
    public Set<Category> getEquipment() { return equipment; }

    public boolean hasEquipment(Category category) {
        return equipment.contains(category);
    }

    @Override
    public String toString() {
        return id + " (bât. " + building + ", étage " + floor + ", " + capacity + " places)";
    }
}
