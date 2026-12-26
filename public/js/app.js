/**
 * Hospital Management System - Main Application Orchestrator
 */

function showToast(message, type = 'info') {
  const container = document.getElementById('toast-container');
  if (!container) return;

  const toast = document.createElement('div');
  toast.className = `toast ${type}`;
  toast.innerHTML = `
    <span>${type === 'success' ? '✓' : type === 'error' ? '✕' : 'ℹ'}</span>
    <span>${message}</span>
  `;

  container.appendChild(toast);
  setTimeout(() => {
    toast.style.opacity = '0';
    toast.style.transform = 'translateY(20px)';
    setTimeout(() => toast.remove(), 250);
  }, 3500);
}
window.showToast = showToast;

const App = {
  currentView: 'dashboard',
  views: {},

  init() {
    this.views = {
      login: window.LoginView,
      dashboard: window.DashboardView,
      patients: window.PatientsView,
      doctors: window.DoctorsView,
      appointments: window.AppointmentsView,
      departments: window.DepartmentsView,
      lab: window.LabView,
      pharmacy: window.PharmacyView,
      staff: window.StaffView,
      billing: window.BillingView,
      admin: window.AdminView
    };

    window.addEventListener('auth:expired', () => {
      showToast('Session expired. Please sign in again.', 'warning');
      this.navigate('login');
    });

    window.addEventListener('auth:logout', () => {
      showToast('Signed out of hospital portal', 'info');
      this.navigate('login');
    });

    // Close dynamic modal on backdrop click
    const dynamicModal = document.getElementById('dynamic-modal');
    if (dynamicModal) {
      dynamicModal.addEventListener('click', (e) => {
        if (e.target === dynamicModal) this.closeActiveModal();
      });
    }

    // Close mobile sidebar or modal on Escape
    document.addEventListener('keydown', (e) => {
      if (e.key === 'Escape') {
        this.closeSidebar();
        this.closeActiveModal();
      }
    });

    // Ensure drawer resets when resizing to desktop
    window.addEventListener('resize', () => {
      if (window.innerWidth > 1024) this.closeSidebar();
    });

    // Automatically label operational tables for phone-friendly stacked cards
    this.initMobileTableObserver();

    // Default route
    if (!api.isAuthenticated()) {
      this.navigate('login');
    } else if (api.user?.role === 'lab_staff') {
      this.navigate('lab');
    } else if (api.user?.role === 'pharmacist') {
      this.navigate('pharmacy');
    } else {
      this.navigate('dashboard');
    }
  },

  toggleSidebar() {
    const sidebar = document.getElementById('sidebar');
    const backdrop = document.getElementById('sidebar-backdrop');
    const btn = document.getElementById('mobile-menu-btn');
    if (!sidebar) return;
    const isOpen = sidebar.classList.toggle('open');
    if (backdrop) backdrop.classList.toggle('active', isOpen);
    if (btn) btn.setAttribute('aria-expanded', String(isOpen));
    document.body.classList.toggle('sidebar-open', isOpen);
  },

  closeSidebar() {
    const sidebar = document.getElementById('sidebar');
    const backdrop = document.getElementById('sidebar-backdrop');
    const btn = document.getElementById('mobile-menu-btn');
    if (sidebar) sidebar.classList.remove('open');
    if (backdrop) backdrop.classList.remove('active');
    if (btn) btn.setAttribute('aria-expanded', 'false');
    document.body.classList.remove('sidebar-open');
  },

  async navigate(viewName) {
    this.closeSidebar();
    if (!api.isAuthenticated() && viewName !== 'login') {
      viewName = 'login';
    }
    if (api.user?.role === 'lab_staff' && ['dashboard', 'doctors', 'admin', 'staff', 'departments', 'billing', 'pharmacy'].includes(viewName)) {
      viewName = 'lab';
    }
    if (api.user?.role === 'pharmacist' && ['dashboard', 'doctors', 'appointments', 'admin', 'staff', 'departments', 'billing', 'lab'].includes(viewName)) {
      viewName = 'pharmacy';
    }
    if (api.user?.role === 'patient' && ['patients', 'admin', 'staff', 'departments', 'pharmacy'].includes(viewName)) {
      viewName = 'dashboard';
    }
    if (api.user?.role === 'accountant' && ['doctors', 'appointments', 'departments', 'lab', 'pharmacy', 'staff', 'admin'].includes(viewName)) {
      viewName = 'dashboard';
    }

    if (api.isAuthenticated() && viewName === 'login') {
      viewName = api.user?.role === 'lab_staff' ? 'lab' : api.user?.role === 'pharmacist' ? 'pharmacy' : 'dashboard';
    }

    this.currentView = viewName;
    const view = this.views[viewName] || this.views.dashboard;

    const appRoot = document.getElementById('app-root');
    const viewport = document.getElementById('viewport-content');
    const topbar = document.getElementById('topbar');
    const sidebar = document.getElementById('sidebar');

    if (viewName === 'login') {
      document.body.classList.add('is-login');
      sidebar.style.display = 'none';
      topbar.style.display = 'none';
      viewport.innerHTML = view.render();
      return;
    }

    document.body.classList.remove('is-login');
    sidebar.style.display = 'flex';
    topbar.style.display = 'flex';

    // Update active nav item
    document.querySelectorAll('.nav-item').forEach(el => {
      el.classList.toggle('active', el.dataset.view === viewName);
    });

    // Update Page Title
    const titleMap = {
      dashboard: 'Executive Dashboard',
      patients: 'Patient Management',
      doctors: 'Physician Management',
      appointments: 'Appointments & Scheduling',
      departments: 'Hospital Departments',
      lab: 'Diagnostic Laboratory & Pathology',
      pharmacy: 'Pharmacy & Formulary Inventory',
      staff: 'Staff & Shift Roster',
      billing: 'Billing & Invoicing',
      admin: 'Hospital Administration'
    };
    const roleDashTitle = {
      patient: 'My Patient Profile',
      doctor: 'Doctor Work Page',
      staff: 'Nurse & Staff Work Page',
      accountant: 'Finance & Billing Work Page',
      admin: 'Executive Dashboard'
    };
    document.getElementById('page-title').textContent = viewName === 'dashboard'
      ? (roleDashTitle[api.user?.role] || titleMap.dashboard)
      : (titleMap[viewName] || 'Hospital Management');

    // Update User Profile in Sidebar
    const user = api.user;
    if (user) {
      document.getElementById('sidebar-user-name').textContent = user.name;
      document.getElementById('sidebar-user-role').textContent = user.role.toUpperCase();
      document.getElementById('sidebar-user-avatar').textContent = user.name.charAt(0);

      // Hide Persona switcher for patients
      const isPatient = user.role === 'patient';
      const isLabStaff = user.role === 'lab_staff';
      const isPharmacist = user.role === 'pharmacist';
      const isAccountant = user.role === 'accountant';
      const isAdmin = user.role === 'admin';
      const isDoctor = user.role === 'doctor';
      const switcherContainer = document.querySelector('.role-switcher-container');
      if (switcherContainer) switcherContainer.style.display = isPatient ? 'none' : 'flex';
      const switcher = document.getElementById('role-switcher-select');
      if (switcher) switcher.value = user.email;

      // Restrict tabs cleanly per role
      const dashNav = document.querySelector('[data-view="dashboard"]');
      const patientsNav = document.querySelector('[data-view="patients"]');
      const doctorsNav = document.querySelector('[data-view="doctors"]');
      const aptNav = document.querySelector('[data-view="appointments"]');
      const labNav = document.querySelector('[data-view="lab"]');
      const pharmNav = document.querySelector('[data-view="pharmacy"]');
      const billNav = document.querySelector('[data-view="billing"]');
      const adminNav = document.querySelector('[data-view="admin"]');
      const staffNav = document.querySelector('[data-view="staff"]');
      const deptNav = document.querySelector('[data-view="departments"]');

      const navLabels = {
        patient: ['👤', 'My Profile'],
        doctor: ['🩺', 'My Work'],
        staff: ['📋', 'My Work'],
        accountant: ['💳', 'My Work'],
        admin: ['📊', 'Dashboard']
      };
      if (dashNav) {
        dashNav.style.display = (isLabStaff || isPharmacist) ? 'none' : 'flex';
        const [icon, text] = navLabels[user.role] || ['📊', 'Dashboard'];
        const dashText = dashNav.querySelector('span:not(.icon)');
        if (dashText) dashText.textContent = text;
        const dashIcon = dashNav.querySelector('.icon');
        if (dashIcon) dashIcon.textContent = icon;
      }
      if (patientsNav) patientsNav.style.display = isPatient ? 'none' : 'flex';
      if (doctorsNav) doctorsNav.style.display = (isAccountant || isLabStaff || isPharmacist) ? 'none' : 'flex';
      if (aptNav) aptNav.style.display = (isLabStaff || isPharmacist || isAccountant) ? 'none' : 'flex';
      if (labNav) labNav.style.display = (isAccountant || isPharmacist) ? 'none' : 'flex';
      if (pharmNav) pharmNav.style.display = (isPatient || isLabStaff || isAccountant) ? 'none' : 'flex';
      if (billNav) billNav.style.display = (isLabStaff || isPharmacist || isDoctor) ? 'none' : 'flex';
      if (adminNav) adminNav.style.display = isAdmin ? 'flex' : 'none';
      if (staffNav) staffNav.style.display = (!isPatient && !isLabStaff && !isPharmacist && !isAccountant && !isDoctor) ? 'flex' : 'none';
      if (deptNav) deptNav.style.display = (!isPatient && !isLabStaff && !isPharmacist && !isAccountant) ? 'flex' : 'none';
    }

    // Render View with spinner
    viewport.innerHTML = `
      <div style="display: flex; align-items: center; justify-content: center; height: 300px; color: var(--primary);">
        <div style="font-size: 1.5rem; font-weight: 700;">Loading telemetry...</div>
      </div>
    `;

    try {
      const html = await view.render();
      viewport.innerHTML = html;
      this.enhanceMobileTables(viewport);
    } catch (err) {
      viewport.innerHTML = `
        <div class="content-card" style="padding: 2rem; text-align: center; color: var(--danger);">
          <h3>Error loading view</h3>
          <p>${err.message}</p>
        </div>
      `;
    }
  },

  async handleRoleSwitch(targetEmail) {
    const credentialsMap = {
      'admin@hospital.org': 'Admin123!',
      'doctor.chen@hospital.org': 'Doctor123!',
      'staff.nurse@hospital.org': 'Staff123!',
      'lab.tech@hospital.org': 'LabStaff123!',
      'pharmacist@hospital.org': 'Pharmacist123!',
      'accountant@hospital.org': 'Finance123!',
      'patient.doe@hospital.org': 'Patient123!'
    };

    const password = credentialsMap[targetEmail];
    if (!password) return;

    try {
      await api.auth.login(targetEmail, password);
      showToast(`Switched persona to ${api.user.name} (${api.user.role.toUpperCase()})`, 'success');
      const nextView = api.user.role === 'lab_staff'
        ? 'lab'
        : api.user.role === 'pharmacist'
          ? 'pharmacy'
          : (this.currentView === 'login' ? 'dashboard' : this.currentView);
      this.navigate(nextView);
    } catch (err) {
      showToast(`Failed to switch persona: ${err.message}`, 'error');
    }
  },

  showDynamicModal(contentHtml, options = {}) {
    const modal = document.getElementById('dynamic-modal');
    const container = document.getElementById('dynamic-modal-content');
    if (!modal || !container) return;

    container.classList.toggle('modal-wide', Boolean(options.wide));
    container.innerHTML = contentHtml;
    this.enhanceMobileTables(container);
    modal.classList.add('active');
  },

  initMobileTableObserver() {
    if (typeof MutationObserver === 'undefined' || this._tableObserver) return;
    let scheduled = false;
    const schedule = () => {
      if (scheduled) return;
      scheduled = true;
      requestAnimationFrame(() => {
        scheduled = false;
        this.enhanceMobileTables(document);
      });
    };
    this._tableObserver = new MutationObserver(schedule);
    const viewport = document.getElementById('viewport-content');
    const modalContent = document.getElementById('dynamic-modal-content');
    if (viewport) this._tableObserver.observe(viewport, { childList: true, subtree: true });
    if (modalContent) this._tableObserver.observe(modalContent, { childList: true, subtree: true });
  },

  enhanceMobileTables(root) {
    const scope = root || document;
    scope.querySelectorAll('table.data-table').forEach((table) => {
      if (table.closest('.receipt-container')) return;
      const headers = Array.from(table.querySelectorAll('thead th')).map((th) => th.textContent.trim());
      if (!headers.length) return;
      table.classList.add('mobile-card-table');
      table.querySelectorAll('tbody tr').forEach((tr) => {
        const cells = Array.from(tr.children).filter((el) => el.tagName === 'TD');
        cells.forEach((td, idx) => {
          if (td.hasAttribute('colspan')) return;
          const label = headers[idx] || '';
          if (label && !td.hasAttribute('data-label')) {
            td.setAttribute('data-label', label);
          }
          if (/^actions?$/i.test(label) && !td.classList.contains('mobile-card-actions-cell')) {
            td.classList.add('mobile-card-actions-cell');
          }
        });
      });
    });
  },

  closeActiveModal() {
    const modal = document.getElementById('dynamic-modal');
    if (modal) modal.classList.remove('active');

    // Also close static modals if any
    document.querySelectorAll('.modal-overlay.active').forEach(m => m.classList.remove('active'));
  },

  async openModal(modalName, params = {}) {
    if (modalName === 'bookAppointmentModal') {
      if (['admin', 'lab_staff', 'pharmacist'].includes(api.user?.role)) {
        showToast('Appointment booking is handled by Patients, Doctors, and Nurses.', 'info');
        return;
      }
      try {
        const isPatientUser = api.user?.role === 'patient';
        const [patRes, docRes] = await Promise.all([
          isPatientUser ? api.patients.getMe() : api.patients.getAll(),
          api.doctors.getAll()
        ]);
        const patients = isPatientUser ? (patRes.data ? [patRes.data] : []) : (patRes.data || []);
        const doctors = docRes.data || [];
        this.cachedBookingPatients = patients;
        this.bookingPatientMode = 'existing';

        const tomorrow = new Date();
        tomorrow.setDate(tomorrow.getDate() + 1);
        const minDate = tomorrow.toISOString().split('T')[0];

        const myPatient = isPatientUser ? (patients[0] || null) : null;

        const preselectedDoctorId = params.doctorId || (doctors[0]?.id || '');
        const preselectedSlot = params.preselectedSlot || '09:00 AM - 09:30 AM';
        const preselectedPatientId = params.patientId || (myPatient?.id || patients[0]?.id || '');

        const modalHtml = `
          <div class="modal-header">
            <div>
              <h3 style="margin: 0; font-size: 1.25rem; font-weight: 800; color: var(--slate-900);">Book Medical Appointment</h3>
              <p style="margin: 2px 0 0 0; font-size: 0.775rem; color: var(--slate-500);">Schedule patient clinical consultation with verified specialists</p>
            </div>
            <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
          </div>
          <form onsubmit="App.submitBookAppointment(event)">
            <div class="modal-body">
              
              <!-- Patient Details & Selection Section -->
              <div class="form-group booking-patient-section">
                <div class="booking-patient-header">
                  <label class="form-label booking-patient-label">
                    👤 Patient Information
                  </label>
                  ${!isPatientUser ? `
                    <div class="booking-mode-toggle">
                      <button type="button" id="btn-patient-mode-existing" class="btn btn-sm booking-mode-btn is-active" 
                        onclick="App.setBookingPatientMode('existing')">
                        Existing Patient
                      </button>
                      <button type="button" id="btn-patient-mode-new" class="btn btn-sm booking-mode-btn" 
                        onclick="App.setBookingPatientMode('new')">
                        ➕ New Patient Intake
                      </button>
                    </div>
                  ` : ''}
                </div>

                ${isPatientUser && myPatient ? `
                  <div class="booking-verified-card">
                    <div class="booking-verified-info">
                      <strong style="color: var(--slate-900);">${myPatient.name}</strong> 
                      <span style="color: var(--primary); font-weight: 700;">(MRN: ${myPatient.id})</span>
                      <div class="booking-verified-meta">
                        📞 ${myPatient.phone} • ✉️ ${myPatient.email || api.user.email}
                      </div>
                    </div>
                    <span class="badge badge-success">Verified Profile</span>
                    <input type="hidden" id="book-patient-id" value="${myPatient.id}">
                  </div>
                ` : `
                  <!-- Existing Patient Search & Selection Pane -->
                  <div id="booking-patient-existing-pane">
                    <div class="search-input-wrapper booking-search-full">
                      <span class="search-icon">🔍</span>
                      <input type="text" id="book-patient-search" class="search-input" 
                        placeholder="Search by Patient Name, MRN, Phone..." 
                        oninput="App.filterBookingPatients()">
                    </div>
                    <select id="book-patient-id" class="form-select" onchange="App.updateBookingPatientPreview()">
                      ${patients.map(p => `<option value="${p.id}" ${p.id === preselectedPatientId ? 'selected' : ''}>${p.name} (MRN: ${p.id})</option>`).join('')}
                    </select>
                    <!-- Live Patient Details Preview -->
                    <div id="book-patient-preview"></div>
                  </div>

                  <!-- New Patient Instant Intake Pane -->
                  <div id="booking-patient-new-pane" class="booking-new-pane" style="display: none;">
                    <div class="form-section-heading">
                      ⚡ Instant Patient Intake & Record Creation
                    </div>
                    <div class="form-grid booking-form-grid">
                      <div class="form-field-stack">
                        <label class="intake-label" for="new-pat-fname">First Name *</label>
                        <input type="text" id="new-pat-fname" class="form-input" placeholder="e.g. John" autocomplete="given-name">
                      </div>
                      <div class="form-field-stack">
                        <label class="intake-label" for="new-pat-lname">Last Name *</label>
                        <input type="text" id="new-pat-lname" class="form-input" placeholder="e.g. Doe" autocomplete="family-name">
                      </div>
                    </div>
                    <div class="form-grid booking-form-grid">
                      <div class="form-field-stack">
                        <label class="intake-label" for="new-pat-phone">Phone Number *</label>
                        <input type="tel" id="new-pat-phone" class="form-input" placeholder="+1 (555) 000-0000" inputmode="tel" autocomplete="tel">
                      </div>
                      <div class="form-field-stack">
                        <label class="intake-label" for="new-pat-email">Email Address</label>
                        <input type="email" id="new-pat-email" class="form-input" placeholder="patient@example.com" autocomplete="email">
                      </div>
                    </div>
                    <div class="form-grid booking-form-grid">
                      <div class="form-field-stack">
                        <label class="intake-label" for="new-pat-dob">Date of Birth *</label>
                        <input type="date" id="new-pat-dob" class="form-input" value="1992-05-15">
                      </div>
                      <div class="form-field-stack">
                        <label class="intake-label" for="new-pat-gender">Gender *</label>
                        <select id="new-pat-gender" class="form-select">
                          <option value="Female">Female</option>
                          <option value="Male">Male</option>
                          <option value="Other">Other</option>
                        </select>
                      </div>
                    </div>
                    <div class="form-grid booking-form-grid booking-form-grid-last">
                      <div class="form-field-stack">
                        <label class="intake-label" for="new-pat-insurance">Insurance Provider</label>
                        <input type="text" id="new-pat-insurance" class="form-input" placeholder="e.g. Blue Cross, Aetna">
                      </div>
                      <div class="form-field-stack">
                        <label class="intake-label" for="new-pat-policy">Policy # / Claim ID</label>
                        <input type="text" id="new-pat-policy" class="form-input" placeholder="e.g. POL-992810">
                      </div>
                    </div>
                  </div>
                `}
              </div>

              <!-- Doctor Specialist Selection -->
              <div class="form-group">
                <label class="form-label" style="font-weight: 700; color: var(--slate-800);">🩺 Physician Specialist</label>
                <select id="book-doctor-id" class="form-select" required>
                  ${doctors.map(d => `
                    <option value="${d.id}" ${d.id === preselectedDoctorId ? 'selected' : ''}>
                      ${d.name} - ${d.specialization} ($${d.consultation_fee})
                    </option>
                  `).join('')}
                </select>
              </div>

              <div class="form-grid">
                <div class="form-group">
                  <label class="form-label">Date</label>
                  <input type="date" id="book-date" class="form-input" value="${minDate}" min="${new Date().toISOString().split('T')[0]}" required>
                </div>

                <div class="form-group">
                  <label class="form-label">Time Slot</label>
                  <select id="book-slot" class="form-select" required>
                    ${[
                      '09:00 AM - 09:30 AM',
                      '09:30 AM - 10:00 AM',
                      '10:00 AM - 10:30 AM',
                      '10:30 AM - 11:00 AM',
                      '11:00 AM - 11:30 AM',
                      '11:30 AM - 12:00 PM',
                      '02:00 PM - 02:30 PM',
                      '02:30 PM - 03:00 PM',
                      '03:00 PM - 03:30 PM',
                      '03:30 PM - 04:00 PM'
                    ].map(slot => `<option value="${slot}" ${slot === preselectedSlot ? 'selected' : ''}>${slot}</option>`).join('')}
                  </select>
                </div>
              </div>

              <div class="form-group">
                <label class="form-label">Consultation Type</label>
                <select id="book-type" class="form-select">
                  <option value="general_checkup">General Health Checkup</option>
                  <option value="follow_up">Follow-Up Consultation</option>
                  <option value="specialist_consultation">Specialist Consultation</option>
                  <option value="emergency">Urgent / Emergency Triage</option>
                </select>
              </div>

              <div class="form-group">
                <label class="form-label">Symptoms / Reason for Visit</label>
                <textarea id="book-reason" class="form-textarea" placeholder="Chief complaints or symptoms..."></textarea>
              </div>
            </div>
            <div class="modal-footer">
              <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
              <button type="submit" class="btn btn-primary">Confirm Booking</button>
            </div>
          </form>
        `;
        this.showDynamicModal(modalHtml);
        if (!isPatientUser) {
          this.updateBookingPatientPreview();
        }
      } catch (err) {
        showToast(err.message, 'error');
      }
    } else if (modalName === 'registerPatientModal') {
      let availableBeds = [];
      if (['doctor', 'staff'].includes(api.user?.role)) {
        try {
          const bedRes = await api.admin.getBeds({ status: 'available' });
          availableBeds = bedRes.data || [];
        } catch (err) {
          console.warn('Could not load available beds:', err.message);
        }
      }
      const modalHtml = `
        <div class="modal-header">
          <div>
            <h3>Register New Patient Profile</h3>
            <p class="modal-subtitle">Generates a unique Hospital Patient ID shared across every department</p>
          </div>
          <button class="modal-close-btn" aria-label="Close registration modal" onclick="App.closeActiveModal()">✕</button>
        </div>
        <form class="modal-form" onsubmit="App.submitRegisterPatient(event)">
          <div class="modal-body register-patient-body">
            <div class="form-section-card">
              <div class="form-section-heading">👤 Personal Details</div>
              <div class="form-grid register-patient-grid">
                <div class="form-group">
                  <label class="form-label" for="reg-fname">First Name *</label>
                  <input type="text" id="reg-fname" class="form-input" placeholder="e.g. Eleanor" autocomplete="given-name" required>
                </div>
                <div class="form-group">
                  <label class="form-label" for="reg-lname">Last Name *</label>
                  <input type="text" id="reg-lname" class="form-input" placeholder="e.g. Vance" autocomplete="family-name" required>
                </div>
                <div class="form-group">
                  <label class="form-label" for="reg-dob">Date of Birth *</label>
                  <input type="date" id="reg-dob" class="form-input" required value="1985-06-15">
                </div>
                <div class="form-group">
                  <label class="form-label" for="reg-gender">Gender *</label>
                  <select id="reg-gender" class="form-select" required>
                    <option value="Female">Female</option>
                    <option value="Male">Male</option>
                    <option value="Other">Other</option>
                  </select>
                </div>
                <div class="form-group">
                  <label class="form-label" for="reg-blood">Blood Group</label>
                  <select id="reg-blood" class="form-select">
                    <option value="O+">O+</option>
                    <option value="O-">O-</option>
                    <option value="A+">A+</option>
                    <option value="A-">A-</option>
                    <option value="B+">B+</option>
                    <option value="B-">B-</option>
                    <option value="AB+">AB+</option>
                    <option value="AB-">AB-</option>
                  </select>
                </div>
              </div>
            </div>

            <div class="form-section-card">
              <div class="form-section-heading">📞 Contact Details</div>
              <div class="form-grid register-patient-grid">
                <div class="form-group">
                  <label class="form-label" for="reg-phone">Phone Number *</label>
                  <input type="tel" id="reg-phone" class="form-input" placeholder="+91 98765 43210" inputmode="tel" autocomplete="tel" required>
                </div>
                <div class="form-group">
                  <label class="form-label" for="reg-email">Email Address</label>
                  <input type="email" id="reg-email" class="form-input" placeholder="patient@example.com" autocomplete="email">
                </div>
              </div>
              <div class="form-group" style="margin-top: 0.9rem; margin-bottom: 0;">
                <label class="form-label" for="reg-address">Residential Address</label>
                <input type="text" id="reg-address" class="form-input" placeholder="Street, City, State, Zip" autocomplete="street-address">
              </div>
            </div>

            <div class="form-section-card">
              <div class="form-section-heading">🛡️ Insurance & Medical Notes</div>
              <div class="form-grid register-patient-grid">
                <div class="form-group">
                  <label class="form-label" for="reg-insurance">Insurance Provider</label>
                  <input type="text" id="reg-insurance" class="form-input" placeholder="e.g. Blue Cross, Aetna, Cigna">
                </div>
                <div class="form-group">
                  <label class="form-label" for="reg-insurance-policy">Policy # / Claim ID</label>
                  <input type="text" id="reg-insurance-policy" class="form-input" placeholder="e.g. POL-992810">
                </div>
              </div>
              <div class="form-group" style="margin-top: 0.9rem; margin-bottom: 0;">
                <label class="form-label" for="reg-allergies">Known Allergies (if any)</label>
                <input type="text" id="reg-allergies" class="form-input" placeholder="e.g. Penicillin, Peanuts, Latex">
              </div>
            </div>

            ${['doctor', 'staff'].includes(api.user?.role) ? `
              <div class="form-section-card">
                <div class="form-section-heading">🛏️ Admit to Ward Bed Now (Optional)</div>
                <div class="form-group" style="margin-bottom: 0.75rem;">
                  <label class="form-label" for="reg-admit-bed">Assign Available Bed</label>
                  <select id="reg-admit-bed" class="form-select">
                    <option value="">Register as Outpatient (No bed needed)</option>
                    ${availableBeds.map(b => `<option value="${b.id}">${b.room_number} - ${b.bed_number} (${b.ward_type} Ward • $${b.daily_rate}/day)</option>`).join('')}
                  </select>
                </div>
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="reg-admit-reason">Admission Reason (if admitting)</label>
                  <input type="text" id="reg-admit-reason" class="form-input" placeholder="e.g. Emergency observation, Cardiac monitoring">
                </div>
              </div>
            ` : ''}
          </div>
          <div class="modal-footer modal-footer-stacked-mobile">
            <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
            <button type="submit" class="btn btn-primary">Complete Registration & Issue ID</button>
          </div>
        </form>
      `;
      this.showDynamicModal(modalHtml);
    } else if (modalName === 'admitPatientModal') {
      if (api.user?.role === 'admin') {
        showToast('Patient admission is handled by Doctors and Nurses.', 'info');
        return;
      }
      try {
        const [patRes, bedRes] = await Promise.all([
          api.patients.getAll(),
          api.admin.getBeds({ status: 'available' })
        ]);
        const nonAdmitted = (patRes.data || []).filter(p => p.status !== 'admitted');
        const availableBeds = bedRes.data || [];
        if (nonAdmitted.length === 0) {
          showToast('All patients are already admitted or register a new patient first.', 'warning');
          return;
        }
        if (availableBeds.length === 0) {
          showToast('No available hospital beds right now. All wards are full.', 'warning');
          return;
        }
        const preBedId = params.bedId || '';
        this.showDynamicModal(`
          <div class="modal-header">
            <div>
              <h3>Admit Patient to Hospital Bed</h3>
              <p class="modal-subtitle">Doctor & Nurse quick ward admission</p>
            </div>
            <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
          </div>
          <form class="modal-form" onsubmit="App.submitQuickAdmit(event)">
            <div class="modal-body">
              <div class="form-group">
                <label class="form-label" for="quick-admit-patient">Select Patient (Unique ID) *</label>
                <select id="quick-admit-patient" class="form-select" required>
                  ${nonAdmitted.map(p => `<option value="${p.id}">${p.name} (ID: ${p.id})</option>`).join('')}
                </select>
              </div>
              <div class="form-group">
                <label class="form-label" for="quick-admit-bed">Select Available Bed *</label>
                <select id="quick-admit-bed" class="form-select" required>
                  ${availableBeds.map(b => `<option value="${b.id}" ${b.id === preBedId ? 'selected' : ''}>${b.room_number} - ${b.bed_number} (${b.ward_type} Ward • $${b.daily_rate}/day)</option>`).join('')}
                </select>
              </div>
              <div class="form-group">
                <label class="form-label" for="quick-admit-reason">Admission Reason *</label>
                <input type="text" id="quick-admit-reason" class="form-input" placeholder="e.g. Acute observation, Surgical care" required>
              </div>
              <div class="form-group" style="margin-bottom: 0;">
                <label class="form-label" for="quick-admit-notes">Clinical Notes</label>
                <textarea id="quick-admit-notes" class="form-textarea" placeholder="Special nursing or doctor instructions..."></textarea>
              </div>
            </div>
            <div class="modal-footer modal-footer-stacked-mobile">
              <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
              <button type="submit" class="btn btn-primary">🛏️ Confirm Admission</button>
            </div>
          </form>
        `);
      } catch (err) {
        showToast(err.message, 'error');
      }
    } else if (modalName === 'createInvoiceModal') {
      window.BillingView.openCreateInvoiceModal();
    }
  },

  setBookingPatientMode(mode) {
    this.bookingPatientMode = mode;
    const existingPane = document.getElementById('booking-patient-existing-pane');
    const newPane = document.getElementById('booking-patient-new-pane');
    const btnExisting = document.getElementById('btn-patient-mode-existing');
    const btnNew = document.getElementById('btn-patient-mode-new');

    if (mode === 'new') {
      if (existingPane) existingPane.style.display = 'none';
      if (newPane) newPane.style.display = 'block';
      if (btnExisting) btnExisting.classList.remove('is-active');
      if (btnNew) btnNew.classList.add('is-active');
    } else {
      if (existingPane) existingPane.style.display = 'block';
      if (newPane) newPane.style.display = 'none';
      if (btnExisting) btnExisting.classList.add('is-active');
      if (btnNew) btnNew.classList.remove('is-active');
      this.updateBookingPatientPreview();
    }
  },

  filterBookingPatients() {
    const q = (document.getElementById('book-patient-search')?.value || '').toLowerCase().trim();
    const sel = document.getElementById('book-patient-id');
    if (!sel) return;

    const filtered = (this.cachedBookingPatients || []).filter(p => {
      return !q ||
        (p.name && p.name.toLowerCase().includes(q)) ||
        (p.id && p.id.toLowerCase().includes(q)) ||
        (p.phone && p.phone.includes(q)) ||
        (p.email && p.email.toLowerCase().includes(q));
    });

    if (filtered.length === 0) {
      sel.innerHTML = '<option value="">No matching patient found — Switch to "New Patient" above</option>';
    } else {
      sel.innerHTML = filtered.map(p => `<option value="${p.id}">${p.name} (MRN: ${p.id})</option>`).join('');
    }
    this.updateBookingPatientPreview();
  },

  updateBookingPatientPreview() {
    const sel = document.getElementById('book-patient-id');
    const preview = document.getElementById('book-patient-preview');
    if (!sel || !preview) return;

    const patId = sel.value;
    const pat = (this.cachedBookingPatients || []).find(p => p.id === patId);
    if (!pat) {
      preview.innerHTML = '';
      return;
    }

    const birthYear = pat.date_of_birth ? new Date(pat.date_of_birth).getFullYear() : null;
    const age = birthYear ? `${new Date().getFullYear() - birthYear} yrs` : '';

    preview.innerHTML = `
      <div style="background: white; border: 1px solid #cbd5e1; border-radius: 8px; padding: 0.65rem 0.85rem; margin-top: 0.5rem; font-size: 0.775rem; display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 0.5rem;">
        <div>
          <div style="font-weight: 800; color: var(--slate-900); font-size: 0.875rem;">${pat.name} <span style="color: var(--primary); font-size: 0.75rem; font-weight: 700;">(${pat.id})</span></div>
          <div style="color: var(--slate-600); font-size: 0.725rem; margin-top: 2px;">
            📞 ${pat.phone || 'No phone'} ${pat.email ? `• ✉️ ${pat.email}` : ''} ${age ? `• ${age}` : ''} ${pat.gender ? `• ${pat.gender}` : ''}
          </div>
        </div>
        <div>
          ${pat.insurance_provider ? `<span class="badge badge-success" style="font-size: 0.7rem;">🛡️ ${pat.insurance_provider}</span>` : `<span class="badge badge-neutral" style="font-size: 0.7rem;">Self-Pay</span>`}
        </div>
      </div>
    `;
  },

  async submitBookAppointment(event) {
    event.preventDefault();
    let patient_id = '';

    if (this.bookingPatientMode === 'new') {
      const fname = document.getElementById('new-pat-fname')?.value?.trim();
      const lname = document.getElementById('new-pat-lname')?.value?.trim();
      const phone = document.getElementById('new-pat-phone')?.value?.trim();
      const email = document.getElementById('new-pat-email')?.value?.trim() || '';
      const dob = document.getElementById('new-pat-dob')?.value || '1995-01-01';
      const gender = document.getElementById('new-pat-gender')?.value || 'Other';
      const insProvider = document.getElementById('new-pat-insurance')?.value?.trim() || '';
      const insPolicy = document.getElementById('new-pat-policy')?.value?.trim() || '';

      if (!fname || !lname || !phone) {
        showToast('Please enter patient first name, last name, and phone number', 'warning');
        return;
      }

      try {
        const createRes = await api.patients.create({
          first_name: fname,
          last_name: lname,
          phone,
          email,
          date_of_birth: dob,
          gender,
          insurance_provider: insProvider,
          insurance_policy_number: insPolicy
        });
        patient_id = createRes.data?.id;
        showToast(`Patient ${fname} ${lname} registered (${patient_id})`, 'info');
      } catch (err) {
        showToast('Failed to register new patient: ' + err.message, 'error');
        return;
      }
    } else {
      patient_id = document.getElementById('book-patient-id')?.value;
      if (!patient_id) {
        showToast('Please select a patient or switch to "New Patient"', 'warning');
        return;
      }
    }

    const doctor_id = document.getElementById('book-doctor-id').value;
    const appointment_date = document.getElementById('book-date').value;
    const time_slot = document.getElementById('book-slot').value;
    const type = document.getElementById('book-type').value;
    const reason = document.getElementById('book-reason').value || 'Routine Consultation';

    try {
      const aptRes = await api.appointments.create({
        patient_id,
        doctor_id,
        appointment_date,
        time_slot,
        type,
        reason
      });
      const booked = aptRes.data || {};
      showToast(`Appointment booked! Visit ID: ${booked.id || 'issued'} • Patient ID: ${booked.patient_id || patient_id}`, 'success');
      this.closeActiveModal();
      await this.navigate(this.currentView);
      this.showIssuedIdModal({
        title: 'Appointment Booked',
        patientId: booked.patient_id || patient_id,
        patientName: booked.patient_name || '',
        appointmentId: booked.id || '',
        extraLabel: booked.appointment_date ? `Slot: ${booked.appointment_date} • ${booked.time_slot || ''}` : ''
      });
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  async submitQuickAdmit(event) {
    event.preventDefault();
    const patientId = document.getElementById('quick-admit-patient').value;
    const bed_id = document.getElementById('quick-admit-bed').value;
    const reason = document.getElementById('quick-admit-reason').value;
    const notes = document.getElementById('quick-admit-notes').value;

    try {
      const res = await api.patients.admit(patientId, { bed_id, reason, notes });
      const pat = res.data || {};
      const bedLabel = pat.room_number ? `${pat.ward_type || 'Ward'} • Room ${pat.room_number} • Bed ${pat.bed_number || ''}` : '';
      showToast(`Admitted ${pat.name || patientId} (${bedLabel})`, 'success');
      this.closeActiveModal();
      await this.navigate(this.currentView);
      this.showIssuedIdModal({
        title: 'Patient Admitted to Bed',
        patientId: pat.id || patientId,
        patientName: pat.name || '',
        extraLabel: bedLabel
      });
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  copyHospitalId(text) {
    if (navigator.clipboard && window.isSecureContext) {
      navigator.clipboard.writeText(text).then(() => showToast(`Copied ${text}`, 'success')).catch(() => showToast(text, 'info'));
    } else {
      showToast(`ID: ${text}`, 'info');
    }
  },

  showIssuedIdModal({ title, patientId, patientName, appointmentId, extraLabel }) {
    const safe = (v) => String(v ?? '').replace(/[&<>"']/g, (ch) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[ch]));
    this.showDynamicModal(`
      <div class="modal-header">
        <div>
          <h3>✅ ${safe(title)}</h3>
          <p class="modal-subtitle">Unique ID visible across every hospital department</p>
        </div>
        <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
      </div>
      <div class="modal-body">
        <div class="issued-id-card">
          ${patientName ? `<div style="font-size: 1rem; font-weight: 800; color: var(--slate-900); margin-bottom: 0.75rem;">👤 ${safe(patientName)}</div>` : ''}
          ${patientId ? `
            <div class="issued-id-row">
              <div>
                <div class="issued-id-caption">UNIQUE PATIENT ID (MRN)</div>
                <div class="issued-id-value">${safe(patientId)}</div>
              </div>
              <button type="button" class="btn btn-secondary btn-sm" onclick="App.copyHospitalId('${safe(patientId)}')">Copy</button>
            </div>
          ` : ''}
          ${appointmentId ? `
            <div class="issued-id-row" style="margin-top: 0.65rem;">
              <div>
                <div class="issued-id-caption">UNIQUE APPOINTMENT ID</div>
                <div class="issued-id-value">${safe(appointmentId)}</div>
              </div>
              <button type="button" class="btn btn-secondary btn-sm" onclick="App.copyHospitalId('${safe(appointmentId)}')">Copy</button>
            </div>
          ` : ''}
          ${extraLabel ? `<div style="font-size: 0.82rem; font-weight: 700; color: #0369a1; margin-top: 0.75rem;">${safe(extraLabel)}</div>` : ''}
          <div style="font-size: 0.75rem; color: var(--slate-600); margin-top: 0.85rem;">
            Shared across Doctor, Nursing, Ward Beds, Laboratory, Pharmacy, Appointments & Billing.
          </div>
        </div>
      </div>
      <div class="modal-footer modal-footer-stacked-mobile">
        ${patientId && ['admin', 'doctor', 'staff'].includes(api.user?.role) ? `
          <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal(); PatientsView.viewChart('${safe(patientId)}')">📋 Open Patient Chart</button>
        ` : ''}
        <button type="button" class="btn btn-primary" onclick="App.closeActiveModal()">Done</button>
      </div>
    `);
  },

  async submitRegisterPatient(event) {
    event.preventDefault();
    const data = {
      first_name: document.getElementById('reg-fname').value,
      last_name: document.getElementById('reg-lname').value,
      date_of_birth: document.getElementById('reg-dob').value,
      gender: document.getElementById('reg-gender').value,
      blood_group: document.getElementById('reg-blood').value,
      phone: document.getElementById('reg-phone').value,
      email: document.getElementById('reg-email').value,
      insurance_provider: document.getElementById('reg-insurance')?.value || '',
      insurance_policy_number: document.getElementById('reg-insurance-policy')?.value || '',
      address: document.getElementById('reg-address').value,
      allergies: document.getElementById('reg-allergies').value
    };
    const bedId = document.getElementById('reg-admit-bed')?.value || '';
    const admitReason = document.getElementById('reg-admit-reason')?.value || 'Direct hospital admission';

    try {
      const regRes = await api.patients.create(data);
      let patient = regRes.data || {};
      let bedLabel = '';
      if (bedId && patient.id) {
        const admitRes = await api.patients.admit(patient.id, { bed_id: bedId, reason: admitReason });
        patient = admitRes.data || patient;
        bedLabel = patient.room_number ? `Admitted: ${patient.ward_type || 'Ward'} • Room ${patient.room_number} • Bed ${patient.bed_number || ''}` : 'Admitted to hospital bed';
      }
      showToast(`Registered ${patient.name || 'patient'} — ID: ${patient.id || 'issued'}`, 'success');
      this.closeActiveModal();
      await this.navigate(this.currentView === 'billing' ? 'billing' : 'patients');
      this.showIssuedIdModal({
        title: bedId ? 'Patient Registered & Admitted' : 'Patient Registered',
        patientId: patient.id || '',
        patientName: patient.name || `${data.first_name} ${data.last_name}`.trim(),
        extraLabel: bedLabel
      });
    } catch (err) {
      showToast(err.message, 'error');
    }
  }
};

window.App = App;
document.addEventListener('DOMContentLoaded', () => App.init());

