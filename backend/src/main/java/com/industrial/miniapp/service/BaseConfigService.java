package com.industrial.miniapp.service;

import com.industrial.miniapp.entity.*;
import com.industrial.miniapp.repository.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class BaseConfigService {

    private final CurrencyRepository currencyRepository;
    private final UnitRepository unitRepository;
    private final RegionRepository regionRepository;
    private final MaterialTypeRepository materialTypeRepository;

    public BaseConfigService(CurrencyRepository currencyRepository,
                             UnitRepository unitRepository,
                             RegionRepository regionRepository,
                             MaterialTypeRepository materialTypeRepository) {
        this.currencyRepository = currencyRepository;
        this.unitRepository = unitRepository;
        this.regionRepository = regionRepository;
        this.materialTypeRepository = materialTypeRepository;
    }

    // ==================== Currency ====================

    public List<Map<String, Object>> listCurrencies(String keyword) {
        List<CurrencyEntity> list;
        if (keyword != null && !keyword.isBlank()) {
            list = currencyRepository.findByNameContainingIgnoreCaseOrCodeContainingIgnoreCase(keyword, keyword);
        } else {
            list = currencyRepository.findAll();
        }
        return list.stream().map(this::currencyToMap).collect(Collectors.toList());
    }

    public Map<String, Object> createCurrency(Map<String, Object> data) {
        CurrencyEntity entity = new CurrencyEntity();
        entity.setCode(str(data.get("code")));
        entity.setName(str(data.get("name")));
        entity.setSymbol(str(data.get("symbol")));
        entity = currencyRepository.save(entity);
        return currencyToMap(entity);
    }

    public Map<String, Object> updateCurrency(Long id, Map<String, Object> data) {
        CurrencyEntity entity = currencyRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("货币不存在: id=" + id));
        if (data.containsKey("code")) entity.setCode(str(data.get("code")));
        if (data.containsKey("name")) entity.setName(str(data.get("name")));
        if (data.containsKey("symbol")) entity.setSymbol(str(data.get("symbol")));
        entity = currencyRepository.save(entity);
        return currencyToMap(entity);
    }

    public void deleteCurrency(Long id) {
        currencyRepository.deleteById(id);
    }

    private Map<String, Object> currencyToMap(CurrencyEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("code", e.getCode());
        m.put("name", e.getName());
        m.put("symbol", e.getSymbol());
        return m;
    }

    // ==================== Unit ====================

    public List<Map<String, Object>> listUnits(String keyword) {
        List<UnitEntity> list;
        if (keyword != null && !keyword.isBlank()) {
            list = unitRepository.findByNameContainingIgnoreCaseOrCodeContainingIgnoreCase(keyword, keyword);
        } else {
            list = unitRepository.findAll();
        }
        return list.stream().map(this::unitToMap).collect(Collectors.toList());
    }

    public Map<String, Object> createUnit(Map<String, Object> data) {
        UnitEntity entity = new UnitEntity();
        entity.setCode(str(data.get("code")));
        entity.setName(str(data.get("name")));
        entity.setType(str(data.get("type")));
        entity = unitRepository.save(entity);
        return unitToMap(entity);
    }

    public Map<String, Object> updateUnit(Long id, Map<String, Object> data) {
        UnitEntity entity = unitRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("单位不存在: id=" + id));
        if (data.containsKey("code")) entity.setCode(str(data.get("code")));
        if (data.containsKey("name")) entity.setName(str(data.get("name")));
        if (data.containsKey("type")) entity.setType(str(data.get("type")));
        entity = unitRepository.save(entity);
        return unitToMap(entity);
    }

    public void deleteUnit(Long id) {
        unitRepository.deleteById(id);
    }

    private Map<String, Object> unitToMap(UnitEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("code", e.getCode());
        m.put("name", e.getName());
        m.put("type", e.getType());
        return m;
    }

    // ==================== Region ====================

    public List<Map<String, Object>> listRegions(String keyword) {
        List<RegionEntity> list;
        if (keyword != null && !keyword.isBlank()) {
            list = regionRepository.findByNameContainingIgnoreCaseOrCodeContainingIgnoreCase(keyword, keyword);
        } else {
            list = regionRepository.findAll();
        }
        return list.stream().map(this::regionToMap).collect(Collectors.toList());
    }

    public Map<String, Object> createRegion(Map<String, Object> data) {
        RegionEntity entity = new RegionEntity();
        entity.setCode(str(data.get("code")));
        entity.setName(str(data.get("name")));
        entity.setLevel(str(data.get("level")));
        entity = regionRepository.save(entity);
        return regionToMap(entity);
    }

    public Map<String, Object> updateRegion(Long id, Map<String, Object> data) {
        RegionEntity entity = regionRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("区域不存在: id=" + id));
        if (data.containsKey("code")) entity.setCode(str(data.get("code")));
        if (data.containsKey("name")) entity.setName(str(data.get("name")));
        if (data.containsKey("level")) entity.setLevel(str(data.get("level")));
        entity = regionRepository.save(entity);
        return regionToMap(entity);
    }

    public void deleteRegion(Long id) {
        regionRepository.deleteById(id);
    }

    private Map<String, Object> regionToMap(RegionEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("code", e.getCode());
        m.put("name", e.getName());
        m.put("level", e.getLevel());
        return m;
    }

    // ==================== MaterialType ====================

    public List<Map<String, Object>> listMaterialTypes(String keyword) {
        List<MaterialTypeEntity> list;
        if (keyword != null && !keyword.isBlank()) {
            list = materialTypeRepository.findByNameContainingIgnoreCaseOrCodeContainingIgnoreCase(keyword, keyword);
        } else {
            list = materialTypeRepository.findAll();
        }
        return list.stream().map(this::materialTypeToMap).collect(Collectors.toList());
    }

    public Map<String, Object> createMaterialType(Map<String, Object> data) {
        MaterialTypeEntity entity = new MaterialTypeEntity();
        entity.setCode(str(data.get("code")));
        entity.setName(str(data.get("name")));
        entity.setDescription(str(data.get("description")));
        entity = materialTypeRepository.save(entity);
        return materialTypeToMap(entity);
    }

    public Map<String, Object> updateMaterialType(Long id, Map<String, Object> data) {
        MaterialTypeEntity entity = materialTypeRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("物料类型不存在: id=" + id));
        if (data.containsKey("code")) entity.setCode(str(data.get("code")));
        if (data.containsKey("name")) entity.setName(str(data.get("name")));
        if (data.containsKey("description")) entity.setDescription(str(data.get("description")));
        entity = materialTypeRepository.save(entity);
        return materialTypeToMap(entity);
    }

    public void deleteMaterialType(Long id) {
        materialTypeRepository.deleteById(id);
    }

    private Map<String, Object> materialTypeToMap(MaterialTypeEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("code", e.getCode());
        m.put("name", e.getName());
        m.put("description", e.getDescription());
        return m;
    }

    private static String str(Object val) {
        return val == null ? null : val.toString();
    }
}
