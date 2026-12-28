package in.india.social.comment.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class CommentRules {
    private static final Pattern MENTION = Pattern.compile("(?<![A-Za-z0-9_])@([A-Za-z0-9_-]{1,64})");
    private static final Pattern LINK = Pattern.compile("https?://\\S+", Pattern.CASE_INSENSITIVE);
    private static final Pattern REPEATED_CHARACTER = Pattern.compile("(.)\\1{15,}", Pattern.DOTALL);

    private final int maxLength;
    private final int maxLinks;
    private final int maxDepth;

    public CommentRules(
            @Value("${app.comment.max-length:2000}") int maxLength,
            @Value("${app.comment.max-links:2}") int maxLinks,
            @Value("${app.comment.max-depth:5}") int maxDepth) {
        this.maxLength = Math.max(1, Math.min(maxLength, 5000));
        this.maxLinks = Math.max(0, Math.min(maxLinks, 10));
        this.maxDepth = Math.max(1, Math.min(maxDepth, 20));
    }

    public ValidatedComment validate(String body) {
        if (body == null || body.isBlank()) {
            throw new CommentException(HttpStatus.BAD_REQUEST, "Comment body must not be blank.");
        }
        String normalized = body.strip();
        if (normalized.length() > maxLength) {
            throw new CommentException(HttpStatus.BAD_REQUEST, "Comment exceeds the maximum length.");
        }
        if (LINK.matcher(normalized).results().count() > maxLinks) {
            throw new CommentException(HttpStatus.BAD_REQUEST, "Comment contains too many links.");
        }
        if (REPEATED_CHARACTER.matcher(normalized).find()) {
            throw new CommentException(HttpStatus.BAD_REQUEST, "Comment appears to contain repeated-character spam.");
        }
        List<Mention> mentions = new ArrayList<>();
        Matcher matcher = MENTION.matcher(normalized);
        while (matcher.find()) {
            mentions.add(new Mention(matcher.group(1), matcher.start(), matcher.end()));
            if (mentions.size() > 50) {
                throw new CommentException(HttpStatus.BAD_REQUEST, "Comment contains too many mentions.");
            }
        }
        return new ValidatedComment(normalized, List.copyOf(mentions));
    }

    public int maximumDepth() {
        return maxDepth;
    }

    public record Mention(String userId, int startOffset, int endOffset) {
    }

    public record ValidatedComment(String body, List<Mention> mentions) {
    }
}
