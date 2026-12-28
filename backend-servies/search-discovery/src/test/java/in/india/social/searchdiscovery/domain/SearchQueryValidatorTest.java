package in.india.social.searchdiscovery.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class SearchQueryValidatorTest {
    private final SearchQueryValidator validator = new SearchQueryValidator(128);

    @Test
    void normalizesQueriesAndOnlyUsesLocalityAfterExplicitOptIn() {
        assertEquals("Cafe", validator.requireQuery(" Cafe ", 2));
        assertEquals("IN-DEL", validator.optionalLocality("in-del", true));
        assertEquals(null, validator.optionalLocality("in-del", false));
    }

    @Test
    void rejectsControlCharactersInvalidLocalesAndUnboundedPages() {
        SearchException query = assertThrows(
                SearchException.class, () -> validator.requireQuery("bad\nquery", 2));
        SearchException language = assertThrows(
                SearchException.class, () -> validator.optionalLanguage("en/../../secret"));
        SearchException page = assertThrows(SearchException.class, () -> validator.page(0, 51));

        assertEquals(HttpStatus.BAD_REQUEST, query.status());
        assertEquals(HttpStatus.BAD_REQUEST, language.status());
        assertEquals(HttpStatus.BAD_REQUEST, page.status());
    }
}
