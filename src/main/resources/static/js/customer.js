/* ============================================================
   顾客端逻辑：浏览商品 -> 选规格 -> 购物车 -> 下单 -> 支付 -> 看订单
   ============================================================ */
let me = null;
let categories = [];
let specs = [];        // [{ id, code, name, options: [...] }]
let products = [];
let productPage = 1;
const PAGE_SIZE = 8;
let categoryId = null; // null 表示全部分类
let keyword = '';

let orderPage = 1;
let orderStatus = '';

let cart = [];         // 购物车存在浏览器 localStorage 里，刷新不丢
let specState = null;  // 当前正在选规格的商品

const STATUS_TABS = [
    ['', '全部'],
    ['UNPAID', '待支付'],
    ['PAID', '已支付'],
    ['MAKING', '制作中'],
    ['DONE', '已完成'],
    ['CANCELLED', '已取消']
];

function cartKey() {
    return 'coffee_cart_' + (me ? me.id : 'guest');
}

// ---------------- 初始化 ----------------
(async function init() {
    me = await requireRole('CUSTOMER');
    document.getElementById('user-name').textContent = me.nickname;

    loadCart();
    categories = await API.get('/api/categories');
    specs = await API.get('/api/specs');

    renderCategoryChips();
    renderStatusChips();
    renderCart();
    await loadProducts();
    await loadOrders();

    document.getElementById('btn-search').onclick = doSearch;
    document.getElementById('search').addEventListener('keydown', (e) => {
        if (e.key === 'Enter') {
            doSearch();
        }
    });
})().catch(e => console.error(e));

function doSearch() {
    keyword = document.getElementById('search').value.trim();
    productPage = 1;
    loadProducts();
}

function switchView(name) {
    document.querySelectorAll('.nav .tab').forEach(t => t.classList.toggle('active', t.dataset.view === name));
    document.getElementById('view-menu').style.display = name === 'menu' ? '' : 'none';
    document.getElementById('view-orders').style.display = name === 'orders' ? '' : 'none';
    if (name === 'orders') {
        loadOrders();
    }
}

// ---------------- 商品浏览 ----------------
function renderCategoryChips() {
    const box = document.getElementById('category-chips');
    const all = [['', '全部']].concat(categories.map(c => [String(c.id), c.name]));
    box.innerHTML = all.map(([id, name]) =>
        `<div class="chip ${String(categoryId || '') === id ? 'active' : ''}" onclick="pickCategory('${id}')">${esc(name)}</div>`
    ).join('');
}

function pickCategory(id) {
    categoryId = id ? Number(id) : null;
    productPage = 1;
    renderCategoryChips();
    loadProducts();
}

async function loadProducts() {
    let url = `/api/products?page=${productPage}&size=${PAGE_SIZE}`;
    if (categoryId) {
        url += `&categoryId=${categoryId}`;
    }
    if (keyword) {
        url += `&keyword=${encodeURIComponent(keyword)}`;
    }
    const data = await API.get(url);
    products = data.list;

    const grid = document.getElementById('product-grid');
    grid.innerHTML = products.length === 0
        ? '<div class="empty">没有找到商品，换个关键词试试</div>'
        : products.map(p => `
            <div class="card">
                <img src="${esc(p.imageUrl || '')}" alt="${esc(p.name)}">
                <div class="body">
                    <div class="name">${esc(p.name)}</div>
                    <div class="desc">${esc(p.description || '')}</div>
                    <div class="bottom">
                        <span class="price">${money(p.basePrice)}</span>
                        <button class="btn primary sm" onclick="openSpec(${p.id})">选规格</button>
                    </div>
                </div>
            </div>`).join('');

    document.getElementById('menu-total').textContent = `共 ${data.total} 个商品`;
    renderPager(document.getElementById('menu-pager'), data.total, productPage, PAGE_SIZE, (p) => {
        productPage = p;
        loadProducts();
    });
}

// ---------------- 选规格 ----------------
async function openSpec(productId) {
    let product = products.find(p => p.id === productId);
    if (!product) {
        product = await API.get('/api/products/' + productId);
    }
    // 每个规格组默认选中第一个选项
    const selected = {};
    specs.forEach(g => {
        if (g.options.length > 0) {
            selected[g.id] = g.options[0].id;
        }
    });
    specState = { product, selected, qty: 1 };
    renderSpecModal();
}

