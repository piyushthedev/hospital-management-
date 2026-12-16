/**
 * Billing, Claims & Payment Methods View
 * Patient accounts, insurance claims, itemized invoices, saved payment methods, and interactive checkout
 */
const BillingView = {
  activeTab: 'accounts', // 'accounts' | 'invoices' | 'methods'
  accountsList: [],
  invoicesList: [],
  paymentMethodsList: [],
  paymentsList: [],
  selectedCheckoutMethod: 'credit_card',

  async render() {
    let invoices = [];
    let accounts = [];
    let paymentMethods = [];
    let payments = [];
    let summary = { financials: {}, counts: {} };

    try {
      const [invRes, accRes, pmRes, payRes] = await Promise.all([
        api.billing.getAllInvoices(),
        api.billing.getPatientAccounts(),
        api.billing.getPaymentMethods(),
        api.billing.getPayments()
      ]);

      invoices = invRes.data || [];
      accounts = accRes.data || [];
      paymentMethods = pmRes.data || [];
      payments = payRes.data || [];

      this.invoicesList = invoices;
      this.accountsList = accounts;
      this.paymentMethodsList = paymentMethods;
      this.paymentsList = payments;

      if (['admin', 'accountant'].includes(api.user.role)) {
        const sumRes = await api.billing.getSummary();
        summary = sumRes.data || summary;
      }
    } catch (err) {
      console.error('Failed to load billing:', err);
    }

    const fin = summary.financials || {};
    const canManageInvoices = ['admin', 'accountant', 'staff'].includes(api.user.role);

    return `
      <div style="display: flex; align-items: center; justify-content: space-between; margin-bottom: 1.5rem; flex-wrap: wrap; gap: 1rem;">
        <div>
          <h2 style="font-size: 1.5rem; font-weight: 800; color: var(--slate-900); letter-spacing: -0.02em;">Hospital Billing, Claims & Payment Methods</h2>
          <p style="font-size: 0.875rem; color: var(--slate-500);">Patient billing accounts, insurance claims, itemized invoices, Cards, UPI, Net Banking, and Digital Wallets</p>
        </div>
        <div style="display: flex; gap: 0.5rem; flex-wrap: wrap;">
          <button class="btn btn-secondary" onclick="BillingView.openAddPaymentMethodModal()">
            <span>💳 Add Payment Method</span>
          </button>
          ${canManageInvoices ? `
            <button class="btn btn-secondary" onclick="App.openModal('registerPatientModal')">
              <span>➕ Register Patient</span>
            </button>
            <button class="btn btn-primary" onclick="BillingView.openCreateInvoiceModal()">
              <span>📑 Generate Invoice</span>
            </button>
          ` : ''}
        </div>
      </div>

      <!-- Financial Metric Cards -->
      ${['admin', 'accountant'].includes(api.user.role) ? `
        <div class="grid-cards" style="margin-bottom: 1.5rem;">
          <div class="stat-card">
            <div class="stat-card-header">
              <span class="stat-title">Total Invoiced</span>
              <div class="stat-icon" style="background: #e0f2fe; color: #0284c7;">📑</div>
            </div>
            <div class="stat-value">$${Number(fin.total_invoiced || 0).toLocaleString()}</div>
            <div class="stat-subtitle">${summary.counts?.total_invoices || 0} hospital invoices generated</div>
          </div>

          <div class="stat-card">
            <div class="stat-card-header">
              <span class="stat-title">Total Collected</span>
              <div class="stat-icon" style="background: #d1fae5; color: #059669;">💰</div>
            </div>
            <div class="stat-value">$${Number(fin.total_collected || 0).toLocaleString()}</div>
            <div class="stat-subtitle">Cleared hospital revenue</div>
          </div>

          <div class="stat-card">
            <div class="stat-card-header">
              <span class="stat-title">Outstanding Claims / Balances</span>
              <div class="stat-icon" style="background: #fee2e2; color: #dc2626;">⏳</div>
            </div>
            <div class="stat-value">$${Number(fin.total_outstanding || 0).toLocaleString()}</div>
            <div class="stat-subtitle">Pending patient co-pays & insurer claims</div>
          </div>

          <div class="stat-card">
            <div class="stat-card-header">
              <span class="stat-title">Today's Collections</span>
              <div class="stat-icon" style="background: #fef3c7; color: #d97706;">⚡</div>
            </div>
            <div class="stat-value">$${Number(fin.today_collections || 0).toLocaleString()}</div>
            <div class="stat-subtitle">${summary.counts?.today_transactions || 0} transactions cleared today</div>
          </div>
        </div>
      ` : ''}

      <!-- Tab Navigation -->
      <div style="display: flex; gap: 0.5rem; border-bottom: 2px solid var(--border-color); margin-bottom: 1.25rem; flex-wrap: wrap;">
        <button id="tab-btn-accounts" class="btn ${this.activeTab === 'accounts' ? 'btn-primary' : 'btn-secondary'}" 
          style="border-radius: 8px 8px 0 0; border-bottom: none; font-weight: 700; padding: 0.65rem 1.15rem;"
          onclick="BillingView.switchTab('accounts')">
          🏥 Patient Accounts & Claims <span style="background: rgba(0,0,0,0.12); padding: 2px 8px; border-radius: 12px; font-size: 0.75rem; margin-left: 6px;">${accounts.length}</span>
        </button>
        <button id="tab-btn-invoices" class="btn ${this.activeTab === 'invoices' ? 'btn-primary' : 'btn-secondary'}" 
          style="border-radius: 8px 8px 0 0; border-bottom: none; font-weight: 700; padding: 0.65rem 1.15rem;"
          onclick="BillingView.switchTab('invoices')">
          📑 Itemized Invoices <span style="background: rgba(0,0,0,0.12); padding: 2px 8px; border-radius: 12px; font-size: 0.75rem; margin-left: 6px;">${invoices.length}</span>
        </button>
        <button id="tab-btn-methods" class="btn ${this.activeTab === 'methods' ? 'btn-primary' : 'btn-secondary'}" 
          style="border-radius: 8px 8px 0 0; border-bottom: none; font-weight: 700; padding: 0.65rem 1.15rem;"
          onclick="BillingView.switchTab('methods')">
          💳 Payment Methods & Transactions <span style="background: rgba(0,0,0,0.12); padding: 2px 8px; border-radius: 12px; font-size: 0.75rem; margin-left: 6px;">${paymentMethods.length}</span>
        </button>
      </div>

      <!-- Tab 1: Patient Accounts & Claims Ledger -->
      <div id="billing-tab-accounts" style="display: ${this.activeTab === 'accounts' ? 'block' : 'none'};">
        <div class="filter-bar">
          <div class="search-input-wrapper">
            <span class="search-icon">🔍</span>
            <input type="text" id="accounts-search-input" class="search-input" 
              placeholder="Search by Patient name, MRN, phone, insurance provider, policy #..." 
              oninput="BillingView.handleAccountsFilter()">
          </div>
          <div style="display: flex; gap: 0.5rem; flex-wrap: wrap;">
            <select id="accounts-insurance-filter" class="select-filter" onchange="BillingView.handleAccountsFilter()">
              <option value="">All Insurance Types</option>
              <option value="insured">Insured Patients (With Claim ID)</option>
              <option value="self_pay">Self-Pay Accounts</option>
            </select>
            <select id="accounts-status-filter" class="select-filter" onchange="BillingView.handleAccountsFilter()">
              <option value="">All Balances</option>
              <option value="due">With Balance / Claim Due</option>
              <option value="cleared">Fully Cleared / Settled</option>
            </select>
          </div>
        </div>

        <div class="content-card">
          <div class="table-responsive">
            <table class="data-table">
              <thead>
                <tr>
                  <th>MRN / ID</th>
                  <th>Patient Name & Demographics</th>
                  <th>Insurance & Claim Policy</th>
                  <th>Total Invoiced</th>
                  <th>Cleared Collections</th>
                  <th>Outstanding Due</th>
                  <th>Claim / Account Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody id="accounts-table-body">
                ${this.renderAccountRows(accounts)}
              </tbody>
            </table>
          </div>
        </div>
      </div>

      <!-- Tab 2: Itemized Invoices & Receipts -->
      <div id="billing-tab-invoices" style="display: ${this.activeTab === 'invoices' ? 'block' : 'none'};">
        <div class="filter-bar">
          <div class="search-input-wrapper">
            <span class="search-icon">🔍</span>
            <input type="text" id="billing-search-input" class="search-input" 
              placeholder="Search by Invoice # or Patient name..." 
              oninput="BillingView.handleInvoicesFilter()">
          </div>
          <div style="display: flex; gap: 0.5rem;">
            <select id="billing-status-filter" class="select-filter" onchange="BillingView.handleInvoicesFilter()">
              <option value="">All Invoice Statuses</option>
              <option value="unpaid">Unpaid</option>
              <option value="partially_paid">Partially Paid</option>
              <option value="paid">Paid (Cleared)</option>
            </select>
          </div>
        </div>

        <div class="content-card">
          <div class="table-responsive">
            <table class="data-table">
              <thead>
                <tr>
                  <th>Invoice #</th>
                  <th>Issue Date</th>
                  <th>Patient Name</th>
                  <th>Subtotal</th>
                  <th>Tax / Discount</th>
                  <th>Total Amount</th>
                  <th>Paid Amount</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody id="invoices-table-body">
                ${this.renderInvoiceRows(invoices)}
              </tbody>
            </table>
          </div>
        </div>
      </div>

      <!-- Tab 3: Payment Methods & Transactions -->
      <div id="billing-tab-methods" style="display: ${this.activeTab === 'methods' ? 'block' : 'none'};">
        <!-- Accepted Gateways Banner -->
        <div class="content-card" style="margin-bottom: 1.5rem; padding: 1.25rem;">
          <div style="display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 1rem; margin-bottom: 1rem;">
            <div>
              <h3 style="font-size: 1.05rem; font-weight: 800; color: var(--slate-900); margin: 0;">Accepted Hospital Payment Methods</h3>
              <p style="font-size: 0.8rem; color: var(--slate-500); margin: 2px 0 0 0;">Save a Card, UPI ID, Net Banking account, Wallet, or Health Insurance policy for fast one-click checkout</p>
            </div>
            <button class="btn btn-primary btn-sm" onclick="BillingView.openAddPaymentMethodModal()">
              ➕ Add New Method
            </button>
          </div>

          <div style="display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: 0.75rem;">
            <div style="background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 12px; padding: 0.85rem; text-align: center;">
              <div style="font-size: 1.5rem;">💳</div>
              <div style="font-weight: 700; font-size: 0.825rem; color: var(--slate-800); margin-top: 4px;">Credit & Debit Cards</div>
              <div style="font-size: 0.7rem; color: var(--slate-500);">Visa • Mastercard • RuPay • Amex</div>
            </div>
            <div style="background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 12px; padding: 0.85rem; text-align: center;">
              <div style="font-size: 1.5rem;">📱</div>
              <div style="font-weight: 700; font-size: 0.825rem; color: var(--slate-800); margin-top: 4px;">UPI & Scan QR</div>
              <div style="font-size: 0.7rem; color: var(--slate-500);">GPay • PhonePe • Paytm • BHIM</div>
            </div>
            <div style="background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 12px; padding: 0.85rem; text-align: center;">
              <div style="font-size: 1.5rem;">🏦</div>
              <div style="font-weight: 700; font-size: 0.825rem; color: var(--slate-800); margin-top: 4px;">Net Banking / ACH</div>
              <div style="font-size: 0.7rem; color: var(--slate-500);">IMPS • NEFT • Wire Transfer</div>
            </div>
            <div style="background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 12px; padding: 0.85rem; text-align: center;">
              <div style="font-size: 1.5rem;">🛡️</div>
              <div style="font-weight: 700; font-size: 0.825rem; color: var(--slate-800); margin-top: 4px;">Insurance Claims</div>
              <div style="font-size: 0.7rem; color: var(--slate-500);">Cashless & Direct Policy Settlement</div>
            </div>
            <div style="background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 12px; padding: 0.85rem; text-align: center;">
              <div style="font-size: 1.5rem;">👛</div>
              <div style="font-weight: 700; font-size: 0.825rem; color: var(--slate-800); margin-top: 4px;">Digital Wallets</div>
              <div style="font-size: 0.7rem; color: var(--slate-500);">Apple Pay • Google Pay • PayPal</div>
            </div>
            <div style="background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 12px; padding: 0.85rem; text-align: center;">
              <div style="font-size: 1.5rem;">💵</div>
              <div style="font-weight: 700; font-size: 0.825rem; color: var(--slate-800); margin-top: 4px;">Hospital Cashier</div>
              <div style="font-size: 0.7rem; color: var(--slate-500);">Cash & Front-Desk POS</div>
            </div>
          </div>
        </div>

        <!-- Saved Payment Methods Grid -->
        <div class="content-card" style="margin-bottom: 1.5rem; padding: 1.25rem;">
          <h3 style="font-size: 1.05rem; font-weight: 800; color: var(--slate-900); margin: 0 0 1rem 0;">
            Saved Payment Methods (${paymentMethods.length})
          </h3>
          ${paymentMethods.length === 0 ? `
            <div style="text-align: center; padding: 2rem; color: var(--text-muted); background: #f8fafc; border-radius: 12px;">
              No saved payment methods yet. Click <strong>➕ Add New Method</strong> to save a card, UPI ID, or bank account.
            </div>
          ` : `
            <div style="display: grid; grid-template-columns: repeat(auto-fill, minmax(270px, 1fr)); gap: 1rem;">
              ${paymentMethods.map(pm => this.renderSavedMethodCard(pm)).join('')}
            </div>
          `}
        </div>

        <!-- Payment Transactions History -->
        <div class="filter-bar">
          <div class="search-input-wrapper">
            <span class="search-icon">🔍</span>
            <input type="text" id="payments-search-input" class="search-input" 
              placeholder="Search transactions by Payment #, Invoice #, Patient name, or Reference..." 
              oninput="BillingView.handlePaymentsFilter()">
          </div>
          <div style="display: flex; gap: 0.5rem;">
            <select id="payments-method-filter" class="select-filter" onchange="BillingView.handlePaymentsFilter()">
              <option value="">All Payment Methods</option>
              <option value="credit_card">Credit Card</option>
              <option value="debit_card">Debit Card</option>
              <option value="upi">UPI / QR</option>
              <option value="net_banking">Net Banking</option>
              <option value="bank_transfer">Bank / ACH Transfer</option>
              <option value="wallet">Digital Wallet</option>
              <option value="insurance">Insurance Claim</option>
              <option value="cash">Cash</option>
            </select>
          </div>
        </div>

        <div class="content-card">
          <div class="table-responsive">
            <table class="data-table">
              <thead>
                <tr>
                  <th>Payment #</th>
                  <th>Date</th>
                  <th>Invoice #</th>
                  <th>Patient</th>
                  <th>Payment Method</th>
                  <th>Reference #</th>
                  <th>Amount</th>
                  <th>Processed By</th>
                </tr>
              </thead>
              <tbody id="payments-table-body">
                ${this.renderPaymentRows(payments)}
              </tbody>
            </table>
          </div>
        </div>
      </div>
    `;
  },

  renderSavedMethodCard(pm) {
    const meta = this.getMethodMeta(pm.method_type);
    const isDef = pm.is_default === 1 || pm.is_default === true;
    return `
      <div class="pm-saved-card ${isDef ? 'is-default' : ''}">
        <div style="display: flex; justify-content: space-between; align-items: flex-start; gap: 0.5rem;">
          <div style="display: flex; align-items: center; gap: 0.65rem;">
            <div style="width: 40px; height: 40px; border-radius: 10px; background: #e0f2fe; display: flex; align-items: center; justify-content: center; font-size: 1.25rem;">
              ${meta.icon}
            </div>
            <div>
              <div style="font-weight: 800; color: var(--slate-900); font-size: 0.925rem;">${pm.label}</div>
              <div style="font-size: 0.725rem; color: var(--slate-500);">${pm.provider || meta.title}</div>
            </div>
          </div>
          ${isDef ? `<span class="badge badge-success" style="font-size: 0.68rem;">Default</span>` : ''}
        </div>

        <div style="background: #f8fafc; padding: 0.55rem 0.75rem; border-radius: 8px; border: 1px solid #e2e8f0; display: flex; justify-content: space-between; align-items: center; font-size: 0.8rem;">
          <span style="font-family: monospace; font-weight: 700; color: var(--slate-800);">${pm.masked_account}</span>
          ${pm.expiry ? `<span style="color: var(--slate-500); font-size: 0.725rem;">Exp: ${pm.expiry}</span>` : ''}
        </div>

        <div style="display: flex; justify-content: flex-end; gap: 0.4rem;">
          ${!isDef ? `
            <button class="btn btn-secondary btn-sm" onclick="BillingView.setDefaultMethod('${pm.id}')">Set Default</button>
          ` : ''}
          <button class="btn btn-danger btn-sm" onclick="BillingView.deleteSavedMethod('${pm.id}')">Remove</button>
        </div>
      </div>
    `;
  },

  renderPaymentRows(list) {
    if (!list || list.length === 0) {
      return `<tr><td colspan="8" style="text-align: center; color: var(--text-muted); padding: 2rem;">No payment transactions found</td></tr>`;
    }
    return list.map(p => {
      const meta = this.getMethodMeta(p.payment_method);
      return `
        <tr>
          <td style="font-weight: 700; color: var(--primary);">${p.id}</td>
          <td style="font-size: 0.8rem;">${p.payment_date || '-'}</td>
          <td><a href="#" onclick="event.preventDefault(); BillingView.viewReceipt('${p.invoice_id}')" style="font-weight: 600; color: var(--secondary);">${p.invoice_id}</a></td>
          <td>
            <div style="font-weight: 600;">${p.patient_name || '-'}</div>
            <div style="font-size: 0.7rem; color: var(--text-muted);">${p.patient_id || ''}</div>
          </td>
          <td>
            <span class="badge badge-info" style="display: inline-flex; align-items: center; gap: 4px;">
              ${meta.icon} ${meta.title}
            </span>
          </td>
          <td style="font-family: monospace; font-size: 0.775rem; color: var(--slate-600);">${p.reference_number || 'N/A'}</td>
          <td style="font-weight: 700; color: var(--accent);">$${Number(p.amount || 0).toFixed(2)}</td>
          <td style="font-size: 0.8rem; color: var(--text-muted);">${p.processed_by || 'System'}</td>
        </tr>
      `;
    }).join('');
  },

  getMethodMeta(method) {
    const map = {
      credit_card: { icon: '💳', title: 'Credit Card' },
      debit_card: { icon: '💳', title: 'Debit Card' },
      upi: { icon: '📱', title: 'UPI / QR Pay' },
      net_banking: { icon: '🏦', title: 'Net Banking' },
      bank_transfer: { icon: '🏦', title: 'Bank / ACH Transfer' },
      wallet: { icon: '👛', title: 'Digital Wallet' },
      insurance: { icon: '🛡️', title: 'Insurance Claim' },
      cash: { icon: '💵', title: 'Cash (Cashier)' }
    };
    return map[(method || '').toLowerCase()] || { icon: '💳', title: method || 'Card' };
  },

  switchTab(tab) {
    this.activeTab = tab;
    const tabs = ['accounts', 'invoices', 'methods'];
    tabs.forEach(t => {
      const pane = document.getElementById(`billing-tab-${t}`);
      const btn = document.getElementById(`tab-btn-${t}`);
      if (pane) pane.style.display = t === tab ? 'block' : 'none';
      if (btn) btn.className = t === tab ? 'btn btn-primary' : 'btn btn-secondary';
    });
  },

  viewPatientInvoices(patientName, patientId) {
    this.switchTab('invoices');
    const searchInput = document.getElementById('billing-search-input');
    if (searchInput) {
      searchInput.value = patientName || patientId;
      this.handleInvoicesFilter();
    }
  },

  payFirstUnpaidForPatient(patientId) {
    const inv = this.invoicesList.find(i => i.patient_id === patientId && i.status !== 'paid');
    if (!inv) {
      showToast('This patient has no unpaid invoices', 'info');
      return;
    }
    const balance = (inv.total_amount - inv.paid_amount).toFixed(2);
    this.openPaymentModal(inv.id, balance);
  },

  renderAccountRows(list) {
    if (!list || list.length === 0) {
      return `<tr><td colspan="8" style="text-align: center; color: var(--text-muted); padding: 2rem;">No matching patient billing accounts found</td></tr>`;
    }

    return list.map(acc => {
      const isInsured = !!(acc.insurance_provider && acc.insurance_provider.trim());
      const hasBalance = acc.total_due > 0.01;
      
      const statusBadge = isInsured
        ? (hasBalance 
            ? `<span class="badge badge-warning" style="display: inline-flex; align-items: center; gap: 4px;">🛡️ Claim Pending</span>`
            : `<span class="badge badge-success" style="display: inline-flex; align-items: center; gap: 4px;">✅ Claim Settled</span>`)
        : (hasBalance
            ? `<span class="badge badge-danger">Due: $${acc.total_due.toFixed(2)}</span>`
            : `<span class="badge badge-success">Zero Balance</span>`);

      return `
        <tr>
          <td style="font-weight: 700; color: var(--primary);">${acc.patient_id}</td>
          <td>
            <div style="font-weight: 700; color: var(--slate-900); font-size: 0.95rem;">${acc.patient_name}</div>
            <div style="font-size: 0.775rem; color: var(--text-muted); margin-top: 2px;">
              📞 ${acc.phone} ${acc.email ? `• ✉️ ${acc.email}` : ''}
            </div>
            <div style="font-size: 0.725rem; color: var(--text-muted);">
              ${acc.gender || ''} ${acc.blood_group ? `• Blood: <strong>${acc.blood_group}</strong>` : ''} • Reg: ${acc.registered_at ? acc.registered_at.substring(0, 10) : 'Recent'}
            </div>
          </td>
          <td>
            ${isInsured ? `
              <div style="display: flex; align-items: center; gap: 0.35rem;">
                <span style="font-size: 1rem;">🛡️</span>
                <strong style="color: var(--secondary); font-size: 0.875rem;">${acc.insurance_provider}</strong>
              </div>
              <div style="font-size: 0.75rem; color: var(--text-muted); margin-top: 2px;">
                Policy: <strong style="color: var(--primary);">${acc.insurance_policy_number || 'Claim on File'}</strong>
              </div>
            ` : `
              <span class="badge badge-neutral" style="font-size: 0.75rem;">Self-Pay Account</span>
            `}
          </td>
          <td style="font-weight: 700; color: var(--slate-800);">$${Number(acc.total_invoiced || 0).toFixed(2)}</td>
          <td style="font-weight: 600; color: var(--accent);">$${Number(acc.total_paid || 0).toFixed(2)}</td>
          <td>
            <div style="font-weight: 700; color: ${hasBalance ? 'var(--danger)' : 'var(--accent)'}; font-size: 0.95rem;">
              $${Number(acc.total_due || 0).toFixed(2)}
            </div>
            <div style="font-size: 0.725rem; color: var(--text-muted);">
              ${acc.invoice_count} invoice${acc.invoice_count === 1 ? '' : 's'} on record
            </div>
          </td>
          <td>${statusBadge}</td>
          <td>
            <div style="display: flex; gap: 0.35rem; flex-wrap: wrap;">
              ${hasBalance ? `
                <button class="btn btn-primary btn-sm" onclick="BillingView.payFirstUnpaidForPatient('${acc.patient_id}')" title="Pay Outstanding Balance">
                  💳 Pay
                </button>
              ` : ''}
              ${['admin', 'accountant', 'staff'].includes(api.user.role) ? `
                <button class="btn btn-secondary btn-sm" onclick="BillingView.openCreateInvoiceModal('${acc.patient_id}')" title="Generate New Invoice for Patient">
                  ➕ Bill
                </button>
              ` : ''}
              <button class="btn btn-secondary btn-sm" onclick="BillingView.viewPatientInvoices('${acc.patient_name}', '${acc.patient_id}')" title="View Invoices for this Patient">
                📑 (${acc.invoice_count})
              </button>
            </div>
          </td>
        </tr>
      `;
    }).join('');
  },

  renderInvoiceRows(list) {
    if (!list || list.length === 0) {
      return `<tr><td colspan="9" style="text-align: center; color: var(--text-muted); padding: 2rem;">No matching invoices found</td></tr>`;
    }

    const canPayRole = ['admin', 'accountant', 'staff', 'patient'].includes(api.user.role);

    return list.map(inv => {
      const balance = (inv.total_amount - inv.paid_amount).toFixed(2);
      return `
        <tr>
          <td style="font-weight: 700; color: var(--primary);">${inv.id}</td>
          <td>${inv.issue_date}</td>
          <td>
            <div style="font-weight: 600; color: var(--slate-900);">${inv.patient_name}</div>
            <div style="font-size: 0.725rem; color: var(--text-muted);">${inv.patient_id}</div>
          </td>
          <td>$${inv.subtotal.toFixed(2)}</td>
          <td style="font-size: 0.775rem; color: var(--text-muted);">
            +$${inv.tax_amount.toFixed(2)} tax / -$${inv.discount_amount.toFixed(2)} disc
          </td>
          <td style="font-weight: 700; color: var(--secondary);">$${inv.total_amount.toFixed(2)}</td>
          <td>
            <div style="font-weight: 600; color: ${inv.status === 'paid' ? 'var(--accent)' : 'var(--text-main)'};">
              $${inv.paid_amount.toFixed(2)}
            </div>
            ${inv.status !== 'paid' ? `
              <div style="font-size: 0.7rem; color: var(--danger);">Due: $${balance}</div>
            ` : ''}
          </td>
          <td>
            <span class="badge ${
              inv.status === 'paid' ? 'badge-success' :
              inv.status === 'partially_paid' ? 'badge-warning' : 'badge-danger'
            }">${inv.status.replace('_', ' ')}</span>
          </td>
          <td>
            <div style="display: flex; gap: 0.35rem;">
              <button class="btn btn-secondary btn-sm" onclick="BillingView.viewReceipt('${inv.id}')">
                🧾 Receipt
              </button>
              ${inv.status !== 'paid' && canPayRole ? `
                <button class="btn btn-primary btn-sm" onclick="BillingView.openPaymentModal('${inv.id}', '${balance}')">
                  💳 Pay Now
                </button>
              ` : ''}
            </div>
          </td>
        </tr>
      `;
    }).join('');
  },

  handleAccountsFilter() {
    const search = (document.getElementById('accounts-search-input')?.value || '').toLowerCase();
    const insFilter = document.getElementById('accounts-insurance-filter')?.value || '';
    const statusFilter = document.getElementById('accounts-status-filter')?.value || '';

    const filtered = this.accountsList.filter(acc => {
      const matchSearch = !search ||
        (acc.patient_name && acc.patient_name.toLowerCase().includes(search)) ||
        (acc.patient_id && acc.patient_id.toLowerCase().includes(search)) ||
        (acc.phone && acc.phone.includes(search)) ||
        (acc.email && acc.email.toLowerCase().includes(search)) ||
        (acc.insurance_provider && acc.insurance_provider.toLowerCase().includes(search)) ||
        (acc.insurance_policy_number && acc.insurance_policy_number.toLowerCase().includes(search));

      const isInsured = !!(acc.insurance_provider && acc.insurance_provider.trim());
      const matchIns = !insFilter ||
        (insFilter === 'insured' && isInsured) ||
        (insFilter === 'self_pay' && !isInsured);

      const hasBalance = acc.total_due > 0.01;
      const matchStatus = !statusFilter ||
        (statusFilter === 'due' && hasBalance) ||
        (statusFilter === 'cleared' && !hasBalance);

      return matchSearch && matchIns && matchStatus;
    });

    const tbody = document.getElementById('accounts-table-body');
    if (tbody) tbody.innerHTML = this.renderAccountRows(filtered);
  },

  handleInvoicesFilter() {
    const search = (document.getElementById('billing-search-input')?.value || '').toLowerCase();
    const status = document.getElementById('billing-status-filter')?.value || '';

    const filtered = this.invoicesList.filter(inv => {
      const matchSearch = !search ||
        inv.id.toLowerCase().includes(search) ||
        (inv.patient_name && inv.patient_name.toLowerCase().includes(search)) ||
        (inv.patient_id && inv.patient_id.toLowerCase().includes(search));

      const matchStatus = !status || inv.status === status;
      return matchSearch && matchStatus;
    });

    const tbody = document.getElementById('invoices-table-body');
    if (tbody) tbody.innerHTML = this.renderInvoiceRows(filtered);
  },

  handlePaymentsFilter() {
    const search = (document.getElementById('payments-search-input')?.value || '').toLowerCase();
    const method = (document.getElementById('payments-method-filter')?.value || '').toLowerCase();

    const filtered = this.paymentsList.filter(p => {
      const matchSearch = !search ||
        (p.id && p.id.toLowerCase().includes(search)) ||
        (p.invoice_id && p.invoice_id.toLowerCase().includes(search)) ||
        (p.patient_name && p.patient_name.toLowerCase().includes(search)) ||
        (p.reference_number && p.reference_number.toLowerCase().includes(search));
      const matchMethod = !method || (p.payment_method || '').toLowerCase() === method;
      return matchSearch && matchMethod;
    });

    const tbody = document.getElementById('payments-table-body');
    if (tbody) tbody.innerHTML = this.renderPaymentRows(filtered);
  },

  async viewReceipt(invoiceId) {
    try {
      const res = await api.billing.getReceipt(invoiceId);
      const { hospital, invoice } = res.data;
      const balance = (invoice.total_amount - invoice.paid_amount).toFixed(2);

      const modalHtml = `
        <div class="modal-header">
          <h3>Hospital Invoice & Payment Receipt</h3>
          <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
        </div>
        <div class="modal-body" id="receipt-print-area">
          
          <div class="receipt-header">
            <div>
              <h2 style="font-size: 1.25rem; font-weight: 800; color: var(--primary);">${hospital.name}</h2>
              <div style="font-size: 0.8rem; color: var(--text-muted);">${hospital.address}</div>
              <div style="font-size: 0.8rem; color: var(--text-muted);">${hospital.phone} • ${hospital.email}</div>
            </div>
            <div style="text-align: right;">
              <h3 style="font-size: 1.1rem; font-weight: 700; color: var(--secondary);">${invoice.id}</h3>
              <div style="font-size: 0.8rem; color: var(--text-muted);">Issue Date: ${invoice.issue_date}</div>
              <div><span class="badge ${invoice.status === 'paid' ? 'badge-success' : 'badge-danger'}">${invoice.status.toUpperCase()}</span></div>
            </div>
          </div>

          <div style="margin-bottom: 1.25rem; font-size: 0.85rem;">
            <strong>Billed To:</strong> ${invoice.patient_name} (MRN: ${invoice.patient_id})<br>
            ${invoice.patient?.insurance_provider ? `Insurance Provider: <strong>${invoice.patient.insurance_provider}</strong> (Policy: ${invoice.patient.insurance_policy_number || 'Verified'})` : 'Self-Pay Account'}
            ${invoice.notes ? `<div style="font-size: 0.775rem; color: var(--text-muted); margin-top: 4px;"><em>Details: ${invoice.notes}</em></div>` : ''}
          </div>

          <table class="data-table" style="margin-bottom: 1rem;">
            <thead>
              <tr>
                <th>Service / Item</th>
                <th>Category</th>
                <th style="text-align: right;">Qty</th>
                <th style="text-align: right;">Unit Price</th>
                <th style="text-align: right;">Amount</th>
              </tr>
            </thead>
            <tbody>
              ${(invoice.items || []).map(item => `
                <tr>
                  <td><strong>${item.description}</strong></td>
                  <td><span class="badge badge-neutral">${item.item_type}</span></td>
                  <td style="text-align: right;">${item.quantity}</td>
                  <td style="text-align: right;">$${item.unit_price.toFixed(2)}</td>
                  <td style="text-align: right; font-weight: 600;">$${item.total_price.toFixed(2)}</td>
                </tr>
              `).join('')}
            </tbody>
          </table>

          <div class="receipt-totals">
            <div class="receipt-total-row"><span>Subtotal:</span> <span>$${invoice.subtotal.toFixed(2)}</span></div>
            <div class="receipt-total-row"><span>Discount:</span> <span>-$${invoice.discount_amount.toFixed(2)}</span></div>
            <div class="receipt-total-row"><span>Tax (5%):</span> <span>+$${invoice.tax_amount.toFixed(2)}</span></div>
            <div class="receipt-total-row grand-total"><span>Total Due:</span> <span>$${invoice.total_amount.toFixed(2)}</span></div>
            <div class="receipt-total-row" style="color: var(--accent); font-weight: 700;"><span>Amount Paid:</span> <span>$${invoice.paid_amount.toFixed(2)}</span></div>
            <div class="receipt-total-row" style="color: var(--danger); font-weight: 700;"><span>Balance Remaining:</span> <span>$${balance}</span></div>
          </div>

          <!-- Payment Transactions Breakdown -->
          ${invoice.payments?.length ? `
            <div style="margin-top: 1.5rem; border-top: 1px solid var(--border-color); padding-top: 1rem;">
              <h4 style="font-size: 0.85rem; font-weight: 700; color: var(--secondary); margin-bottom: 0.5rem;">Recorded Payments</h4>
              ${invoice.payments.map(p => `
                <div style="display: flex; justify-content: space-between; font-size: 0.775rem; color: var(--text-muted); margin-bottom: 0.25rem;">
                  <span>${p.payment_date} via <strong>${this.getMethodMeta(p.payment_method).title}</strong> (Ref: ${p.reference_number || 'N/A'})</span>
                  <span style="font-weight: 600; color: var(--accent);">$${p.amount.toFixed(2)}</span>
                </div>
              `).join('')}
            </div>
          ` : ''}

        </div>
        <div class="modal-footer">
          <button class="btn btn-secondary" onclick="window.print()">🖨️ Print Receipt</button>
          ${invoice.status !== 'paid' ? `
            <button class="btn btn-primary" onclick="App.closeActiveModal(); BillingView.openPaymentModal('${invoice.id}', '${balance}')">💳 Pay $${balance}</button>
          ` : ''}
          <button class="btn btn-secondary" onclick="App.closeActiveModal()">Close</button>
        </div>
      `;

      App.showDynamicModal(modalHtml);
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  openPaymentModal(invoiceId, balance) {
    const defaultSaved = this.paymentMethodsList.find(m => m.is_default === 1) || this.paymentMethodsList[0];
    this.selectedCheckoutMethod = defaultSaved ? defaultSaved.method_type : 'credit_card';
    const isStaff = ['admin', 'accountant', 'staff'].includes(api.user.role);

    const methods = [
      { id: 'credit_card', icon: '💳', label: 'Credit Card', sub: 'Visa / MC / Amex' },
      { id: 'debit_card', icon: '💳', label: 'Debit Card', sub: 'Instant Bank Card' },
      { id: 'upi', icon: '📱', label: 'UPI / QR Pay', sub: 'GPay / PhonePe' },
      { id: 'net_banking', icon: '🏦', label: 'Net Banking', sub: 'ACH / NEFT / IMPS' },
      { id: 'wallet', icon: '👛', label: 'Digital Wallet', sub: 'Apple / Google Pay' },
      { id: 'insurance', icon: '🛡️', label: 'Insurance', sub: 'Claim Settlement' }
    ];
    if (isStaff) {
      methods.push({ id: 'cash', icon: '💵', label: 'Cash Cashier', sub: 'Hospital Desk' });
    }

    const modalHtml = `
      <div class="modal-header">
        <div>
          <h3 style="margin: 0;">Complete Payment • ${invoiceId}</h3>
          <span style="font-size: 0.775rem; color: var(--slate-500);">256-bit Encrypted Hospital Payment Checkout</span>
        </div>
        <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
      </div>
      <form onsubmit="BillingView.submitPayment(event, '${invoiceId}')">
        <div class="modal-body">
          <div style="background: linear-gradient(135deg, #f8fafc 0%, #eff6ff 100%); padding: 0.85rem 1rem; border-radius: 10px; border: 1px solid #bfdbfe; margin-bottom: 1rem; display: flex; justify-content: space-between; align-items: center;">
            <div>
              <div style="font-size: 0.775rem; color: var(--slate-600); font-weight: 600;">Outstanding Balance Due</div>
              <div style="font-size: 1.5rem; font-weight: 800; color: var(--danger);">$${balance}</div>
            </div>
            <div style="width: 140px;">
              <label style="font-size: 0.725rem; font-weight: 700; color: var(--slate-700);">Pay Amount ($)</label>
              <input type="number" id="pay-amount" class="form-input" value="${balance}" min="1" max="${balance}" step="0.01" required>
            </div>
          </div>

          ${this.paymentMethodsList.length > 0 ? `
            <div class="form-group" style="margin-bottom: 1rem;">
              <label class="form-label">⚡ Quick Pay Using Saved Method</label>
              <select id="pay-saved-method" class="form-select" onchange="BillingView.applySavedPaymentMethod(this.value)">
                <option value="">-- Enter new payment details below --</option>
                ${this.paymentMethodsList.map(pm => `
                  <option value="${pm.id}" ${defaultSaved && defaultSaved.id === pm.id ? 'selected' : ''}>
                    ${this.getMethodMeta(pm.method_type).icon} ${pm.label} (${pm.masked_account})
                  </option>
                `).join('')}
              </select>
            </div>
          ` : ''}

          <label class="form-label">Choose Payment Method</label>
          <div class="pm-method-grid">
            ${methods.map(m => `
              <button type="button" id="pm-tile-${m.id}" class="pm-method-tile ${this.selectedCheckoutMethod === m.id ? 'active' : ''}" onclick="BillingView.selectCheckoutMethod('${m.id}')">
                <span class="pm-tile-icon">${m.icon}</span>
                <span class="pm-tile-label">${m.label}</span>
                <span class="pm-tile-sub">${m.sub}</span>
              </button>
            `).join('')}
          </div>

          <input type="hidden" id="pay-method" value="${this.selectedCheckoutMethod}">

          <!-- Dynamic Method Details Area -->
          <div id="pm-dynamic-details" style="background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 12px; padding: 0.9rem; margin-bottom: 0.85rem;">
            ${this.renderMethodFields(this.selectedCheckoutMethod, defaultSaved)}
          </div>

          <div class="form-group" style="margin-bottom: 0;">
            <label class="form-label">Payment Notes / Reference Override (Optional)</label>
            <input type="text" id="pay-ref" class="form-input" placeholder="Auto-generated if left blank (e.g. TXN-88201)">
          </div>
        </div>
        <div class="modal-footer">
          <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
          <button type="submit" class="btn btn-primary" id="pay-submit-btn">🔒 Pay $${balance} Securely</button>
        </div>
      </form>
    `;

    App.showDynamicModal(modalHtml);
  },

  selectCheckoutMethod(methodId) {
    this.selectedCheckoutMethod = methodId;
    const hidden = document.getElementById('pay-method');
    if (hidden) hidden.value = methodId;

    document.querySelectorAll('.pm-method-tile').forEach(el => el.classList.remove('active'));
    const activeTile = document.getElementById(`pm-tile-${methodId}`);
    if (activeTile) activeTile.classList.add('active');

    const savedDropdown = document.getElementById('pay-saved-method');
    if (savedDropdown) savedDropdown.value = '';

    const container = document.getElementById('pm-dynamic-details');
    if (container) container.innerHTML = this.renderMethodFields(methodId, null);
  },

  applySavedPaymentMethod(pmId) {
    if (!pmId) return;
    const pm = this.paymentMethodsList.find(m => m.id === pmId);
    if (!pm) return;

    this.selectedCheckoutMethod = pm.method_type;
    const hidden = document.getElementById('pay-method');
    if (hidden) hidden.value = pm.method_type;

    document.querySelectorAll('.pm-method-tile').forEach(el => el.classList.remove('active'));
    const activeTile = document.getElementById(`pm-tile-${pm.method_type}`);
    if (activeTile) activeTile.classList.add('active');

    const container = document.getElementById('pm-dynamic-details');
    if (container) container.innerHTML = this.renderMethodFields(pm.method_type, pm);
  },

  renderMethodFields(method, savedPm = null) {
    if (method === 'credit_card' || method === 'debit_card') {
      const cardVal = savedPm ? savedPm.masked_account : '';
      const expVal = savedPm?.expiry || '09/29';
      return `
        <div style="font-size: 0.775rem; font-weight: 700; color: var(--slate-700); margin-bottom: 0.5rem;">
          💳 ${method === 'credit_card' ? 'Credit Card' : 'Debit Card'} Details
        </div>
        <div class="form-group" style="margin-bottom: 0.6rem;">
          <input type="text" id="pm-card-number" class="form-input" placeholder="Card Number (e.g. 4242 4242 4242 4242)" value="${cardVal}">
        </div>
        <div style="display: grid; grid-template-columns: 1fr 1fr 1fr; gap: 0.5rem;">
          <input type="text" id="pm-card-holder" class="form-input" placeholder="Name on Card" value="${api.user?.name || ''}">
          <input type="text" id="pm-card-expiry" class="form-input" placeholder="MM/YY" value="${expVal}">
          <input type="password" id="pm-card-cvv" class="form-input" placeholder="CVV" maxlength="4" value="${savedPm ? '123' : ''}">
        </div>
        ${!savedPm ? `
          <label style="display: flex; align-items: center; gap: 0.4rem; margin-top: 0.6rem; font-size: 0.75rem; color: var(--slate-600); cursor: pointer;">
            <input type="checkbox" id="pm-save-checkbox"> Save this card securely for future hospital payments
          </label>
        ` : ''}
      `;
    }

    if (method === 'upi') {
      const upiVal = savedPm ? savedPm.masked_account : '';
      return `
        <div style="font-size: 0.775rem; font-weight: 700; color: var(--slate-700); margin-bottom: 0.5rem;">
          📱 Pay via UPI App or Scan QR Code
        </div>
        <div class="form-group" style="margin-bottom: 0.5rem;">
          <input type="text" id="pm-upi-id" class="form-input" placeholder="Enter UPI ID (e.g. name@okicici, name@ybl)" value="${upiVal}">
        </div>
        <div class="pm-upi-qr-box">
          <svg width="56" height="56" viewBox="0 0 24 24" fill="none" stroke="#0f172a" stroke-width="1.6">
            <rect x="3" y="3" width="7" height="7"/><rect x="14" y="3" width="7" height="7"/><rect x="3" y="14" width="7" height="7"/>
            <path d="M14 14h3v3h-3zM18 14h3v3h-3zM14 18h3v3h-3zM19 19h2v2h-2z"/>
          </svg>
          <div style="font-size: 0.75rem; color: var(--slate-600);">
            <strong>Metro General UPI Merchant:</strong><br>
            <code>metrogeneral@okaxis</code><br>
            <span>Supports Google Pay, PhonePe, Paytm, BHIM</span>
          </div>
        </div>
        ${!savedPm ? `
          <label style="display: flex; align-items: center; gap: 0.4rem; margin-top: 0.6rem; font-size: 0.75rem; color: var(--slate-600); cursor: pointer;">
            <input type="checkbox" id="pm-save-checkbox"> Save this UPI ID for 1-click checkout
          </label>
        ` : ''}
      `;
    }

    if (method === 'net_banking' || method === 'bank_transfer') {
      return `
        <div style="font-size: 0.775rem; font-weight: 700; color: var(--slate-700); margin-bottom: 0.5rem;">
          🏦 Net Banking / Direct Bank Transfer
        </div>
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 0.5rem;">
          <select id="pm-bank-name" class="form-select">
            <option value="HDFC Bank">HDFC Bank</option>
            <option value="ICICI Bank">ICICI Bank</option>
            <option value="State Bank of India">State Bank of India</option>
            <option value="Chase / JPMorgan">Chase / JPMorgan</option>
            <option value="Bank of America">Bank of America</option>
            <option value="Citibank">Citibank</option>
          </select>
          <input type="text" id="pm-bank-acct" class="form-input" placeholder="Account / UTR #" value="${savedPm ? savedPm.masked_account : ''}">
        </div>
      `;
    }

    if (method === 'wallet') {
      return `
        <div style="font-size: 0.775rem; font-weight: 700; color: var(--slate-700); margin-bottom: 0.5rem;">
          👛 Digital Wallet Checkout
        </div>
        <select id="pm-wallet-provider" class="form-select">
          <option value="Apple Pay">Apple Pay (Touch ID Verified)</option>
          <option value="Google Pay">Google Pay</option>
          <option value="PayPal">PayPal Express</option>
          <option value="Amazon Pay">Amazon Pay</option>
        </select>
      `;
    }

    if (method === 'insurance') {
      return `
        <div style="font-size: 0.775rem; font-weight: 700; color: var(--slate-700); margin-bottom: 0.5rem;">
          🛡️ Health Insurance Claim Settlement
        </div>
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 0.5rem;">
          <input type="text" id="pm-ins-provider" class="form-input" placeholder="Insurer (e.g. Blue Cross)" value="${savedPm?.provider || ''}">
          <input type="text" id="pm-ins-claim" class="form-input" placeholder="Policy / Pre-Auth #" value="${savedPm?.masked_account || ''}">
        </div>
      `;
    }

    return `
      <div style="font-size: 0.8rem; color: var(--slate-600);">
        💵 <strong>Hospital Front-Desk Cashier:</strong> Cash or physical POS terminal receipt will be recorded under your staff profile.
      </div>
    `;
  },

  async submitPayment(event, invoiceId) {
    event.preventDefault();
    const amount = parseFloat(document.getElementById('pay-amount').value);
    const payment_method = document.getElementById('pay-method').value;
    let reference_number = (document.getElementById('pay-ref')?.value || '').trim();
    const shouldSave = document.getElementById('pm-save-checkbox')?.checked;

    let noteDetail = '';
    if (payment_method === 'credit_card' || payment_method === 'debit_card') {
      const cardNum = (document.getElementById('pm-card-number')?.value || '').trim();
      const expiry = (document.getElementById('pm-card-expiry')?.value || '').trim();
      if (cardNum && !reference_number) {
        const clean = cardNum.replace(/[^0-9*]/g, '');
        reference_number = `CARD-${clean.slice(-4) || 'AUTH'}`;
      }
      if (shouldSave && cardNum) {
        await api.billing.addPaymentMethod({
          method_type: payment_method,
          provider: cardNum.startsWith('5') ? 'Mastercard' : 'Visa',
          account_number: cardNum,
          expiry: expiry || '12/29'
        }).catch(() => {});
      }
    } else if (payment_method === 'upi') {
      const upiId = (document.getElementById('pm-upi-id')?.value || '').trim();
      if (upiId && !reference_number) {
        reference_number = `UPI-${upiId}`;
      }
      if (shouldSave && upiId) {
        await api.billing.addPaymentMethod({
          method_type: 'upi',
          provider: upiId.includes('ybl') ? 'PhonePe' : 'Google Pay',
          account_number: upiId
        }).catch(() => {});
      }
    } else if (payment_method === 'net_banking' || payment_method === 'bank_transfer') {
      const bank = document.getElementById('pm-bank-name')?.value || 'Bank';
      const acct = document.getElementById('pm-bank-acct')?.value || '';
      if (!reference_number) reference_number = `${bank.split(' ')[0].toUpperCase()}-${acct.slice(-4) || 'NEFT'}`;
      noteDetail = `Settled via ${bank}`;
    } else if (payment_method === 'wallet') {
      const wallet = document.getElementById('pm-wallet-provider')?.value || 'Digital Wallet';
      if (!reference_number) reference_number = `WLT-${wallet.replace(/\s+/g, '').toUpperCase()}`;
      noteDetail = `Paid via ${wallet}`;
    } else if (payment_method === 'insurance') {
      const ins = document.getElementById('pm-ins-provider')?.value || 'Insurance';
      const claim = document.getElementById('pm-ins-claim')?.value || '';
      if (!reference_number && claim) reference_number = claim;
      noteDetail = `Claim via ${ins}`;
    }

    try {
      await api.billing.recordPayment(invoiceId, {
        amount,
        payment_method,
        reference_number,
        notes: noteDetail
      });
      showToast(`Payment of $${amount.toFixed(2)} processed via ${this.getMethodMeta(payment_method).title}!`, 'success');
      App.closeActiveModal();
      App.navigate('billing');
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  openAddPaymentMethodModal() {
    const modalHtml = `
      <div class="modal-header">
        <div>
          <h3 style="margin: 0;">Add Payment Method</h3>
          <span style="font-size: 0.775rem; color: var(--slate-500);">Save a Card, UPI ID, Net Banking account, Wallet, or Insurance card</span>
        </div>
        <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
      </div>
      <form onsubmit="BillingView.submitAddPaymentMethod(event)">
        <div class="modal-body">
          <div class="form-group">
            <label class="form-label">Payment Method Type</label>
            <select id="new-pm-type" class="form-select" onchange="BillingView.updateAddMethodPlaceholders()" required>
              <option value="credit_card">💳 Credit Card (Visa / Mastercard / Amex)</option>
              <option value="debit_card">💳 Debit Card</option>
              <option value="upi">📱 UPI ID (Google Pay / PhonePe / Paytm)</option>
              <option value="net_banking">🏦 Bank Account / Net Banking</option>
              <option value="wallet">👛 Digital Wallet (Apple Pay / Google Pay / PayPal)</option>
              <option value="insurance">🛡️ Health Insurance Policy</option>
            </select>
          </div>

          <div class="form-group">
            <label class="form-label">Provider / Bank Name</label>
            <input type="text" id="new-pm-provider" class="form-input" placeholder="e.g. Visa, HDFC Bank, Google Pay, Blue Cross" required>
          </div>

          <div class="form-group">
            <label class="form-label" id="new-pm-account-label">Card Number / UPI ID / Account Number</label>
            <input type="text" id="new-pm-account" class="form-input" placeholder="e.g. 4242 4242 4242 4242" required>
          </div>

          <div class="form-grid">
            <div class="form-group">
              <label class="form-label">Nickname / Label (Optional)</label>
              <input type="text" id="new-pm-label" class="form-input" placeholder="e.g. Personal Visa Card">
            </div>
            <div class="form-group" id="new-pm-expiry-group">
              <label class="form-label">Expiry (MM/YY)</label>
              <input type="text" id="new-pm-expiry" class="form-input" placeholder="09/29">
            </div>
          </div>

          <label style="display: flex; align-items: center; gap: 0.5rem; font-size: 0.85rem; color: var(--slate-700); cursor: pointer;">
            <input type="checkbox" id="new-pm-default" checked> Set as default payment method
          </label>
        </div>
        <div class="modal-footer">
          <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
          <button type="submit" class="btn btn-primary">Save Payment Method</button>
        </div>
      </form>
    `;
    App.showDynamicModal(modalHtml);
  },

  updateAddMethodPlaceholders() {
    const type = document.getElementById('new-pm-type')?.value;
    const acctInput = document.getElementById('new-pm-account');
    const provInput = document.getElementById('new-pm-provider');
    const expGroup = document.getElementById('new-pm-expiry-group');
    if (!acctInput || !provInput) return;

    if (type === 'upi') {
      provInput.placeholder = 'e.g. Google Pay, PhonePe, Paytm';
      acctInput.placeholder = 'e.g. patient@okicici or 9876543210@ybl';
      if (expGroup) expGroup.style.display = 'none';
    } else if (type === 'net_banking') {
      provInput.placeholder = 'e.g. HDFC Bank, Chase, ICICI';
      acctInput.placeholder = 'Account Number (last 4 masked automatically)';
      if (expGroup) expGroup.style.display = 'none';
    } else if (type === 'insurance') {
      provInput.placeholder = 'e.g. Blue Cross Shield, Star Health, Aetna';
      acctInput.placeholder = 'Insurance Policy / Member ID';
      if (expGroup) expGroup.style.display = 'none';
    } else if (type === 'wallet') {
      provInput.placeholder = 'e.g. Apple Pay, Google Pay, PayPal';
      acctInput.placeholder = 'Wallet Email or Phone Number';
      if (expGroup) expGroup.style.display = 'none';
    } else {
      provInput.placeholder = 'e.g. Visa, Mastercard, RuPay';
      acctInput.placeholder = 'e.g. 4242 4242 4242 4242';
      if (expGroup) expGroup.style.display = 'block';
    }
  },

  async submitAddPaymentMethod(event) {
    event.preventDefault();
    const data = {
      method_type: document.getElementById('new-pm-type').value,
      provider: document.getElementById('new-pm-provider').value.trim(),
      account_number: document.getElementById('new-pm-account').value.trim(),
      label: document.getElementById('new-pm-label').value.trim(),
      expiry: document.getElementById('new-pm-expiry')?.value?.trim() || null,
      is_default: document.getElementById('new-pm-default').checked
    };

    try {
      await api.billing.addPaymentMethod(data);
      showToast('Payment method added and saved securely!', 'success');
      App.closeActiveModal();
      this.activeTab = 'methods';
      App.navigate('billing');
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  async setDefaultMethod(id) {
    try {
      await api.billing.setDefaultPaymentMethod(id);
      showToast('Default payment method updated!', 'success');
      this.activeTab = 'methods';
      App.navigate('billing');
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  async deleteSavedMethod(id) {
    try {
      await api.billing.deletePaymentMethod(id);
      showToast('Payment method removed.', 'info');
      this.activeTab = 'methods';
      App.navigate('billing');
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  async openCreateInvoiceModal(preselectedPatientId = null) {
    try {
      const res = await api.patients.getAll();
      const patients = res.data || [];

      const modalHtml = `
        <div class="modal-header">
          <h3>Generate Patient Invoice</h3>
          <button class="modal-close-btn" onclick="App.closeActiveModal()">✕</button>
        </div>
        <form onsubmit="BillingView.submitCreateInvoice(event)">
          <div class="modal-body">
            <div class="form-group">
              <label class="form-label">Select Patient</label>
              <select id="inv-patient-id" class="form-select" required>
                ${patients.map(p => `
                  <option value="${p.id}" ${preselectedPatientId === p.id ? 'selected' : ''}>
                    ${p.name} (${p.id})${p.insurance_provider ? ` - [Insured: ${p.insurance_provider}]` : ''}
                  </option>
                `).join('')}
              </select>
            </div>

            <div class="form-group">
              <label class="form-label">Discount Amount ($)</label>
              <input type="number" id="inv-discount" class="form-input" value="0" min="0" step="5">
            </div>

            <!-- Dynamic Line Items -->
            <div style="margin-top: 1rem; border-top: 1px solid var(--border-color); padding-top: 1rem;">
              <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 0.5rem;">
                <label class="form-label" style="margin-bottom: 0;">Billable Items</label>
                <button type="button" class="btn btn-secondary btn-sm" onclick="BillingView.addInvoiceRow()">+ Add Item</button>
              </div>

              <div id="invoice-items-rows" style="display: flex; flex-direction: column; gap: 0.5rem;">
                <div class="invoice-item-row" style="display: grid; grid-template-columns: 2fr 1fr 1fr auto; gap: 0.5rem; align-items: center;">
                  <input type="text" class="form-input inv-item-desc" placeholder="Service description..." value="Specialist Clinical Consultation" required>
                  <select class="form-select inv-item-type">
                    <option value="consultation">Consultation</option>
                    <option value="procedure">Procedure</option>
                    <option value="laboratory">Lab Test</option>
                    <option value="pharmacy">Pharmacy</option>
                    <option value="room_charge">Room/Bed</option>
                  </select>
                  <input type="number" class="form-input inv-item-price" placeholder="Price ($)" value="150" min="1" step="5" required>
                  <button type="button" class="btn btn-danger btn-sm" onclick="this.parentElement.remove()">✕</button>
                </div>
              </div>
            </div>

            <div class="form-group" style="margin-top: 1rem;">
              <label class="form-label">Invoice Notes</label>
              <textarea id="inv-notes" class="form-textarea" placeholder="Payment terms, insurer claim details, or instructions..."></textarea>
            </div>
          </div>
          <div class="modal-footer">
            <button type="button" class="btn btn-secondary" onclick="App.closeActiveModal()">Cancel</button>
            <button type="submit" class="btn btn-primary">Create Invoice</button>
          </div>
        </form>
      `;

      App.showDynamicModal(modalHtml);
    } catch (err) {
      showToast(err.message, 'error');
    }
  },

  addInvoiceRow() {
    const container = document.getElementById('invoice-items-rows');
    if (!container) return;

    const row = document.createElement('div');
    row.className = 'invoice-item-row';
    row.style.cssText = 'display: grid; grid-template-columns: 2fr 1fr 1fr auto; gap: 0.5rem; align-items: center;';
    row.innerHTML = `
      <input type="text" class="form-input inv-item-desc" placeholder="Service description..." required>
      <select class="form-select inv-item-type">
        <option value="procedure">Procedure</option>
        <option value="laboratory">Lab Test</option>
        <option value="pharmacy">Pharmacy</option>
        <option value="consultation">Consultation</option>
        <option value="room_charge">Room/Bed</option>
      </select>
      <input type="number" class="form-input inv-item-price" placeholder="Price ($)" value="50" min="1" step="5" required>
      <button type="button" class="btn btn-danger btn-sm" onclick="this.parentElement.remove()">✕</button>
    `;
    container.appendChild(row);
  },

  async submitCreateInvoice(event) {
    event.preventDefault();
    const patient_id = document.getElementById('inv-patient-id').value;
    const discount_amount = parseFloat(document.getElementById('inv-discount').value) || 0;
    const notes = document.getElementById('inv-notes').value;

    const rows = document.querySelectorAll('.invoice-item-row');
    const items = [];
    rows.forEach(row => {
      const desc = row.querySelector('.inv-item-desc').value;
      const type = row.querySelector('.inv-item-type').value;
      const price = parseFloat(row.querySelector('.inv-item-price').value) || 0;
      if (desc && price > 0) {
        items.push({
          description: desc,
          item_type: type,
          quantity: 1,
          unit_price: price
        });
      }
    });

    if (items.length === 0) {
      showToast('Please add at least one billable item', 'warning');
      return;
    }

    try {
      await api.billing.createInvoice({ patient_id, discount_amount, notes, items });
      showToast('Invoice generated successfully!', 'success');
      App.closeActiveModal();
      App.navigate('billing');
    } catch (err) {
      showToast(err.message, 'error');
    }
  }
};

window.BillingView = BillingView;
