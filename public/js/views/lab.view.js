/**
 * Laboratory & Pathology Diagnostic View
 * Supports patient self-booking of blood test slots, attached patient reports, and printable pathology reports.
 */
const LAB_TIME_SLOTS = [
  '07:00 AM - 08:00 AM (Fasting)',
  '08:00 AM - 09:00 AM (Fasting)',
  '09:00 AM - 10:00 AM',
  '10:00 AM - 11:00 AM',
  '11:00 AM - 12:00 PM',
  '02:00 PM - 03:00 PM',
  '03:00 PM - 04:00 PM',
  '04:00 PM - 05:00 PM'
];

const LabView = {
  currentTab: 'orders',
  reportTypeFilter: 'all', // 'all' | 'blood' | 'other'
  ordersList: [],
  testsList: [],

  isBloodReport(test) {
    const sample = String(test?.sample_type || '').toLowerCase();
    const cat = String(test?.category || '').toLowerCase();
    return sample.includes('blood') || sample.includes('serum') || sample.includes('plasma')
      || ['hematology', 'biochemistry', 'endocrine'].includes(cat);
  },

  getUniqueTests(list = this.testsList) {
    const byName = new Map();
    const isGeneratedCode = (code) => /^TEST-\d+$/i.test(String(code || '').trim());
    (list || []).forEach(test => {
      const key = String(test?.name || '').trim().toLowerCase() || String(test?.id || '').toLowerCase();
      if (!byName.has(key)) {
        byName.set(key, test);
        return;
      }
      const existing = byName.get(key);
      if (isGeneratedCode(existing?.code) && !isGeneratedCode(test?.code)) {
        byName.set(key, test);
      }
    });
    return Array.from(byName.values()).sort((a, b) =>
      String(a?.category || '').localeCompare(String(b?.category || ''))
      || String(a?.name || '').localeCompare(String(b?.name || ''))
    );
  },

  setReportTypeFilter(filter) {
    this.reportTypeFilter = filter;
    const content = document.getElementById('lab-tab-content');
    if (content) {
      content.innerHTML = this.renderCatalogGrid();
    }
  },

  escapeHtml(str) {
    return String(str ?? '').replace(/[&<>"']/g, (ch) => ({
      '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[ch]));
  },

  isClinician() {
    return ['admin', 'doctor', 'staff', 'lab_staff'].includes(api.user?.role);
  },

  isLabStaff() {
    return api.user?.role === 'lab_staff';
  },

  formatFileSize(bytes) {
    const size = Number(bytes || 0);
    if (!size) return '';
    if (size < 1024) return `${size} B`;
    if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`;
    return `${(size / (1024 * 1024)).toFixed(2)} MB`;
  },

  formatCollectionType(type) {
    return type === 'home_collection' ? '🏠 Home Collection' : '🏥 Walk-in Lab';
  },

  formatStatusMeta(status) {
    if (status === 'sample_collected') return { badgeClass: 'badge-info', label: 'Sample Collected' };
    if (status === 'in_analysis') return { badgeClass: 'badge-purple', label: 'In Analysis' };
    if (status === 'completed') return { badgeClass: 'badge-success', label: 'Report Ready' };
    if (status === 'cancelled') return { badgeClass: 'badge-danger', label: 'Cancelled' };
    return { badgeClass: 'badge-warning', label: 'Scheduled' };
  },

  defaultSlotDate() {
    const tomorrow = new Date();
    tomorrow.setDate(tomorrow.getDate() + 1);
    return tomorrow.toISOString().split('T')[0];
  },

  async render() {
    try {
      const [testsRes, ordersRes] = await Promise.all([
        api.lab.getAllTests(),
        api.lab.getAllOrders()
      ]);
      this.testsList = testsRes.data || [];
      this.ordersList = ordersRes.data || [];
    } catch (err) {
      console.error('Failed to load lab data:', err);
    }

    const isPatient = api.user?.role === 'patient';
    const isDoctor = api.user?.role === 'doctor';
    const isLabStaff = this.isLabStaff();
    const totalOrders = this.ordersList.length;
    const completedOrders = this.ordersList.filter(o => o.status === 'completed').length;
    const pendingOrders = this.ordersList.filter(o => !['completed', 'cancelled'].includes(o.status)).length;
    const uniqueTests = this.getUniqueTests(this.testsList);
    const totalTests = uniqueTests.length;
    const bloodCount = uniqueTests.filter(t => this.isBloodReport(t)).length;
    const otherCount = totalTests - bloodCount;

    if (isDoctor) {
      return `
        <div class="patients-page-header">
          <div>
            <h2 class="patients-page-title">Blood Reports & Other Report Types</h2>
            <p style="font-size: 0.875rem; color: var(--slate-500);">Available diagnostic blood panels and other pathology/imaging report categories</p>
          </div>
          <div class="patients-page-actions" style="display: flex; gap: 0.5rem; flex-wrap: wrap;">
            <button class="btn btn-primary btn-sm" onclick="LabView.openOrderModal()">
              <span>🧪 Refer Patient for Report</span>
            </button>
          </div>
        </div>

        <div class="grid-cards" style="margin-bottom: 1.5rem;">
          <div class="stat-card">
            <div class="stat-card-header">
              <span class="stat-title">Blood Reports</span>
              <div class="stat-icon" style="background: #fee2e2; color: #b91c1c;">🩸</div>
            </div>
            <div class="stat-value">${bloodCount}</div>
            <div class="stat-subtitle">Hematology, Biochemistry & Endocrine</div>
          </div>
          <div class="stat-card">
            <div class="stat-card-header">
              <span class="stat-title">Other Reports</span>
              <div class="stat-icon" style="background: #e0f2fe; color: #0284c7;">🧾</div>
            </div>
            <div class="stat-value">${otherCount}</div>
            <div class="stat-subtitle">Imaging, Urine, Swab, Cardiology & more</div>
          </div>
        </div>

        <div id="lab-tab-content">
          ${this.renderCatalogGrid()}
        </div>
      `;
    }

    return `
      ${isLabStaff ? `
        <div class="content-card">
          <div class="card-header">
            <div>
              <h2>🧪 My Department Profile & Work Details</h2>
              <span style="font-size: 0.775rem; color: var(--slate-400);">Diagnostic Laboratory & Pathology technician workspace</span>
            </div>
            <button class="btn btn-primary btn-sm" onclick="LabView.filterPendingUploads()">
              ⏳ Pending Uploads (${pendingOrders})
            </button>
          </div>
          <div class="card-body">
            <div class="patient-meta-grid">
              <div><strong>Name:</strong><br>${this.escapeHtml(api.user?.name || '')}</div>
              <div><strong>Department:</strong><br>Diagnostic Laboratory & Pathology</div>
              <div><strong>Role:</strong><br>Medical Lab Technologist</div>
              <div class="cell-wrap-break"><strong>Email:</strong><br>${this.escapeHtml(api.user?.email || '')}</div>
              <div class="cell-wrap-break"><strong>Phone:</strong><br>${this.escapeHtml(api.user?.phone || 'N/A')}</div>
              <div><strong>Work Queue:</strong><br>${pendingOrders} pending • ${completedOrders} ready</div>
              <div class="patient-meta-full"><strong>Work Responsibilities:</strong> Track booked patient blood test slots by Unique Patient ID, record specimen collection & analysis status, and upload validated PDF, PNG, JPG, or TXT pathology reports directly to each patient's record.</div>
            </div>
          </div>
        </div>
      ` : ''}

      <div class="patients-page-header">
        <div>
          <h2 class="patients-page-title">Diagnostic Laboratory & Pathology</h2>
          <p style="font-size: 0.875rem; color: var(--slate-500);">
            ${isPatient
              ? 'Book blood test slots under your patient name and view/print your lab reports here'
              : 'Diagnostic panels, specimen slot booking, biometric assays, and patient-attached pathology reports'}
          </p>
        </div>
        <div class="patients-page-actions" style="display: flex; gap: 0.65rem; flex-wrap: wrap;">
          ${!isLabStaff ? `
            <button class="btn btn-primary" onclick="LabView.openOrderModal()">
              <span>🧪 ${isPatient ? 'Book Blood Test Slot' : 'Order / Book Lab Slot'}</span>
            </button>
          ` : ''}
          ${api.user?.role === 'admin' ? `
            <button class="btn btn-secondary" onclick="LabView.openCreateTestModal()">
              <span>➕ Add Test to Catalog</span>
            </button>
          ` : ''}
        </div>
      </div>

      <!-- Laboratory Metric Cards -->
      <div class="grid-cards" style="margin-bottom: 1.5rem;">
        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">${isPatient ? 'My Lab Orders' : 'Total Orders'}</span>
            <div class="stat-icon" style="background: #e0f2fe; color: #0284c7;">🔬</div>
          </div>
          <div class="stat-value">${totalOrders}</div>
          <div class="stat-subtitle">${isPatient ? 'Booked under your name' : 'All-time laboratory orders'}</div>
        </div>

        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Scheduled / In Progress</span>
            <div class="stat-icon" style="background: #fef3c7; color: #d97706;">⏳</div>
          </div>
          <div class="stat-value">${pendingOrders}</div>
          <div class="stat-subtitle">Booked slots & active samples</div>
        </div>

        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Reports Ready</span>
            <div class="stat-icon" style="background: #d1fae5; color: #059669;">✓</div>
          </div>
          <div class="stat-value">${completedOrders}</div>
          <div class="stat-subtitle">Validated & printable reports</div>
        </div>

        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Diagnostic Catalog</span>
            <div class="stat-icon" style="background: #f3e8ff; color: #7c3aed;">📋</div>
          </div>
          <div class="stat-value">${totalTests}</div>
          <div class="stat-subtitle">Blood panels & assays available</div>
        </div>
      </div>

      <!-- Tab Switcher -->
      <div style="display: flex; gap: 0.5rem; flex-wrap: wrap; margin-bottom: 1.5rem; border-bottom: 1px solid var(--border-color); padding-bottom: 0.5rem;">
        <button id="tab-btn-orders" class="btn ${this.currentTab === 'orders' ? 'btn-primary' : 'btn-secondary'}" style="border-radius: 9999px; padding: 0.45rem 1rem; font-size: 0.825rem;" onclick="LabView.switchTab('orders')">
          ${isPatient ? 'My Bookings & Reports' : 'Lab Orders & Reports'} (${totalOrders})
        </button>
        <button id="tab-btn-catalog" class="btn ${this.currentTab === 'catalog' ? 'btn-primary' : 'btn-secondary'}" style="border-radius: 9999px; padding: 0.45rem 1rem; font-size: 0.825rem;" onclick="LabView.switchTab('catalog')">
          Book Blood Test Catalog (${totalTests})
        </button>
      </div>

      <div id="lab-tab-content">
        ${this.currentTab === 'orders' ? this.renderOrdersSection() : this.renderCatalogGrid()}
      </div>
    `;
  },

  switchTab(tab) {
    this.currentTab = tab;
    const content = document.getElementById('lab-tab-content');
    const btnOrders = document.getElementById('tab-btn-orders');
    const btnCatalog = document.getElementById('tab-btn-catalog');

    if (btnOrders && btnCatalog) {
      btnOrders.className = `btn ${tab === 'orders' ? 'btn-primary' : 'btn-secondary'}`;
      btnCatalog.className = `btn ${tab === 'catalog' ? 'btn-primary' : 'btn-secondary'}`;
    }

    if (content) {
      content.innerHTML = tab === 'orders' ? this.renderOrdersSection() : this.renderCatalogGrid();
    }
  },

  renderOrdersSection() {
    return `
      <div class="filter-bar">
        <div class="search-input-wrapper">
          <span class="search-icon">🔍</span>
          <input type="text" id="lab-search-input" class="search-input" placeholder="Search by patient name, test name, or order ID..." oninput="LabView.handleFilter()">
        </div>
        <div class="patient-filter-group">
          <select id="lab-status-filter" class="select-filter" onchange="LabView.handleFilter()">
            <option value="">All Statuses</option>
            <option value="ordered">Scheduled / Ordered</option>
            <option value="sample_collected">Sample Collected</option>
            <option value="in_analysis">In Analysis</option>
            <option value="completed">Report Ready</option>
            <option value="cancelled">Cancelled</option>
          </select>
        </div>
      </div>
      <div id="lab-orders-container">
        ${this.renderOrdersTable(this.ordersList)}
      </div>
    `;
  },

  filterPendingUploads() {
    this.switchTab('orders');
    const sel = document.getElementById('lab-status-filter');
    if (sel) {
      sel.value = 'ordered';
      this.handleFilter();
    }
  },

  async downloadReport(orderId, fileName) {
    try {
      await api.lab.downloadReport(orderId, fileName || `${orderId}-report.pdf`);
      showToast('Downloading lab report file...', 'info');
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  handleFilter() {
    const search = (document.getElementById('lab-search-input')?.value || '').toLowerCase().trim();
    const status = document.getElementById('lab-status-filter')?.value || '';
    const filtered = this.ordersList.filter(o => {
      const matchSearch = !search ||
        (o.patient_name || '').toLowerCase().includes(search) ||
        (o.patient_id || '').toLowerCase().includes(search) ||
        (o.test_name || '').toLowerCase().includes(search) ||
        (o.id || '').toLowerCase().includes(search);
      const matchStatus = !status || o.status === status;
      return matchSearch && matchStatus;
    });
    const container = document.getElementById('lab-orders-container');
    if (container) {
      container.innerHTML = this.renderOrdersTable(filtered);
    }
  },

  renderOrdersTable(list) {
    if (!list || list.length === 0) {
      const isPatient = api.user?.role === 'patient';
      return `
        <div class="content-card" style="padding: 2.5rem 1.5rem; text-align: center; color: var(--slate-400);">
          <div style="font-size: 2.5rem; margin-bottom: 0.5rem;">🧪</div>
          <div style="font-weight: 700; color: var(--slate-700);">No matching laboratory bookings found</div>
          <p style="font-size: 0.85rem; margin: 0.35rem 0 1rem;">
            ${isPatient ? 'Book a blood test slot to receive your attached diagnostic report here.' : this.isLabStaff() ? 'Patient bookings and doctor-referred tests will appear here.' : 'Book a blood test slot or adjust your search filters.'}
          </p>
          ${!this.isLabStaff() ? `<button class="btn btn-primary btn-sm" onclick="LabView.openOrderModal()">🧪 Book Blood Test Slot</button>` : ''}
        </div>
      `;
    }

    return `
      <div class="content-card">
        <div class="table-responsive">
          <table class="data-table">
            <thead>
              <tr>
                <th>Order ID</th>
                <th>Patient Name</th>
                <th>Referred By (Doctor)</th>
                <th>Diagnostic Test</th>
                <th>Booked Slot</th>
                <th>Status</th>
                <th>Blood Report / Findings</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              ${list.map(order => {
                const { badgeClass, label } = this.formatStatusMeta(order.status);
                const slotDate = order.scheduled_date || (order.ordered_at ? order.ordered_at.split('T')[0].split(' ')[0] : '—');
                const slotTime = order.time_slot || 'Any Lab Hours';
                return `
                  <tr>
                    <td><strong>${this.escapeHtml(order.id)}</strong></td>
                    <td>
                      <div style="font-weight: 700; color: var(--slate-800);">${this.escapeHtml(order.patient_name)}</div>
                      <div style="font-size: 0.75rem; color: var(--slate-400);">MRN: ${this.escapeHtml(order.patient_id)}</div>
                    </td>
                    <td>
                      <div style="font-weight: 600; color: var(--slate-800);">🩺 ${this.escapeHtml(order.doctor_name || 'Self-Requested (Patient)')}</div>
                    </td>
                    <td>
                      <div style="font-weight: 600; color: var(--primary);">${this.escapeHtml(order.test_name)}</div>
                      <div style="font-size: 0.72rem; color: var(--slate-400);">${this.escapeHtml(order.test_id || '')}</div>
                    </td>
                    <td>
                      <div class="lab-slot-badge">📅 ${this.escapeHtml(slotDate)}</div>
                      <div style="font-size: 0.75rem; color: var(--slate-600); font-weight: 600; margin-top: 2px;">🕒 ${this.escapeHtml(slotTime)}</div>
                      <div style="font-size: 0.72rem; color: var(--slate-500); margin-top: 2px;">${this.formatCollectionType(order.collection_type)}</div>
                    </td>
                    <td>
                      <span class="badge ${badgeClass}">${label}</span>
                    </td>
                    <td style="max-width: 240px;">
                      ${order.result_value ? `
                        <div class="cell-wrap-break" style="font-size: 0.825rem; font-weight: 600; color: var(--slate-800);" title="${this.escapeHtml(order.result_value)}">
                          ${this.escapeHtml(order.result_value)}
                        </div>
                      ` : `
                        <span style="font-size: 0.775rem; color: var(--slate-400); font-style: italic;">Awaiting laboratory results</span>
                      `}
                      ${order.report_file_name ? `
                        <button type="button" class="lab-file-badge" onclick="LabView.downloadReport('${this.escapeHtml(order.id)}', '${this.escapeHtml(order.report_file_name)}')" title="Download uploaded report file">
                          📎 ${this.escapeHtml(order.report_file_name)} ${order.report_file_size ? `(${this.formatFileSize(order.report_file_size)})` : ''}
                        </button>
                      ` : ''}
                    </td>
                    <td>
                      <div style="display: flex; gap: 0.4rem; flex-wrap: wrap;">
                        <button class="btn ${order.status === 'completed' ? 'btn-primary' : 'btn-secondary'} btn-sm" onclick="LabView.viewOrderDetails('${this.escapeHtml(order.id)}')" title="View or Print Report">
                          ${order.status === 'completed' ? '📄 Report' : '👁️ View'}
                        </button>
                        ${this.isClinician() ? `
                          <button class="btn btn-primary btn-sm" onclick="LabView.openUploadReportModal('${this.escapeHtml(order.id)}')" title="Upload Patient Report File">
                            📤 Upload
                          </button>
                          <button class="btn btn-secondary btn-sm" onclick="LabView.openUpdateStatusModal('${this.escapeHtml(order.id)}')" title="Update Status & Enter Result">
                            ✏️ Update
                          </button>
                        ` : ''}
                      </div>
                    </td>
                  </tr>
                `;
              }).join('')}
            </tbody>
          </table>
        </div>
      </div>
    `;
  },

  renderCatalogGrid() {
    const uniqueTests = this.getUniqueTests(this.testsList);
    if (!uniqueTests.length) {
      return `
        <div class="content-card" style="padding: 3rem; text-align: center; color: var(--slate-400);">
          <p>No report types found.</p>
        </div>
      `;
    }

    const bloodTests = uniqueTests.filter(t => this.isBloodReport(t));
    const otherTests = uniqueTests.filter(t => !this.isBloodReport(t));
    const f = this.reportTypeFilter || 'all';
    const showBlood = f === 'all' || f === 'blood';
    const showOther = f === 'all' || f === 'other';

    const renderGroupCards = (items) => `
      <div class="lab-type-grid">
        ${items.map(test => {
          const isBlood = this.isBloodReport(test);
          return `
            <article class="lab-type-card ${isBlood ? 'is-blood' : 'is-other'}">
              <div class="lab-type-card-top">
                <span class="badge ${isBlood ? 'badge-info' : 'badge-purple'}">${this.escapeHtml(test.category || 'Diagnostic')}</span>
                <span class="lab-type-card-price">$${Number(test.price || 0).toFixed(2)}</span>
              </div>

              <div class="lab-type-card-body">
                <h3 class="lab-type-card-title">${this.escapeHtml(test.name)}</h3>
                <div class="lab-type-card-meta">
                  <span class="lab-type-meta-pill">Code: <strong>${this.escapeHtml(test.code || 'N/A')}</strong></span>
                  <span class="lab-type-meta-pill">Specimen: <strong>${this.escapeHtml(test.sample_type || 'Blood')}</strong></span>
                </div>
              </div>

              <div class="lab-type-card-range">
                <div class="lab-type-range-label">Reference Normal Range</div>
                <div class="lab-type-range-value">${this.escapeHtml(test.normal_range || 'Standard diagnostic thresholds')}</div>
              </div>

              <div class="lab-type-card-footer">
                <span class="lab-type-kind ${isBlood ? 'is-blood' : 'is-other'}">${isBlood ? '🩸 Blood Report' : '🧾 Other Report'}</span>
                ${!this.isLabStaff() ? `
                  <button type="button" class="btn btn-primary btn-sm lab-type-cta" onclick="LabView.openOrderModal('${this.escapeHtml(test.id)}')">
                    ${api.user?.role === 'doctor' ? 'Refer Patient' : '📅 Book Slot'}
                  </button>
                ` : ''}
              </div>
            </article>
          `;
        }).join('')}
      </div>
    `;

    return `
      <div class="lab-type-filter-bar">
        <button type="button" class="btn ${f === 'all' ? 'btn-primary' : 'btn-secondary'} btn-sm" onclick="LabView.setReportTypeFilter('all')">
          All Types (${uniqueTests.length})
        </button>
        <button type="button" class="btn ${f === 'blood' ? 'btn-primary' : 'btn-secondary'} btn-sm" onclick="LabView.setReportTypeFilter('blood')">
          🩸 Blood Reports (${bloodTests.length})
        </button>
        <button type="button" class="btn ${f === 'other' ? 'btn-primary' : 'btn-secondary'} btn-sm" onclick="LabView.setReportTypeFilter('other')">
          🧾 Other Reports (${otherTests.length})
        </button>
      </div>

      ${showBlood ? `
        <section class="lab-type-section">
          <div class="lab-type-section-header is-blood">
            <h3>🩸 Blood Report Types</h3>
            <span class="lab-type-section-count">${bloodTests.length}</span>
          </div>
          ${bloodTests.length ? renderGroupCards(bloodTests) : `<p class="lab-type-empty">No blood report types configured.</p>`}
        </section>
      ` : ''}

      ${showOther ? `
        <section class="lab-type-section">
          <div class="lab-type-section-header is-other">
            <h3>🧾 Other Report Types</h3>
            <span class="lab-type-section-count">${otherTests.length}</span>
          </div>
          ${otherTests.length ? renderGroupCards(otherTests) : `<p class="lab-type-empty">No other report types configured.</p>`}
        </section>
      ` : ''}
    `;
  },

  viewOrderDetails(orderId) {
    const order = this.ordersList.find(o => o.id === orderId);
    if (!order) return;

    const { badgeClass, label } = this.formatStatusMeta(order.status);
    const slotDate = order.scheduled_date || '—';
    const slotTime = order.time_slot || 'Any Lab Hours';

    App.showDynamicModal(`
      <div class="modal-header no-print">
        <div>
          <h3>Diagnostic Blood Report: ${this.escapeHtml(order.id)}</h3>
          <p class="modal-subtitle">Attached to ${this.escapeHtml(order.patient_name)} (${this.escapeHtml(order.patient_id)})</p>
        </div>
        <button class="modal-close-btn" aria-label="Close report" onclick="App.closeActiveModal()">✕</button>
      </div>
      <div class="modal-body">
        <div class="printable-lab-report">
          <div class="lab-report-header">
            <div>
              <div style="font-size: 1.2rem; font-weight: 800; color: var(--primary);">METROPOLITAN GENERAL HOSPITAL</div>
              <div style="font-size: 0.75rem; color: var(--slate-500);">CLINICAL PATHOLOGY & DIAGNOSTIC LABORATORY</div>
            </div>
            <div>
              <span class="badge ${badgeClass}" style="font-size: 0.8rem; padding: 0.35rem 0.75rem;">
                ${label.toUpperCase()}
              </span>
            </div>
          </div>

          <div class="form-grid" style="margin-bottom: 1.25rem; gap: 0.9rem;">
            <div>
              <div class="lab-report-label">Patient Name & MRN</div>
              <div style="font-size: 0.98rem; font-weight: 800; color: var(--slate-900);">${this.escapeHtml(order.patient_name)}</div>
              <div style="font-size: 0.8rem; color: var(--slate-500);">MRN: ${this.escapeHtml(order.patient_id)}</div>
            </div>
            <div>
              <div class="lab-report-label">Diagnostic Assay</div>
              <div style="font-size: 0.95rem; font-weight: 700; color: var(--slate-900);">${this.escapeHtml(order.test_name)}</div>
              <div style="font-size: 0.8rem; color: var(--slate-500);">Order Ref: ${this.escapeHtml(order.id)}</div>
            </div>
            <div>
              <div class="lab-report-label">Booked Collection Slot</div>
              <div style="font-size: 0.88rem; font-weight: 700; color: var(--slate-800);">📅 ${this.escapeHtml(slotDate)}</div>
              <div style="font-size: 0.8rem; color: var(--slate-600);">🕒 ${this.escapeHtml(slotTime)} • ${this.formatCollectionType(order.collection_type)}</div>
            </div>
            <div>
              <div class="lab-report-label">Requesting Physician</div>
              <div style="font-size: 0.9rem; font-weight: 600; color: var(--slate-800);">${this.escapeHtml(order.doctor_name || 'Self-Requested (Patient)')}</div>
            </div>
            <div>
              <div class="lab-report-label">Ordered / Completed</div>
              <div style="font-size: 0.82rem; font-weight: 600; color: var(--slate-700); overflow-wrap: anywhere;">
                ${this.escapeHtml(order.ordered_at || '—')}${order.completed_at ? ` / ${this.escapeHtml(order.completed_at)}` : ''}
              </div>
            </div>
          </div>

          <div style="margin-top: 1rem; border-top: 1px solid var(--border-color); padding-top: 1rem;">
            <div class="lab-report-label" style="margin-bottom: 0.35rem;">Diagnostic Findings / Blood Report Results</div>
            <div class="lab-report-findings">
              ${order.result_value ? this.escapeHtml(order.result_value) : 'Sample scheduled or under laboratory examination. Findings will appear here under your patient name once verified.'}
            </div>
          </div>

          <div style="margin-top: 1rem;">
            <div class="lab-report-label" style="margin-bottom: 0.3rem;">Normal Reference Range</div>
            <div style="font-size: 0.85rem; color: var(--slate-600);">${this.escapeHtml(order.normal_range || 'Standard reference parameters apply.')}</div>
          </div>

          ${order.report_file_name ? `
            <div style="margin-top: 1rem;">
              <div class="lab-report-label" style="margin-bottom: 0.35rem;">Attached Lab Report File</div>
              <div class="lab-file-row">
                <div>
                  <div style="font-size: 0.85rem; font-weight: 700; color: var(--slate-800); overflow-wrap: anywhere;">📎 ${this.escapeHtml(order.report_file_name)}</div>
                  <div style="font-size: 0.725rem; color: var(--slate-500);">
                    ${order.report_file_size ? this.formatFileSize(order.report_file_size) : ''}${order.report_uploaded_by ? ` • Uploaded by ${this.escapeHtml(order.report_uploaded_by)}` : ''}
                  </div>
                </div>
                <button type="button" class="btn btn-primary btn-sm no-print" onclick="LabView.downloadReport('${this.escapeHtml(order.id)}', '${this.escapeHtml(order.report_file_name)}')">
                  ⬇️ Download File
                </button>
              </div>
            </div>
          ` : ''}

          ${order.notes ? `
            <div style="margin-top: 1rem;">
              <div class="lab-report-label" style="margin-bottom: 0.3rem;">Clinical Notes / Preparation</div>
              <div class="cell-wrap-break" style="font-size: 0.85rem; color: var(--slate-600);">${this.escapeHtml(order.notes)}</div>
            </div>
          ` : ''}
        </div>
      </div>
      <div class="modal-footer modal-footer-stacked-mobile no-print">
        <button class="btn btn-secondary" onclick="App.closeActiveModal()">Close</button>
        ${order.report_file_name ? `
          <button class="btn btn-secondary" onclick="LabView.downloadReport('${this.escapeHtml(order.id)}', '${this.escapeHtml(order.report_file_name)}')">⬇️ Download Report</button>
        ` : ''}
        <button class="btn btn-secondary" onclick="window.print()">🖨️ Print / Save PDF</button>
        ${this.isClinician() ? `
          <button class="btn btn-primary" onclick="App.closeActiveModal(); LabView.openUploadReportModal('${this.escapeHtml(order.id)}')">
            📤 Upload Report
          </button>
        ` : ''}
      </div>
    `);
  },

  async openOrderModal(preselectedTestId = null) {
    try {
      const isPatient = api.user?.role === 'patient';
      const [patRes, testsRes, docRes] = await Promise.all([
        isPatient ? api.patients.getMe() : api.patients.getAll(),
        api.lab.getAllTests(),
        api.doctors.getAll()
      ]);

      const patients = isPatient ? (patRes.data ? [patRes.data] : []) : (patRes.data || []);
      const tests = this.getUniqueTests(testsRes.data || []);
      const doctors = docRes.data || [];
      const myPatient = isPatient ? patients[0] : null;
      const minDate = new Date().toISOString().split('T')[0];
      const defaultDate = this.defaultSlotDate();

      if (isPatient && !myPatient) {
        showToast('No patient profile linked to your account yet. Please contact reception.', 'warning');
        return;
      }

      App.showDynamicModal(`
        <div class="modal-header">
          <div>
            <h3>${isPatient ? 'Book Blood Test / Lab Slot' : 'Order / Book Diagnostic Lab Slot'}</h3>
            <p class="modal-subtitle">Attach test booking & future report directly to the patient profile</p>
          </div>
          <button class="modal-close-btn" aria-label="Close booking modal" onclick="App.closeActiveModal()">✕</button>
        </div>
        <form class="modal-form" onsubmit="LabView.submitOrder(event)">
          <div class="modal-body register-patient-body">
            <div class="form-section-card">
              <div class="form-section-heading">👤 Patient Profile</div>
              ${isPatient ? `
                <div class="booking-verified-card">
                  <div class="booking-verified-info">
                    <strong style="color: var(--slate-900);">${this.escapeHtml(myPatient.name)}</strong>
                    <span style="color: var(--primary); font-weight: 700;"> (MRN: ${this.escapeHtml(myPatient.id)})</span>
                    <div class="booking-verified-meta">
                      Report will automatically attach under your name in the Laboratory section
                    </div>
                  </div>
                  <span class="badge badge-success">Verified Patient</span>
                  <input type="hidden" id="lab-order-patient" value="${this.escapeHtml(myPatient.id)}">
                </div>
              ` : `
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="lab-order-patient">Attach to Patient Name *</label>
                  <select id="lab-order-patient" class="form-select" required>
                    ${patients.map(p => `<option value="${this.escapeHtml(p.id)}">${this.escapeHtml(p.name)} (MRN: ${this.escapeHtml(p.id)})</option>`).join('')}
                  </select>
                </div>
              `}
            </div>

            <div class="form-section-card">
              <div class="form-section-heading">🧪 Test & Sample Collection Slot</div>
              <div class="form-group">
                <label class="form-label" for="lab-order-test">Diagnostic Test / Blood Panel *</label>
                <select id="lab-order-test" class="form-select" required>
                  ${tests.map(t => `<option value="${this.escapeHtml(t.id)}" ${t.id === preselectedTestId ? 'selected' : ''}>${this.escapeHtml(t.name)} (${this.escapeHtml(t.code)}) - $${Number(t.price).toFixed(2)}</option>`).join('')}
                </select>
              </div>

              <div class="form-grid register-patient-grid" style="margin-bottom: 0.9rem;">
                <div class="form-group">
                  <label class="form-label" for="lab-order-date">Collection Date *</label>
                  <input type="date" id="lab-order-date" class="form-input" value="${defaultDate}" min="${minDate}" required>
                </div>
                <div class="form-group">
                  <label class="form-label" for="lab-order-slot">Time Slot *</label>
                  <select id="lab-order-slot" class="form-select" required>
                    ${LAB_TIME_SLOTS.map(slot => `<option value="${slot}">${slot}</option>`).join('')}
                  </select>
                </div>
              </div>

              <div class="form-grid register-patient-grid">
                <div class="form-group">
                  <label class="form-label" for="lab-order-collection">Collection Mode *</label>
                  <select id="lab-order-collection" class="form-select" required>
                    <option value="walk_in">🏥 Walk-in Lab Counter</option>
                    <option value="home_collection">🏠 Home Sample Collection</option>
                  </select>
                </div>
                ${!isPatient ? `
                  <div class="form-group">
                    <label class="form-label" for="lab-order-doctor">Prescribing Physician</label>
                    <select id="lab-order-doctor" class="form-select">
                      <option value="">Hospital Staff Triage</option>
                      ${doctors.map(d => `<option value="${this.escapeHtml(d.id)}">${this.escapeHtml(d.name)} (${this.escapeHtml(d.specialization)})</option>`).join('')}
                    </select>
                  </div>
                ` : `
                  <div class="form-group">
                    <label class="form-label" for="lab-order-doctor">Referring Doctor (Optional)</label>
                    <select id="lab-order-doctor" class="form-select">
                      <option value="">Self-Requested (No Referral)</option>
                      ${doctors.map(d => `<option value="${this.escapeHtml(d.id)}">${this.escapeHtml(d.name)} (${this.escapeHtml(d.specialization)})</option>`).join('')}
                    </select>
                  </div>
                `}
              </div>
            </div>

            <div class="form-group" style="margin-bottom: 0;">
              <label class="form-label" for="lab-order-notes">Symptoms / Fasting / Collection Notes</label>
              <textarea id="lab-order-notes" class="form-textarea" rows="3" placeholder="e.g. 10-hour fasting blood test, routine annual checkup, home address note..."></textarea>
            </div>
          </div>
          <div class="modal-footer modal-footer-stacked-mobile">
            <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
            <button type="submit" class="btn btn-primary">Confirm Blood Test Slot</button>
          </div>
        </form>
      `);
    } catch (err) {
      showToast(`Error initializing lab booking: ${err.message}`, 'error');
    }
  },

  async submitOrder(e) {
    e.preventDefault();
    const data = {
      patient_id: document.getElementById('lab-order-patient').value,
      test_id: document.getElementById('lab-order-test').value,
      scheduled_date: document.getElementById('lab-order-date').value,
      time_slot: document.getElementById('lab-order-slot').value,
      collection_type: document.getElementById('lab-order-collection').value,
      doctor_id: document.getElementById('lab-order-doctor')?.value || null,
      notes: document.getElementById('lab-order-notes').value
    };

    try {
      const res = await api.lab.createOrder(data);
      const booked = res.data || {};
      showToast(`Slot booked for ${booked.patient_name || 'patient'} on ${booked.scheduled_date || data.scheduled_date} (${booked.time_slot || data.time_slot})!`, 'success');
      App.closeActiveModal();
      this.currentTab = 'orders';
      App.navigate('lab');
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  openUploadReportModal(orderId) {
    const order = this.ordersList.find(o => o.id === orderId);
    if (!order) return;

    App.showDynamicModal(`
      <div class="modal-header">
        <div>
          <h3>Upload Patient Lab Report</h3>
          <p class="modal-subtitle">Order ${this.escapeHtml(order.id)} • Attached to ${this.escapeHtml(order.patient_name)}</p>
        </div>
        <button class="modal-close-btn" aria-label="Close upload modal" onclick="App.closeActiveModal()">✕</button>
      </div>
      <form class="modal-form" onsubmit="LabView.submitUploadReport(event, '${this.escapeHtml(order.id)}')">
        <div class="modal-body register-patient-body">
          <div class="form-section-card">
            <div class="form-section-heading">👤 Attached Patient Test Order</div>
            <div style="font-size: 0.9rem; font-weight: 800; color: var(--slate-900);">
              ${this.escapeHtml(order.patient_name)} <span style="color: var(--primary); font-weight: 700;">(${this.escapeHtml(order.patient_id)})</span>
            </div>
            <div style="font-size: 0.825rem; color: var(--slate-700); margin-top: 0.25rem;">
              <strong>Test:</strong> ${this.escapeHtml(order.test_name)}
            </div>
            <div style="font-size: 0.8rem; color: var(--slate-700); margin-top: 0.2rem;">
              <strong>Referred By:</strong> 🩺 ${this.escapeHtml(order.doctor_name || 'Self-Requested (Patient)')}
            </div>
            ${order.scheduled_date ? `
              <div style="font-size: 0.775rem; color: var(--slate-500); margin-top: 0.2rem;">
                📅 ${this.escapeHtml(order.scheduled_date)} • 🕒 ${this.escapeHtml(order.time_slot || 'Any Lab Hours')}
              </div>
            ` : ''}
          </div>

          <div class="form-group" style="margin-bottom: 0;">
            <label class="form-label" for="lab-report-file">Attach Report File (PDF, PNG, JPG, TXT • max 5 MB) *</label>
            <div class="lab-upload-zone">
              <input type="file" id="lab-report-file" class="form-input" accept=".pdf,.png,.jpg,.jpeg,.txt" required>
              ${order.report_file_name ? `
                <div style="font-size: 0.75rem; color: var(--slate-600); margin-top: 0.45rem;">
                  Current file: <strong>${this.escapeHtml(order.report_file_name)}</strong> (uploading replaces it)
                </div>
              ` : ''}
            </div>
          </div>

          <div class="form-group" style="margin-bottom: 0;">
            <label class="form-label" for="lab-report-result">Result Summary / Key Blood Values</label>
            <textarea id="lab-report-result" class="form-textarea" rows="3" placeholder="e.g. Hemoglobin: 13.8 g/dL, WBC: 6.8 K/uL, Platelets: 245 K/uL">${this.escapeHtml(order.result_value || '')}</textarea>
          </div>

          <div class="form-group" style="margin-bottom: 0;">
            <label class="form-label" for="lab-report-notes">Pathologist / Lab Tech Notes</label>
            <textarea id="lab-report-notes" class="form-textarea" rows="2" placeholder="Sample verified, reference flags, or instructions">${this.escapeHtml(order.notes || '')}</textarea>
          </div>

          <label style="display: flex; align-items: center; gap: 0.5rem; font-size: 0.825rem; font-weight: 600; color: var(--slate-700); cursor: pointer;">
            <input type="checkbox" id="lab-report-complete" checked style="width: 18px; height: 18px;">
            Mark as <strong>Report Ready</strong> & publish immediately to patient's Laboratory section
          </label>
        </div>
        <div class="modal-footer modal-footer-stacked-mobile">
          <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
          <button type="submit" id="lab-upload-submit-btn" class="btn btn-primary">📤 Upload & Attach Report</button>
        </div>
      </form>
    `);
  },

  async submitUploadReport(e, orderId) {
    e.preventDefault();
    const fileInput = document.getElementById('lab-report-file');
    const file = fileInput?.files?.[0];
    if (!file) {
      showToast('Please select a report file to upload', 'warning');
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      showToast('Report file must be 5 MB or smaller', 'warning');
      return;
    }

    const formData = new FormData();
    formData.append('file', file);
    formData.append('result_value', document.getElementById('lab-report-result')?.value || '');
    formData.append('notes', document.getElementById('lab-report-notes')?.value || '');
    formData.append('mark_completed', String(document.getElementById('lab-report-complete')?.checked !== false));

    const btn = document.getElementById('lab-upload-submit-btn');
    if (btn) {
      btn.disabled = true;
      btn.innerText = 'Uploading report...';
    }

    try {
      await api.lab.uploadReport(orderId, formData);
      showToast('Lab report uploaded and attached to patient profile!', 'success');
      App.closeActiveModal();
      App.navigate('lab');
    } catch (err) {
      showToast(err.message, 'error');
      if (btn) {
        btn.disabled = false;
        btn.innerText = '📤 Upload & Attach Report';
      }
    }
  },

  openUpdateStatusModal(orderId) {
    const order = this.ordersList.find(o => o.id === orderId);
    if (!order) return;

    App.showDynamicModal(`
      <div class="modal-header">
        <div>
          <h3>Update Lab Order & Publish Report: ${this.escapeHtml(order.id)}</h3>
          <p class="modal-subtitle">Patient: ${this.escapeHtml(order.patient_name)} (${this.escapeHtml(order.patient_id)})</p>
        </div>
        <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
      </div>
      <form class="modal-form" onsubmit="LabView.submitUpdateStatus(event, '${this.escapeHtml(order.id)}')">
        <div class="modal-body">
          <div style="background: var(--slate-50); padding: 0.75rem 1rem; border-radius: var(--radius-sm); margin-bottom: 1rem; font-size: 0.85rem;">
            <strong>Test:</strong> ${this.escapeHtml(order.test_name)}
            ${order.scheduled_date ? ` • <strong>Slot:</strong> ${this.escapeHtml(order.scheduled_date)} ${this.escapeHtml(order.time_slot || '')}` : ''}
          </div>

          <div class="form-group">
            <label class="form-label" for="lab-update-status">Order Status</label>
            <select id="lab-update-status" class="form-select" required>
              <option value="ordered" ${order.status === 'ordered' ? 'selected' : ''}>Scheduled / Ordered (Specimen pending collection)</option>
              <option value="sample_collected" ${order.status === 'sample_collected' ? 'selected' : ''}>Sample Collected (In transit to laboratory)</option>
              <option value="in_analysis" ${order.status === 'in_analysis' ? 'selected' : ''}>In Analysis (Biochemical / Microscopic test running)</option>
              <option value="completed" ${order.status === 'completed' ? 'selected' : ''}>Completed (Report ready for patient)</option>
              <option value="cancelled" ${order.status === 'cancelled' ? 'selected' : ''}>Cancelled</option>
            </select>
          </div>

          <div class="form-group">
            <label class="form-label" for="lab-update-result">Diagnostic Result Findings / Blood Values</label>
            <textarea id="lab-update-result" class="form-textarea" rows="3" placeholder="e.g. Hemoglobin: 13.8 g/dL, WBC: 6.8 K/uL, Platelets: 245 K/uL">${this.escapeHtml(order.result_value || '')}</textarea>
          </div>

          <div class="form-group" style="margin-bottom: 0;">
            <label class="form-label" for="lab-update-notes">Laboratory Tech Notes / Interpretation</label>
            <textarea id="lab-update-notes" class="form-textarea" rows="2" placeholder="Sample quality, fasting status, or flags">${this.escapeHtml(order.notes || '')}</textarea>
          </div>
        </div>
        <div class="modal-footer modal-footer-stacked-mobile">
          <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
          <button type="submit" class="btn btn-primary">Save Status & Publish Report</button>
        </div>
      </form>
    `);
  },

  async submitUpdateStatus(e, orderId) {
    e.preventDefault();
    const data = {
      status: document.getElementById('lab-update-status').value,
      result_value: document.getElementById('lab-update-result').value,
      notes: document.getElementById('lab-update-notes').value
    };

    try {
      await api.lab.updateOrderStatus(orderId, data);
      showToast('Laboratory order status and report findings saved!', 'success');
      App.closeActiveModal();
      App.navigate('lab');
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  openCreateTestModal() {
    App.showDynamicModal(`
      <div class="modal-header">
        <h3>Add Diagnostic Test to Catalog</h3>
        <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
      </div>
      <form class="modal-form" onsubmit="LabView.submitCreateTest(event)">
        <div class="modal-body">
          <div class="form-grid" style="margin-bottom: 1rem;">
            <div class="form-group">
              <label class="form-label" for="test-name">Test Name</label>
              <input type="text" id="test-name" class="form-input" placeholder="e.g. Troponin I High Sensitivity" required>
            </div>
            <div class="form-group">
              <label class="form-label" for="test-code">Catalog Code</label>
              <input type="text" id="test-code" class="form-input" placeholder="e.g. TROP-I" required>
            </div>
          </div>

          <div class="form-grid" style="margin-bottom: 1rem;">
            <div class="form-group">
              <label class="form-label" for="test-category">Category</label>
              <select id="test-category" class="form-select">
                <option value="Biochemistry">Biochemistry</option>
                <option value="Hematology">Hematology</option>
                <option value="Cardiology">Cardiology</option>
                <option value="Endocrine">Endocrine</option>
                <option value="Microbiology">Microbiology</option>
                <option value="Immunology">Immunology</option>
                <option value="Imaging">Imaging / Radiology</option>
              </select>
            </div>
            <div class="form-group">
              <label class="form-label" for="test-sample">Specimen Type</label>
              <select id="test-sample" class="form-select">
                <option value="Blood">Venous Blood</option>
                <option value="Serum">Serum</option>
                <option value="Plasma">Plasma</option>
                <option value="Urine">Urine</option>
                <option value="Imaging">Imaging / Diagnostic Wave</option>
                <option value="Swab">Swab / Culture</option>
              </select>
            </div>
          </div>

          <div class="form-grid">
            <div class="form-group">
              <label class="form-label" for="test-price">Price ($ USD)</label>
              <input type="number" id="test-price" class="form-input" min="0" step="0.01" value="55.00" required>
            </div>
            <div class="form-group">
              <label class="form-label" for="test-range">Reference Normal Range</label>
              <input type="text" id="test-range" class="form-input" placeholder="e.g. < 0.04 ng/mL">
            </div>
          </div>
        </div>
        <div class="modal-footer modal-footer-stacked-mobile">
          <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
          <button type="submit" class="btn btn-primary">Create Diagnostic Assay</button>
        </div>
      </form>
    `);
  },

  async submitCreateTest(e) {
    e.preventDefault();
    const data = {
      name: document.getElementById('test-name').value,
      code: document.getElementById('test-code').value,
      category: document.getElementById('test-category').value,
      sample_type: document.getElementById('test-sample').value,
      price: parseFloat(document.getElementById('test-price').value),
      normal_range: document.getElementById('test-range').value
    };

    try {
      await api.lab.createTest(data);
      showToast('Diagnostic assay added to hospital formulary!', 'success');
      App.closeActiveModal();
      App.navigate('lab');
    } catch (err) {
      showToast(err.message, 'error');
    }
  }
};

window.LabView = LabView;
