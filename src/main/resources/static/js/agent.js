// 三端共用，变量只在这里生效，不改变原来的购物车或店员刷新定时器。
(async function () {
    const user = await currentUser();
    if (!['CUSTOMER', 'STAFF', 'ADMIN'].includes(user.role)) {
        return;
    }
    const customer = user.role === 'CUSTOMER';
    let busy = false;
    let confirmButton = null;
    const box = document.createElement('div');
    box.className = customer ? 'agent agent-customer' : 'agent';
    // 这里只放固定界面。仅模型回复允许下方受限的 Markdown 格式。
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
            <div class="agent-shortcuts" aria-label="常用问题"></div>
            <form class="agent-form">
                <textarea rows="2" maxlength="500" aria-label="聊天消息" placeholder="输入问题，回车发送"></textarea>
                <button class="btn primary" type="submit">发送</button>
            </form>
            <div class="agent-note">AI 建议仅供参考，请核对金额</div>
        </aside>`;
    document.body.appendChild(box);

    const open = box.querySelector('.agent-open');
    // 手机屏幕上把入口放到固定栏，避免悬浮按钮挡住商品或后台的保存按钮。
    const narrow = window.matchMedia('(max-width: 600px)');
    function placeLauncher() {
        if (!narrow.matches) {
            box.prepend(open);
        } else if (customer) {
            document.querySelector('.cart-bar').append(open);
        } else {
            document.querySelector('.nav .user').before(open);
        }
    }
    placeLauncher();
    narrow.addEventListener('change', placeLauncher);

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

    // 快捷问题也走聊天接口，生成草稿和确认写单始终是两个操作。
    const shortcuts = box.querySelector('.agent-shortcuts');
    function shortcut(label, message) {
        const button = add(shortcuts, 'button', 'btn sm', label);
        button.type = 'button';
        button.onclick = () => {
            if (busy) return;
            const typed = input.value.trim();
            if (typed && label !== '生成草稿') {
                input.focus();
                toast('请先发送或清空正在编辑的消息', true);
                return;
            }
            const question = typed ? typed + '\n' + message : message;
            if (question.length > input.maxLength) {
                toast('消息太长，请精简后再生成草稿', true);
                return;
            }
            input.value = question;
            form.requestSubmit();
        };
    }
    shortcut('看菜单', '请列出本店上架商品和价格。');
    if (customer) {
        shortcut('我的订单', '请查我最近的订单、状态和金额。');
        shortcut('生成草稿', '请调用草稿工具，按我选好的商品、数量和规格直接生成可确认的订单草稿，缺项再问我。');
    } else {
        shortcut('待接单', '请查询状态为 PAID 的订单，告诉我待接单数量和取餐号。');
        shortcut('制作中', '请查询正在制作的订单。');
    }

    // 先转义整段文字，再插入固定标签。永远不从回复中读取 HTML 属性、网址或标签名。
    function renderMarkdown(text) {
        const lines = esc(text).replace(/\r\n?/g, '\n').split('\n');
        const html = [];
        let paragraph = [];
        let list = '';

        function flushParagraph() {
            if (paragraph.length) {
                html.push('<p>' + paragraph.join('<br>') + '</p>');
                paragraph = [];
            }
        }
        function closeList() {
            if (list) html.push(list === 'ol' ? '</ol>' : '</ul>');
            list = '';
        }
        for (const raw of lines) {
            const line = raw.trim().replace(/\*\*([^*\n]+)\*\*/g, '<strong>$1</strong>');
            const heading = line.match(/^(#{1,6})\s+(.+)$/);
            const item = line.match(/^(-|\d+\.)\s+(.+)$/);
            if (item) {
                flushParagraph();
                const type = item[1] === '-' ? 'ul' : 'ol';
                if (type !== list) {
                    closeList();
                    list = type;
                    html.push(list === 'ol' ? '<ol>' : '<ul>');
                }
                html.push('<li>' + item[2] + '</li>');
                continue;
            }
            closeList();
            if (!line || heading) flushParagraph();
            if (heading) {
                html.push(heading[1].length === 1 ? '<h3>' + heading[2] + '</h3>' : '<h4>' + heading[2] + '</h4>');
            } else if (line) {
                paragraph.push(line);
            }
        }
        closeList();
        flushParagraph();
        return html.join('');
    }

    function showReply(text) {
        const line = add(log, 'div', 'agent-line agent-reply', '');
        line.innerHTML = renderMarkdown(text);
        return line;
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
        shortcuts.querySelectorAll('button').forEach(button => button.disabled = value);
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
            const reply = showReply(result.reply);
            if (customer && result.draft) {
                showDraft(result.draft);
            }
            // 普通回复从开头读，带草稿时先展示选择按钮。
            const top = reply.getBoundingClientRect().top - log.getBoundingClientRect().top + log.scrollTop;
            log.scrollTop = result.draft ? log.scrollHeight : Math.max(0, top - 12);
        } catch (e) {
            pending.remove();
            input.value = message;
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
