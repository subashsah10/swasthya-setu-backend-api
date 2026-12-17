# Project context
Spring Boot 4.1.1, Java 25, Maven, PostgreSQL (Neon), Docker on Render.
Root package com.swasthyasetu.backend (entities in the root package; controller/, service/, repository/, config/ subpackages).

Rules:
- Never rename or remove existing REST endpoints, JSON field names or entity columns. The React web app and Flutter app depend on them.
- Never return JPA entities from new endpoints. Use Java records as DTOs.
- Never commit secrets. Configuration comes from environment variables.
- Every change needs a unit or MockMvc test. Run ./mvnw test before finishing.
- Do not add dependencies unless the step says so.
- Use constructor injection in new code, SLF4J for logging, never System.out.
- Keep the existing token format and the AuthService public API unless told otherwise.
