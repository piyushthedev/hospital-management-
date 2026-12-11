package com.hospital.management.service;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class PharmacyService {

    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public PharmacyService(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    public List<Map<String, Object>> getAllMedicines(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("SELECT * FROM medicines WHERE 1=1");
        List<Object> params = new ArrayList<>();

        if (!HelperUtil.isBlank(filters.get("category"))) {
            sql.append(" AND category = ?");
            params.add(filters.get("category"));
        }
        if (!HelperUtil.isBlank(filters.get("status"))) {
            sql.append(" AND status = ?");
            params.add(filters.get("status"));
        }
        if (!HelperUtil.isBlank(filters.get("search"))) {
            sql.append(" AND (LOWER(name) LIKE LOWER(?) OR LOWER(COALESCE(generic_name,'')) LIKE LOWER(?) OR LOWER(category) LIKE LOWER(?))");
            String term = "%" + filters.get("search") + "%";
            params.add(term); params.add(term); params.add(term);
        }

        sql.append(" ORDER BY name ASC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> getMedicineById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM medicines WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Medicine '" + id + "' not found");
        return list.get(0);
    }

    public Map<String, Object> createMedicine(Map<String, Object> data, AuthUser user) {
        String name = HelperUtil.str(data, "name", "").trim();
        String category = HelperUtil.str(data, "category", "General").trim();
        if (HelperUtil.isBlank(name) || HelperUtil.isBlank(category)) {
            throw new ApiException("Medicine commercial name and category are required");
        }

        double price = HelperUtil.toDouble(data.get("unit_price"), 1.0);
        int qty = HelperUtil.toInt(data.get("stock_quantity"), 0);
        int reorder = HelperUtil.toInt(data.get("reorder_level"), 20);
        String status = computeStockStatus(qty, reorder);
        String id = HelperUtil.generateId("MED");

        jdbc.update("""
                INSERT INTO medicines (id, name, generic_name, category, dosage_form, unit_price, stock_quantity, reorder_level, expiry_date, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id, name, HelperUtil.str(data, "generic_name", ""), category,
                HelperUtil.str(data, "dosage_form", "Tablet"), price, qty, reorder,
                HelperUtil.strOrNull(data, "expiry_date"), status, HelperUtil.nowUtc()
        );

        audit.log(user, "MEDICINE_CREATED", "pharmacy", "Added new medicine to formulary: " + name + " (initial stock: " + qty + ")");
        return getMedicineById(id);
    }

    public Map<String, Object> updateMedicine(String id, Map<String, Object> data, AuthUser user) {
        Map<String, Object> existing = getMedicineById(id);

        String name = data.containsKey("name") ? String.valueOf(data.get("name")) : String.valueOf(existing.get("name"));
        int qty = data.containsKey("stock_quantity") ? HelperUtil.toInt(data.get("stock_quantity"), 0) : HelperUtil.toInt(existing.get("stock_quantity"), 0);
        int reorder = data.containsKey("reorder_level") ? HelperUtil.toInt(data.get("reorder_level"), 20) : HelperUtil.toInt(existing.get("reorder_level"), 20);
        String status = computeStockStatus(qty, reorder);

        jdbc.update("""
                UPDATE medicines
                SET name = ?, generic_name = ?, category = ?, dosage_form = ?, unit_price = ?, stock_quantity = ?, reorder_level = ?, expiry_date = ?, status = ?
                WHERE id = ?
                """,
                name,
                data.containsKey("generic_name") ? data.get("generic_name") : existing.get("generic_name"),
                data.containsKey("category") ? data.get("category") : existing.get("category"),
                data.containsKey("dosage_form") ? data.get("dosage_form") : existing.get("dosage_form"),
                data.containsKey("unit_price") ? HelperUtil.toDouble(data.get("unit_price"), 1.0) : HelperUtil.toDouble(existing.get("unit_price"), 1.0),
                qty, reorder,
                data.containsKey("expiry_date") ? data.get("expiry_date") : existing.get("expiry_date"),
                status, id
        );

        audit.log(user, "MEDICINE_UPDATED", "pharmacy", "Updated medicine " + name + " (" + id + ")");
        return getMedicineById(id);
    }

    public Map<String, Object> adjustStock(String id, Map<String, Object> data, AuthUser user) {
        Map<String, Object> existing = getMedicineById(id);
        int delta = HelperUtil.toInt(data.get("adjustment"), 0);
        if (delta == 0) {
            throw new ApiException("Valid non-zero adjustment integer is required");
        }

        int currentStock = HelperUtil.toInt(existing.get("stock_quantity"), 0);
        int reorder = HelperUtil.toInt(existing.get("reorder_level"), 20);
        int newStock = currentStock + delta;
        if (newStock < 0) {
            throw new ApiException("Insufficient stock. Current: " + currentStock + ", adjustment: " + delta);
        }

        String status = computeStockStatus(newStock, reorder);
        jdbc.update("UPDATE medicines SET stock_quantity = ?, status = ? WHERE id = ?", newStock, status, id);

        audit.log(user, "MEDICINE_STOCK_ADJUSTED", "pharmacy",
                "Stock for " + existing.get("name") + " adjusted by " + (delta > 0 ? "+" + delta : delta) + " to " + newStock);
        return getMedicineById(id);
    }

    public List<Map<String, Object>> getAllPrescriptions(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("SELECT * FROM prescriptions WHERE 1=1");
        List<Object> params = new ArrayList<>();

        if (!HelperUtil.isBlank(filters.get("patient_id"))) {
            sql.append(" AND patient_id = ?");
            params.add(filters.get("patient_id"));
        }
        if (!HelperUtil.isBlank(filters.get("doctor_id"))) {
            sql.append(" AND doctor_id = ?");
            params.add(filters.get("doctor_id"));
        }
        if (!HelperUtil.isBlank(filters.get("status"))) {
            sql.append(" AND status = ?");
            params.add(filters.get("status"));
        }
        if (!HelperUtil.isBlank(filters.get("search"))) {
            sql.append(" AND (LOWER(patient_name) LIKE LOWER(?) OR LOWER(doctor_name) LIKE LOWER(?) OR LOWER(COALESCE(diagnosis,'')) LIKE LOWER(?) OR LOWER(id) LIKE LOWER(?))");
            String term = "%" + filters.get("search") + "%";
            params.add(term); params.add(term); params.add(term); params.add(term);
        }

        sql.append(" ORDER BY created_at DESC");
        List<Map<String, Object>> list = jdbc.queryForList(sql.toString(), params.toArray());
        List<Map<String, Object>> out = new ArrayList<>(list.size());
        for (Map<String, Object> p : list) {
            Map<String, Object> rx = new LinkedHashMap<>(p);
            rx.put("items", jdbc.queryForList("SELECT * FROM prescription_items WHERE prescription_id = ?", p.get("id")));
            out.add(rx);
        }
        return out;
    }

    public Map<String, Object> getPrescriptionById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM prescriptions WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Prescription '" + id + "' not found");
        Map<String, Object> rx = new LinkedHashMap<>(list.get(0));
        rx.put("items", jdbc.queryForList("SELECT * FROM prescription_items WHERE prescription_id = ?", id));
        return rx;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> createPrescription(Map<String, Object> data, AuthUser user) {
        String patientId = HelperUtil.strOrNull(data, "patient_id");
        if (HelperUtil.isBlank(patientId)) throw new ApiException("Patient ID is required");

        Object rawItems = data.get("items");
        if (!(rawItems instanceof List<?> itemList) || itemList.isEmpty()) {
            throw new ApiException("Prescription must include at least one medication item");
        }

        List<Map<String, Object>> pats = jdbc.queryForList("SELECT id, name FROM patients WHERE id = ?", patientId);
        if (pats.isEmpty()) throw new ApiException(404, "Patient '" + patientId + "' not found");
        Map<String, Object> patient = pats.get(0);

        String doctorId = HelperUtil.strOrNull(data, "doctor_id");
        String doctorName = HelperUtil.str(data, "doctor_name", "Dr. Emily Chen, MD");
        if (user != null && "doctor".equals(user.role())) {
            List<Map<String, Object>> docs = jdbc.queryForList("SELECT id, name FROM doctors WHERE user_id = ?", user.id());
            if (!docs.isEmpty()) {
                doctorId = String.valueOf(docs.get(0).get("id"));
                doctorName = String.valueOf(docs.get(0).get("name"));
            }
        } else if (!HelperUtil.isBlank(doctorId)) {
            List<Map<String, Object>> docs = jdbc.queryForList("SELECT id, name FROM doctors WHERE id = ?", doctorId);
            if (!docs.isEmpty()) doctorName = String.valueOf(docs.get(0).get("name"));
        }

        String rxId = HelperUtil.generateId("RX");
        jdbc.update("""
                INSERT INTO prescriptions (id, patient_id, patient_name, doctor_id, doctor_name, appointment_id, diagnosis, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'pending', ?)
                """,
                rxId, patient.get("id"), patient.get("name"),
                doctorId != null ? doctorId : "DOC-GEN", doctorName,
                HelperUtil.strOrNull(data, "appointment_id"),
                HelperUtil.str(data, "diagnosis", ""),
                HelperUtil.nowUtc()
        );

        for (Object obj : itemList) {
            Map<String, Object> item = (Map<String, Object>) obj;
            String medId = HelperUtil.strOrNull(item, "medicine_id");
            List<Map<String, Object>> meds = jdbc.queryForList("SELECT id, name, unit_price FROM medicines WHERE id = ?", medId);
            if (meds.isEmpty()) throw new ApiException(404, "Medicine item '" + medId + "' does not exist in formulary");
            Map<String, Object> med = meds.get(0);

            int qty = HelperUtil.toInt(item.get("quantity"), 30);
            int days = HelperUtil.toInt(item.get("duration_days"), 30);
            double price = item.containsKey("unit_price") && item.get("unit_price") != null
                    ? HelperUtil.toDouble(item.get("unit_price"), 1.0)
                    : HelperUtil.toDouble(med.get("unit_price"), 1.0);

            jdbc.update("""
                    INSERT INTO prescription_items (id, prescription_id, medicine_id, medicine_name, dosage, frequency, duration_days, quantity, unit_price, dispensed_quantity)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
                    """,
                    HelperUtil.generateId("RXI"), rxId, med.get("id"),
                    HelperUtil.str(item, "medicine_name", String.valueOf(med.get("name"))),
                    HelperUtil.str(item, "dosage", "Standard dose"),
                    HelperUtil.str(item, "frequency", "Once daily"),
                    days, qty, price
            );
        }

        audit.log(user, "PRESCRIPTION_CREATED", "pharmacy", "Prescription " + rxId + " written for " + patient.get("name"));
        return getPrescriptionById(rxId);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> dispensePrescription(String id, AuthUser user) {
        Map<String, Object> rx = getPrescriptionById(id);
        String status = String.valueOf(rx.get("status"));
        if ("dispensed".equals(status)) throw new ApiException("Prescription '" + id + "' is already dispensed");
        if ("cancelled".equals(status)) throw new ApiException("Cannot dispense cancelled prescription '" + id + "'");

        List<Map<String, Object>> items = (List<Map<String, Object>>) rx.get("items");
        for (Map<String, Object> item : items) {
            List<Map<String, Object>> meds = jdbc.queryForList("SELECT id, name, stock_quantity, reorder_level FROM medicines WHERE id = ?", item.get("medicine_id"));
            if (meds.isEmpty()) throw new ApiException("Medicine '" + item.get("medicine_name") + "' no longer exists in inventory");
            Map<String, Object> med = meds.get(0);
            int stock = HelperUtil.toInt(med.get("stock_quantity"), 0);
            int reqQty = HelperUtil.toInt(item.get("quantity"), 0);
            if (stock < reqQty) {
                throw new ApiException("Insufficient stock for '" + med.get("name") + "'. In stock: " + stock + ", Required: " + reqQty);
            }
        }

        String today = HelperUtil.todayUtc();
        String dispenserName = user != null ? user.name() : "Michael Chang (Pharmacist)";

        for (Map<String, Object> item : items) {
            Map<String, Object> med = jdbc.queryForMap("SELECT stock_quantity, reorder_level FROM medicines WHERE id = ?", item.get("medicine_id"));
            int reqQty = HelperUtil.toInt(item.get("quantity"), 0);
            int newStock = HelperUtil.toInt(med.get("stock_quantity"), 0) - reqQty;
            int reorder = HelperUtil.toInt(med.get("reorder_level"), 20);
            String newStatus = computeStockStatus(newStock, reorder);

            jdbc.update("UPDATE medicines SET stock_quantity = ?, status = ? WHERE id = ?", newStock, newStatus, item.get("medicine_id"));
            jdbc.update("UPDATE prescription_items SET dispensed_quantity = quantity WHERE id = ?", item.get("id"));
        }

        jdbc.update("UPDATE prescriptions SET status = 'dispensed', dispensed_by = ?, dispensed_at = ? WHERE id = ?", dispenserName, today, id);
        audit.log(user, "PRESCRIPTION_DISPENSED", "pharmacy", "Prescription " + id + " for " + rx.get("patient_name") + " dispensed by " + dispenserName);
        return getPrescriptionById(id);
    }

    public Map<String, Object> cancelPrescription(String id, String reason, AuthUser user) {
        Map<String, Object> rx = getPrescriptionById(id);
        if ("dispensed".equals(rx.get("status"))) {
            throw new ApiException("Cannot cancel an already dispensed prescription '" + id + "'");
        }
        jdbc.update("UPDATE prescriptions SET status = 'cancelled' WHERE id = ?", id);
        audit.log(user, "PRESCRIPTION_CANCELLED", "pharmacy", "Prescription " + id + " cancelled. Reason: " + (reason != null ? reason : "Not specified"));
        return getPrescriptionById(id);
    }

    public Map<String, Object> getSummaryMetrics() {
        long totalMeds = count("SELECT COUNT(*) FROM medicines");
        long lowStock = count("SELECT COUNT(*) FROM medicines WHERE status = 'low_stock'");
        long outOfStock = count("SELECT COUNT(*) FROM medicines WHERE status = 'out_of_stock'");
        long totalRx = count("SELECT COUNT(*) FROM prescriptions");
        long pendingRx = count("SELECT COUNT(*) FROM prescriptions WHERE status = 'pending'");
        long dispensedRx = count("SELECT COUNT(*) FROM prescriptions WHERE status = 'dispensed'");

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("totalMedicines", totalMeds);
        metrics.put("lowStock", lowStock);
        metrics.put("outOfStock", outOfStock);
        metrics.put("inStock", totalMeds - (lowStock + outOfStock));
        metrics.put("totalPrescriptions", totalRx);
        metrics.put("pendingPrescriptions", pendingRx);
        metrics.put("dispensedPrescriptions", dispensedRx);
        return metrics;
    }

    private long count(String sql) {
        Long c = jdbc.queryForObject(sql, Long.class);
        return c != null ? c : 0L;
    }

    private String computeStockStatus(int qty, int reorder) {
        if (qty <= 0) return "out_of_stock";
        if (qty <= reorder) return "low_stock";
        return "in_stock";
    }
}
