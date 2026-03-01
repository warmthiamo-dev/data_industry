/**
 * HTTP 认证服务层 — 预留备案
 * ==============================
 * 
 * 本文件提供基于 HTTP 请求的登录、注册、找回密码等功能。
 * 当后端 API 就绪后，按以下步骤启用：
 * 
 *  1. 在 index.html 中引入本文件：
 *     <script src="js/auth-api.js"></script>
 * 
 *  2. 在 app.js 中将所有 AppStore.login / AppStore.register 等调用
 *     替换为 AuthAPI 对应方法（均为 async，需 await）。
 *     或者直接将 AppStore 的认证方法指向 AuthAPI：
 *       AppStore.login       = AuthAPI.login;
 *       AppStore.register    = AuthAPI.register;
 *       AppStore.logout      = AuthAPI.logout;
 *       AppStore.getCurrentUser = AuthAPI.getCurrentUser;
 *       AppStore.findUser    = AuthAPI.findUser;
 *       AppStore.resetPassword = AuthAPI.resetPassword;
 * 
 *  3. 由于 HTTP 请求为异步操作，app.js 中调用处需改为 async/await：
 *       async function doLogin() {
 *         const res = await AuthAPI.login(username, password);
 *         ...
 *       }
 * 
 * 接口方法签名与 AppStore 同名方法一一对应，返回格式完全一致，
 * 确保最小化迁移改动量。
 */

const AuthAPI = {

  // ==================== 配置 ====================
  /** 后端 API 基础地址（指向 Spring Boot 后端，端口与 application.yml server.port 一致） */
  BASE_URL: 'http://localhost:9090/api',

  /** 请求超时时间 (毫秒) */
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
    localStorage.removeItem('indApp_currentUser');
  },

  // ==================== 通用请求方法 ====================
  /**
   * 封装 fetch 请求，自动处理 JSON、Token、超时、异常
   * @param {string} url   - 相对路径，如 '/auth/login'
   * @param {object} options - { method, body, needAuth }
   * @returns {Promise<object>} 统一格式 { ok, msg, ...data }
   */
  async _request(url, { method = 'GET', body = null, needAuth = false } = {}) {
    const headers = { 'Content-Type': 'application/json' };

    if (needAuth) {
      const token = this._getToken();
      if (token) {
        headers['Authorization'] = `Bearer ${token}`;
      }
    }

    const controller = new AbortController();
    const timeoutId = setTimeout(() => controller.abort(), this.TIMEOUT);

    try {
      const response = await fetch(this.BASE_URL + url, {
        method,
        headers,
        body: body ? JSON.stringify(body) : null,
        signal: controller.signal
      });

      clearTimeout(timeoutId);

      // HTTP 状态码检查
      if (!response.ok) {
        // 尝试解析后端返回的错误消息
        try {
          const errData = await response.json();
          return { ok: false, msg: errData.msg || errData.message || `请求失败 (${response.status})` };
        } catch {
          return { ok: false, msg: `服务器错误 (${response.status})` };
        }
      }

      const data = await response.json();
      return data;

    } catch (err) {
      clearTimeout(timeoutId);
      if (err.name === 'AbortError') {
        return { ok: false, msg: '请求超时，请检查网络连接' };
      }
      return { ok: false, msg: '网络连接失败: ' + err.message };
    }
  },

  // ==================== 注册 ====================
  /**
   * 用户注册
   * @param {string} username   用户名 (≥3字符)
   * @param {string} password   密码 (≥6字符)
   * @param {string} securityQ  安全问题
   * @param {string} securityA  安全问题答案
   * @returns {Promise<{ok: boolean, msg: string}>}
   * 
   * 后端接口: POST /api/auth/register
   * Request:  { username, password, securityQ, securityA }
   * Response: { ok: true, msg: "注册成功" }
   *       or: { ok: false, msg: "用户名已存在" }
   */
  async register(username, password, securityQ, securityA) {
    // 前端预校验（减少无效请求）
    if (!username || !password || !securityQ || !securityA) {
      return { ok: false, msg: '所有字段不能为空' };
    }
    if (username.length < 3) return { ok: false, msg: '用户名至少3个字符' };
    if (password.length < 6) return { ok: false, msg: '密码至少6个字符' };

    return await this._request('/auth/register', {
      method: 'POST',
      body: { username, password, securityQ, securityA }
    });
  },

  // ==================== 登录 ====================
  /**
   * 用户登录
   * @param {string} username 用户名
   * @param {string} password 密码
   * @returns {Promise<{ok: boolean, msg: string, token?: string, user?: {id, username}}>}
   * 
   * 后端接口: POST /api/auth/login
   * Request:  { username, password }
   * Response: { ok: true, msg: "登录成功", token: "jwt...", user: { id, username } }
   *       or: { ok: false, msg: "密码错误" }
   */
  async login(username, password) {
    if (!username || !password) {
      return { ok: false, msg: '请输入用户名和密码' };
    }

    const res = await this._request('/auth/login', {
      method: 'POST',
      body: { username, password }
    });

    if (res.ok && res.token) {
      // 保存 Token 和用户信息到 localStorage
      this._setToken(res.token);
      localStorage.setItem('indApp_currentUser', JSON.stringify(res.user));
    }

    return res;
  },

  // ==================== 退出登录 ====================
  /**
   * 退出登录 — 清除本地 Token 并通知后端失效
   * 
   * 后端接口: POST /api/auth/logout
   * Headers:  Authorization: Bearer <token>
   * Response: { ok: true }
   */
  async logout() {
    // 即使后端请求失败也要清除本地凭证
    try {
      await this._request('/auth/logout', {
        method: 'POST',
        needAuth: true
      });
    } catch {
      // 静默处理
    }
    this._removeToken();
  },

  // ==================== 获取当前用户 ====================
  /**
   * 获取当前已登录用户信息
   * 优先从 localStorage 读取缓存，可选调用后端验证 Token 有效性
   * @param {boolean} verify 是否向后端验证（默认 false 用缓存）
   * @returns {Promise<{id, username}|null>}
   * 
   * 后端接口: GET /api/auth/me
   * Headers:  Authorization: Bearer <token>
   * Response: { ok: true, user: { id, username } }
   */
  async getCurrentUser(verify = false) {
    const token = this._getToken();
    if (!token) return null;

    // 快速路径：从缓存读取（不发请求）
    if (!verify) {
      const cached = localStorage.getItem('indApp_currentUser');
      return cached ? JSON.parse(cached) : null;
    }

    // 验证路径：向后端确认 Token 是否仍有效
    const res = await this._request('/auth/me', {
      method: 'GET',
      needAuth: true
    });

    if (res.ok && res.user) {
      localStorage.setItem('indApp_currentUser', JSON.stringify(res.user));
      return res.user;
    }

    // Token 已失效，清除本地凭证
    this._removeToken();
    return null;
  },

  // ==================== 查找用户（找回密码第一步）====================
  /**
   * 根据用户名获取安全问题
   * @param {string} username 用户名
   * @returns {Promise<{ok: boolean, msg?: string, securityQ?: string}>}
   * 
   * 后端接口: POST /api/auth/find-user
   * Request:  { username }
   * Response: { ok: true, securityQ: "您的出生城市？" }
   *       or: { ok: false, msg: "用户名不存在" }
   */
  async findUser(username) {
    if (!username) return { ok: false, msg: '请输入用户名' };

    return await this._request('/auth/find-user', {
      method: 'POST',
      body: { username }
    });
  },

  // ==================== 重置密码 ====================
  /**
   * 验证安全问题并重置密码
   * @param {string} username    用户名
   * @param {string} securityA   安全问题答案
   * @param {string} newPassword 新密码 (≥6字符)
   * @returns {Promise<{ok: boolean, msg: string}>}
   * 
   * 后端接口: POST /api/auth/reset-password
   * Request:  { username, securityA, newPassword }
   * Response: { ok: true, msg: "密码重置成功，请重新登录" }
   *       or: { ok: false, msg: "安全问题回答错误" }
   */
  async resetPassword(username, securityA, newPassword) {
    if (!newPassword || newPassword.length < 6) {
      return { ok: false, msg: '新密码至少6个字符' };
    }

    return await this._request('/auth/reset-password', {
      method: 'POST',
      body: { username, securityA, newPassword }
    });
  },

  // ==================== 请求拦截器（工具方法）====================
  /**
   * 为所有业务 API 请求附加 Authorization 头
   * 可在后端对接其他模块时复用
   * 
   * 使用示例：
   *   const res = await AuthAPI.authFetch('/api/equipments');
   *   const data = await res.json();
   */
  async authFetch(url, options = {}) {
    const token = this._getToken();
    const headers = {
      'Content-Type': 'application/json',
      ...(options.headers || {})
    };
    if (token) {
      headers['Authorization'] = `Bearer ${token}`;
    }

    const controller = new AbortController();
    const timeoutId = setTimeout(() => controller.abort(), this.TIMEOUT);

    try {
      const response = await fetch(url.startsWith('http') ? url : this.BASE_URL + url, {
        ...options,
        headers,
        signal: controller.signal
      });
      clearTimeout(timeoutId);

      // 401 未授权 — Token 过期，自动清除登录状态
      if (response.status === 401) {
        this._removeToken();
        // 可选：触发全局登出事件
        window.dispatchEvent(new CustomEvent('auth:expired'));
        return response;
      }

      return response;
    } catch (err) {
      clearTimeout(timeoutId);
      throw err;
    }
  }
};

