# iDME xDM-F API 接口调用清单

> **项目名称**：工业全生命周期管理系统 MiniApp  
> **xDM-F 运行态地址**：`http://127.0.0.1:8003`  
> **应用 ID**：`rdm_eb2541c62be04cc19c29bfefc76c160e_app`  
> **生成日期**：2026-03-02

---

## 一、API 路径规则

系统共使用三种 xDM-F API 路径前缀，所有接口均为 **POST** 方法：

| API 类型 | 完整路径模板 | 适用对象 |
|---------|------------|---------|
| **动态 API** | `{baseUrl}/{appId}/services/dynamic/api/{Entity}/{Operation}` | 用户自定义数据实体、关系实体 |
| **公共服务 API** | `{baseUrl}/{appId}/publicservices/api/{Entity}/{Operation}` | TreeNode 等公共实体（已预留，当前未实际调用） |
| **基础数据 API** | `{baseUrl}/{appId}/services/rdm/basic/api/{Entity}/{Operation}` | 系统内置实体（MeasuringUnit 等） |

### 统一请求体格式

所有 API 请求体均封装为以下 JSON 结构：

```json
{
  "params": { /* 具体业务参数 */ },
  "applicationId": "rdm_eb2541c62be04cc19c29bfefc76c160e_app"
}
```

### 统一请求头

| Header | 值 | 说明 |
|--------|---:|------|
| `Content-Type` | `application/json` | JSON 格式 |
| `X-Auth-Token` | `{IAM Token}` | 华为云 IAM 认证令牌，由 `IamTokenService` 自动获取并缓存 23h |

---

## 二、IAM 认证 API

| # | 端点 | HTTP | 完整路径 | 用途 | 调用位置 |
|---|------|------|---------|------|---------|
| 1 | 获取 IAM Token | POST | `{iam.endpoint}/v3/auth/tokens` | 通过用户名+密码+项目范围申请 X-Auth-Token | `IamTokenService.refreshToken()` |

**请求体格式**：

```json
{
  "auth": {
    "identity": {
      "methods": ["password"],
      "password": {
        "user": {
          "domain": { "name": "{domainName}" },
          "name": "{userName}",
          "password": "{password}"
        }
      }
    },
    "scope": {
      "project": { "name": "{projectName}" }
    }
  }
}
```

**响应**：Token 位于响应头 `X-Subject-Token` 中，缓存 23 小时后自动静默刷新。

---

## 三、数据实体 API 清单

### 3.1 Equipment（设备）

> **实体类型**：普通数据实体（Data Entity）  
> **调用 Service**：`EquipmentService.java`  
> **API 路径前缀**：`/services/dynamic/api/Equipment/`

| # | Operation | 说明 | 调用方法 | 请求 params 示例 |
|---|-----------|------|---------|----------------|
| 1 | `find` | 查询设备列表（支持条件过滤+模糊搜索） | `list()`, `initCounter()` | `{"filter":{"joiner":"and","conditions":[{"conditionName":"equipmentname","conditionValues":["关键字"],"operator":"like"}]},"isNeedTotal":true,"curPage":1,"pageSize":100}` |
| 2 | `create` | 创建设备 | `create()` | `{"item":{"equipmentId":"E-001","equipmentname":"数控铣床","manufacturer":"大连","brand":"VDF","spec_Model":"CK6140",...}}` |
| 3 | `update` | 更新设备属性 | `update()` | `{"item":{"id":"8693...","equipmentname":"新名称",...}}` |
| 4 | `logicalDelete` | 逻辑删除设备 | `delete()` | `{"id":"8693..."}` |

**字段清单**：

| xDM-F 字段名 | 前端字段名 | 类型 | 说明 |
|-------------|----------|------|------|
| `equipmentId` | `equipmentId` | String | 设备编号（自增，格式 E-NNN） |
| `equipmentname` | `equipmentname` | String | 设备名称 |
| `manufacturer` | `manufacturer` | String | 制造商 |
| `brand` | `brand` | String | 品牌 |
| `spec_Model` | `spec_model` | String | 规格型号 |
| `supplier` | `supplier` | String | 供应商 |
| `production_Date` | `production_date` | String | 出厂日期 |
| `servicelife` | `servicelife` | String | 投产年限 |
| `depreciationmethod` | `depreciationmethod` | String | 折旧方式 |
| `location` | `location` | String | 安装位置 |

---

### 3.2 Part（物料）

