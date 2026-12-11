package com.example.interview.room;

import java.util.Arrays;
import java.util.List;
import org.springframework.data.domain.PageRequest;

final class Rules {
    private Rules() {}
    static String choice(String field, String value, String... allowed) {
        if (value == null || Arrays.stream(allowed).noneMatch(value::equals)) throw ApiException.invalid(field, "올바른 " + field + " 값을 선택해 주세요.");
        return value;
    }
    static int choice(String field, int value, int... allowed) {
        if (Arrays.stream(allowed).noneMatch(item -> item == value)) throw ApiException.invalid(field, "지원하는 값을 선택해 주세요.");
        return value;
    }
    static void page(int page, int size) {
        if (page < 0 || size < 1 || size > 50 || (long) page * size > Integer.MAX_VALUE)
            throw ApiException.invalid("page", "페이지는 0 이상, 한 페이지 크기는 1~50으로 지정해 주세요.");
    }
    static String search(String text) {
        if (text == null) return "";
        if (text.length() > 120) throw ApiException.invalid("q", "검색어는 120자 이내로 입력해 주세요.");
        return text.strip();
    }
    static List<String> list(List<String> value) { return value == null ? List.of() : value.stream().map(String::strip).toList(); }
}
