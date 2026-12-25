package com.carenest.backend.config;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration(proxyBeanMethods = false)
public class SchemaCompatibilityConfig {

    @Bean
    static BeanPostProcessor bookingPaymentMethodSchemaPostProcessor() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
                if (bean instanceof DataSource dataSource) {
                    ensureServiceRequestPaymentMethodColumn(dataSource);
                }
                return bean;
            }
        };
    }

    private static void ensureServiceRequestPaymentMethodColumn(DataSource dataSource) {
        try (Connection conn = dataSource.getConnection()) {
            String product = conn.getMetaData().getDatabaseProductName();
            if (product == null || !product.toLowerCase().contains("mysql")) {
                return;
            }
            try (PreparedStatement check = conn.prepareStatement("""
                    SELECT COUNT(*) FROM information_schema.COLUMNS
                    WHERE TABLE_SCHEMA = DATABASE()
                      AND TABLE_NAME = 'service_requests'
                      AND COLUMN_NAME = 'payment_method'
                    """);
                 ResultSet rs = check.executeQuery()) {
                if (rs.next() && rs.getInt(1) == 0) {
                    try (Statement alter = conn.createStatement()) {
                        alter.execute(
                                "ALTER TABLE service_requests ADD COLUMN payment_method VARCHAR(20) NOT NULL DEFAULT 'PAY_NOW' AFTER paid_at");
                        log.info("Added missing service_requests.payment_method column for V25 compatibility.");
                    }
                }
            }
            try (PreparedStatement checkNullable = conn.prepareStatement("""
                    SELECT IS_NULLABLE FROM information_schema.COLUMNS
                    WHERE TABLE_SCHEMA = DATABASE()
                      AND TABLE_NAME = 'service_requests'
                      AND COLUMN_NAME = 'family_member_id'
                    """);
                 ResultSet rs = checkNullable.executeQuery()) {
                if (rs.next() && "NO".equalsIgnoreCase(rs.getString(1))) {
                    try (Statement alter = conn.createStatement()) {
                        alter.execute("ALTER TABLE service_requests MODIFY COLUMN family_member_id CHAR(36) NULL");
                        log.info("Updated service_requests.family_member_id to nullable for V26 compatibility.");
                    }
                }
            }
            try (PreparedStatement checkConstraint = conn.prepareStatement("""
                    SELECT CHECK_CLAUSE FROM information_schema.CHECK_CONSTRAINTS
                    WHERE CONSTRAINT_SCHEMA = DATABASE()
                      AND CONSTRAINT_NAME = 'chk_staff_attendance_out_source'
                    """);
                 ResultSet rs = checkConstraint.executeQuery()) {
                if (rs.next()) {
                    String clause = rs.getString(1);
                    if (clause != null && !clause.toUpperCase().contains("FORGOT_CHECKOUT")) {
                        try (Statement alter = conn.createStatement()) {
                            alter.execute("""
                                    ALTER TABLE staff_attendance_logs
                                      DROP CHECK chk_staff_attendance_out_source,
                                      ADD CONSTRAINT chk_staff_attendance_out_source
                                        CHECK (check_out_source IS NULL OR check_out_source IN ('LOGOUT', 'MANUAL', 'FORGOT_CHECKOUT'))
                                    """);
                            log.info("Updated chk_staff_attendance_out_source to allow FORGOT_CHECKOUT.");
                        }
                    }
                }
            }
        } catch (Exception ex) {
            log.debug("Skipped service_requests.payment_method pre-check: {}", ex.getMessage());
        }
    }
}
