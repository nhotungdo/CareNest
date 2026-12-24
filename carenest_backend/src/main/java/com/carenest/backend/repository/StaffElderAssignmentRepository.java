package com.carenest.backend.repository;

import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.StaffElderAssignment;
import com.fasterxml.jackson.core.type.TypeReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class StaffElderAssignmentRepository {
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {};

    private final StaffRepository staffs;
    private final ElderRepository elders;

    public List<StaffElderAssignment> findByStaffIdWithElder(String staffId) {
        Staff staff = staffs.findById(staffId).orElse(null);
        if (staff == null) return List.of();
        List<String> ids = parseIds(staff.getAssignedElderIdsJson());
        if (ids.isEmpty()) return List.of();
        List<StaffElderAssignment> out = new ArrayList<>();
        for (Elder elder : elders.findAllById(ids)) {
            StaffElderAssignment a = new StaffElderAssignment();
            a.setStaff(staff);
            a.setElder(elder);
            out.add(a);
        }
        return out;
    }

    public List<String> findElderIdsByStaffId(String staffId) {
        return staffs.findById(staffId)
                .map(s -> parseIds(s.getAssignedElderIdsJson()))
                .orElse(List.of());
    }

    public List<String> extractElderIds(Staff staff) {
        return staff == null ? List.of() : parseIds(staff.getAssignedElderIdsJson());
    }

    public List<Object[]> findStaffAndElderIdsByStaffIds(Collection<String> staffIds) {
        if (staffIds == null || staffIds.isEmpty()) return List.of();
        List<Object[]> out = new ArrayList<>();
        for (Staff s : staffs.findAllById(staffIds)) {
            for (String eid : parseIds(s.getAssignedElderIdsJson())) {
                out.add(new Object[]{s.getId(), eid});
            }
        }
        return out;
    }

    public boolean existsByStaff_IdAndElder_Id(String staffId, String elderId) {
        return elderId != null && findElderIdsByStaffId(staffId).contains(elderId);
    }

    public void deleteByStaffId(String staffId) {
        staffs.findById(staffId).ifPresent(s -> {
            s.setAssignedElderIdsJson("[]");
            staffs.save(s);
        });
    }

    public void flush() {
        staffs.flush();
    }

    public StaffElderAssignment save(StaffElderAssignment entity) {
        if (entity == null || entity.getStaff() == null || entity.getElder() == null) {
            return entity;
        }
        Staff staff = staffs.findById(entity.getStaff().getId()).orElse(entity.getStaff());
        Set<String> ids = new LinkedHashSet<>(parseIds(staff.getAssignedElderIdsJson()));
        ids.add(entity.getElder().getId());
        staff.setAssignedElderIdsJson(JsonPayloadCodec.toJson(List.copyOf(ids)));
        staffs.save(staff);
        return entity;
    }

    static List<String> parseIds(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<String> list = JsonPayloadCodec.mapper().readValue(json, STRING_LIST);
            return list == null ? List.of() : list;
        } catch (Exception ex) {
            return List.of();
        }
    }
}
