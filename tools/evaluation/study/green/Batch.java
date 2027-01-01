import java.util.ArrayList;
import java.util.List;

final class Batch {
    static List<Integer> select(List<Long> due, long today, long attempts, int limit) {
        if (limit < 0 || attempts < 0) throw new IllegalArgumentException();
        if (limit == 0 || due.isEmpty()) return List.of();
        int cursor = Rotation.position(attempts, due.size());
        var selected = new ArrayList<Integer>();
        for (int left = due.size(); left > 0; left--) {
            if (Due.ready(due.get(cursor), today)) {
                selected.add(cursor);
                if (selected.size() == limit) break;
            }
            if (++cursor == due.size()) cursor = 0;
        }
        return List.copyOf(selected);
    }
}