/**
 * ==================== 迁移指南 ====================
 * 
 * 当后端 API 就绪后，在 app.js 中按以下方式修改即可启用 HTTP 认证：
 * 
 * ── 修改前（localStorage 版本）──
 * 
 *   function doLogin() {
 *     const res = AppStore.login(loginForm.username, loginForm.password);
 *     if (res.ok) { ... }
 *   }
 * 
 * ── 修改后（HTTP API 版本）──
 * 
 *   async function doLogin() {
 *     const res = await AuthAPI.login(loginForm.username, loginForm.password);
 *     if (res.ok) { ... }
 *   }
 * 
 * 所有认证方法的入参和返回格式完全一致，仅需：
 *   1. function → async function
 *   2. AppStore.xxx(...) → await AuthAPI.xxx(...)
 * 
 * 对于业务模块的 API 请求，使用 AuthAPI.authFetch() 自动附加 Token：
 * 
 *   // 替换 AppStore.getEquipments()
 *   async function loadEquipments() {
 *     const res = await AuthAPI.authFetch('/equipments');
 *     equipments.value = await res.json();
 *   }
 * 
 * 全局监听 Token 过期事件，自动跳转登录页：
 * 
 *   window.addEventListener('auth:expired', () => {
 *     isLoggedIn.value = false;
 *     currentUser.value = null;
 *     showToast('登录已过期，请重新登录', 'warning');
 *   });
 */
