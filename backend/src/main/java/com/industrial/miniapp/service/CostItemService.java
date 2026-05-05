package com.industrial.miniapp.service;

import com.industrial.miniapp.entity.CostItemEntity;
import com.industrial.miniapp.entity.CurrencyEntity;
import com.industrial.miniapp.entity.PartEntity;
import com.industrial.miniapp.repository.CostItemRepository;
import com.industrial.miniapp.repository.CurrencyRepository;
import com.industrial.miniapp.repository.PartRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class CostItemService {

    private final CostItemRepository costItemRepository;
    private final PartRepository partRepository;
    private final CurrencyRepository currencyRepository;

    public CostItemService(CostItemRepository costItemRepository,
                           PartRepository partRepository,
                           CurrencyRepository currencyRepository) {
        this.costItemRepository = costItemRepository;
        this.partRepository = partRepository;
        this.currencyRepository = currencyRepository;
    }

    public List<Map<String, Object>> list() {
        List<CostItemEntity> items = costItemRepository.findAll();
        return items.stream().map(this::toMap).collect(Collectors.toList());
    }

    public Map<String, Object> getByPartId(Long partId) {
        CostItemEntity entity = costItemRepository.findByPartId(partId).orElse(null);
        if (entity == null) return null;
        return toMap(entity);
    }

    public Map<String, Object> createOrUpdate(Map<String, Object> data) {
        Long partId = toLong(data.get("partId"));
        if (partId == null) throw new RuntimeException("partId不能为空");

        CostItemEntity entity = costItemRepository.findByPartId(partId).orElse(new CostItemEntity());
        entity.setPartId(partId);
        entity.setMaterialCost(toDouble(data.get("materialCost")));
        entity.setManufacturingCost(toDouble(data.get("manufacturingCost")));
        entity.setOverheadCost(toDouble(data.get("overheadCost")));

        double mat = entity.getMaterialCost() != null ? entity.getMaterialCost() : 0;
        double mfg = entity.getManufacturingCost() != null ? entity.getManufacturingCost() : 0;
        double ovh = entity.getOverheadCost() != null ? entity.getOverheadCost() : 0;
        entity.setTotalCost(mat + mfg + ovh);

        if (data.containsKey("currencyId")) entity.setCurrencyId(toLong(data.get("currencyId")));
        if (data.containsKey("remark")) entity.setRemark(str(data.get("remark")));

        entity = costItemRepository.save(entity);
        log.info("成本项保存成功: partId={}, total={}", partId, entity.getTotalCost());
        return toMap(entity);
    }

    public Map<String, Object> calculate(Long partId) {
        PartEntity part = partRepository.findById(partId)
                .orElseThrow(() -> new RuntimeException("零件不存在: id=" + partId));

        CostItemEntity entity = costItemRepository.findByPartId(partId).orElse(new CostItemEntity());
        entity.setPartId(partId);

        long stock = part.getStockQuantity() != null ? part.getStockQuantity() : 1;
        double baseCost = stock * 10.0;

        entity.setMaterialCost(Math.round(baseCost * 0.5 * 100.0) / 100.0);
        entity.setManufacturingCost(Math.round(baseCost * 0.3 * 100.0) / 100.0);
        entity.setOverheadCost(Math.round(baseCost * 0.2 * 100.0) / 100.0);
        entity.setTotalCost(entity.getMaterialCost() + entity.getManufacturingCost() + entity.getOverheadCost());

        if (entity.getCurrencyId() == null) {
            CostItemEntity finalEntity = entity;
            currencyRepository.findAll().stream().findFirst()
                    .ifPresent(c -> finalEntity.setCurrencyId(c.getId()));
        }

        entity = costItemRepository.save(entity);
        log.info("成本自动计算: partId={}, total={}", partId, entity.getTotalCost());
        return toMap(entity);
    }

    @Transactional
    public void deleteByPartId(Long partId) {
        costItemRepository.deleteByPartId(partId);
    }

    private Map<String, Object> toMap(CostItemEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("partId", e.getPartId());
        m.put("materialCost", e.getMaterialCost());
        m.put("manufacturingCost", e.getManufacturingCost());
        m.put("overheadCost", e.getOverheadCost());
        m.put("totalCost", e.getTotalCost());
        m.put("currencyId", e.getCurrencyId());
        m.put("remark", e.getRemark());

        // 关联零件名称
        if (e.getPartId() != null) {
            partRepository.findById(e.getPartId())
                    .ifPresent(p -> m.put("partName", p.getMaterialName()));
        }
        // 关联货币
        if (e.getCurrencyId() != null) {
            currencyRepository.findById(e.getCurrencyId())
                    .ifPresent(c -> {
                        m.put("currencyCode", c.getCode());
                        m.put("currencyName", c.getName());
                        m.put("currencySymbol", c.getSymbol());
                    });
        }
        return m;
    }

    private static String str(Object val) { return val == null ? null : val.toString(); }
    private static Long toLong(Object val) {
        if (val == null) return null;
        if (val instanceof Number) return ((Number) val).longValue();
        try { return Long.parseLong(val.toString().trim()); } catch (NumberFormatException e) { return null; }
    }
    private static Double toDouble(Object val) {
        if (val == null) return null;
        if (val instanceof Number) return ((Number) val).doubleValue();
        try { return Double.parseDouble(val.toString().trim()); } catch (NumberFormatException e) { return null; }
    }
}
