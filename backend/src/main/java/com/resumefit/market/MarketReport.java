package com.resumefit.market;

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
@Table(name = "market_reports")
public class MarketReport extends UserOwnedEntity {

    @Column(name = "resume_id")
    private Long resumeId;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "jd_ids", nullable = false, columnDefinition = "bigint[]")
    private Long[] jdIds;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "skill_frequency_json", nullable = false, columnDefinition = "jsonb")
    private JsonNode skillFrequencyJson;
}
