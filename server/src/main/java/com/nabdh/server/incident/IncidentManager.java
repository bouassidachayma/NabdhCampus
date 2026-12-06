package com.nabdh.server.incident;

import com.nabdh.common.NabdhException;
import com.nabdh.common.NabdhException.Code;
import com.nabdh.common.model.AffectedSession;
import com.nabdh.common.model.Category;
import com.nabdh.common.model.ClassSession;
import com.nabdh.common.model.ImpactAssessment;
import com.nabdh.common.model.Incident;
import com.nabdh.common.model.IncidentEvent;
import com.nabdh.common.model.IncidentStatus;
import com.nabdh.common.model.Report;
import com.nabdh.common.model.Room;
import com.nabdh.common.model.Severity;
import com.nabdh.server.catalog.CampusCatalog;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Core business logic. Groups duplicate reports into live incidents, escalates their severity,
 * and computes impact and replacement rooms.
 *
 * Thread safety: every access to the incident map goes through a ReentrantReadWriteLock
 * (many concurrent readers, one writer). Events are published AFTER the lock is released, so a
 * slow listener can never block other students from reporting.
 */
public final class IncidentManager {

    /** Reports on the same room and category within this delay belong to the same incident. */
    public static final Duration MERGE_WINDOW = Duration.ofMinutes(15);
    private static final int MAX_DESCRIPTION = 200;
    private static final int MAX_NAME = 40;

    private final CampusCatalog catalog;
    private final Clock clock;
    private final IncidentEventBus bus;
    private final ImpactAnalyzer analyzer;
    private final RoomRecommender recommender;

    private final ReentrantReadWriteLock rwLock = new ReentrantReadWriteLock();
    private final Lock readLock = rwLock.readLock();
    private final Lock writeLock = rwLock.writeLock();
    private final Map<Long, IncidentState> incidents = new LinkedHashMap<>();
    private long lastId = 0;

    public IncidentManager(CampusCatalog catalog, Clock clock, IncidentEventBus bus) {
        this.catalog = catalog;
        this.clock = clock;
        this.bus = bus;
        this.analyzer = new ImpactAnalyzer(catalog);
        this.recommender = new RoomRecommender(catalog);
    }

    // ---------------------------------------------------------------- commands

    public Incident reportProblem(String reporter, String roomId, Category category, String description)
            throws NabdhException {
        String who = cleanName(reporter);
        if (category == null) {
            throw new NabdhException(Code.INVALID_REQUEST, "La catégorie du problème est obligatoire.");
        }
        if (!catalog.room(roomId).isPresent()) {
            throw new NabdhException(Code.ROOM_NOT_FOUND, "Salle inconnue : " + roomId);
        }
        String text = description == null ? "" : description.trim();
        if (text.length() > MAX_DESCRIPTION) {
            throw new NabdhException(Code.INVALID_REQUEST,
                    "Description trop longue (" + MAX_DESCRIPTION + " caractères maximum).");
        }

        Incident snapshot;
        IncidentEvent event;
        writeLock.lock();
        try {
            Instant now = clock.instant();
            Report report = new Report(who, text, now);
            IncidentState state = findMergeable(roomId, category, now);
            if (state == null) {
                state = new IncidentState(++lastId, roomId, category, now);
                state.addReport(report);
                incidents.put(state.id, state);
                snapshot = state.toDto();
                event = new IncidentEvent(IncidentEvent.Type.CREATED, snapshot,
                        "Nouvel incident #" + state.id + " : " + category.getLabel() + " en " + roomId, now);
            } else {
                if (state.hasReportFrom(who)) {
                    throw new NabdhException(Code.DUPLICATE_REPORT,
                            "Vous avez déjà signalé ce problème (incident #" + state.id + ").");
                }
                Severity before = state.severity();
                state.addReport(report);
                snapshot = state.toDto();
                if (snapshot.getSeverity().ordinal() > before.ordinal()) {
                    event = new IncidentEvent(IncidentEvent.Type.ESCALATED, snapshot,
                            "Incident #" + state.id + " aggravé : sévérité " + snapshot.getSeverity().getLabel()
                                    + " (" + snapshot.getReportCount() + " signalements)", now);
                } else {
                    event = new IncidentEvent(IncidentEvent.Type.UPDATED, snapshot,
                            "Nouveau signalement sur l'incident #" + state.id
                                    + " (" + snapshot.getReportCount() + " signalements)", now);
                }
            }
        } finally {
            writeLock.unlock();
        }
        bus.publish(event);
        return snapshot;
    }

