const API_BASE = '/api/v1';
const INTEL_API_BASE = window.location.port === '8081'
    ? `${window.location.protocol}//${window.location.hostname}:8083/api/v1`
    : '/api/v1';
let currentUser = null;
let currentAccountNumber = null;
let lastKnownBalance = null;
let isSending = false;
let thinkingTimer = null;
let isBalanceVisible = localStorage.getItem('bank_ai_balance_visible') !== 'false';

const THINKING_PHRASES = [
    'Bank AI is thinking...',
    'Analyzing your request...',
    'Retrieving live account data...',
    'Synthesizing response...'
];

window.addEventListener('DOMContentLoaded', async function () {
    const userStr = sessionStorage.getItem('user');
    if (!userStr) {
        window.location.href = 'index.html';
        return;
    }

    currentUser = JSON.parse(userStr);
    document.getElementById('userName').textContent = currentUser.username;

    initTheme();
    initBalanceVisibility();
    initTextareaAutoResize();
    initScrollListener();

    await syncContextFromBackend();
    await syncIntelligenceStatus();
    document.getElementById('chatInput').focus();
});

async function syncIntelligenceStatus() {
    const statusEl = document.getElementById('intelStatusText');
    try {
        const res = await fetch(`${INTEL_API_BASE}/intelligence/status`);
        if (!res.ok) return;
        const data = await res.json();
        const vtLabel = data.virtualThreadsEnabled ? 'Virtual Threads' : 'Standard Threads';
        statusEl.textContent = `${data.provider} (${data.model}) · ${vtLabel}`;
    } catch (_) {
        statusEl.textContent = 'Neural Core Online';
    }
}

function switchMode(tab) {
    document.querySelectorAll('.mode-tab').forEach(btn => {
        btn.classList.toggle('active', btn.dataset.tab === tab);
    });
    document.querySelectorAll('.mode-panel').forEach(panel => {
        panel.classList.toggle('active', panel.id === `panel-${tab}`);
    });
    if (tab === 'triage') {
        loadAnomalyAssessments();
    } else if (tab === 'disputes') {
        loadDisputeTickets();
    }
}

function initTheme() {
    const saved = localStorage.getItem('bank_ai_theme');
    const isLight = saved === 'light';
    document.body.classList.toggle('light-theme', isLight);
    document.getElementById('themeIconSun').style.display = isLight ? 'none' : 'block';
    document.getElementById('themeIconMoon').style.display = isLight ? 'block' : 'none';
}

function toggleTheme() {
    const isLight = document.body.classList.toggle('light-theme');
    localStorage.setItem('bank_ai_theme', isLight ? 'light' : 'dark');
    document.getElementById('themeIconSun').style.display = isLight ? 'none' : 'block';
    document.getElementById('themeIconMoon').style.display = isLight ? 'block' : 'none';
}

function initTextareaAutoResize() {
    const input = document.getElementById('chatInput');
    input.addEventListener('input', function () {
        this.style.height = 'auto';
        this.style.height = Math.min(this.scrollHeight, 130) + 'px';
    });

    input.addEventListener('keydown', function (e) {
        if (e.key === 'Enter' && !e.shiftKey) {
            e.preventDefault();
            sendMessage();
        }
    });
}

function initScrollListener() {
    const chatMessages = document.getElementById('chatMessages');
    const scrollBtn = document.getElementById('scrollBottomBtn');
    chatMessages.addEventListener('scroll', function () {
        const distanceFromBottom = chatMessages.scrollHeight - chatMessages.scrollTop - chatMessages.clientHeight;
        scrollBtn.classList.toggle('visible', distanceFromBottom > 120);
    });
}

async function syncContextFromBackend() {
    try {
        const res = await fetch(`${INTEL_API_BASE}/ai/context?username=${encodeURIComponent(currentUser.username)}`, {
            credentials: 'include'
        });
        if (!res.ok) {
            showWelcomeMessage(currentUser.username);
            return;
        }
        const ctx = await res.json();
        updateAccountPill(ctx.accountNumber, ctx.balance, false);

        if (ctx.history && ctx.history.length > 0) {
            const chatMessages = document.getElementById('chatMessages');
            chatMessages.innerHTML = '';
            ctx.history.forEach(item => addMessage(item.text, item.sender, false));
            scrollToBottom(false);
        } else {
            showWelcomeMessage(ctx.customerName || currentUser.username);
        }
    } catch (err) {
        showWelcomeMessage(currentUser.username);
    }
}

function initBalanceVisibility() {
    const eyeOpen = document.getElementById('eyeOpenIcon');
    const eyeClosed = document.getElementById('eyeClosedIcon');
    if (eyeOpen && eyeClosed) {
        eyeOpen.style.display = isBalanceVisible ? 'block' : 'none';
        eyeClosed.style.display = isBalanceVisible ? 'none' : 'block';
    }
    renderHeaderBalance();
}

function toggleBalanceVisibility() {
    isBalanceVisible = !isBalanceVisible;
    localStorage.setItem('bank_ai_balance_visible', String(isBalanceVisible));
    initBalanceVisibility();
}

function renderHeaderBalance() {
    const balEl = document.getElementById('headerBalance');
    if (typeof lastKnownBalance !== 'number') {
        balEl.textContent = isBalanceVisible ? '--' : '₹ ••••••';
        return;
    }
    balEl.textContent = isBalanceVisible ? formatCurrency(lastKnownBalance) : '₹ ••••••';
}

