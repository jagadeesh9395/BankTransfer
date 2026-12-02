const API_BASE = '/api/v1';
let currentUser = null;
let lastKnownBalance = null;
let isSending = false;

window.addEventListener('DOMContentLoaded', async function () {
    const userStr = sessionStorage.getItem('user');
    if (!userStr) {
        window.location.href = 'index.html';
        return;
    }

    currentUser = JSON.parse(userStr);
    document.getElementById('userName').textContent = currentUser.username;

    initTheme();
    initTextareaAutoResize();
    initScrollListener();

    await syncContextFromBackend();
    document.getElementById('chatInput').focus();
});

function initTheme() {
    const saved = localStorage.getItem('bank_ai_theme');
    if (saved === 'dark') {
        document.body.classList.add('dark-theme');
        document.getElementById('themeIconSun').style.display = 'block';
        document.getElementById('themeIconMoon').style.display = 'none';
    }
}

function toggleTheme() {
    const isDark = document.body.classList.toggle('dark-theme');
    localStorage.setItem('bank_ai_theme', isDark ? 'dark' : 'light');
    document.getElementById('themeIconSun').style.display = isDark ? 'block' : 'none';
    document.getElementById('themeIconMoon').style.display = isDark ? 'none' : 'block';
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
        const res = await fetch(`${API_BASE}/ai/context?username=${encodeURIComponent(currentUser.username)}`, {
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

function updateAccountPill(accountNumber, balance, animateChange = true) {
    const accEl = document.getElementById('headerAccountNumber');
    const balEl = document.getElementById('headerBalance');
    const pillEl = document.getElementById('accountPill');

    if (accountNumber) {
        accEl.textContent = accountNumber;
    }

    if (typeof balance === 'number') {
        const formatted = formatCurrency(balance);
        const changed = lastKnownBalance !== null && Math.abs(lastKnownBalance - balance) > 0.001;
        balEl.textContent = formatted;
        lastKnownBalance = balance;

        if (animateChange && changed) {
            pillEl.classList.remove('balance-updated');
            void pillEl.offsetWidth; // trigger reflow
            pillEl.classList.add('balance-updated');
            showToast(`Balance updated: ${formatted}`, 'success');
        }
    }
}

function formatCurrency(amount) {
    return new Intl.NumberFormat('en-US', {
        style: 'currency',
        currency: 'USD'
    }).format(amount);
}

function showWelcomeMessage(displayName) {
    const chatMessages = document.getElementById('chatMessages');
    chatMessages.innerHTML = '';

    const welcomeDiv = document.createElement('div');
    welcomeDiv.className = 'welcome-message';
    welcomeDiv.innerHTML = `
        <div class="welcome-badge">AI Banking Ready</div>
        <h3>Welcome back, ${escapeHtml(displayName)}!</h3>
        <p>I'm synced with your live account. Ask me anything or pick a quick action below.</p>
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
        const res = await fetch(`${API_BASE}/ai/history?username=${encodeURIComponent(currentUser.username)}`, {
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

    // Remove welcome screen on first message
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
        const response = await fetch(`${API_BASE}/ai/chat`, {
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
        : `<div class="message-avatar">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <path d="M12 2L14.8 8.5L21.5 9.3L16.4 13.8L17.9 20.5L12 16.9L6.1 20.5L7.6 13.8L2.5 9.3L9.2 8.5L12 2Z"></path>
            </svg>
           </div>`;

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
    document.getElementById('typingIndicator').style.display = 'flex';
    scrollToBottom(true);
}

function hideTypingIndicator() {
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

/* Safe Markdown-to-HTML Renderer (handles tables, lists, bold, italic, code, headings, status badges) */
function renderMarkdown(raw) {
    if (!raw) return '';

    // Normalize flattened "||" table rows if an LLM outputs a table on one line
    let text = raw.replace(/\|\s*\|/g, '|\n|');
    const lines = text.split(/\r?\n/);

    let html = '';
    let i = 0;

    while (i < lines.length) {
        const line = lines[i].trim();

        if (!line) {
            i++;
            continue;
        }

        // Markdown Table detection: header line with pipes followed by separator line |---|
        if (line.startsWith('|') && i + 1 < lines.length && /^\|?[\s:-]+\|[\s|:-]+$/.test(lines[i + 1].trim())) {
            const headers = parseTableRow(line);
            i += 2; // skip header and separator
            const rows = [];
            while (i < lines.length && lines[i].trim().startsWith('|')) {
                rows.push(parseTableRow(lines[i].trim()));
                i++;
            }
            html += renderTableHtml(headers, rows);
            continue;
        }

        // Headings
        const headingMatch = line.match(/^(#{1,4})\s+(.+)$/);
        if (headingMatch) {
            const level = headingMatch[1].length;
            html += `<h${level}>${formatInline(headingMatch[2])}</h${level}>`;
            i++;
            continue;
        }

        // Unordered list
        if (/^[-*]\s+/.test(line)) {
            html += '<ul>';
            while (i < lines.length && /^[-*]\s+/.test(lines[i].trim())) {
                html += `<li>${formatInline(lines[i].trim().replace(/^[-*]\s+/, ''))}</li>`;
                i++;
            }
            html += '</ul>';
            continue;
        }

        // Ordered list
        if (/^\d+\.\s+/.test(line)) {
            html += '<ol>';
            while (i < lines.length && /^\d+\.\s+/.test(lines[i].trim())) {
                html += `<li>${formatInline(lines[i].trim().replace(/^\d+\.\s+/, ''))}</li>`;
                i++;
            }
            html += '</ol>';
            continue;
        }

        // Paragraph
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
    // Inline code
    escaped = escaped.replace(/`([^`]+)`/g, '<code>$1</code>');
    // Bold
    escaped = escaped.replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>');
    // Italic
    escaped = escaped.replace(/\*([^*]+)\*/g, '<em>$1</em>');
    return escaped;
}

function escapeHtml(text) {
    const div = document.createElement('div');
    div.textContent = text;
    return div.innerHTML;
}
