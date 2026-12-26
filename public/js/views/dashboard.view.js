/**
 * Hospital Dashboard View - Role-Aware Clinical & Operational Portal
 * Shows signed-in user name & role, doctor patient/bed/lab workspace with Mark Visited,
 * patient appointments & lab reports, accountant financials, and admin overview.
 */
const DashboardView = {
  escapeHtml(str) {
    return String(str ?? '').replace(/[&<>"']/g, (ch) => ({
      '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[ch]));
  },

  roleMeta(role) {
    const map = {
      admin: { icon: '👑', label: 'ADMIN', title: 'Hospital Clinical Intelligence' },
      doctor: { icon: '🩺', label: 'DOCTOR', title: 'Attending Physician Workspace' },
      patient: { icon: '👤', label: 'PATIENT', title: 'Personal Patient Health Portal' },
      accountant: { icon: '💳', label: 'ACCOUNTANT', title: 'Accounts & Revenue Portal' },
      staff: { icon: '📋', label: 'STAFF', title: 'Clinical Staff & Triage Console' },
      lab_staff: { icon: '🧪', label: 'LAB STAFF', title: 'Laboratory & Pathology Portal' },
      pharmacist: { icon: '💊', label: 'PHARMACIST', title: 'Pharmacy & Dispensary Portal' }
    };
    return map[role] || { icon: '👤', label: String(role || 'USER').toUpperCase(), title: 'Hospital Portal' };
  },

  formatBedBadge(patient) {
    if (!patient) return '<span class="badge badge-neutral">Outpatient</span>';
    if (patient.status === 'admitted' && patient.room_number) {
      return `
        <div class="bed-location-pill is-admitted">
          🛏️ ${this.escapeHtml(patient.ward_type || 'Inpatient')} • Room ${this.escapeHtml(patient.room_number)} • Bed ${this.escapeHtml(patient.bed_number || '-')}
        </div>
      `;
    }
    if (patient.status === 'admitted') {
      return '<span class="badge badge-warning">🛏️ Admitted (Bed Pending)</span>';
    }
    if (patient.status === 'discharged') {
      return '<span class="badge badge-neutral">Discharged</span>';
    }
    return '<span class="badge badge-success">Outpatient</span>';
  },

  formatLatestLab(orders) {
    if (!orders || orders.length === 0) {
      return '<span style="font-size: 0.75rem; color: var(--slate-400); font-style: italic;">No lab reports yet</span>';
    }
    return `
      <div style="display: flex; flex-direction: column; gap: 0.45rem; align-items: flex-start; width: 100%;">
        ${orders.map(o => {
          const ready = o.status === 'completed';
          const badgeClass = ready ? 'badge-success' : o.status === 'in_analysis' ? 'badge-info' : 'badge-warning';
          const statusText = ready ? 'Report Ready' : String(o.status || 'ordered').replace('_', ' ');
          return `
            <div style="background: #f8fafc; border: 1px solid var(--slate-200); border-radius: 8px; padding: 0.45rem 0.6rem; width: 100%; text-align: left;">
              <div style="display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 0.3rem;">
                <span style="font-size: 0.76rem; font-weight: 700; color: var(--slate-800);">${this.escapeHtml(o.test_name)}</span>
                <span class="badge ${badgeClass}" style="font-size: 0.64rem;">${this.escapeHtml(statusText)}</span>
              </div>
              ${o.result_value ? `<div class="cell-wrap-break" style="font-size: 0.72rem; color: var(--slate-600); margin-top: 2px;">${this.escapeHtml(o.result_value)}</div>` : ''}
              <div style="display: flex; gap: 0.35rem; flex-wrap: wrap; margin-top: 0.3rem;">
                <button type="button" class="btn btn-secondary btn-sm" style="font-size: 0.68rem; padding: 0.2rem 0.45rem; min-height: 28px;" onclick="LabView.viewOrderDetails('${this.escapeHtml(o.id)}')">
                  📄 View Report
                </button>
                ${o.report_file_name ? `
                  <button type="button" class="lab-file-badge" style="margin-top: 0; font-size: 0.66rem;" onclick="LabView.downloadReport('${this.escapeHtml(o.id)}', '${this.escapeHtml(o.report_file_name)}')">
                    ⬇️ ${this.escapeHtml(o.report_file_name)}
                  </button>
                ` : ''}
              </div>
            </div>
          `;
        }).join('')}
      </div>
    `;
  },

  async markVisited(appointmentId, patientName) {
    try {
      await api.appointments.updateStatus(appointmentId, {
        status: 'completed',
        notes: 'Appointment marked attended by attending physician'
      });
      showToast(`Marked ${patientName || 'patient'} as Attended!`, 'success');
      App.navigate('dashboard');
    } catch (err) {
      showToast(err.message || 'Failed to mark appointment attended', 'error');
    }
  },

  _examMedicines: [],

  renderExamMedicineRowHtml(idx) {
    const meds = this._examMedicines || [];
    return `
      <div class="doctor-rx-row" data-rx-idx="${idx}">
        <select class="form-select doc-rx-med">
          <option value="">-- Choose Medicine --</option>
          ${meds.map(m => `<option value="${this.escapeHtml(m.id)}">${this.escapeHtml(m.name)} (${this.escapeHtml(m.dosage_form || 'Tab')} • Stock: ${m.stock_quantity})</option>`).join('')}
        </select>
        <input type="text" class="form-input doc-rx-dose" placeholder="Dose (e.g. 500mg)">
        <select class="form-select doc-rx-freq">
          <option value="Once daily (Morning)">Once daily (Morning)</option>
          <option value="Once daily (Night)">Once daily (Night)</option>
          <option value="Twice daily with meals" selected>Twice daily with meals</option>
          <option value="Three times daily">Three times daily</option>
          <option value="Every 6 hours as needed">Every 6 hours (SOS)</option>
          <option value="Every 8 hours">Every 8 hours</option>
        </select>
        <input type="number" class="form-input doc-rx-days" min="1" max="180" value="7" title="Duration in days">
        <input type="number" class="form-input doc-rx-qty" min="1" max="360" value="14" title="Total quantity">
        <button type="button" class="btn btn-secondary btn-sm labsmart-row-del" onclick="DashboardView.removeExamMedicineRow(this)" title="Remove medicine">✕</button>
      </div>
    `;
  },

  addExamMedicineRow() {
    const container = document.getElementById('doc-exam-rx-rows');
    if (!container) return;
    const idx = container.querySelectorAll('.doctor-rx-row').length;
    const wrap = document.createElement('div');
    wrap.innerHTML = this.renderExamMedicineRowHtml(idx);
    container.appendChild(wrap.firstElementChild);
  },

  removeExamMedicineRow(btn) {
    btn.closest('.doctor-rx-row')?.remove();
  },

  async openDoctorExamModal(patientId, appointmentId = null) {
    try {
      const [patRes, medRes, labRes] = await Promise.all([
        api.patients.getById(patientId),
        api.pharmacy.getAllMedicines(),
        api.lab.getAllOrders({ patient_id: patientId })
      ]);
      const patient = patRes.data;
      if (!patient) {
        showToast('Patient record not found.', 'error');
        return;
      }
      this._examMedicines = medRes.data || [];
      const patLabs = labRes.data || patient.lab_orders || [];
      if (window.LabView && patLabs.length) {
        const map = new Map((window.LabView.ordersList || []).map(o => [o.id, o]));
        patLabs.forEach(o => map.set(o.id, o));
        window.LabView.ordersList = Array.from(map.values());
      }
      const ageLabel = window.LabView?.formatAgeFromDob ? window.LabView.formatAgeFromDob(patient.date_of_birth) : '';
      const ageSex = [ageLabel, patient.gender].filter(Boolean).join(' / ') || 'N/A';

      App.showDynamicModal(`
        <div class="modal-header">
          <div>
            <h3>🩺 Examine Patient &amp; Create Medical Report</h3>
            <p class="modal-subtitle">Define disease/diagnosis, prescribe medicines &amp; doses, review test reports, and generate printable patient report</p>
          </div>
          <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
        </div>
        <form class="modal-form" onsubmit="DashboardView.submitDoctorExam(event, '${this.escapeHtml(patient.id)}', ${appointmentId ? `'${this.escapeHtml(appointmentId)}'` : 'null'})">
          <div class="modal-body register-patient-body">
            <div class="form-section-card">
              <div class="form-section-heading">👤 Registered Patient Details</div>
              <div class="patient-meta-grid" style="font-size: 0.82rem;">
                <div><strong>Patient Name:</strong><br>${this.escapeHtml(patient.name)}</div>
                <div><strong>Unique ID:</strong><br><span class="unique-id-pill">${this.escapeHtml(patient.id)}</span></div>
                <div><strong>Age / Gender:</strong><br>${this.escapeHtml(ageSex)}</div>
                <div><strong>Blood Group:</strong><br>${this.escapeHtml(patient.blood_group || 'N/A')}</div>
                <div class="cell-wrap-break"><strong>Allergies:</strong><br><span style="color: var(--danger); font-weight: 700;">${this.escapeHtml(patient.allergies || 'None known')}</span></div>
                <div><strong>Ward / Bed:</strong><br>${patient.room_number ? `${this.escapeHtml(patient.ward_type || 'Ward')} • ${this.escapeHtml(patient.room_number)} / ${this.escapeHtml(patient.bed_number || '')}` : 'Outpatient'}</div>
              </div>
            </div>

            <div class="form-section-card">
              <div class="form-section-heading">📋 Disease / Diagnosis &amp; Vitals</div>
              <div class="form-group">
                <label class="form-label" for="doc-exam-diagnosis">Disease / Primary Diagnosis *</label>
                <input type="text" id="doc-exam-diagnosis" class="form-input" placeholder="e.g. Viral Fever, Type-2 Diabetes Mellitus, Acute Bronchitis" required>
              </div>
              <div class="form-group">
                <label class="form-label" for="doc-exam-symptoms">Chief Complaints / Symptoms</label>
                <input type="text" id="doc-exam-symptoms" class="form-input" placeholder="e.g. Fever for 3 days, dry cough, body ache">
              </div>
              <div class="form-grid register-patient-grid" style="margin-bottom: 0.7rem;">
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="doc-exam-bp">Blood Pressure (BP)</label>
                  <input type="text" id="doc-exam-bp" class="form-input" placeholder="e.g. 120/80 mmHg">
                </div>
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="doc-exam-hr">Heart Rate (HR)</label>
                  <input type="text" id="doc-exam-hr" class="form-input" placeholder="e.g. 78 bpm">
                </div>
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="doc-exam-temp">Temperature</label>
                  <input type="text" id="doc-exam-temp" class="form-input" placeholder="e.g. 98.6 F">
                </div>
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="doc-exam-spo2">SpO2</label>
                  <input type="text" id="doc-exam-spo2" class="form-input" placeholder="e.g. 98%">
                </div>
              </div>
              <div class="form-group" style="margin-bottom: 0;">
                <label class="form-label" for="doc-exam-notes">Clinical Notes / Advice / Follow-up</label>
                <textarea id="doc-exam-notes" class="form-textarea" rows="2" placeholder="Rest, hydration, dietary advice, next follow-up date..."></textarea>
              </div>
            </div>

            <div class="form-section-card">
              <div style="display: flex; justify-content: space-between; align-items: center; gap: 0.5rem; flex-wrap: wrap; margin-bottom: 0.65rem;">
                <div class="form-section-heading" style="margin-bottom: 0;">💊 Prescribed Medicines &amp; Dosages</div>
                <button type="button" class="btn btn-secondary btn-sm" onclick="DashboardView.addExamMedicineRow()">➕ Add Medicine</button>
              </div>
              <div class="doctor-rx-head">
                <span>Medicine Name</span>
                <span>Dose</span>
                <span>Frequency</span>
                <span>Days</span>
                <span>Qty</span>
                <span></span>
              </div>
              <div id="doc-exam-rx-rows" class="pharm-bill-lines">
                ${this.renderExamMedicineRowHtml(0)}
              </div>
              <div style="font-size: 0.72rem; color: var(--slate-500); margin-top: 0.45rem;">
                Medicines saved here are also sent automatically to the <strong>Pharmacist Prescriptions Queue</strong> for dispensing &amp; billing.
              </div>
            </div>

            <div class="form-section-card">
              <div class="form-section-heading">🧪 Attached Lab / Test Reports (${patLabs.length})</div>
              ${patLabs.length === 0 ? `
                <div style="font-size: 0.8rem; color: var(--slate-500);">No lab reports recorded yet for this patient.</div>
              ` : this.formatLatestLab(patLabs)}
            </div>

            ${appointmentId ? `
              <label style="display: flex; align-items: center; gap: 0.5rem; font-size: 0.83rem; font-weight: 600; color: var(--slate-700); cursor: pointer;">
                <input type="checkbox" id="doc-exam-mark-attended" checked style="width: 18px; height: 18px;">
                Mark Appointment <strong>${this.escapeHtml(appointmentId)}</strong> as <strong>Attended / Completed</strong>
              </label>
            ` : ''}
          </div>
          <div class="modal-footer modal-footer-stacked-mobile">
            <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
            <button type="submit" id="doc-exam-submit-btn" class="btn btn-primary">💾 Save &amp; Open Patient Report</button>
          </div>
        </form>
      `, { wide: true });
    } catch (err) {
      showToast(`Failed to open examination form: ${err.message}`, 'error');
    }
  },

  async submitDoctorExam(e, patientId, appointmentId) {
    e.preventDefault();
    const diagnosis = (document.getElementById('doc-exam-diagnosis')?.value || '').trim();
    const symptoms = (document.getElementById('doc-exam-symptoms')?.value || '').trim();
    const notes = (document.getElementById('doc-exam-notes')?.value || '').trim();
    if (!diagnosis) {
      showToast('Disease / primary diagnosis is required.', 'warning');
      return;
    }

    const vitals = {};
    const bp = (document.getElementById('doc-exam-bp')?.value || '').trim();
    const hr = (document.getElementById('doc-exam-hr')?.value || '').trim();
    const temp = (document.getElementById('doc-exam-temp')?.value || '').trim();
    const spo2 = (document.getElementById('doc-exam-spo2')?.value || '').trim();
    if (bp) vitals.bp = bp;
    if (hr) vitals.hr = hr;
    if (temp) vitals.temp = temp;
    if (spo2) vitals.spo2 = spo2;

    const rxItems = Array.from(document.querySelectorAll('#doc-exam-rx-rows .doctor-rx-row'))
      .map(row => {
        const medId = row.querySelector('.doc-rx-med')?.value || '';
        if (!medId) return null;
        const med = this._examMedicines.find(m => m.id === medId);
        const dosage = (row.querySelector('.doc-rx-dose')?.value || '').trim() || '1 tablet';
        const frequency = row.querySelector('.doc-rx-freq')?.value || 'Twice daily with meals';
        const duration_days = Math.max(1, parseInt(row.querySelector('.doc-rx-days')?.value || '7', 10) || 7);
        const quantity = Math.max(1, parseInt(row.querySelector('.doc-rx-qty')?.value || '14', 10) || 14);
        return {
          medicine_id: medId,
          medicine_name: med?.name || medId,
          dosage,
          frequency,
          duration_days,
          quantity
        };
      })
      .filter(Boolean);

    const prescriptionSummary = rxItems
      .map(i => `${i.medicine_name} — ${i.dosage}, ${i.frequency}, ${i.duration_days} days (Qty: ${i.quantity})`)
      .join('; ');

    const btn = document.getElementById('doc-exam-submit-btn');
    if (btn) {
      btn.disabled = true;
      btn.innerText = 'Saving report...';
    }

    try {
      if (rxItems.length > 0) {
        await api.pharmacy.createPrescription({
          patient_id: patientId,
          appointment_id: appointmentId || null,
          diagnosis,
          items: rxItems
        });
      }

      await api.patients.addMedicalRecord(patientId, {
        appointment_id: appointmentId || null,
        record_type: 'consultation',
        diagnosis,
        symptoms,
        prescription: prescriptionSummary,
        vitals: Object.keys(vitals).length ? vitals : null,
        notes
      });

      const markChecked = document.getElementById('doc-exam-mark-attended')?.checked;
      if (appointmentId && markChecked) {
        await api.appointments.updateStatus(appointmentId, {
          status: 'completed',
          notes: `Examined: ${diagnosis}`,
          prescription_notes: prescriptionSummary
        });
      }

      showToast('Examination, medicines & patient report saved!', 'success');
      App.closeActiveModal();
      await App.navigate('dashboard');
      this.viewPatientMedicalReport(patientId, appointmentId);
    } catch (err) {
      showToast(err.message || 'Failed to save patient report', 'error');
      if (btn) {
        btn.disabled = false;
        btn.innerText = '💾 Save & Open Patient Report';
      }
    }
  },

  parseVitals(raw) {
    if (!raw) return {};
    if (typeof raw === 'object') return raw;
    try {
      const parsed = JSON.parse(raw);
      return parsed && typeof parsed === 'object' ? parsed : {};
    } catch {
      return {};
    }
  },

  async viewPatientMedicalReport(patientId, appointmentId = null) {
    try {
      const [patRes, rxRes, labRes] = await Promise.all([
        api.patients.getById(patientId),
        api.pharmacy.getAllPrescriptions({ patient_id: patientId }).catch(() => ({ data: [] })),
        api.lab.getAllOrders({ patient_id: patientId }).catch(() => ({ data: [] }))
      ]);
      const patient = patRes.data;
      if (!patient) {
        showToast('Patient record not found.', 'error');
        return;
      }

      const records = Array.isArray(patient.medical_records) ? patient.medical_records : [];
      const labOrders = labRes.data || patient.lab_orders || [];
      const prescriptions = rxRes.data || [];
      if (window.LabView && labOrders.length) {
        const map = new Map((window.LabView.ordersList || []).map(o => [o.id, o]));
        labOrders.forEach(o => map.set(o.id, o));
        window.LabView.ordersList = Array.from(map.values());
      }

      const consultRecords = records.filter(r => r.record_type !== 'lab_result');
      const primaryRecord = (appointmentId && consultRecords.find(r => r.appointment_id === appointmentId)) || consultRecords[0] || null;
      const vitals = this.parseVitals(primaryRecord?.vitals);
      const ageLabel = window.LabView?.formatAgeFromDob ? window.LabView.formatAgeFromDob(patient.date_of_birth) : '';
      const ageSex = [ageLabel, patient.gender].filter(Boolean).join(' / ') || 'N/A';
      const doctorLabel = primaryRecord?.doctor_name || prescriptions[0]?.doctor_name || api.user?.name || 'Attending Physician';
      const reportDate = new Date().toISOString().replace('T', ' ').substring(0, 16);
      const allRxItems = [];
      prescriptions.forEach(rx => {
        (rx.items || []).forEach(it => {
          allRxItems.push({ ...it, rx_id: rx.id, rx_status: rx.status, rx_diagnosis: rx.diagnosis, rx_date: (rx.created_at || '').split(' ')[0] });
        });
      });
      const qrSvg = window.LabView?.buildVerifyQrSvg ? window.LabView.buildVerifyQrSvg(`${patient.id}|${appointmentId || 'REPORT'}|${reportDate}`) : '';

      App.showDynamicModal(`
        <div class="modal-header no-print">
          <div>
            <h3>📄 Complete Patient Medical Report</h3>
            <p class="modal-subtitle">${this.escapeHtml(patient.name)} (${this.escapeHtml(patient.id)}) • Details, Disease, Test Reports &amp; Medicines</p>
          </div>
          <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
        </div>
        <div class="modal-body">
          <div class="printable-patient-report labsmart-report">
            <!-- Letterhead -->
            <div class="labsmart-letterhead">
              <div>
                <div class="labsmart-brand">🏥 METROPOLITAN GENERAL HOSPITAL</div>
                <div class="labsmart-subbrand">CLINICAL CONSULTATION &amp; COMPLETE PATIENT MEDICAL REPORT</div>
                <div class="labsmart-address">742 Healthcare Boulevard, Metro City • 24×7 Clinical Services • Hotline: (555) 911-0000</div>
              </div>
              <div class="labsmart-status-block">
                <span class="badge ${patient.status === 'admitted' ? 'badge-primary' : 'badge-success'}" style="font-size: 0.72rem; padding: 0.28rem 0.65rem;">
                  ${this.escapeHtml(String(patient.status || 'outpatient').toUpperCase())}
                </span>
                <div class="labsmart-ref-code">${this.escapeHtml(patient.id)}</div>
              </div>
            </div>

            <!-- Patient Details -->
            <div class="labsmart-meta-grid">
              <div class="labsmart-meta-col">
                <div class="labsmart-meta-row"><span>Patient Name</span><strong>${this.escapeHtml(patient.name)}</strong></div>
                <div class="labsmart-meta-row"><span>Patient ID</span><strong>${this.escapeHtml(patient.id)}</strong></div>
                <div class="labsmart-meta-row"><span>Age / Gender</span><strong>${this.escapeHtml(ageSex)}</strong></div>
                <div class="labsmart-meta-row"><span>Blood Group</span><strong>${this.escapeHtml(patient.blood_group || 'N/A')}</strong></div>
                <div class="labsmart-meta-row"><span>Phone / Email</span><strong>${this.escapeHtml([patient.phone, patient.email].filter(Boolean).join(' • ') || 'N/A')}</strong></div>
              </div>
              <div class="labsmart-meta-col">
                <div class="labsmart-meta-row"><span>Attending Doctor</span><strong>${this.escapeHtml(doctorLabel)}</strong></div>
                <div class="labsmart-meta-row"><span>Visit / Appt ID</span><strong>${this.escapeHtml(appointmentId || primaryRecord?.appointment_id || 'Walk-In / Inpatient')}</strong></div>
                <div class="labsmart-meta-row"><span>Ward / Bed</span><strong>${patient.room_number ? `${this.escapeHtml(patient.ward_type || 'Ward')} • ${this.escapeHtml(patient.room_number)} / ${this.escapeHtml(patient.bed_number || '')}` : 'Not Admitted'}</strong></div>
                <div class="labsmart-meta-row"><span>Allergies</span><strong style="color: #b91c1c;">${this.escapeHtml(patient.allergies || 'None known')}</strong></div>
                <div class="labsmart-meta-row"><span>Report Generated</span><strong>${this.escapeHtml(reportDate)}</strong></div>
              </div>
            </div>

            <!-- Disease / Diagnosis & Vitals -->
            <div class="labsmart-dept-banner">
              <div class="labsmart-dept-name">DIAGNOSIS &amp; CLINICAL FINDINGS</div>
              <div class="labsmart-panel-title">${this.escapeHtml(primaryRecord?.diagnosis || prescriptions[0]?.diagnosis || 'No disease recorded yet')}</div>
            </div>

            ${primaryRecord ? `
              <div class="doctor-report-vitals">
                ${primaryRecord.symptoms ? `<div style="grid-column: 1 / -1;"><strong>Symptoms:</strong> ${this.escapeHtml(primaryRecord.symptoms)}</div>` : ''}
                ${vitals.bp ? `<div class="doctor-vital-chip"><span>BP</span><strong>${this.escapeHtml(vitals.bp)}</strong></div>` : ''}
                ${vitals.hr ? `<div class="doctor-vital-chip"><span>Heart Rate</span><strong>${this.escapeHtml(vitals.hr)}</strong></div>` : ''}
                ${vitals.temp ? `<div class="doctor-vital-chip"><span>Temp</span><strong>${this.escapeHtml(vitals.temp)}</strong></div>` : ''}
                ${vitals.spo2 ? `<div class="doctor-vital-chip"><span>SpO2</span><strong>${this.escapeHtml(vitals.spo2)}</strong></div>` : ''}
                ${primaryRecord.notes ? `<div style="grid-column: 1 / -1; margin-top: 0.2rem;"><strong>Advice / Clinical Notes:</strong> ${this.escapeHtml(primaryRecord.notes)}</div>` : ''}
              </div>
            ` : `
              <p style="font-size: 0.82rem; color: #64748b; margin-bottom: 0.9rem;">No doctor examination recorded yet. Click "Examine / Add Disease &amp; Rx" below to record diagnosis and medicines.</p>
            `}

            <!-- Prescribed Medicines & Dosages -->
            <div class="labsmart-dept-banner" style="margin-top: 1rem;">
              <div class="labsmart-dept-name">PRESCRIBED MEDICINES &amp; DOSAGES</div>
              <div class="labsmart-panel-title">${allRxItems.length} medicine(s)</div>
            </div>

            ${allRxItems.length > 0 ? `
              <div class="table-responsive" style="margin-bottom: 0.9rem;">
                <table class="labsmart-table">
                  <thead>
                    <tr>
                      <th>Medicine Name</th>
                      <th style="width: 15%;">Dose</th>
                      <th style="width: 24%;">Frequency</th>
                      <th style="width: 12%;">Duration</th>
                      <th style="width: 9%;">Qty</th>
                      <th style="width: 12%;">Rx Status</th>
                    </tr>
                  </thead>
                  <tbody>
                    ${allRxItems.map(item => `
                      <tr>
                        <td>
                          <strong>${this.escapeHtml(item.medicine_name)}</strong>
                          <div style="font-size: 0.69rem; color: #64748b;">${this.escapeHtml(item.rx_id)} ${item.rx_date ? `• ${this.escapeHtml(item.rx_date)}` : ''}</div>
                        </td>
                        <td>${this.escapeHtml(item.dosage || '—')}</td>
                        <td>${this.escapeHtml(item.frequency || '—')}</td>
                        <td>${this.escapeHtml(String(item.duration_days || '—'))} days</td>
                        <td><strong>${this.escapeHtml(String(item.quantity || '—'))}</strong></td>
                        <td><span class="badge ${item.rx_status === 'dispensed' ? 'badge-success' : 'badge-warning'}" style="font-size: 0.65rem;">${this.escapeHtml(item.rx_status || 'pending')}</span></td>
                      </tr>
                    `).join('')}
                  </tbody>
                </table>
              </div>
            ` : primaryRecord?.prescription ? `
              <div class="labsmart-summary-note"><strong>Medicines &amp; Doses:</strong> ${this.escapeHtml(primaryRecord.prescription)}</div>
            ` : `
              <p style="font-size: 0.82rem; color: #64748b; margin-bottom: 0.9rem;">No medicines prescribed yet.</p>
            `}

            <!-- Diagnostic / Lab Test Reports -->
            <div class="labsmart-dept-banner" style="margin-top: 1rem;">
              <div class="labsmart-dept-name">DIAGNOSTIC &amp; BLOOD TEST REPORTS</div>
              <div class="labsmart-panel-title">${labOrders.length} report(s)</div>
            </div>

            ${labOrders.length > 0 ? `
              <div class="table-responsive" style="margin-bottom: 0.9rem;">
                <table class="labsmart-table">
                  <thead>
                    <tr>
                      <th style="width: 28%;">Test Report Name</th>
                      <th style="width: 14%;">Status</th>
                      <th style="width: 16%;">Date</th>
                      <th>Observed Results / Findings</th>
                      <th class="no-print" style="width: 10%;">View</th>
                    </tr>
                  </thead>
                  <tbody>
                    ${labOrders.map(o => `
                      <tr>
                        <td>
                          <strong>${this.escapeHtml(o.test_name)}</strong>
                          <div style="font-size: 0.69rem; color: #64748b;">${this.escapeHtml(o.id)}</div>
                        </td>
                        <td><span class="badge ${o.status === 'completed' ? 'badge-success' : 'badge-warning'}" style="font-size: 0.65rem;">${o.status === 'completed' ? 'Ready' : this.escapeHtml(o.status)}</span></td>
                        <td>${this.escapeHtml(o.scheduled_date || (o.ordered_at || '').split(' ')[0] || '—')}</td>
                        <td class="cell-wrap-break" style="font-size: 0.78rem;">${this.escapeHtml(o.result_value || 'Pending laboratory result')}</td>
                        <td class="no-print">
                          <button type="button" class="btn btn-secondary btn-sm" style="padding: 0.22rem 0.45rem; font-size: 0.7rem;" onclick="LabView.viewOrderDetails('${this.escapeHtml(o.id)}')">📄 Open</button>
                        </td>
                      </tr>
                    `).join('')}
                  </tbody>
                </table>
              </div>
            ` : `
              <p style="font-size: 0.82rem; color: #64748b; margin-bottom: 0.9rem;">No blood or diagnostic test reports on file yet.</p>
            `}

            <!-- Signatures -->
            <div class="labsmart-sign-grid">
              <div class="labsmart-sign-box">
                <div class="labsmart-sign-line"></div>
                <div class="labsmart-sign-name">${this.escapeHtml(patient.name)}</div>
                <div class="labsmart-sign-role">Patient / Attendant Acknowledgement</div>
              </div>
              <div class="labsmart-qr-box">
                ${qrSvg}
                <div class="labsmart-qr-caption">${this.escapeHtml(patient.id)}</div>
              </div>
              <div class="labsmart-sign-box">
                <div class="labsmart-sign-line"></div>
                <div class="labsmart-sign-name">${this.escapeHtml(doctorLabel)}</div>
                <div class="labsmart-sign-role">Attending Physician Signature</div>
              </div>
            </div>
            <div class="labsmart-end-mark">*** End of Complete Patient Medical Report ***</div>
          </div>
        </div>
        <div class="modal-footer modal-footer-stacked-mobile no-print">
          <button class="btn btn-secondary" onclick="App.closeActiveModal()">Close</button>
          ${['admin', 'doctor'].includes(api.user?.role) ? `
            <button class="btn btn-secondary" onclick="App.closeActiveModal(); DashboardView.openDoctorExamModal('${this.escapeHtml(patient.id)}', ${appointmentId ? `'${this.escapeHtml(appointmentId)}'` : 'null'})">
              🩺 Add Exam / Medicine
            </button>
          ` : ''}
          <button class="btn btn-primary" onclick="window.print()">🖨️ Print / Save Patient Report PDF</button>
        </div>
      `, { wide: true });
    } catch (err) {
      showToast(`Failed to generate patient report: ${err.message}`, 'error');
    }
  },

  async render() {
    const role = api.user?.role || 'patient';
    if (role === 'doctor') return this.renderDoctorDashboard();
    if (role === 'staff') return this.renderStaffDashboard();
    if (role === 'patient') return this.renderPatientDashboard();
    if (role === 'accountant') return this.renderAccountantDashboard();
    return this.renderAdminStaffDashboard();
  },

  renderHeroBanner(subtitle, actionsHtml) {
    const meta = this.roleMeta(api.user?.role);
    return `
      <div class="hero-welcome-banner">
        <div class="hero-banner-content">
          <div style="display: flex; align-items: center; flex-wrap: wrap; gap: 0.5rem; margin-bottom: 0.6rem;">
            <span class="pulse-dot"></span>
            <span style="font-size: 0.775rem; text-transform: uppercase; font-weight: 800; letter-spacing: 0.08em; color: #7dd3fc;">${meta.title}</span>
            <span class="dashboard-role-pill">${meta.icon} ${meta.label}</span>
          </div>
          <h2>Welcome back, ${this.escapeHtml(api.user?.name || 'User')} 👋</h2>
          <p>${subtitle}</p>
          <div style="font-size: 0.78rem; color: #bae6fd; margin-top: 0.45rem; font-weight: 600;">
            Signed in as ${this.escapeHtml(api.user?.email || '')}
          </div>
        </div>
        <div class="hero-banner-actions">
          ${actionsHtml}
        </div>
      </div>
    `;
  },

  async renderDoctorDashboard() {
    let doctors = [];
    let allAppointments = [];
    let patients = [];
    let labOrders = [];
    let labTests = [];

    try {
      const [docRes, patRes, labRes, aptRes, testRes] = await Promise.all([
        api.doctors.getAll(),
        api.patients.getAll(),
        api.lab.getAllOrders(),
        api.appointments.getAll(),
        api.lab.getAllTests().catch(() => ({ data: [] }))
      ]);
      doctors = docRes.data || [];
      patients = patRes.data || [];
      labOrders = labRes.data || [];
      allAppointments = aptRes.data || [];
      labTests = testRes.data || [];
      if (window.LabView && labOrders.length) {
        const map = new Map((window.LabView.ordersList || []).map(o => [o.id, o]));
        labOrders.forEach(o => map.set(o.id, o));
        window.LabView.ordersList = Array.from(map.values());
      }
    } catch (err) {
      console.error('Failed to load doctor dashboard:', err);
    }

    const uniqueLabTests = window.LabView?.getUniqueTests ? window.LabView.getUniqueTests(labTests) : labTests;
    const bloodReportTypes = uniqueLabTests.filter(t => window.LabView ? window.LabView.isBloodReport(t) : String(t.sample_type || '').toLowerCase().includes('blood'));
    const otherReportTypes = uniqueLabTests.filter(t => !bloodReportTypes.includes(t));

    const meDoctor = doctors.find(d =>
      (d.user_id && d.user_id === api.user?.id) ||
      (d.email && api.user?.email && d.email.toLowerCase() === api.user.email.toLowerCase())
    );
    const myAppointments = meDoctor
      ? allAppointments.filter(a => a.doctor_id === meDoctor.id)
      : allAppointments;

    const patientMap = {};
    patients.forEach(p => { patientMap[p.id] = p; });
    const labByPatient = {};
    labOrders.forEach(o => {
      if (!labByPatient[o.patient_id]) labByPatient[o.patient_id] = [];
      labByPatient[o.patient_id].push(o);
    });

    const pendingCount = myAppointments.filter(a => ['scheduled', 'confirmed', 'in_progress'].includes(a.status)).length;
    const visitedCount = myAppointments.filter(a => a.status === 'completed').length;
    const myPatientIds = new Set(myAppointments.map(a => a.patient_id));
    const admittedPatients = patients.filter(p => p.status === 'admitted' && (myPatientIds.size === 0 || myPatientIds.has(p.id)));
    const reportsReadyCount = labOrders.filter(o => o.status === 'completed' && (myPatientIds.size === 0 || myPatientIds.has(o.patient_id))).length;

    // Sort active appointments first, completed after
    const sortedAppointments = [...myAppointments].sort((a, b) => {
      const aDone = a.status === 'completed' || a.status === 'cancelled' ? 1 : 0;
      const bDone = b.status === 'completed' || b.status === 'cancelled' ? 1 : 0;
      if (aDone !== bDone) return aDone - bDone;
      return String(b.appointment_date || '').localeCompare(String(a.appointment_date || ''));
    });

    const subtitle = meDoctor
      ? `${this.escapeHtml(meDoctor.specialization)} • Review appointed patients, ward/bed locations, and lab reports, then mark visits completed.`
      : 'Review patient details, ward/bed locations, and lab reports, then mark appointed patients as visited.';

    return `
      ${this.renderHeroBanner(subtitle, `
        <button class="btn btn-white" onclick="App.openModal('registerPatientModal')">
          <span>➕ Register Patient</span>
        </button>
        <button class="btn btn-secondary" onclick="App.openModal('admitPatientModal')" style="background: rgba(255,255,255,0.18); color: white; border-color: rgba(255,255,255,0.3);">
          <span>🛏️ Admit Patient</span>
        </button>
        <button class="btn btn-secondary" onclick="App.navigate('lab')" style="background: rgba(255,255,255,0.15); color: white; border-color: rgba(255,255,255,0.25);">
          <span>🧪 Lab Reports</span>
        </button>
      `)}

      ${meDoctor ? `
        <div class="content-card">
          <div class="card-header">
            <div>
              <h2>My Department Profile & Work Details</h2>
              <span style="font-size: 0.775rem; color: var(--slate-400);">Doctor clinical assignment & consultation schedule</span>
            </div>
            <span class="badge ${meDoctor.availability_status === 'available' ? 'badge-success' : 'badge-warning'}">${this.escapeHtml(String(meDoctor.availability_status || 'available').replace('_', ' '))}</span>
          </div>
          <div class="card-body">
            <div class="patient-meta-grid">
              <div><strong>Name:</strong><br>${this.escapeHtml(meDoctor.name)}</div>
              <div><strong>Department:</strong><br>${this.escapeHtml(meDoctor.department_name || 'Clinical')}</div>
              <div><strong>Specialty:</strong><br>${this.escapeHtml(meDoctor.specialization || 'General')}</div>
              <div><strong>License #:</strong><br>${this.escapeHtml(meDoctor.license_number || 'N/A')}</div>
              <div><strong>Suite / Room:</strong><br>${this.escapeHtml(meDoctor.room_number || 'Main Wing')}</div>
              <div><strong>Working Schedule:</strong><br>${this.escapeHtml(meDoctor.schedule_days || 'Mon–Fri')} ${this.escapeHtml(meDoctor.shift_hours || '')}</div>
              <div class="patient-meta-full"><strong>Work Responsibilities:</strong> Examine appointed patients, mark visits completed, review ward/bed status & lab reports, register/admit walk-in patients, and write prescriptions.</div>
            </div>
          </div>
        </div>
      ` : ''}

      <div class="grid-cards">
        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Appointed Pending</span>
            <div class="stat-icon" style="background: var(--amber-light); color: var(--amber);">⏳</div>
          </div>
          <div class="stat-value">${pendingCount}</div>
          <div class="stat-subtitle">Patients awaiting visit sign-off</div>
        </div>
        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Marked Visited</span>
            <div class="stat-icon" style="background: var(--emerald-light); color: var(--emerald);">✓</div>
          </div>
          <div class="stat-value">${visitedCount}</div>
          <div class="stat-subtitle">Completed consultations</div>
        </div>
        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Admitted In Wards</span>
            <div class="stat-icon" style="background: var(--primary-light); color: var(--primary);">🛏️</div>
          </div>
          <div class="stat-value">${admittedPatients.length}</div>
          <div class="stat-subtitle">Active room & bed assignments</div>
        </div>
        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Lab Reports Ready</span>
            <div class="stat-icon" style="background: var(--indigo-light); color: var(--indigo);">🧪</div>
          </div>
          <div class="stat-value">${reportsReadyCount}</div>
          <div class="stat-subtitle">Completed blood & pathology panels</div>
        </div>
      </div>

      <!-- Doctor's Appointed Patients Table -->
      <div class="content-card">
        <div class="card-header">
          <div>
            <h2>My Appointed Patients, Bed Location & Lab Reports (${sortedAppointments.length})</h2>
            <span style="font-size: 0.775rem; color: var(--slate-400);">Open full details to view ward/bed & reports, or mark appointments as visited</span>
          </div>
          <button class="btn btn-secondary btn-sm" onclick="App.navigate('appointments')">Full Schedule</button>
        </div>
        <div class="table-responsive">
          <table class="data-table">
            <thead>
              <tr>
                <th>Date / Slot</th>
                <th>Patient</th>
                <th>Admission & Bed</th>
                <th>Lab Reports</th>
                <th>Status</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              ${sortedAppointments.length === 0 ? `
                <tr><td colspan="6" style="text-align: center; color: var(--slate-400); padding: 2.5rem;">No appointed patients assigned yet.</td></tr>
              ` : sortedAppointments.map(apt => {
                const pat = patientMap[apt.patient_id];
                const patLabs = labByPatient[apt.patient_id] || [];
                const canMarkVisited = ['scheduled', 'confirmed', 'in_progress'].includes(apt.status);
                const statusBadge = apt.status === 'completed'
                  ? '<span class="badge badge-success">✓ Attended</span>'
                  : apt.status === 'cancelled'
                    ? '<span class="badge badge-danger">Cancelled</span>'
                    : apt.status === 'in_progress'
                      ? '<span class="badge badge-warning">In Progress</span>'
                      : `<span class="badge badge-info">${this.escapeHtml(apt.status)}</span>`;
                return `
                  <tr>
                    <td>
                      <div style="font-weight: 700; color: var(--slate-900); font-size: 0.85rem;">${this.escapeHtml(apt.appointment_date || '—')}</div>
                      <div style="font-size: 0.75rem; color: var(--slate-500);">${this.escapeHtml(apt.time_slot || '')}</div>
                      <div style="font-size: 0.68rem; color: var(--primary); font-weight: 700; margin-top: 2px;">${this.escapeHtml(apt.id)}</div>
                    </td>
                    <td>
                      <div style="font-weight: 800; color: var(--slate-900);">${this.escapeHtml(apt.patient_name)}</div>
                      <div style="font-size: 0.725rem; color: var(--slate-500);">ID: ${this.escapeHtml(apt.patient_id)}${pat?.blood_group ? ` • ${this.escapeHtml(pat.blood_group)}` : ''}</div>
                      ${pat?.phone ? `<div style="font-size: 0.7rem; color: var(--slate-400);">📞 ${this.escapeHtml(pat.phone)}</div>` : ''}
                    </td>
                    <td>${this.formatBedBadge(pat)}</td>
                    <td>${this.formatLatestLab(patLabs)}</td>
                    <td>${statusBadge}</td>
                    <td>
                      <div style="display: flex; gap: 0.4rem; flex-wrap: wrap;">
                        <button class="btn btn-primary btn-sm" onclick="DashboardView.openDoctorExamModal('${this.escapeHtml(apt.patient_id)}', '${this.escapeHtml(apt.id)}')">
                          🩺 Examine &amp; Rx
                        </button>
                        <button class="btn btn-secondary btn-sm" onclick="DashboardView.viewPatientMedicalReport('${this.escapeHtml(apt.patient_id)}', '${this.escapeHtml(apt.id)}')">
                          📄 Patient Report
                        </button>
                        ${canMarkVisited ? `
                          <button class="btn btn-secondary btn-sm" onclick="DashboardView.markVisited('${this.escapeHtml(apt.id)}', '${this.escapeHtml(apt.patient_name)}')">
                            ✓ Attended
                          </button>
                        ` : ''}
                        <button class="btn btn-secondary btn-sm" onclick="PatientsView.viewChart('${this.escapeHtml(apt.patient_id)}')">
                          📋 Chart
                        </button>
                      </div>
                    </td>
                  </tr>
                `;
              }).join('')}
            </tbody>
          </table>
        </div>
      </div>

      <!-- Admitted Patients Ward & Bed Roster -->
      <div class="content-card">
        <div class="card-header">
          <div>
            <h2>Currently Admitted Patients — Ward & Bed Roster (${patients.filter(p => p.status === 'admitted').length})</h2>
            <span style="font-size: 0.775rem; color: var(--slate-400);">Where each admitted patient is located with attached lab report count</span>
          </div>
        </div>
        <div class="card-body">
          ${patients.filter(p => p.status === 'admitted').length === 0 ? `
            <p style="font-size: 0.85rem; color: var(--slate-500);">No patients are currently admitted in inpatient wards.</p>
          ` : `
            <div class="card-grid-responsive">
              ${patients.filter(p => p.status === 'admitted').map(p => {
                const labs = labByPatient[p.id] || [];
                const readyCount = labs.filter(o => o.status === 'completed').length;
                return `
                  <div class="doctor-admitted-card">
                    <div style="display: flex; justify-content: space-between; align-items: flex-start; gap: 0.5rem;">
                      <div>
                        <div style="font-weight: 800; color: var(--slate-900); font-size: 0.95rem;">${this.escapeHtml(p.name)}</div>
                        <div style="font-size: 0.74rem; color: var(--slate-500);">MRN: ${this.escapeHtml(p.id)} • Blood: ${this.escapeHtml(p.blood_group || 'N/A')}</div>
                      </div>
                      <span class="badge badge-primary">Admitted</span>
                    </div>
                    ${this.formatBedBadge(p)}
                    <div style="font-size: 0.76rem; font-weight: 700; color: var(--slate-700);">
                      🧪 Lab Reports (${labs.length} total • ${readyCount} ready)
                    </div>
                    ${this.formatLatestLab(labs)}
                    <div style="display: flex; gap: 0.4rem; flex-wrap: wrap;">
                      <button class="btn btn-primary btn-sm" style="flex: 1;" onclick="DashboardView.openDoctorExamModal('${this.escapeHtml(p.id)}')">
                        🩺 Examine &amp; Rx
                      </button>
                      <button class="btn btn-secondary btn-sm" style="flex: 1;" onclick="DashboardView.viewPatientMedicalReport('${this.escapeHtml(p.id)}')">
                        📄 Report
                      </button>
                    </div>
                    <button class="btn btn-secondary btn-sm" style="width: 100%;" onclick="PatientsView.viewChart('${this.escapeHtml(p.id)}')">
                      📋 Open Full Chart &amp; Lab Reports
                    </button>
                  </div>
                `;
              }).join('')}
            </div>
          `}
        </div>
      </div>

      <!-- Report Types: Blood Reports & Other Reports -->
      <div class="content-card">
        <div class="card-header">
          <div>
            <h2>Report Types — Blood Reports & Other Reports (${uniqueLabTests.length})</h2>
            <span style="font-size: 0.775rem; color: var(--slate-400);">Quick overview of blood report panels and other diagnostic report categories</span>
          </div>
          <button class="btn btn-secondary btn-sm" onclick="App.navigate('lab')">Open Report Types</button>
        </div>
        <div class="card-body">
          <div class="doctor-report-types-layout">
            <div class="form-section-card">
              <div class="form-section-heading" style="color: #991b1b;">🩸 Blood Report Types (${bloodReportTypes.length})</div>
              <div class="doctor-report-list">
                ${bloodReportTypes.length === 0 ? `<span style="font-size: 0.8rem; color: var(--slate-500);">No blood report types</span>` : bloodReportTypes.map(t => `
                  <button type="button" class="doctor-report-chip" onclick="LabView.openOrderModal('${this.escapeHtml(t.id)}')" title="${this.escapeHtml(t.normal_range || '')}">
                    <span class="doctor-report-chip-name">${this.escapeHtml(t.name)}</span>
                    <span class="doctor-report-chip-code">${this.escapeHtml(t.code)}</span>
                  </button>
                `).join('')}
              </div>
            </div>
            <div class="form-section-card">
              <div class="form-section-heading" style="color: #0369a1;">🧾 Other Report Types (${otherReportTypes.length})</div>
              <div class="doctor-report-list">
                ${otherReportTypes.length === 0 ? `<span style="font-size: 0.8rem; color: var(--slate-500);">No other report types</span>` : otherReportTypes.map(t => `
                  <button type="button" class="doctor-report-chip" onclick="LabView.openOrderModal('${this.escapeHtml(t.id)}')" title="${this.escapeHtml(t.normal_range || '')}">
                    <span class="doctor-report-chip-name">${this.escapeHtml(t.name)}</span>
                    <span class="doctor-report-chip-code">${this.escapeHtml(t.code)}</span>
                  </button>
                `).join('')}
              </div>
            </div>
          </div>
        </div>
      </div>
    `;
  },

  async renderPatientDashboard() {
    let appointments = [];
    let labOrders = [];
    let myPatient = null;

    try {
      const [meRes, aptRes, labRes] = await Promise.all([
        api.patients.getMe().catch(() => ({ data: null })),
        api.appointments.getAll(),
        api.lab.getAllOrders()
      ]);
      myPatient = meRes.data || null;
      appointments = myPatient?.appointments || aptRes.data || [];
      labOrders = myPatient?.lab_orders || labRes.data || [];
      if (window.LabView && labOrders.length) {
        const existingIds = new Set((window.LabView.ordersList || []).map(o => o.id));
        labOrders.forEach(o => { if (!existingIds.has(o.id)) window.LabView.ordersList.push(o); });
      }
    } catch (err) {
      console.error('Failed to load patient profile:', err);
    }

    const displayName = myPatient?.name || api.user?.name || 'Patient';
    const readyReports = labOrders.filter(o => o.status === 'completed').length;
    const upcomingVisits = appointments.filter(a => ['scheduled', 'confirmed', 'in_progress'].includes(a.status)).length;
    const initials = displayName.split(/\s+/).filter(Boolean).slice(0, 2).map(s => s[0].toUpperCase()).join('') || 'P';

    return `
      <!-- Dedicated Patient Profile Header -->
      <div class="hero-welcome-banner">
        <div class="hero-banner-content" style="display: flex; align-items: center; gap: 1rem; flex-wrap: wrap;">
          <div class="patient-profile-avatar">${this.escapeHtml(initials)}</div>
          <div style="min-width: 0;">
            <div style="display: flex; align-items: center; flex-wrap: wrap; gap: 0.45rem; margin-bottom: 0.35rem;">
              <span class="dashboard-role-pill">👤 PATIENT PROFILE</span>
              ${myPatient?.id ? `<span class="unique-id-pill" style="font-size: 0.75rem;">ID: ${this.escapeHtml(myPatient.id)}</span>` : ''}
            </div>
            <h2 style="margin: 0;">${this.escapeHtml(displayName)}</h2>
            <p style="margin-top: 0.3rem;">
              ${this.escapeHtml(myPatient?.email || api.user?.email || '')}${myPatient?.phone ? ` • ${this.escapeHtml(myPatient.phone)}` : ''}
            </p>
          </div>
        </div>
        <div class="hero-banner-actions">
          <button class="btn btn-white" onclick="App.openModal('bookAppointmentModal')">
            <span>📅 Book Appointment</span>
          </button>
          <button class="btn btn-secondary" onclick="App.navigate('lab')" style="background: rgba(255,255,255,0.15); color: white; border-color: rgba(255,255,255,0.25);">
            <span>🧪 Blood Test & Reports</span>
          </button>
          ${myPatient?.id ? `
            <button class="btn btn-secondary" onclick="App.copyHospitalId('${this.escapeHtml(myPatient.id)}')" style="background: rgba(255,255,255,0.15); color: white; border-color: rgba(255,255,255,0.25);">
              <span>📋 Copy ID</span>
            </button>
          ` : ''}
        </div>
      </div>

      ${myPatient?.status === 'admitted' ? `
        <div class="bed-location-banner is-admitted">
          <strong>🏥 Currently Admitted:</strong> ${this.escapeHtml(myPatient.ward_type || 'Inpatient Ward')} • Room ${this.escapeHtml(myPatient.room_number || 'Pending')} • Bed ${this.escapeHtml(myPatient.bed_number || 'Pending')}
        </div>
      ` : ''}

      <!-- Complete Personal Patient Profile Card -->
      <div class="content-card">
        <div class="card-header">
          <div>
            <h2>My Profile Details</h2>
            <span style="font-size: 0.775rem; color: var(--slate-400);">Your registered hospital record & medical profile</span>
          </div>
          <button class="btn btn-secondary btn-sm" onclick="DashboardView.openEditPatientProfileModal()">✏️ Edit Contact</button>
        </div>
        <div class="card-body">
          ${!myPatient ? `
            <p style="font-size: 0.85rem; color: var(--slate-500);">Your patient profile is not linked yet. Please contact reception.</p>
          ` : `
            <div class="patient-meta-grid">
              <div><strong>Full Name:</strong><br>${this.escapeHtml(myPatient.name)}</div>
              <div><strong>Unique Patient ID:</strong><br><span class="unique-id-pill">${this.escapeHtml(myPatient.id)}</span></div>
              <div><strong>Status:</strong><br><span class="badge ${myPatient.status === 'admitted' ? 'badge-primary' : 'badge-success'}">${this.escapeHtml(myPatient.status || 'outpatient')}</span></div>
              <div><strong>Date of Birth:</strong><br>${this.escapeHtml(myPatient.date_of_birth || 'N/A')}</div>
              <div><strong>Gender:</strong><br>${this.escapeHtml(myPatient.gender || 'N/A')}</div>
              <div><strong>Blood Group:</strong><br><span class="badge badge-info">${this.escapeHtml(myPatient.blood_group || 'Unknown')}</span></div>
              <div class="cell-wrap-break"><strong>Phone:</strong><br>${this.escapeHtml(myPatient.phone || 'N/A')}</div>
              <div class="cell-wrap-break"><strong>Email:</strong><br>${this.escapeHtml(myPatient.email || api.user?.email || 'N/A')}</div>
              <div><strong>Room / Bed:</strong><br>${myPatient.room_number ? `${this.escapeHtml(myPatient.room_number)} - ${this.escapeHtml(myPatient.bed_number || '')}` : 'Not Admitted'}</div>
              <div class="cell-wrap-break"><strong>Insurance:</strong><br>${this.escapeHtml(myPatient.insurance_provider || 'Self-Pay')}</div>
              <div class="cell-wrap-break"><strong>Policy #:</strong><br>${this.escapeHtml(myPatient.insurance_policy_number || 'N/A')}</div>
              <div class="cell-wrap-break"><strong>Address:</strong><br>${this.escapeHtml(myPatient.address || 'Not provided')}</div>
              <div class="patient-meta-full cell-wrap-break"><strong>Known Allergies:</strong> <span style="color: var(--danger); font-weight: 700;">${this.escapeHtml(myPatient.allergies || 'No known allergies')}</span></div>
              <div class="patient-meta-full cell-wrap-break"><strong>Chronic Conditions:</strong> ${this.escapeHtml(myPatient.chronic_conditions || 'None reported')}</div>
            </div>
          `}
        </div>
      </div>

      <div class="grid-cards">
        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Upcoming Visits</span>
            <div class="stat-icon" style="background: var(--primary-light); color: var(--primary);">📅</div>
          </div>
          <div class="stat-value">${upcomingVisits}</div>
          <div class="stat-subtitle">Scheduled doctor consultations</div>
        </div>
        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">My Lab Orders</span>
            <div class="stat-icon" style="background: var(--amber-light); color: var(--amber);">🧪</div>
          </div>
          <div class="stat-value">${labOrders.length}</div>
          <div class="stat-subtitle">Blood tests booked under your name</div>
        </div>
        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Reports Ready</span>
            <div class="stat-icon" style="background: var(--emerald-light); color: var(--emerald);">📄</div>
          </div>
          <div class="stat-value">${readyReports}</div>
          <div class="stat-subtitle">Ready to view, print & download</div>
        </div>
      </div>

      <div class="dashboard-main-grid">
        <div class="content-card" style="margin-bottom: 0;">
          <div class="card-header">
            <h2>My Appointments (${appointments.length})</h2>
            <button class="btn btn-secondary btn-sm" onclick="App.navigate('appointments')">View All</button>
          </div>
          <div class="table-responsive">
            <table class="data-table">
              <thead>
                <tr>
                  <th>Date / Slot</th>
                  <th>Doctor</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                ${appointments.length === 0 ? `
                  <tr><td colspan="3" style="text-align: center; color: var(--slate-400); padding: 2rem;">No appointments booked yet</td></tr>
                ` : appointments.slice(0, 6).map(a => `
                  <tr>
                    <td><strong>${this.escapeHtml(a.appointment_date || '—')}</strong><div style="font-size: 0.75rem; color: var(--slate-500);">${this.escapeHtml(a.time_slot || '')}</div><div style="font-size: 0.68rem; color: var(--primary); font-weight: 700;">${this.escapeHtml(a.id || '')}</div></td>
                    <td>${this.escapeHtml(a.doctor_name || '')}</td>
                    <td><span class="badge ${a.status === 'completed' ? 'badge-success' : 'badge-info'}">${a.status === 'completed' ? '✓ Visited' : this.escapeHtml(a.status)}</span></td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        </div>

        <div class="content-card" style="margin-bottom: 0;">
          <div class="card-header">
            <h2>My Lab Reports (${labOrders.length})</h2>
            <button class="btn btn-secondary btn-sm" onclick="App.navigate('lab')">Open Lab</button>
          </div>
          <div class="card-body">
            ${labOrders.length === 0 ? `
              <p style="font-size: 0.85rem; color: var(--slate-500);">No lab reports yet. Book a blood test slot from the Laboratory section.</p>
            ` : labOrders.slice(0, 5).map(o => `
              <div class="chart-lab-card">
                <div style="display: flex; justify-content: space-between; align-items: center; gap: 0.5rem; flex-wrap: wrap;">
                  <strong>${this.escapeHtml(o.test_name)}</strong>
                  <span class="badge ${o.status === 'completed' ? 'badge-success' : 'badge-warning'}">${o.status === 'completed' ? 'Report Ready' : this.escapeHtml(o.status)}</span>
                </div>
                <div style="font-size: 0.76rem; color: var(--slate-500); margin-top: 2px;">${this.escapeHtml(o.scheduled_date || o.ordered_at || '')} ${o.time_slot ? `• ${this.escapeHtml(o.time_slot)}` : ''}</div>
                <div style="display: flex; gap: 0.4rem; flex-wrap: wrap; margin-top: 0.4rem;">
                  <button type="button" class="btn btn-secondary btn-sm" onclick="LabView.viewOrderDetails('${this.escapeHtml(o.id)}')">📄 View Report</button>
                  ${o.report_file_name ? `
                    <button type="button" class="lab-file-badge" style="margin-top: 0;" onclick="LabView.downloadReport('${this.escapeHtml(o.id)}', '${this.escapeHtml(o.report_file_name)}')">⬇️ ${this.escapeHtml(o.report_file_name)}</button>
                  ` : ''}
                </div>
              </div>
            `).join('')}
          </div>
        </div>
      </div>
    `;
  },

  openEditPatientProfileModal() {
    App.showDynamicModal(`
      <div class="modal-header">
        <h3>Edit My Contact Details</h3>
        <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
      </div>
      <form class="modal-form" onsubmit="DashboardView.submitEditPatientProfile(event)">
        <div class="modal-body">
          <div class="form-group">
            <label class="form-label" for="pat-prof-name">Full Name</label>
            <input type="text" id="pat-prof-name" class="form-input" value="${this.escapeHtml(api.user?.name || '')}" required>
          </div>
          <div class="form-group" style="margin-bottom: 0;">
            <label class="form-label" for="pat-prof-phone">Mobile Number</label>
            <input type="tel" id="pat-prof-phone" class="form-input" value="${this.escapeHtml(api.user?.phone || '')}" inputmode="tel" required>
          </div>
        </div>
        <div class="modal-footer modal-footer-stacked-mobile">
          <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
          <button type="submit" class="btn btn-primary">Save Changes</button>
        </div>
      </form>
    `);
  },

  async submitEditPatientProfile(e) {
    e.preventDefault();
    const name = document.getElementById('pat-prof-name')?.value.trim();
    const phone = document.getElementById('pat-prof-phone')?.value.trim();
    try {
      const res = await api.auth.updateProfile({ name, phone });
      if (res.user) api.setSession(api.token, res.user);
      showToast('Profile updated!', 'success');
      App.closeActiveModal();
      App.navigate('dashboard');
    } catch (err) {
      showToast(err.message || 'Failed to update profile', 'error');
    }
  },

  async renderStaffDashboard() {
    let staffList = [];
    let patients = [];
    let todayAppointments = [];

    try {
      const [staffRes, patRes, aptRes] = await Promise.all([
        api.staff.getAll().catch(() => ({ data: [] })),
        api.patients.getAll().catch(() => ({ data: [] })),
        api.appointments.getAll({ date: new Date().toISOString().split('T')[0] }).catch(() => ({ data: [] }))
      ]);
      staffList = staffRes.data || [];
      patients = patRes.data || [];
      todayAppointments = aptRes.data || [];
    } catch (err) {
      console.error('Failed to load staff workspace:', err);
    }

    const meStaff = staffList.find(s =>
      (s.user_id && s.user_id === api.user?.id) ||
      (s.email && api.user?.email && s.email.toLowerCase() === api.user.email.toLowerCase())
    );
    const admittedPatients = patients.filter(p => p.status === 'admitted');
    const pendingTriage = todayAppointments.filter(a => ['scheduled', 'confirmed', 'in_progress'].includes(a.status));

    return `
      ${this.renderHeroBanner(
        meStaff
          ? `${this.escapeHtml(meStaff.department_name || 'Clinical Support')} • ${this.escapeHtml(String(meStaff.role || 'staff').replace('_', ' '))} — ${this.escapeHtml(meStaff.shift || 'Assigned')} shift.`
          : 'Register incoming patients, assign ward beds, record vitals, and manage today’s clinical triage queue.',
        `
          <button class="btn btn-white" onclick="App.openModal('registerPatientModal')">
            <span>➕ Register Patient</span>
          </button>
          <button class="btn btn-secondary" onclick="App.openModal('admitPatientModal')" style="background: rgba(255,255,255,0.18); color: white; border-color: rgba(255,255,255,0.3);">
            <span>🛏️ Admit Patient</span>
          </button>
          <button class="btn btn-secondary" onclick="App.openModal('bookAppointmentModal')" style="background: rgba(255,255,255,0.15); color: white; border-color: rgba(255,255,255,0.25);">
            <span>📅 Book Visit</span>
          </button>
        `
      )}

      <div class="content-card">
        <div class="card-header">
          <div>
            <h2>My Department Profile & Work Details</h2>
            <span style="font-size: 0.775rem; color: var(--slate-400);">Staff / Nursing shift & department responsibilities</span>
          </div>
          <span class="badge badge-success">${this.escapeHtml(meStaff?.status || 'active')}</span>
        </div>
        <div class="card-body">
          <div class="patient-meta-grid">
            <div><strong>Name:</strong><br>${this.escapeHtml(meStaff?.name || api.user?.name || '')}</div>
            <div><strong>Staff ID:</strong><br>${this.escapeHtml(meStaff?.id || api.user?.id || 'N/A')}</div>
            <div><strong>Role / Cadre:</strong><br><span style="text-transform: capitalize;">${this.escapeHtml(String(meStaff?.role || 'Clinical Staff').replace('_', ' '))}</span></div>
            <div><strong>Department:</strong><br>${this.escapeHtml(meStaff?.department_name || 'Clinical Nursing & Triage')}</div>
            <div><strong>Shift:</strong><br>${this.escapeHtml(meStaff?.shift || 'Rotating')}</div>
            <div class="cell-wrap-break"><strong>Contact:</strong><br>${this.escapeHtml(meStaff?.phone || api.user?.phone || '')}</div>
            <div class="patient-meta-full"><strong>Work Responsibilities:</strong> Walk-in patient registration (issues Unique Patient ID), ward bed admissions & discharges, vitals logging, appointment triage, and lab sample coordination.</div>
          </div>
        </div>
      </div>

      <div class="grid-cards">
        <div class="stat-card">
          <div class="stat-card-header"><span class="stat-title">Admitted Patients</span><div class="stat-icon" style="background: var(--primary-light); color: var(--primary);">🛏️</div></div>
          <div class="stat-value">${admittedPatients.length}</div>
          <div class="stat-subtitle">Currently occupying ward beds</div>
        </div>
        <div class="stat-card">
          <div class="stat-card-header"><span class="stat-title">Today's Triage</span><div class="stat-icon" style="background: var(--amber-light); color: var(--amber);">⏳</div></div>
          <div class="stat-value">${pendingTriage.length}</div>
          <div class="stat-subtitle">Visits awaiting check-in/completion</div>
        </div>
        <div class="stat-card">
          <div class="stat-card-header"><span class="stat-title">Total Registered</span><div class="stat-icon" style="background: var(--emerald-light); color: var(--emerald);">👥</div></div>
          <div class="stat-value">${patients.length}</div>
          <div class="stat-subtitle">Active hospital patient records</div>
        </div>
      </div>

      <div class="dashboard-main-grid">
        <div class="content-card" style="margin-bottom: 0;">
          <div class="card-header">
            <h2>Today's Triage Queue (${todayAppointments.length})</h2>
            <button class="btn btn-secondary btn-sm" onclick="App.navigate('appointments')">All Visits</button>
          </div>
          <div class="table-responsive">
            <table class="data-table">
              <thead><tr><th>Slot</th><th>Patient</th><th>Doctor</th><th>Status</th><th>Action</th></tr></thead>
              <tbody>
                ${todayAppointments.length === 0 ? `
                  <tr><td colspan="5" style="text-align: center; color: var(--slate-400); padding: 2rem;">No visits scheduled today</td></tr>
                ` : todayAppointments.map(apt => `
                  <tr>
                    <td><strong>${this.escapeHtml(apt.time_slot || '—')}</strong></td>
                    <td><strong>${this.escapeHtml(apt.patient_name)}</strong><div style="font-size: 0.7rem; color: var(--primary); font-weight: 700;">ID: ${this.escapeHtml(apt.patient_id)}</div></td>
                    <td>${this.escapeHtml(apt.doctor_name || '')}</td>
                    <td><span class="badge ${apt.status === 'completed' ? 'badge-success' : 'badge-info'}">${apt.status === 'completed' ? '✓ Visited' : this.escapeHtml(apt.status)}</span></td>
                    <td>
                      <div style="display: flex; gap: 0.35rem; flex-wrap: wrap;">
                        ${['scheduled', 'confirmed', 'in_progress'].includes(apt.status) ? `<button class="btn btn-primary btn-sm" onclick="DashboardView.markVisited('${this.escapeHtml(apt.id)}', '${this.escapeHtml(apt.patient_name)}')">✓ Visited</button>` : ''}
                        <button class="btn btn-secondary btn-sm" onclick="PatientsView.viewChart('${this.escapeHtml(apt.patient_id)}')">Chart</button>
                      </div>
                    </td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        </div>

        <div class="content-card" style="margin-bottom: 0;">
          <div class="card-header">
            <h2>Occupied Beds (${admittedPatients.length})</h2>
            <button class="btn btn-secondary btn-sm" onclick="App.navigate('departments')">Wards</button>
          </div>
          <div class="card-body">
            ${admittedPatients.length === 0 ? `<p style="font-size: 0.85rem; color: var(--slate-500);">No patients currently admitted.</p>` : admittedPatients.slice(0, 6).map(p => `
              <div class="chart-lab-card">
                <div style="display: flex; justify-content: space-between; align-items: center; gap: 0.4rem; flex-wrap: wrap;">
                  <strong>${this.escapeHtml(p.name)}</strong>
                  <span class="unique-id-pill" style="font-size: 0.68rem;">${this.escapeHtml(p.id)}</span>
                </div>
                <div style="margin-top: 0.3rem;">${this.formatBedBadge(p)}</div>
                <button class="btn btn-secondary btn-sm" style="margin-top: 0.45rem;" onclick="PatientsView.viewChart('${this.escapeHtml(p.id)}')">Open Chart & Vitals</button>
              </div>
            `).join('')}
          </div>
        </div>
      </div>
    `;
  },

  async renderAccountantDashboard() {
    let overview = { metrics: {} };
    let unpaidInvoices = [];
    try {
      const [ovRes, invRes] = await Promise.all([
        api.admin.getOverview(),
        api.billing.getAllInvoices().catch(() => ({ data: [] }))
      ]);
      overview = ovRes.data || { metrics: {} };
      unpaidInvoices = (invRes.data || []).filter(i => i.status !== 'paid');
    } catch (err) {
      console.error('Failed to load accountant dashboard:', err);
    }
    const fin = overview.metrics?.financials || { total_revenue: 0, pending_balance: 0, total_invoiced: 0 };

    return `
      ${this.renderHeroBanner(
        'Manage patient invoices, insurance claims, payment collections, and revenue reconciliation.',
        `
          <button class="btn btn-white" onclick="App.navigate('billing')">
            <span>💳 Billing & Claims</span>
          </button>
          <button class="btn btn-secondary" onclick="App.openModal('createInvoiceModal')" style="background: rgba(255,255,255,0.15); color: white; border-color: rgba(255,255,255,0.25);">
            <span>➕ New Invoice</span>
          </button>
        `
      )}

      <div class="content-card">
        <div class="card-header">
          <div>
            <h2>My Department Profile & Work Details</h2>
            <span style="font-size: 0.775rem; color: var(--slate-400);">Finance & Revenue Cycle assignment</span>
          </div>
          <span class="badge badge-info">ACCOUNTANT</span>
        </div>
        <div class="card-body">
          <div class="patient-meta-grid">
            <div><strong>Name:</strong><br>${this.escapeHtml(api.user?.name || '')}</div>
            <div><strong>Department:</strong><br>Finance & Billing</div>
            <div><strong>Role:</strong><br>Accounts & Revenue Officer</div>
            <div class="cell-wrap-break"><strong>Email:</strong><br>${this.escapeHtml(api.user?.email || '')}</div>
            <div class="cell-wrap-break"><strong>Phone:</strong><br>${this.escapeHtml(api.user?.phone || 'N/A')}</div>
            <div><strong>Pending Invoices:</strong><br>${unpaidInvoices.length}</div>
            <div class="patient-meta-full"><strong>Work Responsibilities:</strong> Issue hospital invoices, process patient payments (Card, UPI, Bank, Insurance), track outstanding balances by Unique Patient ID, and reconcile daily collections.</div>
          </div>
        </div>
      </div>

      <div class="grid-cards">
        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Total Revenue</span>
            <div class="stat-icon" style="background: var(--emerald-light); color: var(--emerald);">💰</div>
          </div>
          <div class="stat-value">$${Number(fin.total_revenue || 0).toLocaleString()}</div>
          <div class="stat-subtitle">Cleared collections</div>
        </div>
        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Pending Balance</span>
            <div class="stat-icon" style="background: var(--amber-light); color: var(--amber);">⏳</div>
          </div>
          <div class="stat-value">$${Number(fin.pending_balance || 0).toLocaleString()}</div>
          <div class="stat-subtitle">Outstanding receivables</div>
        </div>
        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Total Invoiced</span>
            <div class="stat-icon" style="background: var(--primary-light); color: var(--primary);">🧾</div>
          </div>
          <div class="stat-value">$${Number(fin.total_invoiced || 0).toLocaleString()}</div>
          <div class="stat-subtitle">Issued hospital bills</div>
        </div>
      </div>

      <div class="content-card">
        <div class="card-header">
          <h2>Pending Invoices Work Queue (${unpaidInvoices.length})</h2>
          <button class="btn btn-secondary btn-sm" onclick="App.navigate('billing')">Open Full Billing</button>
        </div>
        <div class="table-responsive">
          <table class="data-table">
            <thead><tr><th>Invoice #</th><th>Patient & ID</th><th>Total</th><th>Paid</th><th>Status</th></tr></thead>
            <tbody>
              ${unpaidInvoices.length === 0 ? `
                <tr><td colspan="5" style="text-align: center; color: var(--slate-400); padding: 2rem;">All invoices are cleared!</td></tr>
              ` : unpaidInvoices.slice(0, 8).map(inv => `
                <tr>
                  <td><strong>${this.escapeHtml(inv.id)}</strong></td>
                  <td><strong>${this.escapeHtml(inv.patient_name)}</strong><div style="font-size: 0.7rem; color: var(--primary); font-weight: 700;">ID: ${this.escapeHtml(inv.patient_id)}</div></td>
                  <td>$${Number(inv.total_amount || 0).toFixed(2)}</td>
                  <td>$${Number(inv.paid_amount || 0).toFixed(2)}</td>
                  <td><span class="badge ${inv.status === 'partially_paid' ? 'badge-warning' : 'badge-danger'}">${this.escapeHtml(String(inv.status || '').replace('_', ' '))}</span></td>
                </tr>
              `).join('')}
            </tbody>
          </table>
        </div>
      </div>
    `;
  },

  async renderAdminStaffDashboard() {
    let overview = { metrics: {}, recent_activity: [] };
    let todayAppointments = [];
    let doctors = [];

    try {
      if (['admin', 'staff'].includes(api.user?.role)) {
        const res = await api.admin.getOverview();
        overview = res.data;
      }
      const aptRes = await api.appointments.getAll({ date: new Date().toISOString().split('T')[0] });
      todayAppointments = aptRes.data || [];
      const docRes = await api.doctors.getAll();
      doctors = docRes.data || [];
    } catch (err) {
      console.error('Failed to load dashboard data:', err);
    }

    const m = overview.metrics || {};
    const pat = m.patients || { total: 0, admitted: 0, outpatient: 0 };
    const doc = m.doctors || { total: 0, available: 0, in_consultation: 0 };
    const beds = m.beds || { total: 0, occupied: 0, occupancy_rate: 0 };
    const apts = m.today_appointments || { total: 0, completed: 0, in_progress: 0, confirmed: 0 };

    return `
      ${this.renderHeroBanner(
        'Metropolitan General clinical operations are currently optimal. All specialty medical departments are active with 24/7 emergency triage.',
        `
          ${api.user?.role !== 'admin' ? `
            <button class="btn btn-white" onclick="App.openModal('registerPatientModal')">
              <span>➕ Register Patient</span>
            </button>
            <button class="btn btn-secondary" onclick="App.openModal('admitPatientModal')" style="background: rgba(255,255,255,0.18); color: white; border-color: rgba(255,255,255,0.3);">
              <span>🛏️ Admit Patient</span>
            </button>
            <button class="btn btn-secondary" onclick="App.openModal('bookAppointmentModal')" style="background: rgba(255,255,255,0.15); color: white; border-color: rgba(255,255,255,0.25);">
              <span>📅 Book Visit</span>
            </button>
          ` : `
            <button class="btn btn-white" onclick="App.openModal('registerPatientModal')">
              <span>➕ Register Patient</span>
            </button>
            <button class="btn btn-secondary" onclick="App.openModal('createInvoiceModal')" style="background: rgba(255,255,255,0.15); color: white; border-color: rgba(255,255,255,0.25);">
              <span>💳 Invoice</span>
            </button>
          `}
        `
      )}

      <div class="grid-cards">
        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Patient Roster</span>
            <div class="stat-icon" style="background: var(--primary-light); color: var(--primary);">👥</div>
          </div>
          <div class="stat-value">${pat.total}</div>
          <div class="stat-subtitle">
            <span class="stat-trend up">↑ Active</span>
            <span><strong>${pat.admitted}</strong> admitted in wards</span>
          </div>
        </div>

        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Attending Doctors</span>
            <div class="stat-icon" style="background: var(--emerald-light); color: var(--emerald);">🩺</div>
          </div>
          <div class="stat-value">${doc.total}</div>
          <div class="stat-subtitle">
            <span class="stat-trend up">✓ On Duty</span>
            <span><strong>${doc.available}</strong> ready for consult</span>
          </div>
        </div>

        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Bed Occupancy</span>
            <div class="stat-icon" style="background: var(--amber-light); color: var(--amber);">🛏️</div>
          </div>
          <div class="stat-value">${beds.occupancy_rate}%</div>
          <div class="stat-subtitle">
            <span class="stat-trend neutral">${beds.occupied}/${beds.total} Beds</span>
            <span>${beds.available || 0} beds available now</span>
          </div>
        </div>

        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Today's Visits</span>
            <div class="stat-icon" style="background: var(--indigo-light); color: var(--indigo);">📅</div>
          </div>
          <div class="stat-value">${apts.total}</div>
          <div class="stat-subtitle">
            <span class="stat-trend up">✓ Triage</span>
            <span><strong>${apts.completed}</strong> visited visits</span>
          </div>
        </div>
      </div>

      <div class="dashboard-main-grid">
        <div class="content-card" style="margin-bottom: 0;">
          <div class="card-header">
            <div>
              <h2>Today's Clinical Visits (${todayAppointments.length})</h2>
              <span style="font-size: 0.775rem; color: var(--slate-400);">Real-time appointment queue & consult status</span>
            </div>
            <button class="btn btn-secondary btn-sm" onclick="App.navigate('appointments')">View Schedule</button>
          </div>
          <div class="table-responsive">
            <table class="data-table">
              <thead>
                <tr>
                  <th>Time Slot</th>
                  <th>Patient</th>
                  <th>Attending Physician</th>
                  <th>Department</th>
                  <th>Status</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                ${todayAppointments.length === 0 ? `
                  <tr><td colspan="6" style="text-align: center; color: var(--slate-400); padding: 3rem;">No appointments scheduled for today</td></tr>
                ` : todayAppointments.map(apt => `
                  <tr>
                    <td><div style="font-weight: 700; color: var(--slate-900); font-size: 0.85rem;">${this.escapeHtml(apt.time_slot)}</div></td>
                    <td>
                      <div style="font-weight: 700; color: var(--slate-900);">${this.escapeHtml(apt.patient_name)}</div>
                      <div style="font-size: 0.725rem; color: var(--primary); font-weight: 700;">ID: ${this.escapeHtml(apt.patient_id)}</div>
                      <div style="font-size: 0.68rem; color: var(--slate-400);">Visit: ${this.escapeHtml(apt.id)}</div>
                    </td>
                    <td><div style="font-weight: 600; color: var(--slate-800);">${this.escapeHtml(apt.doctor_name)}</div></td>
                    <td><span class="badge badge-neutral">${this.escapeHtml(apt.department_name || 'General')}</span></td>
                    <td>
                      <span class="badge ${
                        apt.status === 'completed' ? 'badge-success' :
                        apt.status === 'in_progress' ? 'badge-warning' :
                        apt.status === 'confirmed' ? 'badge-info' : 'badge-neutral'
                      }">${apt.status === 'completed' ? '✓ Visited' : this.escapeHtml(apt.status)}</span>
                    </td>
                    <td>
                      <div style="display: flex; gap: 0.35rem; flex-wrap: wrap;">
                        ${['scheduled', 'confirmed', 'in_progress'].includes(apt.status) ? `
                          <button class="btn btn-primary btn-sm" onclick="DashboardView.markVisited('${this.escapeHtml(apt.id)}', '${this.escapeHtml(apt.patient_name)}')">✓ Visited</button>
                        ` : ''}
                        <button class="btn btn-secondary btn-sm" onclick="PatientsView.viewChart('${this.escapeHtml(apt.patient_id)}')">Details</button>
                      </div>
                    </td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        </div>

        <div class="content-card" style="margin-bottom: 0;">
          <div class="card-header">
            <div>
              <h2>Active Specialists</h2>
              <span style="font-size: 0.775rem; color: var(--slate-400);">Clinical department coverage</span>
            </div>
            <button class="btn btn-secondary btn-sm" onclick="App.navigate('doctors')">All Doctors</button>
          </div>
          <div class="card-body" style="padding: 1.25rem; max-height: 420px; overflow-y: auto;">
            <div style="display: flex; flex-direction: column; gap: 0.85rem;">
              ${doctors.map(d => `
                <div style="display: flex; align-items: center; justify-content: space-between; gap: 0.5rem; flex-wrap: wrap; padding: 0.85rem 1rem; border-radius: var(--radius-md); background: #fafbfc; border: 1px solid var(--slate-100);">
                  <div style="display: flex; align-items: center; gap: 0.85rem;">
                    <div style="width: 42px; height: 42px; border-radius: var(--radius-full); background: var(--primary-light); color: var(--primary); display: flex; align-items: center; justify-content: center; font-weight: 800; font-size: 0.95rem;">
                      ${d.name.split(' ')[1] ? d.name.split(' ')[1][0] : 'D'}
                    </div>
                    <div>
                      <div style="font-size: 0.875rem; font-weight: 800; color: var(--slate-900);">${this.escapeHtml(d.name)}</div>
                      <div style="font-size: 0.75rem; color: var(--slate-500);">${this.escapeHtml(d.specialization)}</div>
                    </div>
                  </div>
                  <span class="badge ${
                    d.availability_status === 'available' ? 'badge-success' :
                    d.availability_status === 'in_consultation' ? 'badge-warning' : 'badge-neutral'
                  }">${this.escapeHtml(d.availability_status.replace('_', ' '))}</span>
                </div>
              `).join('')}
            </div>
          </div>
        </div>
      </div>

      ${api.user?.role === 'admin' ? `
        <div class="content-card">
          <div class="card-header">
            <div>
              <h2>System Security & Operational Audit Activity</h2>
              <span style="font-size: 0.775rem; color: var(--slate-400);">Immutable operational telemetry</span>
            </div>
            <button class="btn btn-secondary btn-sm" onclick="App.navigate('admin')">Full Audit Log</button>
          </div>
          <div class="table-responsive">
            <table class="data-table">
              <thead>
                <tr>
                  <th>Timestamp</th>
                  <th>Authorized User</th>
                  <th>Action</th>
                  <th>Module</th>
                  <th>Operational Details</th>
                </tr>
              </thead>
              <tbody>
                ${(overview.recent_activity || []).map(log => `
                  <tr>
                    <td style="color: var(--slate-400); font-size: 0.775rem;">${this.escapeHtml(log.created_at)}</td>
                    <td><strong>${this.escapeHtml(log.user_name || 'System')}</strong> <span style="font-size: 0.7rem; color: var(--slate-400);">(${this.escapeHtml(log.user_role)})</span></td>
                    <td><code>${this.escapeHtml(log.action)}</code></td>
                    <td><span class="badge badge-neutral">${this.escapeHtml(log.module)}</span></td>
                    <td style="color: var(--slate-700); font-size: 0.825rem;">${this.escapeHtml(log.details)}</td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        </div>
      ` : ''}
    `;
  }
};

window.DashboardView = DashboardView;