function selectedOption(group) {
    return group.options.find(o => o.id === specState.selected[group.id]);
}

function unitPrice() {
    let price = Number(specState.product.basePrice);
    specs.forEach(g => {
        const o = selectedOption(g);
        if (o) {
            price += Number(o.extraPrice || 0);
        }
    });
    return price;
}

function renderSpecModal() {
    const p = specState.product;
    const html = `
        <h3>${esc(p.name)}</h3>
        <div class="muted" style="margin-bottom:14px">${esc(p.description || '')}</div>
        ${specs.map(g => `
            <div class="spec-group">
                <div class="spec-title">${esc(g.name)}</div>
                <div class="spec-options">
                    ${g.options.map(o => `
                        <div class="spec-option ${specState.selected[g.id] === o.id ? 'active' : ''}"
                             onclick="pickSpec(${g.id}, ${o.id})">
                            ${esc(o.label)}${Number(o.extraPrice) > 0 ? `<span class="plus"> +¥${money(o.extraPrice)}</span>` : ''}
                        </div>`).join('')}
                </div>
            </div>`).join('')}
        <div class="row" style="margin-top:8px">
            <span class="muted">数量</span>
            <button class="btn sm" onclick="changeSpecQty(-1)">-</button>
            <b id="spec-qty" style="min-width:20px;text-align:center">${specState.qty}</b>
            <button class="btn sm" onclick="changeSpecQty(1)">+</button>
            <span class="spacer"></span>
            <span>单价 <span class="price">${money(unitPrice())}</span></span>
        </div>
        <div class="modal-footer">
            <button class="btn" onclick="closeModal('spec-modal')">取消</button>
            <button class="btn primary" onclick="addToCart()">加入购物车</button>
        </div>`;
    document.getElementById('spec-body').innerHTML = html;
    openModal('spec-modal');
}

function pickSpec(groupId, optionId) {
    specState.selected[groupId] = optionId;
    renderSpecModal();
}

function changeSpecQty(delta) {
    specState.qty = Math.min(99, Math.max(1, specState.qty + delta));
    document.getElementById('spec-qty').textContent = specState.qty;
}

// ---------------- 购物车 ----------------
function addToCart() {
    const p = specState.product;
    const ids = [];
    const labels = [];
    specs.forEach(g => {
        const o = selectedOption(g);
        if (o) {
            ids.push(o.id);
            labels.push(o.label);
        }
    });
    // 同一商品 + 同一套规格 视为同一行，数量叠加
    const key = p.id + ':' + ids.slice().sort((a, b) => a - b).join(',');
    const exist = cart.find(it => it.key === key);
    if (exist) {
        exist.quantity = Math.min(99, exist.quantity + specState.qty);
    } else {
        cart.push({
            key,
            productId: p.id,
            name: p.name,
            imageUrl: p.imageUrl,
            specText: labels.join(' / '),
            specOptionIds: ids,
            unitPrice: unitPrice(),
            quantity: specState.qty
        });
    }
    saveCart();
    renderCart();
    closeModal('spec-modal');
    toast('已加入购物车');
}

function loadCart() {
    try {
        cart = JSON.parse(localStorage.getItem(cartKey()) || '[]');
    } catch (e) {
        cart = [];
    }
}

function saveCart() {
    localStorage.setItem(cartKey(), JSON.stringify(cart));
}

function cartTotal() {
    return cart.reduce((sum, it) => sum + Number(it.unitPrice) * it.quantity, 0);
}

function cartCount() {
    return cart.reduce((sum, it) => sum + it.quantity, 0);
}

function renderCart() {
    document.getElementById('cart-count').textContent = cartCount();
    document.getElementById('cart-total').textContent = '¥' + money(cartTotal());
}

function clearCart() {
    if (!cart.length) {
        return;
    }
    if (!confirm('确定清空购物车吗？')) {
        return;
    }
    cart = [];
    saveCart();
    renderCart();
    if (document.getElementById('cart-modal').classList.contains('hidden') === false) {
        openCart();
    }
}

function cartQty(index, delta) {
    const it = cart[index];
    it.quantity = Math.min(99, Math.max(1, it.quantity + delta));
    saveCart();
    renderCart();
    openCart();
}

function cartRemove(index) {
    cart.splice(index, 1);
    saveCart();
    renderCart();
    openCart();
}

