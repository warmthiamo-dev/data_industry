package com.industrial.miniapp.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@Entity
@Table(name = "working_plan")
public class WorkingPlanEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long workingPlanId;

    private String workingPlanName;

    private String operator;

    private String operatorTime;

    private String eqUseStatus;

    private String version;

    @Column(columnDefinition = "TEXT")
    private String description;
}
