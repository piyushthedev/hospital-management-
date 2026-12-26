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

const LAB_REPORT_TEMPLATES = {
  CBC: {
    department: 'HEMATOLOGY',
    specimen: 'EDTA Whole Blood',
    title: 'Complete Blood Count (CBC)',
    interpretation: 'Correlate hemoglobin, MCV, and differential leukocyte counts clinically. Mild variations may be seen with hydration, stress, or intercurrent infection.',
    guide: null,
    parameters: [
      { group: 'Hemoglobin & RBC Indices', name: 'Hemoglobin (Hb)', unit: 'g/dL', reference_range: '13.0 - 17.0 (M) / 12.0 - 15.5 (F)', min: 12.0, max: 17.0 },
      { group: 'Hemoglobin & RBC Indices', name: 'Total RBC Count', unit: 'mill/cumm', reference_range: '4.5 - 5.5', min: 4.5, max: 5.5 },
      { group: 'Hemoglobin & RBC Indices', name: 'Hematocrit (PCV)', unit: '%', reference_range: '40.0 - 50.0', min: 40.0, max: 50.0 },
      { group: 'Hemoglobin & RBC Indices', name: 'MCV', unit: 'fL', reference_range: '83.0 - 101.0', min: 83.0, max: 101.0 },
      { group: 'Hemoglobin & RBC Indices', name: 'MCH', unit: 'pg', reference_range: '27.0 - 32.0', min: 27.0, max: 32.0 },
      { group: 'Hemoglobin & RBC Indices', name: 'MCHC', unit: 'g/dL', reference_range: '31.5 - 34.5', min: 31.5, max: 34.5 },
      { group: 'Hemoglobin & RBC Indices', name: 'RDW-CV', unit: '%', reference_range: '11.6 - 14.0', min: 11.6, max: 14.0 },
      { group: 'WBC & Differential Count', name: 'Total Leukocyte Count (WBC)', unit: 'K/uL', reference_range: '4.5 - 11.0', min: 4.5, max: 11.0 },
      { group: 'WBC & Differential Count', name: 'Neutrophils', unit: '%', reference_range: '40 - 80', min: 40, max: 80 },
      { group: 'WBC & Differential Count', name: 'Lymphocytes', unit: '%', reference_range: '20 - 40', min: 20, max: 40 },
      { group: 'WBC & Differential Count', name: 'Eosinophils', unit: '%', reference_range: '1 - 6', min: 1, max: 6 },
      { group: 'WBC & Differential Count', name: 'Monocytes', unit: '%', reference_range: '2 - 10', min: 2, max: 10 },
      { group: 'WBC & Differential Count', name: 'Basophils', unit: '%', reference_range: '0 - 2', min: 0, max: 2 },
      { group: 'Platelet Studies', name: 'Platelet Count', unit: 'K/uL', reference_range: '150 - 410', min: 150, max: 410 }
    ]
  },
  LIPID: {
    department: 'BIOCHEMISTRY',
    specimen: 'Fasting Serum',
    title: 'Comprehensive Lipid Panel',
    interpretation: 'A 9–12 hour overnight fast is recommended for accurate triglyceride and calculated LDL evaluation. Correlate with cardiovascular risk factors.',
    guide: {
      title: 'Cardiovascular Risk Interpretation Guide (mg/dL)',
      headers: ['Parameter', 'Desirable / Optimal', 'Borderline', 'High Risk'],
      rows: [
        ['Total Cholesterol', '< 200', '200 - 239', '≥ 240'],
        ['Triglycerides', '< 150', '150 - 199', '≥ 200'],
        ['HDL Cholesterol', '≥ 60 (Protective)', '40 - 59', '< 40 (Low)'],
        ['LDL Cholesterol', '< 100', '130 - 159', '≥ 160']
      ]
    },
    parameters: [
      { group: 'Lipid Profile', name: 'Total Cholesterol', unit: 'mg/dL', reference_range: '< 200', min: null, max: 200 },
      { group: 'Lipid Profile', name: 'Triglycerides', unit: 'mg/dL', reference_range: '< 150', min: null, max: 150 },
      { group: 'Lipid Profile', name: 'HDL Cholesterol', unit: 'mg/dL', reference_range: '> 40', min: 40, max: null },
      { group: 'Lipid Profile', name: 'LDL Cholesterol', unit: 'mg/dL', reference_range: '< 100', min: null, max: 100 },
      { group: 'Calculated Indices', name: 'VLDL Cholesterol', unit: 'mg/dL', reference_range: '5 - 30', min: 5, max: 30 },
      { group: 'Calculated Indices', name: 'Non-HDL Cholesterol', unit: 'mg/dL', reference_range: '< 130', min: null, max: 130 },
      { group: 'Calculated Indices', name: 'Total Chol / HDL Ratio', unit: 'Ratio', reference_range: '< 4.5', min: null, max: 4.5 },
      { group: 'Calculated Indices', name: 'LDL / HDL Ratio', unit: 'Ratio', reference_range: '< 3.0', min: null, max: 3.0 }
    ]
  },
  CMP: {
    department: 'BIOCHEMISTRY',
    specimen: 'Serum',
    title: 'Comprehensive Metabolic Panel (CMP)',
    interpretation: 'Evaluates glycemic control, renal function, electrolytes, serum proteins, and hepatic enzymes. Interpret in clinical context.',
    guide: null,
    parameters: [
      { group: 'Glycemic & Renal Panel', name: 'Glucose (Fasting)', unit: 'mg/dL', reference_range: '70 - 99', min: 70, max: 99 },
      { group: 'Glycemic & Renal Panel', name: 'Blood Urea Nitrogen (BUN)', unit: 'mg/dL', reference_range: '7 - 20', min: 7, max: 20 },
      { group: 'Glycemic & Renal Panel', name: 'Serum Creatinine', unit: 'mg/dL', reference_range: '0.6 - 1.2', min: 0.6, max: 1.2 },
      { group: 'Electrolytes', name: 'Serum Sodium (Na+)', unit: 'mEq/L', reference_range: '136 - 145', min: 136, max: 145 },
      { group: 'Electrolytes', name: 'Serum Potassium (K+)', unit: 'mEq/L', reference_range: '3.5 - 5.1', min: 3.5, max: 5.1 },
      { group: 'Electrolytes', name: 'Serum Chloride (Cl-)', unit: 'mEq/L', reference_range: '98 - 107', min: 98, max: 107 },
      { group: 'Electrolytes', name: 'Serum Calcium', unit: 'mg/dL', reference_range: '8.5 - 10.5', min: 8.5, max: 10.5 },
      { group: 'Liver Function & Proteins', name: 'Total Protein', unit: 'g/dL', reference_range: '6.0 - 8.3', min: 6.0, max: 8.3 },
      { group: 'Liver Function & Proteins', name: 'Serum Albumin', unit: 'g/dL', reference_range: '3.5 - 5.2', min: 3.5, max: 5.2 },
      { group: 'Liver Function & Proteins', name: 'AST (SGOT)', unit: 'U/L', reference_range: '10 - 40', min: 10, max: 40 },
      { group: 'Liver Function & Proteins', name: 'ALT (SGPT)', unit: 'U/L', reference_range: '7 - 56', min: 7, max: 56 },
      { group: 'Liver Function & Proteins', name: 'Alkaline Phosphatase (ALP)', unit: 'U/L', reference_range: '44 - 147', min: 44, max: 147 },
      { group: 'Liver Function & Proteins', name: 'Total Bilirubin', unit: 'mg/dL', reference_range: '0.1 - 1.2', min: 0.1, max: 1.2 }
    ]
  },
  HBA1C: {
    department: 'ENDOCRINE & DIABETOLOGY',
    specimen: 'EDTA Whole Blood',
    title: 'Hemoglobin A1c (Glycated Hemoglobin)',
    interpretation: 'Reflects average blood glucose control over the past 2–3 months. Estimated Average Glucose (eAG) is calculated using 28.7 × HbA1c − 46.7.',
    guide: {
      title: 'ADA Glycemic Diagnostic Guidelines',
      headers: ['Category', 'HbA1c (%)', 'Estimated Average Glucose (eAG)'],
      rows: [
        ['Non-Diabetic / Normal', '< 5.7%', '< 117 mg/dL'],
        ['Prediabetes', '5.7% - 6.4%', '117 - 137 mg/dL'],
        ['Diabetes Mellitus', '≥ 6.5%', '≥ 140 mg/dL']
      ]
    },
    parameters: [
      { group: 'Glycated Hemoglobin', name: 'HbA1c (Glycated Hemoglobin)', unit: '%', reference_range: '4.0 - 5.6', min: 4.0, max: 5.6 },
      { group: 'Glycated Hemoglobin', name: 'Estimated Average Glucose (eAG)', unit: 'mg/dL', reference_range: '< 117', min: null, max: 117 }
    ]
  },
  TSH: {
    department: 'ENDOCRINE / THYROID',
    specimen: 'Serum',
    title: 'Thyroid Stimulating Hormone (TSH) Assay',
    interpretation: 'Serum TSH is the primary screening marker for thyroid dysfunction. Reference intervals vary with age and pregnancy trimesters (1st: 0.1–2.5, 2nd: 0.2–3.0, 3rd: 0.3–3.0 mIU/L).',
    guide: null,
    parameters: [
      { group: 'Thyroid Function Panel', name: 'Thyroid Stimulating Hormone (TSH)', unit: 'mIU/L', reference_range: '0.4 - 4.0', min: 0.4, max: 4.0 },
      { group: 'Thyroid Function Panel', name: 'Free T3 (Optional)', unit: 'pg/mL', reference_range: '2.0 - 4.4', min: 2.0, max: 4.4 },
      { group: 'Thyroid Function Panel', name: 'Free T4 (Optional)', unit: 'ng/dL', reference_range: '0.93 - 1.70', min: 0.93, max: 1.7 }
    ]
  },
  'ECG-12': {
    department: 'CARDIOLOGY DIAGNOSTICS',
    specimen: '12-Lead Waveform',
    title: '12-Lead Diagnostic Electrocardiogram',
    interpretation: 'Standard resting 12-lead ECG recorded at 25 mm/s and 10 mm/mV calibration.',
    guide: null,
    parameters: [
      { group: 'Cardiac Rhythm & Intervals', name: 'Ventricular Rate', unit: 'bpm', reference_range: '60 - 100', min: 60, max: 100 },
      { group: 'Cardiac Rhythm & Intervals', name: 'Rhythm', unit: '', reference_range: 'Normal Sinus Rhythm', min: null, max: null },
      { group: 'Cardiac Rhythm & Intervals', name: 'PR Interval', unit: 'ms', reference_range: '120 - 200', min: 120, max: 200 },
      { group: 'Cardiac Rhythm & Intervals', name: 'QRS Duration', unit: 'ms', reference_range: '70 - 100', min: 70, max: 100 },
      { group: 'Cardiac Rhythm & Intervals', name: 'QTc Interval', unit: 'ms', reference_range: '< 450 (M) / < 460 (F)', min: null, max: 460 },
      { group: 'Interpretation', name: 'ST-T Wave Changes', unit: '', reference_range: 'No acute ischemic changes', min: null, max: null }
    ]
  }
};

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
            <div style="display: flex; gap: 0.45rem; flex-wrap: wrap;">
              <button class="btn btn-primary btn-sm" onclick="LabView.openGenerateReportModal()">
                🧾 Generate Patient Report
              </button>
              <button class="btn btn-secondary btn-sm" onclick="LabView.filterPendingUploads()">
                ⏳ Pending Uploads (${pendingOrders})
              </button>
            </div>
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
          ${isLabStaff ? `
            <button class="btn btn-primary" onclick="LabView.openGenerateReportModal()">
              <span>🧾 Generate Patient Report</span>
            </button>
          ` : `
            <button class="btn btn-primary" onclick="LabView.openOrderModal()">
              <span>🧪 ${isPatient ? 'Book Blood Test Slot' : 'Order / Book Lab Slot'}</span>
            </button>
          `}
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
          ${this.isLabStaff()
            ? `<button class="btn btn-primary btn-sm" onclick="LabView.openGenerateReportModal()">🧾 Generate Patient Report</button>`
            : `<button class="btn btn-primary btn-sm" onclick="LabView.openOrderModal()">🧪 Book Blood Test Slot</button>`}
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
                      ${order.report_payload ? `<span class="lab-structured-badge">📋 Labsmart Format</span>` : ''}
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
                          <button class="btn btn-primary btn-sm" onclick="LabView.openUploadReportModal('${this.escapeHtml(order.id)}')" title="Edit Labsmart Pathology Report or Upload File">
                            📝 Edit Report
                          </button>
                          <button class="btn btn-secondary btn-sm" onclick="LabView.openUpdateStatusModal('${this.escapeHtml(order.id)}')" title="Update Status & Enter Result">
                            🔄 Status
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
                ${this.isLabStaff() ? `
                  <button type="button" class="btn btn-primary btn-sm lab-type-cta" onclick="LabView.openGenerateReportModal('${this.escapeHtml(test.id)}')">
                    🧾 Generate Report
                  </button>
                ` : `
                  <button type="button" class="btn btn-primary btn-sm lab-type-cta" onclick="LabView.openOrderModal('${this.escapeHtml(test.id)}')">
                    ${api.user?.role === 'doctor' ? 'Refer Patient' : '📅 Book Slot'}
                  </button>
                `}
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

  resolveTemplateKey(order) {
    const code = String(order?.test_code || '').trim().toUpperCase();
    const id = String(order?.test_id || '').trim().toUpperCase();
    const name = String(order?.test_name || '').toLowerCase();
    if (LAB_REPORT_TEMPLATES[code]) return code;
    if (id.includes('CBC') || name.includes('complete blood count')) return 'CBC';
    if (id.includes('LIPID') || name.includes('lipid')) return 'LIPID';
    if (id.includes('CMP') || name.includes('metabolic panel')) return 'CMP';
    if (id.includes('HBA1C') || name.includes('a1c') || name.includes('glycated')) return 'HBA1C';
    if (code.startsWith('TEST-') || id.includes('TSH') || name.includes('thyroid') || name.includes('tsh')) return 'TSH';
    if (code.includes('ECG') || name.includes('electrocardiogram') || name.includes('ecg')) return 'ECG-12';
    return null;
  },

  getTemplateForOrder(order) {
    const key = this.resolveTemplateKey(order);
    if (key) {
      const tpl = LAB_REPORT_TEMPLATES[key];
      return {
        template_key: key,
        department: tpl.department,
        specimen: order?.sample_type || tpl.specimen,
        title: order?.test_name || tpl.title,
        interpretation: tpl.interpretation,
        guide: tpl.guide,
        parameters: tpl.parameters.map(p => ({ ...p, value: '', flag: '' }))
      };
    }
    return {
      template_key: 'CUSTOM',
      department: String(order?.test_category || 'PATHOLOGY & DIAGNOSTICS').toUpperCase(),
      specimen: order?.sample_type || 'Blood / Specimen',
      title: order?.test_name || 'Diagnostic Report',
      interpretation: '',
      guide: null,
      parameters: [
        { group: 'Diagnostic Results', name: order?.test_name || 'Observed Parameter', value: '', unit: '', reference_range: order?.normal_range || 'Standard reference interval', min: null, max: null, flag: '' }
      ]
    };
  },

  parseReportPayload(order) {
    if (!order?.report_payload) return null;
    try {
      const parsed = typeof order.report_payload === 'string'
        ? JSON.parse(order.report_payload)
        : order.report_payload;
      return parsed && typeof parsed === 'object' ? parsed : null;
    } catch {
      return null;
    }
  },

  computeLabFlag(rawVal, min, max) {
    const text = String(rawVal ?? '').trim();
    if (!text) return '';
    const num = Number.parseFloat(text.replace(/,/g, ''));
    if (!Number.isFinite(num)) return '';
    if (min !== null && min !== undefined && min !== '' && Number.isFinite(Number(min)) && num < Number(min)) {
      return 'L';
    }
    if (max !== null && max !== undefined && max !== '' && Number.isFinite(Number(max)) && num > Number(max)) {
      return 'H';
    }
    if ((min !== null && min !== undefined && min !== '') || (max !== null && max !== undefined && max !== '')) {
      return 'N';
    }
    return '';
  },

  formatAgeFromDob(dob) {
    if (!dob) return '';
    const d = new Date(dob);
    if (Number.isNaN(d.getTime())) return '';
    const now = new Date();
    let age = now.getFullYear() - d.getFullYear();
    const m = now.getMonth() - d.getMonth();
    if (m < 0 || (m === 0 && now.getDate() < d.getDate())) age -= 1;
    return age >= 0 && age < 130 ? `${age} Yrs` : '';
  },

  buildVerifyQrSvg(seedText) {
    const text = String(seedText || 'HMS');
    let hash = 2166136261;
    for (let i = 0; i < text.length; i += 1) {
      hash ^= text.charCodeAt(i);
      hash = Math.imul(hash, 16777619);
    }
    const cells = [];
    const size = 9;
    const isFinder = (r, c) => (r < 3 && c < 3) || (r < 3 && c >= size - 3) || (r >= size - 3 && c < 3);
    for (let r = 0; r < size; r += 1) {
      for (let c = 0; c < size; c += 1) {
        let on = false;
        if (isFinder(r, c)) {
          const lr = r >= size - 3 ? r - (size - 3) : r;
          const lc = c >= size - 3 ? c - (size - 3) : c;
          on = lr === 0 || lr === 2 || lc === 0 || lc === 2 || (lr === 1 && lc === 1);
        } else {
          hash = Math.imul(hash ^ (r * 31 + c * 17), 16777619);
          on = (hash & 3) === 0 || (hash & 5) === 1;
        }
        if (on) cells.push(`<rect x="${c * 6}" y="${r * 6}" width="5.5" height="5.5" rx="1" fill="#0f172a"/>`);
      }
    }
    return `<svg viewBox="0 0 ${size * 6} ${size * 6}" width="56" height="56" role="img" aria-label="Report verification code">${cells.join('')}</svg>`;
  },

  renderParameterRowsHtml(parameters) {
    const groups = [];
    const seen = new Map();
    (parameters || []).forEach(p => {
      const g = p.group || 'Investigation Results';
      if (!seen.has(g)) {
        seen.set(g, []);
        groups.push(g);
      }
      seen.get(g).push(p);
    });

    return groups.map(group => `
      <tr class="labsmart-group-row">
        <td colspan="4">${this.escapeHtml(group)}</td>
      </tr>
      ${seen.get(group).map(p => {
        const flag = p.flag || this.computeLabFlag(p.value, p.min, p.max);
        const flagCls = flag === 'H' ? 'labsmart-val-high' : flag === 'L' ? 'labsmart-val-low' : '';
        const flagBadge = flag === 'H'
          ? '<span class="labsmart-flag labsmart-flag-h">H</span>'
          : flag === 'L'
            ? '<span class="labsmart-flag labsmart-flag-l">L</span>'
            : '';
        return `
          <tr>
            <td class="labsmart-param-name">${this.escapeHtml(p.name)}</td>
            <td class="labsmart-param-val ${flagCls}">${this.escapeHtml(p.value || '—')} ${flagBadge}</td>
            <td class="labsmart-param-unit">${this.escapeHtml(p.unit || '')}</td>
            <td class="labsmart-param-ref">${this.escapeHtml(p.reference_range || '')}</td>
          </tr>
        `;
      }).join('')}
    `).join('');
  },

  viewOrderDetails(orderId) {
    const order = this.ordersList.find(o => o.id === orderId);
    if (!order) return;

    const { badgeClass, label } = this.formatStatusMeta(order.status);
    const payload = this.parseReportPayload(order);
    const templateFallback = this.getTemplateForOrder(order);
    const department = payload?.department || templateFallback.department;
    const specimen = payload?.specimen || order.sample_type || templateFallback.specimen;
    const guide = payload?.guide || templateFallback.guide;
    const params = Array.isArray(payload?.parameters) ? payload.parameters.filter(p => String(p.value ?? '').trim() !== '') : [];
    const ageLabel = this.formatAgeFromDob(order.patient_dob);
    const ageSex = [ageLabel, order.patient_gender].filter(Boolean).join(' / ') || 'N/A';
    const collectedAt = order.sample_collected_at || payload?.collected_at || (order.scheduled_date ? `${order.scheduled_date} ${order.time_slot || ''}`.trim() : '—');
    const reportedAt = order.completed_at || payload?.reported_at || 'Pending';
    const technicianName = payload?.technician_name || order.report_uploaded_by || 'Laboratory Technologist, MLT';
    const pathologistName = order.pathologist_name || payload?.pathologist_name || 'Consultant Pathologist, MD';
    const interpretation = order.report_interpretation || payload?.interpretation || '';

    App.showDynamicModal(`
      <div class="modal-header no-print">
        <div>
          <h3>Pathology Blood Report: ${this.escapeHtml(order.id)}</h3>
          <p class="modal-subtitle">Labsmart LIS standard pathology format • Attached to ${this.escapeHtml(order.patient_name)} (${this.escapeHtml(order.patient_id)})</p>
        </div>
        <button class="modal-close-btn" aria-label="Close report" onclick="App.closeActiveModal()">✕</button>
      </div>
      <div class="modal-body">
        <div class="printable-lab-report labsmart-report">
          <!-- Labsmart Letterhead -->
          <div class="labsmart-letterhead">
            <div>
              <div class="labsmart-brand">🏥 METROPOLITAN GENERAL HOSPITAL</div>
              <div class="labsmart-subbrand">CLINICAL PATHOLOGY &amp; DIAGNOSTIC LABORATORY • NABL / JCI FORMAT</div>
              <div class="labsmart-address">742 Healthcare Boulevard, Metro City • 24×7 Diagnostic Services • Hotline: (555) 911-0000</div>
            </div>
            <div class="labsmart-status-block">
              <span class="badge ${badgeClass}" style="font-size: 0.75rem; padding: 0.3rem 0.7rem;">
                ${label.toUpperCase()}
              </span>
              <div class="labsmart-ref-code">REF: ${this.escapeHtml(order.id)}</div>
            </div>
          </div>

          <!-- Patient Demographics & Turnaround Timestamps -->
          <div class="labsmart-meta-grid">
            <div class="labsmart-meta-col">
              <div class="labsmart-meta-row"><span>Patient Name</span><strong>${this.escapeHtml(order.patient_name)}</strong></div>
              <div class="labsmart-meta-row"><span>Age / Gender</span><strong>${this.escapeHtml(ageSex)}</strong></div>
              <div class="labsmart-meta-row"><span>Patient ID (UHID)</span><strong>${this.escapeHtml(order.patient_id)}</strong></div>
              <div class="labsmart-meta-row"><span>Blood Group</span><strong>${this.escapeHtml(order.patient_blood_group || 'N/A')}</strong></div>
              <div class="labsmart-meta-row"><span>Contact</span><strong>${this.escapeHtml([order.patient_phone, order.patient_email].filter(Boolean).join(' • ') || 'N/A')}</strong></div>
              <div class="labsmart-meta-row"><span>Ref. By Doctor</span><strong>${this.escapeHtml(order.doctor_name || 'Self-Requested (Patient)')}</strong></div>
            </div>
            <div class="labsmart-meta-col">
              <div class="labsmart-meta-row"><span>Sample / Order ID</span><strong>${this.escapeHtml(order.id)}</strong></div>
              <div class="labsmart-meta-row"><span>Specimen Type</span><strong>${this.escapeHtml(specimen)} (${this.formatCollectionType(order.collection_type).replace(/^[^A-Za-z]+/, '')})</strong></div>
              <div class="labsmart-meta-row"><span>Collected On</span><strong>${this.escapeHtml(collectedAt)}</strong></div>
              <div class="labsmart-meta-row"><span>Reported On</span><strong>${this.escapeHtml(reportedAt)}</strong></div>
              ${order.patient_address ? `<div class="labsmart-meta-row"><span>Address</span><strong>${this.escapeHtml(order.patient_address)}</strong></div>` : ''}
            </div>
          </div>

          <!-- Department Banner -->
          <div class="labsmart-dept-banner">
            <div class="labsmart-dept-name">${this.escapeHtml(department)}</div>
            <div class="labsmart-panel-title">${this.escapeHtml(order.test_name)}</div>
          </div>

          <!-- Investigation Grid -->
          ${params.length > 0 ? `
            <div class="table-responsive" style="margin-bottom: 0.9rem;">
              <table class="labsmart-table">
                <thead>
                  <tr>
                    <th>Investigation / Parameter</th>
                    <th style="width: 22%;">Result</th>
                    <th style="width: 14%;">Unit</th>
                    <th style="width: 28%;">Biological Ref. Interval</th>
                  </tr>
                </thead>
                <tbody>
                  ${this.renderParameterRowsHtml(params)}
                </tbody>
              </table>
            </div>
            <div class="labsmart-legend">
              <span><span class="labsmart-flag labsmart-flag-h">H</span> Above Reference Interval</span>
              <span><span class="labsmart-flag labsmart-flag-l">L</span> Below Reference Interval</span>
            </div>
          ` : `
            <div style="margin-bottom: 1rem;">
              <div class="lab-report-label" style="margin-bottom: 0.35rem;">Observed Findings / Result Summary</div>
              <div class="lab-report-findings">
                ${order.result_value ? this.escapeHtml(order.result_value) : 'Sample scheduled or under laboratory examination. Findings will appear here once verified by the pathologist.'}
              </div>
              <div style="font-size: 0.78rem; color: var(--slate-500); margin-top: 0.4rem;">
                <strong>Biological Ref. Interval:</strong> ${this.escapeHtml(order.normal_range || 'Standard reference parameters apply.')}
              </div>
            </div>
          `}

          ${order.result_value && params.length > 0 ? `
            <div class="labsmart-summary-note">
              <strong>Result Summary:</strong> ${this.escapeHtml(order.result_value)}
            </div>
          ` : ''}

          ${guide ? `
            <div class="labsmart-guide-box">
              <div class="labsmart-guide-title">${this.escapeHtml(guide.title)}</div>
              <table class="labsmart-risk-table">
                <thead>
                  <tr>${guide.headers.map(h => `<th>${this.escapeHtml(h)}</th>`).join('')}</tr>
                </thead>
                <tbody>
                  ${guide.rows.map(row => `<tr>${row.map(cell => `<td>${this.escapeHtml(cell)}</td>`).join('')}</tr>`).join('')}
                </tbody>
              </table>
            </div>
          ` : ''}

          ${interpretation ? `
            <div class="labsmart-interp-box">
              <div class="lab-report-label" style="margin-bottom: 0.25rem;">Clinical Interpretation</div>
              <div>${this.escapeHtml(interpretation)}</div>
            </div>
          ` : ''}

          ${order.notes ? `
            <div class="labsmart-interp-box">
              <div class="lab-report-label" style="margin-bottom: 0.25rem;">Laboratory Notes / Remarks</div>
              <div>${this.escapeHtml(order.notes)}</div>
            </div>
          ` : ''}

          ${order.report_file_name ? `
            <div class="lab-file-row" style="margin-top: 0.9rem;">
              <div>
                <div style="font-size: 0.84rem; font-weight: 700; color: var(--slate-800); overflow-wrap: anywhere;">📎 Attached Source Report: ${this.escapeHtml(order.report_file_name)}</div>
                <div style="font-size: 0.72rem; color: var(--slate-500);">
                  ${order.report_file_size ? this.formatFileSize(order.report_file_size) : ''}${order.report_uploaded_by ? ` • Uploaded by ${this.escapeHtml(order.report_uploaded_by)}` : ''}
                </div>
              </div>
              <button type="button" class="btn btn-primary btn-sm no-print" onclick="LabView.downloadReport('${this.escapeHtml(order.id)}', '${this.escapeHtml(order.report_file_name)}')">
                ⬇️ Download File
              </button>
            </div>
          ` : ''}

          <!-- Dual Signatory & Verification Footer -->
          <div class="labsmart-sign-grid">
            <div class="labsmart-sign-box">
              <div class="labsmart-sign-line"></div>
              <div class="labsmart-sign-name">${this.escapeHtml(technicianName)}</div>
              <div class="labsmart-sign-role">Lab In-Charge (MLT / DMLT)</div>
            </div>
            <div class="labsmart-qr-box">
              ${this.buildVerifyQrSvg(`${order.id}|${order.patient_id}|${order.completed_at || order.ordered_at || ''}`)}
              <div class="labsmart-qr-caption">Verify: ${this.escapeHtml(order.id)}</div>
            </div>
            <div class="labsmart-sign-box">
              <div class="labsmart-sign-line"></div>
              <div class="labsmart-sign-name">${this.escapeHtml(pathologistName)}</div>
              <div class="labsmart-sign-role">Consultant Pathologist (MD)</div>
            </div>
          </div>
          <div class="labsmart-end-mark">*** End of Pathology Report ***</div>
        </div>
      </div>
      <div class="modal-footer modal-footer-stacked-mobile no-print">
        <button class="btn btn-secondary" onclick="App.closeActiveModal()">Close</button>
        ${order.report_file_name ? `
          <button class="btn btn-secondary" onclick="LabView.downloadReport('${this.escapeHtml(order.id)}', '${this.escapeHtml(order.report_file_name)}')">⬇️ Download File</button>
        ` : ''}
        <button class="btn btn-secondary" onclick="window.print()">🖨️ Print / Save PDF</button>
        ${this.isClinician() ? `
          <button class="btn btn-primary" onclick="App.closeActiveModal(); LabView.openUploadReportModal('${this.escapeHtml(order.id)}')">
            📤 Edit / Upload Report
          </button>
        ` : ''}
      </div>
    `, { wide: true });
  },

  _genPatients: [],
  _genTests: [],

  renderSelectedPatientDetails(patient) {
    if (!patient) {
      return `<div style="font-size: 0.8rem; color: var(--slate-500);">Select a registered patient to auto-fill their name and hospital details into the report.</div>`;
    }
    const ageSex = [this.formatAgeFromDob(patient.date_of_birth), patient.gender].filter(Boolean).join(' / ') || 'N/A';
    return `
      <div class="patient-meta-grid" style="font-size: 0.82rem; margin-top: 0.65rem;">
        <div><strong>Full Name:</strong><br>${this.escapeHtml(patient.name || '')}</div>
        <div><strong>Unique Patient ID:</strong><br><span class="unique-id-pill">${this.escapeHtml(patient.id || '')}</span></div>
        <div><strong>Age / Gender:</strong><br>${this.escapeHtml(ageSex)}</div>
        <div><strong>Blood Group:</strong><br>${this.escapeHtml(patient.blood_group || 'N/A')}</div>
        <div class="cell-wrap-break"><strong>Phone:</strong><br>${this.escapeHtml(patient.phone || 'N/A')}</div>
        <div class="cell-wrap-break"><strong>Email:</strong><br>${this.escapeHtml(patient.email || 'N/A')}</div>
        ${patient.address ? `<div class="patient-meta-full cell-wrap-break"><strong>Address:</strong> ${this.escapeHtml(patient.address)}</div>` : ''}
      </div>
    `;
  },

  onGeneratePatientChange() {
    const pid = document.getElementById('lab-gen-patient')?.value;
    const patient = this._genPatients.find(p => p.id === pid) || null;
    const box = document.getElementById('lab-gen-patient-preview');
    if (box) box.innerHTML = this.renderSelectedPatientDetails(patient);
  },

  onGenerateTestChange() {
    const tid = document.getElementById('lab-gen-test')?.value;
    const test = this._genTests.find(t => t.id === tid);
    if (!test) return;
    const pseudoOrder = {
      test_id: test.id,
      test_code: test.code,
      test_name: test.name,
      test_category: test.category,
      sample_type: test.sample_type,
      normal_range: test.normal_range
    };
    this.activeEditorTemplate = this.getTemplateForOrder(pseudoOrder);
    const deptEl = document.getElementById('lab-report-dept');
    const specEl = document.getElementById('lab-report-specimen');
    const interpEl = document.getElementById('lab-report-interp');
    const headingEl = document.getElementById('lab-gen-dept-heading');
    const rowsEl = document.getElementById('labsmart-editor-rows');
    if (deptEl) deptEl.value = this.activeEditorTemplate.department || '';
    if (specEl) specEl.value = this.activeEditorTemplate.specimen || '';
    if (interpEl) interpEl.value = this.activeEditorTemplate.interpretation || '';
    if (headingEl) headingEl.textContent = `🧪 Structured Labsmart Report Parameters (${this.activeEditorTemplate.department})`;
    if (rowsEl) rowsEl.innerHTML = this.renderEditorRows(this.activeEditorTemplate.parameters);
  },

  async openGenerateReportModal(preselectedTestId = null) {
    if (!this.isClinician()) {
      showToast('Only laboratory staff and clinicians can generate patient reports.', 'warning');
      return;
    }
    try {
      const [patRes, testsRes, docRes] = await Promise.all([
        api.patients.getAll(),
        api.lab.getAllTests(),
        api.doctors.getAll()
      ]);
      this._genPatients = patRes.data || [];
      this._genTests = this.getUniqueTests(testsRes.data || []);
      const doctors = docRes.data || [];

      if (!this._genPatients.length) {
        showToast('No registered patients found yet. Register a patient first.', 'warning');
        return;
      }
      if (!this._genTests.length) {
        showToast('No diagnostic tests found in the catalog.', 'warning');
        return;
      }

      const initialPatient = this._genPatients[0];
      const initialTest = (preselectedTestId && this._genTests.find(t => t.id === preselectedTestId)) || this._genTests[0];
      this.activeEditorOrderId = null;
      this.activeEditorTemplate = this.getTemplateForOrder({
        test_id: initialTest.id,
        test_code: initialTest.code,
        test_name: initialTest.name,
        test_category: initialTest.category,
        sample_type: initialTest.sample_type,
        normal_range: initialTest.normal_range
      });
      const nowStamp = new Date().toISOString().replace('T', ' ').substring(0, 16);
      const defaultTech = api.user?.name || 'Maya Lin, MLT';

      App.showDynamicModal(`
        <div class="modal-header">
          <div>
            <h3>🧾 Generate Patient Pathology Report</h3>
            <p class="modal-subtitle">Auto-fills registered patient name &amp; demographics into Labsmart report format</p>
          </div>
          <button class="modal-close-btn" aria-label="Close report generator" onclick="App.closeActiveModal()">✕</button>
        </div>
        <form class="modal-form" onsubmit="LabView.submitGenerateReport(event)">
          <div class="modal-body register-patient-body">
            <div class="form-section-card">
              <div class="form-section-heading">👤 Registered Patient (Auto-Fill Details)</div>
              <div class="form-group" style="margin-bottom: 0.4rem;">
                <label class="form-label" for="lab-gen-patient">Select Patient *</label>
                <select id="lab-gen-patient" class="form-select" required onchange="LabView.onGeneratePatientChange()">
                  ${this._genPatients.map(p => {
                    const meta = [this.formatAgeFromDob(p.date_of_birth), p.gender, p.phone].filter(Boolean).join(' • ');
                    return `<option value="${this.escapeHtml(p.id)}">${this.escapeHtml(p.name)} (${this.escapeHtml(p.id)})${meta ? ` — ${this.escapeHtml(meta)}` : ''}</option>`;
                  }).join('')}
                </select>
              </div>
              <div id="lab-gen-patient-preview">
                ${this.renderSelectedPatientDetails(initialPatient)}
              </div>
            </div>

            <div class="form-section-card">
              <div class="form-section-heading">🔬 Diagnostic Panel &amp; Referral</div>
              <div class="form-grid register-patient-grid">
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="lab-gen-test">Blood / Diagnostic Report Type *</label>
                  <select id="lab-gen-test" class="form-select" required onchange="LabView.onGenerateTestChange()">
                    ${this._genTests.map(t => `<option value="${this.escapeHtml(t.id)}" ${t.id === initialTest.id ? 'selected' : ''}>${this.escapeHtml(t.name)} (${this.escapeHtml(t.code)})</option>`).join('')}
                  </select>
                </div>
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="lab-gen-doctor">Referred By (Doctor)</label>
                  <select id="lab-gen-doctor" class="form-select">
                    <option value="">Direct Lab Walk-In / Self-Requested</option>
                    ${doctors.map(d => `<option value="${this.escapeHtml(d.id)}">${this.escapeHtml(d.name)} (${this.escapeHtml(d.specialization)})</option>`).join('')}
                  </select>
                </div>
              </div>
            </div>

            <div class="form-section-card">
              <div style="display: flex; justify-content: space-between; align-items: center; gap: 0.5rem; flex-wrap: wrap; margin-bottom: 0.65rem;">
                <div class="form-section-heading" id="lab-gen-dept-heading" style="margin-bottom: 0;">🧪 Structured Labsmart Report Parameters (${this.escapeHtml(this.activeEditorTemplate.department)})</div>
                <div style="display: flex; gap: 0.4rem; flex-wrap: wrap;">
                  <button type="button" class="btn btn-secondary btn-sm" onclick="LabView.addEditorRow()">➕ Add Parameter</button>
                  <button type="button" class="btn btn-secondary btn-sm" onclick="LabView.onGenerateTestChange()">↺ Reset Template</button>
                </div>
              </div>
              <div class="labsmart-editor-head">
                <span>Parameter</span>
                <span>Observed Value &amp; Flag</span>
                <span>Unit</span>
                <span>Ref. Interval</span>
                <span></span>
              </div>
              <div id="labsmart-editor-rows" class="labsmart-editor-rows">
                ${this.renderEditorRows(this.activeEditorTemplate.parameters)}
              </div>
              <div style="font-size: 0.72rem; color: var(--slate-500); margin-top: 0.45rem;">
                Tip: Leave blank rows empty (only filled rows appear on the generated report). High (<strong>H</strong>) / Low (<strong>L</strong>) flags, Lipid ratios, and HbA1c eAG auto-calculate.
              </div>
            </div>

            <div class="form-section-card">
              <div class="form-section-heading">🕒 Collection, Interpretation &amp; Signatories</div>
              <div class="form-grid register-patient-grid" style="margin-bottom: 0.75rem;">
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="lab-report-dept">Department</label>
                  <input type="text" id="lab-report-dept" class="form-input" value="${this.escapeHtml(this.activeEditorTemplate.department || '')}">
                </div>
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="lab-report-specimen">Specimen Type</label>
                  <input type="text" id="lab-report-specimen" class="form-input" value="${this.escapeHtml(this.activeEditorTemplate.specimen || '')}">
                </div>
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="lab-report-collected">Sample Collected At</label>
                  <input type="text" id="lab-report-collected" class="form-input" value="${this.escapeHtml(nowStamp)}" placeholder="YYYY-MM-DD HH:MM">
                </div>
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="lab-report-tech">Lab In-Charge (MLT / DMLT)</label>
                  <input type="text" id="lab-report-tech" class="form-input" value="${this.escapeHtml(defaultTech)}">
                </div>
              </div>
              <div class="form-group" style="margin-bottom: 0.75rem;">
                <label class="form-label" for="lab-report-pathologist">Consultant Pathologist (MD Pathology)</label>
                <input type="text" id="lab-report-pathologist" class="form-input" value="Dr. Arthur Vance, MD (Pathology)">
              </div>
              <div class="form-group" style="margin-bottom: 0;">
                <label class="form-label" for="lab-report-interp">Clinical Interpretation</label>
                <textarea id="lab-report-interp" class="form-textarea" rows="2">${this.escapeHtml(this.activeEditorTemplate.interpretation || '')}</textarea>
              </div>
            </div>

            <div class="form-group" style="margin-bottom: 0;">
              <label class="form-label" for="lab-report-file">Attach Source Lab File (PDF, PNG, JPG, TXT • max 5 MB • optional)</label>
              <div class="lab-upload-zone">
                <input type="file" id="lab-report-file" class="form-input" accept=".pdf,.png,.jpg,.jpeg,.txt">
              </div>
            </div>

            <div class="form-group" style="margin-bottom: 0;">
              <label class="form-label" for="lab-report-result">Result Summary (auto-generated from values if left blank)</label>
              <textarea id="lab-report-result" class="form-textarea" rows="2" placeholder="Optional summary shown on dashboards"></textarea>
            </div>

            <div class="form-group" style="margin-bottom: 0;">
              <label class="form-label" for="lab-report-notes">Laboratory Notes / Remarks</label>
              <textarea id="lab-report-notes" class="form-textarea" rows="2" placeholder="Fasting status, sample quality, or flags"></textarea>
            </div>
          </div>
          <div class="modal-footer modal-footer-stacked-mobile">
            <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
            <button type="submit" id="lab-gen-submit-btn" class="btn btn-primary">💾 Generate &amp; Open Report</button>
          </div>
        </form>
      `, { wide: true });
    } catch (err) {
      showToast(`Failed to open report generator: ${err.message}`, 'error');
    }
  },

  async submitGenerateReport(e) {
    e.preventDefault();
    const patientId = document.getElementById('lab-gen-patient')?.value;
    const testId = document.getElementById('lab-gen-test')?.value;
    const doctorId = document.getElementById('lab-gen-doctor')?.value || null;
    const file = document.getElementById('lab-report-file')?.files?.[0] || null;
    const payloadObj = this.collectEditorPayload();

    if (!patientId || !testId) {
      showToast('Please select a registered patient and report type.', 'warning');
      return;
    }
    if (!file && !payloadObj) {
      showToast('Enter at least one report parameter or attach a report file.', 'warning');
      return;
    }
    if (file && file.size > 5 * 1024 * 1024) {
      showToast('Report file must be 5 MB or smaller.', 'warning');
      return;
    }

    const btn = document.getElementById('lab-gen-submit-btn');
    if (btn) {
      btn.disabled = true;
      btn.innerText = 'Generating report...';
    }

    try {
      const today = new Date().toISOString().split('T')[0];
      const orderRes = await api.lab.createOrder({
        patient_id: patientId,
        test_id: testId,
        doctor_id: doctorId,
        scheduled_date: today,
        time_slot: 'Lab Generated Report',
        collection_type: 'walk_in',
        notes: document.getElementById('lab-report-notes')?.value || ''
      });
      const createdOrder = orderRes.data;
      if (!createdOrder?.id) {
        throw new Error('Order could not be created for this report.');
      }

      const formData = new FormData();
      if (file) formData.append('file', file);
      if (payloadObj) formData.append('report_payload', JSON.stringify(payloadObj));
      formData.append('result_value', document.getElementById('lab-report-result')?.value || '');
      formData.append('notes', document.getElementById('lab-report-notes')?.value || '');
      formData.append('sample_collected_at', document.getElementById('lab-report-collected')?.value || '');
      formData.append('pathologist_name', document.getElementById('lab-report-pathologist')?.value || '');
      formData.append('report_interpretation', document.getElementById('lab-report-interp')?.value || '');
      formData.append('mark_completed', 'true');

      const savedRes = await api.lab.uploadReport(createdOrder.id, formData);
      const savedOrder = savedRes.data || createdOrder;
      const idx = this.ordersList.findIndex(o => o.id === savedOrder.id);
      if (idx >= 0) this.ordersList[idx] = savedOrder;
      else this.ordersList.unshift(savedOrder);

      showToast(`Pathology report ${savedOrder.id} generated for ${savedOrder.patient_name}!`, 'success');
      App.closeActiveModal();
      this.currentTab = 'orders';
      await App.navigate('lab');
      this.viewOrderDetails(savedOrder.id);
    } catch (err) {
      showToast(err.message, 'error');
      if (btn) {
        btn.disabled = false;
        btn.innerText = '💾 Generate & Open Report';
      }
    }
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

  activeEditorOrderId: null,
  activeEditorTemplate: null,

  renderEditorRows(params) {
    return (params || []).map((p, idx) => {
      const flag = p.flag || this.computeLabFlag(p.value, p.min, p.max);
      const badgeCls = flag === 'H' ? 'labsmart-flag-h' : flag === 'L' ? 'labsmart-flag-l' : flag === 'N' ? 'labsmart-flag-n' : '';
      return `
        <div class="labsmart-editor-row" data-param-idx="${idx}">
          <input type="text" class="form-input labsmart-in-name" value="${this.escapeHtml(p.name || '')}" placeholder="Parameter name" data-group="${this.escapeHtml(p.group || 'Investigation Results')}" data-min="${p.min ?? ''}" data-max="${p.max ?? ''}">
          <div class="labsmart-val-wrap">
            <input type="text" class="form-input labsmart-in-val" value="${this.escapeHtml(p.value || '')}" placeholder="Observed value" oninput="LabView.onEditorValueInput(${idx})">
            <span class="labsmart-flag ${badgeCls}" id="lab-flag-${idx}">${flag || '—'}</span>
          </div>
          <input type="text" class="form-input labsmart-in-unit" value="${this.escapeHtml(p.unit || '')}" placeholder="Unit">
          <input type="text" class="form-input labsmart-in-ref" value="${this.escapeHtml(p.reference_range || '')}" placeholder="Normal range">
          <button type="button" class="btn btn-secondary btn-sm labsmart-row-del" title="Remove row" onclick="LabView.removeEditorRow(this)">✕</button>
        </div>
      `;
    }).join('');
  },

  onEditorValueInput(changedIdx) {
    const container = document.getElementById('labsmart-editor-rows');
    if (!container) return;
    const rows = Array.from(container.querySelectorAll('.labsmart-editor-row'));
    const readVal = (match) => {
      const row = rows.find(r => (r.querySelector('.labsmart-in-name')?.value || '').toLowerCase().includes(match));
      if (!row) return NaN;
      return Number.parseFloat((row.querySelector('.labsmart-in-val')?.value || '').trim().replace(/,/g, ''));
    };
    const setVal = (match, val) => {
      const row = rows.find(r => (r.querySelector('.labsmart-in-name')?.value || '').toLowerCase().includes(match));
      if (!row) return;
      const input = row.querySelector('.labsmart-in-val');
      if (input) input.value = val;
    };

    const key = this.activeEditorTemplate?.template_key;
    if (key === 'HBA1C') {
      const hba1c = readVal('hba1c');
      if (Number.isFinite(hba1c) && hba1c > 0) {
        setVal('estimated average glucose', String(Math.round(28.7 * hba1c - 46.7)));
      }
    } else if (key === 'LIPID') {
      const tc = readVal('total cholesterol');
      const tg = readVal('triglycerides');
      const hdl = readVal('hdl cholesterol');
      const ldl = readVal('ldl cholesterol');
      if (Number.isFinite(tg) && tg > 0) setVal('vldl', (tg / 5).toFixed(1));
      if (Number.isFinite(tc) && Number.isFinite(hdl)) {
        setVal('non-hdl', (tc - hdl).toFixed(1));
        if (hdl > 0) setVal('total chol / hdl', (tc / hdl).toFixed(2));
      }
      if (Number.isFinite(ldl) && Number.isFinite(hdl) && hdl > 0) {
        setVal('ldl / hdl', (ldl / hdl).toFixed(2));
      }
    }

    rows.forEach((row) => {
      const nameInput = row.querySelector('.labsmart-in-name');
      const valInput = row.querySelector('.labsmart-in-val');
      const flagEl = row.querySelector('.labsmart-flag');
      if (!nameInput || !valInput || !flagEl) return;
      const flag = this.computeLabFlag(valInput.value, nameInput.dataset.min, nameInput.dataset.max);
      flagEl.className = `labsmart-flag ${flag === 'H' ? 'labsmart-flag-h' : flag === 'L' ? 'labsmart-flag-l' : flag === 'N' ? 'labsmart-flag-n' : ''}`;
      flagEl.textContent = flag || '—';
    });
    void changedIdx;
  },

  addEditorRow() {
    const container = document.getElementById('labsmart-editor-rows');
    if (!container) return;
    const idx = container.querySelectorAll('.labsmart-editor-row').length;
    const wrapper = document.createElement('div');
    wrapper.innerHTML = this.renderEditorRows([{ group: 'Additional Parameters', name: '', value: '', unit: '', reference_range: '', min: null, max: null, flag: '' }]).replaceAll('data-param-idx="0"', `data-param-idx="${idx}"`).replaceAll('id="lab-flag-0"', `id="lab-flag-${idx}"`).replaceAll('onEditorValueInput(0)', `onEditorValueInput(${idx})`);
    container.appendChild(wrapper.firstElementChild);
  },

  removeEditorRow(btn) {
    btn.closest('.labsmart-editor-row')?.remove();
  },

  resetEditorTemplate() {
    const order = this.ordersList.find(o => o.id === this.activeEditorOrderId);
    if (!order) return;
    this.activeEditorTemplate = this.getTemplateForOrder(order);
    const container = document.getElementById('labsmart-editor-rows');
    if (container) {
      container.innerHTML = this.renderEditorRows(this.activeEditorTemplate.parameters);
    }
    const interp = document.getElementById('lab-report-interp');
    if (interp) interp.value = this.activeEditorTemplate.interpretation || '';
  },

  collectEditorPayload() {
    const container = document.getElementById('labsmart-editor-rows');
    if (!container) return null;
    const parameters = Array.from(container.querySelectorAll('.labsmart-editor-row'))
      .map(row => {
        const nameEl = row.querySelector('.labsmart-in-name');
        const val = (row.querySelector('.labsmart-in-val')?.value || '').trim();
        const name = (nameEl?.value || '').trim();
        const unit = (row.querySelector('.labsmart-in-unit')?.value || '').trim();
        const reference_range = (row.querySelector('.labsmart-in-ref')?.value || '').trim();
        const min = nameEl?.dataset.min !== '' && nameEl?.dataset.min !== undefined ? Number(nameEl.dataset.min) : null;
        const max = nameEl?.dataset.max !== '' && nameEl?.dataset.max !== undefined ? Number(nameEl.dataset.max) : null;
        const flag = this.computeLabFlag(val, min, max);
        return {
          group: nameEl?.dataset.group || 'Investigation Results',
          name,
          value: val,
          unit,
          reference_range,
          min: Number.isFinite(min) ? min : null,
          max: Number.isFinite(max) ? max : null,
          flag
        };
      })
      .filter(p => p.name && p.value);

    if (!parameters.length) return null;

    const base = this.activeEditorTemplate || {};
    return {
      template_key: base.template_key || 'CUSTOM',
      department: (document.getElementById('lab-report-dept')?.value || base.department || 'PATHOLOGY & DIAGNOSTICS').trim(),
      specimen: (document.getElementById('lab-report-specimen')?.value || base.specimen || 'Blood').trim(),
      collected_at: (document.getElementById('lab-report-collected')?.value || '').trim(),
      reported_at: new Date().toISOString().replace('T', ' ').substring(0, 19),
      technician_name: (document.getElementById('lab-report-tech')?.value || '').trim(),
      pathologist_name: (document.getElementById('lab-report-pathologist')?.value || '').trim(),
      interpretation: (document.getElementById('lab-report-interp')?.value || '').trim(),
      guide: base.guide || null,
      parameters
    };
  },

  openUploadReportModal(orderId) {
    const order = this.ordersList.find(o => o.id === orderId);
    if (!order) return;

    const saved = this.parseReportPayload(order);
    const tpl = this.getTemplateForOrder(order);
    this.activeEditorOrderId = order.id;
    this.activeEditorTemplate = saved
      ? { ...tpl, ...saved, guide: saved.guide || tpl.guide }
      : tpl;

    const paramsToEdit = (saved?.parameters && saved.parameters.length > 0)
      ? saved.parameters
      : tpl.parameters;
    const defaultCollected = order.sample_collected_at || saved?.collected_at || (order.scheduled_date ? `${order.scheduled_date} ${order.time_slot || ''}`.trim() : new Date().toISOString().split('T')[0]);
    const defaultTech = saved?.technician_name || order.report_uploaded_by || api.user?.name || 'Maya Lin, MLT';
    const defaultPath = order.pathologist_name || saved?.pathologist_name || 'Dr. Arthur Vance, MD (Pathology)';
    const defaultInterp = order.report_interpretation || saved?.interpretation || tpl.interpretation || '';

    App.showDynamicModal(`
      <div class="modal-header">
        <div>
          <h3>Upload / Enter Labsmart Pathology Report</h3>
          <p class="modal-subtitle">Order ${this.escapeHtml(order.id)} • Attached to ${this.escapeHtml(order.patient_name)} (${this.escapeHtml(order.patient_id)})</p>
        </div>
        <button class="modal-close-btn" aria-label="Close upload modal" onclick="App.closeActiveModal()">✕</button>
      </div>
      <form class="modal-form" onsubmit="LabView.submitUploadReport(event, '${this.escapeHtml(order.id)}')">
        <div class="modal-body register-patient-body">
          <div class="form-section-card">
            <div class="form-section-heading">👤 Attached Patient &amp; Pathology Order</div>
            <div class="patient-meta-grid" style="font-size: 0.82rem;">
              <div><strong>Patient:</strong> ${this.escapeHtml(order.patient_name)} (${this.escapeHtml(order.patient_id)})</div>
              <div><strong>Test:</strong> ${this.escapeHtml(order.test_name)}</div>
              <div><strong>Referred By:</strong> 🩺 ${this.escapeHtml(order.doctor_name || 'Self-Requested (Patient)')}</div>
              <div><strong>Age / Gender:</strong> ${this.escapeHtml([this.formatAgeFromDob(order.patient_dob), order.patient_gender].filter(Boolean).join(' / ') || 'N/A')}</div>
            </div>
          </div>

          <div class="form-section-card">
            <div style="display: flex; justify-content: space-between; align-items: center; gap: 0.5rem; flex-wrap: wrap; margin-bottom: 0.65rem;">
              <div class="form-section-heading" style="margin-bottom: 0;">🧪 Structured Labsmart Report Parameters (${this.escapeHtml(this.activeEditorTemplate.department)})</div>
              <div style="display: flex; gap: 0.4rem; flex-wrap: wrap;">
                <button type="button" class="btn btn-secondary btn-sm" onclick="LabView.addEditorRow()">➕ Add Parameter</button>
                <button type="button" class="btn btn-secondary btn-sm" onclick="LabView.resetEditorTemplate()">↺ Reset Template</button>
              </div>
            </div>
            <div class="labsmart-editor-head">
              <span>Parameter</span>
              <span>Observed Value &amp; Flag</span>
              <span>Unit</span>
              <span>Ref. Interval</span>
              <span></span>
            </div>
            <div id="labsmart-editor-rows" class="labsmart-editor-rows">
              ${this.renderEditorRows(paramsToEdit)}
            </div>
            <div style="font-size: 0.72rem; color: var(--slate-500); margin-top: 0.45rem;">
              Tip: Leave blank rows empty (only filled rows appear on the printed report). High (<strong>H</strong>) / Low (<strong>L</strong>) flags, Lipid ratios, and HbA1c eAG auto-calculate.
            </div>
          </div>

          <div class="form-section-card">
            <div class="form-section-heading">🕒 Turnaround Time, Interpretation &amp; Signatories</div>
            <div class="form-grid register-patient-grid" style="margin-bottom: 0.75rem;">
              <div class="form-group" style="margin-bottom: 0;">
                <label class="form-label" for="lab-report-dept">Department</label>
                <input type="text" id="lab-report-dept" class="form-input" value="${this.escapeHtml(this.activeEditorTemplate.department || '')}">
              </div>
              <div class="form-group" style="margin-bottom: 0;">
                <label class="form-label" for="lab-report-specimen">Specimen Type</label>
                <input type="text" id="lab-report-specimen" class="form-input" value="${this.escapeHtml(this.activeEditorTemplate.specimen || '')}">
              </div>
              <div class="form-group" style="margin-bottom: 0;">
                <label class="form-label" for="lab-report-collected">Sample Collected At</label>
                <input type="text" id="lab-report-collected" class="form-input" value="${this.escapeHtml(defaultCollected)}" placeholder="YYYY-MM-DD HH:MM">
              </div>
              <div class="form-group" style="margin-bottom: 0;">
                <label class="form-label" for="lab-report-tech">Lab In-Charge (MLT / DMLT)</label>
                <input type="text" id="lab-report-tech" class="form-input" value="${this.escapeHtml(defaultTech)}">
              </div>
            </div>
            <div class="form-group" style="margin-bottom: 0.75rem;">
              <label class="form-label" for="lab-report-pathologist">Consultant Pathologist (MD Pathology)</label>
              <input type="text" id="lab-report-pathologist" class="form-input" value="${this.escapeHtml(defaultPath)}">
            </div>
            <div class="form-group" style="margin-bottom: 0;">
              <label class="form-label" for="lab-report-interp">Clinical Interpretation</label>
              <textarea id="lab-report-interp" class="form-textarea" rows="2" placeholder="Clinical correlation notes, guidelines, or risk interpretation...">${this.escapeHtml(defaultInterp)}</textarea>
            </div>
          </div>

          <div class="form-group" style="margin-bottom: 0;">
            <label class="form-label" for="lab-report-file">Attach Source Lab Report File (PDF, PNG, JPG, TXT • max 5 MB • optional if structured values entered)</label>
            <div class="lab-upload-zone">
              <input type="file" id="lab-report-file" class="form-input" accept=".pdf,.png,.jpg,.jpeg,.txt">
              ${order.report_file_name ? `
                <div style="font-size: 0.75rem; color: var(--slate-600); margin-top: 0.45rem;">
                  Current file: <strong>${this.escapeHtml(order.report_file_name)}</strong> (uploading a new file replaces it)
                </div>
              ` : ''}
            </div>
          </div>

          <div class="form-group" style="margin-bottom: 0;">
            <label class="form-label" for="lab-report-result">Result Summary (auto-generated from values if left blank)</label>
            <textarea id="lab-report-result" class="form-textarea" rows="2" placeholder="Optional short summary shown on dashboard cards">${this.escapeHtml(order.result_value || '')}</textarea>
          </div>

          <div class="form-group" style="margin-bottom: 0;">
            <label class="form-label" for="lab-report-notes">Laboratory Remarks / Preparation Notes</label>
            <textarea id="lab-report-notes" class="form-textarea" rows="2" placeholder="Sample quality, fasting status, or flags">${this.escapeHtml(order.notes || '')}</textarea>
          </div>

          <label style="display: flex; align-items: center; gap: 0.5rem; font-size: 0.825rem; font-weight: 600; color: var(--slate-700); cursor: pointer;">
            <input type="checkbox" id="lab-report-complete" checked style="width: 18px; height: 18px;">
            Mark as <strong>Report Ready</strong> &amp; publish immediately to patient's &amp; doctor's views
          </label>
        </div>
        <div class="modal-footer modal-footer-stacked-mobile">
          <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
          <button type="submit" id="lab-upload-submit-btn" class="btn btn-primary">💾 Save Labsmart Report</button>
        </div>
      </form>
    `, { wide: true });
  },

  async submitUploadReport(e, orderId) {
    e.preventDefault();
    const fileInput = document.getElementById('lab-report-file');
    const file = fileInput?.files?.[0] || null;
    const payloadObj = this.collectEditorPayload();

    if (!file && !payloadObj) {
      showToast('Enter at least one structured pathology parameter or attach a report file', 'warning');
      return;
    }
    if (file && file.size > 5 * 1024 * 1024) {
      showToast('Report file must be 5 MB or smaller', 'warning');
      return;
    }

    const formData = new FormData();
    if (file) formData.append('file', file);
    if (payloadObj) formData.append('report_payload', JSON.stringify(payloadObj));
    formData.append('result_value', document.getElementById('lab-report-result')?.value || '');
    formData.append('notes', document.getElementById('lab-report-notes')?.value || '');
    formData.append('sample_collected_at', document.getElementById('lab-report-collected')?.value || '');
    formData.append('pathologist_name', document.getElementById('lab-report-pathologist')?.value || '');
    formData.append('report_interpretation', document.getElementById('lab-report-interp')?.value || '');
    formData.append('mark_completed', String(document.getElementById('lab-report-complete')?.checked !== false));

    const btn = document.getElementById('lab-upload-submit-btn');
    if (btn) {
      btn.disabled = true;
      btn.innerText = 'Saving report...';
    }

    try {
      await api.lab.uploadReport(orderId, formData);
      showToast('Labsmart pathology report saved and published!', 'success');
      App.closeActiveModal();
      App.navigate('lab');
    } catch (err) {
      showToast(err.message, 'error');
      if (btn) {
        btn.disabled = false;
        btn.innerText = '💾 Save Labsmart Report';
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
