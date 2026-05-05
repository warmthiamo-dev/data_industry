package com.industrial.miniapp.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@Entity
@Table(name = "maintenance_record")
public class MaintenanceRecordEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long maintenanceId;

    private String maintenanceType;

    private String maintenanceDate;

    private String nextMaintenanceDate;

    private String technician;

    private String cost;

    private String costUnit;

    private String costUnitName;

    private String status;

    private Long equipmentId;
}
