package com.example.interview.room;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.List;

@Converter
public class StringListConverter implements AttributeConverter<List<String>, String> {
    private static final ObjectMapper JSON = new ObjectMapper();
    @Override public String convertToDatabaseColumn(List<String> value) {
        try { return JSON.writeValueAsString(value == null ? List.of() : value); }
        catch (Exception ex) { throw new IllegalArgumentException("Cannot encode string list", ex); }
    }
    @Override public List<String> convertToEntityAttribute(String value) {
        if (value == null) return List.of();
        try { return JSON.readValue(value, new TypeReference<List<String>>() {}); }
        catch (Exception ex) { throw new IllegalArgumentException("Cannot read stored string list", ex); }
    }
}
