package edu.ise.seatplan;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RoomDeletionTest {
    private final RoomRepository rooms = mock(RoomRepository.class);
    private final ExamRepository exams = mock(ExamRepository.class);
    private final ApiController controller = new ApiController(rooms, exams,
            new AllocationService(rooms, exams), new StudentImportService());

    @Test void deletesUnusedRoom() throws Exception {
        Room room = new Room("604", 3, 4, 2);
        room.id = 4L;
        when(rooms.findById(4L)).thenReturn(Optional.of(room));
        when(exams.findAll()).thenReturn(List.of());

        ResponseEntity<?> response = controller.deleteRoom(4L);

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        verify(rooms).delete(room);
    }

    @Test void refusesToDeleteRoomUsedBySavedArrangement() throws Exception {
        Room room = new Room("604", 3, 4, 2);
        room.id = 4L;
        when(rooms.findById(4L)).thenReturn(Optional.of(room));
        Exam exam = new Exam();
        exam.saved = true;
        exam.roomIdsJson = "[]";
        exam.assignmentsJson = Json.write(List.of(new Assignment("1BI24IS001",
                new Seat(4L, "604", "C1", 1, 1))));
        when(exams.findAll()).thenReturn(List.of(exam));

        ResponseEntity<?> response = controller.deleteRoom(4L);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertTrue(response.getBody().toString().contains("room '604'"));
        assertTrue(response.getBody().toString().contains("saved arrangements"));
        verify(rooms, never()).delete(any(Room.class));
    }

    @Test void returnsNotFoundWhenRoomDoesNotExist() throws Exception {
        when(rooms.findById(404L)).thenReturn(Optional.empty());

        ResponseEntity<?> response = controller.deleteRoom(404L);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        verify(rooms, never()).deleteById(anyLong());
        verifyNoInteractions(exams);
    }
}
