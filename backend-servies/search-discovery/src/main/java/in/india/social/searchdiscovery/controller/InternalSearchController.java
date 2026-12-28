package in.india.social.searchdiscovery.controller;

import in.india.social.searchdiscovery.application.SearchService;
import in.india.social.searchdiscovery.infrastructure.opensearch.OpenSearchIndexManager.IndexVersion;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/v1/search")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPERADMIN')")
public class InternalSearchController {
    private final SearchService service;

    public InternalSearchController(SearchService service) {
        this.service = service;
    }

    @GetMapping("/indices")
    public List<IndexVersion> indices() {
        return service.indices();
    }

    @PostMapping("/reindex/{alias}")
    public IndexVersion rebuild(@PathVariable String alias) {
        return service.rebuild(alias);
    }
}
