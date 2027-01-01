/* ============================================================
   管理端逻辑：商品管理、规格管理、账号管理、订单管理
   ============================================================ */
let me = null;
let categories = [];

let productPage = 1;
const PRODUCT_SIZE = 8;
let editingProductId = null;

let userPage = 1;
const USER_SIZE = 8;
let editingUserId = null;
let usersCache = [];

let orderPage = 1;
const ORDER_SIZE = 8;

// 小屏卡片复用表头文字，桌面仍显示原表格。
function labelRows(section) {
    document.querySelectorAll(section + ' table').forEach(table => {
        const titles = Array.from(table.querySelectorAll('th'), th => th.textContent);
        table.querySelectorAll('tbody tr').forEach(row => {
            Array.from(row.cells).forEach((cell, i) => {
                if (cell.colSpan === 1) cell.dataset.label = titles[i];
            });
        });
    });
}

// 查询慢时只渲染最后一次结果，防止旧请求覆盖新筛选条件。
const latestRequests = new Map();
async function loadList(path, url) {
    const request = API.get(url);
    latestRequests.set(path, request);
    try {
        const result = await request;
        return latestRequests.get(path) === request ? result : null;
    } catch (e) {
        if (latestRequests.get(path) === request) toast(e.message, true);
        return null;
    }
}

async function saveOnce(button, save) {
    if (button.disabled) return;
    button.disabled = true;
    try {
        await save();
    } finally {
        button.disabled = false;
    }
}

// ---------------- 初始化 ----------------
(async function init() {
    me = await requireRole('ADMIN');
    document.getElementById('user-name').textContent = me.nickname;
    categories = await API.get('/api/categories');

    const options = categories.map(c => `<option value="${c.id}">${esc(c.name)}</option>`).join('');
    document.getElementById('p-category').innerHTML = '<option value="">全部分类</option>' + options;
    document.getElementById('f-category').innerHTML = options;

    await loadProducts();
})().catch(e => console.error(e));

function switchView(name) {
    document.querySelectorAll('.nav .tab').forEach(t => t.classList.toggle('active', t.dataset.view === name));
    ['products', 'specs', 'users', 'orders'].forEach(v => {
        document.getElementById('view-' + v).style.display = v === name ? '' : 'none';
    });
    if (name === 'products') {
        loadProducts();
    } else if (name === 'specs') {
        loadSpecs();
    } else if (name === 'users') {
        loadUsers();
    } else if (name === 'orders') {
        loadOrders();
    }
}

// ==================== 商品管理 ====================
function searchProducts() {
    productPage = 1;
    loadProducts();
}

async function loadProducts() {
    const categoryId = document.getElementById('p-category').value;
    const keyword = document.getElementById('p-keyword').value.trim();
    const status = document.getElementById('p-status').value;

    let url = `/api/admin/products?page=${productPage}&size=${PRODUCT_SIZE}`;
    if (categoryId) {
        url += `&categoryId=${categoryId}`;
    }
    if (keyword) {
        url += `&keyword=${encodeURIComponent(keyword)}`;
    }
    if (status) {
        url += `&status=${status}`;
    }

    const data = await loadList('products', url);
    if (!data) return;
    const lastPage = Math.max(1, Math.ceil(data.total / PRODUCT_SIZE));
    if (productPage > lastPage) {
        productPage = lastPage;
        return loadProducts();
    }
    const rows = document.getElementById('product-rows');
    rows.innerHTML = data.list.map(p => `
        <tr>
            <td><img src="${esc(p.imageUrl || '')}" alt=""></td>
            <td>
                <b title="${esc(p.name)}">${esc(p.name)}</b>
                <div class="muted product-desc" title="${esc(p.description || '')}">${esc(p.description || '')}</div>
            </td>
            <td>${esc(p.categoryName || '')}</td>
            <td>¥${money(p.basePrice)}</td>
            <td>${p.status === 'ON'
        ? '<span class="badge DONE">上架中</span>'
        : '<span class="badge CANCELLED">已下架</span>'}</td>
            <td>${p.sort}</td>
            <td>
                <button class="btn sm" onclick="openProductForm(${p.id})">编辑</button>
                <button class="btn sm" onclick="toggleStatus(${p.id}, '${p.status}')">
                    ${p.status === 'ON' ? '下架' : '上架'}
                </button>
                <button class="btn sm danger" onclick="deleteProduct(${p.id})">删除</button>
            </td>
        </tr>`).join('') || '<tr><td colspan="7" class="empty">没有商品</td></tr>';

    labelRows('#view-products');
    renderPager(document.getElementById('product-pager'), data.total, productPage, PRODUCT_SIZE, (p) => {
        productPage = p;
        loadProducts();
    });
}