function updateAccountPill(accountNumber, balance, animateChange = true) {
    const accEl = document.getElementById('headerAccountNumber');
    const pillEl = document.getElementById('accountPill');

    if (accountNumber) {
        currentAccountNumber = accountNumber;
        accEl.textContent = accountNumber;
    }

    if (typeof balance === 'number') {
        const formatted = formatCurrency(balance);
        const changed = lastKnownBalance !== null && Math.abs(lastKnownBalance - balance) > 0.001;
        lastKnownBalance = balance;
        renderHeaderBalance();

        if (animateChange && changed) {
            pillEl.classList.remove('balance-updated');
            void pillEl.offsetWidth;
            pillEl.classList.add('balance-updated');
            showToast(`Balance updated: ${isBalanceVisible ? formatted : '₹ ••••••'}`, 'success');
        }
    }
}

function formatCurrency(amount) {
    return new Intl.NumberFormat('en-IN', {
        style: 'currency',
        currency: 'INR',
        minimumFractionDigits: 2,
        maximumFractionDigits: 2
    }).format(amount);
}

function getAiRobotSvg(size = 24) {
    return `
        <svg class="ai-robot-svg" width="${size}" height="${size}" viewBox="0 0 64 64" fill="none" xmlns="http://www.w3.org/2000/svg">
            <line x1="22" y1="10" x2="25" y2="18" stroke="#67e8f9" stroke-width="2.2" stroke-linecap="round"/>
            <line x1="42" y1="10" x2="39" y2="18" stroke="#67e8f9" stroke-width="2.2" stroke-linecap="round"/>
            <circle cx="22" cy="8" r="3" fill="#22d3ee" class="antenna-glow"/>
            <circle cx="42" cy="8" r="3" fill="#22d3ee" class="antenna-glow"/>
            <path d="M16 28C16 20 23 16 32 16C41 16 48 20 48 28" stroke="#67e8f9" stroke-width="1.8" stroke-linecap="round"/>
            <rect x="17" y="20" width="30" height="22" rx="10" fill="rgba(8, 47, 73, 0.9)" stroke="#22d3ee" stroke-width="2"/>
            <circle cx="13" cy="31" r="3.2" fill="#0891b2" stroke="#67e8f9" stroke-width="1.5"/>
            <circle cx="51" cy="31" r="3.2" fill="#0891b2" stroke="#67e8f9" stroke-width="1.5"/>
            <circle cx="26" cy="31" r="3.5" fill="#22d3ee" class="eye-glow"/>
            <circle cx="38" cy="31" r="3.5" fill="#22d3ee" class="eye-glow"/>
            <rect x="24" y="45" width="16" height="12" rx="6" fill="rgba(8, 47, 73, 0.9)" stroke="#22d3ee" stroke-width="1.8"/>
            <circle cx="32" cy="51" r="3" fill="#67e8f9" class="core-glow"/>
        </svg>
    `;
}

function showWelcomeMessage(displayName) {
    const chatMessages = document.getElementById('chatMessages');
    chatMessages.innerHTML = '';

    const welcomeDiv = document.createElement('div');
    welcomeDiv.className = 'welcome-message';
    welcomeDiv.innerHTML = `
        <div class="holo-hero">
            <div class="holo-hero-glow"></div>
            <div class="holo-speech-bubble"><span></span><span></span><span></span><span></span></div>
            ${getAiRobotSvg(94)}
        </div>
        <h3>Welcome back, ${escapeHtml(displayName)}!</h3>
        <p>Your holographic AI banking assistant is synced with your live account.</p>
        <div class="welcome-cards">
            <div class="welcome-card" onclick="quickAction('What is my account balance?')">
                <div class="welcome-card-icon">
                    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                        <rect x="2" y="5" width="20" height="14" rx="2"></rect>
                        <line x1="2" y1="10" x2="22" y2="10"></line>
                    </svg>
                </div>
                <h4>Check Balance</h4>
                <span>View your current available balance in real time.</span>
            </div>
            <div class="welcome-card" onclick="quickAction('Show my recent transactions')">
                <div class="welcome-card-icon">
                    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                        <polyline points="22 12 18 12 15 21 9 3 6 12 2 12"></polyline>
                    </svg>
                </div>
                <h4>Recent Transactions</h4>
                <span>Inspect transfers, dates, amounts, and statuses.</span>
            </div>
            <div class="welcome-card" onclick="quickAction('Help me transfer money')">
                <div class="welcome-card-icon">
                    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                        <line x1="12" y1="1" x2="12" y2="23"></line>
                        <path d="M17 5H9.5a3.5 3.5 0 0 0 0 7h5a3.5 3.5 0 0 1 0 7H6"></path>
                    </svg>
                </div>
                <h4>Transfer Money</h4>
                <span>Send funds securely to another bank account.</span>
            </div>
        </div>
    `;
    chatMessages.appendChild(welcomeDiv);
}

async function clearChatHistory() {
    try {
        const res = await fetch(`${INTEL_API_BASE}/ai/history?username=${encodeURIComponent(currentUser.username)}`, {
            method: 'DELETE',
            credentials: 'include'
        });
        if (res.ok) {
            showWelcomeMessage(currentUser.username);
            renderQuickActions(['What is my account balance?', 'Show my recent transactions', 'Help me transfer money']);
            showToast('Started a fresh conversation', 'success');
        }
    } catch (err) {
        showToast('Could not clear chat history', 'error');
    }
}