> **实体类型**：版本化实体（VersionObject）— 含 PartMaster / PartBranch / PartVersion  
> **调用 Service**：`PartService.java`  
> **API 路径前缀**：`/services/dynamic/api/Part/`

| # | Operation | 说明 | 调用方法 | 备注 |
|---|-----------|------|---------|------|
| 1 | `find` | 查询物料列表 | `list()`, `initCounter()`, `update()`, `delete()` | 返回所有版本，需在 Service 层按 masterId 去重 |
| 2 | `create` | 创建物料 | `create()` | 自动创建 PartMaster + PartBranch + PartVersion |
| 3 | `checkout` | 检出物料（加锁） | `update()` | 创建工作副本，准备修改 |
| 4 | `updateAndCheckin` | 更新并检入 | `update()` | 在工作副本上修改后生成新版本 |
| 5 | `undoCheckout` | 撤销检出（释放锁） | `update()` | 更新失败时的安全回滚操作 |
| 6 | `logicalDeleteLatestVersion` | 删除最新版本 | `delete()` | 不可用 logicalDelete，需专用版本化删除 |

**版本化实体更新流程**：

```
Part/find (获取 masterId)
    ↓
Part/checkout (按 masterId 检出)
    ↓
Part/updateAndCheckin (修改并检入生成新版本)
    ↓ 失败？
Part/undoCheckout (回滚，释放锁)
    ↓ 成功？
Part/find (按 masterId 重查最新版本)
```

**字段清单**：

| xDM-F 字段名 | 前端字段名 | 类型 | 说明 |
|-------------|----------|------|------|
| `materialId` | `MaterialId` | String | 物料编号（自增，格式 M-NNN） |
| `materialName` | `MaterialName` | String | 物料名称 |
| `specificationModel` | `SpecificationModel` | String | 规格型号 |
| `upstreamSupplier` | `UpstreamSupplier` | String | 上游供应商 |
| `stockQuantity` | `StockQuantity` | Number | 库存数量 |
| `stockQuantity_Unit` | `StockQuantity_Unit` | Reference | 计量单位（引用 MeasuringUnit 实体） |

**版本化系统字段**：

| 字段名 | 说明 |
|-------|------|
| `id` | 当前版本 ID（每次 checkin 生成新 id） |
| `master.id` / `masterId` | 主对象 ID（所有版本共享） |
| `latestVersion` | 是否为最新版本（Boolean） |
| `iteration` | 版本迭代号 |
| `rdmVersion` | 数据版本号 |

---

### 3.3 WorkingProcedure（工序）

> **实体类型**：普通数据实体（Data Entity）  
> **调用 Service**：`ProcedureService.java`  
> **API 路径前缀**：`/services/dynamic/api/WorkingProcedure/`

| # | Operation | 说明 | 调用方法 | 备注 |
|---|-----------|------|---------|------|
| 1 | `find` | 查询工序列表 | `list()`, `initCounter()`, `update()` | 支持条件过滤 |
| 2 | `create` | 创建工序 | `create()` | 自动生成工序编号 |
| 3 | `batchUpdate` | 批量更新工序 | `update()` | 使用 batchUpdate 避免 modifier 校验问题 |
| 4 | `delete` | 删除工序 | `delete()` | 物理删除 |

**字段清单**：

| xDM-F 字段名 | 前端字段名 | 类型 | 说明 |
|-------------|----------|------|------|
| `processId` | `processId` | String | 工序编号（自增，格式 P-NNN） |
| `processName` | `processName` | String | 工序名称 |
| `processStep` | `processStep` | String | 工序步骤描述 |
| `operator` | `operator` | String | 操作人 |
| `startTime` | `startTime` | String | 计划开始时间 |
| `endTime` | `endTime` | String | 计划结束时间 |
| `pro_Teq` | `pro_Teq` | String | 工艺技术说明 |

---

### 3.4 WorkingPlan（工艺路线）

> **实体类型**：普通数据实体（Data Entity）  
> **调用 Service**：`PlanService.java`  
> **API 路径前缀**：`/services/dynamic/api/WorkingPlan/`

| # | Operation | 说明 | 调用方法 | 备注 |
|---|-----------|------|---------|------|
| 1 | `find` | 查询工艺路线列表 | `list()`, `initCounter()` | |
| 2 | `create` | 创建工艺路线 | `create()` | |
| 3 | `updateByCondition` | 按条件更新路线 | `update()` | 使用条件更新而非直接 update |
| 4 | `logicalDelete` | 逻辑删除路线 | `delete()` | 软删除 |

