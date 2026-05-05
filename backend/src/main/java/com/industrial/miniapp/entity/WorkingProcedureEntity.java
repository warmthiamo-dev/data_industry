package com.industrial.miniapp.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@Entity
@Table(name = "working_procedure")
public class WorkingProcedureEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long processId;

    private String processName;

    @Column(columnDefinition = "TEXT")
    private String processStep;

    private String operator;

    private String startTime;

    private String endTime;

    @Column(columnDefinition = "TEXT")
    private String proTeq;
}
