import java.util.List;
import java.util.stream.IntStream;

final class Batch {
    static List<Integer> select(List<Long> due, long today, long attempts, int limit) {
        return IntStream.range(0, Math.min(limit, due.size())).boxed().toList();
    }
}
