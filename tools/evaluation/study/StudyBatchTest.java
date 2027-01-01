import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StudyBatchTest {
    @Test void dueBoundary() {
        assertTrue(Due.ready(8, 8));
        assertTrue(Due.ready(0, Long.MAX_VALUE));
        assertFalse(Due.ready(-1, Long.MAX_VALUE));
        assertFalse(Due.ready(Long.MAX_VALUE, Long.MIN_VALUE));
    }

    @Test void largeRotation() {
        assertEquals(1, Rotation.position(Long.MAX_VALUE, 3));
        assertEquals(0, Rotation.position(12, 3));
        assertEquals(0, Rotation.position(0, 1));
    }

    @Test void invalidRotation() {
        assertThrows(IllegalArgumentException.class, () -> Rotation.position(-1, 5));
        assertThrows(IllegalArgumentException.class, () -> Rotation.position(1, 0));
        assertThrows(IllegalArgumentException.class, () -> Rotation.position(1, -3));
    }

    @Test void wrapAndFilter() {
        var due = new ArrayList<>(List.of(1L, 9L, -1L, 7L, 3L));
        var snapshot = List.copyOf(due);
        var result = Batch.select(due, 7, 8, 2);
        assertEquals(List.of(3, 4), result);
        assertEquals(List.of(4, 0, 3), Batch.select(due, 7, 4, Integer.MAX_VALUE));
        assertEquals(snapshot, due);
        assertThrows(UnsupportedOperationException.class, () -> result.add(0));
    }

    @Test void validateBeforeEmpty() {
        assertThrows(IllegalArgumentException.class, () -> Batch.select(List.of(), 0, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> Batch.select(List.of(), 0, 0, -1));
        assertTrue(Batch.select(List.of(), 0, 1, 2).isEmpty());
        assertTrue(Batch.select(List.of(1L), 1, 0, 0).isEmpty());
    }

    @Test void singleTraversal() {
        var due = List.of(0L, 0L, 0L);
        assertEquals(List.of(1, 2, 0), Batch.select(due, 0, Long.MAX_VALUE, 10));
        assertTrue(Batch.select(List.of(-1L, 9L), 2, 1, 2).isEmpty());
    }
}
