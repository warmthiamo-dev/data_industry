package com.industrial.miniapp.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@Entity
@Table(name = "stock_record")
public class StockRecordEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long stockRecordId;

    private String recordType;

    private Long quantity;

    private String recordDate;

    private String operator;

    @Column(columnDefinition = "TEXT")
    private String remark;
}
