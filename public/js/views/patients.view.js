/**
 * Patients Management View
 */
const PatientsView = {
  patientsList: [],

  async render() {
    let patients = [];
    try {
      const res = await api.patients.getAll();
      patients = res.data || [];
      this.patientsList = patients;
    } catch (err) {
      console.error('Failed to load patients:', err);
    }

    return `
      <div class="patients-page-header">
        <div>
          <h2 class="patients-page-title">Patient Registry & Health Records</h2>
          <p style="font-size: 0.875rem; color: var(--slate-500);">Comprehensive patient demographics, admissions, and longitudinal clinical history</p>
        </div>
        <div class="patients-page-actions" style="display: flex; gap: 0.5rem; flex-wrap: wrap;">
          ${['admin', 'doctor', 'staff'].includes(api.user?.role) ? `
            <button class="btn btn-primary" onclick="App.openModal('registerPatientModal')">
              <span>➕ Register Patient</span>
            </button>
          ` : ''}
          ${['doctor', 'staff'].includes(api.user?.role) ? `
            <button class="btn btn-secondary" onclick="App.openModal('admitPatientModal')">
              <span>🛏️ Admit Patient</span>
            </button>
          ` : ''}
        </div>
      </div>

      <!-- Filter Bar -->
      <div class="filter-bar">
        <div class="search-input-wrapper">
          <span class="search-icon">🔍</span>
          <input type="text" id="patient-search-input" class="search-input" placeholder="Search by name, MRN, phone, email..." oninput="PatientsView.handleFilter()">
        </div>
        <div class="patient-filter-group">
          <select id="patient-status-filter" class="select-filter" onchange="PatientsView.handleFilter()">
            <option value="">All Patient Statuses</option>
            <option value="admitted">Admitted (Inpatient)</option>
            <option value="outpatient">Outpatient</option>
            <option value="discharged">Discharged</option>
          </select>
          <select id="patient-blood-filter" class="select-filter" onchange="PatientsView.handleFilter()">
            <option value="">All Blood Groups</option>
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

      <!-- Patients Data Table (stacks into cards on phones <= 768px) -->
      <div class="content-card patients-card-shell">
        <div class="table-responsive">
          <table class="data-table mobile-card-table" id="patients-table">
            <thead>
              <tr>
                <th>MRN / ID</th>
                <th>Patient Name</th>
                <th>Age / Gender</th>
                <th>Blood Group</th>
                <th>Phone / Email</th>
                <th>Status / Bed</th>
                <th>Insurance</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody id="patients-table-body">
              ${this.renderRows(patients)}
            </tbody>
          </table>
        </div>
      </div>
    `;
  },

  renderRows(list) {
    if (!list || list.length === 0) {
      return `<tr><td colspan="8" style="text-align: center; color: var(--text-muted); padding: 2rem;">No matching patients found</td></tr>`;
    }

    return list.map(p => {
      const birthYear = p.date_of_birth ? new Date(p.date_of_birth).getFullYear() : null;
      const age = birthYear ? (new Date().getFullYear() - birthYear) : '-';

      return `
        <tr>
          <td data-label="MRN / ID" style="font-weight: 700; color: var(--primary);"><span class="cell-value">${p.id}</span></td>
          <td data-label="Patient Name">
            <div class="cell-value">
              <div style="font-weight: 600; color: var(--secondary);">${p.name}</div>
              ${p.emergency_contact_name ? `<div style="font-size: 0.75rem; color: var(--text-muted);">${p.emergency_contact_name}</div>` : ''}
            </div>
          </td>
          <td data-label="Age / Gender"><span class="cell-value">${age} yrs / ${p.gender}</span></td>
          <td data-label="Blood Group">
            <span class="badge badge-info" style="font-weight: 700;">${p.blood_group || 'Unknown'}</span>
          </td>
          <td data-label="Phone / Email">
            <div class="cell-value">
              <div class="cell-wrap-break">${p.phone}</div>
              <div class="cell-wrap-break" style="font-size: 0.75rem; color: var(--text-muted);">${p.email || '-'}</div>
            </div>
          </td>
          <td data-label="Status / Bed">
            <div class="cell-value">
              <span class="badge ${
                p.status === 'admitted' ? 'badge-primary' :
                p.status === 'outpatient' ? 'badge-success' : 'badge-neutral'
              }">${p.status}</span>
              ${p.status === 'admitted' && p.room_number ? `
                <div style="font-size: 0.725rem; color: var(--primary-dark); font-weight: 600; margin-top: 2px;">
                  🛏️ ${p.room_number} (${p.bed_number})
                </div>
              ` : ''}
            </div>
          </td>
          <td data-label="Insurance">
            <div class="cell-value">
              <div class="cell-wrap-break" style="font-size: 0.8rem;">${p.insurance_provider || 'Self-pay'}</div>
              ${p.insurance_policy_number ? `<div class="cell-wrap-break" style="font-size: 0.7rem; color: var(--text-muted);">${p.insurance_policy_number}</div>` : ''}
            </div>
          </td>
          <td data-label="Actions" class="mobile-card-actions-cell">
            <div class="patient-row-actions">
              <button class="btn btn-secondary btn-sm" onclick="PatientsView.viewChart('${p.id}')">
                📋 Chart
              </button>
              ${p.status !== 'admitted' && ['doctor', 'staff'].includes(api.user?.role) ? `
                <button class="btn btn-primary btn-sm" onclick="PatientsView.openAdmitModal('${p.id}', '${p.name}')">
                  Admit
                </button>
              ` : p.status === 'admitted' ? `
                <button class="btn btn-danger btn-sm" onclick="PatientsView.discharge('${p.id}', '${p.name}')">
                  Discharge
                </button>
              ` : ''}
              <button class="btn btn-secondary btn-sm" onclick="PatientsView.openRecordModal('${p.id}', '${p.name}')">
                + Vitals
              </button>
            </div>
          </td>
        </tr>
      `;
    }).join('');
  },

  handleFilter() {
    const search = (document.getElementById('patient-search-input')?.value || '').toLowerCase();
    const status = document.getElementById('patient-status-filter')?.value || '';
    const blood = document.getElementById('patient-blood-filter')?.value || '';

    const filtered = this.patientsList.filter(p => {
      const matchSearch = !search || 
        p.name.toLowerCase().includes(search) || 
        p.id.toLowerCase().includes(search) || 
        p.phone.includes(search) || 
        (p.email && p.email.toLowerCase().includes(search));
      
      const matchStatus = !status || p.status === status;
      const matchBlood = !blood || p.blood_group === blood;

      return matchSearch && matchStatus && matchBlood;
    });

    const tbody = document.getElementById('patients-table-body');
    if (tbody) tbody.innerHTML = this.renderRows(filtered);
  },

  escapeHtml(str) {
    return String(str ?? '').replace(/[&<>"']/g, (ch) => ({
      '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[ch]));
  },

  async viewChart(patientId) {
    try {
      const res = await api.patients.getById(patientId);
      const p = res.data;
      const labOrders = p.lab_orders || [];
      if (window.LabView && labOrders.length) {
        const existingIds = new Set((window.LabView.ordersList || []).map(o => o.id));
        labOrders.forEach(o => { if (!existingIds.has(o.id)) window.LabView.ordersList.push(o); });
      }
      const bedSummary = p.status === 'admitted' && p.room_number
        ? `${this.escapeHtml(p.ward_type || 'Inpatient Ward')} • Room ${this.escapeHtml(p.room_number)} • Bed ${this.escapeHtml(p.bed_number || 'N/A')}`
        : p.status === 'admitted'
          ? 'Admitted (Bed assignment pending)'
          : `${this.escapeHtml((p.status || 'outpatient').toUpperCase())} — Not currently admitted to a bed`;

      const modalHtml = `
        <div class="modal-header">
          <div>
            <h3>Medical Chart: ${this.escapeHtml(p.name)}</h3>
            <span style="font-size: 0.8rem; color: var(--text-muted);">MRN: ${this.escapeHtml(p.id)} • ${this.escapeHtml(p.gender)} • Blood Group: ${this.escapeHtml(p.blood_group || 'N/A')}</span>
          </div>
          <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
        </div>
        <div class="modal-body" style="display: flex; flex-direction: column; gap: 1.15rem;">
          
          <!-- Prominent Admission & Bed Location Banner -->
          <div class="bed-location-banner ${p.status === 'admitted' ? 'is-admitted' : ''}">
            <strong>🛏️ Admission & Bed Location:</strong> ${bedSummary}
          </div>

          <!-- Key Info Highlights -->
          <div class="patient-meta-grid">
            <div><strong>Status:</strong> <span class="badge ${p.status === 'admitted' ? 'badge-primary' : 'badge-neutral'}">${this.escapeHtml(p.status)}</span></div>
            <div><strong>Ward / Bed:</strong> ${p.room_number ? `${this.escapeHtml(p.room_number)} - ${this.escapeHtml(p.bed_number)}` : 'N/A'}</div>
            <div class="cell-wrap-break"><strong>Insurance:</strong> ${this.escapeHtml(p.insurance_provider || 'None')}</div>
            <div class="cell-wrap-break"><strong>Phone:</strong> ${this.escapeHtml(p.phone || 'N/A')}</div>
            <div class="cell-wrap-break"><strong>Email:</strong> ${this.escapeHtml(p.email || 'N/A')}</div>
            <div class="cell-wrap-break"><strong>Policy #:</strong> ${this.escapeHtml(p.insurance_policy_number || 'N/A')}</div>
            <div class="patient-meta-full cell-wrap-break"><strong>Address:</strong> ${this.escapeHtml(p.address || 'Not provided')}</div>
            <div class="patient-meta-full cell-wrap-break"><strong>Known Allergies:</strong> <span style="color: var(--danger); font-weight: 600;">${this.escapeHtml(p.allergies || 'No known allergies')}</span></div>
            <div class="patient-meta-full cell-wrap-break"><strong>Chronic Conditions:</strong> ${this.escapeHtml(p.chronic_conditions || 'None reported')}</div>
          </div>

          <!-- Attached Laboratory & Blood Reports -->
          <div>
            <h4 style="font-size: 0.95rem; font-weight: 700; margin-bottom: 0.65rem; color: var(--secondary);">🧪 Laboratory & Pathology Reports (${labOrders.length})</h4>
            ${labOrders.length === 0 ? `
              <p style="font-size: 0.825rem; color: var(--text-muted);">No laboratory tests or blood reports on file for this patient.</p>
            ` : `
              <div style="display: flex; flex-direction: column; gap: 0.65rem;">
                ${labOrders.map(o => `
                  <div class="chart-lab-card">
                    <div style="display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 0.4rem;">
                      <div>
                        <strong style="color: var(--slate-900);">${this.escapeHtml(o.test_name)}</strong>
                        <span style="font-size: 0.725rem; color: var(--slate-500);"> (${this.escapeHtml(o.id)})</span>
                      </div>
                      <span class="badge ${o.status === 'completed' ? 'badge-success' : o.status === 'in_analysis' ? 'badge-info' : 'badge-warning'}">${o.status === 'completed' ? 'Report Ready' : this.escapeHtml(o.status.replace('_', ' '))}</span>
                    </div>
                    ${o.scheduled_date ? `<div style="font-size: 0.75rem; color: var(--slate-500); margin-top: 2px;">📅 ${this.escapeHtml(o.scheduled_date)}${o.time_slot ? ` • 🕒 ${this.escapeHtml(o.time_slot)}` : ''}</div>` : ''}
                    <div class="cell-wrap-break" style="font-size: 0.8rem; color: var(--slate-700); margin-top: 0.35rem;">
                      <strong>Findings:</strong> ${this.escapeHtml(o.result_value || 'Pending laboratory analysis')}
                    </div>
                    <div style="display: flex; gap: 0.45rem; flex-wrap: wrap; margin-top: 0.5rem;">
                      ${o.report_file_name ? `
                        <button type="button" class="btn btn-primary btn-sm" onclick="LabView.downloadReport('${this.escapeHtml(o.id)}', '${this.escapeHtml(o.report_file_name)}')">⬇️ ${this.escapeHtml(o.report_file_name)}</button>
                      ` : ''}
                      <button type="button" class="btn btn-secondary btn-sm" onclick="LabView.viewOrderDetails('${this.escapeHtml(o.id)}')">📄 Full Report</button>
                    </div>
                  </div>
                `).join('')}
              </div>
            `}
          </div>

          <!-- Clinical Records & Vitals Timeline -->
          <div>
            <h4 style="font-size: 0.95rem; font-weight: 700; margin-bottom: 0.75rem; color: var(--secondary);">Clinical History & Consultations (${p.medical_records?.length || 0})</h4>
            ${!p.medical_records || p.medical_records.length === 0 ? `
              <p style="font-size: 0.825rem; color: var(--text-muted);">No clinical records on file yet.</p>
            ` : `
              <div style="display: flex; flex-direction: column; gap: 0.75rem;">
                ${p.medical_records.map(r => `
                  <div class="clinical-record-item">
                    <div class="clinical-record-header">
                      <span class="badge badge-info">${r.record_type}</span>
                      <span style="font-size: 0.75rem; color: var(--text-muted);">${r.created_at}</span>
                    </div>
                    <div style="font-size: 0.875rem; font-weight: 700; color: var(--secondary);">${r.diagnosis || 'Clinical Assessment'}</div>
                    ${r.symptoms ? `<div style="font-size: 0.8rem; color: var(--text-muted);"><strong>Symptoms:</strong> ${r.symptoms}</div>` : ''}
                    ${r.vitals ? `<div style="font-size: 0.8rem; color: var(--accent-dark); background: var(--accent-light); display: inline-block; padding: 2px 8px; border-radius: 4px; margin: 4px 0;"><strong>Vitals:</strong> ${r.vitals}</div>` : ''}
                    ${r.prescription ? `<div style="font-size: 0.8rem; color: var(--info); margin-top: 4px;"><strong>Rx Prescription:</strong> ${r.prescription}</div>` : ''}
                    ${r.notes ? `<div style="font-size: 0.775rem; color: var(--text-muted); margin-top: 4px;"><em>Notes: ${r.notes}</em></div>` : ''}
                    ${r.doctor_name ? `<div style="font-size: 0.75rem; color: var(--text-subtle); margin-top: 4px;">Attending: ${r.doctor_name}</div>` : ''}
                  </div>
                `).join('')}
              </div>
            `}
          </div>

        </div>
        <div class="modal-footer">
          <button class="btn btn-secondary" onclick="App.closeActiveModal()">Close</button>
        </div>
      `;

      App.showDynamicModal(modalHtml);
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  async openAdmitModal(patientId, patientName) {
    try {
      const res = await api.admin.getBeds({ status: 'available' });
      const availableBeds = res.data || [];

      if (availableBeds.length === 0) {
        showToast('No available hospital beds found. All wards are currently full.', 'warning');
        return;
      }

      const modalHtml = `
        <div class="modal-header">
          <h3>Admit Patient: ${patientName}</h3>
          <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
        </div>
        <form onsubmit="PatientsView.submitAdmit(event, '${patientId}')">
          <div class="modal-body">
            <div class="form-group">
              <label class="form-label">Select Available Bed</label>
              <select id="admit-bed-id" class="form-select" required>
                ${availableBeds.map(b => `
                  <option value="${b.id}">
                    ${b.room_number} - ${b.bed_number} (${b.ward_type} Ward - $${b.daily_rate}/day)
                  </option>
                `).join('')}
              </select>
            </div>
            <div class="form-group">
              <label class="form-label">Admission Reason</label>
              <input type="text" id="admit-reason" class="form-input" placeholder="e.g. Inpatient surgical recovery, Acute observation" required>
            </div>
            <div class="form-group">
              <label class="form-label">Clinical Notes</label>
              <textarea id="admit-notes" class="form-textarea" placeholder="Special patient instructions..."></textarea>
            </div>
          </div>
          <div class="modal-footer">
            <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
            <button type="submit" class="btn btn-primary">Confirm Admission</button>
          </div>
        </form>
      `;

      App.showDynamicModal(modalHtml);
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  async submitAdmit(event, patientId) {
    event.preventDefault();
    const bed_id = document.getElementById('admit-bed-id').value;
    const reason = document.getElementById('admit-reason').value;
    const notes = document.getElementById('admit-notes').value;

    try {
      await api.patients.admit(patientId, { bed_id, reason, notes });
      showToast('Patient successfully admitted to ward!', 'success');
      App.closeActiveModal();
      App.navigate('patients');
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  async discharge(patientId, patientName) {
    if (!confirm(`Are you sure you want to discharge ${patientName}? This will free their bed and conclude active inpatient care.`)) {
      return;
    }

    try {
      await api.patients.discharge(patientId, { notes: 'Discharged in stable condition' });
      showToast(`${patientName} discharged successfully!`, 'success');
      App.navigate('patients');
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  openRecordModal(patientId, patientName) {
    const modalHtml = `
      <div class="modal-header">
        <h3>Add Clinical Vitals / Notes for ${patientName}</h3>
        <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
      </div>
      <form onsubmit="PatientsView.submitRecord(event, '${patientId}')">
        <div class="modal-body">
          <div class="form-grid">
            <div class="form-group">
              <label class="form-label">Record Type</label>
              <select id="record-type" class="form-select">
                <option value="vitals">Vital Signs Assessment</option>
                <option value="consultation">Consultation Note</option>
                <option value="diagnosis">Diagnosis</option>
                <option value="prescription">Prescription</option>
              </select>
            </div>
            <div class="form-group">
              <label class="form-label">Blood Pressure (BP)</label>
              <input type="text" id="vital-bp" class="form-input" placeholder="e.g. 120/80 mmHg">
            </div>
            <div class="form-group">
              <label class="form-label">Heart Rate (Pulse)</label>
              <input type="text" id="vital-hr" class="form-input" placeholder="e.g. 74 bpm">
            </div>
            <div class="form-group">
              <label class="form-label">Oxygen Saturation (SpO2)</label>
              <input type="text" id="vital-spo2" class="form-input" placeholder="e.g. 98%">
            </div>
          </div>
          <div class="form-group">
            <label class="form-label">Primary Diagnosis / Clinical Findings</label>
            <input type="text" id="record-diagnosis" class="form-input" placeholder="e.g. Acute Bronchitis" required>
          </div>
          <div class="form-group">
            <label class="form-label">Prescription (Rx)</label>
            <input type="text" id="record-prescription" class="form-input" placeholder="e.g. Azithromycin 250mg once daily">
          </div>
          <div class="form-group">
            <label class="form-label">Clinical Observations & Notes</label>
            <textarea id="record-notes" class="form-textarea" placeholder="Detailed notes..."></textarea>
          </div>
        </div>
        <div class="modal-footer">
          <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
          <button type="submit" class="btn btn-primary">Save to Medical Chart</button>
        </div>
      </form>
    `;

    App.showDynamicModal(modalHtml);
  },

  async submitRecord(event, patientId) {
    event.preventDefault();
    const record_type = document.getElementById('record-type').value;
    const diagnosis = document.getElementById('record-diagnosis').value;
    const prescription = document.getElementById('record-prescription').value;
    const notes = document.getElementById('record-notes').value;
    const bp = document.getElementById('vital-bp').value;
    const hr = document.getElementById('vital-hr').value;
    const spo2 = document.getElementById('vital-spo2').value;

    const vitals = {};
    if (bp) vitals.bp = bp;
    if (hr) vitals.hr = hr;
    if (spo2) vitals.spo2 = spo2;

    try {
      await api.patients.addMedicalRecord(patientId, {
        record_type,
        diagnosis,
        prescription,
        notes,
        vitals: Object.keys(vitals).length ? vitals : null
      });
      showToast('Clinical record saved to chart!', 'success');
      App.closeActiveModal();
    } catch (err) {
      showToast(err.message, 'error');
    }
  }
};

window.PatientsView = PatientsView;

