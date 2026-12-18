package com.swasthyasetu.backend.repository;

import com.swasthyasetu.backend.PostgresTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;

class SurveyRepositoryPostgresTest extends PostgresTestBase {

    @Autowired
    private SurveyRepository surveyRepository;

    @Test
    void customV2QueriesSupportNullAndNonNullArguments() {
        surveyRepository.findV2SurveysNoBounds(false);
        surveyRepository.findV2SurveysNoBounds(true);
        surveyRepository.findV2SurveysFrom(null, false);
        surveyRepository.findV2SurveysFrom(
                Instant.parse("2026-01-01T00:00:00Z"), false);
        surveyRepository.findV2SurveysTo(null, false);
        surveyRepository.findV2SurveysTo(
                Instant.parse("2026-12-31T00:00:00Z"), false);
        surveyRepository.findV2SurveysBounded(null, null, false);
        surveyRepository.findV2SurveysBounded(
                Instant.parse("2026-01-01T00:00:00Z"), null, false);
        surveyRepository.findV2SurveysBounded(
                null, Instant.parse("2026-12-31T00:00:00Z"), false);
        surveyRepository.findV2SurveysBounded(
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-12-31T00:00:00Z"),
                false);
        surveyRepository.findV2Surveys(null, null, false);
        surveyRepository.findV2Surveys(
                Instant.parse("2026-01-01T00:00:00Z"), null, false);
        surveyRepository.findV2Surveys(
                null, Instant.parse("2026-12-31T00:00:00Z"), false);
        surveyRepository.findApprovedV2ForContextNoBounds(false);
        surveyRepository.findApprovedV2ForContextNoBounds(true);
        surveyRepository.findApprovedV2ForContextFrom(
                Instant.parse("2026-01-01T00:00:00Z"), false);
        surveyRepository.findApprovedV2ForContextTo(
                Instant.parse("2026-12-31T00:00:00Z"), false);
        surveyRepository.findApprovedV2ForContextBounded(
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-12-31T00:00:00Z"),
                false);
    }
}
