package in.india.social.trustsafety.business;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import in.india.social.trustsafety.repository.ModerationRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ModerationBusinessTest {
    private static final String POST_ID = "c15d2a7e-3b1a-4a33-9f65-20f7e098f001";
    private static final String AUTHOR_ID = "507f1f77bcf86cd799439011";

    @Mock
    private ModerationRepository repository;

    @Test
    void approvesOrdinaryPostAndPersistsAuditableDecision() {
        ModerationBusiness business = new ModerationBusiness(repository);

        ModerationBusiness.ModerationResponse response = business.check(
                new ModerationBusiness.ModerationRequest(AUTHOR_ID, POST_ID, "A great day at the cricket.", List.of()));

        assertTrue(response.approved());
        verify(repository).save(
                eq(response.decisionId()), eq(POST_ID), eq(AUTHOR_ID), eq("APPROVED"),
                eq("AUTO_APPROVED_BASIC_RULES"), anyString());
    }

    @Test
    void rejectsRepetitiveSpamAndPersistsReason() {
        ModerationBusiness business = new ModerationBusiness(repository);

        ModerationBusiness.ModerationResponse response = business.check(
                new ModerationBusiness.ModerationRequest(AUTHOR_ID, POST_ID, "x".repeat(20), List.of()));

        assertFalse(response.approved());
        org.mockito.Mockito.verify(repository).save(
                eq(response.decisionId()), eq(POST_ID), eq(AUTHOR_ID), eq("REJECTED"),
                eq("REPETITIVE_SPAM"), anyString());
    }
}
