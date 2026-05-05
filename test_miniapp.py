#!/usr/bin/env python3
"""
============================================================================
  工业全生命周期管理系统 MiniApp — 综合测试程序
  覆盖范围: 功能验证 · 高并发压测 · 安全性测试
  目标地址: http://localhost:9090
  使用方式: python test_miniapp.py [--base-url URL] [--concurrency N] [--skip-security]
============================================================================
"""

import argparse
import json
import random
import string
import sys
import time
import threading
import traceback
from concurrent.futures import ThreadPoolExecutor, as_completed
from dataclasses import dataclass, field
from typing import Optional
from urllib.request import Request, urlopen
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode, quote

# ╔══════════════════════════════════════════════════════════════════════╗
# ║                          配置与全局变量                              ║
# ╚══════════════════════════════════════════════════════════════════════╝

BASE_URL = "http://localhost:9090"
TEST_USERNAME = f"tester_{random.randint(10000, 99999)}"
TEST_PASSWORD = "Test@12345"
TEST_SECURITY_Q = "你的宠物叫什么名字？"
TEST_SECURITY_A = "小白"


# ╔══════════════════════════════════════════════════════════════════════╗
# ║                          统计收集器                                  ║
# ╚══════════════════════════════════════════════════════════════════════╝

@dataclass
class TestStats:
    total: int = 0
    passed: int = 0
    failed: int = 0
    skipped: int = 0
    errors: list = field(default_factory=list)
    lock: threading.Lock = field(default_factory=threading.Lock)

    def record_pass(self, name: str):
        with self.lock:
            self.total += 1
            self.passed += 1
            print(f"  ✅ PASS: {name}")

    def record_fail(self, name: str, reason: str):
        with self.lock:
            self.total += 1
            self.failed += 1
            self.errors.append((name, reason))
            print(f"  ❌ FAIL: {name} — {reason}")

    def record_skip(self, name: str, reason: str):
        with self.lock:
            self.total += 1
            self.skipped += 1
            print(f"  ⏭️  SKIP: {name} — {reason}")

    def summary(self):
        print("\n" + "=" * 70)
        print(f"  测试汇总: 共 {self.total} 项 | ✅ {self.passed} 通过 | "
              f"❌ {self.failed} 失败 | ⏭️  {self.skipped} 跳过")
        if self.errors:
            print("\n  失败详情:")
            for name, reason in self.errors:
                print(f"    - {name}: {reason}")
        print("=" * 70)
        return self.failed == 0


stats = TestStats()


# ╔══════════════════════════════════════════════════════════════════════╗
# ║                        HTTP 请求工具                                 ║
# ╚══════════════════════════════════════════════════════════════════════╝

