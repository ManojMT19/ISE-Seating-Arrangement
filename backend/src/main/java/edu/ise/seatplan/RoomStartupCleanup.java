package edu.ise.seatplan;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Component
class RoomStartupCleanup implements ApplicationRunner {
    private final RoomRepository rooms;

    RoomStartupCleanup(RoomRepository rooms) { this.rooms = rooms; }

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws Exception {
        for (Room room : rooms.findAll()) {
            if (!"DEFAULT".equalsIgnoreCase(room.mode) || room.layoutJson == null) continue;
            Layout layout = Json.layout(room.layoutJson);
            boolean hasBlocked = layout.columns().stream().flatMap(c -> c.benches().stream())
                    .anyMatch(b -> b.blocked() != null && !b.blocked().isEmpty());
            if (!hasBlocked) continue;
            room.layoutJson = Json.write(new Layout(layout.columns().stream()
                    .map(c -> new Column(c.benches().stream()
                            .map(b -> new Bench(b.positions(), List.of(), b.singlePositions())).toList()))
                    .toList(), layout.orientation(), layout.columnWise()));
            rooms.save(room);
        }
    }
}
