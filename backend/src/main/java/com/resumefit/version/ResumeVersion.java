package com.resumefit.version;

import com.fasterxml.jackson.databind.JsonNode;
import com.resumefit.common.entity.UserOwnedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "resume_versions")
public class ResumeVersion extends UserOwnedEntity {

    @Column(name = "resume_id", nullable = false)
    private Long resumeId;

    @Column(name = "jd_id")
    private Long jdId;

    @Column(nullable = false, length = 100)
    private String label;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "content_json", nullable = false, columnDefinition = "jsonb")
    private JsonNode contentJson;

    @Column(name = "parent_version_id")
    private Long parentVersionId;
}
