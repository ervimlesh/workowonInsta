package in.india.social.searchdiscovery.infrastructure.opensearch;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class OpenSearchIndexInitializer implements ApplicationRunner {
    private final OpenSearchIndexManager indexManager;

    public OpenSearchIndexInitializer(OpenSearchIndexManager indexManager) {
        this.indexManager = indexManager;
    }

    @Override
    public void run(ApplicationArguments args) {
        indexManager.initialize();
    }
}
