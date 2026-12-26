package com.hospital.management.service;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
    private static final String KEY_BATCH_NUMBER = "batch_number";
    private static final String KEY_MANUFACTURER = "manufacturer";
    private static final String KEY_RACK_LOCATION = "rack_location";
    private static final String KEY_BOX_COUNT = "box_count";
    private static final String KEY_UNITS_PER_BOX = "units_per_box";
    private static final String KEY_BOX_PRICE = "box_price";
    private static final String MODULE_PHARMACY = "pharmacy";
    private static final String PRESCRIPTION_PREFIX = "Prescription ";
    private static final String NOT_FOUND_SUFFIX = "' not found";

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final EntityLookupService lookup;
    private final ObjectMapper objectMapper;

    public PharmacyService(JdbcTemplate jdbc, AuditService audit, EntityLookupService lookup, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.lookup = lookup;
        this.objectMapper = objectMapper;
    }

    public List<Map<String, Object>> getAllMedicines(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("SELECT * FROM medicines WHERE 1=1");
        List<Object> params = new ArrayList<>();

        HelperUtil.addEq(sql, params, KEY_CATEGORY, filters.get(KEY_CATEGORY));
        HelperUtil.addEq(sql, params, KEY_STATUS, filters.get(KEY_STATUS));
        HelperUtil.addSearch(sql, params, filters.get(KEY_SEARCH), "name", KEY_GENERIC_NAME, KEY_CATEGORY, KEY_BATCH_NUMBER, KEY_MANUFACTURER, KEY_RACK_LOCATION);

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

        int unitsPerBox = Math.max(1, HelperUtil.toInt(data.get(KEY_UNITS_PER_BOX), 1));
        int boxCount = Math.max(0, HelperUtil.toInt(data.get(KEY_BOX_COUNT), 0));
        int qty = data.containsKey(KEY_STOCK_QTY) && data.get(KEY_STOCK_QTY) != null && !String.valueOf(data.get(KEY_STOCK_QTY)).isBlank()
                ? Math.max(0, HelperUtil.toInt(data.get(KEY_STOCK_QTY), 0))
                : boxCount * unitsPerBox;
        if (qty == 0 && boxCount > 0) {
            qty = boxCount * unitsPerBox;
        }
        if (boxCount == 0 && qty > 0) {
            boxCount = qty / unitsPerBox;
        }

        double boxPrice = Math.max(0.0, HelperUtil.toDouble(data.get(KEY_BOX_PRICE), 0.0));
        double rawUnitPrice = HelperUtil.toDouble(data.get(KEY_UNIT_PRICE), -1.0);
        double price = rawUnitPrice >= 0.0
                ? round2(rawUnitPrice)
                : (boxPrice > 0.0 ? round2(boxPrice / unitsPerBox) : 1.0);
        if (boxPrice == 0.0 && price > 0.0) {
            boxPrice = round2(price * unitsPerBox);
        }

        int reorder = Math.max(0, HelperUtil.toInt(data.get(KEY_REORDER_LEVEL), 20));
        String status = computeStockStatus(qty, reorder);
        String id = HelperUtil.generateId("MED");

        jdbc.update("""
                INSERT INTO medicines (id, name, generic_name, category, dosage_form, unit_price, stock_quantity, reorder_level, expiry_date,
                                       batch_number, manufacturer, rack_location, box_count, units_per_box, box_price, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id, name, HelperUtil.str(data, KEY_GENERIC_NAME, ""), category,
                HelperUtil.str(data, KEY_DOSAGE_FORM, "Tablet"), price, qty, reorder,
                HelperUtil.strOrNull(data, KEY_EXPIRY_DATE),
                HelperUtil.strOrNull(data, KEY_BATCH_NUMBER),
                HelperUtil.strOrNull(data, KEY_MANUFACTURER),
                HelperUtil.strOrNull(data, KEY_RACK_LOCATION),
                boxCount, unitsPerBox, boxPrice, status, HelperUtil.nowUtc()
        );

        audit.log(user, "MEDICINE_CREATED", MODULE_PHARMACY, "Added new medicine to formulary: " + name + " (" + boxCount + " boxes, " + qty + " total units)");
        return getMedicineById(id);
    }

    public Map<String, Object> updateMedicine(String id, Map<String, Object> data, AuthUser user) {
        Map<String, Object> existing = getMedicineById(id);

        String name = String.valueOf(HelperUtil.valOr(data, existing, "name"));
        int unitsPerBox = Math.max(1, HelperUtil.toInt(HelperUtil.valOr(data, existing, KEY_UNITS_PER_BOX), 1));
        int qty = Math.max(0, HelperUtil.toInt(HelperUtil.valOr(data, existing, KEY_STOCK_QTY), 0));
        int boxCount = data.containsKey(KEY_BOX_COUNT) && data.get(KEY_BOX_COUNT) != null
                ? Math.max(0, HelperUtil.toInt(data.get(KEY_BOX_COUNT), 0))
                : qty / unitsPerBox;
        if (!data.containsKey(KEY_STOCK_QTY) && data.containsKey(KEY_BOX_COUNT)) {
            qty = boxCount * unitsPerBox;
        }
        double unitPrice = round2(Math.max(0.0, HelperUtil.toDouble(HelperUtil.valOr(data, existing, KEY_UNIT_PRICE), 1.0)));
        double boxPrice = round2(Math.max(0.0, HelperUtil.toDouble(HelperUtil.valOr(data, existing, KEY_BOX_PRICE), unitPrice * unitsPerBox)));
        int reorder = Math.max(0, HelperUtil.toInt(HelperUtil.valOr(data, existing, KEY_REORDER_LEVEL), 20));
        String status = computeStockStatus(qty, reorder);

        jdbc.update("""
                UPDATE medicines
                SET name = ?, generic_name = ?, category = ?, dosage_form = ?, unit_price = ?, stock_quantity = ?, reorder_level = ?, expiry_date = ?,
                    batch_number = ?, manufacturer = ?, rack_location = ?, box_count = ?, units_per_box = ?, box_price = ?, status = ?
                WHERE id = ?
                """,
                name,
                HelperUtil.valOr(data, existing, KEY_GENERIC_NAME),
                HelperUtil.valOr(data, existing, KEY_CATEGORY),
                HelperUtil.valOr(data, existing, KEY_DOSAGE_FORM),
                unitPrice, qty, reorder,
                HelperUtil.valOr(data, existing, KEY_EXPIRY_DATE),
                HelperUtil.valOr(data, existing, KEY_BATCH_NUMBER),
                HelperUtil.valOr(data, existing, KEY_MANUFACTURER),
                HelperUtil.valOr(data, existing, KEY_RACK_LOCATION),
                boxCount, unitsPerBox, boxPrice, status, id
        );

        audit.log(user, "MEDICINE_UPDATED", MODULE_PHARMACY, "Updated medicine " + name + " (" + id + ")");
        return getMedicineById(id);
    }

    public Map<String, Object> adjustStock(String id, Map<String, Object> data, AuthUser user) {
        Map<String, Object> existing = getMedicineById(id);
        int rawDelta = HelperUtil.toInt(data.get("adjustment"), 0);
        if (rawDelta == 0) {
            throw new ApiException("Valid non-zero adjustment integer is required");
        }
        String mode = HelperUtil.str(data, "adjustment_mode", "unit").trim().toLowerCase(Locale.ROOT);
        int unitsPerBox = Math.max(1, HelperUtil.toInt(existing.get(KEY_UNITS_PER_BOX), 1));
        int delta = "box".equals(mode) ? rawDelta * unitsPerBox : rawDelta;

        int currentStock = HelperUtil.toInt(existing.get(KEY_STOCK_QTY), 0);
        int reorder = HelperUtil.toInt(existing.get(KEY_REORDER_LEVEL), 20);
        int newStock = currentStock + delta;
        if (newStock < 0) {
            throw new ApiException("Insufficient stock. Current: " + currentStock + ", adjustment: " + delta);
        }

        int newBoxes = newStock / unitsPerBox;
        String status = computeStockStatus(newStock, reorder);
        jdbc.update("UPDATE medicines SET stock_quantity = ?, box_count = ?, status = ? WHERE id = ?", newStock, newBoxes, status, id);

        audit.log(user, "MEDICINE_STOCK_ADJUSTED", MODULE_PHARMACY,
                "Stock for " + existing.get("name") + " adjusted by " + (delta > 0 ? "+" + delta : delta) + " units to " + newStock + " (" + newBoxes + " boxes)");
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

    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> dispensePrescription(String id, AuthUser user) {
        Map<String, Object> rx = getPrescriptionById(id);
        String status = String.valueOf(rx.get(KEY_STATUS));
        if ("dispensed".equals(status)) throw new ApiException("Prescription '" + id + "' is already dispensed");
        if ("cancelled".equals(status)) throw new ApiException("Cannot dispense cancelled prescription '" + id + "'");

        String today = HelperUtil.todayUtc();
        List<Map<String, Object>> items = (List<Map<String, Object>>) rx.get(KEY_ITEMS);
        for (Map<String, Object> item : items) {
            List<Map<String, Object>> meds = jdbc.queryForList(
                    "SELECT id, name, stock_quantity, reorder_level, expiry_date FROM medicines WHERE id = ?",
                    item.get(KEY_MEDICINE_ID)
            );
            if (meds.isEmpty()) throw new ApiException("Medicine '" + item.get("medicine_name") + "' no longer exists in inventory");
            Map<String, Object> med = meds.get(0);
            String expiry = HelperUtil.strOrNull(med, KEY_EXPIRY_DATE);
            if (!HelperUtil.isBlank(expiry) && expiry.trim().matches("\\d{4}-\\d{2}-\\d{2}") && expiry.trim().compareTo(today) < 0) {
                throw new ApiException("Cannot dispense expired medicine '" + med.get("name") + "' (expired on " + expiry + ")");
            }
            int stock = HelperUtil.toInt(med.get(KEY_STOCK_QTY), 0);
            int reqQty = HelperUtil.toInt(item.get(KEY_QUANTITY), 0);
            if (reqQty <= 0) {
                throw new ApiException("Invalid dispense quantity for '" + med.get("name") + "'");
            }
            if (stock < reqQty) {
                throw new ApiException("Insufficient stock for '" + med.get("name") + "'. In stock: " + stock + ", Required: " + reqQty);
            }
        }

        String dispenserName = user != null ? user.name() : "Michael Chang (Pharmacist)";

        for (Map<String, Object> item : items) {
            Map<String, Object> med = jdbc.queryForMap("SELECT stock_quantity, reorder_level, units_per_box FROM medicines WHERE id = ?", item.get(KEY_MEDICINE_ID));
            int reqQty = HelperUtil.toInt(item.get(KEY_QUANTITY), 0);
            int reorder = HelperUtil.toInt(med.get(KEY_REORDER_LEVEL), 20);
            int unitsPerBox = Math.max(1, HelperUtil.toInt(med.get(KEY_UNITS_PER_BOX), 1));
            int updated = jdbc.update(
                    "UPDATE medicines SET stock_quantity = stock_quantity - ?, box_count = (stock_quantity - ?) / ?, status = ? WHERE id = ? AND stock_quantity >= ?",
                    reqQty, reqQty, unitsPerBox,
                    computeStockStatus(HelperUtil.toInt(med.get(KEY_STOCK_QTY), 0) - reqQty, reorder),
                    item.get(KEY_MEDICINE_ID), reqQty
            );
            if (updated != 1) {
                throw new ApiException(409, "Concurrent stock change prevented dispensing '" + item.get("medicine_name") + "'. Please retry.");
            }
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
        long totalStockUnits = sumLong("SELECT COALESCE(SUM(stock_quantity), 0) FROM medicines");
        long totalBoxes = sumLong("SELECT COALESCE(SUM(COALESCE(box_count, 0)), 0) FROM medicines");
        double inventoryValue = sumDouble("SELECT COALESCE(SUM(stock_quantity * unit_price), 0) FROM medicines");
        long totalBills = count("SELECT COUNT(*) FROM pharmacy_bills");
        double billsRevenue = sumDouble("SELECT COALESCE(SUM(paid_amount), 0) FROM pharmacy_bills");

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("totalMedicines", totalMeds);
        metrics.put("lowStock", lowStock);
        metrics.put("outOfStock", outOfStock);
        metrics.put("inStock", totalMeds - (lowStock + outOfStock));
        metrics.put("totalStockUnits", totalStockUnits);
        metrics.put("totalBoxes", totalBoxes);
        metrics.put("inventoryValue", round2(inventoryValue));
        metrics.put("totalBills", totalBills);
        metrics.put("billsRevenue", round2(billsRevenue));
        metrics.put("totalPrescriptions", totalRx);
        metrics.put("pendingPrescriptions", pendingRx);
        metrics.put("dispensedPrescriptions", dispensedRx);
        return metrics;
    }

    public List<Map<String, Object>> getAllBills(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("SELECT * FROM pharmacy_bills WHERE 1=1");
        List<Object> params = new ArrayList<>();
        HelperUtil.addEq(sql, params, KEY_PATIENT_ID, filters.get(KEY_PATIENT_ID));
        HelperUtil.addEq(sql, params, "payment_status", filters.get("payment_status"));
        HelperUtil.addSearch(sql, params, filters.get(KEY_SEARCH), "id", "invoice_id", "patient_name", "customer_phone");
        sql.append(" ORDER BY created_at DESC");

        List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), params.toArray());
        List<Map<String, Object>> out = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            out.add(enrichBillRow(row));
        }
        return out;
    }

    public Map<String, Object> getBillById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM pharmacy_bills WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Pharmacy bill '" + id + NOT_FOUND_SUFFIX);
        return enrichBillRow(list.get(0));
    }

    @Transactional
    public Map<String, Object> createBill(Map<String, Object> data, AuthUser user) {
        Object rawItems = data.get(KEY_ITEMS);
        if (!(rawItems instanceof List<?> itemList) || itemList.isEmpty()) {
            throw new ApiException("Pharmacy bill must contain at least one medicine item");
        }

        String requestedPatientId = HelperUtil.strOrNull(data, KEY_PATIENT_ID);
        String patientId;
        String patientName;
        String customerPhone = HelperUtil.strOrNull(data, "customer_phone");

        if (HelperUtil.isBlank(requestedPatientId) || "WALK-IN".equalsIgnoreCase(requestedPatientId)) {
            patientId = "WALK-IN";
            patientName = HelperUtil.str(data, "customer_name", "").trim();
            if (HelperUtil.isBlank(patientName)) {
                throw new ApiException("Customer name is required for walk-in pharmacy billing");
            }
        } else {
            List<Map<String, Object>> pats = jdbc.queryForList("SELECT id, name, phone FROM patients WHERE id = ?", requestedPatientId);
            if (pats.isEmpty()) throw new ApiException(404, "Patient '" + requestedPatientId + NOT_FOUND_SUFFIX);
            Map<String, Object> pat = pats.get(0);
            patientId = String.valueOf(pat.get("id"));
            patientName = String.valueOf(pat.get("name"));
            if (HelperUtil.isBlank(customerPhone)) {
                customerPhone = HelperUtil.strOrNull(pat, "phone");
            }
        }

        List<Map<String, Object>> preparedItems = new ArrayList<>();
        double subtotal = 0.0;

        for (Object obj : itemList) {
            if (!(obj instanceof Map<?, ?> rawMap)) continue;
            String medId = rawMap.get(KEY_MEDICINE_ID) != null ? String.valueOf(rawMap.get(KEY_MEDICINE_ID)).trim() : "";
            int qty = HelperUtil.toInt(rawMap.get(KEY_QUANTITY), 0);
            if (HelperUtil.isBlank(medId) || qty <= 0) {
                throw new ApiException("Each bill line must include a valid medicine and positive quantity");
            }
            List<Map<String, Object>> meds = jdbc.queryForList("SELECT * FROM medicines WHERE id = ?", medId);
            if (meds.isEmpty()) throw new ApiException(404, "Medicine '" + medId + NOT_FOUND_SUFFIX);
            Map<String, Object> med = meds.get(0);

            int unitsPerBox = Math.max(1, HelperUtil.toInt(med.get(KEY_UNITS_PER_BOX), 1));
            String saleMode = rawMap.get("sale_mode") != null
                    ? String.valueOf(rawMap.get("sale_mode")).trim().toLowerCase(Locale.ROOT)
                    : "unit";
            boolean isBox = "box".equals(saleMode);
            int unitsToDeduct = isBox ? qty * unitsPerBox : qty;

            int currentStock = HelperUtil.toInt(med.get(KEY_STOCK_QTY), 0);
            if (currentStock < unitsToDeduct) {
                throw new ApiException("Insufficient stock for '" + med.get("name") + "'. Available: " + currentStock + " units, Requested: " + unitsToDeduct + " units");
            }

            double unitPrice = HelperUtil.toDouble(med.get(KEY_UNIT_PRICE), 0.0);
            double storedBoxPrice = HelperUtil.toDouble(med.get(KEY_BOX_PRICE), 0.0);
            double rate = isBox ? (storedBoxPrice > 0 ? storedBoxPrice : round2(unitPrice * unitsPerBox)) : unitPrice;
            double lineTotal = round2(rate * qty);
            subtotal = round2(subtotal + lineTotal);

            int reorder = HelperUtil.toInt(med.get(KEY_REORDER_LEVEL), 20);
            int newStock = currentStock - unitsToDeduct;
            int newBoxCount = newStock / unitsPerBox;
            jdbc.update("UPDATE medicines SET stock_quantity = ?, box_count = ?, status = ? WHERE id = ?",
                    newStock, newBoxCount, computeStockStatus(newStock, reorder), medId);

            Map<String, Object> line = new LinkedHashMap<>();
            line.put(KEY_MEDICINE_ID, medId);
            line.put("medicine_name", med.get("name"));
            line.put(KEY_BATCH_NUMBER, med.get(KEY_BATCH_NUMBER));
            line.put(KEY_RACK_LOCATION, med.get(KEY_RACK_LOCATION));
            line.put("sale_mode", isBox ? "box" : "unit");
            line.put(KEY_UNITS_PER_BOX, unitsPerBox);
            line.put(KEY_QUANTITY, qty);
            line.put("units_deducted", unitsToDeduct);
            line.put("rate", round2(rate));
            line.put("line_total", lineTotal);
            preparedItems.add(line);
        }

        if (preparedItems.isEmpty()) {
            throw new ApiException("No valid medicine lines provided");
        }

        double discountPercent = Math.min(100.0, Math.max(0.0, HelperUtil.toDouble(data.get("discount_percent"), 0.0)));
        double defaultTax = resolveDefaultTaxPercent();
        double taxPercent = Math.min(50.0, Math.max(0.0, data.containsKey("tax_percent") && data.get("tax_percent") != null
                ? HelperUtil.toDouble(data.get("tax_percent"), defaultTax)
                : defaultTax));

        double discountAmount = round2(subtotal * discountPercent / 100.0);
        double taxable = Math.max(0.0, round2(subtotal - discountAmount));
        double taxAmount = round2(taxable * taxPercent / 100.0);
        double totalAmount = round2(taxable + taxAmount);

        double paidAmount = data.containsKey("paid_amount") && data.get("paid_amount") != null && !String.valueOf(data.get("paid_amount")).isBlank()
                ? round2(Math.min(totalAmount, Math.max(0.0, HelperUtil.toDouble(data.get("paid_amount"), totalAmount))))
                : totalAmount;
        String paymentStatus = paidAmount >= totalAmount && totalAmount > 0 ? "paid" : (paidAmount > 0 ? "partially_paid" : "unpaid");
        String paymentMethod = HelperUtil.str(data, "payment_method", "cash");
        String billedBy = user != null ? user.name() : "Pharmacy Counter";
        String notes = HelperUtil.str(data, "notes", "");
        String prescriptionId = HelperUtil.strOrNull(data, "prescription_id");
        String today = HelperUtil.todayUtc();
        String now = HelperUtil.nowUtc();

        String invoiceId = HelperUtil.generateId("INV");
        String billId = HelperUtil.generateId("PHB");

        jdbc.update("""
                INSERT INTO invoices (id, patient_id, patient_name, issue_date, due_date, subtotal, tax_amount, discount_amount, total_amount, paid_amount, status, notes, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                invoiceId, patientId, patientName, today, today,
                subtotal, taxAmount, discountAmount, totalAmount, paidAmount,
                paymentStatus, "Pharmacy Bill " + billId + (notes.isBlank() ? "" : " - " + notes), now
        );

        for (Map<String, Object> line : preparedItems) {
            int lineQty = ((Number) line.get(KEY_QUANTITY)).intValue();
            String label = "box".equals(line.get("sale_mode"))
                    ? (lineQty == 1 ? "box" : "boxes")
                    : (lineQty == 1 ? "unit" : "units");
            String desc = line.get("medicine_name") + " (" + lineQty + " " + label + ")";
            jdbc.update("""
                    INSERT INTO invoice_items (id, invoice_id, description, item_type, quantity, unit_price, total_price)
                    VALUES (?, ?, ?, 'pharmacy', ?, ?, ?)
                    """,
                    HelperUtil.generateId("ITM"), invoiceId, desc,
                    line.get(KEY_QUANTITY), line.get("rate"), line.get("line_total")
            );
        }

        if (paidAmount > 0) {
            jdbc.update("""
                    INSERT INTO payments (id, invoice_id, amount, payment_method, reference_number, notes, payment_date, processed_by, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    HelperUtil.generateId("PAY"), invoiceId, paidAmount, paymentMethod, billId,
                    "Pharmacy counter payment", today, billedBy, now
            );
        }

        String itemsJson;
        try {
            itemsJson = objectMapper.writeValueAsString(preparedItems);
        } catch (Exception ex) {
            throw new ApiException("Failed to serialize pharmacy bill items");
        }

        jdbc.update("""
                INSERT INTO pharmacy_bills (id, invoice_id, patient_id, patient_name, customer_phone, prescription_id, items_json,
                                            subtotal, discount_percent, discount_amount, tax_percent, tax_amount, total_amount, paid_amount,
                                            payment_method, payment_status, billed_by, notes, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                billId, invoiceId, patientId, patientName, customerPhone, prescriptionId, itemsJson,
                subtotal, discountPercent, discountAmount, taxPercent, taxAmount, totalAmount, paidAmount,
                paymentMethod, paymentStatus, billedBy, notes, now
        );

        audit.log(user, "PHARMACY_BILL_CREATED", MODULE_PHARMACY,
                "Pharmacy bill " + billId + " (" + invoiceId + ") generated for " + patientName + " totaling $" + String.format("%.2f", totalAmount));
        return getBillById(billId);
    }

    private Map<String, Object> enrichBillRow(Map<String, Object> row) {
        Map<String, Object> bill = new LinkedHashMap<>(row);
        String raw = row.get("items_json") != null ? String.valueOf(row.get("items_json")) : "[]";
        try {
            List<Map<String, Object>> parsed = objectMapper.readValue(raw, new TypeReference<>() {});
            bill.put(KEY_ITEMS, parsed);
        } catch (Exception ex) {
            bill.put(KEY_ITEMS, List.of());
        }
        return bill;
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

    private long sumLong(String sql) {
        Long v = jdbc.queryForObject(sql, Long.class);
        return v != null ? v : 0L;
    }

    private double sumDouble(String sql) {
        Double v = jdbc.queryForObject(sql, Double.class);
        return v != null ? v : 0.0;
    }

    private double resolveDefaultTaxPercent() {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT \"value\" FROM hospital_settings WHERE \"key\" = 'tax_rate_percent'");
        if (rows.isEmpty()) {
            return 5.0;
        }
        return HelperUtil.toDouble(rows.get(0).get("value"), 5.0);
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private String computeStockStatus(int qty, int reorder) {
        if (qty <= 0) return "out_of_stock";
        if (qty <= reorder) return "low_stock";
        return "in_stock";
    }
}
