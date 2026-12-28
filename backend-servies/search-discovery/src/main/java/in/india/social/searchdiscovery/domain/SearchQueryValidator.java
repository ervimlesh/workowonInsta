package in.india.social.searchdiscovery.domain;

import java.text.Normalizer;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class SearchQueryValidator {
    private final int maximumLength;

    public SearchQueryValidator(@Value("${app.search.max-query-length:128}") int maximumLength) {
        this.maximumLength = Math.max(16, Math.min(maximumLength, 256));
    }

    public String requireQuery(String query, int minimumLength) {
        if (query == null) {
            throw new SearchException(HttpStatus.BAD_REQUEST, "q is required.");
        }
        String normalized = Normalizer.normalize(query.strip(), Normalizer.Form.NFC);
        if (normalized.length() < minimumLength || normalized.length() > maximumLength
                || normalized.codePoints().anyMatch(Character::isISOControl)) {
            throw new SearchException(
                    HttpStatus.BAD_REQUEST,
                    "q must contain " + minimumLength + "-" + maximumLength + " printable characters.");
        }
        return normalized;
    }

    public String optionalLanguage(String language) {
        if (language == null || language.isBlank()) {
            return null;
        }
        String normalized = language.strip().toLowerCase(Locale.ROOT);
        if (!normalized.matches("[a-z]{2,8}(-[a-z0-9]{1,8})*")) {
            throw new SearchException(HttpStatus.BAD_REQUEST, "language is invalid.");
        }
        return normalized;
    }

    public String optionalLocality(String localityCode, boolean optedIn) {
        if (!optedIn || localityCode == null || localityCode.isBlank()) {
            return null;
        }
        String normalized = localityCode.strip().toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z0-9_-]{2,16}")) {
            throw new SearchException(HttpStatus.BAD_REQUEST, "localityCode is invalid.");
        }
        return normalized;
    }

    public int page(int page, int limit) {
        if (page < 0 || page > 10000 || limit < 1 || limit > 50) {
            throw new SearchException(HttpStatus.BAD_REQUEST, "page must be 0-10000 and limit must be 1-50.");
        }
        return page;
    }
}
