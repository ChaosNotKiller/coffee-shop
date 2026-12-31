/* ============================================================
   前端公共工具：请求封装、提示、格式化、分页、订单详情
   三个端都引用这个文件
   ============================================================ */

/** 统一请求方法：自动带 cookie(session)，自动处理 401 和错误提示 */
const API = {
    pageUser: null,
    async request(url, options = {}) {
        const opt = { method: options.method || 'GET', headers: {} };
        if (this.pageUser) {
            opt.headers['X-Page-User'] = String(this.pageUser);
        }
        if (options.body !== undefined) {
            opt.headers['Content-Type'] = 'application/json';
            opt.body = JSON.stringify(options.body);
        }
        let res;
        try {
            res = await fetch(url, opt);
        } catch (e) {
            throw new Error('网络连接失败，请检查网络后重试。提交过订单时请先查“我的订单”。');
        }
        let data;
        try {
            data = await res.json();
        } catch (e) {
            throw new Error('服务暂时不可用，请稍后重试');
        }
        if (res.status === 401 && !/login\.html$/.test(location.pathname)) {
            if (data.msg && data.msg !== '请先登录') {
                sessionStorage.setItem('login-notice', data.msg);
            }
            location.replace('/login.html');
        }
        if (!res.ok || data.code !== 0) {
            const error = new Error(data.msg || '请求失败');
            error.status = res.status;
            throw error;
        }
        return data.data;
    },
    get(url) {
        return this.request(url);
    },
    post(url, body) {
        return this.request(url, { method: 'POST', body });
    },
    put(url, body) {
        return this.request(url, { method: 'PUT', body });
    },
    del(url) {
        return this.request(url, { method: 'DELETE' });
    }
};

/** 顶部小提示 */
function toast(msg, isError) {
    let el = document.getElementById('toast');
    if (!el) {
        el = document.createElement('div');
        el.id = 'toast';
        document.body.appendChild(el);
    }
    el.textContent = msg;
    el.className = 'show' + (isError ? ' error' : '');
    clearTimeout(el._timer);
    el._timer = setTimeout(() => {
        el.className = '';
    }, 2200);
}

/** 防止把用户输入直接塞进 innerHTML 造成 XSS */
function esc(s) {
    return String(s == null ? '' : s)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}

/** 金额保留两位小数 */
function money(v) {
    return Number(v || 0).toFixed(2);
}

/** 时间显示：后端返回的 2026-12-04T19:17:17.188 转成 2026-12-04 19:17:17 */
function fmtTime(t) {
    if (!t) {
        return '-';
    }
    return String(t).replace('T', ' ').substring(0, 19);
}

/** 状态中文名 */
const STATUS_TEXT = {
    UNPAID: '待支付',
    PAID: '已支付',
    MAKING: '制作中',
    DONE: '已完成',
    CANCELLED: '已取消'
};

const ROLE_TEXT = {
    CUSTOMER: '顾客',
    STAFF: '店员',
    ADMIN: '管理员'
};

function statusBadge(status) {
    return `<span class="badge ${status}">${STATUS_TEXT[status] || status}</span>`;
}

/** 三种角色登录后进入不同的端 */
function homeOf(role) {
    if (role === 'ADMIN') {
        return '/admin.html';
    }
    if (role === 'STAFF') {
        return '/staff.html';
    }
    return '/customer.html';
}

// 页面与 AI 助手共享本次登录身份。每次请求都由服务器校验真正的 Session。
let loginRequest;
function currentUser() {
    if (!loginRequest) {
        loginRequest = API.get('/api/auth/me').then(user => {
            API.pageUser = user.id;
            return user;
        });
    }
    return loginRequest;
}

async function requireRole(role) {
    const me = await currentUser();
    if (me.role !== role) {
        location.replace(homeOf(me.role));
        throw new Error('角色不匹配');
    }
    showLoginNotice();
    return me;
}

function showLoginNotice() {
    const notice = sessionStorage.getItem('login-notice');
    if (notice) {
        sessionStorage.removeItem('login-notice');
        toast(notice, true);
    }
}

