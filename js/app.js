/**
 * 工业管理 MiniApp - Vue 应用
 * 功能模块：设备管理、物料管理、工序管理、工艺路线管理
 */
const { createApp, ref, reactive, computed, watch, onMounted, nextTick } = Vue;

const app = createApp({
  setup() {
    // ==================== 认证状态 ====================
    const isLoggedIn = ref(false);
    const currentUser = ref(null);
    const authPage = ref('login'); // login | register | forgot

    const loginForm = reactive({ username: '', password: '' });
    const registerForm = reactive({ username: '', password: '', confirmPassword: '', securityQ: '', securityA: '' });
    const forgotForm = reactive({ username: '', securityQ: '', securityA: '', newPassword: '', step: 1 });

    // 检查是否已登录
    function checkAuth() {
      const user = AppStore.getCurrentUser();
      if (user) { isLoggedIn.value = true; currentUser.value = user; }
    }

    async function doLogin() {
      if (!loginForm.username || !loginForm.password) { showToast('请输入用户名和密码', 'warning'); return; }
      try {
        const res = await AppStore.login(loginForm.username, loginForm.password);
        if (res.ok) {
          currentUser.value = res.user;
          isLoggedIn.value = true;
          showToast(res.msg);
          loginForm.username = ''; loginForm.password = '';
          // 登录成功后加载所有数据
          await loadAllData();
        } else {
          showToast(res.msg, 'error');
        }
      } catch (e) {
        showToast('登录请求失败，请检查网络', 'error');
      }
    }

    async function doRegister() {
      if (registerForm.password !== registerForm.confirmPassword) { showToast('两次密码输入不一致', 'error'); return; }
      try {
        const res = await AppStore.register(registerForm.username, registerForm.password, registerForm.securityQ, registerForm.securityA);
        if (res.ok) {
          showToast(res.msg + '，请登录');
          authPage.value = 'login';
          Object.assign(registerForm, { username: '', password: '', confirmPassword: '', securityQ: '', securityA: '' });
        } else {
          showToast(res.msg, 'error');
        }
      } catch (e) {
        showToast('注册请求失败，请检查网络', 'error');
      }
    }

    async function doFindUser() {
      if (!forgotForm.username) { showToast('请输入用户名', 'warning'); return; }
      try {
        const res = await AppStore.findUser(forgotForm.username);
        if (res.ok) {
          forgotForm.securityQ = res.securityQ;
          forgotForm.step = 2;
        } else {
          showToast(res.msg, 'error');
        }
      } catch (e) {
        showToast('查找用户失败，请检查网络', 'error');
      }
    }

    async function doResetPassword() {
      if (!forgotForm.securityA) { showToast('请回答安全问题', 'warning'); return; }
      if (!forgotForm.newPassword) { showToast('请输入新密码', 'warning'); return; }
      try {
        const res = await AppStore.resetPassword(forgotForm.username, forgotForm.securityA, forgotForm.newPassword);
        if (res.ok) {
          showToast(res.msg);
          authPage.value = 'login';
          Object.assign(forgotForm, { username: '', securityQ: '', securityA: '', newPassword: '', step: 1 });
        } else {
          showToast(res.msg, 'error');
        }
      } catch (e) {
        showToast('密码重置失败，请检查网络', 'error');
      }
    }

    async function doLogout() {
      await AppStore.logout();
      isLoggedIn.value = false;
      currentUser.value = null;
      activeModule.value = 'dashboard';
    }

    function switchAuthPage(page) {
      authPage.value = page;
      Object.assign(loginForm, { username: '', password: '' });
      Object.assign(registerForm, { username: '', password: '', confirmPassword: '', securityQ: '', securityA: '' });
      Object.assign(forgotForm, { username: '', securityQ: '', securityA: '', newPassword: '', step: 1 });
    }

    // ==================== 全局状态 ====================
    const activeModule = ref('dashboard');
    const toasts = ref([]);

    // ==================== 通知系统 ====================
    function showToast(msg, type = 'success') {
      const id = Date.now();
      toasts.value.push({ id, msg, type });
      setTimeout(() => {
        toasts.value = toasts.value.filter(t => t.id !== id);
      }, 3000);
    }

    // ==================== 设备管理 ====================
    const equipments = ref([]);
    const eqSearch = ref('');
    const eqModalVisible = ref(false);
    const eqDeleteConfirm = ref(false);
    const eqDeleteTarget = ref(null);
    const eqIsEdit = ref(false);
    const eqForm = reactive({
      equipmentId: null, equipmentname: '', manufacturer: '', brand: '',
      spec_model: '', supplier: '', production_date: '', servicelife: '',
      depreciationmethod: '直线法', Location: '', techParams: '', spareParts: ''
    });
    const eqCurrentPage = ref(1);
    const eqPageSize = 8;

    const filteredEquipments = computed(() => {
      const kw = eqSearch.value.trim().toLowerCase();
      if (!kw) return equipments.value;
      return equipments.value.filter(e =>
        (e.equipmentname || '').toLowerCase().includes(kw) ||
        String(e.equipmentId).includes(kw) ||
        (e.manufacturer || '').toLowerCase().includes(kw) ||
        (e.Location || '').toLowerCase().includes(kw) ||
        (e.brand || '').toLowerCase().includes(kw)
      );
    });

    const pagedEquipments = computed(() => {
      const start = (eqCurrentPage.value - 1) * eqPageSize;
      return filteredEquipments.value.slice(start, start + eqPageSize);
    });

    const eqTotalPages = computed(() => Math.ceil(filteredEquipments.value.length / eqPageSize) || 1);

    async function loadEquipments() { equipments.value = await AppStore.getEquipments(); }
    function openEqAdd() {
      eqIsEdit.value = false;
      Object.assign(eqForm, { equipmentId: null, equipmentname: '', manufacturer: '', brand: '', spec_model: '', supplier: '', production_date: '', servicelife: '', depreciationmethod: '直线法', Location: '', techParams: '', spareParts: '' });
      eqModalVisible.value = true;
    }
    function openEqEdit(eq) {
      eqIsEdit.value = true;
      Object.assign(eqForm, { ...eq });
      eqModalVisible.value = true;
    }
    async function saveEquipment() {
      if (!eqForm.equipmentname) { showToast('请输入设备名称', 'error'); return; }
      try {
        if (eqIsEdit.value) {
          await AppStore.updateEquipment({ ...eqForm });
        } else {
          await AppStore.addEquipment({ ...eqForm });
        }
        eqModalVisible.value = false;
        await loadEquipments();
        showToast(eqIsEdit.value ? '设备信息修改成功' : '设备注册成功');
      } catch (e) {
        showToast('操作失败: ' + (e.message || '网络错误'), 'error');
      }
    }
    function confirmDeleteEq(eq) { eqDeleteTarget.value = eq; eqDeleteConfirm.value = true; }
    async function doDeleteEq() {
      await AppStore.deleteEquipment(eqDeleteTarget.value.id);
      eqDeleteConfirm.value = false;
      showToast('设备已删除');
      await loadEquipments();
    }

    // ==================== 物料管理 ====================
    const parts = ref([]);
    const partSearch = ref('');
    const partModalVisible = ref(false);
    const partDeleteConfirm = ref(false);
    const partDeleteTarget = ref(null);
    const partIsEdit = ref(false);
    const partForm = reactive({
      MaterialId: null, MaterialName: '', specModel: '', Supplier: '',
      stockQuantity: '', stockQuantity_unit: '件', categoryId: '', version: '1.0'
    });
    const partCurrentPage = ref(1);
    const partPageSize = 8;
    const selectedCategory = ref('');       // 选中的分类 xDM-F id
    const categories = ref([]);             // 分类树（从 xDM-F 加载）
    const partCategoryMap = ref({});        // 物料→分类关系映射 { partXdmfId: categoryXdmfId }

    const filteredParts = computed(() => {
      let list = parts.value;
      const kw = partSearch.value.trim().toLowerCase();
      if (kw) {
        list = list.filter(p =>
          (p.MaterialName || '').toLowerCase().includes(kw) ||
          String(p.MaterialId).includes(kw) ||
          (p.specModel || '').toLowerCase().includes(kw)
        );
      }
      if (selectedCategory.value) {
        // 收集选中分类及其所有后代分类的 id 集合
        const catIds = new Set();
        function collectIds(nodes) {
          for (const n of nodes) {
            catIds.add(String(n.id));
            if (n.children && n.children.length) collectIds(n.children);
          }
        }
        // 在分类树中找目标节点
        function findNode(nodes, id) {
          for (const n of nodes) {
            if (String(n.id) === String(id)) return n;
            if (n.children && n.children.length) {
              const found = findNode(n.children, id);
              if (found) return found;
            }
          }
          return null;
        }
        const targetNode = findNode(categories.value, selectedCategory.value);
        if (targetNode) {
          catIds.add(String(targetNode.id));
          if (targetNode.children && targetNode.children.length) collectIds(targetNode.children);
        } else {
          catIds.add(String(selectedCategory.value));
        }
        const pcMap = partCategoryMap.value;
        list = list.filter(p => catIds.has(String(pcMap[String(p.id)])));
      }
      return list;
    });

    const pagedParts = computed(() => {
      const start = (partCurrentPage.value - 1) * partPageSize;
      return filteredParts.value.slice(start, start + partPageSize);
    });

    const partTotalPages = computed(() => Math.ceil(filteredParts.value.length / partPageSize) || 1);

    async function loadParts() { parts.value = await AppStore.getParts(); }
    async function loadCategories() {
      categories.value = await AppStore.getCategories();
      partCategoryMap.value = await AppStore.getPartCategoryRelations();
    }
    function openPartAdd() {
      partIsEdit.value = false;
      // 预选当前选中的分类
      Object.assign(partForm, { MaterialId: null, MaterialName: '', specModel: '', Supplier: '', stockQuantity: '', stockQuantity_unit: '件', categoryId: selectedCategory.value || '', version: '1.0' });
      partModalVisible.value = true;
    }
    function openPartEdit(p) {
      partIsEdit.value = true;
      const catId = partCategoryMap.value[String(p.id)] || '';
      Object.assign(partForm, { ...p, categoryId: catId });
      partModalVisible.value = true;
    }
    async function savePart() {
      if (!partForm.MaterialName) { showToast('请输入物料名称', 'error'); return; }
      try {
        const categoryId = partForm.categoryId || '';
        const partData = { ...partForm };
        delete partData.categoryId; // 分类不在 Part 实体上，通过关系实体管理
        let savedPart;
        if (partIsEdit.value) {
          savedPart = await AppStore.updatePart(partData);
        } else {
          savedPart = await AppStore.addPart(partData);
        }
        // 设置物料分类关系
        const partId = savedPart?.id || partForm.id;
        if (partId) {
          if (categoryId) {
            try { await AppStore.linkPartToCategory(String(partId), categoryId); } catch (e) { console.warn('设置分类关系失败:', e); }
          } else {
            try { await AppStore.unlinkPartFromCategory(String(partId)); } catch (e) { /* 忽略 */ }
          }
        }
        partModalVisible.value = false;
        await loadParts();
        await loadCategories(); // 刷新分类关系映射
        showToast(partIsEdit.value ? '物料信息修改成功' : '物料创建成功');
      } catch (e) {
        showToast('操作失败: ' + (e.message || '网络错误'), 'error');
      }
    }
    function confirmDeletePart(p) { partDeleteTarget.value = p; partDeleteConfirm.value = true; }
    async function doDeletePart() {
      try {
        await AppStore.deletePart(partDeleteTarget.value.id);
        partDeleteConfirm.value = false;
        showToast('物料已删除');
        await loadParts();
        await loadBomLinks();
      } catch (e) {
        partDeleteConfirm.value = false;
        showToast('删除失败: ' + (e.message || e));
      }
    }
    function selectCategory(catId) {
      selectedCategory.value = (selectedCategory.value === catId) ? '' : catId;
      partCurrentPage.value = 1;
    }

    // ==================== 分类管理 ====================
    const catModalVisible = ref(false);
    const catForm = reactive({ parentId: null, parentName: '', name: '' });
    const catDeleteConfirm = ref(false);
    const catDeleteTarget = ref(null); // { id, name }

    // 展平分类树用于下拉选择
    const flatCategoryList = computed(() => {
      return AppStore.flattenCategories(categories.value, '');
    });

    // 根据分类 id 获取分类名称
    function getCategoryName(catId) {
      if (!catId) return '';
      const flat = flatCategoryList.value;
      const found = flat.find(f => String(f.id) === String(catId));
      return found ? found.path : '';
    }

    function openCatAdd(parentId, parentName) {
      catForm.parentId = parentId || null;
      catForm.parentName = parentName || '';
      catForm.name = '';
      catModalVisible.value = true;
    }
    async function saveCat() {
      if (!catForm.name.trim()) { showToast('请输入分类名称', 'error'); return; }
      try {
        await AppStore.addCategory(catForm.name.trim(), catForm.parentId);
        catModalVisible.value = false;
        await loadCategories();
        showToast('分类添加成功');
      } catch (e) {
        showToast('分类创建失败: ' + (e.message || '网络错误'), 'error');
      }
    }
    function confirmDeleteCat(catId, catName) {
      catDeleteTarget.value = { id: catId, name: catName };
      catDeleteConfirm.value = true;
    }
    async function doDeleteCat() {
      try {
        await AppStore.deleteCategory(catDeleteTarget.value.id);
        catDeleteConfirm.value = false;
        await loadCategories();
        showToast('分类已删除');
      } catch (e) {
        catDeleteConfirm.value = false;
        showToast('分类删除失败: ' + (e.message || '网络错误'), 'error');
      }
    }

    // ==================== BOM管理 ====================
    const bomLinks = ref([]);
    const bomModalVisible = ref(false);
    const bomForm = reactive({ parent_part_id: '', child_part_id: '', version: 1.0 });
    const bomViewVisible = ref(false);
    const bomViewPartId = ref(null);
    const bomDeleteConfirm = ref(false);
    const bomDeleteTarget = ref(null);
    const partTab = ref('list'); // list | bom

    async function loadBomLinks() { bomLinks.value = await AppStore.getBomLinks(); }

    function getPartName(id) {
      const p = parts.value.find(pp => String(pp.id) === String(id));
      return p ? p.MaterialName : '未知物料';
    }
    function openBomAdd() {
      Object.assign(bomForm, { parent_part_id: '', child_part_id: '', version: 1.0 });
      bomModalVisible.value = true;
    }
    async function saveBomLink() {
      if (!bomForm.parent_part_id || !bomForm.child_part_id) { showToast('请选择父件和子件', 'error'); return; }
      if (bomForm.parent_part_id === bomForm.child_part_id) { showToast('父件和子件不能相同', 'error'); return; }
      try {
        const childPart = parts.value.find(p => String(p.id) === String(bomForm.child_part_id));
        await AppStore.addBomLink({
          parent_part_id: bomForm.parent_part_id,
          child_part_id: bomForm.child_part_id,
          child_master_id: childPart ? childPart._masterId : bomForm.child_part_id,
          version: Number(bomForm.version)
        });
        bomModalVisible.value = false;
        await loadBomLinks();
        showToast('BOM关系创建成功');
      } catch (e) {
        showToast('操作失败: ' + (e.message || '网络错误'), 'error');
      }
    }
    function viewBom(partId) {
      bomViewPartId.value = partId;
      bomViewVisible.value = true;
    }
    function getBomChildren(partId) {
      return bomLinks.value.filter(b => String(b.parent_part_id) === String(partId)).map(b => {
        const p = parts.value.find(pp => String(pp.id) === String(b.child_part_id));
        return { ...b, childName: p ? p.MaterialName : '未知', childSpec: p ? p.specModel : '', childVersion: p ? p.version : '' };
      });
    }
    function confirmDeleteBom(b) { bomDeleteTarget.value = b; bomDeleteConfirm.value = true; }
    async function doDeleteBom() {
      await AppStore.deleteBomLink(bomDeleteTarget.value.id);
      bomDeleteConfirm.value = false;
      showToast('BOM关系已删除');
      await loadBomLinks();
    }

    // ==================== 工序管理 ====================
    const procedures = ref([]);
    const procSearch = ref('');
    const procModalVisible = ref(false);
    const procDeleteConfirm = ref(false);
    const procDeleteTarget = ref(null);
    const procIsEdit = ref(false);
    const procForm = reactive({
      ProcessId: null, ProcessName: '', processStep: '', Operator: '',
      StartTime: '', EndTime: '', Pro_Teq: '', equipmentIds: []
    });

    const filteredProcedures = computed(() => {
      const kw = procSearch.value.trim().toLowerCase();
      if (!kw) return procedures.value;
      return procedures.value.filter(p =>
        (p.ProcessName || '').toLowerCase().includes(kw) ||
        String(p.ProcessId).includes(kw)
      );
    });

    async function loadProcedures() { procedures.value = await AppStore.getProcedures(); }
    function openProcAdd() {
      procIsEdit.value = false;
      Object.assign(procForm, { ProcessId: null, ProcessName: '', processStep: '', Operator: '', StartTime: '', EndTime: '', Pro_Teq: '', equipmentIds: [] });
      procModalVisible.value = true;
    }
    function openProcEdit(p) {
      procIsEdit.value = true;
      Object.assign(procForm, { ...p, equipmentIds: [...(p.equipmentIds || [])] });
      procModalVisible.value = true;
    }
    async function saveProcedure() {
      if (!procForm.ProcessName) { showToast('请输入工序名称', 'error'); return; }
      try {
        if (procIsEdit.value) {
          await AppStore.updateProcedure({ ...procForm, equipmentIds: [...procForm.equipmentIds] });
        } else {
          await AppStore.addProcedure({ ...procForm, equipmentIds: [...procForm.equipmentIds] });
        }
        procModalVisible.value = false;
        await loadProcedures();
        showToast(procIsEdit.value ? '工序信息修改成功' : '工序创建成功');
      } catch (e) {
        showToast('操作失败: ' + (e.message || '网络错误'), 'error');
      }
    }
    function confirmDeleteProc(p) { procDeleteTarget.value = p; procDeleteConfirm.value = true; }
    async function doDeleteProc() {
      await AppStore.deleteProcedure(procDeleteTarget.value.id);
      procDeleteConfirm.value = false;
      showToast('工序已删除');
      await loadProcedures();
    }
    function getEqName(id) {
      const eq = equipments.value.find(e => String(e.id) === String(id));
      return eq ? eq.equipmentname : '未知设备';
    }
    function toggleEquipmentId(id) {
      const idx = procForm.equipmentIds.indexOf(id);
      if (idx > -1) {
        procForm.equipmentIds.splice(idx, 1);
      } else {
        procForm.equipmentIds.push(id);
      }
    }

    // ==================== 工艺路线管理 ====================
    const plans = ref([]);
    const planSearch = ref('');
    const planModalVisible = ref(false);
    const planDeleteConfirm = ref(false);
    const planDeleteTarget = ref(null);
    const planIsEdit = ref(false);
    const planDetailVisible = ref(false);
    const planDetailData = ref(null);
    const planForm = reactive({
      WorkingPlanId: null, WorkingPlanName: '', Operator: '', OperatorTime: '',
      EqUseStatus: '', version: '1.0', procedureIds: [], description: ''
    });

    const filteredPlans = computed(() => {
      const kw = planSearch.value.trim().toLowerCase();
      if (!kw) return plans.value;
      return plans.value.filter(p =>
        (p.WorkingPlanName || '').toLowerCase().includes(kw) ||
        String(p.WorkingPlanId).includes(kw)
      );
    });

    async function loadPlans() { plans.value = await AppStore.getPlans(); }
    function openPlanAdd() {
      planIsEdit.value = false;
      Object.assign(planForm, { WorkingPlanId: null, WorkingPlanName: '', Operator: '', OperatorTime: '', EqUseStatus: '', version: '1.0', procedureIds: [], description: '' });
      planModalVisible.value = true;
    }
    function openPlanEdit(p) {
      planIsEdit.value = true;
      Object.assign(planForm, { ...p, procedureIds: [...(p.procedureIds || [])] });
      planModalVisible.value = true;
    }
    async function savePlan() {
      if (!planForm.WorkingPlanName) { showToast('请输入工艺名称', 'error'); return; }
      try {
        if (planIsEdit.value) {
          await AppStore.updatePlan({ ...planForm, procedureIds: [...planForm.procedureIds] });
        } else {
          await AppStore.addPlan({ ...planForm, procedureIds: [...planForm.procedureIds] });
        }
        planModalVisible.value = false;
        await loadPlans();
        showToast(planIsEdit.value ? '工艺路线修改成功' : '工艺路线创建成功');
      } catch (e) {
        showToast('操作失败: ' + (e.message || '网络错误'), 'error');
      }
    }
    function confirmDeletePlan(p) { planDeleteTarget.value = p; planDeleteConfirm.value = true; }
    async function doDeletePlan() {
      await AppStore.deletePlan(planDeleteTarget.value.id);
      planDeleteConfirm.value = false;
      showToast('工艺路线已删除');
      await loadPlans();
    }
    function viewPlanDetail(p) {
      planDetailData.value = p;
      planDetailVisible.value = true;
    }
    function getProcName(id) {
      const p = procedures.value.find(pp => String(pp.id) === String(id));
      return p ? p.ProcessName : '未知工序';
    }
    function getProcDetail(id) {
      return procedures.value.find(pp => String(pp.id) === String(id)) || {};
    }
    function toggleProcedureId(id) {
      const idx = planForm.procedureIds.indexOf(id);
      if (idx > -1) {
        planForm.procedureIds.splice(idx, 1);
      } else {
        planForm.procedureIds.push(id);
      }
    }

    // ==================== 仪表盘统计 ====================
    const dashStats = computed(() => ({
      eqCount: equipments.value.length,
      partCount: parts.value.length,
      procCount: procedures.value.length,
      planCount: plans.value.length
    }));

    // 加载所有业务数据（登录后或初始化时调用）
    async function loadAllData() {
      try {
        await Promise.all([
          loadEquipments(),
          loadParts(),
          loadBomLinks(),
          loadProcedures(),
          loadPlans(),
          loadCategories()
        ]);
      } catch (e) {
        console.warn('数据加载失败:', e);
      }
    }

    // ==================== 生命周期 ====================
    onMounted(async () => {
      checkAuth();
      if (isLoggedIn.value) {
        await loadAllData();
      }
    });

    // 切换模块时重置搜索和分页
    watch(activeModule, () => {
      eqSearch.value = '';
      partSearch.value = '';
      procSearch.value = '';
      planSearch.value = '';
      eqCurrentPage.value = 1;
      partCurrentPage.value = 1;
      selectedCategory.value = '';
      partTab.value = 'list';
    });

    // 监听 Token 过期事件，自动退出登录
    window.addEventListener('auth:expired', () => {
      isLoggedIn.value = false;
      currentUser.value = null;
      showToast('登录已过期，请重新登录', 'warning');
    });

    return {
      // 认证
      isLoggedIn, currentUser, authPage,
      loginForm, registerForm, forgotForm,
      doLogin, doRegister, doFindUser, doResetPassword, doLogout, switchAuthPage,
      activeModule, toasts, showToast,
      // 设备
      equipments, eqSearch, eqModalVisible, eqDeleteConfirm, eqDeleteTarget,
      eqIsEdit, eqForm, eqCurrentPage, eqPageSize, eqTotalPages,
      filteredEquipments, pagedEquipments,
      loadEquipments, openEqAdd, openEqEdit, saveEquipment, confirmDeleteEq, doDeleteEq,
      // 物料
      parts, partSearch, partModalVisible, partDeleteConfirm, partDeleteTarget,
      partIsEdit, partForm, partCurrentPage, partPageSize, partTotalPages,
      filteredParts, pagedParts, selectedCategory, categories,
      loadParts, openPartAdd, openPartEdit, savePart, confirmDeletePart, doDeletePart, selectCategory,
      // 分类管理
      catModalVisible, catForm, catDeleteConfirm, catDeleteTarget, flatCategoryList,
      openCatAdd, saveCat, confirmDeleteCat, doDeleteCat, getCategoryName, partCategoryMap,
      // BOM
      bomLinks, bomModalVisible, bomForm, bomViewVisible, bomViewPartId,
      bomDeleteConfirm, bomDeleteTarget, partTab,
      loadBomLinks, getPartName, openBomAdd, saveBomLink, viewBom, getBomChildren,
      confirmDeleteBom, doDeleteBom,
      // 工序
      procedures, procSearch, procModalVisible, procDeleteConfirm, procDeleteTarget,
      procIsEdit, procForm, filteredProcedures,
      loadProcedures, openProcAdd, openProcEdit, saveProcedure, confirmDeleteProc, doDeleteProc,
      getEqName, toggleEquipmentId,
      // 工艺路线
      plans, planSearch, planModalVisible, planDeleteConfirm, planDeleteTarget,
      planIsEdit, planForm, filteredPlans,
      planDetailVisible, planDetailData,
      loadPlans, openPlanAdd, openPlanEdit, savePlan, confirmDeletePlan, doDeletePlan,
      viewPlanDetail, getProcName, getProcDetail, toggleProcedureId,
      // 仪表盘
      dashStats,
    };
  }
});

app.mount('#app');
