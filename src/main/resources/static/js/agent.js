// 三端共用，变量只在这里生效，不改变原来的购物车或店员刷新定时器。
(async function () {
    const user = await currentUser();
    if (!['CUSTOMER', 'STAFF', 'ADMIN'].includes(user.role)) {
        return;
    }
    const customer = user.role === 'CUSTOMER';
    let busy = false;
    let activeCard = null;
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
            <header><strong>AI 助手</strong>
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
    const panel = box.querySelector('#agent-panel');
    const log = box.querySelector('.agent-log');
    const form = box.querySelector('form');
    const input = box.querySelector('textarea');
    const send = form.querySelector('button');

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
        shortcut('推荐一杯', '推荐一杯');
        shortcut('我的订单', '请查我最近的订单、状态和金额。');
        shortcut('生成草稿', '请按我表达的商品、口味和选择意愿生成待确认的订单草稿。');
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

    // 默认停在右下角。当前位置会挡住“保存”等操作时，只挪动入口，不移动抽屉和页面。
    function placeLauncher() {
        if (open.hidden) return;
        const anchor = box.getBoundingClientRect();
        const controls = Array.from(document.querySelectorAll('main button, main input, main select, main .chip, main .price, #product-rows td:nth-child(4), main .badge'))
            .map(el => el.getBoundingClientRect())
            .filter(r => r.width && r.top < anchor.bottom + 4 && r.bottom > anchor.top - 200)
            .sort((a, b) => b.right - a.right);
        // 尝试底部和每个控件的上沿，选最靠近右下角、且能完整放下按钮的空位。
        let best = null;
        const positions = [anchor.top, ...controls.map(r => r.top - anchor.height - 4)];
        for (const top of positions) {
            if (top > anchor.top || top < 56) continue;
            let right = anchor.right;
            for (const r of controls) {
                if (r.bottom <= top - 4 || r.top >= top + anchor.height + 4) continue;
                if (r.left < right + 6 && r.right > right - anchor.width - 6) right = r.left - 8;
            }
            if (right - anchor.width < 10) continue;
            const distance = anchor.top - top + (anchor.right - right) * 1.5;
            if (!best || distance < best.distance) best = { right, top, distance };
            if (!distance) break;
        }
        open.style.transform = best
            ? `translate(${best.right - anchor.right}px, ${best.top - anchor.top}px)` : '';
    }

    let positionFrame;
    function queuePosition() {
        cancelAnimationFrame(positionFrame);
        positionFrame = requestAnimationFrame(placeLauncher);
    }
    window.addEventListener('resize', queuePosition);
    document.addEventListener('scroll', queuePosition, true);
    new MutationObserver(queuePosition).observe(document.querySelector('main'), {
        childList: true, subtree: true, attributes: true, attributeFilter: ['style']
    });
    queuePosition();

    function show(visible) {
        open.hidden = visible;
        open.setAttribute('aria-expanded', String(visible));
        panel.hidden = !visible;
        if (visible) {
            log.scrollTop = log.scrollHeight;
            input.focus();
        } else {
            placeLauncher();
            open.focus();
        }
    }

    function setBusy(value) {
        busy = value;
        send.disabled = value;
        shortcuts.querySelectorAll('button').forEach(button => button.disabled = value);
        input.readOnly = value;
        if (activeCard) {
            activeCard.querySelectorAll('button').forEach(button => button.disabled = value);
        }
    }

    function finishCard(card, title) {
        card.querySelector('strong').textContent = title;
        card.querySelector('.agent-decision').remove();
        activeCard = null;
    }

    function retireDraft() {
        if (!activeCard) return;
        activeCard.classList.add('agent-retired');
        finishCard(activeCard, '旧草稿 · 已失效');
    }

    function showDraft(draft) {
        retireDraft();
        const card = add(log, 'section', 'agent-draft', '');
        activeCard = card;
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
        const decision = add(card, 'div', 'agent-decision', '');
        const question = add(decision, 'p', '', '加入购物车一起结算，还是新开一单？');
        const choices = add(decision, 'div', 'agent-actions', '');
        const cartButton = add(choices, 'button', 'btn primary', '加入购物车');
        const separate = add(choices, 'button', 'btn', '新开一单');
        const confirmation = add(decision, 'div', 'agent-actions', '');
        const back = add(confirmation, 'button', 'btn', '返回选择');
        const confirm = add(confirmation, 'button', 'btn primary', '确认下单');
        confirmation.hidden = true;
        let readyTimer;

        // 选择新单只切换卡片，必须再次由本人确认才能发出下单请求。
        separate.onclick = () => {
            if (busy || activeCard !== card) return;
            question.textContent = '只提交这份草稿，购物车里的商品和备注会保留。';
            choices.hidden = true;
            confirmation.hidden = false;
            // 防止双击“新开一单”时，第二下正好落到刚出现的确认按钮。
            confirm.disabled = true;
            readyTimer = setTimeout(() => {
                if (activeCard === card && !busy) confirm.disabled = false;
            }, 500);
            back.focus();
            log.scrollTop = log.scrollHeight;
        };
        back.onclick = () => {
            if (busy || activeCard !== card) return;
            question.textContent = '加入购物车一起结算，还是新开一单？';
            clearTimeout(readyTimer);
            confirmation.hidden = true;
            choices.hidden = false;
            separate.focus();
        };
        cartButton.onclick = () => addDraft(draft, card, cartButton);
        confirm.onclick = () => confirmDraft(draft, card, confirm);
        log.scrollTop = log.scrollHeight;
    }

    async function addDraft(draft, card, button) {
        if (busy || !customer || activeCard !== card) return;
        setBusy(true);
        button.textContent = '加入中…';
        try {
            const count = await addAgentDraftToCart(draft);
            finishCard(card, '已加入购物车 · 尚未下单');
            const line = say('已加入 ' + count + ' 杯，可继续点单或在购物车核对后一起结算。');
            const view = add(line, 'button', 'btn sm agent-cart-link', '查看购物车');
            view.onclick = () => {
                show(false);
                openCart();
            };
            log.scrollTop = log.scrollHeight;
        } catch (e) {
            button.textContent = '加入购物车';
            say(e.message, 'agent-error');
        } finally {
            setBusy(false);
        }
    }

    async function confirmDraft(draft, card, button) {
        if (busy || !customer || activeCard !== card || button.disabled || button.closest('[hidden]')) return;
        setBusy(true);
        button.textContent = '提交中…';
        try {
            const items = draft.items.map(item => ({
                productId: item.productId, quantity: item.quantity, specOptionIds: item.specOptionIds
            }));
            const order = await API.request('/api/agent/orders/confirm', {
                method: 'POST', body: { remark: draft.remark, items }
            });
            finishCard(card, '已单独下单 · 待支付');
            say('订单 ' + order.orderNo + ' 已生成，实际金额 ¥' + money(order.totalAmount)
                + '。请到「我的订单」手动模拟支付。');
        } catch (e) {
            button.textContent = '确认下单';
            say(e.message, 'agent-error');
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
        // 顾客明确不要上一杯时，即使后续需要追问，也不再让旧按钮提交。
        if (customer && /不要这杯|换成|换一杯|换一个|改成|改为/.test(message)) {
            retireDraft();
        }
        setBusy(true);
        say(message, 'agent-mine');
        input.value = '';
        const pending = say('正在查询…', 'agent-pending');
        try {
            const result = await API.request('/api/agent/chat', { method: 'POST', body: { message } });
            pending.remove();
            if (customer && result.retireDraft) retireDraft();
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
    open.onclick = () => show(panel.hidden);
    box.querySelector('.agent-close').onclick = () => show(false);
    panel.onkeydown = event => {
        if (event.key === 'Escape') {
            show(false);
        }
    };
    say(customer ? '想喝点什么？试试“推荐一杯”。选好后，可以加入购物车一起结算，也可以新开一单。'
        : '可以查询商品、规格和权限内的订单。这里仅供查询，不能代客下单或修改订单。');
})().catch(e => toast(e.message, true));
