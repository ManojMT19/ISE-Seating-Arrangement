package edu.ise.seatplan;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RoomStartupCleanupTest {
    @Test void startupClearsBlockedPositionsOnlyFromDefaultRooms() throws Exception {
        RoomRepository rooms = mock(RoomRepository.class);
        Room regular = new Room("101", 1, 1, 3);
        regular.id = 1L;
        regular.layoutJson = Json.write(new Layout(List.of(new Column(List.of(new Bench(3, List.of(2)))))));
        Room special = new Room("Lab", 1, 1, 3);
        special.id = 2L;
        special.mode = "SPECIAL";
        special.layoutJson = regular.layoutJson;
        when(rooms.findAll()).thenReturn(List.of(regular, special));

        new RoomStartupCleanup(rooms).run(null);

        assertEquals(List.of(), Json.layout(regular.layoutJson).columns().get(0).benches().get(0).blocked());
        assertEquals(List.of(2), Json.layout(special.layoutJson).columns().get(0).benches().get(0).blocked());
        verify(rooms).save(regular);
        verify(rooms, never()).save(special);
    }
}
