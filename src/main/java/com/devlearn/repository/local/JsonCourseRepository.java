package com.devlearn.repository.local;

import com.devlearn.model.Course;
import com.devlearn.repository.CourseRepository;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.type.LogicalType;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

public final class JsonCourseRepository implements CourseRepository {
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .withCoercionConfig(LogicalType.Textual, config -> config
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
            .build();

    private final ClassLoader resources;

    public JsonCourseRepository() {
        this(JsonCourseRepository.class.getClassLoader());
    }

    JsonCourseRepository(ClassLoader resources) {
        this.resources = resources;
    }

    @Override
    public List<Course> load() throws IOException {
        var ids = read("index.json", String[].class);
        if (ids.length == 0) {
            throw new IOException("Empty course index");
        }
        var seen = new HashSet<String>();
        var courses = new ArrayList<Course>();
        for (var id : ids) {
            if (id == null || !id.matches("[a-z][a-z0-9]*(?:-[a-z0-9]+)*") || !seen.add(id)) {
                throw new IOException("Invalid or duplicate course index entry: " + id);
            }
            var course = read(id + ".json", Course.class);
            if (!id.equals(course.id())) {
                throw new IOException("Unexpected course ID in " + id + ".json");
            }
            courses.add(course);
        }
        return List.copyOf(courses);
    }

    private <T> T read(String name, Class<T> type) throws IOException {
        var path = "courses/" + name;
        try (var input = resources.getResourceAsStream(path)) {
            if (input == null) {
                throw new IOException("Missing resource");
            }
            var value = JSON.readValue(input, type);
            if (value == null) {
                throw new IOException("Expected a non-null value");
            }
            return value;
        } catch (IOException e) {
            throw new IOException("Could not load " + path, e);
        }
    }
}
