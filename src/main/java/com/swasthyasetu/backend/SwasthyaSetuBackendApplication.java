package com.swasthyasetu.backend;

import com.swasthyasetu.backend.repository.ChgsConfigRepository;
import com.swasthyasetu.backend.repository.HealthCampRepository;
import com.swasthyasetu.backend.repository.HealthcareResourceRepository;
import com.swasthyasetu.backend.repository.LocalityRepository;
import com.swasthyasetu.backend.repository.NgoUserRepository;
import com.swasthyasetu.backend.service.AuthService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.util.List;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class SwasthyaSetuBackendApplication {

    private static final Logger log =
            LoggerFactory.getLogger(SwasthyaSetuBackendApplication.class);

    public static void main(String[] args) {
        SpringApplication.run(SwasthyaSetuBackendApplication.class, args);
    }

    @Bean
    CommandLineRunner seedDefaultNgoUser(
            NgoUserRepository ngoUserRepository,
            AuthService authService,
            Environment environment
    ) {
        return args -> {
            List<NgoUserEntity> existingUsers = ngoUserRepository.findAll();
            for (NgoUserEntity user : existingUsers) {
                boolean changed = false;
                if (user.getRole() == null || user.getRole().isBlank()) {
                    user.setRole("NGO");
                    changed = true;
                }
                if (user.getActive() == null) {
                    user.setActive(true);
                    changed = true;
                }
                if (changed) {
                    ngoUserRepository.save(user);
                }
            }

            ensureAccount(
                    ngoUserRepository,
                    authService,
                    "ngo@swasthyasetu.org",
                    "SwasthyaSetu Health Authority",
                    "NGO",
                    System.getenv("NGO_ADMIN_PASSWORD") == null
                            ? "admin123"
                            : System.getenv("NGO_ADMIN_PASSWORD")
            );

            String adminPassword = System.getenv("ADMIN_INITIAL_PASSWORD");
            if (adminPassword == null) {
                boolean localDevelopment = List.of(environment.getActiveProfiles())
                        .stream()
                        .allMatch(profile -> profile.equalsIgnoreCase("dev")
                                || profile.equalsIgnoreCase("local")
                                || profile.equalsIgnoreCase("default"));
                if (!localDevelopment) {
                    throw new IllegalStateException(
                            "ADMIN_INITIAL_PASSWORD must be set outside local development"
                    );
                }
                adminPassword = "admin123";
            }
            ensureAccount(
                    ngoUserRepository,
                    authService,
                    "admin@swasthyasetu.org",
                    "SwasthyaSetu System Admin",
                    "ADMIN",
                    adminPassword
            );

            for (String email : List.of(
                    "ngo@swasthyasetu.org",
                    "admin@swasthyasetu.org"
            )) {
                ngoUserRepository.findByEmailIgnoreCase(email)
                        .filter(user -> authService.matchesPassword(
                                "admin123", user.getPasswordHash()))
                        .ifPresent(user -> log.error(
                                "Seeded account {} retains an insecure default credential",
                                user.getEmail()
                        ));
            }
        };
    }

    @Bean
    CommandLineRunner seedDemoData(
            ChgsConfigRepository chgsConfigRepository,
            LocalityRepository localityRepository,
            HealthcareResourceRepository resourceRepository,
            HealthCampRepository campRepository
    ) {
        return args -> {
            if (chgsConfigRepository.count() == 0) {
                chgsConfigRepository.save(new ChgsConfigEntity());
            }

            if (localityRepository.count() == 0) {
                localityRepository.saveAll(List.of(
                        locality("Avalahalli", 13.123, 77.579),
                        locality("Yelahanka", 13.100, 77.596),
                        locality("Harohalli", 12.750, 77.510),
                        locality("Whitefield", 12.969, 77.750),
                        locality("Kengeri", 12.917, 77.483),
                        locality("Devanahalli", 13.247, 77.713)
                ));
            }

            if (resourceRepository.count() == 0) {
                resourceRepository.saveAll(List.of(
                        resource("[Demo] Avalahalli Primary Health Centre", "PHC",
                                "Avalahalli", 13.123, 77.579),
                        resource("[Demo] Yelahanka Government Hospital",
                                "GOVERNMENT_HOSPITAL", "Yelahanka", 13.100, 77.596),
                        resource("[Demo] Harohalli Community Pharmacy", "PHARMACY",
                                "Harohalli", 12.750, 77.510),
                        resource("[Demo] Whitefield Women's Health Service",
                                "WOMENS_HEALTH", "Whitefield", 12.969, 77.750),
                        resource("[Demo] Kengeri Nutrition Support Centre",
                                "NUTRITION_SUPPORT", "Kengeri", 12.917, 77.483),
                        resource("[Demo] Devanahalli NGO Support Desk",
                                "NGO_ORGANIZATION", "Devanahalli", 13.247, 77.713),
                        resource("[Demo] Yelahanka Community Clinic", "CLINIC",
                                "Yelahanka", 13.100, 77.596),
                        resource("[Demo] Kengeri Elderly and Disability Support",
                                "ELDERLY_DISABILITY", "Kengeri", 12.917, 77.483)
                ));
            }

            if (campRepository.count() == 0) {
                campRepository.saveAll(List.of(
                        camp("[Demo] Avalahalli Community Health Camp", "Avalahalli", 7),
                        camp("[Demo] Whitefield Women's Wellness Camp", "Whitefield", 14),
                        camp("[Demo] Kengeri Nutrition Screening Camp", "Kengeri", 21),
                        camp("[Demo] Devanahalli Family Health Camp", "Devanahalli", 28)
                ));
            }
        };
    }

    private static void ensureAccount(
            NgoUserRepository repository,
            AuthService authService,
            String email,
            String organization,
            String role,
            String password
    ) {
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("Initial account password cannot be blank");
        }

        NgoUserEntity user = repository.findByEmailIgnoreCase(email)
                .orElseGet(NgoUserEntity::new);
        boolean isNewUser = user.getId() == null;
        user.setEmail(email);
        user.setOrganizationName(organization);
        user.setRole(role);
        if (user.getActive() == null) {
            user.setActive(true);
        }
        if (isNewUser) {
            user.setPasswordHash(authService.hashPassword(password));
        }
        repository.save(user);
    }

    private static LocalityEntity locality(String name, double latitude, double longitude) {
        LocalityEntity locality = new LocalityEntity();
        locality.setName(name);
        locality.setLatitude(latitude);
        locality.setLongitude(longitude);
        locality.setDemoData(true);
        locality.setActive(true);
        return locality;
    }

    private static HealthcareResourceEntity resource(
            String name,
            String category,
            String locality,
            double latitude,
            double longitude
    ) {
        HealthcareResourceEntity resource = new HealthcareResourceEntity();
        resource.setName(name);
        resource.setCategory(category);
        resource.setLocality(locality);
        resource.setAddress("[Demo] Approximate locality-level location");
        resource.setLatitude(latitude);
        resource.setLongitude(longitude);
        resource.setContactInfo("Demo record - verify locally");
        resource.setOperatingHours("Demo schedule - verify locally");
        resource.setVerified(false);
        resource.setActive(true);
        resource.setDemoData(true);
        return resource;
    }

    private static HealthCampEntity camp(String title, String locality, int daysFromNow) {
        HealthCampEntity camp = new HealthCampEntity();
        camp.setTitle(title);
        camp.setLocality(locality);
        camp.setOrganizer("[Demo] SwasthyaSetu");
        camp.setCategory("HEALTH_CAMP");
        camp.setCampDate(LocalDate.now().plusDays(daysFromNow));
        camp.setTimeSlot("09:00-13:00 (demo)");
        camp.setVenue("[Demo] Community venue - verify locally");
        camp.setDescription("[Demo] Upcoming camp listing; verify details locally.");
        camp.setActive(true);
        camp.setDemoData(true);
        return camp;
    }
}
