package com.codewalnut.catalog;

import java.nio.file.Path;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.utility.MountableFile;

/**
 * One real MongoDB 7.0 container per test JVM, loaded with the repository's own data/seed.js
 * (50,007 documents), so integration tests exercise the same data, filters and indexes as Compose.
 * Tests that mutate data must restore it (see {@link Fixtures#restore}).
 */
@SpringBootTest(properties = "app.jwt-secret=" + Tokens.SECRET)
@AutoConfigureMockMvc
abstract class MongoIntegrationTest {
    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7.0");

    static {
        MONGO.start();
        MONGO.copyFileToContainer(MountableFile.forHostPath(Path.of("..", "data", "seed.js")), "/tmp/seed.js");
        try {
            ExecResult result = MONGO.execInContainer("mongosh", "--quiet", "/tmp/seed.js");
            if (result.getExitCode() != 0 || !result.getStdout().contains("Catalog documents: 50007")) {
                throw new IllegalStateException("Seeding failed: " + result.getStdout() + result.getStderr());
            }
        } catch (Exception e) {
            throw new IllegalStateException("Could not seed MongoDB test container", e);
        }
    }

    @DynamicPropertySource
    static void mongoProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> MONGO.getReplicaSetUrl("catalog"));
    }
}
