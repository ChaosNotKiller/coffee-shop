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
let cartRemark = '';
let submitting = false;
let specState = null;  // 当前正在选规格的商品

// 自动刷新相关状态
let currentView = 'menu';
let catalogSignature = '';
let catalogBusy = false;
let catalogAgain = false;
let ordersBusy = false;
let ordersAgain = false;
let orderSignature = '';
let detailOrderId = null;
let detailSignature = '';
let pollTimer = null;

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
    // 首页请求可能还没结束，先接住搜索按钮与回车事件。
    document.getElementById('btn-search').onclick = doSearch;
    document.getElementById('search').addEventListener('keydown', event => {
        if (event.key === 'Enter' && !event.isComposing) doSearch();
    });
    me = await requireRole('CUSTOMER');
    document.getElementById('user-name').textContent = me.nickname;

    loadCart();
    renderCategoryChips();
    renderStatusChips();
    renderCart();
    await loadProducts(false);
    await loadOrders();

    // 顾客端每 5 秒自动同步订单状态和商品目录（与店员端刷新频率一致）
    pollTimer = setInterval(() => {
        if (document.hidden) {
            return;
        }
        refreshCurrentView();
    }, 5000);
    document.addEventListener('visibilitychange', () => {
        if (!document.hidden) {
            refreshCurrentView();
        }
    });
})().catch(e => console.error(e));

function refreshCurrentView() {
    if (currentView === 'orders') {
        loadOrders().catch(e => console.error(e));
    } else {
        loadProducts(true).catch(e => console.error(e));
    }
}

function doSearch() {
    keyword = document.getElementById('search').value.trim();
    productPage = 1;
    if (me) loadProducts();
}