**字段清单**：

| xDM-F 字段名 | 前端字段名 | 类型 | 说明 |
|-------------|----------|------|------|
| `planId` | `planId` | String | 路线编号（自增，格式 PL-NNN） |
| `planName` | `planName` | String | 路线名称 |
| `description` | `description` | String | 路线描述 |

---

## 四、树形节点实体 API 清单

### 4.1 Classfiy_part_new（物料分类）

> **实体类型**：树形节点实体（TreeNode）  
> **调用 Service**：`ClassifyPartService.java`  
> **API 路径前缀**：`/services/dynamic/api/Classfiy_part_new/`

| # | Operation | 说明 | 调用方法 | 备注 |
|---|-----------|------|---------|------|
| 1 | `list` | 全量查询分类（主策略） | `list()`, `deleteRelationsCascade()` | 返回 ListViewDTO，含 name/parentNode/fullPath |
| 2 | `count` | 查询分类总数 | `list()` | 降级策略第 1 步：先获取总数 |
| 3 | `find` | 条件查询分类 | `list()` | 降级策略第 2 步：获取 ID 列表 |
| 4 | `batchGet` | 按 ID 批量获取分类 | `batchGetByIds()` | 降级策略第 3 步：按 ID 批量查完整数据 |
| 5 | `create` | 创建分类节点 | `create()` | 支持 parentNode 引用建立层级 |
| 6 | `deleteNodeRecursively` | 递归删除节点及后代 | `delete()` | TreeNode 专用级联删除 |
| 7 | `logicalDelete` | 单节点逻辑删除 | `delete()` | 备选方案，当递归删除失败时使用 |

**多策略查询降级机制**：

```
list（返回完整 ListViewDTO）
  ↓ 失败？
count → find → batchGet（三步组合获取完整数据）
  ↓ 仍失败？
find（返回 QueryViewDTO，字段可能不完整）
```

**关键差异**：`list` 返回的 `ListViewDTO` 包含 `name`、`parentNode`、`fullPath` 字段；`find`/`query` 返回的 `QueryViewDTO` 中这些字段为 null。

**TreeNode 系统字段**：

| 字段名 | 说明 |
|-------|------|
| `name` | 节点名称 |
| `parentNode` | 父节点引用（`{clazz, id}`） |
| `fullPath` | 完整路径字符串 |
| `leafFlag` | 是否叶子节点 |

---

## 五、关系实体 API 清单

### 5.1 PartBOMlink（BOM 父子件关系）

> **实体类型**：关系实体（Link Entity）  
> **连接对象**：Part（父件）↔ Part（子件）  
> **调用 Service**：`BomLinkService.java`  
> **API 路径前缀**：`/services/dynamic/api/PartBOMlink/`

| # | Operation | 说明 | 调用方法 | 备注 |
|---|-----------|------|---------|------|
| 1 | `list` | 查询全部 BOM 关系 | `list()` | 分页拉取，默认每页 100 条 |
| 2 | `create` | 创建 BOM 关系 | `create()` | source→父件版本引用，target→子件 Master 引用 |
| 3 | `delete` | 删除单条 BOM 关系 | `delete()` | 按关系 ID 删除 |
| 4 | `batchDelete` | 批量删除 BOM 关系 | `deleteByPartId()` | 删除物料时级联清理所有关联 BOM |

**关系字段**：

| 字段名 | 说明 |
|-------|------|
| `source.id` | 父件 Part 版本 ID |
| `source.clazz` | 固定为 `"Part"` |
| `target.id` | 子件 PartMaster ID |
| `target.clazz` | 固定为 `"PartMaster"` |

---

### 5.2 Classfiy_Part_relation_new（物料-分类关系）

> **实体类型**：关系实体（Link Entity）  
> **连接对象**：Part → Classfiy_part_new  
> **调用 Service**：`ClassifyPartService.java`  
> **API 路径前缀**：`/services/dynamic/api/Classfiy_Part_relation_new/`

| # | Operation | 说明 | 调用方法 | 备注 |
|---|-----------|------|---------|------|
| 1 | `list` | 查询所有物料-分类关系 | `listRelations()`, `listRelationsFull()`, `deleteRelationByPart()`, `deleteRelationsByCategory()` | 支持按 source.id / target.id 条件过滤 |
| 2 | `create` | 创建物料-分类关联 | `createRelation()` | source→Part 引用，target→分类节点引用 |
| 3 | `delete` | 删除物料-分类关系 | `deleteRelationByPart()`, `deleteRelationsByCategory()` | 通过 logicalDelete 方法调用 |

