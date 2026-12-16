package com.carenest.backend;

import com.carenest.backend.entity.*;
import com.carenest.backend.repository.*;
import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.engine.jdbc.connections.internal.UserSuppliedConnectionProviderImpl;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.engine.spi.SessionImplementor;
import org.hibernate.generator.BeforeExecutionGenerator;
import org.hibernate.generator.EventType;
import org.hibernate.type.SqlTypes;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;

import static org.assertj.core.api.Assertions.assertThat;

class JpaMappingsTest {
    private static final List<Class<?>> ENTITIES = List.of(
            Admin.class,
            Staff.class,
            StaffAttendanceLog.class,
            StaffElderAssignment.class,
            AuthTokenRevocation.class,
            Manager.class,
            FamilyMember.class,
            Elder.class,
            ElderGuardian.class,
            ElderMedicalRecord.class,
            ElderMedicalAttachment.class,
            MonitoringShift.class,
            MonitoringShiftElder.class,
            ShiftHandover.class,
            Camera.class,
            Smartwatch.class,
            DeviceInventory.class,
            VitalRecord.class,
            EmergencyAlert.class,
            ProblemSolving.class,
            VerificationQuestionTemplate.class,
            EmergencyDispatchLog.class,
            Reminder.class,
            Caregiver.class,
            CaregiverAvailability.class,
            CaregiverDoc.class,
            CatalogService.class,
            AssignmentOffer.class,
            ServiceRequest.class,
            BookingPaymentAttempt.class,
            ServerMaintenance.class,
            DeviceRequest.class,
            Feedback.class,
            AiVoiceProfile.class,
            AiPromptTemplate.class,
            AiCompanionSetting.class,
            AiCompanionSession.class,
            AiConversationTurn.class,
            RolePermission.class,
            Permission.class,
            ApiKey.class,
            SystemAuditLog.class,
            WebsiteSetting.class,
            SystemUpdate.class,
            DatabaseBackup.class);
    private static final List<Class<?>> REPOSITORIES = List.of(
            AdminRepository.class,
            StaffRepository.class,
            StaffAttendanceLogRepository.class,
            StaffElderAssignmentRepository.class,
            AuthTokenRevocationRepository.class,
            ManagerRepository.class,
            FamilyMemberRepository.class,
            ElderRepository.class,
            ElderGuardianRepository.class,
            ElderMedicalRecordRepository.class,
            ElderMedicalAttachmentRepository.class,
            MonitoringShiftRepository.class,
            MonitoringShiftElderRepository.class,
            ShiftHandoverRepository.class,
            CameraRepository.class,
            SmartwatchRepository.class,
            DeviceInventoryRepository.class,
            VitalRecordRepository.class,
            EmergencyAlertRepository.class,
            ProblemSolvingRepository.class,
            VerificationQuestionTemplateRepository.class,
            EmergencyDispatchLogRepository.class,
            ReminderRepository.class,
            CaregiverRepository.class,
            CaregiverAvailabilityRepository.class,
            CaregiverDocRepository.class,
            CatalogServiceRepository.class,
            AssignmentOfferRepository.class,
            ServiceRequestRepository.class,
            BookingPaymentAttemptRepository.class,
            ServerMaintenanceRepository.class,
            DeviceRequestRepository.class,
            FeedbackRepository.class,
            AiVoiceProfileRepository.class,
            AiPromptTemplateRepository.class,
            AiCompanionSettingRepository.class,
            AiCompanionSessionRepository.class,
            AiConversationTurnRepository.class,
            RolePermissionRepository.class,
            PermissionRepository.class,
            ApiKeyRepository.class,
            SystemAuditLogRepository.class,
            WebsiteSettingRepository.class,
            SystemUpdateRepository.class,
            DatabaseBackupRepository.class);

    @Test
    void hibernateAndSpringDataBuildMappingsAndQueriesWithoutAConnection() throws Exception {
        var registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", "org.hibernate.dialect.MySQLDialect")
                .applySetting("hibernate.boot.allow_jdbc_metadata_access", false)
                .applySetting("hibernate.connection.provider_class", UserSuppliedConnectionProviderImpl.class.getName())
                .applySetting("hibernate.hbm2ddl.auto", "none")
                .build();
        try {
            var sources = new MetadataSources(registry);
            ENTITIES.forEach(sources::addAnnotatedClass);
            try (var factory = sources.buildMetadata().buildSessionFactory();
                 var entityManager = factory.createEntityManager()) {
                var repositories = new JpaRepositoryFactory(entityManager);
                assertThat(factory.getMetamodel().getEntities()).hasSize(ENTITIES.size());
                REPOSITORIES.forEach(type -> assertThat(repositories.getRepository(type)).isNotNull());
                var metamodel = factory.unwrap(SessionFactoryImplementor.class)
                        .getRuntimeMetamodels().getMappingMetamodel();
                for (Class<?> type : ENTITIES) {
                    if (type == Permission.class || type == AuthTokenRevocation.class) {
                        continue;
                    }
                    var generator = (BeforeExecutionGenerator) metamodel.getEntityDescriptor(type).getGenerator();
                    Object generated = generator.generate(entityManager.unwrap(SessionImplementor.class),
                            type.getDeclaredConstructor().newInstance(), null, EventType.INSERT);
                    assertThat(generated).isInstanceOf(String.class);
                    String id = (String) generated;
                    assertThat(id).hasSize(36).isEqualTo(UUID.fromString(id).toString());
                }
            }
        } finally {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }

    @Test
    void identifiersEnumsAndJsonUseExplicitJdbcTypes() throws Exception {
        for (Class<?> type : ENTITIES) {
            if (type == Permission.class || type == AuthTokenRevocation.class) {
                if (type == AuthTokenRevocation.class) {
                    for (var field : type.getDeclaredFields()) {
                        if (field.getType().isEnum()) {
                            assertThat(field.getAnnotation(JdbcTypeCode.class).value()).isEqualTo(SqlTypes.VARCHAR);
                        }
                    }
                }
                continue;
            }
            var id = type.getDeclaredField("id");
            assertThat(id.getType()).isEqualTo(String.class);
            assertThat(id.isAnnotationPresent(Id.class)).isTrue();
            assertThat(id.isAnnotationPresent(UuidGenerator.class)).isTrue();
            assertThat(id.getAnnotation(Column.class).length()).isEqualTo(36);
            assertThat(id.getAnnotation(JdbcTypeCode.class).value()).isEqualTo(SqlTypes.CHAR);
            for (var field : type.getDeclaredFields()) {
                if (field.getType().isEnum()) {
                    assertThat(field.getAnnotation(JdbcTypeCode.class).value()).isEqualTo(SqlTypes.VARCHAR);
                }
            }
        }
        assertJson(Smartwatch.class, "companionQuestions");
        assertJson(ProblemSolving.class, "confirmQuestions");
        assertJson(VerificationQuestionTemplate.class, "questionsJson");
        assertJson(ShiftHandover.class, "checklistJson");
        assertJson(Caregiver.class, "skills");
        assertJson(Caregiver.class, "desiredJobs");
        assertJson(Elder.class, "emergencyContacts");
        assertJson(RolePermission.class, "allowedPermissions");
        assertJson(RolePermission.class, "restrictedPermissions");
        assertThat(Feedback.class.getDeclaredField("senderId").isAnnotationPresent(JoinColumn.class)).isFalse();
    }

    private static void assertJson(Class<?> entity, String name) throws Exception {
        assertThat(entity.getDeclaredField(name).getAnnotation(JdbcTypeCode.class).value())
                .isEqualTo(SqlTypes.JSON);
    }
}
