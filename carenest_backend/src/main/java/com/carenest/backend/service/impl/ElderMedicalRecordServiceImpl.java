package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.ElderMedicalRecordResponse;
import com.carenest.backend.dto.response.LatestMedicalSheetMetricsResponse;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.ElderMedicalAttachment;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.enums.Gender;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ElderProfileMismatchException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.ElderMedicalAttachmentRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.ElderMedicalRecordService;
import java.io.IOException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ElderMedicalRecordServiceImpl implements ElderMedicalRecordService {
    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "application/pdf",
            "image/jpeg",
            "image/jpg",
            "image/png");

    private final ElderMedicalAttachmentRepository repository;
    private final ElderRepository elders;
    private final SmartwatchRepository smartwatches;
    private final UserDataAccess access;
    private final ElderMedicalDocumentStorage storage;
    private final MedicalRecordParserService parserService;
    private final MedicalSheetExportService sheetExportService;

    @Override
    public List<ElderMedicalRecordResponse> list(CustomUserDetails actor, String elderId) {
        requireReadAccess(actor, elderId);
        return repository.findByElder_IdOrderByUploadedAtDesc(elderId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public ElderMedicalRecordResponse create(
            CustomUserDetails actor,
            String elderId,
            String title,
            MultipartFile file,
            String conflictAction) {
        requireWriteAccess(actor, elderId);
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Vui lòng chọn tệp hồ sơ bệnh án để tải lên");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new BadRequestException("Tệp đính kèm vượt quá giới hạn 10 MB");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BadRequestException("Không thể đọc nội dung tệp đính kèm");
        }

        String rawFileName = file.getOriginalFilename();
        String originalFileName = (rawFileName != null && !rawFileName.isBlank())
                ? rawFileName.trim()
                : ((title != null && !title.isBlank()) ? title.trim() : "medical-record.pdf");
        if (originalFileName.length() > 255) {
            originalFileName = originalFileName.substring(0, 255);
        }

        String contentType = resolveContentType(file.getContentType(), originalFileName, bytes);
        Elder elder = elders.findById(elderId).orElseThrow(ResourceNotFoundException::new);

        // Đọc & phân tách thông tin từ file + tiền sử bệnh của Elder TRƯỚC khi lưu vào Docker fake-gcs-server
        MedicalRecordParserService.ParsedMedicalData parsed =
                parserService.parse(bytes, contentType, elder.getMedicalHistoryNotes());
        List<ElderProfileMismatchException.MismatchItem> mismatches = detectElderMismatches(elder, parsed);
        if (!mismatches.isEmpty()) {
            if ("SYNC_ELDER_AND_UPLOAD".equalsIgnoreCase(conflictAction)) {
                applyExtractedInfoToElder(elder, parsed);
                elders.save(elder);
            } else {
                throw new ElderProfileMismatchException(mismatches);
            }
        }

        String fileUuid = UUID.randomUUID().toString();
        String objectKey = "elders/" + elderId + "/medical-records/" + fileUuid;
        storage.store(objectKey, contentType, bytes);

        LocalDateTime now = LocalDateTime.now();
        String sheetObjectKey = "elders/" + elderId + "/medical-sheets/" + fileUuid + ".xlsx";
        byte[] sheetBytes = sheetExportService.buildMedicalSheetXlsx(
                fileUuid, elderId, originalFileName, now, parsed);
        storage.store(sheetObjectKey, MedicalSheetExportService.XLSX_CONTENT_TYPE, sheetBytes);

        ElderMedicalAttachment attachment = new ElderMedicalAttachment();
        attachment.setElder(elder);
        attachment.setStorageObjectKey(objectKey);
        attachment.setOriginalFileName(originalFileName);
        attachment.setContentType(contentType);
        attachment.setFileSize(bytes.length);
        attachment.setSheetObjectKey(sheetObjectKey);
        Integer avgHr = parsed.averageHeartRate();
        attachment.setExtractedSpo2(parsed.spo2());
        attachment.setExtractedHeartRate(avgHr);
        attachment.setExtractedPulse(avgHr);
        attachment.setExtractedInfoSummary(parsed.extractedSummary());
        attachment.setUploadedById(actor.id());
        attachment.setUploadedByRole(actor.role() != null ? actor.role().name() : null);
        attachment.setUploadedByName(actor.fullName() != null && !actor.fullName().isBlank()
                ? actor.fullName()
                : actor.getUsername());
        attachment.setUploadedAt(now);

        ElderMedicalAttachment saved = repository.save(attachment);
        syncSmartwatchThresholdsFromDockerSheet(elderId, sheetObjectKey, now);
        return toResponse(saved);
    }

    private void syncSmartwatchThresholdsFromDockerSheet(
            String elderId,
            String sheetObjectKey,
            LocalDateTime syncTime) {
        byte[] dockerSheetBytes = storage.download(sheetObjectKey);
        MedicalSheetExportService.SheetMetrics metrics = sheetExportService.readMetricsFromXlsx(dockerSheetBytes);
        int minHr = metrics.minHeartRate() != null
                ? metrics.minHeartRate()
                : MedicalSheetExportService.DEFAULT_MIN_HEART_RATE;
        int maxHr = metrics.maxHeartRate() != null
                ? metrics.maxHeartRate()
                : MedicalSheetExportService.DEFAULT_MAX_HEART_RATE;
        int minSpo2 = metrics.minSpo2() != null
                ? metrics.minSpo2()
                : MedicalSheetExportService.DEFAULT_MIN_SPO2;
        smartwatches.findByElder_Id(elderId).ifPresent(watch -> {
            watch.setMinHeartRateSetup(minHr);
            watch.setMaxHeartRateSetup(maxHr);
            watch.setMinSpo2Setup(minSpo2);
            watch.setLastSyncAt(syncTime);
            smartwatches.save(watch);
        });
    }

    @Override
    public DownloadedAttachment download(CustomUserDetails actor, String elderId, String recordId) {
        requireReadAccess(actor, elderId);
        ElderMedicalAttachment attachment = repository.findById(recordId)
                .orElseThrow(ResourceNotFoundException::new);
        if (!elderId.equals(attachment.getElder().getId())) {
            throw new ForbiddenException();
        }
        byte[] bytes = storage.download(attachment.getStorageObjectKey());
        return new DownloadedAttachment(attachment, bytes);
    }

    @Override
    public DownloadedAttachment downloadById(CustomUserDetails actor, String recordId) {
        ElderMedicalAttachment attachment = repository.findById(recordId)
                .orElseThrow(ResourceNotFoundException::new);
        requireReadAccess(actor, attachment.getElder().getId());
        byte[] bytes = storage.download(attachment.getStorageObjectKey());
        return new DownloadedAttachment(attachment, bytes);
    }

    @Override
    public DownloadedAttachment downloadSheet(CustomUserDetails actor, String elderId, String recordId) {
        requireReadAccess(actor, elderId);
        ElderMedicalAttachment attachment = repository.findById(recordId)
                .orElseThrow(ResourceNotFoundException::new);
        if (!elderId.equals(attachment.getElder().getId())) {
            throw new ForbiddenException();
        }
        if (attachment.getSheetObjectKey() == null || attachment.getSheetObjectKey().isBlank()) {
            throw new ResourceNotFoundException("Chưa có file sheet trích xuất cho hồ sơ này");
        }
        byte[] bytes = storage.download(attachment.getSheetObjectKey());
        return new DownloadedAttachment(attachment, bytes);
    }

    @Override
    public LatestMedicalSheetMetricsResponse getLatestSheetMetrics(CustomUserDetails actor, String elderId) {
        requireReadAccess(actor, elderId);
        ElderMedicalAttachment latest = repository.findByElder_IdOrderByUploadedAtDesc(elderId).stream()
                .filter(a -> a.getSheetObjectKey() != null && !a.getSheetObjectKey().isBlank())
                .findFirst()
                .orElse(null);
        if (latest == null) {
            return null;
        }
        MedicalSheetExportService.SheetMetrics metrics;
        try {
            byte[] sheetBytes = storage.download(latest.getSheetObjectKey());
            metrics = sheetExportService.readMetricsFromXlsx(sheetBytes);
        } catch (RuntimeException ex) {
            Integer fallbackAvgHr = MedicalRecordParserService.resolveAverageHeartRate(
                    latest.getExtractedHeartRate(), latest.getExtractedPulse());
            String elderNotes = latest.getElder() != null ? latest.getElder().getMedicalHistoryNotes() : null;
            var cardio = MedicalRecordParserService.detectCardiovascularHistory(
                    latest.getExtractedInfoSummary(), elderNotes);
            var fallbackSuggested = sheetExportService.computeSuggestedThresholds(
                    latest.getExtractedSpo2(), fallbackAvgHr, cardio.hasHistory());
            metrics = new MedicalSheetExportService.SheetMetrics(
                    null,
                    latest.getExtractedSpo2(),
                    fallbackAvgHr,
                    fallbackSuggested.minHeartRateSetup(),
                    fallbackSuggested.maxHeartRateSetup(),
                    fallbackSuggested.minSpo2Setup(),
                    cardio.hasHistory(),
                    cardio.note(),
                    latest.getExtractedInfoSummary());
        }

        Double spo2 = metrics.spo2() != null ? metrics.spo2() : latest.getExtractedSpo2();
        Integer avgHr = metrics.averageHeartRate() != null
                ? metrics.averageHeartRate()
                : MedicalRecordParserService.resolveAverageHeartRate(
                        latest.getExtractedHeartRate(), latest.getExtractedPulse());
        boolean hasCardio = Boolean.TRUE.equals(metrics.cardiovascularHistory());
        MedicalSheetExportService.SuggestedThresholds computedFallback =
                sheetExportService.computeSuggestedThresholds(spo2, avgHr, hasCardio);
        int suggestedMinHr = metrics.minHeartRate() != null
                ? metrics.minHeartRate()
                : computedFallback.minHeartRateSetup();
        int suggestedMaxHr = metrics.maxHeartRate() != null
                ? metrics.maxHeartRate()
                : computedFallback.maxHeartRateSetup();
        int suggestedMinSpo2 = metrics.minSpo2() != null
                ? metrics.minSpo2()
                : computedFallback.minSpo2Setup();

        boolean synced = smartwatches.findByElder_Id(elderId)
                .map(w -> w.getMinHeartRateSetup() == suggestedMinHr
                        && w.getMaxHeartRateSetup() == suggestedMaxHr
                        && w.getMinSpo2Setup() == suggestedMinSpo2)
                .orElse(false);

        return new LatestMedicalSheetMetricsResponse(
                latest.getId(),
                elderId,
                latest.getOriginalFileName(),
                latest.getSheetObjectKey(),
                latest.getUploadedAt(),
                spo2,
                avgHr,
                avgHr,
                metrics.patientName(),
                metrics.diagnosis(),
                hasCardio,
                metrics.cardiovascularNote(),
                suggestedMinHr,
                suggestedMaxHr,
                suggestedMinSpo2,
                synced);
    }

    @Override
    @Transactional
    public void delete(CustomUserDetails actor, String elderId, String recordId) {
        requireWriteAccess(actor, elderId);
        ElderMedicalAttachment attachment = repository.findById(recordId)
                .orElseThrow(ResourceNotFoundException::new);
        if (!elderId.equals(attachment.getElder().getId())) {
            throw new ForbiddenException();
        }
        storage.delete(attachment.getStorageObjectKey());
        storage.delete(attachment.getSheetObjectKey());
        repository.delete(attachment);
    }

    private List<ElderProfileMismatchException.MismatchItem> detectElderMismatches(
            Elder elder,
            MedicalRecordParserService.ParsedMedicalData parsed) {
        List<ElderProfileMismatchException.MismatchItem> mismatches = new ArrayList<>();

        Gender extractedGender = parseGender(parsed.gender());
        if (extractedGender != null && elder.getGender() != null && extractedGender != elder.getGender()) {
            mismatches.add(new ElderProfileMismatchException.MismatchItem(
                    "gender",
                    "Giới tính",
                    formatGenderLabel(elder.getGender()),
                    formatGenderLabel(extractedGender)));
        }

        if (parsed.patientName() != null && !parsed.patientName().isBlank()
                && elder.getFullName() != null && !elder.getFullName().isBlank()) {
            String normRegistered = normalizeNameCore(elder.getFullName());
            String normExtracted = normalizeNameCore(parsed.patientName());
            if (!normExtracted.isEmpty() && !normRegistered.equals(normExtracted)) {
                Gender targetGender = extractedGender != null
                        ? extractedGender
                        : (elder.getGender() != null ? elder.getGender() : Gender.FEMALE);
                String formattedExtracted = ElderServiceImpl.formatElderHonorificName(
                        parsed.patientName(), targetGender);
                mismatches.add(new ElderProfileMismatchException.MismatchItem(
                        "fullName",
                        "Họ và tên",
                        elder.getFullName(),
                        formattedExtracted));
            }
        }

        if (parsed.birthYear() != null && elder.getDateOfBirth() != null) {
            int registeredYear = elder.getDateOfBirth().getYear();
            if (registeredYear != parsed.birthYear()) {
                mismatches.add(new ElderProfileMismatchException.MismatchItem(
                        "birthYear",
                        "Năm sinh",
                        String.valueOf(registeredYear),
                        String.valueOf(parsed.birthYear())));
            }
        }

        if (parsed.address() != null && !parsed.address().isBlank()
                && elder.getHomeAddress() != null && !elder.getHomeAddress().isBlank()) {
            String normRegAddr = normalizeAddress(elder.getHomeAddress());
            String normExtAddr = normalizeAddress(parsed.address());
            if (!normExtAddr.isEmpty() && !normRegAddr.equals(normExtAddr)) {
                mismatches.add(new ElderProfileMismatchException.MismatchItem(
                        "homeAddress",
                        "Địa chỉ",
                        elder.getHomeAddress(),
                        parsed.address().trim()));
            }
        }

        return mismatches;
    }

    private void applyExtractedInfoToElder(Elder elder, MedicalRecordParserService.ParsedMedicalData parsed) {
        Gender extractedGender = parseGender(parsed.gender());
        if (extractedGender != null) {
            elder.setGender(extractedGender);
        }
        Gender targetGender = elder.getGender() != null ? elder.getGender() : Gender.FEMALE;
        if (parsed.patientName() != null && !parsed.patientName().isBlank()) {
            elder.setFullName(ElderServiceImpl.formatElderHonorificName(parsed.patientName(), targetGender));
        } else if (extractedGender != null && elder.getFullName() != null && !elder.getFullName().isBlank()) {
            elder.setFullName(ElderServiceImpl.formatElderHonorificName(elder.getFullName(), extractedGender));
        }
        if (parsed.birthYear() != null) {
            LocalDate currentDob = elder.getDateOfBirth();
            if (currentDob != null) {
                int maxDay = YearMonth.of(parsed.birthYear(), currentDob.getMonth()).lengthOfMonth();
                elder.setDateOfBirth(LocalDate.of(
                        parsed.birthYear(),
                        currentDob.getMonth(),
                        Math.min(currentDob.getDayOfMonth(), maxDay)));
            } else {
                elder.setDateOfBirth(LocalDate.of(parsed.birthYear(), 1, 1));
            }
        }
        if (parsed.address() != null && !parsed.address().isBlank()) {
            elder.setHomeAddress(parsed.address().trim());
        }
    }

    private static Gender parseGender(String rawGender) {
        if (rawGender == null || rawGender.isBlank()) {
            return null;
        }
        String norm = Normalizer.normalize(rawGender, Normalizer.Form.NFC).trim().toLowerCase(Locale.ROOT);
        if (norm.equals("nam") || norm.equals("male")) {
            return Gender.MALE;
        }
        if (norm.equals("nữ") || norm.equals("nu") || norm.equals("female")) {
            return Gender.FEMALE;
        }
        return null;
    }

    private static String formatGenderLabel(Gender gender) {
        if (gender == null) return "";
        return switch (gender) {
            case MALE -> "Nam";
            case FEMALE -> "Nữ";
            case OTHER -> "Khác";
        };
    }

    private static String normalizeNameCore(String raw) {
        String s = Normalizer.normalize(raw, Normalizer.Form.NFC)
                .replaceAll("[.]+", " ")
                .trim()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
        for (String prefix : List.of("ông ", "bà ", "bác ", "cụ ")) {
            if (s.startsWith(prefix)) {
                s = s.substring(prefix.length()).trim();
                break;
            }
        }
        return s;
    }

    private static String normalizeAddress(String raw) {
        return Normalizer.normalize(raw, Normalizer.Form.NFC)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[,.;\\-]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private void requireReadAccess(CustomUserDetails actor, String elderId) {
        if (actor == null) {
            throw new ForbiddenException();
        }
        if (actor.role() == UserRole.MANAGER) {
            if (!elders.existsById(elderId)) {
                throw new ResourceNotFoundException();
            }
            return;
        }
        access.requireElderAccess(actor, elderId);
    }

    private void requireWriteAccess(CustomUserDetails actor, String elderId) {
        if (actor == null) {
            throw new ForbiddenException();
        }
        if (actor.role() == UserRole.MANAGER) {
            if (!elders.existsById(elderId)) {
                throw new ResourceNotFoundException();
            }
            return;
        }
        if (actor.role() == UserRole.FAMILY_MEMBER
                && elders.existsByIdAndGuardianId(elderId, actor.id())) {
            return;
        }
        if (actor.role() == UserRole.ELDER && elderId.equals(actor.id())) {
            return;
        }
        throw new ForbiddenException();
    }

    private String resolveContentType(String rawContentType, String fileName, byte[] bytes) {
        if (rawContentType != null && ALLOWED_CONTENT_TYPES.contains(rawContentType.trim().toLowerCase())) {
            return rawContentType.trim().toLowerCase();
        }
        if (bytes.length >= 4 && bytes[0] == 0x25 && bytes[1] == 0x50 && bytes[2] == 0x44 && bytes[3] == 0x46) {
            return "application/pdf";
        }
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".pdf")) return "application/pdf";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".png")) return "image/png";
        throw new BadRequestException("Chỉ hỗ trợ tệp PDF, JPG hoặc PNG (tối đa 10 MB)");
    }

    private ElderMedicalRecordResponse toResponse(ElderMedicalAttachment a) {
        return new ElderMedicalRecordResponse(
                a.getId(),
                a.getElder().getId(),
                a.getStorageObjectKey(),
                a.getOriginalFileName(),
                a.getOriginalFileName(),
                a.getContentType(),
                a.getFileSize(),
                a.getUploadedById(),
                a.getUploadedByRole(),
                a.getUploadedByName(),
                a.getUploadedAt(),
                a.getOriginalFileName(),
                true,
                a.getUploadedAt(),
                a.getSheetObjectKey(),
                a.getExtractedSpo2(),
                a.getExtractedHeartRate(),
                a.getExtractedPulse(),
                a.getExtractedInfoSummary());
    }
}
