#!/usr/bin/env python3
"""
工业设备管理系统 — 批量测试数据生成脚本
=============================================
使用账户 "默默1" / "123456" 登录，通过后端 REST API 批量创建测试数据。
所有输出日志保存在 test-data/ 文件夹，不污染 app 发布目录。

运行方式:
    cd C:/Users/15223/Desktop/App/test-data
    python3 generate_test_data.py

可选参数 (环境变量):
    BASE_URL=http://localhost:9090/api   后端地址
    EQ_COUNT=30       设备数量
    PART_COUNT=40     物料数量
    BOM_COUNT=20      BOM关系数量
    PROC_COUNT=25     工序数量
    PLAN_COUNT=15     工艺路线数量
"""

import json
import os
import random
import sys
import time
import urllib.request
import urllib.error
from datetime import datetime, timedelta

# ==================== 配置 ====================
BASE_URL = os.environ.get("BASE_URL", "http://localhost:9090/api")
USERNAME = "默默1"
PASSWORD = "123456"

EQ_COUNT   = int(os.environ.get("EQ_COUNT",   "30"))
PART_COUNT = int(os.environ.get("PART_COUNT", "40"))
BOM_COUNT  = int(os.environ.get("BOM_COUNT",  "20"))
PROC_COUNT = int(os.environ.get("PROC_COUNT", "25"))
PLAN_COUNT = int(os.environ.get("PLAN_COUNT", "15"))

LOG_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "test_run.log")

# ==================== 测试数据模板 ====================
MANUFACTURERS = ["西门子", "三菱电机", "发那科", "ABB", "博世", "基恩士", "海德汉", "华中数控", "广数", "大森"]
BRANDS = ["SIEMENS", "MITSUBISHI", "FANUC", "ABB", "BOSCH", "KEYENCE", "HEIDENHAIN", "HNC", "GSK", "DASEN"]
EQ_TYPES = [
    ("数控车床", "CK"), ("数控铣床", "XK"), ("加工中心", "VMC"),
    ("线切割机", "DK"), ("磨床", "MG"), ("钻床", "ZQ"),
    ("激光切割机", "LC"), ("折弯机", "WC"), ("冲压机", "JH"),
    ("焊接机器人", "WR"), ("注塑机", "SM"), ("3D打印机", "3DP"),
    ("电火花机", "EDM"), ("坐标测量机", "CMM"), ("热处理炉", "HT"),
]
LOCATIONS = [
    "A车间-01工位", "A车间-02工位", "A车间-03工位",
    "B车间-01工位", "B车间-02工位", "B车间-03工位",
    "C车间-精加工区", "C车间-粗加工区",
    "D车间-装配线1", "D车间-装配线2",
    "E车间-检测区", "F仓库-待检区",
]
DEPRECIATION = ["直线折旧法", "双倍余额递减法", "年数总和法", "工作量法"]
SUPPLIERS = ["上海机械进出口", "深圳精密设备", "苏州工业供应链", "天津重工集团", "武汉光电科技",
             "杭州自动化设备", "南京机床总厂", "大连机床集团", "沈阳机床集团", "济南二机床"]

MATERIALS = [
    ("高强度螺栓", "M", "标准件"), ("六角螺母", "M", "标准件"),
    ("弹簧垫圈", "D", "标准件"), ("平垫圈", "D", "标准件"),
    ("轴承", "BRG", "结构件"), ("齿轮", "GR", "结构件"),
    ("传动轴", "SH", "结构件"), ("联轴器", "CP", "结构件"),
    ("密封圈", "SE", "结构件"), ("弹簧", "SP", "结构件"),
    ("电阻", "R", "电子元器件"), ("电容", "C", "电子元器件"),
    ("电感", "L", "电子元器件"), ("二极管", "D", "电子元器件"),
    ("45号钢板", "STL", "原材料"), ("铝合金棒", "AL", "原材料"),
    ("铜线", "CU", "原材料"), ("不锈钢管", "SS", "原材料"),
    ("硬质合金刀片", "TC", "刀具"), ("高速钢钻头", "HSS", "刀具"),
    ("砂轮片", "GW", "耗材"), ("切削液", "CF", "耗材"),
    ("润滑油", "LB", "耗材"), ("滤芯", "FL", "耗材"),
]
UNITS = ["件", "个", "米", "千克", "升", "套", "根", "片"]

