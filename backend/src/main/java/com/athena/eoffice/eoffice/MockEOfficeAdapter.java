package com.athena.eoffice.eoffice;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Simulated e-Office feed: a bundled JSON fixture (with deliberate duplicates) plus programmatically published events. */
@Component
@ConditionalOnProperty(name = "app.eoffice.adapter", havingValue = "mock", matchIfMissing = true)
public class MockEOfficeAdapter implements EOfficeAdapter {

    private final ObjectMapper mapper;
    private final boolean loadFixture;
    private final List<EOfficeEventDto> feed = new CopyOnWriteArrayList<>();

    public MockEOfficeAdapter(ObjectMapper mapper, @Value("${app.eoffice.mock-fixture:true}") boolean loadFixture) {
        this.mapper = mapper;
        this.loadFixture = loadFixture;
    }

    @PostConstruct
    void load() throws IOException {
        if (!loadFixture) return;
        try (InputStream in = new ClassPathResource("mock/eoffice_sample.json").getInputStream()) {
            feed.addAll(mapper.readValue(in, new TypeReference<List<EOfficeEventDto>>() { }));
        }
    }

    /** Test/bench hook: append events to the simulated feed. */
    public void publish(List<EOfficeEventDto> events) { feed.addAll(events); }

    public void clear() { feed.clear(); }

    @Override public String name() { return "mock"; }

    @Override
    public List<EOfficeEventDto> fetchEvents(Instant since, int limit) {
        List<EOfficeEventDto> out = new ArrayList<>();
        feed.stream().filter(e -> since == null || e.occurredAt().isAfter(since))
                .sorted(Comparator.comparing(EOfficeEventDto::occurredAt)).limit(limit).forEach(out::add);
        return out;
    }
}
