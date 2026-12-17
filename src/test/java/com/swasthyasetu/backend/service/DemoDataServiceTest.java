package com.swasthyasetu.backend.service;

import com.swasthyasetu.backend.LocalityEntity;
import com.swasthyasetu.backend.SurveyEntity;
import com.swasthyasetu.backend.repository.HealthcareResourceRepository;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.SurveyRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DemoDataServiceTest {

    @Test
    void resetAddsRepeatableV2DemoSurveysAndKeepsLegacyReturnCount() {
        SurveyRepository surveyRepository = mock(SurveyRepository.class);
        LocalityRepository localityRepository = mock(LocalityRepository.class);
        HealthcareResourceRepository resourceRepository =
                mock(HealthcareResourceRepository.class);
        when(surveyRepository.findAll()).thenReturn(List.of());
        when(resourceRepository.findAll()).thenReturn(List.of());

        List<String> names = List.of(
                "Avalahalli", "Yelahanka", "Harohalli",
                "Whitefield", "Kengeri", "Devanahalli"
        );
        for (String name : names) {
            LocalityEntity locality = new LocalityEntity();
            locality.setName(name);
            locality.setActive(true);
            locality.setDemoData(true);
            locality.setLatitude(13.0);
            locality.setLongitude(77.0);
            when(localityRepository.findByNameIgnoreCase(name))
                    .thenReturn(Optional.of(locality));
        }

        DemoDataService service = new DemoDataService(
                surveyRepository, localityRepository, resourceRepository
        );

        assertEquals(4, service.resetDemoSurveys());
        ArgumentCaptor<Iterable<SurveyEntity>> captor =
                ArgumentCaptor.forClass(Iterable.class);
        verify(surveyRepository).saveAll(captor.capture());
        List<SurveyEntity> saved = (List<SurveyEntity>) captor.getValue();
        assertEquals(244, saved.size());
        assertEquals(240,
                saved.stream().filter(s -> Integer.valueOf(2).equals(s.getSchemaVersion()))
                        .count());
    }
}
