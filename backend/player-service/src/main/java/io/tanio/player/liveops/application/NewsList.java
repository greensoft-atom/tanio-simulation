package io.tanio.player.liveops.application;

import java.util.List;
import lombok.Value;

@Value
public class NewsList {
    List<NewsItem> items;
}