**关系字段**：

| 字段名 | 说明 |
|-------|------|
| `source.id` | 物料 Part ID |
| `source.clazz` | 固定为 `"Part"` |
| `target.id` | 分类节点 ID |
| `target.clazz` | 固定为 `"Classfiy_part_new"` |

---

### 5.3 WorkingProcedure_Equipment（工序-设备关系）

> **实体类型**：关系实体（Link Entity）  
> **连接对象**：WorkingProcedure → Equipment  
> **调用 Service**：`ProcedureService.java`  
> **API 路径前缀**：`/services/dynamic/api/WorkingProcedure_Equipment/`

| # | Operation | 说明 | 调用方法 | 备注 |
|---|-----------|------|---------|------|
| 1 | `list` | 查询所有工序-设备关系 | `queryAllEquipmentRelations()` | 分页拉取，每页 100 条 |
| 2 | `create` | 创建工序-设备关联 | `createEquipmentRelations()` | 一个工序可关联多台设备（逐条创建） |
| 3 | `find` | 查找指定工序的设备关系 | `deleteEquipmentRelations()` | 按 source.id 过滤 |
| 4 | `delete` | 删除工序-设备关系 | `deleteEquipmentRelations()` | 按关系 ID 逐条删除 |

**关系字段**：

| 字段名 | 说明 |
|-------|------|
| `source.id` | 工序 WorkingProcedure ID |
| `source.clazz` | 固定为 `"WorkingProcedure"` |
| `target.id` | 设备 Equipment ID |
| `target.clazz` | 固定为 `"Equipment"` |

---

### 5.4 WorkingPlan_Procedure（工艺路线-工序关系）

> **实体类型**：关系实体（Link Entity）  
> **连接对象**：WorkingPlan → WorkingProcedure  
> **调用 Service**：`PlanService.java`  
> **API 路径前缀**：`/services/dynamic/api/WorkingPlan_Procedure/`

| # | Operation | 说明 | 调用方法 | 备注 |
|---|-----------|------|---------|------|
| 1 | `find` | 查询所有路线-工序关系 | `list()`, `deleteProcedureRelations()` | 按 source.id 条件过滤 |
| 2 | `create` | 创建路线-工序关系 | `createProcedureRelations()` | 逐条创建，含顺序信息 |
| 3 | `delete` | 删除路线-工序关系 | `deleteProcedureRelations()` | 按关系 ID 逐条删除 |

**关系字段（含排序扩展字段）**：

| 字段名 | 说明 |
|-------|------|
| `source.id` | 路线 WorkingPlan ID |
| `source.clazz` | 固定为 `"WorkingPlan"` |
| `target.id` | 工序 WorkingProcedure ID |
| `target.clazz` | 固定为 `"WorkingProcedure"` |
| `plan_Id` | 冗余路线编号 |
| `procedure_Id` | 冗余工序编号 |
| `next_Procedure_Id` | 下一道工序编号（形成有向链表，标识工序执行顺序） |

---

## 六、系统内置实体 API 清单

### 6.1 MeasuringUnit（量纲单位）

> **实体类型**：系统内置实体  
> **调用 Service**：`PartService.java`  
> **API 路径前缀**：`/services/rdm/basic/api/MeasuringUnit/`（主路径）

| # | Operation | API 路径类型 | 说明 | 调用方法 |
|---|-----------|------------|------|---------|
| 1 | `find` | 基础数据 API | 查询可用量纲单位 | `getDefaultUnitId()` |
| 2 | `list` | 基础数据 API | 列表查询量纲单位 | `getDefaultUnitId()` |
| 3 | `query` | 基础数据 API | 条件查询量纲单位 | `getDefaultUnitId()` |
| 4 | `find` | 动态 API | 降级方案：动态路径查询 | `getDefaultUnitId()` |
| 5 | `list` | 动态 API | 降级方案：动态路径查询 | `getDefaultUnitId()` |
| 6 | `query` | 动态 API | 降级方案：动态路径查询 | `getDefaultUnitId()` |

