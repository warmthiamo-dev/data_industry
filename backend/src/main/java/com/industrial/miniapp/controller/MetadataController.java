package com.industrial.miniapp.controller;

import com.industrial.miniapp.common.R;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@Slf4j
@RestController
@RequestMapping("/api/metadata")
public class MetadataController {

    @GetMapping
    public R<List<Map<String, Object>>> getMetadata() {
        List<Map<String, Object>> tables = new ArrayList<>();

        // Part
        tables.add(buildTable("part", "零件主数据表", "管理零件核心业务对象的全生命周期信息", Arrays.asList(
                field("id", "Long", "主键ID", true, false),
                field("materialId", "Long", "物料编码（唯一标识）", false, false),
                field("materialName", "String", "物料名称", false, false),
                field("specModel", "String", "规格型号", false, false),
                field("supplier", "String", "供应商", false, false),
                field("stockQuantity", "Long", "库存数量", false, false),
                field("stockQuantityUnit", "String", "库存单位", false, false),
                field("category", "String", "所属分类", false, false),
                field("materialTypeId", "Long", "物料类型ID", false, true),
                field("version", "String", "版本号", false, false)
        )));

        // BOM
        tables.add(buildTable("bom_link", "BOM关系表", "记录父零件与子零件的物料清单关系，体现数据联接", Arrays.asList(
                field("id", "Long", "主键ID", true, false),
                field("parentPartId", "Long", "父零件ID", false, true),
                field("childPartId", "Long", "子零件ID", false, true),
                field("quantity", "Double", "用量", false, false),
                field("version", "Double", "版本号", false, false)
        )));

        // CostItem
        tables.add(buildTable("cost_item", "成本项表", "记录零件的成本构成，支持成本分析与决策", Arrays.asList(
                field("id", "Long", "主键ID", true, false),
                field("partId", "Long", "关联零件ID", false, true),
                field("materialCost", "Double", "材料成本", false, false),
                field("manufacturingCost", "Double", "制造成本", false, false),
                field("overheadCost", "Double", "间接费用", false, false),
                field("totalCost", "Double", "总成本（材料+制造+间接）", false, false),
                field("currencyId", "Long", "关联货币ID", false, true),
                field("remark", "String", "备注说明", false, false)
        )));

        // Currency
        tables.add(buildTable("base_currency", "货币配置表", "基础配置数据：统一管理货币编码，禁止硬编码", Arrays.asList(
                field("id", "Long", "主键ID", true, false),
                field("code", "String(10)", "货币代码（如CNY、USD）", false, false),
                field("name", "String(50)", "货币名称（如人民币、美元）", false, false),
                field("symbol", "String(10)", "货币符号（如¥、$）", false, false)
        )));

        // Unit
        tables.add(buildTable("base_unit", "计量单位配置表", "基础配置数据：统一管理计量单位，禁止硬编码", Arrays.asList(
                field("id", "Long", "主键ID", true, false),
                field("code", "String(20)", "单位代码（如PCS、KG）", false, false),
                field("name", "String(50)", "单位名称（如件、千克）", false, false),
                field("type", "String(50)", "单位类型（如数量、重量、长度）", false, false)
        )));

        // Region
        tables.add(buildTable("base_region", "区域配置表", "基础配置数据：统一管理区域编码", Arrays.asList(
                field("id", "Long", "主键ID", true, false),
                field("code", "String(20)", "区域代码", false, false),
                field("name", "String(100)", "区域名称", false, false),
                field("level", "String(20)", "区域层级（如国家、省份、城市）", false, false)
        )));

        // MaterialType
        tables.add(buildTable("base_material_type", "物料类型配置表", "基础配置数据：统一管理物料类型，通过外键关联到零件", Arrays.asList(
                field("id", "Long", "主键ID", true, false),
                field("code", "String(20)", "类型代码", false, false),
                field("name", "String(100)", "类型名称（如原材料、半成品、成品）", false, false),
                field("description", "String(255)", "类型描述", false, false)
        )));

        // Equipment
        tables.add(buildTable("equipment", "设备台账表", "管理生产设备信息", Arrays.asList(
                field("id", "Long", "主键ID", true, false),
                field("equipmentId", "Long", "设备编号", false, false),
                field("equipmentname", "String", "设备名称", false, false),
                field("manufacturer", "String", "制造商", false, false),
                field("brand", "String", "品牌", false, false),
                field("specModel", "String", "规格型号", false, false),
                field("supplier", "String", "供应商", false, false),
                field("productionDate", "String", "出厂日期", false, false),
                field("serviceLife", "String", "使用年限", false, false),
                field("depreciationMethod", "String", "折旧方式", false, false),
                field("Location", "String", "存放位置", false, false),
                field("techParams", "String", "技术参数", false, false),
                field("spareParts", "String", "备品备件", false, false)
        )));

        // WorkingProcedure
        tables.add(buildTable("working_procedure", "工序表", "管理生产工序信息", Arrays.asList(
                field("id", "Long", "主键ID", true, false),
                field("processId", "Long", "工序编号", false, false),
                field("processName", "String", "工序名称", false, false),
                field("processStep", "String", "工序步骤", false, false),
                field("Operator", "String", "操作人员", false, false),
                field("startTime", "String", "开始时间", false, false),
                field("endTime", "String", "结束时间", false, false),
                field("proTeq", "String", "生产和检测设备", false, false)
        )));

        // QualityInspection
        tables.add(buildTable("quality_inspection", "质量检测表", "记录质量检测结果", Arrays.asList(
                field("id", "Long", "主键ID", true, false),
                field("inspectionId", "Long", "检测编号", false, false),
                field("inspectionName", "String", "检测名称", false, false),
                field("inspector", "String", "检测员", false, false),
                field("inspectionDate", "String", "检测日期", false, false),
                field("result", "String", "检测结果", false, false),
                field("defectType", "String", "缺陷类型", false, false),
                field("remark", "String", "备注", false, false),
                field("partId", "Long", "关联零件ID", false, true),
                field("procedureId", "Long", "关联工序ID", false, true)
        )));

        // ProductionOrder
        tables.add(buildTable("production_order", "生产工单表", "管理生产工单", Arrays.asList(
                field("id", "Long", "主键ID", true, false),
                field("orderId", "Long", "工单编号", false, false),
                field("orderName", "String", "工单名称", false, false),
                field("quantity", "Long", "生产数量", false, false),
                field("status", "String", "状态", false, false),
                field("priority", "String", "优先级", false, false),
                field("startDate", "String", "开始日期", false, false),
                field("endDate", "String", "结束日期", false, false),
                field("actualEndDate", "String", "实际完成日期", false, false),
                field("operator", "String", "操作人", false, false),
                field("planId", "Long", "关联工艺路线ID", false, true)
        )));

        // MaintenanceRecord
        tables.add(buildTable("maintenance_record", "设备维保记录表", "管理设备维保信息", Arrays.asList(
                field("id", "Long", "主键ID", true, false),
                field("maintenanceId", "Long", "维保编号", false, false),
                field("maintenanceType", "String", "维保类型", false, false),
                field("maintenanceDate", "String", "维保日期", false, false),
                field("nextMaintenanceDate", "String", "下次维保日期", false, false),
                field("technician", "String", "维保人员", false, false),
                field("cost", "String", "维保成本", false, false),
                field("costUnit", "String", "成本单位", false, false),
                field("status", "String", "状态", false, false),
                field("equipmentId", "Long", "关联设备ID", false, true)
        )));

        // StockRecord
        tables.add(buildTable("stock_record", "出入库记录表", "管理物料出入库记录", Arrays.asList(
                field("id", "Long", "主键ID", true, false),
                field("stockRecordId", "Long", "记录编号", false, false),
                field("recordType", "String", "记录类型（入库/出库）", false, false),
                field("quantity", "Long", "数量", false, false),
                field("recordDate", "String", "记录日期", false, false),
                field("operator", "String", "操作人", false, false),
                field("remark", "String", "备注", false, false)
        )));

        return R.ok(tables);
    }

    private Map<String, Object> buildTable(String tableName, String tableDesc, String comment, List<Map<String, Object>> fields) {
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("tableName", tableName);
        t.put("tableDesc", tableDesc);
        t.put("comment", comment);
        t.put("fields", fields);
        return t;
    }

    private Map<String, Object> field(String name, String type, String desc, boolean isPK, boolean isFK) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("name", name);
        f.put("type", type);
        f.put("description", desc);
        f.put("isPrimaryKey", isPK);
        f.put("isForeignKey", isFK);
        return f;
    }
}
