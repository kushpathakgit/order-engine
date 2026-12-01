
package com.orderengine;

import com.orderengine.config.AbstractIntegrationTest;
import com.orderengine.repository.OutboxRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class OutboxRepositoryIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private OutboxRepository outboxRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UUID insertPendingEvent() {

        UUID eventId = UUID.randomUUID();

        jdbcTemplate.update("""
            INSERT INTO outbox_events (
                id,
                aggregate_type,
                aggregate_id,
                event_type,
                payload,
                status
            )
            VALUES (
                ?,
                'ORDER',
                ?,
                'ORDER_CREATED',
                CAST(? AS JSONB),
                'PENDING'
            )
            """,
                eventId,
                Math.abs(eventId.getMostSignificantBits()),
                "{\"event\":\"integration-test\"}"
        );

        return eventId;
    }

    private Map<String, Object> findEvent(UUID eventId) {

        return jdbcTemplate.queryForMap("""
            SELECT
                id,
                status,
                attempts,
                lock_token,
                locked_until,
                next_attempt_at,
                published_at,
                last_error
            FROM outbox_events
            WHERE id = ?
            """, eventId);
    }

    @Test
    void shouldClaimPendingEventAndAssignLease() {

        UUID eventId = insertPendingEvent();

        List<Map<String, Object>> claimedEvents =
                outboxRepository.claimBatch(10);

        Map<String, Object> claimed = claimedEvents.stream()
                .filter(event -> eventId.equals(event.get("id")))
                .findFirst()
                .orElseThrow(() ->
                        new AssertionError("Inserted event was not claimed"));

        assertEquals(eventId, claimed.get("id"));
        assertNotNull(claimed.get("lock_token"));

        assertEquals(
                1,
                ((Number) claimed.get("attempts")).intValue()
        );

        assertEquals(
                "{\"event\":\"integration-test\"}",
                ((String) claimed.get("payload")).replaceAll("\\s", "")
        );

        Map<String, Object> databaseEvent = findEvent(eventId);

        assertEquals("PROCESSING", databaseEvent.get("status"));
        assertNotNull(databaseEvent.get("lock_token"));
        assertNotNull(databaseEvent.get("locked_until"));
    }

    @Test
    void shouldRejectStaleLockTokenWhenMarkingPublished() {

        UUID eventId = insertPendingEvent();

        List<Map<String, Object>> claimedEvents =
                outboxRepository.claimBatch(10);

        Map<String, Object> claimed = claimedEvents.stream()
                .filter(event -> eventId.equals(event.get("id")))
                .findFirst()
                .orElseThrow();

        UUID actualToken = (UUID) claimed.get("lock_token");

        UUID incorrectToken = UUID.randomUUID();

        assertNotEquals(actualToken, incorrectToken);

        // A worker without the current token must not change the row.
        outboxRepository.markPublished(eventId, incorrectToken);

        Map<String, Object> afterIncorrectToken = findEvent(eventId);

        assertEquals(
                "PROCESSING",
                afterIncorrectToken.get("status")
        );

        assertNull(afterIncorrectToken.get("published_at"));

        // The current owner is allowed to publish.
        outboxRepository.markPublished(eventId, actualToken);

        Map<String, Object> afterCorrectToken = findEvent(eventId);

        assertEquals(
                "PUBLISHED",
                afterCorrectToken.get("status")
        );

        assertNotNull(afterCorrectToken.get("published_at"));
        assertNull(afterCorrectToken.get("lock_token"));
        assertNull(afterCorrectToken.get("locked_until"));
    }

    @Test
    void shouldScheduleRetryAfterPublishingFailure() {

        UUID eventId = insertPendingEvent();

        List<Map<String, Object>> claimedEvents =
                outboxRepository.claimBatch(10);

        Map<String, Object> claimed = claimedEvents.stream()
                .filter(event -> eventId.equals(event.get("id")))
                .findFirst()
                .orElseThrow();

        UUID lockToken = (UUID) claimed.get("lock_token");

        String failureMessage = "Kafka broker unavailable";

        outboxRepository.scheduleRetry(
                eventId,
                lockToken,
                failureMessage
        );

        Map<String, Object> retriedEvent = findEvent(eventId);

        assertEquals("PENDING", retriedEvent.get("status"));

        assertEquals(
                1,
                ((Number) retriedEvent.get("attempts")).intValue()
        );

        assertNull(retriedEvent.get("lock_token"));
        assertNull(retriedEvent.get("locked_until"));
        assertNull(retriedEvent.get("published_at"));

        assertEquals(
                failureMessage,
                retriedEvent.get("last_error")
        );

        // The event must not be immediately eligible for another attempt.
        Integer futureRetry = jdbcTemplate.queryForObject("""
            SELECT CASE
                WHEN next_attempt_at > CURRENT_TIMESTAMP THEN 1
                ELSE 0
            END
            FROM outbox_events
            WHERE id = ?
            """, Integer.class, eventId);

        assertEquals(1, futureRetry);
    }

    @Test
    void shouldReclaimEventAfterProcessingLeaseExpires() {

        UUID eventId = insertPendingEvent();

        List<Map<String, Object>> firstClaim =
                outboxRepository.claimBatch(10);

        Map<String, Object> firstWorkerEvent = firstClaim.stream()
                .filter(event -> eventId.equals(event.get("id")))
                .findFirst()
                .orElseThrow();

        UUID firstToken =
                (UUID) firstWorkerEvent.get("lock_token");

        assertNotNull(firstToken);

        // Simulate a worker crashing while owning the event.
        jdbcTemplate.update("""
            UPDATE outbox_events
            SET locked_until =
                CURRENT_TIMESTAMP - INTERVAL '1 second'
            WHERE id = ?
            """, eventId);

        List<Map<String, Object>> secondClaim =
                outboxRepository.claimBatch(10);

        Map<String, Object> secondWorkerEvent = secondClaim.stream()
                .filter(event -> eventId.equals(event.get("id")))
                .findFirst()
                .orElseThrow(() ->
                        new AssertionError(
                                "Expired event was not reclaimed"));

        UUID secondToken =
                (UUID) secondWorkerEvent.get("lock_token");

        assertNotNull(secondToken);
        assertNotEquals(firstToken, secondToken);

        assertEquals(
                2,
                ((Number) secondWorkerEvent.get("attempts")).intValue()
        );

        // The previous worker must no longer be allowed to publish.
        outboxRepository.markPublished(eventId, firstToken);

        Map<String, Object> afterStaleWorker = findEvent(eventId);

        assertEquals(
                "PROCESSING",
                afterStaleWorker.get("status")
        );

        assertEquals(
                secondToken,
                afterStaleWorker.get("lock_token")
        );

        assertNull(afterStaleWorker.get("published_at"));

        // The current worker can still complete the event.
        outboxRepository.markPublished(eventId, secondToken);

        assertEquals(
                "PUBLISHED",
                findEvent(eventId).get("status")
        );
    }
}
