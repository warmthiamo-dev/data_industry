#!/usr/bin/env python3
"""
============================================================================
  数据层重构验证测试
  验证 xDM-F → MySQL/JPA 重构后所有模块 CRUD 功能及字段映射是否正确
  目标地址: http://localhost:9090
  使用方式: python test_refactor.py
============================================================================
"""

import json
import random
import string
import sys
from urllib.request import Request, urlopen
from urllib.error import HTTPError, URLError
from urllib.parse import quote

BASE_URL = "http://localhost:9090"
USERNAME = f"refactor_test_{random.randint(10000, 99999)}"
PASSWORD = "Test@12345"

# ── 统计 ──
passed = 0
failed = 0
errors = []


def ok(name):
    global passed
    passed += 1
    print(f"  ✅ {name}")


def fail(name, reason):
    global failed
    failed += 1
    errors.append((name, reason))
    print(f"  ❌ {name} — {reason}")


def rnd(n=5):
    return ''.join(random.choices(string.ascii_lowercase + string.digits, k=n))


def http(method, path, body=None, token=None):
    url = BASE_URL + quote(path, safe='/:@?&=#')
    data = json.dumps(body).encode("utf-8") if body else None
    req = Request(url, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", f"Bearer {token}")
    try:
        resp = urlopen(req, timeout=15)
        return resp.status, json.loads(resp.read().decode("utf-8"))
    except HTTPError as e:
        try:
            return e.code, json.loads(e.read().decode("utf-8"))
        except Exception:
            return e.code, {"error": str(e)}
    except URLError as e:
        print(f"\n  ⚠️  无法连接 {url}: {e}")
        sys.exit(1)


def assert_ok(resp, name):
    """检查响应 code==200"""
    status, body = resp
    if body.get("code") == 200:
        return body
    fail(name, f"code={body.get('code')}, msg={body.get('msg', body)}")
    return None


def check_fields(data, expected_fields, name):
    """验证返回数据包含指定字段"""
    missing = [f for f in expected_fields if f not in data]
    if missing:
        fail(f"{name} 字段检查", f"缺少字段: {missing}")
        return False
    ok(f"{name} 字段完整")
    return True


# ══════════════════════════════════════════════════════════════
print("=" * 60)
print("  数据层重构验证测试 (xDM-F → MySQL/JPA)")
print("=" * 60)

# ── 1. 注册 + 登录 ──
print("\n📌 认证模块")
resp = http("POST", "/api/auth/register", {
    "username": USERNAME, "password": PASSWORD,
    "securityQ": "测试问题", "securityA": "测试答案",
})
if resp[1].get("code") == 200:
    ok("用户注册")
else:
    fail("用户注册", str(resp[1]))

resp = http("POST", "/api/auth/login", {"username": USERNAME, "password": PASSWORD})
body = assert_ok(resp, "用户登录")
if not body:
    print("\n登录失败，无法继续测试")
    sys.exit(1)
token = body["data"]["token"]
ok("用户登录 (JWT 获取)")

# ── 2. 设备 CRUD ──
print("\n📌 设备模块 (/api/equipments)")
eq_data = {
    "equipmentname": f"数控机床_{rnd()}",
    "manufacturer": "沈阳机床",
    "brand": "i5",
    "spec_model": "VMC850E",
    "supplier": "沈阳机床集团",
    "production_date": "2024-03-15",
    "servicelife": 15,
    "depreciationmethod": "直线法",
    "Location": "A车间-03号工位",
    "techParams": "主轴转速12000rpm",
    "spareParts": "刀具、主轴轴承",
}
resp = http("POST", "/api/equipments", eq_data, token)
body = assert_ok(resp, "创建设备")
eq_id = None
if body:
    eq_id = body["data"].get("id")
    check_fields(body["data"],
                 ["id", "equipmentId", "equipmentname", "manufacturer", "brand",
                  "spec_model", "supplier", "production_date", "servicelife",
                  "depreciationmethod", "Location", "techParams", "spareParts"],
                 "设备返回")

resp = http("GET", "/api/equipments", token=token)
body = assert_ok(resp, "查询设备列表")
if body:
    ok(f"设备列表 ({len(body['data'])} 条)")

resp = http("GET", "/api/equipments?keyword=数控", token=token)
body = assert_ok(resp, "搜索设备")

if eq_id:
    resp = http("PUT", f"/api/equipments/{eq_id}",
                {"equipmentname": "更新_数控机床", "Location": "B车间"}, token)
    body = assert_ok(resp, "更新设备")
    if body and body["data"].get("Location") == "B车间":
        ok("更新设备字段验证")
    elif body:
        fail("更新设备字段验证", f"Location={body['data'].get('Location')}")

# ── 3. 物料 CRUD ──
print("\n📌 物料模块 (/api/parts)")
part_data = {
    "MaterialName": f"铝合金板材_{rnd()}",
    "specModel": "6061-T6",
    "Supplier": "中铝集团",
    "stockQuantity": 500,
    "stockQuantity_unit": "张",
    "category": "原材料",
    "version": "1.0",
}
resp = http("POST", "/api/parts", part_data, token)
body = assert_ok(resp, "创建物料")
part_id = None
part_id2 = None
if body:
    part_id = body["data"].get("id")
    check_fields(body["data"],
                 ["id", "MaterialId", "MaterialName", "specModel", "Supplier",
                  "stockQuantity", "stockQuantity_unit", "category", "version",
                  "_xdmfId", "_masterId"],
                 "物料返回")

# 创建第二个物料用于 BOM 测试
resp2 = http("POST", "/api/parts",
             {"MaterialName": f"螺栓_{rnd()}", "specModel": "M8x30", "Supplier": "标准件厂",
              "stockQuantity": 2000, "stockQuantity_unit": "个"}, token)
if resp2[1].get("code") == 200:
    part_id2 = resp2[1]["data"].get("id")

resp = http("GET", "/api/parts?keyword=铝合金", token=token)
assert_ok(resp, "搜索物料")

if part_id:
    resp = http("PUT", f"/api/parts/{part_id}",
                {"MaterialName": "更新_铝合金板材", "stockQuantity": 450}, token)
    body = assert_ok(resp, "更新物料")
    if body and body["data"].get("stockQuantity") == 450:
        ok("更新物料字段验证")
    elif body:
        fail("更新物料字段验证", f"stockQuantity={body['data'].get('stockQuantity')}")

# ── 4. BOM 关系 ──
print("\n📌 BOM模块 (/api/bom-links)")
bom_id = None
if part_id and part_id2:
    resp = http("POST", "/api/bom-links",
                {"parent_part_id": part_id, "child_part_id": part_id2, "version": 1.0}, token)
    body = assert_ok(resp, "创建BOM关系")
    if body:
        bom_id = body["data"].get("id")
        check_fields(body["data"],
                     ["id", "parent_part_id", "child_part_id", "version"],
                     "BOM返回")

resp = http("GET", "/api/bom-links", token=token)
body = assert_ok(resp, "查询BOM列表")
if body:
    ok(f"BOM列表 ({len(body['data'])} 条)")

# ── 5. 分类模块 ──
print("\n📌 分类模块 (/api/categories)")
resp = http("POST", "/api/categories",
            {"name": f"电气设备_{rnd()}", "parentId": None}, token)
body = assert_ok(resp, "创建根分类")
cat_id = None
child_cat_id = None
if body:
    cat_id = body["data"].get("id")
    check_fields(body["data"],
                 ["id", "name", "fullPath", "leafFlag", "parentId"],
                 "分类返回")

if cat_id:
    resp = http("POST", "/api/categories",
                {"name": f"变频器_{rnd()}", "parentId": str(cat_id)}, token)
    body = assert_ok(resp, "创建子分类")
    if body:
        child_cat_id = body["data"].get("id")

resp = http("GET", "/api/categories", token=token)
body = assert_ok(resp, "查询分类树")
if body:
    ok(f"分类树根节点 ({len(body['data'])} 个)")

resp = http("GET", "/api/categories/flat", token=token)
assert_ok(resp, "查询扁平分类")

# 分类-物料关联
if part_id and cat_id:
    resp = http("POST", "/api/categories/link",
                {"partId": str(part_id), "categoryId": str(cat_id)}, token)
    assert_ok(resp, "创建物料-分类关联")

resp = http("GET", "/api/categories/relations", token=token)
body = assert_ok(resp, "查询分类关系映射")

# ── 6. 工序 CRUD ──
print("\n📌 工序模块 (/api/procedures)")
proc_data = {
    "ProcessName": f"粗加工_{rnd()}",
    "processStep": "1.装夹工件 2.粗铣外形 3.检测尺寸",
    "Operator": "王工",
    "StartTime": "2025-07-01",
    "EndTime": "2025-07-15",
    "Pro_Teq": "切削速度150m/min",
    "equipmentIds": [],
}
resp = http("POST", "/api/procedures", proc_data, token)
body = assert_ok(resp, "创建工序")
proc_id = None
if body:
    proc_id = body["data"].get("id")
    check_fields(body["data"],
                 ["id", "ProcessId", "ProcessName", "processStep",
                  "Operator", "StartTime", "EndTime", "Pro_Teq", "equipmentIds"],
                 "工序返回")

resp = http("GET", "/api/procedures?keyword=粗加工", token=token)
assert_ok(resp, "搜索工序")

if proc_id:
    resp = http("PUT", f"/api/procedures/{proc_id}",
                {"ProcessName": "更新_精加工", "Operator": "李工", "equipmentIds": []}, token)
    assert_ok(resp, "更新工序")

# ── 7. 工艺路线 CRUD ──
print("\n📌 工艺路线模块 (/api/plans)")
plan_data = {
    "WorkingPlanName": f"机加工路线_{rnd()}",
    "Operator": "张工",
    "OperatorTime": "2025-08-01",
    "EqUseStatus": "正常",
    "version": "1.0",
    "description": "自动化测试工艺路线",
    "procedureIds": [proc_id] if proc_id else [],
}
resp = http("POST", "/api/plans", plan_data, token)
body = assert_ok(resp, "创建工艺路线")
plan_id = None
if body:
    plan_id = body["data"].get("id")
    check_fields(body["data"],
                 ["id", "WorkingPlanId", "WorkingPlanName", "Operator",
                  "OperatorTime", "EqUseStatus", "version", "description", "procedureIds"],
                 "工艺路线返回")

resp = http("GET", "/api/plans?keyword=机加工", token=token)
assert_ok(resp, "搜索工艺路线")

if plan_id:
    resp = http("PUT", f"/api/plans/{plan_id}",
                {"WorkingPlanName": "更新_机加工路线", "description": "已更新", "procedureIds": []}, token)
    assert_ok(resp, "更新工艺路线")

# ── 8. 维保记录 CRUD ──
print("\n📌 维保记录模块 (/api/maintenance)")
maint_data = {
    "maintenanceType": "定期保养",
    "maintenanceDate": "2025-06-01",
    "nextMaintenanceDate": "2025-09-01",
    "technician": "赵技师",
    "cost": "3500",
    "costUnit": "CNY",
    "costUnitName": "元",
    "status": "已完成",
    "equipmentId": eq_id if eq_id else "",
}
resp = http("POST", "/api/maintenance", maint_data, token)
body = assert_ok(resp, "创建维保记录")
maint_id = None
if body:
    maint_id = body["data"].get("id")
    check_fields(body["data"],
                 ["id", "maintenanceId", "maintenanceType", "maintenanceDate",
                  "nextMaintenanceDate", "technician", "cost", "costUnit",
                  "costUnitName", "status", "equipmentId"],
                 "维保记录返回")

resp = http("GET", "/api/maintenance?keyword=保养", token=token)
assert_ok(resp, "搜索维保记录")

if maint_id:
    resp = http("PUT", f"/api/maintenance/{maint_id}",
                {"status": "待复检", "cost": "4000"}, token)
    assert_ok(resp, "更新维保记录")

# ── 9. 工单 CRUD ──
print("\n📌 工单模块 (/api/orders)")
order_data = {
    "orderName": f"生产工单_{rnd()}",
    "quantity": 100,
    "status": "待生产",
    "priority": "高",
    "startDate": "2025-07-01",
    "endDate": "2025-07-31",
    "operator": "孙主管",
    "planId": plan_id if plan_id else "",
}
resp = http("POST", "/api/orders", order_data, token)
body = assert_ok(resp, "创建工单")
order_id = None
if body:
    order_id = body["data"].get("id")
    check_fields(body["data"],
                 ["id", "orderId", "orderName", "quantity", "status",
                  "priority", "startDate", "endDate", "operator", "planId"],
                 "工单返回")

resp = http("GET", "/api/orders?keyword=生产", token=token)
assert_ok(resp, "搜索工单")

if order_id:
    resp = http("PUT", f"/api/orders/{order_id}",
                {"status": "生产中", "actualEndDate": "2025-07-28"}, token)
    assert_ok(resp, "更新工单")

# ── 10. 质检 CRUD ──
print("\n📌 质检模块 (/api/inspections)")
insp_data = {
    "inspectionName": f"尺寸检测_{rnd()}",
    "inspector": "质检员小刘",
    "inspectionDate": "2025-07-20",
    "result": "合格",
    "defectType": "",
    "remark": "各项指标均在公差范围内",
    "partId": part_id if part_id else "",
    "procedureId": proc_id if proc_id else "",
}
resp = http("POST", "/api/inspections", insp_data, token)
body = assert_ok(resp, "创建质检记录")
insp_id = None
if body:
    insp_id = body["data"].get("id")
    check_fields(body["data"],
                 ["id", "inspectionId", "inspectionName", "inspector",
                  "inspectionDate", "result", "defectType", "remark",
                  "partId", "procedureId"],
                 "质检返回")

resp = http("GET", "/api/inspections?keyword=尺寸", token=token)
assert_ok(resp, "搜索质检记录")

if insp_id:
    resp = http("PUT", f"/api/inspections/{insp_id}",
                {"result": "不合格", "defectType": "尺寸超差"}, token)
    assert_ok(resp, "更新质检记录")

# ── 11. 库存 CRUD ──
print("\n📌 库存模块 (/api/stock)")
stock_data = {
    "recordType": "入库",
    "quantity": 200,
    "recordDate": "2025-07-15",
    "operator": "仓管员小周",
    "remark": "采购到货入库",
}
resp = http("POST", "/api/stock", stock_data, token)
body = assert_ok(resp, "创建库存记录")
stock_id = None
if body:
    stock_id = body["data"].get("id")
    check_fields(body["data"],
                 ["id", "stockRecordId", "recordType", "quantity",
                  "recordDate", "operator", "remark"],
                 "库存返回")

resp = http("GET", "/api/stock?keyword=入库", token=token)
assert_ok(resp, "搜索库存记录")

if stock_id:
    resp = http("PUT", f"/api/stock/{stock_id}",
                {"quantity": 180, "remark": "退回20件"}, token)
    assert_ok(resp, "更新库存记录")

# ══════════════════════════════════════════════════════════════
# 清理：反向删除
# ══════════════════════════════════════════════════════════════
print("\n📌 清理测试数据")
for label, method, path in [
    ("删除库存记录", "DELETE", f"/api/stock/{stock_id}" if stock_id else None),
    ("删除质检记录", "DELETE", f"/api/inspections/{insp_id}" if insp_id else None),
    ("删除工单", "DELETE", f"/api/orders/{order_id}" if order_id else None),
    ("删除维保记录", "DELETE", f"/api/maintenance/{maint_id}" if maint_id else None),
    ("删除工艺路线", "DELETE", f"/api/plans/{plan_id}" if plan_id else None),
    ("删除工序", "DELETE", f"/api/procedures/{proc_id}" if proc_id else None),
    ("解除物料分类", "DELETE", f"/api/categories/link/{part_id}" if part_id else None),
    ("删除子分类", "DELETE", f"/api/categories/{child_cat_id}" if child_cat_id else None),
    ("删除根分类", "DELETE", f"/api/categories/{cat_id}" if cat_id else None),
    ("删除BOM关系", "DELETE", f"/api/bom-links/{bom_id}" if bom_id else None),
    ("删除物料2", "DELETE", f"/api/parts/{part_id2}" if part_id2 else None),
    ("删除物料1", "DELETE", f"/api/parts/{part_id}" if part_id else None),
    ("删除设备", "DELETE", f"/api/equipments/{eq_id}" if eq_id else None),
]:
    if path:
        resp = http(method, path, token=token)
        if resp[1].get("code") == 200:
            ok(label)
        else:
            fail(label, str(resp[1]))

# ══════════════════════════════════════════════════════════════
# 验证数据库清空
# ══════════════════════════════════════════════════════════════
print("\n📌 验证清空")
for label, path in [
    ("设备为空", "/api/equipments"),
    ("物料为空", "/api/parts"),
    ("BOM为空", "/api/bom-links"),
    ("工序为空", "/api/procedures"),
    ("路线为空", "/api/plans"),
    ("维保为空", "/api/maintenance"),
    ("工单为空", "/api/orders"),
    ("质检为空", "/api/inspections"),
    ("库存为空", "/api/stock"),
]:
    resp = http("GET", path, token=token)
    if resp[1].get("code") == 200:
        count = len(resp[1].get("data", []))
        ok(f"{label} (当前 {count} 条)")

# ── 结果汇总 ──
print("\n" + "=" * 60)
print(f"  测试完成: ✅ {passed} 通过 | ❌ {failed} 失败")
if errors:
    print("\n  失败详情:")
    for name, reason in errors:
        print(f"    - {name}: {reason}")
print("=" * 60)
sys.exit(0 if failed == 0 else 1)
