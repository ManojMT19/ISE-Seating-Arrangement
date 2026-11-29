package edu.ise.seatplan;

import org.springframework.stereotype.Service;
import java.util.*;

@Service
class AllocationService {
    private record RoomPlacement(int cohort, Seat seat, String phase) {}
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
            int positions = regular ? (mixed && b.positions() == 2 ? 3 : b.positions())
                    : (mixed ? b.positions() : Math.min(b.positions(),
                            b.singlePositions() == null ? b.positions() : b.singlePositions()));
            List<Integer> blocked = regular || b.blocked() == null ? List.of() : b.blocked().stream().filter(p -> p <= positions).toList();
            return new Bench(positions, blocked, b.singlePositions());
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
        Map<Long, List<Seat>> roomSeats = seatsByRoom(ids, true);
        Map<Long, List<Seat>> singleRoomSeats = seatsByRoom(ids, false);
        Map<Long, Set<Integer>> alternatingColumns = rooms.findAllById(ids).stream()
                .collect(java.util.stream.Collectors.toMap(room -> room.id, this::alternatingColumns));
        List<String> normalized = usns.stream().map(this::normalize).sorted(String.CASE_INSENSITIVE_ORDER).toList();
        List<Long> rotatableRooms = ids.stream().filter(id -> !roomSeats.getOrDefault(id, List.of()).isEmpty()).toList();
        int offset = rotatableRooms.isEmpty() ? 0 : Math.floorMod(requestedOffset, rotatableRooms.size());
        List<Long> roomOrder = rotateRooms(rotatableRooms, offset);
        List<String> a = normalized.stream().filter(u -> semesterA.equals(groups.get(u))).toList();
        List<String> b = normalized.stream().filter(u -> semesterB.equals(groups.get(u))).toList();
        if (a.size() + b.size() != normalized.size())
            throw new IllegalArgumentException("Every eligible student must map to one of the two selected semesters.");

        Map<Long, Integer> balancedCapacity = new LinkedHashMap<>();
        for (Long id : ids) {
            int[] laneCapacity = laneCapacities(roomSeats.getOrDefault(id, List.of()), alternatingColumns.getOrDefault(id, Set.of()));
            balancedCapacity.put(id, Math.min(laneCapacity[0], laneCapacity[1]));
        }
        int balancedEach = Math.min(Math.min(a.size(), b.size()),
                balancedCapacity.values().stream().mapToInt(Integer::intValue).sum());
        Map<Long, Integer> quotaA = apportion(balancedEach, balancedCapacity, roomOrder);
        Map<Long, Integer> quotaB = new LinkedHashMap<>(quotaA);
        Map<Long, Integer> totalA = new LinkedHashMap<>(quotaA), totalB = new LinkedHashMap<>(quotaB);
        for (Long id : ids)
            placeMixedRoom(roomSeats.getOrDefault(id, List.of()), singleRoomSeats.getOrDefault(id, List.of()),
                    totalA.getOrDefault(id, 0), totalB.getOrDefault(id, 0), mixPattern,
                    alternatingColumns.getOrDefault(id, Set.of()));

