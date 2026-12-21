package io.tanio.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class PageQueryTest {

    private static final List<Long> IDS = Arrays.asList(9L, 7L, 4L);

    @Test
    void oneRowMoreThanThePageMeansThereIsANextPage() {
        PageResponse<String> page = answer(query(2, null), IDS);
        assertThat(page.getItems()).containsExactly("no. 9", "no. 7");
        assertThat(page.getNextCursor()).isEqualTo(7);
    }

    @Test
    void theLastPage() {
        PageResponse<String> page = answer(query(3, 10L), IDS);
        assertThat(page.getItems()).hasSize(3);
        assertThat(page.getNextCursor()).isNull();
        assertThat(answer(query(3, 4L), Arrays.asList()).getItems()).isEmpty();
    }

    @Test
    void limits() {
        assertThat(query(null, null).rowsToRead()).isEqualTo(51);
        assertThat(query(100_000, null).rowsToRead()).isEqualTo(101);
        assertThat(query(0, null).rowsToRead()).isEqualTo(2);
        assertThat(query(null, null).beforeId()).isEqualTo(Long.MAX_VALUE);
        assertThat(query(null, 7L).beforeId()).isEqualTo(7);
    }

    private static PageResponse<String> answer(PageQuery query, List<Long> ids) {
        return query.answer(ids, id -> "no. " + id, Function.identity());
    }

    private static PageQuery query(Integer limit, Long cursor) {
        PageQuery query = new PageQuery();
        query.setLimit(limit);
        query.setCursor(cursor);
        return query;
    }
}