async function doLogout() {
    try {
        await API.post('/api/auth/logout');
        location.replace('/login.html');
    } catch (e) {
        toast(e.message, true);
    }
}

// 浏览器“后退”恢复的页面可能属于已经退出的账号。
window.addEventListener('pageshow', event => {
    if (event.persisted) {
        location.reload();
    }
});

/** 渲染分页按钮 */
function renderPager(container, total, page, size, onChange) {
    const pages = Math.max(1, Math.ceil(total / size));
    container.innerHTML = '';
    if (pages <= 1) {
        return;
    }

    const mk = (label, target, disabled, active) => {
        const b = document.createElement('button');
        b.textContent = label;
        b.disabled = !!disabled;
        if (active) {
            b.className = 'active';
        }
        b.onclick = () => onChange(target);
        container.appendChild(b);
    };

    mk('上一页', page - 1, page <= 1, false);
    let start = Math.max(1, page - 2);
    let end = Math.min(pages, start + 4);
    start = Math.max(1, end - 4);
    for (let p = start; p <= end; p++) {
        mk(String(p), p, false, p === page);
    }
    mk('下一页', page + 1, page >= pages, false);
}

/** 订单详情弹窗内容（顾客端 / 店员端 / 管理端都用它） */
function orderDetailHtml(o) {
    const itemRows = (o.items || []).map(it => `
        <tr>
            <td>${esc(it.productName)}</td>
            <td>${esc(it.specText || '-')}</td>
            <td>¥${money(it.unitPrice)}</td>
            <td>×${it.quantity}</td>
            <td>¥${money(it.subtotal)}</td>
        </tr>`).join('');

    const timeline = [];
    timeline.push(['下单时间', fmtTime(o.createdAt)]);
    if (o.paidTime) {
        timeline.push(['支付时间', fmtTime(o.paidTime)]);
    }
    if (o.acceptTime) {
        timeline.push(['接单时间', fmtTime(o.acceptTime)]);
    }
    if (o.finishTime) {
        timeline.push(['完成时间', fmtTime(o.finishTime)]);
    }
    if (o.cancelTime) {
        timeline.push(['取消时间', fmtTime(o.cancelTime)]);
    }
    if (o.cancelRequest === 1 && !o.cancelTime) {
        timeline.push(['申请取消', fmtTime(o.cancelRequestTime) + '（等店员确认）']);
    }

    return `
        <h3>订单详情</h3>
        <div class="row" style="margin-bottom:10px">
            <span class="order-no">${esc(o.orderNo)}</span>
            ${statusBadge(o.status)}
            <span class="spacer"></span>
            ${o.pickupNo ? `<span class="muted">取餐号</span><span class="pickup-no">${esc(o.pickupNo)}</span>` : ''}
        </div>
        <table>
            <thead><tr><th>商品</th><th>规格</th><th>单价</th><th>数量</th><th>小计</th></tr></thead>
            <tbody>${itemRows}</tbody>
        </table>
        <div class="row" style="margin-top:12px;justify-content:space-between">
            <span class="muted">备注：${esc(o.remark || '无')}</span>
            <span>合计：<span class="price">${money(o.totalAmount)}</span></span>
        </div>
        ${o.customerName ? `<div class="muted" style="margin-top:6px">顾客：${esc(o.customerName)}${o.customerPhone ? '（' + esc(o.customerPhone) + '）' : ''}</div>` : ''}
        <div class="timeline">
            ${timeline.map(([k, v]) => `<div><span class="t">${k}</span><span>${v}</span></div>`).join('')}
        </div>`;
}

/** 通用弹窗开关 */
function openModal(id) {
    document.getElementById(id).classList.remove('hidden');
}

function closeModal(id) {
    document.getElementById(id).classList.add('hidden');
}

/** 点击遮罩背景关闭弹窗 */
document.addEventListener('click', (e) => {
    if (e.target.classList && e.target.classList.contains('mask')) {
        e.target.classList.add('hidden');
    }
});