PROC_NAMES = [
    "下料", "粗车外圆", "精车外圆", "粗铣平面", "精铣平面",
    "钻孔", "攻丝", "拉削", "磨削外圆", "磨削内孔",
    "热处理-淬火", "热处理-回火", "热处理-退火", "表面处理-镀铬",
    "表面处理-发黑", "表面处理-喷涂", "去毛刺", "清洗",
    "装配", "检验-尺寸", "检验-硬度", "检验-表面粗糙度",
    "包装", "入库", "焊接", "铸造", "锻造", "压铸",
]
OPERATORS = ["张工", "李工", "王工", "赵工", "陈工", "刘工", "周工", "吴工"]
PRO_TEQS = [
    "按图纸要求加工，公差±0.02mm", "表面粗糙度Ra1.6", "注意对刀精度",
    "切削速度120m/min，进给0.2mm/r", "淬火温度860℃，保温30min",
    "镀铬厚度20-30μm", "清洗后烘干", "抽检率20%",
    "热处理后硬度HRC58-62", "装配间隙0.01-0.03mm",
]

PLAN_NAMES = [
    "齿轮加工工艺路线", "传动轴加工路线", "箱体加工路线",
    "活塞杆加工路线", "法兰盘加工路线", "蜗轮加工路线",
    "曲轴加工路线", "连杆加工路线", "气缸套加工路线",
    "减速器装配路线", "泵体加工路线", "阀芯加工路线",
    "模具加工路线", "轴承座加工路线", "主轴加工路线",
    "刀架体加工路线", "床身铸件加工路线", "导轨加工路线",
]
EQ_STATUSES = ["正常使用中", "维修保养中", "待检测", "闲置", "已排产"]

# ==================== HTTP 工具 ====================
TOKEN = None

def log(msg):
    ts = datetime.now().strftime("%H:%M:%S")
    line = f"[{ts}] {msg}"
    print(line)
    with open(LOG_FILE, "a", encoding="utf-8") as f:
        f.write(line + "\n")

def api(method, path, body=None, retry=2):
    """调用后端 REST API"""
    url = BASE_URL + path
    data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body else None
    headers = {"Content-Type": "application/json"}
    if TOKEN:
        headers["Authorization"] = f"Bearer {TOKEN}"

    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    for attempt in range(retry + 1):
        try:
            with urllib.request.urlopen(req, timeout=30) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as e:
            body_text = e.read().decode("utf-8", errors="replace")
            if attempt < retry:
                log(f"  ⚠ HTTP {e.code} (重试 {attempt+1}): {path}")
                time.sleep(1)
                continue
            log(f"  ✗ HTTP {e.code}: {path} → {body_text[:200]}")
            return {"code": e.code, "message": body_text[:200]}
        except Exception as e:
            if attempt < retry:
                log(f"  ⚠ 网络错误 (重试 {attempt+1}): {e}")
                time.sleep(2)
                continue
            log(f"  ✗ 网络错误: {e}")
            return {"code": 500, "message": str(e)}

def rand_date(start_year=2020, end_year=2026):
    start = datetime(start_year, 1, 1)
    end = datetime(end_year, 2, 28)
    delta = (end - start).days
    d = start + timedelta(days=random.randint(0, delta))
    return d.strftime("%Y-%m-%d")

# ==================== 数据生成 ====================
created_equipments = []
created_parts = []
created_procedures = []
created_plans = []
stats = {"success": 0, "fail": 0}

