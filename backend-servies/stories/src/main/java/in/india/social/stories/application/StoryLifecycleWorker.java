package in.india.social.stories.application;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class StoryLifecycleWorker {
    private final StoriesService stories;

    public StoryLifecycleWorker(StoriesService stories) {
        this.stories = stories;
    }

    @Scheduled(fixedDelayString = "${app.story.cleanup-interval:60000}")
    public void cleanup() {
        stories.cleanup();
    }
}
