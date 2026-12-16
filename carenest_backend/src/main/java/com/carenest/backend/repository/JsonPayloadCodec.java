package com.carenest.backend.repository;

import com.carenest.backend.entity.Admin;
import com.carenest.backend.entity.Manager;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

final class JsonPayloadCodec {
    private static final ObjectMapper MAPPER = createMapper();

    @JsonIgnoreProperties(value = {"hibernateLazyInitializer", "handler", "passwordHash", "createdAt"}, ignoreUnknown = true)
    private abstract static class ActorMixin {}

    private JsonPayloadCodec() {}

    private static ObjectMapper createMapper() {
        ObjectMapper m = new ObjectMapper();
        m.registerModule(new JavaTimeModule());
        m.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        m.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        m.addMixIn(Admin.class, ActorMixin.class);
        m.addMixIn(Manager.class, ActorMixin.class);
        return m;
    }

    static ObjectMapper mapper() {
        return MAPPER;
    }

    static String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize JSON payload", ex);
        }
    }

    static <T> T fromJson(String json, Class<T> type) {
        try {
            return MAPPER.readValue(json, type);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to deserialize JSON payload for " + type.getSimpleName(), ex);
        }
    }

    static <T> Page<T> toPage(List<T> all, Pageable pageable) {
        if (pageable == null || pageable.isUnpaged()) {
            return new PageImpl<>(all);
        }
        int start = (int) Math.min(pageable.getOffset(), all.size());
        int end = Math.min(start + pageable.getPageSize(), all.size());
        return new PageImpl<>(all.subList(start, end), pageable, all.size());
    }
}
