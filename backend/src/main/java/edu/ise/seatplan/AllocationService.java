package edu.ise.seatplan;

import org.springframework.stereotype.Service;
import java.util.*;

@Service
class AllocationService {
    final RoomRepository rooms;
    final ExamRepository exams;

    AllocationService(RoomRepository r, ExamRepository e) {
        rooms = r;
        exams = e;
    }

    List<Seat> seats(List<Long> ids) throws Exception {
        return seats(ids, false);
    }

    List<Seat> seats(List<Long> ids, boolean mixed) throws Exception {
        List<Seat> out = new ArrayList<>();
        for (Room r : rooms.findAllById(ids)) {
            Layout l = effectiveLayout(r, mixed);
            for (int c = 0; c < l.columns().size(); c++) {
                List<Bench> bs = l.columns().get(c).benches();
                int maxPositions = bs.stream().mapToInt(Bench::positions).max().orElse(0);
                for (int p = 1; p <= maxPositions; p++)
                    for (int b = 0; b < bs.size(); b++)
                        if (p <= bs.get(b).positions() && !bs.get(b).blocked().contains(p))
                            out.add(new Seat(r.id, r.name, "C" + (c + 1), b + 1, p));
            }
        }
        return out;
    }

    Layout effectiveLayout(Room room, boolean mixed) throws Exception {
        Layout saved = Json.layout(room.layoutJson);
        boolean regular = "DEFAULT".equalsIgnoreCase(room.mode);
        List<Column> columns = saved.columns().stream().map(c -> new Column(c.benches().stream().map(b -> {
            int positions = regular && !saved.columnWise()
                    ? Math.min(mixed ? 3 : 2, b.positions())
                    : (mixed ? b.positions() : Math.min(b.positions(),
                            b.singlePositions() == null ? b.positions() : b.singlePositions()));
            return new Bench(positions, b.blocked().stream().filter(p -> p <= positions).toList(), b.singlePositions());
        }).toList())).toList();
        return new Layout(columns, saved.orientation(), saved.columnWise());
    }

    Map<String, Object> suggestRanges(List<String> usns, List<Long> ids) throws Exception {
        return suggestRanges(usns, ids, 0);
    }

    Map<String, Object> suggestRanges(List<String> usns, List<Long> ids, int requestedOffset)
            throws Exception {
        Map<Long, Integer> capacity = new LinkedHashMap<>();
        for (Long id : ids)
            capacity.put(id, 0);
        for (Seat seat : seats(ids, false))
            capacity.computeIfPresent(seat.roomId(), (k, v) -> v + 1);
        int totalCapacity = capacity.values().stream().mapToInt(Integer::intValue).sum();
        List<String> ordered = usns.stream().map(this::normalize).sorted(String.CASE_INSENSITIVE_ORDER).toList();
        List<Long> rotatableRooms = ids.stream().filter(id -> capacity.getOrDefault(id, 0) > 0).toList();
        int offset = rotatableRooms.isEmpty() ? 0 : Math.floorMod(requestedOffset, rotatableRooms.size());
        List<Long> roomOrder = rotateRooms(rotatableRooms, offset);
        List<RoomRange> sequential = new ArrayList<>();
        int cursor = 0;
        for (Long id : roomOrder) {
            int count = Math.min(capacity.getOrDefault(id, 0), ordered.size() - cursor);
            if (count > 0) {
                addCircularRanges(sequential, id, ordered.subList(cursor, cursor + count), null);
                cursor += count;
            }
        }
        int assigned = Math.min(usns.size(), totalCapacity);
        int step = assigned == 0 || rotatableRooms.size() < 2 ? 0 : 1;
        int nextOffset = rotatableRooms.isEmpty() ? 0 : (offset + step) % rotatableRooms.size();
        return Map.of("ranges", sequential, "capacity", totalCapacity,
                "assigned", assigned, "unassigned", Math.max(0, usns.size() - totalCapacity),
                "studentOrder", ordered, "shiftOffset", offset, "nextOffset", nextOffset, "shiftStep", step);
    }

    private List<String> rotate(List<String> sorted, int offset) {
        if (sorted.isEmpty() || offset == 0) return sorted;
        List<String> rotated = new ArrayList<>(sorted.size());
        rotated.addAll(sorted.subList(offset, sorted.size()));
        rotated.addAll(sorted.subList(0, offset));
        return rotated;
    }

    private List<Long> rotateRooms(List<Long> values, int offset) {
        if (values.isEmpty() || offset == 0) return values;
        List<Long> rotated = new ArrayList<>(values.size());
        rotated.addAll(values.subList(offset, values.size()));
        rotated.addAll(values.subList(0, offset));
        return rotated;
    }

