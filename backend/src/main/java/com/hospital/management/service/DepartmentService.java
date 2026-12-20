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

    private static final String SQL_DEPT_BY_ID = "SELECT * FROM departments WHERE id = ?";
    private static final String DEPT_ID_PREFIX = "Department with ID '";
    private static final String DEPT_QUOTED_PREFIX = "Department '";
    private static final String NOT_FOUND_SUFFIX = "' not found";
    private static final String KEY_HEAD_DOCTOR_ID = "head_doctor_id";
    private static final String KEY_DESCRIPTION = "description";
    private static final String KEY_FLOOR = "floor";
    private static final String KEY_PHONE_EXT = "phone_extension";
    private static final String KEY_CAPACITY = "capacity";
    private static final String KEY_STATUS = "status";
    private static final String MODULE_DEPTS = "departments";

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final EntityLookupService lookup;

    public DepartmentService(JdbcTemplate jdbc, AuditService audit, EntityLookupService lookup) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.lookup = lookup;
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
        Map<String, Object> dept = new LinkedHashMap<>(requireDepartment(id));
        dept.put("doctors", jdbc.queryForList("SELECT id, name, specialization, email, phone, working_days, working_hours, room_number, consultation_fee, availability_status FROM doctors WHERE department_id = ?", id));
        dept.put("staff", jdbc.queryForList("SELECT id, name, role, email, phone, shift, status FROM staff WHERE department_id = ?", id));
        dept.put("beds", jdbc.queryForList("SELECT id, room_number, bed_number, ward_type, status, current_patient_id, current_patient_name FROM beds WHERE department_id = ?", id));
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

        String headDoctorId = HelperUtil.strOrNull(data, KEY_HEAD_DOCTOR_ID);
        String headDoctorName = HelperUtil.isBlank(headDoctorId) ? null : lookup.resolveDoctor(null, headDoctorId, null)[1];

        String id = HelperUtil.generateId("DEP");
        jdbc.update("""
                INSERT INTO departments (id, name, code, description, head_doctor_id, head_doctor_name, floor, phone_extension, capacity, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'active', ?)
                """,
                id, name, code.toUpperCase(),
                HelperUtil.str(data, KEY_DESCRIPTION, ""),
                headDoctorId, headDoctorName,
                HelperUtil.str(data, KEY_FLOOR, ""),
                HelperUtil.str(data, KEY_PHONE_EXT, ""),
                HelperUtil.toInt(data.get(KEY_CAPACITY), 20),
                HelperUtil.nowUtc()
        );

        audit.log(user, "DEPARTMENT_CREATED", MODULE_DEPTS, DEPT_QUOTED_PREFIX + name + "' (" + code + ") created");
        return getById(id);
    }

    public Map<String, Object> update(String id, Map<String, Object> data, AuthUser user) {
        Map<String, Object> existing = requireDepartment(id);

        String name = String.valueOf(HelperUtil.valOr(data, existing, "name"));
        String headDoctorId = data.containsKey(KEY_HEAD_DOCTOR_ID)
                ? HelperUtil.strOrNull(data, KEY_HEAD_DOCTOR_ID)
                : HelperUtil.strOrNull(existing, KEY_HEAD_DOCTOR_ID);
        String headDoctorName = HelperUtil.strOrNull(existing, "head_doctor_name");

        if (data.containsKey(KEY_HEAD_DOCTOR_ID)) {
            headDoctorName = HelperUtil.isBlank(headDoctorId) ? null : lookup.resolveDoctor(null, headDoctorId, null)[1];
        }

        jdbc.update("""
                UPDATE departments
                SET name = ?, description = ?, floor = ?, phone_extension = ?, capacity = ?, status = ?, head_doctor_id = ?, head_doctor_name = ?
                WHERE id = ?
                """,
                name,
                HelperUtil.valOr(data, existing, KEY_DESCRIPTION),
                HelperUtil.valOr(data, existing, KEY_FLOOR),
                HelperUtil.valOr(data, existing, KEY_PHONE_EXT),
                HelperUtil.toInt(HelperUtil.valOr(data, existing, KEY_CAPACITY), 20),
                HelperUtil.valOr(data, existing, KEY_STATUS),
                headDoctorId, headDoctorName, id
        );

        audit.log(user, "DEPARTMENT_UPDATED", MODULE_DEPTS, DEPT_QUOTED_PREFIX + name + "' (" + id + ") updated");
        return getById(id);
    }

    public Map<String, Object> delete(String id, AuthUser user) {
        String name = String.valueOf(requireDepartment(id).get("name"));
        Long docCount = jdbc.queryForObject("SELECT COUNT(*) FROM doctors WHERE department_id = ?", Long.class, id);
        if (docCount != null && docCount > 0) {
            throw new ApiException("Cannot delete department with " + docCount + " assigned doctor(s). Reassign them first.");
        }

        jdbc.update("DELETE FROM departments WHERE id = ?", id);
        audit.log(user, "DEPARTMENT_DELETED", MODULE_DEPTS, DEPT_QUOTED_PREFIX + name + "' (" + id + ") deleted");
        return Map.of("success", true, "message", DEPT_QUOTED_PREFIX + name + "' deleted successfully");
    }

    private Map<String, Object> requireDepartment(String id) {
        List<Map<String, Object>> list = jdbc.queryForList(SQL_DEPT_BY_ID, id);
        if (list.isEmpty()) throw new ApiException(404, DEPT_ID_PREFIX + id + NOT_FOUND_SUFFIX);
        return list.get(0);
    }
}