> **说明**：MeasuringUnit 是 xDM-F 系统内置的量纲管理实体，非用户自定义。优先使用 `/services/rdm/basic/api/` 路径查询，若失败则降级到 `/services/dynamic/api/` 路径重试。查询结果用于物料创建时的计量单位引用字段 `stockQuantity_Unit`。

---

## 七、通用调试 API

> **调用位置**：`DebugController.java`

| # | 后端端点 | HTTP | 说明 |
|---|---------|------|------|
| 1 | `/api/debug/query?entity={E}&operation={Op}` | GET | 通用调试接口：向 xDM-F 发送 `{entity}/{operation}` 请求并解析返回 |
| 2 | `/api/debug/raw?entity={E}&operation={Op}` | GET | 原始调试接口：返回 xDM-F 未解析的原始 JSON 响应 |

---

## 八、XdmFClient 通用方法映射

`XdmFClient.java` 封装了以下通用方法，供各 Service 调用：

| 方法签名 | API 路径前缀 | 说明 |
|---------|-------------|------|
| `call(entity, operation, params)` | `dynamic/api` | 通用调用，返回整个响应 Map |
| `callPaged(entity, operation, params, curPage, pageSize)` | `dynamic/api` | 带分页参数的通用调用 |
| `query(entity, operation, conditions)` | `dynamic/api` | 查询并提取 result 数组 |
| `create(entity, operation, dto)` | `dynamic/api` | 创建实体，dto 封装为 item |
| `batchCreate(entity, operation, dtoList)` | `dynamic/api` | 批量创建 |
| `logicalDelete(entity, operation, id, modifier)` | `dynamic/api` | 逻辑删除 |
| `callPublic(entity, operation, params)` | `publicservices/api` | 公共服务 API 调用 |
| `callPublicPaged(entity, operation, params, curPage, pageSize)` | `publicservices/api` | 公共服务分页调用 |
| `queryPublic(entity, operation, conditions)` | `publicservices/api` | 公共服务查询 |
| `createPublic(entity, operation, dto)` | `publicservices/api` | 公共服务创建 |
| `queryBasic(entity, operation)` | `rdm/basic/api` | 基础数据查询 |
| `doPost(url, params)` | *(底层)* | 底层 HTTP POST，注入 IAM Token + applicationId |

### 条件构建器

```java
// 等值条件
XdmFClient.eq("fieldName", "value")
// → {"conditionName":"fieldName","conditionValues":["value"],"operator":"="}

// 模糊条件
XdmFClient.like("fieldName", "keyword")
// → {"conditionName":"fieldName","conditionValues":["keyword"],"operator":"like"}
```

---

## 九、API 调用统计汇总

### 按实体分类

| 实体名称 | 实体类型 | 唯一 Operation 数 | Operations |
|---------|---------|-------------------|------------|
| Equipment | Data Entity | 4 | find, create, update, logicalDelete |
| Part | VersionObject | 6 | find, create, checkout, updateAndCheckin, undoCheckout, logicalDeleteLatestVersion |
| WorkingProcedure | Data Entity | 4 | find, create, batchUpdate, delete |
| WorkingPlan | Data Entity | 4 | find, create, updateByCondition, logicalDelete |
| Classfiy_part_new | TreeNode | 7 | list, count, find, batchGet, create, deleteNodeRecursively, logicalDelete |
| Classfiy_Part_relation_new | Link Entity | 3 | list, create, delete |
| PartBOMlink | Link Entity | 4 | list, create, delete, batchDelete |
| WorkingProcedure_Equipment | Link Entity | 4 | list, create, find, delete |
| WorkingPlan_Procedure | Link Entity | 3 | find, create, delete |
| MeasuringUnit | System Entity | 3 | find, list, query |

### 总览

| 维度 | 数量 |
|------|------|
| **xDM-F 实体总数** | 10 个 |
| **数据实体** | 3 个（Equipment, WorkingProcedure, WorkingPlan） |
| **版本化实体** | 1 个（Part） |
| **树形节点实体** | 1 个（Classfiy_part_new） |
| **关系实体** | 4 个（PartBOMlink, Classfiy_Part_relation_new, WorkingProcedure_Equipment, WorkingPlan_Procedure） |
| **系统内置实体** | 1 个（MeasuringUnit） |
| **唯一 Operation 类型** | 42 个 Entity+Operation 组合 |
| **API 路径类型** | 3 种（dynamic / publicservices / rdm/basic） |
| **认证相关 API** | 1 个（IAM v3/auth/tokens） |
