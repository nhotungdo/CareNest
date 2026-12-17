package com.carenest.backend;

import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.CaregiverDoc;
import com.carenest.backend.enums.CaregiverDocType;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.VerificationStatus;
import com.carenest.backend.repository.CaregiverDocRepository;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.impl.CaregiverDocumentStorage;
import com.carenest.backend.service.impl.CaregiverProfileServiceImpl;
import com.carenest.backend.service.impl.CareLocationStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CaregiverDocumentStorageTest {
    private static final CaregiverDocType TYPE = CaregiverDocType.CV;
    private final CaregiverRepository caregivers = mock(CaregiverRepository.class);
    private final CaregiverDocRepository documents = mock(CaregiverDocRepository.class);
    private final CaregiverDocumentStorage storage = mock(CaregiverDocumentStorage.class);
    private final CaregiverProfileServiceImpl service = new CaregiverProfileServiceImpl(
            caregivers, documents, mock(ManagerRepository.class), new ObjectMapper(), storage, mock(CareLocationStore.class));
    private final CustomUserDetails owner = new CustomUserDetails(
            "caregiver", "000", UserRole.CAREGIVER, true, false, null);
    private final byte[] pdf = "%PDF-example".getBytes(StandardCharsets.UTF_8);
    private final MockMultipartFile file = new MockMultipartFile("file", "cv.pdf", "application/pdf", pdf);

    @Test
    void replacesLegacyFileWithCloudObjectWhileKeepingDownloadRoute() {
        CaregiverDoc doc = existingDocument();
        doc.setFileContent(pdf);
        assertThat(service.download(owner, owner.id(), TYPE)).isEqualTo(pdf);

        TransactionSynchronizationManager.initSynchronization();
        try {
            service.upload(owner, TYPE, file);
            String key = doc.getStorageObjectKey();
            assertThat(key).startsWith("caregivers/caregiver/CV/");
            verify(storage).upload(key, pdf);
            verify(documents).save(doc);
            assertThat(doc.getFileContent()).isNull();
            assertThat(doc.getVerifyStatus()).isEqualTo(VerificationStatus.PENDING);
            assertThat(doc.getFileUrl()).isEqualTo("/api/v1/caregiver-profiles/caregiver/documents/CV");
            when(storage.download(key)).thenReturn(pdf);
            assertThat(service.download(owner, owner.id(), TYPE)).isEqualTo(pdf);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void storageFailureLeavesPreviousObjectReferenceIntact() {
        CaregiverDoc doc = existingDocument();
        doc.setStorageObjectKey("previous");
        doThrow(new IllegalStateException("storage unavailable")).when(storage).upload(anyString(), eq(pdf));

        TransactionSynchronizationManager.initSynchronization();
        try {
            assertThatThrownBy(() -> service.upload(owner, TYPE, file))
                    .isInstanceOf(IllegalStateException.class);
            TransactionSynchronizationManager.getSynchronizations().forEach(
                    sync -> sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
            assertThat(doc.getStorageObjectKey()).isEqualTo("previous");
            verify(documents, never()).save(doc);
            verify(storage, never()).deleteIfPresent("previous");
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private CaregiverDoc existingDocument() {
        Caregiver caregiver = new Caregiver();
        caregiver.setId(owner.id());
        caregiver.setRecruitmentStatus(RecruitmentStatus.PENDING);
        when(caregivers.findForUpdate(owner.id())).thenReturn(Optional.of(caregiver));
        when(caregivers.findById(owner.id())).thenReturn(Optional.of(caregiver));
        CaregiverDoc doc = new CaregiverDoc();
        when(documents.findUploaded(owner.id(), TYPE, PageRequest.of(0, 1))).thenReturn(List.of(doc));
        return doc;
    }
}
