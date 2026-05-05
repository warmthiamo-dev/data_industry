package com.industrial.miniapp.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@Entity
@Table(name = "quality_inspection")
public class QualityInspectionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long inspectionId;

    private String inspectionName;

    private String inspector;

    private String inspectionDate;

    private String result;

    private String defectType;

    @Column(columnDefinition = "TEXT")
    private String remark;

    private Long partId;

    private Long procedureId;
}
