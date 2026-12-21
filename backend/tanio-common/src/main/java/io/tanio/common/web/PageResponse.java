package io.tanio.common.web;

import java.util.List;
import lombok.Value;

/** One page of a long list, newest first. The next page is requested with ?cursor=(nextCursor), see {@link PageQuery}. */
@Value
public class PageResponse<T> {

    List<T> items;
    /** Empty = this was the last page. */
    Long nextCursor;
}