async function openProductForm(id) {
    editingProductId = id || null;
    const title = document.getElementById('product-modal-title');

    if (id) {
        let p;
        try {
            p = await API.get('/api/products/' + id);
        } catch (e) {
            toast(e.message, true);
            return;
        }
        title.textContent = '编辑商品：' + p.name;
        document.getElementById('f-name').value = p.name;
        document.getElementById('f-category').value = p.categoryId;
        document.getElementById('f-price').value = p.basePrice;
        document.getElementById('f-desc').value = p.description || '';
        document.getElementById('f-image').value = p.imageUrl || '';
        document.getElementById('f-sort').value = p.sort || 0;
    } else {
        title.textContent = '新增商品';
        document.getElementById('f-category').selectedIndex = 0;
        document.getElementById('f-name').value = '';
        document.getElementById('f-price').value = '';
        document.getElementById('f-desc').value = '';
        document.getElementById('f-image').value = '/img/p1.svg';
        document.getElementById('f-sort').value = 0;
    }
    openModal('product-modal');
}

async function saveProduct() {
    const price = document.getElementById('f-price');
    if (!price.value.trim() || !price.checkValidity()) {
        toast('请填写有效价格，不能为负数，最多两位小数', true);
        price.focus();
        return;
    }
    const body = {
        categoryId: Number(document.getElementById('f-category').value),
        name: document.getElementById('f-name').value.trim(),
        basePrice: Number(document.getElementById('f-price').value),
        description: document.getElementById('f-desc').value.trim(),
        imageUrl: document.getElementById('f-image').value.trim(),
        sort: Number(document.getElementById('f-sort').value || 0)
    };
    if (!body.name) {
        toast('商品名称不能为空', true);
        return;
    }
    try {
        if (editingProductId) {
            await API.put('/api/admin/products/' + editingProductId, body);
        } else {
            await API.post('/api/admin/products', body);
        }
        closeModal('product-modal');
        toast('保存成功，顾客端会在几秒内自动更新');
        loadProducts();
    } catch (e) {
        toast(e.message, true);
    }
}

async function toggleStatus(id, current) {
    const next = current === 'ON' ? 'OFF' : 'ON';
    try {
        await API.put(`/api/admin/products/${id}/status`, { status: next });
        toast(next === 'ON' ? '已上架' : '已下架');
        loadProducts();
    } catch (e) {
        toast(e.message, true);
    }
}

async function deleteProduct(id) {
    if (!confirm('有订单记录的商品请下架。未被引用的商品删除后不可恢复，确定删除吗？')) {
        return;
    }
    try {
        await API.del('/api/admin/products/' + id);
        toast('已删除');
        loadProducts();
    } catch (e) {
        toast(e.message, true);
    }
}

// ==================== 规格管理 ====================
async function loadSpecs() {
    const groups = await loadList('specs', '/api/admin/specs');
    if (!groups) return;
    document.getElementById('spec-groups').innerHTML = groups.map(g => `
        <div class="panel">
            <div class="row" style="margin-bottom:10px">
                <h2 style="margin:0;font-size:16px">${esc(g.name)}
                    <span class="muted" style="font-size:12px">（${esc(g.code)}）</span>
                </h2>
            </div>
            <div class="table-scroll" role="region" aria-label="规格选项" tabindex="0">
            <table>
                <thead>
                <tr>
                    <th>选项名称</th>
                    <th style="width:140px">加价（元）</th>
                    <th style="width:120px">状态</th>
                    <th style="width:90px">操作</th>
                </tr>
                </thead>
                <tbody>
                ${g.options.map(o => `
                    <tr>
                        <td><input id="opt-label-${o.id}" maxlength="50" value="${esc(o.label)}" style="width:150px"></td>
                        <td><input id="opt-price-${o.id}" type="number" step="0.01" min="0"
                                   value="${money(o.extraPrice)}" style="width:100px"></td>
                        <td>
                            <select id="opt-enabled-${o.id}">
                                <option value="1" ${o.enabled === 1 ? 'selected' : ''}>启用</option>
                                <option value="0" ${o.enabled === 0 ? 'selected' : ''}>停用</option>
                            </select>
                        </td>
                        <td><button class="btn sm primary" onclick="saveOnce(this, () => saveSpecOption(${o.id}))">保存</button></td>
                    </tr>`).join('')}
                <tr>
                    <td><input id="new-label-${g.id}" maxlength="50" placeholder="新选项名称，例如：超大杯" style="width:100%"></td>
                    <td><input id="new-price-${g.id}" type="number" step="0.01" min="0" value="0" style="width:100px"></td>
                    <td colspan="2">
                        <button class="btn sm" onclick="saveOnce(this, () => addSpecOption(${g.id}))">+ 新增选项</button>
                    </td>
                </tr>
                </tbody>
            </table>
            </div>
        </div>`).join('');
    labelRows('#view-specs');
}

