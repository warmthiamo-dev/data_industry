package com.industrial.miniapp.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@Entity
@Table(name = "production_order")
public class ProductionOrderEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long orderId;

    private String orderName;

    private Long quantity;

    private String status;

    private String priority;

    private String startDate;

    private String endDate;

    private String actualEndDate;

    private String operator;

    private Long planId;
}
