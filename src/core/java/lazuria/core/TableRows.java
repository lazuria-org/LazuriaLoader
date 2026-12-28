package lazuria.core;

import java.util.List;
import java.util.function.Predicate;

/**
 * A table a mod keeps as several lists side by side, one per column: the results in one, what each is made of in
 * another, its cost in a third. An entry taken out of one list alone gives every later row another row's result.
 */
public final class TableRows {
    private TableRows() {
    }

    /** Whether the lists are the columns of one table: two or more, all of one length. */
    public static boolean aligned(List<List<?>> columns) {
        return columns.size() > 1 && columns.stream().allMatch(column -> column.size() == columns.get(0).size());
    }

    /** Takes out each row with a cell that is {@code out}, of all the columns at once, and answers how many. */
    public static int removeIf(List<List<?>> columns, Predicate<Object> out) {
        int removed = 0;
        for (int row = columns.get(0).size() - 1; row >= 0; row--) {
            int at = row;
            if (columns.stream().anyMatch(column -> out.test(column.get(at)))) {
                columns.forEach(column -> column.remove(at));
                removed++;
            }
        }
        return removed;
    }
}
