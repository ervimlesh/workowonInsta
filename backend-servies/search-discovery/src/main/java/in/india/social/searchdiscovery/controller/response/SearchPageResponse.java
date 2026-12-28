package in.india.social.searchdiscovery.controller.response;

import java.util.List;

public record SearchPageResponse<T>(List<T> items, int page, int limit, int resultCount) {
    public SearchPageResponse {
        items = List.copyOf(items);
    }
}