async function logout() {
    try {
        await fetch(`${API_BASE}/auth/logout`, { method: 'POST', credentials: 'include' });
    } catch (_) {
        // Ignore network errors on logout
    }
    sessionStorage.removeItem('user');
    window.location.href = 'index.html';
}

function quickAction(message) {
    const input = document.getElementById('chatInput');
    input.value = message;
    input.dispatchEvent(new Event('input'));
    sendMessage();
}

function renderQuickActions(actions) {
    if (!actions || !actions.length) return;
    const container = document.getElementById('quickActions');
    container.innerHTML = '';
    actions.forEach(action => {
        const btn = document.createElement('button');
        btn.className = 'quick-btn';
        btn.textContent = action;
        btn.onclick = () => quickAction(action);
        container.appendChild(btn);
    });
}

function setSendingState(sending) {
    isSending = sending;
    const sendBtn = document.getElementById('sendBtn');
    const sendIcon = sendBtn.querySelector('.send-icon');
    const spinner = sendBtn.querySelector('.send-spinner');
    sendBtn.disabled = sending;
    sendIcon.style.display = sending ? 'none' : 'block';
    spinner.style.display = sending ? 'block' : 'none';
}

async function sendMessage() {
    if (isSending) return;

    const input = document.getElementById('chatInput');
    const message = input.value.trim();
    if (!message) return;

    const welcome = document.querySelector('.welcome-message');
    if (welcome) {
        welcome.remove();
    }

    input.value = '';
    input.style.height = 'auto';

    addMessage(message, 'user', true);
    setSendingState(true);
    showTypingIndicator();

    try {
        const response = await fetch(`${INTEL_API_BASE}/ai/chat`, {
            method: 'POST',
            credentials: 'include',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                message: message,
                username: currentUser.username
            })
        });

        hideTypingIndicator();
        setSendingState(false);

        if (response.ok) {
            const data = await response.json();
            addMessage(data.reply, 'bot', true);
            updateAccountPill(data.accountNumber, data.balance, true);
            if (data.suggestedActions) {
                renderQuickActions(data.suggestedActions);
            }
        } else {
            addMessage('Sorry, I encountered an error processing your request. Please try again.', 'bot', true);
        }
    } catch (error) {
        hideTypingIndicator();
        setSendingState(false);
        addMessage('Network error. Please check your connection and try again.', 'bot', true);
    }
}

function addMessage(text, sender, scroll = true) {
    const chatMessages = document.getElementById('chatMessages');
    const messageDiv = document.createElement('div');
    messageDiv.className = `message ${sender}`;

    const avatar = sender === 'user'
        ? `<div class="message-avatar">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"></path>
                <circle cx="12" cy="7" r="4"></circle>
            </svg>
           </div>`
        : `<div class="message-avatar">${getAiRobotSvg(24)}</div>`;

    const time = new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
    const renderedBody = sender === 'bot' ? renderMarkdown(text) : `<p>${escapeHtml(text).replace(/\n/g, '<br>')}</p>`;

    const copyBtnHtml = sender === 'bot'
        ? `<button class="copy-btn" title="Copy response">
                <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                    <rect x="9" y="9" width="13" height="13" rx="2" ry="2"></rect>
                    <path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"></path>
                </svg>
                <span>Copy</span>
           </button>`
        : '';

    messageDiv.innerHTML = `
        ${avatar}
        <div class="message-content">
            <div class="message-text">${renderedBody}</div>
            <div class="message-header-meta">
                ${copyBtnHtml}
                <span class="message-time">${time}</span>
            </div>
        </div>
    `;

    if (sender === 'bot') {
        const copyBtn = messageDiv.querySelector('.copy-btn');
        copyBtn.addEventListener('click', () => copyText(text, copyBtn));
    }

    chatMessages.appendChild(messageDiv);
    if (scroll) {
        scrollToBottom(true);
    }
}

async function copyText(text, btn) {
    try {
        await navigator.clipboard.writeText(text);
        btn.classList.add('copied');
        btn.querySelector('span').textContent = 'Copied!';
        setTimeout(() => {
            btn.classList.remove('copied');
            btn.querySelector('span').textContent = 'Copy';
        }, 1800);
    } catch (_) {
        showToast('Unable to copy text', 'error');
    }
}

function showTypingIndicator() {
    const indicator = document.getElementById('typingIndicator');
    const statusEl = document.getElementById('aiThinkingStatus');
    let idx = 0;
    statusEl.textContent = THINKING_PHRASES[0];

    clearInterval(thinkingTimer);
    thinkingTimer = setInterval(() => {
        idx = (idx + 1) % THINKING_PHRASES.length;
        statusEl.textContent = THINKING_PHRASES[idx];
    }, 1500);

    indicator.style.display = 'flex';
    scrollToBottom(true);
}

function hideTypingIndicator() {
    clearInterval(thinkingTimer);
    document.getElementById('typingIndicator').style.display = 'none';
}

function scrollToBottom(smooth = true) {
    const chatMessages = document.getElementById('chatMessages');
    chatMessages.scrollTo({
        top: chatMessages.scrollHeight,
        behavior: smooth ? 'smooth' : 'auto'
    });
}

function showToast(message, type = 'info') {
    const container = document.getElementById('toastContainer');
    const toast = document.createElement('div');
    toast.className = `toast ${type}`;
    toast.textContent = message;
    container.appendChild(toast);
    setTimeout(() => {
        toast.style.opacity = '0';
        toast.style.transform = 'translateX(20px)';
        toast.style.transition = 'all 0.25s ease';
        setTimeout(() => toast.remove(), 260);
    }, 2800);
}

