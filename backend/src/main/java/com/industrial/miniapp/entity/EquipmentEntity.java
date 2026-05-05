package com.industrial.miniapp.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@Entity
@Table(name = "equipment")
public class EquipmentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long equipmentId;

    private String equipmentName;

    private String manufacturer;

    private String brand;

    private String specModel;

    private String supplier;

    private String productionDate;

    private Long serviceLife;

    private String depreciationMethod;

    private String location;

    private String techParams;

    private String spareParts;
}
