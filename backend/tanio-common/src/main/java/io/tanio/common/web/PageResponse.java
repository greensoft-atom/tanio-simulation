package io.tanio.common.web;

import java.util.List;
import java.util.function.Function;
import lombok.Value;

/**
 * One page of a long list, newest first. The next page is requested with ?cursor=(nextCursor).
 * The service reads one row more than the limit, so it knows without counting whether there is a next page.
 */
@Value
public class PageResponse<T> {

    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 100;

    List<T> items;
    /** Empty = this was the last page. */
    Long nextCursor;

    /** How many rows the caller gets: 50 if it didn't say, at most 100. */
    public static int limit(Integer wanted) {
        return wanted == null ? DEFAULT_LIMIT : Math.max(1, Math.min(wanted, MAX_LIMIT));
    }

    /** @param rows up to limit + 1 rows, newest (highest id) first */
    public static <T> PageResponse<T> of(List<T> rows, int limit, Function<T, Long> id) {
        if (rows.size() <= limit) {
            return new PageResponse<>(rows, null);
        }
        List<T> page = rows.subList(0, limit);
        return new PageResponse<>(page, id.apply(page.get(limit - 1)));
    }
}