function openCart() {
    const html = `
        <h3>购物车</h3>
        ${cart.length === 0 ? '<div class="empty">购物车还是空的，先去挑几杯吧</div>' : cart.map((it, i) => `
            <div class="row" style="border-bottom:1px solid var(--border);padding:9px 0">
                <div style="flex:1">
                    <div><b>${esc(it.name)}</b></div>
                    <div class="muted" style="font-size:12px">${esc(it.specText)}</div>
                </div>
                <span class="price">${money(it.unitPrice)}</span>
                <button class="btn sm" onclick="cartQty(${i}, -1)">-</button>
                <span style="min-width:18px;text-align:center">${it.quantity}</span>
                <button class="btn sm" onclick="cartQty(${i}, 1)">+</button>
                <button class="btn sm danger" onclick="cartRemove(${i})">删除</button>
            </div>`).join('')}
        <div class="field" style="margin-top:14px">
            <label>备注（选填）</label>
            <textarea id="order-remark" rows="2" placeholder="例如：少冰、打包、两杯分开装"></textarea>
        </div>
        <div class="row" style="justify-content:flex-end;font-size:15px">
            合计 <span class="price" style="font-size:18px">${money(cartTotal())}</span>
        </div>
        <div class="modal-footer">
            <button class="btn" onclick="closeModal('cart-modal')">继续点单</button>
            <button class="btn primary" onclick="submitOrder()" ${cart.length === 0 ? 'disabled' : ''}>提交订单</button>
        </div>`;
    document.getElementById('cart-body').innerHTML = html;
    openModal('cart-modal');
}

// ---------------- 下单 + 模拟支付 ----------------
async function submitOrder() {
    if (!cart.length) {
        toast('购物车是空的', true);
        return;
    }
    const remarkEl = document.getElementById('order-remark');
    const remark = remarkEl ? remarkEl.value.trim() : '';
    const body = {
        remark,
        items: cart.map(it => ({
            productId: it.productId,
            quantity: it.quantity,
            specOptionIds: it.specOptionIds
        }))
    };
    try {
        const order = await API.post('/api/orders', body);
        cart = [];
        saveCart();
        renderCart();
        closeModal('cart-modal');
        showPay(order);
    } catch (e) {
        toast(e.message, true);
    }
}

function showPay(order) {
    document.getElementById('pay-body').innerHTML = `
        <h3>订单提交成功</h3>
        <p class="muted" style="margin-top:-6px">订单号 ${esc(order.orderNo)}，状态为待支付</p>
        <div class="row" style="justify-content:space-between;margin:18px 0;font-size:16px">
            <span>应付金额</span><span class="price">${money(order.totalAmount)}</span>
        </div>
        <div class="hint" style="margin-top:0">这是模拟支付，不接真实支付接口，点一下就算付好了。</div>
        <div class="modal-footer">
            <button class="btn" onclick="closeModal('pay-modal')">稍后支付</button>
            <button class="btn primary" onclick="doPay(${order.id})">模拟支付</button>
        </div>`;
    openModal('pay-modal');
}

async function doPay(orderId) {
    try {
        const paid = await API.post(`/api/orders/${orderId}/pay`);
        document.getElementById('pay-body').innerHTML = `
            <h3>支付成功 🎉</h3>
            <p class="muted">凭下面的取餐号到店取餐</p>
            <div style="text-align:center;margin:16px 0 18px">
                <div class="muted" style="font-size:12px">取餐号</div>
                <div class="pickup-no" style="font-size:46px">${esc(paid.pickupNo)}</div>
            </div>
            <div class="row" style="justify-content:space-between">
                <span class="muted">订单金额</span>
                <span class="price">${money(paid.totalAmount)}</span>
            </div>
            <div class="modal-footer">
                <button class="btn primary" onclick="afterPay()">查看我的订单</button>
            </div>`;
    } catch (e) {
        toast(e.message, true);
    }
}

function afterPay() {
    closeModal('pay-modal');
    orderPage = 1;
    orderStatus = '';
    renderStatusChips();
    switchView('orders');
}

// ---------------- 我的订单 ----------------
function renderStatusChips() {
    const box = document.getElementById('status-chips');
    box.innerHTML = STATUS_TABS.map(([v, label]) =>
        `<div class="chip ${orderStatus === v ? 'active' : ''}" onclick="pickStatus('${v}')">${label}</div>`
    ).join('');
}

