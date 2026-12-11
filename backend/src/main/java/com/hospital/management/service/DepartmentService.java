package com.hospital.management.service;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DepartmentService {

    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public DepartmentService(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    public List<Map<String, Object>> getAll() {
        return jdbc.queryForList("""
                SELECT
                  d.*,
                  (SELECT COUNT(*) FROM doctors doc WHERE doc.department_id = d.id) as doctor_count,
                  (SELECT COUNT(*) FROM staff s WHERE s.department_id = d.id) as staff_count,
                  (SELECT COUNT(*) FROM beds b WHERE b.department_id = d.id) as bed_count,
                  (SELECT COUNT(*) FROM beds b WHERE b.department_id = d.id AND b.status = 'occupied') as occupied_beds
                FROM departments d
                ORDER BY d.name ASC
                """);
    }

    public Map<String, Object> getById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM departments WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Department with ID '" + id + "' not found");

        Map<String, Object> dept = new LinkedHashMap<>(list.get(0));
        dept.put("doctors", jdbc.queryForList("SELECT id, name, specialization, consultation_fee, availability_status FROM doctors WHERE department_id = ?", id));
        dept.put("staff", jdbc.queryForList("SELECT id, name, role, shift, status FROM staff WHERE department_id = ?", id));
        dept.put("beds", jdbc.queryForList("SELECT id, room_number, bed_number, ward_type, status, current_patient_name FROM beds WHERE department_id = ?", id));
        return dept;
    }

    public Map<String, Object> create(Map<String, Object> data, AuthUser user) {
        String name = HelperUtil.str(data, "name", "").trim();
        String code = HelperUtil.str(data, "code", "").trim();
        if (HelperUtil.isBlank(name) || HelperUtil.isBlank(code)) {
            throw new ApiException("Department name and code are required");
        }

        List<Map<String, Object>> existing = jdbc.queryForList("SELECT id FROM departments WHERE LOWER(code) = LOWER(?)", code);
        if (!existing.isEmpty()) throw new ApiException("Department code '" + code + "' is already in use");

        String headDoctorId = HelperUtil.strOrNull(data, "head_doctor_id");
        String headDoctorName = null;
        if (!HelperUtil.isBlank(headDoctorId)) {
            List<Map<String, Object>> docs = jdbc.queryForList("SELECT name FROM doctors WHERE id = ?", headDoctorId);
            if (!docs.isEmpty()) headDoctorName = String.valueOf(docs.get(0).get("name"));
        }

        String id = HelperUtil.generateId("DEP");
        jdbc.update("""
                INSERT INTO departments (id, name, code, description, head_doctor_id, head_doctor_name, floor, phone_extension, capacity, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'active', ?)
                """,
                id, name, code.toUpperCase(),
                HelperUtil.str(data, "description", ""),
                headDoctorId, headDoctorName,
                HelperUtil.str(data, "floor", ""),
                HelperUtil.str(data, "phone_extension", ""),
                HelperUtil.toInt(data.get("capacity"), 20),
                HelperUtil.nowUtc()
        );

        audit.log(user, "DEPARTMENT_CREATED", "departments", "Department '" + name + "' (" + code + ") created");
        return getById(id);
    }

    public Map<String, Object> update(String id, Map<String, Object> data, AuthUser user) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM departments WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Department with ID '" + id + "' not found");
        Map<String, Object> existing = list.get(0);

        String name = data.containsKey("name") ? String.valueOf(data.get("name")) : String.valueOf(existing.get("name"));
        String headDoctorId = data.containsKey("head_doctor_id") ? HelperUtil.strOrNull(data, "head_doctor_id") : HelperUtil.strOrNull(existing, "head_doctor_id");
        String headDoctorName = HelperUtil.strOrNull(existing, "head_doctor_name");

        if (data.containsKey("head_doctor_id")) {
            if (HelperUtil.isBlank(headDoctorId)) {
                headDoctorName = null;
            } else {
                List<Map<String, Object>> docs = jdbc.queryForList("SELECT name FROM doctors WHERE id = ?", headDoctorId);
                if (!docs.isEmpty()) headDoctorName = String.valueOf(docs.get(0).get("name"));
            }
        }

        jdbc.update("""
                UPDATE departments
                SET name = ?, description = ?, floor = ?, phone_extension = ?, capacity = ?, status = ?, head_doctor_id = ?, head_doctor_name = ?
                WHERE id = ?
                """,
                name,
                data.containsKey("description") ? data.get("description") : existing.get("description"),
                data.containsKey("floor") ? data.get("floor") : existing.get("floor"),
                data.containsKey("phone_extension") ? data.get("phone_extension") : existing.get("phone_extension"),
                data.containsKey("capacity") ? HelperUtil.toInt(data.get("capacity"), 20) : HelperUtil.toInt(existing.get("capacity"), 20),
                data.containsKey("status") ? data.get("status") : existing.get("status"),
                headDoctorId, headDoctorName, id
        );

        audit.log(user, "DEPARTMENT_UPDATED", "departments", "Department '" + name + "' (" + id + ") updated");
        return getById(id);
    }

    public Map<String, Object> delete(String id, AuthUser user) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM departments WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Department with ID '" + id + "' not found");
        String name = String.valueOf(list.get(0).get("name"));

        Long docCount = jdbc.queryForObject("SELECT COUNT(*) FROM doctors WHERE department_id = ?", Long.class, id);
        if (docCount != null && docCount > 0) {
            throw new ApiException("Cannot delete department with " + docCount + " assigned doctor(s). Reassign them first.");
        }

        jdbc.update("DELETE FROM departments WHERE id = ?", id);
        audit.log(user, "DEPARTMENT_DELETED", "departments", "Department '" + name + "' (" + id + ") deleted");
        return Map.of("success", true, "message", "Department '" + name + "' deleted successfully");
    }
}
