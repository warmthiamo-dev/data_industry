package com.industrial.miniapp.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@Entity
@Table(name = "cost_item")
public class CostItemEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long partId;

    private Double materialCost;

    private Double manufacturingCost;

    private Double overheadCost;

    private Double totalCost;

    private Long currencyId;

    private String remark;
}