/* Safe Markdown-to-HTML Renderer */
function renderMarkdown(raw) {
    if (!raw) return '';

    let text = raw
        .replace(/\$(\s?\d[\d,]*(?:\.\d{1,2})?)/g, '₹$1')
        .replace(/\|\s*\|/g, '|\n|');
    const lines = text.split(/\r?\n/);

    let html = '';
    let i = 0;

    while (i < lines.length) {
        const line = lines[i].trim();

        if (!line) {
            i++;
            continue;
        }

        if (line.startsWith('|') && i + 1 < lines.length && /^\|?[\s:-]+\|[\s|:-]+$/.test(lines[i + 1].trim())) {
            const headers = parseTableRow(line);
            i += 2;
            const rows = [];
            while (i < lines.length && lines[i].trim().startsWith('|')) {
                rows.push(parseTableRow(lines[i].trim()));
                i++;
            }
            html += renderTableHtml(headers, rows);
            continue;
        }

        const headingMatch = line.match(/^(#{1,4})\s+(.+)$/);
        if (headingMatch) {
            const level = headingMatch[1].length;
            html += `<h${level}>${formatInline(headingMatch[2])}</h${level}>`;
            i++;
            continue;
        }

        if (/^[-*]\s+/.test(line)) {
            html += '<ul>';
            while (i < lines.length && /^[-*]\s+/.test(lines[i].trim())) {
                html += `<li>${formatInline(lines[i].trim().replace(/^[-*]\s+/, ''))}</li>`;
                i++;
            }
            html += '</ul>';
            continue;
        }

        if (/^\d+\.\s+/.test(line)) {
            html += '<ol>';
            while (i < lines.length && /^\d+\.\s+/.test(lines[i].trim())) {
                html += `<li>${formatInline(lines[i].trim().replace(/^\d+\.\s+/, ''))}</li>`;
                i++;
            }
            html += '</ol>';
            continue;
        }

        const paraLines = [];
        while (
            i < lines.length &&
            lines[i].trim() !== '' &&
            !lines[i].trim().startsWith('|') &&
            !/^#{1,4}\s+/.test(lines[i].trim()) &&
            !/^[-*]\s+/.test(lines[i].trim()) &&
            !/^\d+\.\s+/.test(lines[i].trim())
        ) {
            paraLines.push(formatInline(lines[i].trim()));
            i++;
        }
        html += `<p>${paraLines.join('<br>')}</p>`;
    }

    return html;
}

function parseTableRow(rowLine) {
    return rowLine
        .replace(/^\|/, '')
        .replace(/\|$/, '')
        .split('|')
        .map(cell => cell.trim());
}

function renderTableHtml(headers, rows) {
    const ths = headers.map(h => `<th>${formatInline(h)}</th>`).join('');
    const trs = rows.map(row => {
        const tds = headers.map((_, idx) => {
            const cell = row[idx] !== undefined ? row[idx] : '';
            return `<td>${formatTableCell(cell)}</td>`;
        }).join('');
        return `<tr>${tds}</tr>`;
    }).join('');

    return `<div class="table-scroll"><table class="md-table"><thead><tr>${ths}</tr></thead><tbody>${trs}</tbody></table></div>`;
}

function formatTableCell(cell) {
    const upper = cell.toUpperCase();
    if (upper.includes('SUCCESS') || upper.includes('COMPLETED')) {
        return `<span class="status-badge success">${escapeHtml(cell.replace(/✅/g, '').trim())}</span>`;
    }
    if (upper.includes('FAIL') || upper.includes('ERROR') || upper.includes('REJECT')) {
        return `<span class="status-badge failed">${escapeHtml(cell.replace(/❌/g, '').trim())}</span>`;
    }
    if (upper.includes('PENDING')) {
        return `<span class="status-badge pending">${escapeHtml(cell)}</span>`;
    }
    return formatInline(cell);
}

function formatInline(text) {
    let escaped = escapeHtml(text);
    escaped = escaped.replace(/`([^`]+)`/g, '<code>$1</code>');
    escaped = escaped.replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>');
    escaped = escaped.replace(/\*([^*]+)\*/g, '<em>$1</em>');
    return escaped;
}

function escapeHtml(text) {
    const div = document.createElement('div');
    div.textContent = text;
    return div.innerHTML;
}

const analyzingTimers = {};

function getInvestigatorIllustrationSvg() {
    return `
        <div class="editorial-illus-wrap" title="AI Compliance Investigator">
            <svg width="74" height="74" viewBox="0 0 120 120" fill="none" xmlns="http://www.w3.org/2000/svg">
                <!-- Rising Arrow -->
                <path class="illus-arrow" d="M26 38 C50 32, 72 22, 88 12 L80 10 M88 12 L86 20" stroke="#1e293b" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"/>
                <path class="illus-arrow" d="M98 78 V48 M98 48 L92 54 M98 48 L104 54" stroke="#f59e0b" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/>
                <!-- Lightbulb -->
                <g class="illus-bulb">
                    <circle cx="20" cy="48" r="9" fill="#fde047" stroke="#1e293b" stroke-width="2.2"/>
                    <path d="M17 57 H23" stroke="#1e293b" stroke-width="2.2" stroke-linecap="round"/>
                    <path d="M20 35 V32 M10 42 L7 40 M30 42 L33 40" stroke="#1e293b" stroke-width="1.8" stroke-linecap="round"/>
                </g>
                <!-- Rotating Gears -->
                <g class="illus-gear">
                    <circle cx="84" cy="44" r="9" fill="#fde68a" stroke="#1e293b" stroke-width="2.2"/>
                    <circle cx="84" cy="44" r="3.5" fill="#fffbeb" stroke="#1e293b" stroke-width="1.8"/>
                    <path d="M84 32 V35 M84 53 V56 M72 44 H75 M93 44 H96" stroke="#1e293b" stroke-width="2.2" stroke-linecap="round"/>
                </g>
                <g class="illus-gear-rev">
                    <circle cx="96" cy="96" r="8" fill="#fde68a" stroke="#1e293b" stroke-width="2"/>
                    <circle cx="96" cy="96" r="3" fill="#fffbeb" stroke="#1e293b" stroke-width="1.6"/>
                    <path d="M96 85 V88 M96 104 V107 M85 96 H88 M104 96 H107" stroke="#1e293b" stroke-width="2" stroke-linecap="round"/>
                </g>
                <!-- Compliance Star Shield -->
                <path d="M100 18 L112 22 V31 C112 38 106 43 100 45 C94 43 88 38 88 31 V22 L100 18 Z" fill="#ffffff" stroke="#1e293b" stroke-width="2"/>
                <polygon points="100,24 102,29 107,29 103,32 104,37 100,34 96,37 97,32 93,29 98,29" fill="#facc15" stroke="#1e293b" stroke-width="1.2"/>
                <!-- Checklist Scroll -->
                <rect x="14" y="80" width="26" height="24" rx="4" fill="#fef3c7" stroke="#1e293b" stroke-width="2"/>
                <path d="M19 88 L22 91 L26 86 M29 89 H36 M19 96 L22 99 L26 94 M29 97 H36" stroke="#1e293b" stroke-width="1.8" stroke-linecap="round"/>
                <!-- Investigator Character -->
                <circle cx="56" cy="30" r="8" fill="#ffffff" stroke="#1e293b" stroke-width="2.2"/>
                <path d="M50 26 C52 21, 61 21, 63 26" stroke="#1e293b" stroke-width="3" stroke-linecap="round"/>
                <path d="M46 42 H66 L69 68 H44 Z" fill="#1e293b"/>
                <path d="M56 42 L54 56 L56 60 L58 56 Z" fill="#fde047"/>
                <!-- Briefcase -->
                <rect x="68" y="60" width="20" height="15" rx="3" fill="#1e293b"/>
                <path d="M74 60 V56 H82 V60" stroke="#1e293b" stroke-width="2"/>
                <line x1="68" y1="67" x2="88" y2="67" stroke="#fde047" stroke-width="1.5"/>
                <!-- Walking Legs -->
                <path d="M50 68 L42 96 M62 68 L70 96" stroke="#1e293b" stroke-width="4" stroke-linecap="round"/>
            </svg>
        </div>
    `;
}

function buildAnalyzingBannerHtml(title, subtitle) {
    return `
        <div class="ai-analyzing-banner">
            ${getInvestigatorIllustrationSvg()}
            <div class="ai-thinking-text-group" style="flex:1;">
                <div class="ai-thinking-title"><span class="analyzing-status-text">${escapeHtml(title)}</span></div>
                <div class="ai-analyzing-sub">${escapeHtml(subtitle)}</div>
                <div class="ai-neural-wave" style="margin-top:6px;">
                    <span></span><span></span><span></span><span></span><span></span><span></span><span></span>
                </div>
            </div>
        </div>
    `;
}

function startAnalyzingCard(containerId, phrases, subtitle) {
    const el = document.getElementById(containerId);
    if (!el) return;
    el.style.display = 'block';
    el.innerHTML = buildAnalyzingBannerHtml(phrases[0], subtitle);
    clearInterval(analyzingTimers[containerId]);
    let idx = 0;
    analyzingTimers[containerId] = setInterval(() => {
        idx = (idx + 1) % phrases.length;
        const textEl = el.querySelector('.analyzing-status-text');
        if (textEl) textEl.textContent = phrases[idx];
    }, 1800);
}

function stopAnalyzingCard(containerId, hideContainer = true) {
    clearInterval(analyzingTimers[containerId]);
    delete analyzingTimers[containerId];
    if (hideContainer) {
        const el = document.getElementById(containerId);
        if (el) el.style.display = 'none';
    }
}

/* ==================== TAB 2: POLICY COPILOT (RAG) ==================== */
async function ingestPolicyFile() {
    const fileInput = document.getElementById('policyFileInput');
    const category = document.getElementById('policyCategory').value;
    const effectiveDate = document.getElementById('policyEffectiveDate').value;

    if (!fileInput.files || !fileInput.files[0]) {
        showToast('Please select a policy PDF or document first', 'error');
        return;
    }

    const formData = new FormData();
    formData.append('file', fileInput.files[0]);
    formData.append('category', category);
    formData.append('effectiveDate', effectiveDate);

    startAnalyzingCard('ingestAnalyzingBox', [
        'Extracting PDF text with Apache Tika...',
        'Chunking policy with TokenTextSplitter...',
        'Generating in-memory ONNX (all-MiniLM-L6-v2) vectors...',
        'Persisting policy vectors into MongoDB...'
    ], `Category: ${category} · Effective: ${effectiveDate}`);

    try {
        const res = await fetch(`${INTEL_API_BASE}/copilot/ingest`, {
            method: 'POST',
            body: formData
        });
        stopAnalyzingCard('ingestAnalyzingBox');
        if (!res.ok) {
            const errBody = await res.json().catch(() => ({}));
            throw new Error(errBody.error || `HTTP ${res.status}`);
        }
        const data = await res.json();
        fileInput.value = '';
        showToast(`Ingested ${data.chunksStored} chunks (${data.category})`, 'success');
    } catch (err) {
        stopAnalyzingCard('ingestAnalyzingBox');
        showToast(`Policy file ingestion failed: ${err.message}`, 'error');
    }
}

async function ingestPolicyText() {
    const title = document.getElementById('policyTitleInput').value.trim();
    const content = document.getElementById('policyTextInput').value.trim();
    const category = document.getElementById('policyCategory').value;
    const effectiveDate = document.getElementById('policyEffectiveDate').value;

    if (!title || !content) {
        showToast('Please enter both policy title and content', 'error');
        return;
    }

    startAnalyzingCard('ingestAnalyzingBox', [
        'Splitting policy text into token chunks...',
        'Computing in-memory ONNX embeddings...',
        'Saving policy vectors to MongoDB...'
    ], `Title: ${title}`);

    try {
        const res = await fetch(`${INTEL_API_BASE}/copilot/ingest/text`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ title, content, category, effectiveDate })
        });
        stopAnalyzingCard('ingestAnalyzingBox');
        if (!res.ok) {
            const errBody = await res.json().catch(() => ({}));
            throw new Error(errBody.error || `HTTP ${res.status}`);
        }
        const data = await res.json();
        document.getElementById('policyTitleInput').value = '';
        document.getElementById('policyTextInput').value = '';
        showToast(`Vectorized ${data.chunksStored} chunks into MongoDB`, 'success');
    } catch (err) {
        stopAnalyzingCard('ingestAnalyzingBox');
        showToast(`Policy text ingestion failed: ${err.message}`, 'error');
    }
}

let copilotAbortController = null;

function setCopilotStreamingUi(streaming) {
    const playBtn = document.getElementById('copilotPlayBtn');
    const stopBtn = document.getElementById('copilotStopBtn');
    if (playBtn) playBtn.style.display = streaming ? 'none' : 'flex';
    if (stopBtn) stopBtn.style.display = streaming ? 'flex' : 'none';
}

function stopPolicyCopilot() {
    if (copilotAbortController) {
        copilotAbortController.abort();
        copilotAbortController = null;
    }
    setCopilotStreamingUi(false);
    const badge = document.getElementById('copilotGroundBadge');
    if (badge) {
        badge.className = 'status-badge pending';
        badge.textContent = 'STOPPED BY USER';
    }
    showToast('Policy query stopped', 'info');
}

async function queryPolicyCopilot() {
    const question = document.getElementById('copilotQuestionInput').value.trim();
    const category = document.getElementById('queryCategoryFilter').value;
    if (!question) return;

    if (copilotAbortController) {
        copilotAbortController.abort();
    }
    copilotAbortController = new AbortController();
    setCopilotStreamingUi(true);

    const resultBox = document.getElementById('copilotResultBox');
    const badge = document.getElementById('copilotGroundBadge');
    const answerEl = document.getElementById('copilotAnswerText');
    const timeEl = document.getElementById('copilotTime');

    resultBox.style.display = 'block';
    badge.className = 'status-badge pending';
    badge.textContent = 'ANALYZING POLICY...';
    answerEl.innerHTML = buildAnalyzingBannerHtml(
        'Searching MongoDB VectorStore & verifying grounding...',
        'RetrievalAugmentationAdvisor (strict INSUFFICIENT_POLICY_CONTEXT mode)'
    );

    try {
        const res = await fetch(`${INTEL_API_BASE}/copilot/query/stream`, {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
                'Accept': 'text/event-stream'
            },
            signal: copilotAbortController.signal,
            body: JSON.stringify({ question, category: category || null })
        });
        if (!res.ok || !res.body) throw new Error(`HTTP ${res.status}`);

        const reader = res.body.getReader();
        const decoder = new TextDecoder('utf-8');
        let buffer = '';
        let accumulated = '';
        let currentEvent = 'message';
        let matchedChunks = 0;

        while (true) {
            const { value, done } = await reader.read();
            if (done) break;
            buffer += decoder.decode(value, { stream: true });

            const lines = buffer.split(/\r?\n/);
            buffer = lines.pop() || '';

            for (const line of lines) {
                if (line.startsWith('event:')) {
                    currentEvent = line.slice(6).trim();
                } else if (line.startsWith('data:')) {
                    const rawData = line.slice(5).trim();
                    if (!rawData) continue;
                    try {
                        const payload = JSON.parse(rawData);
                        if (currentEvent === 'meta') {
                            matchedChunks = payload.matchedChunks || 0;
                            badge.className = payload.grounded ? 'status-badge success' : 'status-badge failed';
                            badge.textContent = payload.grounded
                                ? `STREAMING (${matchedChunks} CHUNKS)`
                                : 'INSUFFICIENT_POLICY_CONTEXT';
                            if (payload.grounded) {
                                answerEl.innerHTML = '<p>Streaming grounded policy answer...</p>';
                            }
                        } else if (currentEvent === 'chunk' && payload.text) {
                            accumulated += payload.text;
                            answerEl.innerHTML = renderMarkdown(accumulated);
                        } else if (currentEvent === 'done') {
                            const isGrounded = payload.grounded && !accumulated.toUpperCase().includes('INSUFFICIENT_POLICY_CONTEXT');
                            badge.className = isGrounded ? 'status-badge success' : 'status-badge failed';
                            badge.textContent = isGrounded
                                ? `GROUNDED IN POLICY (${matchedChunks} CHUNKS)`
                                : 'INSUFFICIENT_POLICY_CONTEXT';
                            timeEl.textContent = new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
                        }
                    } catch (_) {
                        // Ignore partial/non-JSON SSE lines
                    }
                }
            }
        }
    } catch (err) {
        if (err.name === 'AbortError') {
            timeEl.textContent = new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
            return;
        }
        badge.className = 'status-badge failed';
        badge.textContent = 'ERROR';
        answerEl.textContent = `Unable to reach Policy Copilot service: ${err.message}`;
    } finally {
        copilotAbortController = null;
        setCopilotStreamingUi(false);
    }
}

/* ==================== TAB 3: ANOMALY TRIAGE ==================== */
async function loadAnomalyAssessments() {
    const container = document.getElementById('triageList');
    container.innerHTML = buildAnalyzingBannerHtml(
        'Analyzing 90-day MongoDB aggregations & RiskAssessments...',
        'Checking spend spikes, 1-hour velocity, and new-payee flags'
    );

    try {
        const accParam = currentAccountNumber && currentAccountNumber !== 'N/A'
            ? `?accountNumber=${encodeURIComponent(currentAccountNumber)}`
            : '';
        const res = await fetch(`${INTEL_API_BASE}/triage/assessments${accParam}`);
        if (!res.ok) throw new Error('Failed to load assessments');
        const records = await res.json();

        if (!records.length) {
            container.innerHTML = '<div class="holo-card"><p class="panel-subtitle">No flagged anomalies recorded yet for this account.</p></div>';
            return;
        }

        container.innerHTML = records.map(r => {
            const a = r.assessment || {};
            const m = r.metrics || {};
            const score = typeof a.score === 'number' ? a.score : 0;
            const riskLevel = score >= 75 ? 'high' : score >= 45 ? 'medium' : 'low';
            const isFallback = (a.reasoning || '').includes('[RULE_BASED_FALLBACK]');
            const engineBadge = isFallback
                ? '<span class="status-badge pending" title="Resilience4j Circuit Breaker Fallback">RULE-BASED FALLBACK</span>'
                : '<span class="status-badge success">SPRING AI SCORED</span>';
            const holdBadge = a.requiresHold
                ? '<span class="status-badge failed">REQUIRES HOLD</span>'
                : '<span class="status-badge pending">MONITOR</span>';
            const avgLabel = m.txCount90Days === 0
                ? `${formatCurrency(0)} <small style="opacity:0.75;">(Cold-start)</small>`
                : formatCurrency(m.avg90DaySpend || 0);
            const timeLabel = r.triagedAt ? new Date(r.triagedAt).toLocaleString() : '--';
            const routeLabel = `${r.sourceAccount || '--'} → ${r.destinationAccount || '--'}`;

            return `
                <div class="holo-card">
                    <div class="holo-card-header">
                        <div>
                            <h3>${escapeHtml(r.transactionReference)} · ${formatCurrency(r.amount)}</h3>
                            <span class="message-time">${escapeHtml(routeLabel)} · ${escapeHtml(timeLabel)}</span>
                        </div>
                        <div style="display:flex; gap:8px; align-items:center; flex-wrap:wrap;">
                            <span class="holo-tag">${escapeHtml(a.category || 'ANOMALY')}</span>
                            ${engineBadge}
                            ${holdBadge}
                        </div>
                    </div>
                    <div class="meta-grid">
                        <div class="meta-item">
                            <span>Risk Score</span>
                            <strong>${a.score ?? '--'} / 100</strong>
                            <div class="risk-bar-track"><div class="risk-bar-fill ${riskLevel}" style="width:${Math.min(Math.max(score, 0), 100)}%"></div></div>
                        </div>
                        <div class="meta-item"><span>90-Day Avg Spend</span><strong>${avgLabel}</strong></div>
                        <div class="meta-item"><span>1h Velocity</span><strong>${m.velocity1Hour ?? 0} txns</strong></div>
                        <div class="meta-item"><span>New Payee</span><strong>${m.newPayee ? 'YES' : 'NO'}</strong></div>
                    </div>
                    <p class="panel-subtitle">${escapeHtml(a.reasoning || '')}</p>
                    <div class="form-row" style="justify-content:flex-end;">
                        <button class="holo-btn secondary" onclick="openDisputeFromTriage('${escapeHtml(r.transactionReference)}', '${r.amount}', '${escapeHtml(r.destinationAccount || '')}')">
                            Raise Dispute for This Transaction
                        </button>
                    </div>
                </div>
            `;
        }).join('');
    } catch (err) {
        container.innerHTML = '<div class="holo-card"><p class="panel-subtitle">Could not load anomaly assessments. Ensure ai-intelligence-service (:8083) is running.</p></div>';
    }
}

function openDisputeFromTriage(txRef, amount, destinationAccount) {
    switchMode('disputes');
    const claimInput = document.getElementById('disputeClaimInput');
    if (claimInput) {
        claimInput.value = `I did not authorize transaction ${txRef} of ₹${amount} to ${destinationAccount}`;
        claimInput.focus();
    }
}

/* ==================== TAB 4: DISPUTE RESOLUTION ==================== */
async function submitDispute() {
    const input = document.getElementById('disputeClaimInput');
    const description = input.value.trim();
    const accountNumber = currentAccountNumber && currentAccountNumber !== 'N/A' ? currentAccountNumber : 'ACC001';

    if (!description) {
        showToast('Please describe the disputed transaction', 'error');
        return;
    }

    const btn = document.getElementById('submitDisputeBtn');
    btn.disabled = true;
    startAnalyzingCard('disputeAnalyzingBox', [
        'AI Agent calling @Tool getAccountProfile...',
        'Inspecting @Tool getRecentTransactions...',
        'Checking @Tool checkDeviceHistory...',
        'Cross-referencing RAG Dispute Policy...',
        'Drafting structured resolution ticket...'
    ], `Account: ${accountNumber} · Autonomous OpenFeign + RAG Investigation`);

    try {
        const res = await fetch(`${INTEL_API_BASE}/disputes/submit`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ accountNumber, description })
        });
        btn.disabled = false;
        stopAnalyzingCard('disputeAnalyzingBox');
        if (!res.ok) {
            const errBody = await res.json().catch(() => ({}));
            throw new Error(errBody.error || `HTTP ${res.status}`);
        }
        const ticket = await res.json();
        input.value = '';
        showToast(`Drafted ticket ${ticket.ticketId} (${ticket.approvalStatus})`, 'success');
        await loadDisputeTickets();
    } catch (err) {
        btn.disabled = false;
        stopAnalyzingCard('disputeAnalyzingBox');
        showToast(`Dispute submission failed: ${err.message}`, 'error');
    }
}

async function loadDisputeTickets() {
    const container = document.getElementById('disputesList');
    container.innerHTML = '<div class="holo-card"><p class="panel-subtitle">Loading drafted dispute tickets...</p></div>';

    try {
        const accParam = currentAccountNumber && currentAccountNumber !== 'N/A'
            ? `?accountNumber=${encodeURIComponent(currentAccountNumber)}`
            : '';
        const res = await fetch(`${INTEL_API_BASE}/disputes${accParam}`);
        if (!res.ok) throw new Error('Failed to load disputes');
        const tickets = await res.json();

        if (!tickets.length) {
            container.innerHTML = '<div class="holo-card"><p class="panel-subtitle">No dispute tickets submitted yet.</p></div>';
            return;
        }

        container.innerHTML = tickets.map(t => {
            const statusClass = t.approvalStatus === 'APPROVED' ? 'success'
                : t.approvalStatus === 'REJECTED' ? 'failed' : 'pending';
            const actionsHtml = t.approvalStatus === 'PENDING_HUMAN_APPROVAL'
                ? `<div class="form-row" style="margin-top:6px;">
                        <button class="holo-btn approve" onclick="decideDispute('${escapeHtml(t.ticketId)}', true)">Approve Ticket</button>
                        <button class="holo-btn danger" onclick="decideDispute('${escapeHtml(t.ticketId)}', false)">Reject Ticket</button>
                   </div>`
                : '';

            const indicatorsHtml = (t.riskIndicators && t.riskIndicators.length)
                ? `<div class="quick-actions" style="margin:6px 0 0;">${t.riskIndicators.map(ind => `<span class="holo-tag">${escapeHtml(ind)}</span>`).join('')}</div>`
                : '';
            const reviewerHtml = t.reviewerNotes
                ? `<p class="panel-subtitle"><strong>Reviewer Notes:</strong> ${escapeHtml(t.reviewerNotes)}</p>`
                : '';

            return `
                <div class="holo-card">
                    <div class="holo-card-header">
                        <h3>${escapeHtml(t.ticketId)} · ${escapeHtml(t.disputedTransactionReference || 'UNMATCHED')}</h3>
                        <div style="display:flex; gap:8px; align-items:center;">
                            <span class="holo-tag">${escapeHtml(t.category || 'DISPUTE')}</span>
                            <span class="status-badge ${statusClass}">${escapeHtml(t.approvalStatus)}</span>
                        </div>
                    </div>
                    <p class="panel-subtitle"><strong>Claim:</strong> ${escapeHtml(t.customerClaim)}</p>
                    <div class="meta-grid">
                        <div class="meta-item"><span>Amount</span><strong>${t.disputedAmount != null ? formatCurrency(t.disputedAmount) : '--'}</strong></div>
                        <div class="meta-item"><span>Recommended Action</span><strong>${escapeHtml(t.recommendedAction || '--')}</strong></div>
                        <div class="meta-item"><span>Policy Cited</span><strong>${escapeHtml(t.policyReference || '--')}</strong></div>
                    </div>
                    <p class="panel-subtitle"><strong>AI Investigation:</strong> ${escapeHtml(t.investigationSummary || '')}</p>
                    ${indicatorsHtml}
                    ${reviewerHtml}
                    ${actionsHtml}
                </div>
            `;
        }).join('');
    } catch (err) {
        container.innerHTML = '<div class="holo-card"><p class="panel-subtitle">Could not load dispute tickets.</p></div>';
    }
}

async function decideDispute(ticketId, approved) {
    try {
        const res = await fetch(`${INTEL_API_BASE}/disputes/${encodeURIComponent(ticketId)}/decision`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                approved,
                reviewerNotes: approved ? 'Approved by compliance reviewer in UI' : 'Rejected by compliance reviewer in UI'
            })
        });
        if (!res.ok) {
            const errBody = await res.json().catch(() => ({}));
            throw new Error(errBody.error || `HTTP ${res.status}`);
        }
        showToast(`Ticket ${ticketId} ${approved ? 'APPROVED' : 'REJECTED'}`, 'success');
        await loadDisputeTickets();
    } catch (err) {
        showToast(`Could not update ticket: ${err.message}`, 'error');
    }
}
