/* 登录页逻辑 */
(async function () {
    // 已经登录过就直接进对应的端
    try {
        const me = await API.get('/api/auth/me');
        if (me) {
            location.replace(homeOf(me.role));
            return;
        }
    } catch (e) {
        // 如果是切换账号，提示留给新账号的主页显示。
        if (e.status === 401) showLoginNotice();
        else toast(e.message, true);
    }
})();

function switchTab(name) {
    document.getElementById('tab-login').classList.toggle('active', name === 'login');
    document.getElementById('tab-register').classList.toggle('active', name === 'register');
    document.getElementById('form-login').style.display = name === 'login' ? '' : 'none';
    document.getElementById('form-register').style.display = name === 'register' ? '' : 'none';
}

async function login() {
    const username = document.getElementById('login-username').value.trim();
    const password = document.getElementById('login-password').value;
    if (!username || !password) {
        toast('请填写账号和密码', true);
        return;
    }
    const btn = document.getElementById('btn-login');
    if (btn.disabled) return;
    btn.disabled = true;
    try {
        const me = await API.post('/api/auth/login', { username, password });
        toast('登录成功，正在进入' + (ROLE_TEXT[me.role] || ''));
        setTimeout(() => {
            location.replace(homeOf(me.role));
        }, 300);
    } catch (e) {
        toast(e.message, true);
        btn.disabled = false;
    }
}

async function register() {
    const username = document.getElementById('reg-username').value.trim();
    const password = document.getElementById('reg-password').value;
    const nickname = document.getElementById('reg-nickname').value.trim();
    const phone = document.getElementById('reg-phone').value.trim();
    if (!username || !password || !nickname) {
        toast('账号、密码、昵称都要填', true);
        return;
    }
    const btn = document.getElementById('btn-register');
    if (btn.disabled) return;
    btn.disabled = true;
    try {
        await API.post('/api/auth/register', { username, password, nickname, phone });
        // 注册完直接帮他登录，省得再输一遍
        const me = await API.post('/api/auth/login', { username, password });
        toast('注册成功');
        setTimeout(() => {
            location.replace(homeOf(me.role));
        }, 300);
    } catch (e) {
        toast(e.message, true);
        btn.disabled = false;
    }
}

document.getElementById('btn-login').onclick = login;
document.getElementById('btn-register').onclick = register;
document.getElementById('login-password').addEventListener('keydown', (e) => {
    if (e.key === 'Enter') {
        login();
    }
});
