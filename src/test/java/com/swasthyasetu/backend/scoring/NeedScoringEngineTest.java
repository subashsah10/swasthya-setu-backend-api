package com.swasthyasetu.backend.scoring;

import com.swasthyasetu.backend.Barrier;
import com.swasthyasetu.backend.CareOutcome;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NeedScoringEngineTest {

    private final NeedScoringEngine engine = new NeedScoringEngine(properties());

    @Test
    void workedExampleIsInsufficientAtFourAndHasFiveSurveyNumbers() {
        Instant now = Instant.parse("2026-12-18T00:00:00Z");
        List<ScoringInput> four = List.of(
                input(now, CareOutcome.NOT_RECEIVED),
                input(now, CareOutcome.DELAYED),
                input(now, CareOutcome.ON_TIME),
                input(now, CareOutcome.NOT_RECEIVED)
        );
        LocalityNeed insufficient = engine.compute(four, now, 0.30);
        assertEquals(LocalityNeed.Status.INSUFFICIENT_DATA, insufficient.status());
        assertEquals(4, insufficient.count());

        List<ScoringInput> five = new java.util.ArrayList<>(four);
        five.add(input(now, CareOutcome.ON_TIME));
        LocalityNeed visible = engine.compute(five, now, 0.30);
        assertEquals(LocalityNeed.Status.OK, visible.status());
        assertEquals(0.50, visible.rawRate(), 0.0001);
        assertEquals(0.40, visible.smoothedRate(), 0.0001);
        assertEquals(LocalityNeed.Band.HIGH, visible.band());
    }

    @Test
    void surveyAtHalfLifeHasWeightPointFive() {
        Instant now = Instant.parse("2026-12-18T00:00:00Z");
        List<ScoringInput> inputs = java.util.stream.IntStream.range(0, 5)
                .mapToObj(i -> new ScoringInput(
                        now.minus(90, ChronoUnit.DAYS),
                        CareOutcome.NOT_RECEIVED,
                        Set.of(Barrier.COST),
                        30
                ))
                .toList();
        LocalityNeed result = engine.compute(inputs, now, 0.30);
        assertEquals(2.5, result.effectiveN(), 0.0001);
    }

    @Test
    void zeroSurveysIsInsufficient() {
        LocalityNeed result = engine.compute(
                List.of(),
                Instant.parse("2026-12-18T00:00:00Z"),
                0.30
        );
        assertEquals(LocalityNeed.Status.INSUFFICIENT_DATA, result.status());
        assertEquals(0, result.count());
    }

    @Test
    void defaultMinimumResponseThresholdAllowsOneSurvey() {
        NeedScoringProperties defaults = new NeedScoringProperties();
        assertEquals(1, defaults.getMinResponses());

        LocalityNeed result = new NeedScoringEngine(defaults).compute(
                List.of(input(Instant.parse("2026-12-18T00:00:00Z"), CareOutcome.NOT_RECEIVED)),
                Instant.parse("2026-12-18T00:00:00Z"),
                0.30
        );
        assertEquals(LocalityNeed.Status.OK, result.status());
        assertEquals(1, result.count());
    }

    @Test
    void wilsonBoundsStayWithinUnitInterval() {
        Instant now = Instant.parse("2026-12-18T00:00:00Z");
        List<ScoringInput> inputs = java.util.stream.IntStream.range(0, 30)
                .mapToObj(i -> input(now, i % 2 == 0
                        ? CareOutcome.NOT_RECEIVED : CareOutcome.ON_TIME))
                .toList();
        LocalityNeed result = engine.compute(inputs, now, 0.30);
        assertTrue(result.ciLow() >= 0 && result.ciLow() <= 1);
        assertTrue(result.ciHigh() >= 0 && result.ciHigh() <= 1);
        assertTrue(result.ciLow() <= result.ciHigh());
    }

    private static ScoringInput input(Instant now, CareOutcome outcome) {
        return new ScoringInput(now, outcome, Set.of(Barrier.COST), 30);
    }

    private static NeedScoringProperties properties() {
        NeedScoringProperties properties = new NeedScoringProperties();
        properties.setHalfLifeDays(90);
        properties.setPriorStrength(5);
        properties.setFallbackPrior(0.30);
        properties.setMinResponses(5);
        properties.setConfidenceHighN(30);
        properties.setConfidenceMediumN(15);
        return properties;
    }
}