        int remainingA = a.size() - totalA.values().stream().mapToInt(Integer::intValue).sum();
        int remainingB = b.size() - totalB.values().stream().mapToInt(Integer::intValue).sum();
        List<Long> overflowOrder = new ArrayList<>(roomOrder);
        Collections.reverse(overflowOrder);
        boolean progress = true;
        while (progress && (remainingA > 0 || remainingB > 0)) {
            progress = false;
            for (int cohort : (remainingA >= remainingB ? List.of(0, 1) : List.of(1, 0))) {
                int remaining = cohort == 0 ? remainingA : remainingB;
                if (remaining <= 0) continue;
                for (Long id : overflowOrder) {
                    if (remaining <= 0) break;
                    while (remaining > 0) {
                        int countA = totalA.getOrDefault(id, 0), countB = totalB.getOrDefault(id, 0);
                        try {
                            List<RoomPlacement> trial = placeMixedRoom(roomSeats.getOrDefault(id, List.of()),
                                    singleRoomSeats.getOrDefault(id, List.of()), countA + (cohort == 0 ? 1 : 0),
                                    countB + (cohort == 1 ? 1 : 0), mixPattern,
                                    alternatingColumns.getOrDefault(id, Set.of()));
                            // Feasibility is decided by the same placement engine used by generation.
                            if (cohort == 0) { totalA.put(id, countA + 1); remainingA--; }
                            else { totalB.put(id, countB + 1); remainingB--; }
                            remaining--; progress = true;
                        } catch (IllegalArgumentException cannotFit) {
                            break;
                        }
                    }
                }
            }
        }
        int assignedA = totalA.values().stream().mapToInt(Integer::intValue).sum();
        int assignedB = totalB.values().stream().mapToInt(Integer::intValue).sum();
        Map<Long, Integer> roomCapacity = new LinkedHashMap<>();
        for (Long id : roomOrder) {
            roomCapacity.put(id, roomSeats.getOrDefault(id, List.of()).size());
        }
        List<RoomRange> ranges = new ArrayList<>();
        int cursorA = 0, cursorB = 0;
        Map<Long, Map<String, Integer>> roomCounts = new LinkedHashMap<>();
        for (Long id : ids) roomCounts.put(id, new LinkedHashMap<>(Map.of(semesterA, 0, semesterB, 0)));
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
        int totalCapacity = roomCapacity.values().stream().mapToInt(Integer::intValue).sum();
        return Map.of("ranges", ranges, "capacity", totalCapacity, "assigned", assigned,
                "unassigned", usns.size() - assigned, "roomCounts", roomCounts,
                "roomCapacity", roomCapacity, "studentOrder", normalized, "shiftOffset", offset,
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

    private Map<Long, List<Seat>> seatsByRoom(List<Long> ids, boolean mixed) throws Exception {
        Map<Long, List<Seat>> result = new LinkedHashMap<>();
        for (Long id : ids) result.put(id, new ArrayList<>());
        for (Seat seat : seats(ids, mixed)) result.computeIfAbsent(seat.roomId(), ignored -> new ArrayList<>()).add(seat);
        return result;
    }

    int[] laneCapacities(List<Seat> roomSeats, Set<Integer> alternatingColumns) {
        int[] capacity = new int[2];
        for (List<Seat> lane : lanes(roomSeats))
            capacity[laneParity(lane.get(0), alternatingColumns)] += lane.size();
        return capacity;
    }

    private Set<Integer> alternatingColumns(Room room) {
        try {
            Layout layout = effectiveLayout(room, true);
            Set<Integer> result = new HashSet<>();
            for (int column = 0; column < layout.columns().size(); column++)
                if (layout.columns().get(column).benches().stream().anyMatch(bench -> bench.positions() >= 3))
                    result.add(column + 1);
            return result;
        } catch (Exception error) {
            throw new IllegalArgumentException("Could not read room layout for mixed placement.", error);
        }
    }

    private List<RoomPlacement> placeMixedRoom(List<Seat> mixedSeats, List<Seat> singleSeats,
            int countA, int countB, String pattern, Set<Integer> alternatingColumns) {
        int capacity = mixedSeats.size();
        if (countA < 0 || countB < 0 || countA + countB > capacity)
            throw new IllegalArgumentException("Room capacity exceeded.");
        List<List<Seat>> roomLanes = lanes(mixedSeats);
        List<Integer> parities = roomLanes.stream()
                .map(lane -> laneParity(lane.get(0), alternatingColumns)).toList();
        int[] laneCapacity = new int[2];
        for (int i = 0; i < roomLanes.size(); i++) laneCapacity[parities.get(i)] += roomLanes.get(i).size();
        boolean requestedAFirst = "A_B_A".equals(pattern);
        boolean aFirst = chooseLanePhase(countA, countB, laneCapacity[0], laneCapacity[1], requestedAFirst);
        int aParity = aFirst ? 0 : 1, bParity = 1 - aParity;
        int paired = Math.min(Math.min(countA, countB), Math.min(laneCapacity[aParity], laneCapacity[bParity]));
        List<Integer> aIndexes = new ArrayList<>(), bIndexes = new ArrayList<>();
        for (int i = 0; i < parities.size(); i++)
            (parities.get(i) == aParity ? aIndexes : bIndexes).add(i);
        Set<Seat> singleSeatSet = new HashSet<>(singleSeats);
        List<Integer> aLaneCounts = fillPreferredLanes(paired, roomLanes, aIndexes, singleSeatSet);
        List<Integer> bLaneCounts = fillPreferredLanes(paired, roomLanes, bIndexes, singleSeatSet);
        Map<Integer, Integer> assignedPerLane = new HashMap<>();
        for (int i = 0; i < aIndexes.size(); i++) assignedPerLane.put(aIndexes.get(i), aLaneCounts.get(i));
        for (int i = 0; i < bIndexes.size(); i++) assignedPerLane.put(bIndexes.get(i), bLaneCounts.get(i));
        List<RoomPlacement> result = new ArrayList<>();
        Set<Seat> occupied = new HashSet<>();
        for (int i = 0; i < roomLanes.size(); i++) {
            int cohort = parities.get(i) == aParity ? 0 : 1;
            int laneCount = assignedPerLane.getOrDefault(i, 0);
            for (int seatIndex = 0; seatIndex < laneCount; seatIndex++) {
                Seat seat = roomLanes.get(i).get(seatIndex);
                result.add(new RoomPlacement(cohort, seat, "MIXED"));
                occupied.add(seat);
            }
        }
        int remainingA = countA - paired, remainingB = countB - paired;
        List<Seat> overflowSeats = mixedSeats.stream().filter(seat -> !occupied.contains(seat)).toList();
        if (remainingA + remainingB > overflowSeats.size())
            throw new IllegalArgumentException("Room capacity exceeded.");
        boolean aOverflowFirst = remainingA > remainingB || (remainingA == remainingB && requestedAFirst);
        int cursor = 0;
        for (int pass = 0; pass < 2; pass++) {
            int cohort = (pass == 0) == aOverflowFirst ? 0 : 1;
            int remaining = cohort == 0 ? remainingA : remainingB;
            for (int i = 0; i < remaining; i++) result.add(new RoomPlacement(cohort, overflowSeats.get(cursor++), "OVERFLOW"));
        }
        return result;
    }

    private int laneParity(Seat seat, Set<Integer> alternatingColumns) {
        int column = Integer.parseInt(seat.column().substring(1));
        return Math.floorMod((alternatingColumns.contains(column) ? column - 1 : 0) + seat.position() - 1, 2);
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
        Map<Long, Set<Integer>> mixedColumnPatterns = rooms.findAllById(ids).stream()
                .collect(java.util.stream.Collectors.toMap(room -> room.id, this::alternatingColumns));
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
                List<Seat> roomMixedSeats = roomSeats.stream().filter(mixedSeats::contains).toList();
                List<RoomPlacement> placements = placeMixedRoom(roomMixedSeats, byRoomSingle.get(id),
                        roomA.size(), roomB.size(), mixPattern, mixedColumnPatterns.getOrDefault(id, Set.of()));
                int cursorA = 0, cursorB = 0;
                for (RoomPlacement placement : placements) {
                    String usn = placement.cohort() == 0 ? roomA.get(cursorA++) : roomB.get(cursorB++);
                    result.add(new Assignment(usn, placement.seat(), placement.phase()));
                }
            } else
                for (int i = 0; i < students.size(); i++)
                    result.add(new Assignment(students.get(i), roomSeats.get(i)));
        }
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
        Set<Seat> validMixedSeats = new HashSet<>(allSeats);
        for (Room room : rooms.findAllById(ids)) {
            List<Seat> roomMixedSeats = allSeats.stream().filter(s -> s.roomId().equals(room.id)).toList();
            List<List<Seat>> roomLanes = lanes(roomMixedSeats);
            Set<Integer> roomAlternatingColumns = alternatingColumns(room);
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
            String firstSemester = null;
            int firstParity = -1;
            for (List<Seat> lane : roomLanes) {
                Seat laneSeat = lane.get(0);
                int parity = laneParity(laneSeat, roomAlternatingColumns);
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
                if (!validMixedSeats.contains(a.seat()))
                    throw new IllegalArgumentException("Room " + room.name + " places overflow outside its effective mixed capacity.");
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
