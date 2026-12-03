package com.resumefit.analysis;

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

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "analyses")
public class Analysis extends UserOwnedEntity {

    @Column(name = "resume_id", nullable = false)
    private Long resumeId;

    @Column(name = "jd_id", nullable = false)
    private Long jdId;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal score;

    @Column(name = "embedding_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal embeddingScore;

    @Column(name = "llm_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal llmScore;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "matched_json", nullable = false, columnDefinition = "jsonb")
    private JsonNode matchedJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "missing_json", nullable = false, columnDefinition = "jsonb")
    private JsonNode missingJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "weak_json", nullable = false, columnDefinition = "jsonb")
    private JsonNode weakJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "suggestions_json", columnDefinition = "jsonb")
    private JsonNode suggestionsJson;
}
