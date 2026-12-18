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

    private static final String KEY_CATEGORY = "category";
    private static final String KEY_STATUS = "status";
    private static final String KEY_SEARCH = "search";
    private static final String KEY_UNIT_PRICE = "unit_price";
    private static final String KEY_STOCK_QTY = "stock_quantity";
    private static final String KEY_REORDER_LEVEL = "reorder_level";
    private static final String KEY_GENERIC_NAME = "generic_name";
    private static final String KEY_DOSAGE_FORM = "dosage_form";
    private static final String KEY_EXPIRY_DATE = "expiry_date";
    private static final String KEY_PATIENT_ID = "patient_id";
    private static final String KEY_DOCTOR_ID = "doctor_id";
    private static final String KEY_ITEMS = "items";
    private static final String KEY_MEDICINE_ID = "medicine_id";
    private static final String KEY_QUANTITY = "quantity";
    private static final String MODULE_PHARMACY = "pharmacy";
    private static final String PRESCRIPTION_PREFIX = "Prescription ";
    private static final String NOT_FOUND_SUFFIX = "' not found";

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final EntityLookupService lookup;

    public PharmacyService(JdbcTemplate jdbc, AuditService audit, EntityLookupService lookup) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.lookup = lookup;
    }

    public List<Map<String, Object>> getAllMedicines(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("SELECT * FROM medicines WHERE 1=1");
        List<Object> params = new ArrayList<>();

        HelperUtil.addEq(sql, params, KEY_CATEGORY, filters.get(KEY_CATEGORY));
        HelperUtil.addEq(sql, params, KEY_STATUS, filters.get(KEY_STATUS));
        HelperUtil.addSearch(sql, params, filters.get(KEY_SEARCH), "name", KEY_GENERIC_NAME, KEY_CATEGORY);

        sql.append(" ORDER BY name ASC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> getMedicineById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM medicines WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Medicine '" + id + NOT_FOUND_SUFFIX);
        return list.get(0);
    }

    public Map<String, Object> createMedicine(Map<String, Object> data, AuthUser user) {
        String name = HelperUtil.str(data, "name", "").trim();
        String category = HelperUtil.str(data, KEY_CATEGORY, "General").trim();
        if (HelperUtil.isBlank(name) || HelperUtil.isBlank(category)) {
            throw new ApiException("Medicine commercial name and category are required");
        }

        double price = HelperUtil.toDouble(data.get(KEY_UNIT_PRICE), 1.0);
        int qty = HelperUtil.toInt(data.get(KEY_STOCK_QTY), 0);
        int reorder = HelperUtil.toInt(data.get(KEY_REORDER_LEVEL), 20);
        String status = computeStockStatus(qty, reorder);
        String id = HelperUtil.generateId("MED");

        jdbc.update("""
                INSERT INTO medicines (id, name, generic_name, category, dosage_form, unit_price, stock_quantity, reorder_level, expiry_date, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id, name, HelperUtil.str(data, KEY_GENERIC_NAME, ""), category,
                HelperUtil.str(data, KEY_DOSAGE_FORM, "Tablet"), price, qty, reorder,
                HelperUtil.strOrNull(data, KEY_EXPIRY_DATE), status, HelperUtil.nowUtc()
        );

        audit.log(user, "MEDICINE_CREATED", MODULE_PHARMACY, "Added new medicine to formulary: " + name + " (initial stock: " + qty + ")");
        return getMedicineById(id);
    }

    public Map<String, Object> updateMedicine(String id, Map<String, Object> data, AuthUser user) {
        Map<String, Object> existing = getMedicineById(id);

        String name = String.valueOf(HelperUtil.valOr(data, existing, "name"));
        int qty = HelperUtil.toInt(HelperUtil.valOr(data, existing, KEY_STOCK_QTY), 0);
        int reorder = HelperUtil.toInt(HelperUtil.valOr(data, existing, KEY_REORDER_LEVEL), 20);
        String status = computeStockStatus(qty, reorder);

        jdbc.update("""
                UPDATE medicines
                SET name = ?, generic_name = ?, category = ?, dosage_form = ?, unit_price = ?, stock_quantity = ?, reorder_level = ?, expiry_date = ?, status = ?
                WHERE id = ?
                """,
                name,
                HelperUtil.valOr(data, existing, KEY_GENERIC_NAME),
                HelperUtil.valOr(data, existing, KEY_CATEGORY),
                HelperUtil.valOr(data, existing, KEY_DOSAGE_FORM),
                HelperUtil.toDouble(HelperUtil.valOr(data, existing, KEY_UNIT_PRICE), 1.0),
                qty, reorder,
                HelperUtil.valOr(data, existing, KEY_EXPIRY_DATE),
                status, id
        );

        audit.log(user, "MEDICINE_UPDATED", MODULE_PHARMACY, "Updated medicine " + name + " (" + id + ")");
        return getMedicineById(id);
    }

    public Map<String, Object> adjustStock(String id, Map<String, Object> data, AuthUser user) {
        Map<String, Object> existing = getMedicineById(id);
        int delta = HelperUtil.toInt(data.get("adjustment"), 0);
        if (delta == 0) {
            throw new ApiException("Valid non-zero adjustment integer is required");
        }

        int currentStock = HelperUtil.toInt(existing.get(KEY_STOCK_QTY), 0);
        int reorder = HelperUtil.toInt(existing.get(KEY_REORDER_LEVEL), 20);
        int newStock = currentStock + delta;
        if (newStock < 0) {
            throw new ApiException("Insufficient stock. Current: " + currentStock + ", adjustment: " + delta);
        }

        String status = computeStockStatus(newStock, reorder);
        jdbc.update("UPDATE medicines SET stock_quantity = ?, status = ? WHERE id = ?", newStock, status, id);

        audit.log(user, "MEDICINE_STOCK_ADJUSTED", MODULE_PHARMACY,
                "Stock for " + existing.get("name") + " adjusted by " + (delta > 0 ? "+" + delta : delta) + " to " + newStock);
        return getMedicineById(id);
    }

    public List<Map<String, Object>> getAllPrescriptions(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("SELECT * FROM prescriptions WHERE 1=1");
        List<Object> params = new ArrayList<>();

        HelperUtil.addEq(sql, params, KEY_PATIENT_ID, filters.get(KEY_PATIENT_ID));
        HelperUtil.addEq(sql, params, KEY_DOCTOR_ID, filters.get(KEY_DOCTOR_ID));
        HelperUtil.addEq(sql, params, KEY_STATUS, filters.get(KEY_STATUS));
        HelperUtil.addSearch(sql, params, filters.get(KEY_SEARCH), "patient_name", "doctor_name", "diagnosis", "id");

        sql.append(" ORDER BY created_at DESC");
        List<Map<String, Object>> list = jdbc.queryForList(sql.toString(), params.toArray());
        List<Map<String, Object>> out = new ArrayList<>(list.size());
        for (Map<String, Object> p : list) {
            Map<String, Object> rx = new LinkedHashMap<>(p);
            rx.put(KEY_ITEMS, jdbc.queryForList("SELECT * FROM prescription_items WHERE prescription_id = ?", p.get("id")));
            out.add(rx);
        }
        return out;
    }

    public Map<String, Object> getPrescriptionById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM prescriptions WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Prescription '" + id + NOT_FOUND_SUFFIX);
        Map<String, Object> rx = new LinkedHashMap<>(list.get(0));
        rx.put(KEY_ITEMS, jdbc.queryForList("SELECT * FROM prescription_items WHERE prescription_id = ?", id));
        return rx;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> createPrescription(Map<String, Object> data, AuthUser user) {
        String patientId = HelperUtil.strOrNull(data, KEY_PATIENT_ID);
        if (HelperUtil.isBlank(patientId)) throw new ApiException("Patient ID is required");

        Object rawItems = data.get(KEY_ITEMS);
        if (!(rawItems instanceof List<?> itemList) || itemList.isEmpty()) {
            throw new ApiException("Prescription must include at least one medication item");
        }

        List<Map<String, Object>> pats = jdbc.queryForList("SELECT id, name FROM patients WHERE id = ?", patientId);
        if (pats.isEmpty()) throw new ApiException(404, "Patient '" + patientId + NOT_FOUND_SUFFIX);
        Map<String, Object> patient = pats.get(0);

        String[] docInfo = lookup.resolveDoctor(
                user,
                HelperUtil.strOrNull(data, KEY_DOCTOR_ID),
                HelperUtil.str(data, "doctor_name", "Dr. Emily Chen, MD")
        );

        String rxId = HelperUtil.generateId("RX");
        jdbc.update("""
                INSERT INTO prescriptions (id, patient_id, patient_name, doctor_id, doctor_name, appointment_id, diagnosis, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'pending', ?)
                """,
                rxId, patient.get("id"), patient.get("name"),
                docInfo[0] != null ? docInfo[0] : "DOC-GEN", docInfo[1],
                HelperUtil.strOrNull(data, "appointment_id"),
                HelperUtil.str(data, "diagnosis", ""),
                HelperUtil.nowUtc()
        );

        for (Object obj : itemList) {
            insertPrescriptionItem(rxId, (Map<String, Object>) obj);
        }

        audit.log(user, "PRESCRIPTION_CREATED", MODULE_PHARMACY, PRESCRIPTION_PREFIX + rxId + " written for " + patient.get("name"));
        return getPrescriptionById(rxId);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> dispensePrescription(String id, AuthUser user) {
        Map<String, Object> rx = getPrescriptionById(id);
        String status = String.valueOf(rx.get(KEY_STATUS));
        if ("dispensed".equals(status)) throw new ApiException("Prescription '" + id + "' is already dispensed");
        if ("cancelled".equals(status)) throw new ApiException("Cannot dispense cancelled prescription '" + id + "'");

        List<Map<String, Object>> items = (List<Map<String, Object>>) rx.get(KEY_ITEMS);
        for (Map<String, Object> item : items) {
            List<Map<String, Object>> meds = jdbc.queryForList("SELECT id, name, stock_quantity, reorder_level FROM medicines WHERE id = ?", item.get(KEY_MEDICINE_ID));
            if (meds.isEmpty()) throw new ApiException("Medicine '" + item.get("medicine_name") + "' no longer exists in inventory");
            Map<String, Object> med = meds.get(0);
            int stock = HelperUtil.toInt(med.get(KEY_STOCK_QTY), 0);
            int reqQty = HelperUtil.toInt(item.get(KEY_QUANTITY), 0);
            if (stock < reqQty) {
                throw new ApiException("Insufficient stock for '" + med.get("name") + "'. In stock: " + stock + ", Required: " + reqQty);
            }
        }

        String today = HelperUtil.todayUtc();
        String dispenserName = user != null ? user.name() : "Michael Chang (Pharmacist)";

        for (Map<String, Object> item : items) {
            Map<String, Object> med = jdbc.queryForMap("SELECT stock_quantity, reorder_level FROM medicines WHERE id = ?", item.get(KEY_MEDICINE_ID));
            int reqQty = HelperUtil.toInt(item.get(KEY_QUANTITY), 0);
            int newStock = HelperUtil.toInt(med.get(KEY_STOCK_QTY), 0) - reqQty;
            int reorder = HelperUtil.toInt(med.get(KEY_REORDER_LEVEL), 20);
            String newStatus = computeStockStatus(newStock, reorder);

            jdbc.update("UPDATE medicines SET stock_quantity = ?, status = ? WHERE id = ?", newStock, newStatus, item.get(KEY_MEDICINE_ID));
            jdbc.update("UPDATE prescription_items SET dispensed_quantity = quantity WHERE id = ?", item.get("id"));
        }

        jdbc.update("UPDATE prescriptions SET status = 'dispensed', dispensed_by = ?, dispensed_at = ? WHERE id = ?", dispenserName, today, id);
        audit.log(user, "PRESCRIPTION_DISPENSED", MODULE_PHARMACY, PRESCRIPTION_PREFIX + id + " for " + rx.get("patient_name") + " dispensed by " + dispenserName);
        return getPrescriptionById(id);
    }

    public Map<String, Object> cancelPrescription(String id, String reason, AuthUser user) {
        Map<String, Object> rx = getPrescriptionById(id);
        if ("dispensed".equals(rx.get(KEY_STATUS))) {
            throw new ApiException("Cannot cancel an already dispensed prescription '" + id + "'");
        }
        jdbc.update("UPDATE prescriptions SET status = 'cancelled' WHERE id = ?", id);
        audit.log(user, "PRESCRIPTION_CANCELLED", MODULE_PHARMACY, PRESCRIPTION_PREFIX + id + " cancelled. Reason: " + (reason != null ? reason : "Not specified"));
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

    private void insertPrescriptionItem(String rxId, Map<String, Object> item) {
        String medId = HelperUtil.strOrNull(item, KEY_MEDICINE_ID);
        List<Map<String, Object>> meds = jdbc.queryForList("SELECT id, name, unit_price FROM medicines WHERE id = ?", medId);
        if (meds.isEmpty()) throw new ApiException(404, "Medicine item '" + medId + "' does not exist in formulary");
        Map<String, Object> med = meds.get(0);

        int qty = HelperUtil.toInt(item.get(KEY_QUANTITY), 30);
        int days = HelperUtil.toInt(item.get("duration_days"), 30);
        double price = item.containsKey(KEY_UNIT_PRICE) && item.get(KEY_UNIT_PRICE) != null
                ? HelperUtil.toDouble(item.get(KEY_UNIT_PRICE), 1.0)
                : HelperUtil.toDouble(med.get(KEY_UNIT_PRICE), 1.0);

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
