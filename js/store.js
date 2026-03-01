/**
 * 数据存储层 - 使用localStorage持久化存储
 * 为工业管理App提供数据管理能力
 */
const AppStore = {
  // ==================== 存储工具 ====================
  _save(key, data) {
    localStorage.setItem('indApp_' + key, JSON.stringify(data));
  },
  _load(key) {
    const raw = localStorage.getItem('indApp_' + key);
    return raw ? JSON.parse(raw) : null;
  },

  // ==================== ID生成 ====================
  _nextId(key) {
    let counter = this._load('counter_' + key) || 1000;
    counter++;
    this._save('counter_' + key, counter);
    return counter;
  },

  // ==================== 设备管理 ====================
  getEquipments() {
    return this._load('equipments') || [];
  },
  saveEquipments(list) {
    this._save('equipments', list);
  },
  addEquipment(eq) {
    const list = this.getEquipments();
    eq.equipmentId = this._nextId('eq');
    list.push(eq);
    this.saveEquipments(list);
    return eq;
  },
  updateEquipment(eq) {
    const list = this.getEquipments();
    const idx = list.findIndex(e => e.equipmentId === eq.equipmentId);
    if (idx !== -1) { list[idx] = { ...eq }; this.saveEquipments(list); }
    return eq;
  },
  deleteEquipment(id) {
    let list = this.getEquipments();
    list = list.filter(e => e.equipmentId !== id);
    this.saveEquipments(list);
  },

  // ==================== 物料管理 ====================
  getParts() {
    return this._load('parts') || [];
  },
  saveParts(list) {
    this._save('parts', list);
  },
  addPart(p) {
    const list = this.getParts();
    p.MaterialId = this._nextId('part');
    list.push(p);
    this.saveParts(list);
    return p;
  },
  updatePart(p) {
    const list = this.getParts();
    const idx = list.findIndex(e => e.MaterialId === p.MaterialId);
    if (idx !== -1) { list[idx] = { ...p }; this.saveParts(list); }
    return p;
  },
  deletePart(id) {
    let list = this.getParts();
    list = list.filter(e => e.MaterialId !== id);
    this.saveParts(list);
    // 同时删除相关BOM关系
    let boms = this.getBomLinks();
    boms = boms.filter(b => b.parent_part_id !== id && b.child_part_id !== id);
    this.saveBomLinks(boms);
  },

  // ==================== BOM管理 ====================
  getBomLinks() {
    return this._load('bomLinks') || [];
  },
  saveBomLinks(list) {
    this._save('bomLinks', list);
  },
  addBomLink(link) {
    const list = this.getBomLinks();
    link.id = this._nextId('bom');
    list.push(link);
    this.saveBomLinks(list);
    return link;
  },
  deleteBomLink(id) {
    let list = this.getBomLinks();
    list = list.filter(b => b.id !== id);
    this.saveBomLinks(list);
  },

  // ==================== 工序管理 ====================
  getProcedures() {
    return this._load('procedures') || [];
  },
  saveProcedures(list) {
    this._save('procedures', list);
  },
  addProcedure(p) {
    const list = this.getProcedures();
    p.ProcessId = this._nextId('proc');
    list.push(p);
    this.saveProcedures(list);
    return p;
  },
  updateProcedure(p) {
    const list = this.getProcedures();
    const idx = list.findIndex(e => e.ProcessId === p.ProcessId);
    if (idx !== -1) { list[idx] = { ...p }; this.saveProcedures(list); }
    return p;
  },
  deleteProcedure(id) {
    let list = this.getProcedures();
    list = list.filter(e => e.ProcessId !== id);
    this.saveProcedures(list);
  },

  // ==================== 工艺路线管理 ====================
  getPlans() {
    return this._load('plans') || [];
  },
  savePlans(list) {
    this._save('plans', list);
  },
  addPlan(p) {
    const list = this.getPlans();
    p.WorkingPlanId = this._nextId('plan');
    list.push(p);
    this.savePlans(list);
    return p;
  },
  updatePlan(p) {
    const list = this.getPlans();
    const idx = list.findIndex(e => e.WorkingPlanId === p.WorkingPlanId);
    if (idx !== -1) { list[idx] = { ...p }; this.savePlans(list); }
    return p;
  },
  deletePlan(id) {
    let list = this.getPlans();
    list = list.filter(e => e.WorkingPlanId !== id);
    this.savePlans(list);
  },

  // ==================== 物料分类 ====================
  getCategories() {
    return this._load('categories') || this._defaultCategories();
  },
  saveCategories(list) {
    this._save('categories', list);
  },
  // 添加分类节点：parentPath为父级路径数组如['结构件','行星减速器零件'], name为新分类名
  addCategory(parentPath, name) {
    const tree = this.getCategories();
    if (!parentPath || parentPath.length === 0) {
      // 添加顶级分类
      if (tree.some(c => c.name === name)) return false;
      tree.push({ name, children: [] });
    } else {
      // 按路径找到父节点
      let node = null;
      let nodes = tree;
      for (const seg of parentPath) {
        node = nodes.find(n => n.name === seg);
        if (!node) return false;
        nodes = node.children || [];
      }
      if (!node) return false;
      if (!node.children) node.children = [];
      if (node.children.some(c => c.name === name)) return false;
      node.children.push({ name, children: [] });
    }
    this.saveCategories(tree);
    return true;
  },
  // 删除分类节点：path为完整路径数组如['结构件','行星减速器零件','中心轮']
  deleteCategory(path) {
    if (!path || path.length === 0) return false;
    const tree = this.getCategories();
    if (path.length === 1) {
      const idx = tree.findIndex(c => c.name === path[0]);
      if (idx === -1) return false;
      tree.splice(idx, 1);
    } else {
      let nodes = tree;
      let parent = null;
      for (let i = 0; i < path.length - 1; i++) {
        parent = nodes.find(n => n.name === path[i]);
        if (!parent) return false;
        nodes = parent.children || [];
      }
      const idx = nodes.findIndex(c => c.name === path[path.length - 1]);
      if (idx === -1) return false;
      nodes.splice(idx, 1);
    }
    this.saveCategories(tree);
    return true;
  },
  // 将分类树展平为路径数组，如 [{path:'结构件→行星减速器零件→中心轮', pathArr:['结构件','行星减速器零件','中心轮']}]
  flattenCategories(tree, prefix, prefixArr) {
    tree = tree || this.getCategories();
    prefix = prefix || '';
    prefixArr = prefixArr || [];
    let result = [];
    for (const node of tree) {
      const curPath = prefix ? prefix + '→' + node.name : node.name;
      const curArr = [...prefixArr, node.name];
      result.push({ path: curPath, pathArr: curArr, name: node.name });
      if (node.children && node.children.length > 0) {
        result = result.concat(this.flattenCategories(node.children, curPath, curArr));
      }
    }
    return result;
  },
  _defaultCategories() {
    return [
      {
        name: '电子元器件', children: [
          { name: '无源分立元件', children: [{ name: '磁性元件', children: [] }, { name: '电阻', children: [] }, { name: '电容', children: [] }] },
          { name: '有源器件', children: [{ name: '集成电路', children: [] }, { name: '晶体管', children: [] }] }
        ]
      },
      {
        name: '结构件', children: [
          { name: '高强钢安装件', children: [] },
          { name: '行星减速器零件', children: [{ name: '中心轮', children: [] }, { name: '行星轮', children: [] }, { name: '内齿圈', children: [] }] },
          { name: '轴类零件', children: [] },
          { name: '壳体类零件', children: [] }
        ]
      },
      {
        name: '标准件', children: [
          { name: '轴承', children: [] },
          { name: '螺栓螺母', children: [] },
          { name: '密封件', children: [] }
        ]
      },
      {
        name: '原材料', children: [
          { name: '金属材料', children: [{ name: '钢材', children: [] }, { name: '铝材', children: [] }] },
          { name: '非金属材料', children: [] }
        ]
      }
    ];
  },

  // ==================== 初始化示例数据 ====================
  initSampleData() {
    if (this._load('initialized')) return;

    // 示例设备
    const equipments = [
      { equipmentId: 1001, equipmentname: 'CNC数控车床', manufacturer: '沈阳机床集团', brand: 'SMTCL', spec_model: 'CK6140', supplier: '沈阳机床销售有限公司', production_date: '2023-03-15', servicelife: 15, depreciationmethod: '直线法', Location: 'A车间-01工位', techParams: '主轴转速: 45-3000rpm; 最大加工直径: 400mm; 最大加工长度: 1000mm', spareParts: '主轴轴承、刀架电机、润滑泵' },
      { equipmentId: 1002, equipmentname: '立式加工中心', manufacturer: '大连机床集团', brand: 'DMTG', spec_model: 'VDL-1000E', supplier: '大连机床经销处', production_date: '2022-08-20', servicelife: 12, depreciationmethod: '双倍余额递减法', Location: 'A车间-02工位', techParams: '行程X/Y/Z: 1000/500/500mm; 主轴转速: 8000rpm', spareParts: '主轴编码器、丝杆螺母副、导轨滑块' },
      { equipmentId: 1003, equipmentname: '外圆磨床', manufacturer: '上海机床厂', brand: 'SHM', spec_model: 'M1432B', supplier: '上海机床经销商', production_date: '2023-06-10', servicelife: 20, depreciationmethod: '直线法', Location: 'B车间-01工位', techParams: '最大磨削直径: 320mm; 最大磨削长度: 1500mm', spareParts: '砂轮主轴轴承、液压泵、磁性工作台' },
      { equipmentId: 1004, equipmentname: '三坐标测量机', manufacturer: '海克斯康', brand: 'Hexagon', spec_model: 'Global S', supplier: '海克斯康中国代理', production_date: '2024-01-05', servicelife: 10, depreciationmethod: '直线法', Location: 'C车间-检测室', techParams: '测量范围: 700x1000x660mm; 精度: ±1.5μm', spareParts: '测头组件、气浮轴承、温度补偿传感器' },
      { equipmentId: 1005, equipmentname: '锻压机', manufacturer: '济南二机床', brand: 'JIER', spec_model: 'J31-400', supplier: '济南二机床销售处', production_date: '2022-11-18', servicelife: 25, depreciationmethod: '年数总和法', Location: 'D车间-锻造区', techParams: '公称压力: 4000kN; 滑块行程: 300mm', spareParts: '离合器摩擦片、液压缸密封件、曲轴轴瓦' },
    ];

    // 示例物料
    const parts = [
      { MaterialId: 2001, MaterialName: '行星减速器总成', specModel: 'PLTG-100', Supplier: '本厂自制', stockQuantity: 10, stockQuantity_unit: '台', category: '结构件→行星减速器零件', version: '2.0' },
      { MaterialId: 2002, MaterialName: '中心轮(太阳轮)', specModel: 'ZXL-100-A', Supplier: '本厂自制', stockQuantity: 30, stockQuantity_unit: '件', category: '结构件→行星减速器零件→中心轮', version: '1.0' },
      { MaterialId: 2003, MaterialName: '行星轮', specModel: 'XXL-100-B', Supplier: '本厂自制', stockQuantity: 90, stockQuantity_unit: '件', category: '结构件→行星减速器零件→行星轮', version: '1.0' },
      { MaterialId: 2004, MaterialName: '内齿圈', specModel: 'NCQ-100-C', Supplier: '本厂自制', stockQuantity: 25, stockQuantity_unit: '件', category: '结构件→行星减速器零件→内齿圈', version: '1.5' },
      { MaterialId: 2005, MaterialName: '输入轴', specModel: 'SRZ-050', Supplier: '本厂自制', stockQuantity: 40, stockQuantity_unit: '件', category: '结构件→轴类零件', version: '1.0' },
      { MaterialId: 2006, MaterialName: '输出轴', specModel: 'SCZ-080', Supplier: '本厂自制', stockQuantity: 35, stockQuantity_unit: '件', category: '结构件→轴类零件', version: '1.0' },
      { MaterialId: 2007, MaterialName: '壳体', specModel: 'KT-100', Supplier: '外协加工', stockQuantity: 20, stockQuantity_unit: '件', category: '结构件→壳体类零件', version: '1.0' },
      { MaterialId: 2008, MaterialName: '深沟球轴承', specModel: '6205-2RS', Supplier: 'SKF', stockQuantity: 200, stockQuantity_unit: '件', category: '标准件→轴承', version: '1.0' },
      { MaterialId: 2009, MaterialName: '圆锥滚子轴承', specModel: '30205', Supplier: 'NSK', stockQuantity: 150, stockQuantity_unit: '件', category: '标准件→轴承', version: '1.0' },
      { MaterialId: 2010, MaterialName: '45号钢棒料', specModel: 'Φ100×500', Supplier: '宝钢集团', stockQuantity: 100, stockQuantity_unit: '根', category: '原材料→金属材料→钢材', version: '1.0' },
    ];

    // 示例BOM关系
    const bomLinks = [
      { id: 1, parent_part_id: 2001, child_part_id: 2002, version: 2.0 },
      { id: 2, parent_part_id: 2001, child_part_id: 2003, version: 2.0 },
      { id: 3, parent_part_id: 2001, child_part_id: 2004, version: 2.0 },
      { id: 4, parent_part_id: 2001, child_part_id: 2005, version: 2.0 },
      { id: 5, parent_part_id: 2001, child_part_id: 2006, version: 2.0 },
      { id: 6, parent_part_id: 2001, child_part_id: 2007, version: 1.0 },
      { id: 7, parent_part_id: 2001, child_part_id: 2008, version: 1.0 },
      { id: 8, parent_part_id: 2001, child_part_id: 2009, version: 1.0 },
    ];

    // 五道工序（行星减速器核心零件生产工艺流程）
    const procedures = [
      { ProcessId: 3001, ProcessName: '毛坯制造', processStep: '第一步', Operator: '王建国', StartTime: '2024-06-01', EndTime: '2024-06-02', Pro_Teq: '锻压机 J31-400' },
      { ProcessId: 3002, ProcessName: '粗加工', processStep: '第二步', Operator: '李明辉', StartTime: '2024-06-03', EndTime: '2024-06-05', Pro_Teq: 'CNC数控车床 CK6140' },
      { ProcessId: 3003, ProcessName: '精加工', processStep: '第三步', Operator: '张伟强', StartTime: '2024-06-06', EndTime: '2024-06-08', Pro_Teq: '立式加工中心 VDL-1000E、外圆磨床 M1432B' },
      { ProcessId: 3004, ProcessName: '检测', processStep: '第四步', Operator: '陈小红', StartTime: '2024-06-09', EndTime: '2024-06-09', Pro_Teq: '三坐标测量机 Global S' },
      { ProcessId: 3005, ProcessName: '入库', processStep: '第五步', Operator: '赵晓刚', StartTime: '2024-06-10', EndTime: '2024-06-10', Pro_Teq: '仓储管理系统WMS' },
    ];

    // 工艺路线：中心轮零件加工
    const plans = [
      {
        WorkingPlanId: 4001,
        WorkingPlanName: '中心轮零件加工',
        Operator: '李工程师',
        OperatorTime: '2024-05-20',
        EqUseStatus: '生产设备运行正常',
        version: '1.0',
        procedureIds: [3001, 3002, 3003, 3004, 3005],
        description: '主要涉及与行星减速器相关零件的生产加工工艺，工艺安排顺序包含多个工序环节，涵盖从毛坯制造到最终入库的全流程操作。'
      }
    ];

    this.saveEquipments(equipments);
    this.saveParts(parts);
    this.saveBomLinks(bomLinks);
    this.saveProcedures(procedures);
    this.savePlans(plans);
    this.saveCategories(this._defaultCategories());
    this._save('counter_eq', 1005);
    this._save('counter_part', 2010);
    this._save('counter_bom', 8);
    this._save('counter_proc', 3005);
    this._save('counter_plan', 4001);
    this._save('initialized', true);
  },

  // ==================== 用户认证 ====================
  getUsers() { return this._load('users') || []; },
  saveUsers(list) { this._save('users', list); },

  // 注册
  register(username, password, securityQ, securityA) {
    if (!username || !password || !securityQ || !securityA) return { ok: false, msg: '所有字段不能为空' };
    if (username.length < 3) return { ok: false, msg: '用户名至少3个字符' };
    if (password.length < 6) return { ok: false, msg: '密码至少6个字符' };
    const users = this.getUsers();
    if (users.find(u => u.username === username)) return { ok: false, msg: '用户名已存在' };
    users.push({
      id: this._nextId('user'),
      username,
      password,   // 前端演示明文存储，后端需加密
      securityQ,
      securityA,
      createdAt: new Date().toISOString()
    });
    this.saveUsers(users);
    return { ok: true, msg: '注册成功' };
  },

  // 登录
  login(username, password) {
    const users = this.getUsers();
    const user = users.find(u => u.username === username);
    if (!user) return { ok: false, msg: '用户名不存在' };
    if (user.password !== password) return { ok: false, msg: '密码错误' };
    this._save('currentUser', { id: user.id, username: user.username });
    return { ok: true, msg: '登录成功', user: { id: user.id, username: user.username } };
  },

  // 退出
  logout() { localStorage.removeItem('indApp_currentUser'); },

  // 获取当前登录用户
  getCurrentUser() { return this._load('currentUser'); },

  // 查找用户（找回密码第一步）
  findUser(username) {
    const users = this.getUsers();
    const user = users.find(u => u.username === username);
    if (!user) return { ok: false, msg: '用户名不存在' };
    return { ok: true, securityQ: user.securityQ };
  },

  // 验证安全问题并重置密码
  resetPassword(username, securityA, newPassword) {
    if (!newPassword || newPassword.length < 6) return { ok: false, msg: '新密码至少6个字符' };
    const users = this.getUsers();
    const idx = users.findIndex(u => u.username === username);
    if (idx === -1) return { ok: false, msg: '用户名不存在' };
    if (users[idx].securityA !== securityA) return { ok: false, msg: '安全问题回答错误' };
    users[idx].password = newPassword;
    this.saveUsers(users);
    return { ok: true, msg: '密码重置成功，请重新登录' };
  }
};

// 初始化示例数据
AppStore.initSampleData();
