/* ============================================================
   店员端逻辑：三列看板（待接单 / 制作中 / 已完成），自动刷新
   ============================================================ */
let me = null;
let loading = false;
let refreshPending = false;

(async function init() {
    me = await requireRole('STAFF');
    document.getElementById('user-name').textContent = me.nickname;
    await refreshAll();
    // 每 5 秒自动刷新一次，新订单会自动出现在左列
    setInterval(refreshAll, 5000);
})().catch(e => console.error(e));

async function refreshAll() {
    if (loading) {
        refreshPending = true;
        return;
    }
    loading = true;
    try {
        await Promise.all([
            loadColumn('PAID'),
            loadColumn('MAKING'),
            loadColumn('DONE')
        ]);
        document.getElementById('last-refresh').textContent = '更新于 ' + new Date().toLocaleTimeString();
    } catch (e) {
        document.getElementById('last-refresh').textContent = '刷新失败，将自动重试';
    } finally {
        loading = false;
        if (refreshPending) {
            refreshPending = false;
            refreshAll();
        }
    }
}

async function loadColumn(status) {
    const list = await API.get('/api/staff/orders?status=' + status);
    document.getElementById('count-' + status).textContent = list.length;
    const box = document.getElementById('col-' + status);
    if (list.length === 0) {
        box.innerHTML = '<div class="empty" style="padding:24px 0">暂无订单</div>';
        return;
    }
    box.innerHTML = list.map(o => miniOrder(o, status)).join('');
}

function miniOrder(o, status) {
    const items = (o.items || []).map(it =>
        `<div>${esc(it.productName)} <span class="muted">${esc(it.specText || '')}</span> ×${it.quantity}</div>`
    ).join('');

    let buttons = '';
    // 有待处理的取消申请时，只显示“同意取消 / 拒绝”，不显示会被后端拒绝的“接单”
    if (status === 'PAID' && !o.cancelRequest) {
        buttons += `<button class="btn primary sm" onclick="accept(${o.id})">接单</button>`;
    }
    if (status === 'PAID' && o.cancelRequest) {
        buttons += `<button class="btn danger sm" onclick="confirmCancel(${o.id})">同意取消</button>`;
        buttons += `<button class="btn sm" onclick="rejectCancel(${o.id})">拒绝</button>`;
    }
    if (status === 'MAKING') {
        buttons += `<button class="btn primary sm" onclick="finish(${o.id})">完成</button>`;
    }

    return `
        <div class="mini-order">
            <div class="row">
                <span class="no">${esc(o.pickupNo || '—')}</span>
                ${o.items && o.items.length ? `<span class="meta">${o.items.length} 种</span>` : ''}
                ${o.cancelRequest ? '<span class="badge request">申请取消</span>' : ''}
                <span class="spacer"></span>
                <span class="meta">${fmtTime(o.paidTime || o.createdAt).substring(11)}</span>
            </div>
            <div class="meta">${esc(o.customerName || '顾客')}${o.customerPhone ? ' · ' + esc(o.customerPhone) : ''} · ¥${money(o.totalAmount)}</div>
            <div class="items">${items}</div>
            ${o.remark ? `<div class="meta">备注：${esc(o.remark)}</div>` : ''}
            ${o.status !== 'DONE' ? `<div class="btn-row">${buttons}</div>` : ''}
        </div>`;
}

async function accept(id) {
    try {
        await API.post(`/api/staff/orders/${id}/accept`);
        toast('已接单，开始制作');
        refreshAll();
    } catch (e) {
        toast(e.message, true);
        refreshAll();
    }
}

async function finish(id) {
    try {
        await API.post(`/api/staff/orders/${id}/finish`);
        toast('已完成，请顾客取餐');
        refreshAll();
    } catch (e) {
        toast(e.message, true);
        refreshAll();
    }
}

async function confirmCancel(id) {
    if (!confirm('确定同意顾客的取消申请吗？')) {
        return;
    }
    try {
        await API.post(`/api/staff/orders/${id}/cancel`);
        toast('已取消该订单');
        refreshAll();
    } catch (e) {
        toast(e.message, true);
        refreshAll();
    }
}

async function rejectCancel(id) {
    if (!confirm('拒绝取消后订单会回到待接单，确定拒绝吗？')) {
        return;
    }
    try {
        await API.post(`/api/staff/orders/${id}/reject-cancel`);
        toast('已拒绝取消申请');
        refreshAll();
    } catch (e) {
        toast(e.message, true);
        refreshAll();
    }
}
