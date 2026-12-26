/**
 * Dedicated Patient Portal View (Clean Healthcare Blue & Teal Experience)
 * Covers all 11 patient sections using strictly patient-scoped backend APIs.
 */
const PatientPortalView = {
  section: 'overview',
  cache: {},
  _bookingDoctors: [],
  _aptTab: 'upcoming',

  SECTIONS: [
    { key: 'overview', icon: '🏠', label: 'Dashboard' },
    { key: 'doctors', icon: '🩺', label: 'Find a Doctor' },
    { key: 'appointments', icon: '📅', label: 'My Appointments' },
    { key: 'records', icon: '📁', label: 'Medical Records' },
    { key: 'prescriptions', icon: '💊', label: 'My Prescriptions' },
    { key: 'reports', icon: '🧪', label: 'Lab & Reports' },
    { key: 'admissions', icon: '🛏️', label: 'My Admissions' },
    { key: 'billing', icon: '💳', label: 'Bills & Payments' },
    { key: 'notifications', icon: '🔔', label: 'Notifications' },
    { key: 'support', icon: '💬', label: 'Help & Support' },
    { key: 'profile', icon: '👤', label: 'My Profile' }
  ],

  escapeHtml(str) {
    return String(str ?? '').replace(/[&<>"']/g, (ch) => ({
      '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[ch]));
  },

  money(val) {
    return `$${Number(val || 0).toFixed(2)}`;
  },

  initials(name) {
    return String(name || 'P').replace(/^Dr\.\s*/i, '').split(/\s+/).filter(Boolean).slice(0, 2).map(s => s[0].toUpperCase()).join('') || 'P';
  },

  statusBadge(status) {
    const s = String(status || '').toLowerCase();
    const map = {
      completed: ['pp-badge-teal', 'Completed'],
      confirmed: ['pp-badge-blue', 'Confirmed'],
      scheduled: ['pp-badge-sky', 'Scheduled'],
      in_progress: ['pp-badge-amber', 'In Consultation'],
      cancelled: ['pp-badge-rose', 'Cancelled'],
      no_show: ['pp-badge-slate', 'No Show'],
      paid: ['pp-badge-teal', 'Paid'],
      partially_paid: ['pp-badge-amber', 'Partially Paid'],
      unpaid: ['pp-badge-rose', 'Unpaid'],
      dispensed: ['pp-badge-teal', 'Dispensed'],
      pending: ['pp-badge-amber', 'Pending'],
      admitted: ['pp-badge-blue', 'Admitted'],
      discharged: ['pp-badge-slate', 'Discharged'],
      available: ['pp-badge-teal', 'Available'],
      in_consultation: ['pp-badge-amber', 'In Consultation'],
      on_leave: ['pp-badge-slate', 'On Leave'],
      open: ['pp-badge-amber', 'Open'],
      resolved: ['pp-badge-teal', 'Resolved']
    };
    const [cls, label] = map[s] || ['pp-badge-slate', status || 'Unknown'];
    return `<span class="pp-badge ${cls}">${this.escapeHtml(label)}</span>`;
  },

  go(sectionKey) {
    this.section = sectionKey || 'overview';
    App.navigate('dashboard');
  },

  async render() {
    let bodyHtml = '';
    try {
      switch (this.section) {
        case 'doctors': bodyHtml = await this.renderDoctors(); break;
        case 'appointments': bodyHtml = await this.renderAppointments(); break;
        case 'records': bodyHtml = await this.renderRecords(); break;
        case 'prescriptions': bodyHtml = await this.renderPrescriptions(); break;
        case 'reports': bodyHtml = await this.renderLabReports(); break;
        case 'admissions': bodyHtml = await this.renderAdmissions(); break;
        case 'billing': bodyHtml = await this.renderBilling(); break;
        case 'notifications': bodyHtml = await this.renderNotifications(); break;
        case 'support': bodyHtml = await this.renderSupport(); break;
        case 'profile': bodyHtml = await this.renderProfile(); break;
        default: bodyHtml = await this.renderOverview(); break;
      }
    } catch (err) {
      bodyHtml = `
        <div class="pp-card pp-empty">
          <div class="pp-empty-icon">⚠️</div>
          <h3>Unable to load this section</h3>
          <p>${this.escapeHtml(err?.message || 'Please try again in a moment.')}</p>
          <button class="pp-btn pp-btn-primary" onclick="PatientPortalView.go('${this.escapeHtml(this.section)}')">Retry</button>
        </div>
      `;
    }

    const navHtml = this.renderNavBar();
    return `
      <div class="pp-shell">
        ${navHtml}
        <div class="pp-content">
          ${bodyHtml}
        </div>
      </div>
    `;
  },

  renderNavBar() {
    const unread = Number(this.cache.unread || 0);
    return `
      <nav class="pp-tabs" aria-label="Patient portal sections">
        ${this.SECTIONS.map(sec => `
          <button type="button" class="pp-tab ${this.section === sec.key ? 'active' : ''}" onclick="PatientPortalView.go('${sec.key}')">
            <span aria-hidden="true">${sec.icon}</span>
            <span>${this.escapeHtml(sec.label)}</span>
            ${sec.key === 'notifications' && unread > 0 ? `<span class="pp-count-pill">${unread}</span>` : ''}
          </button>
        `).join('')}
      </nav>
    `;
  },

  // ==================== 1. PATIENT DASHBOARD ====================
  async renderOverview() {
    const res = await api.patientPortal.getDashboard();
    const d = res.data || {};
    this.cache.unread = d.unread_notifications || 0;
    const p = d.patient || {};
    const up = d.upcoming_appointment;
    const fu = d.follow_up_appointment;
    const bill = d.billing_summary || {};
    const adm = d.current_admission;
    const rxs = d.recent_prescriptions || [];
    const labs = d.latest_lab_reports || [];
    const notes = d.recent_notifications || [];

    return `
      <section class="pp-hero">
        <div class="pp-hero-left">
          <div class="pp-avatar-lg">${this.escapeHtml(this.initials(p.name))}</div>
          <div>
            <div class="pp-hero-pills">
              <span class="pp-hero-pill">Patient Portal</span>
              ${p.id ? `<span class="pp-hero-pill is-mono">ID: ${this.escapeHtml(p.id)}</span>` : ''}
            </div>
            <h1>Welcome, ${this.escapeHtml(p.name || api.user?.name || 'Patient')}</h1>
            <p>${this.escapeHtml(d.hospital?.name || 'Metropolitan General Hospital')} • Personalized care dashboard</p>
          </div>
        </div>
        <div class="pp-quick-actions">
          <button class="pp-btn pp-btn-white" onclick="PatientPortalView.openBookModal()">📅 Book Appointment</button>
          <button class="pp-btn pp-btn-glass" onclick="PatientPortalView.go('doctors')">🩺 Find a Doctor</button>
          <button class="pp-btn pp-btn-glass" onclick="PatientPortalView.go('prescriptions')">💊 View Prescription</button>
          <button class="pp-btn pp-btn-glass" onclick="PatientPortalView.go('reports')">🧪 View Lab Report</button>
          <button class="pp-btn pp-btn-glass" onclick="PatientPortalView.go('billing')">💳 Pay Bill</button>
        </div>
      </section>

      ${adm ? `
        <div class="pp-banner-info">
          <div>
            <strong>🛏️ Currently Admitted:</strong>
            ${this.escapeHtml(adm.ward_type || 'Inpatient Ward')} • Room ${this.escapeHtml(adm.room_number || 'Pending')} • Bed ${this.escapeHtml(adm.bed_number || 'Pending')}
            ${adm.doctor_name ? ` • Treating: ${this.escapeHtml(adm.doctor_name)}` : ''}
          </div>
          <button class="pp-btn pp-btn-sm pp-btn-outline" onclick="PatientPortalView.go('admissions')">View Admission</button>
        </div>
      ` : ''}

      <div class="pp-kpi-grid">
        <div class="pp-kpi">
          <span class="pp-kpi-label">Upcoming Appointment</span>
          <div class="pp-kpi-val">${up ? this.escapeHtml(up.appointment_date) : 'None'}</div>
          <span class="pp-kpi-sub">${up ? `${this.escapeHtml(up.doctor_name)} • ${this.escapeHtml(up.time_slot)}` : 'No upcoming visit booked'}</span>
        </div>
        <div class="pp-kpi">
          <span class="pp-kpi-label">Recent Prescriptions</span>
          <div class="pp-kpi-val">${rxs.length}</div>
          <span class="pp-kpi-sub">${rxs[0] ? `Latest: ${this.escapeHtml(rxs[0].id)}` : 'No prescriptions yet'}</span>
        </div>
        <div class="pp-kpi">
          <span class="pp-kpi-label">Published Lab Reports</span>
          <div class="pp-kpi-val">${labs.length}</div>
          <span class="pp-kpi-sub">Verified &amp; ready to download</span>
        </div>
        <div class="pp-kpi">
          <span class="pp-kpi-label">Outstanding Bill</span>
          <div class="pp-kpi-val ${Number(bill.total_due || 0) > 0 ? 'is-alert' : 'is-teal'}">${this.money(bill.total_due)}</div>
          <span class="pp-kpi-sub">${this.escapeHtml(bill.claim_status || 'Self-Pay')}</span>
        </div>
      </div>

      ${fu ? `
        <div class="pp-card pp-followup">
          <div>
            <span class="pp-badge pp-badge-teal">Follow-Up Scheduled</span>
            <strong>${this.escapeHtml(fu.doctor_name)}</strong> — ${this.escapeHtml(fu.appointment_date)} • ${this.escapeHtml(fu.time_slot)}
          </div>
          <button class="pp-btn pp-btn-sm pp-btn-primary" onclick="PatientPortalView.go('appointments')">Manage Visit</button>
        </div>
      ` : ''}

      <div class="pp-two-col">
        <div class="pp-card">
          <div class="pp-card-head">
            <h2>Latest Verified Lab Reports</h2>
            <button class="pp-link" onclick="PatientPortalView.go('reports')">View all →</button>
          </div>
          ${labs.length === 0 ? `<p class="pp-muted">No verified laboratory reports published yet.</p>` : labs.map(l => `
            <div class="pp-list-row">
              <div>
                <strong>${this.escapeHtml(l.test_name)}</strong>
                <div class="pp-meta">${this.escapeHtml(l.completed_at || l.scheduled_date || '')} • ${this.escapeHtml(l.doctor_name || 'Ordered')}</div>
              </div>
              <button class="pp-btn pp-btn-sm pp-btn-outline" onclick="PatientPortalView.openVerifiedLabReport('${this.escapeHtml(l.id)}')">View</button>
            </div>
          `).join('')}
        </div>

        <div class="pp-card">
          <div class="pp-card-head">
            <h2>Recent Prescriptions</h2>
            <button class="pp-link" onclick="PatientPortalView.go('prescriptions')">View all →</button>
          </div>
          ${rxs.length === 0 ? `<p class="pp-muted">No prescriptions issued yet.</p>` : rxs.map(rx => `
            <div class="pp-list-row">
              <div>
                <strong>${this.escapeHtml(rx.id)} — ${this.escapeHtml(rx.diagnosis || 'Prescription')}</strong>
                <div class="pp-meta">${this.escapeHtml(rx.doctor_name)} • ${(rx.items || []).length} medicine(s)</div>
              </div>
              ${this.statusBadge(rx.status)}
            </div>
          `).join('')}
        </div>
      </div>

      <div class="pp-card">
        <div class="pp-card-head">
          <h2>Recent Notifications ${d.unread_notifications > 0 ? `<span class="pp-count-pill">${d.unread_notifications} unread</span>` : ''}</h2>
          <button class="pp-link" onclick="PatientPortalView.go('notifications')">Open inbox →</button>
        </div>
        ${notes.length === 0 ? `<p class="pp-muted">You are all caught up.</p>` : notes.map(n => `
          <div class="pp-list-row ${Number(n.is_read) === 0 ? 'is-unread' : ''}">
            <div>
              <strong>${this.escapeHtml(n.title)}</strong>
              <div class="pp-meta">${this.escapeHtml(n.message)}</div>
            </div>
            ${Number(n.is_read) === 0 ? `<button class="pp-btn pp-btn-sm pp-btn-outline" onclick="PatientPortalView.markRead('${this.escapeHtml(n.id)}', true)">Mark read</button>` : `<span class="pp-meta">Read</span>`}
          </div>
        `).join('')}
      </div>
    `;
  },

  // ==================== 2. FIND A DOCTOR ====================
  async renderDoctors() {
    const res = await api.patientPortal.getDoctors();
    const docs = res.data || [];
    this.cache.doctors = docs;
    const depts = Array.from(new Set(docs.map(d => d.department_name).filter(Boolean))).sort();
    const specs = Array.from(new Set(docs.map(d => d.specialization).filter(Boolean))).sort();

    return `
      <div class="pp-section-head">
        <div>
          <h1>Find a Doctor</h1>
          <p>Search hospital specialists by department, specialization, and availability</p>
        </div>
      </div>

      <div class="pp-filter-bar">
        <input type="search" id="pp-doc-search" class="pp-input" placeholder="Search doctor name, specialty, or qualification..." oninput="PatientPortalView.filterDoctors()">
        <select id="pp-doc-dept" class="pp-input" onchange="PatientPortalView.filterDoctors()">
          <option value="">All Departments</option>
          ${depts.map(dep => `<option value="${this.escapeHtml(dep)}">${this.escapeHtml(dep)}</option>`).join('')}
        </select>
        <select id="pp-doc-spec" class="pp-input" onchange="PatientPortalView.filterDoctors()">
          <option value="">All Specializations</option>
          ${specs.map(s => `<option value="${this.escapeHtml(s)}">${this.escapeHtml(s)}</option>`).join('')}
        </select>
        <select id="pp-doc-avail" class="pp-input" onchange="PatientPortalView.filterDoctors()">
          <option value="">Any Availability</option>
          <option value="available">Available</option>
          <option value="in_consultation">In Consultation</option>
          <option value="on_leave">On Leave</option>
        </select>
      </div>

      <div id="pp-doctors-grid" class="pp-doc-grid">
        ${this.renderDoctorCards(docs)}
      </div>
    `;
  },

  filterDoctors() {
    const q = (document.getElementById('pp-doc-search')?.value || '').toLowerCase().trim();
    const dept = document.getElementById('pp-doc-dept')?.value || '';
    const spec = document.getElementById('pp-doc-spec')?.value || '';
    const avail = document.getElementById('pp-doc-avail')?.value || '';
    const filtered = (this.cache.doctors || []).filter(d => {
      const matchQ = !q || [d.name, d.specialization, d.department_name, d.qualification].some(v => String(v || '').toLowerCase().includes(q));
      const matchDept = !dept || d.department_name === dept;
      const matchSpec = !spec || d.specialization === spec;
      const matchAvail = !avail || d.availability_status === avail;
      return matchQ && matchDept && matchSpec && matchAvail;
    });
    const grid = document.getElementById('pp-doctors-grid');
    if (grid) grid.innerHTML = this.renderDoctorCards(filtered);
  },

  renderDoctorCards(docs) {
    if (!docs.length) {
      return `<div class="pp-card pp-empty" style="grid-column: 1 / -1;"><div class="pp-empty-icon">🩺</div><h3>No matching doctors found</h3><p>Try clearing your search or availability filters.</p></div>`;
    }
    return docs.map(doc => `
      <article class="pp-doc-card">
        <div class="pp-doc-top">
          <div class="pp-doc-avatar">${this.escapeHtml(this.initials(doc.name))}</div>
          <div style="min-width: 0;">
            <h3>${this.escapeHtml(doc.name)}</h3>
            <div class="pp-doc-spec">${this.escapeHtml(doc.specialization)}</div>
            <div class="pp-meta">${this.escapeHtml(doc.department_name || 'Clinical')}</div>
          </div>
        </div>
        <div class="pp-doc-details">
          <div><span>Qualification</span><strong>${this.escapeHtml(doc.qualification || 'Medical Specialist')}</strong></div>
          <div><span>Experience</span><strong>${Number(doc.experience_years || 0)}+ Years</strong></div>
          <div><span>Schedule</span><strong>${this.escapeHtml(doc.schedule_days || 'Mon–Fri')} • ${this.escapeHtml(doc.shift_hours || '')}</strong></div>
          <div><span>Consultation Fee</span><strong>${this.money(doc.consultation_fee)}</strong></div>
        </div>
        <div class="pp-doc-foot">
          ${this.statusBadge(doc.availability_status)}
          <button class="pp-btn pp-btn-primary pp-btn-sm" ${doc.availability_status === 'on_leave' ? 'disabled' : ''} onclick="PatientPortalView.openBookModal('${this.escapeHtml(doc.id)}')">
            📅 Book Appointment
          </button>
        </div>
      </article>
    `).join('');
  },

  // ==================== 3. MY APPOINTMENTS ====================
  async renderAppointments() {
    const res = await api.patientPortal.getAppointments();
    const list = res.data || [];
    this.cache.appointments = list;
    const upcoming = list.filter(a => ['scheduled', 'confirmed', 'in_progress'].includes(a.status));
    const previous = list.filter(a => !['scheduled', 'confirmed', 'in_progress'].includes(a.status));
    const shown = this._aptTab === 'previous' ? previous : upcoming;

    return `
      <div class="pp-section-head">
        <div>
          <h1>My Appointments</h1>
          <p>Book consultations, track your queue token, reschedule, or cancel eligible visits</p>
        </div>
        <button class="pp-btn pp-btn-primary" onclick="PatientPortalView.openBookModal()">📅 Book Appointment</button>
      </div>

      <div class="pp-subtabs">
        <button class="pp-subtab ${this._aptTab === 'upcoming' ? 'active' : ''}" onclick="PatientPortalView._aptTab='upcoming'; PatientPortalView.go('appointments')">Upcoming (${upcoming.length})</button>
        <button class="pp-subtab ${this._aptTab === 'previous' ? 'active' : ''}" onclick="PatientPortalView._aptTab='previous'; PatientPortalView.go('appointments')">Previous (${previous.length})</button>
      </div>

      <div class="pp-card">
        ${shown.length === 0 ? `
          <div class="pp-empty">
            <div class="pp-empty-icon">📅</div>
            <h3>No ${this._aptTab} appointments</h3>
            <p>${this._aptTab === 'upcoming' ? 'Choose a specialist and time slot to schedule your visit.' : 'Your past and cancelled visits will appear here.'}</p>
            <button class="pp-btn pp-btn-primary" onclick="PatientPortalView.openBookModal()">Book Appointment</button>
          </div>
        ` : `
          <div class="table-responsive">
            <table class="pp-table">
              <thead>
                <tr>
                  <th>Date &amp; Slot</th>
                  <th>Doctor / Dept</th>
                  <th>Queue Token</th>
                  <th>Fee</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                ${shown.map(a => {
                  const canModify = ['scheduled', 'confirmed'].includes(a.status);
                  return `
                    <tr>
                      <td><strong>${this.escapeHtml(a.appointment_date)}</strong><div class="pp-meta">${this.escapeHtml(a.time_slot)}</div><div class="pp-mono-xs">${this.escapeHtml(a.id)}</div></td>
                      <td><strong>${this.escapeHtml(a.doctor_name)}</strong><div class="pp-meta">${this.escapeHtml(a.department_name || '')}</div>${a.reason ? `<div class="pp-meta">${this.escapeHtml(a.reason)}</div>` : ''}</td>
                      <td>${a.queue_token ? `<span class="pp-token">${this.escapeHtml(a.queue_token)}</span>` : '—'}<div class="pp-meta">${this.escapeHtml(a.check_in_status || '')}</div></td>
                      <td><strong>${this.money(a.consultation_fee)}</strong></td>
                      <td>${this.statusBadge(a.status)}</td>
                      <td>
                        <div class="pp-actions-row">
                          ${canModify ? `
                            <button class="pp-btn pp-btn-sm pp-btn-outline" onclick="PatientPortalView.openRescheduleModal('${this.escapeHtml(a.id)}', '${this.escapeHtml(a.doctor_id)}')">Reschedule</button>
                            <button class="pp-btn pp-btn-sm pp-btn-danger-outline" onclick="PatientPortalView.cancelAppointment('${this.escapeHtml(a.id)}')">Cancel</button>
                          ` : ''}
                          ${a.status === 'completed' ? `
                            <button class="pp-btn pp-btn-sm pp-btn-outline" onclick="PatientPortalView.openBookModal('${this.escapeHtml(a.doctor_id)}', 'follow_up')">Book Follow-Up</button>
                          ` : ''}
                        </div>
                      </td>
                    </tr>
                  `;
                }).join('')}
              </tbody>
            </table>
          </div>
        `}
      </div>
    `;
  },

  async openBookModal(preDoctorId = null, visitType = 'general_checkup') {
    const res = await api.patientPortal.getDoctors();
    this._bookingDoctors = (res.data || []).filter(d => d.availability_status !== 'on_leave');
    if (!this._bookingDoctors.length) {
      showToast('No doctors are currently available for booking.', 'warning');
      return;
    }
    const depts = Array.from(new Set(this._bookingDoctors.map(d => d.department_name).filter(Boolean))).sort();
    const initialDoc = (preDoctorId && this._bookingDoctors.find(d => d.id === preDoctorId)) || this._bookingDoctors[0];
    const tomorrow = new Date();
    tomorrow.setDate(tomorrow.getDate() + 1);
    const minDate = new Date().toISOString().split('T')[0];
    const defaultDate = tomorrow.toISOString().split('T')[0];

    App.showDynamicModal(`
      <div class="modal-header">
        <div>
          <h3>📅 ${visitType === 'follow_up' ? 'Book Follow-Up Appointment' : 'Book an Appointment'}</h3>
          <p class="modal-subtitle">Select department, doctor, available date &amp; time slot, then review charges</p>
        </div>
        <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
      </div>
      <form class="modal-form" onsubmit="PatientPortalView.submitBooking(event)">
        <input type="hidden" id="pp-book-type" value="${this.escapeHtml(visitType)}">
        <div class="modal-body register-patient-body">
          <div class="form-grid register-patient-grid">
            <div class="form-group">
              <label class="form-label" for="pp-book-dept">Department</label>
              <select id="pp-book-dept" class="form-select" onchange="PatientPortalView.onBookDeptChange()">
                <option value="">All Departments</option>
                ${depts.map(dep => `<option value="${this.escapeHtml(dep)}" ${dep === initialDoc.department_name ? 'selected' : ''}>${this.escapeHtml(dep)}</option>`).join('')}
              </select>
            </div>
            <div class="form-group">
              <label class="form-label" for="pp-book-doc">Doctor *</label>
              <select id="pp-book-doc" class="form-select" required onchange="PatientPortalView.loadAvailableSlots()">
                ${this._bookingDoctors.map(d => `<option value="${this.escapeHtml(d.id)}" ${d.id === initialDoc.id ? 'selected' : ''}>${this.escapeHtml(d.name)} (${this.escapeHtml(d.specialization)})</option>`).join('')}
              </select>
            </div>
            <div class="form-group">
              <label class="form-label" for="pp-book-date">Preferred Date *</label>
              <input type="date" id="pp-book-date" class="form-input" value="${defaultDate}" min="${minDate}" required onchange="PatientPortalView.loadAvailableSlots()">
            </div>
            <div class="form-group">
              <label class="form-label" for="pp-book-slot">Available Time Slot *</label>
              <select id="pp-book-slot" class="form-select" required>
                <option value="">Loading slots...</option>
              </select>
            </div>
          </div>
          <div class="form-group">
            <label class="form-label" for="pp-book-reason">Reason for Visiting *</label>
            <textarea id="pp-book-reason" class="form-textarea" rows="2" placeholder="Briefly describe your symptoms or consultation reason..." required></textarea>
          </div>
          <div id="pp-book-fee-box" class="pp-fee-summary"></div>
        </div>
        <div class="modal-footer modal-footer-stacked-mobile">
          <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
          <button type="submit" class="pp-btn pp-btn-primary">Confirm Booking</button>
        </div>
      </form>
    `);
    await this.loadAvailableSlots();
  },

  onBookDeptChange() {
    const dept = document.getElementById('pp-book-dept')?.value || '';
    const sel = document.getElementById('pp-book-doc');
    if (!sel) return;
    const docs = dept ? this._bookingDoctors.filter(d => d.department_name === dept) : this._bookingDoctors;
    sel.innerHTML = docs.map(d => `<option value="${this.escapeHtml(d.id)}">${this.escapeHtml(d.name)} (${this.escapeHtml(d.specialization)})</option>`).join('');
    this.loadAvailableSlots();
  },

  async loadAvailableSlots() {
    const docId = document.getElementById('pp-book-doc')?.value;
    const date = document.getElementById('pp-book-date')?.value;
    const slotEl = document.getElementById('pp-book-slot');
    const feeBox = document.getElementById('pp-book-fee-box');
    const doc = this._bookingDoctors.find(d => d.id === docId);
    if (feeBox && doc) {
      const fee = Number(doc.consultation_fee || 0);
      feeBox.innerHTML = `<div><span>Consultation Charge (${this.escapeHtml(doc.name)})</span><strong>${this.money(fee)}</strong></div><div class="pp-meta">Standard service tax applies upon completion. Final invoice appears in Bills &amp; Payments.</div>`;
    }
    if (!docId || !date || !slotEl) return;
    try {
      const res = await api.patientPortal.getDoctorSlots(docId, date);
      const slots = (res.data?.slots || []).filter(s => s.available);
      if (!slots.length) {
        slotEl.innerHTML = `<option value="">No available slots on this date</option>`;
        return;
      }
      slotEl.innerHTML = slots.map(s => `<option value="${this.escapeHtml(s.time_slot || s.slot || s)}">${this.escapeHtml(s.time_slot || s.slot || s)}</option>`).join('');
    } catch {
      slotEl.innerHTML = `<option value="">Unable to check slots — pick another date</option>`;
    }
  },

  async submitBooking(e) {
    e.preventDefault();
    const slot = document.getElementById('pp-book-slot')?.value;
    if (!slot) {
      showToast('Please choose an available time slot.', 'warning');
      return;
    }
    try {
      const res = await api.appointments.create({
        doctor_id: document.getElementById('pp-book-doc').value,
        appointment_date: document.getElementById('pp-book-date').value,
        time_slot: slot,
        reason: document.getElementById('pp-book-reason').value.trim(),
        type: document.getElementById('pp-book-type').value || 'general_checkup'
      });
      showToast(`Appointment confirmed (${res.data?.id || ''})!`, 'success');
      App.closeActiveModal();
      this._aptTab = 'upcoming';
      this.go('appointments');
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  async openRescheduleModal(aptId, doctorId) {
    const minDate = new Date().toISOString().split('T')[0];
    App.showDynamicModal(`
      <div class="modal-header">
        <h3>Reschedule Appointment (${this.escapeHtml(aptId)})</h3>
        <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
      </div>
      <form class="modal-form" onsubmit="PatientPortalView.submitReschedule(event, '${this.escapeHtml(aptId)}')">
        <div class="modal-body">
          <div class="form-group">
            <label class="form-label" for="pp-resch-date">New Date *</label>
            <input type="date" id="pp-resch-date" class="form-input" min="${minDate}" value="${minDate}" required onchange="PatientPortalView.loadRescheduleSlots('${this.escapeHtml(doctorId)}')">
          </div>
          <div class="form-group" style="margin-bottom: 0;">
            <label class="form-label" for="pp-resch-slot">New Available Slot *</label>
            <select id="pp-resch-slot" class="form-select" required><option value="">Loading slots...</option></select>
          </div>
        </div>
        <div class="modal-footer modal-footer-stacked-mobile">
          <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
          <button type="submit" class="pp-btn pp-btn-primary">Confirm Reschedule</button>
        </div>
      </form>
    `);
    await this.loadRescheduleSlots(doctorId);
  },

  async loadRescheduleSlots(doctorId) {
    const date = document.getElementById('pp-resch-date')?.value;
    const sel = document.getElementById('pp-resch-slot');
    if (!sel || !date) return;
    try {
      const res = await api.patientPortal.getDoctorSlots(doctorId, date);
      const slots = (res.data?.slots || []).filter(s => s.available);
      sel.innerHTML = slots.length
        ? slots.map(s => `<option value="${this.escapeHtml(s.time_slot || s.slot || s)}">${this.escapeHtml(s.time_slot || s.slot || s)}</option>`).join('')
        : `<option value="">No slots available</option>`;
    } catch {
      sel.innerHTML = `<option value="">Unable to check slots — pick another date</option>`;
    }
  },

  async submitReschedule(e, aptId) {
    e.preventDefault();
    try {
      await api.appointments.reschedule(aptId, {
        appointment_date: document.getElementById('pp-resch-date').value,
        time_slot: document.getElementById('pp-resch-slot').value
      });
      showToast('Appointment rescheduled successfully.', 'success');
      App.closeActiveModal();
      this.go('appointments');
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  async cancelAppointment(aptId) {
    if (!confirm(`Cancel appointment ${aptId}? This cannot be undone.`)) return;
    try {
      await api.appointments.cancel(aptId, 'Cancelled by patient via portal');
      showToast('Appointment cancelled.', 'info');
      this.go('appointments');
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  // ==================== 4. MEDICAL RECORDS ====================
  async renderRecords() {
    const res = await api.patientPortal.getRecords(this.cache.recordFilter || {});
    const data = res.data || {};
    const consults = data.consultations || [];
    const discharges = data.discharge_summaries || [];

    return `
      <div class="pp-section-head">
        <div>
          <h1>Medical Records</h1>
          <p>Read-only clinically verified health history, diagnoses, allergies, and discharge summaries</p>
        </div>
        <button class="pp-btn pp-btn-outline" onclick="window.print()">🖨️ Print Summary</button>
      </div>

      <div class="pp-card pp-verified-strip">
        <div><span class="pp-verified-tag">Clinically Verified</span> Blood Group: <strong>${this.escapeHtml(data.blood_group || 'N/A')}</strong></div>
        <div><span class="pp-verified-tag">Recorded Allergies</span> <strong style="color: #b91c1c;">${this.escapeHtml(data.allergies || 'None recorded')}</strong></div>
        <div><span class="pp-verified-tag">Chronic Conditions</span> <strong>${this.escapeHtml(data.chronic_conditions || 'None recorded')}</strong></div>
      </div>

      <div class="pp-filter-bar">
        <input type="date" id="pp-rec-from" class="pp-input" value="${this.escapeHtml(this.cache.recordFilter?.from_date || '')}" aria-label="From date">
        <input type="date" id="pp-rec-to" class="pp-input" value="${this.escapeHtml(this.cache.recordFilter?.to_date || '')}" aria-label="To date">
        <button class="pp-btn pp-btn-primary pp-btn-sm" onclick="PatientPortalView.applyRecordDates()">Apply Date Filter</button>
        <button class="pp-btn pp-btn-outline pp-btn-sm" onclick="PatientPortalView.cache.recordFilter={}; PatientPortalView.go('records')">Reset</button>
      </div>

      <div class="pp-card printable-patient-report">
        <div class="pp-card-head"><h2>Consultation &amp; Treatment History (${consults.length})</h2></div>
        ${consults.length === 0 ? `<div class="pp-empty"><div class="pp-empty-icon">📁</div><h3>No consultation records found</h3><p>Published visit summaries authored by your doctors will appear here.</p></div>` : consults.map(r => `
          <div class="pp-record-item">
            <div class="pp-record-top">
              <strong>${this.escapeHtml(r.diagnosis || 'Clinical Consultation')}</strong>
              <span class="pp-meta">${this.escapeHtml(r.created_at || '')}</span>
            </div>
            <div class="pp-meta">Doctor: <strong>${this.escapeHtml(r.doctor_name || 'Attending Physician')}</strong></div>
            ${r.symptoms ? `<div class="pp-record-line"><strong>Symptoms:</strong> ${this.escapeHtml(r.symptoms)}</div>` : ''}
            ${r.prescription ? `<div class="pp-record-line"><strong>Treatment / Prescribed:</strong> ${this.escapeHtml(r.prescription)}</div>` : ''}
            ${r.notes ? `<div class="pp-record-line"><strong>Published Clinical Summary:</strong> ${this.escapeHtml(r.notes)}</div>` : ''}
          </div>
        `).join('')}
      </div>

      ${discharges.length > 0 ? `
        <div class="pp-card">
          <div class="pp-card-head"><h2>Discharge Summaries (${discharges.length})</h2></div>
          ${discharges.map(a => `
            <div class="pp-record-item">
              <div class="pp-record-top"><strong>Admission ${this.escapeHtml(a.id)}</strong><span class="pp-meta">Discharged: ${this.escapeHtml(a.discharge_date || '')}</span></div>
              <div class="pp-meta">${this.escapeHtml(a.ward_type || '')} • Room ${this.escapeHtml(a.room_number || '')} • Dr. ${this.escapeHtml(a.doctor_name || '')}</div>
              ${a.notes ? `<div class="pp-record-line">${this.escapeHtml(a.notes)}</div>` : ''}
            </div>
          `).join('')}
        </div>
      ` : ''}
    `;
  },

  applyRecordDates() {
    this.cache.recordFilter = {
      from_date: document.getElementById('pp-rec-from')?.value || '',
      to_date: document.getElementById('pp-rec-to')?.value || ''
    };
    this.go('records');
  },

  // ==================== 5. MY PRESCRIPTIONS ====================
  async renderPrescriptions() {
    const res = await api.patientPortal.getPrescriptions();
    const list = res.data || [];
    this.cache.prescriptions = list;

    return `
      <div class="pp-section-head">
        <div>
          <h1>My Prescriptions</h1>
          <p>Original clinician-approved prescriptions and dosing instructions</p>
        </div>
      </div>

      ${list.length === 0 ? `
        <div class="pp-card pp-empty"><div class="pp-empty-icon">💊</div><h3>No prescriptions on file</h3><p>Prescriptions issued by your doctor will appear here ready for viewing and PDF download.</p></div>
      ` : list.map(rx => `
        <div class="pp-card">
          <div class="pp-card-head">
            <div>
              <h2>${this.escapeHtml(rx.id)} — ${this.escapeHtml(rx.diagnosis || 'Prescription')}</h2>
              <div class="pp-meta">Prescribed by <strong>${this.escapeHtml(rx.doctor_name)}</strong> • ${this.escapeHtml((rx.created_at || '').split(' ')[0])}</div>
            </div>
            <div class="pp-actions-row">
              ${this.statusBadge(rx.status)}
              <button class="pp-btn pp-btn-sm pp-btn-primary" onclick="PatientPortalView.viewPrescriptionPdf('${this.escapeHtml(rx.id)}')">🖨️ View / PDF</button>
            </div>
          </div>
          <div class="table-responsive">
            <table class="pp-table">
              <thead><tr><th>Medicine Name</th><th>Dosage</th><th>Frequency</th><th>Duration</th><th>Quantity</th></tr></thead>
              <tbody>
                ${(rx.items || []).map(it => `
                  <tr>
                    <td><strong>${this.escapeHtml(it.medicine_name)}</strong></td>
                    <td>${this.escapeHtml(it.dosage)}</td>
                    <td>${this.escapeHtml(it.frequency)}</td>
                    <td>${this.escapeHtml(String(it.duration_days))} days</td>
                    <td>${this.escapeHtml(String(it.quantity))}</td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        </div>
      `).join('')}
    `;
  },

  viewPrescriptionPdf(rxId) {
    const rx = (this.cache.prescriptions || []).find(r => r.id === rxId);
    if (!rx) return;
    App.showDynamicModal(`
      <div class="modal-header no-print">
        <h3>Prescription ${this.escapeHtml(rx.id)}</h3>
        <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
      </div>
      <div class="modal-body">
        <div class="printable-pharmacy-receipt">
          <div class="labsmart-letterhead">
            <div>
              <div class="labsmart-brand">💊 METROPOLITAN GENERAL HOSPITAL</div>
              <div class="labsmart-subbrand">CLINICIAN-APPROVED PRESCRIPTION RECORD</div>
            </div>
            ${this.statusBadge(rx.status)}
          </div>
          <div class="labsmart-meta-grid">
            <div class="labsmart-meta-col">
              <div class="labsmart-meta-row"><span>Patient</span><strong>${this.escapeHtml(rx.patient_name)} (${this.escapeHtml(rx.patient_id)})</strong></div>
              <div class="labsmart-meta-row"><span>Diagnosis</span><strong>${this.escapeHtml(rx.diagnosis || 'N/A')}</strong></div>
            </div>
            <div class="labsmart-meta-col">
              <div class="labsmart-meta-row"><span>Doctor</span><strong>${this.escapeHtml(rx.doctor_name)}</strong></div>
              <div class="labsmart-meta-row"><span>Date</span><strong>${this.escapeHtml((rx.created_at || '').split(' ')[0])}</strong></div>
            </div>
          </div>
          <table class="labsmart-table">
            <thead><tr><th>Medicine</th><th>Dosage</th><th>Frequency</th><th>Duration</th><th>Qty</th></tr></thead>
            <tbody>
              ${(rx.items || []).map(it => `<tr><td><strong>${this.escapeHtml(it.medicine_name)}</strong></td><td>${this.escapeHtml(it.dosage)}</td><td>${this.escapeHtml(it.frequency)}</td><td>${this.escapeHtml(String(it.duration_days))} days</td><td>${this.escapeHtml(String(it.quantity))}</td></tr>`).join('')}
            </tbody>
          </table>
          <div class="labsmart-end-mark">Original clinician instructions preserved unmodified</div>
        </div>
      </div>
      <div class="modal-footer no-print">
        <button class="btn btn-secondary" onclick="App.closeActiveModal()">Close</button>
        <button class="pp-btn pp-btn-primary" onclick="window.print()">🖨️ Print / Save PDF</button>
      </div>
    `, { wide: true });
  },

  // ==================== 6. LAB & DIAGNOSTIC REPORTS ====================
  async renderLabReports() {
    const res = await api.patientPortal.getLabReports();
    const list = res.data || [];
    this.cache.labReports = list;
    if (window.LabView) {
      window.LabView.ordersList = list;
    }

    return `
      <div class="pp-section-head">
        <div>
          <h1>Lab &amp; Diagnostic Reports</h1>
          <p>Only verified and published reports are released. Pending tests show processing progress only.</p>
        </div>
        <button class="pp-btn pp-btn-outline" onclick="App.navigate('lab')">Book Lab Slot</button>
      </div>

      ${list.length === 0 ? `
        <div class="pp-card pp-empty"><div class="pp-empty-icon">🧪</div><h3>No laboratory or radiology orders</h3><p>When you book a test or your doctor orders one, progress and verified reports appear here.</p></div>
      ` : `
        <div class="pp-card">
          <div class="table-responsive">
            <table class="pp-table">
              <thead><tr><th>Test / Order</th><th>Ordering Doctor</th><th>Date</th><th>Workflow Status</th><th>Verified Report</th></tr></thead>
              <tbody>
                ${list.map(o => `
                  <tr>
                    <td>
                      <strong>${this.escapeHtml(o.test_name)}</strong>
                      <div class="pp-meta">${o.is_radiology ? '🩻 Radiology / Imaging' : '🩸 Laboratory'} • ${this.escapeHtml(o.id)}</div>
                    </td>
                    <td>${this.escapeHtml(o.doctor_name || 'Self-Requested')}</td>
                    <td>${this.escapeHtml(o.scheduled_date || (o.ordered_at || '').split(' ')[0] || '—')}</td>
                    <td>
                      ${this.statusBadge(o.is_published ? 'completed' : o.status)}
                      <div class="pp-meta">${o.is_published ? 'Verified &amp; Published' : 'Awaiting verification — draft hidden'}</div>
                    </td>
                    <td>
                      ${o.is_published ? `
                        <div class="pp-actions-row">
                          <button class="pp-btn pp-btn-sm pp-btn-primary" onclick="PatientPortalView.openVerifiedLabReport('${this.escapeHtml(o.id)}')">📄 View Report</button>
                          ${o.report_file_name ? `<button class="pp-btn pp-btn-sm pp-btn-outline" onclick="LabView.downloadReport('${this.escapeHtml(o.id)}', '${this.escapeHtml(o.report_file_name)}')">⬇️ Download</button>` : ''}
                        </div>
                      ` : `<span class="pp-meta">Pending publication</span>`}
                    </td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        </div>
      `}
    `;
  },

  openVerifiedLabReport(orderId) {
    const order = (this.cache.labReports || []).find(o => o.id === orderId);
    if (!order || !order.is_published) {
      showToast('This report is still awaiting verification and publication.', 'info');
      return;
    }
    if (window.LabView) {
      const idx = window.LabView.ordersList.findIndex(o => o.id === order.id);
      if (idx >= 0) window.LabView.ordersList[idx] = order;
      else window.LabView.ordersList.push(order);
      window.LabView.viewOrderDetails(order.id);
    }
  },

  // ==================== 7. MY ADMISSIONS ====================
  async renderAdmissions() {
    const res = await api.patientPortal.getAdmissions();
    const list = res.data || [];

    return `
      <div class="pp-section-head">
        <div>
          <h1>My Admissions</h1>
          <p>Read-only record of your inpatient stays, assigned wards/beds, and discharge summaries</p>
        </div>
      </div>

      ${list.length === 0 ? `
        <div class="pp-card pp-empty">
          <div class="pp-empty-icon">🛏️</div>
          <h3>No inpatient admission history</h3>
          <p>You have no recorded hospital admissions. Inpatient stays and discharge summaries will appear here automatically.</p>
        </div>
      ` : list.map(a => `
        <div class="pp-card">
          <div class="pp-card-head">
            <div>
              <h2>Admission ${this.escapeHtml(a.id)} — ${this.escapeHtml(a.ward_type || 'Inpatient Ward')}</h2>
              <div class="pp-meta">Admitted: ${this.escapeHtml(a.admission_date || '')}${a.discharge_date ? ` • Discharged: ${this.escapeHtml(a.discharge_date)}` : ''}</div>
            </div>
            ${this.statusBadge(a.status)}
          </div>
          <div class="pp-info-grid">
            <div><span>Room / Bed</span><strong>${this.escapeHtml(a.room_number || 'Pending')} • ${this.escapeHtml(a.bed_number || 'Pending')}</strong></div>
            <div><span>Treating Doctor</span><strong>${this.escapeHtml(a.doctor_name || 'Assigned Team')}</strong></div>
            <div><span>Reason</span><strong>${this.escapeHtml(a.reason || 'Inpatient Care')}</strong></div>
          </div>
          ${a.notes ? `<div class="pp-record-line" style="margin-top: 0.75rem;"><strong>Published Summary / Notes:</strong> ${this.escapeHtml(a.notes)}</div>` : ''}
        </div>
      `).join('')}
    `;
  },

  // ==================== 8. BILLS & PAYMENTS ====================
  async renderBilling() {
    const res = await api.patientPortal.getBilling();
    const data = res.data || {};
    const s = data.summary || {};
    const cats = s.by_category || {};
    const invoices = data.invoices || [];
    const payments = data.payments || [];
    this.cache.invoices = invoices;
    this.cache.hospital = data.hospital || {};

    return `
      <div class="pp-section-head">
        <div>
          <h1>Bills &amp; Payments</h1>
          <p>Itemized invoices, insurance claim status, payment history, and printable receipts</p>
        </div>
      </div>

      ${!s.gateway_configured ? `
        <div class="pp-banner-info">
          <div><strong>Payment Notice:</strong> Online payment gateway is not configured on this server. To protect your security, simulated online payments are disabled. Please settle open balances at the hospital billing counter and download your official receipt here.</div>
        </div>
      ` : ''}

      <div class="pp-kpi-grid">
        <div class="pp-kpi"><span class="pp-kpi-label">Total Payable</span><div class="pp-kpi-val">${this.money(s.total_invoiced)}</div><span class="pp-kpi-sub">${s.invoice_count || 0} invoice(s)</span></div>
        <div class="pp-kpi"><span class="pp-kpi-label">Total Paid</span><div class="pp-kpi-val is-teal">${this.money(s.total_paid)}</div><span class="pp-kpi-sub">${payments.length} payment(s)</span></div>
        <div class="pp-kpi"><span class="pp-kpi-label">Outstanding Amount</span><div class="pp-kpi-val ${Number(s.total_due || 0) > 0 ? 'is-alert' : 'is-teal'}">${this.money(s.total_due)}</div><span class="pp-kpi-sub">Verified server balance</span></div>
        <div class="pp-kpi"><span class="pp-kpi-label">Insurance Claim</span><div class="pp-kpi-val" style="font-size: 1.05rem;">${this.escapeHtml(s.claim_status || 'Self-Pay')}</div><span class="pp-kpi-sub">${this.escapeHtml(s.insurance_provider || 'No policy linked')}</span></div>
      </div>

      <div class="pp-card">
        <div class="pp-card-head"><h2>Charges by Category</h2></div>
        <div class="pp-cat-grid">
          <div><span>Consultation</span><strong>${this.money(cats.consultation)}</strong></div>
          <div><span>Laboratory</span><strong>${this.money(cats.laboratory)}</strong></div>
          <div><span>Pharmacy</span><strong>${this.money(cats.pharmacy)}</strong></div>
          <div><span>Radiology</span><strong>${this.money(cats.radiology)}</strong></div>
          <div><span>Admission / Room</span><strong>${this.money(cats.room_charge)}</strong></div>
          <div><span>Other</span><strong>${this.money(cats.other)}</strong></div>
        </div>
      </div>

      <div class="pp-card">
        <div class="pp-card-head"><h2>Itemized Invoices (${invoices.length})</h2></div>
        ${invoices.length === 0 ? `<p class="pp-muted">No invoices generated yet.</p>` : `
          <div class="table-responsive">
            <table class="pp-table">
              <thead><tr><th>Invoice</th><th>Date</th><th>Total</th><th>Paid</th><th>Due</th><th>Status</th><th>Receipt</th></tr></thead>
              <tbody>
                ${invoices.map(inv => {
                  const due = Math.max(0, Number(inv.total_amount || 0) - Number(inv.paid_amount || 0));
                  return `
                    <tr>
                      <td><strong>${this.escapeHtml(inv.id)}</strong><div class="pp-meta">${this.escapeHtml((inv.items || []).map(i => i.description).slice(0, 2).join(', '))}</div></td>
                      <td>${this.escapeHtml(inv.issue_date || '')}</td>
                      <td><strong>${this.money(inv.total_amount)}</strong></td>
                      <td>${this.money(inv.paid_amount)}</td>
                      <td><strong>${this.money(due)}</strong></td>
                      <td>${this.statusBadge(inv.status)}</td>
                      <td><button class="pp-btn pp-btn-sm pp-btn-outline" onclick="PatientPortalView.viewInvoice('${this.escapeHtml(inv.id)}')">🖨️ Invoice</button></td>
                    </tr>
                  `;
                }).join('')}
              </tbody>
            </table>
          </div>
        `}
      </div>

      <div class="pp-card">
        <div class="pp-card-head"><h2>Payment History (${payments.length})</h2></div>
        ${payments.length === 0 ? `<p class="pp-muted">No payments recorded yet.</p>` : `
          <div class="table-responsive">
            <table class="pp-table">
              <thead><tr><th>Payment ID</th><th>Invoice</th><th>Method</th><th>Reference</th><th>Date</th><th>Amount</th></tr></thead>
              <tbody>
                ${payments.map(pm => `
                  <tr>
                    <td><strong>${this.escapeHtml(pm.id)}</strong></td>
                    <td>${this.escapeHtml(pm.invoice_id)}</td>
                    <td style="text-transform: uppercase;">${this.escapeHtml(pm.payment_method)}</td>
                    <td class="pp-mono-xs">${this.escapeHtml(pm.reference_number || '—')}</td>
                    <td>${this.escapeHtml((pm.payment_date || '').split(' ')[0])}</td>
                    <td><strong>${this.money(pm.amount)}</strong></td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        `}
      </div>
    `;
  },

  viewInvoice(invId) {
    const inv = (this.cache.invoices || []).find(i => i.id === invId);
    if (!inv) return;
    const h = this.cache.hospital || {};
    const due = Math.max(0, Number(inv.total_amount || 0) - Number(inv.paid_amount || 0));
    App.showDynamicModal(`
      <div class="modal-header no-print">
        <h3>Invoice ${this.escapeHtml(inv.id)}</h3>
        <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
      </div>
      <div class="modal-body">
        <div class="printable-pharmacy-receipt">
          <div class="labsmart-letterhead">
            <div>
              <div class="labsmart-brand">🏥 ${this.escapeHtml(h.name || 'Metropolitan General Hospital')}</div>
              <div class="labsmart-subbrand">OFFICIAL PATIENT INVOICE &amp; RECEIPT</div>
              <div class="labsmart-address">${this.escapeHtml(h.address || '')} ${h.phone ? `• ${this.escapeHtml(h.phone)}` : ''}</div>
            </div>
            ${this.statusBadge(inv.status)}
          </div>
          <div class="labsmart-meta-grid">
            <div class="labsmart-meta-col">
              <div class="labsmart-meta-row"><span>Patient</span><strong>${this.escapeHtml(inv.patient_name)} (${this.escapeHtml(inv.patient_id)})</strong></div>
              <div class="labsmart-meta-row"><span>Notes</span><strong>${this.escapeHtml(inv.notes || 'Hospital Services')}</strong></div>
            </div>
            <div class="labsmart-meta-col">
              <div class="labsmart-meta-row"><span>Invoice #</span><strong>${this.escapeHtml(inv.id)}</strong></div>
              <div class="labsmart-meta-row"><span>Issue Date</span><strong>${this.escapeHtml(inv.issue_date || '')}</strong></div>
            </div>
          </div>
          <table class="labsmart-table">
            <thead><tr><th>Description</th><th>Category</th><th>Qty</th><th>Rate</th><th>Total</th></tr></thead>
            <tbody>
              ${(inv.items || []).map(it => `<tr><td>${this.escapeHtml(it.description)}</td><td>${this.escapeHtml(it.item_type)}</td><td>${it.quantity}</td><td>${this.money(it.unit_price)}</td><td><strong>${this.money(it.total_price)}</strong></td></tr>`).join('')}
            </tbody>
          </table>
          <div class="pharm-receipt-totals" style="margin-top: 0.9rem;">
            <div><span>Subtotal</span><strong>${this.money(inv.subtotal)}</strong></div>
            <div><span>Discount</span><strong>-${this.money(inv.discount_amount)}</strong></div>
            <div><span>Tax</span><strong>${this.money(inv.tax_amount)}</strong></div>
            <div class="is-grand"><span>Total Payable</span><strong>${this.money(inv.total_amount)}</strong></div>
            <div><span>Paid</span><strong>${this.money(inv.paid_amount)}</strong></div>
            <div><span>Outstanding</span><strong>${this.money(due)}</strong></div>
          </div>
        </div>
      </div>
      <div class="modal-footer no-print">
        <button class="btn btn-secondary" onclick="App.closeActiveModal()">Close</button>
        <button class="pp-btn pp-btn-primary" onclick="window.print()">🖨️ Print / Save PDF</button>
      </div>
    `, { wide: true });
  },

  // ==================== 9. NOTIFICATIONS ====================
  async renderNotifications() {
    const res = await api.patientPortal.getNotifications();
    const list = res.data || [];
    const unread = list.filter(n => Number(n.is_read) === 0).length;
    this.cache.unread = unread;

    return `
      <div class="pp-section-head">
        <div>
          <h1>Notifications ${unread > 0 ? `<span class="pp-count-pill">${unread} unread</span>` : ''}</h1>
          <p>Appointment updates, published lab reports, new prescriptions, bills, and discharge alerts</p>
        </div>
        ${unread > 0 ? `<button class="pp-btn pp-btn-outline" onclick="PatientPortalView.markAllRead()">Mark All Read</button>` : ''}
      </div>

      <div class="pp-card">
        ${list.length === 0 ? `<div class="pp-empty"><div class="pp-empty-icon">🔔</div><h3>No notifications yet</h3><p>Updates about your care will appear here automatically.</p></div>` : list.map(n => `
          <div class="pp-list-row ${Number(n.is_read) === 0 ? 'is-unread' : ''}">
            <div>
              <div style="display: flex; align-items: center; gap: 0.45rem; flex-wrap: wrap;">
                <span class="pp-badge pp-badge-sky">${this.escapeHtml(n.category)}</span>
                <strong>${this.escapeHtml(n.title)}</strong>
              </div>
              <div class="pp-meta" style="margin-top: 0.25rem;">${this.escapeHtml(n.message)}</div>
              <div class="pp-mono-xs" style="margin-top: 0.2rem;">${this.escapeHtml(n.created_at || '')}</div>
            </div>
            ${Number(n.is_read) === 0 ? `<button class="pp-btn pp-btn-sm pp-btn-outline" onclick="PatientPortalView.markRead('${this.escapeHtml(n.id)}')">Mark read</button>` : `<span class="pp-meta">✓ Read</span>`}
          </div>
        `).join('')}
      </div>
    `;
  },

  async markRead(id, stayOnOverview = false) {
    await api.patientPortal.markNotificationRead(id);
    this.go(stayOnOverview ? 'overview' : 'notifications');
  },

  async markAllRead() {
    await api.patientPortal.markAllNotificationsRead();
    this.cache.unread = 0;
    this.go('notifications');
  },

  // ==================== 10. HELP & SUPPORT ====================
  async renderSupport() {
    const res = await api.patientPortal.getSupport();
    const h = res.data?.hospital || {};
    const faqs = res.data?.faqs || [];
    const complaints = res.data?.complaints || [];

    return `
      <div class="pp-section-head">
        <div>
          <h1>Help &amp; Support</h1>
          <p>Official hospital contacts, FAQs, feedback submission, and complaint tracking</p>
        </div>
      </div>

      <div class="pp-two-col">
        <div class="pp-card">
          <div class="pp-card-head"><h2>Hospital Contacts</h2></div>
          <div class="pp-info-grid">
            <div><span>Hospital</span><strong>${this.escapeHtml(h.name || 'Not configured')}</strong></div>
            <div><span>Reception Phone</span><strong>${this.escapeHtml(h.phone || 'Not configured by hospital administration')}</strong></div>
            <div><span>Email</span><strong>${this.escapeHtml(h.email || 'Not configured by hospital administration')}</strong></div>
            <div><span>Emergency Contact</span><strong style="color: #b91c1c;">${this.escapeHtml(h.emergency_hotline || 'Not configured by hospital administration')}</strong></div>
            <div><span>Visiting Hours</span><strong>${this.escapeHtml(h.visitor_hours || 'Contact reception')}</strong></div>
            <div><span>Address</span><strong>${this.escapeHtml(h.address || 'Not configured')}</strong></div>
          </div>
        </div>

        <div class="pp-card">
          <div class="pp-card-head"><h2>Submit Feedback / Complaint</h2></div>
          <form onsubmit="PatientPortalView.submitComplaint(event)" class="pp-form-stack">
            <select id="pp-cmp-cat" class="pp-input" required>
              <option value="appointment">Appointment Assistance</option>
              <option value="billing">Billing Assistance</option>
              <option value="feedback">Feedback</option>
              <option value="clinical">Clinical Service Concern</option>
              <option value="identity_change">Identity Verification Change Request</option>
              <option value="general">General Inquiry</option>
            </select>
            <input type="text" id="pp-cmp-subject" class="pp-input" placeholder="Subject *" required>
            <textarea id="pp-cmp-desc" class="pp-input" rows="3" placeholder="Describe your request or feedback..." required></textarea>
            <button type="submit" class="pp-btn pp-btn-primary">Submit Request</button>
          </form>
        </div>
      </div>

      <div class="pp-card">
        <div class="pp-card-head"><h2>Frequently Asked Questions</h2></div>
        ${faqs.map(f => `
          <details class="pp-faq">
            <summary>${this.escapeHtml(f.q)}</summary>
            <p>${this.escapeHtml(f.a)}</p>
          </details>
        `).join('')}
      </div>

      <div class="pp-card">
        <div class="pp-card-head"><h2>My Submitted Requests &amp; Complaints (${complaints.length})</h2></div>
        ${complaints.length === 0 ? `<p class="pp-muted">No support requests or complaints submitted yet.</p>` : `
          <div class="table-responsive">
            <table class="pp-table">
              <thead><tr><th>Ref ID</th><th>Category</th><th>Subject</th><th>Date</th><th>Status</th></tr></thead>
              <tbody>
                ${complaints.map(c => `
                  <tr>
                    <td class="pp-mono-xs">${this.escapeHtml(c.id)}</td>
                    <td style="text-transform: capitalize;">${this.escapeHtml(String(c.category).replace('_', ' '))}</td>
                    <td><strong>${this.escapeHtml(c.subject)}</strong><div class="pp-meta">${this.escapeHtml(c.description)}</div></td>
                    <td>${this.escapeHtml((c.created_at || '').split(' ')[0])}</td>
                    <td>${this.statusBadge(c.status)}</td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        `}
      </div>
    `;
  },

  async submitComplaint(e) {
    e.preventDefault();
    try {
      await api.patientPortal.submitComplaint({
        category: document.getElementById('pp-cmp-cat').value,
        subject: document.getElementById('pp-cmp-subject').value.trim(),
        description: document.getElementById('pp-cmp-desc').value.trim()
      });
      showToast('Support request submitted and tracked.', 'success');
      this.go('support');
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  // ==================== 11. MY PROFILE ====================
  async renderProfile() {
    const [meRes, prefRes] = await Promise.all([
      api.patients.getMe(),
      api.patientPortal.getPreferences()
    ]);
    const p = meRes.data || {};
    const pref = prefRes.data || {};

    return `
      <div class="pp-section-head">
        <div>
          <h1>My Profile &amp; Privacy</h1>
          <p>Manage patient-reported contact details, notification preferences, consent, and account security</p>
        </div>
      </div>

      <div class="pp-card">
        <div class="pp-card-head">
          <div style="display: flex; align-items: center; gap: 0.9rem;">
            <div class="pp-doc-avatar">${this.escapeHtml(this.initials(p.name))}</div>
            <div>
              <h2>${this.escapeHtml(p.name)}</h2>
              <div class="pp-meta">Unique Patient ID: <strong>${this.escapeHtml(p.id)}</strong> • Email: ${this.escapeHtml(p.email || api.user?.email || '')}</div>
            </div>
          </div>
          <span class="pp-verified-tag">Clinically Verified Record</span>
        </div>
        <div class="pp-info-grid">
          <div><span>Date of Birth (Verified)</span><strong>${this.escapeHtml(p.date_of_birth || 'N/A')}</strong></div>
          <div><span>Gender (Verified)</span><strong>${this.escapeHtml(p.gender || 'N/A')}</strong></div>
          <div><span>Blood Group (Verified)</span><strong>${this.escapeHtml(p.blood_group || 'Unknown')}</strong></div>
          <div><span>Recorded Allergies (Clinical)</span><strong style="color: #b91c1c;">${this.escapeHtml(p.allergies || 'None recorded')}</strong></div>
          <div><span>Chronic Conditions (Clinical)</span><strong>${this.escapeHtml(p.chronic_conditions || 'None recorded')}</strong></div>
          <div><span>Need an identity correction?</span><button class="pp-link" onclick="PatientPortalView.go('support')">Request verified change →</button></div>
        </div>
      </div>

      <div class="pp-two-col">
        <div class="pp-card">
          <div class="pp-card-head"><h2>Contact &amp; Insurance (Patient-Reported)</h2></div>
          <form onsubmit="PatientPortalView.saveContact(event)" class="pp-form-stack">
            <label class="pp-field"><span>Contact Number</span><input id="pp-prof-phone" class="pp-input" value="${this.escapeHtml(p.phone || '')}" required></label>
            <label class="pp-field"><span>Address</span><input id="pp-prof-addr" class="pp-input" value="${this.escapeHtml(p.address || '')}"></label>
            <label class="pp-field"><span>Emergency Contact Name</span><input id="pp-prof-ecname" class="pp-input" value="${this.escapeHtml(p.emergency_contact_name || '')}"></label>
            <label class="pp-field"><span>Emergency Contact Phone</span><input id="pp-prof-ecphone" class="pp-input" value="${this.escapeHtml(p.emergency_contact_phone || '')}"></label>
            <label class="pp-field"><span>Insurance Provider</span><input id="pp-prof-ins" class="pp-input" value="${this.escapeHtml(p.insurance_provider || '')}"></label>
            <label class="pp-field"><span>Policy Number</span><input id="pp-prof-pol" class="pp-input" value="${this.escapeHtml(p.insurance_policy_number || '')}"></label>
            <button type="submit" class="pp-btn pp-btn-primary">Save Contact Details</button>
          </form>
        </div>

        <div class="pp-card">
          <div class="pp-card-head"><h2>Notification &amp; Privacy Consent</h2></div>
          <form onsubmit="PatientPortalView.savePreferences(event)" class="pp-form-stack">
            <label class="pp-check"><input type="checkbox" id="pp-pref-email" ${Number(pref.email_notifications) !== 0 ? 'checked' : ''}><span>Email notifications (when SMTP is configured)</span></label>
            <label class="pp-check"><input type="checkbox" id="pp-pref-sms" ${Number(pref.sms_notifications) !== 0 ? 'checked' : ''}><span>SMS alerts (when SMS gateway is configured)</span></label>
            <label class="pp-check"><input type="checkbox" id="pp-pref-apt" ${Number(pref.appointment_reminders) !== 0 ? 'checked' : ''}><span>Upcoming appointment reminders</span></label>
            <label class="pp-check"><input type="checkbox" id="pp-pref-rep" ${Number(pref.report_alerts) !== 0 ? 'checked' : ''}><span>Verified lab report publication alerts</span></label>
            <label class="pp-check"><input type="checkbox" id="pp-pref-tele" ${Number(pref.consent_telemedicine) !== 0 ? 'checked' : ''}><span>Consent to telemedicine consultations</span></label>
            <label class="pp-check"><input type="checkbox" id="pp-pref-res" ${Number(pref.share_records_research) !== 0 ? 'checked' : ''}><span>Allow anonymized records for medical research</span></label>
            <button type="submit" class="pp-btn pp-btn-primary">Save Preferences</button>
          </form>

          <hr style="margin: 1.25rem 0; border: 0; border-top: 1px solid #e2e8f0;">
          <h3 style="font-size: 0.95rem; margin-bottom: 0.65rem;">Account Security — Change Password</h3>
          <form onsubmit="PatientPortalView.changePassword(event)" class="pp-form-stack">
            <input type="password" id="pp-pw-old" class="pp-input" placeholder="Current password" required>
            <input type="password" id="pp-pw-new" class="pp-input" placeholder="New password (min 6 chars)" minlength="6" required>
            <button type="submit" class="pp-btn pp-btn-outline">Update Password</button>
          </form>
        </div>
      </div>
    `;
  },

  async saveContact(e) {
    e.preventDefault();
    try {
      await api.patientPortal.updateContact({
        phone: document.getElementById('pp-prof-phone').value.trim(),
        address: document.getElementById('pp-prof-addr').value.trim(),
        emergency_contact_name: document.getElementById('pp-prof-ecname').value.trim(),
        emergency_contact_phone: document.getElementById('pp-prof-ecphone').value.trim(),
        insurance_provider: document.getElementById('pp-prof-ins').value.trim(),
        insurance_policy_number: document.getElementById('pp-prof-pol').value.trim()
      });
      showToast('Contact and insurance details saved.', 'success');
      this.go('profile');
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  async savePreferences(e) {
    e.preventDefault();
    try {
      await api.patientPortal.updatePreferences({
        email_notifications: document.getElementById('pp-pref-email').checked,
        sms_notifications: document.getElementById('pp-pref-sms').checked,
        appointment_reminders: document.getElementById('pp-pref-apt').checked,
        report_alerts: document.getElementById('pp-pref-rep').checked,
        consent_telemedicine: document.getElementById('pp-pref-tele').checked,
        share_records_research: document.getElementById('pp-pref-res').checked
      });
      showToast('Notification and privacy preferences updated.', 'success');
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  async changePassword(e) {
    e.preventDefault();
    try {
      await api.auth.changePassword(
        document.getElementById('pp-pw-old').value,
        document.getElementById('pp-pw-new').value
      );
      showToast('Password updated successfully.', 'success');
      document.getElementById('pp-pw-old').value = '';
      document.getElementById('pp-pw-new').value = '';
    } catch (err) {
      showToast(err.message, 'error');
    }
  }
};

window.PatientPortalView = PatientPortalView;