    private void addCircularRanges(List<RoomRange> ranges, Long roomId, List<String> ordered, String semester) {
        if (ordered.isEmpty()) return;
        int start = 0;
        for (int i = 1; i <= ordered.size(); i++) {
            if (i == ordered.size() || ordered.get(i).compareToIgnoreCase(ordered.get(i - 1)) < 0) {
                ranges.add(new RoomRange(roomId, ordered.get(start), ordered.get(i - 1), semester));
                start = i;
            }
        }
    }

    Map<String, Object> suggestMixedRanges(List<String> usns, List<Long> ids, Map<String, String> groups,
            String semesterA, String semesterB) throws Exception {
        return suggestMixedRanges(usns, ids, groups, semesterA, semesterB, "B_A_B");
    }

    Map<String, Object> suggestMixedRanges(List<String> usns, List<Long> ids, Map<String, String> groups,
            String semesterA, String semesterB, String mixPattern) throws Exception {
        return suggestMixedRanges(usns, ids, groups, semesterA, semesterB, mixPattern, 0);
    }

    Map<String, Object> suggestMixedRanges(List<String> usns, List<Long> ids, Map<String, String> groups,
            String semesterA, String semesterB, String mixPattern, int requestedOffset) throws Exception {
        Map<Long, List<Seat>> roomSeats = new LinkedHashMap<>();
        Map<Long, List<Seat>> singleRoomSeats = new LinkedHashMap<>();
        Map<Long, Integer> evenCapacity = new LinkedHashMap<>(), oddCapacity = new LinkedHashMap<>();
        for (Long id : ids) roomSeats.put(id, new ArrayList<>());
        for (Seat seat : seats(ids, true)) roomSeats.computeIfAbsent(seat.roomId(), k -> new ArrayList<>()).add(seat);
        for (Long id : ids) singleRoomSeats.put(id, new ArrayList<>());
        for (Seat seat : seats(ids, false)) singleRoomSeats.computeIfAbsent(seat.roomId(), k -> new ArrayList<>()).add(seat);
        for (Long id : ids) {
            List<List<Seat>> lanes = lanes(roomSeats.getOrDefault(id, List.of()));
            int even = 0, odd = 0;
            for (int i = 0; i < lanes.size(); i++) {
                if (i % 2 == 0) even += lanes.get(i).size(); else odd += lanes.get(i).size();
            }
            evenCapacity.put(id, even); oddCapacity.put(id, odd);
        }
        List<String> normalized = usns.stream().map(this::normalize).sorted(String.CASE_INSENSITIVE_ORDER).toList();
        List<Long> rotatableRooms = ids.stream().filter(id -> !roomSeats.getOrDefault(id, List.of()).isEmpty()
                || !singleRoomSeats.getOrDefault(id, List.of()).isEmpty()).toList();
        int offset = rotatableRooms.isEmpty() ? 0 : Math.floorMod(requestedOffset, rotatableRooms.size());
        List<String> ordered = normalized;
        List<Long> roomOrder = rotateRooms(rotatableRooms, offset);
        List<String> a = ordered.stream().filter(u -> semesterA.equals(groups.get(u))).toList();
        List<String> b = ordered.stream().filter(u -> semesterB.equals(groups.get(u))).toList();
        if (a.size() + b.size() != ordered.size())
            throw new IllegalArgumentException("Every eligible student must map to one of the two selected semesters.");
        Set<Seat> allConfiguredSeats = new HashSet<>();
        roomSeats.values().forEach(allConfiguredSeats::addAll);
        singleRoomSeats.values().forEach(allConfiguredSeats::addAll);
        int totalCapacity = allConfiguredSeats.size();
        Map<Long, Integer> balancedCapacity = new LinkedHashMap<>();
        for (Long id : ids) {
            int even = evenCapacity.get(id), odd = oddCapacity.get(id);
            balancedCapacity.put(id, Math.min(even, odd));
        }
        int balancedEach = Math.min(Math.min(a.size(), b.size()),
                balancedCapacity.values().stream().mapToInt(Integer::intValue).sum());
        Map<Long, Integer> quotaA = apportion(balancedEach, balancedCapacity, roomOrder);
        Map<Long, Integer> quotaB = new LinkedHashMap<>(quotaA);
        String overflowSemester = a.size() > b.size() ? semesterA : semesterB;
        Map<Long, List<Assignment>> plannedMixed = new LinkedHashMap<>();
        int planCursorA = 0, planCursorB = 0;
        for (Long id : roomOrder) {
            int pairs = quotaA.get(id);
            List<String> pairedA = a.subList(planCursorA, planCursorA + pairs);
            List<String> pairedB = b.subList(planCursorB, planCursorB + pairs);
            plannedMixed.put(id, assignMixed(concat(pairedA, pairedB), roomSeats.get(id), singleRoomSeats.get(id),
                    groups, mixPattern, semesterA, semesterB));
            planCursorA += pairs; planCursorB += pairs;
        }
        Map<Long, Integer> overflowCapacity = new LinkedHashMap<>();
        for (Long id : ids) {
            int baseCount = quotaA.getOrDefault(id, 0) + quotaB.getOrDefault(id, 0);
            int roomSpare = Math.max(0, roomCapacityOf(id, roomSeats, singleRoomSeats) - baseCount);
            int physicallyPlaceable = availableOverflowSeats(singleRoomSeats.get(id), plannedMixed.get(id)).size();
            overflowCapacity.put(id, Math.min(roomSpare, physicallyPlaceable));
        }
        int baseLarger = overflowSemester.equals(semesterA)
                ? quotaA.values().stream().mapToInt(Integer::intValue).sum()
                : quotaB.values().stream().mapToInt(Integer::intValue).sum();
        int largerPopulation = overflowSemester.equals(semesterA) ? a.size() : b.size();
        int overflowCount = Math.min(Math.max(0, largerPopulation - baseLarger), overflowCapacity.values().stream()
                .mapToInt(Integer::intValue).sum());
        Map<Long, Integer> overflowByRoom = apportionOverflow(overflowCount, overflowCapacity, roomOrder);
        Map<Long, Integer> totalA = new LinkedHashMap<>(quotaA), totalB = new LinkedHashMap<>(quotaB);
        if (overflowSemester.equals(semesterA))
            overflowByRoom.forEach((id, n) -> totalA.compute(id, (k, v) -> v + n));
        else
            overflowByRoom.forEach((id, n) -> totalB.compute(id, (k, v) -> v + n));
        int assignedA = totalA.values().stream().mapToInt(Integer::intValue).sum();
        int assignedB = totalB.values().stream().mapToInt(Integer::intValue).sum();
        Map<Long, Integer> roomCapacity = new LinkedHashMap<>();
        for (Long id : roomOrder) {
            Set<Seat> configured = new HashSet<>(roomSeats.get(id));
            configured.addAll(singleRoomSeats.get(id));
            roomCapacity.put(id, configured.size());
        }
        List<RoomRange> ranges = new ArrayList<>();
        int cursorA = 0, cursorB = 0;
        Map<Long, Map<String, Integer>> roomCounts = new LinkedHashMap<>();
        for (Long id : ids) roomCounts.put(id, new LinkedHashMap<>(Map.of(semesterA, 0, semesterB, 0)));
        // Build each semester's serial slices before assigning them to rooms. Rotating
        // rooms first only moved the slice boundaries; equal capacities then produced
        // the same ranges on every click. Each destination keeps its own quota: only
        // the order in which those room-sized slices are taken from the serial list
        // changes. This preserves the hard room capacity cap when room sizes differ.
        for (int block = 0; block < rotatableRooms.size(); block++) {
            Long targetRoom = rotatableRooms.get(Math.floorMod(block + offset, rotatableRooms.size()));
            int countA = totalA.getOrDefault(targetRoom, 0), countB = totalB.getOrDefault(targetRoom, 0);
            if (countA > 0) {
                addSerialRange(ranges, targetRoom, a, cursorA, countA, semesterA);
                cursorA += countA;
                roomCounts.get(targetRoom).put(semesterA, countA);
            }
            if (countB > 0) {
                addSerialRange(ranges, targetRoom, b, cursorB, countB, semesterB);
                cursorB += countB;
                roomCounts.get(targetRoom).put(semesterB, countB);
            }
        }
        int assigned = assignedA + assignedB;
        int shiftStep = assigned == 0 || rotatableRooms.size() < 2 ? 0 : 1;
        return Map.of("ranges", ranges, "capacity", totalCapacity, "assigned", assigned,
                "unassigned", usns.size() - assignedA - assignedB, "roomCounts", roomCounts,
                "roomCapacity", roomCapacity, "studentOrder", ordered, "shiftOffset", offset,
                "nextOffset", rotatableRooms.isEmpty() ? 0 : (offset + shiftStep) % rotatableRooms.size(), "shiftStep", shiftStep);
    }

