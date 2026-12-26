/**
 * Authentication & Login View - Clean Two-Option Design (Patient | Department)
 */
const DEPARTMENT_ROLES = [
  { role: 'admin', label: 'Admin' },
  { role: 'doctor', label: 'Doctor' },
  { role: 'staff', label: 'Staff / Nurse' },
  { role: 'lab_staff', label: 'Lab Staff' },
  { role: 'pharmacist', label: 'Pharmacist' },
  { role: 'accountant', label: 'Accountant' }
];

const LoginView = {
  currentTab: 'password', // 'password' | 'otp' | 'biometric' | 'register' | 'first_password'
  portalType: 'patient', // 'patient' | 'department'
  departmentRole: 'doctor',
  _pendingTempPassword: '',
  otpState: {
    identifier: '',
    secondary: '',
    email: '',
    phone: '',
    step: 'request',
    sentCode: '',
    demoMode: false,
    emailMask: '',
    phoneMask: '',
    channels: null
  },
  biometricState: {
    email: '',
    status: 'idle',
    message: 'Touch the sensor or tap below to sign in'
  },

  render() {
    return `
      <div class="login-page-shell">
        <div class="login-card login-card-simple">
          <div class="login-brand-minimal">
            <div class="login-logo-mark">🏥</div>
            <h2 class="login-brand-title">Metro General</h2>
            <p class="login-brand-sub">Hospital Portal</p>
          </div>

          <div id="auth-tab-content">
            ${this.renderTabContent()}
          </div>
        </div>
      </div>
    `;
  },

  renderTabContent() {
    if (this.currentTab === 'first_password') return this.renderFirstPasswordTab();
    if (this.currentTab === 'patient_password') return this.renderPatientPasswordTab();
    if (this.currentTab === 'otp') return this.renderOtpTab();
    if (this.currentTab === 'biometric') return this.renderBiometricTab();
    if (this.currentTab === 'register') return this.renderRegisterTab();
    return this.renderPasswordTab();
  },

  switchTab(tab) {
    this.currentTab = tab;
    const container = document.getElementById('auth-tab-content');
    if (container) container.innerHTML = this.renderTabContent();
  },

  selectPortal(type) {
    this.portalType = type === 'department' ? 'department' : 'patient';
    const container = document.getElementById('auth-tab-content');
    if (container && this.currentTab === 'password') {
      container.innerHTML = this.renderPasswordTab();
    }
  },

  getRoleLabel(role) {
    if (role === 'patient') return 'Patient';
    return (DEPARTMENT_ROLES.find(r => r.role === role) || { label: role || 'User' }).label;
  },

  routeAfterLogin() {
    const role = api.user?.role;
    App.navigate(role === 'lab_staff' ? 'lab' : role === 'pharmacist' ? 'pharmacy' : 'dashboard');
  },

  // --- Main Two-Option Sign In (Patient = OTP default | Department = Password) ---
  renderPasswordTab() {
    const isDept = this.portalType === 'department';
    return `
      <div class="login-two-toggle" role="tablist" aria-label="Sign in portal">
        <button type="button" class="login-toggle-btn ${!isDept ? 'active' : ''}" role="tab" aria-selected="${!isDept}" onclick="LoginView.selectPortal('patient')">
          Patient
        </button>
        <button type="button" class="login-toggle-btn ${isDept ? 'active' : ''}" role="tab" aria-selected="${isDept}" onclick="LoginView.selectPortal('department')">
          Department
        </button>
      </div>

      ${!isDept ? this.renderPatientOtpEntry() : `
        <form id="login-form" onsubmit="LoginView.handleSubmit(event)">
          <div class="form-group">
            <label class="form-label" for="login-dept-role">Department</label>
            <select id="login-dept-role" class="form-select" onchange="LoginView.departmentRole = this.value">
              ${DEPARTMENT_ROLES.map(r => `
                <option value="${r.role}" ${this.departmentRole === r.role ? 'selected' : ''}>${r.label}</option>
              `).join('')}
            </select>
          </div>

          <div class="form-group">
            <label class="form-label" for="login-email">Email</label>
            <input type="email" id="login-email" class="form-input" placeholder="staff@hospital.org" autocomplete="email" required value="">
          </div>

          <div class="form-group">
            <label class="form-label" for="login-password">Password</label>
            <input type="password" id="login-password" class="form-input" placeholder="Enter password" autocomplete="current-password" required value="">
          </div>

          <div id="login-error" class="login-error-msg"></div>

          <button type="submit" id="login-submit-btn" class="btn btn-primary login-submit-btn">
            Department Sign In
          </button>

          <div class="login-alt-links">
            <button type="button" class="login-text-link" onclick="LoginView.switchTab('otp')">OTP Login</button>
            <span class="login-dot">·</span>
            <button type="button" class="login-text-link" onclick="LoginView.switchTab('biometric')">Touch ID</button>
          </div>
          <div style="text-align: center; margin-top: 0.65rem; font-size: 0.74rem; color: #64748b;">
            Department IDs & initial passwords are created by Admin only.
          </div>
        </form>
      `}
    `;
  },

  renderPatientOtpEntry() {
    if (this.otpState.step === 'verify') {
      const targets = [this.otpState.emailMask || this.otpState.email, this.otpState.phoneMask || this.otpState.phone].filter(Boolean);
      const targetLabel = targets.join(' & ') || this.otpState.identifier;
      return `
        <p style="font-size: 0.8rem; color: #64748b; text-align: center; margin-bottom: 0.75rem;">
          OTP sent to <strong>${this.escapeHtml(targetLabel)}</strong>
        </p>

        <div class="otp-dispatch-pill">
          <div style="display: flex; justify-content: space-between; align-items: center; font-weight: 700;">
            <span>${this.otpState.demoMode ? 'Demo OTP Active' : 'OTP Dispatched'}</span>
            <span class="badge badge-success" style="font-size: 0.65rem;">Valid 5m</span>
          </div>
          ${this.renderOtpChannels()}
          ${this.otpState.sentCode ? `
            <div style="margin-top: 0.45rem;">
              Code: <strong style="font-size: 1.1rem; letter-spacing: 0.15em; color: var(--primary);">${this.escapeHtml(this.otpState.sentCode)}</strong>
            </div>
          ` : ''}
        </div>

        <form onsubmit="LoginView.handleVerifyOtp(event)">
          <div class="form-group">
            <div class="otp-inputs-grid">
              <input type="text" maxlength="6" inputmode="numeric" autocomplete="one-time-code" id="otp-full-code" class="form-input otp-full-code-input" value="${this.escapeHtml(this.otpState.sentCode)}" placeholder="6-digit OTP" required>
            </div>
          </div>

          <div id="otp-verify-error" class="login-error-msg"></div>

          <button type="submit" id="otp-verify-btn" class="btn btn-primary login-submit-btn">Verify OTP & Sign In</button>

          <div class="otp-actions-row" style="margin-top: 0.9rem;">
            <button type="button" class="login-text-link" onclick="LoginView.resetOtpStep()">← Change ID / Phone / Email</button>
            <button type="button" class="login-text-link is-primary" onclick="LoginView.resendOtp()">Resend OTP</button>
          </div>
        </form>
      `;
    }

    return `
      <form onsubmit="LoginView.handleRequestOtp(event)">
        <div class="form-group">
          <label class="form-label" for="otp-identifier">Mobile No., Email ID, or Unique Patient ID</label>
          <input type="text" id="otp-identifier" class="form-input" value="${this.escapeHtml(this.otpState.identifier)}" placeholder="e.g. 9876543210, email@example.com, PAT-1001" required>
        </div>

        <div id="otp-req-error" class="login-error-msg"></div>

        <button type="submit" id="otp-send-btn" class="btn btn-primary login-submit-btn">
          Send OTP
        </button>

        <div class="login-alt-links">
          <button type="button" class="login-text-link" onclick="LoginView.switchTab('patient_password')">Use Password</button>
          <span class="login-dot">·</span>
          <button type="button" class="login-text-link" onclick="LoginView.switchTab('biometric')">Touch ID</button>
          <span class="login-dot">·</span>
          <button type="button" class="login-text-link is-primary" onclick="LoginView.switchTab('register')">Create Account</button>
        </div>
      </form>
    `;
  },

  renderPatientPasswordTab() {
    return `
      <form id="login-form" onsubmit="LoginView.handleSubmit(event)">
        <div class="login-sub-heading">Patient Password Login</div>
        <div class="form-group">
          <label class="form-label" for="login-email">Email</label>
          <input type="email" id="login-email" class="form-input" placeholder="you@example.com" autocomplete="email" required value="">
        </div>

        <div class="form-group">
          <label class="form-label" for="login-password">Password</label>
          <input type="password" id="login-password" class="form-input" placeholder="Enter password" autocomplete="current-password" required value="">
        </div>

        <div id="login-error" class="login-error-msg"></div>

        <button type="submit" id="login-submit-btn" class="btn btn-primary login-submit-btn">Patient Sign In</button>

        <div class="login-alt-links">
          <button type="button" class="login-text-link" onclick="LoginView.switchTab('password')">← Back to OTP Login</button>
        </div>
      </form>
    `;
  },

  async handleSubmit(event) {
    if (event && event.preventDefault) event.preventDefault();
    const isDept = this.portalType === 'department';
    const roleSelect = document.getElementById('login-dept-role');
    if (isDept && roleSelect) this.departmentRole = roleSelect.value;

    const expectedRole = isDept ? this.departmentRole : 'patient';
    const expectedLabel = this.getRoleLabel(expectedRole);

    const email = document.getElementById('login-email')?.value.trim();
    const password = document.getElementById('login-password')?.value;
    const errorEl = document.getElementById('login-error');
    const submitBtn = document.getElementById('login-submit-btn');

    if (errorEl) errorEl.style.display = 'none';
    if (submitBtn) {
      submitBtn.disabled = true;
      submitBtn.innerText = 'Signing in...';
    }

    try {
      const loginRes = await api.auth.login(email, password);
      if (api.user?.role !== expectedRole) {
        const actualLabel = this.getRoleLabel(api.user?.role);
        api.clearSession();
        if (!isDept) {
          throw new Error(`This account belongs to "${actualLabel}". Switch to the Department tab to sign in.`);
        }
        if (api.user?.role === 'patient') {
          throw new Error('This is a Patient account. Switch to the Patient tab to sign in.');
        }
        throw new Error(`Account is "${actualLabel}", not "${expectedLabel}". Choose the matching Department option.`);
      }
      if (isDept && (loginRes.must_change_password || Number(api.user?.must_change_password) === 1)) {
        this._pendingTempPassword = password;
        this.switchTab('first_password');
        return;
      }
      showToast(`Welcome back, ${api.user.name}!`, 'success');
      this.routeAfterLogin();
    } catch (err) {
      if (errorEl) {
        errorEl.textContent = err.message || 'Login failed';
        errorEl.style.display = 'block';
      }
      if (submitBtn) {
        submitBtn.disabled = false;
        submitBtn.innerText = isDept ? 'Department Sign In' : 'Patient Sign In';
      }
    }
  },

  // --- Forced First-Time Department Password Creation ---
  renderFirstPasswordTab() {
    return `
      <form onsubmit="LoginView.handleCreateFirstPassword(event)">
        <div class="login-sub-heading">Create New Password</div>
        <p style="font-size: 0.8rem; color: #64748b; text-align: center; margin-bottom: 1rem;">
          Welcome, <strong>${this.escapeHtml(api.user?.name || 'Staff')}</strong>. Because this is your first login, set a new password to continue. Admin will see when your password is set (never the plaintext value).
        </p>

        <div class="form-group">
          <label class="form-label" for="first-new-pass">New Password</label>
          <input type="password" id="first-new-pass" class="form-input" placeholder="Min. 6 characters" autocomplete="new-password" required minlength="6">
        </div>

        <div class="form-group">
          <label class="form-label" for="first-new-pass-confirm">Confirm New Password</label>
          <input type="password" id="first-new-pass-confirm" class="form-input" placeholder="Repeat new password" autocomplete="new-password" required minlength="6">
        </div>

        <div id="first-pass-error" class="login-error-msg"></div>

        <button type="submit" id="first-pass-btn" class="btn btn-primary login-submit-btn">
          Save Password & Enter Portal
        </button>

        <div class="login-alt-links">
          <button type="button" class="login-text-link" onclick="LoginView.cancelFirstPassword()">Cancel & Sign Out</button>
        </div>
      </form>
    `;
  },

  cancelFirstPassword() {
    this._pendingTempPassword = '';
    api.clearSession();
    this.switchTab('password');
  },

  async handleCreateFirstPassword(e) {
    if (e && e.preventDefault) e.preventDefault();
    const newPass = document.getElementById('first-new-pass')?.value || '';
    const confirm = document.getElementById('first-new-pass-confirm')?.value || '';
    const errorEl = document.getElementById('first-pass-error');
    const btn = document.getElementById('first-pass-btn');

    if (newPass.length < 6) {
      if (errorEl) { errorEl.textContent = 'New password must be at least 6 characters'; errorEl.style.display = 'block'; }
      return;
    }
    if (newPass !== confirm) {
      if (errorEl) { errorEl.textContent = 'Passwords do not match'; errorEl.style.display = 'block'; }
      return;
    }
    if (newPass === this._pendingTempPassword) {
      if (errorEl) { errorEl.textContent = 'Choose a different password from your temporary password'; errorEl.style.display = 'block'; }
      return;
    }

    if (errorEl) errorEl.style.display = 'none';
    if (btn) { btn.disabled = true; btn.innerText = 'Saving password...'; }

    try {
      const res = await api.auth.changePassword(this._pendingTempPassword, newPass);
      this._pendingTempPassword = '';
      if (res.user) {
        api.setSession(api.token, res.user);
      }
      showToast('New password created! Entering your portal...', 'success');
      this.routeAfterLogin();
    } catch (err) {
      if (errorEl) { errorEl.textContent = err.message || 'Failed to update password'; errorEl.style.display = 'block'; }
      if (btn) { btn.disabled = false; btn.innerText = 'Save Password & Enter Portal'; }
    }
  },

  escapeHtml(str) {
    return String(str || '').replace(/[&<>"']/g, (ch) => ({
      '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[ch]));
  },

  buildOtpRequestPayload(primary, secondary) {
    const payload = { purpose: 'login' };
    const assignContact = (val) => {
      if (!val) return;
      if (val.includes('@')) {
        if (!payload.email) payload.email = val;
      } else if (!payload.phone) {
        payload.phone = val;
      }
    };
    assignContact((primary || '').trim());
    assignContact((secondary || '').trim());
    if (!payload.email && !payload.phone && primary) {
      payload.identifier = primary.trim();
    }
    return payload;
  },

  renderOtpChannels() {
    const channels = this.otpState.channels || {};
    const statusBadge = (status, sentLabel) => {
      if (status === 'sent') return `<span class="badge badge-success" style="font-size:0.65rem;">${sentLabel}</span>`;
      if (status === 'not_configured') return `<span class="badge badge-info" style="font-size:0.65rem;">Demo OTP</span>`;
      return `<span class="badge badge-warning" style="font-size:0.65rem;">Demo Fallback</span>`;
    };
    const items = [];
    if (channels.email) {
      items.push(`
        <div class="otp-channel-row">
          <span class="cell-wrap-break">Email: <strong>${this.escapeHtml(channels.email.target)}</strong></span>
          ${statusBadge(channels.email.status, 'Sent')}
        </div>
      `);
    }
    if (channels.sms) {
      items.push(`
        <div class="otp-channel-row">
          <span class="cell-wrap-break">SMS: <strong>${this.escapeHtml(channels.sms.target)}</strong></span>
          ${statusBadge(channels.sms.status, 'Sent')}
        </div>
      `);
    }
    return items.join('');
  },

  // --- OTP Login ---
  renderOtpTab() {
    if (this.otpState.step === 'request') {
      return `
        <form onsubmit="LoginView.handleRequestOtp(event)">
          <div class="login-sub-heading">OTP Login</div>
          <div class="form-group">
            <label class="form-label" for="otp-identifier">Mobile Number, Email ID, or Unique Patient ID</label>
            <input type="text" id="otp-identifier" class="form-input" value="${this.escapeHtml(this.otpState.identifier)}" placeholder="e.g. 9876543210, email@example.com, PAT-1001" required>
          </div>

          <div class="form-group">
            <label class="form-label" for="otp-secondary">Also send to (optional)</label>
            <input type="text" id="otp-secondary" class="form-input" value="${this.escapeHtml(this.otpState.secondary)}" placeholder="Optional email or phone">
          </div>

          <div id="otp-req-error" class="login-error-msg"></div>

          <button type="submit" id="otp-send-btn" class="btn btn-primary login-submit-btn">Send OTP</button>

          <div class="login-alt-links">
            <button type="button" class="login-text-link" onclick="LoginView.switchTab('password')">← Back to Sign In</button>
          </div>
        </form>
      `;
    }

    const targets = [this.otpState.emailMask || this.otpState.email, this.otpState.phoneMask || this.otpState.phone].filter(Boolean);
    const targetLabel = targets.join(' & ') || this.otpState.identifier;

    return `
      <div class="login-sub-heading">Enter OTP</div>
      <p style="font-size: 0.8rem; color: #64748b; text-align: center; margin-bottom: 0.85rem;">
        Sent to <strong>${this.escapeHtml(targetLabel)}</strong>
      </p>

      <div class="otp-dispatch-pill">
        <div style="display: flex; justify-content: space-between; align-items: center; font-weight: 700;">
          <span>${this.otpState.demoMode ? 'Demo OTP Active' : 'OTP Dispatched'}</span>
          <span class="badge badge-success" style="font-size: 0.65rem;">Valid 5m</span>
        </div>
        ${this.renderOtpChannels()}
        ${this.otpState.sentCode ? `
          <div style="margin-top: 0.45rem;">
            Code: <strong style="font-size: 1.1rem; letter-spacing: 0.15em; color: var(--primary);">${this.escapeHtml(this.otpState.sentCode)}</strong>
          </div>
        ` : ''}
      </div>

      <form onsubmit="LoginView.handleVerifyOtp(event)">
        <div class="form-group">
          <div class="otp-inputs-grid">
            <input type="text" maxlength="6" inputmode="numeric" autocomplete="one-time-code" id="otp-full-code" class="form-input otp-full-code-input" value="${this.escapeHtml(this.otpState.sentCode)}" placeholder="6-digit OTP" required>
          </div>
        </div>

        <div id="otp-verify-error" class="login-error-msg"></div>

        <button type="submit" id="otp-verify-btn" class="btn btn-primary login-submit-btn">Verify & Sign In</button>

        <div class="otp-actions-row" style="margin-top: 0.9rem;">
          <button type="button" class="login-text-link" onclick="LoginView.resetOtpStep()">← Change</button>
          <button type="button" class="login-text-link is-primary" onclick="LoginView.resendOtp()">Resend OTP</button>
        </div>
      </form>
    `;
  },

  async handleRequestOtp(e) {
    if (e && e.preventDefault) e.preventDefault();
    const domPrimary = document.getElementById('otp-identifier')?.value.trim();
    const domSecondary = document.getElementById('otp-secondary')?.value.trim();
    const primary = domPrimary !== undefined ? domPrimary : this.otpState.identifier;
    const secondary = domSecondary !== undefined ? domSecondary : this.otpState.secondary;
    const errorEl = document.getElementById('otp-req-error');
    const btn = document.getElementById('otp-send-btn');

    if (errorEl) errorEl.style.display = 'none';
    if (btn) {
      btn.disabled = true;
      btn.innerText = 'Sending...';
    }

    try {
      const payload = this.buildOtpRequestPayload(primary, secondary);
      if (/^PAT-[A-Z0-9-]+$/i.test(primary)) {
        payload.identifier = primary.trim();
        delete payload.phone;
      }
      const res = await api.auth.sendOtp(payload, 'login');
      this.otpState.identifier = primary;
      this.otpState.secondary = secondary;
      this.otpState.email = res.email || payload.email || '';
      this.otpState.phone = res.phone || payload.phone || '';
      this.otpState.emailMask = res.emailMask || '';
      this.otpState.phoneMask = res.phoneMask || '';
      this.otpState.channels = res.channels || null;
      this.otpState.demoMode = res.demoMode !== false && !res.liveSent;
      this.otpState.sentCode = res.code || '';
      this.otpState.step = 'verify';

      const targetSummary = [res.patientName ? `${res.patientName} (${res.patientId})` : '', res.email, res.phone].filter(Boolean).join(' • ') || primary;
      showToast(res.code ? `Demo OTP for ${targetSummary}: ${res.code}` : `OTP sent to ${targetSummary}`, 'success');
      this.switchTab(this.portalType === 'patient' && this.currentTab === 'password' ? 'password' : 'otp');
    } catch (err) {
      if (errorEl) {
        errorEl.textContent = err.message;
        errorEl.style.display = 'block';
      }
      if (btn) {
        btn.disabled = false;
        btn.innerText = 'Send OTP';
      }
    }
  },

  async handleVerifyOtp(e) {
    if (e && e.preventDefault) e.preventDefault();
    const code = document.getElementById('otp-full-code')?.value.trim();
    const errorEl = document.getElementById('otp-verify-error');
    const btn = document.getElementById('otp-verify-btn');

    if (errorEl) errorEl.style.display = 'none';
    if (btn) {
      btn.disabled = true;
      btn.innerText = 'Verifying...';
    }

    try {
      await api.auth.verifyOtp({
        identifier: this.otpState.identifier,
        email: this.otpState.email,
        phone: this.otpState.phone,
        code,
        purpose: 'login'
      });
      if (this.portalType === 'patient' && api.user?.role !== 'patient') {
        const actualLabel = this.getRoleLabel(api.user?.role);
        api.clearSession();
        throw new Error(`This account belongs to "${actualLabel}". Switch to the Department tab to sign in.`);
      }
      showToast(`Welcome, ${api.user.name}!`, 'success');
      this.routeAfterLogin();
    } catch (err) {
      if (errorEl) {
        errorEl.textContent = err.message;
        errorEl.style.display = 'block';
      }
      if (btn) {
        btn.disabled = false;
        btn.innerText = 'Verify & Sign In';
      }
    }
  },

  resetOtpStep() {
    this.otpState.step = 'request';
    this.switchTab(this.portalType === 'patient' && this.currentTab === 'password' ? 'password' : 'otp');
  },

  resendOtp() {
    this.handleRequestOtp(null);
  },

  // --- Touch ID Login ---
  renderBiometricTab() {
    const s = this.biometricState;
    return `
      <div class="bio-scanner-card">
        <div class="login-sub-heading" style="margin-bottom: 0.35rem;">Touch ID Sign In</div>

        <div style="width: 100%; margin-top: 0.5rem; text-align: left;">
          <label class="form-label" for="bio-email-input">Email</label>
          <input type="email" id="bio-email-input" class="form-input" placeholder="you@hospital.org" value="${this.escapeHtml(s.email)}" oninput="LoginView.biometricState.email = this.value" required>
        </div>

        <div class="bio-sensor-ring ${s.status}" id="bio-sensor-ring" onclick="LoginView.scanFingerprint()" title="Scan fingerprint">
          <div class="bio-laser-beam"></div>
          <svg width="64" height="64" viewBox="0 0 24 24" fill="none" stroke="${s.status === 'success' ? '#10b981' : s.status === 'scanning' ? '#f59e0b' : '#0284c7'}" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">
            <path d="M12 2C7.03 2 3 6.03 3 11c0 2.12.74 4.07 1.97 5.61"/>
            <path d="M7 11c0-2.76 2.24-5 5-5s5 2.24 5 5c0 1.94-.8 3.69-2.08 4.95"/>
            <path d="M12 8c-1.66 0-3 1.34-3 3 0 1.3.83 2.4 2 2.81"/>
            <path d="M12 14c.55 0 1-.45 1-1"/>
            <path d="M21 11c0-4.97-4.03-9-9-9"/>
            <path d="M19.03 16.61C20.26 15.07 21 13.12 21 11"/>
            <path d="M15.5 17c.8-.75 1.38-1.7 1.7-2.75"/>
            <path d="M9 19c.95.63 2.08 1 3.3 1 2.21 0 4.2-1.07 5.43-2.72"/>
            <path d="M5.5 17.5c1.4 1.7 3.5 2.7 5.8 2.7"/>
            <path d="M12 17c-.55 0-1 .45-1 1s.45 1 1 1 1-.45 1-1-.45-1-1-1"/>
          </svg>
        </div>

        <div id="bio-status-msg" style="font-size: 0.8rem; font-weight: 600; color: ${s.status === 'success' ? 'var(--emerald)' : s.status === 'error' ? 'var(--rose)' : 'var(--slate-600)'}; min-height: 20px;">
          ${s.message}
        </div>

        <button type="button" class="btn btn-primary login-submit-btn" style="margin-top: 0.85rem;" onclick="LoginView.scanFingerprint()">
          Scan Fingerprint
        </button>

        <div class="login-alt-links">
          <button type="button" class="login-text-link" onclick="LoginView.switchTab('password')">← Back to Sign In</button>
        </div>
      </div>
    `;
  },

  async scanFingerprint() {
    const ring = document.getElementById('bio-sensor-ring');
    const msg = document.getElementById('bio-status-msg');
    const email = (document.getElementById('bio-email-input')?.value || this.biometricState.email || '').trim();
    if (!email) {
      this.biometricState.status = 'error';
      this.biometricState.message = 'Enter your email address first';
      if (ring) ring.className = 'bio-sensor-ring error';
      if (msg) {
        msg.textContent = this.biometricState.message;
        msg.style.color = '#ef4444';
      }
      return;
    }

    this.biometricState.status = 'scanning';
    this.biometricState.message = 'Scanning...';
    if (ring) ring.className = 'bio-sensor-ring scanning';
    if (msg) {
      msg.textContent = this.biometricState.message;
      msg.style.color = '#d97706';
    }

    setTimeout(async () => {
      try {
        await api.auth.loginWithBiometric(email, 'fingerprint-scanner-v1');
        this.biometricState.status = 'success';
        this.biometricState.message = `Verified — ${api.user.name}`;
        if (ring) ring.className = 'bio-sensor-ring success';
        if (msg) {
          msg.textContent = this.biometricState.message;
          msg.style.color = '#10b981';
        }
        showToast(`Welcome, ${api.user.name}!`, 'success');
        setTimeout(() => this.routeAfterLogin(), 500);
      } catch (err) {
        this.biometricState.status = 'error';
        this.biometricState.message = err.message;
        if (ring) ring.className = 'bio-sensor-ring error';
        if (msg) {
          msg.textContent = this.biometricState.message;
          msg.style.color = '#ef4444';
        }
      }
    }, 700);
  },

  // --- Create Patient Account (Department accounts are Admin-only) ---
  renderRegisterTab() {
    return `
      <form onsubmit="LoginView.handleRegister(event)">
        <div class="login-sub-heading">Create Patient Account</div>
        <p style="font-size: 0.76rem; color: #64748b; text-align: center; margin: -0.5rem 0 0.9rem;">
          Department user IDs and passwords are issued by Admin only.
        </p>
        <div class="form-group">
          <label class="form-label" for="reg-name">Full Name</label>
          <input type="text" id="reg-name" class="form-input" placeholder="Full name" autocomplete="name" required>
        </div>

        <div class="form-group">
          <label class="form-label" for="reg-email">Email</label>
          <input type="email" id="reg-email" class="form-input" placeholder="you@example.com" autocomplete="email" required>
        </div>

        <div class="form-group">
          <label class="form-label" for="reg-phone">Phone</label>
          <input type="tel" id="reg-phone" class="form-input" placeholder="+91 98765 43210" inputmode="tel" autocomplete="tel" required>
        </div>

        <div class="form-grid" style="margin-bottom: 1rem;">
          <div class="form-group">
            <label class="form-label" for="reg-pass">Password</label>
            <input type="password" id="reg-pass" class="form-input" placeholder="Min. 6 chars" autocomplete="new-password" required minlength="6">
          </div>
          <div class="form-group">
            <label class="form-label" for="reg-pass-confirm">Confirm</label>
            <input type="password" id="reg-pass-confirm" class="form-input" placeholder="Repeat" autocomplete="new-password" required minlength="6">
          </div>
        </div>

        <div id="reg-error" class="login-error-msg"></div>

        <button type="submit" id="reg-submit-btn" class="btn btn-primary login-submit-btn">Create Patient Account</button>

        <div class="login-alt-links">
          <button type="button" class="login-text-link" onclick="LoginView.switchTab('password')">← Back to Sign In</button>
        </div>
      </form>
    `;
  },

  async handleRegister(e) {
    if (e && e.preventDefault) e.preventDefault();
    const name = document.getElementById('reg-name')?.value.trim();
    const email = document.getElementById('reg-email')?.value.trim();
    const role = 'patient';
    const phone = document.getElementById('reg-phone')?.value.trim();
    const password = document.getElementById('reg-pass')?.value;
    const confirm = document.getElementById('reg-pass-confirm')?.value;
    const errorEl = document.getElementById('reg-error');
    const btn = document.getElementById('reg-submit-btn');

    if (password !== confirm) {
      if (errorEl) {
        errorEl.textContent = 'Passwords do not match';
        errorEl.style.display = 'block';
      }
      return;
    }

    if (errorEl) errorEl.style.display = 'none';
    if (btn) {
      btn.disabled = true;
      btn.innerText = 'Creating...';
    }

    try {
      await api.auth.register({ name, email, role, phone, password });
      showToast(`Welcome, ${name}!`, 'success');
      this.routeAfterLogin();
    } catch (err) {
      if (errorEl) {
        errorEl.textContent = err.message;
        errorEl.style.display = 'block';
      }
      if (btn) {
        btn.disabled = false;
        btn.innerText = 'Create Account';
      }
    }
  }
};

window.LoginView = LoginView;
