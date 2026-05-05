package com.industrial.miniapp.service;

import com.industrial.miniapp.entity.ProductionOrderEntity;
import com.industrial.miniapp.repository.ProductionOrderRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Slf4j
@Service
public class ProductionOrderService {

    private final ProductionOrderRepository orderRepository;

    private static final AtomicLong idCounter = new AtomicLong(1);

    public ProductionOrderService(ProductionOrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @jakarta.annotation.PostConstruct
    public void initCounter() {
        Long maxId = orderRepository.findMaxOrderId();
        if (maxId != null && maxId > 0) {
            idCounter.set(maxId + 1);
            log.info("工单编号计数器初始化: 下一个编号={}", maxId + 1);
        }
    }

    public List<Map<String, Object>> list(String keyword) {
        List<ProductionOrderEntity> entities;
        if (keyword != null && !keyword.isBlank()) {
            entities = orderRepository.findByOrderNameContainingIgnoreCase(keyword);
        } else {
            entities = orderRepository.findAll();
        }
        return entities.stream().map(this::toMap).collect(Collectors.toList());
    }

    public Map<String, Object> create(Map<String, Object> data) {
        ProductionOrderEntity entity = new ProductionOrderEntity();
        Object idVal = data.get("orderId");
        if (idVal == null || String.valueOf(idVal).isBlank() || "null".equals(String.valueOf(idVal))) {
            entity.setOrderId(idCounter.getAndIncrement());
        } else {
            entity.setOrderId(toLong(idVal));
        }
        applyData(entity, data);
        entity = orderRepository.save(entity);
        return toMap(entity);
    }

    public Map<String, Object> update(String id, Map<String, Object> data) {
        ProductionOrderEntity entity = orderRepository.findById(Long.parseLong(id))
                .orElseThrow(() -> new RuntimeException("工单不存在: id=" + id));
        applyData(entity, data);
        entity = orderRepository.save(entity);
        return toMap(entity);
    }

    public void delete(String id) {
        orderRepository.deleteById(Long.parseLong(id));
    }

    private void applyData(ProductionOrderEntity entity, Map<String, Object> data) {
        if (data.containsKey("orderName")) entity.setOrderName(str(data.get("orderName")));
        if (data.containsKey("quantity")) entity.setQuantity(toLong(data.get("quantity")));
        if (data.containsKey("status")) entity.setStatus(str(data.get("status")));
        if (data.containsKey("priority")) entity.setPriority(str(data.get("priority")));
        if (data.containsKey("startDate")) entity.setStartDate(str(data.get("startDate")));
        if (data.containsKey("endDate")) entity.setEndDate(str(data.get("endDate")));
        if (data.containsKey("actualEndDate")) entity.setActualEndDate(str(data.get("actualEndDate")));
        if (data.containsKey("operator")) entity.setOperator(str(data.get("operator")));
        if (data.containsKey("planId")) entity.setPlanId(toLong(data.get("planId")));
    }

    private Map<String, Object> toMap(ProductionOrderEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("orderId", e.getOrderId());
        m.put("orderName", e.getOrderName());
        m.put("quantity", e.getQuantity());
        m.put("status", e.getStatus());
        m.put("priority", e.getPriority());
        m.put("startDate", e.getStartDate());
        m.put("endDate", e.getEndDate());
        m.put("actualEndDate", e.getActualEndDate());
        m.put("operator", e.getOperator());
        m.put("planId", e.getPlanId() != null ? e.getPlanId() : "");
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