    private void addSerialRange(List<RoomRange> ranges, Long roomId, List<String> students, int start, int count,
            String semester) {
        if (count <= 0) return;
        ranges.add(new RoomRange(roomId, students.get(start), students.get(start + count - 1), semester));
    }

    private List<String> circularSlice(List<String> students, int start, int count) {
        List<String> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) result.add(students.get((start + i) % students.size()));
        return result;
    }

    private List<String> concat(List<String> a, List<String> b) {
        List<String> all = new ArrayList<>(a); all.addAll(b); return all;
    }

    private int roomCapacityOf(Long id, Map<Long, List<Seat>> mixed, Map<Long, List<Seat>> single) {
        Set<Seat> all = new HashSet<>(mixed.getOrDefault(id, List.of()));
        all.addAll(single.getOrDefault(id, List.of()));
        return all.size();
    }

    private List<Seat> availableOverflowSeats(List<Seat> singleSeats, List<Assignment> mixedAssignments) {
        Set<Seat> occupied = mixedAssignments.stream().map(Assignment::seat).collect(java.util.stream.Collectors.toSet());
        // Overflow students are seated singly in any still-empty physical position.
        // The alternating lane rule applies to paired mixed assignments; applying it
        // to overflow as well strands usable seats whenever cohort sizes differ.
        return singleSeats.stream().filter(seat -> !occupied.contains(seat)).toList();
    }

    private String laneKey(Seat seat) {
        return seat.column() + "|" + seat.position();
    }

    private int laneParity(Seat seat, boolean alternatingColumns) {
        int column = Integer.parseInt(seat.column().substring(1)) - 1;
        return Math.floorMod((alternatingColumns ? column : 0) + seat.position() - 1, 2);
    }

    private Map<Long, Integer> apportion(int count, Map<Long, Integer> capacities, List<Long> order) {
        Map<Long, Integer> out = new LinkedHashMap<>();
        int total = capacities.values().stream().mapToInt(Integer::intValue).sum(), placed = 0;
        Map<Long, Double> remainder = new HashMap<>();
        for (Long id : order) {
            double exact = total == 0 ? 0 : (double) count * capacities.get(id) / total;
            int base = Math.min(capacities.get(id), (int) Math.floor(exact));
            out.put(id, base); placed += base; remainder.put(id, exact - base);
        }
        List<Long> sorted = new ArrayList<>(order);
        sorted.sort(Comparator.comparingDouble((Long id) -> remainder.get(id)).reversed());
        while (placed < count) {
            boolean progressed = false;
            for (Long id : sorted) if (out.get(id) < capacities.get(id) && placed < count) {
                out.compute(id, (k, v) -> v + 1); placed++; progressed = true;
            }
            if (!progressed) break;
        }
        return out;
    }

    private Map<Long, Integer> apportionOverflow(int count, Map<Long, Integer> capacities, List<Long> order) {
        Map<Long, Integer> out = new LinkedHashMap<>();
        for (Long id : order) out.put(id, 0);
        int remaining = count;
        for (int i = order.size() - 1; i >= 0 && remaining > 0; i--) {
            Long id = order.get(i);
            int assigned = Math.min(remaining, capacities.getOrDefault(id, 0));
            out.put(id, assigned);
            remaining -= assigned;
        }
        return out;
    }

    private List<List<Seat>> lanes(List<Seat> roomSeats) {
        Map<String, List<Seat>> lanes = new TreeMap<>(Comparator
                .comparingInt((String key) -> Integer.parseInt(key.substring(0, key.indexOf('|'))))
                .thenComparingInt(key -> Integer.parseInt(key.substring(key.indexOf('|') + 1))));
        for (Seat seat : roomSeats) {
            int column = Integer.parseInt(seat.column().substring(1));
            lanes.computeIfAbsent(column + "|" + seat.position(), k -> new ArrayList<>()).add(seat);
        }
        lanes.values().forEach(list -> list.sort(Comparator.comparingInt(Seat::bench)));
        return new ArrayList<>(lanes.values());
    }

    List<Assignment> generateByRanges(List<String> usns, List<Long> ids, List<RoomRange> rules) throws Exception {
        return generateByRanges(usns, ids, rules, Map.of(), "SINGLE", "B_A_B", "", "");
    }

    List<Assignment> generateByRanges(List<String> usns, List<Long> ids, List<RoomRange> rules,
            Map<String, String> groups, String seatingMode, String mixPattern, String semesterA, String semesterB)
            throws Exception {
        return generateByRanges(usns, ids, rules, groups, seatingMode, mixPattern, semesterA, semesterB, null);
    }

    List<Assignment> generateByRanges(List<String> usns, List<Long> ids, List<RoomRange> rules,
            Map<String, String> groups, String seatingMode, String mixPattern, String semesterA, String semesterB,
            List<String> seatingOrder) throws Exception {
        boolean mixed = "MIXED".equals(seatingMode);
        List<String> normalizedOrder = null;
        if (seatingOrder != null) {
            if (seatingOrder.size() != usns.size())
                throw new IllegalArgumentException("The suggested seating order must contain every eligible student once.");
            normalizedOrder = seatingOrder.stream().map(this::normalize).toList();
            Set<String> orderUsns = new HashSet<>(normalizedOrder);
            if (orderUsns.size() != normalizedOrder.size())
                throw new IllegalArgumentException("The suggested seating order contains a duplicate USN.");
            if (!orderUsns.equals(usns.stream().map(this::normalize).collect(java.util.stream.Collectors.toSet())))
                throw new IllegalArgumentException("The suggested seating order must match the eligible student list.");
        }
        List<Seat> all = seats(ids, mixed);
        Set<Seat> mixedSeats = new HashSet<>(all);
        if (mixed) {
            Set<Seat> validSeats = new HashSet<>(all);
            for (Seat seat : seats(ids, false)) if (validSeats.add(seat)) all.add(seat);
        }
        Map<Long, List<Seat>> byRoom = new LinkedHashMap<>();
        Map<Long, List<Seat>> byRoomSingle = new LinkedHashMap<>();
        for (Long id : ids)
            byRoom.put(id, new ArrayList<>());
        for (Long id : ids) byRoomSingle.put(id, new ArrayList<>());
        for (Seat seat : seats(ids, false)) byRoomSingle.computeIfAbsent(seat.roomId(), k -> new ArrayList<>()).add(seat);
        for (Seat seat : all)
            byRoom.computeIfAbsent(seat.roomId(), k -> new ArrayList<>()).add(seat);
        if (rules == null || rules.isEmpty())
            throw new IllegalArgumentException("Add at least one room USN range before generating the arrangement.");
        Map<Long, List<String>> assigned = new LinkedHashMap<>();
        for (Long id : ids)
            assigned.put(id, new ArrayList<>());
        Map<RoomRange, Integer> matched = new LinkedHashMap<>();
        for (RoomRange rule : rules) {
            String start = normalize(rule.startUsn()), end = normalize(rule.endUsn());
            if (!byRoom.containsKey(rule.roomId()))
                throw new IllegalArgumentException("A range refers to a room that is not selected.");
            if (!start.matches("[A-Z0-9]{8,20}") || !end.matches("[A-Z0-9]{8,20}") || start.compareTo(end) > 0)
                throw new IllegalArgumentException(
                        "Each range must have valid 8–20 character USN endpoints with the first USN no greater than the last.");
            matched.put(rule, 0);
        }
        Set<String> seen = new HashSet<>();
        for (String original : usns) {
            String usn = normalize(original);
            if (!seen.add(usn))
                throw new IllegalArgumentException("Duplicate eligible USN: " + usn);
            List<RoomRange> hits = rules.stream().filter(rule -> {
                String start = normalize(rule.startUsn()), end = normalize(rule.endUsn());
                return usn.compareTo(start) >= 0 && usn.compareTo(end) <= 0
                        && (rule.semester() == null || rule.semester().isBlank()
                                || rule.semester().equals(groups.get(usn)));
            }).toList();
            if (hits.isEmpty())
                throw new IllegalArgumentException("No room range includes eligible USN " + usn
                        + ". Update the ranges or explicitly exclude this student.");
            if (hits.size() > 1)
                throw new IllegalArgumentException(
                        "USN " + usn + " matches more than one room range. Remove overlapping ranges.");
            RoomRange hit = hits.get(0);
            assigned.get(hit.roomId()).add(usn);
            matched.put(hit, matched.get(hit) + 1);
        }
        for (var entry : matched.entrySet())
            if (entry.getValue() == 0)
                throw new IllegalArgumentException("Range " + normalize(entry.getKey().startUsn()) + "–"
                        + normalize(entry.getKey().endUsn()) + " contains no eligible students. Check or remove it.");
        if (mixed) {
            if (!"A_B_A".equals(mixPattern) && !"B_A_B".equals(mixPattern))
                throw new IllegalArgumentException("Choose one of the two mixed-semester bench patterns.");
        }
        List<Assignment> result = new ArrayList<>();
        for (int roomIndex = 0; roomIndex < ids.size(); roomIndex++) {
            Long id = ids.get(roomIndex);
            List<String> students;
            if (normalizedOrder == null) {
                students = assigned.get(id);
                students.sort(String.CASE_INSENSITIVE_ORDER);
            } else {
                Set<String> roomUsns = assigned.get(id).stream().map(this::normalize)
                        .collect(java.util.stream.Collectors.toSet());
                students = normalizedOrder.stream().filter(roomUsns::contains).toList();
            }
            List<Seat> roomSeats = byRoom.get(id);
            if (students.size() > roomSeats.size())
                throw new IllegalArgumentException(
                        "Room " + (roomSeats.isEmpty() ? id : roomSeats.get(0).room()) + " has " + students.size()
                                + " students in its ranges but only " + roomSeats.size() + " available seats.");
            if (mixed) {
                List<String> roomA = students.stream().filter(u -> semesterA.equals(groups.get(u))).toList();
                List<String> roomB = students.stream().filter(u -> semesterB.equals(groups.get(u))).toList();
                if (roomA.size() + roomB.size() != students.size())
                    throw new IllegalArgumentException("Every ranged student in room "
                            + (roomSeats.isEmpty() ? id : roomSeats.get(0).room())
                            + " must map to one of the two selected semesters.");
                int pairs = Math.min(roomA.size(), roomB.size());
                List<String> pairedA = roomA.subList(0, pairs), pairedB = roomB.subList(0, pairs);
                List<Assignment> mixedAssignments = assignMixed(concat(pairedA, pairedB),
                        roomSeats.stream().filter(mixedSeats::contains).toList(), byRoomSingle.get(id), groups, mixPattern,
                        semesterA, semesterB);
                result.addAll(mixedAssignments);
                String overflowSemester = roomA.size() > roomB.size() ? semesterA : semesterB;
                List<String> overflow = roomA.size() > roomB.size() ? roomA.subList(pairs, roomA.size())
                        : roomB.size() > roomA.size() ? roomB.subList(pairs, roomB.size()) : List.of();
                if (!overflow.isEmpty()) {
                    List<Seat> singleSeats = seats(ids, false).stream().filter(s -> s.roomId().equals(id)).toList();
                    List<Seat> available = availableOverflowSeats(singleSeats, mixedAssignments);
                    if (overflow.size() > available.size())
                        throw new IllegalArgumentException("Room " + (roomSeats.isEmpty() ? id : roomSeats.get(0).room())
                                + " has " + available.size() + " remaining single-semester seats for "
                                + overflow.size() + " overflow students.");
                    for (int i = 0; i < overflow.size(); i++)
                        result.add(new Assignment(overflow.get(i), available.get(i), "OVERFLOW"));
                }
            } else
                for (int i = 0; i < students.size(); i++)
                    result.add(new Assignment(students.get(i), roomSeats.get(i)));
        }
        return result;
    }

    private List<Assignment> assignMixed(List<String> students, List<Seat> roomSeats, List<Seat> singleRoomSeats,
            Map<String, String> groups, String pattern, String semesterA, String semesterB) {
        Long roomId = roomSeats.isEmpty() ? null : roomSeats.get(0).roomId();
        List<List<Seat>> roomLanes = lanes(roomSeats);
        boolean alternatingColumns = roomSeats.stream().anyMatch(seat -> seat.position() >= 3);
        List<String> a = students.stream().filter(u -> semesterA.equals(groups.get(u))).toList();
        List<String> b = students.stream().filter(u -> semesterB.equals(groups.get(u))).toList();
        if (a.size() + b.size() != students.size())
            throw new IllegalArgumentException("Every ranged student in room "
                    + (roomSeats.isEmpty() ? roomId : roomSeats.get(0).room())
                    + " must map to one of the two selected semesters.");
        int even = 0, odd = 0;
        List<Integer> laneParities = new ArrayList<>(roomLanes.size());
        for (List<Seat> lane : roomLanes) {
            int parity = laneParity(lane.get(0), alternatingColumns);
            laneParities.add(parity);
            if (parity == 0) even += lane.size(); else odd += lane.size();
        }
        boolean requestedAFirst = "A_B_A".equals(pattern);
        boolean aFirst = alternatingColumns
                ? chooseLanePhase(a.size(), b.size(), even, odd, requestedAFirst)
                : requestedAFirst;
        int capacityA = aFirst ? even : odd, capacityB = aFirst ? odd : even;
        if (a.size() > capacityA || b.size() > capacityB)
            throw new IllegalArgumentException("Room " + (roomSeats.isEmpty() ? roomId : roomSeats.get(0).room())
                    + " has alternating section capacity for " + capacityA + " " + semesterA + " and " + capacityB
                    + " " + semesterB + " students, but the ranges select " + a.size() + " and " + b.size()
                    + ". Adjust the semester ranges to match the physical column layout.");
        List<Assignment> result = new ArrayList<>();
        List<Integer> aLaneIndexes = new ArrayList<>(), bLaneIndexes = new ArrayList<>();
        for (int i = 0; i < roomLanes.size(); i++)
            if ((laneParities.get(i) == 0) == aFirst) aLaneIndexes.add(i); else bLaneIndexes.add(i);
        Set<Seat> singleSeatSet = new HashSet<>(singleRoomSeats);
        List<Integer> aLaneCounts = fillPreferredLanes(a.size(), roomLanes, aLaneIndexes, singleSeatSet);
        List<Integer> bLaneCounts = fillPreferredLanes(b.size(), roomLanes, bLaneIndexes, singleSeatSet);
        Map<Integer, Integer> plannedA = new HashMap<>(), plannedB = new HashMap<>();
        for (int i = 0; i < aLaneIndexes.size(); i++) plannedA.put(aLaneIndexes.get(i), aLaneCounts.get(i));
        for (int i = 0; i < bLaneIndexes.size(); i++) plannedB.put(bLaneIndexes.get(i), bLaneCounts.get(i));
        int cursorA = 0, cursorB = 0;
        for (int i = 0; i < roomLanes.size(); i++) {
            boolean laneA = (laneParities.get(i) == 0) == aFirst;
            List<String> cohort = laneA ? a : b;
            int cursor = laneA ? cursorA : cursorB;
            int toAssign = laneA ? plannedA.get(i) : plannedB.get(i);
            for (Seat seat : roomLanes.get(i)) {
                if (cursor >= cohort.size() || cursor - (laneA ? cursorA : cursorB) >= toAssign) break;
                result.add(new Assignment(cohort.get(cursor++), seat, "MIXED"));
            }
            if (laneA) cursorA = cursor; else cursorB = cursor;
        }
        if (cursorA != a.size() || cursorB != b.size())
            throw new IllegalArgumentException("Room " + (roomSeats.isEmpty() ? roomId : roomSeats.get(0).room())
                    + " could not place every selected student in the alternating sections.");
        return result;
    }

    private List<Integer> fillPreferredLanes(int count, List<List<Seat>> lanes, List<Integer> indexes,
            Set<Seat> singleSeats) {
        List<Integer> out = new ArrayList<>(Collections.nCopies(indexes.size(), 0));
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < indexes.size(); i++) order.add(i);
        order.sort(Comparator.<Integer>comparingInt(i -> (int) lanes.get(indexes.get(i)).stream()
                .filter(seat -> !singleSeats.contains(seat)).count()).reversed()
                .thenComparingInt(i -> indexes.get(i)));
        int remaining = count;
        for (int i : order) {
            int placed = Math.min(remaining, lanes.get(indexes.get(i)).size());
            out.set(i, placed); remaining -= placed;
            if (remaining == 0) break;
        }
        return out;
    }

    private boolean chooseLanePhase(int countA, int countB, int evenCapacity, int oddCapacity, boolean requestedAFirst) {
        int requested = Math.min(countA, requestedAFirst ? evenCapacity : oddCapacity)
                + Math.min(countB, requestedAFirst ? oddCapacity : evenCapacity);
        int reverse = Math.min(countA, requestedAFirst ? oddCapacity : evenCapacity)
                + Math.min(countB, requestedAFirst ? evenCapacity : oddCapacity);
        if (reverse != requested) return reverse > requested ? !requestedAFirst : requestedAFirst;
        int requestedDifference = Math.abs(Math.min(countA, requestedAFirst ? evenCapacity : oddCapacity)
                - Math.min(countB, requestedAFirst ? oddCapacity : evenCapacity));
        int reverseDifference = Math.abs(Math.min(countA, requestedAFirst ? oddCapacity : evenCapacity)
                - Math.min(countB, requestedAFirst ? evenCapacity : oddCapacity));
        return reverseDifference < requestedDifference ? !requestedAFirst : requestedAFirst;
    }

    private String normalize(String usn) {
        return usn == null ? "" : usn.trim().toUpperCase(Locale.ROOT);
    }

    void validate(List<Assignment> a, List<String> eligible, List<Long> ids) throws Exception {
        validate(a, eligible, ids, false);
    }

    void validate(List<Assignment> a, List<String> eligible, List<Long> ids, boolean mixed) throws Exception {
        Set<String> seen = new HashSet<>();
        Set<Seat> used = new HashSet<>();
        Set<Seat> valid = new HashSet<>(seats(ids, mixed));
        if (mixed) valid.addAll(seats(ids, false));
        for (Assignment x : a) {
            if (!seen.add(x.usn()))
                throw new IllegalArgumentException("Duplicate student assignment: " + x.usn());
            if (!valid.contains(x.seat()))
                throw new IllegalArgumentException("Invalid or blocked seat for " + x.usn());
            if (!used.add(x.seat()))
                throw new IllegalArgumentException("Seat " + x.seat().room() + " " + x.seat().column() + " bench "
                        + x.seat().bench() + " position " + x.seat().position() + " is assigned more than once.");
        }
        if (!seen.equals(new HashSet<>(eligible)))
            throw new IllegalArgumentException("Every eligible student must appear exactly once.");
    }

    void validateMixedPairing(List<Assignment> assignments, Map<String, String> groups, List<Long> ids)
            throws Exception {
        Map<String, Long> semesterCounts = groups.values().stream().filter(Objects::nonNull).distinct()
                .collect(java.util.stream.Collectors.toMap(x -> x, x -> 0L, (a, b) -> a, LinkedHashMap::new));
        if (semesterCounts.size() != 2)
            throw new IllegalArgumentException("Mixed seating validation requires exactly two semester labels.");
        String semesterA = semesterCounts.keySet().iterator().next(),
                semesterB = semesterCounts.keySet().stream().skip(1).findFirst().orElseThrow();
        List<Seat> allSeats = seats(ids, true);
        Set<Seat> singleSeats = new HashSet<>(seats(ids, false));
        for (Room room : rooms.findAllById(ids)) {
            List<Seat> roomMixedSeats = allSeats.stream().filter(s -> s.roomId().equals(room.id)).toList();
            List<List<Seat>> roomLanes = lanes(roomMixedSeats);
            boolean alternatingColumns = roomMixedSeats.stream().anyMatch(seat -> seat.position() >= 3);
            Map<Seat, Assignment> mixedBySeat = new HashMap<>();
            List<Assignment> overflow = new ArrayList<>();
            Map<String, Long> roomCounts = new HashMap<>();
            for (Assignment a : assignments) if (a.seat().roomId().equals(room.id)) {
                String phase = a.phase() == null ? "MIXED" : a.phase();
                roomCounts.merge(groups.get(a.usn()), 1L, Long::sum);
                if ("OVERFLOW".equals(phase)) overflow.add(a);
                else {
                    mixedBySeat.put(a.seat(), a);
                }
            }
            long mixedA = mixedBySeat.values().stream().filter(a -> semesterA.equals(groups.get(a.usn()))).count();
            long mixedB = mixedBySeat.values().stream().filter(a -> semesterB.equals(groups.get(a.usn()))).count();
            if (mixedA != mixedB)
                throw new IllegalArgumentException("Room " + room.name + " must have equal semester counts in its mixed phase.");
            String overflowSemester = roomCounts.getOrDefault(semesterA, 0L) > roomCounts.getOrDefault(semesterB, 0L)
                    ? semesterA : semesterB;
            String firstSemester = null;
            int firstParity = -1;
            for (List<Seat> lane : roomLanes) {
                Seat laneSeat = lane.get(0);
                int parity = laneParity(laneSeat, alternatingColumns);
                String laneSemester = null;
                for (Seat seat : lane) {
                    Assignment occupant = mixedBySeat.get(seat);
                    if (occupant == null) continue;
                    String semester = groups.get(occupant.usn());
                    if (!semesterA.equals(semester) && !semesterB.equals(semester))
                        throw new IllegalArgumentException("Room " + room.name + " contains a student without a valid semester label.");
                    if (laneSemester != null && !laneSemester.equals(semester))
                        throw new IllegalArgumentException("Room " + room.name + " mixes semesters within one seating section.");
                    laneSemester = semester;
                }
                if (laneSemester == null) continue;
                if (firstSemester == null) {
                    firstSemester = laneSemester;
                } else {
                    String expected = parity == firstParity ? firstSemester
                            : (firstSemester.equals(semesterA) ? semesterB : semesterA);
                    if (!expected.equals(laneSemester))
                        throw new IllegalArgumentException("Room " + room.name + " does not alternate semesters across its seating sections.");
                }
                if (firstParity < 0) firstParity = parity;
            }
            for (Assignment a : overflow) {
                if (!singleSeats.contains(a.seat()))
                    throw new IllegalArgumentException("Room " + room.name + " places overflow outside its single-semester configuration.");
                if (!overflowSemester.equals(groups.get(a.usn())))
                    throw new IllegalArgumentException("Room " + room.name + " overflow must contain only its majority semester.");
                // Overflow occupies otherwise empty single-semester seats. It is not
                // part of the alternating mixed phase and can use any such position.
            }
        }
    }

    void validateRanges(List<Assignment> assignments, List<RoomRange> rules) {
        validateRanges(assignments, rules, Map.of());
    }

    void validateRanges(List<Assignment> assignments, List<RoomRange> rules, Map<String, String> groups) {
        if (rules == null || rules.isEmpty())
            return;
        for (Assignment a : assignments) {
            String u = normalize(a.usn());
            List<RoomRange> matches = rules.stream()
                    .filter(r -> u.compareTo(normalize(r.startUsn())) >= 0 && u.compareTo(normalize(r.endUsn())) <= 0
                            && (r.semester() == null || r.semester().isBlank() || r.semester().equals(groups.get(u))))
                    .toList();
            if (matches.size() != 1 || !Objects.equals(matches.get(0).roomId(), a.seat().roomId()))
                throw new IllegalArgumentException("USN " + u
                        + " must remain in its configured room range. Change the ranges before moving this student to another room.");
        }
    }
}
