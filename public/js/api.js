/**
 * Client-Side API & Auth Module
 */
const API_BASE = '/api';

class ApiClient {
  constructor() {
    this.token = localStorage.getItem('hms_token') || null;
    this.user = JSON.parse(localStorage.getItem('hms_user') || 'null');
  }

  setSession(token, user) {
    this.token = token;
    this.user = user;
    localStorage.setItem('hms_token', token);
    localStorage.setItem('hms_user', JSON.stringify(user));
  }

  clearSession() {
    this.token = null;
    this.user = null;
    localStorage.removeItem('hms_token');
    localStorage.removeItem('hms_user');
  }

  isAuthenticated() {
    return !!this.token && !!this.user;
  }

  getCsrfToken() {
    const match = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]+)/);
    return match ? decodeURIComponent(match[1]) : null;
  }

  async ensureCsrfToken() {
    const existing = this.getCsrfToken();
    if (existing) return existing;
    await fetch(`${API_BASE}/health`, { credentials: 'same-origin' });
    return this.getCsrfToken();
  }

  async request(endpoint, options = {}) {
    const url = `${API_BASE}${endpoint}`;
    const method = (options.method || 'GET').toUpperCase();
    const isFormData = typeof FormData !== 'undefined' && options.body instanceof FormData;
    const headers = {
      ...(isFormData ? {} : { 'Content-Type': 'application/json' }),
      ...(options.headers || {})
    };

    if (this.token) {
      headers['Authorization'] = `Bearer ${this.token}`;
    }

    if (method !== 'GET' && method !== 'HEAD' && method !== 'OPTIONS' && !headers['X-XSRF-TOKEN']) {
      const csrfToken = await this.ensureCsrfToken();
      if (csrfToken) {
        headers['X-XSRF-TOKEN'] = csrfToken;
      }
    }

    try {
      const response = await fetch(url, {
        ...options,
        method,
        credentials: 'same-origin',
        headers
      });

      const data = await response.json().catch(() => ({}));

      if (!response.ok) {
        if (response.status === 401) {
          // Token expired or invalid
          this.clearSession();
          window.dispatchEvent(new CustomEvent('auth:expired'));
        }
        throw new Error(data.error || `Request failed with status ${response.status}`);
      }

      return data;
    } catch (err) {
      console.error(`API Error [${options.method || 'GET'} ${endpoint}]:`, err);
      throw err;
    }
  }

  // --- Auth Endpoints ---
  auth = {
    login: async (email, password) => {
      const res = await this.request('/auth/login', {
        method: 'POST',
        body: JSON.stringify({ email, password })
      });
      if (res.token && res.user) {
        this.setSession(res.token, res.user);
      }
      return res;
    },
    register: async (data) => {
      const res = await this.request('/auth/register', {
        method: 'POST',
        body: JSON.stringify(data)
      });
      if (res.token && res.user) {
        this.setSession(res.token, res.user);
      }
      return res;
    },
    sendOtp: (payload, purpose = 'login') => {
      const body = typeof payload === 'string'
        ? { identifier: payload, purpose }
        : { ...(payload || {}), purpose: (payload && payload.purpose) || purpose };
      return this.request('/auth/otp/send', {
        method: 'POST',
        body: JSON.stringify(body)
      });
    },
    verifyOtp: async (payload, code, purpose = 'login') => {
      const body = typeof payload === 'string'
        ? { identifier: payload, code, purpose }
        : { ...(payload || {}), code: (payload && payload.code) || code, purpose: (payload && payload.purpose) || purpose };
      const res = await this.request('/auth/otp/verify', {
        method: 'POST',
        body: JSON.stringify(body)
      });
      if (res.token && res.user) {
        this.setSession(res.token, res.user);
      }
      return res;
    },
    loginWithBiometric: async (email, credentialId) => {
      const res = await this.request('/auth/biometric/login', {
        method: 'POST',
        body: JSON.stringify({ email, credentialId })
      });
      if (res.token && res.user) {
        this.setSession(res.token, res.user);
      }
      return res;
    },
    registerBiometric: (data = {}) => this.request('/auth/biometric/register', {
      method: 'POST',
      body: JSON.stringify(data)
    }),
    getMe: () => this.request('/auth/me'),
    updateProfile: (data) => this.request('/auth/profile', { method: 'PUT', body: JSON.stringify(data) }),
    changePassword: (oldPassword, newPassword) => this.request('/auth/change-password', {
      method: 'POST',
      body: JSON.stringify({ oldPassword, newPassword })
    }),
    logout: () => {
      this.clearSession();
      window.dispatchEvent(new CustomEvent('auth:logout'));
    }
  };

  // --- Administration Endpoints ---
  admin = {
    getOverview: () => this.request('/admin/overview'),
    getSettings: () => this.request('/admin/settings'),
    updateSettings: (data) => this.request('/admin/settings', { method: 'PUT', body: JSON.stringify(data) }),
    getAuditLogs: (params = {}) => {
      const qs = new URLSearchParams(params).toString();
      return this.request(`/admin/audit-logs${qs ? `?${qs}` : ''}`);
    },
    getBeds: (params = {}) => {
      const qs = new URLSearchParams(params).toString();
      return this.request(`/admin/beds${qs ? `?${qs}` : ''}`);
    },
    createBed: (data) => this.request('/admin/beds', { method: 'POST', body: JSON.stringify(data) }),
    updateBed: (id, data) => this.request(`/admin/beds/${id}`, { method: 'PUT', body: JSON.stringify(data) }),
    getUsers: () => this.request('/admin/users'),
    createUser: (data) => this.request('/admin/users', {
      method: 'POST',
      body: JSON.stringify(data)
    }),
    toggleUserStatus: (id, isActive) => this.request(`/admin/users/${id}/status`, {
      method: 'PUT',
      body: JSON.stringify({ is_active: isActive })
    }),
    resetUserPassword: (id, tempPassword = '') => this.request(`/admin/users/${id}/reset-password`, {
      method: 'POST',
      body: JSON.stringify(tempPassword ? { temp_password: tempPassword } : {})
    })
  };

  // --- Departments Endpoints ---
  departments = {
    getAll: () => this.request('/departments'),
    getById: (id) => this.request(`/departments/${id}`),
    create: (data) => this.request('/departments', { method: 'POST', body: JSON.stringify(data) }),
    update: (id, data) => this.request(`/departments/${id}`, { method: 'PUT', body: JSON.stringify(data) }),
    delete: (id) => this.request(`/departments/${id}`, { method: 'DELETE' })
  };

  // --- Doctors Endpoints ---
  doctors = {
    getAll: (params = {}) => {
      const qs = new URLSearchParams(params).toString();
      return this.request(`/doctors${qs ? `?${qs}` : ''}`);
    },
    getById: (id) => this.request(`/doctors/${id}`),
    getSchedule: (id, date) => this.request(`/doctors/${id}/schedule${date ? `?date=${date}` : ''}`),
    create: (data) => this.request('/doctors', { method: 'POST', body: JSON.stringify(data) }),
    update: (id, data) => this.request(`/doctors/${id}`, { method: 'PUT', body: JSON.stringify(data) }),
    updateAvailability: (id, status) => this.request(`/doctors/${id}/availability`, {
      method: 'PUT',
      body: JSON.stringify({ status })
    }),
    delete: (id) => this.request(`/doctors/${id}`, { method: 'DELETE' })
  };

  // --- Patients Endpoints ---
  patients = {
    getAll: (params = {}) => {
      const qs = new URLSearchParams(params).toString();
      return this.request(`/patients${qs ? `?${qs}` : ''}`);
    },
    getMe: () => this.request('/patients/me'),
    getById: (id) => this.request(`/patients/${id}`),
    create: (data) => this.request('/patients', { method: 'POST', body: JSON.stringify(data) }),
    update: (id, data) => this.request(`/patients/${id}`, { method: 'PUT', body: JSON.stringify(data) }),
    admit: (id, data) => this.request(`/patients/${id}/admit`, { method: 'POST', body: JSON.stringify(data) }),
    discharge: (id, data) => this.request(`/patients/${id}/discharge`, { method: 'POST', body: JSON.stringify(data) }),
    addMedicalRecord: (id, data) => this.request(`/patients/${id}/records`, { method: 'POST', body: JSON.stringify(data) }),
    delete: (id) => this.request(`/patients/${id}`, { method: 'DELETE' })
  };

  // --- Appointments Endpoints ---
  appointments = {
    getAll: (params = {}) => {
      const qs = new URLSearchParams(params).toString();
      return this.request(`/appointments${qs ? `?${qs}` : ''}`);
    },
    getById: (id) => this.request(`/appointments/${id}`),
    create: (data) => this.request('/appointments', { method: 'POST', body: JSON.stringify(data) }),
    updateStatus: (id, data) => this.request(`/appointments/${id}/status`, { method: 'PUT', body: JSON.stringify(data) }),
    reschedule: (id, data) => this.request(`/appointments/${id}/reschedule`, { method: 'PUT', body: JSON.stringify(data) }),
    cancel: (id, reason) => this.request(`/appointments/${id}`, { method: 'DELETE', body: JSON.stringify({ reason }) })
  };

  // --- Staff Endpoints ---
  staff = {
    getAll: (params = {}) => {
      const qs = new URLSearchParams(params).toString();
      return this.request(`/staff${qs ? `?${qs}` : ''}`);
    },
    getRoster: () => this.request('/staff/roster'),
    getById: (id) => this.request(`/staff/${id}`),
    create: (data) => this.request('/staff', { method: 'POST', body: JSON.stringify(data) }),
    update: (id, data) => this.request(`/staff/${id}`, { method: 'PUT', body: JSON.stringify(data) }),
    delete: (id) => this.request(`/staff/${id}`, { method: 'DELETE' })
  };

  // --- Billing Endpoints ---
  billing = {
    getAllInvoices: (params = {}) => {
      const qs = new URLSearchParams(params).toString();
      return this.request(`/billing/invoices${qs ? `?${qs}` : ''}`);
    },
    getPatientAccounts: (params = {}) => {
      const qs = new URLSearchParams(params).toString();
      return this.request(`/billing/patient-accounts${qs ? `?${qs}` : ''}`);
    },
    getInvoiceById: (id) => this.request(`/billing/invoices/${id}`),
    getReceipt: (id) => this.request(`/billing/invoices/${id}/receipt`),
    createInvoice: (data) => this.request('/billing/invoices', { method: 'POST', body: JSON.stringify(data) }),
    recordPayment: (id, data) => this.request(`/billing/invoices/${id}/payments`, { method: 'POST', body: JSON.stringify(data) }),
    getSummary: () => this.request('/billing/summary'),
    getPayments: (params = {}) => {
      const qs = new URLSearchParams(params).toString();
      return this.request(`/billing/payments${qs ? `?${qs}` : ''}`);
    },
    getPaymentMethods: () => this.request('/billing/payment-methods'),
    addPaymentMethod: (data) => this.request('/billing/payment-methods', { method: 'POST', body: JSON.stringify(data) }),
    setDefaultPaymentMethod: (id) => this.request(`/billing/payment-methods/${id}/default`, { method: 'PUT' }),
    deletePaymentMethod: (id) => this.request(`/billing/payment-methods/${id}`, { method: 'DELETE' })
  };

  // --- Laboratory Endpoints ---
  lab = {
    getAllTests: () => this.request('/lab/tests'),
    createTest: (data) => this.request('/lab/tests', { method: 'POST', body: JSON.stringify(data) }),
    getAllOrders: (params = {}) => {
      const qs = new URLSearchParams(params).toString();
      return this.request(`/lab/orders${qs ? `?${qs}` : ''}`);
    },
    getOrderById: (id) => this.request(`/lab/orders/${id}`),
    createOrder: (data) => this.request('/lab/orders', { method: 'POST', body: JSON.stringify(data) }),
    updateOrderStatus: (id, data) => this.request(`/lab/orders/${id}/status`, { method: 'PUT', body: JSON.stringify(data) }),
    uploadReport: (id, formData) => this.request(`/lab/orders/${id}/report`, { method: 'POST', body: formData }),
    downloadReport: async (id, fallbackFileName = 'lab-report.pdf') => {
      const headers = {};
      if (this.token) headers['Authorization'] = `Bearer ${this.token}`;
      const res = await fetch(`${API_BASE}/lab/orders/${encodeURIComponent(id)}/report`, {
        method: 'GET',
        credentials: 'same-origin',
        headers
      });
      if (!res.ok) {
        const errData = await res.json().catch(() => ({}));
        throw new Error(errData.error || `Failed to download report (${res.status})`);
      }
      const blob = await res.blob();
      const objUrl = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = objUrl;
      link.download = fallbackFileName;
      document.body.appendChild(link);
      link.click();
      link.remove();
      setTimeout(() => URL.revokeObjectURL(objUrl), 2000);
    },
    deleteOrder: (id) => this.request(`/lab/orders/${id}`, { method: 'DELETE' })
  };

  // --- Pharmacy Endpoints ---
  pharmacy = {
    getMetrics: () => this.request('/pharmacy/metrics'),
    getAllMedicines: (params = {}) => {
      const qs = new URLSearchParams(params).toString();
      return this.request(`/pharmacy/medicines${qs ? `?${qs}` : ''}`);
    },
    getMedicineById: (id) => this.request(`/pharmacy/medicines/${id}`),
    createMedicine: (data) => this.request('/pharmacy/medicines', { method: 'POST', body: JSON.stringify(data) }),
    updateMedicine: (id, data) => this.request(`/pharmacy/medicines/${id}`, { method: 'PUT', body: JSON.stringify(data) }),
    adjustStock: (id, data) => this.request(`/pharmacy/medicines/${id}/adjust-stock`, { method: 'POST', body: JSON.stringify(data) }),
    getAllPrescriptions: (params = {}) => {
      const qs = new URLSearchParams(params).toString();
      return this.request(`/pharmacy/prescriptions${qs ? `?${qs}` : ''}`);
    },
    getPrescriptionById: (id) => this.request(`/pharmacy/prescriptions/${id}`),
    createPrescription: (data) => this.request('/pharmacy/prescriptions', { method: 'POST', body: JSON.stringify(data) }),
    dispensePrescription: (id) => this.request(`/pharmacy/prescriptions/${id}/dispense`, { method: 'POST' }),
    cancelPrescription: (id, reason) => this.request(`/pharmacy/prescriptions/${id}/cancel`, { method: 'PUT', body: JSON.stringify({ reason }) }),
    getAllBills: (params = {}) => {
      const qs = new URLSearchParams(params).toString();
      return this.request(`/pharmacy/bills${qs ? `?${qs}` : ''}`);
    },
    getBillById: (id) => this.request(`/pharmacy/bills/${id}`),
    createBill: (data) => this.request('/pharmacy/bills', { method: 'POST', body: JSON.stringify(data) })
  };

  // --- Dedicated Patient Portal Endpoints ---
  patientPortal = {
    getDashboard: () => this.request('/patient-portal/dashboard'),
    getDoctors: (params = {}) => {
      const qs = new URLSearchParams(params).toString();
      return this.request(`/patient-portal/doctors${qs ? `?${qs}` : ''}`);
    },
    getDoctorSlots: (doctorId, date) => this.request(`/patient-portal/doctors/${encodeURIComponent(doctorId)}/slots${date ? `?date=${encodeURIComponent(date)}` : ''}`),
    getAppointments: () => this.request('/patient-portal/appointments'),
    getRecords: (params = {}) => {
      const qs = new URLSearchParams(params).toString();
      return this.request(`/patient-portal/records${qs ? `?${qs}` : ''}`);
    },
    getPrescriptions: () => this.request('/patient-portal/prescriptions'),
    getLabReports: () => this.request('/patient-portal/lab-reports'),
    getAdmissions: () => this.request('/patient-portal/admissions'),
    getBilling: () => this.request('/patient-portal/billing'),
    getNotifications: () => this.request('/patient-portal/notifications'),
    markNotificationRead: (id) => this.request(`/patient-portal/notifications/${encodeURIComponent(id)}/read`, { method: 'PUT' }),
    markAllNotificationsRead: () => this.request('/patient-portal/notifications/read-all', { method: 'PUT' }),
    getSupport: () => this.request('/patient-portal/support'),
    submitComplaint: (data) => this.request('/patient-portal/complaints', { method: 'POST', body: JSON.stringify(data) }),
    getPreferences: () => this.request('/patient-portal/preferences'),
    updatePreferences: (data) => this.request('/patient-portal/preferences', { method: 'PUT', body: JSON.stringify(data) }),
    updateContact: (data) => this.request('/patient-portal/contact', { method: 'PUT', body: JSON.stringify(data) })
  };
}

const api = new ApiClient();
window.api = api;