def login():
    global TOKEN
    log("=" * 60)
    log(f"登录账户: {USERNAME}")

    # 尝试注册（如果用户不存在）
    reg = api("POST", "/auth/register", {
        "username": USERNAME,
        "password": PASSWORD,
        "securityQ": "测试问题",
        "securityA": "测试答案"
    })
    if reg.get("code") == 200:
        log(f"  用户 '{USERNAME}' 注册成功")
    else:
        log(f"  用户已存在或注册跳过: {reg.get('message', '')}")

    # 登录
    res = api("POST", "/auth/login", {"username": USERNAME, "password": PASSWORD})
    if res.get("code") == 200 and res.get("data"):
        TOKEN = res["data"]["token"]
        log(f"  ✓ 登录成功, Token 已获取")
        return True
    else:
        log(f"  ✗ 登录失败: {res.get('message', '未知错误')}")
        return False

def gen_equipments():
    log("")
    log(f"===== 生成设备数据 ({EQ_COUNT} 条) =====")
    for i in range(EQ_COUNT):
        eq_type, prefix = random.choice(EQ_TYPES)
        mfr = random.choice(MANUFACTURERS)
        brand = random.choice(BRANDS)
        model = f"{prefix}{random.randint(10,99)}{random.randint(0,9)}{random.randint(0,9)}"
        eq = {
            "equipmentname": f"{eq_type}-{model}",
            "manufacturer": mfr,
            "brand": brand,
            "spec_model": model,
            "supplier": random.choice(SUPPLIERS),
            "production_date": rand_date(2018, 2025),
            "servicelife": random.choice([5, 8, 10, 12, 15, 20]),
            "depreciationmethod": random.choice(DEPRECIATION),
            "Location": random.choice(LOCATIONS),
        }
        res = api("POST", "/equipments", eq)
        if res.get("code") == 200 and res.get("data"):
            created_equipments.append(res["data"])
            stats["success"] += 1
            if (i + 1) % 10 == 0:
                log(f"  设备进度: {i+1}/{EQ_COUNT}")
        else:
            stats["fail"] += 1
            log(f"  ✗ 设备 #{i+1} 创建失败: {res.get('message', '')[:80]}")
    log(f"  ✓ 设备创建完成: 成功 {len(created_equipments)}/{EQ_COUNT}")

def gen_parts():
    log("")
    log(f"===== 生成物料数据 ({PART_COUNT} 条) =====")
    for i in range(PART_COUNT):
        mat_name, prefix, category = random.choice(MATERIALS)
        spec = f"{prefix}{random.randint(1,99):02d}-{random.choice(['A','B','C','D'])}"
        p = {
            "MaterialName": f"{mat_name}-{spec}",
            "specModel": spec,
            "Supplier": random.choice(SUPPLIERS),
            "stockQuantity": random.randint(10, 5000),
            "stockQuantity_unit": random.choice(UNITS),
            "category": category,
        }
        res = api("POST", "/parts", p)
        if res.get("code") == 200 and res.get("data"):
            created_parts.append(res["data"])
            stats["success"] += 1
            if (i + 1) % 10 == 0:
                log(f"  物料进度: {i+1}/{PART_COUNT}")
        else:
            stats["fail"] += 1
            log(f"  ✗ 物料 #{i+1} 创建失败: {res.get('message', '')[:80]}")
    log(f"  ✓ 物料创建完成: 成功 {len(created_parts)}/{PART_COUNT}")

def gen_bom_links():
    log("")
    log(f"===== 生成BOM关系 ({BOM_COUNT} 条) =====")
    if len(created_parts) < 2:
        log("  ⚠ 物料数量不足，跳过BOM生成")
        return

    created_count = 0
    used_pairs = set()
    for i in range(BOM_COUNT):
        # 随机选取父件和子件（不重复配对，不允许自关联）
        for _ in range(20):
            parent = random.choice(created_parts)
            child = random.choice(created_parts)
            pid = parent.get("id")
            cid = child.get("id")
            if pid != cid and (pid, cid) not in used_pairs:
                used_pairs.add((pid, cid))
                break
        else:
            continue

        link = {
            "parent_part_id": pid,
            "child_part_id": cid,
            "child_master_id": child.get("_masterId", cid),
            "version": 1,
        }
        res = api("POST", "/bom-links", link)
        if res.get("code") == 200:
            created_count += 1
            stats["success"] += 1
        else:
            stats["fail"] += 1
            log(f"  ✗ BOM #{i+1} 创建失败: {res.get('message', '')[:80]}")

        if (i + 1) % 10 == 0:
            log(f"  BOM进度: {i+1}/{BOM_COUNT}")
    log(f"  ✓ BOM创建完成: 成功 {created_count}/{BOM_COUNT}")

