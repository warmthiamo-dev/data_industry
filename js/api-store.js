/**
 * 前端 API 适配层 — 替代 localStorage 版本的 AppStore
 * ==========================================================
 * 
 * 本文件将 AppStore 的所有方法改为通过 HTTP 调用 Spring Boot 后端 API，
 * 后端再转发请求到华为 xDM-F 平台。
 * 
 * 启用方式:
 *   1. 在 index.html 中，将 <script src="js/store.js"> 替换为 <script src="js/api-store.js">
 *   2. 在 app.js 中，所有 AppStore 调用改为 async/await:
 *      - loadEquipments()  → async function loadEquipments() { equipments.value = await AppStore.getEquipments(); }
 *      - saveEquipment()   → async function saveEquipment() { ... await AppStore.addEquipment(eq); }
 *   3. 确保 Spring Boot 后端已启动（默认 http://localhost:9090）
 */
const AppStore = {

  // ==================== 配置 ====================
  BASE_URL: 'http://localhost:9090/api',
  TIMEOUT: 15000,

  // ==================== Token 管理 ====================
  _getToken() {
    return localStorage.getItem('indApp_token');
  },
  _setToken(token) {
    localStorage.setItem('indApp_token', token);
  },
  _removeToken() {
    localStorage.removeItem('indApp_token');
  },

  // ==================== 通用请求方法 ====================
  async _request(url, { method = 'GET', body = null, needAuth = true } = {}) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), this.TIMEOUT);

    const headers = { 'Content-Type': 'application/json' };
    if (needAuth) {
      const token = this._getToken();
      if (token) headers['Authorization'] = 'Bearer ' + token;
    }

    try {
      const res = await fetch(this.BASE_URL + url, {
        method,
        headers,
        body: body ? JSON.stringify(body) : null,
        signal: controller.signal
      });
      clearTimeout(timer);

      const json = await res.json();

      // Token 过期处理
      if (res.status === 401) {
        this._removeToken();
        localStorage.removeItem('indApp_currentUser');
        window.dispatchEvent(new CustomEvent('auth:expired'));
        return { ok: false, msg: '登录已过期，请重新登录' };
      }

      return json;
    } catch (err) {
      clearTimeout(timer);
      if (err.name === 'AbortError') {
        return { code: 408, message: '请求超时' };
      }
      return { code: 500, message: '网络错误: ' + err.message };
    }
  },

  // ==================== 用户认证 ====================

  async register(username, password, securityQ, securityA) {
    const res = await this._request('/auth/register', {
      method: 'POST',
      body: { username, password, securityQ, securityA },
      needAuth: false
    });
    return { ok: res.code === 200, msg: res.message };
  },

  async login(username, password) {
    const res = await this._request('/auth/login', {
      method: 'POST',
      body: { username, password },
      needAuth: false
    });
    if (res.code === 200 && res.data) {
      this._setToken(res.data.token);
      localStorage.setItem('indApp_currentUser', JSON.stringify(res.data.user));
      return { ok: true, msg: res.message, user: res.data.user };
    }
    return { ok: false, msg: res.message };
  },

  async logout() {
    await this._request('/auth/logout', { method: 'POST' });
    this._removeToken();
    localStorage.removeItem('indApp_currentUser');
  },

  getCurrentUser() {
    const raw = localStorage.getItem('indApp_currentUser');
    return raw ? JSON.parse(raw) : null;
  },

  async findUser(username) {
    const res = await this._request('/auth/find-user', {
      method: 'POST',
      body: { username },
      needAuth: false
    });
    if (res.code === 200 && res.data) {
      return { ok: true, securityQ: res.data.securityQ };
    }
    return { ok: false, msg: res.message };
  },

  async resetPassword(username, securityA, newPassword) {
    const res = await this._request('/auth/reset-password', {
      method: 'POST',
      body: { username, securityA, newPassword },
      needAuth: false
    });
    return { ok: res.code === 200, msg: res.message };
  },

  // ==================== 设备管理 ====================

  async getEquipments(keyword) {
    const url = keyword ? '/equipments?keyword=' + encodeURIComponent(keyword) : '/equipments';
    const res = await this._request(url);
    if (res.code !== 200) {
      console.warn('[AppStore] 设备列表获取失败:', res.message || res.msg);
      return [];
    }
    return res.data || [];
  },

  async addEquipment(eq) {
    const res = await this._request('/equipments', { method: 'POST', body: eq });
    if (res.code !== 200) throw new Error(res.message || res.msg || '设备添加失败');
    return res.data;
  },

  async updateEquipment(eq) {
    const res = await this._request('/equipments/' + eq.id, { method: 'PUT', body: eq });
    if (res.code !== 200) throw new Error(res.message || res.msg || '设备更新失败');
    return res.data;
  },

  async deleteEquipment(id) {
    const res = await this._request('/equipments/' + id, { method: 'DELETE' });
    if (res.code !== 200) throw new Error(res.message || res.msg || '设备删除失败');
  },

  // ==================== 物料管理 ====================

  async getParts(keyword) {
    const url = keyword ? '/parts?keyword=' + encodeURIComponent(keyword) : '/parts';
    const res = await this._request(url);
    if (res.code !== 200) {
      console.warn('[AppStore] 物料列表获取失败:', res.message || res.msg);
      return [];
    }
    return res.data || [];
  },

  async addPart(p) {
    const res = await this._request('/parts', { method: 'POST', body: p });
    if (res.code !== 200) throw new Error(res.message || res.msg || '物料添加失败');
    return res.data;
  },

  async updatePart(p) {
    const res = await this._request('/parts/' + p.id, { method: 'PUT', body: p });
    if (res.code !== 200) throw new Error(res.message || res.msg || '物料更新失败');
    return res.data;
  },

  async deletePart(id) {
    const res = await this._request('/parts/' + id, { method: 'DELETE' });
    if (res.code !== 200) throw new Error(res.message || res.msg || '物料删除失败');
  },

  // ==================== BOM管理 ====================

  async getBomLinks() {
    const res = await this._request('/bom-links');
    if (res.code !== 200) {
      console.warn('[AppStore] BOM列表获取失败:', res.message || res.msg);
      return [];
    }
    return res.data || [];
  },

  async addBomLink(link) {
    const res = await this._request('/bom-links', { method: 'POST', body: link });
    if (res.code !== 200) throw new Error(res.message || res.msg || 'BOM添加失败');
    return res.data;
  },

  async deleteBomLink(id) {
    const res = await this._request('/bom-links/' + id, { method: 'DELETE' });
    if (res.code !== 200) throw new Error(res.message || res.msg || 'BOM删除失败');
  },

  // ==================== 工序管理 ====================

  async getProcedures(keyword) {
    const url = keyword ? '/procedures?keyword=' + encodeURIComponent(keyword) : '/procedures';
    const res = await this._request(url);
    if (res.code !== 200) {
      console.warn('[AppStore] 工序列表获取失败:', res.message || res.msg);
      return [];
    }
    return res.data || [];
  },

  async addProcedure(p) {
    const res = await this._request('/procedures', { method: 'POST', body: p });
    if (res.code !== 200) throw new Error(res.message || res.msg || '工序添加失败');
    return res.data;
  },

  async updateProcedure(p) {
    const res = await this._request('/procedures/' + p.id, { method: 'PUT', body: p });
    if (res.code !== 200) throw new Error(res.message || res.msg || '工序更新失败');
    return res.data;
  },

  async deleteProcedure(id) {
    const res = await this._request('/procedures/' + id, { method: 'DELETE' });
    if (res.code !== 200) throw new Error(res.message || res.msg || '工序删除失败');
  },

  // ==================== 工艺路线管理 ====================

  async getPlans(keyword) {
    const url = keyword ? '/plans?keyword=' + encodeURIComponent(keyword) : '/plans';
    const res = await this._request(url);
    if (res.code !== 200) {
      console.warn('[AppStore] 工艺路线列表获取失败:', res.message || res.msg);
      return [];
    }
    return res.data || [];
  },

  async addPlan(p) {
    const res = await this._request('/plans', { method: 'POST', body: p });
    if (res.code !== 200) throw new Error(res.message || res.msg || '工艺路线添加失败');
    return res.data;
  },

  async updatePlan(p) {
    const res = await this._request('/plans/' + p.id, { method: 'PUT', body: p });
    if (res.code !== 200) throw new Error(res.message || res.msg || '工艺路线更新失败');
    return res.data;
  },

  async deletePlan(id) {
    const res = await this._request('/plans/' + id, { method: 'DELETE' });
    if (res.code !== 200) throw new Error(res.message || res.msg || '工艺路线删除失败');
  },

  // ==================== 物料分类管理（xDM-F Classfiy_part 树形实体）====================

  /**
   * 获取分类树
   * 后端: GET /api/categories → xDM-F Classfiy_part/find → 组装树形
   * 返回: [{ id, name, parentId, children: [...], fullPath, leafFlag }]
   */
  async getCategories() {
    const res = await this._request('/categories');
    if (res.code !== 200) {
      console.warn('[AppStore] 分类列表获取失败:', res.message || res.msg);
      return [];
    }
    return res.data || [];
  },

  /**
   * 获取扁平分类列表（后端直接返回，用于下拉选择）
   */
  async getFlatCategories() {
    const res = await this._request('/categories/flat');
    if (res.code !== 200) {
      console.warn('[AppStore] 扁平分类获取失败:', res.message || res.msg);
      return [];
    }
    return res.data || [];
  },

  /**
   * 创建分类
   * @param {string} name 分类名称
   * @param {string|null} parentId 父节点 xDM-F id（null 为根节点）
   */
  async addCategory(name, parentId) {
    const res = await this._request('/categories', {
      method: 'POST',
      body: { name, parentId: parentId || null }
    });
    if (res.code !== 200) throw new Error(res.message || res.msg || '分类创建失败');
    return res.data;
  },

  /**
   * 删除分类（含子节点和关联关系）
   * @param {string} id 分类 xDM-F id
   */
  async deleteCategory(id) {
    const res = await this._request('/categories/' + id, { method: 'DELETE' });
    if (res.code !== 200) throw new Error(res.message || res.msg || '分类删除失败');
  },

  /**
   * 获取物料-分类关系映射
   * 返回: Map<partXdmfId, categoryXdmfId>
   */
  async getPartCategoryRelations() {
    const res = await this._request('/categories/relations');
    if (res.code !== 200) {
      console.warn('[AppStore] 分类关系获取失败:', res.message || res.msg);
      return {};
    }
    return res.data || {};
  },

  /**
   * 为物料设置分类（先删旧关系，再建新关系）
   */
  async linkPartToCategory(partId, categoryId) {
    const res = await this._request('/categories/link', {
      method: 'POST',
      body: { partId, categoryId }
    });
    if (res.code !== 200) throw new Error(res.message || res.msg || '分类设置失败');
  },

  /**
   * 取消物料分类
   */
  async unlinkPartFromCategory(partId) {
    const res = await this._request('/categories/link/' + partId, { method: 'DELETE' });
    if (res.code !== 200) throw new Error(res.message || res.msg || '分类关系删除失败');
  },

  /**
   * 客户端工具：将分类树展平为列表
   * @param {Array} tree 分类树
   * @param {string} prefix 路径前缀
   * @returns {Array} [{ id, name, path, parentId }]
   */
  flattenCategories(tree, prefix) {
    tree = tree || [];
    prefix = prefix || '';
    let result = [];
    for (const cat of tree) {
      const p = prefix ? prefix + '→' + cat.name : cat.name;
      result.push({ id: cat.id, name: cat.name, path: p, parentId: cat.parentId || null });
      if (cat.children && cat.children.length) {
        result = result.concat(this.flattenCategories(cat.children, p));
      }
    }
    return result;
  }
};

// 全局监听 Token 过期事件
window.addEventListener('auth:expired', () => {
  console.warn('[AppStore] Token 已过期，需重新登录');
});
