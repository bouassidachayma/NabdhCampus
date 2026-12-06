package com.nabdh.common.model;

/** Type of problem a student can report. */
public enum Category {
    PROJECTOR("Projecteur", true, false),
    COMPUTER("Ordinateurs", true, false),
    NETWORK("Réseau", true, false),
    AIR_CONDITIONING("Climatisation", true, false),
    ELECTRICITY("Électricité", false, true),
    WATER("Eau", false, true),
    OTHER("Autre", false, false);

    private final String label;
    private final boolean equipment;
    private final boolean blocksRoom;

    Category(String label, boolean equipment, boolean blocksRoom) {
        this.label = label;
        this.equipment = equipment;
        this.blocksRoom = blocksRoom;
    }

    public String getLabel() {
        return label;
    }

    /** True if a replacement room must own this kind of equipment. */
    public boolean requiresEquipment() {
        return equipment;
    }

    /** True if the problem makes the whole room unusable (power cut, water leak). */
    public boolean blocksWholeRoom() {
        return blocksRoom;
    }

    @Override
    public String toString() {
        return label;
    }
}