def gen_procedures():
    log("")
    log(f"===== 生成工序数据 ({PROC_COUNT} 条) =====")
    eq_ids = [e.get("id") for e in created_equipments if e.get("id")]

    for i in range(PROC_COUNT):
        proc_name = random.choice(PROC_NAMES)
        start = rand_date(2025, 2026)
        end_days = random.randint(1, 30)
        end_dt = datetime.strptime(start, "%Y-%m-%d") + timedelta(days=end_days)
        end = end_dt.strftime("%Y-%m-%d")

        # 随机关联 0-3 个设备
        n_eq = min(random.randint(0, 3), len(eq_ids))
        sel_eq = random.sample(eq_ids, n_eq) if n_eq > 0 else []

        proc = {
            "ProcessName": f"{proc_name}-T{random.randint(100,999)}",
            "processStep": f"步骤{i+1}: {proc_name}",
            "Operator": random.choice(OPERATORS),
            "StartTime": start,
            "EndTime": end,
            "Pro_Teq": random.choice(PRO_TEQS),
            "equipmentIds": sel_eq,
        }
        res = api("POST", "/procedures", proc)
        if res.get("code") == 200 and res.get("data"):
            created_procedures.append(res["data"])
            stats["success"] += 1
            if (i + 1) % 10 == 0:
                log(f"  工序进度: {i+1}/{PROC_COUNT}")
        else:
            stats["fail"] += 1
            log(f"  ✗ 工序 #{i+1} 创建失败: {res.get('message', '')[:80]}")
    log(f"  ✓ 工序创建完成: 成功 {len(created_procedures)}/{PROC_COUNT}")

def gen_plans():
    log("")
    log(f"===== 生成工艺路线数据 ({PLAN_COUNT} 条) =====")
    proc_ids = [p.get("id") for p in created_procedures if p.get("id")]

    if not proc_ids:
        log("  ⚠ 无可用工序，跳过工艺路线生成")
        return

    for i in range(PLAN_COUNT):
        name = PLAN_NAMES[i % len(PLAN_NAMES)]
        if i >= len(PLAN_NAMES):
            name = f"{name}-V{i // len(PLAN_NAMES) + 1}"

        # 每条路线关联 2-5 个工序
        n_proc = min(random.randint(2, 5), len(proc_ids))
        sel_proc = random.sample(proc_ids, n_proc)

        plan = {
            "WorkingPlanName": name,
            "Operator": random.choice(OPERATORS),
            "OperatorTime": rand_date(2025, 2026),
            "EqUseStatus": random.choice(EQ_STATUSES),
            "procedureIds": sel_proc,
        }
        res = api("POST", "/plans", plan)
        if res.get("code") == 200 and res.get("data"):
            created_plans.append(res["data"])
            stats["success"] += 1
            if (i + 1) % 5 == 0:
                log(f"  路线进度: {i+1}/{PLAN_COUNT}")
        else:
            stats["fail"] += 1
            log(f"  ✗ 路线 #{i+1} 创建失败: {res.get('message', '')[:80]}")
    log(f"  ✓ 工艺路线创建完成: 成功 {len(created_plans)}/{PLAN_COUNT}")

def test_read_operations():
    """测试读取操作（验证数据稳定性）"""
    log("")
    log("===== 稳定性验证: 读取所有数据 =====")
    for name, path in [("设备", "/equipments"), ("物料", "/parts"),
                        ("BOM", "/bom-links"), ("工序", "/procedures"),
                        ("路线", "/plans")]:
        res = api("GET", path)
        if res.get("code") == 200:
            count = len(res.get("data", []))
            log(f"  ✓ {name}列表查询成功: {count} 条")
        else:
            log(f"  ✗ {name}列表查询失败: {res.get('message', '')[:80]}")

