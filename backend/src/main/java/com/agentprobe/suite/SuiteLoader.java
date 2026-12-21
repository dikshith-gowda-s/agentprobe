package com.agentprobe.suite;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** Loads test suites from src/main/resources/suites/<name>.json */
@Component
public class SuiteLoader {

    private final JsonMapper json = JsonMapper.builder().build();

    public TestSuite load(String name) {
        if (name == null || !name.matches("[a-z0-9-]+")) { // blocks paths like ../../secret
            throw new IllegalArgumentException("Bad suite name: " + name);
        }
        Resource file = new ClassPathResource("suites/" + name + ".json");
        if (!file.exists()) throw new IllegalArgumentException("No suite called '" + name + "'");
        try (InputStream in = file.getInputStream()) {
            TestSuite suite = json.readValue(in, TestSuite.class);
            if (suite.cases() == null || suite.cases().isEmpty()) {
                throw new IllegalArgumentException("Suite '" + name + "' has no test cases");
            }
            return suite;
        } catch (IOException e) {
            throw new IllegalStateException("Could not read suite '" + name + "'", e);
        }
    }

    public List<String> list() {
        try {
            Resource[] files = new PathMatchingResourcePatternResolver().getResources("classpath:suites/*.json");
            return Arrays.stream(files)
                    .map(Resource::getFilename)
                    .filter(Objects::nonNull)
                    .map(f -> f.replace(".json", ""))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }
}
