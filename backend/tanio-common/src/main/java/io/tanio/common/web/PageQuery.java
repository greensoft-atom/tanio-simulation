package io.tanio.common.web;

import io.swagger.v3.oas.annotations.Parameter;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.Setter;
import org.springdoc.api.annotations.ParameterObject;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

/**
 * Which part of a long list the caller wants: ?limit=…&amp;cursor=…. All lists are sorted by id, newest first. Spring
 * fills this object from the URL, so it's a normal parameter of the controller method.
 */
@Setter
@ParameterObject
public class PageQuery {

    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 100;

    @Parameter(description = "How many rows: 1 to 100, normally 50")
    private Integer limit;
    @Parameter(description = "The nextCursor of the page before. Leave it out for the newest rows")
    private Long cursor;

    /** The page has only rows with a smaller id than this. */
    public long beforeId() {
        return cursor == null ? Long.MAX_VALUE : cursor;
    }

    /** For a repository: read so many rows. */
    public Pageable rows() {
        return PageRequest.of(0, rowsToRead());
    }

    /** One row more than the page has. So we know without counting whether there is a next page. */
    public int rowsToRead() {
        return limit() + 1;
    }

    /**
     * Turns the rows of the database into the answer.
     *
     * @param rows up to {@link #rowsToRead} rows, highest id first
     * @param info makes the read-only object from a row
     * @param id   the id of a row
     */
    public <R, T> PageResponse<T> answer(List<R> rows, Function<R, T> info, Function<R, Long> id) {
        boolean more = rows.size() > limit();
        List<R> page = more ? rows.subList(0, limit()) : rows;
        return new PageResponse<>(page.stream().map(info).collect(Collectors.toList()),
                more ? id.apply(page.get(page.size() - 1)) : null);
    }

    private int limit() {
        return limit == null ? DEFAULT_LIMIT : Math.max(1, Math.min(limit, MAX_LIMIT));
    }
}
