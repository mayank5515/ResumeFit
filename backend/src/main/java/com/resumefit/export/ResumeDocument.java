package com.resumefit.export;

import com.resumefit.resume.Contact;
import com.resumefit.resume.ParsedResume;

/** Everything a renderer needs: the header plus the (possibly tailored) resume content. */
public record ResumeDocument(String title, Contact contact, String summary, ParsedResume content) {

    public ResumeDocument {
        contact = contact == null ? Contact.EMPTY : contact;
        summary = summary == null ? "" : summary.strip();
    }

    /** The name, or a neutral fallback when the resume has none. */
    public String displayName() {
        return contact.name().isEmpty() ? "Resume" : contact.name();
    }
}