function switchView(name) {
    currentView = name;
    document.querySelectorAll('.nav .tab').forEach(t => t.classList.toggle('active', t.dataset.view === name));
    document.getElementById('view-menu').style.display = name === 'menu' ? '' : 'none';
    document.getElementById('view-orders').style.display = name === 'orders' ? '' : 'none';
    if (name === 'orders') {
        loadOrders();
    } else {
        loadProducts(true);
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

function productListUrl() {
    let url = `/api/products?page=${productPage}&size=${PAGE_SIZE}`;
    if (categoryId) {
        url += `&categoryId=${categoryId}`;
    }
    if (keyword) {
        url += `&keyword=${encodeURIComponent(keyword)}`;
    }
    return url;
}

async function loadProducts(notify = true) {
    if (catalogBusy) {
        catalogAgain = true;
        return;
    }
    catalogBusy = true;
    try {
        do {
            catalogAgain = false;
            const [cats, sp] = await Promise.all([
                API.get('/api/categories?onSale=true'),
                API.get('/api/specs')
            ]);
            if (categoryId && !cats.some(c => c.id === categoryId)) {
                categoryId = null;
                productPage = 1;
            }
            let data = await API.get(productListUrl());
            // 商品被删除/下架后当前页可能越界，回到最后一页
            if (data.list.length === 0 && data.total > 0 && productPage > 1) {
                productPage = Math.max(1, Math.ceil(data.total / PAGE_SIZE));
                data = await API.get(productListUrl());
            }
            const sig = JSON.stringify({ cats, sp, data });
            if (sig === catalogSignature) {
                continue;
            }
            catalogSignature = sig;
            categories = cats;
            specs = sp;
            products = data.list;

            renderCategoryChips();
            renderProductGrid(data);
            await syncOpenSpecModal();
            if (!submitting) await reconcileCart(notify);
        } while (catalogAgain);
    } catch (e) {
        // 未同步成功时保留本地购物车，下次轮询重新尝试。
        catalogSignature = '';
        toast(e.message, true);
    } finally {
        catalogBusy = false;
    }
}

function renderProductGrid(data) {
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
    try {
        // 实时取最新商品和规格，避免弹窗里用到管理员修改前的价格/选项
        const [product, freshSpecs] = await Promise.all([
            API.get('/api/products/' + productId),
            API.get('/api/specs')
        ]);
        if (!product || product.status !== 'ON') {
            toast('该商品已下架', true);
            loadProducts();
            return;
        }
        specs = freshSpecs;
        // 每个规格组默认选中第一个选项
        const selected = {};
        specs.forEach(g => {
            if (g.options.length > 0) {
                selected[g.id] = g.options[0].id;
            }
        });
        specState = { product, selected, qty: 1 };
        renderSpecModal();
    } catch (e) {
        toast(e.message, true);
        loadProducts();
    }
}

/** 规格弹窗打开时，管理员改了商品/规格就同步弹窗内容 */
async function syncOpenSpecModal() {
    if (!specState || document.getElementById('spec-modal').classList.contains('hidden')) {
        return;
    }
    const current = specState;
    try {
        const p = await API.get('/api/products/' + current.product.id);
        if (specState !== current || document.getElementById('spec-modal').classList.contains('hidden')) {
            return;
        }
        if (!p || p.status !== 'ON') {
            closeModal('spec-modal');
            specState = null;
            toast('该商品已下架', true);
            return;
        }
        current.product = p;
        const changed = specs.some(group => !group.options.some(o => o.id === current.selected[group.id]));
        if (changed) {
            toast('原规格已变更，请重新选择缺少的规格', true);
        }
        renderSpecModal();
    } catch (e) {
        if (e.status === 400 && e.message === '商品不存在' && specState === current) {
            closeModal('spec-modal');
            specState = null;
        }
        toast(e.message, true);
    }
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
    if (submitting) {
        toast('订单提交中，请稍后再添加商品', true);
        return;
    }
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
    if (ids.length !== specs.length) {
        toast('请先选好每组规格', true);
        return;
    }
    try {
        mergeCartItems([{
            productId: p.id,
            name: p.name,
            imageUrl: p.imageUrl,
            specText: labels.join(' / '),
            specOptionIds: ids,
            unitPrice: unitPrice(),
            quantity: specState.qty
        }]);
        closeModal('spec-modal');
        toast('已加入购物车');
    } catch (e) {
        toast(e.message, true);
    }
}

// 普通点单和 AI 草稿共用。同款同规格合并，先在副本里校验整批，再一次写入。
function cartItemKey(item) {
    return item.productId + ':' + [...item.specOptionIds].sort((a, b) => a - b).join(',');
}

function mergeCartItems(items, remark = '') {
    if (submitting) throw new Error('订单提交中，请稍后再加购');
    const next = cart.map(item => ({ ...item }));
    for (const item of items) {
        const key = cartItemKey(item);
        const existing = next.find(it => it.key === key);
        const quantity = item.quantity + (existing ? existing.quantity : 0);
        if (!Number.isInteger(quantity) || quantity < 1 || quantity > 99) {
            throw new Error('同款商品同一规格最多 99 杯，请调整数量后再试');
        }
        if (existing) {
            Object.assign(existing, item, { quantity });
        } else {
            if (next.length >= 20) throw new Error('购物车最多 20 种商品，请先结算或新开一单');
            next.push({ ...item, key });
        }
    }
    const combined = [cartRemark, remark].filter((text, i, list) => text && list.indexOf(text) === i).join('\n');
    if (combined.length > 255) throw new Error('合并备注超过 255 字，请精简备注或新开一单');
    cart = next;
    cartRemark = combined;
    saveCart();
    renderCart();
    if (!document.getElementById('cart-modal').classList.contains('hidden')) openCart();
}

// 只在顾客点击加购时执行。先核对登录人、在售商品和最新规格，不信任草稿里的显示价。
async function addAgentDraftToCart(draft) {
    if (!me || me.role !== 'CUSTOMER') throw new Error('请用顾客账号登录');
    if (!Array.isArray(draft.items) || !draft.items.length || draft.items.length > 20) {
        throw new Error('草稿明细无效，请重新生成');
    }
    const [user, groups] = await Promise.all([API.get('/api/auth/me'), API.get('/api/specs')]);
    if (user.id !== me.id || user.role !== 'CUSTOMER') throw new Error('登录账号已变化，请刷新页面');
    const items = await refreshCartItems(draft.items, groups);
    if (items.length !== draft.items.length) {
        throw new Error('商品已下架或规格已变更，本次未加购，请重新选择');
    }
    mergeCartItems(items, (draft.remark || '').trim());
    return items.reduce((sum, item) => sum + item.quantity, 0);
}

function loadCart() {
    try {
        const saved = JSON.parse(localStorage.getItem(cartKey()) || '[]');
        cart = Array.isArray(saved) ? saved.filter(it => it && Number.isInteger(it.productId)
            && Number.isInteger(it.quantity) && it.quantity > 0 && it.quantity <= 99
            && Array.isArray(it.specOptionIds)) : [];
        cartRemark = cart.length ? localStorage.getItem(cartKey() + '_remark') || '' : '';
    } catch (e) {
        cart = [];
        cartRemark = '';
    }
}

function saveCart() {
    if (!cart.length) cartRemark = '';
    try {
        localStorage.setItem(cartKey(), JSON.stringify(cart));
        if (cartRemark) localStorage.setItem(cartKey() + '_remark', cartRemark);
        else localStorage.removeItem(cartKey() + '_remark');
    } catch (e) {
        toast('浏览器无法保存购物车，刷新后可能丢失', true);
    }
}

// 根据实时菜单重建商品行。网络错误会抛出，不能当作商品已下架。
async function refreshCartItems(items, groups) {
    if (items.some(it => !Number.isSafeInteger(it.productId) || it.productId < 1
            || !Number.isInteger(it.quantity) || it.quantity < 1 || it.quantity > 99
            || !Array.isArray(it.specOptionIds))) {
        throw new Error('商品或数量无效，请重新选择');
    }
    const ids = [...new Set(items.map(it => it.productId))];
    const productsById = {};
    await Promise.all(ids.map(async id => {
        try {
            productsById[id] = await API.get('/api/products/' + id);
        } catch (e) {
            if (e.status !== 400 || e.message !== '商品不存在') {
                throw e;
            }
            productsById[id] = null;
        }
    }));
    const next = [];
    for (const it of items) {
        const product = productsById[it.productId];
        if (!product || product.status !== 'ON') continue;
        const ids = it.specOptionIds;
        if (ids.length !== groups.length) continue;
        // 每个启用组必须且只能匹配一个选项。显示顺序以菜单为准。
        const options = groups.map(group => group.options.find(option => ids.includes(option.id)));
        if (options.some(option => !option)) continue;
        const price = options.reduce((sum, option) => sum + Number(option.extraPrice || 0),
            Number(product.basePrice));
        next.push({
            productId: product.id,
            name: product.name,
            imageUrl: product.imageUrl,
            specText: options.map(option => option.label).join(' / '),
            specOptionIds: options.map(option => option.id),
            unitPrice: price,
            quantity: it.quantity
        });
    }
    return next;
}

async function reconcileCart(notify) {
    if (!cart.length) return;
    const before = JSON.stringify(cart);
    const next = await refreshCartItems(cart, specs);
    // 请求期间用户可能又添加了商品，不能用过期的结果覆盖新购物车。
    if (JSON.stringify(cart) !== before) {
        catalogSignature = '';
        return;
    }
    for (const item of next) item.key = cartItemKey(item);
    const removed = next.length !== cart.length;
    if (JSON.stringify(next) === before) {
        return;
    }
    cart = next;
    saveCart();
    renderCart();
    const cartModal = document.getElementById('cart-modal');
    if (!cartModal.classList.contains('hidden')) {
        openCart();
    }
    if (notify) {
        toast(removed ? '部分商品已下架或规格已变更，已移除，请重新选择' : '购物车中的商品信息已更新');
    }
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
    if (submitting || !cart.length) {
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
            <textarea id="order-remark" maxlength="255" rows="2" placeholder="例如：少冰、打包、两杯分开装"></textarea>
        </div>
        <div class="row" style="justify-content:flex-end;font-size:15px">
            合计 <span class="price" style="font-size:18px">${money(cartTotal())}</span>
        </div>
        <div class="modal-footer">
            <button class="btn" onclick="closeModal('cart-modal')">继续点单</button>
            <button class="btn primary" id="btn-submit-order" onclick="submitOrder()">提交订单</button>
        </div>`;
    document.getElementById('cart-body').innerHTML = html;
    const remarkInput = document.getElementById('order-remark');
    remarkInput.value = cartRemark;
    remarkInput.oninput = () => {
        cartRemark = remarkInput.value;
        saveCart();
    };
    updateSubmitButton();
    openModal('cart-modal');
}

// 自动刷新或重新打开购物车时，按钮会被重新创建。
function updateSubmitButton() {
    document.querySelectorAll('#cart-body .row button, #order-remark, .cart-bar .ghost').forEach(el => {
        el.disabled = submitting;
    });
    const button = document.getElementById('btn-submit-order');
    if (button) {
        button.disabled = submitting || !cart.length;
        button.textContent = submitting ? '提交中…' : '提交订单';
    }
}

// ---------------- 下单 + 模拟支付 ----------------
async function submitOrder() {
    if (submitting) {
        return;
    }
    if (!cart.length) {
        toast('购物车是空的', true);
        return;
    }
    const remark = cartRemark.trim();
    const body = {
        remark,
        items: cart.map(it => ({
            productId: it.productId,
            quantity: it.quantity,
            specOptionIds: it.specOptionIds
        }))
    };
    submitting = true;
    try {
        updateSubmitButton();
        // 最后一次核对菜单。变价、下架或缺规格时先让顾客重新核对。
        const previous = JSON.stringify(cart);
        specs = await API.get('/api/specs');
        await reconcileCart(true);
        if (JSON.stringify(cart) !== previous) {
            toast('购物车已更新，请核对商品、规格和金额后再提交', true);
            return;
        }
        const order = await API.post('/api/orders', body);
        cart = [];
        saveCart();
        renderCart();
        closeModal('cart-modal');
        showPay(order);
    } catch (e) {
        toast(e.message, true);
    } finally {
        submitting = false;
        updateSubmitButton();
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
            <button class="btn primary" onclick="doPay(${order.id}, this)">模拟支付</button>
        </div>`;
    openModal('pay-modal');
}

async function doPay(orderId, button) {
    if (button.disabled) return;
    button.disabled = true;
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
        if (e.status === 400) {
            closeModal('pay-modal');
            await loadOrders();
        }
    } finally {
        button.disabled = false;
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
    if (ordersBusy) {
        ordersAgain = true;
        return;
    }
    ordersBusy = true;
    try {
        do {
            ordersAgain = false;
            let url = `/api/orders?page=${orderPage}&size=5`;
            if (orderStatus) {
                url += `&status=${orderStatus}`;
            }
            const data = await API.get(url);
            if (ordersAgain) continue;
            const lastPage = Math.max(1, Math.ceil(data.total / 5));
            if (orderPage > lastPage) {
                orderPage = lastPage;
                ordersAgain = true;
                continue;
            }
            const sig = JSON.stringify({ data, orderPage, orderStatus });
            if (sig !== orderSignature) {
                orderSignature = sig;
                const box = document.getElementById('order-list');
                box.innerHTML = data.list.length === 0
                    ? '<div class="empty">还没有订单，去点一杯吧</div>'
                    : data.list.map(orderCard).join('');
                renderPager(document.getElementById('order-pager'), data.total, orderPage, 5, (p) => {
                    orderPage = p;
                    loadOrders();
                });
            }

            // 订单详情弹窗开着时也同步状态和时间节点
            if (detailOrderId != null && !document.getElementById('detail-modal').classList.contains('hidden')) {
                const order = await API.get('/api/orders/' + detailOrderId);
                const detailSig = JSON.stringify(order);
                if (detailSig !== detailSignature) {
                    detailSignature = detailSig;
                    document.getElementById('detail-body').innerHTML = orderDetailHtml(order) +
                        `<div class="modal-footer"><button class="btn" onclick="closeModal('detail-modal')">关闭</button></div>`;
                }
            }
        } while (ordersAgain);
    } catch (e) {
        toast(e.message, true);
    } finally {
        ordersBusy = false;
    }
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
        if (o.cancelRequestTime) {
            actions.push('<span class="muted">上次取消申请被拒绝</span>');
        }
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
    detailOrderId = orderId;
    detailSignature = JSON.stringify(order);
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