async function saveSpecOption(id) {
    const body = {
        label: document.getElementById('opt-label-' + id).value.trim(),
        extraPrice: Number(document.getElementById('opt-price-' + id).value || 0),
        enabled: Number(document.getElementById('opt-enabled-' + id).value)
    };
    try {
        await API.put('/api/admin/spec-options/' + id, body);
        toast('规格已保存，顾客端会在几秒内自动更新');
        loadSpecs();
    } catch (e) {
        toast(e.message, true);
    }
}

async function addSpecOption(groupId) {
    const label = document.getElementById('new-label-' + groupId).value.trim();
    const price = Number(document.getElementById('new-price-' + groupId).value || 0);
    if (!label) {
        toast('请填写选项名称', true);
        return;
    }
    try {
        await API.post('/api/admin/spec-options', { groupId, label, extraPrice: price });
        toast('新增成功');
        loadSpecs();
    } catch (e) {
        toast(e.message, true);
    }
}

// ==================== 账号管理 ====================
function searchUsers() {
    userPage = 1;
    loadUsers();
}

async function loadUsers() {
    const keyword = document.getElementById('u-keyword').value.trim();
    const role = document.getElementById('u-role').value;
    let url = `/api/admin/users?page=${userPage}&size=${USER_SIZE}`;
    if (keyword) {
        url += `&keyword=${encodeURIComponent(keyword)}`;
    }
    if (role) {
        url += `&role=${role}`;
    }
    const data = await loadList('users', url);
    if (!data) return;
    usersCache = data.list;

    const roleBadge = r => {
        const cls = r === 'ADMIN' ? 'PAID' : (r === 'STAFF' ? 'MAKING' : 'DONE');
        return `<span class="badge ${cls}">${esc(ROLE_TEXT[r] || r)}</span>`;
    };

    function userActions(u) {
        if (u.id === me.id) {
            return '<span class="muted">当前登录账号</span>';
        }
        return `
            <button class="btn sm" onclick="openUserForm(${u.id})">编辑</button>
            <button class="btn sm" onclick="resetPassword(${u.id})">重置密码</button>
            <button class="btn sm ${u.enabled ? 'danger' : ''}"
                    onclick="changeUserEnabled(${u.id}, ${u.enabled ? 0 : 1})">
                ${u.enabled ? '停用' : '启用'}
            </button>
            <button class="btn sm danger" onclick="deleteUser(${u.id})">删除</button>`;
    }

    document.getElementById('user-rows').innerHTML = data.list.map(u => `
        <tr>
            <td>${u.id}</td>
            <td><b title="${esc(u.username)}">${esc(u.username)}</b></td>
            <td title="${esc(u.nickname)}">${esc(u.nickname)}</td>
            <td>${esc(u.phone || '-')}</td>
            <td>${roleBadge(u.role)}</td>
            <td><span class="badge ${u.enabled ? 'DONE' : 'CANCELLED'}">${u.enabled ? '启用' : '停用'}</span></td>
            <td>${fmtTime(u.createdAt)}</td>
            <td>${userActions(u)}</td>
        </tr>`).join('') || '<tr><td colspan="8" class="empty">没有账号</td></tr>';

    labelRows('#view-users');
    renderPager(document.getElementById('user-pager'), data.total, userPage, USER_SIZE, (p) => {
        userPage = p;
        loadUsers();
    });
}

function openUserForm(id) {
    editingUserId = id || null;
    const title = document.getElementById('user-modal-title');
    const pwdField = document.getElementById('g-password-field');

    if (id) {
        const u = usersCache.find(x => x.id === id);
        if (!u) {
            return;
        }
        title.textContent = '编辑账号：' + u.username;
        document.getElementById('g-username').value = u.username;
        document.getElementById('g-username').disabled = true;
        document.getElementById('g-nickname').value = u.nickname;
        document.getElementById('g-phone').value = u.phone || '';
        document.getElementById('g-role').value = u.role;
        pwdField.style.display = 'none';
    } else {
        title.textContent = '新增账号';
        document.getElementById('g-username').value = '';
        document.getElementById('g-username').disabled = false;
        document.getElementById('g-nickname').value = '';
        document.getElementById('g-phone').value = '';
        document.getElementById('g-role').value = 'STAFF';
        document.getElementById('g-password').value = '123456';
        pwdField.style.display = '';
    }
    openModal('user-modal');
}