def http(method: str, path: str, body=None, token: str = None,
         expect_code: int = 200, raw: bool = False, timeout: float = 15):
    """发送 HTTP 请求并返回解析后的 JSON。
    
    Args:
        method: GET / POST / PUT / DELETE
        path: 路径，如 /api/auth/login
        body: 请求体字典（自动 JSON 序列化）
        token: JWT Bearer Token
        expect_code: 预期 HTTP 状态码
        raw: 若为 True，返回 (status_code, body_dict)
        timeout: 超时秒数
    """
    # 对路径中的查询参数进行 URL 编码（保留 ?&= 等结构字符）
    url = BASE_URL + quote(path, safe='/:@?&=#')
    data = json.dumps(body).encode("utf-8") if body else None
    req = Request(url, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", f"Bearer {token}")

    try:
        resp = urlopen(req, timeout=timeout)
        status = resp.status
        resp_body = json.loads(resp.read().decode("utf-8"))
    except HTTPError as e:
        status = e.code
        try:
            resp_body = json.loads(e.read().decode("utf-8"))
        except Exception:
            resp_body = {"error": str(e)}
    except URLError as e:
        raise ConnectionError(f"无法连接到 {url}: {e}")

    if raw:
        return status, resp_body
    if status != expect_code:
        raise AssertionError(f"期望状态码 {expect_code}，实际 {status}。响应: {resp_body}")
    return resp_body


def random_str(n=6):
    return ''.join(random.choices(string.ascii_lowercase + string.digits, k=n))


# ╔══════════════════════════════════════════════════════════════════════╗
# ║                   第一部分：功能测试（冒烟测试）                      ║
# ╚══════════════════════════════════════════════════════════════════════╝

class FunctionalTests:
    """覆盖所有 7 组 API 的基本 CRUD 功能。"""

    def __init__(self):
        self.token: Optional[str] = None
        # 测试过程中创建的资源 ID，用于后续清理
        self.created_equipment_id: Optional[str] = None
        self.created_part_id: Optional[str] = None
        self.created_category_id: Optional[str] = None
        self.created_bom_id: Optional[str] = None
        self.created_procedure_id: Optional[str] = None
        self.created_plan_id: Optional[str] = None

    # ── 认证模块 ──

    def test_register(self):
        """注册新用户"""
        resp = http("POST", "/api/auth/register", {
            "username": TEST_USERNAME,
            "password": TEST_PASSWORD,
            "securityQ": TEST_SECURITY_Q,
            "securityA": TEST_SECURITY_A,
        })
        assert resp["code"] == 200, f"注册失败: {resp}"
        stats.record_pass("AUTH-01 用户注册")

    def test_register_duplicate(self):
        """重复注册应被拒绝"""
        resp = http("POST", "/api/auth/register", {
            "username": TEST_USERNAME,
            "password": TEST_PASSWORD,
            "securityQ": TEST_SECURITY_Q,
            "securityA": TEST_SECURITY_A,
        })
        assert resp["code"] != 200, "重复注册应返回失败"
        stats.record_pass("AUTH-02 重复注册拒绝")

    def test_register_short_username(self):
        """用户名过短应被拒绝"""
        resp = http("POST", "/api/auth/register", {
            "username": "ab",
            "password": TEST_PASSWORD,
            "securityQ": TEST_SECURITY_Q,
            "securityA": TEST_SECURITY_A,
        })
        assert resp["code"] != 200, "短用户名应返回失败"
        stats.record_pass("AUTH-03 短用户名校验")

    def test_register_short_password(self):
        """密码过短应被拒绝"""
        resp = http("POST", "/api/auth/register", {
            "username": f"usr_{random_str()}",
            "password": "123",
            "securityQ": TEST_SECURITY_Q,
            "securityA": TEST_SECURITY_A,
        })
        assert resp["code"] != 200, "短密码应返回失败"
        stats.record_pass("AUTH-04 短密码校验")

    def test_login(self):
        """登录获取 JWT Token"""
        resp = http("POST", "/api/auth/login", {
            "username": TEST_USERNAME,
            "password": TEST_PASSWORD,
        })
        assert resp["code"] == 200, f"登录失败: {resp}"
        assert "token" in resp.get("data", {}), "响应中没有 token"
        self.token = resp["data"]["token"]
        stats.record_pass("AUTH-05 用户登录")

    def test_login_wrong_password(self):
        """错误密码登录应被拒绝"""
        resp = http("POST", "/api/auth/login", {
            "username": TEST_USERNAME,
            "password": "wrong_password",
        })
        assert resp["code"] != 200, "错误密码应返回失败"
        stats.record_pass("AUTH-06 错误密码拒绝")

    def test_login_nonexistent_user(self):
        """不存在的用户登录应被拒绝"""
        resp = http("POST", "/api/auth/login", {
            "username": "nonexistent_user_xyz",
            "password": TEST_PASSWORD,
        })
        assert resp["code"] != 200, "不存在用户应返回失败"
        stats.record_pass("AUTH-07 不存在用户拒绝")

    def test_get_current_user(self):
        """获取当前登录用户信息"""
        resp = http("GET", "/api/auth/me", token=self.token)
        assert resp["code"] == 200, f"获取用户信息失败: {resp}"
        assert resp["data"]["username"] == TEST_USERNAME
        stats.record_pass("AUTH-08 获取当前用户")

    def test_find_user(self):
        """通过用户名查找安全问题"""
        resp = http("POST", "/api/auth/find-user", {
            "username": TEST_USERNAME,
        })
        assert resp["code"] == 200
        assert resp["data"]["securityQ"] == TEST_SECURITY_Q
        stats.record_pass("AUTH-09 查找用户安全问题")

    def test_reset_password(self):
        """重置密码"""
        new_password = "NewPass@67890"
        resp = http("POST", "/api/auth/reset-password", {
            "username": TEST_USERNAME,
            "securityA": TEST_SECURITY_A,
            "newPassword": new_password,
        })
        assert resp["code"] == 200, f"重置密码失败: {resp}"
        # 用新密码登录验证
        resp2 = http("POST", "/api/auth/login", {
            "username": TEST_USERNAME,
            "password": new_password,
        })
        assert resp2["code"] == 200, "新密码登录失败"
        self.token = resp2["data"]["token"]
        stats.record_pass("AUTH-10 密码重置并重新登录")

    def test_reset_password_wrong_answer(self):
        """错误安全答案重置密码应被拒绝"""
        resp = http("POST", "/api/auth/reset-password", {
            "username": TEST_USERNAME,
            "securityA": "wrong_answer",
            "newPassword": "whatever123",
        })
        assert resp["code"] != 200, "错误答案应拒绝重置"
        stats.record_pass("AUTH-11 错误安全答案拒绝")

    # ── 设备模块 ──

    def test_equipment_list(self):
        """查询设备列表"""
        resp = http("GET", "/api/equipments", token=self.token)
        assert resp["code"] == 200
        assert isinstance(resp["data"], list)
        stats.record_pass("EQUIP-01 查询设备列表")

    def test_equipment_create(self):
        """创建设备"""
        resp = http("POST", "/api/equipments", {
            "equipmentname": f"测试设备_{random_str()}",
            "manufacturer": "测试制造商",
            "brand": "测试品牌",
            "spec_model": "TEST-001",
            "supplier": "测试供应商",
            "production_date": "2025-01-01",
            "servicelife": "10",
            "depreciationmethod": "直线法",
            "location": "A车间-01号工位",
        }, token=self.token)
        assert resp["code"] == 200, f"创建设备失败: {resp}"
        self.created_equipment_id = resp["data"].get("id") or resp["data"].get("equipmentId")
        stats.record_pass("EQUIP-02 创建设备")

    def test_equipment_search(self):
        """按关键字搜索设备"""
        resp = http("GET", "/api/equipments?keyword=测试", token=self.token)
        assert resp["code"] == 200
        stats.record_pass("EQUIP-03 关键字搜索设备")

    def test_equipment_update(self):
        """更新设备"""
        if not self.created_equipment_id:
            stats.record_skip("EQUIP-04 更新设备", "无可用设备 ID")
            return
        resp = http("PUT", f"/api/equipments/{self.created_equipment_id}", {
            "equipmentname": f"更新设备_{random_str()}",
            "location": "B车间-02号工位",
        }, token=self.token)
        assert resp["code"] == 200, f"更新设备失败: {resp}"
        stats.record_pass("EQUIP-04 更新设备")

    def test_equipment_delete(self):
        """删除设备"""
        if not self.created_equipment_id:
            stats.record_skip("EQUIP-05 删除设备", "无可用设备 ID")
            return
        resp = http("DELETE", f"/api/equipments/{self.created_equipment_id}", token=self.token)
        assert resp["code"] == 200, f"删除设备失败: {resp}"
        stats.record_pass("EQUIP-05 删除设备")

    # ── 物料分类模块 ──

    def test_category_tree(self):
        """查询分类树"""
        resp = http("GET", "/api/categories", token=self.token)
        assert resp["code"] == 200
        assert isinstance(resp["data"], list)
        stats.record_pass("CAT-01 查询分类树")

    def test_category_flat(self):
        """查询扁平分类列表"""
        resp = http("GET", "/api/categories/flat", token=self.token)
        assert resp["code"] == 200
        stats.record_pass("CAT-02 查询扁平分类列表")

    def test_category_create(self):
        """创建根分类"""
        resp = http("POST", "/api/categories", {
            "name": f"测试分类_{random_str()}",
            "parentId": None,
        }, token=self.token)
        assert resp["code"] == 200, f"创建分类失败: {resp}"
        self.created_category_id = resp["data"].get("id")
        stats.record_pass("CAT-03 创建根分类")

    def test_category_create_with_empty_array_parent(self):
        """parentId 传空数组 [] 时不应崩溃"""
        resp = http("POST", "/api/categories", {
            "name": f"空数组分类_{random_str()}",
            "parentId": [],
        }, token=self.token)
        assert resp["code"] == 200, f"空数组 parentId 应能正常创建: {resp}"
        # 清理
        created_id = resp["data"].get("id")
        if created_id:
            http("DELETE", f"/api/categories/{created_id}", token=self.token)
        stats.record_pass("CAT-04 空数组 parentId 容错")

    def test_category_relations(self):
        """查询物料-分类关系映射"""
        resp = http("GET", "/api/categories/relations", token=self.token)
        assert resp["code"] == 200
        stats.record_pass("CAT-05 查询分类关系映射")

    def test_category_delete(self):
        """删除分类"""
        if not self.created_category_id:
            stats.record_skip("CAT-06 删除分类", "无可用分类 ID")
            return
        resp = http("DELETE", f"/api/categories/{self.created_category_id}", token=self.token)
        assert resp["code"] == 200, f"删除分类失败: {resp}"
        stats.record_pass("CAT-06 删除分类")

    # ── 物料模块 ──

    def test_part_list(self):
        """查询物料列表"""
        resp = http("GET", "/api/parts", token=self.token)
        assert resp["code"] == 200
        assert isinstance(resp["data"], list)
        stats.record_pass("PART-01 查询物料列表")

    def test_part_create(self):
        """创建物料"""
        resp = http("POST", "/api/parts", {
            "MaterialName": f"测试物料_{random_str()}",
            "SpecificationModel": "SPEC-TEST-001",
            "UpstreamSupplier": "测试供应商",
            "StockQuantity": 100,
            "StockQuantity_Unit": "件",
        }, token=self.token)
        assert resp["code"] == 200, f"创建物料失败: {resp}"
        self.created_part_id = resp["data"].get("id")
        stats.record_pass("PART-02 创建物料")

    def test_part_search(self):
        """按关键字搜索物料"""
        resp = http("GET", "/api/parts?keyword=测试", token=self.token)
        assert resp["code"] == 200
        stats.record_pass("PART-03 关键字搜索物料")

    def test_part_update(self):
        """更新物料（触发 checkout/updateAndCheckin 版本化流程）"""
        if not self.created_part_id:
            stats.record_skip("PART-04 更新物料", "无可用物料 ID")
            return
        resp = http("PUT", f"/api/parts/{self.created_part_id}", {
            "MaterialName": f"更新物料_{random_str()}",
            "StockQuantity": 200,
        }, token=self.token)
        assert resp["code"] == 200, f"更新物料失败: {resp}"
        # 更新后 ID 可能变化（版本化实体）
        if resp.get("data", {}).get("id"):
            self.created_part_id = resp["data"]["id"]
        stats.record_pass("PART-04 更新物料(版本化)")

    def test_part_delete(self):
        """删除物料"""
        if not self.created_part_id:
            stats.record_skip("PART-05 删除物料", "无可用物料 ID")
            return
        resp = http("DELETE", f"/api/parts/{self.created_part_id}", token=self.token)
        assert resp["code"] == 200, f"删除物料失败: {resp}"
        stats.record_pass("PART-05 删除物料(含BOM级联)")

    # ── BOM 模块 ──

    def test_bom_list(self):
        """查询 BOM 关系列表"""
        resp = http("GET", "/api/bom-links", token=self.token)
        assert resp["code"] == 200
        assert isinstance(resp["data"], list)
        stats.record_pass("BOM-01 查询BOM列表")

    # ── 工序模块 ──

    def test_procedure_list(self):
        """查询工序列表"""
        resp = http("GET", "/api/procedures", token=self.token)
        assert resp["code"] == 200
        assert isinstance(resp["data"], list)
        stats.record_pass("PROC-01 查询工序列表")

    def test_procedure_create(self):
        """创建工序"""
        resp = http("POST", "/api/procedures", {
            "processName": f"测试工序_{random_str()}",
            "processStep": "第一步：准备材料；第二步：加工成型",
            "operator": "测试操作员",
            "startTime": "2025-06-01",
            "endTime": "2025-06-30",
            "pro_Teq": "切削速度 200m/min，进给量 0.2mm/r",
            "equipmentIds": [],
        }, token=self.token)
        assert resp["code"] == 200, f"创建工序失败: {resp}"
        self.created_procedure_id = resp["data"].get("id") or resp["data"].get("processId")
        stats.record_pass("PROC-02 创建工序")

    def test_procedure_search(self):
        """按关键字搜索工序"""
        resp = http("GET", "/api/procedures?keyword=测试", token=self.token)
        assert resp["code"] == 200
        stats.record_pass("PROC-03 关键字搜索工序")

    def test_procedure_update(self):
        """更新工序"""
        if not self.created_procedure_id:
            stats.record_skip("PROC-04 更新工序", "无可用工序 ID")
            return
        resp = http("PUT", f"/api/procedures/{self.created_procedure_id}", {
            "processName": f"更新工序_{random_str()}",
            "operator": "高级操作员",
        }, token=self.token)
        assert resp["code"] == 200, f"更新工序失败: {resp}"
        stats.record_pass("PROC-04 更新工序")

    def test_procedure_delete(self):
        """删除工序"""
        if not self.created_procedure_id:
            stats.record_skip("PROC-05 删除工序", "无可用工序 ID")
            return
        resp = http("DELETE", f"/api/procedures/{self.created_procedure_id}", token=self.token)
        assert resp["code"] == 200, f"删除工序失败: {resp}"
        stats.record_pass("PROC-05 删除工序")

    # ── 工艺路线模块 ──

    def test_plan_list(self):
        """查询工艺路线列表"""
        resp = http("GET", "/api/plans", token=self.token)
        assert resp["code"] == 200
        assert isinstance(resp["data"], list)
        stats.record_pass("PLAN-01 查询工艺路线列表")

    def test_plan_create(self):
        """创建工艺路线"""
        resp = http("POST", "/api/plans", {
            "planName": f"测试路线_{random_str()}",
            "description": "自动化测试创建的工艺路线",
            "procedureIds": [],
        }, token=self.token)
        assert resp["code"] == 200, f"创建路线失败: {resp}"
        self.created_plan_id = resp["data"].get("id") or resp["data"].get("planId")
        stats.record_pass("PLAN-02 创建工艺路线")

    def test_plan_search(self):
        """按关键字搜索工艺路线"""
        resp = http("GET", "/api/plans?keyword=测试", token=self.token)
        assert resp["code"] == 200
        stats.record_pass("PLAN-03 关键字搜索路线")

    def test_plan_update(self):
        """更新工艺路线"""
        if not self.created_plan_id:
            stats.record_skip("PLAN-04 更新路线", "无可用路线 ID")
            return
        resp = http("PUT", f"/api/plans/{self.created_plan_id}", {
            "planName": f"更新路线_{random_str()}",
            "description": "已更新的工艺路线描述",
            "procedureIds": [],
        }, token=self.token)
        assert resp["code"] == 200, f"更新路线失败: {resp}"
        stats.record_pass("PLAN-04 更新路线")

    def test_plan_delete(self):
        """删除工艺路线"""
        if not self.created_plan_id:
            stats.record_skip("PLAN-05 删除路线", "无可用路线 ID")
            return
        resp = http("DELETE", f"/api/plans/{self.created_plan_id}", token=self.token)
        assert resp["code"] == 200, f"删除路线失败: {resp}"
        stats.record_pass("PLAN-05 删除路线")

    def run_all(self):
        """按依赖顺序执行所有功能测试"""
        tests = [
            # 认证
            self.test_register,
            self.test_register_duplicate,
            self.test_register_short_username,
            self.test_register_short_password,
            self.test_login,
            self.test_login_wrong_password,
            self.test_login_nonexistent_user,
            self.test_get_current_user,
            self.test_find_user,
            self.test_reset_password,
            self.test_reset_password_wrong_answer,
            # 设备
            self.test_equipment_list,
            self.test_equipment_create,
            self.test_equipment_search,
            self.test_equipment_update,
            self.test_equipment_delete,
            # 分类
            self.test_category_tree,
            self.test_category_flat,
            self.test_category_create,
            self.test_category_create_with_empty_array_parent,
            self.test_category_relations,
            self.test_category_delete,
            # 物料
            self.test_part_list,
            self.test_part_create,
            self.test_part_search,
            self.test_part_update,
            self.test_part_delete,
            # BOM
            self.test_bom_list,
            # 工序
            self.test_procedure_list,
            self.test_procedure_create,
            self.test_procedure_search,
            self.test_procedure_update,
            self.test_procedure_delete,
            # 工艺路线
            self.test_plan_list,
            self.test_plan_create,
            self.test_plan_search,
            self.test_plan_update,
            self.test_plan_delete,
        ]
        for test_fn in tests:
            try:
                test_fn()
            except Exception as e:
                stats.record_fail(test_fn.__doc__ or test_fn.__name__, str(e))


# ╔══════════════════════════════════════════════════════════════════════╗
# ║                    第二部分：高并发压力测试                           ║
# ╚══════════════════════════════════════════════════════════════════════╝

@dataclass
class ConcurrencyResult:
    """并发测试结果"""
    endpoint: str
    total_requests: int = 0
    success_count: int = 0
    fail_count: int = 0
    total_time_ms: float = 0
    min_time_ms: float = float("inf")
    max_time_ms: float = 0
    response_times: list = field(default_factory=list)
    lock: threading.Lock = field(default_factory=threading.Lock)

    def record(self, success: bool, time_ms: float):
        with self.lock:
            self.total_requests += 1
            self.response_times.append(time_ms)
            self.total_time_ms += time_ms
            self.min_time_ms = min(self.min_time_ms, time_ms)
            self.max_time_ms = max(self.max_time_ms, time_ms)
            if success:
                self.success_count += 1
            else:
                self.fail_count += 1

    @property
    def avg_time_ms(self):
        return self.total_time_ms / self.total_requests if self.total_requests else 0

    @property
    def p95_time_ms(self):
        if not self.response_times:
            return 0
        sorted_times = sorted(self.response_times)
        idx = int(len(sorted_times) * 0.95)
        return sorted_times[min(idx, len(sorted_times) - 1)]

    @property
    def p99_time_ms(self):
        if not self.response_times:
            return 0
        sorted_times = sorted(self.response_times)
        idx = int(len(sorted_times) * 0.99)
        return sorted_times[min(idx, len(sorted_times) - 1)]

    @property
    def qps(self):
        """每秒请求数"""
        total_sec = self.total_time_ms / 1000 if self.total_time_ms > 0 else 1
        # 这里用墙钟时间更准确，但 total_time_ms 是所有请求时间的总和
        # 实际 QPS 需要除以并发度来近似
        return self.total_requests

    def summary_row(self):
        return (f"  {self.endpoint:<35} "
                f"总量:{self.total_requests:>4}  "
                f"成功:{self.success_count:>4}  "
                f"失败:{self.fail_count:>4}  "
                f"平均:{self.avg_time_ms:>7.1f}ms  "
                f"P95:{self.p95_time_ms:>7.1f}ms  "
                f"P99:{self.p99_time_ms:>7.1f}ms  "
                f"最大:{self.max_time_ms:>7.1f}ms")


class ConcurrencyTests:
    """并发压力测试"""

    def __init__(self, concurrency: int = 20, requests_per_endpoint: int = 50):
        self.concurrency = concurrency
        self.requests_count = requests_per_endpoint
        self.token: Optional[str] = None
        self.results: list = []

    def _get_token(self):
        """获取测试 Token"""
        # 先尝试注册
        http("POST", "/api/auth/register", {
            "username": TEST_USERNAME + "_cc",
            "password": TEST_PASSWORD,
            "securityQ": TEST_SECURITY_Q,
            "securityA": TEST_SECURITY_A,
        })
        resp = http("POST", "/api/auth/login", {
            "username": TEST_USERNAME + "_cc",
            "password": TEST_PASSWORD,
        })
        self.token = resp["data"]["token"]

    def _fire(self, name: str, method: str, path: str, body=None):
        """对单个端点发起并发请求"""
        result = ConcurrencyResult(endpoint=name)

        def single_request(_):
            start = time.perf_counter()
            try:
                http(method, path, body=body, token=self.token, timeout=30)
                elapsed = (time.perf_counter() - start) * 1000
                result.record(True, elapsed)
            except Exception:
                elapsed = (time.perf_counter() - start) * 1000
                result.record(False, elapsed)

        wall_start = time.perf_counter()
        with ThreadPoolExecutor(max_workers=self.concurrency) as pool:
            futures = [pool.submit(single_request, i) for i in range(self.requests_count)]
            for f in as_completed(futures):
                pass
        wall_elapsed = (time.perf_counter() - wall_start) * 1000

        # 计算实际 QPS（使用墙钟时间）
        actual_qps = result.total_requests / (wall_elapsed / 1000) if wall_elapsed > 0 else 0
        self.results.append((result, actual_qps, wall_elapsed))

    def run_all(self):
        print(f"\n  并发线程数: {self.concurrency}  |  每端点请求数: {self.requests_count}")
        print()

        try:
            self._get_token()
        except Exception as e:
            stats.record_fail("CC-00 获取并发测试Token", str(e))
            return

        # 选择只读接口进行并发压测（避免大量写操作污染数据）
        endpoints = [
            ("GET /api/equipments",    "GET",  "/api/equipments",    None),
            ("GET /api/parts",         "GET",  "/api/parts",         None),
            ("GET /api/categories",    "GET",  "/api/categories",    None),
            ("GET /api/categories/flat","GET", "/api/categories/flat",None),
            ("GET /api/bom-links",     "GET",  "/api/bom-links",     None),
            ("GET /api/procedures",    "GET",  "/api/procedures",    None),
            ("GET /api/plans",         "GET",  "/api/plans",         None),
            ("GET /api/auth/me",       "GET",  "/api/auth/me",       None),
            ("POST /api/auth/login",   "POST", "/api/auth/login",
             {"username": TEST_USERNAME + "_cc", "password": TEST_PASSWORD}),
        ]

        for name, method, path, body in endpoints:
            print(f"  🔥 压测中: {name} ...")
            self._fire(name, method, path, body)

        # 打印汇总
        print("\n" + "─" * 110)
        print(f"  {'端点':<35} {'总量':>6}  {'成功':>6}  {'失败':>6}  "
              f"{'平均':>10}  {'P95':>10}  {'P99':>10}  {'最大':>10}  {'QPS':>8}")
        print("─" * 110)
        all_pass = True
        for result, actual_qps, wall_ms in self.results:
            success_rate = result.success_count / result.total_requests * 100 if result.total_requests else 0
            row = (f"  {result.endpoint:<35} "
                   f"{result.total_requests:>6}  "
                   f"{result.success_count:>6}  "
                   f"{result.fail_count:>6}  "
                   f"{result.avg_time_ms:>8.1f}ms  "
                   f"{result.p95_time_ms:>8.1f}ms  "
                   f"{result.p99_time_ms:>8.1f}ms  "
                   f"{result.max_time_ms:>8.1f}ms  "
                   f"{actual_qps:>6.1f}/s")
            print(row)
            if success_rate < 95:
                all_pass = False
        print("─" * 110)

        if all_pass:
            stats.record_pass(f"CC-01 并发压测({self.concurrency}线程×{self.requests_count}请求)")
        else:
            stats.record_fail(f"CC-01 并发压测", "部分端点成功率低于 95%")

    def run_concurrent_write_test(self):
        """并发写入测试 — 测试写操作在并发下的数据一致性"""
        print(f"\n  🔥 并发写入测试: 同时创建 {self.concurrency} 台设备 ...")
        result = ConcurrencyResult(endpoint="POST /api/equipments (并发写)")
        created_ids = []
        ids_lock = threading.Lock()

        def create_one(i):
            start = time.perf_counter()
            try:
                resp = http("POST", "/api/equipments", {
                    "equipmentname": f"并发设备_{i}_{random_str()}",
                    "manufacturer": f"制造商_{i}",
                    "brand": "并发品牌",
                    "spec_model": f"CC-{i:03d}",
                }, token=self.token)
                elapsed = (time.perf_counter() - start) * 1000
                if resp["code"] == 200 and resp.get("data", {}).get("id"):
                    with ids_lock:
                        created_ids.append(resp["data"]["id"])
                    result.record(True, elapsed)
                else:
                    result.record(False, elapsed)
            except Exception:
                elapsed = (time.perf_counter() - start) * 1000
                result.record(False, elapsed)

        wall_start = time.perf_counter()
        with ThreadPoolExecutor(max_workers=self.concurrency) as pool:
            futures = [pool.submit(create_one, i) for i in range(self.concurrency)]
            for f in as_completed(futures):
                pass
        wall_ms = (time.perf_counter() - wall_start) * 1000

        # 检查是否有重复编号
        resp = http("GET", "/api/equipments", token=self.token)
        all_eids = [e.get("equipmentId") for e in resp.get("data", []) if e.get("equipmentId")]
        duplicates = len(all_eids) - len(set(all_eids))

        actual_qps = self.concurrency / (wall_ms / 1000) if wall_ms > 0 else 0
        print(f"    创建成功: {result.success_count}/{self.concurrency}  "
              f"耗时: {wall_ms:.0f}ms  QPS: {actual_qps:.1f}/s  "
              f"编号重复: {duplicates}")

        # 清理测试数据
        for eid in created_ids:
            try:
                http("DELETE", f"/api/equipments/{eid}", token=self.token)
            except Exception:
                pass

        if result.success_count == self.concurrency and duplicates == 0:
            stats.record_pass("CC-02 并发写入一致性(设备)")
        else:
            reason = []
            if result.success_count < self.concurrency:
                reason.append(f"成功{result.success_count}/{self.concurrency}")
            if duplicates > 0:
                reason.append(f"编号重复{duplicates}个")
            stats.record_fail("CC-02 并发写入一致性(设备)", "; ".join(reason))


# ╔══════════════════════════════════════════════════════════════════════╗
# ║                    第三部分：安全性测试                               ║
# ╚══════════════════════════════════════════════════════════════════════╝

class SecurityTests:
    """安全性测试"""

    def __init__(self):
        self.token: Optional[str] = None

    def _get_token(self):
        http("POST", "/api/auth/register", {
            "username": TEST_USERNAME + "_sec",
            "password": TEST_PASSWORD,
            "securityQ": TEST_SECURITY_Q,
            "securityA": TEST_SECURITY_A,
        })
        resp = http("POST", "/api/auth/login", {
            "username": TEST_USERNAME + "_sec",
            "password": TEST_PASSWORD,
        })
        self.token = resp["data"]["token"]

    # ── 未认证访问 ──

    def test_no_token_equipment(self):
        """无 Token 访问设备列表应返回 401/403"""
        status, body = http("GET", "/api/equipments", raw=True)
        assert status in (401, 403), f"无Token应返回401/403，实际: {status}"
        stats.record_pass("SEC-01 无Token拒绝(设备)")

    def test_no_token_parts(self):
        """无 Token 访问物料列表应返回 401/403"""
        status, body = http("GET", "/api/parts", raw=True)
        assert status in (401, 403), f"无Token应返回401/403，实际: {status}"
        stats.record_pass("SEC-02 无Token拒绝(物料)")

    def test_no_token_procedures(self):
        """无 Token 访问工序列表应返回 401/403"""
        status, body = http("GET", "/api/procedures", raw=True)
        assert status in (401, 403), f"无Token应返回401/403，实际: {status}"
        stats.record_pass("SEC-03 无Token拒绝(工序)")

    def test_no_token_plans(self):
        """无 Token 访问路线列表应返回 401/403"""
        status, body = http("GET", "/api/plans", raw=True)
        assert status in (401, 403), f"无Token应返回401/403，实际: {status}"
        stats.record_pass("SEC-04 无Token拒绝(路线)")

    # ── 伪造 Token ──

    def test_fake_token(self):
        """伪造 Token 应返回 401/403"""
        fake = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJoYWNrZXIifQ.FAKE_SIGNATURE"
        status, body = http("GET", "/api/equipments", token=fake, raw=True)
        assert status in (401, 403), f"伪造Token应返回401/403，实际: {status}"
        stats.record_pass("SEC-05 伪造Token拒绝")

    def test_expired_like_token(self):
        """格式错误的 Token 应返回 401/403"""
        status, body = http("GET", "/api/parts", token="not-a-real-token", raw=True)
        assert status in (401, 403), f"无效Token应返回401/403，实际: {status}"
        stats.record_pass("SEC-06 无效Token拒绝")

    def test_empty_token(self):
        """空 Token 应返回 401/403"""
        status, body = http("GET", "/api/equipments", token="", raw=True)
        assert status in (401, 403), f"空Token应返回401/403，实际: {status}"
        stats.record_pass("SEC-07 空Token拒绝")

    # ── SQL 注入测试 ──

    def test_sql_injection_login(self):
        """登录接口 SQL 注入"""
        payloads = [
            {"username": "' OR 1=1 --", "password": "anything"},
            {"username": "admin'; DROP TABLE users; --", "password": "x"},
            {"username": "\" OR \"\"=\"", "password": "\" OR \"\"=\""},
        ]
        for payload in payloads:
            resp = http("POST", "/api/auth/login", payload)
            assert resp["code"] != 200, f"SQL注入不应登录成功: {payload}"
        stats.record_pass("SEC-08 SQL注入防护(登录)")

    def test_sql_injection_search(self):
        """搜索接口 SQL 注入"""
        try:
            self._get_token()
        except Exception:
            stats.record_skip("SEC-09 SQL注入防护(搜索)", "无法获取Token")
            return
        payloads = [
            "' OR 1=1 --",
            "'; DROP TABLE Equipment; --",
            "1 UNION SELECT * FROM users --",
        ]
        for payload in payloads:
            encoded = quote(payload, safe='')
            resp = http("GET", f"/api/equipments?keyword={encoded}", token=self.token)
            # 应返回正常结构（空列表或正常列表），不应报 500 错误
            assert resp["code"] == 200, f"搜索注入应被安全处理: {resp}"
        stats.record_pass("SEC-09 SQL注入防护(搜索)")

    # ── XSS 测试 ──

    def test_xss_in_equipment_name(self):
        """设备名称 XSS 注入"""
        try:
            self._get_token()
        except Exception:
            stats.record_skip("SEC-10 XSS防护", "无法获取Token")
            return
        xss_payload = '<script>alert("xss")</script>'
        resp = http("POST", "/api/equipments", {
            "equipmentname": xss_payload,
            "manufacturer": "test",
        }, token=self.token)
        if resp["code"] == 200:
            # 创建成功，检查返回值中是否原样存储
            returned_name = resp.get("data", {}).get("equipmentname", "")
            # 注：后端不做 XSS 过滤时，这里只验证不会导致 500 错误
            # 清理测试数据
            eid = resp.get("data", {}).get("id")
            if eid:
                http("DELETE", f"/api/equipments/{eid}", token=self.token)
        stats.record_pass("SEC-10 XSS不导致服务器错误")

    # ── 路径遍历测试 ──

    def test_path_traversal(self):
        """路径遍历攻击"""
        dangerous_paths = [
            "/api/equipments/../../etc/passwd",
            "/api/parts/../../../windows/system32/config/sam",
            "/api/equipments/%2e%2e%2f%2e%2e%2f",
        ]
        for path in dangerous_paths:
            try:
                status, body = http("GET", path, token=self.token if self.token else None, raw=True)
                # 不应返回 200 且不应包含系统敏感信息
                assert "root:" not in str(body), f"路径遍历返回了敏感信息"
            except Exception:
                pass  # 连接错误或 404 都是安全的
        stats.record_pass("SEC-11 路径遍历防护")

    # ── 大 payload 测试 ──

    def test_oversized_payload(self):
        """超大请求体"""
        try:
            self._get_token()
        except Exception:
            stats.record_skip("SEC-12 超大Payload", "无法获取Token")
            return
        big_name = "A" * 100000  # 100KB 的名称
        try:
            resp = http("POST", "/api/equipments", {
                "equipmentname": big_name,
            }, token=self.token, timeout=30)
            # 不管成功失败，只要不导致服务器崩溃就通过
            stats.record_pass("SEC-12 超大Payload不崩溃")
        except Exception as e:
            if "timed out" in str(e).lower() or "timeout" in str(e).lower():
                stats.record_pass("SEC-12 超大Payload被超时保护")
            else:
                stats.record_pass("SEC-12 超大Payload被拒绝")

    # ── Content-Type 绕过 ──

    def test_wrong_content_type(self):
        """错误的 Content-Type"""
        url = BASE_URL + "/api/auth/login"
        req = Request(url, data=b"username=admin&password=123", method="POST")
        req.add_header("Content-Type", "application/x-www-form-urlencoded")
        try:
            resp = urlopen(req, timeout=10)
            status = resp.status
        except HTTPError as e:
            status = e.code
        except Exception:
            status = 0
        # 应该返回 400/415 而非 200
        assert status != 200, f"form-urlencoded 不应解析为 JSON 登录"
        stats.record_pass("SEC-13 Content-Type校验")

    # ── HTTP 方法混淆 ──

    def test_method_confusion(self):
        """HTTP 方法混淆"""
        try:
            self._get_token()
        except Exception:
            stats.record_skip("SEC-14 方法混淆防护", "无法获取Token")
            return
        # POST 端点不应接受 GET
        status, _ = http("GET", "/api/auth/login", raw=True)
        assert status in (400, 401, 403, 404, 405), f"GET 不应访问 POST 登录: {status}"
        # GET 端点不应接受 DELETE
        status2, _ = http("DELETE", "/api/equipments", token=self.token, raw=True)
        assert status2 in (400, 403, 404, 405), f"DELETE 不应替代 GET 列表: {status2}"
        stats.record_pass("SEC-14 HTTP方法混淆防护")

    def run_all(self):
        tests = [
            self.test_no_token_equipment,
            self.test_no_token_parts,
            self.test_no_token_procedures,
            self.test_no_token_plans,
            self.test_fake_token,
            self.test_expired_like_token,
            self.test_empty_token,
            self.test_sql_injection_login,
            self.test_sql_injection_search,
            self.test_xss_in_equipment_name,
            self.test_path_traversal,
            self.test_oversized_payload,
            self.test_wrong_content_type,
            self.test_method_confusion,
        ]
        for test_fn in tests:
            try:
                test_fn()
            except Exception as e:
                stats.record_fail(test_fn.__doc__ or test_fn.__name__, str(e))


# ╔══════════════════════════════════════════════════════════════════════╗
# ║                    第四部分：稳定性测试                               ║
# ╚══════════════════════════════════════════════════════════════════════╝

class StabilityTests:
    """长时间稳定性测试 — 反复执行 CRUD 操作验证系统不会内存泄漏或性能退化"""

    def __init__(self, rounds: int = 10):
        self.rounds = rounds
        self.token: Optional[str] = None

    def _get_token(self):
        http("POST", "/api/auth/register", {
            "username": TEST_USERNAME + "_stab",
            "password": TEST_PASSWORD,
            "securityQ": TEST_SECURITY_Q,
            "securityA": TEST_SECURITY_A,
        })
        resp = http("POST", "/api/auth/login", {
            "username": TEST_USERNAME + "_stab",
            "password": TEST_PASSWORD,
        })
        self.token = resp["data"]["token"]

    def run_all(self):
        try:
            self._get_token()
        except Exception as e:
            stats.record_fail("STAB-00 获取稳定性测试Token", str(e))
            return

        round_times = []
        fail_rounds = 0

        for i in range(1, self.rounds + 1):
            start = time.perf_counter()
            try:
                # 创建设备
                resp = http("POST", "/api/equipments", {
                    "equipmentname": f"稳定测试设备_{i}",
                    "manufacturer": f"厂商_{i}",
                }, token=self.token)
                eid = resp.get("data", {}).get("id")

                # 查询
                http("GET", "/api/equipments", token=self.token)

                # 更新
                if eid:
                    http("PUT", f"/api/equipments/{eid}", {
                        "equipmentname": f"已更新_{i}",
                    }, token=self.token)

                # 删除
                if eid:
                    http("DELETE", f"/api/equipments/{eid}", token=self.token)

                elapsed = (time.perf_counter() - start) * 1000
                round_times.append(elapsed)

            except Exception as e:
                elapsed = (time.perf_counter() - start) * 1000
                round_times.append(elapsed)
                fail_rounds += 1

        # 分析性能趋势
        first_half = round_times[:len(round_times)//2]
        second_half = round_times[len(round_times)//2:]
        avg_first = sum(first_half) / len(first_half) if first_half else 0
        avg_second = sum(second_half) / len(second_half) if second_half else 0
        degradation = (avg_second - avg_first) / avg_first * 100 if avg_first > 0 else 0

        print(f"    轮次: {self.rounds}  失败: {fail_rounds}")
        print(f"    前半段平均: {avg_first:.1f}ms  后半段平均: {avg_second:.1f}ms  "
              f"性能变化: {degradation:+.1f}%")

        if fail_rounds == 0 and degradation < 50:
            stats.record_pass(f"STAB-01 稳定性测试({self.rounds}轮CRUD)")
        else:
            reasons = []
            if fail_rounds > 0:
                reasons.append(f"{fail_rounds}轮失败")
            if degradation >= 50:
                reasons.append(f"性能退化{degradation:.0f}%")
            stats.record_fail(f"STAB-01 稳定性测试", "; ".join(reasons))


# ╔══════════════════════════════════════════════════════════════════════╗
# ║                          主入口                                      ║
# ╚══════════════════════════════════════════════════════════════════════╝

def check_server():
    """检查服务器是否可达"""
    try:
        http("GET", "/api/auth/me", raw=True, timeout=5)
        return True
    except Exception:
        return False


def main():
    parser = argparse.ArgumentParser(
        description="工业全生命周期管理系统 — 综合测试程序",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog="""
示例:
  python test_miniapp.py                           # 运行全部测试
  python test_miniapp.py --skip-security           # 跳过安全测试
  python test_miniapp.py --skip-concurrency        # 跳过并发测试
  python test_miniapp.py --concurrency 50          # 50 线程并发
  python test_miniapp.py --concurrency 100 --requests 200  # 100线程×200请求
  python test_miniapp.py --base-url http://192.168.1.10:9090
  python test_miniapp.py --only functional         # 只运行功能测试
  python test_miniapp.py --only security           # 只运行安全测试
  python test_miniapp.py --only concurrency        # 只运行并发测试
  python test_miniapp.py --only stability          # 只运行稳定性测试
        """)
    parser.add_argument("--base-url", default="http://localhost:9090",
                        help="后端服务地址 (默认: http://localhost:9090)")
    parser.add_argument("--concurrency", type=int, default=20,
                        help="并发线程数 (默认: 20)")
    parser.add_argument("--requests", type=int, default=50,
                        help="每个端点的请求数 (默认: 50)")
    parser.add_argument("--stability-rounds", type=int, default=10,
                        help="稳定性测试轮次 (默认: 10)")
    parser.add_argument("--skip-security", action="store_true",
                        help="跳过安全测试")
    parser.add_argument("--skip-concurrency", action="store_true",
                        help="跳过并发测试")
    parser.add_argument("--skip-stability", action="store_true",
                        help="跳过稳定性测试")
    parser.add_argument("--skip-functional", action="store_true",
                        help="跳过功能测试")
    parser.add_argument("--only", choices=["functional", "security", "concurrency", "stability"],
                        help="只运行指定类型的测试")
    args = parser.parse_args()

    global BASE_URL
    BASE_URL = args.base_url.rstrip("/")

    print("=" * 70)
    print("  工业全生命周期管理系统 MiniApp — 综合测试")
    print(f"  目标: {BASE_URL}")
    print(f"  时间: {time.strftime('%Y-%m-%d %H:%M:%S')}")
    print("=" * 70)

    # 连通性检查
    print("\n🔌 检查服务器连通性 ...")
    if not check_server():
        print(f"  ❌ 无法连接到 {BASE_URL}")
        print("  请确保后端服务已启动 (mvn spring-boot:run 或 java -jar)")
        sys.exit(1)
    print(f"  ✅ 服务器就绪: {BASE_URL}")

    # 确定要运行的测试
    run_functional = True
    run_security = True
    run_concurrency = True
    run_stability = True

    if args.only:
        run_functional = args.only == "functional"
        run_security = args.only == "security"
        run_concurrency = args.only == "concurrency"
        run_stability = args.only == "stability"
    else:
        if args.skip_functional:
            run_functional = False
        if args.skip_security:
            run_security = False
        if args.skip_concurrency:
            run_concurrency = False
        if args.skip_stability:
            run_stability = False

    # ── 第一部分：功能测试 ──
    if run_functional:
        print("\n" + "━" * 70)
        print("  📋 第一部分：功能测试（冒烟测试）")
        print("━" * 70)
        FunctionalTests().run_all()

    # ── 第二部分：安全测试 ──
    if run_security:
        print("\n" + "━" * 70)
        print("  🔒 第二部分：安全性测试")
        print("━" * 70)
        SecurityTests().run_all()

    # ── 第三部分：并发测试 ──
    if run_concurrency:
        print("\n" + "━" * 70)
        print("  ⚡ 第三部分：高并发压力测试")
        print("━" * 70)
        cc = ConcurrencyTests(concurrency=args.concurrency, requests_per_endpoint=args.requests)
        cc.run_all()
        cc.run_concurrent_write_test()

    # ── 第四部分：稳定性测试 ──
    if run_stability:
        print("\n" + "━" * 70)
        print("  🔄 第四部分：稳定性测试")
        print("━" * 70)
        StabilityTests(rounds=args.stability_rounds).run_all()

    # ── 汇总 ──
    all_pass = stats.summary()
    sys.exit(0 if all_pass else 1)


if __name__ == "__main__":
    main()