    public Incident assign(long incidentId, String technician) throws NabdhException {
        String who = cleanName(technician);
        Incident snapshot;
        IncidentEvent event;
        writeLock.lock();
        try {
            IncidentState state = require(incidentId);
            if (!state.isActive()) {
                throw new NabdhException(Code.INVALID_STATE, "L'incident #" + incidentId + " est déjà résolu.");
            }
            state.status = IncidentStatus.ASSIGNED;
            state.assignedTo = who;
            snapshot = state.toDto();
            event = new IncidentEvent(IncidentEvent.Type.ASSIGNED, snapshot,
                    "Incident #" + incidentId + " pris en charge par " + who, clock.instant());
        } finally {
            writeLock.unlock();
        }
        bus.publish(event);
        return snapshot;
    }

    public Incident resolve(long incidentId) throws NabdhException {
        Incident snapshot;
        IncidentEvent event;
        writeLock.lock();
        try {
            IncidentState state = require(incidentId);
            if (!state.isActive()) {
                throw new NabdhException(Code.INVALID_STATE, "L'incident #" + incidentId + " est déjà résolu.");
            }
            state.status = IncidentStatus.RESOLVED;
            state.resolvedAt = clock.instant();
            snapshot = state.toDto();
            event = new IncidentEvent(IncidentEvent.Type.RESOLVED, snapshot,
                    "Incident #" + incidentId + " résolu : " + state.category.getLabel() + " en " + state.roomId,
                    state.resolvedAt);
        } finally {
            writeLock.unlock();
        }
        bus.publish(event);
        return snapshot;
    }

    // ----------------------------------------------------------------- queries

    public List<Incident> list(boolean activeOnly) {
        List<Incident> result = new ArrayList<>();
        readLock.lock();
        try {
            for (IncidentState s : incidents.values()) {
                if (!activeOnly || s.isActive()) {
                    result.add(s.toDto());
                }
            }
        } finally {
            readLock.unlock();
        }
        Collections.sort(result, new Comparator<Incident>() {
            @Override
            public int compare(Incident a, Incident b) {
                if (a.getSeverity() != b.getSeverity()) {
                    return b.getSeverity().ordinal() - a.getSeverity().ordinal();
                }
                return b.getLastReportAt().compareTo(a.getLastReportAt());
            }
        });
        return result;
    }

    public Incident get(long incidentId) throws NabdhException {
        readLock.lock();
        try {
            return require(incidentId).toDto();
        } finally {
            readLock.unlock();
        }
    }

    public ImpactAssessment assess(long incidentId) throws NabdhException {
        readLock.lock();
        try {
            IncidentState state = require(incidentId);
            Incident incident = state.toDto();
            Room faulty = catalog.room(state.roomId).get();
            List<AffectedSession> affected = new ArrayList<>();
            if (state.isActive()) {
                LocalDateTime now = LocalDateTime.now(clock);
                Set<String> blocked = blockedRooms(state.category);
                for (ClassSession s : analyzer.affectedSessions(state.roomId, now)) {
                    affected.add(new AffectedSession(s, recommender.suggest(s, faulty, state.category, blocked)));
                }
            }
            return new ImpactAssessment(incident, affected, clock.instant());
        } finally {
            readLock.unlock();
        }
    }

    public List<Room> rooms() {
        return catalog.rooms();
    }

    // ----------------------------------------------------------------- helpers

    /** Must be called with a lock held. */
    private IncidentState require(long id) throws NabdhException {
        IncidentState state = incidents.get(id);
        if (state == null) {
            throw new NabdhException(Code.INCIDENT_NOT_FOUND, "Incident introuvable : #" + id);
        }
        return state;
    }

    /** Must be called with the write lock held. */
    private IncidentState findMergeable(String roomId, Category category, Instant now) {
        for (IncidentState s : incidents.values()) {
            if (s.isActive() && s.roomId.equals(roomId) && s.category == category
                    && !s.lastReportAt.plus(MERGE_WINDOW).isBefore(now)) {
                return s;
            }
        }
        return null;
    }

    /** Rooms that cannot host a moved class: same failing equipment, or whole room unusable. */
    private Set<String> blockedRooms(Category category) {
        Set<String> blocked = new HashSet<>();
        for (IncidentState s : incidents.values()) {
            if (s.isActive() && (s.category == category || s.category.blocksWholeRoom())) {
                blocked.add(s.roomId);
            }
        }
        return blocked;
    }

    private static String cleanName(String name) throws NabdhException {
        String n = name == null ? "" : name.trim();
        if (n.isEmpty() || n.length() > MAX_NAME) {
            throw new NabdhException(Code.INVALID_REQUEST,
                    "Le nom est obligatoire (" + MAX_NAME + " caractères maximum).");
        }
        return n;
    }
}
