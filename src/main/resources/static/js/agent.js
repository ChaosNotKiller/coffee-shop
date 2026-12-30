// 三端共用，变量只在这里生效，不改变原来的购物车或店员刷新定时器。
(async function () {
    const user = await API.request('/api/auth/me');
    if (!['CUSTOMER', 'STAFF', 'ADMIN'].includes(user.role)) {
        return;
    }
    const customer = user.role === 'CUSTOMER';
    let busy = false;
    let confirmButton = null;
    const box = document.createElement('div');
    box.className = customer ? 'agent agent-customer' : 'agent';
    // 这里只放固定的界面。消息、商品名、规格和备注都用 textContent 显示。
    box.innerHTML = `
        <button class="agent-open" aria-controls="agent-panel" aria-expanded="false">
            <svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor"
                 stroke-width="1.8" stroke-linejoin="round" stroke-linecap="round" aria-hidden="true">
                <path d="M20 15a4 4 0 0 1-4 4H9l-5 3v-7a4 4 0 0 1-1-3V8a4 4 0 0 1 4-4h9a4 4 0 0 1 4 4z"/>
                <path d="M8 10h7M8 14h4"/>
            </svg>AI 助手
        </button>
        <aside id="agent-panel" aria-label="店内 AI 助手" hidden>
            <header><strong>AI 助手</strong><span class="agent-mode"></span>
                <button class="agent-close" aria-label="关闭 AI 助手">×</button>
            </header>
            <div class="agent-log" role="log" aria-live="polite"></div>
            <form class="agent-form">
                <textarea rows="2" maxlength="500" aria-label="聊天消息" placeholder="输入问题，回车发送"></textarea>
                <button class="btn primary" type="submit">发送</button>
            </form>
            <div class="agent-note">AI 建议仅供参考，请核对金额</div>
        </aside>`;
    document.body.appendChild(box);

    const open = box.querySelector('.agent-open');
    const panel = box.querySelector('#agent-panel');
    const log = box.querySelector('.agent-log');
    const form = box.querySelector('form');
    const input = box.querySelector('textarea');
    const send = form.querySelector('button');
    box.querySelector('.agent-mode').textContent = customer ? '点单与查询' : '只读问答';

    function add(parent, tag, cls, text) {
        const element = document.createElement(tag);
        element.className = cls;
        element.textContent = text;
        parent.appendChild(element);
        return element;
    }

    function say(text, cls = '') {
        const line = add(log, 'div', 'agent-line ' + cls, text);
        log.scrollTop = log.scrollHeight;
        return line;
    }

    function show(visible) {
        open.hidden = visible;
        open.setAttribute('aria-expanded', String(visible));
        panel.hidden = !visible;
        if (visible) {
            log.scrollTop = log.scrollHeight;
            input.focus();
        } else {
            open.focus();
        }
    }

    function setBusy(value) {
        busy = value;
        send.disabled = value;
        input.readOnly = value;
        if (confirmButton) {
            confirmButton.disabled = value;
        }
    }

    function showDraft(draft) {
        if (confirmButton) {
            confirmButton.replaceWith('已有新草稿，请核对最新一份。');
        }
        const card = add(log, 'section', 'agent-draft', '');
        add(card, 'strong', '', '订单草稿 · 尚未下单');
        for (const item of draft.items) {
            const line = add(card, 'div', 'agent-item', '');
            add(line, 'b', '', item.productName + ' × ' + item.quantity);
            add(line, 'span', '', '¥' + money(item.subtotal));
            add(line, 'small', '', item.specText + '　单价 ¥' + money(item.unitPrice));
        }
        if (draft.remark) {
            add(card, 'div', 'agent-remark', '备注　' + draft.remark);
        }
        add(card, 'b', 'agent-amount', '预估合计　¥' + money(draft.totalAmount));
        confirmButton = add(card, 'button', 'btn primary', '确认下单');
        confirmButton.disabled = busy;
        confirmButton.onclick = () => confirmDraft(draft, card);
        log.scrollTop = log.scrollHeight;
    }

    async function confirmDraft(draft, card) {
        if (busy || !customer || !confirmButton) {
            return;
        }
        setBusy(true);
        confirmButton.textContent = '提交中…';
        try {
            const items = draft.items.map(item => ({
                productId: item.productId, quantity: item.quantity, specOptionIds: item.specOptionIds
            }));
            const order = await API.request('/api/agent/orders/confirm', {
                method: 'POST', body: { remark: draft.remark, items }
            });
            confirmButton.remove();
            confirmButton = null;
            card.querySelector('strong').textContent = '已下单 · 待支付';
            say('订单 ' + order.orderNo + ' 已生成，实际金额 ¥' + money(order.totalAmount)
                + '。请到「我的订单」手动模拟支付。');
        } catch (e) {
            say(e.message, 'agent-error');
            confirmButton.textContent = '确认下单';
        } finally {
            setBusy(false);
        }
    }

    form.onsubmit = async event => {
        event.preventDefault();
        const message = input.value.trim();
        if (busy || !message) {
            return;
        }
        setBusy(true);
        say(message, 'agent-mine');
        input.value = '';
        const pending = say('正在查询…', 'agent-pending');
        try {
            const result = await API.request('/api/agent/chat', { method: 'POST', body: { message } });
            pending.remove();
            say(result.reply);
            if (customer && result.draft) {
                showDraft(result.draft);
            }
        } catch (e) {
            pending.remove();
            say(e.message, 'agent-error');
        } finally {
            setBusy(false);
            if (!panel.hidden) {
                input.focus();
            }
        }
    };
    input.onkeydown = event => {
        if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) {
            event.preventDefault();
            form.requestSubmit();
        }
    };
    open.onclick = () => show(true);
    box.querySelector('.agent-close').onclick = () => show(false);
    panel.onkeydown = event => {
        if (event.key === 'Escape') {
            show(false);
        }
    };
    say(customer ? '想喝点什么？可以问我菜单、规格和自己的订单。我会先列出草稿，等你确认再下单。'
        : '可以查询商品、规格和权限内的订单。这里仅供查询，不能代客下单或修改订单。');
})().catch(e => toast(e.message, true));
