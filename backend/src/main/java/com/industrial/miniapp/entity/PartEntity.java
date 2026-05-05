package com.industrial.miniapp.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@Entity
@Table(name = "part")
public class PartEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long materialId;

    private String materialName;

    private String specModel;

    private String supplier;

    private Long stockQuantity;

    private String stockQuantityUnit;

    private String category;

    private Long materialTypeId;

    private String version;
}
