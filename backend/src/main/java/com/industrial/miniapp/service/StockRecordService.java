package com.industrial.miniapp.service;

import com.industrial.miniapp.entity.StockRecordEntity;
import com.industrial.miniapp.repository.StockRecordRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Slf4j
@Service
public class StockRecordService {

    private final StockRecordRepository stockRepository;

    private static final AtomicLong idCounter = new AtomicLong(1);

    public StockRecordService(StockRecordRepository stockRepository) {
        this.stockRepository = stockRepository;
    }

    @jakarta.annotation.PostConstruct
    public void initCounter() {
        Long maxId = stockRepository.findMaxStockRecordId();
        if (maxId != null && maxId > 0) {
            idCounter.set(maxId + 1);
            log.info("库存编号计数器初始化: 下一个编号={}", maxId + 1);
        }
    }

    public List<Map<String, Object>> list(String keyword) {
        List<StockRecordEntity> entities;
        if (keyword != null && !keyword.isBlank()) {
            entities = stockRepository.findByRecordTypeContainingIgnoreCase(keyword);
        } else {
            entities = stockRepository.findAll();
        }
        return entities.stream().map(this::toMap).collect(Collectors.toList());
    }

    public Map<String, Object> create(Map<String, Object> data) {
        StockRecordEntity entity = new StockRecordEntity();
        Object idVal = data.get("stockRecordId");
        if (idVal == null || String.valueOf(idVal).isBlank() || "null".equals(String.valueOf(idVal))) {
            entity.setStockRecordId(idCounter.getAndIncrement());
        } else {
            entity.setStockRecordId(toLong(idVal));
        }
        applyData(entity, data);
        entity = stockRepository.save(entity);
        return toMap(entity);
    }

    public Map<String, Object> update(String id, Map<String, Object> data) {
        StockRecordEntity entity = stockRepository.findById(Long.parseLong(id))
                .orElseThrow(() -> new RuntimeException("库存记录不存在: id=" + id));
        applyData(entity, data);
        entity = stockRepository.save(entity);
        return toMap(entity);
    }

    public void delete(String id) {
        stockRepository.deleteById(Long.parseLong(id));
    }

    private void applyData(StockRecordEntity entity, Map<String, Object> data) {
        if (data.containsKey("recordType")) entity.setRecordType(str(data.get("recordType")));
        if (data.containsKey("quantity")) entity.setQuantity(toLong(data.get("quantity")));
        if (data.containsKey("recordDate")) entity.setRecordDate(str(data.get("recordDate")));
        if (data.containsKey("operator")) entity.setOperator(str(data.get("operator")));
        if (data.containsKey("remark")) entity.setRemark(str(data.get("remark")));
    }

    private Map<String, Object> toMap(StockRecordEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("stockRecordId", e.getStockRecordId());
        m.put("recordType", e.getRecordType());
        m.put("quantity", e.getQuantity());
        m.put("recordDate", e.getRecordDate());
        m.put("operator", e.getOperator());
        m.put("remark", e.getRemark() != null ? e.getRemark() : "");
        return m;
    }

    private static String str(Object val) {
        return val == null ? null : val.toString();
    }

    private static Long toLong(Object val) {
        if (val == null) return null;
        if (val instanceof Number) return ((Number) val).longValue();
        try { return Long.parseLong(val.toString().trim()); }
        catch (NumberFormatException e) { return null; }
    }
}
