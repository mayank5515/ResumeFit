package com.resumefit.resume;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.List;
import java.util.stream.Stream;

/** The resume header. Every field is "" when absent (strict LLM schemas don't allow nulls). */
public record Contact(String name, String email, String phone, String location, List<String> links) {

    public static final Contact EMPTY = new Contact("", "", "", "", List.of());

    public Contact {
        name = clean(name);
        email = clean(email);
        phone = clean(phone);
        location = clean(location);
        links = links == null ? List.of()
                : links.stream().map(Contact::clean).filter(s -> !s.isEmpty()).distinct().toList();
    }

    /** "email · phone · location · links" with blanks skipped. */
    @JsonIgnore
    public List<String> details() {
        return Stream.concat(Stream.of(email, phone, location), links.stream()).filter(s -> !s.isEmpty()).toList();
    }

    private static String clean(String s) {
        return s == null ? "" : s.strip();
    }
}
