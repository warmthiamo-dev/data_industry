package com.industrial.miniapp.service;

import com.industrial.miniapp.entity.BomLinkEntity;
import com.industrial.miniapp.repository.BomLinkRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class BomLinkService {

    private final BomLinkRepository bomLinkRepository;

    public BomLinkService(BomLinkRepository bomLinkRepository) {
        this.bomLinkRepository = bomLinkRepository;
    }

    public List<Map<String, Object>> list() {
        return bomLinkRepository.findAll().stream()
                .map(this::toMap)
                .collect(Collectors.toList());
    }

    public Map<String, Object> create(Map<String, Object> data) {
        BomLinkEntity entity = new BomLinkEntity();
        entity.setParentPartId(toLong(data.get("parent_part_id")));
        entity.setChildPartId(toLong(data.get("child_part_id")));
        if (data.containsKey("quantity")) {
            Object qty = data.get("quantity");
            if (qty instanceof Number) {
                entity.setQuantity(((Number) qty).doubleValue());
            } else if (qty != null) {
                try { entity.setQuantity(Double.parseDouble(qty.toString())); }
                catch (NumberFormatException ignored) { entity.setQuantity(1.0); }
            }
        } else {
            entity.setQuantity(1.0);
        }
        if (data.containsKey("version")) {
            Object ver = data.get("version");
            if (ver instanceof Number) {
                entity.setVersion(((Number) ver).doubleValue());
            } else if (ver != null) {
                try { entity.setVersion(Double.parseDouble(ver.toString())); }
                catch (NumberFormatException ignored) { entity.setVersion(1.0); }
            }
        } else {
            entity.setVersion(1.0);
        }
        entity = bomLinkRepository.save(entity);
        log.info("BOM关系创建成功: id={}, parent={}, child={}", entity.getId(), entity.getParentPartId(), entity.getChildPartId());
        return toMap(entity);
    }

    public void delete(String id) {
        bomLinkRepository.deleteById(Long.parseLong(id));
    }

    @Transactional
    public void deleteByPartId(String partId) {
        Long pid = Long.parseLong(partId);
        List<BomLinkEntity> links = bomLinkRepository.findByParentPartIdOrChildPartId(pid, pid);
        if (!links.isEmpty()) {
            bomLinkRepository.deleteAll(links);
            log.info("级联删除 BOM 关系 {} 条", links.size());
        }
    }

    private Map<String, Object> toMap(BomLinkEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("parent_part_id", e.getParentPartId());
        m.put("child_part_id", e.getChildPartId());
        m.put("quantity", e.getQuantity() != null ? e.getQuantity() : 1.0);
        m.put("version", e.getVersion());
        m.put("_xdmfId", e.getId());
        return m;
    }

    private static Long toLong(Object val) {
        if (val == null) return null;
        if (val instanceof Number) return ((Number) val).longValue();
        try { return Long.parseLong(val.toString().trim()); }
        catch (NumberFormatException e) { return null; }
    }
}