async function saveUser() {
    const body = {
        username: document.getElementById('g-username').value.trim(),
        nickname: document.getElementById('g-nickname').value.trim(),
        phone: document.getElementById('g-phone').value.trim(),
        role: document.getElementById('g-role').value
    };
    if (!body.username || !body.nickname) {
        toast('账号和昵称都要填', true);
        return;
    }
    try {
        if (editingUserId) {
            await API.put('/api/admin/users/' + editingUserId, body);
        } else {
            body.password = document.getElementById('g-password').value;
            await API.post('/api/admin/users', body);
        }
        closeModal('user-modal');
        toast('保存成功');
        loadUsers();
    } catch (e) {
        toast(e.message, true);
    }
}

async function deleteUser(id) {
    if (!confirm('有订单的账号只会停用并保留历史订单；没有订单的账号将被永久删除。确定继续吗？')) {
        return;
    }
    try {
        const message = await API.del('/api/admin/users/' + id);
        toast(message || '操作成功');
        await loadUsers();
    } catch (e) {
        toast(e.message, true);
    }
}

async function resetPassword(id) {
    const pwd = prompt('输入新密码（至少 6 位）');
    if (!pwd) {
        return;
    }
    try {
        await API.put(`/api/admin/users/${id}/password`, { password: pwd });
        toast('密码已重置');
    } catch (e) {
        toast(e.message, true);
    }
}

async function changeUserEnabled(id, enabled) {
    const message = enabled
        ? '启用后该账号可以重新登录，确定启用吗？'
        : '有历史订单只能停用不能删。停用会使原登录失效，保留账号和全部订单。确定停用吗？';
    if (!confirm(message)) {
        return;
    }
    try {
        await API.put(`/api/admin/users/${id}/enabled`, { enabled });
        toast(enabled ? '账号已启用' : '账号已停用');
        await loadUsers();
    } catch (e) {
        toast(e.message, true);
    }
}

// ==================== 订单管理 ====================
function searchOrders() {
    orderPage = 1;
    loadOrders();
}

async function loadOrders() {
    const status = document.getElementById('o-status').value;
    const date = document.getElementById('o-date').value;
    const keyword = document.getElementById('o-keyword').value.trim();

    let url = `/api/admin/orders?page=${orderPage}&size=${ORDER_SIZE}`;
    if (status) {
        url += `&status=${status}`;
    }
    if (date) {
        url += `&date=${date}`;
    }
    if (keyword) {
        url += `&keyword=${encodeURIComponent(keyword)}`;
    }

    const data = await loadList('orders', url);
    if (!data) return;
    document.getElementById('order-rows').innerHTML = data.list.map(o => `
        <tr>
            <td>${esc(o.orderNo)}</td>
            <td>${esc(o.customerName || '-')}<div class="muted order-account" title="${esc(o.customerUsername || '')}">${esc(o.customerUsername || '')}</div></td>
            <td>¥${money(o.totalAmount)}</td>
            <td>${statusBadge(o.status)}</td>
            <td>${esc(o.pickupNo || '-')}</td>
            <td>${fmtTime(o.createdAt)}</td>
            <td><button class="btn sm" onclick="showOrderDetail(${o.id})">详情</button></td>
        </tr>`).join('') || '<tr><td colspan="7" class="empty">没有订单</td></tr>';

    labelRows('#view-orders');
    renderPager(document.getElementById('order-pager'), data.total, orderPage, ORDER_SIZE, (p) => {
        orderPage = p;
        loadOrders();
    });
}

async function showOrderDetail(id) {
    const order = await loadList('detail', '/api/admin/orders/' + id);
    if (!order) return;
    document.getElementById('detail-body').innerHTML = orderDetailHtml(order) +
        `<div class="modal-footer"><button class="btn" onclick="closeModal('detail-modal')">关闭</button></div>`;
    openModal('detail-modal');
}


// 三个查询区均可直接按回车查询。
for (const [id, search] of [['p-keyword', searchProducts], ['u-keyword', searchUsers], ['o-keyword', searchOrders]]) {
    document.getElementById(id).addEventListener('keydown', event => {
        if (event.key === 'Enter' && !event.isComposing) search();
    });
}
