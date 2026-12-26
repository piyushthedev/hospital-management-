/**
 * Pharmacy Management, Medicine Box Inventory, Billing POS & Printable Receipt View
 */
const PharmacyView = {
  currentTab: 'inventory', // 'inventory' | 'bills' | 'prescriptions'
  medicinesList: [],
  prescriptionsList: [],
  billsList: [],
  metrics: {},
  _billPatients: [],

  escapeHtml(str) {
    return String(str ?? '').replace(/[&<>"']/g, (ch) => ({
      '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[ch]));
  },

  canManageStock() {
    return ['admin', 'staff', 'pharmacist'].includes(api.user?.role);
  },

  canCreateBill() {
    return ['admin', 'staff', 'pharmacist', 'accountant'].includes(api.user?.role);
  },

  formatMoney(amount) {
    return `$${Number(amount || 0).toFixed(2)}`;
  },

  formatStockBreakdown(med) {
    const qty = Number(med?.stock_quantity || 0);
    const upb = Math.max(1, Number(med?.units_per_box || 1));
    const boxes = Math.floor(qty / upb);
    const loose = qty % upb;
    if (upb <= 1) {
      return `${qty} units`;
    }
    return loose > 0 ? `${boxes} boxes + ${loose} loose` : `${boxes} boxes`;
  },

  getBoxPrice(med) {
    const bp = Number(med?.box_price || 0);
    if (bp > 0) return bp;
    return Number(med?.unit_price || 0) * Math.max(1, Number(med?.units_per_box || 1));
  },

  async render() {
    try {
      const [medRes, rxRes, billsRes, metricsRes] = await Promise.all([
        api.pharmacy.getAllMedicines(),
        api.pharmacy.getAllPrescriptions(),
        api.pharmacy.getAllBills().catch(() => ({ data: [] })),
        api.pharmacy.getMetrics()
      ]);

      this.medicinesList = medRes.data || [];
      this.prescriptionsList = rxRes.data || [];
      this.billsList = billsRes.data || [];
      this.metrics = metricsRes.data || {};
    } catch (err) {
      console.error('Failed to load pharmacy data:', err);
    }

    const m = this.metrics;
    const totalUnits = m.totalStockUnits ?? this.medicinesList.reduce((acc, item) => acc + Number(item.stock_quantity || 0), 0);
    const totalBoxes = m.totalBoxes ?? this.medicinesList.reduce((acc, item) => acc + Math.floor(Number(item.stock_quantity || 0) / Math.max(1, Number(item.units_per_box || 1))), 0);

    return `
      ${api.user?.role === 'pharmacist' ? `
        <div class="content-card">
          <div class="card-header">
            <div>
              <h2>💊 My Department Profile &amp; Work Details</h2>
              <span style="font-size: 0.775rem; color: var(--slate-400);">Pharmacy &amp; Dispensary workspace</span>
            </div>
            <button class="btn btn-primary btn-sm" onclick="PharmacyView.openCreateBillModal()">
              🧾 New Medicine Bill
            </button>
          </div>
          <div class="card-body">
            <div class="patient-meta-grid">
              <div><strong>Name:</strong><br>${this.escapeHtml(api.user?.name || '')}</div>
              <div><strong>Department:</strong><br>Pharmacy &amp; Dispensary</div>
              <div><strong>Role:</strong><br>Chief Pharmacist</div>
              <div class="cell-wrap-break"><strong>Email:</strong><br>${this.escapeHtml(api.user?.email || '')}</div>
              <div class="cell-wrap-break"><strong>Phone:</strong><br>${this.escapeHtml(api.user?.phone || 'N/A')}</div>
              <div><strong>Stock Summary:</strong><br>${totalUnits.toLocaleString()} units • ${totalBoxes.toLocaleString()} boxes</div>
              <div class="patient-meta-full"><strong>Work Responsibilities:</strong> Manage medicine &amp; box inventory, batch/rack locations, stock pricing, dispense doctor prescriptions, generate medicine bills, and print patient bill receipts.</div>
            </div>
          </div>
        </div>
      ` : ''}

      <div class="patients-page-header">
        <div>
          <h2 class="patients-page-title">Pharmacy Management &amp; Medicine Billing</h2>
          <p style="font-size: 0.875rem; color: var(--slate-500);">Medicine details, box/rack inventory tracking, stock pricing, counter billing, and printable bill receipts</p>
        </div>
        <div class="patients-page-actions" style="display: flex; gap: 0.6rem; flex-wrap: wrap;">
          ${this.canCreateBill() ? `
            <button class="btn btn-primary" onclick="PharmacyView.openCreateBillModal()">
              <span>🧾 New Medicine Bill</span>
            </button>
          ` : ''}
          ${this.canManageStock() ? `
            <button class="btn btn-secondary" onclick="PharmacyView.openAddMedicineModal()">
              <span>➕ Add Medicine</span>
            </button>
          ` : ''}
          ${['admin', 'doctor'].includes(api.user?.role) ? `
            <button class="btn btn-secondary" onclick="PharmacyView.openCreatePrescriptionModal()">
              <span>📝 Write Prescription</span>
            </button>
          ` : ''}
        </div>
      </div>

      <!-- Pharmacy KPI Cards -->
      <div class="grid-cards" style="margin-bottom: 1.5rem;">
        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Formulary Medicines</span>
            <div class="stat-icon" style="background: #e0f2fe; color: #0284c7;">💊</div>
          </div>
          <div class="stat-value">${m.totalMedicines ?? this.medicinesList.length}</div>
          <div class="stat-subtitle">${m.inStock ?? 0} in stock • ${(m.lowStock || 0) + (m.outOfStock || 0)} alerts</div>
        </div>

        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Total Stock On Hand</span>
            <div class="stat-icon" style="background: #dcfce7; color: #15803d;">📦</div>
          </div>
          <div class="stat-value">${totalUnits.toLocaleString()}</div>
          <div class="stat-subtitle">${totalBoxes.toLocaleString()} full boxes available</div>
        </div>

        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Inventory Stock Value</span>
            <div class="stat-icon" style="background: #e0e7ff; color: #4338ca;">🏷️</div>
          </div>
          <div class="stat-value">${this.formatMoney(m.inventoryValue || 0)}</div>
          <div class="stat-subtitle">At current unit MRP pricing</div>
        </div>

        <div class="stat-card">
          <div class="stat-card-header">
            <span class="stat-title">Pharmacy Bills</span>
            <div class="stat-icon" style="background: #fef3c7; color: #d97706;">🧾</div>
          </div>
          <div class="stat-value">${m.totalBills ?? this.billsList.length}</div>
          <div class="stat-subtitle">Collected: ${this.formatMoney(m.billsRevenue || 0)}</div>
        </div>
      </div>

      <!-- Tab Switcher -->
      <div style="display: flex; gap: 0.5rem; flex-wrap: wrap; margin-bottom: 1.5rem; border-bottom: 1px solid var(--border-color); padding-bottom: 0.5rem;">
        <button id="pharm-tab-btn-inventory" class="btn ${this.currentTab === 'inventory' ? 'btn-primary' : 'btn-secondary'}" style="border-radius: 9999px; padding: 0.42rem 1rem; font-size: 0.825rem;" onclick="PharmacyView.switchTab('inventory')">
          💊 Medicines &amp; Box Stock (${this.medicinesList.length})
        </button>
        <button id="pharm-tab-btn-bills" class="btn ${this.currentTab === 'bills' ? 'btn-primary' : 'btn-secondary'}" style="border-radius: 9999px; padding: 0.42rem 1rem; font-size: 0.825rem;" onclick="PharmacyView.switchTab('bills')">
          🧾 Bills &amp; Receipts (${this.billsList.length})
        </button>
        <button id="pharm-tab-btn-prescriptions" class="btn ${this.currentTab === 'prescriptions' ? 'btn-primary' : 'btn-secondary'}" style="border-radius: 9999px; padding: 0.42rem 1rem; font-size: 0.825rem;" onclick="PharmacyView.switchTab('prescriptions')">
          📝 Prescriptions (${this.prescriptionsList.length})
        </button>
      </div>

      <div id="pharmacy-tab-content">
        ${this.currentTab === 'inventory' ? this.renderInventorySection() : this.currentTab === 'bills' ? this.renderBillsSection() : this.renderPrescriptionsTable()}
      </div>
    `;
  },

  switchTab(tab) {
    this.currentTab = tab;
    const content = document.getElementById('pharmacy-tab-content');
    const btns = {
      inventory: document.getElementById('pharm-tab-btn-inventory'),
      bills: document.getElementById('pharm-tab-btn-bills'),
      prescriptions: document.getElementById('pharm-tab-btn-prescriptions')
    };
    Object.entries(btns).forEach(([key, el]) => {
      if (el) el.className = `btn ${key === tab ? 'btn-primary' : 'btn-secondary'}`;
    });
    if (content) {
      content.innerHTML = tab === 'inventory'
        ? this.renderInventorySection()
        : tab === 'bills'
          ? this.renderBillsSection()
          : this.renderPrescriptionsTable();
    }
  },

  renderInventorySection() {
    const categories = Array.from(new Set(this.medicinesList.map(m => m.category).filter(Boolean))).sort();
    return `
      <div class="filter-bar">
        <div class="search-input-wrapper">
          <span class="search-icon">🔍</span>
          <input type="text" id="pharm-med-search" class="search-input" placeholder="Search medicine, generic, batch #, rack/box, or manufacturer..." oninput="PharmacyView.filterInventory()">
        </div>
        <div class="patient-filter-group">
          <select id="pharm-med-category" class="select-filter" onchange="PharmacyView.filterInventory()">
            <option value="">All Categories</option>
            ${categories.map(c => `<option value="${this.escapeHtml(c)}">${this.escapeHtml(c)}</option>`).join('')}
          </select>
          <select id="pharm-med-status" class="select-filter" onchange="PharmacyView.filterInventory()">
            <option value="">All Stock Status</option>
            <option value="in_stock">In Stock</option>
            <option value="low_stock">Low Stock</option>
            <option value="out_of_stock">Out of Stock</option>
          </select>
        </div>
      </div>
      <div id="pharm-inventory-table-wrap">
        ${this.renderInventoryTable(this.medicinesList)}
      </div>
    `;
  },

  filterInventory() {
    const search = (document.getElementById('pharm-med-search')?.value || '').toLowerCase().trim();
    const cat = document.getElementById('pharm-med-category')?.value || '';
    const status = document.getElementById('pharm-med-status')?.value || '';

    const filtered = this.medicinesList.filter(med => {
      const matchSearch = !search ||
        [med.name, med.generic_name, med.manufacturer, med.batch_number, med.rack_location, med.category]
          .some(v => String(v || '').toLowerCase().includes(search));
      const matchCat = !cat || med.category === cat;
      const matchStatus = !status || med.status === status;
      return matchSearch && matchCat && matchStatus;
    });
    const wrap = document.getElementById('pharm-inventory-table-wrap');
    if (wrap) wrap.innerHTML = this.renderInventoryTable(filtered);
  },

  renderInventoryTable(list) {
    if (!list || list.length === 0) {
      return `
        <div class="content-card" style="padding: 3rem 1.5rem; text-align: center; color: var(--slate-400);">
          <div style="font-size: 2.2rem; margin-bottom: 0.4rem;">💊</div>
          <div style="font-weight: 700; color: var(--slate-700);">No matching medicines found</div>
          <p style="font-size: 0.85rem; margin: 0.3rem 0 1rem;">Add a medicine with box details and stock pricing to begin.</p>
          ${this.canManageStock() ? `<button class="btn btn-primary btn-sm" onclick="PharmacyView.openAddMedicineModal()">➕ Add Medicine</button>` : ''}
        </div>
      `;
    }

    return `
      <div class="content-card">
        <div class="table-responsive">
          <table class="data-table">
            <thead>
              <tr>
                <th>Medicine Details</th>
                <th>Box / Rack Details</th>
                <th>Stock Available</th>
                <th>Price (Unit / Box)</th>
                <th>Status</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              ${list.map(med => {
                let badgeClass = 'badge-success';
                let statusLabel = 'In Stock';
                if (med.status === 'low_stock') {
                  badgeClass = 'badge-warning';
                  statusLabel = 'Low Stock';
                } else if (med.status === 'out_of_stock') {
                  badgeClass = 'badge-danger';
                  statusLabel = 'Out of Stock';
                }
                const upb = Math.max(1, Number(med.units_per_box || 1));
                const boxPrice = this.getBoxPrice(med);

                return `
                  <tr>
                    <td>
                      <div style="font-weight: 800; color: var(--slate-900);">${this.escapeHtml(med.name)}</div>
                      <div style="font-size: 0.76rem; color: var(--slate-500);">${this.escapeHtml(med.generic_name || '—')}</div>
                      <div style="display: flex; flex-wrap: wrap; gap: 0.3rem; margin-top: 0.25rem;">
                        <span class="badge badge-info">${this.escapeHtml(med.category)}</span>
                        <span style="font-size: 0.72rem; color: var(--slate-500);">${this.escapeHtml(med.dosage_form || 'Tablet')}</span>
                      </div>
                      ${med.manufacturer ? `<div style="font-size: 0.71rem; color: var(--slate-400); margin-top: 2px;">Mfr: ${this.escapeHtml(med.manufacturer)}</div>` : ''}
                    </td>
                    <td>
                      <div class="pharm-box-pill">🗄️ ${this.escapeHtml(med.rack_location || 'Rack Unassigned')}</div>
                      <div style="font-size: 0.74rem; color: var(--slate-600); margin-top: 3px;">Batch: <strong>${this.escapeHtml(med.batch_number || '—')}</strong></div>
                      <div style="font-size: 0.74rem; color: var(--slate-600);">Pack: <strong>${upb} units / box</strong></div>
                      <div style="font-size: 0.72rem; color: var(--slate-500);">Exp: ${this.escapeHtml(med.expiry_date || 'N/A')}</div>
                    </td>
                    <td>
                      <div style="font-weight: 800; font-size: 1.02rem; color: ${med.stock_quantity <= med.reorder_level ? 'var(--danger)' : 'var(--slate-900)'};">
                        ${med.stock_quantity} units
                      </div>
                      <div style="font-size: 0.75rem; font-weight: 700; color: var(--primary);">${this.escapeHtml(this.formatStockBreakdown(med))}</div>
                      <div style="font-size: 0.7rem; color: var(--slate-400);">Reorder at ${med.reorder_level} units</div>
                    </td>
                    <td>
                      <div style="font-size: 0.88rem; font-weight: 800; color: var(--slate-900);">${this.formatMoney(med.unit_price)} <span style="font-weight: 500; font-size: 0.72rem; color: var(--slate-500);">/ unit</span></div>
                      <div style="font-size: 0.78rem; font-weight: 700; color: #0369a1;">${this.formatMoney(boxPrice)} <span style="font-weight: 500; font-size: 0.7rem; color: var(--slate-500);">/ box</span></div>
                    </td>
                    <td>
                      <span class="badge ${badgeClass}">${statusLabel}</span>
                    </td>
                    <td>
                      <div style="display: flex; gap: 0.35rem; flex-wrap: wrap;">
                        ${this.canManageStock() ? `
                          <button class="btn btn-secondary btn-sm" onclick="PharmacyView.openEditMedicineModal('${this.escapeHtml(med.id)}')" title="Edit Medicine & Box Details">
                            ✏️ Edit
                          </button>
                          <button class="btn btn-secondary btn-sm" onclick="PharmacyView.openAdjustStockModal('${this.escapeHtml(med.id)}')" title="Adjust Stock (Boxes or Units)">
                            📦 Stock
                          </button>
                        ` : ''}
                        ${this.canCreateBill() && med.stock_quantity > 0 ? `
                          <button class="btn btn-primary btn-sm" onclick="PharmacyView.openCreateBillModal({ medicineId: '${this.escapeHtml(med.id)}' })" title="Bill this Medicine">
                            🧾 Bill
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

  renderBillsSection() {
    return `
      <div class="filter-bar">
        <div class="search-input-wrapper">
          <span class="search-icon">🔍</span>
          <input type="text" id="pharm-bill-search" class="search-input" placeholder="Search by bill ID, invoice ID, customer name, or phone..." oninput="PharmacyView.filterBills()">
        </div>
        ${this.canCreateBill() ? `
          <button class="btn btn-primary btn-sm" onclick="PharmacyView.openCreateBillModal()">🧾 New Medicine Bill</button>
        ` : ''}
      </div>
      <div id="pharm-bills-table-wrap">
        ${this.renderBillsTable(this.billsList)}
      </div>
    `;
  },

  filterBills() {
    const search = (document.getElementById('pharm-bill-search')?.value || '').toLowerCase().trim();
    const filtered = this.billsList.filter(b =>
      !search || [b.id, b.invoice_id, b.patient_name, b.patient_id, b.customer_phone]
        .some(v => String(v || '').toLowerCase().includes(search))
    );
    const wrap = document.getElementById('pharm-bills-table-wrap');
    if (wrap) wrap.innerHTML = this.renderBillsTable(filtered);
  },

  renderBillsTable(list) {
    if (!list || list.length === 0) {
      return `
        <div class="content-card" style="padding: 3rem 1.5rem; text-align: center; color: var(--slate-400);">
          <div style="font-size: 2.2rem; margin-bottom: 0.4rem;">🧾</div>
          <div style="font-weight: 700; color: var(--slate-700);">No pharmacy bills generated yet</div>
          <p style="font-size: 0.85rem; margin: 0.3rem 0 1rem;">Create a medicine bill to deduct stock and print the receipt.</p>
          ${this.canCreateBill() ? `<button class="btn btn-primary btn-sm" onclick="PharmacyView.openCreateBillModal()">🧾 Create First Bill</button>` : ''}
        </div>
      `;
    }

    return `
      <div class="content-card">
        <div class="table-responsive">
          <table class="data-table">
            <thead>
              <tr>
                <th>Bill / Invoice #</th>
                <th>Customer / Patient</th>
                <th>Medicines Sold</th>
                <th>Total / Paid</th>
                <th>Payment</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              ${list.map(b => {
                const items = Array.isArray(b.items) ? b.items : [];
                const statusCls = b.payment_status === 'paid' ? 'badge-success' : b.payment_status === 'partially_paid' ? 'badge-warning' : 'badge-danger';
                return `
                  <tr>
                    <td>
                      <div style="font-weight: 800; color: var(--slate-900);">${this.escapeHtml(b.id)}</div>
                      <div style="font-size: 0.72rem; color: var(--primary); font-weight: 700;">${this.escapeHtml(b.invoice_id || '')}</div>
                      <div style="font-size: 0.7rem; color: var(--slate-400);">${this.escapeHtml((b.created_at || '').split(' ')[0])}</div>
                    </td>
                    <td>
                      <div style="font-weight: 700; color: var(--slate-800);">${this.escapeHtml(b.patient_name)}</div>
                      <div style="font-size: 0.72rem; color: var(--slate-500);">${this.escapeHtml(b.patient_id)} ${b.customer_phone ? `• ${this.escapeHtml(b.customer_phone)}` : ''}</div>
                    </td>
                    <td>
                      <div style="font-size: 0.78rem; color: var(--slate-700);">
                        ${items.slice(0, 3).map(it => `<div>• <strong>${this.escapeHtml(it.medicine_name)}</strong> (${it.quantity} ${it.sale_mode === 'box' ? (it.quantity === 1 ? 'box' : 'boxes') : 'units'})</div>`).join('')}
                        ${items.length > 3 ? `<div style="font-size: 0.72rem; color: var(--slate-400);">+${items.length - 3} more item(s)</div>` : ''}
                      </div>
                    </td>
                    <td>
                      <div style="font-weight: 800; color: var(--slate-900);">${this.formatMoney(b.total_amount)}</div>
                      <div style="font-size: 0.74rem; color: var(--slate-500);">Paid: ${this.formatMoney(b.paid_amount)}</div>
                    </td>
                    <td>
                      <span class="badge ${statusCls}">${this.escapeHtml(String(b.payment_status || 'paid').replace('_', ' '))}</span>
                      <div style="font-size: 0.71rem; color: var(--slate-500); margin-top: 2px; text-transform: uppercase;">${this.escapeHtml(b.payment_method || 'cash')}</div>
                    </td>
                    <td>
                      <button class="btn btn-primary btn-sm" onclick="PharmacyView.viewBillReceipt('${this.escapeHtml(b.id)}')">
                        🖨️ Receipt
                      </button>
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

  renderPrescriptionsTable() {
    if (!this.prescriptionsList || this.prescriptionsList.length === 0) {
      return `
        <div class="content-card" style="padding: 3rem; text-align: center; color: var(--slate-400);">
          <div style="font-size: 2.5rem; margin-bottom: 0.5rem;">📋</div>
          <div style="font-weight: 700; color: var(--slate-700);">No prescriptions on file</div>
          <p style="font-size: 0.85rem; margin-top: 0.25rem;">Physicians can write digital prescriptions linked to patients</p>
        </div>
      `;
    }

    return `
      <div class="content-card">
        <div class="table-responsive">
          <table class="data-table">
            <thead>
              <tr>
                <th>Rx ID</th>
                <th>Patient</th>
                <th>Prescribing Physician</th>
                <th>Diagnosis</th>
                <th>Prescribed Medication Items</th>
                <th>Status</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              ${this.prescriptionsList.map(rx => {
                let badgeClass = 'badge-warning';
                let statusLabel = 'Pending';
                if (rx.status === 'dispensed') {
                  badgeClass = 'badge-success';
                  statusLabel = 'Dispensed';
                } else if (rx.status === 'cancelled') {
                  badgeClass = 'badge-secondary';
                  statusLabel = 'Cancelled';
                }

                return `
                  <tr>
                    <td><strong>${this.escapeHtml(rx.id)}</strong></td>
                    <td>
                      <div style="font-weight: 700; color: var(--slate-800);">${this.escapeHtml(rx.patient_name)}</div>
                      <div style="font-size: 0.75rem; color: var(--slate-400);">ID: ${this.escapeHtml(rx.patient_id)}</div>
                    </td>
                    <td>${this.escapeHtml(rx.doctor_name)}</td>
                    <td style="max-width: 180px;">
                      <div style="font-size: 0.825rem; color: var(--slate-700); text-overflow: ellipsis; overflow: hidden; white-space: nowrap;" title="${this.escapeHtml(rx.diagnosis || '')}">
                        ${this.escapeHtml(rx.diagnosis || 'General prescription')}
                      </div>
                    </td>
                    <td>
                      <div style="font-size: 0.8rem; color: var(--slate-800);">
                        ${(rx.items || []).map(i => `<div>• <strong>${this.escapeHtml(i.medicine_name)}</strong> (${i.quantity} qty, ${this.escapeHtml(i.dosage)})</div>`).join('')}
                      </div>
                    </td>
                    <td>
                      <span class="badge ${badgeClass}">${statusLabel}</span>
                      ${rx.dispensed_by ? `
                        <div style="font-size: 0.7rem; color: var(--slate-400); margin-top: 0.2rem;">By: ${this.escapeHtml(rx.dispensed_by.split(' ')[0])}</div>
                      ` : ''}
                    </td>
                    <td>
                      <div style="display: flex; gap: 0.35rem; flex-wrap: wrap;">
                        <button class="btn btn-secondary btn-sm" onclick="PharmacyView.viewRxDetails('${this.escapeHtml(rx.id)}')">
                          👁️ View
                        </button>
                        ${rx.status === 'pending' && this.canManageStock() ? `
                          <button class="btn btn-primary btn-sm" onclick="PharmacyView.dispenseRx('${this.escapeHtml(rx.id)}')">
                            ✓ Dispense
                          </button>
                        ` : ''}
                        ${this.canCreateBill() && rx.status !== 'cancelled' ? `
                          <button class="btn btn-secondary btn-sm" onclick="PharmacyView.openCreateBillModal({ rxId: '${this.escapeHtml(rx.id)}' })">
                            🧾 Bill Rx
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

  // --- Add / Edit Medicine (with Box, Rack, Batch, Price Calculator) ---
  openAddMedicineModal() {
    this.openMedicineFormModal(null);
  },

  openEditMedicineModal(medId) {
    const med = this.medicinesList.find(m => m.id === medId);
    if (!med) return;
    this.openMedicineFormModal(med);
  },

  openMedicineFormModal(med) {
    const isEdit = Boolean(med);
    const upb = Math.max(1, Number(med?.units_per_box || 100));
    const stock = Number(med?.stock_quantity ?? (isEdit ? 0 : 500));
    const boxes = med?.box_count !== undefined && med?.box_count !== null ? Number(med.box_count) : Math.floor(stock / upb);
    const unitPrice = Number(med?.unit_price ?? 1.5);
    const boxPrice = Number(med?.box_price || unitPrice * upb);
    const categories = ['Cardiovascular', 'Antibiotics', 'Analgesics', 'Endocrine', 'Gastrointestinal', 'Respiratory', 'Vitamins & Supplements', 'General'];
    const forms = ['Tablet', 'Capsule', 'Syrup / Liquid', 'IV Injection', 'Ointment', 'Inhaler', 'Drops'];

    App.showDynamicModal(`
      <div class="modal-header">
        <div>
          <h3>${isEdit ? `Edit Medicine: ${this.escapeHtml(med.name)}` : 'Add Medicine & Box Details'}</h3>
          <p class="modal-subtitle">Track brand details, box/rack location, pack size, stock count, and box/unit pricing</p>
        </div>
        <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
      </div>
      <form class="modal-form" onsubmit="PharmacyView.submitMedicineForm(event, ${isEdit ? `'${this.escapeHtml(med.id)}'` : 'null'})">
        <div class="modal-body register-patient-body">
          <div class="form-section-card">
            <div class="form-section-heading">💊 Medicine Details</div>
            <div class="form-grid register-patient-grid">
              <div class="form-group">
                <label class="form-label" for="med-name">Commercial Brand Name *</label>
                <input type="text" id="med-name" class="form-input" value="${this.escapeHtml(med?.name || '')}" placeholder="e.g. Zithromax 250mg" required>
              </div>
              <div class="form-group">
                <label class="form-label" for="med-generic">Generic / Salt Name *</label>
                <input type="text" id="med-generic" class="form-input" value="${this.escapeHtml(med?.generic_name || '')}" placeholder="e.g. Azithromycin" required>
              </div>
              <div class="form-group">
                <label class="form-label" for="med-manufacturer">Manufacturer / Company</label>
                <input type="text" id="med-manufacturer" class="form-input" value="${this.escapeHtml(med?.manufacturer || '')}" placeholder="e.g. Pfizer, Cipla, Sun Pharma">
              </div>
              <div class="form-group">
                <label class="form-label" for="med-category">Category</label>
                <select id="med-category" class="form-select">
                  ${categories.map(c => `<option value="${c}" ${(med?.category || 'General') === c ? 'selected' : ''}>${c}</option>`).join('')}
                </select>
              </div>
              <div class="form-group" style="margin-bottom: 0;">
                <label class="form-label" for="med-form">Dosage Form</label>
                <select id="med-form" class="form-select">
                  ${forms.map(f => `<option value="${f}" ${(med?.dosage_form || 'Tablet') === f ? 'selected' : ''}>${f}</option>`).join('')}
                </select>
              </div>
              <div class="form-group" style="margin-bottom: 0;">
                <label class="form-label" for="med-expiry">Expiry Date</label>
                <input type="date" id="med-expiry" class="form-input" value="${this.escapeHtml(med?.expiry_date || '2028-12-31')}">
              </div>
            </div>
          </div>

          <div class="form-section-card">
            <div class="form-section-heading">📦 Medicine Box &amp; Stock Details</div>
            <div class="form-grid register-patient-grid">
              <div class="form-group">
                <label class="form-label" for="med-batch">Batch / Lot Number</label>
                <input type="text" id="med-batch" class="form-input" value="${this.escapeHtml(med?.batch_number || '')}" placeholder="e.g. BTH-2026-09">
              </div>
              <div class="form-group">
                <label class="form-label" for="med-rack">Rack / Box Location</label>
                <input type="text" id="med-rack" class="form-input" value="${this.escapeHtml(med?.rack_location || '')}" placeholder="e.g. Rack A • Box 12">
              </div>
              <div class="form-group">
                <label class="form-label" for="med-boxes">Number of Boxes</label>
                <input type="number" id="med-boxes" class="form-input" min="0" value="${boxes}" oninput="PharmacyView.syncBoxStockCalc('box')">
              </div>
              <div class="form-group">
                <label class="form-label" for="med-upb">Units Per Box</label>
                <input type="number" id="med-upb" class="form-input" min="1" value="${upb}" oninput="PharmacyView.syncBoxStockCalc('box')">
              </div>
              <div class="form-group" style="margin-bottom: 0;">
                <label class="form-label" for="med-stock">Total Units In Stock *</label>
                <input type="number" id="med-stock" class="form-input" min="0" value="${stock}" required oninput="PharmacyView.syncBoxStockCalc('unit')">
              </div>
              <div class="form-group" style="margin-bottom: 0;">
                <label class="form-label" for="med-reorder">Low-Stock Reorder Alert (Units)</label>
                <input type="number" id="med-reorder" class="form-input" min="0" value="${med?.reorder_level ?? 30}" required>
              </div>
            </div>
            <div id="med-stock-preview" class="pharm-calc-note">
              ${boxes} boxes × ${upb} units/box = <strong>${stock} total units</strong>
            </div>
          </div>

          <div class="form-section-card">
            <div class="form-section-heading">🏷️ Medicine Pricing</div>
            <div class="form-grid register-patient-grid">
              <div class="form-group" style="margin-bottom: 0;">
                <label class="form-label" for="med-box-price">Price Per Box ($)</label>
                <input type="number" id="med-box-price" class="form-input" min="0" step="0.01" value="${boxPrice.toFixed(2)}" oninput="PharmacyView.syncBoxPriceCalc('box')">
              </div>
              <div class="form-group" style="margin-bottom: 0;">
                <label class="form-label" for="med-price">Price Per Unit ($) *</label>
                <input type="number" id="med-price" class="form-input" min="0" step="0.01" value="${unitPrice.toFixed(2)}" required oninput="PharmacyView.syncBoxPriceCalc('unit')">
              </div>
            </div>
          </div>
        </div>
        <div class="modal-footer modal-footer-stacked-mobile">
          <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
          <button type="submit" class="btn btn-primary">${isEdit ? 'Save Medicine Changes' : 'Add Medicine to Stock'}</button>
        </div>
      </form>
    `, { wide: true });
  },

  syncBoxStockCalc(source) {
    const boxesEl = document.getElementById('med-boxes');
    const upbEl = document.getElementById('med-upb');
    const stockEl = document.getElementById('med-stock');
    const preview = document.getElementById('med-stock-preview');
    const upb = Math.max(1, parseInt(upbEl?.value || '1', 10) || 1);
    let boxes = Math.max(0, parseInt(boxesEl?.value || '0', 10) || 0);
    let stock = Math.max(0, parseInt(stockEl?.value || '0', 10) || 0);

    if (source === 'box') {
      stock = boxes * upb;
      if (stockEl) stockEl.value = String(stock);
    } else {
      boxes = Math.floor(stock / upb);
      if (boxesEl) boxesEl.value = String(boxes);
    }
    const loose = stock % upb;
    if (preview) {
      preview.innerHTML = `${boxes} full box${boxes === 1 ? '' : 'es'} × ${upb} units/box${loose ? ` + ${loose} loose unit${loose === 1 ? '' : 's'}` : ''} = <strong>${stock} total units</strong>`;
    }
  },

  syncBoxPriceCalc(source) {
    const upb = Math.max(1, parseInt(document.getElementById('med-upb')?.value || '1', 10) || 1);
    const boxPriceEl = document.getElementById('med-box-price');
    const unitPriceEl = document.getElementById('med-price');
    if (source === 'box') {
      const bp = parseFloat(boxPriceEl?.value || '0') || 0;
      if (unitPriceEl) unitPriceEl.value = (bp / upb).toFixed(2);
    } else {
      const up = parseFloat(unitPriceEl?.value || '0') || 0;
      if (boxPriceEl) boxPriceEl.value = (up * upb).toFixed(2);
    }
  },

  async submitMedicineForm(e, medId) {
    e.preventDefault();
    const data = {
      name: document.getElementById('med-name').value.trim(),
      generic_name: document.getElementById('med-generic').value.trim(),
      manufacturer: document.getElementById('med-manufacturer').value.trim(),
      category: document.getElementById('med-category').value,
      dosage_form: document.getElementById('med-form').value,
      expiry_date: document.getElementById('med-expiry').value,
      batch_number: document.getElementById('med-batch').value.trim(),
      rack_location: document.getElementById('med-rack').value.trim(),
      box_count: parseInt(document.getElementById('med-boxes').value, 10) || 0,
      units_per_box: Math.max(1, parseInt(document.getElementById('med-upb').value, 10) || 1),
      stock_quantity: parseInt(document.getElementById('med-stock').value, 10) || 0,
      reorder_level: parseInt(document.getElementById('med-reorder').value, 10) || 0,
      box_price: parseFloat(document.getElementById('med-box-price').value) || 0,
      unit_price: parseFloat(document.getElementById('med-price').value) || 0
    };

    try {
      if (medId) {
        await api.pharmacy.updateMedicine(medId, data);
        showToast('Medicine and box details updated!', 'success');
      } else {
        await api.pharmacy.createMedicine(data);
        showToast('Medicine added to pharmacy stock!', 'success');
      }
      App.closeActiveModal();
      App.navigate('pharmacy');
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  // --- Stock Adjustment (Units or Boxes) ---
  openAdjustStockModal(medId) {
    const med = this.medicinesList.find(m => m.id === medId);
    if (!med) return;
    const upb = Math.max(1, Number(med.units_per_box || 1));

    App.showDynamicModal(`
      <div class="modal-header">
        <h3>Adjust Stock: ${this.escapeHtml(med.name)}</h3>
        <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
      </div>
      <form class="modal-form" onsubmit="PharmacyView.submitAdjustStock(event, '${this.escapeHtml(med.id)}')">
        <div class="modal-body">
          <div style="background: var(--slate-50); padding: 0.75rem 1rem; border-radius: var(--radius-sm); margin-bottom: 1rem; font-size: 0.85rem;">
            <strong>Current Stock:</strong> <span style="font-size: 1.05rem; font-weight: 800; color: var(--primary);">${med.stock_quantity} units</span> (${this.escapeHtml(this.formatStockBreakdown(med))})<br>
            <span style="font-size: 0.76rem; color: var(--slate-500);">Pack: ${upb} units/box • Rack: ${this.escapeHtml(med.rack_location || 'Unassigned')} • Batch: ${this.escapeHtml(med.batch_number || '—')}</span>
          </div>

          <div class="form-grid register-patient-grid">
            <div class="form-group">
              <label class="form-label" for="adj-mode">Adjust By</label>
              <select id="adj-mode" class="form-select">
                <option value="box">Boxes (1 box = ${upb} units)</option>
                <option value="unit">Individual Units</option>
              </select>
            </div>
            <div class="form-group">
              <label class="form-label" for="adj-amount">Adjustment (+/-) *</label>
              <input type="number" id="adj-amount" class="form-input" placeholder="e.g. 5 or -2" required>
            </div>
          </div>

          <div class="form-group" style="margin-bottom: 0;">
            <label class="form-label" for="adj-reason">Adjustment Reason</label>
            <select id="adj-reason" class="form-select">
              <option value="New Shipment Received">New Shipment Received</option>
              <option value="Inventory Audit Reconciliation">Inventory Audit Reconciliation</option>
              <option value="Ward Emergency Transfer">Ward Emergency Transfer</option>
              <option value="Expired / Damaged Batch Disposal">Expired / Damaged Batch Disposal</option>
            </select>
          </div>
        </div>
        <div class="modal-footer modal-footer-stacked-mobile">
          <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
          <button type="submit" class="btn btn-primary">Update Stock Level</button>
        </div>
      </form>
    `);
  },

  async submitAdjustStock(e, medId) {
    e.preventDefault();
    const adjustment = parseInt(document.getElementById('adj-amount').value, 10);
    const adjustment_mode = document.getElementById('adj-mode').value;
    const reason = document.getElementById('adj-reason').value;

    try {
      await api.pharmacy.adjustStock(medId, { adjustment, adjustment_mode, reason });
      showToast('Medication stock updated!', 'success');
      App.closeActiveModal();
      App.navigate('pharmacy');
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  // --- Pharmacy Billing POS (Multi-Item Box/Unit Sale) ---
  async openCreateBillModal(options = {}) {
    try {
      const [patRes, medRes] = await Promise.all([
        api.patients.getAll().catch(() => ({ data: [] })),
        api.pharmacy.getAllMedicines()
      ]);
      this._billPatients = patRes.data || [];
      this.medicinesList = medRes.data || [];

      const rx = options.rxId ? this.prescriptionsList.find(p => p.id === options.rxId) : null;
      const inStockMeds = this.medicinesList.filter(m => Number(m.stock_quantity || 0) > 0);
      if (!inStockMeds.length) {
        showToast('No medicines currently in stock to bill.', 'warning');
        return;
      }

      const prePatientId = rx?.patient_id || (this._billPatients[0]?.id || 'WALK-IN');
      const initialLines = rx?.items?.length
        ? rx.items.map(it => ({ medicine_id: it.medicine_id, sale_mode: 'unit', quantity: it.quantity || 1 }))
        : [{ medicine_id: options.medicineId || inStockMeds[0].id, sale_mode: 'unit', quantity: 1 }];

      App.showDynamicModal(`
        <div class="modal-header">
          <div>
            <h3>🧾 Generate Pharmacy Medicine Bill</h3>
            <p class="modal-subtitle">Sell by unit or box • Stock deducts automatically • Generates printable receipt</p>
          </div>
          <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
        </div>
        <form class="modal-form" onsubmit="PharmacyView.submitCreateBill(event)">
          <input type="hidden" id="pharm-bill-rx-id" value="${this.escapeHtml(rx?.id || '')}">
          <div class="modal-body register-patient-body">
            <div class="form-section-card">
              <div class="form-section-heading">👤 Customer / Registered Patient</div>
              <div class="form-grid register-patient-grid">
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="pharm-bill-patient">Select Patient or Walk-In *</label>
                  <select id="pharm-bill-patient" class="form-select" onchange="PharmacyView.onBillPatientChange()">
                    ${this._billPatients.map(p => `<option value="${this.escapeHtml(p.id)}" ${p.id === prePatientId ? 'selected' : ''}>${this.escapeHtml(p.name)} (${this.escapeHtml(p.id)})</option>`).join('')}
                    <option value="WALK-IN" ${prePatientId === 'WALK-IN' ? 'selected' : ''}>Walk-In Customer (Unregistered)</option>
                  </select>
                </div>
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="pharm-bill-phone">Phone Number</label>
                  <input type="tel" id="pharm-bill-phone" class="form-input" placeholder="Contact number on receipt">
                </div>
              </div>
              <div id="pharm-bill-walkin-wrap" style="display: ${prePatientId === 'WALK-IN' ? 'block' : 'none'}; margin-top: 0.7rem;">
                <label class="form-label" for="pharm-bill-customer-name">Walk-In Customer Name *</label>
                <input type="text" id="pharm-bill-customer-name" class="form-input" placeholder="Full name for bill receipt">
              </div>
            </div>

            <div class="form-section-card">
              <div style="display: flex; justify-content: space-between; align-items: center; gap: 0.5rem; flex-wrap: wrap; margin-bottom: 0.65rem;">
                <div class="form-section-heading" style="margin-bottom: 0;">💊 Medicine Items &amp; Pricing</div>
                <button type="button" class="btn btn-secondary btn-sm" onclick="PharmacyView.addBillLine()">➕ Add Medicine</button>
              </div>
              <div class="pharm-bill-head">
                <span>Medicine (Available Stock)</span>
                <span>Sell By</span>
                <span>Qty</span>
                <span>Rate / Line Total</span>
                <span></span>
              </div>
              <div id="pharm-bill-lines" class="pharm-bill-lines">
                ${initialLines.map((ln, idx) => this.renderBillLineHtml(idx, ln)).join('')}
              </div>
            </div>

            <div class="form-section-card">
              <div class="form-section-heading">💳 Discount, Tax &amp; Payment</div>
              <div class="form-grid register-patient-grid" style="margin-bottom: 0.75rem;">
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="pharm-bill-discount">Discount (%)</label>
                  <input type="number" id="pharm-bill-discount" class="form-input" min="0" max="100" step="0.5" value="0" oninput="PharmacyView.recalcBillTotals()">
                </div>
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="pharm-bill-tax">Tax / GST (%)</label>
                  <input type="number" id="pharm-bill-tax" class="form-input" min="0" max="50" step="0.5" value="5" oninput="PharmacyView.recalcBillTotals()">
                </div>
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="pharm-bill-method">Payment Method</label>
                  <select id="pharm-bill-method" class="form-select">
                    <option value="cash">Cash</option>
                    <option value="upi">UPI / QR</option>
                    <option value="credit_card">Credit / Debit Card</option>
                    <option value="insurance">Insurance Claim</option>
                    <option value="bank_transfer">Bank Transfer</option>
                  </select>
                </div>
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="pharm-bill-paid">Amount Paid Now ($)</label>
                  <input type="number" id="pharm-bill-paid" class="form-input" min="0" step="0.01" placeholder="Auto = Grand Total" oninput="PharmacyView.recalcBillTotals(true)">
                </div>
              </div>
              <div id="pharm-bill-summary" class="pharm-bill-summary"></div>
            </div>

            <div class="form-group" style="margin-bottom: 0;">
              <label class="form-label" for="pharm-bill-notes">Receipt Notes / Instructions</label>
              <input type="text" id="pharm-bill-notes" class="form-input" placeholder="e.g. Take medicines after meals">
            </div>
          </div>
          <div class="modal-footer modal-footer-stacked-mobile">
            <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
            <button type="submit" id="pharm-bill-submit-btn" class="btn btn-primary">🧾 Generate Bill &amp; Print Receipt</button>
          </div>
        </form>
      `, { wide: true });

      this.onBillPatientChange();
      this.recalcBillTotals();
    } catch (err) {
      showToast(`Failed to open billing: ${err.message}`, 'error');
    }
  },

  renderBillLineHtml(idx, line = {}) {
    const selectedMedId = line.medicine_id || this.medicinesList.find(m => m.stock_quantity > 0)?.id || '';
    const mode = line.sale_mode || 'unit';
    const qty = Math.max(1, Number(line.quantity || 1));
    return `
      <div class="pharm-bill-row" data-line-idx="${idx}">
        <select class="form-select pharm-line-med" onchange="PharmacyView.recalcBillTotals()">
          ${this.medicinesList.map(m => `<option value="${this.escapeHtml(m.id)}" ${m.id === selectedMedId ? 'selected' : ''} ${m.stock_quantity <= 0 ? 'disabled' : ''}>${this.escapeHtml(m.name)} — ${m.stock_quantity} units (${this.escapeHtml(this.formatStockBreakdown(m))})</option>`).join('')}
        </select>
        <select class="form-select pharm-line-mode" onchange="PharmacyView.recalcBillTotals()">
          <option value="unit" ${mode === 'unit' ? 'selected' : ''}>Unit</option>
          <option value="box" ${mode === 'box' ? 'selected' : ''}>Box</option>
        </select>
        <input type="number" class="form-input pharm-line-qty" min="1" value="${qty}" oninput="PharmacyView.recalcBillTotals()">
        <div class="pharm-line-total">$0.00</div>
        <button type="button" class="btn btn-secondary btn-sm labsmart-row-del" onclick="PharmacyView.removeBillLine(this)" title="Remove line">✕</button>
      </div>
    `;
  },

  addBillLine() {
    const container = document.getElementById('pharm-bill-lines');
    if (!container) return;
    const idx = container.querySelectorAll('.pharm-bill-row').length;
    const wrap = document.createElement('div');
    wrap.innerHTML = this.renderBillLineHtml(idx);
    container.appendChild(wrap.firstElementChild);
    this.recalcBillTotals();
  },

  removeBillLine(btn) {
    const container = document.getElementById('pharm-bill-lines');
    if (container && container.querySelectorAll('.pharm-bill-row').length <= 1) {
      showToast('A bill needs at least one medicine line.', 'info');
      return;
    }
    btn.closest('.pharm-bill-row')?.remove();
    this.recalcBillTotals();
  },

  onBillPatientChange() {
    const pid = document.getElementById('pharm-bill-patient')?.value;
    const walkinWrap = document.getElementById('pharm-bill-walkin-wrap');
    const phoneEl = document.getElementById('pharm-bill-phone');
    if (pid === 'WALK-IN') {
      if (walkinWrap) walkinWrap.style.display = 'block';
      return;
    }
    if (walkinWrap) walkinWrap.style.display = 'none';
    const pat = this._billPatients.find(p => p.id === pid);
    if (pat && phoneEl && !phoneEl.value) phoneEl.value = pat.phone || '';
  },

  recalcBillTotals(keepPaid = false) {
    const rows = Array.from(document.querySelectorAll('#pharm-bill-lines .pharm-bill-row'));
    let subtotal = 0;
    rows.forEach(row => {
      const medId = row.querySelector('.pharm-line-med')?.value;
      const mode = row.querySelector('.pharm-line-mode')?.value || 'unit';
      const qty = Math.max(1, parseInt(row.querySelector('.pharm-line-qty')?.value || '1', 10) || 1);
      const med = this.medicinesList.find(m => m.id === medId);
      const rate = med ? (mode === 'box' ? this.getBoxPrice(med) : Number(med.unit_price || 0)) : 0;
      const total = rate * qty;
      subtotal += total;
      const upb = Math.max(1, Number(med?.units_per_box || 1));
      const deduct = mode === 'box' ? qty * upb : qty;
      const totalEl = row.querySelector('.pharm-line-total');
      if (totalEl) {
        const over = med && deduct > med.stock_quantity;
        totalEl.innerHTML = `<strong>${this.formatMoney(total)}</strong><div style="font-size: 0.68rem; color: ${over ? 'var(--danger)' : 'var(--slate-500)'};">${this.formatMoney(rate)}/${mode}${over ? ' • LOW STOCK!' : ''}</div>`;
      }
    });

    const discPct = Math.min(100, Math.max(0, parseFloat(document.getElementById('pharm-bill-discount')?.value || '0') || 0));
    const taxPct = Math.min(50, Math.max(0, parseFloat(document.getElementById('pharm-bill-tax')?.value || '0') || 0));
    const discAmt = subtotal * discPct / 100;
    const taxable = Math.max(0, subtotal - discAmt);
    const taxAmt = taxable * taxPct / 100;
    const grandTotal = taxable + taxAmt;

    const paidEl = document.getElementById('pharm-bill-paid');
    if (paidEl && !keepPaid) {
      paidEl.placeholder = grandTotal.toFixed(2);
    }
    const paidVal = paidEl && paidEl.value !== '' ? Math.min(grandTotal, Math.max(0, parseFloat(paidEl.value) || 0)) : grandTotal;
    const balance = Math.max(0, grandTotal - paidVal);

    const summary = document.getElementById('pharm-bill-summary');
    if (summary) {
      summary.innerHTML = `
        <div><span>Subtotal</span><strong>${this.formatMoney(subtotal)}</strong></div>
        <div><span>Discount (${discPct}%)</span><strong>-${this.formatMoney(discAmt)}</strong></div>
        <div><span>Tax / GST (${taxPct}%)</span><strong>${this.formatMoney(taxAmt)}</strong></div>
        <div class="is-grand"><span>Grand Total</span><strong>${this.formatMoney(grandTotal)}</strong></div>
        <div><span>Paid / Balance</span><strong>${this.formatMoney(paidVal)} / ${this.formatMoney(balance)}</strong></div>
      `;
    }
  },

  async submitCreateBill(e) {
    e.preventDefault();
    const patientId = document.getElementById('pharm-bill-patient')?.value || 'WALK-IN';
    const customerName = (document.getElementById('pharm-bill-customer-name')?.value || '').trim();
    if (patientId === 'WALK-IN' && !customerName) {
      showToast('Enter customer name for walk-in billing.', 'warning');
      return;
    }

    const items = Array.from(document.querySelectorAll('#pharm-bill-lines .pharm-bill-row')).map(row => ({
      medicine_id: row.querySelector('.pharm-line-med')?.value,
      sale_mode: row.querySelector('.pharm-line-mode')?.value || 'unit',
      quantity: Math.max(1, parseInt(row.querySelector('.pharm-line-qty')?.value || '1', 10) || 1)
    }));

    const paidRaw = document.getElementById('pharm-bill-paid')?.value;
    const payload = {
      patient_id: patientId,
      customer_name: customerName,
      customer_phone: (document.getElementById('pharm-bill-phone')?.value || '').trim(),
      prescription_id: document.getElementById('pharm-bill-rx-id')?.value || null,
      discount_percent: parseFloat(document.getElementById('pharm-bill-discount')?.value || '0') || 0,
      tax_percent: parseFloat(document.getElementById('pharm-bill-tax')?.value || '0') || 0,
      payment_method: document.getElementById('pharm-bill-method')?.value || 'cash',
      notes: (document.getElementById('pharm-bill-notes')?.value || '').trim(),
      items
    };
    if (paidRaw !== '' && paidRaw !== undefined) {
      payload.paid_amount = parseFloat(paidRaw) || 0;
    }

    const btn = document.getElementById('pharm-bill-submit-btn');
    if (btn) {
      btn.disabled = true;
      btn.innerText = 'Generating bill...';
    }

    try {
      const res = await api.pharmacy.createBill(payload);
      const bill = res.data;
      showToast(`Bill ${bill.id} created! Stock updated.`, 'success');
      this.billsList.unshift(bill);
      this.currentTab = 'bills';
      App.closeActiveModal();
      await App.navigate('pharmacy');
      this.viewBillReceipt(bill.id);
    } catch (err) {
      showToast(err.message, 'error');
      if (btn) {
        btn.disabled = false;
        btn.innerText = '🧾 Generate Bill & Print Receipt';
      }
    }
  },

  // --- Printable Medicine Bill Receipt ---
  viewBillReceipt(billId) {
    const bill = this.billsList.find(b => b.id === billId);
    if (!bill) return;
    const items = Array.isArray(bill.items) ? bill.items : [];
    const balance = Math.max(0, Number(bill.total_amount || 0) - Number(bill.paid_amount || 0));
    const statusCls = bill.payment_status === 'paid' ? 'badge-success' : bill.payment_status === 'partially_paid' ? 'badge-warning' : 'badge-danger';

    App.showDynamicModal(`
      <div class="modal-header no-print">
        <div>
          <h3>Medicine Bill Receipt: ${this.escapeHtml(bill.id)}</h3>
          <p class="modal-subtitle">Linked Invoice: ${this.escapeHtml(bill.invoice_id || '')} • Ready to print or save as PDF</p>
        </div>
        <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
      </div>
      <div class="modal-body">
        <div class="printable-pharmacy-receipt">
          <div class="labsmart-letterhead">
            <div>
              <div class="labsmart-brand">💊 METROPOLITAN HOSPITAL PHARMACY</div>
              <div class="labsmart-subbrand">RETAIL &amp; INPATIENT DISPENSARY • GST / TAX INVOICE</div>
              <div class="labsmart-address">742 Healthcare Boulevard, Metro City • Lic #PHM-2026-01 • Hotline: (555) 911-0000</div>
            </div>
            <div class="labsmart-status-block">
              <span class="badge ${statusCls}" style="font-size: 0.75rem; padding: 0.3rem 0.7rem;">
                ${this.escapeHtml(String(bill.payment_status || 'paid').replace('_', ' ').toUpperCase())}
              </span>
              <div class="labsmart-ref-code">${this.escapeHtml(bill.id)}</div>
            </div>
          </div>

          <div class="labsmart-meta-grid">
            <div class="labsmart-meta-col">
              <div class="labsmart-meta-row"><span>Customer / Patient</span><strong>${this.escapeHtml(bill.patient_name)}</strong></div>
              <div class="labsmart-meta-row"><span>Patient ID</span><strong>${this.escapeHtml(bill.patient_id)}</strong></div>
              <div class="labsmart-meta-row"><span>Phone</span><strong>${this.escapeHtml(bill.customer_phone || 'N/A')}</strong></div>
            </div>
            <div class="labsmart-meta-col">
              <div class="labsmart-meta-row"><span>Bill / Invoice #</span><strong>${this.escapeHtml(bill.id)} / ${this.escapeHtml(bill.invoice_id || '')}</strong></div>
              <div class="labsmart-meta-row"><span>Date &amp; Time</span><strong>${this.escapeHtml(bill.created_at || '')}</strong></div>
              <div class="labsmart-meta-row"><span>Billed By</span><strong>${this.escapeHtml(bill.billed_by || 'Pharmacist')}</strong></div>
            </div>
          </div>

          <div class="table-responsive" style="margin-bottom: 1rem;">
            <table class="labsmart-table">
              <thead>
                <tr>
                  <th>Medicine (Batch / Rack)</th>
                  <th style="width: 14%;">Mode</th>
                  <th style="width: 10%;">Qty</th>
                  <th style="width: 16%;">Rate</th>
                  <th style="width: 16%;">Amount</th>
                </tr>
              </thead>
              <tbody>
                ${items.map(it => `
                  <tr>
                    <td>
                      <strong>${this.escapeHtml(it.medicine_name)}</strong>
                      <div style="font-size: 0.72rem; color: #64748b;">
                        ${it.batch_number ? `Batch: ${this.escapeHtml(it.batch_number)}` : ''}
                        ${it.rack_location ? ` • Rack: ${this.escapeHtml(it.rack_location)}` : ''}
                      </div>
                    </td>
                    <td>${it.sale_mode === 'box' ? `Box (${it.units_per_box || 1})` : 'Unit'}</td>
                    <td><strong>${it.quantity}</strong></td>
                    <td>${this.formatMoney(it.rate)}</td>
                    <td><strong>${this.formatMoney(it.line_total)}</strong></td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>

          <div class="pharm-receipt-totals">
            <div><span>Subtotal</span><strong>${this.formatMoney(bill.subtotal)}</strong></div>
            <div><span>Discount (${Number(bill.discount_percent || 0)}%)</span><strong>-${this.formatMoney(bill.discount_amount)}</strong></div>
            <div><span>Tax / GST (${Number(bill.tax_percent || 0)}%)</span><strong>${this.formatMoney(bill.tax_amount)}</strong></div>
            <div class="is-grand"><span>Grand Total</span><strong>${this.formatMoney(bill.total_amount)}</strong></div>
            <div><span>Amount Paid (${this.escapeHtml(String(bill.payment_method || 'cash').toUpperCase())})</span><strong>${this.formatMoney(bill.paid_amount)}</strong></div>
            <div><span>Balance Due</span><strong>${this.formatMoney(balance)}</strong></div>
          </div>

          ${bill.notes ? `
            <div class="labsmart-interp-box" style="margin-top: 0.85rem;">
              <div class="lab-report-label">Instructions / Notes</div>
              <div>${this.escapeHtml(bill.notes)}</div>
            </div>
          ` : ''}

          <div class="labsmart-end-mark" style="margin-top: 1.25rem;">
            Thank you for choosing Metropolitan Hospital Pharmacy • Keep receipt for returns within 7 days
          </div>
        </div>
      </div>
      <div class="modal-footer modal-footer-stacked-mobile no-print">
        <button class="btn btn-secondary" onclick="App.closeActiveModal()">Close</button>
        <button class="btn btn-primary" onclick="window.print()">🖨️ Print / Save Receipt PDF</button>
      </div>
    `, { wide: true });
  },

  // --- Prescriptions (retained cleanly) ---
  viewRxDetails(rxId) {
    const rx = this.prescriptionsList.find(p => p.id === rxId);
    if (!rx) return;

    App.showDynamicModal(`
      <div class="modal-header">
        <h3>Digital Prescription: ${this.escapeHtml(rx.id)}</h3>
        <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
      </div>
      <div class="modal-body">
        <div class="printable-pharmacy-receipt">
          <div class="labsmart-letterhead">
            <div>
              <div class="labsmart-brand">METROPOLITAN HOSPITAL PHARMACY</div>
              <div class="labsmart-subbrand">OFFICIAL CLINICAL PRESCRIPTION ORDER</div>
            </div>
            <span class="badge ${rx.status === 'dispensed' ? 'badge-success' : 'badge-warning'}" style="font-size: 0.8rem; padding: 0.35rem 0.75rem;">
              ${this.escapeHtml(rx.status.toUpperCase())}
            </span>
          </div>

          <div class="form-grid" style="margin-bottom: 1rem;">
            <div>
              <div class="lab-report-label">Patient</div>
              <div style="font-size: 0.95rem; font-weight: 700;">${this.escapeHtml(rx.patient_name)}</div>
              <div style="font-size: 0.8rem; color: var(--slate-500);">MRN: ${this.escapeHtml(rx.patient_id)}</div>
            </div>
            <div>
              <div class="lab-report-label">Physician</div>
              <div style="font-size: 0.95rem; font-weight: 700;">${this.escapeHtml(rx.doctor_name)}</div>
            </div>
            <div>
              <div class="lab-report-label">Diagnosis</div>
              <div style="font-size: 0.9rem; font-weight: 600;">${this.escapeHtml(rx.diagnosis || 'Standard therapy')}</div>
            </div>
            <div>
              <div class="lab-report-label">Issue Date</div>
              <div style="font-size: 0.9rem; font-weight: 600;">${this.escapeHtml((rx.created_at || '').split(' ')[0])}</div>
            </div>
          </div>

          <div class="table-responsive">
            <table class="labsmart-table">
              <thead>
                <tr>
                  <th>Medication</th>
                  <th>Dosage</th>
                  <th>Frequency</th>
                  <th>Duration</th>
                  <th>Qty</th>
                </tr>
              </thead>
              <tbody>
                ${(rx.items || []).map(item => `
                  <tr>
                    <td><strong>${this.escapeHtml(item.medicine_name)}</strong></td>
                    <td>${this.escapeHtml(item.dosage)}</td>
                    <td>${this.escapeHtml(item.frequency)}</td>
                    <td>${item.duration_days} days</td>
                    <td><span class="badge badge-info">${item.quantity}</span></td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        </div>
      </div>
      <div class="modal-footer modal-footer-stacked-mobile">
        <button class="btn btn-secondary" onclick="App.closeActiveModal()">Close</button>
        ${this.canCreateBill() && rx.status !== 'cancelled' ? `
          <button class="btn btn-secondary" onclick="App.closeActiveModal(); PharmacyView.openCreateBillModal({ rxId: '${this.escapeHtml(rx.id)}' })">🧾 Generate Bill</button>
        ` : ''}
        ${rx.status === 'pending' && this.canManageStock() ? `
          <button class="btn btn-primary" onclick="App.closeActiveModal(); PharmacyView.dispenseRx('${this.escapeHtml(rx.id)}')">✓ Dispense</button>
        ` : ''}
      </div>
    `, { wide: true });
  },

  async dispenseRx(rxId) {
    if (!confirm(`Confirm dispensation of Prescription ${rxId}? Inventory stock will be automatically deducted.`)) {
      return;
    }

    try {
      await api.pharmacy.dispensePrescription(rxId);
      showToast('Prescription dispensed successfully! Inventory updated.', 'success');
      App.navigate('pharmacy');
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  async openCreatePrescriptionModal() {
    try {
      const [patRes, medRes] = await Promise.all([
        api.patients.getAll(),
        api.pharmacy.getAllMedicines()
      ]);

      const patients = patRes.data || [];
      const medicines = medRes.data || [];

      App.showDynamicModal(`
        <div class="modal-header">
          <h3>Write Digital Prescription</h3>
          <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
        </div>
        <form class="modal-form" onsubmit="PharmacyView.submitCreatePrescription(event)">
          <div class="modal-body">
            <div class="form-group">
              <label class="form-label" for="rx-patient">Select Patient</label>
              <select id="rx-patient" class="form-select" required>
                ${patients.map(p => `<option value="${this.escapeHtml(p.id)}">${this.escapeHtml(p.name)} (MRN: ${this.escapeHtml(p.id)})</option>`).join('')}
              </select>
            </div>
            <div class="form-group">
              <label class="form-label" for="rx-diagnosis">Diagnosis &amp; Indication</label>
              <input type="text" id="rx-diagnosis" class="form-input" placeholder="e.g. Acute bronchitis, Hypertension stage 1" required>
            </div>
            <div style="border-top: 1px solid var(--border-color); padding-top: 1rem; margin-top: 1rem;">
              <div style="font-weight: 700; font-size: 0.9rem; color: var(--slate-800); margin-bottom: 0.5rem;">Medication Item</div>
              <div class="form-group">
                <label class="form-label" for="rx-med-id">Drug Selection</label>
                <select id="rx-med-id" class="form-select" required>
                  ${medicines.map(m => `<option value="${this.escapeHtml(m.id)}">${this.escapeHtml(m.name)} (${this.escapeHtml(m.category)}) - Stock: ${m.stock_quantity}</option>`).join('')}
                </select>
              </div>
              <div class="form-grid register-patient-grid">
                <div class="form-group">
                  <label class="form-label" for="rx-dosage">Dosage Instructions</label>
                  <input type="text" id="rx-dosage" class="form-input" value="1 tablet" required>
                </div>
                <div class="form-group">
                  <label class="form-label" for="rx-freq">Frequency</label>
                  <select id="rx-freq" class="form-select">
                    <option value="Once daily in morning">Once daily in morning</option>
                    <option value="Twice daily with meals">Twice daily with meals</option>
                    <option value="Three times daily">Three times daily</option>
                    <option value="Every 6 hours as needed">Every 6 hours as needed</option>
                    <option value="At bedtime">At bedtime</option>
                  </select>
                </div>
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="rx-duration">Duration (Days)</label>
                  <input type="number" id="rx-duration" class="form-input" min="1" max="90" value="14" required>
                </div>
                <div class="form-group" style="margin-bottom: 0;">
                  <label class="form-label" for="rx-quantity">Total Dispense Quantity</label>
                  <input type="number" id="rx-quantity" class="form-input" min="1" max="180" value="14" required>
                </div>
              </div>
            </div>
          </div>
          <div class="modal-footer modal-footer-stacked-mobile">
            <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
            <button type="submit" class="btn btn-primary">Sign &amp; Issue Prescription</button>
          </div>
        </form>
      `);
    } catch (err) {
      showToast(`Error initializing prescription: ${err.message}`, 'error');
    }
  },

  async submitCreatePrescription(e) {
    e.preventDefault();
    const data = {
      patient_id: document.getElementById('rx-patient').value,
      diagnosis: document.getElementById('rx-diagnosis').value,
      items: [
        {
          medicine_id: document.getElementById('rx-med-id').value,
          dosage: document.getElementById('rx-dosage').value,
          frequency: document.getElementById('rx-freq').value,
          duration_days: parseInt(document.getElementById('rx-duration').value, 10),
          quantity: parseInt(document.getElementById('rx-quantity').value, 10)
        }
      ]
    };

    try {
      await api.pharmacy.createPrescription(data);
      showToast('Digital prescription written and queued for pharmacy!', 'success');
      App.closeActiveModal();
      App.navigate('pharmacy');
    } catch (err) {
      showToast(err.message, 'error');
    }
  }
};

window.PharmacyView = PharmacyView;