function pickStatus(status) {
    orderStatus = status;
    orderPage = 1;
    renderStatusChips();
    loadOrders();
}

async function loadOrders() {
    let url = `/api/orders?page=${orderPage}&size=5`;
    if (orderStatus) {
        url += `&status=${orderStatus}`;
    }
    const data = await API.get(url);
    const box = document.getElementById('order-list');
    box.innerHTML = data.list.length === 0
        ? '<div class="empty">还没有订单，去点一杯吧</div>'
        : data.list.map(orderCard).join('');
    renderPager(document.getElementById('order-pager'), data.total, orderPage, 5, (p) => {
        orderPage = p;
        loadOrders();
    });
}

function orderCard(o) {
    const itemRows = (o.items || []).map(it => `
        <div class="order-item-row">
            <span>${esc(it.productName)} <span class="muted">${esc(it.specText || '')}</span></span>
            <span>¥${money(it.unitPrice)} × ${it.quantity}</span>
        </div>`).join('');

    const actions = [];
    if (o.status === 'UNPAID') {
        actions.push(`<button class="btn sm primary" onclick="payLater(${o.id})">去支付</button>`);
        actions.push(`<button class="btn sm" onclick="cancelOrder(${o.id})">取消订单</button>`);
    }
    if (o.status === 'PAID' && !o.cancelRequest) {
        actions.push(`<button class="btn sm" onclick="applyCancel(${o.id})">申请取消</button>`);
    }
    if (o.status === 'PAID' && o.cancelRequest) {
        actions.push('<span class="badge request">已申请取消，等店员确认</span>');
    }
    actions.push(`<button class="btn sm" onclick="showDetail(${o.id})">详情</button>`);

    return `
        <div class="order-card">
            <div class="order-head">
                <span class="order-no">${esc(o.orderNo)}</span>
                ${statusBadge(o.status)}
                <span class="spacer"></span>
                <span class="muted">${fmtTime(o.createdAt)}</span>
            </div>
            ${o.pickupNo ? `<div class="muted" style="margin-top:6px">取餐号 <b style="color:var(--brown);font-size:15px">${esc(o.pickupNo)}</b></div>` : ''}
            <div class="order-items">${itemRows}</div>
            <div class="order-foot">
                <span>合计 <span class="price">${money(o.totalAmount)}</span></span>
                ${o.remark ? `<span class="muted">备注：${esc(o.remark)}</span>` : ''}
                <div class="actions">${actions.join('')}</div>
            </div>
        </div>`;
}

async function payLater(orderId) {
    const order = await API.get('/api/orders/' + orderId);
    showPay(order);
}

async function cancelOrder(orderId) {
    if (!confirm('确定取消这个订单吗？')) {
        return;
    }
    try {
        await API.post(`/api/orders/${orderId}/cancel`);
        toast('订单已取消');
        loadOrders();
    } catch (e) {
        toast(e.message, true);
    }
}

async function applyCancel(orderId) {
    if (!confirm('已支付的订单需要店员确认才能取消，确定申请吗？')) {
        return;
    }
    try {
        await API.post(`/api/orders/${orderId}/cancel-request`);
        toast('已提交取消申请，等店员确认');
        loadOrders();
    } catch (e) {
        toast(e.message, true);
    }
}

async function showDetail(orderId) {
    const order = await API.get('/api/orders/' + orderId);
    document.getElementById('detail-body').innerHTML = orderDetailHtml(order) +
        `<div class="modal-footer"><button class="btn" onclick="closeModal('detail-modal')">关闭</button></div>`;
    openModal('detail-modal');
}

// ---------------- 修改个人资料 ----------------
function openProfile() {
    document.getElementById('profile-nickname').value = me.nickname;
    document.getElementById('profile-phone').value = me.phone || '';
    openModal('profile-modal');
}

async function saveProfile() {
    const nickname = document.getElementById('profile-nickname').value.trim();
    const phone = document.getElementById('profile-phone').value.trim();
    if (!nickname) {
        toast('昵称不能为空', true);
        return;
    }
    try {
        await API.put('/api/auth/profile', { nickname, phone });
        me.nickname = nickname;
        me.phone = phone;
        document.getElementById('user-name').textContent = nickname;
        closeModal('profile-modal');
        toast('资料已保存');
    } catch (e) {
        toast(e.message, true);
    }
}