def test_update_operations():
    """测试更新操作（随机更新几条记录）"""
    log("")
    log("===== 稳定性验证: 更新操作 =====")

    # 更新设备
    if created_equipments:
        eq = random.choice(created_equipments)
        eq_id = eq.get("id")
        upd = {**eq, "Location": "Z车间-测试工位", "equipmentname": eq.get("equipmentname", "") + "-已更新"}
        res = api("PUT", f"/equipments/{eq_id}", upd)
        log(f"  设备更新: {'✓ 成功' if res.get('code') == 200 else '✗ 失败 ' + res.get('message', '')[:50]}")

    # 更新物料
    if created_parts:
        part = random.choice(created_parts)
        p_id = part.get("id")
        upd = {**part, "stockQuantity": random.randint(100, 9999)}
        res = api("PUT", f"/parts/{p_id}", upd)
        log(f"  物料更新: {'✓ 成功' if res.get('code') == 200 else '✗ 失败 ' + res.get('message', '')[:50]}")

    # 更新工序
    if created_procedures:
        proc = random.choice(created_procedures)
        pr_id = proc.get("id")
        upd = {**proc, "Operator": "测试工-更新"}
        res = api("PUT", f"/procedures/{pr_id}", upd)
        log(f"  工序更新: {'✓ 成功' if res.get('code') == 200 else '✗ 失败 ' + res.get('message', '')[:50]}")

    # 更新路线
    if created_plans:
        plan = random.choice(created_plans)
        pl_id = plan.get("id")
        upd = {**plan, "EqUseStatus": "测试验证中"}
        res = api("PUT", f"/plans/{pl_id}", upd)
        log(f"  路线更新: {'✓ 成功' if res.get('code') == 200 else '✗ 失败 ' + res.get('message', '')[:50]}")

def save_created_ids():
    """保存已创建数据的ID，便于后续清理"""
    id_file = os.path.join(os.path.dirname(os.path.abspath(__file__)), "created_ids.json")
    data = {
        "generated_at": datetime.now().isoformat(),
        "account": USERNAME,
        "equipment_ids": [e.get("id") for e in created_equipments],
        "part_ids": [p.get("id") for p in created_parts],
        "procedure_ids": [p.get("id") for p in created_procedures],
        "plan_ids": [p.get("id") for p in created_plans],
    }
    with open(id_file, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
    log(f"  已创建数据ID已保存至: created_ids.json")

# ==================== 主流程 ====================
def main():
    # 清空旧日志
    with open(LOG_FILE, "w", encoding="utf-8") as f:
        f.write(f"=== 测试数据生成日志 {datetime.now().isoformat()} ===\n")

    log("工业设备管理系统 — 批量测试数据生成")
    log(f"目标: 设备={EQ_COUNT}, 物料={PART_COUNT}, BOM={BOM_COUNT}, 工序={PROC_COUNT}, 路线={PLAN_COUNT}")
    log(f"后端地址: {BASE_URL}")

    t0 = time.time()

    # 1. 登录
    if not login():
        log("登录失败，终止运行")
        sys.exit(1)

    # 2. 生成数据
    gen_equipments()
    gen_parts()
    gen_bom_links()
    gen_procedures()
    gen_plans()

    # 3. 稳定性验证
    test_read_operations()
    test_update_operations()

    # 4. 保存记录
    save_created_ids()

    # 5. 汇总
    elapsed = time.time() - t0
    log("")
    log("=" * 60)
    log("===== 测试完成汇总 =====")
    log(f"  总耗时: {elapsed:.1f} 秒")
    log(f"  成功操作: {stats['success']}")
    log(f"  失败操作: {stats['fail']}")
    log(f"  创建设备: {len(created_equipments)}")
    log(f"  创建物料: {len(created_parts)}")
    log(f"  创建工序: {len(created_procedures)}")
    log(f"  创建路线: {len(created_plans)}")
    log(f"  日志文件: {LOG_FILE}")
    log("=" * 60)

    if stats["fail"] > 0:
        log(f"⚠ 有 {stats['fail']} 次操作失败，请查看日志详情")
    else:
        log("✓ 所有操作全部成功！系统稳定性验证通过")

if __name__ == "__main__":
    main()
